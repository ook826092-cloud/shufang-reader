@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 云同步状态面板：MochiSheet + 纯白分组卡 +
// 0.5dp 左缩进细线 + MochiDialog 确认，不再使用 LiquidGlass 旧壳 / GroupedCard。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.data.sync.WebdavLibraryOverview
import app.shufang.reader.data.sync.WebdavSyncStatus
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.home.WebdavOverviewState
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheetDetent
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WebdavSyncStatusSheet(
    viewModel: HomeViewModel,
    onDismiss: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val status by viewModel.webdavSyncStatus.collectAsStateWithLifecycle()
    val config by viewModel.webdavConfig.collectAsStateWithLifecycle(initialValue = null)
    val overview by viewModel.webdavOverview.collectAsStateWithLifecycle()
    val downloadingAll by viewModel.isDownloadingAllCloudBooks.collectAsStateWithLifecycle()
    val enabled = config?.enabled == true
    val supersededCopies by viewModel.supersededCloudCopies.collectAsStateWithLifecycle()
    val library by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmCleanup by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) { if (enabled) viewModel.loadWebdavOverview() }
    LaunchedEffect(enabled, status) { if (enabled && status !is WebdavSyncStatus.Running) viewModel.loadCloudCopyState() }
    DisposableEffect(Unit) { onDispose { viewModel.resetWebdavOverview() } }

    if (confirmCleanup) {
        SupersededCopiesDialog(
            copies = supersededCopies,
            books = library.books + library.hiddenBooks + library.archivedBooks,
            onDismiss = { confirmCleanup = false },
            onConfirm = {
                confirmCleanup = false
                viewModel.cleanUpSupersededCloudCopies()
            }
        )
    }

    BookshelfMochiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.webdav_status_title),
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SyncStatusHero(status, config?.lastSyncTime ?: 0L, enabled)

            if (config != null && !enabled) {
                ShelfGroupCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.webdav_status_disabled_body),
                            color = AppColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        MochiButton(
                            onClick = onOpenSettings,
                            style = MochiButtonStyle.Tonal,
                            minHeight = 44.dp
                        ) {
                            Text(stringResource(R.string.webdav_status_configure), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (enabled) {
                ShelfSectionLabel(stringResource(R.string.webdav_status_books_section))
                when (val state = overview) {
                    WebdavOverviewState.Idle, WebdavOverviewState.Loading -> ShelfGroupCard {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MochiActivityIndicator()
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.webdav_status_overview_loading),
                                color = AppColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                    is WebdavOverviewState.Failed -> ShelfGroupCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.webdav_status_overview_failed, state.message),
                                color = AppColors.Destructive,
                                fontSize = 14.sp
                            )
                            MochiButton(
                                onClick = viewModel::loadWebdavOverview,
                                style = MochiButtonStyle.Tonal,
                                minHeight = 44.dp
                            ) {
                                Text(stringResource(R.string.webdav_status_retry), fontSize = 14.sp)
                            }
                        }
                    }
                    is WebdavOverviewState.Loaded -> BookPlacementCard(state.overview)
                }

                val isRunning = status is WebdavSyncStatus.Running
                MochiButton(
                    onClick = { if (!isRunning) viewModel.syncWebdavNow() },
                    enabled = !isRunning,
                    style = MochiButtonStyle.Filled,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                ) {
                    ControlIcon(
                        imageVector = AppIcons.ArrowsClockwise,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (isRunning) R.string.webdav_syncing else R.string.webdav_sync_now),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            ShelfGroupCard {
                val remoteOnly = (overview as? WebdavOverviewState.Loaded)?.overview?.remoteOnlyBookIds.orEmpty()
                if (enabled && (remoteOnly.isNotEmpty() || downloadingAll)) {
                    ShelfSyncActionRow(
                        title = if (downloadingAll) {
                            stringResource(R.string.webdav_status_downloading_all)
                        } else {
                            stringResource(R.string.webdav_status_download_all, remoteOnly.size)
                        },
                        icon = AppIcons.CloudArrowDown,
                        enabled = !downloadingAll && status !is WebdavSyncStatus.Running,
                        onClick = viewModel::downloadAllCloudBooks
                    )
                    ShelfHairline(startInset = 52.dp)
                }
                if (enabled && supersededCopies.isNotEmpty()) {
                    ShelfSyncActionRow(
                        title = stringResource(R.string.webdav_status_clean_duplicates, supersededCopies.size),
                        icon = AppIcons.Trash,
                        tint = AppColors.Destructive,
                        enabled = status !is WebdavSyncStatus.Running && !library.isBookDeleteInProgress,
                        onClick = { confirmCleanup = true }
                    )
                    ShelfHairline(startInset = 52.dp)
                }
                ShelfSyncActionRow(
                    title = stringResource(R.string.webdav_status_view_logs),
                    icon = AppIcons.FileText,
                    onClick = onOpenLogs
                )
                ShelfHairline(startInset = 52.dp)
                ShelfSyncActionRow(
                    title = stringResource(R.string.title_webdav),
                    icon = AppIcons.Cloud,
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun ShelfSectionLabel(text: String) {
    Text(
        text = text,
        color = AppColors.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun ShelfSyncActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = AppColors.Accent
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) tint else tint.copy(alpha = 0.4f)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary.copy(alpha = 0.55f),
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SupersededCopiesDialog(
    copies: Map<String, String>,
    books: List<Book>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val byId = remember(books) { books.associateBy { it.id } }
    val names = copies.entries.mapNotNull { (copy, owner) ->
        val title = byId[owner]?.title ?: byId[copy]?.title ?: return@mapNotNull null
        "· $title" + byId[copy]?.remoteFileName?.let { "\n   $it" }.orEmpty()
    }.joinToString("\n")
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.webdav_clean_duplicates_title),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.webdav_clean_duplicates_confirm),
                role = MochiDialogActionRole.Destructive,
                onClick = onConfirm
            ),
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            )
        )
    ) {
        Text(
            text = stringResource(R.string.webdav_clean_duplicates_message, copies.size, names),
            color = AppColors.TextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        )
    }
}

@Composable
private fun SyncStatusHero(status: WebdavSyncStatus, lastSyncTime: Long, enabled: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    val lastSync = if (lastSyncTime > 0) {
        stringResource(R.string.webdav_status_last_sync, dateFormat.format(Date(lastSyncTime)))
    } else {
        stringResource(R.string.webdav_status_never_synced)
    }
    val tone: Color
    val icon: ImageVector
    val headline: String
    val detail: String
    when {
        !enabled && status !is WebdavSyncStatus.Running -> {
            tone = AppColors.TextSecondary
            icon = AppIcons.CloudSlash
            headline = stringResource(R.string.webdav_status_disabled_title)
            detail = lastSync
        }
        status is WebdavSyncStatus.Running -> {
            tone = AppColors.Accent
            icon = AppIcons.ArrowsClockwise
            headline = stringResource(webdavPhaseTitle(status.phase))
            detail = status.bookTitle?.let { book ->
                if (status.total > 0) stringResource(R.string.webdav_banner_progress, book, status.done, status.total)
                else book
            } ?: stringResource(R.string.webdav_status_syncing)
        }
        status is WebdavSyncStatus.Failed -> {
            tone = AppColors.Destructive
            icon = AppIcons.Warning
            headline = stringResource(R.string.webdav_status_failed)
            detail = status.message
        }
        status is WebdavSyncStatus.Succeeded -> {
            tone = AppColors.Accent
            icon = AppIcons.CheckCircle
            headline = stringResource(R.string.webdav_status_succeeded)
            detail = lastSync
        }
        else -> {
            tone = AppColors.Accent
            icon = AppIcons.Cloud
            headline = stringResource(R.string.webdav_status_idle)
            detail = lastSync
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape).background(tone.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = tone)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = headline,
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                color = if (status is WebdavSyncStatus.Failed) AppColors.Destructive else AppColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
            if (status is WebdavSyncStatus.Failed && lastSyncTime > 0) {
                Text(text = lastSync, color = AppColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun BookPlacementCard(overview: WebdavLibraryOverview) {
    var showMissingHelp by remember { mutableStateOf(false) }
    ShelfGroupCard {
        PlacementRow(
            title = stringResource(R.string.webdav_status_both),
            icon = AppIcons.CheckCircle,
            iconTint = Color(0xFF34C759),
            value = stringResource(R.string.webdav_status_book_count, overview.both)
        )
        ShelfHairline(startInset = 56.dp)
        PlacementRow(
            title = stringResource(R.string.webdav_status_local_only),
            icon = AppIcons.DeviceMobile,
            iconTint = Color(0xFFFF9F0A),
            value = stringResource(R.string.webdav_status_book_count, overview.localOnly)
        )
        ShelfHairline(startInset = 56.dp)
        PlacementRow(
            title = stringResource(R.string.webdav_status_remote_only),
            icon = AppIcons.Cloud,
            iconTint = AppColors.Accent,
            value = stringResource(R.string.webdav_status_book_count, overview.remoteOnly)
        )
        ShelfHairline(startInset = 56.dp)
        PlacementRow(
            title = stringResource(R.string.webdav_status_missing),
            icon = AppIcons.Warning,
            iconTint = AppColors.Destructive,
            value = stringResource(R.string.webdav_status_book_count, overview.missing),
            trailing = {
                ControlIcon(
                    imageVector = AppIcons.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = AppColors.TextSecondary
                )
            },
            onClick = { showMissingHelp = !showMissingHelp }
        )
        AnimatedVisibility(
            visible = showMissingHelp,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Text(
                text = stringResource(R.string.webdav_status_missing_help),
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun PlacementRow(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    value: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else Modifier
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, color = AppColors.TextSecondary, fontSize = 15.sp, maxLines = 1)
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}
