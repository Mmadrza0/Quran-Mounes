package ir.mounes.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextDirectionHeuristics
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object VerseImageRenderer {
    const val ARABIC_ONLY = "arabic"
    const val ARABIC_AND_TRANSLATION = "both"
    const val TRANSLATION_ONLY = "translation"
    const val MAX_VERSES = 20
    private const val WIDTH = 1080
    private const val MAX_TEXT_CHARS = 24_000

     
    fun render(context: Context, verses: List<CardVerse>, mode: String): File {
        require(verses.isNotEmpty() && verses.size <= MAX_VERSES) { "برای ساخت تصویر، بین ۱ تا $MAX_VERSES آیه انتخاب کنید." }
        require(mode in listOf(ARABIC_ONLY, ARABIC_AND_TRANSLATION, TRANSLATION_ONLY))
        val includeArabic = mode != TRANSLATION_ONLY
        val includeTranslation = mode != ARABIC_ONLY
        val totalChars = verses.sumOf { it.arabic.length + if (includeTranslation) it.translation.length else 0 }
        require(totalChars <= MAX_TEXT_CHARS) { "متن انتخاب‌شده برای یک تصویر بیش از حد طولانی است؛ تعداد آیه‌ها را کمتر کنید." }

        val margin = 76f
        val textWidth = WIDTH - (margin * 2).toInt()
        val titlePaint = textPaint(36f, 0xFFE5C77A.toInt(), Typeface.create("serif", Typeface.BOLD)).apply { textAlign = Paint.Align.LEFT }
        val metaPaint = textPaint(27f, 0xFFC7D8D0.toInt(), Typeface.create("sans-serif", Typeface.NORMAL))
        val arabicPaint = textPaint(if (verses.size > 8) 42f else 50f, 0xFFFFF7E7.toInt(), Typeface.create("serif", Typeface.NORMAL))
        val transPaint = textPaint(31f, 0xFFE2EAE5.toInt(), Typeface.create("sans-serif", Typeface.NORMAL))
        val layouts = mutableListOf<Pair<StaticLayout, Int>>()
        var contentHeight = 0
        verses.forEachIndexed { index, verse ->
            if (verses.size > 1) {
                val meta = StaticLayout.Builder.obtain("${verse.surahName}  •  آیه ${verse.verseNumber}", 0,
                    "${verse.surahName}  •  آیه ${verse.verseNumber}".length, metaPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setTextDirection(TextDirectionHeuristics.RTL).build()
                layouts += meta to 23
                contentHeight += meta.height + 23
            }
            if (includeArabic) {
                val text = verse.arabic.trim() + "  ﴿${verse.verseNumber}﴾"
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, arabicPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setTextDirection(TextDirectionHeuristics.RTL)
                    .setLineSpacing(8f, 1.18f).build()
                layouts += layout to 22
                contentHeight += layout.height + 22
            }
            if (includeTranslation && verse.translation.isNotBlank()) {
                val layout = StaticLayout.Builder.obtain(verse.translation, 0, verse.translation.length, transPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setTextDirection(TextDirectionHeuristics.RTL)
                    .setLineSpacing(7f, 1.15f).build()
                layouts += layout to 30
                contentHeight += layout.height + 30
            }
            if (index != verses.lastIndex) contentHeight += 28
        }
        val header = 194
        val footer = 124
        val requestedHeight = header + contentHeight + footer + margin.toInt() * 2
        require(requestedHeight <= 8192) { "متن برای جاگرفتن در یک تصویر خیلی بلند است؛ آیه‌های کمتری انتخاب کنید." }
        val height = max(900, requestedHeight)
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, WIDTH.toFloat(), height.toFloat(),
                    intArrayOf(0xFF133C32.toInt(), 0xFF0C2828.toInt(), 0xFF152C3C.toInt()), null, Shader.TileMode.CLAMP)
            })
            drawOrnament(canvas, height)
            canvas.drawText("آیاتی برای تأمل", margin, 116f, titlePaint)
            canvas.drawText("قرآن کریم  •  ${verses.size} آیه", WIDTH - margin, 164f, metaPaint.apply { textAlign = Paint.Align.RIGHT })
            var y = header + margin
            layouts.forEachIndexed { i, (layout, spacing) ->
                y += spacing
                canvas.save()
                canvas.translate(margin, y.toFloat())
                layout.draw(canvas)
                canvas.restore()
                y += layout.height
                if (i < layouts.lastIndex && spacing == 30) {
                    val dividerY = y + 12f
                    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55D6B56D; strokeWidth = 2f }
                    canvas.drawLine(margin, dividerY, WIDTH - margin, dividerY, line)
                }
            }
            val footerPaint = textPaint(24f, 0xFFB7C9C0.toInt(), Typeface.create("sans-serif", Typeface.NORMAL)).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText("مونس  •  سوره ${verses.first().surahName}  •  ${verses.first().verseNumber}${if (verses.size > 1) " تا ${verses.last().verseNumber}" else ""}", WIDTH / 2f, height - 70f, footerPaint)
            val directory = File(context.cacheDir, "verse_shares").apply { mkdirs() }
            val output = File(directory, "ayah_${System.currentTimeMillis()}.png")
            FileOutputStream(output).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return output
        } finally {
            bitmap.recycle()
        }
    }

    private fun textPaint(size: Float, color: Int, typeface: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        this.typeface = typeface
        textAlign = Paint.Align.RIGHT
    }

    private fun drawOrnament(canvas: Canvas, height: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55E6C77D
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val left = 34f; val top = 34f; val right = WIDTH - 34f; val bottom = height - 34f
        canvas.drawRoundRect(left, top, right, bottom, 40f, 40f, paint)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1E9DCEB0
            style = Paint.Style.FILL
        }
        val arch = Path().apply {
            moveTo(0f, 0f); cubicTo(WIDTH * .23f, 170f, WIDTH * .72f, 170f, WIDTH.toFloat(), 0f)
            lineTo(WIDTH.toFloat(), 320f); cubicTo(WIDTH * .7f, 210f, WIDTH * .3f, 210f, 0f, 320f); close()
        }
        canvas.drawPath(arch, glow)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99E6C77DL.toInt() }
        for (x in listOf(78f, WIDTH - 78f)) for (y in listOf(78f, height - 78f)) canvas.drawCircle(x, y, 5f, dot)
    }
}
