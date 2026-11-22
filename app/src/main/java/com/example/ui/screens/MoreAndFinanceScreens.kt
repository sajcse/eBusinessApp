package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.LedgerAccount
import com.example.data.remote.ExportManager
import com.example.domain.AccountType
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.ErpStrings
import com.example.domain.ExpenseStatus
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

@Composable
fun MoreHubScreen(
    state: ErpUiState,
    onNavigate: (String) -> Unit
) {
    val lang = state.language
    val itemsList = listOf(
        Triple("accounting", ErpStrings.accounting(lang), "Chart of Accounts (Add/Remove), Journals, P&L & Balance Sheet") to (Icons.Filled.AccountBalance to RoyalBlue),
        Triple("expenses", ErpStrings.expenses(lang), "Daily Shop Expenses, Categories, Custom Payments & Approvals") to (Icons.AutoMirrored.Filled.ReceiptLong to CrimsonAlert),
        Triple("reports", ErpStrings.reports(lang), "Stock Report, Inventory Movement, Sales, Purchase, Statements & PDF") to (Icons.Filled.Analytics to EmeraldSuccess),
        Triple("customers", ErpStrings.customers(lang), "Customer Statements, Credit Limits & Due Collection") to (Icons.Filled.Groups to CobaltBlue),
        Triple("vendors", ErpStrings.vendors(lang), "Vendor Statements, Payables & Due Settlement") to (Icons.Filled.LocalShipping to AmberWarning),
        Triple("shop_creation", ErpStrings.shopCreation(lang), "Create New Shops, Switch Branches, Tax, Payment Methods, Units & Locations") to (Icons.Filled.Storefront to RoyalBlue),
        Triple("user_access", ErpStrings.userAccess(lang), "Role Permissions, Module-Wise Delete Access & Staff Accounts") to (Icons.Filled.AdminPanelSettings to CrimsonAlert),
        Triple("settings", ErpStrings.settings(lang), "Language, Dark Mode, Audit Trail, Backup & Account Session") to (Icons.Filled.Settings to IndigoAccent)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = ErpStrings.tr(lang, "ERP Modules & Administration", "ইআরপি মডিউল ও প্রশাসন"),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "${state.activeShop.shopName} • ${state.userNameWithRole}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(itemsList) { (meta, visual) ->
            val (route, title, subtitle) = meta
            val (icon, color) = visual
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(route) }
                    .testTag("more_tile_$route")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(24.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun AccountingScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onPostManualJournal: (debitCode: String, creditCode: String, amountPaisa: Long, description: String) -> Unit,
    onReverseJournal: (JournalEntry) -> Unit,
    onTransferFunds: (fromMethodCode: String, toMethodCode: String, amountPaisa: Long, note: String) -> Unit,
    onAddAccount: (code: String, name: String, accountType: AccountType, subType: String) -> Unit,
    onDeleteAccount: (accountId: String) -> Unit,
    onDeleteJournals: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteAccounting = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_ACCOUNTING, state.activeShop.rolePermissions)
    var tab by remember { mutableIntStateOf(0) }
    var showJournalDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var accountPendingDelete by remember { mutableStateOf<LedgerAccount?>(null) }
    var blockedDeleteAccount by remember { mutableStateOf<LedgerAccount?>(null) }

    val sortedAccounts = remember(state.accounts) {
        state.accounts.sortedWith(compareBy<LedgerAccount> { it.systemAccount }.thenBy { it.code })
    }

    val usedAccountCodes = remember(state.journalEntries, state.payments) {
        buildSet {
            state.journalEntries.forEach { je ->
                je.lines.forEach { line ->
                    if (line.accountCode.isNotBlank()) add(line.accountCode.uppercase())
                }
            }
            state.payments.forEach { pay ->
                if (pay.fromAccountCode.isNotBlank()) add(pay.fromAccountCode.uppercase())
                if (pay.toAccountCode.isNotBlank()) add(pay.toAccountCode.uppercase())
            }
        }
    }

    // Multi-Select & Single Delete for Journals
    var journalSelectionMode by remember { mutableStateOf(false) }
    var selectedJournalIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteJournalIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Journal Filters & Search
    var selectedJournalFilter by remember { mutableStateOf(JournalFilterCategory.ALL) }
    var journalSearchQuery by remember { mutableStateOf("") }

    val filteredJournals = remember(state.journalEntries, selectedJournalFilter, journalSearchQuery) {
        val q = journalSearchQuery.trim()
        state.journalEntries.filter { je ->
            val matchesCat = selectedJournalFilter.matches(je.referenceType)
            val matchesQuery = q.isBlank() ||
                je.entryNumber.contains(q, ignoreCase = true) ||
                je.referenceType.contains(q, ignoreCase = true) ||
                je.description.contains(q, ignoreCase = true) ||
                je.lines.any { it.accountCode.contains(q, ignoreCase = true) || it.accountName.contains(q, ignoreCase = true) }
            matchesCat && matchesQuery
        }
    }

    val journalCountsByCategory = remember(state.journalEntries) {
        JournalFilterCategory.entries.associateWith { cat ->
            state.journalEntries.count { cat.matches(it.referenceType) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = ErpStrings.accounting(lang),
            onBack = onBack,
            actions = {
                IconButton(onClick = { showTransferDialog = true }, modifier = Modifier.testTag("fund_transfer_button")) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = "Internal Fund Transfer")
                }
                IconButton(onClick = { showJournalDialog = true }, modifier = Modifier.testTag("new_journal_button")) {
                    Icon(Icons.Filled.Add, contentDescription = "New Manual Journal")
                }
            }
        )
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Accounts") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Journals") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Statements") })
        }

        when (tab) {
            0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Chart of Accounts (${state.accounts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { showAddAccountDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_ledger_account_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Account")
                        }
                    }
                }
                items(sortedAccounts, key = { it.id }) { acct ->
                    val hasTransactions = acct.code.uppercase() in usedAccountCodes || acct.balancePaisa != 0L
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${acct.code} • ${acct.name}", style = MaterialTheme.typography.titleSmall)
                                    if (!acct.systemAccount) {
                                        StatusPill("CUSTOM", CobaltBlue)
                                    }
                                }
                                Text("${acct.accountType} (${acct.subType})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    MoneyUtils.formatBdt(acct.balancePaisa, lang),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = if (acct.balancePaisa >= 0L) MaterialTheme.colorScheme.onSurface else CrimsonAlert
                                )
                                if (canDeleteAccounting) {
                                    IconButton(
                                        onClick = {
                                            if (hasTransactions) blockedDeleteAccount = acct
                                            else accountPendingDelete = acct
                                        },
                                        modifier = Modifier.size(48.dp).testTag("delete_account_${acct.code}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = if (hasTransactions) "Cannot delete ${acct.name} (has transactions)" else "Delete ${acct.name}",
                                            tint = if (hasTransactions) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f) else CrimsonAlert,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    OutlinedTextField(
                        value = journalSearchQuery,
                        onValueChange = { journalSearchQuery = it },
                        placeholder = { Text("Search entry #, narration, or account...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (journalSearchQuery.isNotBlank()) {
                                IconButton(onClick = { journalSearchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("journals_search_input")
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JournalFilterCategory.entries.forEach { category ->
                            val count = journalCountsByCategory[category] ?: 0
                            val chipLabel = if (category == JournalFilterCategory.ALL || count > 0) {
                                "${category.label} ($count)"
                            } else {
                                category.label
                            }
                            FilterChip(
                                selected = selectedJournalFilter == category,
                                onClick = { selectedJournalFilter = category },
                                label = { Text(chipLabel) },
                                modifier = Modifier.testTag("journal_filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }
                if (state.journalEntries.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val headerLabel = if (selectedJournalFilter == JournalFilterCategory.ALL && journalSearchQuery.isBlank()) {
                                "Journal Entries (${filteredJournals.size})"
                            } else {
                                "Showing ${filteredJournals.size} of ${state.journalEntries.size}"
                            }
                            Text(headerLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (canDeleteAccounting && filteredJournals.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        journalSelectionMode = !journalSelectionMode
                                        if (!journalSelectionMode) selectedJournalIds = emptySet()
                                    },
                                    modifier = Modifier.testTag("journals_select_mode_button")
                                ) {
                                    Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (journalSelectionMode) "Done" else "Select")
                                }
                            }
                        }
                    }
                }
                if (journalSelectionMode && canDeleteAccounting) {
                    item {
                        Surface(
                            color = CrimsonAlert.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${selectedJournalIds.size} selected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val visibleIds = filteredJournals.map { it.id }.toSet()
                                    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedJournalIds }
                                    TextButton(onClick = {
                                        selectedJournalIds = if (allVisibleSelected) selectedJournalIds - visibleIds
                                        else selectedJournalIds + visibleIds
                                    }) {
                                        Text(if (allVisibleSelected) "Clear" else "Select All")
                                    }
                                    Button(
                                        enabled = selectedJournalIds.isNotEmpty(),
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                        onClick = { pendingDeleteJournalIds = selectedJournalIds.toList() },
                                        modifier = Modifier.testTag("journals_bulk_delete_button")
                                    ) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Delete (${selectedJournalIds.size})")
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.journalEntries.isEmpty()) {
                    item {
                        EmptyStateCard(Icons.Filled.AccountBalance, "No journal entries", "Every sale, purchase, payment, and expense posts balanced double-entry journals automatically.")
                    }
                } else if (filteredJournals.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmptyStateCard(
                                Icons.Filled.AccountBalance,
                                "No matching journal entries",
                                "No ${selectedJournalFilter.label.lowercase()} journal entries matched your filter."
                            )
                            OutlinedButton(
                                onClick = {
                                    selectedJournalFilter = JournalFilterCategory.ALL
                                    journalSearchQuery = ""
                                },
                                modifier = Modifier.testTag("journals_reset_filter_button")
                            ) {
                                Text("Show All Journals")
                            }
                        }
                    }
                } else {
                    items(filteredJournals, key = { it.id }) { je ->
                        val isChecked = je.id in selectedJournalIds
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = CardDefaults.outlinedCardBorder(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().clickable(enabled = journalSelectionMode) {
                                selectedJournalIds = if (isChecked) selectedJournalIds - je.id else selectedJournalIds + je.id
                            }
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    if (journalSelectionMode) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedJournalIds = if (checked) selectedJournalIds + je.id else selectedJournalIds - je.id
                                            }
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("${je.entryNumber} • ${je.referenceType}", style = MaterialTheme.typography.titleSmall)
                                        Text(je.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        StatusPill(je.status, statusColorFor(je.status))
                                        if (!journalSelectionMode && canDeleteAccounting) {
                                            IconButton(
                                                onClick = { pendingDeleteJournalIds = listOf(je.id) },
                                                modifier = Modifier.size(36.dp).testTag("delete_journal_${je.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete Journal", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider()
                                je.lines.forEach { l ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${l.accountCode} ${l.accountName}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                        if (l.debitPaisa > 0L) {
                                            Text("DR ${MoneyUtils.formatBdt(l.debitPaisa, lang)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = CobaltBlue)
                                        } else {
                                            Text("CR ${MoneyUtils.formatBdt(l.creditPaisa, lang)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = EmeraldSuccess)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Balanced: DR = CR = ${MoneyUtils.formatBdt(je.totalDebitPaisa, lang)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = EmeraldSuccess
                                    )
                                    if (!journalSelectionMode && je.status == "POSTED" && je.referenceType != "REVERSAL" && je.referenceType != "OPENING") {
                                        TextButton(onClick = { onReverseJournal(je) }) {
                                            Text("Reverse Entry", color = CrimsonAlert)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                val st = state.statements
                val trialBalanceRows = listOf(
                    "Total Debits" to MoneyUtils.formatBdt(st.trialBalanceDebitPaisa, lang),
                    "Total Credits" to MoneyUtils.formatBdt(st.trialBalanceCreditPaisa, lang),
                    "Ledger Status" to if (st.trialBalanceDebitPaisa == st.trialBalanceCreditPaisa) "BALANCED ✓" else "CHECK VARIANCE"
                )
                val pnlRows = listOf(
                    "Net Sales Revenue" to MoneyUtils.formatBdt(st.totalRevenuePaisa, lang),
                    "Less: Cost of Goods Sold (COGS)" to MoneyUtils.formatBdt(st.totalCogsPaisa, lang),
                    "Gross Profit" to MoneyUtils.formatBdt(st.grossProfitPaisa, lang),
                    "Less: Operating Expenses" to MoneyUtils.formatBdt(st.totalOperatingExpensesPaisa, lang),
                    "Net Profit / (Loss)" to MoneyUtils.formatBdt(st.netProfitPaisa, lang)
                )
                val balanceSheetRows = listOf(
                    "Total Assets" to MoneyUtils.formatBdt(st.totalAssetsPaisa, lang),
                    "Total Liabilities" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa, lang),
                    "Owner's Equity + Net Profit" to MoneyUtils.formatBdt(st.totalEquityWithProfitPaisa, lang),
                    "Liabilities + Equity" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa + st.totalEquityWithProfitPaisa, lang)
                )
                val cashFlowRows = listOf(
                    "Customer Cash Inflows" to MoneyUtils.formatBdt(st.cashInflowPaisa, lang),
                    "Vendor & Expense Outflows" to MoneyUtils.formatBdt(st.cashOutflowPaisa, lang),
                    "Net Cash Flow" to MoneyUtils.formatBdt(st.netCashFlowPaisa, lang)
                )

                fun exportPdf(title: String, sections: List<Pair<String, List<Pair<String, String>>>>) {
                    ExportManager.exportFinancialStatementsPdfAndShare(
                        context = context,
                        shop = state.activeShop,
                        reportTitle = title,
                        sections = sections
                    ).onFailure { err ->
                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }

                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Button(
                            onClick = {
                                exportPdf(
                                    title = "Financial Statements",
                                    sections = listOf(
                                        "Trial Balance" to trialBalanceRows,
                                        "Profit & Loss (Income Statement)" to pnlRows,
                                        "Balance Sheet" to balanceSheetRows,
                                        "Cash Flow Summary" to cashFlowRows
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("export_all_statements_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export All Statements (PDF)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    item {
                        StatementCard(
                            title = "Trial Balance",
                            rows = trialBalanceRows,
                            onExportPdf = { exportPdf("Trial Balance", listOf("Trial Balance" to trialBalanceRows)) },
                            exportTestTag = "export_trial_balance_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = "Profit & Loss (Income Statement)",
                            rows = pnlRows,
                            onExportPdf = { exportPdf("Profit and Loss Statement", listOf("Profit & Loss (Income Statement)" to pnlRows)) },
                            exportTestTag = "export_pnl_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = "Balance Sheet",
                            rows = balanceSheetRows,
                            onExportPdf = { exportPdf("Balance Sheet", listOf("Balance Sheet" to balanceSheetRows)) },
                            exportTestTag = "export_balance_sheet_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = "Cash Flow Summary",
                            rows = cashFlowRows,
                            onExportPdf = { exportPdf("Cash Flow Summary", listOf("Cash Flow Summary" to cashFlowRows)) },
                            exportTestTag = "export_cash_flow_pdf"
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    // Add Custom Ledger Account Dialog
    if (showAddAccountDialog) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var acctType by remember { mutableStateOf(AccountType.ASSET) }
        var subType by remember { mutableStateOf("BANK") }
        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            title = { Text("Add Ledger Account") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code, onValueChange = { code = it },
                        label = { Text("Account Code * (e.g., 1025)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_account_code_input")
                    )
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Account Name * (e.g., City Bank)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_account_name_input")
                    )
                    Text("Account Type", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountType.entries.forEach { t ->
                            FilterChip(selected = acctType == t, onClick = { acctType = t }, label = { Text(t.name) })
                        }
                    }
                    OutlinedTextField(
                        value = subType, onValueChange = { subType = it },
                        label = { Text("Sub-Type (e.g., BANK, MFS, CASH, EXPENSE)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = code.isNotBlank() && name.isNotBlank(),
                    onClick = {
                        onAddAccount(code, name, acctType, subType)
                        showAddAccountDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_account_button")
                ) { Text("Create Account") }
            },
            dismissButton = { TextButton(onClick = { showAddAccountDialog = false }) { Text("Cancel") } }
        )
    }

    // Confirm Remove Custom Ledger Account Dialog (only when 0 transactions & 0 balance)
    accountPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountPendingDelete = null },
            title = { Text("Delete Account ${target.code}?") },
            text = {
                Text("Permanently delete '${target.name}' from Chart of Accounts? This account has no transactions and a ৳0.00 balance.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteAccount(target.id)
                        accountPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) { Text("Delete Account") }
            },
            dismissButton = { TextButton(onClick = { accountPendingDelete = null }) { Text("Cancel") } }
        )
    }

    // Informative Dialog when Account Already Has Transactions
    blockedDeleteAccount?.let { target ->
        AlertDialog(
            onDismissRequest = { blockedDeleteAccount = null },
            title = { Text("Cannot Delete ${target.code}") },
            text = {
                Text("'${target.name}' already has recorded transactions or a non-zero balance (${MoneyUtils.formatBdt(target.balancePaisa, lang)}). Only accounts with zero transactions can be deleted.")
            },
            confirmButton = {
                Button(onClick = { blockedDeleteAccount = null }) { Text("OK") }
            }
        )
    }

    // Confirm Single / Bulk Journal Delete Dialog
    if (pendingDeleteJournalIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteJournalIds = emptyList() },
            title = { Text("Delete ${pendingDeleteJournalIds.size} Journal Entry(ies)?") },
            text = {
                Text("Deleting posted journal entries will automatically roll back their debit/credit impact on ledger account balances to keep the Trial Balance balanced.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteJournals(pendingDeleteJournalIds)
                        selectedJournalIds = selectedJournalIds - pendingDeleteJournalIds.toSet()
                        if (selectedJournalIds.isEmpty()) journalSelectionMode = false
                        pendingDeleteJournalIds = emptyList()
                    },
                    modifier = Modifier.testTag("confirm_delete_journals_button")
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteJournalIds = emptyList() }) { Text("Cancel") } }
        )
    }

    if (showJournalDialog) {
        var debitCode by remember { mutableStateOf(ChartOfAccountsDefaults.CASH) }
        var creditCode by remember { mutableStateOf(ChartOfAccountsDefaults.EQUITY) }
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJournalDialog = false },
            title = { Text("Post Balanced Journal Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Debit Account", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { a ->
                            FilterChip(selected = debitCode == a.code, onClick = { debitCode = a.code }, label = { Text("${a.code} ${a.name.take(12)}") })
                        }
                    }
                    Text("Credit Account", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { a ->
                            FilterChip(selected = creditCode == a.code, onClick = { creditCode = a.code }, label = { Text("${a.code} ${a.name.take(12)}") })
                        }
                    }
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it },
                        label = { Text("Amount (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Narration / Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amountText)
                    if (amt > 0L && desc.isNotBlank() && debitCode != creditCode) {
                        onPostManualJournal(debitCode, creditCode, amt, desc)
                        showJournalDialog = false
                    }
                }) { Text("Post Entry") }
            },
            dismissButton = { TextButton(onClick = { showJournalDialog = false }) { Text("Cancel") } }
        )
    }

    if (showTransferDialog) {
        var fromCode by remember { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        var toCode by remember { mutableStateOf(paymentMethods.getOrNull(1)?.code ?: paymentMethods.firstOrNull()?.code ?: "BANK") }
        var amtText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("Internal fund transfer") }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Internal Fund Transfer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("From Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = fromCode == pm.code, onClick = { fromCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                    Text("To Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = toCode == pm.code, onClick = { toCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                    OutlinedTextField(
                        value = amtText, onValueChange = { amtText = it },
                        label = { Text("Amount (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amtText)
                    if (amt > 0L && fromCode != toCode) {
                        onTransferFunds(fromCode, toCode, amt, note)
                        showTransferDialog = false
                    }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ExpensesScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onCreateExpense: (category: String, desc: String, amountPaisa: Long, method: String, receiptRef: String, payNow: Boolean) -> Unit,
    onAdvanceExpense: (expenseId: String, action: String, methodCode: String) -> Unit,
    onDeleteExpenses: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteExpenses = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_EXPENSES, state.activeShop.rolePermissions)
    var showAddDialog by remember { mutableStateOf(false) }
    var payingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }

    // Single & Multi-Select Delete for Expenses
    var selectionMode by remember { mutableStateOf(false) }
    var selectedExpenseIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }

    Scaffold(
        topBar = {
            SubScreenTopBar(
                title = ErpStrings.expenses(lang),
                onBack = onBack,
                actions = {
                    if (state.expenses.isNotEmpty() && canDeleteExpenses) {
                        TextButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedExpenseIds = emptySet()
                            },
                            modifier = Modifier.testTag("expenses_select_mode_button")
                        ) {
                            Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (selectionMode) "Done" else "Select")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("add_expense_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Expense")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectionMode && canDeleteExpenses) {
                item {
                    Surface(
                        color = CrimsonAlert.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${selectedExpenseIds.size} selected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    selectedExpenseIds = if (selectedExpenseIds.size == state.expenses.size) emptySet()
                                    else state.expenses.map { it.id }.toSet()
                                }) {
                                    Text(if (selectedExpenseIds.size == state.expenses.size) "Clear" else "Select All")
                                }
                                Button(
                                    enabled = selectedExpenseIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                    onClick = { pendingDeleteIds = selectedExpenseIds.toList() },
                                    modifier = Modifier.testTag("expenses_bulk_delete_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete (${selectedExpenseIds.size})")
                                }
                            }
                        }
                    }
                }
            }

            if (state.expenses.isEmpty()) {
                item {
                    EmptyStateCard(Icons.AutoMirrored.Filled.ReceiptLong, "No expenses logged", "Record shop rent, electricity, salary, or transport expenses with automatic double-entry posting.")
                }
            } else {
                items(state.expenses, key = { it.id }) { exp ->
                    val isChecked = exp.id in selectedExpenseIds
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable(enabled = selectionMode) {
                            selectedExpenseIds = if (isChecked) selectedExpenseIds - exp.id else selectedExpenseIds + exp.id
                        }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedExpenseIds = if (checked) selectedExpenseIds + exp.id else selectedExpenseIds - exp.id
                                        }
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("${exp.expenseNumber} • ${exp.category}", style = MaterialTheme.typography.titleSmall)
                                    Text(exp.description.ifBlank { "No description" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(exp.status, statusColorFor(exp.status))
                                    if (!selectionMode && canDeleteExpenses) {
                                        IconButton(
                                            onClick = { pendingDeleteIds = listOf(exp.id) },
                                            modifier = Modifier.size(36.dp).testTag("delete_expense_${exp.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete Expense", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(MoneyUtils.formatDateTime(exp.dateEpochMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${MoneyUtils.formatBdt(exp.amountPaisa, lang)} (${exp.paymentMethod})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = CrimsonAlert
                                )
                            }
                            if (!selectionMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (exp.status == ExpenseStatus.SUBMITTED.name || exp.status == ExpenseStatus.DRAFT.name) {
                                        Button(onClick = { onAdvanceExpense(exp.id, "APPROVE", "CASH") }) { Text("Approve") }
                                        OutlinedButton(onClick = { onAdvanceExpense(exp.id, "REJECT", "CASH") }) { Text("Reject") }
                                    }
                                    if (exp.status == ExpenseStatus.APPROVED.name || exp.status == ExpenseStatus.UNPAID.name) {
                                        Button(onClick = { payingExpense = exp }) { Text("Pay Expense") }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            ExportManager.exportExpensePdfAndShare(context, state.activeShop, exp, lang).onFailure { err ->
                                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.testTag("pdf_expense_${exp.id}")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF")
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

    if (pendingDeleteIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = emptyList() },
            title = { Text("Delete ${pendingDeleteIds.size} Expense Record(s)?") },
            text = { Text("This permanently deletes the selected expense(s) along with ALL related journal entries and payments — automatically rolling back Cash/Bank/MFS and expense ledger balances. This action cannot be undone.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteExpenses(pendingDeleteIds)
                        selectedExpenseIds = selectedExpenseIds - pendingDeleteIds.toSet()
                        if (selectedExpenseIds.isEmpty()) selectionMode = false
                        pendingDeleteIds = emptyList()
                    },
                    modifier = Modifier.testTag("confirm_delete_expenses_button")
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteIds = emptyList() }) { Text("Cancel") } }
        )
    }

    payingExpense?.let { exp ->
        var methodCode by remember(exp.id) { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        AlertDialog(
            onDismissRequest = { payingExpense = null },
            title = { Text("Pay Expense — ${exp.expenseNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${exp.category}: ${MoneyUtils.formatBdt(exp.amountPaisa, lang)}", style = MaterialTheme.typography.titleSmall)
                    Text("Select Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = methodCode == pm.code, onClick = { methodCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAdvanceExpense(exp.id, "PAY", methodCode)
                    payingExpense = null
                }) { Text("Post Payment") }
            },
            dismissButton = { TextButton(onClick = { payingExpense = null }) { Text("Cancel") } }
        )
    }

    if (showAddDialog) {
        var category by remember { mutableStateOf(ChartOfAccountsDefaults.EXPENSE_CATEGORIES.first()) }
        var amountText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        var desc by remember { mutableStateOf("") }
        var receiptRef by remember { mutableStateOf("") }
        var payNow by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Shop Expense") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChartOfAccountsDefaults.EXPENSE_CATEGORIES.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it },
                        label = { Text("Amount (BDT ৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Text("Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = method == pm.code, onClick = { method = pm.code }, label = { Text(pm.label) })
                        }
                        FilterChip(selected = method == "UNPAID", onClick = { method = "UNPAID" }, label = { Text("Unpaid / Accrued") })
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = receiptRef, onValueChange = { receiptRef = it }, label = { Text("Receipt / Voucher Ref") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = payNow, onCheckedChange = { payNow = it })
                        Text("Approve & Post Immediately (if authorized)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amountText)
                    if (amt > 0L) {
                        onCreateExpense(category, desc, amt, method, receiptRef, payNow)
                        showAddDialog = false
                    }
                }) { Text("Save Expense") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
private fun StatementCard(
    title: String,
    rows: List<Pair<String, String>>,
    onExportPdf: (() -> Unit)? = null,
    exportTestTag: String? = null
) {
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
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (onExportPdf != null) {
                    TextButton(
                        onClick = onExportPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = if (exportTestTag != null) Modifier.testTag(exportTestTag) else Modifier
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export $title PDF", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            HorizontalDivider()
            rows.forEachIndexed { idx, (label, value) ->
                val isLast = idx == rows.lastIndex
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        label,
                        style = if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal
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

private enum class JournalFilterCategory(val label: String) {
    ALL("All"),
    SALES("Sales"),
    PURCHASE("Purchase"),
    EXPENSES("Expenses"),
    PAYMENTS("Payments"),
    OPENING("Opening"),
    INVENTORY("Inventory"),
    MANUAL("Manual");

    fun matches(referenceType: String): Boolean {
        val ref = referenceType.trim().uppercase()
        return when (this) {
            ALL -> true
            SALES -> ref == "POS_SALE" || ref == "SALES_DELIVERY" || ref == "SALES_INVOICE" || ref == "SALES_RETURN" || ref.startsWith("SALE")
            PURCHASE -> ref == "PURCHASE_RECEIPT" || ref == "VENDOR_BILL" || ref == "PURCHASE_RETURN" || ref.startsWith("PURCHASE")
            EXPENSES -> ref == "EXPENSE" || ref == "EXPENSE_PAYMENT" || ref.startsWith("EXPENSE")
            PAYMENTS -> ref == "CUSTOMER_PAYMENT" || ref == "VENDOR_PAYMENT" || ref == "INTERNAL_TRANSFER"
            OPENING -> ref == "OPENING" || ref == "OPENING_STOCK" || ref == "OPENING_CONTACT" || ref.startsWith("OPENING")
            INVENTORY -> ref == "STOCK_ADJUSTMENT" || ref == "ADJUSTMENT" || ref == "TRANSFER"
            MANUAL -> ref == "MANUAL" || ref == "REVERSAL"
        }
    }
}

