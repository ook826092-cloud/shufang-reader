@file:Suppress("FunctionNaming", "LongMethod", "MaxLineLength", "MagicNumber")

package app.shufang.reader.ui.home

import app.shufang.reader.ui.icons.ControlIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.*
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSurface

/**
 * Shared toolbar and status line for local and remote book selection.
 * 顶栏操作统一为 mochi-compose 44dp 玻璃圆钮，搜索胶囊为白底纯色 MochiSurface，零旧玻璃装饰线。
 */
@Composable
internal fun BookPickerHeader(
    path: String,
    levelSummary: String,
    isScanning: Boolean,
    isSearching: Boolean,
    searchQuery: String,
    layoutMode: Int,
    onRefresh: () -> Unit,
    onSearchOpen: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLayoutModeChange: () -> Unit,
    sortControl: @Composable () -> Unit,
    searchPlaceholder: String = stringResource(R.string.import_search_placeholder),
    searchTag: String = "folder-search-pill",
    onSearchSubmit: () -> Unit = {}
) {
    val layoutModeLabel = stringResource(R.string.import_layout_mode)
    val refreshLabel = stringResource(R.string.import_folder_books_refresh)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpace.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookPickerSearchPill(
                query = searchQuery,
                expanded = isSearching,
                contentAlpha = 1f,
                onQueryChange = onSearchQueryChange,
                onExpand = onSearchOpen,
                placeholder = searchPlaceholder,
                onSubmit = onSearchSubmit,
                modifier = Modifier
                    .testTag(searchTag)
                    .weight(1f)
                    .height(44.dp)
            )
            Spacer(Modifier.width(AppSpace.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                sortControl()
                MochiBarIconButton(
                    onClick = onLayoutModeChange,
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    ControlIcon(
                        imageVector = if (layoutMode == 1) AppIcons.List else AppIcons.SquaresFour,
                        contentDescription = layoutModeLabel,
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (isScanning) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(AppColors.CardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        MochiActivityIndicator(size = 24.dp, color = AppColors.TextSecondary)
                    }
                } else {
                    MochiBarIconButton(
                        onClick = onRefresh,
                        modifier = Modifier.semantics(mergeDescendants = true) {}
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.ArrowClockwise,
                            contentDescription = refreshLabel,
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp)
                .padding(horizontal = AppSpace.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                if (path.isNotBlank()) {
                    Text(
                        text = path,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Caption2,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis
                    )
                }
                Text(
                    text = levelSummary,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(AppSpace.xs))
    }
}

@Composable
private fun BookPickerSearchPill(
    query: String,
    expanded: Boolean,
    contentAlpha: Float,
    onQueryChange: (String) -> Unit,
    onExpand: () -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val displayedQuery = if (expanded) query else ""
    LaunchedEffect(expanded) {
        if (expanded) {
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    MochiSurface(
        modifier = modifier,
        shape = CircleShape,
        color = AppColors.CardBg,
        onClick = if (expanded) null else onExpand
    ) {
        if (expanded || contentAlpha > 0f) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .padding(start = AppSpace.md, end = AppSpace.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlIcon(
                    imageVector = AppIcons.MagnifyingGlass,
                    contentDescription = null,
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(AppSpace.sm))
                BasicTextField(
                    value = displayedQuery,
                    onValueChange = onQueryChange,
                    enabled = expanded,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = AppColors.TextPrimary,
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(AppColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboardController?.hide()
                        onSubmit()
                    }),
                    decorationBox = { innerTextField ->
                        Box {
                            if (displayedQuery.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    color = AppColors.TextSecondary,
                                    fontSize = AppType.BodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                if (displayedQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .lumiRowClickable { onQueryChange("") },
                        contentAlignment = Alignment.Center
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.X,
                            contentDescription = stringResource(R.string.import_search_clear),
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.MagnifyingGlass,
                    contentDescription = stringResource(R.string.search),
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
