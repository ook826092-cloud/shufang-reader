@file:Suppress("MagicNumber", "FunctionNaming")

package app.shufang.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.pdfconversion.PdfConversionContract
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ui.feice.mochi.shape.MochiRoundedRectangle

/**
 * One-tap return from a reflowed PDF book back to the original PDF view. Rendered only while the
 * reader menu is visible so it never covers the page while reading.
 */
@Composable
internal fun PdfReflowReturnHost(
    bookId: String,
    viewModel: ReaderViewModel,
    onOpenBook: (String) -> Unit
) {
    val sourceBookId = remember(bookId) { PdfConversionContract.sourcePdfBookId(bookId) }
    if (sourceBookId != null) {
        val menuVisible by remember(viewModel) {
            viewModel.uiState.map { it.isMenuVisible }.distinctUntilChanged()
        }.collectAsState(initial = false)
        PdfReflowReturnChip(visible = menuVisible, onReturnToPdf = { onOpenBook(sourceBookId) })
    }
}

@Composable
internal fun PdfReflowReturnChip(
    visible: Boolean,
    onReturnToPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(120)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val container = AppColors.CardBg.copy(alpha = 0.94f)
            val content = AppColors.TextPrimary
            ReaderChromeCapsule(
                container = container,
                contentColor = content,
                modifier = Modifier.heightIn(min = ReaderChromeTokens.TouchTarget),
                shape = MochiRoundedRectangle(ReaderChromeTokens.CapsuleCorner),
                onClick = onReturnToPdf,
                contentDescription = stringResource(R.string.pdf_reflow_return_to_original_desc)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.pdf_reflow_return_to_original),
                        fontSize = AppType.Subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = content,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
