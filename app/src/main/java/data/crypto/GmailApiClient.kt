package com.gebetabirr.ethiopia.data.crypto

import android.util.Base64
import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import com.gebetabirr.ethiopia.domain.model.PropFirm
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val GMAIL_API_ROOT = "https://gmail.googleapis.com/gmail/v1"
private const val GMAIL_MESSAGES_PATH = "users/me/messages"
private const val GMAIL_MESSAGES_URL_PATH = "/gmail/v1/users/me/messages"
private val SAFE_GMAIL_HOST = Regex("[a-z0-9.-]{1,253}")
private val SAFE_CONTENT_TYPE = Regex("[A-Za-z0-9.+_-]+/[A-Za-z0-9.+_-]+")

internal fun buildGmailApiUrl(path: String): String {
    require(!path.startsWith("http://", ignoreCase = true) && !path.startsWith("https://", ignoreCase = true)) {
        "Gmail API request paths must be relative to the v1 API root"
    }
    return "$GMAIL_API_ROOT/${path.trimStart('/')}"
}

/** Excludes query parameters and masks any Gmail message identifier before diagnostics are shown. */
internal fun safeGmailRequestTarget(url: URL): String {
    val host = url.host.lowercase(Locale.ROOT)
        .takeIf(SAFE_GMAIL_HOST::matches)
        ?: "unknown-host"
    val rawPath = url.path
    val redactedPath = when {
        rawPath == GMAIL_MESSAGES_URL_PATH -> rawPath
        rawPath.startsWith("$GMAIL_MESSAGES_URL_PATH/") -> "$GMAIL_MESSAGES_URL_PATH/{messageId}"
        else -> rawPath
    }
    val path = redactedPath
        .map { character ->
            if (character in 'a'..'z' || character in 'A'..'Z' || character in '0'..'9' ||
                character in "/._%{}-"
            ) character else '_'
        }
        .joinToString("")
        .take(256)
    return "$host${path.ifBlank { "/" }}"
}

/** Keeps only a valid media type, omitting parameters and any malformed header content. */
internal fun safeResponseContentType(header: String?): String =
    header
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.length <= 128 && SAFE_CONTENT_TYPE.matches(it) }
        ?: "unknown"

/** Reasons Google uses when the caller is throttled; these can arrive with HTTP 403 as well as 429. */
private val RATE_LIMIT_REASONS = setOf(
    "rateLimitExceeded",
    "userRateLimitExceeded",
    "dailyLimitExceeded"
)

/** Maps an HTTP failure from the Gmail API to a user-facing message, without diagnostics. */
internal fun gmailFailureMessage(status: Int, apiReason: String?, reasonNote: String): String {
    fun reasonIs(vararg reasons: String) = apiReason != null && reasons.any { it.equals(apiReason, ignoreCase = true) }
    return when {
        status == 401 -> "Gmail access expired. Connect Gmail and try again."
        status == 429 || (status == 403 && reasonIs(*RATE_LIMIT_REASONS.toTypedArray())) ->
            "Gmail is temporarily limiting requests. Please try again later."
        status == 403 && reasonIs("accessNotConfigured") ->
            "The Gmail API is disabled in the Google Cloud project used by this app. Enable it there, then retry."
        status == 403 && reasonIs("insufficientPermissions", "insufficient_scope") ->
            "Google did not grant gmail.readonly. Reconnect Gmail and approve the requested read-only access."
        status == 403 -> "Google denied Gmail API access (HTTP 403$reasonNote). Check Gmail API enablement, OAuth consent, test-user access, and any Workspace admin policy."
        status == 404 -> "Gmail returned HTTP 404$reasonNote."
        else -> "Gmail could not return messages (HTTP $status$reasonNote)."
    }
}

/**
 * Small, on-device Gmail REST client. It queries only selected prop-firm messages,
 * never sends message content to a GebetaBirr server, and never persists the OAuth token or full
 * email bodies.
 */
@Singleton
class GmailApiClient @Inject constructor() {

    suspend fun fetchPropFirmEmails(accessToken: String): List<ExchangeEmail> =
        withContext(Dispatchers.IO) {
            require(accessToken.isNotBlank())
            PropFirm.entries.flatMap { firm ->
                val ids = listMessageIds(accessToken, firm.gmailQuery(), MAX_EMAILS_PER_PROP_FIRM)
                ids.mapNotNull { messageId ->
                    try {
                        getMessage(accessToken, messageId)
                    } catch (error: GmailApiException) {
                        if (error.httpStatus == 404) null else throw error
                    }
                }
            }.distinctBy { email ->
                "${email.sender}\u0000${email.subject}\u0000${email.receivedAtEpochMs}"
            }
        }

    private fun listMessageIds(token: String, query: String, limit: Int): List<String> {
        val ids = mutableListOf<String>()
        var pageToken: String? = null
        while (ids.size < limit) {
            val remaining = (limit - ids.size).coerceAtMost(PAGE_SIZE)
            val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val pageParam = pageToken?.let {
                "&pageToken=${URLEncoder.encode(it, StandardCharsets.UTF_8.name())}"
            }.orEmpty()
            val json = requestJson(
                token,
                "$GMAIL_MESSAGES_PATH?maxResults=$remaining&q=$encodedQuery$pageParam"
            )
            val messages = json.optJSONArray("messages") ?: break
            for (index in 0 until messages.length()) {
                val id = messages.optJSONObject(index)?.optString("id")?.takeIf(String::isNotBlank)
                    ?: continue
                ids += id
            }
            pageToken = json.optString("nextPageToken").takeIf(String::isNotBlank) ?: break
        }
        return ids
    }

    private fun getMessage(token: String, messageId: String): ExchangeEmail? {
        val message = requestJson(token, "$GMAIL_MESSAGES_PATH/$messageId?format=full")
        val payload = message.optJSONObject("payload") ?: return null
        val headers = payload.optJSONArray("headers")
        fun header(name: String): String = (0 until (headers?.length() ?: 0))
            .asSequence()
            .mapNotNull { headers?.optJSONObject(it) }
            .firstOrNull { it.optString("name").equals(name, ignoreCase = true) }
            ?.optString("value")
            .orEmpty()

        val plainParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()
        collectTextParts(payload, plainParts, htmlParts)
        val body = (plainParts.ifEmpty { htmlParts }).joinToString("\n")
        val timestamp = message.optString("internalDate").toLongOrNull()
            ?: System.currentTimeMillis()

        return ExchangeEmail(
            sender = header("From"),
            subject = header("Subject"),
            body = body,
            receivedAtEpochMs = timestamp
        )
    }

    private fun collectTextParts(
        part: JSONObject,
        plainParts: MutableList<String>,
        htmlParts: MutableList<String>
    ) {
        val mimeType = part.optString("mimeType").lowercase()
        val data = part.optJSONObject("body")?.optString("data")?.takeIf(String::isNotBlank)
        if (data != null) {
            val decoded = runCatching {
                String(
                    Base64.decode(
                        data,
                        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    ),
                    StandardCharsets.UTF_8
                )
            }.getOrNull()
            if (decoded != null) {
                when (mimeType) {
                    "text/plain" -> plainParts += decoded
                    "text/html" -> htmlParts += decoded
                }
            }
        }
        val children = part.optJSONArray("parts") ?: return
        for (index in 0 until children.length()) {
            children.optJSONObject(index)?.let { collectTextParts(it, plainParts, htmlParts) }
        }
    }

    private fun readApiErrorReason(connection: HttpURLConnection): String? {
        val body = runCatching {
            connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        if (body.isBlank()) return null

        val error = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull() ?: return null
        val reason = error.optJSONArray("errors")
            ?.optJSONObject(0)
            ?.optString("reason")
            ?.takeIf(String::isNotBlank)
            ?: error.optString("status").takeIf(String::isNotBlank)
        return reason?.takeIf { API_ERROR_REASON.matches(it) }
    }

    private fun requestJson(token: String, path: String): JSONObject {
        val connection = (URL(buildGmailApiUrl(path)).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        val requestTarget = safeGmailRequestTarget(connection.url)
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val responseContentType = safeResponseContentType(connection.getHeaderField("Content-Type"))
                val apiReason = readApiErrorReason(connection)
                val reasonNote = apiReason?.let { " (Google reason: $it)" }.orEmpty()
                val message = gmailFailureMessage(status, apiReason, reasonNote)
                val diagnostic = "\nDiagnostic: GET $requestTarget; response Content-Type: $responseContentType."
                throw GmailApiException(
                    userMessage = message + diagnostic,
                    httpStatus = status,
                    requestTarget = requestTarget,
                    responseContentType = responseContentType
                )
            }
            val response = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            return JSONObject(response)
        } catch (error: GmailApiException) {
            throw error
        } catch (error: Exception) {
            throw GmailApiException(
                "Could not reach Gmail. Check your connection and try again.",
                null,
                error,
                requestTarget = requestTarget
            )
        } finally {
            connection.disconnect()
        }
    }

    class GmailApiException(
        val userMessage: String,
        val httpStatus: Int?,
        cause: Throwable? = null,
        val requestTarget: String? = null,
        val responseContentType: String? = null
    ) : IOException(userMessage, cause)

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_EMAILS_PER_PROP_FIRM = 50
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 25_000
        val API_ERROR_REASON = Regex("[A-Za-z0-9_.-]{1,80}")
    }
}
