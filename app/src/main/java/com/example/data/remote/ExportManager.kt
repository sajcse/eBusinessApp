package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.Contact
import com.example.data.model.ExpenseRecord
import com.example.data.model.PaymentRecord
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleRecord
import com.example.data.model.Shop
import com.example.domain.AppLanguage
import com.example.domain.MoneyUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Native Android PDF invoice, purchase order, and report generator + native PrintManager + RFC-4180 CSV exporter.
 */
object ExportManager {

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun saleDocumentHeading(sale: SaleRecord): String = when (sale.status.uppercase()) {
        "DRAFT" -> "SALES ORDER (DRAFT): ${sale.invoiceNumber}"
        "CONFIRMED", "PARTIAL_DELIVERED", "DELIVERED" -> "SALES ORDER: ${sale.invoiceNumber}"
        "RETURNED" -> "SALES RETURN: ${sale.invoiceNumber}"
        "CANCELLED" -> "SALES ORDER (CANCELLED): ${sale.invoiceNumber}"
        else -> "TAX INVOICE: ${sale.invoiceNumber}"
    }

    private fun purchaseDocumentHeading(purchase: PurchaseRecord): String = when (purchase.status.uppercase()) {
        "DRAFT" -> "PURCHASE ORDER (DRAFT): ${purchase.poNumber}"
        "CONFIRMED", "PARTIAL_RECEIVED", "RECEIVED" -> "PURCHASE ORDER: ${purchase.poNumber}"
        "RETURNED" -> "PURCHASE RETURN: ${purchase.poNumber}"
        "CANCELLED" -> "PURCHASE ORDER (CANCELLED): ${purchase.poNumber}"
        else -> "PURCHASE BILL: ${purchase.poNumber}"
    }

    private fun buildSalePdfFile(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage
    ): File {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginLeft = 40f
        val marginRight = 555f
        val maxY = 760f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 10.5f
            isAntiAlias = true
        }
        val rightBodyPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightHeaderPaint = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val bannerBgPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            isAntiAlias = true
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 48f

        fun drawFooter() {
            canvas.drawLine(marginLeft, 804f, marginRight, 804f, linePaint)
            canvas.drawText(
                "Thank you for shopping at ${shop.shopName} • ${sale.invoiceNumber} • Page $pageNum",
                marginLeft,
                820f,
                footerPaint
            )
        }

        fun drawTableHeader() {
            canvas.drawRect(marginLeft, y - 13f, marginRight, y + 7f, bannerBgPaint)
            canvas.drawText("Item", marginLeft + 4f, y, headerPaint)
            canvas.drawText("Qty", 315f, y, rightHeaderPaint)
            canvas.drawText("Rate", 430f, y, rightHeaderPaint)
            canvas.drawText("Total", marginRight - 4f, y, rightHeaderPaint)
            y += 14f
            canvas.drawLine(marginLeft, y - 4f, marginRight, y - 4f, linePaint)
            y += 14f
        }

        fun ensureSpace(needed: Float, redrawHeader: Boolean = false) {
            if (y + needed > maxY) {
                drawFooter()
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
                if (redrawHeader) drawTableHeader()
            }
        }

        // Shop header
        canvas.drawText(shop.shopName, marginLeft, y, titlePaint)
        y += 18f
        val shopMeta = listOf(shop.address, shop.phone).filter { it.isNotBlank() }.joinToString(" | ")
        if (shopMeta.isNotBlank()) {
            canvas.drawText(shopMeta, marginLeft, y, bodyPaint)
            y += 22f
        } else {
            y += 8f
        }

        canvas.drawText(saleDocumentHeading(sale), marginLeft, y, headerPaint)
        canvas.drawText("Date: ${MoneyUtils.formatDateTime(sale.dateEpochMs)}", marginRight, y, rightBodyPaint)
        y += 18f
        canvas.drawText("Sale Type: ${sale.saleTypeLabel()} | Ref: ${sale.effectiveReference()}", marginLeft, y, bodyPaint)
        canvas.drawText("Location: ${sale.locationName.ifBlank { "Main Warehouse" }}", marginRight, y, rightBodyPaint)
        y += 18f
        canvas.drawText("Customer: ${sale.customerName}", marginLeft, y, bodyPaint)
        canvas.drawText("Status: ${sale.status.replace("_", " ")} (${sale.paymentMethod})", marginRight, y, rightBodyPaint)
        y += 16f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 22f

        drawTableHeader()

        for (line in sale.lines) {
            ensureSpace(22f, redrawHeader = true)
            canvas.drawText(line.productName.take(40), marginLeft + 4f, y, bodyPaint)
            canvas.drawText(line.quantity.toString(), 315f, y, rightBodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.unitPricePaisa, language), 430f, y, rightBodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.lineTotalPaisa, language), marginRight - 4f, y, rightBodyPaint)
            y += 18f
        }

        ensureSpace(135f)
        y += 6f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 20f

        fun drawSummaryRow(label: String, value: Long, bold: Boolean = false) {
            val lPaint = if (bold) headerPaint else bodyPaint
            val rPaint = if (bold) rightHeaderPaint else rightBodyPaint
            canvas.drawText(label, 345f, y, lPaint)
            canvas.drawText(MoneyUtils.formatBdt(value, language), marginRight - 4f, y, rPaint)
            y += 18f
        }

        drawSummaryRow("Subtotal:", sale.subtotalPaisa)
        if (sale.discountPaisa > 0L) drawSummaryRow("Discount:", -sale.discountPaisa)
        if (sale.vatPaisa > 0L) drawSummaryRow("VAT:", sale.vatPaisa)
        drawSummaryRow("Grand Total:", sale.totalPaisa, bold = true)
        drawSummaryRow("Paid:", sale.paidPaisa)
        drawSummaryRow("Due Balance:", sale.duePaisa, bold = sale.duePaisa > 0L)

        if (sale.note.isNotBlank()) {
            y += 10f
            canvas.drawText("Note: ${sale.note.take(90)}", marginLeft, y, bodyPaint)
        }

        drawFooter()
        pdf.finishPage(page)

        val safeName = sale.invoiceNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Sale_${safeName}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    private fun buildPurchasePdfFile(
        context: Context,
        shop: Shop,
        purchase: PurchaseRecord,
        language: AppLanguage
    ): File {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginLeft = 40f
        val marginRight = 555f
        val maxY = 760f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 10.5f
            isAntiAlias = true
        }
        val rightBodyPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightHeaderPaint = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val bannerBgPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            isAntiAlias = true
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 48f

        fun drawFooter() {
            canvas.drawLine(marginLeft, 804f, marginRight, 804f, linePaint)
            canvas.drawText(
                "${shop.shopName} • ${purchase.poNumber} • Page $pageNum",
                marginLeft,
                820f,
                footerPaint
            )
        }

        fun drawTableHeader() {
            canvas.drawRect(marginLeft, y - 13f, marginRight, y + 7f, bannerBgPaint)
            canvas.drawText("Item", marginLeft + 4f, y, headerPaint)
            canvas.drawText("Ord", 295f, y, rightHeaderPaint)
            canvas.drawText("Recvd", 350f, y, rightHeaderPaint)
            canvas.drawText("Rate", 445f, y, rightHeaderPaint)
            canvas.drawText("Total", marginRight - 4f, y, rightHeaderPaint)
            y += 14f
            canvas.drawLine(marginLeft, y - 4f, marginRight, y - 4f, linePaint)
            y += 14f
        }

        fun ensureSpace(needed: Float, redrawHeader: Boolean = false) {
            if (y + needed > maxY) {
                drawFooter()
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
                if (redrawHeader) drawTableHeader()
            }
        }

        canvas.drawText(shop.shopName, marginLeft, y, titlePaint)
        y += 18f
        val shopMeta = listOf(shop.address, shop.phone).filter { it.isNotBlank() }.joinToString(" | ")
        if (shopMeta.isNotBlank()) {
            canvas.drawText(shopMeta, marginLeft, y, bodyPaint)
            y += 22f
        } else {
            y += 8f
        }

        canvas.drawText(purchaseDocumentHeading(purchase), marginLeft, y, headerPaint)
        canvas.drawText("Date: ${MoneyUtils.formatDateTime(purchase.dateEpochMs)}", marginRight, y, rightBodyPaint)
        y += 18f
        canvas.drawText("Vendor: ${purchase.vendorName.ifBlank { "Vendor" }}", marginLeft, y, bodyPaint)
        canvas.drawText("Location: ${purchase.locationName.ifBlank { "Main Warehouse" }}", marginRight, y, rightBodyPaint)
        y += 18f
        canvas.drawText("Status: ${purchase.status.replace("_", " ")}", marginLeft, y, bodyPaint)
        canvas.drawText("Items: ${purchase.lines.size}", marginRight, y, rightBodyPaint)
        y += 16f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 22f

        drawTableHeader()

        for (line in purchase.lines) {
            ensureSpace(22f, redrawHeader = true)
            canvas.drawText(line.productName.take(36), marginLeft + 4f, y, bodyPaint)
            canvas.drawText(line.orderedQty.toString(), 295f, y, rightBodyPaint)
            canvas.drawText(line.receivedQty.toString(), 350f, y, rightBodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.unitPricePaisa, language), 445f, y, rightBodyPaint)
            canvas.drawText(MoneyUtils.formatBdt(line.lineTotalPaisa, language), marginRight - 4f, y, rightBodyPaint)
            y += 18f
        }

        ensureSpace(125f)
        y += 6f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 20f

        fun drawSummaryRow(label: String, value: Long, bold: Boolean = false) {
            val lPaint = if (bold) headerPaint else bodyPaint
            val rPaint = if (bold) rightHeaderPaint else rightBodyPaint
            canvas.drawText(label, 345f, y, lPaint)
            canvas.drawText(MoneyUtils.formatBdt(value, language), marginRight - 4f, y, rPaint)
            y += 18f
        }

        drawSummaryRow("Subtotal:", purchase.subtotalPaisa)
        if (purchase.vatPaisa > 0L) drawSummaryRow("VAT:", purchase.vatPaisa)
        drawSummaryRow("Grand Total:", purchase.totalPaisa, bold = true)
        drawSummaryRow("Paid:", purchase.paidPaisa)
        drawSummaryRow("Due Balance:", purchase.duePaisa, bold = purchase.duePaisa > 0L)

        if (purchase.note.isNotBlank()) {
            y += 10f
            canvas.drawText("Note: ${purchase.note.take(90)}", marginLeft, y, bodyPaint)
        }

        drawFooter()
        pdf.finishPage(page)

        val safeName = purchase.poNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Purchase_${safeName}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun exportInvoicePdfAndShare(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = buildSalePdfFile(context, shop, sale, language)
        shareFile(context, outFile, "application/pdf", "Share ${sale.invoiceNumber} (PDF)")
        outFile
    }

    suspend fun exportInvoicePdfAndShareAsync(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildSalePdfFile(context, shop, sale, language)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share ${sale.invoiceNumber} (PDF)")
        }
        outFile
    }

    fun printSalePdf(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = buildSalePdfFile(context, shop, sale, language)
        printPdfFile(context, outFile, "${shop.shopName} - ${sale.invoiceNumber}")
        outFile
    }

    suspend fun printSalePdfAsync(
        context: Context,
        shop: Shop,
        sale: SaleRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildSalePdfFile(context, shop, sale, language)
        }
        withContext(Dispatchers.Main) {
            printPdfFile(context, outFile, "${shop.shopName} - ${sale.invoiceNumber}")
        }
        outFile
    }

    fun exportPurchasePdfAndShare(
        context: Context,
        shop: Shop,
        purchase: PurchaseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = buildPurchasePdfFile(context, shop, purchase, language)
        shareFile(context, outFile, "application/pdf", "Share ${purchase.poNumber} (PDF)")
        outFile
    }

    suspend fun exportPurchasePdfAndShareAsync(
        context: Context,
        shop: Shop,
        purchase: PurchaseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildPurchasePdfFile(context, shop, purchase, language)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share ${purchase.poNumber} (PDF)")
        }
        outFile
    }

    fun printPurchasePdf(
        context: Context,
        shop: Shop,
        purchase: PurchaseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = buildPurchasePdfFile(context, shop, purchase, language)
        printPdfFile(context, outFile, "${shop.shopName} - ${purchase.poNumber}")
        outFile
    }

    suspend fun printPurchasePdfAsync(
        context: Context,
        shop: Shop,
        purchase: PurchaseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildPurchasePdfFile(context, shop, purchase, language)
        }
        withContext(Dispatchers.Main) {
            printPdfFile(context, outFile, "${shop.shopName} - ${purchase.poNumber}")
        }
        outFile
    }

    private fun buildExpensePdfFile(
        context: Context,
        shop: Shop,
        expense: ExpenseRecord,
        language: AppLanguage = AppLanguage.EN
    ): File {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginLeft = 40f
        val marginRight = 555f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            isAntiAlias = true
        }
        val rightBodyPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightHeaderPaint = Paint(headerPaint).apply {
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val bannerBgPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            isAntiAlias = true
        }

        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = 48f

        canvas.drawText(shop.shopName, marginLeft, y, titlePaint)
        y += 18f
        val shopMeta = listOf(shop.address, shop.phone).filter { it.isNotBlank() }.joinToString(" | ")
        if (shopMeta.isNotBlank()) {
            canvas.drawText(shopMeta, marginLeft, y, bodyPaint)
            y += 24f
        } else {
            y += 10f
        }

        val heading = "EXPENSE VOUCHER (${expense.status.replace("_", " ")}): ${expense.expenseNumber}"
        canvas.drawText(heading, marginLeft, y, headerPaint)
        canvas.drawText("Date: ${MoneyUtils.formatDateTime(expense.dateEpochMs)}", marginRight, y, rightBodyPaint)
        y += 16f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 24f

        canvas.drawRect(marginLeft, y - 14f, marginRight, y + 8f, bannerBgPaint)
        canvas.drawText("Voucher Details", marginLeft + 8f, y, headerPaint)
        y += 26f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, marginLeft + 8f, y, if (bold) headerPaint else bodyPaint)
            canvas.drawText(value, marginRight - 8f, y, if (bold) rightHeaderPaint else rightBodyPaint)
            y += 22f
        }

        val resolvedMethodLabel = when (expense.paymentMethod.uppercase()) {
            "UNPAID" -> "Unpaid / Accrued"
            "SPLIT" -> "Split Payment"
            "" -> "Cash"
            else -> shop.resolvePaymentMethod(expense.paymentMethod).label
        }
        val paidPaisa = expense.effectivePaidPaisa()
        val duePaisa = expense.effectiveDuePaisa()

        drawRow("Expense Number:", expense.expenseNumber)
        drawRow("Category:", expense.category)
        drawRow("Status:", expense.status.replace("_", " "))
        drawRow("Payment Method:", resolvedMethodLabel)
        if (expense.receiptRef.isNotBlank()) {
            drawRow("Receipt Reference:", expense.receiptRef)
        }
        drawRow("Description:", expense.description.ifBlank { "—" })

        y += 6f
        canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
        y += 24f
        drawRow("Total Amount:", MoneyUtils.formatBdt(expense.amountPaisa, language), bold = true)
        drawRow("Paid Amount:", MoneyUtils.formatBdt(paidPaisa, language))
        if (duePaisa > 0L) {
            drawRow("Remaining Due:", MoneyUtils.formatBdt(duePaisa, language), bold = true)
        }

        canvas.drawLine(marginLeft, 804f, marginRight, 804f, linePaint)
        canvas.drawText(
            "${shop.shopName} • Expense Voucher ${expense.expenseNumber}",
            marginLeft,
            820f,
            footerPaint
        )

        pdf.finishPage(page)
        val safeName = expense.expenseNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Expense_${safeName}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun exportExpensePdfAndShare(
        context: Context,
        shop: Shop,
        expense: ExpenseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = buildExpensePdfFile(context, shop, expense, language)
        shareFile(context, outFile, "application/pdf", "Share Expense ${expense.expenseNumber} (PDF)")
        outFile
    }

    suspend fun exportExpensePdfAndShareAsync(
        context: Context,
        shop: Shop,
        expense: ExpenseRecord,
        language: AppLanguage = AppLanguage.EN
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildExpensePdfFile(context, shop, expense, language)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share Expense ${expense.expenseNumber} (PDF)")
        }
        outFile
    }

    private fun buildReportPdfFile(
        context: Context,
        shopName: String,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        filterSummary: String = "",
        summaryMetrics: List<Pair<String, String>> = emptyList(),
        columnWeights: List<Float>? = null,
        landscape: Boolean = false
    ): File {
        val pdf = PdfDocument()
        val pageWidth = if (landscape) 842 else 595
        val pageHeight = if (landscape) 595 else 842
        val marginLeft = 32f
        val marginRight = pageWidth - 32f
        val usableWidth = marginRight - marginLeft
        val maxY = pageHeight - 44f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            isAntiAlias = true
        }
        val metricLabelPaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 8.5f
            isAntiAlias = true
        }
        val metricValuePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 8.8f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        val zebraBgPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val summaryBgPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
            isAntiAlias = true
        }

        val colCount = maxOf(1, headers.size)
        val normalizedWeights = if (columnWeights != null && columnWeights.size == colCount) {
            val totalW = columnWeights.sum().coerceAtLeast(1f)
            columnWeights.map { it / totalW }
        } else {
            List(colCount) { 1f / colCount }
        }
        val colWidths = normalizedWeights.map { it * usableWidth }
        val colStarts = buildList {
            var cursor = marginLeft
            colWidths.forEach { w ->
                add(cursor)
                cursor += w
            }
        }

        fun fitText(text: String, maxWidthPx: Float, paint: Paint): String {
            if (text.isEmpty()) return ""
            val allowed = (maxWidthPx - 6f).coerceAtLeast(16f)
            if (paint.measureText(text) <= allowed) return text
            val ellipsis = "…"
            val count = paint.breakText(text, true, (allowed - paint.measureText(ellipsis)).coerceAtLeast(4f), null)
            return if (count > 0) text.take(count) + ellipsis else text.take(1)
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 38f

        fun drawFooter() {
            val footerY = pageHeight - 24f
            canvas.drawLine(marginLeft, footerY - 12f, marginRight, footerY - 12f, linePaint)
            canvas.drawText(
                "$shopName — $reportTitle (${rows.size} records) • Page $pageNum",
                marginLeft,
                footerY,
                footerPaint
            )
        }

        fun drawTableHeader() {
            canvas.drawRect(marginLeft, y - 12f, marginRight, y + 6f, headerBgPaint)
            headers.forEachIndexed { idx, h ->
                canvas.drawText(fitText(h, colWidths[idx], headerPaint), colStarts[idx] + 3f, y, headerPaint)
            }
            y += 10f
            canvas.drawLine(marginLeft, y - 4f, marginRight, y - 4f, linePaint)
            y += 13f
        }

        fun startNextPage() {
            drawFooter()
            pdf.finishPage(page)
            pageNum += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = 38f
            canvas.drawText("$shopName — $reportTitle (cont.)", marginLeft, y, subtitlePaint)
            y += 18f
            drawTableHeader()
        }

        // Report Title Block
        canvas.drawText(shopName, marginLeft, y, titlePaint)
        y += 17f
        canvas.drawText("$reportTitle • Generated ${MoneyUtils.formatDateTime(System.currentTimeMillis())}", marginLeft, y, subtitlePaint)
        y += 14f
        if (filterSummary.isNotBlank()) {
            canvas.drawText(fitText("Filters: $filterSummary", usableWidth, subtitlePaint), marginLeft, y, subtitlePaint)
            y += 14f
        }

        // Optional Summary KPI Banner
        if (summaryMetrics.isNotEmpty()) {
            y += 2f
            canvas.drawRect(marginLeft, y - 10f, marginRight, y + 22f, summaryBgPaint)
            val metricW = usableWidth / summaryMetrics.size
            summaryMetrics.forEachIndexed { idx, (label, value) ->
                val x = marginLeft + idx * metricW + 8f
                canvas.drawText(fitText(label, metricW - 10f, metricLabelPaint), x, y + 1f, metricLabelPaint)
                canvas.drawText(fitText(value, metricW - 10f, metricValuePaint), x, y + 15f, metricValuePaint)
            }
            y += 34f
        } else {
            canvas.drawLine(marginLeft, y, marginRight, y, linePaint)
            y += 14f
        }

        drawTableHeader()

        if (rows.isEmpty()) {
            canvas.drawText("No records match the applied filters.", marginLeft + 4f, y, bodyPaint)
        } else {
            rows.forEachIndexed { rowIdx, row ->
                if (y > maxY) startNextPage()
                if (rowIdx % 2 == 1) {
                    canvas.drawRect(marginLeft, y - 11f, marginRight, y + 4f, zebraBgPaint)
                }
                row.forEachIndexed { idx, cell ->
                    if (idx < colCount) {
                        canvas.drawText(fitText(cell, colWidths[idx], bodyPaint), colStarts[idx] + 3f, y, bodyPaint)
                    }
                }
                y += 15.5f
            }
        }

        drawFooter()
        pdf.finishPage(page)

        val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "${safeTitle}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun exportReportPdfAndShare(
        context: Context,
        shopName: String,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        filterSummary: String = "",
        summaryMetrics: List<Pair<String, String>> = emptyList(),
        columnWeights: List<Float>? = null,
        landscape: Boolean = false
    ): Result<File> = runCatching {
        val outFile = buildReportPdfFile(
            context, shopName, reportTitle, headers, rows, filterSummary, summaryMetrics, columnWeights, landscape
        )
        shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        outFile
    }

    suspend fun exportReportPdfAndShareAsync(
        context: Context,
        shopName: String,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        filterSummary: String = "",
        summaryMetrics: List<Pair<String, String>> = emptyList(),
        columnWeights: List<Float>? = null,
        landscape: Boolean = false
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildReportPdfFile(
                context, shopName, reportTitle, headers, rows, filterSummary, summaryMetrics, columnWeights, landscape
            )
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        }
        outFile
    }

    private fun buildFinancialStatementsPdfFile(
        context: Context,
        shop: Shop,
        reportTitle: String,
        sections: List<Pair<String, List<Pair<String, String>>>>
    ): File {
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
        return outFile
    }

    fun exportFinancialStatementsPdfAndShare(
        context: Context,
        shop: Shop,
        reportTitle: String,
        sections: List<Pair<String, List<Pair<String, String>>>>
    ): Result<File> = runCatching {
        val outFile = buildFinancialStatementsPdfFile(context, shop, reportTitle, sections)
        shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        outFile
    }

    suspend fun exportFinancialStatementsPdfAndShareAsync(
        context: Context,
        shop: Shop,
        reportTitle: String,
        sections: List<Pair<String, List<Pair<String, String>>>>
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildFinancialStatementsPdfFile(context, shop, reportTitle, sections)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share $reportTitle (PDF)")
        }
        outFile
    }

    private fun buildContactStatementPdfFile(
        context: Context,
        shop: Shop,
        contact: Contact,
        sales: List<SaleRecord>,
        purchases: List<PurchaseRecord>,
        payments: List<PaymentRecord>,
        language: AppLanguage
    ): Pair<String, File> {
        val isVendor = contact.contactType == "VENDOR"
        val roleTitle = if (isVendor) "VENDOR STATEMENT" else "CUSTOMER STATEMENT"
        val relatedOrders: List<List<String>> = if (isVendor) {
            purchases.filter { it.vendorId == contact.id }
                .sortedByDescending { it.dateEpochMs }
                .map { po ->
                    listOf(
                        po.poNumber,
                        MoneyUtils.formatDateTime(po.dateEpochMs),
                        po.status.replace("_", " "),
                        MoneyUtils.formatBdt(po.totalPaisa, language, false),
                        MoneyUtils.formatBdt(po.paidPaisa, language, false),
                        MoneyUtils.formatBdt(po.duePaisa, language, false)
                    )
                }
        } else {
            sales.filter { it.customerId == contact.id }
                .sortedByDescending { it.dateEpochMs }
                .map { sale ->
                    listOf(
                        sale.invoiceNumber,
                        MoneyUtils.formatDateTime(sale.dateEpochMs),
                        sale.status.replace("_", " "),
                        MoneyUtils.formatBdt(sale.totalPaisa, language, false),
                        MoneyUtils.formatBdt(sale.paidPaisa, language, false),
                        MoneyUtils.formatBdt(sale.duePaisa, language, false)
                    )
                }
        }
        val relatedPayments = payments.filter { it.contactId == contact.id }
            .sortedByDescending { it.dateEpochMs }

        val totalVolumePaisa = if (isVendor) {
            purchases.filter { it.vendorId == contact.id }.sumOf { it.totalPaisa }
        } else {
            sales.filter { it.customerId == contact.id }.sumOf { it.totalPaisa }
        }
        val totalPaymentsPaisa = relatedPayments.sumOf { it.amountPaisa }

        val youWillGetPaisa = if (isVendor) {
            if (contact.currentDuePaisa < 0L) -contact.currentDuePaisa else 0L
        } else {
            if (contact.currentDuePaisa > 0L) contact.currentDuePaisa else 0L
        }
        val theyWillGetPaisa = if (isVendor) {
            if (contact.currentDuePaisa > 0L) contact.currentDuePaisa else 0L
        } else {
            if (contact.currentDuePaisa < 0L) -contact.currentDuePaisa else 0L
        }

        val sections = mutableListOf<Pair<String, List<Pair<String, String>>>>()
        sections += (if (isVendor) "Vendor Profile" else "Customer Profile") to listOf(
            "Name" to contact.name,
            "Mobile" to contact.mobile.ifBlank { "—" },
            "Email" to contact.email.ifBlank { "—" },
            "Address" to contact.address.ifBlank { "—" },
            "Credit Limit" to MoneyUtils.formatBdt(contact.creditLimitPaisa, language),
            "Opening Balance" to MoneyUtils.formatBdt(contact.openingBalancePaisa, language),
            "You Will Get (Receivable)" to MoneyUtils.formatBdt(youWillGetPaisa, language),
            "They Will Get (Payable)" to MoneyUtils.formatBdt(theyWillGetPaisa, language)
        )
        sections += (if (isVendor) "Purchase Summary & Orders (${relatedOrders.size})" else "Sales Summary & Invoices (${relatedOrders.size})") to buildList {
            if (relatedOrders.isEmpty()) {
                add("No transactions recorded" to "—")
            } else {
                relatedOrders.forEach { row ->
                    add("${row[0]} • ${row[1]} (${row[2]})" to "Total ${row[3]} | Due ${row[5]}")
                }
            }
            add((if (isVendor) "Total Purchases" else "Total Sales") to MoneyUtils.formatBdt(totalVolumePaisa, language))
        }
        sections += "Payment History (${relatedPayments.size})" to buildList {
            if (relatedPayments.isEmpty()) {
                add("No payments recorded" to "—")
            } else {
                relatedPayments.forEach { p ->
                    add("${p.paymentNumber} • ${MoneyUtils.formatDateTime(p.dateEpochMs)} (${p.method})" to MoneyUtils.formatBdt(p.amountPaisa, language))
                }
            }
            add("Total Paid / Settled" to MoneyUtils.formatBdt(totalPaymentsPaisa, language))
        }
        sections += "Closing Balance" to listOf(
            "Status" to if (contact.currentDuePaisa > 0L) "OUTSTANDING DUE" else "SETTLED",
            "Current Balance Due" to MoneyUtils.formatBdt(contact.currentDuePaisa, language)
        )

        val title = "$roleTitle — ${contact.name}"
        val outFile = buildFinancialStatementsPdfFile(
            context = context,
            shop = shop,
            reportTitle = title,
            sections = sections
        )
        return title to outFile
    }

    fun exportContactStatementPdfAndShare(
        context: Context,
        shop: Shop,
        contact: Contact,
        sales: List<SaleRecord>,
        purchases: List<PurchaseRecord>,
        payments: List<PaymentRecord>,
        language: AppLanguage
    ): Result<File> = runCatching {
        val (title, outFile) = buildContactStatementPdfFile(context, shop, contact, sales, purchases, payments, language)
        shareFile(context, outFile, "application/pdf", "Share $title (PDF)")
        outFile
    }

    suspend fun exportContactStatementPdfAndShareAsync(
        context: Context,
        shop: Shop,
        contact: Contact,
        sales: List<SaleRecord>,
        purchases: List<PurchaseRecord>,
        payments: List<PaymentRecord>,
        language: AppLanguage
    ): Result<File> = runCatching {
        val (title, outFile) = withContext(Dispatchers.IO) {
            buildContactStatementPdfFile(context, shop, contact, sales, purchases, payments, language)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/pdf", "Share $title (PDF)")
        }
        outFile
    }

    private fun buildCsvFile(
        context: Context,
        fileNamePrefix: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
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
        return outFile
    }

    fun exportCsvAndShare(
        context: Context,
        fileNamePrefix: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<File> = runCatching {
        val outFile = buildCsvFile(context, fileNamePrefix, headers, rows)
        shareFile(context, outFile, "text/csv", "Share $fileNamePrefix (CSV)")
        outFile
    }

    suspend fun exportCsvAndShareAsync(
        context: Context,
        fileNamePrefix: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            buildCsvFile(context, fileNamePrefix, headers, rows)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "text/csv", "Share $fileNamePrefix (CSV)")
        }
        outFile
    }

    private fun buildJsonBackupFile(
        context: Context,
        shopName: String,
        jsonContent: String
    ): File {
        val safeName = shopName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir(context), "Backup_${safeName}.json")
        outFile.writeText(jsonContent, Charsets.UTF_8)
        return outFile
    }

    fun exportJsonBackupAndShare(
        context: Context,
        shopName: String,
        jsonContent: String
    ): Result<File> = runCatching {
        val outFile = buildJsonBackupFile(context, shopName, jsonContent)
        shareFile(context, outFile, "application/json", "Share Shop Backup JSON")
        outFile
    }

    suspend fun exportJsonBackupAndShareAsync(
        context: Context,
        shopName: String,
        jsonProvider: () -> String
    ): Result<File> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            val json = jsonProvider()
            buildJsonBackupFile(context, shopName, json)
        }
        withContext(Dispatchers.Main) {
            shareFile(context, outFile, "application/json", "Share Shop Backup JSON")
        }
        outFile
    }

    private fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Android Print service unavailable on this device.")
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                val pfd = destination ?: run {
                    callback?.onWriteFailed("Print output stream unavailable.")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(pfd.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message ?: "Failed to write PDF.")
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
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
        try {
            context.startActivity(chooser)
        } catch (_: android.content.ActivityNotFoundException) {
            throw IllegalStateException("No compatible app found on this device to open or share this file.")
        }
    }
}
