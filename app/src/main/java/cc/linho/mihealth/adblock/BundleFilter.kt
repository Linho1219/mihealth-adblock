package cc.linho.mihealth.adblock

import android.content.SharedPreferences
import android.util.Log
import java.io.File
import java.security.MessageDigest

/** Metro renumbers factories in OTA bundles. Only change expressions unique to the loaded page bundle. */
internal class BundleFilter(private val cache: File, prefs: SharedPreferences) {
    private data class Rule(val module: String, val anchor: String, val replacement: String)
    private val enabled = sections.values.flatten().filter { prefs.getBoolean(it.key, it.initial) }.map { it.key }.toSet()
    private val rules = checkNotNull(javaClass.classLoader?.getResourceAsStream("filters.tsv")).bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t', limit = 4) }
            .filter { it[1] in enabled }.map { Rule(it[0], it[2], it[3]) }.toList().groupBy { it.module }
    }
    private val memo = mutableMapOf<Triple<String, Long, Long>, File>()

    @Synchronized fun filter(path: String): File? {
        val source = File(path)
        if (rules.isEmpty() || source.name != "index.android.bundle" || source.length() !in 1..32_000_000L) return null
        val key = Triple(path, source.length(), source.lastModified())
        memo[key]?.takeIf { it.isFile }?.let { return it }
        val original = source.readText()
        val bundle = rules.keys.firstOrNull { original.trimEnd().endsWith("__r(\"$it-0\");") } ?: return null
        val changes = rules.getValue(bundle).mapNotNull { rule ->
            val pos = original.indexOf(rule.anchor)
            if (pos >= 0 && original.indexOf(rule.anchor, pos + 1) < 0) pos to rule
            else {
                Log.w("MiHealthAdBlock", "页面规则未匹配 $bundle / ${rule.anchor.take(48)}")
                null
            }
        }
        if (changes.isEmpty()) return null
        val output = StringBuilder(original)
        for ((pos, rule) in changes.sortedByDescending { it.first }) {
            output.replace(pos, pos + rule.anchor.length, rule.replacement)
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

