package app.shufang.reader.ui.excerpt

import app.shufang.reader.ui.components.AppToastBus

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Bookmark
import app.shufang.reader.domain.model.Note
import app.shufang.reader.ui.components.LiquidGlassColumnSheetContainer
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.theme.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID
import app.shufang.reader.ui.animation.finishWithPush

data class ExcerptRequest(
    val bookTitle: String,
    val author: String,
    val chapter: String,
    val text: String,
    val note: String = "",
    val coverPath: String? = null,
    val backgroundColor: Int = 0xFFFFFFFF.toInt(),
    val textColor: Int = 0xFF35312D.toInt(),
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun fromNote(book: Book, note: Note, chapter: String) = ExcerptRequest(
            book.title, book.author, chapter, note.selectedText, note.note, book.coverPath
        )
        fun fromBookmark(book: Book, bookmark: Bookmark, chapter: String) = ExcerptRequest(
            book.title, book.author, chapter, bookmark.title.ifBlank { chapter },
            bookmark.remark, book.coverPath
        )
    }
    internal fun toJson() = JSONObject().apply {
        put("title", bookTitle); put("author", author); put("chapter", chapter)
        put("text", text); put("note", note); put("cover", coverPath)
        put("background", backgroundColor); put("foreground", textColor); put("created", createdAt)
    }
}

object ExcerptLauncher {
    // Keep potentially long excerpts out of Binder's activity transaction.
    suspend fun open(context: Context, request: ExcerptRequest) {
        val token = UUID.randomUUID().toString()
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "excerpts").apply { mkdirs() }
            directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 7 * 86_400_000L }
                ?.forEach { it.delete() }
            File(directory, "$token.json").writeText(request.toJson().toString())
        }
        context.startActivity(Intent(context, ExcerptActivity::class.java).putExtra("excerpt", token))
    }
    internal fun read(context: Context, intent: Intent): ExcerptRequest {
        val token = UUID.fromString(intent.getStringExtra("excerpt")).toString()
        val json = JSONObject(File(context.cacheDir, "excerpts/$token.json").readText())
        return ExcerptRequest(
            json.getString("title"), json.getString("author"), json.getString("chapter"),
            json.getString("text"), json.optString("note"),
            json.optString("cover").takeIf { it.isNotBlank() },
            json.getInt("background"), json.getInt("foreground"), json.getLong("created")
        )
    }
}

@AndroidEntryPoint
class ExcerptActivity : ComponentActivity() {
    @Inject lateinit var dataStoreManager: DataStoreManager
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val theme by dataStoreManager.launchThemeSnapshot.collectAsState(initial = launchTheme)
            val dark = when (theme.darkMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            EBookReaderTheme(
                liquidGlassSamplingQuality = theme.liquidGlassSamplingQuality,
                liquidGlassStyle = theme.liquidGlassStyle,
                reduceTransparencyEnabled = theme.reduceTransparencyEnabled,
                darkTheme = dark,
                dynamicColor = theme.appTheme == "material3",
                appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(theme.appTheme),
                appAccentColor = theme.appAccentColor,
                appFontSize = theme.appFontSize,
                globalFontMode = theme.globalFontMode,
                liquidGlassTransparency = theme.liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = theme.liquidGlassHdrHighlightEnabled,
                eInkMode = theme.eInkModeEnabled,
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(theme.motionPreference),
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(theme.menuAnimationStyle),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY
            ) {
                app.shufang.reader.ui.components.AppMochiToastHost()
                var request by remember { mutableStateOf<ExcerptRequest?>(null) }
                LaunchedEffect(Unit) {
                    try {
                        request = withContext(Dispatchers.IO) { ExcerptLauncher.read(this@ExcerptActivity, intent) }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        AppToastBus.show(this@ExcerptActivity.getString(R.string.excerpt_failed))
                        finish()
                    }
                }
                val backdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
                val activeBackdrop = backdrop.takeIf { LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current }
                app.shufang.reader.ui.components.LiquidGlassDialogHost(backdrop = activeBackdrop) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.matchParentSize()
                            .then(if (activeBackdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                            .background(AppColors.WindowBg))
                        app.shufang.reader.ui.components.ProvideLiquidGlassBackdrop(activeBackdrop) {
                            request?.let { ExcerptPreview(it, onClose = { finishWithPush() }, modifier = Modifier.fillMaxSize(), presentation = ExcerptPresentation.FULLSCREEN) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExcerptSheet(request: ExcerptRequest, onClose: () -> Unit, glassBackdrop: Backdrop? = null) {
    val offset = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    val animateSheet = LocalMotionEnabled.current && !LocalEInkMode.current
    val backProgress = ConfigurableBottomSheetBackHandler { closing = true }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
    LaunchedEffect(animateSheet) {
        if (animateSheet) offset.animateBottomSheetIn() else offset.snapTo(0f)
    }
    LaunchedEffect(closing, animateSheet) {
        if (closing) {
            if (animateSheet) offset.animateBottomSheetOut() else offset.snapTo(1f)
            onClose()
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(AppColors.Scrim.copy(alpha = 0.20f * (1f - offset.value.coerceIn(0f, 1f))))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { closing = true })
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(maxHeight = maxHeight).materialBottomSheetMotion(offset.value, backProgress),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = glassBackdrop
        ) {
            ExcerptPreview(request, onClose = { closing = true },
                modifier = Modifier.fillMaxWidth().height(maxHeight), handleBack = false, presentation = ExcerptPresentation.SHEET)
        }
    }
}


internal object ExcerptImages {
    fun write(context: Context, document: ExcerptDocument, share: Boolean, fileNamePrefix: String = "SHUFANG_excerpt_"): Uri =
        writePng(context, share, fileNamePrefix) { document.writePng(it) }

    fun writePng(context: Context, share: Boolean, fileNamePrefix: String, encode: (java.io.OutputStream) -> Unit): Uri {
        if (share) {
            val directory = File(context.cacheDir, "excerpts").apply { mkdirs() }
            val file = File(directory, "$fileNamePrefix${UUID.randomUUID()}.png")
            try {
                file.outputStream().use(encode)
                return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (error: Exception) { file.delete(); throw error }
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${fileNamePrefix}${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Shufang")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use(encode)
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }, null, null)
            return uri
        } catch (error: Exception) { resolver.delete(uri, null, null); throw error }
    }
}
