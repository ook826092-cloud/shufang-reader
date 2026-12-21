package app.shufang.reader.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-21): M2-A —— 网页剪藏入库仓库。
// 流程：WebClipperService 抓正文与离线图片 → 写独立临时目录 → 复用 BookImportPipeline 入库为
// MARKDOWN 书籍（保留 YAML frontmatter，assets/ 一并进入 MarkdownSnapshotStore）→ 清理临时目录。

import android.content.Context
import android.net.Uri
import app.shufang.reader.ui.home.BookImportPipeline
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlin.uuid.Uuid
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface WebClipOutcome {
    data class Success(val title: String, val bookId: String?, val imported: Boolean) : WebClipOutcome
    data class Failure(val reason: WebClipFailureReason?, val message: String) : WebClipOutcome
}

@Singleton
class WebClipRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val service: WebClipperService,
    private val importPipeline: BookImportPipeline
) {
    /** 抓取并剪藏一个 http/https 页面，产物直接进入书架供 Markdown 阅读器打开。 */
    suspend fun clipToLibrary(rawUrl: String): WebClipOutcome = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (url.isEmpty()) {
            return@withContext WebClipOutcome.Failure(WebClipFailureReason.INVALID_URL, "网址为空")
        }
        val clipDir = File(context.cacheDir, "webclips/${Uuid.random()}").apply { mkdirs() }
        try {
            val result = service.fetchAndClipAsync(
                url = url,
                outputDirectory = clipDir,
                downloadImagesOffline = true
            )
            when (result) {
                is WebClipResult.Success -> importClippedArticle(result)
                is WebClipResult.Failure -> WebClipOutcome.Failure(
                    reason = result.reason,
                    message = friendlyMessage(result.reason, result.message)
                )
            }
        } finally {
            runCatching { clipDir.deleteRecursively() }
        }
    }

    private suspend fun importClippedArticle(result: WebClipResult.Success): WebClipOutcome {
        val savedFile = result.savedFile
            ?: return WebClipOutcome.Failure(null, "剪藏已完成但没有写入文件")
        val article = result.article
        val heroFile = article.heroLocalAssetPath()
            ?.let { relative -> File(savedFile.parentFile, relative) }
            ?.takeIf { it.isFile }
        val importResult = importPipeline.import(
            context = context,
            documents = listOf(
                BookImportPipeline.Document(
                    uri = Uri.fromFile(savedFile),
                    name = savedFile.name,
                    // 规范化文章 URL 作为稳定去重键：同一网页再次剪藏时命中已有 MARKDOWN 书，
                    // 不再因为 saved_at / 随机临时路径不同而重复入库。
                    sourceDocumentKey = "webclip:" + article.sourceUrl.trim().substringBefore('#'),
                    localFile = savedFile,
                    // 临时剪藏文件在导入后被清理，不保留来源 URI。
                    persistSourceUri = false,
                    titleOverride = article.title,
                    authorOverride = article.author,
                    fallbackCoverPath = heroFile?.absolutePath
                )
            ),
            copyIntoApp = true,
            targetFolderId = null,
            groupByAuthorizedSource = false
        )
        val outcome = importResult.outcomes.firstOrNull()
        return when (outcome?.status) {
            BookImportPipeline.Status.IMPORTED ->
                WebClipOutcome.Success(article.title, outcome.bookId, imported = true)
            BookImportPipeline.Status.DUPLICATE ->
                WebClipOutcome.Success(article.title, outcome.bookId, imported = false)
            BookImportPipeline.Status.UNSUPPORTED ->
                WebClipOutcome.Failure(null, "剪藏产物格式不受支持")
            BookImportPipeline.Status.FAILED ->
                WebClipOutcome.Failure(null, outcome.failureMessage ?: "存入书架失败")
            null -> WebClipOutcome.Failure(null, "存入书架失败")
        }
    }

    private fun friendlyMessage(reason: WebClipFailureReason, detail: String): String = when (reason) {
        WebClipFailureReason.INVALID_URL -> "链接格式不正确"
        WebClipFailureReason.UNSUPPORTED_SCHEME -> "只支持 http/https 网页"
        WebClipFailureReason.BLOCKED_HOST -> "该地址指向内网或本机，已拦截"
        WebClipFailureReason.DNS_FAILURE -> "无法解析该网站域名"
        WebClipFailureReason.TIMEOUT -> "网页响应超时，请稍后重试"
        WebClipFailureReason.NETWORK_ERROR -> "网络连接失败：$detail"
        WebClipFailureReason.HTTP_ERROR -> "网站返回错误：$detail"
        WebClipFailureReason.UNSUPPORTED_CONTENT_TYPE -> "该链接不是网页正文"
        WebClipFailureReason.EMPTY_BODY -> "没有提取到可保存的正文"
        else -> detail.ifBlank { "剪藏失败" }
    }
}
