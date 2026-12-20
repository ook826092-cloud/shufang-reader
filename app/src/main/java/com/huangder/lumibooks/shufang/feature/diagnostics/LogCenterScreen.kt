package com.huangder.lumibooks.shufang.feature.diagnostics

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 日志中心分段。 */
enum class LogCenterTab(val label: String) {
    REQUESTS("请求日志"),
    ERRORS("应用报错")
}

/**
 * 日志中心三态色板：纯白 / 冷灰白 / OLED 纯黑（与 ShufangPalette 对齐，严禁米黄暖黄）。
 */
data class LogCenterPalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val sheetBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val separator: Color,
    val bgGray: Color,
    val segmentTrack: Color,
    val segmentThumb: Color,
    val methodBg: Color,
    val codeBg: Color,
    val switchOn: Color,
    val switchOff: Color,
    val switchThumbOn: Color,
    val switchThumbOff: Color,
    val success: Color,
    val redirect: Color,
    val warning: Color,
    val danger: Color,
    val pillButton: Color,
    val onPillButton: Color,
    val scrim: Color
)

private val LightLogPalette = LogCenterPalette(
    isDark = false,
    canvas = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    sheetBg = Color(0xFFF2F2F7),
    textPrimary = Color(0xFF111113),
    textSecondary = Color(0xFF6B6B70),
    separator = Color(0xFFE5E5EA),
    bgGray = Color(0xFFF2F2F7),
    segmentTrack = Color(0xFFECECEF),
    segmentThumb = Color(0xFFFFFFFF),
    methodBg = Color(0xFFF2F2F7),
    codeBg = Color(0xFFF5F5F7),
    switchOn = Color(0xFF111113),
    switchOff = Color(0xFFE5E5EA),
    switchThumbOn = Color(0xFFFFFFFF),
    switchThumbOff = Color(0xFFFFFFFF),
    success = Color(0xFF34C759),
    redirect = Color(0xFF007AFF),
    warning = Color(0xFFFF9500),
    danger = Color(0xFFD92D3A),
    pillButton = Color(0xFF111113),
    onPillButton = Color(0xFFFFFFFF),
    scrim = Color(0x47000000)
)

private val DarkLogPalette = LogCenterPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    sheetBg = Color(0xFF111113),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF98989F),
    separator = Color(0xFF2C2C2E),
    bgGray = Color(0xFF2C2C2E),
    segmentTrack = Color(0xFF1C1C1E),
    segmentThumb = Color(0xFF3A3A3C),
    methodBg = Color(0xFF2C2C2E),
    codeBg = Color(0xFF111113),
    switchOn = Color(0xFFF5F5F7),
    switchOff = Color(0xFF3A3A3C),
    switchThumbOn = Color(0xFF111113),
    switchThumbOff = Color(0xFFF5F5F7),
    success = Color(0xFF30D158),
    redirect = Color(0xFF0A84FF),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
    pillButton = Color(0xFFF5F5F7),
    onPillButton = Color(0xFF111113),
    scrim = Color(0x8C000000)
)

@Composable
fun rememberLogCenterPalette(isDark: Boolean = isSystemInDarkTheme()): LogCenterPalette =
    if (isDark) DarkLogPalette else LightLogPalette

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
    LogCenterScreen(
        state = state,
        onBack = onBack,
        onRefresh = controller::refresh,
        onToggleEnabled = controller::setEnabled,
        onToggleOmitLargePayloads = controller::setOmitLargePayloads,
        onRetentionDaysChange = controller::setRetentionDays,
        onMaxSizeMbChange = controller::setMaxSizeMb,
        onExport = { format ->
            controller.exportAsync(format) { file ->
                if (file != null) {
                    shareLogFile(context, file, format)
                } else {
                    Toast.makeText(context.applicationContext, "导出失败", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onClearAll = controller::clearAll,
        modifier = modifier,
        palette = palette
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
    palette: LogCenterPalette = rememberLogCenterPalette()
) {
    var selectedTab by rememberSaveable { mutableStateOf(LogCenterTab.REQUESTS) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClearOpen by rememberSaveable { mutableStateOf(false) }
    var expandedRequestId by remember { mutableStateOf<String?>(null) }
    var expandedErrorId by remember { mutableStateOf<String?>(null) }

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
            when (selectedTab) {
                LogCenterTab.REQUESTS -> RequestLogList(
                    requests = state.requests,
                    enabled = state.settings.policy.enabled,
                    expandedId = expandedRequestId,
                    onToggleExpand = { id ->
                        expandedRequestId = if (expandedRequestId == id) null else id
                    },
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
                onRetentionDaysChange = onRetentionDaysChange,
                onMaxSizeMbChange = onMaxSizeMbChange,
                onExport = onExport,
                onRequestClear = { confirmClearOpen = true },
                palette = palette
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
            contentDescription = "返回",
            onClick = onBack,
            palette = palette
        ) {
            ChevronLeftIcon(tint = palette.textPrimary)
        }
        Text(
            text = "日志",
            color = palette.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        Spacer(modifier = Modifier.weight(1f))
        IconCircleButton(
            contentDescription = "刷新",
            onClick = onRefresh,
            palette = palette
        ) {
            RefreshIcon(tint = if (isLoading) palette.textSecondary else palette.textPrimary)
        }
        IconCircleButton(
            contentDescription = "日志设置",
            onClick = onOpenSettings,
            palette = palette
        ) {
            SlidersIcon(tint = palette.textPrimary)
        }
    }
}

@Composable
private fun IconCircleButton(
    contentDescription: String,
    onClick: () -> Unit,
    palette: LogCenterPalette,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ─── 分段 ───

@Composable
private fun SegmentedTabs(
    selected: LogCenterTab,
    onSelect: (LogCenterTab) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    val tabs = LogCenterTab.values()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.segmentTrack)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (tab in tabs) {
            val isSelected = tab == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) palette.segmentThumb else Color.Transparent)
                    .clickable(onClickLabel = tab.label) { onSelect(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tab.label,
                    color = if (isSelected) palette.textPrimary else palette.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

// ─── 概览卡片 ───

@Composable
private fun SummaryCard(
    stats: LogEngineStats,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.bgGray),
            contentAlignment = Alignment.Center
        ) {
            DocumentIcon(tint = palette.textSecondary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "当前日志",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            val totalCount = stats.requestCount + stats.errorCount
            val lastText = stats.lastEntryAt?.let { formatSummaryTime(it) } ?: "暂无记录"
            Text(
                text = "${formatByteSize(stats.totalBytes)} · 请求 ${stats.requestCount} · 报错 ${stats.errorCount} · $lastText",
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (stats.segmentCount > 0) {
            Text(
                text = "${stats.segmentCount} 个分片",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun DisabledBanner(
    palette: LogCenterPalette,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgGray)
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "日志记录已关闭，打开总开关后才开始记录（关闭时零磁盘写入）",
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "去开启",
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// ─── 请求日志列表 ───

@Composable
private fun RequestLogList(
    requests: List<RequestLogEntry>,
    enabled: Boolean,
    expandedId: String?,
    onToggleExpand: (String) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    if (requests.isEmpty()) {
        EmptyState(
            title = if (enabled) "暂无请求日志" else "日志记录已关闭",
            subtitle = if (enabled) "应用发出网络请求后，这里会按时间倒序列出记录" else "打开右上角设置里的「日志总开关」开始记录",
            palette = palette,
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = requests,
            key = { index, item -> "req-${item.id}-${item.timestamp}-$index" }
        ) { _, entry ->
            val key = entry.id.ifEmpty { "req-${entry.timestamp}" }
            RequestLogRow(
                entry = entry,
                expanded = expandedId == key,
                onClick = { onToggleExpand(key) },
                palette = palette
            )
        }
    }
}

@Composable
private fun RequestLogRow(
    entry: RequestLogEntry,
    expanded: Boolean,
    onClick: () -> Unit,
    palette: LogCenterPalette
) {
    val statusColor = statusColor(entry.statusCode, palette)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.methodBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = entry.method.uppercase(Locale.ROOT).take(7),
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = statusColor)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = entry.statusCode?.toString() ?: "ERR",
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${entry.durationMs} ms",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            val displayPath = if (entry.path.isBlank() || entry.path == "/") entry.host else "${entry.host}${entry.path}"
            Text(
                text = displayPath,
                color = palette.textPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                ThinDivider(palette)
                DetailLabel("完整 URL", palette)
                SelectableValue(entry.url, palette)
                if (!entry.protocol.isNullOrBlank() || entry.responseBytes != null) {
                    val metaLine = buildString {
                        entry.protocol?.let { append("协议 ").append(it) }
                        entry.responseBytes?.let {
                            if (isNotEmpty()) append(" · ")
                            append("响应 ").append(formatByteSize(it))
                        }
                    }
                    if (metaLine.isNotEmpty()) {
                        DetailLabel("连接", palette)
                        SelectableValue(metaLine, palette)
                    }
                }
                if (entry.error != null) {
                    DetailLabel("错误", palette)
                    SelectableValue(entry.error, palette, colorOverride = palette.danger)
                }
                if (entry.requestHeaders.isNotEmpty()) {
                    DetailLabel("请求头", palette)
                    HeaderLines(entry.requestHeaders, palette)
                }
                if (entry.responseHeaders.isNotEmpty()) {
                    DetailLabel("响应头", palette)
                    HeaderLines(entry.responseHeaders, palette)
                }
                if (!entry.responseBodySummary.isNullOrEmpty()) {
                    DetailLabel("响应体摘要", palette)
                    CodeBlock(entry.responseBodySummary, palette)
                }
            }
        }
    }
}

@Composable
private fun HeaderLines(headers: Map<String, String>, palette: LogCenterPalette) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.codeBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for ((name, value) in headers) {
            Text(
                text = "$name: $value",
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// ─── 应用报错列表 ───

@Composable
private fun ErrorLogList(
    errors: List<ErrorLogEntry>,
    enabled: Boolean,
    expandedId: String?,
    onToggleExpand: (String) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    if (errors.isEmpty()) {
        EmptyState(
            title = if (enabled) "暂无报错日志" else "日志记录已关闭",
            subtitle = if (enabled) "未捕获崩溃、协程异常与业务报错会连同完整堆栈出现在这里" else "打开右上角设置里的「日志总开关」开始记录",
            palette = palette,
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = errors,
            key = { index, item -> "err-${item.id}-${item.timestamp}-$index" }
        ) { _, entry ->
            val key = entry.id.ifEmpty { "err-${entry.timestamp}" }
            ErrorLogRow(
                entry = entry,
                expanded = expandedId == key,
                onClick = { onToggleExpand(key) },
                palette = palette
            )
        }
    }
}

@Composable
private fun ErrorLogRow(
    entry: ErrorLogEntry,
    expanded: Boolean,
    onClick: () -> Unit,
    palette: LogCenterPalette
) {
    val sourceColor = when (entry.source) {
        ErrorSource.UNCAUGHT -> palette.danger
        ErrorSource.COROUTINE -> palette.warning
        ErrorSource.BUSINESS -> palette.redirect
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = sourceColor)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(sourceColor.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = entry.source.label,
                    color = sourceColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = entry.tag,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formatErrorTime(entry.timestamp),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = entry.message.ifBlank { entry.exceptionType ?: "未知异常" },
            color = palette.textSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                ThinDivider(palette)
                val infoLine = buildString {
                    entry.exceptionType?.let { append(it) }
                    if (isNotEmpty()) append(" · ")
                    append("线程 ").append(entry.threadName)
                }
                DetailLabel("异常", palette)
                SelectableValue(infoLine, palette)
                DetailLabel("环境", palette)
                SelectableValue(
                    "App ${entry.appVersion} · ${entry.deviceModel} · ${entry.androidVersion}",
                    palette
                )
                if (entry.breadcrumbs.isNotEmpty()) {
                    DetailLabel("最近操作面包屑（${entry.breadcrumbs.size}）", palette)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.codeBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        for (crumb in entry.breadcrumbs) {
                            Text(
                                text = "${formatTimeOnly(crumb.timestamp)}  ${crumb.action}",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
                if (entry.extra.isNotEmpty()) {
                    DetailLabel("附加字段", palette)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for ((key, value) in entry.extra) {
                            SelectableValue("$key: $value", palette)
                        }
                    }
                }
                if (entry.stackTrace.isNotBlank()) {
                    DetailLabel("完整堆栈", palette)
                    CodeBlock(entry.stackTrace, palette)
                }
            }
        }
    }
}

@Composable
private fun ThinDivider(palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
private fun DetailLabel(text: String, palette: LogCenterPalette) {
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun SelectableValue(
    text: String,
    palette: LogCenterPalette,
    colorOverride: Color? = null
) {
    Text(
        text = text,
        color = colorOverride ?: palette.textPrimary,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun CodeBlock(text: String, palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.codeBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = palette.textSecondary,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun EmptyState(
    title: String,
    subtitle: String,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ─── 顶圆底方 MochiSheet：日志设置 ───

@Composable
private fun MochiLogSettingsSheet(
    settings: LogCenterSettings,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleOmitLargePayloads: (Boolean) -> Unit,
    onRetentionDaysChange: (Int?) -> Unit,
    onMaxSizeMbChange: (Int?) -> Unit,
    onExport: (LogExportFormat) -> Unit,
    onRequestClear: () -> Unit,
    palette: LogCenterPalette
) {
    BackHandler(onBack = onDismiss)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    val sheetShape = RoundedCornerShape(
        topStart = 26.dp,
        topEnd = 26.dp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // 遮罩：点击空白处关闭
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(sheetShape)
                .background(palette.sheetBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
        ) {
            // 居中抓手
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 5.dp)
                        .background(palette.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.5.dp))
                )
            }
            Text(
                text = "日志设置",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingToggleCard(
                    title = "日志总开关",
                    description = "打开后才开始记录请求与应用报错。关闭时零磁盘写入、极低开销。",
                    checked = settings.policy.enabled,
                    onCheckedChange = onToggleEnabled,
                    palette = palette
                )
                SettingToggleCard(
                    title = "省略大载荷",
                    description = "把内联的 base64 图片和文件、超大二进制或长文本替换成占位符，日志更小、查看器更快。",
                    checked = settings.omitLargePayloads,
                    onCheckedChange = onToggleOmitLargePayloads,
                    palette = palette
                )
                SettingChoiceCard(
                    title = "自动删除",
                    description = "删除超过指定天数的日志。选「永久」则不按时间删除。",
                    currentLabel = settings.policy.retentionDays?.let { "$it 天" } ?: "永久",
                    options = listOf<Pair<Int?, String>>(null to "永久") +
                        LogRetentionPolicy.RETENTION_DAY_OPTIONS.map { it to "$it 天" },
                    selected = settings.policy.retentionDays,
                    onSelect = onRetentionDaysChange,
                    palette = palette
                )
                SettingChoiceCard(
                    title = "日志大小上限",
                    description = "超出后按最旧条目或分片 FIFO 删除。与「自动删除」任一先到即触发。",
                    currentLabel = settings.policy.maxSizeMb?.let { "$it MB" } ?: "无上限",
                    options = listOf<Pair<Int?, String>>(null to "无上限") +
                        LogRetentionPolicy.SIZE_MB_OPTIONS.map { it to "$it MB" },
                    selected = settings.policy.maxSizeMb,
                    onSelect = onMaxSizeMbChange,
                    palette = palette
                )
                ExportCard(onExport = onExport, palette = palette)
                ClearAllButton(onClick = onRequestClear, palette = palette)
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: LogCenterPalette
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette
        )
    }
}

@Composable
private fun SettingChoiceCard(
    title: String,
    description: String,
    currentLabel: String,
    options: List<Pair<Int?, String>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    palette: LogCenterPalette
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.bgGray)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = currentLabel,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((value, label) in options) {
                    val isSelected = value == selected
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) palette.pillButton else palette.bgGray)
                            .clickable {
                                onSelect(value)
                                expanded = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) palette.onPillButton else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportCard(
    onExport: (LogExportFormat) -> Unit,
    palette: LogCenterPalette
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = "导出报告",
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "两类日志一并导出，全部经脱敏器清洗，可分享给开发者排查。",
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (format in LogExportFormat.values()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgGray)
                        .clickable { onExport(format) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = format.displayName,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ClearAllButton(onClick: () -> Unit, palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.danger.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "清空全部日志",
            color = palette.danger,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: LogCenterPalette
) {
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (checked) palette.switchOn else palette.switchOff)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(2.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(if (checked) palette.switchThumbOn else palette.switchThumbOff)
        )
    }
}

@Composable
private fun ConfirmClearDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.card)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "清空全部日志？",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "网络请求日志与应用报错日志都会被删除，此操作不可恢复。",
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgGray)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "取消",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.danger)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "清空",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ─── 图标（纯 Canvas 绘制，不依赖额外图标库） ───

@Composable
private fun ChevronLeftIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.32f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.5f), Offset(w * 0.62f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun RefreshIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        val inset = w * 0.16f
        val arcSize = androidx.compose.ui.geometry.Size(w - inset * 2, h - inset * 2)
        drawArc(
            color = tint,
            startAngle = -40f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // 箭头：位于右上
        val ax = w * 0.78f
        val ay = h * 0.28f
        drawLine(tint, Offset(ax, ay), Offset(ax - w * 0.17f, ay - h * 0.02f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(ax, ay), Offset(ax + w * 0.03f, ay + h * 0.17f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun SlidersIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        val rows = listOf(0.26f to 0.38f, 0.5f to 0.64f, 0.74f to 0.44f)
        for ((yFraction, knobFraction) in rows) {
            val y = h * yFraction
            val knobX = w * knobFraction
            drawLine(tint, Offset(w * 0.14f, y), Offset(knobX - w * 0.11f, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(tint, Offset(knobX + w * 0.11f, y), Offset(w * 0.86f, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(tint, radius = w * 0.085f, center = Offset(knobX, y), style = Stroke(width = stroke))
        }
    }
}

@Composable
private fun DocumentIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 1.6.dp.toPx()
        val w = size.width
        val h = size.height
        val left = w * 0.24f
        val right = w * 0.76f
        val top = h * 0.12f
        val bottom = h * 0.88f
        drawLine(tint, Offset(left, top), Offset(right, top), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(left, top), Offset(left, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(right, top), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(left, bottom), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.42f), Offset(w * 0.64f, h * 0.42f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.62f), Offset(w * 0.58f, h * 0.62f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

// ─── 辅助函数 ───

private fun statusColor(statusCode: Int?, palette: LogCenterPalette): Color = when (statusCode) {
    null -> palette.danger
    in 200..299 -> palette.success
    in 300..399 -> palette.redirect
    in 400..499 -> palette.warning
    else -> palette.danger
}

private fun formatByteSize(bytes: Long): String = LargePayloadOmitter.formatBytes(bytes)

private fun formatSummaryTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    return formatter.format(Date(epochMs))
}

private fun formatErrorTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(epochMs))
}

private fun formatTimeOnly(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(epochMs))
}

private fun shareLogFile(context: Context, file: File, format: LogExportFormat) {
    val appContext = context.applicationContext
    try {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "随身书房日志报告（${format.displayName}）")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(appContext.contentResolver, "shufang-log", uri)
        }
        context.startActivity(Intent.createChooser(sendIntent, "分享 ${format.displayName} 日志报告"))
    } catch (e: IllegalArgumentException) {
        Toast.makeText(appContext, "无法分享日志：${e.message ?: "FileProvider 未配置"}", Toast.LENGTH_LONG).show()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(appContext, "没有可用于分享的应用", Toast.LENGTH_SHORT).show()
    }
}
