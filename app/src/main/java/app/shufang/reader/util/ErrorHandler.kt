package app.shufang.reader.util

import android.content.Context
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.R
import kotlinx.coroutines.CoroutineExceptionHandler
import app.shufang.reader.util.diagnostics.DiagnosticLevel
import app.shufang.reader.util.diagnostics.DiagnosticLogger

object ErrorHandler {
    private const val TAG = "ErrorHandler"
    @Volatile private var diagnosticLogger: DiagnosticLogger? = null

    fun installDiagnosticLogger(logger: DiagnosticLogger) {
        diagnosticLogger = logger
    }

    fun handleException(context: Context, exception: Throwable) {
        diagnosticLogger?.log(
            category = "app",
            event = "handled_exception",
            level = DiagnosticLevel.ERROR,
            throwable = exception
        )
        val message = when (exception) {
            is java.io.FileNotFoundException -> context.getString(R.string.error_file_not_found)
            is java.io.IOException -> context.getString(R.string.error_file_read)
            is SecurityException -> context.getString(R.string.error_permission_denied)
            else -> context.getString(R.string.error_unknown_detail, exception.message.orEmpty())
        }

        AppToastBus.show(message)
    }

    fun createExceptionHandler(context: Context): CoroutineExceptionHandler {
        return CoroutineExceptionHandler { _, exception ->
            handleException(context, exception)
        }
    }

    /** 保留 [context] 参数以兼容旧调用签名；实际提示走 MochiToast 事件总线。 */
    @Suppress("UnusedParameter")
    fun showError(context: Context, message: String) {
        AppToastBus.show(message)
    }

    /** 保留 [context] 参数以兼容旧调用签名；实际提示走 MochiToast 事件总线。 */
    @Suppress("UnusedParameter")
    fun showSuccess(context: Context, message: String) {
        AppToastBus.show(message)
    }
}
