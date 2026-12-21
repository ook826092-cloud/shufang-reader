package app.shufang.reader.shufang.feature.markdowneditor

/** 编辑 Markdown 的落地方式：可写源就地保存，否则基于当前快照「编辑后另存」，都不可用则隐藏。 */
enum class MarkdownEditMode { IN_PLACE, SAVE_AS_COPY, UNAVAILABLE }

/**
 * Markdown 编辑入口的纯逻辑判定（零 Android 依赖，供 JVM 单测锁定）：
 * - 只有 `.md` 书且已下载到本地时，才在长按菜单 / 书内提供「编辑 Markdown」；
 * - 源 URI 持久化可写 → 直接就地保存回原文件；
 * - 否则只要本地快照可读 → 载入编辑器编辑后另存 `.md`。
 */
object MarkdownEditEntryPolicy {
    fun isMarkdownFormat(formatName: String?): Boolean =
        formatName.equals("MARKDOWN", ignoreCase = true)

    /** 云端占位（尚未下载到本地）的 `.md` 书没有快照可编辑，不露出入口。 */
    fun canEdit(formatName: String?, isCloudOnly: Boolean): Boolean =
        isMarkdownFormat(formatName) && !isCloudOnly

    fun resolveMode(sourceWritable: Boolean, snapshotReadable: Boolean): MarkdownEditMode = when {
        sourceWritable -> MarkdownEditMode.IN_PLACE
        snapshotReadable -> MarkdownEditMode.SAVE_AS_COPY
        else -> MarkdownEditMode.UNAVAILABLE
    }
}
