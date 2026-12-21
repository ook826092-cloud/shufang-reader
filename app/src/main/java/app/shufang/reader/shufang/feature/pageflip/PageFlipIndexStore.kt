@file:Suppress("MagicNumber", "ReturnCount", "SwallowedException", "MaxLineLength", "NestedBlockDepth")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— (bookId, styleHash) 页面索引磁盘 + 内存双层存储。

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

/**
 * `(bookId, styleHash)` 维度的页面索引存储（纯 Kotlin，线程安全，可直接在 JVM 单测）。
 *
 * 存储结构：
 * ```
 * <rootDir>/index/<bookToken>_<styleToken>.snapshot   // 每套排版样式一个快照，互不串页
 * ```
 * - 写盘走同目录临时文件 + 原子替换；I/O 失败不向阅读器抛异常，只记录 [lastError]。
 * - 内存只保留最近访问的 [maxMemorySnapshots] 套快照（LRU）；未命中时按需读盘。
 * - [invalidateOtherStyles] 清理同一本书其它 styleHash 的旧快照（字号 / 行距 / 主题变化后自动失效）。
 */
class PageFlipIndexStore(
    rootDir: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxMemorySnapshots: Int = DEFAULT_MAX_MEMORY_SNAPSHOTS,
    private val maxEntriesPerSnapshot: Int = DEFAULT_MAX_ENTRIES
) {
    companion object {
        const val DEFAULT_MAX_MEMORY_SNAPSHOTS: Int = 8
        const val DEFAULT_MAX_ENTRIES: Int = 20_000
        const val INDEX_DIR_NAME: String = "index"
        const val SNAPSHOT_SUFFIX: String = ".snapshot"
    }

    private val indexDir = File(rootDir, INDEX_DIR_NAME)
    private val lock = Any()
    private val memory = object : LinkedHashMap<PageFlipKey, PageFlipSnapshot>(16, 0.75f, true) {}

    @Volatile
    var lastError: String? = null
        private set

    /** 当前内存中缓存的快照数（LRU 上限诊断 / 单测用）。 */
    val memoryCacheSize: Int
        get() = synchronized(lock) { memory.size }

    fun snapshot(key: PageFlipKey): PageFlipSnapshot = synchronized(lock) {
        val cached = memory[key]
        if (cached != null) return@synchronized cached
        val loaded = readFromDiskLocked(key) ?: PageFlipSnapshot(key)
        putMemoryLocked(key, loaded)
        loaded
    }

    fun entry(key: PageFlipKey, pageIndex: Int): PageFlipEntry? = snapshot(key).entry(pageIndex)

    fun entries(key: PageFlipKey): List<PageFlipEntry> = snapshot(key).entries

    fun upsertEntry(key: PageFlipKey, entry: PageFlipEntry, totalPages: Int? = null): PageFlipSnapshot =
        upsertEntries(key, listOf(entry), totalPages)

    /** 批量写入单页索引并立即落盘；同页码覆盖旧条目，结果按 pageIndex 升序。 */
    fun upsertEntries(
        key: PageFlipKey,
        incoming: Collection<PageFlipEntry>,
        totalPages: Int? = null
    ): PageFlipSnapshot = synchronized(lock) {
        val current = snapshot(key)
        val byPage = LinkedHashMap<Int, PageFlipEntry>(current.entries.size + incoming.size)
        for (entry in current.entries) byPage[entry.pageIndex] = entry
        for (entry in incoming) {
            if (entry.pageIndex >= 0) byPage[entry.pageIndex] = entry
        }
        val sorted = byPage.values.sortedBy { it.pageIndex }
        val capped = if (sorted.size <= maxEntriesPerSnapshot) {
            sorted
        } else {
            sorted.sortedByDescending { it.updatedAt }.take(maxEntriesPerSnapshot).sortedBy { it.pageIndex }
        }
        val updated = PageFlipSnapshot(
            key = key,
            entries = capped,
            totalPages = (totalPages ?: current.totalPages).coerceAtLeast(0),
            updatedAt = clock()
        )
        putMemoryLocked(key, updated)
        writeToDiskLocked(key, updated)
        updated
    }

    /** 删除单页索引（例如缩略图失效连带清理）。 */
    fun removeEntry(key: PageFlipKey, pageIndex: Int): PageFlipSnapshot = synchronized(lock) {
        val current = snapshot(key)
        val remaining = current.entries.filter { it.pageIndex != pageIndex }
        val updated = current.copy(entries = remaining, updatedAt = clock())
        putMemoryLocked(key, updated)
        writeToDiskLocked(key, updated)
        updated
    }

    /** 删除某一本书在当前样式下的整个快照文件。 */
    fun deleteSnapshot(key: PageFlipKey): Boolean = synchronized(lock) {
        memory.remove(key)
        val file = snapshotFile(key)
        if (!file.exists()) return@synchronized false
        if (file.delete()) {
            true
        } else {
            lastError = "delete snapshot failed: ${file.name}"
            false
        }
    }

    /** 清理同一本书除 [keepStyleHash] 之外的所有旧样式快照（含内存缓存）。返回删除的快照文件数。 */
    fun invalidateOtherStyles(bookId: String, keepStyleHash: String): Int = synchronized(lock) {
        val keepName = PageFlipKey(bookId, keepStyleHash).indexFileStem + SNAPSHOT_SUFFIX
        val prefix = bookToken(bookId) + "_"
        val staleKeys = memory.keys.filter { it.bookId == bookId && it.styleHash != keepStyleHash }
        for (staleKey in staleKeys) memory.remove(staleKey)
        val files = indexDir.listFiles { file ->
            file.isFile && file.name.startsWith(prefix) && file.name.endsWith(SNAPSHOT_SUFFIX) && file.name != keepName
        } ?: return@synchronized 0
        var removed = 0
        for (file in files) {
            if (file.delete()) removed += 1 else lastError = "delete stale snapshot failed: ${file.name}"
        }
        removed
    }

    /** 删除整本书的全部样式快照（例如书被删除）。返回删除的快照文件数。 */
    fun deleteBook(bookId: String): Int = synchronized(lock) {
        val prefix = bookToken(bookId) + "_"
        val staleKeys = memory.keys.filter { it.bookId == bookId }
        for (staleKey in staleKeys) memory.remove(staleKey)
        val files = indexDir.listFiles { file ->
            file.isFile && file.name.startsWith(prefix) && file.name.endsWith(SNAPSHOT_SUFFIX)
        } ?: return@synchronized 0
        var removed = 0
        for (file in files) {
            if (file.delete()) removed += 1 else lastError = "delete book snapshot failed: ${file.name}"
        }
        removed
    }

    /** 丢弃内存缓存（不删磁盘），用于内存紧张时回收。 */
    fun trimMemory() = synchronized(lock) { memory.clear() }

    private fun putMemoryLocked(key: PageFlipKey, snapshot: PageFlipSnapshot) {
        memory[key] = snapshot
        val limit = maxMemorySnapshots.coerceAtLeast(1)
        while (memory.size > limit) {
            val eldestKey = memory.keys.iterator().next()
            memory.remove(eldestKey)
        }
    }

    private fun snapshotFile(key: PageFlipKey): File =
        File(indexDir, key.indexFileStem + SNAPSHOT_SUFFIX)

    private fun readFromDiskLocked(key: PageFlipKey): PageFlipSnapshot? {
        val file = snapshotFile(key)
        if (!file.isFile) return null
        return try {
            PageFlipSnapshotCodec.decode(key, file.readText(Charsets.UTF_8))
        } catch (e: IOException) {
            lastError = "read snapshot failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        } catch (e: SecurityException) {
            lastError = "read snapshot failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }

    private fun writeToDiskLocked(key: PageFlipKey, snapshot: PageFlipSnapshot) {
        val temp = File(indexDir, key.indexFileStem + SNAPSHOT_SUFFIX + ".tmp")
        try {
            if (!indexDir.exists() && !indexDir.mkdirs()) {
                throw IOException("cannot create directory ${indexDir.absolutePath}")
            }
            FileOutputStream(temp, false).use { output ->
                output.write(PageFlipSnapshotCodec.encode(snapshot).toByteArray(Charsets.UTF_8))
                output.flush()
            }
            val target = snapshotFile(key)
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (e: IOException) {
                if (!temp.renameTo(target)) throw e
            }
        } catch (e: IOException) {
            lastError = "write snapshot failed: ${e.javaClass.simpleName}: ${e.message}"
            temp.delete()
        } catch (e: SecurityException) {
            lastError = "write snapshot failed: ${e.javaClass.simpleName}: ${e.message}"
            temp.delete()
        }
    }
}

/**
 * 快照文本编解码：首行魔数 + 版本，其后每行一条 `entry`；文本字段用 URL-safe Base64（无填充）
 * 转义，`~` 表示 null，避免章节标题里的制表符 / 换行破坏结构。
 */
internal object PageFlipSnapshotCodec {
    private const val MAGIC = "PAGEFLIP"
    private const val VERSION = "1"
    private const val NULL_TOKEN = "~"
    private const val FIELD_SEPARATOR = '\t'
    private const val LINE_SEPARATOR = '\n'
    private const val ENTRY_FIELDS = 7
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun encode(snapshot: PageFlipSnapshot): String = buildString {
        append(MAGIC).append(FIELD_SEPARATOR).append(VERSION).append(LINE_SEPARATOR)
        append("total").append(FIELD_SEPARATOR).append(snapshot.totalPages).append(LINE_SEPARATOR)
        append("updated").append(FIELD_SEPARATOR).append(snapshot.updatedAt).append(LINE_SEPARATOR)
        append("count").append(FIELD_SEPARATOR).append(snapshot.entries.size).append(LINE_SEPARATOR)
        for (entry in snapshot.entries) {
            append("entry").append(FIELD_SEPARATOR)
                .append(entry.pageIndex).append(FIELD_SEPARATOR)
                .append(entry.charOffset).append(FIELD_SEPARATOR)
                .append(entry.updatedAt).append(FIELD_SEPARATOR)
                .append(encodeText(entry.chapterTitle)).append(FIELD_SEPARATOR)
                .append(encodeNullable(entry.locator)).append(FIELD_SEPARATOR)
                .append(encodeNullable(entry.thumbnailPath)).append(LINE_SEPARATOR)
        }
    }

    fun decode(key: PageFlipKey, text: String): PageFlipSnapshot? {
        val lines = text.split(LINE_SEPARATOR)
        if (lines.isEmpty()) return null
        val header = lines[0].split(FIELD_SEPARATOR)
        if (header.size < 2 || header[0] != MAGIC || header[1] != VERSION) return null
        var totalPages = 0
        var updatedAt = 0L
        val entries = ArrayList<PageFlipEntry>()
        for (index in 1 until lines.size) {
            val line = lines[index].trimEnd('\r')
            if (line.isEmpty()) continue
            val parts = line.split(FIELD_SEPARATOR)
            when (parts[0]) {
                "total" -> totalPages = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                "updated" -> updatedAt = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                "entry" -> parseEntry(parts)?.let { entries.add(it) }
            }
        }
        entries.sortBy { it.pageIndex }
        return PageFlipSnapshot(key, entries, totalPages, updatedAt)
    }

    private fun parseEntry(parts: List<String>): PageFlipEntry? {
        if (parts.size < ENTRY_FIELDS) return null
        val pageIndex = parts[1].toIntOrNull() ?: return null
        val charOffset = parts[2].toIntOrNull() ?: 0
        val updatedAt = parts[3].toLongOrNull() ?: 0L
        val chapterTitle = decodeText(parts[4]) ?: ""
        val locator = decodeNullable(parts[5])
        val thumbnailPath = decodeNullable(parts[6])
        return PageFlipEntry(pageIndex, chapterTitle, locator, charOffset, thumbnailPath, updatedAt)
    }

    private fun encodeText(value: String): String =
        if (value.isEmpty()) "" else encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun encodeNullable(value: String?): String =
        if (value == null) NULL_TOKEN else encodeText(value)

    private fun decodeNullable(token: String): String? = when (token) {
        NULL_TOKEN -> null
        "" -> ""
        else -> decodeText(token)
    }

    private fun decodeText(token: String): String? = try {
        if (token.isEmpty()) "" else String(decoder.decode(token), Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
        null
    }
}
