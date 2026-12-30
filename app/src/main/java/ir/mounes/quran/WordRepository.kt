package ir.mounes.quran

import android.content.Context






class WordRepository(private val context: Context) {

    data class WordOccurrence(
        val surahId: Int,
        val ayah: Int,
        val position: Int,
        val arabic: String,
        val fa: String?,
        val en: String?
    )

    @Volatile
    private var variantsByNorm: Map<String, List<String>>? = null

    fun getWords(surahId: Int, ayah: Int): List<WordEntry> {
        val out = mutableListOf<WordEntry>()
        DatabaseHelper.getDatabase(context, DatabaseHelper.WORDS_DB).use { db ->
            db.rawQuery(
                "SELECT position, text, fa, en, tr, ur, audio_url FROM WordResult " +
                        "WHERE surah = ? AND ayah = ? ORDER BY position",
                arrayOf(surahId.toString(), ayah.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        WordEntry(
                            position = c.getInt(0),
                            arabic = c.getString(1),
                            fa = c.getString(2)?.takeIf { it.isNotBlank() },
                            en = c.getString(3)?.takeIf { it.isNotBlank() },
                            tr = c.getString(4)?.takeIf { it.isNotBlank() },
                            ur = c.getString(5)?.takeIf { it.isNotBlank() },
                            audioUrl = c.getString(6)?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }
        return out
    }

    private fun ensureVariants(): Map<String, List<String>> {
        variantsByNorm?.let { return it }
        synchronized(this) {
            variantsByNorm?.let { return it }
            val map = HashMap<String, MutableList<String>>(24000)
            DatabaseHelper.getDatabase(context, DatabaseHelper.WORDS_DB).use { db ->
                db.rawQuery("SELECT DISTINCT text FROM WordResult", null).use { c ->
                    while (c.moveToNext()) {
                        val raw = c.getString(0) ?: continue
                        val norm = TextNormalizer.normalizeWord(raw)
                        if (norm.isNotEmpty()) map.getOrPut(norm) { mutableListOf() }.add(raw)
                    }
                }
            }
            variantsByNorm = map
            return map
        }
    }

     
    fun findOccurrences(arabicWord: String, limit: Int = 300): List<WordOccurrence> {
        val norm = TextNormalizer.normalizeWord(arabicWord)
        if (norm.isEmpty()) return emptyList()
        val variants = ensureVariants()[norm] ?: return emptyList()
        val placeholders = variants.joinToString(",") { "?" }
        val out = mutableListOf<WordOccurrence>()
        DatabaseHelper.getDatabase(context, DatabaseHelper.WORDS_DB).use { db ->
            db.rawQuery(
                "SELECT surah, ayah, position, text, fa, en FROM WordResult " +
                        "WHERE text IN ($placeholders) ORDER BY surah, ayah, position LIMIT ?",
                (variants + limit.toString()).toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        WordOccurrence(
                            surahId = c.getInt(0),
                            ayah = c.getInt(1),
                            position = c.getInt(2),
                            arabic = c.getString(3),
                            fa = c.getString(4)?.takeIf { it.isNotBlank() },
                            en = c.getString(5)?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }
        return out
    }
}
