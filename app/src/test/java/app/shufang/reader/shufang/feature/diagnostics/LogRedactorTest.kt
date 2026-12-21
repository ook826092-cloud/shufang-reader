package app.shufang.reader.shufang.feature.diagnostics

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * 脱敏规则补强单测：IPv6（含不误伤时间/版本号）、独立 JWT、常见裸密钥前缀、
 * 导出开关 `redact=true` vs `redact=false`，以及 `LogRedactor(redact=false)` 透传行为。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogRedactorTest {

    private val tempRoots = ArrayList<File>()
    private val now: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        tempRoots.clear()
    }

    @After
    fun tearDown() {
        for (root in tempRoots) root.deleteRecursively()
    }

    private fun newRootDir(): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "shufang-redactor-test-${UUID.randomUUID()}")
        tempRoots.add(dir)
        return dir
    }

    // ─── IPv6 ───

    @Test
    fun ipv6_standardAndCompressed_areRedacted() {
        val redactor = LogRedactor()
        val addresses = listOf(
            "2001:0db8:85a3:0000:0000:8a2e:0370:7334",
            "2001:db8::1",
            "fe80::1ff:fe23:4567:890a",
            "::1",
            "2001:db8:0:0:0:0:2:1",
            "::ffff:192.168.1.25"
        )
        for (address in addresses) {
            val text = redactor.sanitizeText("peer $address connected", 256)
            assertFalse("IPv6 应被脱敏: $address -> $text", text.contains(address))
            assertTrue("应替换为 [IP]: $address -> $text", text.contains("[IP]"))
            assertEquals("connected", text.substringAfterLast(' '))

            val body = redactor.sanitizeBody("{\"peer\":\"$address\"}")
            assertFalse("响应体 IPv6 应被脱敏: $body", body.contains(address))
            assertTrue(body.contains("[IP]"))

            val stack = redactor.sanitizeStackTrace("java.io.IOException: timeout to $address")
            assertFalse("堆栈 IPv6 应被脱敏: $stack", stack.contains(address))
            assertTrue(stack.contains("[IP]"))
        }
    }

    @Test
    fun ipv6_doesNotDamageTimestampsOrVersionNumbers() {
        val redactor = LogRedactor()
        val safeSamples = listOf(
            "2026-12-21 12:34:56",
            "time=12:34:56, elapsed 00:12:34:56",
            "version v1:2:3 kernel 6.8.0",
            "build 1:2:3:4",
            "HH:mm:ss format"
        )
        for (sample in safeSamples) {
            assertEquals(sample, redactor.sanitizeText(sample, 256))
            assertEquals(sample, redactor.sanitizeBody(sample))
            assertEquals(sample, redactor.sanitizeStackTrace(sample))
        }
        // IPv4 仍照常脱敏
        val ipv4 = redactor.sanitizeText("ip 10.0.0.8 port 8080", 256)
        assertFalse(ipv4.contains("10.0.0.8"))
        assertTrue(ipv4.contains("[IP]"))
        assertTrue(ipv4.contains("port 8080"))
    }

    // ─── 独立 JWT ───

    @Test
    fun standaloneJwt_isRedactedInTextAndBody() {
        val redactor = LogRedactor()
        val jwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9." +
            "eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIn0." +
            "SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c"

        val text = redactor.sanitizeText("standalone credential $jwt accepted", 512)
        assertFalse("独立 JWT 不得残留", text.contains(jwt))
        assertTrue(text.contains("[REDACTED]"))
        assertTrue(text.contains("standalone credential"))
        assertTrue(text.contains("accepted"))

        val body = redactor.sanitizeBody("{\"note\":\"$jwt\",\"ok\":true}")
        assertFalse(body.contains(jwt))
        assertTrue(body.contains("[REDACTED]"))
        assertTrue(body.contains("\"ok\":true"))

        val stack = redactor.sanitizeStackTrace("java.lang.IllegalStateException: jwt=$jwt")
        assertFalse(stack.contains(jwt))
    }

    // ─── 常见裸密钥前缀 ───

    @Test
    fun bareSecretPrefixes_areRedactedInTextBodyAndStack() {
        val redactor = LogRedactor()
        val secrets = listOf(
            "ghp" + "_" + "A".repeat(36),
            "github_pat" + "_" + "B".repeat(30),
            "gho" + "_" + "C".repeat(36),
            "ghu" + "_" + "D".repeat(36),
            "ghs" + "_" + "E".repeat(36),
            "sk" + "-" + "F".repeat(32),
            "sk-ant-api03-" + "G".repeat(40),
            "AIza" + "H".repeat(35),
            "xoxb-" + "1111111111-abcdefghij",
            "xoxp-" + "2222222222-klmnopqrst",
            "AKIA" + "IOSFODNN7EXAMPLE"
        )
        for (secret in secrets) {
            val text = redactor.sanitizeText("key=$secret end", 512)
            assertFalse("明文密钥不得残留: $secret", text.contains(secret))
            assertTrue("应替换为 [REDACTED]: $text", text.contains("[REDACTED]"))

            val body = redactor.sanitizeBody("{\"value\":\"$secret\"}")
            assertFalse("响应体密钥不得残留: $secret", body.contains(secret))
            assertTrue(body.contains("[REDACTED]"))

            val stack = redactor.sanitizeStackTrace("java.lang.RuntimeException: leaked $secret")
            assertFalse("堆栈密钥不得残留: $secret", stack.contains(secret))
            assertTrue(stack.contains("[REDACTED]"))
        }
        // 正常短文本不被误伤
        assertEquals("task-sk-short note", redactor.sanitizeText("task-sk-short note", 256))
    }

    @Test
    fun urlQuery_withJwtOrBareSecret_isRedacted() {
        val redactor = LogRedactor()
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI0MiJ9.signaturepart0123456789"
        val token = "ghp" + "_" + "Z".repeat(36)
        val url = "https://api.example.com/v1/search?id=$jwt&gh=$token&page=2"
        val sanitized = redactor.sanitizeUrl(url)
        assertFalse(sanitized.contains(jwt))
        assertFalse(sanitized.contains(token))
        assertTrue(sanitized.contains("id=[REDACTED]"))
        assertTrue(sanitized.contains("gh=[REDACTED]"))
        assertTrue(sanitized.contains("page=2"))
    }

    // ─── redact 开关 ───

    @Test
    fun redactFlagFalse_passesThroughAndKeepsSaltHashConsistent() {
        val passThrough = LogRedactor(redact = false)
        val rawText = "Bearer SECRET bearer ok alice@example.com 2001:db8::1 12:34:56"
        assertEquals(rawText, passThrough.sanitizeText(rawText, 16))
        assertEquals("Bearer SECRET", passThrough.redactHeaderValue("Authorization", "Bearer SECRET"))
        assertEquals(mapOf("Cookie" to "sid=RAW"), passThrough.redactHeaders(mapOf("Cookie" to "sid=RAW")))
        val rawUrl = "https://u:p@api.example.com/p?token=RAW#frag"
        assertEquals(rawUrl, passThrough.sanitizeUrl(rawUrl))
        assertEquals("{\"token\":\"RAW\"}", passThrough.sanitizeBody("{\"token\":\"RAW\"}"))
        assertEquals("stack at 10.0.0.1", passThrough.sanitizeStackTrace("stack at 10.0.0.1"))

        // 默认 redact=true 仍脱敏
        val active = LogRedactor()
        assertFalse(active.sanitizeText(rawText, 256).contains("SECRET"))
        assertEquals("u:p@api.example.com", "u:p@api.example.com")
        assertFalse(active.sanitizeUrl(rawUrl).contains("RAW"))

        // 盐值哈希与 redact 开关无关，保持与上游同源一致
        assertEquals(
            LogRedactor("same-salt").hashIdentifier("book-42"),
            LogRedactor("same-salt", redact = false).hashIdentifier("book-42")
        )
        assertEquals(16, LogRedactor("same-salt").hashIdentifier("book-42").length)
    }

    // ─── 导出 redact=true vs redact=false ───

    @Test
    fun export_defaultRedacts_andRedactFalseExportsRawSensitiveFields() {
        val root = newRootDir()
        val engine = LogRetentionEngine(
            rootDir = root,
            initialPolicy = LogRetentionPolicy(enabled = true),
            clock = { now }
        )
        val redactor = LogRedactor()

        val rawUrl = "https://api.example.com/v1/books?access_token=RAW_TOKEN_VALUE&page=2"
        val rawRequestHeaders = mapOf(
            "Authorization" to "Bearer RAW_BEARER_VALUE",
            "Cookie" to "sid=RAW_COOKIE_VALUE",
            "X-API-Key" to "RAW_KEY_VALUE",
            "Accept" to "application/json"
        )
        val rawResponseHeaders = mapOf(
            "Set-Cookie" to "sid=RAW_SET_COOKIE_VALUE; HttpOnly",
            "Content-Type" to "application/json"
        )
        val rawBody = "{\"token\":\"RAW_BODY_TOKEN\",\"note\":\"联系 alice@example.com\",\"peer\":\"2001:db8::7\"}"
        val rawErrorMessage = "Bearer RAW_LOG_BEARER failed from 2001:db8::1 user alice@example.com"
        val rawStackTrace = "java.lang.IllegalStateException: crash token=RAW_STACK_TOKEN at 192.168.1.25"
        val rawCrumb = "翻页 token=RAW_CRUMB_VALUE"
        val rawExtra = mapOf("bookUrl" to "https://cdn.example.com/book.epub?signature=RAW_SIG_VALUE")

        val request = RequestLogEntry(
            id = "req-raw",
            timestamp = now - 2_000,
            method = "POST",
            url = redactor.sanitizeUrl(rawUrl),
            host = "api.example.com",
            path = "/v1/books",
            statusCode = 200,
            durationMs = 88,
            protocol = "h2",
            requestHeaders = redactor.redactHeaders(rawRequestHeaders),
            responseHeaders = redactor.redactHeaders(rawResponseHeaders),
            responseBodySummary = redactor.sanitizeBody(rawBody),
            responseBytes = 512,
            raw = RequestLogRaw(
                url = rawUrl,
                host = "api.example.com",
                requestHeaders = rawRequestHeaders,
                responseHeaders = rawResponseHeaders,
                responseBodySummary = rawBody
            )
        )
        val error = ErrorLogEntry(
            id = "err-raw",
            timestamp = now - 1_000,
            source = ErrorSource.UNCAUGHT,
            tag = "uncaught",
            message = redactor.sanitizeText(rawErrorMessage, 1024),
            exceptionType = "java.lang.IllegalStateException",
            threadName = "main",
            stackTrace = redactor.sanitizeStackTrace(rawStackTrace),
            appVersion = "1.2.3",
            deviceModel = "Pixel Test",
            androidVersion = "Android 15 (API 35)",
            breadcrumbs = listOf(Breadcrumb(now - 500, redactor.sanitizeText(rawCrumb, 160))),
            extra = rawExtra.mapValues { (_, value) -> redactor.sanitizeText(value, 256) },
            raw = ErrorLogRaw(
                message = rawErrorMessage,
                stackTrace = rawStackTrace,
                breadcrumbs = listOf(Breadcrumb(now - 500, rawCrumb)),
                extra = rawExtra
            )
        )
        assertTrue(engine.append(LogChannel.REQUEST, request.timestamp, request.toJsonLine()))
        assertTrue(engine.append(LogChannel.ERROR, error.timestamp, error.toJsonLine()))

        val exporter = LogExporter(
            engine = engine,
            redactor = redactor,
            deviceInfoProvider = { DeviceInfo("1.2.3", "Pixel Test", "Android 15 (API 35)") },
            clock = { now },
            appVersion = "1.2.3"
        )

        val sensitiveValues = listOf(
            "RAW_TOKEN_VALUE",
            "RAW_BEARER_VALUE",
            "RAW_COOKIE_VALUE",
            "RAW_KEY_VALUE",
            "RAW_SET_COOKIE_VALUE",
            "RAW_BODY_TOKEN",
            "RAW_LOG_BEARER",
            "RAW_STACK_TOKEN",
            "RAW_CRUMB_VALUE",
            "RAW_SIG_VALUE",
            "alice@example.com",
            "192.168.1.25",
            "2001:db8::1",
            "2001:db8::7"
        )

        for (format in LogExportFormat.values()) {
            // 默认（不传 redact）= redact true：不得泄露任何原始敏感值
            val defaultReport = exporter.generate(format)
            assertTrue(defaultReport.meta.redacted)
            for (secret in sensitiveValues) {
                assertFalse("$format 默认导出不得泄露 $secret", defaultReport.content.contains(secret))
            }
            assertTrue("$format 默认导出应包含脱敏占位", defaultReport.content.contains("[REDACTED]"))
            if (format == LogExportFormat.JSON) {
                val rootJson = JSONObject(defaultReport.content)
                assertTrue(rootJson.getJSONObject("meta").getBoolean("redacted"))
            }

            // redact=true 显式传参结果一致
            val redactedReport = exporter.generate(format, redact = true)
            assertTrue(redactedReport.meta.redacted)
            for (secret in sensitiveValues) {
                assertFalse("$format redact=true 不得泄露 $secret", redactedReport.content.contains(secret))
            }

            // redact=false：用户主动关闭自动脱敏，导出原始敏感字段
            val unredactedReport = exporter.generate(format, redact = false)
            assertFalse(unredactedReport.meta.redacted)
            for (secret in sensitiveValues) {
                assertTrue("$format redact=false 应包含原始字段 $secret", unredactedReport.content.contains(secret))
            }
            assertTrue(unredactedReport.content.contains("page=2"))
            assertTrue("$format 原文导出应包含未脱敏警示", unredactedReport.content.contains("未脱敏"))
            if (format == LogExportFormat.JSON) {
                val rootJson = JSONObject(unredactedReport.content)
                assertFalse(rootJson.getJSONObject("meta").getBoolean("redacted"))
                val reqJson = rootJson.getJSONArray("requestLogs").getJSONObject(0)
                assertTrue(reqJson.getString("url").contains("access_token=RAW_TOKEN_VALUE"))
                assertTrue(reqJson.getString("url").contains("page=2"))
                assertEquals("Bearer RAW_BEARER_VALUE", reqJson.getJSONObject("requestHeaders").getString("Authorization"))
                assertTrue(reqJson.getString("responseBodySummary").contains("RAW_BODY_TOKEN"))
                val errJson = rootJson.getJSONArray("errorLogs").getJSONObject(0)
                assertTrue(errJson.getString("message").contains("RAW_LOG_BEARER"))
                assertTrue(errJson.getString("stackTrace").contains("RAW_STACK_TOKEN"))
                assertTrue(errJson.getJSONArray("breadcrumbs").getJSONObject(0).getString("action").contains("RAW_CRUMB_VALUE"))
                assertTrue(errJson.getJSONObject("extra").getString("bookUrl").contains("RAW_SIG_VALUE"))
            }
        }

        // 写入文件时同样遵守 redact 开关
        val safeFile = File(newRootDir(), "safe.json")
        val unsafeFile = File(newRootDir(), "unsafe.json")
        exporter.exportToFile(safeFile, LogExportFormat.JSON)
        exporter.exportToFile(unsafeFile, LogExportFormat.JSON, redact = false)
        val safeText = safeFile.readText(Charsets.UTF_8)
        val unsafeText = unsafeFile.readText(Charsets.UTF_8)
        assertFalse(safeText.contains("RAW_TOKEN_VALUE"))
        assertTrue(unsafeText.contains("RAW_TOKEN_VALUE"))
        assertNotNull(JSONObject(unsafeText).optJSONObject("meta"))
    }
}
