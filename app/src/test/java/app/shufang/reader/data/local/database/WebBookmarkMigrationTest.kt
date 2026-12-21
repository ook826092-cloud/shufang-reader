package app.shufang.reader.data.local.database

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WebBookmarkMigrationTest {
    private fun webBookmarkSchema(db: SupportSQLiteDatabase): Pair<Set<String>, Set<String>> {
        val columns = mutableSetOf<String>()
        db.query("PRAGMA table_info(web_bookmarks)").use { c ->
            while (c.moveToNext()) {
                columns += listOf(c.getString(1), c.getString(2), c.getInt(3), c.getInt(5)).joinToString(":")
            }
        }
        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list(web_bookmarks)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                if (!name.startsWith("sqlite_autoindex")) indices += name + ":" + c.getInt(2)
            }
        }
        return columns to indices
    }

    @Test
    fun migrationCreatesTheSchemaRoomExpects() {
        val room = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val expected = webBookmarkSchema(room.openHelper.writableDatabase)
        room.close()

        val config = SupportSQLiteOpenHelper.Configuration.builder(RuntimeEnvironment.getApplication())
            .callback(object : SupportSQLiteOpenHelper.Callback(34) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            DatabaseMigrations.MIGRATION_34_35.migrate(db)
            // 在 35 → 36「喜欢」列迁移前先写入一条旧收藏，验证旧行默认未喜欢。
            db.execSQL(
                "INSERT INTO web_bookmarks (url, title, description, imageUrl, siteName, faviconUrl, domain, " +
                    "readState, createdAt, updatedAt, lastOpenedAt, fetchError) VALUES " +
                    "('https://example.com/a', '标题', NULL, NULL, NULL, NULL, 'example.com', " +
                    "'UNREAD', 1, 1, NULL, NULL)"
            )
            DatabaseMigrations.MIGRATION_35_36.migrate(db)
            val migrated = webBookmarkSchema(db)
            assertTrue(expected.first.isNotEmpty())
            assertEquals(expected, migrated)

            db.query("SELECT title, readState, isFavorite FROM web_bookmarks WHERE url='https://example.com/a'").use {
                assertTrue(it.moveToFirst())
                assertEquals("标题", it.getString(0))
                assertEquals("UNREAD", it.getString(1))
                assertEquals(0, it.getInt(2))
            }
            // 唯一索引必须生效：同一 URL 不允许重复写入。
            val duplicate = runCatching {
                db.execSQL(
                    "INSERT INTO web_bookmarks (url, title, description, imageUrl, siteName, faviconUrl, domain, " +
                        "readState, createdAt, updatedAt, lastOpenedAt, fetchError) VALUES " +
                        "('https://example.com/a', '重复', NULL, NULL, NULL, NULL, 'example.com', " +
                        "'UNREAD', 2, 2, NULL, NULL)"
                )
            }
            assertTrue(duplicate.isFailure)
        }
    }

    @Test
    fun migrationLeavesExistingLibraryTablesUntouched() {
        val config = SupportSQLiteOpenHelper.Configuration.builder(RuntimeEnvironment.getApplication())
            .callback(object : SupportSQLiteOpenHelper.Callback(34) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            db.execSQL("CREATE TABLE IF NOT EXISTS books (id TEXT NOT NULL PRIMARY KEY, title TEXT, readingProgress REAL)")
            db.execSQL("INSERT INTO books (id, title, readingProgress) VALUES ('book-1', '朝闻道', 0.42)")
            DatabaseMigrations.MIGRATION_34_35.migrate(db)
            DatabaseMigrations.MIGRATION_35_36.migrate(db)
            db.query("SELECT title, readingProgress FROM books WHERE id='book-1'").use {
                assertTrue(it.moveToFirst())
                assertEquals("朝闻道", it.getString(0))
                assertEquals(0.42f, it.getFloat(1), 0.0001f)
            }
        }
    }
}
