package ir.mounes.quran





object FuzzySearch {

     
    fun deletes(word: String): Set<String> {
        if (word.length <= 1) return emptySet()
        val out = HashSet<String>(word.length)
        for (i in word.indices) {
            out.add(word.removeRange(i, i + 1))
        }
        return out
    }

     
    fun editDistance(a: String, b: String, max: Int): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > max) return max + 1
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }

    




    fun pickVerseId(
        recent: Set<Int>,
        draw: () -> Int?,
        fallbackExcluding: (Set<Int>) -> Int?
    ): Int? {
        repeat(4) {
            val id = draw() ?: return null
            if (id !in recent) return id
        }
        return fallbackExcluding(recent)
    }
}
