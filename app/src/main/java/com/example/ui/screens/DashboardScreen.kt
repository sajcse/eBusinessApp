package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AppLanguage
import com.example.domain.DashboardPeriod
import com.example.domain.ErpStrings
import com.example.domain.MoneyUtils
import com.example.ui.components.KpiCard
import com.example.ui.components.PurchaseVsSalesBarChart
import com.example.ui.components.SalesTrendLineChart
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.TealAccent

@Composable
fun DashboardScreen(
    state: ErpUiState,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    onOpenSales: () -> Unit,
    onOpenPurchases: () -> Unit,
    onOpenInventory: (lowStockOnly: Boolean) -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenAccounting: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenVendors: () -> Unit
) {
    val lang = state.language
    val kpi = state.kpis

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            // 1. Executive Shop Banner
            item(key = "dashboard_hero") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(RoyalBlue, CobaltBlue)))
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = state.activeShop.shopName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${state.activeShop.timezone} • ${state.activeShop.currencyCode} (${state.activeShop.currencySymbol})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.84f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier.padding(start = 8.dp).testTag("dashboard_user_role_badge")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = state.userNameWithRole,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = ErpStrings.tr(lang, "Net Liquid Cash + Bank", "মোট নগদ ও ব্যাংক স্থিতি"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(kpi.cashBalancePaisa + kpi.bankAndMfsBalancePaisa, lang),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = ErpStrings.tr(lang, "Net Profit (YTD)", "নিট মুনাফা"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(state.statements.netProfitPaisa, lang),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (state.statements.netProfitPaisa >= 0L) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Period Filter Strip
            item(key = "dashboard_periods") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = state.selectedPeriod == period,
                            onClick = { onSelectPeriod(period) },
                            label = {
                                Text(if (lang == AppLanguage.BN) period.labelBn else period.labelEn)
                            },
                            modifier = Modifier.testTag("period_chip_${period.name.lowercase()}")
                        )
                    }
                }
            }

            // 3. All 12 Interactive KPI Cards (2-column grid, every card opens its filtered list!)
            item(key = "dashboard_kpis") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiSales(lang),
                            value = MoneyUtils.formatBdt(kpi.periodSalesPaisa, lang, compact = true),
                            icon = Icons.Filled.PointOfSale,
                            accentColor = EmeraldSuccess,
                            subtitle = "Tap for sales",
                            tag = "kpi_sales",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenSales
                        )
                        KpiCard(
                            title = ErpStrings.kpiPurchase(lang),
                            value = MoneyUtils.formatBdt(kpi.periodPurchasePaisa, lang, compact = true),
                            icon = Icons.Filled.ShoppingCart,
                            accentColor = CobaltBlue,
                            subtitle = "Tap for POs",
                            tag = "kpi_purchase",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenPurchases
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiExpenses(lang),
                            value = MoneyUtils.formatBdt(kpi.periodExpensesPaisa, lang, compact = true),
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            accentColor = CrimsonAlert,
                            subtitle = "Operating costs",
                            tag = "kpi_expenses",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenExpenses
                        )
                        KpiCard(
                            title = ErpStrings.kpiGrossProfit(lang),
                            value = MoneyUtils.formatBdt(kpi.estimatedGrossProfitPaisa, lang, compact = true),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accentColor = if (kpi.estimatedGrossProfitPaisa >= 0L) EmeraldSuccess else CrimsonAlert,
                            subtitle = "Sales − COGS",
                            tag = "kpi_gross_profit",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenAccounting
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiCollections(lang),
                            value = MoneyUtils.formatBdt(kpi.periodCollectionsPaisa, lang, compact = true),
                            icon = Icons.Filled.ArrowDownward,
                            accentColor = TealAccent,
                            subtitle = "Customer inflows",
                            tag = "kpi_collections",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenCustomers
                        )
                        KpiCard(
                            title = ErpStrings.kpiPayments(lang),
                            value = MoneyUtils.formatBdt(kpi.periodPaymentsPaisa, lang, compact = true),
                            icon = Icons.Filled.ArrowUpward,
                            accentColor = AmberWarning,
                            subtitle = "Vendor payouts",
                            tag = "kpi_payments",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenVendors
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiCashBalance(lang),
                            value = MoneyUtils.formatBdt(kpi.cashBalancePaisa, lang, compact = true),
                            icon = Icons.Filled.AccountBalanceWallet,
                            accentColor = EmeraldSuccess,
                            subtitle = "Cash in Hand",
                            tag = "kpi_cash",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenAccounting
                        )
                        KpiCard(
                            title = ErpStrings.kpiBankBalance(lang),
                            value = MoneyUtils.formatBdt(kpi.bankAndMfsBalancePaisa, lang, compact = true),
                            icon = Icons.Filled.AccountBalance,
                            accentColor = IndigoAccent,
                            subtitle = "Bank + Bkash/Nagad/Rocket",
                            tag = "kpi_bank",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenAccounting
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiReceivables(lang),
                            value = MoneyUtils.formatBdt(kpi.customerReceivablesPaisa, lang, compact = true),
                            icon = Icons.Filled.Payments,
                            accentColor = CobaltBlue,
                            subtitle = "${state.dueCustomersCount} due customers",
                            tag = "kpi_receivables",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenCustomers
                        )
                        KpiCard(
                            title = ErpStrings.kpiPayables(lang),
                            value = MoneyUtils.formatBdt(kpi.vendorPayablesPaisa, lang, compact = true),
                            icon = Icons.Filled.Payments,
                            accentColor = CrimsonAlert,
                            subtitle = "${state.unpaidVendorsCount} unpaid vendors",
                            tag = "kpi_payables",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenVendors
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = ErpStrings.kpiInventoryValue(lang),
                            value = MoneyUtils.formatBdt(kpi.totalInventoryValuePaisa, lang, compact = true),
                            icon = Icons.Filled.Inventory2,
                            accentColor = RoyalBlue,
                            subtitle = "${state.products.size} SKUs (WAC)",
                            tag = "kpi_inventory_value",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenInventory(false) }
                        )
                        KpiCard(
                            title = ErpStrings.kpiLowStock(lang),
                            value = "${kpi.lowStockCount} items",
                            icon = Icons.Filled.WarningAmber,
                            accentColor = if (kpi.lowStockCount > 0) CrimsonAlert else EmeraldSuccess,
                            subtitle = if (kpi.lowStockCount > 0) "Reorder needed" else "Healthy stock",
                            tag = "kpi_low_stock",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenInventory(true) }
                        )
                    }
                }
            }

            // 4. Low Stock Alert Strip (if any)
            if (state.lowStockProducts.isNotEmpty()) {
                item(key = "dashboard_low_stock") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenInventory(true) }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = "Low Stock", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Low Stock Alerts (${state.lowStockProducts.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CrimsonAlert
                                )
                            }
                            state.lowStockProducts.take(3).forEach { prod ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(prod.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${prod.currentStock} / min ${prod.minStock} ${prod.unit}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = CrimsonAlert
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Daily Sales Trend Chart
            item(key = "dashboard_sales_trend") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Daily Sales Trend (Last 7 Days)", style = MaterialTheme.typography.titleMedium)
                        SalesTrendLineChart(buckets = state.dailySalesTrend, language = lang)
                    }
                }
            }

            // 6. Purchase vs Sales Chart
            item(key = "dashboard_purchase_vs_sales") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Purchase vs Sales Performance", style = MaterialTheme.typography.titleMedium)
                        PurchaseVsSalesBarChart(buckets = state.purchaseVsSales)
                    }
                }
            }

            // 7. Expenses by Category Breakdown
            item(key = "dashboard_expenses_cat") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Expenses by Category", style = MaterialTheme.typography.titleMedium)
                            StatusPill("P&L Linked", CobaltBlue)
                        }
                        if (state.expensesByCategory.isEmpty()) {
                            Text(
                                text = "Record a shop expense to view category breakdown.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val totalExp = remember(state.expensesByCategory) {
                                maxOf(1L, state.expensesByCategory.sumOf { it.primaryValue })
                            }
                            state.expensesByCategory.take(5).forEach { cat ->
                                val frac = (cat.primaryValue.toFloat() / totalExp.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cat.label, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            MoneyUtils.formatBdt(cat.primaryValue, lang),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                                        color = CrimsonAlert
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 8. Top Selling Products (ranked by units sold)
            item(key = "dashboard_top_products") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_top_products_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ErpStrings.tr(lang, "Top Selling Products", "সর্বাধিক বিক্রিত পণ্য"),
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusPill(
                                text = ErpStrings.tr(lang, "By Units", "ইউনিট অনুযায়ী"),
                                color = EmeraldSuccess
                            )
                        }
                        if (state.topSellingProducts.isEmpty()) {
                            Text(
                                text = ErpStrings.tr(
                                    lang,
                                    "No completed sales yet. Create a Quick POS Sale to see top products.",
                                    "এখনো কোনো বিক্রয় নেই। টপ প্রোডাক্ট দেখতে একটি বিক্রয় তৈরি করুন।"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.topSellingProducts.forEachIndexed { idx, prod ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        StatusPill("#${idx + 1}", EmeraldSuccess)
                                        Column {
                                            Text(
                                                text = prod.productName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${MoneyUtils.formatBdt(prod.revenuePaisa, lang)} • GP ${MoneyUtils.formatBdt(prod.grossProfitPaisa, lang, compact = true)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${prod.unitsSold} ${ErpStrings.tr(lang, "units", "ইউনিট")}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = EmeraldSuccess
                                        )
                                        Text(
                                            text = ErpStrings.tr(lang, "sold", "বিক্রয়"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 9. Top 10 Customers (ranked by highest sales amount)
            item(key = "dashboard_top_customers") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCustomers() }
                        .testTag("dashboard_top_customers_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ErpStrings.tr(lang, "Top 10 Customers", "সেরা ১০ কাস্টমার"),
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusPill(
                                text = ErpStrings.tr(lang, "By Sales", "বিক্রয় অনুযায়ী"),
                                color = CobaltBlue
                            )
                        }
                        if (state.topCustomers.isEmpty()) {
                            Text(
                                text = ErpStrings.tr(
                                    lang,
                                    "No customer sales yet. Complete a sale to see your top customers.",
                                    "এখনো কোনো কাস্টমারের বিক্রয় নেই। সেরা কাস্টমার দেখতে একটি বিক্রয় সম্পন্ন করুন।"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.topCustomers.forEachIndexed { idx, cust ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("top_customer_row_${idx + 1}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        StatusPill(
                                            text = "#${idx + 1}",
                                            color = when (idx) {
                                                0 -> EmeraldSuccess
                                                1, 2 -> CobaltBlue
                                                else -> IndigoAccent
                                            }
                                        )
                                        Column {
                                            Text(
                                                text = cust.customerName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${cust.orderCount} ${if (cust.orderCount == 1) ErpStrings.tr(lang, "invoice", "ইনভয়েস") else ErpStrings.tr(lang, "invoices", "ইনভয়েস")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = MoneyUtils.formatBdt(cust.totalSalesPaisa, lang),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (cust.duePaisa > 0L) {
                                            Text(
                                                text = "${ErpStrings.tr(lang, "Due", "বাকি")} ${MoneyUtils.formatBdt(cust.duePaisa, lang, compact = true)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CrimsonAlert
                                            )
                                        } else {
                                            Text(
                                                text = ErpStrings.tr(lang, "Paid", "পরিশোধিত"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldSuccess
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

        item(key = "dashboard_bottom_spacer") { Spacer(Modifier.height(72.dp)) }
    }
}
