@file:Suppress("MagicNumber", "ReturnCount", "MaxLineLength", "SwallowedException")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— 阅读器翻页快照写入入口 + 异步 WebP 抓图 / 失效逻辑。

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 单页缩略图抓取提供器：由阅读器在后台线程调用，从唯一的页面渲染视图生成一张位图后立刻返回。
 * 调用方保证同一时刻只有一个渲染实例；[PageFlipSnapshotRecorder] 内部再用互斥锁串行化抓图。
 */
fun interface PageFlipThumbnailProvider {
    suspend fun capture(): Bitmap?
}

/**
 * 阅读器翻页停稳后的「1 行接入」入口。
 *
 * 示例（后续接进 ReaderScreen）：
 * ```
 * pageFlipRecorder.onPageSettled(key, PageFlipPage(pageIndex, chapterTitle, locator, charOffset, totalPages))
 * ```
 * - 只提交当前这一页的轻量元数据，不持有 WebView / 不排队多页渲染；
 * - 重复翻页时只保留最新一次请求（conflated），后台串行抓图 + 落盘 WebP，绝不同时挂多个 WebView；
 * - `styleHash` 变化时自动清理同一本书旧样式的索引与缩略图。
 */
interface PageFlipSnapshotRecorder {
    fun onPageSettled(key: PageFlipKey, page: PageFlipPage, capture: PageFlipThumbnailProvider? = null)
    fun invalidateOtherStyles(bookId: String, keepStyleHash: String)
    fun clearBook(bookId: String)
}

/**
 * Page Flip 数据门面：索引 [PageFlipIndexStore] + 缩略图磁盘 LRU [PageFlipThumbnailStore] + 单条 conflated 抓图队列。
 */
class PageFlipRepository(
    rootDir: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val indexStore: PageFlipIndexStore = PageFlipIndexStore(rootDir, clock),
    private val thumbnailStore: PageFlipThumbnailStore = PageFlipThumbnailStore(rootDir, clock = clock)
) : PageFlipSnapshotRecorder {

    private data class RecordRequest(
        val key: PageFlipKey,
        val page: PageFlipPage,
        val capture: PageFlipThumbnailProvider?
    )

    private val captureMutex = Mutex()
    private val requests = Channel<RecordRequest>(Channel.CONFLATED)
    private val lastStyleByBook = HashMap<String, String>()
    private val worker: Job = scope.launch {
        for (request in requests) {
            captureMutex.withLock { recordLocked(request.key, request.page, request.capture) }
        }
    }

    // ─── 阅读器入口 ───

    override fun onPageSettled(key: PageFlipKey, page: PageFlipPage, capture: PageFlipThumbnailProvider?) {
        requests.trySend(RecordRequest(key, page, capture))
    }

    /** 挂起写入（单测 / 已有后台协程的调用方可直接用；内部与 [onPageSettled] 共用串行锁）。 */
    suspend fun recordPage(key: PageFlipKey, page: PageFlipPage, capture: PageFlipThumbnailProvider? = null) {
        captureMutex.withLock { recordLocked(key, page, capture) }
    }

    fun snapshot(key: PageFlipKey): PageFlipSnapshot = indexStore.snapshot(key)

    fun entries(key: PageFlipKey): List<PageFlipEntry> = indexStore.entries(key)

    fun thumbnailPath(key: PageFlipKey, pageIndex: Int): String? = thumbnailStore.find(key, pageIndex)

    override fun invalidateOtherStyles(bookId: String, keepStyleHash: String) {
        synchronized(lastStyleByBook) { lastStyleByBook[bookId] = keepStyleHash }
        indexStore.invalidateOtherStyles(bookId, keepStyleHash)
        thumbnailStore.invalidateOtherStyles(bookId, keepStyleHash)
    }

    override fun clearBook(bookId: String) {
        synchronized(lastStyleByBook) { lastStyleByBook.remove(bookId) }
        indexStore.deleteBook(bookId)
        thumbnailStore.deleteBook(bookId)
    }

    /** 停止后台快照协程（退出阅读器 / 单测收尾）。 */
    fun close() {
        requests.close()
        worker.cancel()
    }

    private suspend fun recordLocked(key: PageFlipKey, page: PageFlipPage, capture: PageFlipThumbnailProvider?) {
        if (page.pageIndex < 0) return
        pruneStaleStylesLocked(key)
        val existing = indexStore.entry(key, page.pageIndex)
        val freshThumbnail = captureThumbnail(key, page.pageIndex, capture)
        val entry = PageFlipEntry(
            pageIndex = page.pageIndex,
            chapterTitle = page.chapterTitle.ifBlank { existing?.chapterTitle.orEmpty() },
            locator = page.locator ?: existing?.locator,
            charOffset = page.charOffset,
            thumbnailPath = freshThumbnail ?: existing?.thumbnailPath,
            updatedAt = clock()
        )
        indexStore.upsertEntry(key, entry, page.totalPages)
    }

    private fun pruneStaleStylesLocked(key: PageFlipKey) {
        val previous = synchronized(lastStyleByBook) {
            lastStyleByBook.put(key.bookId, key.styleHash)
        }
        if (previous != key.styleHash) {
            indexStore.invalidateOtherStyles(key.bookId, key.styleHash)
            thumbnailStore.invalidateOtherStyles(key.bookId, key.styleHash)
        }
    }

    private suspend fun captureThumbnail(
        key: PageFlipKey,
        pageIndex: Int,
        provider: PageFlipThumbnailProvider?
    ): String? {
        if (provider == null) return null
        val bitmap = try {
            provider.capture()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (bitmap == null) return null
        val bytes = withContext(Dispatchers.Default) { encodeThumbnail(bitmap) } ?: return null
        return withContext(Dispatchers.IO) { thumbnailStore.put(key, pageIndex, bytes) }
    }

    companion object {
        const val PAGE_FLIP_DIR_NAME: String = "pageflip"
        const val THUMBNAIL_QUALITY: Int = 78
        const val THUMBNAIL_MAX_WIDTH_PX: Int = 320
        const val THUMBNAIL_MAX_HEIGHT_PX: Int = 460

        /** 应用私有目录根：`filesDir/pageflip`（索引 + WebP 缩略图，随卸载清除）。 */
        fun defaultRoot(context: Context): File =
            File(context.applicationContext.filesDir, PAGE_FLIP_DIR_NAME)

        /** 把整屏位图等比缩到轻量缩略图并压成 WebP（约 10–20 KB）。 */
        fun encodeThumbnail(bitmap: Bitmap, quality: Int = THUMBNAIL_QUALITY): ByteArray? {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return null
            val scale = minOf(
                THUMBNAIL_MAX_WIDTH_PX.toFloat() / width.toFloat(),
                THUMBNAIL_MAX_HEIGHT_PX.toFloat() / height.toFloat(),
                1f
            )
            val scaled = if (scale < 1f) {
                bitmap.scale(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            } else {
                bitmap
            }
            return try {
                val output = ByteArrayOutputStream()
                val ok = scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality.coerceIn(0, 100), output)
                if (ok && output.size() > 0) output.toByteArray() else null
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        }
    }
}

/** 进程级共享入口（首次访问时初始化，后台抓图串行协程随进程存活）。 */
object PageFlip {
    @Volatile
    private var shared: PageFlipRepository? = null
    private var sharedRoot: String? = null

    fun repository(context: Context): PageFlipRepository {
        val root = PageFlipRepository.defaultRoot(context)
        val rootPath = root.absolutePath
        shared?.takeIf { sharedRoot == rootPath }?.let { return it }
        return synchronized(this) {
            shared?.takeIf { sharedRoot == rootPath } ?: PageFlipRepository(root).also {
                shared = it
                sharedRoot = rootPath
            }
        }
    }
}
