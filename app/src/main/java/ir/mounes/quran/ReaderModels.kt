package ir.mounes.quran

 
data class ReaderVerse(
    val verseId: Int,
    val surahId: Int,
    val surahName: String,
    val verseNumber: Int,
    val arabic: String,
    val translation: String?,
    val translationKey: String,
    val pageNumber: Int,
    val juzNumber: Int,
    val hizbNumber: Int,
    val badges: List<VerseBadge>
)

 
data class VerseBadge(
    val label: String,
    val explanation: String
)

 
data class CardVerse(
    val verseId: Int,
    val surahId: Int,
    val surahName: String,
    val verseNumber: Int,
    val arabic: String,
    val translation: String,
    val translationKey: String
)

 
data class SavedCard(
    val meta: SavedVerseMeta,
    val verse: CardVerse,
    val categoryName: String
)

 
sealed class TafsirLoad {
    object Loading : TafsirLoad()
    data class Loaded(val text: String) : TafsirLoad()
    object Missing : TafsirLoad()
}

 
sealed class WordsLoad {
    object Loading : WordsLoad()
    data class Loaded(val words: List<WordEntry>) : WordsLoad()
    object Missing : WordsLoad()
}

 
sealed class NavTarget {
    data class Surah(val surahId: Int, val ayah: Int? = null) : NavTarget()
    data class Juz(val number: Int) : NavTarget()
    data class Hizb(val number: Int) : NavTarget()
    data class Page(val number: Int) : NavTarget()
}

 
sealed class IndexState {
    object NotBuilt : IndexState()
    data class Building(val done: Int, val total: Int) : IndexState()
    object Ready : IndexState()
    data class Failed(val message: String) : IndexState()
}
