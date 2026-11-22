package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.SaleRecord
import com.example.data.model.Shop
import com.example.domain.AppLanguage
import com.example.domain.MoneyUtils
import java.io.File
import java.io.FileOutputStream

/**
 * Native Android PDF invoice & report generator + RFC-4180 CSV exporter with FileProvider sharing.
 */
object ExportManager {

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportInvoicePdfAndShare(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        var y = 48f
        canvas.drawText(shop.shopName, 40f, y, titlePaint)
        y += 18f
        canvas.drawText("${shop.address} | ${shop.phone}", 40f, y, bodyPaint)
        y += 28f

        canvas.drawText("TAX INVOICE: ${sale.invoiceNumber}", 40f, y, headerPaint)
        canvas.drawText("Date: ${MoneyUtils.formatDateTime(sale.dateEpochMs)}", 350f, y, bodyPaint)
        y += 18f
        canvas.drawText("Sale Type: ${sale.saleTypeLabel()} | Ref: ${sale.effectiveReference()}", 40f, y, bodyPaint)
        canvas.drawText("Location: ${sale.locationName.ifBlank { "Main Store" }}", 350f, y, bodyPaint)
        y += 18f
        canvas.drawText("Customer: ${sale.customerName}", 40f, y, bodyPaint)
        canvas.drawText("Status: ${sale.status} (${sale.paymentMethod})", 350f, y, bodyPaint)
        y += 16f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 20f

        // Table Header
        canvas.drawText("Item", 40f, y, headerPaint)
        canvas.drawText("Qty", 290f, y, headerPaint)
        canvas.drawText("Rate", 345f, y, headerPaint)
        canvas.drawText("Total", 460f, y, headerPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        for (line in sale.lines) {
            if (y > 720f) break
            canvas.drawText(line.productName.take(36), 40f, y, bodyPaint)
            canvas.drawText(line.quantity.toString(), 290f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.unitPricePaisa, language), 345f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.lineTotalPaisa, language), 460f, y, bodyPaint)
            y += 18f
        }

        y += 8f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 22f

        fun drawSummaryRow(label: String, value: Long, bold: Boolean = false) {
            val paint = if (bold) headerPaint else bodyPaint
            canvas.drawText(label, 345f, y, paint)
            canvas.drawText(MoneyUtils.formatBdt(value, language), 460f, y, paint)
            y += 18f
        }

        drawSummaryRow("Subtotal:", sale.subtotalPaisa)
        if (sale.discountPaisa > 0L) drawSummaryRow("Discount:", -sale.discountPaisa)
        if (sale.vatPaisa > 0L) drawSummaryRow("VAT:", sale.vatPaisa)
        drawSummaryRow("Grand Total:", sale.totalPaisa, bold = true)
        drawSummaryRow("Paid:", sale.paidPaisa)
        drawSummaryRow("Due Balance:", sale.duePaisa, bold = sale.duePaisa > 0L)

        y += 24f
        canvas.drawText("Thank you for shopping at ${shop.shopName} — Powered by Smart Shop ERP", 40f, y, bodyPaint)

        pdf.finishPage(page)
        val safeName = sale.invoiceNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Invoice_${safeName}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, outFile, "application/pdf", "Share Invoice ${sale.invoiceNumber}")
        outFile
    }

    fun exportReportPdfAndShare(
        context: Context,
        shopName: String,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<File> = runCatching {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 9.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        var y = 44f
        canvas.drawText(shopName, 36f, y, titlePaint)
        y += 20f
        canvas.drawText("$reportTitle — Generated ${MoneyUtils.formatDateTime(System.currentTimeMillis())}", 36f, y, bodyPaint)
        y += 16f
        canvas.drawLine(36f, y, 560f, y, linePaint)
        y += 18f

        val colCount = maxOf(1, headers.size)
        val colWidth = 524f / colCount
        headers.forEachIndexed { idx, h ->
            canvas.drawText(h.take(20), 36f + idx * colWidth, y, headerPaint)
        }
        y += 10f
        canvas.drawLine(36f, y, 560f, y, linePaint)
        y += 16f

        for (row in rows.take(40)) {
            if (y > 800f) break
            row.forEachIndexed { idx, cell ->
                canvas.drawText(cell.take(22), 36f + idx * colWidth, y, bodyPaint)
            }
            y += 16f
        }

        pdf.finishPage(page)
        val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "${safeTitle}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        outFile
    }

    fun exportFinancialStatementsPdfAndShare(
        context: Context,
        shop: Shop,
        reportTitle: String,
        sections: List<Pair<String, List<Pair<String, String>>>>
    ): Result<File> = runCatching {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginLeft = 40f
        val marginRight = 555f
        val maxY = 790f

        val shopTitlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 10.5f
            isAntiAlias = true
        }
        val sectionTitlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val sectionBgPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val rowLabelPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            isAntiAlias = true
        }
        val rowLabelBoldPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val rowValuePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isAntiAlias = true
        }
        val rowValueBoldPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            isAntiAlias = true
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 46f

        fun drawPageFooter() {
            canvas.drawLine(marginLeft, 810f, marginRight, 810f, linePaint)
            canvas.drawText(
                "${shop.shopName} — $reportTitle • Page $pageNum",
                marginLeft,
                824f,
                footerPaint
            )
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > maxY) {
                drawPageFooter()
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 46f
            }
        }

        // Header
        canvas.drawText(shop.shopName, marginLeft, y, shopTitlePaint)
        y += 17f
        val contactLine = listOf(shop.address, shop.phone).filter { it.isNotBlank() }.joinToString(" | ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, marginLeft, y, subtitlePaint)
            y += 16f
        }
        canvas.drawText(
            "$reportTitle • Generated: ${MoneyUtils.formatDateTime(System.currentTimeMillis())}",
            marginLeft,
            y,
            subtitlePaint
        )
        y += 12f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 22f

        for ((sectionTitle, rows) in sections) {
            val estimatedHeight = 36f + rows.size * 22f + 16f
            ensureSpace(minOf(estimatedHeight, 160f))

            // Section Title Banner
            canvas.drawRect(marginLeft, y - 15f, marginRight, y + 9f, sectionBgPaint)
            canvas.drawText(sectionTitle, marginLeft + 8f, y + 1f, sectionTitlePaint)
            y += 24f

            rows.forEachIndexed { idx, (label, value) ->
                ensureSpace(24f)
                val isLast = idx == rows.lastIndex
                if (isLast) {
                    canvas.drawLine(marginLeft, y - 13f, marginRight, y - 13f, linePaint)
                }
                canvas.drawText(label, marginLeft + 6f, y, if (isLast) rowLabelBoldPaint else rowLabelPaint)
                canvas.drawText(value, marginRight - 6f, y, if (isLast) rowValueBoldPaint else rowValuePaint)
                y += 21f
            }
            y += 16f
        }

        drawPageFooter()
        pdf.finishPage(page)

        val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "${safeTitle}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        outFile
    }

    fun exportCsvAndShare(
        context: Context,
        fileNamePrefix: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<File> = runCatching {
        fun escapeCsv(cell: String): String {
            val escaped = cell.replace("\"", "\"\"")
            return if (escaped.contains(',') || escaped.contains('\n') || escaped.contains('"')) {
                "\"$escaped\""
            } else {
                escaped
            }
        }
        val sb = StringBuilder()
        sb.appendLine(headers.joinToString(",") { escapeCsv(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        val safeName = fileNamePrefix.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "${safeName}.csv")
        outFile.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, outFile, "text/csv", "Share $fileNamePrefix (CSV)")
        outFile
    }

    fun exportJsonBackupAndShare(
        context: Context,
        shopName: String,
        jsonContent: String
    ): Result<File> = runCatching {
        val safeName = shopName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Backup_${safeName}.json")
        outFile.writeText(jsonContent, Charsets.UTF_8)
        shareFile(context, outFile, "application/json", "Share Shop Backup JSON")
        outFile
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
