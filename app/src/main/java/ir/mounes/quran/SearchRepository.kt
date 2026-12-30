package ir.mounes.quran

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import android.text.Html







class SearchRepository(
    private val context: Context,
    private val mushaf: MushafRepository,
    private val quranRepository: QuranRepository
) {

    companion object {
        const val INDEX_VERSION = 5
        const val MAX_QUERY_CHARS = 256
        const val DB_NAME = "mounes_search.db"
        const val KIND_VERSE = "verse"
        const val KIND_TRANSLATION = "translation"
        const val KIND_TAFSIR = "tafsir"
        const val KIND_ALL = "all"
        const val SRC_ARABIC = "arabic"
        const val SRC_NEMOONEH = "nemooneh"
        const val SRC_MAJMA = "majma"
        const val SRC_ALMIZAN = "almizan"
        private const val PAGE_SIZE = 20
    }

    data class SearchOutcome(
        val results: List<SearchResult>,
        val total: Int,
        val suggestions: List<String>,
        val correctedQuery: String?
    )

    private class SearchDbHelper(context: Context) :
        SQLiteOpenHelper(context.applicationContext, DB_NAME, null, INDEX_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE VIRTUAL TABLE docs USING fts4(" +
                        "kind, source_key, verse_id, surah_id, ayah, norm, orig, " +
                        "notindexed=kind, notindexed=source_key, notindexed=verse_id, " +
                        "notindexed=surah_id, notindexed=ayah, notindexed=orig, tokenize=simple)"
            )
            db.execSQL("CREATE TABLE vocab(word TEXT PRIMARY KEY, freq INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE deletes(del TEXT NOT NULL, word TEXT NOT NULL)")
            db.execSQL("CREATE INDEX idx_deletes ON deletes(del)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS docs")
            db.execSQL("DROP TABLE IF EXISTS vocab")
            db.execSQL("DROP TABLE IF EXISTS deletes")
            onCreate(db)
        }
    }

    private val dbHelper = SearchDbHelper(context)

    fun isIndexReady(): Boolean =
        try {
            dbHelper.readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM docs", null
            ).use { it.moveToFirst() && it.getInt(0) > 0 }
        } catch (e: Exception) {
            false
        }

    



    fun buildIndex(progress: (Int, Int) -> Unit) {
        val index = mushaf.index()
        val ayahToVerse = HashMap<Int, VerseRef>(6400)
        val verseByLocation = HashMap<Pair<Int, Int>, Int>(6400)
        for (ref in index.ordered) {
            val m = index.metadata(ref.surahId, ref.verseNumber) ?: continue
            ayahToVerse[m.ayahId] = ref
            verseByLocation[ref.surahId to ref.verseNumber] = ref.verseId
        }

        val total = countIndexableDocs(ayahToVerse)
        val db = dbHelper.writableDatabase
        val writer = IndexWriter(db, total, progress)
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM docs")
            db.execSQL("DELETE FROM vocab")
            db.execSQL("DELETE FROM deletes")

            DatabaseHelper.getDatabase(context, DatabaseHelper.CONTENT_DB).use { content ->
                content.rawQuery("SELECT Id, SurahId, VerseNumber, ArabicText FROM Verse", null).use { c ->
                    while (c.moveToNext()) {
                        val s = c.getInt(1); val n = c.getInt(2)
                        writer.add(
                            KIND_VERSE, SRC_ARABIC, c.getInt(0), s, n,
                            TextNormalizer.stripBasmalaFromVerse(s, n, c.getString(3))
                        )
                    }
                }
                content.rawQuery(
                    "SELECT vt.VerseId, v.SurahId, v.VerseNumber, vt.Text FROM VerseTranslation vt " +
                            "JOIN Verse v ON v.Id = vt.VerseId WHERE vt.LanguageId = 0", null
                ).use { c ->
                    while (c.moveToNext()) {
                        val text = TextNormalizer.stripBasmalaPrefix(c.getString(3)).trim()
                        writer.add(KIND_TRANSLATION, AppSettings.TRANS_MAKAREM, c.getInt(0), c.getInt(1), c.getInt(2), text)
                    }
                }
                content.rawQuery(
                    "SELECT tc.SurahId, tc.StartVerseNumber, tc.Text, tc.SourceId FROM TafsirContent tc " +
                            "WHERE tc.SourceId IN (1,2,3) AND tc.LanguageId = 0", null
                ).use { c ->
                    while (c.moveToNext()) {
                        val surahId = c.getInt(0)
                        val startVerse = c.getInt(1)
                        val verseId = verseByLocation[surahId to startVerse] ?: continue
                        val source = when (c.getInt(3)) { 2 -> SRC_MAJMA; 3 -> SRC_ALMIZAN; else -> SRC_NEMOONEH }
                        writer.add(KIND_TAFSIR, source, verseId, surahId, startVerse, htmlToPlain(c.getString(2)))
                    }
                }
            }

            DatabaseHelper.getDatabase(context, DatabaseHelper.ALMIZAN_DB).use { almizan ->
                almizan.rawQuery(
                    "SELECT AyahId, ResourceId, Text FROM Translation WHERE ResourceId IN (9, 375)", null
                ).use { c ->
                    while (c.moveToNext()) {
                        val ref = ayahToVerse[c.getInt(0)] ?: continue
                        val key = if (c.getInt(1) == 9) AppSettings.TRANS_ANSARIAN else AppSettings.TRANS_QARAI_EN
                        writer.add(KIND_TRANSLATION, key, ref.verseId, ref.surahId, ref.verseNumber, c.getString(2).trim())
                    }
                }
            }

            writer.finish()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            writer.close()
        }
    }

     
    private fun countIndexableDocs(ayahToVerse: Map<Int, VerseRef>): Int {
        var total = 0
        DatabaseHelper.getDatabase(context, DatabaseHelper.CONTENT_DB).use { db ->
            fun scalar(sql: String): Int = db.rawQuery(sql, null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            total += scalar("SELECT COUNT(*) FROM Verse")
            total += scalar(
                "SELECT COUNT(*) FROM VerseTranslation vt JOIN Verse v ON v.Id = vt.VerseId WHERE vt.LanguageId = 0"
            )
            total += scalar(
                "SELECT COUNT(*) FROM TafsirContent WHERE SourceId IN (1,2,3) AND LanguageId = 0"
            )
        }
        DatabaseHelper.getDatabase(context, DatabaseHelper.ALMIZAN_DB).use { db ->
            db.rawQuery("SELECT AyahId FROM Translation WHERE ResourceId IN (9, 375)", null).use { c ->
                var mapped = 0
                while (c.moveToNext()) if (ayahToVerse.containsKey(c.getInt(0))) mapped++
                total += mapped
            }
        }
        return total
    }

     
    private class IndexWriter(
        db: SQLiteDatabase,
        private val total: Int,
        private val progress: (Int, Int) -> Unit
    ) {
        private val docStmt: SQLiteStatement = db.compileStatement(
            "INSERT INTO docs(kind, source_key, verse_id, surah_id, ayah, norm, orig) VALUES (?,?,?,?,?,?,?)"
        )
        private val vocabStmt: SQLiteStatement = db.compileStatement(
            "INSERT OR REPLACE INTO vocab(word, freq) VALUES (?,?)"
        )
        private val deleteStmt: SQLiteStatement = db.compileStatement(
            "INSERT INTO deletes(del, word) VALUES (?,?)"
        )
        private val vocab = HashMap<String, Int>(65536)
        private var processed = 0

        fun add(kind: String, sourceKey: String, verseId: Int, surahId: Int, ayah: Int, orig: String) {
            val norm = TextNormalizer.normalize(orig)
            docStmt.clearBindings()
            docStmt.bindString(1, kind)
            docStmt.bindString(2, sourceKey)
            docStmt.bindLong(3, verseId.toLong())
            docStmt.bindLong(4, surahId.toLong())
            docStmt.bindLong(5, ayah.toLong())
            docStmt.bindString(6, norm)
            docStmt.bindString(7, orig)
            docStmt.executeInsert()
            for (tok in norm.split(' ')) {
                if (tok.length >= 2) vocab[tok] = (vocab[tok] ?: 0) + 1
            }
            processed++
            if (processed % 2000 == 0) progress(processed, total)
        }

        fun finish() {
            vocab.forEach { (word, freq) ->
                vocabStmt.clearBindings()
                vocabStmt.bindString(1, word)
                vocabStmt.bindLong(2, freq.toLong())
                vocabStmt.executeInsert()
                if (word.length in 3..24) {
                    for (del in FuzzySearch.deletes(word)) {
                        deleteStmt.clearBindings()
                        deleteStmt.bindString(1, del)
                        deleteStmt.bindString(2, word)
                        deleteStmt.executeInsert()
                    }
                }
            }
            progress(processed, total)
        }

        fun close() {
            docStmt.close()
            vocabStmt.close()
            deleteStmt.close()
        }
    }

    



    fun search(rawQuery: String, kind: String, sourceKey: String?, page: Int): SearchOutcome {
        val query = TextNormalizer.normalize(rawQuery.take(MAX_QUERY_CHARS))
        if (query.isEmpty()) return SearchOutcome(emptyList(), 0, emptyList(), null)
        val tokens = query.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return SearchOutcome(emptyList(), 0, emptyList(), null)

        var matchPage = runMatch(tokens, kind, sourceKey, "AND", page)
        if (matchPage.total == 0 && tokens.size > 1) matchPage = runMatch(tokens, kind, sourceKey, "OR", page)
        var corrected: String? = null
        var suggestions = emptyList<String>()
        if (matchPage.total == 0) {
            val correction = correctTokens(tokens)
            suggestions = correction.suggestions
            if (correction.corrected != null && correction.corrected != tokens) {
                var retry = runMatch(correction.corrected, kind, sourceKey, "AND", page)
                if (retry.total == 0 && correction.corrected.size > 1) {
                    retry = runMatch(correction.corrected, kind, sourceKey, "OR", page)
                }
                if (retry.total > 0) {
                    matchPage = retry
                    corrected = correction.corrected.joinToString(" ")
                }
            }
        }

        val results = matchPage.docs.map { m ->
            SearchResult(
                sourceType = docSourceLabel(m.kind, m.sourceKey),
                verseId = m.verseId,
                surahId = m.surahId,
                verseNumber = m.ayah,
                surahName = surahName(m.surahId),
                snippet = makeSnippet(m.orig, tokens),
                score = m.score
            )
        }
        return SearchOutcome(results, matchPage.total, suggestions, corrected)
    }

    private fun runMatch(tokens: List<String>, kind: String, sourceKey: String?, operator: String, page: Int): SearchPage {
        val matchExpr = tokens.joinToString(" $operator ") { "\"${it.replace("\"", "")}\"*" }
        val scoreExpr = tokens.joinToString(" + ") {
            "(CASE WHEN instr(' ' || norm || ' ', ' ' || ? || ' ') > 0 THEN 12 WHEN instr(norm, ?) > 0 THEN 5 ELSE 0 END)"
        } + " + CASE WHEN instr(norm, ?) > 0 THEN 30 ELSE 0 END"
        val where = StringBuilder("docs MATCH ?")
        val whereArgs = mutableListOf(matchExpr)
        if (kind != KIND_ALL) { where.append(" AND kind = ?"); whereArgs.add(kind) }
        if (sourceKey != null) {
            where.append(" AND source_key = ?")
            whereArgs.add(sourceKey)
        }
        val db = dbHelper.readableDatabase
        val total = db.rawQuery("SELECT COUNT(*) FROM docs WHERE $where", whereArgs.toTypedArray()).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        if (total == 0) return SearchPage(emptyList(), 0)

        val sql = "SELECT $scoreExpr AS score, kind, source_key, verse_id, surah_id, ayah, norm, orig " +
                "FROM docs WHERE $where ORDER BY score DESC, surah_id ASC, ayah ASC, source_key ASC, verse_id ASC LIMIT ? OFFSET ?"
        val args = mutableListOf<String>()
        tokens.forEach { args.add(it); args.add(it) }
        args.add(tokens.joinToString(" "))
        args.addAll(whereArgs)
        args.add(PAGE_SIZE.toString())
        args.add((page.coerceAtLeast(0).toLong() * PAGE_SIZE).toString())
        val out = mutableListOf<Doc>()
        db.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(Doc(c.getString(1), c.getString(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getString(6), c.getString(7), c.getInt(0)))
            }
        }
        return SearchPage(out, total)
    }

    private data class Correction(val corrected: List<String>?, val suggestions: List<String>)

    private fun correctTokens(tokens: List<String>): Correction {
        val suggestions = mutableListOf<Pair<String, Int>>()
        val corrected = tokens.toMutableList()
        var changed = false
        val db = dbHelper.readableDatabase
        for ((i, tok) in tokens.withIndex()) {
            if (tok.length < 3) continue
            val exact = db.rawQuery("SELECT freq FROM vocab WHERE word = ?", arrayOf(tok)).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
            if (exact > 0) continue
            val dels = FuzzySearch.deletes(tok)
            if (dels.isEmpty()) continue
            val placeholders = dels.joinToString(",") { "?" }
            val candidates = HashSet<String>()
            db.rawQuery(
                "SELECT DISTINCT word FROM deletes WHERE del IN ($placeholders)",
                dels.toTypedArray()
            ).use { c -> while (c.moveToNext()) candidates.add(c.getString(0)) }
            val maxDist = if (tok.length <= 4) 1 else 2
            val best = candidates.mapNotNull { word ->
                val dist = FuzzySearch.editDistance(tok, word, maxDist)
                if (dist > maxDist) return@mapNotNull null
                val freq = db.rawQuery("SELECT freq FROM vocab WHERE word = ?", arrayOf(word)).use {
                    if (it.moveToFirst()) it.getInt(0) else 0
                }
                if (freq < 2) null else Triple(word, dist, freq)
            }.sortedWith(compareBy<Triple<String, Int, Int>> { it.second }
                .thenByDescending { it.third }.thenByDescending { it.first.length }).take(6)
            best.forEach { (word, dist, freq) -> suggestions.add(word to (freq / (dist + 1))) }
            best.firstOrNull { it.third >= 3 }?.let { top ->
                corrected[i] = top.first
                changed = true
            }
        }
        return Correction(
            corrected = if (changed) corrected else null,
            suggestions = suggestions.sortedByDescending { it.second }.map { it.first }.distinct().take(4)
        )
    }

    private fun makeSnippet(orig: String, tokens: List<String>): String {
        val words = orig.split(Regex("\\s+"))
        var charPos = 0
        var hit = -1
        for (w in words) {
            val nw = TextNormalizer.normalize(w)
            if (nw.isNotEmpty() && tokens.any { nw.contains(it) || it.contains(nw) }) {
                hit = charPos
                break
            }
            charPos += w.length + 1
        }
        if (hit < 0) hit = 0
        val start = maxOf(0, hit - 60)
        val end = minOf(orig.length, hit + 160)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < orig.length) "…" else ""
        return prefix + orig.substring(start, end).trim() + suffix
    }

    private fun docSourceLabel(kind: String, sourceKey: String): String = when {
        kind == KIND_VERSE -> "متن قرآن"
        kind == KIND_TRANSLATION && sourceKey == AppSettings.TRANS_MAKAREM -> "ترجمه مکارم شیرازی"
        kind == KIND_TRANSLATION && sourceKey == AppSettings.TRANS_ANSARIAN -> "ترجمه انصاریان"
        kind == KIND_TRANSLATION -> "ترجمه قرایی (انگلیسی)"
        kind == KIND_TAFSIR && sourceKey == SRC_NEMOONEH -> "تفسیر نمونه"
        kind == KIND_TAFSIR && sourceKey == SRC_MAJMA -> "تفسیر مجمع‌البیان"
        kind == KIND_TAFSIR && sourceKey == SRC_ALMIZAN -> "تفسیر المیزان"
        else -> "تفسیر نمونه"
    }

    private fun surahName(surahId: Int): String =
        surahNamesCache?.get(surahId) ?: quranRepository.getSurahInfos()
            .also { list -> surahNamesCache = list.associate { it.surahId to it.name } }
            .firstOrNull { it.surahId == surahId }?.name ?: ""

    @Volatile
    private var surahNamesCache: Map<Int, String>? = null

    private fun htmlToPlain(html: String): String {
        val plain = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
        return plain.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    private data class Doc(
        val kind: String,
        val sourceKey: String,
        val verseId: Int,
        val surahId: Int,
        val ayah: Int,
        val norm: String,
        val orig: String,
        val score: Int
    )

    private data class SearchPage(val docs: List<Doc>, val total: Int)
}
