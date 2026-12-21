@file:Suppress("LongMethod", "FunctionNaming", "MagicNumber", "CyclomaticComplexMethod")
package app.shufang.reader.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import app.shufang.reader.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.animateFloatAsState
import app.shufang.reader.ui.animation.VisualMotion.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import app.shufang.reader.ui.animation.VisualMotion.delayMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.shufang.reader.ui.theme.AppPresentation
import app.shufang.reader.ui.theme.AppSurfaceRole
import app.shufang.reader.ui.theme.AppType
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalAppTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class LiquidGlassDialogSpec(
    val id: Any,
    val onDismissRequest: () -> Unit,
    val backdrop: Backdrop?,
    val shape: Shape,
    val modifier: Modifier,
    val alignment: Alignment,
    val contentScrimColor: Color,
    val backgroundScrimColor: Color,
    val fallbackBlurRadius: androidx.compose.ui.unit.Dp,
    val transparencyOverride: Float?,
    val properties: DialogProperties,
    val maxWidth: Dp,
    /** A bottom sheet presented as a centered card on tablets. */
    val cardSheet: Boolean = false,
    val content: @Composable BoxScope.() -> Unit
)

class LiquidGlassDialogHostState internal constructor(
    private val scope: CoroutineScope
) {
    private var clearJob: Job? = null
    private var revealJob: Job? = null
    private var closingId: Any? = null
    internal var dialogs by mutableStateOf<List<LiquidGlassDialogSpec>>(emptyList())
        private set
    internal val spec: LiquidGlassDialogSpec?
        get() = dialogs.lastOrNull()
    internal var visible by mutableStateOf(false)
        private set

    internal fun show(dialogSpec: LiquidGlassDialogSpec) {
        clearJob?.cancel()
        closingId?.let(::removeClosedDialog)
        val wasEmpty = dialogs.isEmpty()
        val existingIndex = dialogs.indexOfFirst { it.id === dialogSpec.id }
        dialogs = if (existingIndex >= 0) {
            dialogs.toMutableList().also { it[existingIndex] = dialogSpec }
        } else {
            dialogs + dialogSpec
        }
        if (wasEmpty) {
            visible = false
            revealJob?.cancel()
            revealJob = scope.launch {
                delay(16)
                if (dialogs.any { it.id === dialogSpec.id }) visible = true
            }
        } else {
            revealJob?.cancel()
            visible = true
        }
    }

    internal fun update(dialogSpec: LiquidGlassDialogSpec) {
        val index = dialogs.indexOfFirst { it.id === dialogSpec.id }
        if (index >= 0 && closingId !== dialogSpec.id && dialogs[index] != dialogSpec) {
            dialogs = dialogs.toMutableList().also { it[index] = dialogSpec }
        }
    }

    internal fun hide(id: Any) {
        val index = dialogs.indexOfFirst { it.id === id }
        if (index < 0) return
        if (index != dialogs.lastIndex) {
            dialogs = dialogs.filterNot { it.id === id }
            return
        }

        revealJob?.cancel()
        visible = false
        closingId = id
        clearJob?.cancel()
        clearJob = scope.launch {
            delay(delayMillis(260L))
            if (closingId === id) removeClosedDialog(id)
        }
    }

    internal fun finishInterruptedDismissal() {
        val id = closingId ?: return
        clearJob?.cancel()
        removeClosedDialog(id)
    }

    private fun removeClosedDialog(id: Any) {
        dialogs = dialogs.filterNot { it.id === id }
        closingId = null
        visible = dialogs.isNotEmpty()
    }
}

val LocalLiquidGlassDialogHost = staticCompositionLocalOf<LiquidGlassDialogHostState?> { null }

@Composable
fun LiquidGlassDialogHost(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    /** Native editors cannot safely be recorded into a Compose layer. */
    snapshotContent: Boolean = false,
    content: @Composable () -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val motionEnabled = LocalMotionEnabled.current
    val inheritedBackdrop = LocalLiquidGlassBackdrop.current
    val scope = rememberCoroutineScope()
    val state = remember(scope) { LiquidGlassDialogHostState(scope) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) state.finishInterruptedDismissal()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val currentSpec = state.spec
    val providedBackdrop = backdrop ?: inheritedBackdrop
    val needsSnapshot = isLiquidGlass && (snapshotContent || providedBackdrop == null)
    val snapshot = rememberWindowGlassSnapshot(
        enabled = needsSnapshot && currentSpec != null,
        identity = state.dialogs.firstOrNull()?.id
    )
    val activeBackdrop = if (needsSnapshot) snapshot.backdrop else providedBackdrop
    val overlayReady = !needsSnapshot || snapshot.ready
    val scrimProgress by animateFloatAsState(
        targetValue = if (state.visible) 1f else 0f,
        animationSpec = tween(if (state.visible) 160 else 220),
        label = "liquidGlassDialogScrim"
    )

    CompositionLocalProvider(
        LocalLiquidGlassDialogHost provides state,
        LocalLiquidGlassBackdrop provides activeBackdrop.takeIf { isLiquidGlass }
    ) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .then(if (currentSpec != null) Modifier.clearAndSetSemantics { } else Modifier)
            ) {
                content()
            }

            AnimatedVisibility(
                visible = currentSpec != null && overlayReady,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(190)),
                modifier = Modifier.fillMaxSize()
            ) {
                val spec = currentSpec ?: return@AnimatedVisibility
                BackHandler(enabled = state.visible) {
                    if (spec.properties.dismissOnBackPress) spec.onDismissRequest()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            spec.backgroundScrimColor.copy(
                                alpha = spec.backgroundScrimColor.alpha * scrimProgress
                            )
                        )
                        .clickable(
                            enabled = state.visible,
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            if (spec.properties.dismissOnClickOutside) spec.onDismissRequest()
                        }
                ) {
                    // Restrained, Apple-like motion: the card settles in on a soft spring with a
                    // barely visible overshoot and leaves quickly, with no bounce, mostly by fading.
                    // Exits are tweens that end with the fade. A spring tail would keep the
                    // invisible glass card, blur included, rendering after it has faded out.
                    val containerEnter = if (!motionEnabled) {
                        fadeIn(tween(140))
                    } else if (spec.alignment == Alignment.BottomCenter) {
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 300f),
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        ) + slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 260f)
                        ) + fadeIn(tween(140))
                    } else {
                        scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
                        ) + slideInVertically(
                            initialOffsetY = { it / 28 },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)
                        ) + fadeIn(tween(140))
                    }
                    val containerExit = if (!motionEnabled) {
                        fadeOut(tween(160))
                    } else if (spec.alignment == Alignment.BottomCenter) {
                        scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(220, easing = FastOutLinearInEasing),
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        ) + slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(220, easing = FastOutLinearInEasing)
                        ) + fadeOut(tween(200))
                    } else {
                        scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(150)
                        ) + slideOutVertically(
                            targetOffsetY = { it / 40 },
                            animationSpec = tween(150)
                        ) + fadeOut(tween(140))
                    }
                    val containerVisibility = remember { MutableTransitionState(false) }
                    containerVisibility.targetState = state.visible
                    AnimatedVisibility(
                        visibleState = containerVisibility,
                        enter = containerEnter,
                        exit = containerExit,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        AnimatedContent(
                            targetState = currentSpec,
                            contentKey = { it?.id },
                            transitionSpec = {
                                if (!motionEnabled) {
                                    fadeIn(tween(120)) togetherWith fadeOut(tween(140))
                                } else {
                                    (scaleIn(
                                        initialScale = 0.94f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f)
                                    ) + fadeIn(tween(150))) togetherWith
                                        (scaleOut(
                                            targetScale = 0.97f,
                                            animationSpec = tween(150)
                                        ) + fadeOut(tween(140)))
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            label = "liquidGlassDialogStack"
                        ) { targetSpec ->
                            if (targetSpec != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .imePadding()
                                        // Cards sit mid-screen, so keep them clear of system bars.
                                        .then(
                                            if (targetSpec.alignment != Alignment.BottomCenter) {
                                                Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(
                                            start = if (targetSpec.alignment == Alignment.BottomCenter) 14.dp else 32.dp,
                                            end = if (targetSpec.alignment == Alignment.BottomCenter) 14.dp else 32.dp,
                                            top = 24.dp,
                                            bottom = if (targetSpec.alignment == Alignment.BottomCenter) 12.dp else 24.dp
                                        ),
                                    contentAlignment = targetSpec.alignment
                                ) {
                                    LiquidGlassSurface(
                                        shape = targetSpec.shape,
                                        fallbackColor = AppColors.CardBg,
                                        backdrop = targetSpec.backdrop ?: activeBackdrop,
                                        contentScrimColor = targetSpec.contentScrimColor,
                                        transparencyOverride = targetSpec.transparencyOverride,
                                        interactive = false,
                                        provideSurfaceBackdrop = true,
                                        role = AppSurfaceRole.Overlay,
                                        fallbackBlurRadius = targetSpec.fallbackBlurRadius,
                                        forceFallback = targetSpec.backdrop == null && activeBackdrop == null,
                                        modifier = Modifier
                                            .then(
                                                if (targetSpec.cardSheet) {
                                                    Modifier
                                                        .widthIn(max = minOf(CardSheetMaxWidth, targetSpec.maxWidth))
                                                        .heightIn(max = CardSheetMaxHeight)
                                                } else {
                                                    Modifier.widthIn(max = targetSpec.maxWidth)
                                                }
                                            )
                                            .then(targetSpec.modifier)
                                            .fillMaxWidth()
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() }
                                            ) { },
                                        contentAlignment = Alignment.TopStart,
                                        content = targetSpec.content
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

@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    shape: Shape = AppRoundedCornerShape(AppPresentation.DialogCorner),
    alignment: Alignment = Alignment.Center,
    contentScrimColor: Color = AppColors.CardBg.copy(alpha = 0.56f),
    backgroundScrimColor: Color = Color.Black.copy(alpha = 0.20f),
    fallbackBlurRadius: androidx.compose.ui.unit.Dp = AppPresentation.OverlayFallbackBlur,
    transparencyOverride: Float? = null,
    properties: DialogProperties = DialogProperties(),
    maxWidth: Dp = AppPresentation.SheetMaxWidth,
    /** Use the in-window transition for this dialog in every edition theme. */
    animateInHost: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val host = LocalLiquidGlassDialogHost.current
    // Hosted dialogs belong to the host's overlay layer, whose backdrop captures the
    // completed page below it. Falling back to a control-local backdrop here can sample
    // only the flat window background and, when nested, create a recursive RenderNode tree.
    val sourceBackdrop = backdrop ?: if (host == null || !isLiquidGlass) {
        LocalLiquidGlassBackdrop.current
    } else {
        null
    }
    val id = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    // Tablets center bottom sheets as cards (see AdaptiveSheet.kt).
    val cardSheet = alignment == Alignment.BottomCenter && usesCardSheets()
    val effectiveAlignment = if (cardSheet) Alignment.Center else alignment
    val windowSnapshot = rememberWindowGlassSnapshot(
        enabled = host == null && isLiquidGlass, identity = id
    )

    if (host != null && (isLiquidGlass || animateInHost)) {
        val dismiss = remember(id) { { latestDismiss() } }
        val dialogContent: @Composable BoxScope.() -> Unit = remember(id) { { latestContent() } }
        val spec = LiquidGlassDialogSpec(
            id = id,
            onDismissRequest = dismiss,
            backdrop = sourceBackdrop,
            shape = shape,
            modifier = modifier,
            alignment = effectiveAlignment,
            contentScrimColor = contentScrimColor,
            backgroundScrimColor = backgroundScrimColor,
            fallbackBlurRadius = fallbackBlurRadius,
            transparencyOverride = transparencyOverride,
            properties = properties,
            maxWidth = maxWidth,
            cardSheet = cardSheet,
            content = dialogContent
        )
        DisposableEffect(host, id) {
            host.show(spec)
            onDispose { host.hide(id) }
        }
        SideEffect { host.update(spec) }
    } else if (isLiquidGlass) {
        // Without a host, record pixels before opening the independent Dialog window.
        // Passing a live LayerBackdrop across windows can build a cyclic native graph.
        if (!windowSnapshot.ready) return
        Dialog(onDismissRequest = onDismissRequest, properties = properties) {
            LiquidGlassSurface(
                modifier = Modifier.widthIn(max = maxWidth).then(modifier).fillMaxWidth(),
                shape = shape,
                fallbackColor = AppColors.CardBg,
                backdrop = windowSnapshot.backdrop,
                contentScrimColor = contentScrimColor,
                transparencyOverride = transparencyOverride,
                provideSurfaceBackdrop = true,
                role = AppSurfaceRole.Overlay,
                fallbackBlurRadius = fallbackBlurRadius,
                forceFallback = windowSnapshot.backdrop == null,
                contentAlignment = Alignment.TopStart,
                content = content
            )
        }
    } else if (cardSheet) {
        CardSheetDialog(
            onDismissRequest = onDismissRequest,
            shape = shape,
            modifier = modifier,
            properties = properties,
            content = content
        )
    } else {
        Dialog(onDismissRequest = onDismissRequest, properties = properties) {
            Surface(
                modifier = Modifier.widthIn(max = maxWidth).then(modifier).fillMaxWidth(),
                shape = shape,
                color = AppColors.CardBg,
                contentColor = AppColors.TextPrimary
            ) {
                Box(contentAlignment = Alignment.TopStart, content = content)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiquidGlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    contentScrimColor: Color = AppColors.CardBg.copy(alpha = 0.60f),
    backgroundScrimColor: Color = Color.Black.copy(alpha = 0.20f),
    fallbackBlurRadius: androidx.compose.ui.unit.Dp = AppPresentation.OverlayFallbackBlur,
    transparencyOverride: Float? = null,
    actions: List<AppDialogAction>? = null,
    titleText: String? = null
) {
    // iOS 26 / iOS 27.2 液态玻璃确认框：所有带 titleText + actions 的确认弹窗统一走新细线版式。
    if (actions != null && titleText != null) {
        Ios26LiquidAlertDialog(
            onDismissRequest = onDismissRequest,
            titleText = titleText,
            text = text,
            actions = actions,
            modifier = modifier,
            backdrop = backdrop,
            properties = properties,
            contentScrimColor = contentScrimColor,
            backgroundScrimColor = backgroundScrimColor,
            fallbackBlurRadius = fallbackBlurRadius,
            transparencyOverride = transparencyOverride
        )
        return
    }
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val resolvedTitle: (@Composable () -> Unit)? = titleText?.let { value -> { Text(value) } } ?: title

    // Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 对话框不再退回 Material 3 AlertDialog，
    // 全部落到 mochi-compose 的 MochiDialog（iOS 26 胶囊按钮、弹簧缩放进场、预见式返回）。
    if (!isLiquidGlass) {
        if (actions != null && titleText != null) {
            val mochiActions = actions.map { action ->
                MochiDialogAction(
                    label = action.text,
                    role = when (action.role) {
                        AppDialogActionRole.Primary -> MochiDialogActionRole.Primary
                        AppDialogActionRole.Destructive -> MochiDialogActionRole.Destructive
                        AppDialogActionRole.Cancel -> MochiDialogActionRole.Cancel
                        AppDialogActionRole.Secondary -> MochiDialogActionRole.Default
                    },
                    enabled = action.enabled,
                    onClick = action.onClick
                )
            }
            MochiDialog(
                visible = true,
                onDismissRequest = onDismissRequest,
                title = titleText,
                actions = mochiActions.toImmutableList(),
                modifier = modifier,
                content = if (text != null) { { text() } } else null,
            )
        } else {
            // 旧插槽调用（自绘 title / confirmButton 组合）：仍收进 MochiDialog 的卡片与动效里。
            MochiDialog(
                visible = true,
                onDismissRequest = onDismissRequest,
                title = "",
                actions = persistentListOf(),
                modifier = modifier,
                content = {
                    resolvedTitle?.invoke()
                    text?.invoke()
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                },
            )
        }
        return
    }

    LiquidGlassDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        maxWidth = AppPresentation.AlertMaxWidth,
        backdrop = backdrop,
        shape = AppRoundedCornerShape(AppPresentation.DialogCorner),
        properties = properties,
        contentScrimColor = contentScrimColor,
        backgroundScrimColor = backgroundScrimColor,
        fallbackBlurRadius = fallbackBlurRadius,
        transparencyOverride = transparencyOverride
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            resolvedTitle?.let {
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                    fontSize = AppType.Section, fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary, textAlign = TextAlign.Start
                )) { Box(Modifier.fillMaxWidth()) { it() } }
            }
            text?.let {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (resolvedTitle != null) 12.dp else 0.dp, bottom = 20.dp)
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(
                        fontSize = AppType.BodySmall, color = AppColors.TextSecondary,
                        textAlign = TextAlign.Start
                    )) { it() }
                }
            }
            if (text == null) Box(Modifier.padding(top = 20.dp))
            if (actions != null) AppDialogActions(actions) else FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

/**
 * iOS 26 / iOS 27.2 Liquid Glass 确认弹窗：
 * - 居中加粗标题 + 居中简短副标题；
 * - 按钮逐行竖向排列，每行 52dp 热区，行间 0.5dp #E5E5EA / #38383A 细线；
 * - 删除红 #FF3B30、取消 / 主操作 Apple 蓝 #007AFF；
 * - 浅色 / 深色都铺液态玻璃底板 + 光学棱边，弹入为克制弹簧缩放。
 */
@Composable
private fun Ios26LiquidAlertDialog(
    onDismissRequest: () -> Unit,
    titleText: String,
    text: (@Composable () -> Unit)?,
    actions: List<AppDialogAction>,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    properties: DialogProperties = DialogProperties(),
    contentScrimColor: Color = AppColors.CardBg.copy(alpha = 0.60f),
    backgroundScrimColor: Color = Color.Black.copy(alpha = 0.20f),
    fallbackBlurRadius: Dp = AppPresentation.OverlayFallbackBlur,
    transparencyOverride: Float? = null
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val alertShape = AppRoundedCornerShape(36.dp)
    if (isLiquidGlass) {
        LiquidGlassDialog(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            backdrop = backdrop,
            shape = alertShape,
            maxWidth = AppPresentation.AlertMaxWidth,
            contentScrimColor = contentScrimColor,
            backgroundScrimColor = backgroundScrimColor,
            fallbackBlurRadius = fallbackBlurRadius,
            transparencyOverride = transparencyOverride,
            properties = properties
        ) {
            Ios26AlertCardContent(title = titleText, text = text, actions = actions)
        }
        return
    }
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        val motion = LocalMotionEnabled.current
        val entrance = remember { Animatable(if (motion) 0f else 1f) }
        LaunchedEffect(Unit) {
            if (motion) entrance.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 420f))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                forceGlass = true,
                controlEdge = true,
                interactive = false,
                role = AppSurfaceRole.Overlay,
                shape = alertShape,
                fallbackColor = ios26GlassBase(),
                contentScrimColor = ios26GlassHighlight(),
                modifier = Modifier
                    .widthIn(max = AppPresentation.AlertMaxWidth)
                    .fillMaxWidth()
                    .then(modifier)
                    .graphicsLayer {
                        val p = entrance.value.coerceIn(0f, 1f)
                        scaleX = 0.92f + 0.08f * p
                        scaleY = 0.92f + 0.08f * p
                        alpha = p
                    }
            ) {
                Ios26AlertCardContent(title = titleText, text = text, actions = actions)
            }
        }
    }
}

@Composable
private fun Ios26AlertCardContent(
    title: String,
    text: (@Composable () -> Unit)?,
    actions: List<AppDialogAction>
) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (text != null) {
                Spacer(Modifier.height(6.dp))
                ProvideTextStyle(
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = AppColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) { text() }
                }
            }
        }
        actions.forEach { action ->
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(ios26Hairline()))
            Ios26AlertActionRow(action)
        }
    }
}

@Composable
private fun Ios26AlertActionRow(action: AppDialogAction) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalMotionEnabled.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && action.enabled && motion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 900f),
        label = "ios26AlertActionPress"
    )
    val ink = when {
        !action.enabled -> AppColors.TextSecondary.copy(alpha = 0.45f)
        action.contentColor != null -> action.contentColor
        action.role == AppDialogActionRole.Destructive -> ios26Destructive()
        action.role == AppDialogActionRole.Cancel -> AppColors.Accent
        action.role == AppDialogActionRole.Primary -> AppColors.Accent
        else -> AppColors.TextPrimary
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .background(if (pressed && action.enabled) AppColors.TextPrimary.copy(alpha = 0.05f) else Color.Transparent)
            .clickable(
                enabled = action.enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = action.onClick
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = action.text,
            color = ink,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
