@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "MaxLineLength", "CyclomaticComplexMethod")
package app.shufang.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.AppLoadingIndicator
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

/** 阅读器全屏 / 紧凑遮罩里的文字按钮：统一走 MochiButton（Text），44dp 热区。 */
@Composable
private fun EpubOverlayTextButton(
    label: String,
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        style = MochiButtonStyle.Text,
        colors = MochiButtonDefaults.colors(MochiButtonStyle.Text).copy(content = color),
        minHeight = 44.dp,
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) {
        Text(label, color = color, fontSize = AppType.BodySmall)
    }
}

@Composable
internal fun EpubNavigationLoadingOverlay(
    chapterTitle: String,
    stage: EpubNavigationStage,
    backgroundColor: Color,
    contentColor: Color,
    onCancel: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val status = when (stage) {
        EpubNavigationStage.STARTING -> stringResource(R.string.epub_navigation_preparing)
        EpubNavigationStage.LOADING_DOCUMENT -> stringResource(R.string.epub_navigation_loading)
        EpubNavigationStage.CONFIGURING -> stringResource(R.string.epub_navigation_configuring)
        EpubNavigationStage.WAITING_FOR_FRAME,
        EpubNavigationStage.ANIMATING -> stringResource(R.string.epub_navigation_rendering)
    }
    val sizing = if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxSize()
    Box(
        modifier = modifier
            .then(sizing)
            .testTag("epubNavigationLoading")
    ) {
        // 透明屏蔽层位于内容之下：点按钮时命中按钮分支，点其余区域命中屏蔽层并阻断底层翻页。
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Main).changes.forEach {
                                if (!it.isConsumed) it.consume()
                            }
                        }
                    }
                }
        )
        Box(
            modifier = sizing.background(backgroundColor),
            contentAlignment = if (compact) Alignment.CenterStart else Alignment.Center
        ) {
            if (compact) {
                Row(
                    modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppLoadingIndicator(size = 24.dp, background = backgroundColor)
                    Text(status, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), color = contentColor)
                    EpubOverlayTextButton(
                        label = stringResource(R.string.cancel),
                        onClick = onCancel,
                        color = contentColor
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AppLoadingIndicator(size = 40.dp, background = backgroundColor)
                    Text(
                        text = chapterTitle,
                        modifier = Modifier.padding(top = 24.dp),
                        color = contentColor,
                        fontSize = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = status,
                        modifier = Modifier.padding(top = 8.dp),
                        color = contentColor.copy(alpha = 0.72f),
                        fontSize = AppType.BodySmall
                    )
                    EpubOverlayTextButton(
                        label = stringResource(R.string.cancel),
                        onClick = onCancel,
                        color = contentColor,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun EpubNavigationFailureBar(
    reason: EpubNavigationFailureReason,
    backgroundColor: Color,
    contentColor: Color,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onSwitchLayout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val message = when (reason) {
        EpubNavigationFailureReason.TIMEOUT -> stringResource(R.string.epub_navigation_timeout)
        else -> stringResource(R.string.epub_navigation_failed)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(backgroundColor)
            .testTag("epubNavigationFailure")
    ) {
        Column(
            modifier = Modifier
                .background(backgroundColor)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = message,
                color = contentColor,
                fontSize = AppType.BodySmall
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                EpubOverlayTextButton(
                    label = stringResource(R.string.retry),
                    onClick = onRetry,
                    color = contentColor
                )
                EpubOverlayTextButton(
                    label = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    color = contentColor.copy(alpha = 0.78f)
                )
                EpubOverlayTextButton(
                    label = stringResource(R.string.epub_switch_reader_layout),
                    onClick = onSwitchLayout,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
internal fun EpubRenderFailureOverlay(
    failure: EpubRenderFailure,
    backgroundColor: Color,
    contentColor: Color,
    onRetry: () -> Unit,
    onSwitchLayout: () -> Unit,
    onClose: () -> Unit
) {
    val message = when (failure.reason) {
        EpubInitialLoadFailureReason.PAGE_READY_TIMEOUT -> R.string.epub_load_timeout_kept
        EpubInitialLoadFailureReason.RENDERER_GONE -> R.string.epub_renderer_stopped_kept
        EpubInitialLoadFailureReason.READER_SCRIPT_MISSING -> R.string.epub_script_missing_kept
        EpubInitialLoadFailureReason.SCRIPT_EXECUTION_ERROR -> R.string.epub_script_error_kept
        else -> R.string.epub_document_error_kept
    }
    Box(Modifier.fillMaxSize().background(backgroundColor).testTag("epubRenderFailure")) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(message), color = contentColor, textAlign = TextAlign.Center)
            EpubOverlayTextButton(
                label = stringResource(R.string.retry),
                onClick = onRetry,
                color = contentColor
            )
            EpubOverlayTextButton(
                label = stringResource(R.string.epub_switch_reader_layout),
                onClick = onSwitchLayout,
                color = contentColor
            )
            EpubOverlayTextButton(
                label = stringResource(R.string.epub_close_book),
                onClick = onClose,
                color = contentColor
            )
        }
    }
}
