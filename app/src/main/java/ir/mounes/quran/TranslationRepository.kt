package ir.mounes.quran

import android.content.Context








class TranslationRepository(
    private val context: Context,
    private val mushaf: MushafRepository
) {

    companion object {
        const val RES_ANSARIAN = 9
        const val RES_QARAI_EN = 375
    }

    fun sources(): List<TranslationSourceInfo> = listOf(
        TranslationSourceInfo(
            key = AppSettings.TRANS_MAKAREM,
            title = "مکارم شیرازی",
            author = "ناصر مکارم شیرازی (تطبیق متن؛ دیتابیس ستون مؤلف ندارد)",
            languageCode = "fa",
            isRtl = true,
            available = true
        ),
        TranslationSourceInfo(
            key = AppSettings.TRANS_ANSARIAN,
            title = "انصاریان",
            author = "حسین انصاریان",
            languageCode = "fa",
            isRtl = true,
            available = true
        ),
        TranslationSourceInfo(
            key = AppSettings.TRANS_QARAI_EN,
            title = "قرایی (انگلیسی)",
            author = "سید علی‌قلی قرايي",
            languageCode = "en",
            isRtl = false,
            available = true
        )
    )

    fun sourceInfo(key: String): TranslationSourceInfo =
        sources().firstOrNull { it.key == key } ?: sources().first()

     
    fun getTranslations(verseIds: List<Int>, key: String): Map<Int, String> {
        if (verseIds.isEmpty()) return emptyMap()
        return when (key) {
            AppSettings.TRANS_ANSARIAN -> fromAlmizan(verseIds, RES_ANSARIAN)
            AppSettings.TRANS_QARAI_EN -> fromAlmizan(verseIds, RES_QARAI_EN)
            else -> fromContent(verseIds)
        }
    }

    fun getTranslation(verseId: Int, key: String): String? =
        getTranslations(listOf(verseId), key)[verseId]

    private fun fromContent(verseIds: List<Int>): Map<Int, String> {
        val out = HashMap<Int, String>(verseIds.size)
        val ids = verseIds.distinct().joinToString(",")
        DatabaseHelper.getDatabase(context, DatabaseHelper.CONTENT_DB).use { db ->
            db.rawQuery(
                "SELECT VerseId, Text FROM VerseTranslation WHERE LanguageId = 0 AND VerseId IN ($ids)",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out[c.getInt(0)] = TextNormalizer.stripBasmalaPrefix(c.getString(1)).trim()
                }
            }
        }
        return out
    }

    private fun fromAlmizan(verseIds: List<Int>, resourceId: Int): Map<Int, String> {
        val index = mushaf.index()
        val ayahToVerse = HashMap<Int, Int>(verseIds.size)
        for (vid in verseIds.distinct()) {
            val ref = index.byId[vid] ?: continue
            val m = index.metadata(ref.surahId, ref.verseNumber) ?: continue
            ayahToVerse[m.ayahId] = vid
        }
        if (ayahToVerse.isEmpty()) return emptyMap()
        val aids = ayahToVerse.keys.joinToString(",")
        val out = HashMap<Int, String>(ayahToVerse.size)
        DatabaseHelper.getDatabase(context, DatabaseHelper.ALMIZAN_DB).use { db ->
            db.rawQuery(
                "SELECT AyahId, Text FROM Translation WHERE ResourceId = ? AND AyahId IN ($aids)",
                arrayOf(resourceId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val vid = ayahToVerse[c.getInt(0)] ?: continue
                    out[vid] = c.getString(1).trim()
                }
            }
        }
        return out
    }
}
