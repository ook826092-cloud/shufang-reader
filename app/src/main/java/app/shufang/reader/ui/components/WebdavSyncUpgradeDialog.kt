@file:Suppress("FunctionNaming")

package app.shufang.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.shufang.reader.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

@Composable
fun WebdavSyncUpgradeDialog(onOpenSync: () -> Unit, onDismiss: () -> Unit) {
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.webdav_identity_upgrade_title),
        message = stringResource(R.string.webdav_identity_upgrade_message),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.webdav_identity_upgrade_open),
                role = MochiDialogActionRole.Primary,
                onClick = onOpenSync
            ),
            MochiDialogAction(
                label = stringResource(R.string.webdav_identity_upgrade_later),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            )
        )
    )
}
