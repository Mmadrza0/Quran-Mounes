package ir.mounes.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.text.Html
import java.util.SplittableRandom





class QuranRepository(private val context: Context) {

    private val rng = SplittableRandom()

    fun drawRandomVerse(): VerseData? {
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            val totalVerses: Int = database.rawQuery(
                "SELECT COUNT(*) FROM Verse", null
            ).use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }

            if (totalVerses == 0) return null

            val randomIndex: Int = rng.nextInt(0, totalVerses)

            var verseId = -1
            var surahId = -1
            var verseNumber = -1
            var arabicText = ""

            database.rawQuery(
                "SELECT Id, SurahId, VerseNumber, ArabicText " +
                        "FROM Verse ORDER BY Id LIMIT 1 OFFSET ?",
                arrayOf(randomIndex.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    verseId = cursor.getInt(0)
                    surahId = cursor.getInt(1)
                    verseNumber = cursor.getInt(2)
                    arabicText = cursor.getString(3)
                }
            }

            if (verseId == -1) return null

            return buildVerseData(database, verseId, surahId, verseNumber, arabicText)
        }
    }

    fun getAllSurahs(): List<Pair<Int, String>> {
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            val list = mutableListOf<Pair<Int, String>>()
            database.rawQuery("SELECT Id, Name FROM Surah ORDER BY Id", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    val name = cursor.getString(1)
                    list.add(id to cleanSurahName(name))
                }
            }
            return list
        }
    }

    fun getVerseNumbersForSurah(surahId: Int): List<Int> {
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            val list = mutableListOf<Int>()
            database.rawQuery(
                "SELECT VerseNumber FROM Verse WHERE SurahId = ? ORDER BY VerseNumber",
                arrayOf(surahId.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(cursor.getInt(0))
                }
            }
            return list
        }
    }

    fun getVerseBySurahIdAndNumber(surahId: Int, verseNumber: Int): VerseData? {
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            var verseId = -1
            var vNumber = -1
            var arabic = ""

            database.rawQuery(
                "SELECT Id, VerseNumber, ArabicText FROM Verse " +
                        "WHERE SurahId = ? AND VerseNumber = ? LIMIT 1",
                arrayOf(surahId.toString(), verseNumber.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    verseId = cursor.getInt(0)
                    vNumber = cursor.getInt(1)
                    arabic = cursor.getString(2)
                }
            }

            if (verseId == -1) return null
            return buildVerseData(database, verseId, surahId, vNumber, arabic)
        }
    }

     
    fun verseExists(verseId: Int): Boolean {
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            database.rawQuery(
                "SELECT 1 FROM Verse WHERE Id = ? LIMIT 1",
                arrayOf(verseId.toString())
            ).use { cursor ->
                return cursor.moveToFirst()
            }
        }
    }

     
    fun findVerseIdBySurahNameAndNumber(surahName: String, verseNumber: Int): Int? {
        val target = cleanSurahName(surahName).trim()
        if (target.isEmpty() || verseNumber <= 0) return null
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            var surahId = -1
            database.rawQuery("SELECT Id, Name FROM Surah ORDER BY Id", null).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cleanSurahName(cursor.getString(1)).trim() == target) {
                        surahId = cursor.getInt(0)
                        break
                    }
                }
            }
            if (surahId == -1) return null
            database.rawQuery(
                "SELECT Id FROM Verse WHERE SurahId = ? AND VerseNumber = ? LIMIT 1",
                arrayOf(surahId.toString(), verseNumber.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) return cursor.getInt(0)
            }
            return null
        }
    }

     
    fun findVerseIdBySurahAndNumber(surahId: Int, verseNumber: Int): Int? {
        if (surahId !in 1..114 || verseNumber <= 0) return null
        DatabaseHelper.getDatabase(context).use { database ->
            database.rawQuery(
                "SELECT Id FROM Verse WHERE SurahId = ? AND VerseNumber = ? LIMIT 1",
                arrayOf(surahId.toString(), verseNumber.toString())
            ).use { cursor -> return if (cursor.moveToFirst()) cursor.getInt(0) else null }
        }
    }

     
    fun getVersesByIds(verseIds: List<Int>): Map<Int, VerseData> {
        if (verseIds.isEmpty()) return emptyMap()
        val idList = verseIds.distinct().joinToString(",")
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            val rows = mutableListOf<VerseRow>()
            database.rawQuery(
                "SELECT Id, SurahId, VerseNumber, ArabicText FROM Verse WHERE Id IN ($idList)",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    rows.add(VerseRow(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getString(3)))
                }
            }
            return assembleVerses(database, rows).associateBy { it.verseId }
        }
    }

    

     
    fun getSurahInfos(): List<SurahInfo> {
        val out = mutableListOf<SurahInfo>()
        DatabaseHelper.getDatabase(context).use { db ->
            db.rawQuery(
                "SELECT Id, Name, VerseCount, StartPage, RevelationType, StartJuz FROM Surah ORDER BY Id",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        SurahInfo(
                            surahId = c.getInt(0),
                            name = cleanSurahName(c.getString(1)),
                            verseCount = c.getInt(2),
                            startPage = c.getInt(3),
                            revelationType = c.getInt(4),
                            startJuz = c.getInt(5)
                        )
                    )
                }
            }
        }
        return out
    }

     
    fun getArabicTexts(verseIds: List<Int>): Map<Int, String> {
        if (verseIds.isEmpty()) return emptyMap()
        val ids = verseIds.distinct().joinToString(",")
        val out = HashMap<Int, String>(verseIds.size)
        DatabaseHelper.getDatabase(context).use { db ->
            db.rawQuery("SELECT Id, SurahId, VerseNumber, ArabicText FROM Verse WHERE Id IN ($ids)", null).use { c ->
                while (c.moveToNext()) {
                    out[c.getInt(0)] = TextNormalizer.stripBasmalaFromVerse(
                        c.getInt(1), c.getInt(2), c.getString(3)
                    )
                }
            }
        }
        return out
    }

    fun getArabicText(verseId: Int): String? = getArabicTexts(listOf(verseId))[verseId]

    



    fun drawRandomVerseId(recentIds: Collection<Int>): Int? {
        val recent = recentIds.toHashSet()
        val db = DatabaseHelper.getDatabase(context)
        db.use { database ->
            val total = database.rawQuery("SELECT COUNT(*) FROM Verse", null).use { c ->
                c.moveToFirst(); c.getInt(0)
            }
            if (total == 0) return null
            return FuzzySearch.pickVerseId(
                recent = recent,
                draw = {
                    database.rawQuery(
                        "SELECT Id FROM Verse ORDER BY Id LIMIT 1 OFFSET ?",
                        arrayOf(rng.nextInt(0, total).toString())
                    ).use { c -> if (c.moveToFirst()) c.getInt(0) else null }
                },
                fallbackExcluding = { excl ->
                    if (excl.isEmpty()) {
                        database.rawQuery("SELECT Id FROM Verse ORDER BY RANDOM() LIMIT 1", null)
                            .use { c -> if (c.moveToFirst()) c.getInt(0) else null }
                    } else {
                        val list = excl.joinToString(",")
                        database.rawQuery(
                            "SELECT Id FROM Verse WHERE Id NOT IN ($list) ORDER BY RANDOM() LIMIT 1",
                            null
                        ).use { c -> if (c.moveToFirst()) c.getInt(0) else null }
                    }
                }
            )
        }
    }

    private data class VerseRow(
        val verseId: Int,
        val surahId: Int,
        val verseNumber: Int,
        val arabicText: String
    )

     
    private fun assembleVerses(database: SQLiteDatabase, rows: List<VerseRow>): List<VerseData> {
        if (rows.isEmpty()) return emptyList()
        val idList = rows.joinToString(",") { it.verseId.toString() }

        val surahNames = HashMap<Int, String>()
        database.rawQuery("SELECT Id, Name FROM Surah", null).use { cursor ->
            while (cursor.moveToNext()) {
                surahNames[cursor.getInt(0)] = formatSurahName(cursor.getString(1))
            }
        }

        val translations = HashMap<Int, String>()
        database.rawQuery(
            "SELECT VerseId, Text FROM VerseTranslation " +
                    "WHERE LanguageId = 0 AND VerseId IN ($idList)",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val verseId = cursor.getInt(0)
                if (!translations.containsKey(verseId)) {
                    translations[verseId] = TextNormalizer.stripBasmalaPrefix(cursor.getString(1))
                }
            }
        }

        val tafsirs = HashMap<Int, LinkedHashSet<String>>()
        database.rawQuery(
            "SELECT tv.VerseId, tc.Text " +
                    "FROM TafsirVerse tv " +
                    "JOIN TafsirContent tc ON tc.Id = tv.TafsirId " +
                    "WHERE tv.VerseId IN ($idList) AND tc.SourceId = 1 AND tc.LanguageId = 0 " +
                    "ORDER BY tv.VerseId, tc.Id",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val verseId = cursor.getInt(0)
                tafsirs.getOrPut(verseId) { LinkedHashSet() }.add(cursor.getString(1))
            }
        }

        return rows.map { row ->
            val tafsirSet = tafsirs[row.verseId]
            VerseData(
                verseId = row.verseId,
                surahId = row.surahId,
                surahName = surahNames[row.surahId] ?: "",
                verseNumber = row.verseNumber,
                arabicText = TextNormalizer.stripBasmalaFromVerse(row.surahId, row.verseNumber, row.arabicText),
                translation = translations[row.verseId] ?: "ترجمه‌ای یافت نشد.",
                tafsir = if (tafsirSet.isNullOrEmpty()) {
                    "تفسیری برای این آیه یافت نشد."
                } else {
                    tafsirSet.joinToString("\n\n") { htmlToPlainText(it) }
                }
            )
        }
    }

    private fun buildVerseData(
        database: SQLiteDatabase,
        verseId: Int,
        surahId: Int,
        verseNumber: Int,
        arabicText: String
    ): VerseData {
        var rawSurahName = ""
        database.rawQuery(
            "SELECT Name FROM Surah WHERE Id = ?",
            arrayOf(surahId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                rawSurahName = cursor.getString(0)
            }
        }
        val surahName = formatSurahName(rawSurahName)

        var translation = "ترجمه‌ای یافت نشد."
        database.rawQuery(
            "SELECT Text FROM VerseTranslation WHERE VerseId = ? AND LanguageId = 0",
            arrayOf(verseId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                translation = TextNormalizer.stripBasmalaPrefix(cursor.getString(0))
            }
        }

        val tafsirList = mutableListOf<String>()
        database.rawQuery(
            "SELECT DISTINCT tc.Text " +
                    "FROM TafsirVerse tv " +
                    "JOIN TafsirContent tc ON tc.Id = tv.TafsirId " +
                    "WHERE tv.VerseId = ? AND tc.SourceId = 1 AND tc.LanguageId = 0 " +
                    "ORDER BY tc.Id",
            arrayOf(verseId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tafsirList.add(cursor.getString(0))
            }
        }

        val tafsirText = if (tafsirList.isEmpty()) {
            "تفسیری برای این آیه یافت نشد."
        } else {
            tafsirList.joinToString("\n\n") { htmlToPlainText(it) }
        }

        return VerseData(
            verseId = verseId,
            surahId = surahId,
            surahName = surahName,
            verseNumber = verseNumber,
            arabicText = TextNormalizer.stripBasmalaFromVerse(surahId, verseNumber, arabicText),
            translation = translation,
            tafsir = tafsirText
        )
    }

    private fun formatSurahName(raw: String): String {
        return raw.replace("سورة ", "")
            .replace("سورة", "")
            .trim()
            .ifEmpty { raw }
    }

    private fun cleanSurahName(raw: String): String {
        return raw.replace("سورة ", "").replace("سورة", "").trim()
    }

    private fun htmlToPlainText(html: String): String {
        val plain = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
        return plain.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
