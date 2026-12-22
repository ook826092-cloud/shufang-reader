package app.shufang.reader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.shufang.reader.ui.layout.currentAdaptiveWindowInfo
import app.shufang.reader.ui.theme.AppColors

/** Widest card on tablets; sheets keep their phone width so their content is not stretched. */
internal val CardSheetMaxWidth = app.shufang.reader.ui.theme.AppPresentation.SheetMaxWidth

/** Tallest card; together with the width cap this keeps cards near square, slightly taller. */
internal val CardSheetMaxHeight = 640.dp

/** Gap between a card and the safe area. Taps there still reach the scrim and dismiss. */
private val CardSheetMargin = 24.dp

/** Tablet windows present bottom sheets as centered floating cards in every theme. */
@Composable
internal fun usesCardSheets(): Boolean = currentAdaptiveWindowInfo().usesCardSheets

/**
 * Card sheet for themes without the in-window liquid glass dialog host: a centered platform
 * dialog sized like hosted cards. ModalBottomSheet would stay pinned to the bottom edge.
 */
@Composable
internal fun CardSheetDialog(
    onDismissRequest: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    content: @Composable BoxScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside,
            securePolicy = properties.securePolicy,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // The window spans the screen width, so taps beside the card arrive here.
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        enabled = properties.dismissOnClickOutside,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onDismissRequest
                    )
            )
            Surface(
                modifier = Modifier
                    .padding(horizontal = CardSheetMargin)
                    .widthIn(max = CardSheetMaxWidth)
                    .heightIn(max = CardSheetMaxHeight)
                    .fillMaxWidth()
                    .then(modifier),
                shape = shape,
                color = AppColors.CardBg,
                contentColor = AppColors.TextPrimary
            ) {
                Box(contentAlignment = Alignment.TopStart, content = content)
            }
        }
    }
}
