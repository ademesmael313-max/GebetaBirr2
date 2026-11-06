package com.gebetabirr.ethiopia.data.notion

import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import com.gebetabirr.ethiopia.domain.model.TradeSide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection

class NotionApiException(message: String) : Exception(message)

data class NotionDatabaseInfo(
    val databaseId: String,
    val dataSourceId: String,
    val pairOptions: List<String>,
    val strategyOptions: List<String>,
    val psychologyOptions: List<String>
)

data class NotionTradePage(
    val pageId: String,
    val lastEditedAtEpochMs: Long,
    val entry: TradeJournalEntry
)

/** Minimal Notion REST client for the user's existing Trade Journal data source. */
@Singleton
class NotionApiClient @Inject constructor() {
    suspend fun resolveDatabase(token: String, rawDatabaseId: String): NotionDatabaseInfo =
        withContext(Dispatchers.IO) {
            val databaseId = normalizeDatabaseId(rawDatabaseId)
            val database = request("GET", "/databases/$databaseId", token)
            val sources = database.optJSONArray("data_sources")
            val source = sources?.takeIf { it.length() > 0 }?.getJSONObject(0)
                ?: throw NotionApiException("No data source was found in that Notion database.")
            val dataSourceId = source.optString("id").takeIf(String::isNotBlank)
                ?: throw NotionApiException("Notion did not return a data source ID for that database.")
            readDataSourceInfo(token, databaseId, dataSourceId)
        }

    suspend fun readDataSourceInfo(connection: NotionConnection): NotionDatabaseInfo =
        withContext(Dispatchers.IO) {
            readDataSourceInfo(connection.token, connection.databaseId, connection.dataSourceId)
        }

    suspend fun queryTrades(connection: NotionConnection): List<NotionTradePage> =
        withContext(Dispatchers.IO) {
            val pages = mutableListOf<NotionTradePage>()
            var cursor: String? = null
            do {
                val body = JSONObject().put("page_size", PAGE_SIZE)
                cursor?.let { body.put("start_cursor", it) }
                val result = request(
                    method = "POST",
                    path = "/data_sources/${connection.dataSourceId}/query",
                    token = connection.token,
                    body = body
                )
                val items = result.optJSONArray("results") ?: JSONArray()
                for (index in 0 until items.length()) {
                    items.optJSONObject(index)?.let { page ->
                        parseTradePage(page)?.let(pages::add)
                    }
                }
                val nextCursor = result.optString("next_cursor").takeIf(String::isNotBlank)
                cursor = if (result.optBoolean("has_more") && nextCursor != cursor) nextCursor else null
            } while (cursor != null)
            pages
        }

    suspend fun createTrade(
        connection: NotionConnection,
        info: NotionDatabaseInfo,
        entry: TradeJournalEntry
    ): NotionTradePage = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put(
                "parent",
                JSONObject()
                    .put("type", "data_source_id")
                    .put("data_source_id", connection.dataSourceId)
            )
            .put("properties", toNotionProperties(entry, info))
        val page = request("POST", "/pages", connection.token, body)
        parseTradePage(page) ?: throw NotionApiException("Notion created the page but returned no trade properties.")
    }

    suspend fun updateTrade(
        connection: NotionConnection,
        info: NotionDatabaseInfo,
        pageId: String,
        entry: TradeJournalEntry
    ): NotionTradePage = withContext(Dispatchers.IO) {
        val body = JSONObject().put("properties", toNotionProperties(entry, info))
        val page = request("PATCH", "/pages/$pageId", connection.token, body)
        parseTradePage(page) ?: throw NotionApiException("Notion updated the page but returned no trade properties.")
    }

    private fun readDataSourceInfo(
        token: String,
        databaseId: String,
        dataSourceId: String
    ): NotionDatabaseInfo {
        val source = request("GET", "/data_sources/$dataSourceId", token)
        val properties = source.optJSONObject("properties")
            ?: throw NotionApiException("The Notion data source has no readable properties.")
        val requiredTypes = mapOf(
            "Trade" to "title",
            "Pair" to "select",
            "Date" to "date",
            "Side" to "select",
            "Entry Price" to "number",
            "Exit Price" to "number",
            "P/L" to "number",
            "Result" to "select",
            "Strategy" to "select",
            "Lot size" to "number",
            "Risk/Reward Ratio" to "rich_text",
            "Notes" to "rich_text",
            "Psychology" to "multi_select"
        )
        val missingOrWrong = requiredTypes.filter { (name, type) ->
            properties.optJSONObject(name)?.optString("type") != type
        }.keys
        if (missingOrWrong.isNotEmpty()) {
            throw NotionApiException(
                "This does not look like the Trade Journal database. Missing or mismatched fields: " +
                    missingOrWrong.joinToString(", ")
            )
        }
        return NotionDatabaseInfo(
            databaseId = databaseId,
            dataSourceId = dataSourceId,
            pairOptions = selectOptions(properties, "Pair"),
            strategyOptions = selectOptions(properties, "Strategy"),
            psychologyOptions = multiSelectOptions(properties, "Psychology")
        )
    }

    private fun parseTradePage(page: JSONObject): NotionTradePage? {
        val pageId = page.optString("id").takeIf(String::isNotBlank) ?: return null
        val properties = page.optJSONObject("properties") ?: JSONObject()
        val title = richTextValue(properties.optJSONObject("Trade"), "title")
        val pair = selectValue(properties, "Pair")
        val symbol = pair ?: title.substringBefore(" · ").substringBefore(" • ").trim()
        val side = if (selectValue(properties, "Side")?.equals("Short", ignoreCase = true) == true) {
            TradeSide.SHORT
        } else {
            TradeSide.LONG
        }
        val pnl = numberValue(properties, "P/L")
        val explicitResult = selectValue(properties, "Result")
        val outcome = when (explicitResult?.lowercase(Locale.ROOT)) {
            "win" -> TradeOutcome.WIN
            "loss" -> TradeOutcome.LOSS
            "breakeven" -> TradeOutcome.BREAKEVEN
            else -> when {
                pnl == null -> TradeOutcome.OPEN
                pnl > 0.0 -> TradeOutcome.WIN
                pnl < 0.0 -> TradeOutcome.LOSS
                else -> TradeOutcome.BREAKEVEN
            }
        }
        val lastEdited = parseDate(page.optString("last_edited_time")) ?: System.currentTimeMillis()
        val tradeTime = parseDate(dateStart(properties, "Date"))
            ?: parseDate(page.optString("created_time"))
            ?: lastEdited
        val entry = TradeJournalEntry(
            id = pageId,
            symbol = symbol.ifBlank { title.ifBlank { "Trade" } },
            side = side,
            tradeTimeEpochMs = tradeTime,
            entryPrice = numberValue(properties, "Entry Price"),
            exitPrice = numberValue(properties, "Exit Price"),
            lotSize = numberValue(properties, "Lot size"),
            pnl = pnl,
            outcome = outcome,
            strategy = selectValue(properties, "Strategy"),
            riskRewardRatio = richTextValue(properties.optJSONObject("Risk/Reward Ratio"), "rich_text")
                .takeIf { it.isNotBlank() && !it.equals("(empty)", ignoreCase = true) },
            psychologyTags = multiSelectValues(properties, "Psychology"),
            notes = richTextValue(properties.optJSONObject("Notes"), "rich_text"),
            notionPageId = pageId,
            updatedAtEpochMs = lastEdited,
            lastSyncedAtEpochMs = lastEdited
        )
        return NotionTradePage(pageId, lastEdited, entry)
    }

    private fun toNotionProperties(entry: TradeJournalEntry, info: NotionDatabaseInfo): JSONObject {
        val properties = JSONObject()
        val title = entry.symbol.ifBlank { "Trade" }.take(NOTION_TEXT_LIMIT)
        properties.put("Trade", JSONObject().put("title", richText(title)))
        properties.put(
            "Pair",
            selectProperty(entry.symbol.takeIf { it in info.pairOptions })
        )
        properties.put("Side", selectProperty(if (entry.side == TradeSide.SHORT) "Short" else "Long"))
        properties.put(
            "Date",
            JSONObject().put(
                "date",
                JSONObject().put("start", formatDate(entry.tradeTimeEpochMs))
            )
        )
        properties.put("Entry Price", JSONObject().put("number", entry.entryPrice ?: JSONObject.NULL))
        properties.put("Exit Price", JSONObject().put("number", entry.exitPrice ?: JSONObject.NULL))
        properties.put("Lot size", JSONObject().put("number", entry.lotSize ?: JSONObject.NULL))
        properties.put("P/L", JSONObject().put("number", entry.pnl ?: JSONObject.NULL))
        properties.put(
            "Result",
            selectProperty(entry.outcome.notionLabel)
        )
        properties.put(
            "Strategy",
            selectProperty(entry.strategy?.takeIf { it in info.strategyOptions })
        )
        properties.put(
            "Risk/Reward Ratio",
            JSONObject().put("rich_text", richText(entry.riskRewardRatio.orEmpty()))
        )
        properties.put("Notes", JSONObject().put("rich_text", richText(entry.notes)))
        val tags = JSONArray()
        entry.psychologyTags
            .filter { it in info.psychologyOptions }
            .distinct()
            .forEach { tags.put(JSONObject().put("name", it)) }
        properties.put("Psychology", JSONObject().put("multi_select", tags))
        return properties
    }

    private fun request(
        method: String,
        path: String,
        token: String,
        body: JSONObject? = null
    ): JSONObject {
        val connection = (URL(API_BASE + path).openConnection() as HttpsURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Notion-Version", NOTION_VERSION)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            doInput = true
            if (body != null) doOutput = true
        }
        try {
            setRequestMethod(connection, method)
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(responseText).optString("message") }
                    .getOrNull()
                    ?.takeIf(String::isNotBlank)
                    ?: "Notion returned HTTP $status. Check the integration permissions and database ID."
                throw NotionApiException(message)
            }
            return if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
        } catch (error: NotionApiException) {
            throw error
        } catch (error: Exception) {
            throw NotionApiException(
                error.message?.takeIf(String::isNotBlank)
                    ?: "Could not reach Notion. Check the internet connection and try again."
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun setRequestMethod(connection: HttpsURLConnection, method: String) {
        try {
            connection.requestMethod = method
        } catch (unsupported: ProtocolException) {
            if (method != "PATCH" || !forceSetRequestMethod(connection, method, mutableSetOf())) {
                throw unsupported
            }
        }
    }

    /** Older Android HttpURLConnection implementations reject PATCH in the public setter. */
    private fun forceSetRequestMethod(target: Any, method: String, visited: MutableSet<Any>): Boolean {
        if (!visited.add(target)) return false
        var type: Class<*>? = target.javaClass
        while (type != null) {
            for (field in type.declaredFields) {
                try {
                    field.isAccessible = true
                    if (field.name == "method" && field.type == String::class.java) {
                        field.set(target, method)
                        return true
                    }
                    if (HttpURLConnection::class.java.isAssignableFrom(field.type)) {
                        val delegate = field.get(target) as? HttpURLConnection ?: continue
                        if (forceSetRequestMethod(delegate, method, visited)) return true
                    }
                } catch (_: Exception) {
                    // Keep searching the wrapper/delegate chain; the public setter remains the fallback.
                }
            }
            type = type.superclass
        }
        return false
    }

    private fun selectOptions(properties: JSONObject, name: String): List<String> {
        val options = properties.optJSONObject(name)
            ?.optJSONObject("select")
            ?.optJSONArray("options") ?: return emptyList()
        return options.namesAsStrings()
    }

    private fun multiSelectOptions(properties: JSONObject, name: String): List<String> {
        val options = properties.optJSONObject(name)
            ?.optJSONObject("multi_select")
            ?.optJSONArray("options") ?: return emptyList()
        return options.namesAsStrings()
    }

    private fun JSONArray.namesAsStrings(): List<String> = buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.optString("name")?.takeIf(String::isNotBlank)?.let(::add)
        }
    }

    private fun selectValue(properties: JSONObject, name: String): String? =
        properties.optJSONObject(name)
            ?.optJSONObject("select")
            ?.optString("name")
            ?.takeIf(String::isNotBlank)

    private fun numberValue(properties: JSONObject, name: String): Double? {
        val raw = properties.optJSONObject(name)?.opt("number") ?: return null
        if (raw == JSONObject.NULL) return null
        return (raw as? Number)?.toDouble()
    }

    private fun dateStart(properties: JSONObject, name: String): String? =
        properties.optJSONObject(name)
            ?.optJSONObject("date")
            ?.optString("start")
            ?.takeIf(String::isNotBlank)

    private fun richTextValue(property: JSONObject?, key: String): String {
        val items = property?.optJSONArray(key) ?: return ""
        return buildString {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val text = item.optJSONObject("text")?.optString("content")
                    ?: item.optString("plain_text")
                append(text)
            }
        }
    }

    private fun multiSelectValues(properties: JSONObject, name: String): List<String> {
        val values = properties.optJSONObject(name)?.optJSONArray("multi_select") ?: return emptyList()
        return buildList {
            for (index in 0 until values.length()) {
                values.optJSONObject(index)?.optString("name")
                    ?.takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private fun selectProperty(value: String?): JSONObject = JSONObject().put(
        "select",
        value?.takeIf(String::isNotBlank)?.let { JSONObject().put("name", it) } ?: JSONObject.NULL
    )

    private fun richText(value: String): JSONArray = JSONArray().also { array ->
        value.take(NOTION_TEXT_LIMIT).takeIf(String::isNotBlank)?.let { text ->
            array.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", JSONObject().put("content", text))
            )
        }
    }

    private fun formatDate(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(timestamp))

    private fun parseDate(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (format in formats) {
            val parser = SimpleDateFormat(format, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getDefault()
            }
            runCatching { parser.parse(value)?.time }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun normalizeDatabaseId(raw: String): String {
        val idPattern = Regex("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9a-f]{32}")
        val candidate = idPattern.find(raw.trim())?.value ?: raw.trim().replace("-", "")
        if (!Regex("(?i)[0-9a-f]{32}").matches(candidate.replace("-", ""))) {
            throw NotionApiException("Enter a valid Notion database ID or paste its URL.")
        }
        return candidate.replace("-", "").lowercase(Locale.ROOT)
    }

    private companion object {
        const val API_BASE = "https://api.notion.com/v1"
        const val NOTION_VERSION = "2025-09-03"
        const val PAGE_SIZE = 100
        const val NOTION_TEXT_LIMIT = 2000
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 20_000
    }
}
