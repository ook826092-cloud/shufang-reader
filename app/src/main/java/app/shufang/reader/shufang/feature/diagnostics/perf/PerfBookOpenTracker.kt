package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.domain.model.BookFormat as DomainBookFormat

/** 把阅读器领域层的书籍格式映射为性能监测的格式枚举（不涉及书名等隐私字段）。 */
fun DomainBookFormat.toPerfBookFormat(): BookFormat = when (this) {
    DomainBookFormat.EPUB -> BookFormat.EPUB
    DomainBookFormat.PDF -> BookFormat.PDF
    DomainBookFormat.TXT -> BookFormat.TXT
    DomainBookFormat.MARKDOWN -> BookFormat.MARKDOWN
    DomainBookFormat.MOBI, DomainBookFormat.AZW, DomainBookFormat.AZW3 -> BookFormat.MOBI
    DomainBookFormat.FB2 -> BookFormat.FB2
    DomainBookFormat.CBZ -> BookFormat.CBZ
    DomainBookFormat.DOCX, DomainBookFormat.DOC -> BookFormat.UNKNOWN
}

/**
 * 阅读器开书性能打点接线器：把 ReaderViewModel 的开书 / 解析 / 水合 / 首屏可见节点
 * 写入六维性能监测的 `bookOpen` 记录。
 *
 * - 只传 `bookId`（由 [PerfBookOpenTrace] 哈希为 16 位指纹），绝不传书名；
 * - 总开关关闭时 [PerfBookOpenTrace.start] 返回 null，全程零写入、零缓冲占用。
 */
class PerfBookOpenTracker(
    private val monitorProvider: () -> PerfMonitor?,
    private val nanoClock: () -> Long = { System.nanoTime() }
) {
    private var trace: PerfBookOpenTrace? = null

    val isActive: Boolean get() = trace != null

    /** 开始一次开书打点；重复调用会丢弃上一次尚未完成的打点，避免脏记录。 */
    fun begin(
        format: DomainBookFormat,
        bookId: String,
        webViewState: WebViewState = WebViewState.NONE
    ): Boolean {
        cancel()
        val monitor = monitorProvider() ?: return false
        trace = PerfBookOpenTrace.start(
            monitor = monitor,
            format = format.toPerfBookFormat(),
            webViewState = webViewState,
            bookId = bookId,
            nanoClock = nanoClock
        )
        return trace != null
    }

    fun updateFileSize(fileSizeBytes: Long) {
        trace?.updateFileSizeBytes(fileSizeBytes)
    }

    fun updateWordCount(wordCount: Long) {
        trace?.updateWordCount(wordCount)
    }

    fun updateWebViewState(webViewState: WebViewState) {
        trace?.updateWebViewState(webViewState)
    }

    fun markDiskReadDone() {
        trace?.markDiskReadDone()
    }

    fun markParseDone() {
        trace?.markParseDone()
    }

    fun markHydrateDone() {
        trace?.markHydrateDone()
    }

    /** 首屏内容真正绘制后调用：记录首屏可见耗时并落成一条 bookOpen 记录。 */
    fun finishOnFirstVisible(measuredTotalMs: Long? = null): Boolean {
        val active = trace ?: return false
        trace = null
        return active.markFirstVisibleDone().finish(measuredTotalMs)
    }

    fun cancel() {
        trace = null
    }
}
