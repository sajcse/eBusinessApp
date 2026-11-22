package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.remote.ExportManager
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.ErpStrings
import com.example.domain.InventoryEngine
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.MovementFilterType
import com.example.domain.StockStatusFilter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily

@Composable
fun ContactsScreen(
    state: ErpUiState,
    contactType: String, // "CUSTOMER" or "VENDOR"
    onBack: () -> Unit,
    onSaveContact: (
        existingId: String?, type: String, name: String, mobile: String,
        email: String, address: String, openingPaisa: Long, creditLimitPaisa: Long
    ) -> Unit,
    onSettleDue: (contact: Contact, methodCode: String, amountPaisa: Long, note: String) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val isVendor = contactType == "VENDOR"
    val title = if (isVendor) ErpStrings.vendors(lang) else ErpStrings.customers(lang)
    val baseList = if (isVendor) state.vendors else state.customers

    var query by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<Contact?>(null) }
    var settleContact by remember { mutableStateOf<Contact?>(null) }

    val filtered = remember(baseList, query) {
        baseList.filter { c ->
            query.isBlank() || c.name.contains(query, true) || c.mobile.contains(query, true)
        }
    }

    Scaffold(
        topBar = { SubScreenTopBar(title = title, onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showEditor = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("add_contact_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add $contactType")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search name or mobile...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val listTitle = if (isVendor) "Vendor List" else "Customer List"
                            val headers = listOf("Name", "Mobile", "Address", "Credit Limit (BDT)", "Current Due (BDT)", "Status")
                            val rows = filtered.map { c ->
                                listOf(
                                    c.name,
                                    c.mobile.ifBlank { "—" },
                                    c.address.ifBlank { "—" },
                                    MoneyUtils.formatBdt(c.creditLimitPaisa, lang, false),
                                    MoneyUtils.formatBdt(c.currentDuePaisa, lang, false),
                                    if (c.currentDuePaisa > 0L) "Due" else "Settled"
                                )
                            }
                            val totalDue = filtered.sumOf { it.currentDuePaisa }
                            val withDueCount = filtered.count { it.currentDuePaisa > 0L }
                            ExportManager.exportReportPdfAndShare(
                                context = context,
                                shopName = state.activeShop.shopName,
                                reportTitle = listTitle,
                                headers = headers,
                                rows = rows,
                                filterSummary = if (query.isNotBlank()) "Search: \"${query.trim()}\"" else "All ${if (isVendor) "Vendors" else "Customers"}",
                                summaryMetrics = listOf(
                                    (if (isVendor) "Total Vendors" else "Total Customers") to filtered.size.toString(),
                                    "With Due" to withDueCount.toString(),
                                    "Total Outstanding" to MoneyUtils.formatBdt(totalDue, lang)
                                ),
                                columnWeights = listOf(1.6f, 1.1f, 1.6f, 1.1f, 1.1f, 0.8f),
                                landscape = true
                            ).onFailure { err ->
                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = filtered.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("export_${contactType.lowercase()}_list_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export $title PDF", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Groups,
                        title = "No ${if (isVendor) "vendors" else "customers"} found",
                        subtitle = "Tap + to add a new ${if (isVendor) "vendor" else "customer"} with opening balance and credit limit."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { contact ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selectedContact = contact }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = contact.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${contact.mobile.ifBlank { "No phone" }} • ${contact.address.ifBlank { "Dhaka" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (contact.currentDuePaisa > 0L) "Due ${MoneyUtils.formatBdt(contact.currentDuePaisa, lang, compact = true)}" else "Settled",
                                    color = if (contact.currentDuePaisa > 0L) CrimsonAlert else EmeraldSuccess
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Credit Limit: ${MoneyUtils.formatBdt(contact.creditLimitPaisa, lang, compact = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                ExportManager.exportContactStatementPdfAndShare(
                                                    context = context,
                                                    shop = state.activeShop,
                                                    contact = contact,
                                                    sales = state.sales,
                                                    purchases = state.purchases,
                                                    payments = state.payments,
                                                    language = lang
                                                ).onFailure { err ->
                                                    Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(32.dp)
                                                .testTag("contact_pdf_button_${contact.id}")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export ${contact.name} Statement PDF", modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("PDF", style = MaterialTheme.typography.labelMedium)
                                        }
                                        if (contact.currentDuePaisa > 0L) {
                                            Button(
                                                onClick = { settleContact = contact },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Text(if (isVendor) "Pay Vendor" else "Collect Due", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showEditor) {
        var name by remember { mutableStateOf("") }
        var mobile by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("0") }
        var limit by remember { mutableStateOf("50000") }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text("New ${if (isVendor) "Vendor" else "Customer"}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = opening, onValueChange = { opening = it },
                            label = { Text("Opening Due ৳") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = limit, onValueChange = { limit = it },
                            label = { Text("Credit Limit ৳") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveContact(null, contactType, name, mobile, email, address, MoneyUtils.bdtToPaisa(opening), MoneyUtils.bdtToPaisa(limit))
                        showEditor = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )
    }

    val stContact = selectedContact
    if (stContact != null) {
        val relatedPayments = state.payments.filter { it.contactId == stContact.id }
        val relatedOrders = if (isVendor) {
            state.purchases.filter { it.vendorId == stContact.id }.map { "${it.poNumber} (${it.status})" to it.totalPaisa }
        } else {
            state.sales.filter { it.customerId == stContact.id }.map { "${it.invoiceNumber} (${it.status})" to it.totalPaisa }
        }
        AlertDialog(
            onDismissRequest = { selectedContact = null },
            title = { Text("${stContact.name} — Statement") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mobile: ${stContact.mobile} | ${stContact.address}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Current Due: ${MoneyUtils.formatBdt(stContact.currentDuePaisa, lang)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                        color = if (stContact.currentDuePaisa > 0L) CrimsonAlert else EmeraldSuccess
                    )
                    HorizontalDivider()
                    Text("Transactions (${relatedOrders.size})", style = MaterialTheme.typography.labelLarge)
                    relatedOrders.take(8).forEach { (lbl, amt) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(lbl, style = MaterialTheme.typography.bodySmall)
                            Text(MoneyUtils.formatBdt(amt, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    HorizontalDivider()
                    Text("Payments (${relatedPayments.size})", style = MaterialTheme.typography.labelLarge)
                    relatedPayments.take(8).forEach { p ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${p.paymentNumber} (${p.method})", style = MaterialTheme.typography.bodySmall)
                            Text(MoneyUtils.formatBdt(p.amountPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = EmeraldSuccess)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    ExportManager.exportContactStatementPdfAndShare(
                        context = context,
                        shop = state.activeShop,
                        contact = stContact,
                        sales = state.sales,
                        purchases = state.purchases,
                        payments = state.payments,
                        language = lang
                    ).onFailure { err ->
                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
            },
            dismissButton = { TextButton(onClick = { selectedContact = null }) { Text("Close") } }
        )
    }

    val payTarget = settleContact
    if (payTarget != null) {
        var amtText by remember(payTarget.id) { mutableStateOf(MoneyUtils.paisaToEditableBdt(payTarget.currentDuePaisa)) }
        var methodCode by remember(payTarget.id) { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        AlertDialog(
            onDismissRequest = { settleContact = null },
            title = { Text(if (isVendor) "Settle Vendor Due" else "Collect Customer Due") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${payTarget.name} • Due: ${MoneyUtils.formatBdt(payTarget.currentDuePaisa, lang)}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = amtText, onValueChange = { amtText = it },
                        label = { Text("Amount (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Text("Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = methodCode == pm.code, onClick = { methodCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amtText)
                    if (amt > 0L) {
                        onSettleDue(payTarget, methodCode, amt, "Account settlement")
                        settleContact = null
                    }
                }) { Text("Post Payment") }
            },
            dismissButton = { TextButton(onClick = { settleContact = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ReportsScreen(
    state: ErpUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    // No report selected by default — user picks from the organized Select Report dropdown
    var selectedReport by remember { mutableStateOf<String?>(null) }
    var reportDropdownExpanded by remember { mutableStateOf(false) }
    var selectedMonth by remember { mutableStateOf("ALL") }

    // Dedicated filters for Current Stock Report
    var stockLocationFilter by remember { mutableStateOf("ALL") }
    var stockCategoryFilter by remember { mutableStateOf("ALL") }
    var stockProductFilter by remember { mutableStateOf("ALL") }
    var stockStatusFilter by remember { mutableStateOf(StockStatusFilter.ALL) }

    // Dedicated filters for Inventory Movement Report
    var movementTypeFilter by remember { mutableStateOf(MovementFilterType.ALL) }
    var movementLocationFilter by remember { mutableStateOf("ALL") }
    var movementProductFilter by remember { mutableStateOf("ALL") }

    val monthOptions = remember(
        state.sales, state.purchases, state.expenses,
        state.stockMovements, state.journalEntries, state.payments
    ) {
        val allDates = buildList {
            state.sales.forEach { add(it.dateEpochMs) }
            state.purchases.forEach { add(it.dateEpochMs) }
            state.expenses.forEach { add(it.dateEpochMs) }
            state.stockMovements.forEach { add(it.dateEpochMs) }
            state.journalEntries.forEach { add(it.dateEpochMs) }
            state.payments.forEach { add(it.dateEpochMs) }
        }
        InventoryReportEngine.collectMonthOptions(allDates)
    }
    val selectedMonthLabel = InventoryReportEngine.formatMonthLabel(selectedMonth)

    val allLocations = remember(state.activeShop.locations, state.products, state.stockMovements) {
        InventoryReportEngine.collectAllLocations(state.activeShop.effectiveLocations(), state.products, state.stockMovements)
    }
    val allCategories = remember(state.products, state.categories) {
        InventoryReportEngine.collectAllCategories(state.products, state.categories.map { it.name })
    }
    val currentStockReport = remember(state.products, state.stockMovements, stockLocationFilter, stockCategoryFilter, stockProductFilter, stockStatusFilter, selectedMonth) {
        InventoryReportEngine.buildCurrentStockReport(
            products = state.products,
            locationFilter = stockLocationFilter,
            categoryFilter = stockCategoryFilter,
            productIdFilter = stockProductFilter,
            statusFilter = stockStatusFilter,
            movements = state.stockMovements,
            monthKeyFilter = selectedMonth
        )
    }
    val movementReport = remember(state.stockMovements, state.products, movementTypeFilter, movementLocationFilter, movementProductFilter, selectedMonth) {
        InventoryReportEngine.buildMovementReport(
            movements = state.stockMovements,
            products = state.products,
            typeFilter = movementTypeFilter,
            locationFilter = movementLocationFilter,
            productIdFilter = movementProductFilter,
            monthKeyFilter = selectedMonth
        )
    }

    // Organized logical ERP sequence: Trading -> Inventory -> Accounting & Finance
    val reportOptions = listOf(
        Triple("SALES", "Sales Report", "Trading & Operations"),
        Triple("PURCHASE", "Purchase Report", "Trading & Operations"),
        Triple("EXPENSES", "Expense Report", "Trading & Operations"),
        Triple("STOCK_REPORT", "Stock Report (Current Stock)", "Inventory & Stock"),
        Triple("INVENTORY", "Stock Valuation", "Inventory & Stock"),
        Triple("INVENTORY_MOVEMENT", "Inventory Movement Report", "Inventory & Stock"),
        Triple("AGING", "AR / AP Aging", "Accounting & Finance"),
        Triple("LEDGER", "General Ledger", "Accounting & Finance"),
        Triple("STATEMENTS", "Financial Statements", "Accounting & Finance")
    )

    // Month-aware Financial Statements
    val statementSections = remember(state.statements, state.journalEntries, state.payments, state.accounts, selectedMonth, lang) {
        if (selectedMonth == "ALL") {
            val st = state.statements
            listOf(
                "Trial Balance" to listOf(
                    "Total Debits" to MoneyUtils.formatBdt(st.trialBalanceDebitPaisa, lang),
                    "Total Credits" to MoneyUtils.formatBdt(st.trialBalanceCreditPaisa, lang),
                    "Ledger Status" to if (st.trialBalanceDebitPaisa == st.trialBalanceCreditPaisa) "BALANCED ✓" else "CHECK VARIANCE"
                ),
                "Profit & Loss (Income Statement)" to listOf(
                    "Net Sales Revenue" to MoneyUtils.formatBdt(st.totalRevenuePaisa, lang),
                    "Less: Cost of Goods Sold (COGS)" to MoneyUtils.formatBdt(st.totalCogsPaisa, lang),
                    "Gross Profit" to MoneyUtils.formatBdt(st.grossProfitPaisa, lang),
                    "Less: Operating Expenses" to MoneyUtils.formatBdt(st.totalOperatingExpensesPaisa, lang),
                    "Net Profit / (Loss)" to MoneyUtils.formatBdt(st.netProfitPaisa, lang)
                ),
                "Balance Sheet" to listOf(
                    "Total Assets" to MoneyUtils.formatBdt(st.totalAssetsPaisa, lang),
                    "Total Liabilities" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa, lang),
                    "Owner's Equity + Net Profit" to MoneyUtils.formatBdt(st.totalEquityWithProfitPaisa, lang),
                    "Liabilities + Equity" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa + st.totalEquityWithProfitPaisa, lang)
                ),
                "Cash Flow Summary" to listOf(
                    "Customer Cash Inflows" to MoneyUtils.formatBdt(st.cashInflowPaisa, lang),
                    "Vendor & Expense Outflows" to MoneyUtils.formatBdt(st.cashOutflowPaisa, lang),
                    "Net Cash Flow" to MoneyUtils.formatBdt(st.netCashFlowPaisa, lang)
                )
            )
        } else {
            val monthJournals = state.journalEntries.filter {
                it.status != "REVERSED" && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth)
            }
            val accountTypeMap = state.accounts.associate { it.code to AccountType.fromRaw(it.accountType) }
            var totalDr = 0L
            var totalCr = 0L
            var revenue = 0L
            var cogs = 0L
            var opEx = 0L
            monthJournals.forEach { je ->
                je.lines.forEach { line ->
                    totalDr += line.debitPaisa
                    totalCr += line.creditPaisa
                    val type = accountTypeMap[line.accountCode]
                        ?: ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == line.accountCode }?.accountType
                        ?: AccountType.ASSET
                    val delta = AccountingEngine.computeAccountBalanceDelta(type, line.debitPaisa, line.creditPaisa)
                    when {
                        type == AccountType.REVENUE -> revenue += delta
                        line.accountCode == ChartOfAccountsDefaults.COGS -> cogs += delta
                        type == AccountType.EXPENSE -> opEx += delta
                    }
                }
            }
            val grossProfit = revenue - cogs
            val netProfit = grossProfit - opEx
            val monthPayments = state.payments.filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
            val cashIn = monthPayments.filter { it.direction == "CUSTOMER_RECEIPT" }.sumOf { it.amountPaisa }
            val cashOut = monthPayments.filter { it.direction == "VENDOR_PAYMENT" || it.direction == "EXPENSE_PAYMENT" }.sumOf { it.amountPaisa }
            val st = state.statements
            listOf(
                "Trial Balance ($selectedMonthLabel)" to listOf(
                    "Period Total Debits" to MoneyUtils.formatBdt(totalDr, lang),
                    "Period Total Credits" to MoneyUtils.formatBdt(totalCr, lang),
                    "Ledger Status" to if (totalDr == totalCr) "BALANCED ✓" else "CHECK VARIANCE"
                ),
                "Profit & Loss ($selectedMonthLabel)" to listOf(
                    "Net Sales Revenue" to MoneyUtils.formatBdt(revenue, lang),
                    "Less: Cost of Goods Sold (COGS)" to MoneyUtils.formatBdt(cogs, lang),
                    "Gross Profit" to MoneyUtils.formatBdt(grossProfit, lang),
                    "Less: Operating Expenses" to MoneyUtils.formatBdt(opEx, lang),
                    "Net Profit / (Loss)" to MoneyUtils.formatBdt(netProfit, lang)
                ),
                "Balance Sheet (Current Position)" to listOf(
                    "Total Assets" to MoneyUtils.formatBdt(st.totalAssetsPaisa, lang),
                    "Total Liabilities" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa, lang),
                    "Owner's Equity + Net Profit" to MoneyUtils.formatBdt(st.totalEquityWithProfitPaisa, lang),
                    "Liabilities + Equity" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa + st.totalEquityWithProfitPaisa, lang)
                ),
                "Cash Flow Summary ($selectedMonthLabel)" to listOf(
                    "Customer Cash Inflows" to MoneyUtils.formatBdt(cashIn, lang),
                    "Vendor & Expense Outflows" to MoneyUtils.formatBdt(cashOut, lang),
                    "Net Cash Flow" to MoneyUtils.formatBdt(cashIn - cashOut, lang)
                )
            )
        }
    }

    val (headers, rows) = remember(selectedReport, selectedMonth, state, statementSections) {
        val rawPair = when (selectedReport) {
            "SALES" -> listOf("Invoice", "Customer", "Sale Type", "Date", "Status", "Total (BDT)", "Due (BDT)") to state.sales
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
                .map {
                    listOf(
                        it.invoiceNumber,
                        it.customerName,
                        it.saleTypeLabel(),
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status.replace("_", " "),
                        MoneyUtils.formatBdt(it.totalPaisa, lang, false),
                        MoneyUtils.formatBdt(it.duePaisa, lang, false)
                    )
                }
            "PURCHASE" -> listOf("PO #", "Vendor", "Date", "Status", "Total (BDT)", "Due (BDT)") to state.purchases
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
                .map {
                    listOf(
                        it.poNumber,
                        it.vendorName,
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status.replace("_", " "),
                        MoneyUtils.formatBdt(it.totalPaisa, lang, false),
                        MoneyUtils.formatBdt(it.duePaisa, lang, false)
                    )
                }
            "EXPENSES" -> listOf("Exp #", "Category", "Date", "Status", "Method", "Amount (BDT)") to state.expenses
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
                .map {
                    listOf(
                        it.expenseNumber,
                        it.category,
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status,
                        it.paymentMethod,
                        MoneyUtils.formatBdt(it.amountPaisa, lang, false)
                    )
                }
            "INVENTORY" -> {
                val monthStock = InventoryReportEngine.buildCurrentStockReport(
                    products = state.products,
                    movements = state.stockMovements,
                    monthKeyFilter = selectedMonth
                )
                listOf("SKU", "Product", "Stock", "WAC (BDT)", "Value (BDT)") to monthStock.rows.map { r ->
                    listOf(
                        r.product.sku,
                        r.product.name,
                        "${r.effectiveQty} ${r.product.unit}",
                        MoneyUtils.formatBdt(r.unitCostPaisa, lang, false),
                        MoneyUtils.formatBdt(r.totalCostValuePaisa, lang, false)
                    )
                }
            }
            "AGING" -> {
                if (selectedMonth == "ALL") {
                    listOf("Type", "Contact", "Mobile", "Limit (BDT)", "Outstanding (BDT)") to state.contacts
                        .filter { it.currentDuePaisa > 0L }
                        .map {
                            listOf(
                                it.contactType,
                                it.name,
                                it.mobile,
                                MoneyUtils.formatBdt(it.creditLimitPaisa, lang, false),
                                MoneyUtils.formatBdt(it.currentDuePaisa, lang, false)
                            )
                        }
                } else {
                    val dueRows = mutableListOf<List<String>>()
                    state.sales
                        .filter { it.duePaisa > 0L && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
                        .groupBy { it.customerName }
                        .forEach { (name, list) ->
                            val totalDue = list.sumOf { it.duePaisa }
                            dueRows += listOf("CUSTOMER", name, "${list.size} invoice(s)", selectedMonthLabel, MoneyUtils.formatBdt(totalDue, lang, false))
                        }
                    state.purchases
                        .filter { it.duePaisa > 0L && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) }
                        .groupBy { it.vendorName }
                        .forEach { (name, list) ->
                            val totalDue = list.sumOf { it.duePaisa }
                            dueRows += listOf("VENDOR", name, "${list.size} bill(s)", selectedMonthLabel, MoneyUtils.formatBdt(totalDue, lang, false))
                        }
                    listOf("Type", "Contact", "Documents", "Month", "Month Due (BDT)") to dueRows
                }
            }
            "STATEMENTS" -> listOf("Statement", "Metric", "Amount") to statementSections.flatMap { (sec, items) ->
                items.map { (k, v) -> listOf(sec, k, v) }
            }
            "LEDGER" -> {
                if (selectedMonth == "ALL") {
                    listOf("Code", "Account", "Type", "Balance (BDT)") to state.accounts.map {
                        listOf(it.code, it.name, it.accountType, MoneyUtils.formatBdt(it.balancePaisa, lang, false))
                    }
                } else {
                    val monthJournals = state.journalEntries.filter {
                        it.status != "REVERSED" && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth)
                    }
                    val drMap = mutableMapOf<String, Long>()
                    val crMap = mutableMapOf<String, Long>()
                    val nameMap = mutableMapOf<String, String>()
                    monthJournals.forEach { je ->
                        je.lines.forEach { l ->
                            drMap[l.accountCode] = (drMap[l.accountCode] ?: 0L) + l.debitPaisa
                            crMap[l.accountCode] = (crMap[l.accountCode] ?: 0L) + l.creditPaisa
                            if (l.accountName.isNotBlank()) nameMap[l.accountCode] = l.accountName
                        }
                    }
                    val acctByCode = state.accounts.associateBy { it.code }
                    val codes = (drMap.keys + crMap.keys).sorted()
                    listOf("Code", "Account", "Debit (BDT)", "Credit (BDT)", "Net Activity (BDT)") to codes.map { code ->
                        val acct = acctByCode[code]
                        val type = AccountType.fromRaw(acct?.accountType ?: "ASSET")
                        val dr = drMap[code] ?: 0L
                        val cr = crMap[code] ?: 0L
                        val net = AccountingEngine.computeAccountBalanceDelta(type, dr, cr)
                        listOf(
                            code,
                            acct?.name ?: nameMap[code] ?: code,
                            MoneyUtils.formatBdt(dr, lang, false),
                            MoneyUtils.formatBdt(cr, lang, false),
                            MoneyUtils.formatBdt(net, lang, false)
                        )
                    }
                }
            }
            else -> emptyList<String>() to emptyList()
        }
        rawPair
    }

    val currentTitle = reportOptions.firstOrNull { it.first == selectedReport }?.second

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.reports(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Select Report Dropdown (Default: None selected)
            item(key = "report_selector_dropdown") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { reportDropdownExpanded = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (selectedReport != null) 1.5.dp else 1.dp,
                            if (selectedReport != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("select_report_dropdown")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Filled.Assessment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Select Report",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currentTitle ?: "Choose a report...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (currentTitle != null) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (currentTitle != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (reportDropdownExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Choose report",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = reportDropdownExpanded,
                        onDismissRequest = { reportDropdownExpanded = false },
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        var lastGroup = ""
                        reportOptions.forEach { (key, label, groupName) ->
                            if (groupName != lastGroup) {
                                if (lastGroup.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                }
                                Text(
                                    text = groupName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                                lastGroup = groupName
                            }
                            val isSelected = selectedReport == key
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    selectedReport = key
                                    reportDropdownExpanded = false
                                },
                                modifier = Modifier.testTag("report_option_${key.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (selectedReport == null) {
                item(key = "no_report_selected_state") {
                    EmptyStateCard(
                        icon = Icons.Filled.Assessment,
                        title = "Select a Report",
                        subtitle = "Choose any report from the Select Report dropdown above to view analytics, filter by month, and export PDF or CSV."
                    )
                }
            } else {
                // Month Filter Dropdown (available for every selected report)
                item(key = "report_month_filter") {
                    ReportFilterDropdown(
                        label = "Filter by Month",
                        selectedValue = selectedMonthLabel,
                        icon = Icons.Filled.CalendarMonth,
                        options = monthOptions,
                        selectedKey = selectedMonth,
                        isActive = selectedMonth != "ALL",
                        onSelect = { selectedMonth = it },
                        testTag = "report_month_filter",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedReport == "STOCK_REPORT") {
                    currentStockReportItems(
                        context = context,
                        state = state,
                        locations = allLocations,
                        categories = allCategories,
                        report = currentStockReport,
                        locationFilter = stockLocationFilter,
                        onLocationChange = { stockLocationFilter = it },
                        categoryFilter = stockCategoryFilter,
                        onCategoryChange = { stockCategoryFilter = it },
                        productIdFilter = stockProductFilter,
                        onProductChange = { stockProductFilter = it },
                        statusFilter = stockStatusFilter,
                        onStatusChange = { stockStatusFilter = it },
                        monthKeyFilter = selectedMonth,
                        onMonthReset = { selectedMonth = "ALL" }
                    )
                } else if (selectedReport == "INVENTORY_MOVEMENT") {
                    inventoryMovementReportItems(
                        context = context,
                        state = state,
                        locations = allLocations,
                        report = movementReport,
                        movementTypeFilter = movementTypeFilter,
                        onMovementTypeChange = { movementTypeFilter = it },
                        locationFilter = movementLocationFilter,
                        onLocationChange = { movementLocationFilter = it },
                        productIdFilter = movementProductFilter,
                        onProductChange = { movementProductFilter = it },
                        monthKeyFilter = selectedMonth,
                        onMonthReset = { selectedMonth = "ALL" }
                    )
                } else {
                    item {
                        val activeTitle = currentTitle ?: "Report"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val res = if (selectedReport == "STATEMENTS") {
                                        ExportManager.exportFinancialStatementsPdfAndShare(
                                            context = context,
                                            shop = state.activeShop,
                                            reportTitle = if (selectedMonth == "ALL") "Financial Statements" else "Financial Statements ($selectedMonthLabel)",
                                            sections = statementSections
                                        )
                                    } else {
                                        ExportManager.exportReportPdfAndShare(
                                            context = context,
                                            shopName = state.activeShop.shopName,
                                            reportTitle = activeTitle,
                                            headers = headers,
                                            rows = rows,
                                            filterSummary = "Month: $selectedMonthLabel"
                                        )
                                    }
                                    res.onFailure { err ->
                                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("export_pdf_button")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    ExportManager.exportCsvAndShare(context, activeTitle, headers, rows).onFailure { err ->
                                        Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("export_csv_button")
                            ) {
                                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export CSV")
                            }
                        }
                    }
                }
            }

            if (selectedReport == null || selectedReport == "STOCK_REPORT" || selectedReport == "INVENTORY_MOVEMENT") {
                // Rendered above
            } else if (selectedReport == "STATEMENTS") {
                items(statementSections, key = { it.first }) { (secTitle, secRows) ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = CardDefaults.outlinedCardBorder(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        secTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            ExportManager.exportFinancialStatementsPdfAndShare(
                                                context = context,
                                                shop = state.activeShop,
                                                reportTitle = if (selectedMonth == "ALL") secTitle else "$secTitle ($selectedMonthLabel)",
                                                sections = listOf(secTitle to secRows)
                                            ).onFailure { err ->
                                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export $secTitle PDF", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                HorizontalDivider()
                                secRows.forEachIndexed { idx, (label, value) ->
                                    val isLast = idx == secRows.lastIndex
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            label,
                                            style = if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            value,
                                            style = (if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall)
                                                .copy(fontFamily = MonoFontFamily, fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium)
                                        )
                                    }
                                }
                            }
                        }
                    }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(currentTitle ?: "Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${rows.size} ${if (rows.size == 1) "record" else "records"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (rows.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Assessment,
                            title = "No matching records",
                            subtitle = "Adjust your month filter or choose another report from the dropdown."
                        )
                    }
                } else {
                    itemsIndexed(rows) { idx, row ->
                        val primaryTitle = row.firstOrNull().orEmpty()
                        val secondaryTitle = row.getOrNull(1).orEmpty()
                        val trailingHeader = headers.lastOrNull().orEmpty()
                        val trailingValue = row.lastOrNull().orEmpty()
                        val middlePairs = if (row.size > 3) {
                            row.subList(2, row.lastIndex).mapIndexed { i, v ->
                                (headers.getOrNull(i + 2) ?: "") to v
                            }.filter { it.second.isNotBlank() }
                        } else emptyList()

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            shadowElevation = 1.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = primaryTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (secondaryTitle.isNotBlank()) {
                                            Text(
                                                text = secondaryTitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        if (trailingHeader.isNotBlank()) {
                                            Text(
                                                text = trailingHeader,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = trailingValue,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (middlePairs.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        middlePairs.forEach { (colLabel, colVal) ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = if (colLabel.isNotBlank()) "$colLabel: $colVal" else colVal,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}
