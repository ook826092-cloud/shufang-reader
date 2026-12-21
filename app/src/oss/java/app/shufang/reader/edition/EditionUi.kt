package app.shufang.reader.edition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.shufang.reader.ui.settings.SettingsSearchEntry
import app.shufang.reader.ui.statistics.report.ReadingReportPeriod
import app.shufang.reader.ui.toread.ToReadActivity

@Composable
internal fun EditionMembershipEntry() = Unit

@Composable
internal fun EditionTagManagementSettingsEntry() = Unit

@Composable
internal fun editionSettingsSearchEntries(): List<SettingsSearchEntry> = emptyList()

@Composable
internal fun EditionReadingReviewEntry(period: ReadingReportPeriod, compact: Boolean = false) = Unit

/** The base edition records nothing and shows no reading journal. */
internal const val editionHasReadingJournal: Boolean = false

@Composable
internal fun EditionReadingJournalCard() = Unit

@Composable
internal fun EditionBookJournalEntry(bookId: String) = Unit

/** Opens the to-read list from the home header; OSS edition ships the real local page. */
@Composable
internal fun rememberToReadHomeAction(): (() -> Unit)? {
    val context = LocalContext.current
    return remember(context) { { ToReadActivity.start(context) } }
}

@Composable
internal fun EditionTagManagementButton(type: String, modifier: Modifier = Modifier, toolbar: Boolean = false) = Unit

@Composable
internal fun rememberRemoteSourcePermission(sourceCount: Int): () -> Boolean = { true }

@Composable
internal fun rememberBookNotesExportAction(
    book: app.shufang.reader.domain.model.Book?,
    notes: List<app.shufang.reader.domain.model.Note>,
    bookmarks: List<app.shufang.reader.domain.model.Bookmark>,
    onExportTxt: () -> Unit
): () -> Unit = onExportTxt

@Composable
internal fun EditionAnnotationFeedExportButton(
    entries: List<app.shufang.reader.ui.bookshelf.AnnotationFeedEntry>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) = Unit

internal fun canOpenBookNotesExport(hasAnnotations: Boolean): Boolean = hasAnnotations

@Composable
internal fun EditionLaunchNotice() = Unit

/** Foreign-language mode and the vocabulary book are Premium features; the base edition hides them. */
internal const val editionHasForeignLanguageMode: Boolean = false

/** Runs the action when foreign-language mode may be used. Never reached in the base edition. */
@Composable
internal fun rememberForeignLanguageModeGate(): ((() -> Unit) -> Unit) = { }

@Composable
internal fun EditionVocabularyStatisticsCard() = Unit

@Composable
internal fun rememberEditionStatisticsShortcuts(period: () -> ReadingReportPeriod):
    List<app.shufang.reader.ui.components.LiquidGlassMenuItem> = emptyList()

@Composable
internal fun EditionBookVocabularyEntry(bookId: String) = Unit

internal fun openEditionVocabulary(context: android.content.Context, bookId: String?) = Unit

/** The tile bookshelf is a Premium layout; the base edition hides it and shows saved tiles as a grid. */
/** Advanced customization is official-only; the public build keeps the app's own surfaces. */
@Composable
internal fun EditionProvideAppCustomization(content: @Composable () -> Unit) = content()

@Composable
internal fun EditionCustomThemeEntry() = Unit
