package com.gebetabirr.ethiopia.data.propfirm

/** Produces visible primary-message text for conservative signal and amount extraction. */
object EmailBodySanitizer {

    /** Includes visible footers and quoted text; useful for broad, non-financial signals. */
    fun forSignals(source: String): String = visibleText(
        source,
        removeQuoted = false,
        removeFooter = false
    )

    /** Includes visible primary-message footers but excludes quoted replies for marketing signals. */
    fun forMarketingSignals(source: String): String = visibleText(
        source,
        removeQuoted = true,
        removeFooter = false
    )

    /** Excludes quoted replies and common legal/unsubscribe footers from transaction evidence. */
    fun forAmountExtraction(source: String): String = visibleText(
        source,
        removeQuoted = true,
        removeFooter = true
    )

    private fun visibleText(source: String, removeQuoted: Boolean, removeFooter: Boolean): String {
        if (source.isBlank()) return ""
        var text = source
        if (HTML_DETECTION.containsMatchIn(text)) {
            text = text
                .replace(HTML_COMMENT, " ")
                .replace(UNSAFE_BLOCK, " ")
                .replace(HIDDEN_BLOCK, " ")
                .replace(BREAK_TAG, "\n")
                .replace(BLOCK_TAG, "\n")
                .replace(HTML_TAG, " ")
        }
        text = decodeEntities(text)
            .replace('\u00a0', ' ')
            .replace(CONTROL_CHARS, " ")
            .replace(HORIZONTAL_SPACE, " ")
            .replace(SPACE_BEFORE_NEWLINE, "\n")
            .replace(TOO_MANY_NEWLINES, "\n\n")
            .trim()
        if (removeQuoted || removeFooter) text = text.primaryMessageOnly(removeFooter)
        return text
    }

    private fun String.primaryMessageOnly(removeFooter: Boolean): String {
        val kept = mutableListOf<String>()
        for (line in lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith(">") || QUOTED_REPLY_START.containsMatchIn(trimmed) ||
                FORWARDED_MESSAGE_START.containsMatchIn(trimmed) ||
                (removeFooter && FOOTER_START.containsMatchIn(trimmed))
            ) break
            kept += line
        }
        return kept.joinToString("\n").trim()
    }

    private fun decodeEntities(value: String): String = value
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)

    private val HTML_DETECTION = Regex("""(?is)<\s*/?\s*[a-z][^>]*>""")
    private val HTML_TAG = Regex("""(?is)<[^>]+>""")
    private val HTML_COMMENT = Regex("""(?is)<!--.*?-->""")
    private val BREAK_TAG = Regex("""(?i)<\s*br\b[^>]*>""")
    private val BLOCK_TAG = Regex("""(?i)</?\s*(?:p|div|section|article|li|tr|table|h[1-6]|blockquote)\b[^>]*>""")
    private val UNSAFE_BLOCK = Regex("""(?is)<(script|style|head|title|template|noscript|svg|iframe)\b[^>]*>.*?</\1\s*>""")
    private val HIDDEN_BLOCK = Regex(
        """(?is)<(div|span|td|tr|table|p|section|aside|footer|a)\b(?=[^>]*(?:\bhidden(?:\s|=|>)|aria-hidden\s*=\s*[\"']?true|display\s*:\s*none|visibility\s*:\s*hidden))[^>]*>.*?</\1\s*>"""
    )
    private val CONTROL_CHARS = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]""")
    private val HORIZONTAL_SPACE = Regex("""[ \t\f]+""")
    private val SPACE_BEFORE_NEWLINE = Regex(""" *\n *""")
    private val TOO_MANY_NEWLINES = Regex("""\n{3,}""")
    private val QUOTED_REPLY_START = Regex("""(?i)^(?:on .{3,120}wrote:|from:\s|sent:\s|to:\s|subject:\s)""")
    private val FORWARDED_MESSAGE_START = Regex("""(?i)^(?:-+\s*(?:original|forwarded) message\s*-+|begin forwarded message:)""")
    private val FOOTER_START = Regex(
        """(?i)^(?:unsubscribe\b|view in (?:your )?browser\b|manage preferences\b|update preferences\b|email preferences\b|legal disclaimer\b|all rights reserved\b|you are receiving this (?:email|message)\b)"""
    )
}
