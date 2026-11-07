package com.gebetabirr.ethiopia.data.notion

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

const val MAX_TRADE_SCREENSHOTS = 5

/** Keeps picked screenshots in app-private storage so they survive URI-grant changes and restarts. */
@Singleton
class TradeJournalScreenshotStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val directory = File(context.filesDir, SCREENSHOT_DIRECTORY)

    /** Must be called on an IO dispatcher. Returns an app-private file path. */
    fun copyFromUri(uri: Uri): String {
        val mimeType = context.contentResolver.getType(uri)
        if (mimeType?.startsWith("image/", ignoreCase = true) != true) {
            throw IOException("Choose an image file to attach as a screenshot.")
        }
        val originalName = displayName(uri).orEmpty()
        val safeName = originalName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(MAX_FILENAME_LENGTH)
            .ifBlank { "screenshot.${mimeType.substringAfter('/').lowercase(Locale.ROOT)}" }
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create private screenshot storage.")
        }

        val destination = File(directory, "${UUID.randomUUID()}_$safeName")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not read the selected screenshot.")
            input.use { source ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_SCREENSHOT_BYTES) {
                            throw IOException("Screenshots must be 20 MB or smaller.")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (destination.length() == 0L) {
                throw IOException("The selected screenshot is empty.")
            }
            return destination.absolutePath
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    fun delete(paths: Collection<String>) {
        paths.forEach { path -> ownedFile(path)?.delete() }
    }

    fun clearAll() {
        directory.listFiles()?.forEach { it.delete() }
        directory.delete()
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun ownedFile(path: String): File? = runCatching {
        val root = directory.canonicalFile
        File(path).canonicalFile.takeIf { it.parentFile == root && it.isFile }
    }.getOrNull()

    private companion object {
        const val SCREENSHOT_DIRECTORY = "trade_journal_screenshots"
        const val MAX_SCREENSHOT_BYTES = 20L * 1024L * 1024L
        const val COPY_BUFFER_BYTES = 16 * 1024
        const val MAX_FILENAME_LENGTH = 80
    }
}
