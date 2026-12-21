package app.shufang.reader.shufang.feature.licenses

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.GroupedCard
import app.shufang.reader.ui.components.GroupedRowDivider
import app.shufang.reader.ui.components.GroupedSectionTitle
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.settings.DetailPage
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.AppBrowser
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.theme.MochiTheme

/**
 * Modified by 随身书房 (2026-12-21): M2 —— 开源许可页。
 *
 * 冷灰白画布 + 纯白圆角分组白卡（OLED 夜间纯黑 / #1C1C1E）+ 细分隔线 + Apple 蓝链接。
 * 依赖清单来自 AboutLibraries 编译期自动生成的 `R.raw.aboutlibraries`，按首字母分组；
 * 顶部提供克制搜索框筛选库名 / 作者 / 许可证；点击任意一条由 MochiSheet 展示作者、版本、
 * 项目链接与完整协议全文。非 Gradle 依赖（可选本地词典、内置字体、原生库等）单独列在「附加署名」分组。
 */
private val OssLinkBlue = Color(0xFF007AFF)

@Composable
fun OssLicensesDetail(onBack: () -> Unit) {
    val context = LocalContext.current
    val entries = remember(context) { OssLicensesRepository.load(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<OssLicenseEntry?>(null) }
    var sheetVisible by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val searching = query.isNotBlank()
    val filteredDependencies = remember(entries.dependencies, query) { filterEntries(entries.dependencies, query) }
    val filteredExternal = remember(entries.external, query) { filterEntries(entries.external, query) }
    val dependencyGroups = remember(filteredDependencies) { groupDependencyEntries(filteredDependencies) }

    val onSelect: (OssLicenseEntry) -> Unit = { entry ->
        selectedEntry = entry
        sheetVisible = true
    }

    DetailPage(
        title = stringResource(R.string.open_source_licenses),
        onBack = onBack,
        lazyState = listState,
        lazyBody = {
            item(key = "oss-search") {
                MochiSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.oss_licenses_search_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpace.page)
                        .padding(bottom = AppSpace.sm)
                )
            }

            if (searching) {
                item(key = "oss-search-count") {
                    Text(
                        text = stringResource(
                            R.string.oss_licenses_result_count,
                            filteredDependencies.size + filteredExternal.size
                        ),
                        fontSize = AppType.Footnote,
                        color = ShufangTheme.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = AppSpace.page + AppSpace.md, vertical = AppSpace.sm)
                    )
                }
                if (filteredDependencies.isEmpty() && filteredExternal.isEmpty()) {
                    item(key = "oss-empty") { OssLicensesEmptyState() }
                } else {
                    dependencyGroups.forEach { (letter, groupEntries) ->
                        item(key = "oss-search-dep-card-$letter", contentType = "oss-dependency-card") {
                            DependencyGroupCard(groupEntries = groupEntries, onSelect = onSelect)
                        }
                        item(key = "oss-search-dep-gap-$letter") { Spacer(Modifier.height(AppSpace.sm)) }
                    }
                    if (filteredExternal.isNotEmpty()) {
                        item(key = "oss-search-external-title") {
                            GroupedSectionTitle(
                                stringResource(R.string.oss_licenses_section_external, filteredExternal.size)
                            )
                        }
                        item(key = "oss-search-external-card", contentType = "oss-external-card") {
                            ExternalGroupCard(entries = filteredExternal, onSelect = onSelect)
                        }
                    }
                    item(key = "oss-search-bottom") { Spacer(Modifier.height(AppSpace.lg)) }
                }
            } else {
                item(key = "oss-deps-title") {
                    GroupedSectionTitle(
                        stringResource(R.string.oss_licenses_section_dependencies, entries.dependencies.size)
                    )
                }
                if (entries.dependencies.isEmpty()) {
                    item(key = "oss-deps-empty") {
                        OssLicensesEmptyState(
                            title = stringResource(R.string.oss_licenses_no_dependencies),
                            message = null
                        )
                    }
                } else {
                    dependencyGroups.forEach { (letter, groupEntries) ->
                        item(key = "oss-letter-$letter", contentType = "oss-letter") {
                            Text(
                                text = letter,
                                fontSize = AppType.Footnote,
                                fontWeight = FontWeight.SemiBold,
                                color = ShufangTheme.colors.textSecondary,
                                modifier = Modifier.padding(
                                    start = AppSpace.page + AppSpace.md,
                                    top = AppSpace.md,
                                    bottom = AppSpace.xs
                                )
                            )
                        }
                        item(key = "oss-dep-card-$letter", contentType = "oss-dependency-card") {
                            DependencyGroupCard(groupEntries = groupEntries, onSelect = onSelect)
                        }
                    }
                }
                item(key = "oss-external-title") {
                    GroupedSectionTitle(
                        stringResource(R.string.oss_licenses_section_external, entries.external.size)
                    )
                }
                item(key = "oss-external-card", contentType = "oss-external-card") {
                    if (entries.external.isEmpty()) {
                        OssLicensesEmptyState(
                            title = stringResource(R.string.oss_licenses_no_dependencies),
                            message = null
                        )
                    } else {
                        ExternalGroupCard(entries = entries.external, onSelect = onSelect)
                    }
                }
                item(key = "oss-footer") {
                    Text(
                        text = stringResource(R.string.oss_licenses_footer),
                        fontSize = AppType.Caption,
                        lineHeight = 18.sp,
                        color = ShufangTheme.colors.textSecondary,
                        modifier = Modifier.padding(
                            start = AppSpace.page + AppSpace.md,
                            end = AppSpace.page + AppSpace.md,
                            top = AppSpace.lg,
                            bottom = AppSpace.lg
                        )
                    )
                }
            }
        },
        content = {}
    )

    val entry = selectedEntry
    if (entry != null) {
        OssLicenseDetailSheet(
            entry = entry,
            visible = sheetVisible,
            onDismiss = { sheetVisible = false }
        )
    }
}

@Composable
private fun DependencyGroupCard(
    groupEntries: List<OssLicenseEntry>,
    onSelect: (OssLicenseEntry) -> Unit
) {
    GroupedCard {
        groupEntries.forEachIndexed { index, entry ->
            OssLicenseRow(entry = entry, onClick = { onSelect(entry) })
            if (index < groupEntries.lastIndex) GroupedRowDivider(startInset = AppSpace.md)
        }
    }
}

@Composable
private fun ExternalGroupCard(
    entries: List<OssLicenseEntry>,
    onSelect: (OssLicenseEntry) -> Unit
) {
    GroupedCard {
        entries.forEachIndexed { index, entry ->
            OssLicenseRow(entry = entry, onClick = { onSelect(entry) })
            if (index < entries.lastIndex) GroupedRowDivider(startInset = AppSpace.md)
        }
    }
}

@Composable
private fun OssLicenseRow(entry: OssLicenseEntry, onClick: () -> Unit) {
    val colors = ShufangTheme.colors
    val subtitle = remember(entry) {
        listOfNotNull(
            entry.category,
            entry.version,
            entry.primaryLicenseLabel.takeIf { it != "—" }
        ).joinToString(" · ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpace.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.name,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = AppType.Caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(AppSpace.xs))
        DisclosureChevron()
    }
}

@Composable
private fun OssLicensesEmptyState(
    title: String = stringResource(R.string.oss_licenses_empty_title),
    message: String? = stringResource(R.string.oss_licenses_empty_message)
) {
    val colors = ShufangTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.page, vertical = AppSpace.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        if (message != null) {
            Spacer(Modifier.height(AppSpace.xs))
            Text(
                text = message,
                fontSize = AppType.Footnote,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OssLicenseDetailSheet(
    entry: OssLicenseEntry,
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = ShufangTheme.colors
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )

    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = colors.groupedBackground
    ) {
        MochiSheetHeader(
            title = entry.name,
            navigationIcon = {
                MochiBarIconButton(onClick = onDismiss) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(20.dp),
                        tint = colors.textPrimary
                    )
                }
            }
        )
        MochiSheetContent(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            entry.description?.let { description ->
                SheetCard {
                    Column(Modifier.padding(AppSpace.md)) {
                        SheetSectionLabel(stringResource(R.string.oss_licenses_description))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = description,
                            fontSize = AppType.Footnote,
                            lineHeight = 20.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            val coordinateLabel = stringResource(R.string.oss_licenses_coordinate)
            val versionLabel = stringResource(R.string.oss_licenses_version)
            val authorLabel = stringResource(R.string.oss_licenses_author)
            val organizationLabel = stringResource(R.string.oss_licenses_organization)
            val projectLabel = stringResource(R.string.oss_licenses_project)
            val summaryRows = buildList {
                entry.coordinate?.let { add(coordinateLabel to it) }
                entry.version?.let { add(versionLabel to it) }
                if (entry.authors.isNotEmpty()) add(authorLabel to entry.authors.joinToString("、"))
                entry.organization?.let { add(organizationLabel to it) }
            }
            if (summaryRows.isNotEmpty() || entry.projectUrl != null) {
                SheetCard {
                    Column(Modifier.fillMaxWidth()) {
                        summaryRows.forEachIndexed { index, (label, value) ->
                            SheetInfoRow(label = label, value = value)
                            if (index < summaryRows.lastIndex || entry.projectUrl != null) SheetDivider()
                        }
                        entry.projectUrl?.let { url ->
                            SheetLinkRow(label = projectLabel, url = url) {
                                AppBrowser.open(context, url)
                            }
                        }
                    }
                }
            }

            entry.notice?.let { notice ->
                SheetCard {
                    Column(Modifier.padding(AppSpace.md)) {
                        SheetSectionLabel(stringResource(R.string.oss_licenses_attribution))
                        Spacer(Modifier.height(6.dp))
                        SelectionContainer {
                            Text(
                                text = notice,
                                fontSize = AppType.Footnote,
                                lineHeight = 20.sp,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (entry.licenses.isEmpty()) {
                SheetCard {
                    Text(
                        text = stringResource(R.string.oss_licenses_no_license),
                        fontSize = AppType.Footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(AppSpace.md)
                    )
                }
            } else {
                entry.licenses.forEach { license ->
                    SheetLicenseBlock(
                        entry = entry,
                        license = license,
                        onOpenUrl = { url -> AppBrowser.open(context, url) }
                    )
                }
            }
            Spacer(Modifier.height(AppSpace.sm))
        }
    }
}

@Composable
private fun SheetLicenseBlock(
    entry: OssLicenseEntry,
    license: OssLicenseText,
    onOpenUrl: (String) -> Unit
) {
    val colors = ShufangTheme.colors
    SheetCard {
        Column(Modifier.fillMaxWidth().padding(AppSpace.md)) {
            Text(
                text = license.name,
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            license.spdxId?.let { spdxId ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = spdxId,
                    fontSize = AppType.Caption,
                    fontFamily = FontFamily.Monospace,
                    color = colors.textSecondary
                )
            }
            license.url?.let { url ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = url,
                    fontSize = AppType.Footnote,
                    color = OssLinkBlue,
                    modifier = Modifier.clickable { onOpenUrl(url) }
                )
            }
            license.note?.let { note ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = note,
                    fontSize = AppType.Caption,
                    lineHeight = 18.sp,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.height(12.dp))
            SheetDivider()
            Spacer(Modifier.height(12.dp))
            SheetSectionLabel(stringResource(R.string.oss_licenses_full_text))
            Spacer(Modifier.height(6.dp))
            val content = license.content
            if (!content.isNullOrBlank()) {
                SelectionContainer {
                    Text(
                        text = content,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = colors.textPrimary
                    )
                }
            } else {
                val fallback = if (entry.origin == OssOrigin.EXTERNAL && entry.category == "可选本地词典") {
                    stringResource(R.string.oss_licenses_dictionary_note)
                } else {
                    stringResource(R.string.oss_licenses_no_text)
                }
                Text(
                    text = fallback,
                    fontSize = AppType.Footnote,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun SheetCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val colors = ShufangTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, shape),
        content = content
    )
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = AppType.Caption,
        fontWeight = FontWeight.SemiBold,
        color = ShufangTheme.colors.textSecondary
    )
}

@Composable
private fun SheetInfoRow(label: String, value: String) {
    val colors = ShufangTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.md, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = AppType.Footnote,
            color = colors.textSecondary,
            modifier = Modifier.width(76.dp)
        )
        Spacer(Modifier.width(AppSpace.sm))
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                text = value,
                fontSize = AppType.Footnote,
                lineHeight = 20.sp,
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun SheetLinkRow(label: String, url: String, onClick: () -> Unit) {
    val colors = ShufangTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpace.md, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = AppType.Footnote,
            color = colors.textSecondary,
            modifier = Modifier.width(76.dp)
        )
        Spacer(Modifier.width(AppSpace.sm))
        Text(
            text = url,
            fontSize = AppType.Footnote,
            lineHeight = 20.sp,
            color = OssLinkBlue,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SheetDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.md)
            .height(0.5.dp)
            .background(ShufangTheme.colors.separator)
    )
}
