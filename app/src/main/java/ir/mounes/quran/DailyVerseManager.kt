package ir.mounes.quran

import android.content.Context
import java.util.Calendar






class DailyVerseManager(
    private val context: Context,
    private val storage: StorageManager,
    private val quranRepository: QuranRepository
) {

    fun todayKey(): String = dateKey(Calendar.getInstance())

     
    fun getOrCreateTodayVerse(): Int? {
        val key = todayKey()
        storage.getDailyVerse(key)?.let { return it.verseId }
        val recent = storage.getRecentVerseIds()
        val id = quranRepository.drawRandomVerseId(recent) ?: return null
        storage.saveDailyVerse(key, id)
        return storage.getDailyVerse(key)?.verseId ?: id
    }

    companion object {
        fun dateKey(cal: Calendar): String =
            "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }
}
