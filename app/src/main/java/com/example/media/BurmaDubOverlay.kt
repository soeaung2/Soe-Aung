package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import com.example.R
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.SubtitleStyleConfig
import com.example.data.TimedSegment
import java.io.File

/**
 * Draws time-synced compact Burmese subtitles, circular user logo, watermark text,
 * and subtle dark-frost border highlight directly onto rendered 9:16 video frames.
 */
@UnstableApi
class BurmaDubOverlay(
    private val context: Context,
    private val segments: List<TimedSegment>,
    private val subtitleStyle: SubtitleStyleConfig,
    private val blurConfig: BlurMaskConfig,
    private val brandingConfig: BrandingConfig
) : CanvasOverlay(/* useInputTextureSize = */ true) {

    private val myanmarTypeface: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_myanmar) }.getOrNull()
            ?: Typeface.DEFAULT

    private val circularLogoBitmap: Bitmap? = loadCircularLogoBitmap(context, brandingConfig.logoUriString)

    private val fillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = myanmarTypeface
        isFakeBoldText = subtitleStyle.isBold
        color = subtitleStyle.textColorArgb
    }

    private val strokeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = myanmarTypeface
        isFakeBoldText = subtitleStyle.isBold
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = subtitleStyle.outlineColorArgb
    }

    private val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(myanmarTypeface, Typeface.BOLD)
        color = brandingConfig.watermarkColorArgb
        alpha = (brandingConfig.watermarkAlpha * 255f).toInt().coerceIn(20, 255)
        setShadowLayer(3.5f, 1.2f, 1.2f, Color.argb(145, 0, 0, 0))
    }

    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val logoRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.argb(180, 255, 255, 255)
    }

    private val darkFrostBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(65, 255, 255, 255)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val w = canvas.width.toFloat().coerceAtLeast(1f)
        val h = canvas.height.toFloat().coerceAtLeast(1f)
        val timeMs = presentationTimeUs / 1000L

        circularLogoBitmap?.let { logo ->
            val diameter = (w * brandingConfig.logoSizeFraction).coerceIn(48f, w * 0.35f)
            val radius = diameter / 2f
            val cx = (w * brandingConfig.logoXFraction).coerceIn(radius + 10f, w - radius - 10f)
            val cy = (h * brandingConfig.logoYFraction).coerceIn(radius + 10f, h - radius - 10f)
            val dst = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawBitmap(logo, null, dst, logoPaint)
            canvas.drawCircle(cx, cy, radius, logoRingPaint)
        }

        val wmText = brandingConfig.watermarkText.trim()
        if (wmText.isNotEmpty()) {
            val wmPx = (brandingConfig.watermarkSizeSp * (w / 360f)).coerceIn(18f, 72f)
            watermarkPaint.textSize = wmPx
            val textWidth = watermarkPaint.measureText(wmText)
            val cx = (w * brandingConfig.watermarkXFraction).coerceIn(textWidth / 2f + 12f, w - textWidth / 2f - 12f)
            val cy = (h * brandingConfig.watermarkYFraction).coerceIn(wmPx, h - 16f)
            val x = cx - textWidth / 2f
            canvas.drawText(wmText, x, cy, watermarkPaint)
        }

        val activeSegment = segments.firstOrNull { timeMs in it.startMs..it.endMs }
        val rawSubtitleText = activeSegment?.burmeseText?.trim().orEmpty()
        if (rawSubtitleText.isNotEmpty()) {
            val scaleFactor = w / 360f
            val pxSize = (subtitleStyle.fontSizeSp * scaleFactor).coerceIn(20f, 84f)
            val maxTextWidth = (w * 0.90f).toInt().coerceAtLeast(100)

            fillTextPaint.textSize = pxSize
            fillTextPaint.isFakeBoldText = subtitleStyle.isBold
            fillTextPaint.color = subtitleStyle.textColorArgb

            strokeTextPaint.textSize = pxSize
            strokeTextPaint.isFakeBoldText = subtitleStyle.isBold
            strokeTextPaint.color = subtitleStyle.outlineColorArgb
            strokeTextPaint.strokeWidth = (subtitleStyle.outlineWidthPx * (scaleFactor * 0.55f)).coerceAtLeast(0f)

            val subtitleText = balanceMyanmarSubtitleLines(rawSubtitleText, fillTextPaint, maxTextWidth.toFloat())

            val strokeLayout = StaticLayout.Builder
                .obtain(subtitleText, 0, subtitleText.length, strokeTextPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setLineSpacing(3f, 1.06f)
                .setIncludePad(false)
                .build()

            val fillLayout = StaticLayout.Builder
                .obtain(subtitleText, 0, subtitleText.length, fillTextPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setLineSpacing(3f, 1.06f)
                .setIncludePad(false)
                .build()

            val blockHeight = fillLayout.height.toFloat()
            val centerY = (h * subtitleStyle.verticalPositionFraction).coerceIn(blockHeight / 2f + 16f, h - blockHeight / 2f - 16f)
            val startX = (w - maxTextWidth) / 2f
            val startY = centerY - blockHeight / 2f

            canvas.save()
            canvas.translate(startX, startY)
            if (Color.alpha(subtitleStyle.outlineColorArgb) > 0 && strokeTextPaint.strokeWidth > 0.5f) {
                strokeLayout.draw(canvas)
            }
            fillLayout.draw(canvas)
            canvas.restore()
        }
    }

    internal fun balanceMyanmarSubtitleLines(text: String, paint: TextPaint, maxWidthPx: Float): String {
        val clean = text.trim()
        if (clean.isEmpty() || clean.contains('\n')) return clean
        if (paint.measureText(clean) <= maxWidthPx) return clean

        val probeLayout = StaticLayout.Builder
            .obtain(clean, 0, clean.length, paint, maxWidthPx.toInt().coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
            .setIncludePad(false)
            .build()
        if (probeLayout.lineCount < 2) return clean

        // If the last line is a short orphan fragment (e.g. a lone particle like "တယ်" or "မောင်။"),
        // insert an explicit balanced newline at the nearest space/comma to the midpoint.
        val lastLineIdx = probeLayout.lineCount - 1
        val lastLineWidth = probeLayout.getLineWidth(lastLineIdx)
        val prevLineWidth = probeLayout.getLineWidth(lastLineIdx - 1)
        val lastLineText = clean.substring(probeLayout.getLineStart(lastLineIdx), probeLayout.getLineEnd(lastLineIdx)).trim()
        val isOrphanTail = lastLineWidth < prevLineWidth * 0.34f || lastLineText.length <= 6

        if (isOrphanTail && probeLayout.lineCount == 2) {
            val mid = clean.length / 2
            var bestBreak = -1
            var bestScore = Int.MAX_VALUE
            for (i in 2 until clean.length - 2) {
                val ch = clean[i]
                if (ch == ' ' || ch == '၊') {
                    val splitPos = if (ch == '၊') i + 1 else i
                    val left = clean.substring(0, splitPos).trim()
                    val right = clean.substring(splitPos).trim()
                    if (left.isNotEmpty() && right.isNotEmpty() &&
                        paint.measureText(left) <= maxWidthPx &&
                        paint.measureText(right) <= maxWidthPx
                    ) {
                        val dist = kotlin.math.abs(splitPos - mid)
                        if (dist < bestScore) {
                            bestScore = dist
                            bestBreak = splitPos
                        }
                    }
                }
            }
            if (bestBreak > 0) {
                val left = clean.substring(0, bestBreak).trim()
                val right = clean.substring(bestBreak).trim()
                if (left.isNotEmpty() && right.isNotEmpty()) {
                    return "$left\n$right"
                }
            }
        }
        return clean
    }

    private fun loadCircularLogoBitmap(context: Context, uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriStr)
            val raw: Bitmap? = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                BitmapFactory.decodeFile(File(uri.path!!).absolutePath)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
            if (raw == null) return null
            val size = minOf(raw.width, raw.height).coerceAtLeast(1)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val path = Path().apply {
                addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
            }
            c.clipPath(path)
            val left = (raw.width - size) / 2
            val top = (raw.height - size) / 2
            val srcRect = Rect(left, top, left + size, top + size)
            val dstRect = Rect(0, 0, size, size)
            c.drawBitmap(raw, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG))
            if (raw !== out) raw.recycle()
            out
        }.getOrNull()
    }
}
