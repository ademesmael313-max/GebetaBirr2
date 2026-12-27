package com.gebetabirr.ethiopia.data.propfirm

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Streams prop-firm mail out of a Google Takeout export.
 *
 * Takeout delivers `Takeout/Mail/All mail Including Spam and Trash.mbox`, often inside one or
 * more `.zip` layers, and a mailbox can be many gigabytes. Nothing is extracted permanently and
 * no message is fully buffered: the reader walks the archive entry by entry, splits the mbox on
 * `From ` envelope lines, and only keeps messages whose sender domain belongs to a registered
 * prop firm. Everything stays on the device.
 */
@Singleton
class GmailTakeoutReader @Inject constructor() {

    /** High-level stages emitted while the Takeout archive is processed locally. */
    enum class ImportStage { READING_ARCHIVE, EXTRACTING_RECEIPTS, DEDUPLICATING }

    /** Progress for the import screen. [bytesRead] accumulates across all archive entries. */
    data class Progress(
        val bytesRead: Long = 0L,
        val messagesScanned: Int = 0,
        val firmMessagesFound: Int = 0,
        val receiptsExtracted: Int = 0,
        val currentFile: String = ""
    )

    /**
     * @param acceptDomain true when a sender domain is worth decoding in full. Messages from
     *   other domains are dropped after their headers, which keeps a 20 GB export fast.
     */
    fun readFirmMessages(
        archive: File,
        acceptDomain: (String) -> Boolean,
        onProgress: (Progress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        onStage: (ImportStage) -> Unit = {},
        onTemporaryFilesCleaned: (Boolean) -> Unit = {}
    ): List<PropFirmMailInput> {
        val results = mutableListOf<PropFirmMailInput>()
        var progress = Progress()

        ZipInputStream(BufferedInputStream(archive.inputStream(), BUFFER)).use { zip ->
            while (!isCancelled()) {
                val entry = nextEntrySkippingDirectories(zip) ?: break
                val name = entry.name

                when {
                    name.endsWith(".zip", ignoreCase = true) -> {
                        val nested = zip.readEntryToTempFile(onTemporaryFilesCleaned)
                        val base = progress
                        var nestedProgress = Progress()
                        try {
                            results += readFirmMessages(
                                archive = nested,
                                acceptDomain = acceptDomain,
                                onProgress = { inner ->
                                    nestedProgress = inner
                                    progress = Progress(
                                        bytesRead = base.bytesRead + inner.bytesRead,
                                        messagesScanned = base.messagesScanned + inner.messagesScanned,
                                        firmMessagesFound = base.firmMessagesFound + inner.firmMessagesFound,
                                        receiptsExtracted = base.receiptsExtracted + inner.receiptsExtracted,
                                        currentFile = inner.currentFile
                                    )
                                    onProgress(progress)
                                },
                                isCancelled = isCancelled,
                                onStage = onStage,
                                onTemporaryFilesCleaned = onTemporaryFilesCleaned
                            )
                            progress = Progress(
                                bytesRead = base.bytesRead + nestedProgress.bytesRead,
                                messagesScanned = base.messagesScanned + nestedProgress.messagesScanned,
                                firmMessagesFound = base.firmMessagesFound + nestedProgress.firmMessagesFound,
                                receiptsExtracted = base.receiptsExtracted + nestedProgress.receiptsExtracted,
                                currentFile = nestedProgress.currentFile
                            )
                        } finally {
                            onTemporaryFilesCleaned(!nested.exists() || nested.delete())
                        }
                    }

                    isMboxEntry(name) -> {
                        progress = progress.copy(currentFile = name)
                        onProgress(progress)
                        progress = streamMbox(
                            input = zip,
                            acceptDomain = acceptDomain,
                            results = results,
                            startProgress = progress,
                            onProgress = onProgress,
                            isCancelled = isCancelled,
                            onReceiptExtraction = { onStage(ImportStage.EXTRACTING_RECEIPTS) }
                        )
                    }

                    name.endsWith(".eml", ignoreCase = true) -> {
                        val bytes = zip.readBytesBounded(MAX_SINGLE_MESSAGE)
                        if (bytes != null) {
                            progress = progress.copy(
                                messagesScanned = progress.messagesScanned + 1,
                                currentFile = name
                            )
                            val parsed = parseMessage(bytes, acceptDomain) {
                                onStage(ImportStage.EXTRACTING_RECEIPTS)
                            }
                            parsed?.let {
                                results += it
                                progress = progress.copy(
                                    firmMessagesFound = progress.firmMessagesFound + 1,
                                    receiptsExtracted = progress.receiptsExtracted +
                                        if (it.receiptText?.isNotBlank() == true) 1 else 0
                                )
                            }
                            onProgress(progress)
                        }
                    }
                }
            }
        }
        onProgress(progress)
        return results
    }

    private fun isMboxEntry(name: String): Boolean {
        val lowered = name.lowercase(Locale.ROOT)
        return lowered.endsWith(".mbox") || lowered.contains("all mail")
    }

    private fun nextEntrySkippingDirectories(zip: ZipInputStream): ZipEntry? {
        while (true) {
            val entry = zip.nextEntry ?: return null
            if (!entry.isDirectory) return entry
        }
    }

    private fun ZipInputStream.readEntryToTempFile(
        onTemporaryFilesCleaned: (Boolean) -> Unit
    ): File {
        val temp = File.createTempFile("takeout-nested-", ".zip")
        try {
            temp.outputStream().use { out -> copyTo(out, DEFAULT_BUFFER_SIZE) }
            return temp
        } catch (failure: Throwable) {
            onTemporaryFilesCleaned(!temp.exists() || temp.delete())
            throw failure
        }
    }

    /** Bounded read: refuses to buffer an oversized single message, returning null instead. */
    private fun ZipInputStream.readBytesBounded(max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        var total = 0
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            total += read
            if (total > max) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Splits an mbox stream on `From ` envelope lines. The reader only tracks line boundaries,
     * so a message body never has to be decoded twice, and a multi-gigabyte mailbox is processed
     * with a fixed amount of memory.
     */
    private fun streamMbox(
        input: InputStream,
        acceptDomain: (String) -> Boolean,
        results: MutableList<PropFirmMailInput>,
        startProgress: Progress,
        onProgress: (Progress) -> Unit,
        isCancelled: () -> Boolean,
        onReceiptExtraction: () -> Unit
    ): Progress {
        var progress = startProgress
        val message = ByteArrayOutputStream(INITIAL_MESSAGE_BYTES)
        val buffer = ByteArray(BUFFER)

        // Bytes of the current line that did not complete inside the previous chunk.
        val carryOver = ByteArrayOutputStream()

        fun flushMessage() {
            if (message.size() == 0) return
            progress = progress.copy(messagesScanned = progress.messagesScanned + 1)
            val parsed = parseMessage(message.toByteArray(), acceptDomain, onReceiptExtraction)
            parsed?.let {
                results += it
                progress = progress.copy(
                    firmMessagesFound = progress.firmMessagesFound + 1,
                    receiptsExtracted = progress.receiptsExtracted +
                        if (it.receiptText?.isNotBlank() == true) 1 else 0
                )
            }
            message.reset()
        }

        var read = input.read(buffer)
        while (read > 0) {
            if (isCancelled()) break
            progress = progress.copy(bytesRead = progress.bytesRead + read)

            var index = 0
            while (index < read) {
                var lineEnd = index
                while (lineEnd < read && buffer[lineEnd] != NEWLINE) lineEnd++
                val hasNewline = lineEnd < read

                // A line is only an envelope when the whole line is available in this chunk.
                val isEnvelope = hasNewline &&
                    carryOver.size() == 0 &&
                    isEnvelopeLine(buffer, index, lineEnd)

                if (isEnvelope) {
                    flushMessage()
                } else {
                    if (carryOver.size() == 0) {
                        message.write(buffer, index, lineEnd - index)
                    } else {
                        carryOver.write(buffer, index, lineEnd - index)
                        val completed = carryOver.toByteArray()
                        message.write(completed, 0, completed.size)
                        carryOver.reset()
                    }
                    if (hasNewline) message.write('\n'.code)
                }

                index = lineEnd + 1
                if (message.size() > MAX_MESSAGE_BYTES) message.reset()
            }

            onProgress(progress)
            read = input.read(buffer)
        }

        // A trailing partial line still belongs to the current message.
        if (carryOver.size() > 0) {
            val tail = carryOver.toByteArray()
            message.write(tail, 0, tail.size)
        }
        flushMessage()
        return progress
    }

    /**
     * True when bytes `[start, end)` look like an mbox envelope: `From <address> <date>`. A body
     * line may legitimately begin with "From ", so an `@` in the envelope is also required.
     */
    private fun isEnvelopeLine(buffer: ByteArray, start: Int, end: Int): Boolean {
        val prefix = "From "
        if (end - start < prefix.length + 8) return false
        for (offset in prefix.indices) {
            if (buffer[start + offset] != prefix[offset].code.toByte()) return false
        }
        for (cursor in start until end) {
            if (buffer[cursor] == '@'.code.toByte()) return true
        }
        return false
    }

    /**
     * Parses one RFC 822 message. Headers are decoded first, so a message from any other domain
     * costs only its header block rather than a full body decode.
     */
    fun parseMessage(
        bytes: ByteArray,
        acceptDomain: (String) -> Boolean
    ): PropFirmMailInput? = parseMessage(bytes, acceptDomain) {}

    private fun parseMessage(
        bytes: ByteArray,
        acceptDomain: (String) -> Boolean,
        onReceiptExtraction: () -> Unit
    ): PropFirmMailInput? {
        val headerEnd = findHeaderEnd(bytes)
        val headerText = String(bytes, 0, headerEnd, Charsets.ISO_8859_1)
        val headers = parseHeaders(headerText)

        val from = headers["from"] ?: return null
        val fromAddress = EMAIL_IN_HEADER.find(from)?.groupValues?.getOrNull(1)
            ?: from.trim().takeIf { it.contains('@') }
            ?: return null
        val domain = fromAddress.substringAfterLast('@').trim().lowercase(Locale.ROOT)
        if (domain.isEmpty() || !acceptDomain(domain)) return null
        onReceiptExtraction()

        val subject = decodeMimeHeader(headers["subject"] ?: "")
        val date = headers["date"]?.let { parseDate(it) } ?: return null
        val bodyText = extractBodyText(bytes, headerEnd, headers)
        val receiptText = extractPdfReceipt(bytes, headerEnd, headers)

        return PropFirmMailInput(
            sourceEmailKey = headers["message-id"]?.trim('<', '>', ' ', '\t')
                ?.takeIf { it.isNotEmpty() }
                ?: "$fromAddress|$date|${subject.take(120)}",
            senderEmail = fromAddress,
            senderName = from.substringBefore('<').trim().trim('"'),
            subject = subject,
            body = bodyText,
            occurredAt = date,
            receiptText = receiptText,
            // Keep MIME headers in memory for the classifier; only selected header names are
            // persisted as reason tags, never raw header values or message bodies.
            gmailLabels = decodeMimeHeader(headers["x-gmail-labels"] ?: ""),
            headers = headers
        )
    }

    private fun findHeaderEnd(bytes: ByteArray): Int {
        for (i in 0 until bytes.size - 3) {
            if (bytes[i] == CR && bytes[i + 1] == NEWLINE && bytes[i + 2] == CR &&
                bytes[i + 3] == NEWLINE
            ) return i + 4
            if (bytes[i] == NEWLINE && bytes[i + 1] == NEWLINE) return i + 2
        }
        return bytes.size
    }

    private fun parseHeaders(text: String): Map<String, String> {
        val unfolded = text.replace("\r\n ", " ").replace("\r\n\t", " ")
            .replace("\n ", " ").replace("\n\t", " ")
        return unfolded.lineSequence()
            .mapNotNull { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) null
                else line.substring(0, colon).trim().lowercase(Locale.ROOT) to
                    line.substring(colon + 1).trim()
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, values) -> values.joinToString(", ") }
    }

    private fun extractBodyText(
        bytes: ByteArray,
        headerEnd: Int,
        headers: Map<String, String>
    ): String {
        if (headerEnd >= bytes.size) return ""
        val remainder = String(bytes, headerEnd, bytes.size - headerEnd, Charsets.ISO_8859_1)
        val contentType = headers["content-type"] ?: "text/plain"

        if (contentType.contains("multipart", ignoreCase = true)) {
            val boundary = BOUNDARY.find(contentType)?.groupValues?.getOrNull(1) ?: return ""
            val parts = remainder.split("--$boundary")
            val plain = parts.firstOrNull {
                it.contains("text/plain", ignoreCase = true) &&
                    !it.contains("attachment", ignoreCase = true)
            }
            if (plain != null) return decodePart(plain)

            val html = parts.firstOrNull {
                it.contains("text/html", ignoreCase = true) &&
                    !it.contains("attachment", ignoreCase = true)
            }
            if (html != null) return stripHtml(decodePart(html))

            return ""
        }

        val decoded = decodePart(remainder)
        return if (contentType.contains("text/html", ignoreCase = true)) stripHtml(decoded)
        else decoded
    }

    /** Splits a MIME part into its own headers and body, then decodes the body. */
    private fun decodePart(part: String): String {
        val separatorIndex = part.indexOf("\n\n").takeIf { it >= 0 }
            ?: part.indexOf("\r\n\r\n").takeIf { it >= 0 }
            ?: return ""
        val bodyStart = if (part.substring(separatorIndex, minOf(separatorIndex + 4, part.length))
                .startsWith("\r\n\r\n")
        ) separatorIndex + 4 else separatorIndex + 2
        val partHeaders = part.substring(0, separatorIndex)
        val body = part.substring(bodyStart)

        val decoded = if (partHeaders.contains("quoted-printable", ignoreCase = true)) {
            decodeQuotedPrintable(body)
        } else body.toByteArray(Charsets.ISO_8859_1)

        val charset = CHARSET.find(partHeaders)?.groupValues?.getOrNull(1) ?: "UTF-8"
        return runCatching { String(decoded, charset(charset)) }.getOrElse { String(decoded) }
    }

    private fun decodeQuotedPrintable(text: String): ByteArray {
        val out = ByteArrayOutputStream(text.length)
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char == '=' && index + 2 < text.length && text[index + 1] == '\n' -> index += 2
                char == '=' && index + 2 < text.length && text[index + 1] == '\r' &&
                    text[index + 2] == '\n' -> index += 3

                char == '=' && index + 2 < text.length -> {
                    val value = text.substring(index + 1, index + 3).toIntOrNull(16)
                    if (value != null) {
                        out.write(value)
                        index += 3
                    } else {
                        out.write(char.code)
                        index++
                    }
                }

                else -> {
                    out.write(char.code)
                    index++
                }
            }
        }
        return out.toByteArray()
    }

    /**
     * Finds a PDF receipt attached to the message and returns its text.
     *
     * Order confirmations from FundingPips carry `receipt.pdf` with the amount in it while the
     * body states no price at all. The attachment is decoded here, bounded by
     * [MAX_ATTACHMENT_BYTES], and read with [PdfTextExtractor]. Anything unreadable - an image-only
     * scan, a corrupt part, an unexpected encoding - returns null so the payment simply keeps its
     * amount empty rather than being filled with a guess.
     *
     * @return the receipt text, or null when no readable PDF receipt is attached.
     */
    fun extractPdfReceipt(
        bytes: ByteArray,
        headerEnd: Int,
        headers: Map<String, String>
    ): String? {
        if (headerEnd >= bytes.size) return null
        val contentType = headers["content-type"] ?: return null
        if (!contentType.contains("multipart", ignoreCase = true)) return null
        val boundary = BOUNDARY.find(contentType)?.groupValues?.getOrNull(1) ?: return null

        val remainder = String(bytes, headerEnd, bytes.size - headerEnd, Charsets.ISO_8859_1)
        val parts = remainder.split("--$boundary")

        var pdf: ByteArray? = null
        for (part in parts) {
            if (pdf != null) break
            val separatorIndex = part.indexOf("\n\n").takeIf { it >= 0 }
                ?: part.indexOf("\r\n\r\n").takeIf { it >= 0 }
                ?: continue
            val partHeaders = part.substring(0, separatorIndex)
            if (!isPdfPart(partHeaders)) continue

            val bodyStart = if (part.substring(separatorIndex)
                    .startsWith("\r\n\r\n")
            ) separatorIndex + 4 else separatorIndex + 2
            val raw = part.substring(bodyStart).toByteArray(Charsets.ISO_8859_1)

            val decoded = when {
                partHeaders.contains("base64", ignoreCase = true) -> decodeBase64(raw)
                partHeaders.contains("quoted-printable", ignoreCase = true) -> decodeQuotedPrintable(
                    part.substring(bodyStart)
                )
                else -> raw
            }
            if (decoded != null && decoded.size <= MAX_ATTACHMENT_BYTES) pdf = decoded
        }

        return pdf?.let { PdfTextExtractor.extractText(it) }
    }

    /** True for a PDF attachment, including exports with a misleading MIME type but a .pdf name. */
    private fun isPdfPart(partHeaders: String): Boolean {
        val lowered = partHeaders.lowercase(Locale.ROOT)
        val filename = PDF_FILENAME.find(partHeaders)?.let { match ->
            match.groups[1]?.value ?: match.groups[2]?.value.orEmpty()
        }.orEmpty().substringAfterLast('\'').trim()
        val hasPdfFilename = filename.endsWith(".pdf", ignoreCase = true)
        if (!lowered.contains("application/pdf") && !hasPdfFilename) return false
        // Inline images and forwarded messages are not receipts.
        return !lowered.contains("text/html")
    }

    private fun decodeBase64(raw: ByteArray): ByteArray? = runCatching {
        // Strip line breaks and any MIME padding noise before decoding.
        val cleaned = String(raw, Charsets.ISO_8859_1)
            .filterNot { it == '\n' || it == '\r' || it == ' ' || it == '\t' }
        android.util.Base64.decode(cleaned, android.util.Base64.DEFAULT)
    }.getOrNull()

    private fun stripHtml(html: String): String =
        html.replace(Regex("""(?is)<(script|style).*?</\1>"""), " ")
            .replace(Regex("""(?s)<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun decodeMimeHeader(value: String): String =
        ENCODED_WORD.replace(value) { match ->
            val charset = match.groupValues[1]
            val encoding = match.groupValues[2].uppercase(Locale.ROOT)
            val payload = match.groupValues[3]
            runCatching {
                when (encoding) {
                    "B" -> String(
                        android.util.Base64.decode(payload, android.util.Base64.DEFAULT),
                        charset(charset)
                    )

                    "Q" -> String(
                        decodeQuotedPrintable(payload.replace('_', ' ')),
                        charset(charset)
                    )

                    else -> payload
                }
            }.getOrDefault(match.value)
        }

    private fun charset(name: String): java.nio.charset.Charset =
        runCatching { java.nio.charset.Charset.forName(name) }.getOrDefault(Charsets.UTF_8)

    /** Parses the RFC 2822 `Date:` header without relying on the platform mail stack. */
    private fun parseDate(raw: String): Long? {
        val cleaned = raw.replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val patterns = listOf(
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss z",
            "d MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss ZZZZ"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                java.text.SimpleDateFormat(pattern, Locale.US).apply { isLenient = true }
                    .parse(cleaned)
            }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return null
    }

    private companion object {
        const val BUFFER = 64 * 1024
        const val INITIAL_MESSAGE_BYTES = 32 * 1024
        const val MAX_MESSAGE_BYTES = 4 * 1024 * 1024
        const val MAX_SINGLE_MESSAGE = 4 * 1024 * 1024

        // A receipt PDF is a few dozen kilobytes; anything far larger is not a receipt and is
        // skipped so a huge attachment cannot stall an import.
        const val MAX_ATTACHMENT_BYTES = 8 * 1024 * 1024

        val NEWLINE = '\n'.code.toByte()
        val CR = '\r'.code.toByte()

        val EMAIL_IN_HEADER = Regex("""<([^<>@\s]+@[^<>\s]+)>""")
        val PDF_FILENAME = Regex("""(?i)\b(?:filename|name)\*?\s*=\s*(?:"([^"]+)"|([^;\r\n]+))""")
        val BOUNDARY = Regex("""boundary="?([^";]+)"?""", RegexOption.IGNORE_CASE)
        val CHARSET = Regex("""charset="?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
        val ENCODED_WORD = Regex("""=\?([^?]+)\?([BbQq])\?([^?]*)\?=""")
    }
}
