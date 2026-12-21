@file:Suppress("FunctionNaming", "UnusedParameter", "MaxLineLength")

package app.shufang.reader.ui.reader

// Modified by 随身书房 (2026-12-21): M2 清理尾巴 —— 听书提示框不再走 Material 3 AlertDialog/TextButton 或旧玻璃分支，
// 统一改用 mochi-compose MochiDialog（保留阅读纸张配色与对比度自适应）。

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.shufang.reader.tts.TtsListeningPosition
import app.shufang.reader.tts.TtsReaderResumeChoice
import app.shufang.reader.ui.theme.AppColors
import com.kyant.backdrop.Backdrop
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogDefaults

private const val LISTENING_DIALOG_BUTTON_INK_ALPHA = 0.10f

internal fun effectiveListeningResumeChoice(
    remembered: TtsReaderResumeChoice?, hasLivePosition: Boolean, autoPageTurn: Boolean
): TtsReaderResumeChoice? = remembered ?: TtsReaderResumeChoice.LISTENING_POSITION
    .takeIf { hasLivePosition && autoPageTurn }

internal fun shouldOfferListeningResume(
    position: TtsListeningPosition?,
    bookId: String,
    chapterCount: Int,
    readingChapter: Int,
    readingPage: Int,
    visibleStart: Int? = null,
    visibleEnd: Int? = null,
    allowPageFallback: Boolean = true,
    visibleCharacters: List<ReaderVisibleCharacters> = emptyList(),
    visibleChapters: Set<Int> = emptySet()
): Boolean {
    if (position == null || position.bookId != bookId ||
        position.chapterIndex !in 0 until chapterCount
    ) return false
    if (position.chapterIndex in visibleChapters) return false
    if (visibleCharacters.any { it.chapter == position.chapterIndex }) {
        return visibleCharacters.none { it.chapter == position.chapterIndex &&
            position.characterOffset in it.start until it.end }
    }
    if (position.chapterIndex != readingChapter) return true
    if (visibleStart != null && visibleEnd != null && visibleEnd > visibleStart) {
        return position.characterOffset !in visibleStart until visibleEnd
    }
    return !allowPageFallback || position.pageIndex != readingPage
}

/** Wait for the saved reading position to draw before offering a listening jump. */
@Composable
internal fun ObserveListeningResume(
    viewModel: ReaderViewModel,
    ready: Boolean,
    readerActive: Boolean,
    readingChapter: Int,
    readingPage: Int,
    visibleStart: Int? = null,
    visibleEnd: Int? = null,
    allowPageFallback: Boolean = true,
    visibleCharacters: List<ReaderVisibleCharacters> = emptyList(),
    visibleChapters: Set<Int> = emptySet(),
    visibleCharactersState: State<List<ReaderVisibleCharacters>>? = null
) {
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!foreground) viewModel.suspendListeningReader()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            viewModel.suspendListeningReader()
        }
    }
    LaunchedEffect(ready, foreground, readerActive) {
        if (ready && foreground && readerActive) {
            // Read the latest viewport only when this check runs. Observing every
            // scrolled line in composition would recompose the owning reader screen.
            val currentVisibleCharacters = visibleCharactersState?.value ?: visibleCharacters
            viewModel.checkListeningResume(readingChapter, readingPage, visibleStart, visibleEnd,
                allowPageFallback, currentVisibleCharacters, visibleChapters)
        } else if (!readerActive) {
            viewModel.hideListeningReader()
        } else if (!foreground) {
            viewModel.suspendListeningReader()
        }
    }
}

@Composable
internal fun ReaderListeningDialog(
    titleText: String,
    confirmText: String,
    dismissText: String,
    paperColor: Color,
    contentColor: Color,
    eInkMode: Boolean,
    backdrop: Backdrop?,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: @Composable (Color) -> Unit
) {
    val surface = if (eInkMode) Color.White else paperColor.copy(alpha = 1f)
    val ink = listeningDialogContentColor(surface, contentColor, eInkMode)
    val colors = MochiDialogDefaults.colors(
        container = surface,
        title = ink,
        message = ink,
        button = lerp(surface, ink, LISTENING_DIALOG_BUTTON_INK_ALPHA),
        buttonContent = ink,
        primary = ink,
        onPrimary = surface,
        destructive = AppColors.Destructive
    )
    MochiDialog(
        visible = true,
        onDismissRequest = onDismissRequest,
        title = titleText,
        actions = persistentListOf(
            MochiDialogAction(
                label = confirmText,
                role = MochiDialogActionRole.Primary,
                onClick = onConfirm
            ),
            MochiDialogAction(
                label = dismissText,
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            )
        ),
        colors = colors
    ) {
        body(ink)
    }
}

internal fun listeningDialogContentColor(paper: Color, content: Color, eInkMode: Boolean): Color {
    if (eInkMode) return Color.Black
    val contrast = (maxOf(paper.luminance(), content.luminance()) + 0.05f) /
        (minOf(paper.luminance(), content.luminance()) + 0.05f)
    return if (contrast >= 4.5f) content.copy(alpha = 1f)
    else if (paper.luminance() < 0.18f) Color.White else Color.Black
}
