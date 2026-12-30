package ir.mounes.quran





object TextNormalizer {

    private val HARAKAT = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val DIACRITICS_EXTRA = Regex("[\u0610-\u061A\u0653-\u0655]")
    private val PUNCT = Regex("[^\u0600-\u06FF\u0750-\u077Fa-zA-Z0-9\u00C0-\u024F ]")
    private val SPACES = Regex("\\s+")

     
    private fun unifyLetters(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                    'ى', 'ي', 'ې', 'ۑ' -> 'ی'
                    'ك', 'ڪ', 'ک' -> 'ک'
                    'ة', 'ۃ' -> 'ه'
                    'ؤ' -> 'و'
                    'ئ' -> 'ی'
                    'ء' -> ' '
                    'ٔ', 'ٕ' -> ' '
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

     
    fun stripDiacritics(s: String): String =
        s.replace(HARAKAT, "").replace(DIACRITICS_EXTRA, "")

     
    fun normalize(s: String): String {
        var t = stripDiacritics(s)
        t = t.replace('\u200c', ' ').replace('\u200d', ' ').replace('\u00a0', ' ')
        t = unifyLetters(t)
        t = t.lowercase()
        t = toLatinDigits(t)
        t = PUNCT.replace(t, " ")
        t = SPACES.replace(t, " ").trim()
        return t
    }

     
    fun normalizeWord(s: String): String {
        var t = stripDiacritics(s)
        t = unifyLetters(t)
        t = t.replace("\u200c", "").replace("\u200d", "").trim()
        return t
    }

    fun toLatinDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when (ch) {
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun toPersianDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(if (ch in '0'..'9') '۰' + (ch - '0') else ch)
        }
        return sb.toString()
    }

    enum class Script { ARABIC, LATIN, OTHER }

    fun detectScript(s: String): Script {
        var arabic = 0
        var latin = 0
        for (ch in s) {
            when {
                ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' -> arabic++
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '\u00C0'..'\u024F' -> latin++
            }
        }
        if (arabic == 0 && latin == 0) return Script.OTHER
        return if (latin > arabic) Script.LATIN else Script.ARABIC
    }

     
    fun detectLanguage(s: String): String {
        if (detectScript(s) == Script.LATIN) return "en"
        val hasPersianSpecific = s.any { it in "پچژگ" }
        val hasArabicDiacritics = s.any { it in '\u064B'..'\u0652' || it == '\u0670' || it == '\u0671' }
        val hasArabicSpecific = s.any { it in "ةؤإأٱ" }
        return when {
            hasPersianSpecific -> "fa"
            hasArabicDiacritics -> "ar"
            hasArabicSpecific && !hasPersianSpecific -> "ar"
            else -> "fa"
        }
    }

    private val BASMALA_FA = normalizeWord("بنام خداوند بخشنده مهربان")
    private val BASMALA_FA2 = normalizeWord("به نام خداوند بخشنده مهربان")

    



    fun stripBasmalaPrefix(translation: String): String {
        val t = translation.trimStart()
        if (!t.startsWith("*")) return translation
        val end = t.indexOf('*', 1)
        if (end <= 0) return translation
        val inner = normalizeWord(t.substring(1, end))
        return if (inner == BASMALA_FA || inner == BASMALA_FA2) {
            t.substring(end + 1).trimStart()
        } else {
            translation
        }
    }

    private val BASMALA_WORDS: List<Set<String>> = listOf(
        setOf("بسم"),
        setOf("الله"),
        setOf("الرحمن", "الرحمان"),
        setOf("الرحيم")
    ).map { set -> set.map { normalizeWord(it) }.toSet() }
    private val WORD_SPAN = Regex("\\S+")

    





    fun stripBasmalaFromVerse(surahId: Int, verseNumber: Int, arabic: String): String {
        val trimmed = arabic.trim()
        if (surahId == 1 || verseNumber != 1) return trimmed
        val spans = WORD_SPAN.findAll(trimmed).take(4).toList()
        if (spans.size < 4) return trimmed
        for (i in 0 until 4) {
            val w = normalizeWord(spans[i].value).replace("\u200c", "").replace("*", "")
            if (w !in BASMALA_WORDS[i]) return trimmed
        }
        var rest = trimmed.substring(spans[3].range.last + 1).trimStart()
        if (rest.startsWith("*")) rest = rest.trimStart('*', ' ', '\n', '\r', '\t')
        return rest.trim()
    }

     
    fun markdownToPlain(md: String): String {
        val lines = md.lines()
        val out = StringBuilder()
        var inFence = false
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("```")) {
                inFence = !inFence
                continue
            }
            if (line.isEmpty()) {
                if (out.isNotEmpty() && !out.endsWith("\n\n")) out.append('\n')
                continue
            }
            if (line.startsWith("<span") || line.startsWith("</span")) continue
            if (line == "****" || line == "---") continue
            var t = line
            t = t.replace(Regex("^#{1,6}\\s*"), "")
            if (t.startsWith("* ")) t = "• " + t.substring(2)
            t = t.replace("***", "◆")
            t = t.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            t = t.replace(Regex("\\*(.+?)\\*"), "$1")
            t = t.replace(Regex("<[^>]+>"), "")
            t = t.replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
            if (t.isNotBlank()) {
                out.append(t.trim()).append('\n')
                if (!inFence && (line.startsWith("#") || line.startsWith("##"))) out.append('\n')
            }
        }
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
