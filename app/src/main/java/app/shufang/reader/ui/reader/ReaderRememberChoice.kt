package app.shufang.reader.ui.reader

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiCheckboxDefaults

@Composable
internal fun ReaderRememberChoice(
    checked: Boolean,
    ink: Color,
    paper: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiCheckbox(
            checked = checked,
            onCheckedChange = null,
            colors = MochiCheckboxDefaults.colors(
                checked = ink,
                checkmark = paper,
                ring = ink.copy(alpha = 0.45f)
            )
        )
        Text(stringResource(R.string.tts_start_remember_choice), color = ink,
            modifier = Modifier.padding(start = 12.dp))
    }
}
