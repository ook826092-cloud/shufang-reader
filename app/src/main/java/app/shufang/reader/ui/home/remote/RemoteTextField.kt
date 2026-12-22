@file:Suppress("FunctionNaming")

package app.shufang.reader.ui.home.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiTextField

/**
 * Form input in the shufang settings style: a small label above a mochi-compose [MochiTextField]
 * (filled iOS 26 field, built-in password eye when [secure], supporting / error text below).
 */
@Composable
internal fun RemoteTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    secure: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = AppColors.TextSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium
        )
        MochiTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = placeholder.orEmpty(),
            singleLine = true,
            secure = secure,
            error = if (isError) supportingText else null,
            supportingText = if (isError) null else supportingText,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = false
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { if (onImeAction != null) onImeAction() else focusManager.clearFocus() }
            )
        )
    }
}
