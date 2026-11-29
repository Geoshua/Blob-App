package com.geoshua.childsafety.core.evidence

/**
 * Deterministic JSON: keys sorted, no whitespace. The entry hash is taken over this text, so it
 * must come out the same on every device. Only what the log needs: maps, lists, strings, whole
 * numbers, booleans, null.
 */
object CanonicalJson {
    fun write(value: Any?): String = StringBuilder().also { append(it, value) }.toString()

    private fun append(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> quote(sb, v)
            is Int, is Long, is Boolean -> sb.append(v.toString())
            is Map<*, *> -> {
                sb.append('{')
                v.keys.map { it as String }.sorted().forEachIndexed { i, k ->
                    if (i > 0) sb.append(',')
                    quote(sb, k); sb.append(':'); append(sb, v[k])
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                v.forEachIndexed { i, e -> if (i > 0) sb.append(','); append(sb, e) }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("unsupported type ${v::class}")
        }
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c < ' ' -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }
}
