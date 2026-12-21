@file:Suppress("FunctionNaming", "MagicNumber")

// Created by 随身书房 (2026-12-22): 紧凑自适应高度半弹层 —— 包装 miuix `OverlayBottomSheet`。
// 高度随内容自适应（最高到状态栏下沿），自带拖动把手、跟手拖拽 / 返回键 / 点遮罩关闭，
// 键盘 imePadding 跟随；与 `MochiSheet`（Medium 固定半屏 / Large 整屏）互补，
// 短内容弹层不再强撑整屏留下一大片空白。
// 宿主 `MiuixPopupHost` 由根主题 `EBookReaderTheme` 统一挂载（同时承载 `ShufangMiuixDialog`）。

package app.shufang.reader.shufang.ui.miuix

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.shufang.reader.shufang.design.ShufangTheme
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet

private val COMPACT_SHEET_CORNER_RADIUS = 28.dp
private val COMPACT_SHEET_MAX_WIDTH = 640.dp
private val COMPACT_SHEET_OUTSIDE_MARGIN = DpSize(0.dp, 0.dp)
private val COMPACT_SHEET_INSIDE_MARGIN = DpSize(24.dp, 0.dp)
private const val COMPACT_SHEET_DRAG_HANDLE_ALPHA = 0.3f

/**
 * 紧凑自适应高度半弹层：纯白 / OLED `#1C1C1E` 卡片 + 顶部连续圆角 + 拖动把手。
 *
 * 内容多高就占多高（最高不超过状态栏下沿），弹软键盘时整张卡片随 `imePadding` 抬到键盘上方，
 * 不再出现固定高度 Sheet 把输入框和按钮压没的情况。
 *
 * @param show 是否显示；置为 false 时播放收起动画并卸载。
 * @param onDismissRequest 用户点遮罩、下拉拖走或按返回键时回调，调用方需把 [show] 置 false。
 * @param onDismissFinished 收起动画完全结束、面板卸载后回调（调用方可在这里清理选中态）。
 * @param title 顶部居中标题（不传则只保留拖动把手与操作位）。
 * @param startAction 标题左侧操作位（一般放 44dp 关闭圆钮）。
 * @param endAction 标题右侧操作位。
 * @param backgroundColor 面板底色，默认当前主题卡片色（浅色纯白 / 深色 `#1C1C1E`）。
 */
@Composable
fun ShufangMiuixBottomSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissFinished: (() -> Unit)? = null,
    title: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    backgroundColor: Color? = null,
    content: @Composable () -> Unit
) {
    val colors = ShufangTheme.colors
    ShufangMiuixTheme {
        OverlayBottomSheet(
            show = show,
            modifier = modifier,
            title = title,
            startAction = startAction,
            endAction = endAction,
            backgroundColor = backgroundColor ?: colors.card,
            cornerRadius = COMPACT_SHEET_CORNER_RADIUS,
            sheetMaxWidth = COMPACT_SHEET_MAX_WIDTH,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            outsideMargin = COMPACT_SHEET_OUTSIDE_MARGIN,
            insideMargin = COMPACT_SHEET_INSIDE_MARGIN,
            dragHandleColor = colors.textSecondary.copy(alpha = COMPACT_SHEET_DRAG_HANDLE_ALPHA),
            content = content
        )
    }
}
