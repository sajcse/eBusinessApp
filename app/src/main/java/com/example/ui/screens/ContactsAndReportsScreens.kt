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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.remote.ExportManager
import com.example.domain.ErpStrings
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name or mobile...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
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
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selectedContact = contact }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(contact.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${contact.mobile.ifBlank { "No phone" }} • ${contact.address.ifBlank { "Dhaka" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (contact.currentDuePaisa > 0L) "Due ${MoneyUtils.formatBdt(contact.currentDuePaisa, lang, compact = true)}" else "Settled",
                                    color = if (contact.currentDuePaisa > 0L) CrimsonAlert else EmeraldSuccess
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Credit Limit: ${MoneyUtils.formatBdt(contact.creditLimitPaisa, lang, compact = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (contact.currentDuePaisa > 0L) {
                                    Button(onClick = { settleContact = contact }) {
                                        Text(if (isVendor) "Pay Vendor" else "Collect Due")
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
            confirmButton = { Button(onClick = { selectedContact = null }) { Text("Close") } }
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
    var selectedReport by remember { mutableStateOf("SALES") }
    var reportDropdownExpanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    val reportOptions = listOf(
        "SALES" to "Sales Report",
        "PURCHASE" to "Purchase Report",
        "INVENTORY" to "Stock Valuation",
        "EXPENSES" to "Expense Report",
        "AGING" to "AR / AP Aging",
        "LEDGER" to "General Ledger",
        "STATEMENTS" to "Financial Statements"
    )

    val statementSections = remember(state.statements, lang) {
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
    }

    val filteredStatementSections = remember(statementSections, search) {
        val q = search.trim()
        if (q.isBlank()) statementSections
        else statementSections.mapNotNull { (secTitle, rows) ->
            if (secTitle.contains(q, ignoreCase = true)) {
                secTitle to rows
            } else {
                val matching = rows.filter { (k, v) -> k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true) }
                if (matching.isNotEmpty()) secTitle to matching else null
            }
        }
    }

    val (headers, rows) = remember(selectedReport, state, search, statementSections) {
        val rawPair = when (selectedReport) {
            "SALES" -> listOf("Invoice", "Sale Type", "Reference", "Customer", "Status", "Total (BDT)", "Due (BDT)") to state.sales.map {
                listOf(it.invoiceNumber, it.saleTypeLabel(), it.effectiveReference(), it.customerName, it.status, MoneyUtils.formatBdt(it.totalPaisa, lang, false), MoneyUtils.formatBdt(it.duePaisa, lang, false))
            }
            "PURCHASE" -> listOf("PO #", "Vendor", "Status", "Total (BDT)", "Due (BDT)") to state.purchases.map {
                listOf(it.poNumber, it.vendorName, it.status, MoneyUtils.formatBdt(it.totalPaisa, lang, false), MoneyUtils.formatBdt(it.duePaisa, lang, false))
            }
            "INVENTORY" -> listOf("SKU", "Product", "Stock", "WAC (BDT)", "Value (BDT)") to state.products.map {
                val v = InventoryEngine.computeValuationPaisa(it.currentStock, it.costPricePaisa)
                listOf(it.sku, it.name, "${it.currentStock} ${it.unit}", MoneyUtils.formatBdt(it.costPricePaisa, lang, false), MoneyUtils.formatBdt(v, lang, false))
            }
            "EXPENSES" -> listOf("Exp #", "Category", "Status", "Method", "Amount (BDT)") to state.expenses.map {
                listOf(it.expenseNumber, it.category, it.status, it.paymentMethod, MoneyUtils.formatBdt(it.amountPaisa, lang, false))
            }
            "AGING" -> listOf("Type", "Contact", "Mobile", "Limit (BDT)", "Outstanding (BDT)") to state.contacts.filter { it.currentDuePaisa > 0L }.map {
                listOf(it.contactType, it.name, it.mobile, MoneyUtils.formatBdt(it.creditLimitPaisa, lang, false), MoneyUtils.formatBdt(it.currentDuePaisa, lang, false))
            }
            "STATEMENTS" -> listOf("Statement", "Metric", "Amount") to statementSections.flatMap { (sec, items) ->
                items.map { (k, v) -> listOf(sec, k, v) }
            }
            else -> listOf("Code", "Account", "Type", "Balance (BDT)") to state.accounts.map {
                listOf(it.code, it.name, it.accountType, MoneyUtils.formatBdt(it.balancePaisa, lang, false))
            }
        }
        val filteredRows = if (search.isBlank()) rawPair.second else rawPair.second.filter { r ->
            r.any { it.contains(search, ignoreCase = true) }
        }
        rawPair.first to filteredRows
    }

    val currentTitle = reportOptions.firstOrNull { it.first == selectedReport }?.second ?: "Select Report"

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.reports(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { reportDropdownExpanded = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                        text = currentTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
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
                        reportOptions.forEach { (key, label) ->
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
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Filter report rows...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Filter") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val res = if (selectedReport == "STATEMENTS") {
                                ExportManager.exportFinancialStatementsPdfAndShare(
                                    context = context,
                                    shop = state.activeShop,
                                    reportTitle = "Financial Statements",
                                    sections = filteredStatementSections.ifEmpty { statementSections }
                                )
                            } else {
                                ExportManager.exportReportPdfAndShare(
                                    context = context,
                                    shopName = state.activeShop.shopName,
                                    reportTitle = currentTitle,
                                    headers = headers,
                                    rows = rows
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
                            ExportManager.exportCsvAndShare(context, currentTitle, headers, rows).onFailure { err ->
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

            if (selectedReport == "STATEMENTS") {
                if (filteredStatementSections.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = CardDefaults.outlinedCardBorder(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No financial statement rows match your search filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredStatementSections, key = { it.first }) { (secTitle, secRows) ->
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
                                                reportTitle = secTitle,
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
                }
            } else {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$currentTitle (${rows.size} rows)", style = MaterialTheme.typography.titleMedium)
                            HorizontalDivider()
                            if (rows.isEmpty()) {
                                Text("No records match the selected report filter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                rows.take(30).forEach { row ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(row.take(2).joinToString(" • "), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Text(row.lastOrNull() ?: "", style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
                                        }
                                        if (row.size > 3) {
                                            Text(row.drop(2).dropLast(1).joinToString(" | "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
