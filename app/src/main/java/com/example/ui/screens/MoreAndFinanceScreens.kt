package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.LedgerAccount
import com.example.data.remote.ExportManager
import com.example.domain.AccountType
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.DashboardPeriod
import com.example.domain.ErpStrings
import com.example.domain.ExpenseStatus
import com.example.domain.InventoryReportEngine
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
        Triple("settings", ErpStrings.settings(lang), "Shops, User Access, Language, Dark Mode, Backup & Account") to (Icons.Filled.Settings to IndigoAccent)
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
    initialTab: Int = 0,
    onBack: () -> Unit,
    onPostManualJournal: (debitCode: String, creditCode: String, amountPaisa: Long, description: String) -> Unit,
    onReverseJournal: (JournalEntry) -> Unit,
    onTransferFunds: (fromMethodCode: String, toMethodCode: String, amountPaisa: Long, note: String) -> Unit,
    onAddAccount: (code: String, name: String, accountType: AccountType, subType: String) -> Unit,
    onRenameAccount: (accountId: String, newName: String, reason: String) -> Unit = { _, _, _ -> },
    onDeleteAccount: (accountId: String) -> Unit,
    onDeleteJournals: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteAccounting = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_ACCOUNTING, state.activeShop.rolePermissions)
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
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
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Accounts", maxLines = 1) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Journals", maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Statements", maxLines = 1) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Audit", maxLines = 1) })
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                        modifier = Modifier.size(40.dp).testTag("delete_account_${acct.code}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = if (hasTransactions) "Cannot delete ${acct.name} (has transactions)" else "Delete ${acct.name}",
                                            tint = if (hasTransactions) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f) else CrimsonAlert,
                                            modifier = Modifier.size(19.dp)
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
            3 -> {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Text(
                            "Accounting & System Audit Trail (${state.auditLogs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (state.auditLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                Icons.Filled.AccountBalance,
                                "No audit logs yet",
                                "Every transaction, edit, and deletion is recorded here."
                            )
                        }
                    } else {
                        items(state.auditLogs, key = { it.id }) { log ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${log.module} • ${log.action}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        StatusPill(log.actorRole, CobaltBlue)
                                    }
                                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                    if (log.reason.isNotBlank()) {
                                        Text("Reason: ${log.reason}", style = MaterialTheme.typography.labelSmall, color = RoyalBlue)
                                    }
                                    log.createdAt?.toDate()?.time?.let { t ->
                                        Text(MoneyUtils.formatDateTime(t), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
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

    // Confirm Delete Ledger Account (only when 0 transactions & 0 balance)
    accountPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountPendingDelete = null },
            title = { Text("Delete Account ${target.code}?") },
            text = {
                Text("Permanently remove '${target.name}' from the Chart of Accounts? This account has zero transactions and a ৳0.00 balance.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteAccount(target.id)
                        accountPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) { Text("Delete") }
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

    // Confirm Single / Bulk Journal Deletion
    if (pendingDeleteJournalIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteJournalIds = emptyList() },
            title = { Text("Delete ${pendingDeleteJournalIds.size} Journal Entry(ies)?") },
            text = {
                Text("Deleting posted journal entries automatically rolls back their debit/credit impact on ledger account balances so the Trial Balance remains balanced.")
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
                ) { Text("Delete") }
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
    onUpdateExpense: (expenseId: String, description: String, receiptRef: String, paymentMethod: String, reason: String) -> Unit = { _, _, _, _, _ -> },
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

    // Mini Dashboard & Filter State
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var monthFilter by remember { mutableStateOf("ALL") }
    var categoryFilter by remember { mutableStateOf("ALL") }

    val monthOptions = remember(state.expenses) {
        InventoryReportEngine.collectMonthOptions(state.expenses.map { it.dateEpochMs })
    }
    val categoryCounts = remember(state.expenses) {
        state.expenses
            .groupBy { it.category.ifBlank { "General" } }
            .mapValues { it.value.size }
            .toList()
            .sortedByDescending { it.second }
    }
    val nonRejectedExpenses = remember(state.expenses) {
        state.expenses.filter { it.status != ExpenseStatus.REJECTED.name }
    }
    val todayExpenses = remember(nonRejectedExpenses) {
        val (todayStart, todayEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.TODAY)
        nonRejectedExpenses.filter { it.dateEpochMs in todayStart..todayEnd }
    }
    val todayExpensePaisa = remember(todayExpenses) { todayExpenses.sumOf { it.amountPaisa } }
    val thisMonthExpensePaisa = remember(nonRejectedExpenses) {
        val (monthStart, monthEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.THIS_MONTH)
        nonRejectedExpenses.filter { it.dateEpochMs in monthStart..monthEnd }.sumOf { it.amountPaisa }
    }
    val paidExpenses = remember(state.expenses) { state.expenses.filter { it.status == ExpenseStatus.PAID.name } }
    val paidExpensePaisa = remember(paidExpenses) { paidExpenses.sumOf { it.amountPaisa } }
    val pendingExpenses = remember(state.expenses) {
        state.expenses.filter {
            it.status == ExpenseStatus.SUBMITTED.name ||
                it.status == ExpenseStatus.DRAFT.name ||
                it.status == ExpenseStatus.APPROVED.name ||
                it.status == ExpenseStatus.UNPAID.name
        }
    }
    val pendingExpensePaisa = remember(pendingExpenses) { pendingExpenses.sumOf { it.amountPaisa } }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        statusFilter != "ALL" ||
        monthFilter != "ALL" ||
        categoryFilter != "ALL"

    val filteredExpenses = remember(state.expenses, searchQuery, statusFilter, monthFilter, categoryFilter) {
        val q = searchQuery.trim()
        state.expenses.filter { exp ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "PENDING" -> exp.status == ExpenseStatus.SUBMITTED.name ||
                    exp.status == ExpenseStatus.DRAFT.name ||
                    exp.status == ExpenseStatus.APPROVED.name ||
                    exp.status == ExpenseStatus.UNPAID.name
                else -> exp.status == statusFilter
            }
            val matchMonth = InventoryReportEngine.matchesMonth(exp.dateEpochMs, monthFilter)
            val matchCategory = categoryFilter == "ALL" ||
                exp.category.ifBlank { "General" }.equals(categoryFilter, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                exp.expenseNumber.contains(q, ignoreCase = true) ||
                exp.category.contains(q, ignoreCase = true) ||
                exp.description.contains(q, ignoreCase = true) ||
                exp.receiptRef.contains(q, ignoreCase = true) ||
                exp.paymentMethod.contains(q, ignoreCase = true)
            matchStatus && matchMonth && matchCategory && matchQuery
        }
    }
    val filteredTotalPaisa = remember(filteredExpenses) {
        filteredExpenses.filter { it.status != ExpenseStatus.REJECTED.name }.sumOf { it.amountPaisa }
    }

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
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Mini Dashboard Banner (Today, This Month, Paid & Pending Breakdown)
            item(key = "expense_mini_dashboard") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().testTag("expense_mini_dashboard")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(RoyalBlue, CobaltBlue)))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Today's Expenses",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(todayExpensePaisa, lang),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${todayExpenses.size} Today • ${state.expenses.size} Total Records",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.86f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val isPendingSelected = statusFilter == "PENDING"
                                Surface(
                                    onClick = {
                                        if (pendingExpenses.isNotEmpty()) {
                                            statusFilter = if (isPendingSelected) "ALL" else "PENDING"
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (pendingExpenses.isNotEmpty()) {
                                        if (isPendingSelected) Color(0xFFF59E0B).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.18f)
                                    } else {
                                        Color(0xFF34D399).copy(alpha = 0.25f)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (pendingExpenses.isNotEmpty()) Color(0xFFFDE68A) else Color(0xFF34D399)
                                                )
                                        )
                                        Text(
                                            text = if (pendingExpenses.isNotEmpty()) "${pendingExpenses.size} Pending" else "All Paid",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // 3-Column Mini KPI Strip (This Month, Paid, Pending — tappable to quick-filter)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        statusFilter = "ALL"
                                        categoryFilter = "ALL"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_month")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(thisMonthExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "This Month",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                val paidSelected = statusFilter == ExpenseStatus.PAID.name
                                Surface(
                                    onClick = {
                                        statusFilter = if (paidSelected) "ALL" else ExpenseStatus.PAID.name
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (paidSelected) Color(0xFF34D399).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (paidSelected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_paid")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(paidExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color(0xFFA7F3D0),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Paid (${paidExpenses.size})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                val pendingSelected = statusFilter == "PENDING"
                                Surface(
                                    onClick = {
                                        statusFilter = if (pendingSelected) "ALL" else "PENDING"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (pendingSelected) Color(0xFFF59E0B).copy(alpha = 0.32f) else Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (pendingSelected) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_pending")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(pendingExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color(0xFFFDE68A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Pending (${pendingExpenses.size})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Side-by-Side Search + Status Filter + Month Filter + Category Pills
            item(key = "expenses_filter_bar") {
                var statusMenuExpanded by remember { mutableStateOf(false) }
                var monthMenuExpanded by remember { mutableStateOf(false) }

                val statusChipText = when (statusFilter) {
                    "ALL" -> "Status"
                    "PENDING" -> "Pending"
                    ExpenseStatus.PAID.name -> "Paid"
                    ExpenseStatus.SUBMITTED.name -> "Submitted"
                    ExpenseStatus.APPROVED.name -> "Approved"
                    ExpenseStatus.UNPAID.name -> "Unpaid"
                    ExpenseStatus.REJECTED.name -> "Rejected"
                    else -> statusFilter
                }
                val statusAccent = when (statusFilter) {
                    ExpenseStatus.PAID.name -> EmeraldSuccess
                    ExpenseStatus.REJECTED.name -> CrimsonAlert
                    "PENDING", ExpenseStatus.SUBMITTED.name, ExpenseStatus.UNPAID.name -> AmberWarning
                    ExpenseStatus.APPROVED.name -> CobaltBlue
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val monthChipText = if (monthFilter == "ALL") {
                    "Month"
                } else {
                    InventoryReportEngine.formatMonthLabel(monthFilter)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Compact Search Input
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search expenses",
                                    tint = if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search #, category...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(RoyalBlue),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("expense_search_input")
                                    )
                                }
                                if (searchQuery.isNotBlank()) {
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact Status Dropdown Pill
                        Box {
                            val isStatusActive = statusFilter != "ALL"
                            Surface(
                                onClick = { statusMenuExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isStatusActive) statusAccent.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isStatusActive) statusAccent else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("expense_status_filter")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = statusChipText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isStatusActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isStatusActive) statusAccent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Filter by status",
                                        tint = if (isStatusActive) statusAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = statusMenuExpanded,
                                onDismissRequest = { statusMenuExpanded = false }
                            ) {
                                listOf(
                                    Triple("ALL", "All Status (${state.expenses.size})", MaterialTheme.colorScheme.onSurface),
                                    Triple(ExpenseStatus.PAID.name, "Paid (${paidExpenses.size})", EmeraldSuccess),
                                    Triple("PENDING", "Pending (${pendingExpenses.size})", AmberWarning),
                                    Triple(ExpenseStatus.SUBMITTED.name, "Submitted", AmberWarning),
                                    Triple(ExpenseStatus.APPROVED.name, "Approved", CobaltBlue),
                                    Triple(ExpenseStatus.UNPAID.name, "Unpaid", AmberWarning),
                                    Triple(ExpenseStatus.REJECTED.name, "Rejected", CrimsonAlert)
                                ).forEach { (key, label, tint) ->
                                    val selected = statusFilter == key
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            statusFilter = key
                                            statusMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Compact Month Dropdown Pill
                        Box {
                            val isMonthActive = monthFilter != "ALL"
                            Surface(
                                onClick = { monthMenuExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMonthActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("expense_month_filter")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = monthChipText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isMonthActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Filter by month",
                                        tint = if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = monthMenuExpanded,
                                onDismissRequest = { monthMenuExpanded = false }
                            ) {
                                monthOptions.forEach { (monthKey, monthLabel) ->
                                    val selected = monthFilter == monthKey
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                monthLabel,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            monthFilter = monthKey
                                            monthMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Compact Scrollable Category Pills
                    if (categoryCounts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allCatSelected = categoryFilter == "ALL"
                            Surface(
                                onClick = { categoryFilter = "ALL" },
                                shape = RoundedCornerShape(999.dp),
                                color = if (allCatSelected) RoyalBlue else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (allCatSelected) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.testTag("expense_cat_all")
                            ) {
                                Text(
                                    text = "All (${state.expenses.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (allCatSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (allCatSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            categoryCounts.forEach { (catName, count) ->
                                val selected = categoryFilter.equals(catName, ignoreCase = true)
                                Surface(
                                    onClick = { categoryFilter = if (selected) "ALL" else catName },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) RoyalBlue else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.testTag("expense_cat_${catName.lowercase().replace(" ", "_")}")
                                ) {
                                    Text(
                                        text = "$catName ($count)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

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
                                    val visibleIds = filteredExpenses.map { it.id }.toSet()
                                    selectedExpenseIds = if (visibleIds.isNotEmpty() && visibleIds.all { it in selectedExpenseIds }) {
                                        selectedExpenseIds - visibleIds
                                    } else {
                                        selectedExpenseIds + visibleIds
                                    }
                                }) {
                                    val allVisibleSelected = filteredExpenses.isNotEmpty() && filteredExpenses.all { it.id in selectedExpenseIds }
                                    Text(if (allVisibleSelected) "Clear" else "Select All")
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

            // 3. List Header with Count + Filtered Sum + Reset
            item(key = "expenses_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Expenses",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (hasActiveFilters) "${filteredExpenses.size} of ${state.expenses.size}" else "${state.expenses.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasActiveFilters) {
                            Text(
                                text = MoneyUtils.formatBdt(filteredTotalPaisa, lang, compact = true),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = CrimsonAlert
                            )
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                TextButton(
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "ALL"
                                        monthFilter = "ALL"
                                        categoryFilter = "ALL"
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp).testTag("expense_reset_filters")
                                ) {
                                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            Text(
                                text = "Total: ${MoneyUtils.formatBdt(filteredTotalPaisa, lang, compact = true)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (filteredExpenses.isEmpty()) {
                item {
                    EmptyStateCard(
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        if (hasActiveFilters) "No matching expenses" else "No expenses logged",
                        if (hasActiveFilters) "Try adjusting your search, status, month, or category filter."
                        else "Record shop rent, electricity, salary, or transport expenses with automatic double-entry posting."
                    )
                }
            } else {
                items(filteredExpenses, key = { it.id }) { exp ->
                    val isChecked = exp.id in selectedExpenseIds
                    val accentColor = statusColorFor(exp.status)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = selectionMode) {
                                selectedExpenseIds = if (isChecked) selectedExpenseIds - exp.id else selectedExpenseIds + exp.id
                            }
                            .testTag("expense_card_${exp.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left color-coded status accent bar (matches Sales/Purchase/Inventory cards)
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(accentColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Header Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (selectionMode) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedExpenseIds = if (checked) selectedExpenseIds + exp.id else selectedExpenseIds - exp.id
                                            },
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = "${exp.expenseNumber} • ${exp.category}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(MoneyUtils.formatDateTime(exp.dateEpochMs))
                                                if (exp.receiptRef.isNotBlank()) {
                                                    append(" • Ref: ")
                                                    append(exp.receiptRef)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (exp.description.isNotBlank()) {
                                            Text(
                                                text = exp.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        StatusPill(exp.status.replace("_", " "), accentColor)
                                        if (!selectionMode && canDeleteExpenses) {
                                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                                IconButton(
                                                    onClick = { pendingDeleteIds = listOf(exp.id) },
                                                    modifier = Modifier.size(30.dp).testTag("delete_expense_${exp.id}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Expense", tint = CrimsonAlert, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Compact Inline Amount & Method Strip (matches Sales/Purchase/Inventory)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        InlineAmountPair(
                                            label = "Amount:",
                                            value = MoneyUtils.formatBdt(exp.amountPaisa, lang),
                                            valueColor = CrimsonAlert
                                        )
                                        InlineAmountPair(
                                            label = "Method:",
                                            value = exp.paymentMethod.ifBlank { "CASH" },
                                            valueColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Compact Action Row
                                if (!selectionMode) {
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                            val btnShape = RoundedCornerShape(9.dp)
                                            if (exp.status == ExpenseStatus.SUBMITTED.name || exp.status == ExpenseStatus.DRAFT.name) {
                                                Button(
                                                    onClick = { onAdvanceExpense(exp.id, "APPROVE", "CASH") },
                                                    shape = btnShape,
                                                    contentPadding = compactPadding,
                                                    modifier = Modifier.height(30.dp)
                                                ) { Text("Approve", style = MaterialTheme.typography.labelMedium) }
                                                OutlinedButton(
                                                    onClick = { onAdvanceExpense(exp.id, "REJECT", "CASH") },
                                                    shape = btnShape,
                                                    contentPadding = compactPadding,
                                                    modifier = Modifier.height(30.dp)
                                                ) { Text("Reject", style = MaterialTheme.typography.labelMedium) }
                                            }
                                            if (exp.status == ExpenseStatus.APPROVED.name || exp.status == ExpenseStatus.UNPAID.name) {
                                                Button(
                                                    onClick = { payingExpense = exp },
                                                    shape = btnShape,
                                                    contentPadding = compactPadding,
                                                    modifier = Modifier.height(30.dp)
                                                ) { Text("Pay Expense", style = MaterialTheme.typography.labelMedium) }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    ExportManager.exportExpensePdfAndShare(context, state.activeShop, exp, lang).onFailure { err ->
                                                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                shape = btnShape,
                                                contentPadding = compactPadding,
                                                modifier = Modifier.height(30.dp).testTag("pdf_expense_${exp.id}")
                                            ) {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("PDF", style = MaterialTheme.typography.labelMedium)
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

    // Confirm Single / Bulk Expense Deletion
    if (pendingDeleteIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = emptyList() },
            title = { Text("Delete ${pendingDeleteIds.size} Expense Record(s)?") },
            text = {
                Text("This permanently deletes the selected expense(s) along with ALL related journal entries and payments — automatically rolling back Cash/Bank/MFS and expense ledger balances.")
            },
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
                ) { Text("Delete") }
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
