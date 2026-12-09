package cc.linho.mihealth.adblock

/** Searches only Metro factories containing a stable component name or property. */
internal class PageRule(
    val key: String,
    private val marker: String,
    pattern: String?,
    private val replacement: String
) {
    // @ matches one minified JavaScript identifier, including names such as $e.
    private val regex = pattern?.replace("@", "[A-Za-z_$][A-Za-z0-9_$]*")?.toRegex()

    data class Edit(val start: Int, val end: Int, val text: String)

    fun edits(source: String): List<Edit> {
        val first = source.indexOf(marker)
        if (first < 0) return emptyList()
        if (regex == null) {
            return if (source.indexOf(marker, first + 1) < 0)
                listOf(Edit(first, first + marker.length, replacement)) else emptyList()
        }
        val edits = mutableListOf<Edit>()
        var hit = first
        while (hit >= 0) {
            val start = source.lastIndexOf("\n__d(", hit).let { if (it < 0) 0 else it + 1 }
            val end = source.indexOf("\n__d(", hit + marker.length).let { if (it < 0) source.length else it }
            val factory = source.substring(start, end)
            for (match in regex.findAll(factory)) {
                val text = groupRef.replace(replacement) { ref -> match.groupValues[ref.groupValues[1].toInt()] }
                edits.add(Edit(start + match.range.first, start + match.range.last + 1, text))
            }
            hit = source.indexOf(marker, end)
        }
        return edits
    }

    companion object {
        private val groupRef = Regex("""\$(\d+)""")
    }
}
