package app.shufang.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.shape.MochiRoundedRectangle

@Composable
fun PolicyUpdateDialog(
    hasTermsUpdate: Boolean,
    termsVersion: Int,
    hasPrivacyUpdate: Boolean,
    privacyVersion: Int,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onViewTerms: () -> Unit,
    onViewPrivacy: () -> Unit
) {
    val title = when {
        hasTermsUpdate && hasPrivacyUpdate -> stringResource(R.string.policy_update_both_title)
        hasTermsUpdate -> stringResource(R.string.policy_update_terms_title)
        else -> stringResource(R.string.policy_update_privacy_title)
    }
    MochiDialog(
        visible = true,
        onDismissRequest = { },
        title = title,
        message = stringResource(R.string.policy_update_prompt),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.policy_update_accept),
                role = MochiDialogActionRole.Primary,
                onClick = onAccept
            ),
            MochiDialogAction(
                label = stringResource(R.string.policy_update_decline),
                role = MochiDialogActionRole.Cancel,
                onClick = onDecline
            )
        ),
        dismissOnOutsideTap = false,
        dismissOnBack = false
    ) {
        if (hasTermsUpdate) {
            PolicyUpdateItem(
                title = stringResource(R.string.terms_of_service),
                version = termsVersion,
                subtitle = stringResource(R.string.policy_update_terms_subtitle),
                icon = AppIcons.FileText,
                onClick = onViewTerms
            )
        }
        if (hasPrivacyUpdate) {
            PolicyUpdateItem(
                title = stringResource(R.string.privacy_policy),
                version = privacyVersion,
                subtitle = stringResource(R.string.policy_update_privacy_subtitle),
                icon = AppIcons.ShieldCheck,
                onClick = onViewPrivacy
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun PolicyUpdateItem(
    title: String,
    version: Int,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val shape = MochiRoundedRectangle(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.BgGray.copy(alpha = 0.72f), shape)
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(AppColors.Accent.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = AppColors.Accent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "v$version",
                    modifier = Modifier
                        .background(AppColors.Accent.copy(alpha = 0.12f), MochiRoundedRectangle(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    fontSize = AppType.Caption2,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.Accent
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = directionalIcon(AppIcons.ArrowRight, AppIcons.ArrowLeft),
            contentDescription = stringResource(R.string.policy_update_view_content),
            modifier = Modifier.size(18.dp),
            tint = AppColors.TextSecondary
        )
    }
}
