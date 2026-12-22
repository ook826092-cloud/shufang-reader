@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.data.backup

import android.app.Application
import android.net.Uri
import androidx.room.Room
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.local.entity.BookEntity
import app.shufang.reader.data.sync.SyncIdentityStore
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupCodec
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupException
import app.shufang.reader.translation.TranslationTokenStore
import app.shufang.reader.tts.ExternalTtsTokenStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStatFs

/** M3 #44：备份与恢复整链路接入 AES-256 加密 ZIP（加密导出 / 错密码不破坏现有数据 / 明文兼容）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EncryptedBackupArchiveTest {
    private fun buildArchiveManager(app: Application, db: AppDatabase): BackupArchiveManager {
        val settings = DataStoreManager(app)
        val identity = SyncIdentityStore(db.syncStateDao())
        val manager = PortableSnapshotManager(
            app,
            db,
            settings,
            identity,
            ExternalTtsTokenStore(app),
            TranslationTokenStore(app)
        )
        return BackupArchiveManager(app, manager, LegacyBackupImporter(settings, identity))
    }

    private fun book(id: String, title: String) = BookEntity(id, title, "", "", null, "TXT", 0, 0f, createdAt = 1)

    private suspend fun failureOf(block: suspend () -> Unit): Exception {
        try {
            block()
        } catch (e: Exception) {
            return e
        }
        error("Expected exception was not thrown")
    }

    @Test
    fun encryptedArchiveRoundTripsAndWrongPasswordLeavesExistingLibraryUntouched() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val encryptedFile = File(app.cacheDir, "shufang_encrypted_test.zip")
        try {
            ShadowStatFs.registerStats(app.cacheDir.absolutePath, 1_000_000, 900_000, 800_000)
            val backup = buildArchiveManager(app, db)
            db.bookDao().insertBook(book("book1", "原始书名"))

            val exportPassword = "pass-1234-加密".toCharArray()
            val result = backup.createEncrypted(Uri.fromFile(encryptedFile), exportPassword)
            assertTrue("导出后密码数组必须清零", exportPassword.all { it == '\u0000' })
            assertTrue(result.sizeBytes > 0L)
            assertTrue(EncryptedBackupCodec.isEncrypted(encryptedFile))

            // 导出后用户继续使用产生了新数据；后续的错误恢复绝不能动它。
            db.bookDao().clearBooks()
            db.bookDao().insertBook(book("book2", "现有新书"))
            assertEquals(listOf("现有新书"), db.bookDao().getAllBooksSnapshot().map { it.title })

            val missingPassword = failureOf { backup.restore(Uri.fromFile(encryptedFile)) }
            assertTrue(missingPassword is EncryptedBackupException.PasswordRequired)
            assertEquals(listOf("现有新书"), db.bookDao().getAllBooksSnapshot().map { it.title })

            val wrongPassword = "wrong-password".toCharArray()
            val wrongPasswordFailure = failureOf { backup.restore(Uri.fromFile(encryptedFile), wrongPassword) }
            assertTrue(wrongPasswordFailure is EncryptedBackupException.WrongPassword)
            assertTrue("失败后密码数组必须清零", wrongPassword.all { it == '\u0000' })
            assertEquals(listOf("现有新书"), db.bookDao().getAllBooksSnapshot().map { it.title })

            val restorePassword = "pass-1234-加密".toCharArray()
            backup.restore(Uri.fromFile(encryptedFile), restorePassword)
            assertTrue("恢复后密码数组必须清零", restorePassword.all { it == '\u0000' })
            assertEquals(listOf("原始书名"), db.bookDao().getAllBooksSnapshot().map { it.title })
        } finally {
            db.close()
            encryptedFile.delete()
        }
    }

    @Test
    fun plainBackupStillRestoresWithoutPasswordForLegacyCompatibility() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val plainFile = File(app.cacheDir, "shufang_plain_test.zip")
        try {
            ShadowStatFs.registerStats(app.cacheDir.absolutePath, 1_000_000, 900_000, 800_000)
            val backup = buildArchiveManager(app, db)
            db.bookDao().insertBook(book("legacy", "旧版明文书"))

            backup.create(Uri.fromFile(plainFile))
            assertFalse("不加密导出仍应是明文 ZIP", EncryptedBackupCodec.isEncrypted(plainFile))

            db.bookDao().clearBooks()
            assertTrue(db.bookDao().getAllBooksSnapshot().isEmpty())

            backup.restore(Uri.fromFile(plainFile))
            assertEquals(listOf("旧版明文书"), db.bookDao().getAllBooksSnapshot().map { it.title })
        } finally {
            db.close()
            plainFile.delete()
        }
    }
}
