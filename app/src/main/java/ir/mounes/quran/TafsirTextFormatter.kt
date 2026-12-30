package ir.mounes.quran





object TafsirTextFormatter {
    private const val MIN_PARAGRAPH_CHARS = 360
    private const val MAX_PARAGRAPH_CHARS = 680

    fun paragraphs(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var paragraphStart = 0
        var lastWhitespace = -1
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (ch.isWhitespace()) lastWhitespace = i

            val currentLength = i + 1 - paragraphStart
            val lineBreak = ch == '\n' && currentLength >= 100
            val punctuationBreak = currentLength >= MIN_PARAGRAPH_CHARS && isSentenceBoundary(text, i)
            val lengthBreak = currentLength >= MAX_PARAGRAPH_CHARS && ch.isWhitespace()
            val shouldBreak = lineBreak || punctuationBreak || lengthBreak

            if (shouldBreak) {
                var end = i + 1
                if (ch == '\r' && end < text.length && text[end] == '\n') end++
                
                
                if (end > paragraphStart) result += text.substring(paragraphStart, end)
                paragraphStart = end
                lastWhitespace = -1
                i = end
                continue
            }

            
            
            if (currentLength > MAX_PARAGRAPH_CHARS && lastWhitespace >= paragraphStart) {
                val end = lastWhitespace + 1
                result += text.substring(paragraphStart, end)
                paragraphStart = end
                lastWhitespace = -1
            }
            i++
        }

        if (paragraphStart < text.length) result += text.substring(paragraphStart)
        if (result.isEmpty()) result += text
        return result
    }

    private fun isSentenceBoundary(text: String, index: Int): Boolean {
        val ch = text[index]
        if (ch !in charArrayOf('.', '؟', '?', '!', '۔')) return false
        if (ch == '.') {
            if ((index > 0 && text[index - 1] == '.') || (index + 1 < text.length && text[index + 1] == '.')) return false
        }
        var next = index + 1
        while (next < text.length && text[next].isWhitespace()) next++
        if (next == index + 1 || next >= text.length) return false
        val following = text[next]
        return following.isLetter() || following in "«\"'([﴿"
    }
}
