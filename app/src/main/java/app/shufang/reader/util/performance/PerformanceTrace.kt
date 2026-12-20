package app.shufang.reader.util.performance

import android.os.Build
import android.os.Trace

internal inline fun <T> tracePerformance(name: String, block: () -> T): T {
    if (!Trace.isEnabled()) return block()
    Trace.beginSection(name)
    try {
        return block()
    } finally {
        Trace.endSection()
    }
}
