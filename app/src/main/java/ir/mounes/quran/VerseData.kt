package ir.mounes.quran

import org.json.JSONObject

data class VerseData(
    val verseId: Int,
    val surahId: Int,
    val surahName: String,
    val verseNumber: Int,
    val arabicText: String,
    val translation: String,
    val tafsir: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("verseId", verseId)
        put("surahId", surahId)
        put("surahName", surahName)
        put("verseNumber", verseNumber)
        put("arabicText", arabicText)
        put("translation", translation)
        put("tafsir", tafsir)
    }

    companion object {
        fun fromJson(obj: JSONObject): VerseData = VerseData(
            verseId = obj.optInt("verseId"),
            surahId = obj.optInt("surahId"),
            surahName = obj.optString("surahName"),
            verseNumber = obj.optInt("verseNumber"),
            arabicText = obj.optString("arabicText"),
            translation = obj.optString("translation"),
            tafsir = obj.optString("tafsir")
        )
    }
}