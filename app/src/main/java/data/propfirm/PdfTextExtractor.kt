package com.gebetabirr.ethiopia.data.propfirm

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/**
 * Pulls the visible text out of a PDF receipt that arrived as an email attachment.
 *
 * The app has no PDF library and does not want one: a receipt is a few kilobytes of straight
 * text, and every prop firm ships it from the same handful of template generators (Stripe,
 * Confirmo, Paymaxis, WeasyPrint). This reader therefore handles the content streams those tools
 * emit and nothing more:
 *
 * - `FlateDecode` and uncompressed streams, including zlib streams with a wrong length header;
 * - `Tj`, `TJ`, `'` and `"` operators, with `Td`/`TD`/`T*`/`ET` treated as line breaks so a
 *   description does not fuse with the amount on the next line;
 * - `\(`, `\)`, `\\` escapes and the `\ddd` octal escapes;
 * - hex strings, plus the WinAnsi code points real receipts use.
 *
 * [looksReadable] then rejects the result unless it is mostly printable text, which is what keeps
 * a scanned-image receipt (no text layer at all) from being "read" as garbage. Garbage never
 * reaches the classifier: a receipt that cannot be read leaves the amount null exactly as today.
 */
object PdfTextExtractor {

    /**
     * Text of every page, in order, or null when the file has no usable text layer.
     *
     * @param pdf the raw attachment bytes.
     */
    fun extractText(pdf: ByteArray): String? {
        val raw = runCatching { decodeAllText(pdf) }.getOrNull() ?: return null
        return raw.takeIf { looksReadable(it) }
    }

    /** True when a decoded stream is textual enough to be worth parsing. */
    fun looksReadable(text: String): Boolean {
        val visible = text.count { it.isLetterOrDigit() || it == ' ' || it == '.' || it == '$' }
        if (visible < MIN_VISIBLE_CHARS) return false
        val meaningful = visible.toDouble() / text.length.coerceAtLeast(1)
        return meaningful >= MIN_MEANINGFUL_RATIO
    }

    private fun decodeAllText(pdf: ByteArray): String {
        val out = StringBuilder()
        var cursor = 0

        while (cursor < pdf.size) {
            val streamStart = indexOf(pdf, STREAM, cursor)
            if (streamStart < 0) break
            val dataStart = skipEol(pdf, streamStart + STREAM.size)
            val streamEnd = indexOf(pdf, ENDSTREAM, dataStart)
            if (streamEnd < 0) break

            val body = pdf.copyOfRange(dataStart, streamEnd)
            // The dictionary just before the stream says how its bytes are compressed. Taking
            // everything back to the enclosing "<<" keeps nested dicts (/DecodeParms) readable.
            val dictionaryOpen = lastIndexOf(pdf, DICT_OPEN, dataStart)
            val dictionary = if (dictionaryOpen >= 0 && dictionaryOpen < dataStart) {
                String(
                    pdf,
                    dictionaryOpen,
                    dataStart - dictionaryOpen,
                    Charsets.ISO_8859_1
                )
            } else {
                ""
            }

            val decoded = when {
                dictionary.contains("FlateDecode") -> inflate(body)
                dictionary.contains("DCTDecode") || dictionary.contains("JPXDecode") -> null
                else -> body
            }

            if (decoded != null) {
                val candidate = String(decoded, Charsets.ISO_8859_1)
                if (candidate.contains("Tj") || candidate.contains("TJ")) {
                    out.append(if (out.isEmpty()) "" else "\n").append(textFromContentStream(candidate))
                }
            }

            cursor = streamEnd + ENDSTREAM.size
        }

        return out.toString()
    }

    /** Inflates a zlib/deflate stream, tolerating a bad header or a truncated tail. */
    private fun inflate(raw: ByteArray): ByteArray? {
        for (skip in intArrayOf(0, 2)) {
            if (skip >= raw.size) continue
            val out = ByteArrayOutputStream(raw.size * 4)
            val inflater = Inflater()
            try {
                inflater.setInput(raw, skip, raw.size - skip)
                val buffer = ByteArray(16 * 1024)
                while (!inflater.finished()) {
                    val read = inflater.inflate(buffer)
                    // inflate() only returns 0 once it cannot progress: the input ran out, the
                    // stream needs a preset dictionary, or more output is needed than the buffer
                    // holds. Treating that as "done" is what keeps a half-decoded stream from
                    // turning into an infinite loop on a huge export.
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            } catch (_: Exception) {
                // A corrupt stream is not a receipt we can read; fall through to the next try.
            } finally {
                inflater.end()
            }
            if (out.size() > 0) return out.toByteArray()
        }
        return null
    }

    /**
     * Walks one content stream and keeps only the strings drawn on the page. Coordinate moves and
     * end-of-text markers become spaces so "5K Two Step Student" and "$36.00" stay separate.
     */
    private fun textFromContentStream(content: String): String {
        val out = StringBuilder()
        var pending = StringBuilder()

        fun flushWithSpace() {
            if (pending.isNotEmpty()) {
                if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
                out.append(pending)
                pending = StringBuilder()
            }
        }

        var i = 0
        while (i < content.length) {
            val ch = content[i]
            when {
                ch == '(' -> {
                    val (text, next) = readLiteralString(content, i + 1)
                    pending.append(text)
                    i = next
                }

                ch == '<' && i + 1 < content.length && content[i + 1] != '<' -> {
                    val (text, next) = readHexString(content, i + 1)
                    pending.append(text)
                    i = next
                }

                ch == '\n' || ch == '\r' -> {
                    flushWithSpace()
                    if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
                    i++
                }

                content.startsWith("Td", i) || content.startsWith("TD", i) ||
                    content.startsWith("T*", i) || content.startsWith("ET", i) -> {
                    flushWithSpace()
                    i += 2
                }

                else -> i++
            }
        }
        flushWithSpace()
        return out.toString().lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /** Reads a `(literal) string`, honouring escapes and balanced parens. */
    private fun readLiteralString(content: String, start: Int): Pair<String, Int> {
        val out = StringBuilder()
        var depth = 1
        var i = start
        while (i < content.length) {
            val ch = content[i]
            when {
                ch == '\\' && i + 1 < content.length -> {
                    val escaped = content[i + 1]
                    when {
                        escaped == 'n' -> { out.append('\n'); i += 2 }
                        escaped == 'r' -> { out.append('\r'); i += 2 }
                        escaped == 't' -> { out.append('\t'); i += 2 }
                        escaped == '(' || escaped == ')' || escaped == '\\' -> {
                            out.append(escaped)
                            i += 2
                        }
                        escaped.isDigit() -> {
                            // Octal, up to three digits: \051 is ')', \256 is a WinAnsi dash.
                            var digits = ""
                            var cursor = i + 1
                            while (cursor < content.length && digits.length < 3 &&
                                content[cursor] in '0'..'7'
                            ) {
                                digits += content[cursor]
                                cursor++
                            }
                            out.append(winAnsi(digits.toInt(8)))
                            i = cursor
                        }
                        else -> { out.append(escaped); i += 2 }
                    }
                }

                ch == '(' -> { depth++; out.append(ch); i++ }
                ch == ')' -> {
                    depth--
                    if (depth == 0) return out.toString() to i + 1
                    out.append(ch)
                    i++
                }

                else -> { out.append(ch); i++ }
            }
        }
        return out.toString() to content.length
    }

    /** Reads a `<hex string>` into text. */
    private fun readHexString(content: String, start: Int): Pair<String, Int> {
        val end = content.indexOf('>', start)
        if (end < 0) return "" to content.length
        val hex = content.substring(start, end).filter { it.isLetterOrDigit() }
        val bytes = ByteArrayOutputStream(hex.length / 2)
        var i = 0
        while (i + 1 < hex.length) {
            bytes.write(hex.substring(i, i + 2).toIntOrNull(16) ?: 0x3F)
            i += 2
        }
        val decoded = bytes.toByteArray().map { winAnsi(it.toInt() and 0xFF) }.joinToString("")
        return decoded to end + 1
    }

    /** WinAnsi code point to char, which is mostly Latin-1 with the usual typographic marks. */
    private fun winAnsi(code: Int): Char = when (code) {
        0x91, 0x92 -> '\''
        0x93, 0x94 -> '"'
        0x95 -> '•'
        0x96, 0x97 -> '-'
        in 0x20..0x7E, in 0xA0..0xFF -> code.toChar()
        else -> ' '
    }

    private fun skipEol(bytes: ByteArray, start: Int): Int {
        var i = start
        while (i < bytes.size && (bytes[i] == '\r'.code.toByte() || bytes[i] == '\n'.code.toByte())) i++
        return i
    }

    private fun indexOf(bytes: ByteArray, needle: ByteArray, from: Int): Int {
        outer@ for (i in from..bytes.size - needle.size) {
            for (j in needle.indices) if (bytes[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private fun lastIndexOf(bytes: ByteArray, needle: ByteArray, before: Int): Int {
        for (i in minOf(before, bytes.size - needle.size) downTo 0) {
            var match = true
            for (j in needle.indices) {
                if (bytes[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }

    private const val MIN_VISIBLE_CHARS = 24
    private const val MIN_MEANINGFUL_RATIO = 0.55

    private val STREAM = "stream".toByteArray(Charsets.ISO_8859_1)
    private val ENDSTREAM = "endstream".toByteArray(Charsets.ISO_8859_1)
    private val DICT_OPEN = "<<".toByteArray(Charsets.ISO_8859_1)
}
