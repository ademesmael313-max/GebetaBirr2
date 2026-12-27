package com.gebetabirr.ethiopia.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.BankCategory
import com.gebetabirr.ethiopia.domain.model.BankInfo
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import java.io.IOException
import java.util.Locale
import kotlin.math.min

object BankStatementPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 32f
    private const val RIGHT = 563f
    private const val FOOTER_TOP = 790f

    fun exportToUri(
        context: Context,
        uri: Uri,
        bankInfo: BankInfo,
        account: BankAccount,
        transactions: List<BankTransaction>,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ) {
        val document = PdfDocument()
        val logo = BitmapFactory.decodeResource(context.resources, bankInfo.logoResId)
        val orderedTransactions = transactions.sortedBy { it.timestamp }
        val createdAt = System.currentTimeMillis()

        try {
            var nextTransaction = 0
            var pageNumber = 1
            do {
                val page = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                val canvas = page.canvas
                val compactHeader = pageNumber > 1
                drawHeader(canvas, context, bankInfo, account, createdAt, logo, compactHeader, calendarSystem, locale)

                var tableTop = if (compactHeader) 126f else 294f
                if (!compactHeader) {
                    drawSummary(canvas, context, bankInfo, account, orderedTransactions)
                    drawPeriod(canvas, context, orderedTransactions, calendarSystem, locale)
                } else {
                    drawText(
                        canvas,
                        context.getString(R.string.statement_continued),
                        LEFT,
                        111f,
                        9f,
                        MUTED
                    )
                }

                drawTableHeader(canvas, context, tableTop)
                tableTop += TABLE_HEADER_HEIGHT

                if (orderedTransactions.isEmpty() && pageNumber == 1) {
                    drawText(
                        canvas,
                        context.getString(R.string.statement_no_transactions),
                        LEFT + 10f,
                        tableTop + 25f,
                        10f,
                        MUTED
                    )
                } else {
                    while (nextTransaction < orderedTransactions.size &&
                        tableTop + ROW_HEIGHT <= FOOTER_TOP
                    ) {
                        drawTransactionRow(
                            canvas,
                            context,
                            orderedTransactions[nextTransaction],
                            nextTransaction,
                            tableTop,
                            calendarSystem,
                            locale
                        )
                        nextTransaction += 1
                        tableTop += ROW_HEIGHT
                    }
                }

                drawFooter(canvas, context, pageNumber)
                document.finishPage(page)
                pageNumber += 1
            } while (nextTransaction < orderedTransactions.size)

            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Could not open the selected PDF destination")
            output.use { document.writeTo(it) }
        } finally {
            document.close()
            logo?.recycle()
        }
    }

    private fun drawHeader(
        canvas: Canvas,
        context: Context,
        bankInfo: BankInfo,
        account: BankAccount,
        createdAt: Long,
        logo: Bitmap?,
        compact: Boolean,
        calendarSystem: CalendarSystem,
        locale: Locale
    ) {
        val brand = parseColor(bankInfo.brandColorHex, NAVY)
        val headerHeight = if (compact) 96f else 152f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerHeight, headerPaint)
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand })
        val statementTitle = context.getString(
            if (bankInfo.category == BankCategory.BANK) R.string.bank_statement else R.string.wallet_statement
        )

        if (compact) {
            drawLogoTile(canvas, logo, 32f, 17f, 56f, 56f)
            drawText(canvas, fitText(bankInfo.name, 370f, 14f, bold = true), 102f, 39f, 14f, Color.WHITE, true)
            drawText(canvas, statementTitle, 102f, 61f, 10f, LIGHT_TEXT)
            drawText(canvas, "${context.getString(R.string.statement_account)}: ${account.accountMask}", 102f, 80f, 8.5f, LIGHT_TEXT)
            return
        }

        drawLogoTile(canvas, logo, 32f, 31f, 82f, 82f)
        drawText(canvas, fitText(bankInfo.name, 395f, 20f, bold = true), 132f, 62f, 20f, Color.WHITE, true)
        drawText(canvas, statementTitle, 132f, 87f, 12f, LIGHT_TEXT)
        drawText(canvas, "${context.getString(R.string.statement_account)}: ${account.accountMask}", 132f, 111f, 10f, LIGHT_TEXT)
        drawText(
            canvas,
            "${context.getString(R.string.statement_generated)} ${formatDateTime(createdAt, calendarSystem, locale)}",
            132f,
            132f,
            8.5f,
            LIGHT_TEXT
        )
    }

    private fun drawLogoTile(canvas: Canvas, logo: Bitmap?, x: Float, y: Float, width: Float, height: Float) {
        val tile = RectF(x, y, x + width, y + height)
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(tile, 14f, 14f, tilePaint)
        if (logo == null || logo.width <= 0 || logo.height <= 0) return

        val inset = 9f
        val scale = min((width - inset * 2) / logo.width, (height - inset * 2) / logo.height)
        val drawnWidth = logo.width * scale
        val drawnHeight = logo.height * scale
        val destination = RectF(
            x + (width - drawnWidth) / 2f,
            y + (height - drawnHeight) / 2f,
            x + (width + drawnWidth) / 2f,
            y + (height + drawnHeight) / 2f
        )
        canvas.drawBitmap(logo, null, destination, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawSummary(
        canvas: Canvas,
        context: Context,
        bankInfo: BankInfo,
        account: BankAccount,
        transactions: List<BankTransaction>
    ) {
        val internalTransferIds = FinancialInsights.internalTransferIds(transactions)
        val totalsTransactions = transactions.filter { it.id !in internalTransferIds }
        val creditTotal = totalsTransactions.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
        val debitTotal = totalsTransactions.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
        val cardTop = 169f
        val cardHeight = 77f
        val gap = 10f
        val cardWidth = (RIGHT - LEFT - gap * 2f) / 3f
        val brand = parseColor(bankInfo.brandColorHex, NAVY)
        val summaries = listOf(
            context.getString(R.string.statement_current_balance) to "ETB ${CurrencyUtils.formatAmount(account.balance)}",
            context.getString(R.string.statement_total_credits) to "ETB ${CurrencyUtils.formatAmount(creditTotal)}",
            context.getString(R.string.statement_total_debits) to "ETB ${CurrencyUtils.formatAmount(debitTotal)}"
        )

        summaries.forEachIndexed { index, (label, value) ->
            val left = LEFT + index * (cardWidth + gap)
            val rect = RectF(left, cardTop, left + cardWidth, cardTop + cardHeight)
            canvas.drawRoundRect(rect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_BACKGROUND })
            canvas.drawRoundRect(
                rect,
                12f,
                12f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = brand.copyAlpha(48)
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
            )
            drawText(canvas, fitText(label, cardWidth - 18f, 8.5f), left + 9f, cardTop + 22f, 8.5f, MUTED)
            drawText(
                canvas,
                fitText(value, cardWidth - 18f, 12f, bold = true),
                left + 9f,
                cardTop + 51f,
                12f,
                NAVY,
                true
            )
        }
    }

    private fun drawPeriod(
        canvas: Canvas,
        context: Context,
        transactions: List<BankTransaction>,
        calendarSystem: CalendarSystem,
        locale: Locale
    ) {
        val ordered = transactions.sortedBy { it.timestamp }
        val period = if (ordered.isEmpty()) {
            context.getString(R.string.statement_no_period)
        } else {
            context.getString(
                R.string.statement_period_range,
                DateUtils.formatLongDate(ordered.first().timestamp, calendarSystem, locale),
                DateUtils.formatLongDate(ordered.last().timestamp, calendarSystem, locale)
            )
        }
        drawText(
            canvas,
            "${context.getString(R.string.statement_period)}: $period",
            LEFT,
            274f,
            9f,
            MUTED
        )
        drawText(
            canvas,
            context.getString(R.string.statement_transaction_count, transactions.size),
            RIGHT,
            274f,
            9f,
            MUTED,
            align = Paint.Align.RIGHT
        )
    }

    private fun drawTableHeader(canvas: Canvas, context: Context, top: Float) {
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
        canvas.drawRoundRect(RectF(LEFT, top, RIGHT, top + TABLE_HEADER_HEIGHT), 7f, 7f, background)
        drawText(canvas, context.getString(R.string.statement_date), DATE_X, top + 19f, 8f, Color.WHITE, true)
        drawText(canvas, context.getString(R.string.statement_description), DESCRIPTION_X, top + 19f, 8f, Color.WHITE, true)
        drawText(canvas, context.getString(R.string.statement_type), TYPE_CENTER_X, top + 19f, 8f, Color.WHITE, true, Paint.Align.CENTER)
        drawText(canvas, context.getString(R.string.statement_amount_etb), AMOUNT_RIGHT_X, top + 19f, 8f, Color.WHITE, true, Paint.Align.RIGHT)
        drawText(canvas, context.getString(R.string.statement_balance_etb), BALANCE_RIGHT_X, top + 19f, 8f, Color.WHITE, true, Paint.Align.RIGHT)
    }

    private fun drawTransactionRow(
        canvas: Canvas,
        context: Context,
        transaction: BankTransaction,
        index: Int,
        top: Float,
        calendarSystem: CalendarSystem,
        locale: Locale
    ) {
        if (index % 2 == 1) {
            canvas.drawRect(LEFT, top, RIGHT, top + ROW_HEIGHT, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROW_ALT })
        }
        canvas.drawLine(LEFT, top + ROW_HEIGHT, RIGHT, top + ROW_HEIGHT, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DIVIDER
            strokeWidth = 0.65f
        })

        val isCredit = transaction.type == TransactionType.CREDIT
        val typeLabel = context.getString(if (isCredit) R.string.statement_credit else R.string.statement_debit)
        val typeColor = if (isCredit) CREDIT else DEBIT
        val description = transaction.description
            .ifBlank { transaction.smsBody }
            .replace('\n', ' ')
            .replace('\r', ' ')
        val counterparty = transaction.counterpartyName ?: transaction.counterpartyMask.orEmpty()

        drawText(
            canvas,
            DateUtils.formatShortDate(transaction.timestamp, calendarSystem, locale),
            DATE_X,
            top + 24f,
            8f,
            NAVY
        )
        drawText(canvas, fitText(description, DESCRIPTION_WIDTH, 8.5f), DESCRIPTION_X, top + 18f, 8.5f, NAVY, true)
        if (counterparty.isNotBlank()) {
            drawText(canvas, fitText(counterparty, DESCRIPTION_WIDTH, 7.5f), DESCRIPTION_X, top + 31f, 7.5f, MUTED)
        }
        drawText(canvas, typeLabel, TYPE_CENTER_X, top + 24f, 7.5f, typeColor, true, Paint.Align.CENTER)
        val sign = if (isCredit) "+" else "−"
        drawText(
            canvas,
            "$sign${CurrencyUtils.formatAmount(transaction.amount)}",
            AMOUNT_RIGHT_X,
            top + 24f,
            8.5f,
            typeColor,
            true,
            Paint.Align.RIGHT
        )
        val balance = transaction.runningBalance?.let { CurrencyUtils.formatAmount(it) } ?: "—"
        drawText(canvas, balance, BALANCE_RIGHT_X, top + 24f, 8f, NAVY, align = Paint.Align.RIGHT)
    }

    private fun drawFooter(canvas: Canvas, context: Context, pageNumber: Int) {
        canvas.drawLine(LEFT, 801f, RIGHT, 801f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DIVIDER
            strokeWidth = 0.7f
        })
        drawText(canvas, context.getString(R.string.statement_disclaimer), LEFT, 818f, 7f, MUTED)
        drawText(
            canvas,
            context.getString(R.string.statement_page_number, pageNumber),
            RIGHT,
            818f,
            7f,
            MUTED,
            align = Paint.Align.RIGHT
        )
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            textAlign = align
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(text, x, y, paint)
    }

    private fun fitText(text: String, maxWidth: Float, size: Float, bold: Boolean = false): String {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) end -= 1
        return text.substring(0, end).trimEnd() + ellipsis
    }

    private fun formatDateTime(
        timestamp: Long,
        calendarSystem: CalendarSystem,
        locale: Locale
    ): String = DateUtils.formatLongDateTime(timestamp, calendarSystem, locale)

    private fun parseColor(color: String, fallback: Int): Int = try {
        Color.parseColor(color)
    } catch (_: IllegalArgumentException) {
        fallback
    }

    private fun Int.copyAlpha(alpha: Int): Int = (this and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private const val TABLE_HEADER_HEIGHT = 26f
    private const val ROW_HEIGHT = 39f
    private const val DATE_X = LEFT + 8f
    private const val DESCRIPTION_X = LEFT + 92f
    private const val DESCRIPTION_WIDTH = 211f
    private const val TYPE_CENTER_X = LEFT + 331f
    private const val AMOUNT_RIGHT_X = LEFT + 437f
    private const val BALANCE_RIGHT_X = RIGHT - 8f

    private val NAVY = Color.rgb(22, 37, 64)
    private val LIGHT_TEXT = Color.rgb(224, 231, 241)
    private val MUTED = Color.rgb(105, 116, 132)
    private val CARD_BACKGROUND = Color.rgb(248, 250, 253)
    private val ROW_ALT = Color.rgb(246, 248, 251)
    private val DIVIDER = Color.rgb(225, 230, 237)
    private val CREDIT = Color.rgb(18, 132, 88)
    private val DEBIT = Color.rgb(197, 58, 70)
}
