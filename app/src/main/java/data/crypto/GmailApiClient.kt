package com.gebetabirr.ethiopia.data.crypto

import android.util.Base64
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.ExchangeEmail
import com.gebetabirr.ethiopia.domain.model.PropFirm
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small, on-device Gmail REST client. It queries only selected exchange and prop-firm messages,
 * never sends message content to a GebetaBirr server, and never persists the OAuth token or full
 * email bodies.
 */
@Singleton
class GmailApiClient @Inject constructor() {

    suspend fun fetchExchangeBalanceEmails(accessToken: String): List<ExchangeEmail> =
        withContext(Dispatchers.IO) {
            require(accessToken.isNotBlank())
            CryptoExchange.entries.flatMap { exchange ->
                val query = "from:${exchange.emailDomain} {balance balances portfolio wallet assets}"
                val ids = listMessageIds(accessToken, query, MAX_EMAILS_PER_EXCHANGE)
                ids.mapNotNull { messageId ->
                    try {
                        getMessage(accessToken, messageId)
                    } catch (error: GmailApiException) {
                        // Gmail may remove a message between list and get; skip that one only.
                        if (error.httpStatus == 404) null else throw error
                    }
                }
            }
        }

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
                "$GMAIL_API/messages?maxResults=$remaining&q=$encodedQuery$pageParam"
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
        val message = requestJson(token, "$GMAIL_API/messages/$messageId?format=full")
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

    private fun requestJson(token: String, path: String): JSONObject {
        val connection = (URL("$GMAIL_API/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = when (status) {
                    401 -> "Gmail access expired. Connect Gmail and try again."
                    403 -> "Google denied Gmail API access. Check that the Gmail API and OAuth setup are enabled."
                    429 -> "Gmail is temporarily limiting requests. Please try again later."
                    else -> "Gmail could not return messages (HTTP $status)."
                }
                throw GmailApiException(message, status)
            }
            val response = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            return JSONObject(response)
        } catch (error: GmailApiException) {
            throw error
        } catch (error: Exception) {
            throw GmailApiException("Could not reach Gmail. Check your connection and try again.", null, error)
        } finally {
            connection.disconnect()
        }
    }

    class GmailApiException(
        val userMessage: String,
        val httpStatus: Int?,
        cause: Throwable? = null
    ) : IOException(userMessage, cause)

    private companion object {
        const val GMAIL_API = "https://gmail.googleapis.com/gmail/v1/users/me"
        const val PAGE_SIZE = 100
        const val MAX_EMAILS_PER_EXCHANGE = 100
        const val MAX_EMAILS_PER_PROP_FIRM = 50
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 25_000
    }
}
