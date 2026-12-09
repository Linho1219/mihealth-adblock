package cc.linho.mihealth.adblock

import android.content.SharedPreferences
import android.util.Log
import java.io.File
import java.security.MessageDigest

/** Metro renumbers factories in OTA bundles. Only change expressions unique to the loaded page bundle. */
internal class BundleFilter(private val cache: File, prefs: SharedPreferences) {
    private val enabled = sections.values.flatten().filter { prefs.getBoolean(it.key, it.initial) }.map { it.key }.toSet()
    private val rules = listOf("filters.tsv", "component-rules.tsv").flatMap { name ->
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
                .filter { it[1] in enabled }.map { fields ->
                    fields[0] to PageRule(fields[1], fields[2], fields.getOrNull(4)?.let { fields[3] }, fields.last())
                }.toList()
        }
    }.groupBy({ it.first }, { it.second })
    private val memo = mutableMapOf<Triple<String, Long, Long>, File>()

    @Synchronized fun filter(path: String): File? {
        val source = File(path)
        if (rules.isEmpty() || source.name != "index.android.bundle" || source.length() !in 1..32_000_000L) return null
        val key = Triple(path, source.length(), source.lastModified())
        memo[key]?.takeIf { it.isFile }?.let { return it }
        val original = source.readText()
        val bundle = rules.keys.firstOrNull { original.trimEnd().endsWith("__r(\"$it-0\");") } ?: return null
        val changes = rules.getValue(bundle).flatMap { rule ->
            rule.edits(original).also {
                if (it.isEmpty()) Log.w("MiHealthAdBlock", "页面规则未匹配 $bundle / ${rule.key}")
            }
        }
        if (changes.isEmpty()) return null
        val output = StringBuilder(original)
        for (edit in changes.sortedByDescending { it.start }) {
            output.replace(edit.start, edit.end, edit.text)
        }
        cache.mkdirs()
        val bytes = output.toString().toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val file = File(cache, "$hash.bundle")
        if (!file.exists()) {
            val temp = File.createTempFile("build-", ".tmp", cache)
            try {
                temp.writeBytes(bytes)
                if (!temp.renameTo(file) && !file.exists()) return null
            } finally { temp.delete() }
        }
        memo[key] = file
        return file
    }
}

