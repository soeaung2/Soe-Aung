package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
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

/**
 * Draws time-synced Burmese subtitles, circular user logo, watermark text,
 * and subtle frosted-glass border highlight directly onto rendered 9:16 video frames.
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
        setShadowLayer(4f, 1.5f, 1.5f, Color.argb(140, 0, 0, 0))
    }

    private val frostBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.argb(85, 255, 255, 255)
    }

    private val logoBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(210, 255, 255, 255)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val w = canvas.width.toFloat().coerceAtLeast(1f)
        val h = canvas.height.toFloat().coerceAtLeast(1f)
        val timeMs = presentationTimeUs / 1000L

        // 1. Subtle frosted border hint for blur box (actual blur is done by FrostedBlurGlEffect)
        if (blurConfig.enabled) {
            val bw = w * blurConfig.widthFraction
            val bh = h * blurConfig.heightFraction
            val cx = w * 0.5f
            val cy = (h * blurConfig.verticalPositionFraction).coerceIn(bh / 2f, h - bh / 2f)
            val rect = RectF(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)
            canvas.drawRoundRect(rect, 22f, 22f, frostBorderPaint)
        }

        // 2. Circular Logo at user-dragged position
        circularLogoBitmap?.let { bmp ->
            val targetDiameter = (w * brandingConfig.logoSizeFraction).coerceIn(48f, w * 0.4f)
            val cx = (w * brandingConfig.logoXFraction).coerceIn(targetDiameter / 2f, w - targetDiameter / 2f)
            val cy = (h * brandingConfig.logoYFraction).coerceIn(targetDiameter / 2f, h - targetDiameter / 2f)
            val destRect = RectF(
                cx - targetDiameter / 2f,
                cy - targetDiameter / 2f,
                cx + targetDiameter / 2f,
                cy + targetDiameter / 2f
            )
            canvas.drawBitmap(bmp, null, destRect, null)
            canvas.drawCircle(cx, cy, targetDiameter / 2f, logoBorderPaint)
        }

        // 3. Watermark text at user-dragged position
        val wmText = brandingConfig.watermarkText.trim()
        if (wmText.isNotEmpty()) {
            val wmPx = (brandingConfig.watermarkSizeSp * (w / 360f)).coerceIn(22f, 96f)
            watermarkPaint.textSize = wmPx
            val textWidth = watermarkPaint.measureText(wmText)
            val cx = (w * brandingConfig.watermarkXFraction).coerceIn(textWidth / 2f + 12f, w - textWidth / 2f - 12f)
            val cy = (h * brandingConfig.watermarkYFraction).coerceIn(wmPx, h - 16f)
            val x = cx - textWidth / 2f
            canvas.drawText(wmText, x, cy, watermarkPaint)
        }

        // 4. Time-synced Burmese subtitle
        val activeSegment = segments.firstOrNull { timeMs in it.startMs..it.endMs }
        val subtitleText = activeSegment?.burmeseText?.trim().orEmpty()
        if (subtitleText.isNotEmpty()) {
            val scaleFactor = w / 360f
            val pxSize = (subtitleStyle.fontSizeSp * scaleFactor).coerceIn(28f, 120f)
            val maxTextWidth = (w * 0.88f).toInt().coerceAtLeast(100)

            fillTextPaint.textSize = pxSize
            fillTextPaint.isFakeBoldText = subtitleStyle.isBold
            fillTextPaint.color = subtitleStyle.textColorArgb

            strokeTextPaint.textSize = pxSize
            strokeTextPaint.isFakeBoldText = subtitleStyle.isBold
            strokeTextPaint.color = subtitleStyle.outlineColorArgb
            strokeTextPaint.strokeWidth = (subtitleStyle.outlineWidthPx * (scaleFactor * 0.6f)).coerceAtLeast(0f)

            val strokeLayout = StaticLayout.Builder
                .obtain(subtitleText, 0, subtitleText.length, strokeTextPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.08f)
                .setIncludePad(false)
                .build()

            val fillLayout = StaticLayout.Builder
                .obtain(subtitleText, 0, subtitleText.length, fillTextPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.08f)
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

    private fun loadCircularLogoBitmap(context: Context, uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return null
                val size = minOf(raw.width, raw.height).coerceAtLeast(1)
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                val path = Path().apply {
                    addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
                }
                c.clipPath(path)
                val left = (raw.width - size) / 2
                val top = (raw.height - size) / 2
                val srcRect = android.graphics.Rect(left, top, left + size, top + size)
                val dstRect = android.graphics.Rect(0, 0, size, size)
                c.drawBitmap(raw, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG))
                if (raw !== out) raw.recycle()
                out
            }
        }.getOrNull()
    }
}
