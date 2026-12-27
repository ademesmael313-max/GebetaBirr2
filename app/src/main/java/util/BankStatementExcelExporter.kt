package com.gebetabirr.ethiopia.util

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Color
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankCategory
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.BankInfo
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import java.io.IOException
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min

/** Writes a small standards-based XLSX workbook without an external spreadsheet dependency. */
object BankStatementExcelExporter {

    fun exportToUri(
        context: Context,
        uri: Uri,
        bankInfo: BankInfo,
        account: BankAccount,
        transactions: List<BankTransaction>,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ) {
        val logoBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, bankInfo.logoResId, logoBounds)
        val logoDimensions = fittedLogoDimensions(logoBounds.outWidth, logoBounds.outHeight)
        val logoBytes = context.resources.openRawResource(bankInfo.logoResId).use { it.readBytes() }
        val orderedTransactions = transactions.sortedBy { it.timestamp }
        val generatedAt = System.currentTimeMillis()
        val accentFillHex = lightenedBrandHex(bankInfo.brandColorHex)
        val period = if (orderedTransactions.isEmpty()) {
            context.getString(R.string.statement_no_period)
        } else {
            context.getString(
                R.string.statement_period_range,
                DateUtils.formatLongDate(orderedTransactions.first().timestamp, calendarSystem, locale),
                DateUtils.formatLongDate(orderedTransactions.last().timestamp, calendarSystem, locale)
            )
        }
        val internalTransferIds = FinancialInsights.internalTransferIds(orderedTransactions)
        val totalsTransactions = orderedTransactions.filter { it.id !in internalTransferIds }
        val creditTotal = totalsTransactions
            .filter { it.type == TransactionType.CREDIT }
            .sumOf { it.amount }
        val debitTotal = totalsTransactions
            .filter { it.type == TransactionType.DEBIT }
            .sumOf { it.amount }
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open the selected Excel destination")

        ZipOutputStream(output).use { zip ->
            zip.addXml("[Content_Types].xml", contentTypesXml())
            zip.addXml("_rels/.rels", packageRelationshipsXml())
            zip.addXml("xl/workbook.xml", workbookXml())
            zip.addXml("xl/_rels/workbook.xml.rels", workbookRelationshipsXml())
            zip.addXml("xl/styles.xml", stylesXml(accentFillHex))
            zip.addXml(
                "xl/worksheets/sheet1.xml",
                worksheetXml(
                    context,
                    bankInfo,
                    account,
                    orderedTransactions,
                    generatedAt,
                    period,
                    creditTotal,
                    debitTotal,
                    calendarSystem,
                    locale
                )
            )
            zip.addXml("xl/worksheets/_rels/sheet1.xml.rels", worksheetRelationshipsXml())
            zip.addXml("xl/drawings/drawing1.xml", drawingXml(logoDimensions.first, logoDimensions.second))
            zip.addXml("xl/drawings/_rels/drawing1.xml.rels", drawingRelationshipsXml())
            zip.putNextEntry(ZipEntry("xl/media/image1.png"))
            zip.write(logoBytes)
            zip.closeEntry()
        }
    }

    private fun worksheetXml(
        context: Context,
        bankInfo: BankInfo,
        account: BankAccount,
        transactions: List<BankTransaction>,
        generatedAt: Long,
        period: String,
        creditTotal: Double,
        debitTotal: Double,
        calendarSystem: CalendarSystem,
        locale: Locale
    ): String {
        val rows = mutableListOf<String>()
        val documentTitle = context.getString(
            if (bankInfo.category == BankCategory.BANK) R.string.bank_statement else R.string.wallet_statement
        )
        rows += row(1, listOf(inlineCell("B1", "$documentTitle — ${bankInfo.name}", 1)), height = 48)
        rows += row(
            2,
            listOf(
                inlineCell("A2", context.getString(R.string.statement_account), 2),
                inlineCell("B2", account.accountMask, 3)
            )
        )
        rows += row(
            3,
            listOf(
                inlineCell("A3", context.getString(R.string.statement_current_balance), 2),
                numberCell("B3", account.balance, 9)
            )
        )
        rows += row(
            4,
            listOf(
                inlineCell("A4", context.getString(R.string.statement_period), 2),
                inlineCell("B4", period, 3)
            )
        )
        rows += row(
            5,
            listOf(
                inlineCell("A5", context.getString(R.string.statement_generated), 2),
                inlineCell("B5", DateUtils.formatYearFirstDateTime(generatedAt, calendarSystem, locale), 3)
            )
        )
        rows += row(
            6,
            listOf(inlineCell("A6", context.getString(R.string.statement_disclaimer), 8)),
            height = 24
        )
        rows += row(
            7,
            listOf(
                inlineCell("A7", context.getString(R.string.statement_total_credits), 2),
                numberCell("B7", creditTotal, 6),
                inlineCell("C7", context.getString(R.string.statement_total_debits), 2),
                numberCell("D7", debitTotal, 7),
                inlineCell("E7", context.getString(R.string.statement_transaction_count_label), 2),
                numberCell("F7", transactions.size.toDouble(), 10)
            ),
            height = 24
        )
        rows += row(
            9,
            listOf(
                context.getString(R.string.statement_date),
                context.getString(R.string.statement_description),
                context.getString(R.string.statement_counterparty),
                context.getString(R.string.statement_type),
                context.getString(R.string.statement_amount_etb),
                context.getString(R.string.statement_balance_etb)
            ).mapIndexed { index, title -> inlineCell("${columnName(index + 1)}9", title, 5) },
            height = 30
        )

        if (transactions.isEmpty()) {
            rows += row(10, listOf(inlineCell("B10", context.getString(R.string.statement_no_transactions), 8)), height = 28)
        } else {
            transactions.forEachIndexed { index, transaction ->
                val rowNumber = index + 10
                val isCredit = transaction.type == TransactionType.CREDIT
                val type = context.getString(if (isCredit) R.string.statement_credit else R.string.statement_debit)
                val amountStyle = if (isCredit) 6 else 7
                val description = transaction.description.ifBlank { transaction.smsBody }
                val cells = listOf(
                    inlineCell(
                        "A$rowNumber",
                        DateUtils.formatYearFirstDateTime(transaction.timestamp, calendarSystem, locale),
                        0
                    ),
                    inlineCell("B$rowNumber", description, 11),
                    inlineCell("C$rowNumber", transaction.counterpartyName ?: transaction.counterpartyMask.orEmpty(), 11),
                    inlineCell("D$rowNumber", type, if (isCredit) 6 else 7),
                    numberCell("E$rowNumber", transaction.amount, amountStyle),
                    transaction.runningBalance?.let { numberCell("F$rowNumber", it, 4) }
                        ?: inlineCell("F$rowNumber", "", 0)
                )
                rows += row(rowNumber, cells, height = 42)
            }
        }

        val lastRow = maxOf(10, transactions.size + 9)
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <dimension ref="A1:F$lastRow"/>
  <sheetViews><sheetView workbookViewId="0"><pane ySplit="9" topLeftCell="A10" activePane="bottomLeft" state="frozen"/><selection pane="bottomLeft" activeCell="A10" sqref="A10"/></sheetView></sheetViews>
  <sheetFormatPr defaultRowHeight="19"/>
  <cols>
    <col min="1" max="1" width="23" customWidth="1"/>
    <col min="2" max="2" width="42" customWidth="1"/>
    <col min="3" max="3" width="25" customWidth="1"/>
    <col min="4" max="4" width="15" customWidth="1"/>
    <col min="5" max="6" width="20" customWidth="1"/>
  </cols>
  <sheetData>${rows.joinToString("")}</sheetData>
  <mergeCells count="1"><mergeCell ref="A6:F6"/></mergeCells>
  <autoFilter ref="A9:F$lastRow"/>
  <pageMargins left="0.25" right="0.25" top="0.5" bottom="0.5" header="0.2" footer="0.2"/>
  <pageSetup orientation="landscape" fitToWidth="1" fitToHeight="0"/>
  <drawing r:id="rId1"/>
</worksheet>"""
    }

    private fun row(number: Int, cells: List<String>, height: Int? = null): String {
        val heightAttribute = height?.let { " ht=\"$it\" customHeight=\"1\"" }.orEmpty()
        return "<row r=\"$number\"$heightAttribute>${cells.joinToString("")}</row>"
    }

    private fun inlineCell(reference: String, value: String, style: Int = 0): String =
        "<c r=\"$reference\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${value.escapeXml()}</t></is></c>"

    private fun numberCell(reference: String, value: Double, style: Int): String {
        val safeValue = if (value.isFinite()) BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() else "0"
        return "<c r=\"$reference\" s=\"$style\"><v>$safeValue</v></c>"
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="png" ContentType="image/png"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>
</Types>"""

    private fun packageRelationshipsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Statement" sheetId="1" r:id="rId1"/></sheets>
  <calcPr calcId="191029"/>
</workbook>"""

    private fun workbookRelationshipsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun worksheetRelationshipsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>"""

    private fun drawingRelationshipsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image1.png"/>
</Relationships>"""

    private fun drawingXml(widthEmu: Long, heightEmu: Long): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <xdr:oneCellAnchor>
    <xdr:from><xdr:col>0</xdr:col><xdr:colOff>65000</xdr:colOff><xdr:row>0</xdr:row><xdr:rowOff>45000</xdr:rowOff></xdr:from>
    <xdr:ext cx="$widthEmu" cy="$heightEmu"/>
    <xdr:pic>
      <xdr:nvPicPr><xdr:cNvPr id="1" name="Bank logo"/><xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr></xdr:nvPicPr>
      <xdr:blipFill><a:blip r:embed="rId1"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>
      <xdr:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$widthEmu" cy="$heightEmu"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></xdr:spPr>
    </xdr:pic>
    <xdr:clientData/>
  </xdr:oneCellAnchor>
</xdr:wsDr>"""

    private fun stylesXml(brandHex: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0.00&quot; ETB&quot;"/></numFmts>
  <fonts count="7">
    <font><sz val="11"/><name val="Calibri"/><family val="2"/></font>
    <font><b/><sz val="18"/><color rgb="FF162540"/><name val="Calibri"/><family val="2"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/><family val="2"/></font>
    <font><b/><sz val="10"/><color rgb="FF128458"/><name val="Calibri"/><family val="2"/></font>
    <font><b/><sz val="10"/><color rgb="FFC53A46"/><name val="Calibri"/><family val="2"/></font>
    <font><i/><sz val="9"/><color rgb="FF697484"/><name val="Calibri"/><family val="2"/></font>
    <font><b/><sz val="10"/><color rgb="FF162540"/><name val="Calibri"/><family val="2"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF162540"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF${brandHex}"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF6F8FB"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border><left/><right/><top/><bottom style="thin"><color rgb="FFE1E6ED"/></bottom><diagonal/></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="12">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="6" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="3" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1"/>
    <xf numFmtId="164" fontId="4" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="5" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment wrapText="1"/></xf>
    <xf numFmtId="164" fontId="6" fillId="3" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="6" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"><alignment vertical="top" wrapText="1"/></xf>
  </cellXfs>
  <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""

    private fun fittedLogoDimensions(pixelWidth: Int, pixelHeight: Int): Pair<Long, Long> {
        if (pixelWidth <= 0 || pixelHeight <= 0) return 1_050_000L to 650_000L
        val scale = min(1_050_000.0 / pixelWidth, 650_000.0 / pixelHeight)
        return Pair(
            (pixelWidth * scale).toLong().coerceAtLeast(1L),
            (pixelHeight * scale).toLong().coerceAtLeast(1L)
        )
    }

    private fun columnName(number: Int): String {
        var value = number
        val result = StringBuilder()
        while (value > 0) {
            val remainder = (value - 1) % 26
            result.insert(0, ('A'.code + remainder).toChar())
            value = (value - 1) / 26
        }
        return result.toString()
    }

    private fun lightenedBrandHex(value: String): String = try {
        val color = Color.parseColor(value)
        val red = (Color.red(color) * 0.14 + 255 * 0.86).toInt()
        val green = (Color.green(color) * 0.14 + 255 * 0.86).toInt()
        val blue = (Color.blue(color) * 0.14 + 255 * 0.86).toInt()
        "%06X".format(Locale.US, Color.rgb(red, green, blue) and 0x00FFFFFF)
    } catch (_: IllegalArgumentException) {
        "E8EEF8"
    }

    private fun String.escapeXml(): String = buildString(length) {
        this@escapeXml.forEach { character ->
            when (character) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (character == '\t' || character == '\n' || character == '\r' || character >= ' ') {
                    append(character)
                }
            }
        }
    }

    private fun ZipOutputStream.addXml(path: String, xml: String) {
        putNextEntry(ZipEntry(path))
        write(xml.toByteArray(StandardCharsets.UTF_8))
        closeEntry()
    }
}
