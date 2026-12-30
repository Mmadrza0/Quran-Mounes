package ir.mounes.quran

 
data class Category(
    val id: Long,
    val name: String,
    val createdAt: Long
)

 
data class SavedVerseMeta(
    val verseId: Int,
    val categoryId: Long,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long
)

 
data class MigrationReport(
    val performed: Boolean,
    val savedImported: Int,
    val recentImported: Int,
    val problems: List<String>
) {
    companion object {
        val NOT_NEEDED = MigrationReport(false, 0, 0, emptyList())
    }
}

 
data class VerseRef(
    val verseId: Int,
    val surahId: Int,
    val verseNumber: Int,
    val pageNumber: Int,
    val juzNumber: Int
)

 
data class SurahInfo(
    val surahId: Int,
    val name: String,
    val verseCount: Int,
    val startPage: Int,
    val revelationType: Int = 0,
    val startJuz: Int = 0
)





data class VerseMetadata(
    val surahId: Int,
    val verseNumber: Int,
    val ayahId: Int,
    val pageNumber: Int,
    val juzNumber: Int,
    val hizbNumber: Int,
    val isStartJuz: Boolean,
    val isStartHizb: Boolean,
    val hasProstration: Boolean,
    val prostrationType: Int?,
    val prostrationLabel: String?
)

 
data class WordEntry(
    val position: Int,
    val arabic: String,
    val fa: String?,
    val en: String?,
    val tr: String?,
    val ur: String?,
    val audioUrl: String?
)

 
data class TranslationSourceInfo(
    val key: String,
    val title: String,
    val author: String?,
    val languageCode: String,
    val isRtl: Boolean,
    val available: Boolean
)

 
data class SearchResult(
    val sourceType: String,
    val verseId: Int,
    val surahId: Int,
    val verseNumber: Int,
    val surahName: String,
    val snippet: String,
    val score: Int
)

 
data class DailyVerse(
    val dateKey: String,
    val verseId: Int,
    val createdAt: Long
)

 
data class ReadingPosition(
    val surahId: Int,
    val verseNumber: Int,
    val pageNumber: Int,
    val updatedAt: Long,
    val targetKind: String = TARGET_KIND_SURAH,
    val targetNumber: Int = surahId
) {
    companion object {
        const val TARGET_KIND_SURAH = "surah"
        const val TARGET_KIND_JUZ = "juz"
        const val TARGET_KIND_HIZB = "hizb"
        const val TARGET_KIND_PAGE = "page"
    }
}

 
data class AuditReport(
    val createdAt: Long,
    val checks: List<String>,
    val problems: List<String>
)

 
data class ReadingSummary(
    val uniqueVerses: Int = 0,
    val totalVerseDays: Int = 0,
    val uniqueTafsirPassages: Int = 0,
    val activeMillis: Long = 0L
)
