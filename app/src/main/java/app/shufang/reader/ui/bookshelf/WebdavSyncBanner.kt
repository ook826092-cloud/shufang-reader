@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 云同步浮条：纯白胶囊 + 0.5dp 细线 + 44dp 热区。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.data.sync.WebdavSyncPhase
import app.shufang.reader.data.sync.WebdavSyncStatus
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.delay

private const val SUCCESS_LINGER_MILLIS = 2_200L

@Composable
internal fun WebdavSyncBanner(
    status: WebdavSyncStatus,
    dismissedFailureAt: Long,
    onDismissFailure: (Long) -> Unit,
    onOpenStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var successExpired by remember(status) { mutableStateOf(false) }
    LaunchedEffect(status) {
        if (status is WebdavSyncStatus.Succeeded) {
            val remaining = SUCCESS_LINGER_MILLIS - (System.currentTimeMillis() - status.finishedAt)
            if (remaining > 0) delay(remaining)
            successExpired = true
        }
    }
    val visible = when (status) {
        is WebdavSyncStatus.Running -> true
        is WebdavSyncStatus.Succeeded -> !successExpired
        is WebdavSyncStatus.Failed -> status.finishedAt != dismissedFailureAt
        WebdavSyncStatus.Idle -> false
    }
    var shown by remember { mutableStateOf<WebdavSyncStatus>(WebdavSyncStatus.Idle) }
    if (visible) shown = status
    val motion = LocalMotionEnabled.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (motion) fadeIn() + expandHorizontally(expandFrom = Alignment.End) else fadeIn(),
        exit = if (motion) fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End) else fadeOut()
    ) {
        WebdavSyncCapsule(
            status = shown,
            onClick = onOpenStatus,
            onClose = (shown as? WebdavSyncStatus.Failed)?.let { failed -> { onDismissFailure(failed.finishedAt) } }
        )
    }
}

@Composable
private fun WebdavSyncCapsule(
    status: WebdavSyncStatus,
    onClick: () -> Unit,
    onClose: (() -> Unit)?
) {
    val failed = status is WebdavSyncStatus.Failed
    val tone = if (failed) AppColors.Destructive else AppColors.Accent
    val title: String
    val subtitle: String?
    val icon: ImageVector
    when (status) {
        is WebdavSyncStatus.Running -> {
            title = stringResource(webdavPhaseTitle(status.phase))
            subtitle = status.bookTitle?.let { book ->
                if (status.total > 0) stringResource(R.string.webdav_banner_progress, book, status.done, status.total)
                else book
            }
            icon = when (status.phase) {
                WebdavSyncPhase.UPLOADING_BOOKS, WebdavSyncPhase.COMMIT -> AppIcons.CloudArrowUp
                WebdavSyncPhase.REMOTE_CHANGES, WebdavSyncPhase.MANIFEST -> AppIcons.CloudArrowDown
                else -> AppIcons.Cloud
            }
        }
        is WebdavSyncStatus.Succeeded -> {
            title = stringResource(R.string.webdav_banner_done)
            subtitle = null
            icon = AppIcons.CheckCircle
        }
        is WebdavSyncStatus.Failed -> {
            title = stringResource(R.string.webdav_banner_failed)
            subtitle = stringResource(R.string.webdav_banner_failed_hint)
            icon = AppIcons.Warning
        }
        WebdavSyncStatus.Idle -> {
            title = ""
            subtitle = null
            icon = AppIcons.Cloud
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .wrapContentWidth()
            .heightIn(min = ShelfMinTouchTarget)
            .widthIn(max = 232.dp)
            .shelfPress(interactionSource, pressedScale = 0.97f, label = "syncBannerPress")
            .clip(CircleShape)
            .background(AppColors.CardBg, CircleShape)
            .border(0.5.dp, AppColors.Divider, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(start = 6.dp, end = if (onClose != null) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SyncProgressBadge(status, icon, tone)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false).padding(vertical = 4.dp)) {
            Text(
                text = title,
                color = if (failed) tone else AppColors.TextPrimary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AppColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClose != null) {
            Spacer(Modifier.width(2.dp))
            ShelfCircleButton(
                icon = AppIcons.X,
                contentDescription = stringResource(R.string.webdav_banner_dismiss),
                onClick = onClose,
                size = 44.dp,
                iconSize = 13.dp,
                container = Color.Transparent,
                bordered = false,
                tint = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun SyncProgressBadge(status: WebdavSyncStatus, icon: ImageVector, tone: Color) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(28.dp).background(tone.copy(alpha = 0.12f), CircleShape)
        )
        if (status is WebdavSyncStatus.Running) {
            val fraction = status.fraction
            if (fraction != null) {
                Canvas(Modifier.size(28.dp)) {
                    val stroke = 2.dp.toPx()
                    val inset = stroke / 2f
                    drawArc(
                        color = tone.copy(alpha = 0.2f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    )
                    drawArc(
                        color = tone,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction.coerceIn(0f, 1f),
                        useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    )
                }
            }
        }
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = tone)
    }
}

internal fun webdavPhaseTitle(phase: WebdavSyncPhase): Int = when (phase) {
    WebdavSyncPhase.PREPARING -> R.string.webdav_phase_preparing
    WebdavSyncPhase.MANIFEST -> R.string.webdav_phase_manifest
    WebdavSyncPhase.REMOTE_CHANGES -> R.string.webdav_phase_remote_changes
    WebdavSyncPhase.UPLOADING_BOOKS -> R.string.webdav_phase_uploading_books
    WebdavSyncPhase.BOOK_DATA -> R.string.webdav_phase_book_data
    WebdavSyncPhase.COMMIT -> R.string.webdav_phase_commit
    WebdavSyncPhase.PORTABLE_STATE -> R.string.webdav_phase_portable_state
}
