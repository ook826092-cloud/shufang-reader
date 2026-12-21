@file:Suppress("MagicNumber", "ReturnCount", "SwallowedException", "MaxLineLength", "NestedBlockDepth")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— 轻量 WebP 缩略图磁盘 LRU 缓存。

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 磁盘缩略图缓存（纯 Kotlin，线程安全，可直接在 JVM 单测）：
 * - 目录：`<rootDir>/thumbs/<bookToken>/<styleToken>/<pageIndex>.webp`，天然按 `(bookId, styleHash)` 隔离；
 * - 容量上限 [maxDiskBytes]（默认 24 MB），超限时按 LRU 删除最久未访问的缩略图；
 * - 单张体积超过上限时直接拒收，不挤爆现有缓存；
 * - 访问命中会刷新 LRU 顺序与文件 mtime（跨重启近似 LRU）。
 */
class PageFlipThumbnailStore(
    rootDir: File,
    private val maxDiskBytes: Long = DEFAULT_MAX_DISK_BYTES,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val DEFAULT_MAX_DISK_BYTES: Long = 24L * 1024L * 1024L
        const val THUMBS_DIR_NAME: String = "thumbs"
        const val THUMB_SUFFIX: String = ".webp"
    }

    private val thumbsDir = File(rootDir, THUMBS_DIR_NAME)
    private val lock = Any()
    private val order = LinkedHashMap<String, Long>(16, 0.75f, true) // absolutePath -> sizeBytes（访问顺序）
    private var loaded = false
    private var totalBytes = 0L

    @Volatile
    var lastError: String? = null
        private set

    val diskBytes: Long
        get() = synchronized(lock) {
            ensureLoadedLocked()
            totalBytes
        }

    val fileCount: Int
        get() = synchronized(lock) {
            ensureLoadedLocked()
            order.size
        }

    /** 写入（或覆盖）某页的 WebP 字节；成功返回绝对路径，被拒收或失败返回 null。 */
    fun put(key: PageFlipKey, pageIndex: Int, webpBytes: ByteArray): String? = synchronized(lock) {
        if (pageIndex < 0 || webpBytes.isEmpty()) return@synchronized null
        val size = webpBytes.size.toLong()
        if (size > maxDiskBytes) return@synchronized null
        ensureLoadedLocked()
        val target = thumbnailFile(key, pageIndex)
        if (!writeBytesLocked(target, webpBytes)) return@synchronized null
        val path = target.absolutePath
        val previous = order.remove(path)
        if (previous != null) totalBytes -= previous
        order[path] = size
        totalBytes += size
        target.setLastModified(clock())
        evictToQuotaLocked()
        if (target.isFile && target.length() > 0L) path else null
    }

    /** 查找某页缩略图；命中时刷新 LRU 并返回绝对路径，缺失 / 空文件返回 null。 */
    fun find(key: PageFlipKey, pageIndex: Int): String? = synchronized(lock) {
        if (pageIndex < 0) return@synchronized null
        ensureLoadedLocked()
        val file = thumbnailFile(key, pageIndex)
        val path = file.absolutePath
        if (!file.isFile || file.length() <= 0L) {
            if (file.exists() && !file.delete()) lastError = "delete invalid thumbnail failed: ${file.name}"
            val stale = order.remove(path)
            if (stale != null) totalBytes -= stale
            return@synchronized null
        }
        val size = file.length()
        val previous = order.remove(path)
        if (previous != null) totalBytes -= previous
        order[path] = size
        totalBytes += size
        file.setLastModified(clock())
        path
    }

    fun remove(key: PageFlipKey, pageIndex: Int): Boolean = synchronized(lock) {
        val file = thumbnailFile(key, pageIndex)
        val path = file.absolutePath
        val previous = order.remove(path)
        if (previous != null) totalBytes -= previous
        if (file.exists() && !file.delete()) {
            lastError = "delete thumbnail failed: ${file.name}"
            false
        } else {
            !file.exists()
        }
    }

    /** 删除同一本书除 [keepStyleHash] 之外的全部旧样式缩略图目录。返回删除的文件数。 */
    fun invalidateOtherStyles(bookId: String, keepStyleHash: String): Int = synchronized(lock) {
        ensureLoadedLocked()
        val bookDir = File(thumbsDir, bookToken(bookId))
        val keepDirName = styleToken(keepStyleHash)
        val dirs = bookDir.listFiles { file -> file.isDirectory && file.name != keepDirName }
            ?: return@synchronized 0
        removeStyleDirsLocked(dirs)
    }

    /** 删除整本书的全部缩略图（例如书被删除）。返回删除的文件数。 */
    fun deleteBook(bookId: String): Int = synchronized(lock) {
        ensureLoadedLocked()
        val bookDir = File(thumbsDir, bookToken(bookId))
        val dirs = bookDir.listFiles { file -> file.isDirectory } ?: return@synchronized 0
        val removed = removeStyleDirsLocked(dirs)
        bookDir.delete()
        removed
    }

    /** 清空全部缩略图。返回删除的文件数。 */
    fun clear(): Int = synchronized(lock) {
        ensureLoadedLocked()
        val bookDirs = thumbsDir.listFiles { file -> file.isDirectory } ?: return@synchronized 0
        var removed = 0
        for (bookDir in bookDirs) {
            val styleDirs = bookDir.listFiles { file -> file.isDirectory }
            if (styleDirs != null) removed += removeStyleDirsLocked(styleDirs)
            bookDir.delete()
        }
        removed
    }

    private fun removeStyleDirsLocked(dirs: Array<File>): Int {
        var removed = 0
        for (dir in dirs) {
            val files = dir.listFiles()
            if (files != null) {
                for (file in files) {
                    if (!file.isFile) continue
                    val path = file.absolutePath
                    val size = order.remove(path)
                    if (size != null) totalBytes -= size
                    if (file.delete()) removed += 1 else lastError = "delete thumbnail failed: ${file.name}"
                }
            }
            dir.delete()
        }
        return removed
    }

    private fun writeBytesLocked(target: File, webpBytes: ByteArray): Boolean {
        val parent = target.parentFile
        if (parent == null) {
            lastError = "write thumbnail failed: target has no parent directory"
            return false
        }
        val temp = File(parent, target.name + ".tmp")
        try {
            if (!parent.exists() && !parent.mkdirs()) {
                throw IOException("cannot create directory ${parent.absolutePath}")
            }
            FileOutputStream(temp, false).use { output ->
                output.write(webpBytes)
                output.flush()
            }
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (e: IOException) {
                if (!temp.renameTo(target)) throw e
            }
            return true
        } catch (e: IOException) {
            lastError = "write thumbnail failed: ${e.javaClass.simpleName}: ${e.message}"
            temp.delete()
            return false
        } catch (e: SecurityException) {
            lastError = "write thumbnail failed: ${e.javaClass.simpleName}: ${e.message}"
            temp.delete()
            return false
        }
    }

    private fun thumbnailFile(key: PageFlipKey, pageIndex: Int): File =
        File(File(File(thumbsDir, bookToken(key.bookId)), styleToken(key.styleHash)), "$pageIndex$THUMB_SUFFIX")

    private fun ensureLoadedLocked() {
        if (loaded) return
        order.clear()
        totalBytes = 0L
        if (thumbsDir.isDirectory) {
            val files = thumbsDir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(THUMB_SUFFIX) }
                .map { it to it.lastModified() }
                .sortedBy { it.second }
                .toList()
            for ((file, _) in files) {
                val size = file.length()
                if (size <= 0L) continue
                order[file.absolutePath] = size
                totalBytes += size
            }
        }
        loaded = true
    }

    private fun evictToQuotaLocked() {
        var guard = order.size + 8
        while (totalBytes > maxDiskBytes && order.isNotEmpty() && guard-- > 0) {
            val eldestPath = order.keys.iterator().next()
            val eldestSize = order.remove(eldestPath) ?: break
            totalBytes -= eldestSize
            val file = File(eldestPath)
            if (file.exists() && !file.delete()) lastError = "evict thumbnail failed: ${file.name}"
        }
    }
}
