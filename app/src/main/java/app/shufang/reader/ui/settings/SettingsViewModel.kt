@file:Suppress("LongParameterList", "TooGenericExceptionCaught")

package app.shufang.reader.ui.settings

import app.shufang.reader.ui.components.AppToastBus

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.model.normalizeAppAccentHex
import app.shufang.reader.domain.model.AppFontSize
import app.shufang.reader.domain.model.AppUiIconStyle
import app.shufang.reader.domain.model.BookOpenTransition
import app.shufang.reader.domain.model.CatalogProgressScope
import app.shufang.reader.domain.model.LongPressSelectionRange
import app.shufang.reader.domain.model.LiquidGlassStyle
import app.shufang.reader.domain.model.LiquidGlassSamplingQuality
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.FileUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import app.shufang.reader.domain.model.ReaderControlSettings
import app.shufang.reader.domain.model.SelectionMenuSettings
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import app.shufang.reader.tts.ExternalTtsConfig
import app.shufang.reader.tts.ExternalTtsAudioCache
import app.shufang.reader.tts.ExternalTtsEndpointValidator
import app.shufang.reader.tts.ExternalTtsException
import app.shufang.reader.tts.ExternalTtsProtocol
import app.shufang.reader.tts.ExternalTtsSettings
import app.shufang.reader.tts.ExternalTtsEngine
import app.shufang.reader.tts.ExternalTtsTokenStore
import app.shufang.reader.tts.TtsController
import app.shufang.reader.tts.TtsEngine
import app.shufang.reader.tts.TtsProviderSelection
import app.shufang.reader.tts.FloatingSubtitleSettings
import app.shufang.reader.service.FloatingSubtitleOverlayController
import app.shufang.reader.data.backup.BackupArchiveManager
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupException
import app.shufang.reader.util.parser.TxtTocRule
import app.shufang.reader.util.parser.TxtTocRuleImportResult
import app.shufang.reader.util.parser.TxtTocRuleKey
import app.shufang.reader.replacement.ReplacementRule
import app.shufang.reader.domain.model.HighlightRule
import app.shufang.reader.privacy.HiddenLibraryPasscodeStore
import app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.security.KeyStore

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val dataStoreManager: DataStoreManager,
    private val bookRepository: BookRepository,
    private val externalTtsTokenStore: ExternalTtsTokenStore,
    private val externalTtsEngine: ExternalTtsEngine,
    private val ttsEngine: TtsEngine,
    private val ttsController: TtsController,
    private val externalTtsAudioCache: ExternalTtsAudioCache,
    private val webdavSyncManager: app.shufang.reader.data.sync.WebdavSyncManager,
    private val webdavTokenStore: app.shufang.reader.data.local.WebdavTokenStore,
    private val webdavAutoSyncScheduler: app.shufang.reader.data.sync.WebdavAutoSyncScheduler,
    private val floatingSubtitleOverlayController: FloatingSubtitleOverlayController,
    private val backupArchiveManager: BackupArchiveManager,
    internal val backupSchedule: app.shufang.reader.data.backup.BackupSchedule,
    private val dictionaryRepository: app.shufang.reader.dictionary.DictionaryRepository,
    private val highlightRuleRepository: app.shufang.reader.domain.repository.HighlightRuleRepository,
    private val openingSnapshotStore: app.shufang.reader.ui.reader.ReaderOpeningSnapshotStore,
    private val database: AppDatabase,
    private val hiddenLibraryPasscodeStore: HiddenLibraryPasscodeStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val txtTocCustomRules: kotlinx.coroutines.flow.Flow<List<TxtTocRule>> = dataStoreManager.txtTocCustomRules()
    val txtTocThirdPartyRules: kotlinx.coroutines.flow.Flow<List<TxtTocRule>> =
        dataStoreManager.txtTocThirdPartyRules()

    /** Shows the change at once; the DataStore flow then confirms the persisted value. */
    fun saveSelectionMenuItems(settings: SelectionMenuSettings) {
        _uiState.update { state -> state.copy(selectionMenuItems = settings) }
        viewModelScope.launch { dataStoreManager.saveSelectionMenuItems(settings) }
    }

    /**
     * Reader menu and tap-zone customization, edited from the customization pages. Null until the
     * stored value is read, so an editor never starts from defaults and overwrites it.
     */
    val readerControlSettings: StateFlow<ReaderControlSettings?> =
        dataStoreManager.readerControlSettings
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveReaderControlSettings(settings: ReaderControlSettings) {
        viewModelScope.launch { dataStoreManager.saveReaderControlSettings(settings) }
    }

    internal val catalogProgressScope = dataStoreManager.catalogProgressScope
        .stateIn(viewModelScope, SharingStarted.Eagerly, CatalogProgressScope.BOOK)

    internal fun saveCatalogProgressScope(scope: CatalogProgressScope) {
        viewModelScope.launch { dataStoreManager.saveCatalogProgressScope(scope) }
    }

    fun saveLongPressSelectionRange(range: LongPressSelectionRange) {
        _uiState.update { it.copy(longPressSelectionRange = range) }
        viewModelScope.launch { dataStoreManager.saveLongPressSelectionRange(range) }
    }

    // ---- Rule management pages ----------------------------------------------------------

    internal val replacementDefaults = dataStoreManager.replacementDefaults()
    internal suspend fun changeDefaults(change: (app.shufang.reader.replacement.BookReplacementRules) ->
        app.shufang.reader.replacement.BookReplacementRules) = dataStoreManager.changeReplacementDefaults(change)

    internal val replacementLibrary = dataStoreManager.replacementLibrary()
    internal val ruleEditorFonts = dataStoreManager.customFonts

    internal suspend fun updateReplacementRule(rule: ReplacementRule) =
        dataStoreManager.updateReplacementDefinition(rule)

    internal suspend fun moveReplacementRule(id: String, delta: Int) =
        dataStoreManager.moveReplacementDefinition(id, delta)

    internal suspend fun deleteReplacementRules(ids: Set<String>) = dataStoreManager.deleteReplacementDefinitions(ids)

    internal fun importReplacementRules(
        payload: String,
        onResult: (Result<app.shufang.reader.replacement.ReplacementImportCounts>) -> Unit
    ) {
        viewModelScope.launch { onResult(runCatching { dataStoreManager.importReplacementRules(payload) }) }
    }

    internal fun exportReplacementRules(ids: Set<String>?, onResult: (String) -> Unit) {
        viewModelScope.launch { onResult(dataStoreManager.exportReplacementRules(ids)) }
    }

    internal fun exportTxtTocRules(keys: Set<TxtTocRuleKey>?, onResult: (String) -> Unit) {
        viewModelScope.launch { onResult(dataStoreManager.exportTxtTocRules(keys)) }
    }

    internal suspend fun deleteTxtTocRules(keys: Set<TxtTocRuleKey>) =
        dataStoreManager.deleteTxtTocRules(keys)

    internal suspend fun updateTxtTocRule(rule: TxtTocRule) = dataStoreManager.updateTxtTocRule(rule)

    internal suspend fun moveTxtTocRule(rule: TxtTocRule, delta: Int) =
        dataStoreManager.moveTxtTocRule(rule.id, rule.dialect, delta)

    val highlightRules: kotlinx.coroutines.flow.Flow<List<HighlightRule>> =
        highlightRuleRepository.observeAllRules()

    suspend fun deleteHighlightRules(ids: Set<String>) = highlightRuleRepository.deleteRules(ids)

    internal suspend fun updateHighlightRule(rule: HighlightRule) =
        highlightRuleRepository.updateRuleDefinition(rule)

    internal suspend fun moveHighlightRule(id: String, delta: Int) = highlightRuleRepository.moveDefaultRule(id, delta)

    suspend fun analyzeHighlightImport(bytes: ByteArray): app.shufang.reader.highlight.HighlightRuleImportAnalysis =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            app.shufang.reader.highlight.HighlightRuleImportPlanner.analyze(
                highlightRuleRepository.observeAllRules().first(),
                app.shufang.reader.highlight.HighlightRuleCodec.decode(bytes)
            )
        }

    suspend fun importHighlightRules(bytes: ByteArray, replaceConflicts: Boolean): app.shufang.reader.ui.reader.HighlightRuleImportResult {
        val incoming = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            app.shufang.reader.highlight.HighlightRuleCodec.decode(bytes)
        }
        val plan = app.shufang.reader.highlight.HighlightRuleImportPlanner.plan(
            current = highlightRuleRepository.observeAllRules().first(),
            incoming = incoming,
            replaceConflicts = replaceConflicts,
            importedName = { context.getString(R.string.highlight_rule_imported_name, it) }
        )
        highlightRuleRepository.saveRules(plan.rulesToSave)
        return app.shufang.reader.ui.reader.HighlightRuleImportResult(plan.rulesToSave.size, plan.skipped, plan.conflicts)
    }

    suspend fun exportHighlightRules(ids: Set<String>?, asZip: Boolean): ByteArray {
        val rules = highlightRuleRepository.observeAllRules().first().filter { ids == null || it.id in ids }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            if (asZip) app.shufang.reader.highlight.HighlightRuleCodec.encodeZip(rules)
            else app.shufang.reader.highlight.HighlightRuleCodec.encodeJson(rules)
        }
    }

    fun saveTxtTocCustomRules(rules: List<TxtTocRule>) {
        viewModelScope.launch { dataStoreManager.saveTxtTocCustomRules(rules) }
    }

    fun saveTxtTocThirdPartyRules(rules: List<TxtTocRule>) {
        viewModelScope.launch { dataStoreManager.saveTxtTocThirdPartyRules(rules) }
    }

    fun importTxtTocRules(payload: String, onResult: (Result<TxtTocRuleImportResult>) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching { dataStoreManager.importTxtTocRules(payload) }
            onResult(result)
        }
    }

    /** Imports the compatible rule preset shipped in the APK. Returns the imported rule count. */
    fun importTxtTocCompatibilityPreset(onResult: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching { dataStoreManager.importTxtTocCompatibilityPreset() }
            onResult(result)
        }
    }

    fun clearTxtTocThirdPartyRules() {
        viewModelScope.launch { dataStoreManager.clearTxtTocThirdPartyRules() }
    }

    val txtTocCompatNoticeAcknowledged: kotlinx.coroutines.flow.Flow<Boolean> =
        dataStoreManager.txtTocCompatNoticeAcknowledged()

    fun acknowledgeTxtTocCompatNotice() {
        viewModelScope.launch { dataStoreManager.acknowledgeTxtTocCompatNotice() }
    }

    fun exportTxtTocRules(onResult: (String) -> Unit) {
        viewModelScope.launch { onResult(dataStoreManager.exportTxtTocRules()) }
    }

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            nickname = context.getString(R.string.default_nickname),
            shufangEasterEggUnlocked = app.shufang.reader.util.LaunchThemeController.themeSnapshot(context).easterEggUnlocked
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var predictiveBackVisualOverride: Boolean? = null
    private var predictiveBackTransitionJob: Job? = null
    private var externalTtsCacheLimitJob: Job? = null
    private val storageRefreshMutex = Mutex()

    init {
        collectAllPreferences()
        calculateStorageBreakdown()
        refreshInstalledTtsEngines()
    }

    private fun collectAllPreferences() {
        dataStoreManager.selectionMenuItems
            .onEach { settings -> _uiState.update { state -> state.copy(selectionMenuItems = settings) } }
            .launchIn(viewModelScope)
        viewModelScope.launch {
            dataStoreManager.longPressSelectionRange.collectLatest { range ->
                _uiState.update { it.copy(longPressSelectionRange = range) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.avatarUri.collectLatest { uri ->
                _uiState.value = _uiState.value.copy(avatarUri = uri)
            }
        }
        viewModelScope.launch {
            webdavSyncManager.isSyncing.collectLatest { syncing ->
                _uiState.value = _uiState.value.copy(isWebdavSyncing = syncing)
            }
        }
        viewModelScope.launch {
            dataStoreManager.nickname.collectLatest { name ->
                _uiState.value = _uiState.value.copy(nickname = name)
            }
        }
        viewModelScope.launch {
            dataStoreManager.fontSize.collectLatest { value ->
                _uiState.value = _uiState.value.copy(fontSize = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.defaultRenderMode.collectLatest { mode ->
                _uiState.update { it.copy(defaultRenderMode = mode) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.lineHeight.collectLatest { value ->
                _uiState.value = _uiState.value.copy(lineHeight = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.letterSpacing.collectLatest { value ->
                _uiState.value = _uiState.value.copy(letterSpacing = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.fontType.collectLatest { value ->
                _uiState.value = _uiState.value.copy(fontType = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginHoriz.collectLatest { value ->
                _uiState.value = _uiState.value.copy(marginHoriz = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginVert.collectLatest { value ->
                _uiState.value = _uiState.value.copy(marginVert = value)
            }
        }
        viewModelScope.launch {
            dataStoreManager.appIconStyle.collectLatest { style ->
                _uiState.value = _uiState.value.copy(appIconStyle = style)
            }
        }
        viewModelScope.launch {
            dataStoreManager.appUiIconStyle.collectLatest { style ->
                _uiState.update { it.copy(appUiIconStyle = style) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.appTheme.collectLatest { theme ->
                _uiState.value = _uiState.value.copy(appTheme = theme)
            }
        }
        viewModelScope.launch {
            dataStoreManager.shufangEasterEggUnlocked.collectLatest { unlocked ->
                _uiState.value = _uiState.value.copy(shufangEasterEggUnlocked = unlocked)
            }
        }
        viewModelScope.launch {
            dataStoreManager.startupScreen.collectLatest { screen ->
                _uiState.value = _uiState.value.copy(startupScreen = screen)
            }
        }
        viewModelScope.launch {
            dataStoreManager.appAccentColor.collectLatest { color ->
                _uiState.value = _uiState.value.copy(appAccentColor = color)
            }
        }
        viewModelScope.launch {
            dataStoreManager.appFontSize.collectLatest { size ->
                _uiState.update { it.copy(appFontSize = size) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.globalFontMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(globalFontMode = mode)
                syncGlobalFontMarker(mode, _uiState.value.customFonts)
            }
        }
        viewModelScope.launch {
            dataStoreManager.customFonts.collectLatest { fonts ->
                _uiState.value = _uiState.value.copy(customFonts = fonts)
                syncGlobalFontMarker(_uiState.value.globalFontMode, fonts)
            }
        }
        viewModelScope.launch {
            dataStoreManager.reduceTransparencyEnabled.collectLatest { enabled ->
                _uiState.update { it.copy(reduceTransparencyEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.liquidGlassSamplingQuality.collectLatest { quality ->
                _uiState.update { it.copy(liquidGlassSamplingQuality = quality) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.liquidGlassStyle.collectLatest { style ->
                _uiState.update { it.copy(liquidGlassStyle = style) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.liquidGlassTransparency.collectLatest { transparency ->
                _uiState.value = _uiState.value.copy(liquidGlassTransparency = transparency)
            }
        }
        viewModelScope.launch {
            dataStoreManager.liquidGlassHdrHighlightEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(liquidGlassHdrHighlightEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.cardOutlinesEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(cardOutlinesEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.darkMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(darkMode = mode)
            }
        }
        viewModelScope.launch {
            dataStoreManager.motionPreference.collectLatest { preference ->
                _uiState.value = _uiState.value.copy(motionPreference = preference)
            }
        }
        viewModelScope.launch {
            dataStoreManager.menuAnimationStyle.collectLatest { style ->
                _uiState.value = _uiState.value.copy(menuAnimationStyle = style)
            }
        }
        viewModelScope.launch {
            dataStoreManager.entranceAnimationsEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(entranceAnimationsEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.bookOpenTransition.collectLatest { transition ->
                _uiState.value = _uiState.value.copy(bookOpenTransition = transition)
            }
        }
        viewModelScope.launch {
            dataStoreManager.eInkModeEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(eInkModeEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.coverReadingProgressEnabled.collectLatest { enabled ->
                _uiState.update { it.copy(coverReadingProgressEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            dataStoreManager.twoPageSpreadEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(twoPageSpreadEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.predictiveBackEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(
                    predictiveBackEnabled = predictiveBackVisualOverride ?: enabled
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.splashEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(splashEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerTheme.collectLatest { theme ->
                _uiState.value = _uiState.value.copy(readerTheme = theme)
            }
        }
        viewModelScope.launch {
            dataStoreManager.dailyGoal.collectLatest { goal ->
                _uiState.value = _uiState.value.copy(dailyGoal = goal)
            }
        }
        viewModelScope.launch {
            dataStoreManager.acceptedTermsVersion.collectLatest { version ->
                _uiState.value = _uiState.value.copy(
                    updateCheck = _uiState.value.updateCheck.copy(acceptedTermsVersion = version)
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.acceptedPrivacyVersion.collectLatest { version ->
                _uiState.value = _uiState.value.copy(
                    updateCheck = _uiState.value.updateCheck.copy(acceptedPrivacyVersion = version)
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.appUpdateChannel.collectLatest { channel ->
                _uiState.value = _uiState.value.copy(
                    updateCheck = _uiState.value.updateCheck.copy(channel = channel)
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.externalTtsSettings.collectLatest { settings ->
                _uiState.value = _uiState.value.copy(
                    externalTtsSettings = settings,
                    externalTtsHasToken = externalTtsTokenStore.hasToken(),
                    externalTtsSettingsLoaded = true
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.externalTtsCacheLimitMb.collectLatest { limitMb ->
                _uiState.update { state ->
                    state.copy(
                        storageInfo = state.storageInfo.copy(externalTtsCacheLimitMb = limitMb)
                    )
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.webdavConfig.collectLatest { config ->
                _uiState.value = _uiState.value.copy(
                    webdavConfig = config,
                    webdavHasToken = webdavTokenStore.hasToken()
                )
            }
        }
        viewModelScope.launch {
            combine(
                dataStoreManager.customHighlightPalettes,
                dataStoreManager.activeHighlightPaletteId
            ) { palettes, activeId -> palettes to activeId }
                .collectLatest { (palettes, activeId) ->
                    val selected = palettes.firstOrNull { it.id == activeId }
                        ?: palettes.firstOrNull()?.takeIf {
                            it.id == "legacy" && (activeId == null || activeId == "legacy")
                    }
                    _uiState.value = _uiState.value.copy(
                        customHighlightColors = selected?.normalizedColors?.filterNotNull().orEmpty(),
                        customHighlightPalettes = palettes,
                        activeHighlightPaletteId = activeId
                    )
                    app.shufang.reader.ui.reader.updateHighlightPalettes(palettes, activeId)
                }
        }
        viewModelScope.launch {
            dataStoreManager.floatingSubtitleSettings.collectLatest { settings ->
                _uiState.value = _uiState.value.copy(floatingSubtitleSettings = settings)
            }
        }
        viewModelScope.launch {
            dataStoreManager.ttsProviderSelection.collectLatest { selection ->
                _uiState.value = _uiState.value.copy(ttsProviderSelection = selection)
            }
        }
        viewModelScope.launch {
            dataStoreManager.ttsStartChoice.collectLatest { choice ->
                _uiState.value = _uiState.value.copy(ttsStartChoice = choice)
            }
        }
        viewModelScope.launch {
            dataStoreManager.ttsAllowConcurrentPlayback.collectLatest { allow ->
                _uiState.value = _uiState.value.copy(ttsAllowConcurrentPlayback = allow)
            }
        }
        viewModelScope.launch {
            dataStoreManager.ttsContinueOnReaderExit.collectLatest { choice ->
                _uiState.value = _uiState.value.copy(ttsContinueOnReaderExit = choice)
            }
        }
        viewModelScope.launch {
            dataStoreManager.ttsReaderResumeChoice.collectLatest { choice ->
                _uiState.value = _uiState.value.copy(ttsReaderResumeChoice = choice)
            }
        }
        viewModelScope.launch {
            dataStoreManager.bodyFontWeight.collectLatest { bodyFontWeight ->
                _uiState.value = _uiState.value.copy(bodyFontWeight = bodyFontWeight)
            }
        }
        viewModelScope.launch {
            dataStoreManager.applyToBodyOnly.collectLatest { applyToBodyOnly ->
                _uiState.value = _uiState.value.copy(applyToBodyOnly = applyToBodyOnly)
            }
        }
    }

    // ─── 个人信息 ───

    fun saveAvatar(avatarPath: String) {
        viewModelScope.launch {
            dataStoreManager.saveAvatarUri(avatarPath)
            _uiState.value = _uiState.value.copy(avatarUri = avatarPath)
        }
    }

    fun saveNickname(name: String) {
        viewModelScope.launch {
            dataStoreManager.saveNickname(name)
            _uiState.value = _uiState.value.copy(nickname = name)
        }
    }

    fun saveCustomHighlightColors(colors: List<String>) {
        viewModelScope.launch {
            dataStoreManager.saveCustomHighlightColors(colors)
            _uiState.value = _uiState.value.copy(customHighlightColors = colors)
        }
    }

    fun saveCustomHighlightPalettes(
        palettes: List<app.shufang.reader.domain.model.HighlightPalette>
    ) {
        viewModelScope.launch {
            dataStoreManager.saveCustomHighlightPalettes(palettes)
            _uiState.value = _uiState.value.copy(customHighlightPalettes = palettes)
        }
    }

    fun saveActiveHighlightPalette(id: String?) {
        viewModelScope.launch {
            dataStoreManager.saveActiveHighlightPaletteId(id)
            _uiState.value = _uiState.value.copy(activeHighlightPaletteId = id)
        }
    }

    fun saveFloatingSubtitleSettings(settings: FloatingSubtitleSettings) {
        val normalized = settings.normalized()
        _uiState.value = _uiState.value.copy(floatingSubtitleSettings = normalized)
        floatingSubtitleOverlayController.preview(normalized)
        viewModelScope.launch {
            dataStoreManager.saveFloatingSubtitleSettings(normalized)
        }
    }

    fun previewFloatingSubtitleSettings(settings: FloatingSubtitleSettings) {
        floatingSubtitleOverlayController.preview(settings.normalized())
    }

    fun setFloatingSubtitlePreviewActive(active: Boolean) {
        floatingSubtitleOverlayController.setPreviewActive(active)
    }

    fun refreshFloatingSubtitlePermission() {
        floatingSubtitleOverlayController.refreshPermission()
    }

    // ─── 阅读设置 ───

    fun saveDefaultRenderMode(mode: app.shufang.reader.util.epub.EpubRenderMode) {
        viewModelScope.launch { dataStoreManager.saveDefaultRenderMode(mode) }
    }

    fun saveFontSize(value: Float) {
        viewModelScope.launch {
            dataStoreManager.saveFontSize(value)
            _uiState.value = _uiState.value.copy(fontSize = value)
        }
    }

    fun saveLineHeight(value: Float) {
        viewModelScope.launch {
            dataStoreManager.saveLineHeight(value)
            _uiState.value = _uiState.value.copy(lineHeight = value)
        }
    }

    fun saveLetterSpacing(value: Float) {
        viewModelScope.launch {
            dataStoreManager.saveLetterSpacing(value)
            _uiState.value = _uiState.value.copy(letterSpacing = value)
        }
    }

    fun saveFontType(value: String) {
        viewModelScope.launch {
            dataStoreManager.saveFontType(value)
            _uiState.value = _uiState.value.copy(fontType = value)
        }
    }

    fun saveMarginHoriz(value: Float) {
        viewModelScope.launch {
            dataStoreManager.saveMarginHoriz(value)
            _uiState.value = _uiState.value.copy(marginHoriz = value)
        }
    }

    fun saveMarginVert(value: Float) {
        viewModelScope.launch {
            dataStoreManager.saveMarginVert(value)
            _uiState.value = _uiState.value.copy(marginVert = value)
        }
    }

    // ─── 显示与外观 ───

    fun saveAppUiIconStyle(style: String) {
        val normalized = AppUiIconStyle.normalize(style)
        if (_uiState.value.appUiIconStyle == normalized) return
        _uiState.update { it.copy(appUiIconStyle = normalized) }
        viewModelScope.launch { dataStoreManager.saveAppUiIconStyle(normalized) }
    }

    fun saveAppTheme(theme: String) {
        if (theme == "lumi_chan" && !_uiState.value.shufangEasterEggUnlocked) {
            AppToastBus.show("诶？这是什么Σ(°△°|||)︴")
            return
        }
        if (_uiState.value.appTheme == theme) return
        _uiState.value = _uiState.value.copy(appTheme = theme)
        viewModelScope.launch {
            dataStoreManager.saveAppTheme(theme)
        }
    }

    fun saveStartupScreen(screen: String) {
        val normalized = DataStoreManager.normalizeStartupScreen(screen)
        if (_uiState.value.startupScreen == normalized) return
        _uiState.value = _uiState.value.copy(startupScreen = normalized)
        viewModelScope.launch {
            dataStoreManager.saveStartupScreen(normalized)
        }
    }

    fun saveTtsProviderSelection(selection: TtsProviderSelection) {
        viewModelScope.launch {
            if (_uiState.value.ttsProviderSelection != selection) {
                ttsController.interrupt()
                dataStoreManager.saveTtsProviderSelection(selection)
            }
        }
    }

    fun saveTtsStartChoice(choice: app.shufang.reader.tts.TtsStartChoice?) {
        viewModelScope.launch { dataStoreManager.saveTtsStartChoice(choice) }
    }

    fun saveTtsAllowConcurrentPlayback(allow: Boolean) {
        viewModelScope.launch { dataStoreManager.saveTtsAllowConcurrentPlayback(allow) }
    }

    fun saveTtsContinueOnReaderExit(choice: Boolean?) {
        viewModelScope.launch { dataStoreManager.saveTtsContinueOnReaderExit(choice) }
    }

    fun saveTtsReaderResumeChoice(choice: app.shufang.reader.tts.TtsReaderResumeChoice?) {
        viewModelScope.launch { dataStoreManager.saveTtsReaderResumeChoice(choice) }
    }

    fun refreshInstalledTtsEngines() {
        _uiState.value = _uiState.value.copy(
            installedTtsEngines = ttsEngine.getInstalledEngines()
        )
    }

    fun saveAppAccentColor(color: String) {
        val normalized = normalizeAppAccentHex(color)
        if (_uiState.value.appAccentColor == normalized) return
        _uiState.value = _uiState.value.copy(appAccentColor = normalized)
        viewModelScope.launch {
            dataStoreManager.saveAppAccentColor(normalized)
        }
    }

    fun saveAppFontSize(value: String) {
        val size = AppFontSize.fromStoredValue(value)
        if (_uiState.value.appFontSize == size) return
        _uiState.update { it.copy(appFontSize = size) }
        viewModelScope.launch { dataStoreManager.saveAppFontSize(size) }
    }

    fun saveGlobalFontMode(mode: String) {
        val normalized = app.shufang.reader.ui.theme.GlobalFontMode.normalize(mode)
        if (_uiState.value.globalFontMode == normalized) return
        _uiState.value = _uiState.value.copy(globalFontMode = normalized)
        syncGlobalFontMarker(normalized, _uiState.value.customFonts)
        viewModelScope.launch {
            dataStoreManager.saveGlobalFontMode(normalized)
        }
    }

    private fun syncGlobalFontMarker(mode: String, fonts: List<app.shufang.reader.domain.model.CustomFontPreset>) {
        val path = fonts.firstOrNull { it.fontTypeKey == mode }?.path
        app.shufang.reader.util.GlobalFontMarker.update(context, mode, path)
    }

    /** 从系统文件选择器导入 .ttf / .otf 到与阅读器共用的自定义字体池，并刷新「全局字体」选项。 */
    fun importGlobalFont(uri: Uri) {
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) {
                app.shufang.reader.util.CustomFontImporter.displayNameFromUri(context, uri)
            }
            val preset = withContext(Dispatchers.IO) {
                app.shufang.reader.util.CustomFontImporter.importFromUri(context, uri, displayName)
            }
            if (preset == null) {
                AppToastBus.show(context.getString(R.string.minimal_font_import_failed))
                return@launch
            }
            val updated = dataStoreManager.customFonts.first() + preset
            dataStoreManager.saveCustomFonts(updated)
            _uiState.value = _uiState.value.copy(customFonts = updated)
            AppToastBus.show(
                context.getString(R.string.minimal_font_import_success, preset.displayName(displayName))
            )
        }
    }

    /** 删除自定义字体文件并从字体池移除；若正被「全局字体」使用则回退为默认字体。 */
    fun deleteGlobalFont(id: String) {
        viewModelScope.launch {
            val fonts = dataStoreManager.customFonts.first()
            val target = fonts.firstOrNull { it.id == id } ?: return@launch
            val updated = fonts.filter { it.id != id }
            dataStoreManager.saveCustomFonts(updated)
            withContext(Dispatchers.IO) { runCatching { File(target.path).delete() } }
            val currentMode = _uiState.value.globalFontMode
            val repairedMode = if (currentMode == target.fontTypeKey) {
                app.shufang.reader.ui.theme.GlobalFontMode.DEFAULT
            } else currentMode
            if (repairedMode != currentMode) {
                dataStoreManager.saveGlobalFontMode(repairedMode)
            }
            _uiState.value = _uiState.value.copy(customFonts = updated, globalFontMode = repairedMode)
            syncGlobalFontMarker(repairedMode, updated)
            val fallback = context.getString(R.string.minimal_font_custom_summary)
            AppToastBus.show(context.getString(R.string.minimal_font_deleted, target.displayName(fallback)))
        }
    }

    fun saveReduceTransparencyEnabled(enabled: Boolean) {
        _uiState.update { it.copy(reduceTransparencyEnabled = enabled) }
        viewModelScope.launch {
            dataStoreManager.saveReduceTransparencyEnabled(enabled)
        }
    }

    fun saveLiquidGlassSamplingQuality(value: String) {
        val quality = LiquidGlassSamplingQuality.fromStoredValue(value)
        if (_uiState.value.liquidGlassSamplingQuality == quality) return
        _uiState.update { it.copy(liquidGlassSamplingQuality = quality) }
        viewModelScope.launch { dataStoreManager.saveLiquidGlassSamplingQuality(quality) }
    }

    fun saveLiquidGlassStyle(value: String) {
        val style = LiquidGlassStyle.fromStoredValue(value)
        if (_uiState.value.liquidGlassStyle == style) return
        _uiState.update { it.copy(liquidGlassStyle = style) }
        viewModelScope.launch { dataStoreManager.saveLiquidGlassStyle(style) }
    }

    fun saveLiquidGlassTransparency(transparency: Float) {
        val clamped = transparency.coerceIn(0f, 1f)
        _uiState.value = _uiState.value.copy(liquidGlassTransparency = clamped)
        viewModelScope.launch {
            dataStoreManager.saveLiquidGlassTransparency(clamped)
        }
    }

    fun previewLiquidGlassTransparency(transparency: Float) {
        _uiState.value = _uiState.value.copy(
            liquidGlassTransparency = transparency.coerceIn(0f, 1f)
        )
    }

    fun saveLiquidGlassHdrHighlightEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(liquidGlassHdrHighlightEnabled = enabled)
        viewModelScope.launch {
            dataStoreManager.saveLiquidGlassHdrHighlightEnabled(enabled)
        }
    }

    fun saveCardOutlinesEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(cardOutlinesEnabled = enabled)
        viewModelScope.launch {
            dataStoreManager.saveCardOutlinesEnabled(enabled)
        }
    }

    fun saveDarkMode(mode: String) {
        if (_uiState.value.darkMode == mode) return
        _uiState.value = _uiState.value.copy(darkMode = mode)
        viewModelScope.launch {
            dataStoreManager.saveDarkMode(mode)
        }
    }

    fun saveBodyFontWeight(weight: Float) {
        val normalized = (weight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
        viewModelScope.launch {
            dataStoreManager.saveBodyFontWeight(normalized)
            _uiState.value = _uiState.value.copy(bodyFontWeight = normalized)
        }
    }

    fun saveApplyToBodyOnly(enabled: Boolean) {
        viewModelScope.launch {
            dataStoreManager.saveApplyToBodyOnly(enabled)
            _uiState.value = _uiState.value.copy(applyToBodyOnly = enabled)
        }
    }

    fun saveMotionPreference(preference: String) {
        val normalized = when (preference) {
            "fast" -> "fast"
            "reduced" -> "reduced"
            else -> "standard"
        }
        if (_uiState.value.motionPreference == normalized) return
        _uiState.value = _uiState.value.copy(
            motionPreference = normalized,
            entranceAnimationsEnabled = normalized != "reduced"
        )
        viewModelScope.launch {
            dataStoreManager.saveMotionPreference(normalized)
        }
    }

    fun saveEntranceAnimationsEnabled(enabled: Boolean) {
        if (_uiState.value.entranceAnimationsEnabled == enabled) return
        _uiState.value = _uiState.value.copy(entranceAnimationsEnabled = enabled)
        viewModelScope.launch {
            dataStoreManager.saveEntranceAnimationsEnabled(enabled)
        }
    }

    fun saveMenuAnimationStyle(style: String) {
        val normalized = app.shufang.reader.domain.model.MenuAnimationStyle.normalize(style)
        if (_uiState.value.menuAnimationStyle == normalized) return
        _uiState.value = _uiState.value.copy(menuAnimationStyle = normalized)
        viewModelScope.launch { dataStoreManager.saveMenuAnimationStyle(normalized) }
    }

    fun unlockShufangEasterEgg(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val succeeded = runCatching { dataStoreManager.unlockShufangEasterEgg() }.isSuccess
            if (succeeded) _uiState.update { it.copy(shufangEasterEggUnlocked = true) }
            onComplete(succeeded)
        }
    }

    fun saveBookOpenTransition(transition: String) {
        val normalized = BookOpenTransition.normalize(transition)
        if (_uiState.value.bookOpenTransition == normalized) return
        _uiState.value = _uiState.value.copy(bookOpenTransition = normalized)
        viewModelScope.launch {
            dataStoreManager.saveBookOpenTransition(normalized)
        }
    }

    fun saveEInkModeEnabled(enabled: Boolean) {
        if (_uiState.value.eInkModeEnabled == enabled) return
        _uiState.value = _uiState.value.copy(eInkModeEnabled = enabled)
        viewModelScope.launch {
            dataStoreManager.saveEInkModeEnabled(enabled)
        }
    }

    fun saveCoverReadingProgressEnabled(enabled: Boolean) {
        _uiState.update { it.copy(coverReadingProgressEnabled = enabled) }
        viewModelScope.launch {
            dataStoreManager.saveCoverReadingProgressEnabled(enabled)
        }
    }

    fun saveTwoPageSpreadEnabled(enabled: Boolean) {
        if (_uiState.value.twoPageSpreadEnabled == enabled) return
        _uiState.value = _uiState.value.copy(twoPageSpreadEnabled = enabled)
        viewModelScope.launch {
            dataStoreManager.saveTwoPageSpreadEnabled(enabled)
        }
    }

    fun savePredictiveBackEnabled(enabled: Boolean) {
        if (_uiState.value.predictiveBackEnabled == enabled) return
        predictiveBackTransitionJob?.cancel()
        predictiveBackTransitionJob = viewModelScope.launch {
            if (enabled) {
                // Let the thumb finish moving before predictive callbacks recompose the screen.
                predictiveBackVisualOverride = true
                _uiState.value = _uiState.value.copy(predictiveBackEnabled = true)
                delay(PREDICTIVE_BACK_SWITCH_ANIMATION_MILLIS)
                dataStoreManager.savePredictiveBackEnabled(true)
                predictiveBackVisualOverride = null
            } else {
                // Remove predictive callbacks first, then animate the visual switch one frame later.
                predictiveBackVisualOverride = true
                dataStoreManager.savePredictiveBackEnabled(false)
                delay(PREDICTIVE_BACK_DISABLE_SETTLE_MILLIS)
                predictiveBackVisualOverride = false
                _uiState.value = _uiState.value.copy(predictiveBackEnabled = false)
                delay(PREDICTIVE_BACK_SWITCH_ANIMATION_MILLIS)
                predictiveBackVisualOverride = null
            }
        }
    }

    private companion object {
        const val PREDICTIVE_BACK_SWITCH_ANIMATION_MILLIS = 250L
        const val PREDICTIVE_BACK_DISABLE_SETTLE_MILLIS = 34L
        const val BYTES_PER_MEBIBYTE = 1_048_576L
        // Material's indeterminate indicator needs roughly one cycle to read as intentional.
        const val MIN_STORAGE_REFRESH_VISIBILITY_MS = 1_200L
    }

    fun saveSplashEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStoreManager.saveSplashEnabled(enabled)
            _uiState.value = _uiState.value.copy(splashEnabled = enabled)
            AppToastBus.show(context.getString(R.string.splash_setting_next_launch))
        }
    }

    // ─── 外部 TTS 听书 ───

    fun updateExternalTtsDraft(settings: ExternalTtsSettings) {
        _uiState.value = _uiState.value.copy(externalTtsSettings = settings)
    }

    fun enableExternalTts(
        settings: ExternalTtsSettings,
        token: String?,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalizedToken = token?.trim().orEmpty()
            if (normalizedToken.isEmpty() && !externalTtsTokenStore.hasToken()) {
                withContext(Dispatchers.Main) {
                    AppToastBus.show(context.getString(R.string.external_tts_key_required))
                }
                return@launch
            }
            if (!settings.hasRequiredFields) {
                withContext(Dispatchers.Main) {
                    AppToastBus.show(context.getString(R.string.external_tts_required_fields))
                }
                return@launch
            }
            val urlResult = ExternalTtsEndpointValidator.validate(settings.baseUrl, settings.allowHttp)
            if (urlResult.isFailure) {
                val msg = when (val error = urlResult.exceptionOrNull()) {
                    is ExternalTtsException.InsecureEndpoint -> context.getString(R.string.external_tts_insecure_endpoint)
                    is ExternalTtsException.InvalidConfiguration -> error.message ?: context.getString(R.string.external_tts_invalid_url)
                    else -> context.getString(R.string.external_tts_invalid_url)
                }
                withContext(Dispatchers.Main) {
                    AppToastBus.show(msg)
                }
                return@launch
            }
            if (normalizedToken.isNotEmpty()) {
                externalTtsTokenStore.save(normalizedToken)
            }
            val finalSettings = settings.normalized().copy(
                enabled = true,
                consentVersion = ExternalTtsConfig.CONSENT_VERSION,
                consentAcceptedAt = System.currentTimeMillis()
            )
            ttsController.interrupt()
            dataStoreManager.saveExternalTtsSettings(finalSettings)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    externalTtsSettings = finalSettings,
                    externalTtsHasToken = externalTtsTokenStore.hasToken()
                )
                onSaved()
            }
        }
    }

    fun disableExternalTts(clearKey: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_uiState.value.ttsProviderSelection == TtsProviderSelection.AiModel) {
                ttsController.interrupt()
            }
            if (clearKey) externalTtsTokenStore.clear()
            dataStoreManager.disableExternalTts()
            _uiState.value = _uiState.value.copy(
                externalTtsSettings = _uiState.value.externalTtsSettings.copy(enabled = false),
                externalTtsHasToken = externalTtsTokenStore.hasToken()
            )
        }
    }

    fun clearExternalTtsToken() {
        viewModelScope.launch(Dispatchers.IO) {
            val wasEnabled = _uiState.value.externalTtsSettings.enabled
            if (_uiState.value.ttsProviderSelection == TtsProviderSelection.AiModel) {
                ttsController.interrupt()
            }
            externalTtsTokenStore.clear()
            if (wasEnabled) {
                dataStoreManager.disableExternalTts()
            }
            _uiState.value = _uiState.value.copy(
                externalTtsSettings = _uiState.value.externalTtsSettings.copy(enabled = false),
                externalTtsHasToken = false
            )
        }
    }

    fun testExternalTtsConnection() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = externalTtsEngine.testConnection()
            val message = if (result.isSuccess) {
                R.string.external_tts_test_success
            } else {
                R.string.external_tts_test_failed
            }
            withContext(Dispatchers.Main) {
                AppToastBus.show(context.getString(message), long = true)
            }
        }
    }

    fun saveReaderTheme(theme: String) {
        viewModelScope.launch {
            dataStoreManager.saveReaderTheme(theme)
            _uiState.value = _uiState.value.copy(readerTheme = theme)
        }
    }

    // ─── 阅读目标 ───

    fun saveDailyGoal(minutes: Int) {
        viewModelScope.launch {
            dataStoreManager.saveDailyGoal(minutes)
            _uiState.value = _uiState.value.copy(dailyGoal = minutes)
        }
    }

    // ─── 存储管理 ───

    @OptIn(coil3.annotation.ExperimentalCoilApi::class)
    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                app.shufang.reader.util.cache.ReaderCacheStore.get(context).clear()
                openingSnapshotStore.clear()
                app.shufang.reader.util.kindle.KindleEpubCache.clear(context)
                app.shufang.reader.util.word.WordEpubCache.clear(context)
                context.cacheDir.listFiles()?.forEach { entry ->
                    if (entry.name != ExternalTtsAudioCache.DIRECTORY_NAME && entry.name != "reader_cache" &&
                        entry.name != app.shufang.reader.util.kindle.KindleEpubCache.DIRECTORY &&
                        entry.name != app.shufang.reader.util.word.WordEpubCache.DIRECTORY) {
                        entry.deleteRecursively()
                    }
                }
                // 清除图片缓存目录
                try { context.imageLoader.diskCache?.clear() } catch (_: Exception) { }
                try { context.imageLoader.memoryCache?.clear() } catch (_: Exception) { }
                refreshStorageBreakdown()
                withContext(Dispatchers.Main) {
                    AppToastBus.show(context.getString(R.string.cache_cleared))
                }
            } catch (_: Exception) { }
        }
    }
    fun saveExternalTtsCacheLimitMb(limitMb: Int) {
        val boundedLimitMb = limitMb.coerceIn(
            ExternalTtsConfig.MIN_AUDIO_CACHE_LIMIT_MB,
            ExternalTtsConfig.MAX_AUDIO_CACHE_LIMIT_MB
        )
        _uiState.update { state ->
            state.copy(
                storageInfo = state.storageInfo.copy(externalTtsCacheLimitMb = boundedLimitMb)
            )
        }
        externalTtsCacheLimitJob?.cancel()
        externalTtsCacheLimitJob = viewModelScope.launch(Dispatchers.IO) {
            dataStoreManager.saveExternalTtsCacheLimitMb(boundedLimitMb)
            externalTtsAudioCache.trimToLimit(boundedLimitMb.toLong() * BYTES_PER_MEBIBYTE)
            refreshStorageBreakdown()
        }
    }

    fun clearExternalTtsAudioCache() {
        viewModelScope.launch(Dispatchers.IO) {
            externalTtsAudioCache.clear()
            refreshStorageBreakdown()
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "NestedBlockDepth")
    fun clearAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            val failures = mutableListOf<String>()
            suspend fun step(label: String, action: suspend () -> Unit) {
                try {
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    failures += "$label：${error.message ?: error.javaClass.simpleName}"
                    android.util.Log.w("Settings", "clearAllData step failed: $label", error)
                }
            }

            step("停止朗读") { ttsController.stop() }
            step("停止定时备份") { backupSchedule.configure(enabled = false) }
            step("清除词典") { dictionaryRepository.clearAll() }
            step("清空数据库") { database.clearAllTables() }
            step("清除页面快照") { openingSnapshotStore.clear() }
            // 清除缓存
            step("清除缓存目录") { deleteDirectoryFully(context.cacheDir) }
            // 清除内部存储（保留头像）
            val avatarDir = File(context.filesDir, "avatars")
            var avatarBackup: File? = null
            step("备份头像") {
                if (avatarDir.exists()) {
                    val backup = File(context.cacheDir, "avatar_backup")
                    avatarDir.copyRecursively(backup, overwrite = true)
                    avatarBackup = backup
                }
            }
            step("清除内部文件") {
                context.filesDir.listFiles()?.forEach { file ->
                    if (file.name != "avatars" && file.exists() && !file.deleteRecursively()) {
                        failures += "内部文件 ${file.name} 未能完全删除"
                    }
                }
            }
            // 恢复头像
            step("恢复头像") {
                val backup = avatarBackup
                if (backup != null && backup.exists()) {
                    backup.copyRecursively(avatarDir, overwrite = true)
                    backup.deleteRecursively()
                }
            }
            step("清除外部书籍与封面") {
                val externalRoot = context.getExternalFilesDir(null)
                if (externalRoot != null) {
                    listOf("books", "covers", "dictionary-downloads").forEach { dirName ->
                        val dir = File(externalRoot, dirName)
                        if (dir.exists() && !dir.deleteRecursively()) {
                            failures += "外部目录 $dirName 未能完全删除"
                        }
                    }
                }
            }
            step("清除隐藏书架口令") { hiddenLibraryPasscodeStore.clear() }
            step("清除 SharedPreferences") { clearAllSharedPreferences() }
            step("清除加密密钥") {
                val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                listOf(
                    "lumibooks_webdav_token",
                    "lumibooks_remote_library",
                    "lumibooks_translation_token",
                    "lumibooks_external_tts_token",
                    "shufang_hidden_library_biometric_gate"
                ).forEach { alias ->
                    if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
                }
            }
            step("清除外部 TTS 凭据") { externalTtsTokenStore.clear() }
            // DataStore 放最后，让设置流回填一致的默认状态。
            step("重置 DataStore") { dataStoreManager.clearAll() }
            step("刷新存储统计") { refreshStorageBreakdown() }

            val failureSummary = failures.joinToString("；")
            withContext(Dispatchers.Main) {
                if (failures.isEmpty()) {
                    AppToastBus.show(context.getString(R.string.all_data_cleared))
                } else {
                    ShufangLogCenter.peek()?.errorLogger?.recordError(
                        tag = "Settings",
                        message = "clearAllData incomplete: $failureSummary",
                        extra = mapOf("failures" to failureSummary)
                    )
                    AppToastBus.show(
                        context.getString(R.string.all_data_clear_failed, failures.first()),
                        long = true
                    )
                }
            }
        }
    }

    private fun deleteDirectoryFully(dir: File) {
        if (!dir.exists()) return
        if (!dir.deleteRecursively() && dir.exists()) {
            throw IOException("${dir.name} 删除失败")
        }
    }

    private fun clearAllSharedPreferences() {
        val prefsDir = File(context.dataDir, "shared_prefs")
        val files = prefsDir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }.orEmpty()
        for (file in files) {
            val name = file.name.removeSuffix(".xml")
            val cleared = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            if (!cleared) throw IOException("SharedPreferences $name 清除失败")
        }
    }

    /** 计算存储空间分解：应用本体 + 缓存 + 外部 TTS 音频缓存 + 电子书 + 封面 + 逐本书明细 */
    private fun calculateStorageBreakdown() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshStorageBreakdown()
        }
    }

    private suspend fun refreshStorageBreakdown() = storageRefreshMutex.withLock {
        val refreshStartedAt = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(storageInfo = state.storageInfo.copy(isCalculating = true))
        }
        try {
            // APK 本体大小
            val appSize = try {
                val appInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                File(appInfo.applicationInfo?.sourceDir ?: "").length()
            } catch (_: Exception) { 0L }

            val cacheSize = getDirSize(context.cacheDir) + openingSnapshotStore.diskSizeBytes()
            val filesSize = getDirSize(context.filesDir)
            val dictionarySize = dictionaryRepository.sizeBytes()
            val externalTtsCacheSize = externalTtsAudioCache.sizeBytes()
            val genericCacheSize = (cacheSize + filesSize - externalTtsCacheSize).coerceAtLeast(0L)
            val coversDirSize = getDirSize(FileUtils.getCoversDirectory(context))

            // SAF 与应用内部文件统一取真实大小，并按大小降序展示。
            // 隐藏书库的书不列出书名，只把体积计入「其他」。
            val (hiddenBooks, visibleBooks) = bookRepository.getAllBooks().first().partition { it.isHidden || it.isArchived }
            val bookDetails = visibleBooks.map { book ->
                BookSizeItem(
                    bookId = book.id,
                    title = book.title,
                    format = book.format.name,
                    sizeBytes = BookFileAccess.size(context, book.filePath)
                )
            }.sortedByDescending { it.sizeBytes }
            val otherSize = hiddenBooks.sumOf { BookFileAccess.size(context, it.filePath) }

            val remaining = MIN_STORAGE_REFRESH_VISIBILITY_MS -
                (System.currentTimeMillis() - refreshStartedAt)
            if (remaining > 0L) delay(remaining)

            _uiState.update { state ->
                state.copy(
                    storageInfo = StorageInfo(
                        dictionarySizeBytes = dictionarySize,
                        isCalculating = false,
                        appSizeBytes = appSize,
                        cacheSizeBytes = genericCacheSize,
                        booksSizeBytes = bookDetails.sumOf { it.sizeBytes },
                        otherSizeBytes = otherSize,
                        coversSizeBytes = coversDirSize,
                        externalTtsCacheSizeBytes = externalTtsCacheSize,
                        externalTtsCacheLimitMb = state.storageInfo.externalTtsCacheLimitMb,
                        bookDetails = bookDetails
                    )
                )
            }
        } catch (_: Exception) {
            val remaining = MIN_STORAGE_REFRESH_VISIBILITY_MS -
                (System.currentTimeMillis() - refreshStartedAt)
            if (remaining > 0L) delay(remaining)
            _uiState.update { state ->
                state.copy(storageInfo = state.storageInfo.copy(isCalculating = false))
            }
        }
    }

    private fun getDirSize(dir: File): Long {
        if (!dir.exists()) return 0
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    // ─── 备份 ───

    suspend fun backup(outputUri: Uri): String = backupInternal(outputUri, null)

    /** 加密备份：密码仅在本次调用内存流转，返回前在 ViewModel 与编解码层两处清零。 */
    suspend fun backupEncrypted(outputUri: Uri, password: CharArray): String {
        try {
            return backupInternal(outputUri, password)
        } finally {
            password.fill('\u0000')
        }
    }

    private suspend fun backupInternal(outputUri: Uri, password: CharArray?): String {
        val encrypted = password != null
        _uiState.value = _uiState.value.copy(
            isProcessing = true,
            backupStatus = context.getString(
                if (encrypted) R.string.encrypted_backup_in_progress else R.string.backup_in_progress
            ),
            backupFailed = false
        )
        try {
            val result = if (password != null) {
                backupArchiveManager.createEncrypted(outputUri, password)
            } else {
                backupArchiveManager.create(outputUri)
            }
            val sizeStr = formatFileSize(result.sizeBytes)
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                backupStatus = context.getString(
                    if (encrypted) R.string.encrypted_backup_complete else R.string.backup_complete,
                    sizeStr
                ),
                backupFailed = false
            )
            return sizeStr
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                backupStatus = context.getString(
                    if (encrypted) R.string.encrypted_backup_failed else R.string.backup_failed,
                    backupErrorMessage(e)
                ),
                backupFailed = true
            )
            throw e
        }
    }

    /**
     * 恢复备份：支持旧的非加密 ZIP 与 AES-256 加密备份。
     * 未提供密码且备份已加密时抛 [EncryptedBackupException.PasswordRequired]，由界面弹出密码输入弹层。
     */
    suspend fun restore(inputUri: Uri, password: CharArray? = null) {
        _uiState.value = _uiState.value.copy(
            isProcessing = true,
            backupStatus = context.getString(
                if (password != null) R.string.encrypted_backup_restore_in_progress else R.string.restore_in_progress
            ),
            backupFailed = false
        )
        try {
            backupArchiveManager.restore(inputUri, password)
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                backupStatus = context.getString(R.string.restore_success),
                backupFailed = false
            )
        } catch (e: EncryptedBackupException.PasswordRequired) {
            // 不是失败：只是需要用户输入密码，清空状态后交由界面弹出密码框。
            _uiState.value = _uiState.value.copy(isProcessing = false, backupStatus = "", backupFailed = false)
            throw e
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                backupStatus = context.getString(R.string.restore_failed, backupErrorMessage(e)),
                backupFailed = true
            )
            throw e
        } finally {
            password?.fill('\u0000')
        }
    }

    private fun backupErrorMessage(error: Throwable): String = when (error) {
        is EncryptedBackupException.WrongPassword -> context.getString(R.string.encrypted_backup_wrong_password)
        is EncryptedBackupException.CorruptArchive -> context.getString(R.string.encrypted_backup_corrupt)
        is EncryptedBackupException.UnsafeEntryPath -> context.getString(R.string.encrypted_backup_unsafe_entry)
        else -> error.message ?: context.getString(R.string.error)
    }

    fun clearBackupStatus() {
        _uiState.value = _uiState.value.copy(backupStatus = "", backupFailed = false)
    }

    // ─── 更新检查已随单一简体中文版移除（不再向用户弹「已是最新版本」或 App 更新弹窗）───

    /** 用户同意更新后的条款 */
    fun acceptTermsUpdate(version: Int) {
        viewModelScope.launch {
            dataStoreManager.saveAcceptedTermsVersion(version)
            dismissPolicyUpdateDialog()
        }
    }

    /** 用户同意更新后的隐私政策 */
    fun acceptPrivacyUpdate(version: Int) {
        viewModelScope.launch {
            dataStoreManager.saveAcceptedPrivacyVersion(version)
            dismissPolicyUpdateDialog()
        }
    }

    /** 关闭条款/政策更新 Dialog */
    fun dismissPolicyUpdateDialog() {
        _uiState.value = _uiState.value.copy(
            updateCheck = _uiState.value.updateCheck.copy(showPolicyUpdateDialog = false)
        )
    }

    // ─── WebDAV 同步 ──────────────────────────────────────────────────

    fun enableWebdav(config: app.shufang.reader.domain.model.WebdavConfig, password: String) {
        viewModelScope.launch {
            val previous = _uiState.value.webdavConfig.normalized()
            val next = config.normalized()
            val libraryChanged = previous.serverUrl.isNotBlank() &&
                (previous.serverUrl != next.serverUrl ||
                    previous.username != next.username ||
                    previous.syncPath != next.syncPath)
            if (libraryChanged) webdavSyncManager.detachLibrary(previous)
            if (password.isNotBlank()) {
                webdavTokenStore.save(password)
            }
            dataStoreManager.saveWebdavConfig(config.copy(enabled = true))
            webdavAutoSyncScheduler.scheduleImmediate()
        }
    }

    fun disableWebdav(clearKey: Boolean = false) {
        viewModelScope.launch {
            dataStoreManager.disableWebdav()
            if (clearKey) {
                webdavTokenStore.clear()
            }
        }
    }

    fun clearWebdavConfig() {
        viewModelScope.launch {
            webdavSyncManager.detachLibrary(_uiState.value.webdavConfig)
            webdavTokenStore.clear()
            dataStoreManager.clearWebdavConfig()
        }
    }

    fun testWebdavConnection() {
        if (_uiState.value.webdavTesting) return
        viewModelScope.launch {
            val config = _uiState.value.webdavConfig.normalized()
            val password = webdavTokenStore.read()
            if (config.serverUrl.isBlank()) {
                withContext(Dispatchers.Main) {
                    AppToastBus.show(context.getString(R.string.webdav_required_fields))
                }
                return@launch
            }
            if (password.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    AppToastBus.show(context.getString(R.string.webdav_required_password))
                }
                return@launch
            }

            _uiState.update {
                it.copy(webdavTesting = true, webdavTestResult = "", webdavTestSucceeded = true)
            }
            val result = try {
                webdavSyncManager.testConnection(
                    serverUrl = config.serverUrl,
                    username = config.username,
                    password = password,
                    syncPath = config.syncPath
                )
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                app.shufang.reader.data.sync.SyncResult(
                    message = context.getString(
                        R.string.webdav_test_failed_detail,
                        error.message ?: context.getString(R.string.webdav_test_failed)
                    ),
                    success = false
                )
            }
            _uiState.update {
                it.copy(
                    webdavTesting = false,
                    webdavTestResult = result.message,
                    webdavTestSucceeded = result.success
                )
            }
            withContext(Dispatchers.Main) {
                AppToastBus.show(result.message, long = true)
            }
        }
    }

    fun showWebdavTestLocalNetworkPermissionRequired() {
        val message = context.getString(R.string.webdav_error_local_network_permission)
        _uiState.update {
            it.copy(
                webdavTesting = false,
                webdavTestResult = message,
                webdavTestSucceeded = false
            )
        }
        AppToastBus.show(message, long = true)
    }

    fun showWebdavSyncLocalNetworkPermissionRequired() {
        val message = context.getString(R.string.webdav_error_local_network_permission)
        _uiState.update {
            it.copy(webdavSyncResult = message, webdavSyncSucceeded = false)
        }
        AppToastBus.show(message, long = true)
    }

    fun showWebdavLocalNetworkPermissionRequired() {
        AppToastBus.show(context.getString(R.string.webdav_error_local_network_permission), long = true)
    }

    fun saveWebdavSyncMode(mode: String) {
        viewModelScope.launch {
            dataStoreManager.saveWebdavSyncMode(mode)
        }
    }

    fun setWebdavSyncContent(
        content: app.shufang.reader.domain.model.WebdavSyncContent,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            dataStoreManager.setWebdavSyncContent(content, enabled)
        }
    }

    fun syncWebdavNow() {
        viewModelScope.launch {
            val config = _uiState.value.webdavConfig
            if (!config.enabled) return@launch
            _uiState.update { it.copy(webdavSyncResult = "", webdavSyncSucceeded = true) }
            withContext(Dispatchers.Main) {
                AppToastBus.show(context.getString(R.string.webdav_syncing))
            }
            val result = webdavSyncManager.fullSync()
            _uiState.update {
                it.copy(webdavSyncResult = result.message, webdavSyncSucceeded = result.success)
            }
            withContext(Dispatchers.Main) {
                AppToastBus.show(result.message, long = true)
            }
        }
    }

}
