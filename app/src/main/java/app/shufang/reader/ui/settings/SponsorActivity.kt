package app.shufang.reader.ui.settings
import app.shufang.reader.ui.icons.AppIcons

import app.shufang.reader.ui.components.lumiCardSurface
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import app.shufang.reader.ui.animation.VisualMotion.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.data.github.Contributor
import app.shufang.reader.data.github.GitHubContributorsClient
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.components.LiquidGlassSegmentedControl
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.ui.theme.effectiveAppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.animation.finishWithPush

@AndroidEntryPoint
class SponsorActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var githubContributorsClient: GitHubContributorsClient

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val capability = rememberLiquidGlassCapability(view = LocalView.current)
            val resolvedAppTheme = effectiveAppTheme(appTheme, capability)

            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(motion),
                eInkMode = eInkMode,
                darkTheme = isDark,
                dynamicColor = resolvedAppTheme == "material3",
                appTheme = appTheme,
                lumiBackgroundScene = app.shufang.reader.ui.theme.LumiBackgroundScene.SECONDARY,
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.SETTINGS,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                app.shufang.reader.ui.components.ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                SponsorPage(
                    githubContributorsClient = githubContributorsClient,
                    onBack = { finishWithPush() }
                )
            }
        }
    }
}

@Composable
private fun SponsorPage(
    githubContributorsClient: GitHubContributorsClient,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var contributors by remember { mutableStateOf(fallbackContributors) }

    LaunchedEffect(Unit) {
        val fetched = runCatching { githubContributorsClient.fetchContributors() }.getOrNull()
        if (!fetched.isNullOrEmpty()) {
            val known = fetched.map { it.login.lowercase() }.toSet()
            contributors = fetched + fallbackContributors.filter { it.login.lowercase() !in known }
        }
    }

    DetailPage(
        title = stringResource(R.string.sponsor_title),
        onBack = onBack
    ) {
        // 副标题
        Text(
            text = stringResource(R.string.sponsor_desc),
            fontSize = AppType.BodySmall,
            color = AppColors.TextSecondary,
            modifier = Modifier.padding(horizontal = AppSpace.lg)
        )

        Spacer(Modifier.height(AppSpace.md))

        // 随身书房：致谢与贡献者信息
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg)
                .clip(AppRoundedCornerShape(AppRadius.lg))
                .lumiCardSurface(shape = AppRoundedCornerShape(AppRadius.lg))
                .padding(AppSpace.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.sponsor_quote),
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(AppSpace.lg))

        // 开发人员
        DeveloperSection(
            contributors = contributors,
            onContributorClick = { contributor ->
                val url = contributor.htmlUrl.ifBlank { "https://github.com/${contributor.login}" }
                openExternalLink(context, url)
            }
        )
    }
}

@Composable
private fun DeveloperSection(
    contributors: List<Contributor>,
    onContributorClick: (Contributor) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.lg)
    ) {
        Text(
            text = stringResource(R.string.sponsor_dev_title),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary,
            modifier = Modifier.padding(bottom = AppSpace.xs)
        )
        contributors.forEachIndexed { index, contributor ->
            if (index > 0) Spacer(Modifier.height(AppSpace.sm))
            DeveloperCard(
                contributor = contributor,
                onClick = { onContributorClick(contributor) }
            )
        }
    }
}

@Composable
private fun DeveloperCard(contributor: Contributor, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, AppRoundedCornerShape(AppRadius.md), ambientColor = Color(0x04000000), spotColor = Color(0x04000000))
            .clip(AppRoundedCornerShape(AppRadius.md))
            .lumiCardSurface(shape = AppRoundedCornerShape(AppRadius.md))
            .clickable(onClick = onClick)
            .padding(AppSpace.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(AppColors.TextSecondary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = contributor.avatarUrl.withAvatarSize(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.width(AppSpace.sm))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = contributor.login,
                fontSize = AppType.Body,
                color = AppColors.TextPrimary
            )
            if (contributor.login.equals("ook826092-cloud", ignoreCase = true)) {
                Spacer(Modifier.width(AppSpace.xs))
                Text(
                    text = stringResource(R.string.sponsor_maintainer_badge),
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary
                )
            }
        }
        Spacer(Modifier.width(AppSpace.sm))
        DisclosureChevron()
    }
}

private fun openExternalLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, R.string.network_error, Toast.LENGTH_LONG).show()
    }
}

private fun String.withAvatarSize(size: Int = 96): String {
    val separator = if (contains("?")) "&" else "?"
    return "$this${separator}s=$size"
}

// 首次打开或网络失败时的回退数据（内容从 GitHub API 获取后会用最新数据替换）
private val fallbackContributors = listOf(
    Contributor(
        login = "ook826092-cloud",
        avatarUrl = "https://avatars.githubusercontent.com/u/241141687?v=4",
        htmlUrl = "https://github.com/ook826092-cloud",
        contributions = 0
    )
)
