package ir.mounes.quran

 
data class AppSettings(
    val arabicSp: Float = 26f,
    val faSp: Float = 16f,
    val enSp: Float = 15f,
    val tafsirSp: Float = 15f,
    val uiSp: Float = 14f,
    val quranFont: String = FONT_KFGQPC,
    val translationFont: String = FONT_ESTEDAD,
    val uiFont: String = FONT_ESTEDAD,
    val themeMode: String = THEME_SYSTEM,
    val translationKey: String = TRANS_MAKAREM,
    val defaultTafsir: String = TAFSIR_ALMIZAN,
    val recentLimit: Int = 14,
    val recentShowArabic: Boolean = true,
    val verseDisplayMode: String = DISPLAY_BOTH,
    val dailyVerseEnabled: Boolean = true,
    val notificationsEnabled: Boolean = false,
    val notificationTimes: List<String> = listOf("08:00")
) {
    companion object {
        const val FONT_KFGQPC = "kfgqpc"
        const val FONT_AMIRI = "amiri"
        const val FONT_CAIRO = "cairo"
        const val FONT_ESTEDAD = "estedad"
        const val FONT_VAZIRMATN = "vazirmatn"
        const val FONT_IRANIAN_SANS = "iranian_sans"
        const val FONT_NOTO = "noto"

        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val TRANS_MAKAREM = "makarem"
        const val TRANS_ANSARIAN = "ansarian"
        const val TRANS_QARAI_EN = "qarai_en"

        const val TAFSIR_NEMOONEH = "nemooneh"
        const val TAFSIR_MAJMA = "majma"
        const val TAFSIR_ALMIZAN = "almizan_fa"

        const val DISPLAY_AYAH = "ayah"
        const val DISPLAY_TRANSLATION = "translation"
        const val DISPLAY_BOTH = "both"
    }
}
