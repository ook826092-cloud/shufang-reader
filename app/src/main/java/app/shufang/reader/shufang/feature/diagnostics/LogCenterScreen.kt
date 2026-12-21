@file:Suppress("MaxLineLength", "LongMethod", "FunctionNaming")
package app.shufang.reader.shufang.feature.diagnostics

import app.shufang.reader.ui.components.AppToastBus

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfMonitorController
import app.shufang.reader.shufang.feature.diagnostics.perf.ShufangPerfMonitor
import java.io.File

/** 日志中心分段（名称走资源，随语言切换）。 */
enum class LogCenterTab(@androidx.annotation.StringRes val labelRes: Int) {
    REQUESTS(app.shufang.reader.R.string.log_tab_requests),
    ERRORS(app.shufang.reader.R.string.log_tab_errors)
}

/**
 * 日志中心页面（绑定 [LogCenterController] 的即用入口）。
 * 顶部「日志」+ 刷新/设置；分段「请求日志 / 应用报错」；设置走顶圆底方的 MochiSheet 风格底栏。
 */
@Composable
fun LogCenterScreen(
    controller: LogCenterController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    palette: LogCenterPalette = rememberLogCenterPalette()
) {
    val context = LocalContext.current
    val state = controller.state
    val exportFailedLabel = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.log_export_failed)
    val perfController = remember(context.applicationContext) {
        ShufangPerfMonitor.getOrInit(context.applicationContext, app.shufang.reader.BuildConfig.VERSION_NAME)
    }
    LogCenterScreen(
        state = state,
        onBack = onBack,
        onRefresh = controller::refresh,
        onToggleEnabled = controller::setEnabled,
        onToggleOmitLargePayloads = controller::setOmitLargePayloads,
        onRetentionDaysChange = controller::setRetentionDays,
        onMaxSizeMbChange = controller::setMaxSizeMb,
        onExport = { format ->
            val redact = controller.state.settings.exportRedact
            controller.exportAsync(format, redact = redact) { file ->
                if (file != null) {
                    shareLogFile(context, file, format)
                } else {
                    AppToastBus.show(exportFailedLabel)
                }
            }
        },
        onClearAll = controller::clearAll,
        onToggleExportRedact = controller::setExportRedact,
        modifier = modifier,
        palette = palette,
        perfController = perfController
    )
}

/**
 * 无状态页面（便于预览/UI 测试/复用）：
 * 只读 [state]，所有动作通过回调抛出。
 */
@Composable
fun LogCenterScreen(
    state: LogCenterUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleOmitLargePayloads: (Boolean) -> Unit,
    onRetentionDaysChange: (Int?) -> Unit,
    onMaxSizeMbChange: (Int?) -> Unit,
    onExport: (LogExportFormat) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleExportRedact: (Boolean) -> Unit = {},
    palette: LogCenterPalette = rememberLogCenterPalette(),
    perfController: PerfMonitorController? = null
) {
    var selectedTab by rememberSaveable { mutableStateOf(LogCenterTab.REQUESTS) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClearOpen by rememberSaveable { mutableStateOf(false) }
    var expandedRequestId by remember { mutableStateOf<String?>(null) }
    var expandedErrorId by remember { mutableStateOf<String?>(null) }
    var showSensitiveRaw by rememberSaveable { mutableStateOf(false) }
    var pendingUnredactedFormat by remember { mutableStateOf<LogExportFormat?>(null) }

    Box(modifier = modifier.fillMaxSize().background(palette.canvas)) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            LogTopBar(
                palette = palette,
                isLoading = state.isLoading,
                onBack = onBack,
                onRefresh = onRefresh,
                onOpenSettings = { settingsOpen = true }
            )
            SegmentedTabs(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                palette = palette,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            SummaryCard(
                stats = state.stats,
                palette = palette,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            if (!state.settings.policy.enabled) {
                DisabledBanner(
                    palette = palette,
                    onOpenSettings = { settingsOpen = true },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            SensitiveRawToggleCard(
                showRaw = showSensitiveRaw,
                onToggle = { showSensitiveRaw = it },
                palette = palette,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            when (selectedTab) {
                LogCenterTab.REQUESTS -> RequestLogList(
                    requests = state.requests,
                    enabled = state.settings.policy.enabled,
                    expandedId = expandedRequestId,
                    onToggleExpand = { id ->
                        expandedRequestId = if (expandedRequestId == id) null else id
                    },
                    showRaw = showSensitiveRaw,
                    palette = palette,
                    modifier = Modifier.fillMaxSize()
                )
                LogCenterTab.ERRORS -> ErrorLogList(
                    errors = state.errors,
                    enabled = state.settings.policy.enabled,
                    expandedId = expandedErrorId,
                    onToggleExpand = { id ->
                        expandedErrorId = if (expandedErrorId == id) null else id
                    },
                    showRaw = showSensitiveRaw,
                    palette = palette,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 顶圆底方 MochiSheet：「日志设置」
        AnimatedVisibility(
            visible = settingsOpen,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 3 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 },
            modifier = Modifier.zIndex(2f)
        ) {
            MochiLogSettingsSheet(
                settings = state.settings,
                onDismiss = { settingsOpen = false },
                onToggleEnabled = onToggleEnabled,
                onToggleOmitLargePayloads = onToggleOmitLargePayloads,
                onToggleExportRedact = onToggleExportRedact,
                onRetentionDaysChange = onRetentionDaysChange,
                onMaxSizeMbChange = onMaxSizeMbChange,
                onExportClick = { format ->
                    if (state.settings.exportRedact) {
                        onExport(format)
                    } else {
                        pendingUnredactedFormat = format
                    }
                },
                onRequestClear = { confirmClearOpen = true },
                palette = palette,
                perfController = perfController
            )
        }

        if (confirmClearOpen) {
            ConfirmClearDialog(
                onDismiss = { confirmClearOpen = false },
                onConfirm = {
                    confirmClearOpen = false
                    settingsOpen = false
                    onClearAll()
                },
                palette = palette,
                modifier = Modifier.zIndex(3f)
            )
        }

        val pendingFormat = pendingUnredactedFormat
        if (pendingFormat != null) {
            ConfirmUnredactedExportDialog(
                format = pendingFormat,
                onDismiss = { pendingUnredactedFormat = null },
                onConfirm = {
                    pendingUnredactedFormat = null
                    onExport(pendingFormat)
                },
                palette = palette,
                modifier = Modifier.zIndex(4f)
            )
        }
    }
}

// ─── 顶部栏 ───

@Composable
private fun LogTopBar(
    palette: LogCenterPalette,
    isLoading: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconCircleButton(
            contentDescription = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.reader_back),
            onClick = onBack,
            palette = palette
        ) {
            ChevronLeftIcon(tint = palette.textPrimary)
        }
        Text(
            text = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.log_center_title),
            color = palette.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        Spacer(modifier = Modifier.weight(1f))
        IconCircleButton(
            contentDescription = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.log_refresh),
            onClick = onRefresh,
            palette = palette
        ) {
            RefreshIcon(tint = if (isLoading) palette.textSecondary else palette.textPrimary)
        }
        IconCircleButton(
            contentDescription = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.log_settings_title),
            onClick = onOpenSettings,
            palette = palette
        ) {
            SlidersIcon(tint = palette.textPrimary)
        }
    }
}

private fun shareLogFile(context: Context, file: File, format: LogExportFormat) {
    val appContext = context.applicationContext
    try {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, appContext.getString(app.shufang.reader.R.string.log_share_subject, format.displayName))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(appContext.contentResolver, "shufang-log", uri)
        }
        context.startActivity(Intent.createChooser(sendIntent, context.getString(app.shufang.reader.R.string.log_share_chooser, format.displayName)))
    } catch (e: IllegalArgumentException) {
        AppToastBus.show(appContext.getString(app.shufang.reader.R.string.log_share_failed, e.message ?: "FileProvider"), long = true)
    } catch (e: ActivityNotFoundException) {
        AppToastBus.show(appContext.getString(app.shufang.reader.R.string.log_share_no_app))
    }
}
