@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod")

package app.shufang.reader.shufang.feature.pwa

import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M3 Issue #38：PWA 包安装 / Zip Slip 防护 / 符号链接 / 上限 / 单 HTML 兜底纯 JVM 单测。 */
class PwaPackageInstallerTest {

    private lateinit var root: File
    private var now = 1_000L

    @Before
    fun setUp() {
        root = ZipTestSupport.newTempRoot("pwa-installer")
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun newInstaller(
        limits: ZipSafetyLimits = ZipSafetyLimits(),
        id: String = "pwa-test"
    ): PwaPackageInstaller = PwaPackageInstaller(
        rootDir = File(root, "pwa"),
        limits = limits,
        clock = { ++now },
        idFactory = { id }
    )

    private fun zipFile(name: String): File = File(root, name)

    @Test
    fun installZipExtractsFilesListsAndDeletes() {
        val installer = newInstaller()
        val zip = ZipTestSupport.writeZipText(
            zipFile("app.zip"),
            mapOf(
                "manifest.json" to """{"name":"示例应用","short_name":"示例","start_url":"index.html",
                    "display":"standalone","theme_color":"#0A84FF"}""",
                "index.html" to "<!doctype html><title>示例</title>",
                "assets/app.js" to "console.log('hi')",
                "styles/main.css" to "body{}"
            )
        )

        val result = installer.installZip(zip, "我的应用.zip")

        assertTrue(result is PwaInstallResult.Success)
        val pwa = (result as PwaInstallResult.Success).pwa
        assertEquals("pwa-test", pwa.id)
        assertEquals("示例应用", pwa.name)
        assertEquals("示例", pwa.shortName)
        assertEquals("index.html", pwa.startUrl)
        assertEquals(PwaDisplayMode.STANDALONE, pwa.display)
        assertEquals("#0A84FF", pwa.themeColor)
        assertEquals(4, pwa.fileCount)
        assertFalse(pwa.isHtmlFallback)
        val dir = installer.contentDir(pwa.id)
        assertNotNull(dir)
        assertTrue(File(dir, "index.html").isFile)
        assertTrue(File(dir, "assets/app.js").isFile)
        assertTrue(File(dir, "styles/main.css").isFile)

        val listed = installer.listInstalled()
        assertEquals(1, listed.size)
        assertEquals(pwa, listed.single())
        assertEquals(pwa, installer.find(pwa.id))

        assertTrue(installer.delete(pwa.id))
        assertFalse(File(dir, "index.html").exists())
        assertNull(installer.find(pwa.id))
        assertTrue(installer.listInstalled().isEmpty())
    }

    @Test
    fun rejectsZipSlipAndAbsoluteTraversalWithoutWritingOutsideRoot() {
        val installer = newInstaller()
        val outside = File(root, "escape.txt")
        val escapeZip = ZipTestSupport.writeZipText(
            zipFile("escape.zip"),
            mapOf("index.html" to "<html></html>", "../escape.txt" to "evil")
        )
        val escapeResult = installer.installZip(escapeZip, "a.zip") as PwaInstallResult.Failure
        assertEquals(PwaInstallError.UNSAFE_ENTRY, escapeResult.error)
        assertFalse(outside.exists())
        assertFalse(File(root, "pwa").exists())

        val absoluteZip = ZipTestSupport.writeZipText(
            zipFile("absolute.zip"),
            mapOf("index.html" to "<html></html>", "/abs.txt" to "evil")
        )
        val absoluteResult = installer.installZip(absoluteZip, "b.zip") as PwaInstallResult.Failure
        assertEquals(PwaInstallError.UNSAFE_ENTRY, absoluteResult.error)

        val nestedZip = ZipTestSupport.writeZipText(
            zipFile("nested.zip"),
            mapOf("index.html" to "<html></html>", "notes/../../evil.txt" to "evil")
        )
        val nestedResult = installer.installZip(nestedZip, "c.zip") as PwaInstallResult.Failure
        assertEquals(PwaInstallError.UNSAFE_ENTRY, nestedResult.error)
        assertFalse(File(root, "evil.txt").exists())
        assertTrue(installer.listInstalled().isEmpty())
    }

    @Test
    fun rejectsUnixSymlinkEntry() {
        val installer = newInstaller()
        val zip = ZipTestSupport.writeZipText(
            zipFile("symlink.zip"),
            mapOf("index.html" to "<html></html>", "link.html" to "/etc/passwd")
        )
        ZipTestSupport.markEntryAsUnixSymlink(zip, "link.html")

        val result = installer.installZip(zip, "symlink.zip") as PwaInstallResult.Failure

        assertEquals(PwaInstallError.UNSAFE_ENTRY, result.error)
        assertEquals("symlink", result.detail)
        assertTrue(installer.listInstalled().isEmpty())
        assertFalse(File(root, "pwa/pwa-test").exists())
    }

    @Test
    fun enforcesFileCountAndSizeLimits() {
        val limits = ZipSafetyLimits(maxFiles = 2, maxTotalBytes = 1_000L, maxSingleFileBytes = 500L)
        val installer = newInstaller(limits = limits, id = "pwa-limit")
        val tooMany = ZipTestSupport.writeZipText(
            zipFile("many.zip"),
            mapOf("index.html" to "<html></html>", "a.txt" to "a", "b.txt" to "b")
        )
        assertEquals(
            PwaInstallResult.Failure(PwaInstallError.TOO_MANY_FILES),
            installer.installZip(tooMany, "many.zip")
        )

        val tooBig = ZipTestSupport.writeZipText(
            zipFile("big.zip"),
            mapOf("index.html" to "<html></html>", "big.txt" to "x".repeat(600))
        )
        val bigResult = installer.installZip(tooBig, "big.zip") as PwaInstallResult.Failure
        assertEquals(PwaInstallError.TOO_LARGE, bigResult.error)
        assertTrue(installer.listInstalled().isEmpty())
    }

    @Test
    fun singleRootFolderZipStripsWrapperPrefix() {
        val installer = newInstaller(id = "pwa-wrapped")
        val zip = ZipTestSupport.writeZipText(
            zipFile("wrapped.zip"),
            mapOf(
                "site/manifest.json" to """{"name":"套壳应用","start_url":"index.html"}""",
                "site/index.html" to "<html></html>",
                "site/app.js" to "1"
            )
        )

        val result = installer.installZip(zip, "wrapped.zip") as PwaInstallResult.Success

        assertEquals("套壳应用", result.pwa.name)
        assertEquals("index.html", result.pwa.startUrl)
        assertEquals(3, result.pwa.fileCount)
        val dir = installer.contentDir(result.pwa.id)!!
        assertTrue(File(dir, "index.html").isFile)
        assertFalse(File(dir, "site/index.html").exists())
    }

    @Test
    fun zipWithoutManifestFallsBackToRootHtmlMetadata() {
        val installer = newInstaller(id = "pwa-html")
        val zip = ZipTestSupport.writeZipText(
            zipFile("htmlapp.zip"),
            mapOf(
                "index.html" to "<!doctype html><html><head><title>网页工具</title>" +
                    "<meta name=\"theme-color\" content=\"#34C759\"></head></html>",
                "style.css" to "body{}"
            )
        )

        val result = installer.installZip(zip, "网页工具.zip") as PwaInstallResult.Success

        assertTrue(result.pwa.isHtmlFallback)
        assertEquals("网页工具", result.pwa.name)
        assertEquals("#34C759", result.pwa.themeColor)
        assertEquals(PwaDisplayMode.FULLSCREEN, result.pwa.display)
        assertEquals("index.html", result.pwa.startUrl)
        assertEquals(2, result.pwa.fileCount)
    }

    @Test
    fun installHtmlFileWritesIndexHtmlAndMetadata() {
        val installer = newInstaller(id = "pwa-single")
        val html = File(root, "single.html").apply {
            writeText("<!doctype html><title>离线计算器</title><body>ok</body>")
        }

        val result = installer.installHtml(html, "离线计算器.html") as PwaInstallResult.Success

        assertEquals("离线计算器", result.pwa.name)
        assertTrue(result.pwa.isHtmlFallback)
        assertEquals("index.html", result.pwa.startUrl)
        assertEquals(PwaDisplayMode.FULLSCREEN, result.pwa.display)
        assertEquals(html.length(), result.pwa.sizeBytes)
        val installed = installer.contentDir(result.pwa.id)!!
        assertArrayEquals(html.readBytes(), File(installed, "index.html").readBytes())
    }

    @Test
    fun manifestStartUrlIsHonoredOrFallsBackAndMissingPageFails() {
        val nestedInstaller = newInstaller(id = "pwa-nested")
        val nestedZip = ZipTestSupport.writeZipText(
            zipFile("nested-page.zip"),
            mapOf(
                "manifest.json" to """{"name":"深层入口","start_url":"pages/home.html"}""",
                "pages/home.html" to "<html></html>",
                "index.html" to "<html></html>"
            )
        )
        val nested = nestedInstaller.installZip(nestedZip, "nested.zip") as PwaInstallResult.Success
        assertEquals("pages/home.html", nested.pwa.startUrl)

        val fallbackInstaller = newInstaller(id = "pwa-fallback")
        val fallbackZip = ZipTestSupport.writeZipText(
            zipFile("fallback-start.zip"),
            mapOf(
                "manifest.json" to """{"name":"入口回退","start_url":"missing/page.html"}""",
                "index.html" to "<html></html>"
            )
        )
        val fallback = fallbackInstaller.installZip(fallbackZip, "fb.zip") as PwaInstallResult.Success
        assertEquals("index.html", fallback.pwa.startUrl)
        assertEquals("入口回退", fallback.pwa.name)

        val missingInstaller = newInstaller(id = "pwa-missing")
        val missingZip = ZipTestSupport.writeZipText(
            zipFile("missing.zip"),
            mapOf("manifest.json" to """{"name":"缺入口","start_url":"pages/missing.html"}""")
        )
        val missing = missingInstaller.installZip(missingZip, "missing.zip") as PwaInstallResult.Failure
        assertEquals(PwaInstallError.NO_ENTRY_PAGE, missing.error)
    }
}
