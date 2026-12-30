package ir.mounes.quran

import android.content.Context
import android.text.Html

 
class TafsirRepository(private val context: Context) {
    fun getTafsir(verseId: Int, sourceKey: String): String? {
        val sourceId = when (sourceKey) {
            AppSettings.TAFSIR_MAJMA -> 2
            AppSettings.TAFSIR_ALMIZAN -> 3
            else -> 1
        }
        val parts = mutableListOf<String>()
        DatabaseHelper.getDatabase(context).use { db ->
            db.rawQuery(
                "SELECT tc.SurahId, tc.StartVerseNumber, tc.EndVerseNumber, tc.Text FROM TafsirVerse tv " +
                    "JOIN TafsirContent tc ON tc.Id = tv.TafsirId " +
                    "WHERE tv.VerseId = ? AND tc.SourceId = ? AND tc.LanguageId = 0 ORDER BY tc.Id",
                arrayOf(verseId.toString(), sourceId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val surahId = c.getInt(0)
                    val firstVerse = c.getInt(1)
                    val lastVerse = c.getInt(2)
                    val connectedVerses = db.rawQuery(
                        "SELECT VerseNumber, ArabicText FROM Verse WHERE SurahId = ? AND VerseNumber BETWEEN ? AND ? ORDER BY VerseNumber",
                        arrayOf(surahId.toString(), firstVerse.toString(), lastVerse.toString())
                    ).use { verses ->
                        buildList {
                            while (verses.moveToNext()) add("${verses.getInt(0)}. ${verses.getString(1)}")
                        }
                    }
                    val range = if (firstVerse == lastVerse) "آیه $firstVerse" else "آیات $firstVerse تا $lastVerse"
                    val versesText = connectedVerses.joinToString("\n")
                    parts.add("$range\n$versesText\n\n${htmlToPlain(c.getString(3))}")
                }
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("\n\n")
    }

    fun title(sourceKey: String): String = when (sourceKey) {
        AppSettings.TAFSIR_MAJMA -> "تفسیر مجمع‌البیان"
        AppSettings.TAFSIR_ALMIZAN -> "تفسیر المیزان"
        else -> "تفسیر نمونه"
    }

    private fun htmlToPlain(html: String): String =
        Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
            .lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}
