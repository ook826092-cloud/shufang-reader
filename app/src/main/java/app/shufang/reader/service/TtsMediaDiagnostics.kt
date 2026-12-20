package app.shufang.reader.service

import android.view.KeyEvent
import app.shufang.reader.BuildConfig
import app.shufang.reader.tts.TtsController
import app.shufang.reader.util.diagnostics.DiagnosticLevel
import app.shufang.reader.util.diagnostics.DiagnosticLoggerRegistry

internal fun logMediaButtonDelivery(
    source: String,
    event: KeyEvent,
    result: TtsMediaButtons.Result,
    controller: TtsController
) {
    // Infrequent and content-free: retain these in normal diagnostic exports too, so
    // headset failures on another user's device can be distinguished from routing failures.
    DiagnosticLoggerRegistry.logger?.log(
        category = "tts",
        event = "media_button_received",
        level = DiagnosticLevel.INFO,
        attributes = mapOf(
            "source" to source,
            "keyCode" to event.keyCode,
            "action" to event.action,
            "repeatCount" to event.repeatCount,
            "command" to (result.command?.name ?: "none"),
            "stateBefore" to result.stateBefore.name,
            "outcome" to result.outcome.name,
            "consumed" to result.consumed
        ),
        bookId = controller.activeBookId.value,
        result = result.outcome.name.lowercase()
    )
}

internal fun logTtsServiceEvent(
    event: String,
    controller: TtsController,
    attributes: Map<String, Any?> = emptyMap(),
    throwable: Throwable? = null,
    level: DiagnosticLevel = DiagnosticLevel.INFO,
    result: String? = null
) {
    if (!BuildConfig.DIAGNOSTIC_BUILD && event != "transport_command_received") return
    DiagnosticLoggerRegistry.logger?.log(
        category = "tts",
        event = event,
        level = level,
        attributes = attributes,
        throwable = throwable,
        bookId = controller.activeBookId.value,
        result = result
    )
}
