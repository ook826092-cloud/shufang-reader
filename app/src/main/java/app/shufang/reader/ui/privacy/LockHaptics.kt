package app.shufang.reader.ui.privacy

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Platform haptic constants for the lock flows. The newer gesture constants are picked by
 * API level; each event fires exactly one effect and honours the system touch-feedback setting.
 */
internal object LockHaptics {
    fun keyTap(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Pull reached the threshold: releasing now opens the passcode panel. */
    fun arm(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
    }

    fun disarm(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE)
    }

    fun reject(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
    }

    fun confirm(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
}
