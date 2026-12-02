package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Product
import com.example.data.model.PurchaseLine
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleLine
import com.example.data.model.SaleRecord
import com.example.data.remote.ExportManager
import com.example.domain.AppLanguage
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.components.statusColorFor
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily

@Immutable
data class SalesProductDetailRow(
    val rowKey: String,
    val sale: SaleRecord,
    val line: SaleLine,
    val sku: String,
    val unit: String,
    val deliveredQty: Long,
    val costTotalPaisa: Long,
    val profitPaisa: Long
)

@Immutable
data class PurchaseProductDetailRow(
    val rowKey: String,
    val purchase: PurchaseRecord,
    val line: PurchaseLine,
    val sku: String,
    val unit: String,
    val pendingQty: Long
)

fun buildSalesProductDetailRows(
    sales: List<SaleRecord>,
    products: List<Product>,
    monthKeyFilter: String,
    updatedByFilter: String,
    productIdFilter: String,
    customerFilter: String
): List<SalesProductDetailRow> {
    val productsById = products.associateBy { it.id }
    val result = mutableListOf<SalesProductDetailRow>()
    sales
        .filter { sale ->
            InventoryReportEngine.matchesMonth(sale.dateEpochMs, monthKeyFilter) &&
                matchesUpdatedBy(sale.lastUpdatedBy, updatedByFilter) &&
                (customerFilter == "ALL" || sale.customerName.equals(customerFilter, ignoreCase = true))
        }
        .sortedByDescending { it.dateEpochMs }
        .forEach { sale ->
            sale.lines.forEachIndexed { idx, line ->
                val matchesProduct = productIdFilter == "ALL" ||
                    line.productId == productIdFilter ||
                    line.productName.equals(productIdFilter, ignoreCase = true)
                if (matchesProduct) {
                    val product = productsById[line.productId]
                    val costTotal = line.quantity * line.unitCostPaisa
                    result += SalesProductDetailRow(
                        rowKey = "${sale.id}_${idx}_${line.productId.ifBlank { line.productName }}",
                        sale = sale,
                        line = line,
                        sku = product?.sku.orEmpty(),
                        unit = product?.unit?.ifBlank { "pcs" } ?: "pcs",
                        deliveredQty = line.effectiveDeliveredQty(sale.delivered),
                        costTotalPaisa = costTotal,
                        profitPaisa = line.lineTotalPaisa - costTotal
                    )
                }
            }
        }
    return result
}

fun buildPurchaseProductDetailRows(
    purchases: List<PurchaseRecord>,
    products: List<Product>,
    monthKeyFilter: String,
    updatedByFilter: String,
    productIdFilter: String,
    vendorFilter: String
): List<PurchaseProductDetailRow> {
    val productsById = products.associateBy { it.id }
    val result = mutableListOf<PurchaseProductDetailRow>()
    purchases
        .filter { po ->
            InventoryReportEngine.matchesMonth(po.dateEpochMs, monthKeyFilter) &&
                matchesUpdatedBy(po.lastUpdatedBy, updatedByFilter) &&
                (vendorFilter == "ALL" || po.vendorName.equals(vendorFilter, ignoreCase = true))
        }
        .sortedByDescending { it.dateEpochMs }
        .forEach { po ->
            po.lines.forEachIndexed { idx, line ->
                val matchesProduct = productIdFilter == "ALL" ||
                    line.productId == productIdFilter ||
                    line.productName.equals(productIdFilter, ignoreCase = true)
                if (matchesProduct) {
                    val product = productsById[line.productId]
                    result += PurchaseProductDetailRow(
                        rowKey = "${po.id}_${idx}_${line.productId.ifBlank { line.productName }}",
                        purchase = po,
                        line = line,
                        sku = product?.sku.orEmpty(),
                        unit = product?.unit?.ifBlank { "pcs" } ?: "pcs",
                        pendingQty = maxOf(0L, line.orderedQty - line.receivedQty)
                    )
                }
            }
        }
    return result
}

fun LazyListScope.salesProductDetailReportItems(
    context: Context,
    state: ErpUiState,
    rows: List<SalesProductDetailRow>,
    productIdFilter: String,
    onProductChange: (String) -> Unit,
    customerFilter: String,
    onCustomerChange: (String) -> Unit,
    monthOptions: List<Pair<String, String>>,
    monthKeyFilter: String,
    onMonthChange: (String) -> Unit,
    onMonthReset: () -> Unit,
    updatedByOptions: List<Pair<String, String>>,
    updatedByFilter: String,
    onUpdatedByChange: (String) -> Unit,
    onUpdatedByReset: () -> Unit
) {
    val lang = state.language
    val hasActiveFilters = productIdFilter != "ALL" ||
        customerFilter != "ALL" ||
        monthKeyFilter != "ALL" ||
        updatedByFilter != "ALL"

    val selectedProductName = if (productIdFilter == "ALL") {
        "All"
    } else {
        state.products.firstOrNull { it.id == productIdFilter }?.name ?: "Product"
    }

    // All Filters on ONE Single Horizontal Line
    item(key = "sales_prod_detail_filters") {
        val productOptions = remember(state.products) {
            buildList {
                add("ALL" to "All Products")
                state.products.sortedBy { it.name.lowercase() }.forEach { p ->
                    add(p.id to if (p.sku.isNotBlank()) "${p.name} (${p.sku})" else p.name)
                }
            }
        }
        val customerOptions = remember(state.sales) {
            val names = state.sales
                .map { it.customerName.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sortedBy { it.lowercase() }
            listOf("ALL" to "All Customers") + names.map { it to it }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReportFilterDropdown(
                label = "Month",
                selectedValue = if (monthKeyFilter == "ALL") "All" else InventoryReportEngine.formatMonthLabel(monthKeyFilter),
                icon = Icons.Filled.CalendarMonth,
                options = monthOptions,
                selectedKey = monthKeyFilter,
                isActive = monthKeyFilter != "ALL",
                onSelect = onMonthChange,
                testTag = "sales_detail_month_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Product",
                selectedValue = selectedProductName,
                icon = Icons.Filled.Inventory2,
                options = productOptions,
                selectedKey = productIdFilter,
                isActive = productIdFilter != "ALL",
                onSelect = onProductChange,
                testTag = "sales_detail_product_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Customer",
                selectedValue = if (customerFilter == "ALL") "All" else customerFilter,
                icon = Icons.Filled.Groups,
                options = customerOptions,
                selectedKey = customerFilter,
                isActive = customerFilter != "ALL",
                onSelect = onCustomerChange,
                testTag = "sales_detail_customer_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Updated By",
                selectedValue = if (updatedByFilter == "ALL") "All" else updatedByFilter,
                icon = Icons.Filled.Person,
                options = updatedByOptions,
                selectedKey = updatedByFilter,
                isActive = updatedByFilter != "ALL",
                onSelect = onUpdatedByChange,
                testTag = "sales_detail_updated_by_filter",
                compact = true,
                inline = true
            )
        }
    }

    // Compact KPI Summary Strip
    item(key = "sales_prod_detail_kpis") {
        val (totalQtySold, totalSalesPaisa, totalProfitPaisa) = remember(rows) {
            Triple(
                rows.sumOf { it.line.quantity },
                rows.sumOf { it.line.lineTotalPaisa },
                rows.sumOf { it.profitPaisa }
            )
        }
        CompactKpiSummaryBar(
            metrics = listOf(
                Triple("Items", rows.size.toString(), CobaltBlue),
                Triple("Qty Sold", totalQtySold.toString(), IndigoAccent),
                Triple("Net Sales", MoneyUtils.formatBdt(totalSalesPaisa, lang, compact = true), EmeraldSuccess),
                Triple(
                    "Est. Profit",
                    MoneyUtils.formatBdt(totalProfitPaisa, lang, compact = true),
                    if (totalProfitPaisa >= 0L) EmeraldSuccess else CrimsonAlert
                )
            )
        )
    }

    // Export PDF & CSV + Reset Row
    item(key = "sales_prod_detail_exports") {
        val scope = rememberCoroutineScope()
        var isExporting by remember { mutableStateOf(false) }
        val (totalQtySold, totalSalesPaisa, totalProfitPaisa) = remember(rows) {
            Triple(
                rows.sumOf { it.line.quantity },
                rows.sumOf { it.line.lineTotalPaisa },
                rows.sumOf { it.profitPaisa }
            )
        }
        val headers = remember {
            listOf(
                "Invoice #", "Date", "Customer", "Product", "SKU",
                "Qty", "Deliv", "Unit Price", "Discount", "Line Total",
                "Est. Profit", "Status", "Updated By"
            )
        }
        val tableRows = remember(rows, lang) {
            rows.map { r ->
                listOf(
                    r.sale.invoiceNumber,
                    MoneyUtils.formatDateTime(r.sale.dateEpochMs),
                    r.sale.customerName,
                    r.line.productName,
                    r.sku.ifBlank { "—" },
                    "${r.line.quantity} ${r.unit}",
                    "${r.deliveredQty}",
                    MoneyUtils.formatBdt(r.line.unitPricePaisa, lang, false),
                    MoneyUtils.formatBdt(r.line.discountPaisa, lang, false),
                    MoneyUtils.formatBdt(r.line.lineTotalPaisa, lang, false),
                    MoneyUtils.formatBdt(r.profitPaisa, lang, false),
                    r.sale.status.replace("_", " "),
                    r.sale.lastUpdatedBy.ifBlank { "—" }
                )
            }
        }
        val filterSummary = remember(monthKeyFilter, productIdFilter, selectedProductName, customerFilter, updatedByFilter) {
            buildList {
                add("Month: ${InventoryReportEngine.formatMonthLabel(monthKeyFilter)}")
                if (productIdFilter != "ALL") add("Product: $selectedProductName")
                if (customerFilter != "ALL") add("Customer: $customerFilter")
                if (updatedByFilter != "ALL") add("Updated By: $updatedByFilter")
            }.joinToString(" • ")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportReportPdfAndShareAsync(
                                context = context,
                                shopName = state.activeShop.shopName,
                                reportTitle = "Sales Report (Product Details)",
                                headers = headers,
                                rows = tableRows,
                                filterSummary = filterSummary,
                                summaryMetrics = listOf(
                                    "Line Items" to rows.size.toString(),
                                    "Total Qty Sold" to totalQtySold.toString(),
                                    "Total Sales" to MoneyUtils.formatBdt(totalSalesPaisa, lang),
                                    "Est. Gross Profit" to MoneyUtils.formatBdt(totalProfitPaisa, lang)
                                ),
                                columnWeights = listOf(0.95f, 0.95f, 1.1f, 1.35f, 0.65f, 0.6f, 0.5f, 0.8f, 0.7f, 0.85f, 0.8f, 0.75f, 0.85f),
                                landscape = true
                            ).onFailure { err ->
                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = rows.isNotEmpty() && !isExporting,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_sales_product_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export PDF", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = {
                    if (isExporting) return@OutlinedButton
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportCsvAndShareAsync(context, "Sales_Product_Details_Report", headers, tableRows).onFailure { err ->
                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = rows.isNotEmpty() && !isExporting,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_sales_product_csv_button")
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV", style = MaterialTheme.typography.labelLarge)
            }
            if (hasActiveFilters) {
                IconButton(
                    onClick = {
                        onProductChange("ALL")
                        onCustomerChange("ALL")
                        onMonthReset()
                        onUpdatedByReset()
                    },
                    modifier = Modifier.size(44.dp).testTag("sales_detail_reset_filters")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset filters", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (rows.isEmpty()) {
        item(key = "sales_prod_detail_empty") {
            EmptyStateCard(
                icon = Icons.Filled.PointOfSale,
                title = "No product sales found",
                subtitle = "Adjust the month, product, customer, or user filter to view itemized sales."
            )
        }
    } else {
        items(rows, key = { it.rowKey }) { row ->
            SalesProductDetailCard(row = row, lang = lang)
        }
    }
}

@Composable
private fun SalesProductDetailCard(
    row: SalesProductDetailRow,
    lang: AppLanguage
) {
    val accent = statusColorFor(row.sale.status)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Header: Product Name + SKU & Line Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = row.line.productName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (row.sku.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = row.sku,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${row.sale.invoiceNumber} • ${row.sale.customerName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${MoneyUtils.formatDateTime(row.sale.dateEpochMs)} • ${row.sale.saleTypeLabel()} • ${row.sale.locationName.ifBlank { "Main Warehouse" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = MoneyUtils.formatBdt(row.line.lineTotalPaisa, lang),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${row.line.quantity} ${row.unit} × ${MoneyUtils.formatBdt(row.line.unitPricePaisa, lang)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Product Line Breakdown Strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProductMetricColumn(
                            label = "Delivered",
                            value = "${row.deliveredQty}/${row.line.quantity}",
                            valueColor = if (row.deliveredQty >= row.line.quantity) EmeraldSuccess else AmberWarning
                        )
                        ProductMetricColumn(
                            label = "Unit Cost",
                            value = MoneyUtils.formatBdt(row.line.unitCostPaisa, lang, compact = true),
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        if (row.line.discountPaisa > 0L) {
                            ProductMetricColumn(
                                label = "Discount",
                                value = "-${MoneyUtils.formatBdt(row.line.discountPaisa, lang, compact = true)}",
                                valueColor = CrimsonAlert
                            )
                        }
                        ProductMetricColumn(
                            label = "Est. Profit",
                            value = MoneyUtils.formatBdt(row.profitPaisa, lang, compact = true),
                            valueColor = if (row.profitPaisa >= 0L) EmeraldSuccess else CrimsonAlert,
                            alignEnd = true
                        )
                    }
                }

                // Footer: Status Pill + Last Updated By
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LastUpdatedByTag(row.sale.lastUpdatedBy)
                    StatusPill(
                        text = row.sale.status.replace("_", " "),
                        color = accent
                    )
                }
            }
        }
    }
}

fun LazyListScope.purchaseProductDetailReportItems(
    context: Context,
    state: ErpUiState,
    rows: List<PurchaseProductDetailRow>,
    productIdFilter: String,
    onProductChange: (String) -> Unit,
    vendorFilter: String,
    onVendorChange: (String) -> Unit,
    monthOptions: List<Pair<String, String>>,
    monthKeyFilter: String,
    onMonthChange: (String) -> Unit,
    onMonthReset: () -> Unit,
    updatedByOptions: List<Pair<String, String>>,
    updatedByFilter: String,
    onUpdatedByChange: (String) -> Unit,
    onUpdatedByReset: () -> Unit
) {
    val lang = state.language
    val hasActiveFilters = productIdFilter != "ALL" ||
        vendorFilter != "ALL" ||
        monthKeyFilter != "ALL" ||
        updatedByFilter != "ALL"

    val selectedProductName = if (productIdFilter == "ALL") {
        "All"
    } else {
        state.products.firstOrNull { it.id == productIdFilter }?.name ?: "Product"
    }

    // All Filters on ONE Single Horizontal Line
    item(key = "purchase_prod_detail_filters") {
        val productOptions = remember(state.products) {
            buildList {
                add("ALL" to "All Products")
                state.products.sortedBy { it.name.lowercase() }.forEach { p ->
                    add(p.id to if (p.sku.isNotBlank()) "${p.name} (${p.sku})" else p.name)
                }
            }
        }
        val vendorOptions = remember(state.purchases) {
            val names = state.purchases
                .map { it.vendorName.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sortedBy { it.lowercase() }
            listOf("ALL" to "All Vendors") + names.map { it to it }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReportFilterDropdown(
                label = "Month",
                selectedValue = if (monthKeyFilter == "ALL") "All" else InventoryReportEngine.formatMonthLabel(monthKeyFilter),
                icon = Icons.Filled.CalendarMonth,
                options = monthOptions,
                selectedKey = monthKeyFilter,
                isActive = monthKeyFilter != "ALL",
                onSelect = onMonthChange,
                testTag = "purchase_detail_month_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Product",
                selectedValue = selectedProductName,
                icon = Icons.Filled.Inventory2,
                options = productOptions,
                selectedKey = productIdFilter,
                isActive = productIdFilter != "ALL",
                onSelect = onProductChange,
                testTag = "purchase_detail_product_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Vendor",
                selectedValue = if (vendorFilter == "ALL") "All" else vendorFilter,
                icon = Icons.Filled.LocalShipping,
                options = vendorOptions,
                selectedKey = vendorFilter,
                isActive = vendorFilter != "ALL",
                onSelect = onVendorChange,
                testTag = "purchase_detail_vendor_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Updated By",
                selectedValue = if (updatedByFilter == "ALL") "All" else updatedByFilter,
                icon = Icons.Filled.Person,
                options = updatedByOptions,
                selectedKey = updatedByFilter,
                isActive = updatedByFilter != "ALL",
                onSelect = onUpdatedByChange,
                testTag = "purchase_detail_updated_by_filter",
                compact = true,
                inline = true
            )
        }
    }

    // Compact KPI Summary Strip
    item(key = "purchase_prod_detail_kpis") {
        val totalOrdered = remember(rows) { rows.sumOf { it.line.orderedQty } }
        val totalReceived = remember(rows) { rows.sumOf { it.line.receivedQty } }
        val totalPurchasePaisa = remember(rows) { rows.sumOf { it.line.lineTotalPaisa } }
        CompactKpiSummaryBar(
            metrics = listOf(
                Triple("Items", rows.size.toString(), CobaltBlue),
                Triple("Ordered", totalOrdered.toString(), IndigoAccent),
                Triple("Received", totalReceived.toString(), EmeraldSuccess),
                Triple("Total Cost", MoneyUtils.formatBdt(totalPurchasePaisa, lang, compact = true), CrimsonAlert)
            )
        )
    }

    // Export PDF & CSV + Reset Row
    item(key = "purchase_prod_detail_exports") {
        val scope = rememberCoroutineScope()
        var isExporting by remember { mutableStateOf(false) }
        val totalOrdered = remember(rows) { rows.sumOf { it.line.orderedQty } }
        val totalReceived = remember(rows) { rows.sumOf { it.line.receivedQty } }
        val totalPending = remember(rows) { rows.sumOf { it.pendingQty } }
        val totalPurchasePaisa = remember(rows) { rows.sumOf { it.line.lineTotalPaisa } }
        val headers = remember {
            listOf(
                "PO #", "Date", "Vendor", "Product", "SKU",
                "Ordered", "Received", "Pending", "Unit Cost", "Line Total",
                "Location", "Status", "Updated By"
            )
        }
        val tableRows = remember(rows, lang) {
            rows.map { r ->
                listOf(
                    r.purchase.poNumber,
                    MoneyUtils.formatDateTime(r.purchase.dateEpochMs),
                    r.purchase.vendorName,
                    r.line.productName,
                    r.sku.ifBlank { "—" },
                    "${r.line.orderedQty} ${r.unit}",
                    "${r.line.receivedQty}",
                    "${r.pendingQty}",
                    MoneyUtils.formatBdt(r.line.unitPricePaisa, lang, false),
                    MoneyUtils.formatBdt(r.line.lineTotalPaisa, lang, false),
                    r.purchase.locationName.ifBlank { "Main Warehouse" },
                    r.purchase.status.replace("_", " "),
                    r.purchase.lastUpdatedBy.ifBlank { "—" }
                )
            }
        }
        val filterSummary = remember(monthKeyFilter, productIdFilter, selectedProductName, vendorFilter, updatedByFilter) {
            buildList {
                add("Month: ${InventoryReportEngine.formatMonthLabel(monthKeyFilter)}")
                if (productIdFilter != "ALL") add("Product: $selectedProductName")
                if (vendorFilter != "ALL") add("Vendor: $vendorFilter")
                if (updatedByFilter != "ALL") add("Updated By: $updatedByFilter")
            }.joinToString(" • ")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportReportPdfAndShareAsync(
                                context = context,
                                shopName = state.activeShop.shopName,
                                reportTitle = "Purchase Report (Product Details)",
                                headers = headers,
                                rows = tableRows,
                                filterSummary = filterSummary,
                                summaryMetrics = listOf(
                                    "Line Items" to rows.size.toString(),
                                    "Ordered Qty" to totalOrdered.toString(),
                                    "Received Qty" to totalReceived.toString(),
                                    "Pending Qty" to totalPending.toString(),
                                    "Total Purchase" to MoneyUtils.formatBdt(totalPurchasePaisa, lang)
                                ),
                                columnWeights = listOf(0.9f, 0.95f, 1.1f, 1.35f, 0.65f, 0.65f, 0.6f, 0.55f, 0.8f, 0.85f, 0.95f, 0.75f, 0.85f),
                                landscape = true
                            ).onFailure { err ->
                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = rows.isNotEmpty() && !isExporting,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_purchase_product_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export PDF", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = {
                    if (isExporting) return@OutlinedButton
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportCsvAndShareAsync(context, "Purchase_Product_Details_Report", headers, tableRows).onFailure { err ->
                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = rows.isNotEmpty() && !isExporting,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_purchase_product_csv_button")
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV", style = MaterialTheme.typography.labelLarge)
            }
            if (hasActiveFilters) {
                IconButton(
                    onClick = {
                        onProductChange("ALL")
                        onVendorChange("ALL")
                        onMonthReset()
                        onUpdatedByReset()
                    },
                    modifier = Modifier.size(44.dp).testTag("purchase_detail_reset_filters")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset filters", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (rows.isEmpty()) {
        item(key = "purchase_prod_detail_empty") {
            EmptyStateCard(
                icon = Icons.Filled.ShoppingCart,
                title = "No product purchases found",
                subtitle = "Adjust the month, product, vendor, or user filter to view itemized purchases."
            )
        }
    } else {
        items(rows, key = { it.rowKey }) { row ->
            PurchaseProductDetailCard(row = row, lang = lang)
        }
    }
}

@Composable
private fun PurchaseProductDetailCard(
    row: PurchaseProductDetailRow,
    lang: AppLanguage
) {
    val accent = statusColorFor(row.purchase.status)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Header: Product Name + SKU & Line Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = row.line.productName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (row.sku.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = row.sku,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${row.purchase.poNumber} • ${row.purchase.vendorName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${MoneyUtils.formatDateTime(row.purchase.dateEpochMs)} • ${row.purchase.locationName.ifBlank { "Main Warehouse" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = MoneyUtils.formatBdt(row.line.lineTotalPaisa, lang),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "@ ${MoneyUtils.formatBdt(row.line.unitPricePaisa, lang)}/${row.unit}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Product Line Breakdown Strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProductMetricColumn(
                            label = "Ordered",
                            value = "${row.line.orderedQty} ${row.unit}",
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        ProductMetricColumn(
                            label = "Received",
                            value = "${row.line.receivedQty} ${row.unit}",
                            valueColor = EmeraldSuccess
                        )
                        ProductMetricColumn(
                            label = "Pending",
                            value = "${row.pendingQty} ${row.unit}",
                            valueColor = if (row.pendingQty > 0L) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                            alignEnd = true
                        )
                    }
                }

                // Footer: Last Updated By + Status Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LastUpdatedByTag(row.purchase.lastUpdatedBy)
                    StatusPill(
                        text = row.purchase.status.replace("_", " "),
                        color = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    alignEnd: Boolean = false
) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor
        )
    }
}
