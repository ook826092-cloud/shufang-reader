package app.shufang.reader.shufang.feature.diagnostics.perf

import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * 维六：OkHttp 分层耗时监听器（DNS / TCP 连接 / TLS / 请求发送 / 首包 / 响应传输 / 总耗时）。
 *
 * 总开关关闭时 [callStart] 不建状态，其余回调查表为空直接返回（零分配、零记录）。
 * 可用 [factory] 挂到 `OkHttpClient.Builder.eventListenerFactory(...)`，或用
 * `ShufangLogCenter.attachNetworkInterceptor(builder)` 自动挂载。
 */
class PerfOkHttpEventListener(private val monitor: PerfMonitor) : EventListener() {

    private class CallState(
        val startNanos: Long,
        val timestampMs: Long,
        val method: String,
        val host: String,
        val path: String
    ) {
        var dnsStart: Long = -1L
        var dnsEnd: Long = -1L
        var connectStart: Long = -1L
        var connectEnd: Long = -1L
        var tlsStart: Long = -1L
        var tlsEnd: Long = -1L
        var sendStart: Long = -1L
        var sendEnd: Long = -1L
        var headersStart: Long = -1L
        var headersEnd: Long = -1L
        var bodyStart: Long = -1L
        var bodyEnd: Long = -1L
        var statusCode: Int? = null
        var protocolName: String? = null
    }

    private val states = ConcurrentHashMap<Call, CallState>()

    override fun callStart(call: Call) {
        if (!monitor.isRecording) return
        val request = call.request()
        val url = request.url
        states[call] = CallState(
            startNanos = System.nanoTime(),
            timestampMs = System.currentTimeMillis(),
            method = request.method,
            host = url.host,
            path = url.encodedPath.ifEmpty { "/" }
        )
    }

    override fun dnsStart(call: Call, domainName: String) {
        val state = states[call] ?: return
        if (state.dnsStart < 0L) state.dnsStart = System.nanoTime()
    }

    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<java.net.InetAddress>) {
        val state = states[call] ?: return
        state.dnsEnd = System.nanoTime()
    }

    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        val state = states[call] ?: return
        if (state.connectStart < 0L) state.connectStart = System.nanoTime()
    }

    override fun secureConnectStart(call: Call) {
        val state = states[call] ?: return
        if (state.tlsStart < 0L) state.tlsStart = System.nanoTime()
    }

    override fun secureConnectEnd(call: Call, handshake: Handshake?) {
        val state = states[call] ?: return
        state.tlsEnd = System.nanoTime()
    }

    override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) {
        val state = states[call] ?: return
        state.connectEnd = System.nanoTime()
    }

    override fun requestHeadersStart(call: Call) {
        val state = states[call] ?: return
        state.sendStart = System.nanoTime()
    }

    override fun requestHeadersEnd(call: Call, request: Request) {
        val state = states[call] ?: return
        state.sendEnd = System.nanoTime()
    }

    override fun responseHeadersStart(call: Call) {
        val state = states[call] ?: return
        state.headersStart = System.nanoTime()
    }

    override fun responseHeadersEnd(call: Call, response: Response) {
        val state = states[call] ?: return
        state.headersEnd = System.nanoTime()
        state.statusCode = response.code
        state.protocolName = response.protocol.toString()
    }

    override fun responseBodyStart(call: Call) {
        val state = states[call] ?: return
        state.bodyStart = System.nanoTime()
    }

    override fun responseBodyEnd(call: Call, byteCount: Long) {
        val state = states[call] ?: return
        state.bodyEnd = System.nanoTime()
    }

    override fun callEnd(call: Call) {
        finish(call, failed = false, error = null)
    }

    override fun callFailed(call: Call, ioe: IOException) {
        finish(call, failed = true, error = "${ioe.javaClass.simpleName}: ${ioe.message.orEmpty()}")
    }

    private fun finish(call: Call, failed: Boolean, error: String?) {
        val state = states.remove(call) ?: return
        if (!monitor.isRecording) return
        val endNanos = System.nanoTime()
        val totalMs = (endNanos - state.startNanos).coerceAtLeast(0L) / NANOS_PER_MILLI
        val tcpEnd = if (state.tlsStart >= 0L) state.tlsStart else state.connectEnd
        val requestDone = if (state.sendEnd >= 0L) state.sendEnd else state.connectEnd
        val transferStart = if (state.bodyStart >= 0L) state.bodyStart else state.headersEnd
        val record = NetworkTimingRecord(
            timestamp = state.timestampMs,
            method = state.method,
            host = state.host,
            path = state.path,
            protocolName = state.protocolName,
            statusCode = state.statusCode,
            failed = failed,
            errorSummary = error,
            dnsMs = diffMillis(state.dnsStart, state.dnsEnd),
            connectMs = diffMillis(state.connectStart, tcpEnd),
            tlsMs = diffMillis(state.tlsStart, state.tlsEnd),
            sendMs = diffMillis(state.sendStart, state.sendEnd),
            ttfbMs = diffMillis(requestDone, state.headersStart),
            transferMs = diffMillis(transferStart, state.bodyEnd),
            totalMs = totalMs
        )
        monitor.recordNetwork(record)
    }

    private fun diffMillis(startNanos: Long, endNanos: Long): Long? {
        if (startNanos < 0L || endNanos < 0L || endNanos < startNanos) return null
        return (endNanos - startNanos) / NANOS_PER_MILLI
    }

    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L

        fun factory(monitor: PerfMonitor): EventListener.Factory =
            EventListener.Factory { PerfOkHttpEventListener(monitor) }
    }
}
