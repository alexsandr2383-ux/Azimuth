package ru.azimut.app.core.gpx

internal enum class XmlEvent { START, END, TEXT, EOF }

internal data class XmlToken(
    val event: XmlEvent,
    val name: String = "",
    val attributes: Map<String, String> = emptyMap(),
    val text: String = "",
    val selfClosing: Boolean = false,
)

internal val String.xmlLocalName: String
    get() = substringAfterLast(':', "").ifEmpty { this }

internal class XmlPullReader(
    private val source: String,
) {
    private var pos = 0

    fun next(): XmlToken {
        while (true) {
            if (pos >= source.length) return XmlToken(XmlEvent.EOF)
            if (source[pos] != '<') {
                val start = pos
                while (pos < source.length && source[pos] != '<') pos++
                return XmlToken(XmlEvent.TEXT, text = decodeEntities(source.substring(start, pos)))
            }
            when {
                source.startsWith("<?", pos) -> pos = skipUntil("?>")
                source.startsWith("<!--", pos) -> pos = skipUntil("-->")
                source.startsWith("<![CDATA[", pos) -> {
                    val start = pos + 9
                    val end = source.indexOf("]]>", start)
                    pos = if (end < 0) source.length else end + 3
                    return XmlToken(XmlEvent.TEXT, text = source.substring(start, if (end < 0) source.length else end))
                }
                source.startsWith("<!", pos) -> pos = skipDeclaration(pos + 2)
                source.startsWith("</", pos) -> {
                    pos += 2
                    val name = readName().xmlLocalName
                    skipToTagEnd()
                    return XmlToken(XmlEvent.END, name = name)
                }
                else -> return readStartTag()
            }
        }
    }

    private fun readStartTag(): XmlToken {
        pos++
        val name = readName().xmlLocalName
        val attributes = LinkedHashMap<String, String>()
        var selfClosing = false
        while (pos < source.length) {
            skipWhitespace()
            if (pos >= source.length) break
            when (source[pos]) {
                '>' -> {
                    pos++
                    break
                }
                '/' -> {
                    selfClosing = true
                    pos++
                    skipWhitespace()
                    if (pos < source.length && source[pos] == '>') pos++
                    break
                }
                else -> {
                    val attrName = readName().xmlLocalName
                    skipWhitespace()
                    var value = ""
                    if (pos < source.length && source[pos] == '=') {
                        pos++
                        skipWhitespace()
                        if (pos < source.length && (source[pos] == '"' || source[pos] == '\'')) {
                            val quote = source[pos]
                            pos++
                            val start = pos
                            while (pos < source.length && source[pos] != quote) pos++
                            value = decodeEntities(source.substring(start, pos))
                            if (pos < source.length) pos++
                        } else {
                            val start = pos
                            while (pos < source.length && !source[pos].isWhitespace() && source[pos] != '>' && source[pos] != '/') pos++
                            value = decodeEntities(source.substring(start, pos))
                        }
                    }
                    if (attrName.isNotEmpty()) attributes[attrName] = value
                }
            }
        }
        return XmlToken(XmlEvent.START, name = name, attributes = attributes, selfClosing = selfClosing)
    }

    private fun readName(): String {
        val start = pos
        while (pos < source.length &&
            !source[pos].isWhitespace() &&
            source[pos] != '>' &&
            source[pos] != '/' &&
            source[pos] != '='
        ) {
            pos++
        }
        return source.substring(start, pos)
    }

    private fun skipWhitespace() {
        while (pos < source.length && source[pos].isWhitespace()) pos++
    }

    private fun skipToTagEnd() {
        while (pos < source.length && source[pos] != '>') pos++
        if (pos < source.length) pos++
    }

    private fun skipUntil(delimiter: String): Int {
        val index = source.indexOf(delimiter, pos)
        return if (index < 0) source.length else index + delimiter.length
    }

    private fun skipDeclaration(start: Int): Int {
        var index = start
        var depth = 0
        var quote: Char? = null
        while (index < source.length) {
            val ch = source[index]
            if (quote != null) {
                if (ch == quote) quote = null
            } else {
                when (ch) {
                    '"', '\'' -> quote = ch
                    '[' -> depth++
                    ']' -> if (depth > 0) depth--
                    '>' -> if (depth == 0) return index + 1
                }
            }
            index++
        }
        return source.length
    }

    private fun decodeEntities(raw: String): String {
        if ('&' !in raw) return raw
        return buildString {
            var index = 0
            while (index < raw.length) {
                if (raw[index] != '&') {
                    append(raw[index])
                    index++
                    continue
                }
                val end = raw.indexOf(';', index + 1)
                if (end < 0 || end - index > 12) {
                    append(raw[index])
                    index++
                    continue
                }
                val name = raw.substring(index + 1, end)
                val decoded =
                    when (name) {
                        "amp" -> "&"
                        "lt" -> "<"
                        "gt" -> ">"
                        "quot" -> "\""
                        "apos" -> "'"
                        else -> numericEntity(name)
                    }
                if (decoded == null) append(raw.substring(index, end + 1)) else append(decoded)
                index = end + 1
            }
        }
    }

    private fun numericEntity(name: String): String? =
        when {
            name.startsWith("#x", ignoreCase = true) -> codePoint(name.substring(2), 16)
            name.startsWith("#", ignoreCase = true) -> codePoint(name.substring(1), 10)
            else -> null
        }

    private fun codePoint(
        value: String,
        radix: Int,
    ): String? {
        val cp = value.toIntOrNull(radix) ?: return null
        if (cp < 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF) return null
        if (cp <= 0xFFFF) return cp.toChar().toString()
        val offset = cp - 0x10000
        return String(
            charArrayOf(
                (0xD800 + (offset shr 10)).toChar(),
                (0xDC00 + (offset and 0x3FF)).toChar(),
            ),
        )
    }
}
