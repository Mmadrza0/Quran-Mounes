package ir.mounes.quran

import android.content.Context







class MushafRepository(private val context: Context) {

    data class NavStart(val number: Int, val surahId: Int, val ayahNumber: Int, val index: Int)

    class MushafIndex(
        val ordered: List<VerseRef>,
        val byId: Map<Int, VerseRef>,
        val positions: Map<Int, Int>,
        val metaByKey: Map<Int, VerseMetadata>,
        val pageStarts: List<NavStart>,
        val juzStarts: List<NavStart>,
        val hizbStarts: List<NavStart>
    ) {
        fun rangeForPage(page: Int): List<VerseRef> = range(pageStarts, page)
        fun rangeForJuz(juz: Int): List<VerseRef> = range(juzStarts, juz)
        fun rangeForHizb(hizb: Int): List<VerseRef> = range(hizbStarts, hizb)

        private fun range(starts: List<NavStart>, number: Int): List<VerseRef> {
            val i = starts.indexOfFirst { it.number == number }
            if (i < 0) return emptyList()
            val from = starts[i].index
            val to = if (i + 1 < starts.size) starts[i + 1].index else ordered.size
            return ordered.subList(from, to)
        }

        fun metadata(surahId: Int, ayahNumber: Int): VerseMetadata? =
            metaByKey[surahId * 1000 + ayahNumber]
    }

    @Volatile
    private var cached: MushafIndex? = null

     
    fun index(): MushafIndex {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val built = build()
            cached = built
            return built
        }
    }

    private fun build(): MushafIndex {
        val meta = HashMap<Int, VerseMetadata>(7000)
        DatabaseHelper.getDatabase(context, DatabaseHelper.QURAN20_DB).use { db ->
            db.rawQuery(
                "SELECT SurahId, AyahNumber, AyahId, JuzNumber, HizbNumber, PageNumber, " +
                        "IsStartJuz, IsStartHizb, HasProstration, ProstrationType " +
                        "FROM Mushaf_Ayah WHERE AyahNumber >= 1",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val s = c.getInt(0); val n = c.getInt(1)
                    val pType = if (c.isNull(9)) null else c.getInt(9)
                    val hasSajda = c.getInt(8) == 1
                    meta[s * 1000 + n] = VerseMetadata(
                        surahId = s,
                        verseNumber = n,
                        ayahId = c.getInt(2),
                        pageNumber = c.getInt(5),
                        juzNumber = c.getInt(3),
                        hizbNumber = c.getInt(4),
                        isStartJuz = c.getInt(6) == 1,
                        isStartHizb = c.getInt(7) == 1,
                        hasProstration = hasSajda,
                        prostrationType = pType,
                        prostrationLabel = when {
                            !hasSajda -> null
                            pType == 1 -> "سجده واجب"
                            pType == 2 -> "سجده مستحب"
                            else -> "سجده"
                        }
                    )
                }
            }
        }

        val ordered = ArrayList<VerseRef>(6236)
        val positionOf = HashMap<Int, Int>(7000)
        val positionById = HashMap<Int, Int>(7000)
        DatabaseHelper.getDatabase(context, DatabaseHelper.CONTENT_DB).use { db ->
            db.rawQuery(
                "SELECT Id, SurahId, VerseNumber FROM Verse ORDER BY SurahId, VerseNumber",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getInt(0); val s = c.getInt(1); val n = c.getInt(2)
                    val m = meta[s * 1000 + n]
                    positionOf[s * 1000 + n] = ordered.size
                    positionById[id] = ordered.size
                    ordered.add(
                        VerseRef(
                            verseId = id,
                            surahId = s,
                            verseNumber = n,
                            pageNumber = m?.pageNumber ?: 0,
                            juzNumber = m?.juzNumber ?: 0
                        )
                    )
                }
            }
        }

        fun startIndexOf(surahId: Int, ayah: Int): Int {
            val n = if (ayah <= 0) 1 else ayah
            return positionOf[surahId * 1000 + n] ?: 0
        }

        val pages = ArrayList<NavStart>(604)
        val juzs = ArrayList<NavStart>(30)
        val hizbs = ArrayList<NavStart>(120)
        DatabaseHelper.getDatabase(context, DatabaseHelper.QURAN20_DB).use { db ->
            db.rawQuery("SELECT Id, StartSurahId, StartAyahNumber FROM Mushaf_Page ORDER BY Id", null).use { c ->
                while (c.moveToNext()) {
                    val p = c.getInt(0); val s = c.getInt(1); val a = c.getInt(2)
                    pages.add(NavStart(p, s, if (a <= 0) 1 else a, startIndexOf(s, a)))
                }
            }
            db.rawQuery("SELECT Id, StartSurahId, StartAyahNumber FROM Mushaf_Juz ORDER BY Id", null).use { c ->
                while (c.moveToNext()) {
                    val j = c.getInt(0); val s = c.getInt(1); val a = c.getInt(2)
                    juzs.add(NavStart(j, s, if (a <= 0) 1 else a, startIndexOf(s, a)))
                }
            }
            db.rawQuery(
                "SELECT HezbNumber, SurahId, Number FROM Mushaf_Hizb ORDER BY HezbNumber", null
            ).use { c ->
                while (c.moveToNext()) {
                    val h = c.getInt(0); val s = c.getInt(1); val a = c.getInt(2)
                    hizbs.add(NavStart(h, s, if (a <= 0) 1 else a, startIndexOf(s, a)))
                }
            }
        }

        return MushafIndex(
            ordered = ordered,
            byId = ordered.associateBy { it.verseId },
            positions = positionById,
            metaByKey = meta,
            pageStarts = pages,
            juzStarts = juzs,
            hizbStarts = hizbs
        )
    }

    




    fun badgeDetails(m: VerseMetadata): List<VerseBadge> = buildList {
        if (m.hasProstration) {
            add(
                VerseBadge(
                    label = m.prostrationLabel ?: "نشانه سجده",
                    explanation = when (m.prostrationType) {
                        1 -> "این آیه سجده واجب دارد. در فقه شیعه چهار سجده واجب وجود دارد: سوره سجده آیه ۱۵، فصلت آیه ۳۷، نجم آیه ۶۲ و علق آیه ۱۹."
                        2 -> "این آیه نشانه سجده مستحب دارد؛ هنگام تلاوت یا شنیدن آن، سجده کردن مستحب است."
                        else -> "این آیه در داده‌ها نشانه سجده دارد، اما نوع سجده (واجب یا مستحب) برای این ردیف مشخص نشده است."
                    }
                )
            )
        }
        if (m.isStartJuz) {
            add(VerseBadge("شروع جزء ${m.juzNumber}", "این آیه آغاز جزء ${m.juzNumber} قرآن است."))
        }
        if (m.isStartHizb) {
            add(VerseBadge("شروع حزب ${m.hizbNumber}", "این آیه آغاز حزب ${m.hizbNumber} قرآن است."))
        }
    }
}
