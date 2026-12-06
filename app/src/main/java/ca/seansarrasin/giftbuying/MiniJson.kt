package ca.seansarrasin.giftbuying

/**
 * Minimal JSON parser/writer (no Android APIs; JVM-unit-tested).
 *
 * The app reads gift-data.json (published on the repo's `data` branch) and
 * persists its local action overlay as JSON. Rather than depend on the
 * Android-bundled org.json (stubbed in JVM tests), this small strict parser
 * covers exactly the JSON the export script produces: objects, arrays,
 * strings with escapes, numbers, booleans and null. Parsed numbers come
 * back as Long when integral, Double otherwise.
 */
object MiniJson {

    class JsonException(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val value = p.parseValue()
        p.skipWs()
        if (!p.atEnd()) throw JsonException("trailing characters at ${p.pos}")
        return value
    }

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        writeValue(sb, value)
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is String -> writeString(sb, value)
            is Boolean -> sb.append(if (value) "true" else "false")
            is Long -> sb.append(value.toString())
            is Int -> sb.append(value.toString())
            is Double -> {
                if (value.isNaN() || value.isInfinite()) throw JsonException("non-finite number")
                sb.append(value.toString())
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k.toString())
                    sb.append(':')
                    writeValue(sb, v)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                var first = true
                for (v in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeValue(sb, v)
                }
                sb.append(']')
            }
            else -> throw JsonException("cannot stringify ${value.javaClass}")
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '' -> sb.append("\\f")
                else -> {
                    if (c < ' ') sb.append("\\u%04x".format(c.code))
                    else sb.append(c)
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val text: String) {
        var pos = 0

        fun atEnd(): Boolean = pos >= text.length

        fun skipWs() {
            while (pos < text.length && text[pos] in " \t\n\r") pos++
        }

        fun parseValue(): Any? {
            if (pos >= text.length) throw JsonException("unexpected end of input")
            return when (text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> parseNumber()
            }
        }

        private fun expect(lit: String) {
            if (!text.startsWith(lit, pos)) throw JsonException("expected '$lit' at $pos")
            pos += lit.length
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // {
            val out = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < text.length && text[pos] == '}') { pos++; return out }
            while (true) {
                skipWs()
                if (pos >= text.length || text[pos] != '"') throw JsonException("expected key at $pos")
                val key = parseString()
                skipWs()
                if (pos >= text.length || text[pos] != ':') throw JsonException("expected ':' at $pos")
                pos++
                skipWs()
                out[key] = parseValue()
                skipWs()
                if (pos >= text.length) throw JsonException("unterminated object")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return out }
                    else -> throw JsonException("expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // [
            val out = ArrayList<Any?>()
            skipWs()
            if (pos < text.length && text[pos] == ']') { pos++; return out }
            while (true) {
                skipWs()
                out.add(parseValue())
                skipWs()
                if (pos >= text.length) throw JsonException("unterminated array")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return out }
                    else -> throw JsonException("expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (pos >= text.length) throw JsonException("unterminated string")
                val c = text[pos]
                when (c) {
                    '"' -> { pos++; return sb.toString() }
                    '\\' -> {
                        pos++
                        if (pos >= text.length) throw JsonException("unterminated escape")
                        when (text[pos]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('')
                            'u' -> {
                                if (pos + 4 >= text.length) throw JsonException("bad \\u escape")
                                val hex = text.substring(pos + 1, pos + 5)
                                val code = hex.toIntOrNull(16)
                                    ?: throw JsonException("bad \\u escape: $hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw JsonException("bad escape at $pos")
                        }
                        pos++
                    }
                    else -> { sb.append(c); pos++ }
                }
            }
        }

        private fun parseNumber(): Any {
            val start = pos
            if (pos < text.length && text[pos] == '-') pos++
            while (pos < text.length && text[pos].isDigit()) pos++
            var floating = false
            if (pos < text.length && text[pos] == '.') {
                floating = true
                pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                floating = true
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            if (raw.isEmpty() || raw == "-") throw JsonException("bad number at $start")
            return try {
                if (floating) raw.toDouble() else raw.toLong()
            } catch (e: NumberFormatException) {
                throw JsonException("bad number '$raw'")
            }
        }
    }
}
