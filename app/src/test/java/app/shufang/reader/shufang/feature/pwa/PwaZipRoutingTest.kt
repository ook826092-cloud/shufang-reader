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

/** M3 Issue #38 + 追加场景：.zip 自动分流（PWA / Markdown 图文包 / 非法包）与相对图片保留。 */
class PwaZipRoutingTest {

    private lateinit var root: File
    private lateinit var pwaInstaller: PwaPackageInstaller
    private lateinit var mdInstaller: MdPackInstaller
    private lateinit var router: PackageImportRouter
    private var now = 5_000L
    private var pwaSeq = 0
    private var mdSeq = 0

    @Before
    fun setUp() {
        root = ZipTestSupport.newTempRoot("pwa-routing")
        pwaInstaller = PwaPackageInstaller(
            rootDir = File(root, "pwa"),
            clock = { ++now },
            idFactory = { "pwa-route-${++pwaSeq}" }
        )
        mdInstaller = MdPackInstaller(
            rootDir = File(root, "md_packs"),
            clock = { ++now },
            idFactory = { "md-route-${++mdSeq}" }
        )
        router = PackageImportRouter(pwaInstaller, mdInstaller)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun zip(name: String): File = File(root, name)

    @Test
    fun zipWithManifestOrRootHtmlRoutesToPwa() {
        val manifestZip = ZipTestSupport.writeZipText(
            zip("webapp.zip"),
            mapOf(
                "manifest.json" to """{"name":"计时器","start_url":"index.html","display":"standalone"}""",
                "index.html" to "<html></html>"
            )
        )
        val manifestRoute = router.importZip(manifestZip, "计时器.zip")
        assertTrue(manifestRoute is PackageImportResult.PwaInstalled)
        assertEquals("计时器", (manifestRoute as PackageImportResult.PwaInstalled).pwa.name)

        val htmlZip = ZipTestSupport.writeZipText(
            zip("html-only.zip"),
            mapOf("index.html" to "<!doctype html><title>单页网页</title>", "app.js" to "1")
        )
        val htmlRoute = router.importZip(htmlZip, "单页网页.zip")
        assertTrue(htmlRoute is PackageImportResult.PwaInstalled)
        assertTrue((htmlRoute as PackageImportResult.PwaInstalled).pwa.isHtmlFallback)
        assertEquals("单页网页", htmlRoute.pwa.name)
        assertEquals(2, pwaInstaller.listInstalled().size)
        assertTrue(mdInstaller.listInstalled().isEmpty())
    }

    @Test
    fun zipWithMarkdownAndImagesRoutesToMarkdownPackPreservingRelativePaths() {
        val imageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
        val coverBytes = byteArrayOf(9, 8, 7, 6)
        val zip = ZipTestSupport.writeZip(
            zip("notes.zip"),
            listOf(
                "notes/index.md" to "# 标题\n\n![](images/pic.png)".toByteArray(),
                "notes/images/pic.png" to imageBytes,
                "notes/deep/chapter.md" to "# 第二章".toByteArray(),
                "cover.jpg" to coverBytes,
                "notes/readme.txt" to "说明".toByteArray()
            )
        )

        val route = router.importZip(zip, "我的笔记.zip")

        assertTrue(route is PackageImportResult.MarkdownPackInstalled)
        val pack = (route as PackageImportResult.MarkdownPackInstalled).pack
        assertEquals("md-route-1", pack.id)
        assertEquals("我的笔记", pack.name)
        assertEquals(5, pack.fileCount)
        assertEquals(
            listOf("notes/index.md", "notes/deep/chapter.md"),
            pack.markdownFiles.map { it.relativePath }
        )
        assertEquals("index", pack.markdownFiles.first().title)
        val dir = mdInstaller.contentDir(pack.id)
        assertNotNull(dir)
        assertArrayEquals(imageBytes, File(dir, "notes/images/pic.png").readBytes())
        assertArrayEquals(coverBytes, File(dir, "cover.jpg").readBytes())
        assertTrue(File(dir, "notes/deep/chapter.md").isFile)
        assertTrue(pwaInstaller.listInstalled().isEmpty())
        assertEquals(1, mdInstaller.listInstalled().size)

        assertTrue(mdInstaller.delete(pack.id))
        assertFalse(File(dir, "notes/index.md").exists())
        assertTrue(mdInstaller.listInstalled().isEmpty())
    }

    @Test
    fun zipWithOnlyUnsupportedFilesIsRejectedAndLeavesNoEntry() {
        val zip = ZipTestSupport.writeZipText(
            zip("only-text.zip"),
            mapOf("readme.txt" to "hello", "data.json" to "{}")
        )

        val route = router.importZip(zip, "only-text.zip")

        assertTrue(route is PackageImportResult.Rejected)
        assertEquals(PwaInstallError.NO_RECOGNIZED_CONTENT, (route as PackageImportResult.Rejected).error)
        assertTrue(pwaInstaller.listInstalled().isEmpty())
        assertTrue(mdInstaller.listInstalled().isEmpty())
        assertFalse(File(root, "pwa/pwa-route-1").exists())
        assertFalse(File(root, "md_packs/md-route-1").exists())
    }

    @Test
    fun manifestTakesPriorityOverMarkdownInSameZip() {
        val zip = ZipTestSupport.writeZipText(
            zip("mixed.zip"),
            mapOf(
                "manifest.json" to """{"name":"混合包"}""",
                "index.html" to "<html></html>",
                "notes/article.md" to "# 文章"
            )
        )

        val route = router.importZip(zip, "mixed.zip")

        assertTrue(route is PackageImportResult.PwaInstalled)
        assertEquals("混合包", (route as PackageImportResult.PwaInstalled).pwa.name)
        assertTrue(mdInstaller.listInstalled().isEmpty())
    }

    @Test
    fun zipSlipInMarkdownPackIsRejectedAsUnsafe() {
        val zip = ZipTestSupport.writeZipText(
            zip("evil-md.zip"),
            mapOf("notes/a.md" to "# a", "../evil.png" to "evil")
        )

        val route = router.importZip(zip, "evil-md.zip")

        assertTrue(route is PackageImportResult.Rejected)
        assertEquals(PwaInstallError.UNSAFE_ENTRY, (route as PackageImportResult.Rejected).error)
        assertFalse(File(root, "evil.png").exists())
        assertTrue(mdInstaller.listInstalled().isEmpty())
    }

    @Test
    fun singleHtmlAndUnsupportedFileRouteByExtensionAndMagic() {
        val html = File(root, "page.txt").apply { writeText("<!doctype html><title>伪装网页</title>") }
        val htmlRoute = router.importFile(html, "某个页面.html")
        assertTrue(htmlRoute is PackageImportResult.PwaInstalled)
        assertEquals("伪装网页", (htmlRoute as PackageImportResult.PwaInstalled).pwa.name)

        val zip = ZipTestSupport.writeZipText(
            File(root, "no-extension"),
            mapOf("index.html" to "<html></html>")
        )
        val zipRoute = router.importFile(zip, "我的网页应用")
        assertTrue(zipRoute is PackageImportResult.PwaInstalled)

        val text = File(root, "plain.txt").apply { writeText("just text") }
        val rejected = router.importFile(text, "plain.txt")
        assertTrue(rejected is PackageImportResult.Rejected)
        assertEquals(PwaInstallError.UNSUPPORTED_FILE, (rejected as PackageImportResult.Rejected).error)
    }

    @Test
    fun preparePreviewRewritesWikiAndRelativeImagesIntoSafeAssetSnapshot() {
        val picBytes = byteArrayOf(1, 3, 5, 7)
        val pic2Bytes = byteArrayOf(2, 4, 6, 8)
        val markdown = """
            # 标题

            ![](images/pic.png)

            ![[pic2.png]]

            ![[../outside.png]]
        """.trimIndent()
        val zip = ZipTestSupport.writeZip(
            zip("preview-pack.zip"),
            listOf(
                "notes/article.md" to markdown.toByteArray(),
                "notes/images/pic.png" to picBytes,
                "assets/pic2.png" to pic2Bytes
            )
        )
        val pack = (router.importZip(zip, "图册.zip") as PackageImportResult.MarkdownPackInstalled).pack

        val preview = mdInstaller.preparePreview(pack.id, "notes/article.md")

        assertNotNull(preview)
        val document = preview!!.documentFile
        assertEquals("article", preview.title)
        assertTrue(document.isFile)
        assertEquals(preview.assetsDir, File(document.parentFile, "assets"))
        val rewritten = document.readText(Charsets.UTF_8)
        assertTrue(rewritten.contains("](notes/images/pic.png)"))
        assertTrue(rewritten.contains("![pic2](assets/pic2.png)"))
        assertFalse(rewritten.contains("![[pic2.png]]"))
        assertTrue(rewritten.contains("![[../outside.png]]"))
        assertArrayEquals(picBytes, File(preview.assetsDir, "notes/images/pic.png").readBytes())
        assertArrayEquals(pic2Bytes, File(preview.assetsDir, "assets/pic2.png").readBytes())

        val original = mdInstaller.originalFile(pack.id, "notes/article.md")
        assertNotNull(original)
        assertEquals(markdown, original!!.readText(Charsets.UTF_8))
        assertNull(mdInstaller.originalFile(pack.id, "../escape.md"))
        assertNull(mdInstaller.originalFile(pack.id, "notes/missing.md"))
        assertNull(mdInstaller.preparePreview(pack.id, "../escape.md"))
    }
}
