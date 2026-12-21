package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 UI 尾巴 —— 全 App 用户可见轻提示统一走 MochiToastHost，
// 不再出现 Android 系统 Toast 的灰黑胶囊。后台 Service / Receiver 的系统级通知保持原样。

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState

/** One user-visible light notice routed to [AppMochiToastHost]. */
internal data class AppToastEvent(
    val id: Long,
    val message: String,
    val long: Boolean = false
)

/**
 * Process-wide light toast queue for ViewModels and non-composable callbacks that have no
 * direct access to a [ui.feice.mochi.basic.MochiToastState]. Compose screens and Activity
 * roots host one [AppMochiToastHost]; background services keep using system notifications.
 *
 * Events wait in [pending] until a host consumes them, so a notice emitted during Activity
 * creation is not lost before the first composition starts.
 */
internal object AppToastBus {
    private val nextId = AtomicLong(0L)
    private val _pending = MutableStateFlow<List<AppToastEvent>>(emptyList())
    val pending: StateFlow<List<AppToastEvent>> = _pending

    fun show(message: String, long: Boolean = false) {
        if (message.isBlank()) return
        _pending.update { current ->
            current + AppToastEvent(id = nextId.incrementAndGet(), message = message, long = long)
        }
    }

    fun consume(ids: Set<Long>) {
        if (ids.isEmpty()) return
        _pending.update { current -> current.filterNot { it.id in ids } }
    }
}

/**
 * A single Mochi toast host for the current window. Rendered through mochi-compose's
 * in-window overlay, so it does not consume layout space and can sit at any Activity or
 * screen root.
 */
@Suppress("FunctionNaming")
@Composable
fun AppMochiToastHost(modifier: Modifier = Modifier) {
    val toastState = rememberMochiToastState()
    LaunchedEffect(Unit) {
        AppToastBus.pending.collect { events ->
            if (events.isEmpty()) return@collect
            events.forEach { event ->
                toastState.show(
                    title = event.message,
                    durationMillis = if (event.long) 3500L else 2400L
                )
            }
            AppToastBus.consume(events.map { it.id }.toSet())
        }
    }
    MochiToastHost(state = toastState, modifier = modifier)
}
