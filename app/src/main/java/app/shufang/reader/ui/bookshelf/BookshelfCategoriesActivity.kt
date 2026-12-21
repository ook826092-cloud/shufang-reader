@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 分类浏览 / 分类书单：
// 纯白分组卡 + 0.5dp 左缩进细线 + 56dp 紧凑行；去掉 LiquidGlass*、shadow(、楷体标题、1dp 描边的卡片流。

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookDeleteMode
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.model.FolderMoveResult
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.domain.model.LibraryTag
import app.shufang.reader.ui.animation.VisualMotion.spring
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.first
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField
import javax.inject.Inject

@AndroidEntryPoint
class BookshelfCategoriesActivity : ComponentActivity() {
    private var systemDarkMode by mutableStateOf(false)

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.isNightModeEnabled()

        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInkMode) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val effectiveTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality.collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled.collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = effectiveTheme == "material3",
                appTheme = normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                AppMochiToastHost()
                ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
                    BookshelfCategoriesScreen(
                        onTargetSelected = { target ->
                            startActivity(
                                BookshelfCategoryBooksActivity.createIntent(
                                    this@BookshelfCategoriesActivity,
                                    target
                                )
                            )
                        },
                        onFolderSelected = { folder ->
                            startActivity(
                                Intent(
                                    this@BookshelfCategoriesActivity,
                                    app.shufang.reader.MainActivity::class.java
                                )
                                    .putExtra(
                                        app.shufang.reader.MainActivity.EXTRA_OPEN_DESTINATION,
                                        app.shufang.reader.MainActivity.DESTINATION_BOOKSHELF
                                    )
                                    .putExtra(
                                        app.shufang.reader.MainActivity.EXTRA_OPEN_FOLDER_ID,
                                        folder.id
                                    )
                                    .addFlags(
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                            )
                            finish()
                        },
                        onBack = { finishWithPush() }
                    )
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    private fun Configuration.isNightModeEnabled(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

internal sealed interface BookshelfCategoryTarget {
    val title: String

    data class All(override val title: String) : BookshelfCategoryTarget
    data class EpubMobi(override val title: String) : BookshelfCategoryTarget
    data class Pdf(override val title: String) : BookshelfCategoryTarget
    data class Markdown(override val title: String) : BookshelfCategoryTarget
    data class Txt(override val title: String) : BookshelfCategoryTarget
    data class Comic(override val title: String) : BookshelfCategoryTarget
    data class Favorites(override val title: String) : BookshelfCategoryTarget
    data class Tag(val id: String, override val title: String) : BookshelfCategoryTarget
    data class Folder(val id: String, override val title: String) : BookshelfCategoryTarget
}

private data class CategoryRowModel(
    val target: BookshelfCategoryTarget,
    val count: Int,
    val icon: ImageVector
)

@Composable
private fun BookshelfCategoriesScreen(
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit,
    onBack: () -> Unit,
    compactPanel: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsState()
    val tagsById = remember(uiState.tags) { uiState.tags.associateBy { it.id } }
    val visibleBookIds = remember(uiState.books) { uiState.books.mapTo(HashSet()) { it.id } }
    val tagIdsByBook = remember(uiState.bookTagLinks, tagsById, visibleBookIds) {
        uiState.bookTagLinks.filter { it.bookId in visibleBookIds }.groupBy { it.bookId }
            .mapValues { (_, links) -> links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) } }
    }
    var managedFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var renameFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var relocateFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var folderCoverTarget by remember { mutableStateOf<LibraryFolder?>(null) }
    val folderCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val folder = folderCoverTarget
        folderCoverTarget = null
        if (uri != null && folder != null) viewModel.updateFolderCover(folder, uri)
    }
    val rows = buildList {
        add(CategoryRowModel(BookshelfCategoryTarget.All(stringResource(R.string.filter_all)), uiState.books.size, AppIcons.BookOpen))
        add(
            CategoryRowModel(
                BookshelfCategoryTarget.EpubMobi(stringResource(R.string.filter_epub_mobi)),
                uiState.books.count(Book::isEpubMobi),
                AppIcons.FolderOpen
            )
        )
        add(CategoryRowModel(BookshelfCategoryTarget.Pdf("PDF"), uiState.books.count { it.format == BookFormat.PDF }, AppIcons.FileText))
        add(CategoryRowModel(BookshelfCategoryTarget.Markdown("Markdown"), uiState.books.count { it.format == BookFormat.MARKDOWN }, AppIcons.FileText))
        add(CategoryRowModel(BookshelfCategoryTarget.Txt("TXT"), uiState.books.count { it.format == BookFormat.TXT }, AppIcons.FileText))
        add(
            CategoryRowModel(
                BookshelfCategoryTarget.Comic(stringResource(R.string.format_cbz)),
                uiState.books.count { it.format == BookFormat.CBZ },
                AppIcons.FileText
            )
        )
        add(
            CategoryRowModel(
                BookshelfCategoryTarget.Favorites(stringResource(R.string.filter_favorites)),
                uiState.books.count { it.isFavorite },
                AppIcons.Heart.regular
            )
        )
    }
    CategoryListPage(
        categories = rows,
        tags = uiState.tags,
        tagIdsByBook = tagIdsByBook,
        folders = uiState.folders,
        folderBookCounts = folderBookCounts(uiState.folders, uiState.bookFolderLinks.filter { it.bookId in visibleBookIds }),
        onBack = onBack,
        onTargetSelected = onTargetSelected,
        onFolderSelected = onFolderSelected,
        compactPanel = compactPanel,
        onFolderLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            managedFolder = it
        }
    )

    managedFolder?.let { folder ->
        FolderActionsSheet(
            folder = folder,
            onDismiss = { managedFolder = null },
            onRename = {
                managedFolder = null
                renameFolder = folder
            },
            onSetCover = {
                managedFolder = null
                folderCoverTarget = folder
                runCatching { folderCoverPicker.launch("image/*") }
                    .onFailure {
                        folderCoverTarget = null
                        AppToastBus.show(it.message ?: resources.getString(R.string.image_picker_open_failed))
                    }
            },
            onRemoveCover = {
                managedFolder = null
                viewModel.removeFolderCover(folder)
            },
            onMove = {
                managedFolder = null
                relocateFolder = folder
            },
            onDelete = {
                managedFolder = null
                deleteFolder = folder
            }
        )
    }
    LaunchedEffect(uiState.folderMessage) {
        val message = uiState.folderMessage ?: return@LaunchedEffect
        AppToastBus.show(message)
        viewModel.clearFolderMessage()
    }

    renameFolder?.let { folder ->
        FolderNameDialog(
            title = stringResource(R.string.rename_folder),
            initialName = folder.name,
            onDismiss = { renameFolder = null },
            onConfirm = { name ->
                viewModel.renameFolder(folder.id, name) { renamed ->
                    if (renamed) renameFolder = null
                }
            }
        )
    }

    relocateFolder?.let { folder ->
        FolderRelocationSheet(
            folders = uiState.folders,
            sourceFolder = folder,
            onDismiss = { relocateFolder = null },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetParentId ->
                viewModel.moveFolder(folder.id, targetParentId) { result ->
                    if (result == FolderMoveResult.Success) relocateFolder = null
                }
            }
        )
    }

    deleteFolder?.let { folder ->
        val count = folderBookCounts(uiState.folders, uiState.bookFolderLinks)[folder.id] ?: 0
        MochiDialog(
            visible = true,
            onDismissRequest = { deleteFolder = null },
            title = stringResource(R.string.delete_folder_title, folder.name),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.delete),
                    role = MochiDialogActionRole.Destructive,
                    onClick = {
                        viewModel.deleteFolder(folder.id)
                        deleteFolder = null
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { deleteFolder = null }
                )
            )
        ) {
            Text(
                text = stringResource(R.string.delete_folder_confirm, count),
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
internal fun BookshelfCategoriesMenuContent(
    viewModel: HomeViewModel,
    onDismiss: () -> Unit,
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit
) {
    BookshelfCategoriesScreen(
        onTargetSelected = onTargetSelected,
        onFolderSelected = onFolderSelected,
        onBack = onDismiss,
        compactPanel = true,
        viewModel = viewModel
    )
}

@Composable
internal fun BookshelfCategoryBooksRoute(
    selectedTarget: BookshelfCategoryTarget,
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val tagsById = remember(uiState.tags) { uiState.tags.associateBy { it.id } }
    val visibleBookIds = remember(uiState.books) { uiState.books.mapTo(HashSet()) { it.id } }
    val tagIdsByBook = remember(uiState.bookTagLinks, tagsById, visibleBookIds) {
        uiState.bookTagLinks.filter { it.bookId in visibleBookIds }.groupBy { it.bookId }
            .mapValues { (_, links) -> links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) } }
    }
    val tagNamesByBook = remember(uiState.tags, uiState.bookTagLinks) {
        val names = uiState.tags.associate { it.id to it.name }
        uiState.bookTagLinks.groupBy { it.bookId }
            .mapValues { (_, links) -> links.mapNotNull { names[it.tagId] } }
    }
    val selectedBooks = remember(selectedTarget, uiState.books, uiState.folders, uiState.bookFolderLinks, tagIdsByBook) {
        when (selectedTarget) {
            is BookshelfCategoryTarget.All -> uiState.books
            is BookshelfCategoryTarget.EpubMobi -> uiState.books.filter(Book::isEpubMobi)
            is BookshelfCategoryTarget.Pdf -> uiState.books.filter { it.format == BookFormat.PDF }
            is BookshelfCategoryTarget.Markdown -> uiState.books.filter { it.format == BookFormat.MARKDOWN }
            is BookshelfCategoryTarget.Txt -> uiState.books.filter { it.format == BookFormat.TXT }
            is BookshelfCategoryTarget.Comic -> uiState.books.filter { it.format == BookFormat.CBZ }
            is BookshelfCategoryTarget.Favorites -> uiState.books.filter { it.isFavorite }
            is BookshelfCategoryTarget.Tag -> uiState.books.filter {
                selectedTarget.id in tagIdsByBook[it.id].orEmpty()
            }
            is BookshelfCategoryTarget.Folder -> booksInFolderTree(
                books = uiState.books,
                links = uiState.bookFolderLinks,
                folders = uiState.folders,
                folderId = selectedTarget.id
            )
        }
    }
    LaunchedEffect(uiState.folderMessage) {
        val message = uiState.folderMessage ?: return@LaunchedEffect
        AppToastBus.show(message)
        viewModel.clearFolderMessage()
    }

    CategoryBooksPage(
        title = selectedTarget.title,
        books = selectedBooks,
        tagNamesByBook = tagNamesByBook,
        syncedBookIds = uiState.syncedBookIds,
        layoutMode = app.shufang.reader.domain.model.BookshelfLayout.conventional(uiState.bookshelfLayoutMode),
        isLoading = uiState.isLoading,
        tags = uiState.tags,
        tagIdsByBook = tagIdsByBook,
        onBack = onBack,
        onOpenBook = onOpenBook,
        viewModel = viewModel
    )
}

@Composable
private fun CategoryListPage(
    categories: List<CategoryRowModel>,
    tags: List<LibraryTag>,
    tagIdsByBook: Map<String, Set<String>>,
    folders: List<LibraryFolder>,
    folderBookCounts: Map<String, Int>,
    onBack: () -> Unit,
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit,
    onFolderLongClick: (LibraryFolder) -> Unit,
    compactPanel: Boolean = false
) {
    var collapsedFolderIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val folderRows = remember(folders, collapsedFolderIds) {
        flattenFolderTree(folders, collapsedFolderIds.toSet())
    }
    val toggleFolderCollapse: (LibraryFolder) -> Unit = { folder ->
        collapsedFolderIds = if (folder.id in collapsedFolderIds) {
            collapsedFolderIds - folder.id
        } else {
            collapsedFolderIds + folder.id
        }
    }
    val motion = LocalMotionEnabled.current
    val header: @Composable () -> Unit = {
        if (compactPanel) {
            ShelfPageHeader(
                title = stringResource(R.string.bookshelf_categories_title),
                onBack = onBack,
                leadingIcon = AppIcons.X
            )
        } else {
            ShelfPageHeader(
                title = stringResource(R.string.bookshelf_categories_title),
                onBack = onBack,
                actions = {
                    app.shufang.reader.edition.EditionTagManagementButton(
                        app.shufang.reader.domain.model.TagTypes.BOOK,
                        toolbar = true
                    )
                }
            )
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        header()
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "section_builtin") {
                CategorySectionTitle(stringResource(R.string.bookshelf_builtin_categories))
            }
            item(key = "group_builtin") {
                ShelfGroupCard {
                    categories.forEachIndexed { index, row ->
                        if (index > 0) ShelfHairline(startInset = 46.dp)
                        CategoryRow(
                            title = row.target.title,
                            count = row.count,
                            icon = row.icon,
                            compact = compactPanel,
                            onClick = { onTargetSelected(row.target) }
                        )
                    }
                }
            }
            item(key = "section_custom") {
                CategorySectionTitle(
                    text = stringResource(R.string.bookshelf_custom_categories),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (folderRows.isEmpty()) {
                item(key = "empty_custom") {
                    ShelfGroupCard {
                        CategoryEmptyRow(stringResource(R.string.no_custom_categories))
                    }
                }
            } else {
                item(key = "group_custom") {
                    ShelfGroupCard {
                        folderRows.forEachIndexed { index, row ->
                            if (index > 0) ShelfHairline(startInset = 46.dp)
                            CategoryRow(
                                title = row.folder.name,
                                count = folderBookCounts[row.folder.id] ?: 0,
                                icon = AppIcons.Folder,
                                linked = row.folder.storageDocumentUri != null,
                                startIndent = (row.depth * 18).dp,
                                disclosure = if (row.hasChildren) {
                                    CategoryDisclosure(
                                        expanded = row.folder.id !in collapsedFolderIds,
                                        onToggle = { toggleFolderCollapse(row.folder) }
                                    )
                                } else null,
                                reserveDisclosureSpace = true,
                                compact = compactPanel,
                                onClick = { onFolderSelected(row.folder) },
                                onLongClick = { onFolderLongClick(row.folder) }
                            )
                        }
                    }
                }
            }
            item(key = "section_tags") {
                CategorySectionTitle(
                    text = stringResource(R.string.bookshelf_user_tags),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (tags.isEmpty()) {
                item(key = "empty_tags") {
                    ShelfGroupCard {
                        CategoryEmptyRow(stringResource(R.string.no_tags))
                    }
                }
            } else {
                item(key = "group_tags") {
                    ShelfGroupCard {
                        tags.forEachIndexed { index, tag ->
                            if (index > 0) ShelfHairline(startInset = 46.dp)
                            CategoryRow(
                                title = tag.name,
                                count = tagIdsByBook.values.count { tag.id in it },
                                icon = AppIcons.Tag,
                                compact = compactPanel,
                                onClick = { onTargetSelected(BookshelfCategoryTarget.Tag(tag.id, tag.name)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = AppColors.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun CategoryEmptyRow(text: String) {
    Text(
        text = text,
        color = AppColors.TextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp)
    )
}

@Composable
private fun CategoryRow(
    title: String,
    count: Int,
    icon: ImageVector,
    linked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    startIndent: Dp = 0.dp,
    disclosure: CategoryDisclosure? = null,
    reserveDisclosureSpace: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val minHeight = if (compact) 52.dp else 56.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .heightIn(min = minHeight)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .shelfPress(interaction, pressedScale = 0.985f, label = "categoryRow")
            .padding(horizontal = if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (disclosure != null) {
            CategoryDisclosureButton(disclosure)
        } else if (reserveDisclosureSpace) {
            Spacer(Modifier.width(CategoryDisclosureSlot))
        }
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (linked) {
            ControlIcon(
                imageVector = AppIcons.Link,
                contentDescription = stringResource(R.string.folder_storage_linked),
                tint = AppColors.Accent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = stringResource(R.string.bookshelf_category_book_count, count),
            color = AppColors.TextSecondary,
            fontSize = 14.sp,
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        ControlIcon(
            imageVector = directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft),
            contentDescription = null,
            tint = AppColors.TextSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(15.dp)
        )
    }
}

/** 自定义分类里父文件夹的折叠开关状态。 */
private data class CategoryDisclosure(
    val expanded: Boolean,
    val onToggle: () -> Unit
)

private val CategoryDisclosureSlot = 44.dp

@Composable
private fun CategoryDisclosureButton(disclosure: CategoryDisclosure) {
    val rotation by animateFloatAsState(
        targetValue = if (disclosure.expanded) 0f else -90f,
        animationSpec = tween(160),
        label = "categoryFolderArrow"
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(CategoryDisclosureSlot)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = disclosure.onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.CaretDown,
            contentDescription = stringResource(
                if (disclosure.expanded) R.string.category_folder_collapse
                else R.string.category_folder_expand
            ),
            tint = AppColors.TextSecondary,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

@Composable
private fun CategoryBooksPage(
    title: String,
    books: List<Book>,
    tagNamesByBook: Map<String, List<String>>,
    syncedBookIds: Set<String>,
    layoutMode: Int,
    isLoading: Boolean,
    tags: List<LibraryTag>,
    tagIdsByBook: Map<String, Set<String>>,
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    viewModel: HomeViewModel
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val contextMenuState = rememberBookContextMenuState()
    val exportBooks = rememberBookExportAction()
    var isEditing by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(emptySet<String>()) }
    var expandedListBookId by remember { mutableStateOf<String?>(null) }
    var deletingBookIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingDeleteBooks by remember { mutableStateOf(emptyList<Book>()) }
    var pendingDeleteMode by remember { mutableStateOf(BookDeleteMode.LOCAL_ONLY) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var metadataRepairBookIds by remember { mutableStateOf<Set<String>?>(null) }
    var showBatchMoveSheet by remember { mutableStateOf(false) }
    var tagTargetBook by remember { mutableStateOf<Book?>(null) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var coverTargetBook by remember { mutableStateOf<Book?>(null) }
    var coverSourceBook by remember { mutableStateOf<Book?>(null) }
    var moveTargetBook by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    var pendingArchiveBookId by remember { mutableStateOf<String?>(null) }
    val operationState by viewModel.uiState.collectAsState()
    LaunchedEffect(operationState.importMessage, operationState.error) {
        val message = operationState.error ?: operationState.importMessage
        if (message != null) {
            val text = if (operationState.error == null && operationState.archiveNoticePending) {
                message + "\n" + resources.getString(R.string.archive_book_location_hint)
            } else {
                message
            }
            AppToastBus.show(text)
            if (operationState.error != null) viewModel.clearError() else viewModel.clearImportMessage()
        }
    }
    LaunchedEffect(pendingArchiveBookId) {
        val id = pendingArchiveBookId ?: return@LaunchedEffect
        if (contextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
        }
        viewModel.archiveBook(id)
        pendingArchiveBookId = null
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val book = coverTargetBook
        coverTargetBook = null
        if (uri != null && book != null) viewModel.updateCustomCover(book, uri)
    }

    LaunchedEffect(deletingBookIds) {
        if (deletingBookIds.isNotEmpty()) {
            kotlinx.coroutines.delay(350)
            if (contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            viewModel.deleteBooks(pendingDeleteBooks, pendingDeleteMode)
            deletingBookIds = emptySet()
            pendingDeleteBooks = emptyList()
            pendingDeleteMode = BookDeleteMode.LOCAL_ONLY
            selectedBookIds = emptySet()
            isEditing = false
        }
    }
    LaunchedEffect(books) {
        val ids = books.mapTo(mutableSetOf()) { it.id }
        selectedBookIds = selectedBookIds.intersect(ids)
    }
    ConfigurableBackHandler(enabled = isEditing) {
        isEditing = false
        selectedBookIds = emptySet()
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        viewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (!success) return@moveBooksToFolder
            if (request.isBatch) {
                showBatchMoveSheet = false
                selectedBookIds = emptySet()
                isEditing = false
            } else {
                moveTargetBook = null
            }
            AppToastBus.show(resources.getString(R.string.folder_move_success, request.bookIds.size, request.targetName))
        }
    }

    fun requestBookMove(bookIds: Set<String>, targetFolderId: String?, isBatch: Boolean) {
        val targetName = targetFolderId
            ?.let { id -> viewModel.uiState.value.folders.firstOrNull { it.id == id }?.name }
            ?: resources.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(bookIds, targetFolderId, isBatch, targetName)
        if (viewModel.requiresCrossStorageMoveConfirmation(bookIds, targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    Column(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        ShelfPageHeader(
            title = title,
            onBack = {
                if (isEditing) {
                    isEditing = false
                    selectedBookIds = emptySet()
                } else onBack()
            },
            actions = {
                if (books.isNotEmpty()) {
                    ShelfTextButton(
                        text = stringResource(
                            if (isEditing) R.string.done else R.string.edit
                        ),
                        color = AppColors.Accent,
                        onClick = {
                            isEditing = !isEditing
                            if (!isEditing) selectedBookIds = emptySet()
                        }
                    )
                }
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.bookshelf_category_book_count, books.size),
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (isEditing) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.selected_books_count_compact, selectedBookIds.size),
                    color = AppColors.Accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                ShelfTextButton(
                    text = stringResource(
                        if (books.all { it.id in selectedBookIds }) R.string.selection_deselect_all
                        else R.string.select_all
                    ),
                    color = AppColors.Accent,
                    onClick = {
                        selectedBookIds = if (books.all { it.id in selectedBookIds }) emptySet()
                        else books.mapTo(LinkedHashSet()) { it.id }
                    }
                )
            }
        }
        if (isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectionEnabled = selectedBookIds.isNotEmpty()
                ShelfCircleButton(
                    icon = AppIcons.FolderSimple,
                    contentDescription = stringResource(R.string.move_books),
                    onClick = { showBatchMoveSheet = true },
                    enabled = selectionEnabled,
                    container = AppColors.BgGray,
                    bordered = false
                )
                ShelfCircleButton(
                    icon = AppIcons.Tag,
                    contentDescription = stringResource(R.string.tag_sheet_title),
                    onClick = { showBatchTagSheet = true },
                    enabled = selectionEnabled,
                    container = AppColors.BgGray,
                    bordered = false
                )
                ShelfCircleButton(
                    icon = AppIcons.TextT,
                    contentDescription = stringResource(R.string.book_metadata_repair_action),
                    onClick = { metadataRepairBookIds = selectedBookIds.toSet() },
                    enabled = selectionEnabled,
                    container = AppColors.BgGray,
                    bordered = false
                )
                ShelfCircleButton(
                    icon = AppIcons.DownloadSimple,
                    contentDescription = stringResource(R.string.book_export_action),
                    onClick = { exportBooks(books.filter { it.id in selectedBookIds }) },
                    enabled = selectionEnabled,
                    container = AppColors.BgGray,
                    bordered = false
                )
                ShelfCircleButton(
                    icon = AppIcons.Trash,
                    contentDescription = stringResource(R.string.delete),
                    onClick = {
                        pendingDeleteBooks = books.filter { it.id in selectedBookIds }
                        showDeleteConfirm = true
                    },
                    enabled = selectionEnabled,
                    container = AppColors.BgGray,
                    bordered = false,
                    tint = AppColors.Destructive
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            BookshelfCollection(
                layoutMode = layoutMode,
                books = books,
                tagNamesByBook = tagNamesByBook,
                isLoading = isLoading,
                deletingBookIds = deletingBookIds,
                isEditing = isEditing,
                selectedBookIds = selectedBookIds,
                contextMenuState = contextMenuState,
                syncedBookIds = syncedBookIds,
                downloadStates = viewModel.uiState.value.downloadStates,
                expandedListBookId = expandedListBookId,
                topPadding = 6.dp,
                bottomPadding = 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                onSelectionToggle = { book ->
                    selectedBookIds = if (book.id in selectedBookIds) {
                        selectedBookIds - book.id
                    } else {
                        selectedBookIds + book.id
                    }
                },
                onArchive = { viewModel.archiveBook(it.id) },
                onExpandedBookChange = { expandedListBookId = it },
                onBookClick = { book, _ -> onOpenBook(book) },
                onAddBook = {},
                onEditInfo = { editingBook = it },
                onBookDetails = { book -> BookDetailsActivity.start(context, book.id) },
                onMoveToFolder = { book -> moveTargetBook = book },
                onDelete = {
                    pendingDeleteBooks = listOf(it)
                    showDeleteConfirm = true
                },
                onFavorite = { viewModel.updateBook(it.copy(isFavorite = !it.isFavorite)) },
                onCustomCover = { coverSourceBook = it },
                onRemoveCustomCover = viewModel::removeCustomCover,
                onTags = { tagTargetBook = it },
                onBookmarksNotes = {
                    context.startActivity(
                        Intent(context, BookNotesActivity::class.java).putExtra("bookId", it.id)
                    )
                },
                onExportBook = { book ->
                    expandedListBookId = null
                    exportBooks(listOf(book))
                },
                showAddBook = false,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    BookContextMenuOverlay(
        state = contextMenuState,
        onArchive = { pendingArchiveBookId = it.id },
        onExportBook = { exportBooks(listOf(it)) },
        onDelete = {
            pendingDeleteBooks = listOf(it)
            showDeleteConfirm = true
        },
        onFavorite = { viewModel.updateBook(it.copy(isFavorite = !it.isFavorite)) },
        onPin = { viewModel.updateBook(it.copy(isPinned = !it.isPinned)) },
        onCustomCover = { coverSourceBook = it },
        onRemoveCustomCover = viewModel::removeCustomCover,
        onBookmarksNotes = {
            context.startActivity(
                Intent(context, BookNotesActivity::class.java).putExtra("bookId", it.id)
            )
        },
        onTags = { tagTargetBook = it },
        onEditInfo = { editingBook = it },
        onBookDetails = { book -> BookDetailsActivity.start(context, book.id) },
        onToggleReadStatus = { book -> viewModel.updateBook(book.toggleReadStatus()) },
        onMoveToFolder = { book -> moveTargetBook = book }
    )

    coverSourceBook?.let { sourceBook ->
        CustomCoverSourceSheet(
            book = sourceBook,
            onDismiss = { coverSourceBook = null },
            onPickImage = {
                coverSourceBook = null
                coverTargetBook = sourceBook
                runCatching { coverPicker.launch("image/*") }
            },
            onWebSearch = {
                coverSourceBook = null
                runCatching { CoverSearchActivity.start(context, sourceBook.id, sourceBook.title) }
            }
        )
    }

    tagTargetBook?.let { book ->
        BookTagBottomSheet(
            bookId = book.id,
            tags = tags,
            selectedTagIds = tagIdsByBook[book.id].orEmpty(),
            onDismiss = { tagTargetBook = null },
            onTagCheckedChange = { tag, checked -> viewModel.setBookTag(book.id, tag.id, checked) },
            onCreateTag = { name, parentId -> viewModel.createAndAssignTag(book.id, name, parentId) },
            onDeleteTag = { tag, deleteChildren -> viewModel.deleteTag(tag.id, deleteChildren) }
        )
    }
    metadataRepairBookIds?.let { bookIds ->
        BookMetadataRepairSheet(bookIds, viewModel, onDismiss = { metadataRepairBookIds = null })
    }

    if (showBatchTagSheet) {
        BatchBookTagSheet(
            bookIds = selectedBookIds,
            tags = tags,
            selectedBookCount = selectedBookIds.size,
            onDismiss = { showBatchTagSheet = false },
            onCreateTag = { name -> viewModel.createAndAssignTagToBooks(selectedBookIds, name) },
            onApply = { tagIds ->
                tagIds.forEach { viewModel.addTagToBooks(selectedBookIds, it) }
                showBatchTagSheet = false
            }
        )
    }
    if (showBatchMoveSheet) {
        FolderMoveSheet(
            folders = viewModel.uiState.value.folders,
            selectedBookCount = selectedBookIds.size,
            sourceFolderId = "__mixed_category__",
            onDismiss = { showBatchMoveSheet = false },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetFolderId -> requestBookMove(selectedBookIds, targetFolderId, isBatch = true) }
        )
    }
    moveTargetBook?.let { targetBook ->
        val sourceFolderId = viewModel.uiState.value.bookFolderLinks
            .firstOrNull { it.bookId == targetBook.id }?.folderId
        FolderMoveSheet(
            folders = viewModel.uiState.value.folders,
            selectedBookCount = 1,
            sourceFolderId = sourceFolderId,
            onDismiss = { moveTargetBook = null },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetFolderId -> requestBookMove(setOf(targetBook.id), targetFolderId, isBatch = false) }
        )
    }
    pendingCrossStorageMove?.let { request ->
        MochiDialog(
            visible = true,
            onDismissRequest = { pendingCrossStorageMove = null },
            title = stringResource(R.string.folder_cross_storage_confirmation_title),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.confirm),
                    role = MochiDialogActionRole.Primary,
                    onClick = {
                        pendingCrossStorageMove = null
                        completeBookMove(request, allowCrossStorageMove = true)
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { pendingCrossStorageMove = null }
                )
            )
        ) {
            Text(
                text = stringResource(R.string.folder_cross_storage_confirmation_message),
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
    editingBook?.let { book ->
        CategoryEditBookDialog(
            book = book,
            onDismiss = { editingBook = null },
            onConfirm = { title, author ->
                viewModel.updateBook(book.copy(title = title, author = author))
                editingBook = null
            }
        )
    }
    if (showDeleteConfirm) {
        val targets = pendingDeleteBooks.ifEmpty { books.filter { it.id in selectedBookIds } }
        CloudAwareBookDeleteDialog(
            bookCount = targets.size,
            hasRemoteBooks = targets.any { it.remoteFileName != null },
            hasLocalCopies = targets.any { !it.isCloudOnly },
            onDismiss = {
                showDeleteConfirm = false
                pendingDeleteBooks = emptyList()
            },
            onDelete = { mode ->
                if (mode == BookDeleteMode.CLOUD_ONLY) {
                    viewModel.deleteBooks(targets, mode)
                    pendingDeleteBooks = emptyList()
                    selectedBookIds = emptySet()
                    isEditing = false
                } else {
                    pendingDeleteMode = mode
                    pendingDeleteBooks = targets
                    deletingBookIds = targets.mapTo(mutableSetOf()) { it.id }
                }
                showDeleteConfirm = false
            }
        )
    }
}

@Composable
private fun CategoryEditBookDialog(book: Book, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var title by remember(book.id) { mutableStateOf(book.title) }
    var author by remember(book.id) { mutableStateOf(book.author) }
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.edit_book_info),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.confirm),
                role = MochiDialogActionRole.Primary,
                enabled = title.trim().isNotEmpty(),
                onClick = { onConfirm(title.trim(), author.trim()) }
            )
        )
    ) {
        Text(
            text = stringResource(R.string.book_title_label),
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        MochiTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = stringResource(R.string.book_title_original_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.book_author_label),
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        MochiTextField(
            value = author,
            onValueChange = { author = it },
            placeholder = stringResource(R.string.book_author_original_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
