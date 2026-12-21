package app.shufang.reader.ui.settings

import app.shufang.reader.ui.components.AppToastBus

import app.shufang.reader.ui.components.shufangGroupedSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.SwipeRevealItem
import app.shufang.reader.ui.components.shufangCardSurface
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType

@Composable
internal fun AuthorizedFoldersScreen(
    onBack: () -> Unit,
    viewModel: AuthorizedFoldersViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(state.removalFailed) {
        if (state.removalFailed) {
            AppToastBus.show(resources.getString(R.string.authorized_folders_remove_failed))
            viewModel.clearRemovalError()
        }
    }
    AuthorizedFoldersContent(state, onBack, viewModel::removeFolder)
}

@Composable
internal fun AuthorizedFoldersContent(
    state: AuthorizedFoldersUiState,
    onBack: () -> Unit,
    onRemove: (AuthorizedFolderEntry) -> Unit
) {
    CollapsingSettingsScaffold(
        title = stringResource(R.string.authorized_folders_title),
        onBack = onBack,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpace.page),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(R.string.authorized_folders_hint),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption,
                lineHeight = 18.sp,
                modifier = Modifier.padding(
                    horizontal = AppSpace.md,
                    vertical = AppSpace.sm
                )
            )
            when {
                state.loading -> app.shufang.reader.ui.components.ShufangLoading(caption = stringResource(R.string.loading))
                state.folders.isEmpty() -> app.shufang.reader.ui.components.EmptyState(
                    message = stringResource(R.string.authorized_folders_empty),
                    icon = AppIcons.FolderOpen,
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpace.xl)
                )
                else -> state.folders.forEach { folder ->
                    key(folder.uri, state.retryKey) {
                        SwipeRevealItem(onDelete = { onRemove(folder) }) {
                            val shape = AppRoundedCornerShape(AppRadius.lg)
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .shufangGroupedSurface()
                                    .padding(horizontal = AppSpace.md, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(AppIcons.FolderOpen, null, tint = AppColors.TextPrimary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        folder.name,
                                        fontSize = AppType.BodySmall,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        folder.path,
                                        fontSize = AppType.Caption,
                                        lineHeight = 16.sp,
                                        color = AppColors.TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
