package ir.mounes.quran

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface

 
object FontProvider {

    private val cache = HashMap<String, Typeface>()

    private fun assetPath(key: String): String = when (key) {
        AppSettings.FONT_KFGQPC -> "fonts/KFGQPC.Uthmanic.otf"
        AppSettings.FONT_AMIRI -> "fonts/amiri-regular.ttf"
        AppSettings.FONT_CAIRO -> "fonts/Cairo-Regular.ttf"
        AppSettings.FONT_ESTEDAD -> "fonts/Estedad-Regular.ttf"
        AppSettings.FONT_VAZIRMATN -> "fonts/Vazirmatn-Regular.ttf"
        AppSettings.FONT_IRANIAN_SANS -> "fonts/Iranian_Sans.ttf"
        AppSettings.FONT_NOTO -> "fonts/NotoSans-VariableFont_wdth,wght.ttf"
        else -> "fonts/Estedad-Regular.ttf"
    }

    fun typeface(context: Context, key: String): Typeface =
        synchronized(cache) {
            cache.getOrPut(key) {
                try {
                    Typeface.createFromAsset(context.assets, assetPath(key))
                } catch (e: Exception) {
                    Typeface.DEFAULT
                }
            }
        }

    fun fontFamily(context: Context, key: String): FontFamily =
        FontFamily(ComposeTypeface(typeface(context, key)))

    fun quranFontOptions(): List<Pair<String, String>> = listOf(
        AppSettings.FONT_KFGQPC to "عثمان طه (KFGQPC)",
        AppSettings.FONT_AMIRI to "امیری",
        AppSettings.FONT_CAIRO to "قاهره (Cairo)"
    )

    fun textFontOptions(): List<Pair<String, String>> = listOf(
        AppSettings.FONT_ESTEDAD to "استعداد",
        AppSettings.FONT_VAZIRMATN to "وزیرمتن",
        AppSettings.FONT_IRANIAN_SANS to "ایران سنس",
        AppSettings.FONT_CAIRO to "قاهره (Cairo)",
        AppSettings.FONT_NOTO to "نوتو سنس"
    )
}
