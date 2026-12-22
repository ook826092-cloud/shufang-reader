@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions",
    "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.pdfconversion

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.util.Locale

/** One embedded illustration placement, already converted to display coordinates (top-left origin). */
internal data class PdfRawImagePlacement(
    val image: PDImage,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Collects placed images from a PDF page content stream (XObjects and inline images) and encodes
 * them as size-bounded JPEG/PNG assets for the reflowed EPUB.
 */
internal object PdfImageExtractor {
    private const val TAG = "PdfImageExtractor"
    private const val MAX_IMAGE_SIDE = 1440
    private const val JPEG_QUALITY = 84
    private const val MIN_IMAGE_POINTS = 18f
    private const val PAGE_COVER_AREA_RATIO = 0.88f
    private const val MAX_SOURCE_PIXELS = 100_000_000L
    private const val MAX_TOTAL_BYTES = 64L * 1024L * 1024L
    private const val MAX_IMAGES = 1200

    class ImageBudget {
        private var totalBytes = 0L
        private var count = 0

        fun canAccept(): Boolean = count < MAX_IMAGES && totalBytes < MAX_TOTAL_BYTES

        internal fun record(size: Int) {
            totalBytes += size
            count++
        }
    }

    fun collectPlacements(page: PDPage): List<PdfRawImagePlacement> {
        val crop = page.cropBox
        val engine = ImagePlacementEngine(
            page = page,
            cropLeft = crop.lowerLeftX,
            cropBottom = crop.lowerLeftY,
            cropWidth = crop.width,
            cropHeight = crop.height,
            rotation = page.rotation
        )
        return try {
            engine.processPage(page)
            engine.placements.toList()
        } catch (error: Exception) {
            Log.w(TAG, "PDF illustration scan failed; text reflow continues", error)
            engine.placements.toList()
        }
    }

    fun extractPageImages(
        pageWidth: Float,
        pageHeight: Float,
        placements: List<PdfRawImagePlacement>,
        pageHasText: Boolean,
        assets: MutableList<PdfEpubImage>,
        budget: ImageBudget
    ): List<PdfImageBox> {
        if (placements.isEmpty()) return emptyList()
        val pageArea = maxOf(1f, pageWidth * pageHeight)
        val accepted = ArrayList<PdfRawImagePlacement>()
        val result = ArrayList<PdfImageBox>()
        for (placement in placements) {
            if (!budget.canAccept()) break
            val width = placement.right - placement.left
            val height = placement.bottom - placement.top
            if (width < MIN_IMAGE_POINTS || height < MIN_IMAGE_POINTS) continue
            if (pageHasText && width * height >= pageArea * PAGE_COVER_AREA_RATIO) continue
            if (accepted.any { overlaps(it, placement) }) continue
            val asset = decodeImage(placement.image, assets.size + 1) ?: continue
            budget.record(asset.bytes.size)
            assets.add(asset)
            accepted.add(placement)
            result.add(PdfImageBox(placement.left, placement.top, placement.right, placement.bottom, asset.fileName))
        }
        return result
    }

    private fun overlaps(first: PdfRawImagePlacement, second: PdfRawImagePlacement): Boolean {
        val overlapLeft = maxOf(first.left, second.left)
        val overlapTop = maxOf(first.top, second.top)
        val overlapRight = minOf(first.right, second.right)
        val overlapBottom = minOf(first.bottom, second.bottom)
        if (overlapRight <= overlapLeft || overlapBottom <= overlapTop) return false
        val overlapArea = (overlapRight - overlapLeft) * (overlapBottom - overlapTop)
        val firstArea = (first.right - first.left) * (first.bottom - first.top)
        val secondArea = (second.right - second.left) * (second.bottom - second.top)
        val smaller = minOf(firstArea, secondArea)
        return smaller > 0f && overlapArea >= smaller * 0.9f
    }

    private fun decodeImage(image: PDImage, index: Int): PdfEpubImage? {
        val width = runCatching { image.width }.getOrDefault(0)
        val height = runCatching { image.height }.getOrDefault(0)
        if (width <= 0 || height <= 0) return null
        if (width.toLong() * height > MAX_SOURCE_PIXELS) return null
        val stencil = runCatching { image.isStencil }.getOrDefault(false)
        val needsAlpha = stencil || hasMask(image)
        val subsampling = maxOf(1, maxOf(width, height) / MAX_IMAGE_SIDE)
        val bitmap: Bitmap = try {
            if (stencil) {
                image.getStencilImage(Paint().apply { color = Color.BLACK })
            } else {
                image.getImage(Rect(0, 0, width, height), subsampling)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Skip PDF illustration #$index (${width}x$height)", error)
            return null
        }
        return try {
            val format = if (needsAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (needsAlpha) 100 else JPEG_QUALITY
            val stream = ByteArrayOutputStream()
            if (!bitmap.compress(format, quality, stream)) return null
            val bytes = stream.toByteArray()
            if (bytes.isEmpty()) return null
            val extension = if (needsAlpha) "png" else "jpg"
            val mediaType = if (needsAlpha) "image/png" else "image/jpeg"
            PdfEpubImage(String.format(Locale.US, "img_%04d.%s", index, extension), mediaType, bytes)
        } catch (error: Exception) {
            Log.w(TAG, "Skip PDF illustration #$index encode", error)
            null
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private fun hasMask(image: PDImage): Boolean {
        val xobject = image as? PDImageXObject ?: return false
        return runCatching { xobject.softMask != null || xobject.mask != null }.getOrDefault(false)
    }
}

private class ImagePlacementEngine(
    page: PDPage,
    private val cropLeft: Float,
    private val cropBottom: Float,
    private val cropWidth: Float,
    private val cropHeight: Float,
    private val rotation: Int
) : PDFGraphicsStreamEngine(page) {
    val placements = ArrayList<PdfRawImagePlacement>()

    override fun drawImage(pdImage: PDImage?) {
        val image = pdImage ?: return
        val ctm = graphicsState.currentTransformationMatrix
        val a = ctm.scaleX
        val b = ctm.shearY
        val c = ctm.shearX
        val d = ctm.scaleY
        val e = ctm.translateX
        val f = ctm.translateY
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (corner in 0 until 4) {
            val unitX = (corner and 1).toFloat()
            val unitY = (corner shr 1).toFloat()
            val userX = unitX * a + unitY * c + e - cropLeft
            val userY = unitX * b + unitY * d + f - cropBottom
            val displayX: Float
            val displayY: Float
            when (rotation) {
                90 -> {
                    displayX = userY
                    displayY = userX
                }
                180 -> {
                    displayX = cropWidth - userX
                    displayY = userY
                }
                270 -> {
                    displayX = cropHeight - userY
                    displayY = cropWidth - userX
                }
                else -> {
                    displayX = userX
                    displayY = cropHeight - userY
                }
            }
            if (displayX < minX) minX = displayX
            if (displayX > maxX) maxX = displayX
            if (displayY < minY) minY = displayY
            if (displayY > maxY) maxY = displayY
        }
        if (maxX > minX && maxY > minY) {
            placements.add(PdfRawImagePlacement(image, minX, minY, maxX, maxY))
        }
    }

    // Only drawImage is collected; path / clipping hooks are intentionally inert.
    override fun appendRectangle(p0: PointF?, p1: PointF?, p2: PointF?, p3: PointF?) = Unit

    override fun clip(windingRule: Path.FillType?) = Unit

    override fun moveTo(x: Float, y: Float) = Unit

    override fun lineTo(x: Float, y: Float) = Unit

    override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = Unit

    override fun getCurrentPoint(): PointF? = null

    override fun closePath() = Unit

    override fun endPath() = Unit

    override fun strokePath() = Unit

    override fun fillPath(windingRule: Path.FillType?) = Unit

    override fun fillAndStrokePath(windingRule: Path.FillType?) = Unit

    override fun shadingFill(shadingName: COSName?) = Unit
}
