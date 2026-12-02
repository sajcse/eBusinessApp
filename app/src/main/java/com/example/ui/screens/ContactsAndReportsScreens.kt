package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Contact
import com.example.data.remote.ExportManager
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.CurrentStockReportResult
import com.example.domain.ErpStrings
import com.example.domain.FinancialStatementEngine
import com.example.domain.InventoryEngine
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.MovementFilterType
import com.example.domain.MovementReportResult
import com.example.domain.StockStatusFilter
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.state.ErpUiState
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily

/**
 * Splits a contact's balance into (youWillGetPaisa, theyWillGetPaisa) so shop owners
 * immediately see who owes whom on both Customer and Vendor pages.
 * - Customer positive due -> You Will Get (Receivable); negative -> They Will Get (Advance/Payable).
 * - Vendor positive due -> They Will Get (Payable); negative -> You Will Get (Advance/Receivable).
 */
private fun contactBalanceSplit(contact: Contact): Pair<Long, Long> {
    val isVendor = contact.contactType.equals("VENDOR", ignoreCase = true)
    return if (isVendor) {
        val youGet = if (contact.currentDuePaisa < 0L) -contact.currentDuePaisa else 0L
        val theyGet = if (contact.currentDuePaisa > 0L) contact.currentDuePaisa else 0L
        youGet to theyGet
    } else {
        val youGet = if (contact.currentDuePaisa > 0L) contact.currentDuePaisa else 0L
        val theyGet = if (contact.currentDuePaisa < 0L) -contact.currentDuePaisa else 0L
        youGet to theyGet
    }
}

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
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val isVendor = contactType == "VENDOR"
    val title = if (isVendor) ErpStrings.vendors(lang) else ErpStrings.customers(lang)
    val baseList = if (isVendor) state.vendors else state.customers

    var query by remember { mutableStateOf("") }
    var updatedByFilter by remember(state.activeShop.id, contactType) { mutableStateOf("ALL") }
    var showEditor by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<Contact?>(null) }
    var settleContact by remember { mutableStateOf<Contact?>(null) }

    val updatedByOptions = remember(baseList, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = baseList.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }

    val filtered = remember(baseList, query, updatedByFilter) {
        baseList.filter { c ->
            val matchQuery = query.isBlank() ||
                c.name.contains(query, true) ||
                c.mobile.contains(query, true) ||
                c.lastUpdatedBy.contains(query, true)
            val matchUpdatedBy = matchesUpdatedBy(c.lastUpdatedBy, updatedByFilter)
            matchQuery && matchUpdatedBy
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { SubScreenTopBar(title = title, onBack = onBack) },
        floatingActionButton = {
            SmallFloatingActionButton(
                onClick = { showEditor = true },
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.testTag("add_contact_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add $contactType",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item(key = "contacts_toolbar_row") {
                var filterExpanded by remember { mutableStateOf(false) }
                val filterActive = updatedByFilter != "ALL"
                val filterDisplayLabel = if (filterActive) updatedByFilter else ErpStrings.tr(lang, "All", "সব")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactSearchBar(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = ErpStrings.tr(lang, "Search...", "খুঁজুন..."),
                        contentDescription = "Search contacts",
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = if (filterActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (filterActive) 1.2.dp else 1.dp,
                                color = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .clickable { filterExpanded = true }
                                .testTag("contacts_updated_by_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Filter by Updated By",
                                    tint = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = filterDisplayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (filterActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 84.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = filterExpanded,
                            onDismissRequest = { filterExpanded = false }
                        ) {
                            updatedByOptions.forEach { (key, label) ->
                                val selected = key == updatedByFilter
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        updatedByFilter = key
                                        filterExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Button(
                            onClick = {
                                if (isExporting) return@Button
                                isExporting = true
                                val snapshotFiltered = filtered
                                val snapshotShopName = state.activeShop.shopName
                                val snapshotQuery = query
                                val snapshotUpdatedBy = updatedByFilter
                                scope.launch {
                                    try {
                                        val (metaTriple, moneyTriple) = withContext(Dispatchers.Default) {
                                            val lt = if (isVendor) "Vendor List" else "Customer List"
                                            val hdr = listOf("Name", "Mobile", "Address", "Credit Limit (BDT)", "You Will Get (BDT)", "They Will Get (BDT)", "Status", "Updated By")
                                            var youSum = 0L
                                            var theySum = 0L
                                            val rws = snapshotFiltered.map { c ->
                                                val (youGet, theyGet) = contactBalanceSplit(c)
                                                youSum += youGet
                                                theySum += theyGet
                                                val statusText = when {
                                                    youGet > 0L -> "You Get"
                                                    theyGet > 0L -> "They Get"
                                                    else -> "Settled"
                                                }
                                                listOf(
                                                    c.name,
                                                    c.mobile.ifBlank { "—" },
                                                    c.address.ifBlank { "—" },
                                                    MoneyUtils.formatBdt(c.creditLimitPaisa, lang, false),
                                                    MoneyUtils.formatBdt(youGet, lang, false),
                                                    MoneyUtils.formatBdt(theyGet, lang, false),
                                                    statusText,
                                                    c.lastUpdatedBy.ifBlank { "—" }
                                                )
                                            }
                                            val ft = buildList {
                                                if (snapshotQuery.isNotBlank()) add("Search: \"${snapshotQuery.trim()}\"")
                                                if (snapshotUpdatedBy != "ALL") add("Updated By: $snapshotUpdatedBy")
                                            }.joinToString(" • ").ifBlank { "All ${if (isVendor) "Vendors" else "Customers"}" }
                                            Triple(lt, hdr, rws) to Triple(youSum, theySum, ft)
                                        }
                                        val (listTitle, headers, rows) = metaTriple
                                        val (totalYouGet, totalTheyGet, filterText) = moneyTriple
                                        ExportManager.exportReportPdfAndShareAsync(
                                            context = context,
                                            shopName = snapshotShopName,
                                            reportTitle = listTitle,
                                            headers = headers,
                                            rows = rows,
                                            filterSummary = filterText,
                                            summaryMetrics = listOf(
                                                (if (isVendor) "Total Vendors" else "Total Customers") to snapshotFiltered.size.toString(),
                                                "You Will Get" to MoneyUtils.formatBdt(totalYouGet, lang),
                                                "They Will Get" to MoneyUtils.formatBdt(totalTheyGet, lang)
                                            ),
                                            columnWeights = listOf(1.35f, 0.95f, 1.3f, 0.9f, 0.95f, 0.95f, 0.7f, 0.9f),
                                            landscape = true
                                        ).onFailure { err ->
                                            Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            },
                            enabled = filtered.isNotEmpty() && !isExporting,
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("export_${contactType.lowercase()}_list_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export $title PDF", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            item(key = "contacts_balance_summary") {
                val (totalYouGet, totalTheyGet) = remember(filtered) {
                    var you = 0L
                    var they = 0L
                    for (c in filtered) {
                        val (y, t) = contactBalanceSplit(c)
                        you += y
                        they += t
                    }
                    you to they
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("contacts_balance_summary")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("contacts_summary_you_get")
                        ) {
                            Text(
                                text = "${ErpStrings.tr(lang, "You Will Get", "আমি পাবো")}:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldSuccess,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = MoneyUtils.formatBdt(totalYouGet, lang),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = EmeraldSuccess,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(14.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("contacts_summary_they_get")
                        ) {
                            Text(
                                text = "${ErpStrings.tr(lang, "They Will Get", "সে পাবে")}:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = CrimsonAlert,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = MoneyUtils.formatBdt(totalTheyGet, lang),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = CrimsonAlert,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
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
                    val (youWillGetPaisa, theyWillGetPaisa) = contactBalanceSplit(contact)
                    val statusLabel = when {
                        youWillGetPaisa > 0L -> "${ErpStrings.tr(lang, "You Get", "আমি পাবো")} ${MoneyUtils.formatBdt(youWillGetPaisa, lang, compact = true)}"
                        theyWillGetPaisa > 0L -> "${ErpStrings.tr(lang, "They Get", "সে পাবে")} ${MoneyUtils.formatBdt(theyWillGetPaisa, lang, compact = true)}"
                        else -> ErpStrings.tr(lang, "Settled", "পরিশোধিত")
                    }
                    val statusColor = when {
                        youWillGetPaisa > 0L -> EmeraldSuccess
                        theyWillGetPaisa > 0L -> CrimsonAlert
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selectedContact = contact }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Row 1: Name + Status Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                StatusPill(
                                    text = statusLabel,
                                    color = statusColor
                                )
                            }
                            // Row 2: Phone • Address (single compact line)
                            Text(
                                text = "${contact.mobile.ifBlank { "No phone" }} • ${contact.address.ifBlank { "Dhaka" }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // Row 3: Inline "You Will Get: X   They Will Get: Y" strip
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val youColor = if (youWillGetPaisa > 0L) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    val theyColor = if (theyWillGetPaisa > 0L) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.testTag("contact_you_get_${contact.id}")
                                    ) {
                                        Text(
                                            text = "${ErpStrings.tr(lang, "You Will Get", "আমি পাবো")}:",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = youColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = MoneyUtils.formatBdt(youWillGetPaisa, lang),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = youColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.testTag("contact_they_get_${contact.id}")
                                    ) {
                                        Text(
                                            text = "${ErpStrings.tr(lang, "They Will Get", "সে পাবে")}:",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = theyColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = MoneyUtils.formatBdt(theyWillGetPaisa, lang),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = theyColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            // Row 4: Compact Meta (Limit + Updated By) & Action Buttons on ONE line
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val updatedSuffix = contact.lastUpdatedBy.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                                Text(
                                    text = "Limit: ${MoneyUtils.formatBdt(contact.creditLimitPaisa, lang, compact = true)}$updatedSuffix",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            enabled = !isExporting,
                                            onClick = {
                                                if (isExporting) return@OutlinedButton
                                                isExporting = true
                                                scope.launch {
                                                    try {
                                                        ExportManager.exportContactStatementPdfAndShareAsync(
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
                                                    } finally {
                                                        isExporting = false
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(26.dp)
                                                .testTag("contact_pdf_button_${contact.id}")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export ${contact.name} Statement PDF", modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("PDF", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                        }
                                        if (contact.currentDuePaisa > 0L) {
                                            Button(
                                                onClick = { settleContact = contact },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.height(26.dp)
                                            ) {
                                                Text(
                                                    text = if (isVendor) "Pay" else "Collect",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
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
                            label = {
                                Text(
                                    if (isVendor) ErpStrings.tr(lang, "Opening They Get ৳", "শুরুতে সে পাবে ৳")
                                    else ErpStrings.tr(lang, "Opening You Get ৳", "শুরুতে আমি পাবো ৳")
                                )
                            },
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
                    val (stYouGet, stTheyGet) = contactBalanceSplit(stContact)
                    Text("Mobile: ${stContact.mobile} | ${stContact.address}", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text(
                                    text = ErpStrings.tr(lang, "You Will Get", "আমি পাবো"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess
                                )
                                Text(
                                    text = MoneyUtils.formatBdt(stYouGet, lang),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = EmeraldSuccess
                                )
                            }
                        }
                        Surface(
                            color = CrimsonAlert.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text(
                                    text = ErpStrings.tr(lang, "They Will Get", "সে পাবে"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonAlert
                                )
                                Text(
                                    text = MoneyUtils.formatBdt(stTheyGet, lang),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CrimsonAlert
                                )
                            }
                        }
                    }
                    LastUpdatedByTag(stContact.lastUpdatedBy)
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
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${p.paymentNumber} (${p.method})", style = MaterialTheme.typography.bodySmall)
                                Text(MoneyUtils.formatBdt(p.amountPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = EmeraldSuccess)
                            }
                            LastUpdatedByTag(p.lastUpdatedBy)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isExporting,
                    onClick = {
                        if (isExporting) return@Button
                        isExporting = true
                        scope.launch {
                            try {
                                ExportManager.exportContactStatementPdfAndShareAsync(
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
                            } finally {
                                isExporting = false
                            }
                        }
                    }
                ) {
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

private data class ReportCategorySpec(
    val groupKey: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String
)

@Composable
fun ReportsScreen(
    state: ErpUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    val lang = state.language
    // Step 1: 3-Category Hub (selectedCategory == null) -> Step 2: Category Report Viewer
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedReport by remember { mutableStateOf<String?>(null) }
    var reportDropdownExpanded by remember { mutableStateOf(false) }
    var selectedMonth by remember { mutableStateOf("ALL") }
    var selectedUpdatedBy by remember(state.activeShop.id) { mutableStateOf("ALL") }

    // Dedicated filters for Current Stock Report
    var stockLocationFilter by remember { mutableStateOf("ALL") }
    var stockCategoryFilter by remember { mutableStateOf("ALL") }
    var stockProductFilter by remember { mutableStateOf("ALL") }
    var stockStatusFilter by remember { mutableStateOf(StockStatusFilter.ALL) }

    // Dedicated filters for Inventory Movement Report
    var movementTypeFilter by remember { mutableStateOf(MovementFilterType.ALL) }
    var movementLocationFilter by remember { mutableStateOf("ALL") }
    var movementProductFilter by remember { mutableStateOf("ALL") }

    // Dedicated filters for Product-Detailed Sales & Purchase Reports
    var salesDetailProductFilter by remember { mutableStateOf("ALL") }
    var salesDetailCustomerFilter by remember { mutableStateOf("ALL") }
    var purchaseDetailProductFilter by remember { mutableStateOf("ALL") }
    var purchaseDetailVendorFilter by remember { mutableStateOf("ALL") }

    val reportUpdatedByOptions = remember(
        state.sales, state.purchases, state.expenses, state.products,
        state.stockMovements, state.contacts, state.journalEntries, state.accounts,
        state.staff, state.activeUserDisplayName
    ) {
        val allActors = buildList {
            state.sales.forEach { add(it.lastUpdatedBy) }
            state.purchases.forEach { add(it.lastUpdatedBy) }
            state.expenses.forEach { add(it.lastUpdatedBy) }
            state.products.forEach { add(it.lastUpdatedBy) }
            state.stockMovements.forEach { add(it.lastUpdatedBy) }
            state.contacts.forEach { add(it.lastUpdatedBy) }
            state.journalEntries.forEach { add(it.lastUpdatedBy) }
            state.accounts.forEach { add(it.lastUpdatedBy) }
        }
        collectUpdatedByOptions(allActors, state.staff.map { it.name }, state.activeUserDisplayName)
    }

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
    val currentStockReport = remember(selectedReport, state.products, state.stockMovements, stockLocationFilter, stockCategoryFilter, stockProductFilter, stockStatusFilter, selectedMonth, selectedUpdatedBy) {
        if (selectedReport != "STOCK_REPORT") {
            CurrentStockReportResult(emptyList(), 0, 0L, 0L, 0, 0)
        } else {
            InventoryReportEngine.buildCurrentStockReport(
                products = state.products,
                locationFilter = stockLocationFilter,
                categoryFilter = stockCategoryFilter,
                productIdFilter = stockProductFilter,
                statusFilter = stockStatusFilter,
                movements = state.stockMovements,
                monthKeyFilter = selectedMonth,
                updatedByFilter = selectedUpdatedBy
            )
        }
    }
    val movementReport = remember(selectedReport, state.stockMovements, state.products, movementTypeFilter, movementLocationFilter, movementProductFilter, selectedMonth, selectedUpdatedBy) {
        if (selectedReport != "INVENTORY_MOVEMENT") {
            MovementReportResult(emptyList(), 0, 0L, 0L, 0L, 0L)
        } else {
            InventoryReportEngine.buildMovementReport(
                movements = state.stockMovements,
                products = state.products,
                typeFilter = movementTypeFilter,
                locationFilter = movementLocationFilter,
                productIdFilter = movementProductFilter,
                monthKeyFilter = selectedMonth,
                updatedByFilter = selectedUpdatedBy
            )
        }
    }

    val salesProductDetailRows = remember(
        selectedReport, state.sales, state.products, selectedMonth, selectedUpdatedBy,
        salesDetailProductFilter, salesDetailCustomerFilter
    ) {
        if (selectedReport != "SALES_PRODUCT_DETAILS") {
            emptyList()
        } else {
            buildSalesProductDetailRows(
                sales = state.sales,
                products = state.products,
                monthKeyFilter = selectedMonth,
                updatedByFilter = selectedUpdatedBy,
                productIdFilter = salesDetailProductFilter,
                customerFilter = salesDetailCustomerFilter
            )
        }
    }
    val purchaseProductDetailRows = remember(
        selectedReport, state.purchases, state.products, selectedMonth, selectedUpdatedBy,
        purchaseDetailProductFilter, purchaseDetailVendorFilter
    ) {
        if (selectedReport != "PURCHASE_PRODUCT_DETAILS") {
            emptyList()
        } else {
            buildPurchaseProductDetailRows(
                purchases = state.purchases,
                products = state.products,
                monthKeyFilter = selectedMonth,
                updatedByFilter = selectedUpdatedBy,
                productIdFilter = purchaseDetailProductFilter,
                vendorFilter = purchaseDetailVendorFilter
            )
        }
    }

    // Organized logical ERP sequence: Trading -> Inventory -> Accounting & Finance
    val reportOptions = remember {
        listOf(
            Triple("SALES", "Sales Report", "Trading & Operations"),
            Triple("SALES_PRODUCT_DETAILS", "Sales Report (Product Details)", "Trading & Operations"),
            Triple("PURCHASE", "Purchase Report", "Trading & Operations"),
            Triple("PURCHASE_PRODUCT_DETAILS", "Purchase Report (Product Details)", "Trading & Operations"),
            Triple("EXPENSES", "Expense Report", "Trading & Operations"),
            Triple("STOCK_REPORT", "Stock Report (Current Stock)", "Inventory & Stock"),
            Triple("INVENTORY", "Stock Valuation", "Inventory & Stock"),
            Triple("INVENTORY_MOVEMENT", "Inventory Movement Report", "Inventory & Stock"),
            Triple("AGING", "AR / AP Aging", "Accounting & Finance"),
            Triple("LEDGER", "General Ledger", "Accounting & Finance"),
            Triple("STATEMENTS", "Financial Statements", "Accounting & Finance")
        )
    }

    // Month-aware Financial Statements
    val statementSections = remember(selectedReport, state.statements, state.journalEntries, state.payments, state.accounts, selectedMonth, lang) {
        if (selectedReport != "STATEMENTS") return@remember emptyList()
        if (selectedMonth == "ALL") {
            FinancialStatementEngine.toDisplaySections(
                st = state.statements,
                lang = lang
            )
        } else {
            val monthlyStatements = FinancialStatementEngine.computeForMonth(
                accounts = state.accounts,
                journalEntries = state.journalEntries,
                monthKey = selectedMonth
            )
            FinancialStatementEngine.toDisplaySections(
                st = monthlyStatements,
                lang = lang,
                periodSuffix = selectedMonthLabel
            )
        }
    }

    val (headers, rows) = remember(
        selectedReport, selectedMonth, selectedUpdatedBy, statementSections, lang,
        state.sales, state.purchases, state.expenses, state.products, state.stockMovements,
        state.contacts, state.accounts, state.journalEntries
    ) {
        val rawPair = when (selectedReport) {
            "SALES" -> listOf("Invoice", "Customer", "Sale Type", "Date", "Status", "Updated By", "Total (BDT)", "Due (BDT)") to state.sales
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                .map {
                    listOf(
                        it.invoiceNumber,
                        it.customerName,
                        it.saleTypeLabel(),
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status.replace("_", " "),
                        it.lastUpdatedBy.ifBlank { "—" },
                        MoneyUtils.formatBdt(it.totalPaisa, lang, false),
                        MoneyUtils.formatBdt(it.duePaisa, lang, false)
                    )
                }
            "PURCHASE" -> listOf("PO #", "Vendor", "Date", "Status", "Updated By", "Total (BDT)", "Due (BDT)") to state.purchases
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                .map {
                    listOf(
                        it.poNumber,
                        it.vendorName,
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status.replace("_", " "),
                        it.lastUpdatedBy.ifBlank { "—" },
                        MoneyUtils.formatBdt(it.totalPaisa, lang, false),
                        MoneyUtils.formatBdt(it.duePaisa, lang, false)
                    )
                }
            "EXPENSES" -> listOf("Exp #", "Category", "Date", "Status", "Method", "Updated By", "Total / Paid (BDT)") to state.expenses
                .filter { InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                .map {
                    val paid = it.effectivePaidPaisa()
                    val amtCell = if (paid in 1L until it.amountPaisa) {
                        "${MoneyUtils.formatBdt(it.amountPaisa, lang, false)} (Paid ${MoneyUtils.formatBdt(paid, lang, false)})"
                    } else {
                        MoneyUtils.formatBdt(it.amountPaisa, lang, false)
                    }
                    val methodLabel = when (it.paymentMethod.uppercase()) {
                        "UNPAID" -> "Unpaid"
                        "SPLIT" -> "Split"
                        "" -> "Cash"
                        else -> state.activeShop.resolvePaymentMethod(it.paymentMethod).label
                    }
                    listOf(
                        it.expenseNumber,
                        it.category,
                        MoneyUtils.formatDateTime(it.dateEpochMs),
                        it.status.replace("_", " "),
                        methodLabel,
                        it.lastUpdatedBy.ifBlank { "—" },
                        amtCell
                    )
                }
            "INVENTORY" -> {
                val monthStock = InventoryReportEngine.buildCurrentStockReport(
                    products = state.products,
                    movements = state.stockMovements,
                    monthKeyFilter = selectedMonth,
                    updatedByFilter = selectedUpdatedBy
                )
                listOf("SKU", "Product", "Stock", "WAC (BDT)", "Updated By", "Value (BDT)") to monthStock.rows.map { r ->
                    listOf(
                        r.product.sku,
                        r.product.name,
                        "${r.effectiveQty} ${r.product.unit}",
                        MoneyUtils.formatBdt(r.unitCostPaisa, lang, false),
                        r.product.lastUpdatedBy.ifBlank { "—" },
                        MoneyUtils.formatBdt(r.totalCostValuePaisa, lang, false)
                    )
                }
            }
            "AGING" -> {
                if (selectedMonth == "ALL") {
                    listOf("Type", "Contact", "Mobile", "Limit (BDT)", "Updated By", "Outstanding (BDT)") to state.contacts
                        .filter { it.currentDuePaisa > 0L && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                        .map {
                            listOf(
                                it.contactType,
                                it.name,
                                it.mobile,
                                MoneyUtils.formatBdt(it.creditLimitPaisa, lang, false),
                                it.lastUpdatedBy.ifBlank { "—" },
                                MoneyUtils.formatBdt(it.currentDuePaisa, lang, false)
                            )
                        }
                } else {
                    val dueRows = mutableListOf<List<String>>()
                    state.sales
                        .filter { it.duePaisa > 0L && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                        .groupBy { it.customerName }
                        .forEach { (name, list) ->
                            val totalDue = list.sumOf { it.duePaisa }
                            dueRows += listOf("CUSTOMER", name, "${list.size} invoice(s)", selectedMonthLabel, MoneyUtils.formatBdt(totalDue, lang, false))
                        }
                    state.purchases
                        .filter { it.duePaisa > 0L && InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) && matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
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
                    listOf("Code", "Account", "Type", "Updated By", "Balance (BDT)") to state.accounts
                        .filter { matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy) }
                        .map {
                            listOf(it.code, it.name, it.accountType, it.lastUpdatedBy.ifBlank { "—" }, MoneyUtils.formatBdt(it.balancePaisa, lang, false))
                        }
                } else {
                    // Include both POSTED and REVERSED entries so an original entry and its mirror reversal
                    // naturally cancel out to 0 instead of leaving an orphaned negative reversal line.
                    val monthJournals = state.journalEntries.filter {
                        InventoryReportEngine.matchesMonth(it.dateEpochMs, selectedMonth) &&
                            matchesUpdatedBy(it.lastUpdatedBy, selectedUpdatedBy)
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

    val reportCategories = remember(lang) {
        listOf(
            ReportCategorySpec(
                groupKey = "Trading & Operations",
                title = ErpStrings.tr(lang, "Trading & Operations", "বিক্রয়, ক্রয় ও ব্যয়"),
                subtitle = ErpStrings.tr(
                    lang,
                    "Sales, Sales (Product Details), Purchase, Purchase (Product Details) & Expense Reports",
                    "বিক্রয়, প্রোডাক্ট বিস্তারিত বিক্রয়, ক্রয়, প্রোডাক্ট বিস্তারিত ক্রয় ও ব্যয় রিপোর্ট"
                ),
                icon = Icons.Filled.PointOfSale,
                accent = EmeraldSuccess,
                testTag = "report_category_trading"
            ),
            ReportCategorySpec(
                groupKey = "Inventory & Stock",
                title = ErpStrings.tr(lang, "Inventory & Stock", "মজুদ ও স্টক"),
                subtitle = ErpStrings.tr(
                    lang,
                    "Current Stock, Stock Valuation & Inventory Movement Reports",
                    "বর্তমান স্টক, স্টক মূল্যায়ন ও মজুদ মুভমেন্ট রিপোর্ট"
                ),
                icon = Icons.Filled.Inventory2,
                accent = CobaltBlue,
                testTag = "report_category_inventory"
            ),
            ReportCategorySpec(
                groupKey = "Accounting & Finance",
                title = ErpStrings.tr(lang, "Accounting & Finance", "হিসাবরক্ষণ ও ফাইন্যান্স"),
                subtitle = ErpStrings.tr(
                    lang,
                    "AR / AP Aging, General Ledger & Financial Statements",
                    "বাকি/পাওনা এজিং, জেনারেল লেজার ও আর্থিক বিবরণী"
                ),
                icon = Icons.Filled.AccountBalance,
                accent = IndigoAccent,
                testTag = "report_category_finance"
            )
        )
    }

    val activeCategorySpec = reportCategories.firstOrNull { it.groupKey == selectedCategory }
    val categoryReportOptions = remember(selectedCategory, reportOptions) {
        if (selectedCategory == null) reportOptions
        else reportOptions.filter { it.third == selectedCategory }
    }
    val currentTitle = reportOptions.firstOrNull { it.first == selectedReport }?.second

    // Step 1: Reports Hub — 3 separate category tabs
    if (selectedCategory == null) {
        Column(Modifier.fillMaxSize()) {
            SubScreenTopBar(title = ErpStrings.reports(lang), onBack = onBack)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "reports_hub_intro") {
                    Text(
                        text = ErpStrings.tr(
                            lang,
                            "Choose a report category to view analytics, filter, and export PDF or CSV.",
                            "রিপোর্ট দেখতে ও PDF/CSV এক্সপোর্ট করতে যেকোনো ক্যাটাগরি নির্বাচন করুন।"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }

                items(reportCategories, key = { it.groupKey }) { cat ->
                    val catReports = reportOptions.filter { it.third == cat.groupKey }
                    Surface(
                        onClick = {
                            selectedCategory = cat.groupKey
                            selectedReport = null
                            reportDropdownExpanded = false
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(cat.testTag)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(cat.accent.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = cat.icon,
                                        contentDescription = cat.title,
                                        tint = cat.accent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = cat.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        StatusPill(
                                            text = "${catReports.size} ${ErpStrings.tr(lang, "reports", "টি রিপোর্ট")}",
                                            color = cat.accent
                                        )
                                    }
                                    Text(
                                        text = cat.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open ${cat.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Compact preview pills of included reports
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                catReports.forEach { (_, reportLabel, _) ->
                                    Surface(
                                        color = cat.accent.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = reportLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cat.accent,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
        return
    }

    // Step 2: Selected Category Report Page (with BackHandler returning to the 3-Category Hub)
    BackHandler {
        selectedCategory = null
        selectedReport = null
        reportDropdownExpanded = false
    }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = activeCategorySpec?.title ?: selectedCategory.orEmpty(),
            onBack = {
                selectedCategory = null
                selectedReport = null
                reportDropdownExpanded = false
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Select Report Dropdown (scoped to selected category)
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
                                    activeCategorySpec?.icon ?: Icons.Filled.Assessment,
                                    contentDescription = null,
                                    tint = activeCategorySpec?.accent ?: MaterialTheme.colorScheme.primary,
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
                        categoryReportOptions.forEach { (key, label, _) ->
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
                        icon = activeCategorySpec?.icon ?: Icons.Filled.Assessment,
                        title = ErpStrings.tr(lang, "Select a Report", "একটি রিপোর্ট নির্বাচন করুন"),
                        subtitle = ErpStrings.tr(
                            lang,
                            "Choose any report from the Select Report dropdown above to view analytics, filter, and export PDF or CSV.",
                            "রিপোর্ট দেখতে, ফিল্টার করতে এবং PDF বা CSV এক্সপোর্ট করতে উপরের Select Report ড্রপডাউন থেকে যেকোনো রিপোর্ট বাছাই করুন।"
                        )
                    )
                }
            } else {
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
                        monthOptions = monthOptions,
                        monthKeyFilter = selectedMonth,
                        onMonthChange = { selectedMonth = it },
                        onMonthReset = { selectedMonth = "ALL" },
                        updatedByFilter = selectedUpdatedBy,
                        onUpdatedByChange = { selectedUpdatedBy = it }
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
                        monthOptions = monthOptions,
                        monthKeyFilter = selectedMonth,
                        onMonthChange = { selectedMonth = it },
                        onMonthReset = { selectedMonth = "ALL" },
                        updatedByFilter = selectedUpdatedBy,
                        onUpdatedByChange = { selectedUpdatedBy = it }
                    )
                } else if (selectedReport == "SALES_PRODUCT_DETAILS") {
                    salesProductDetailReportItems(
                        context = context,
                        state = state,
                        rows = salesProductDetailRows,
                        productIdFilter = salesDetailProductFilter,
                        onProductChange = { salesDetailProductFilter = it },
                        customerFilter = salesDetailCustomerFilter,
                        onCustomerChange = { salesDetailCustomerFilter = it },
                        monthOptions = monthOptions,
                        monthKeyFilter = selectedMonth,
                        onMonthChange = { selectedMonth = it },
                        onMonthReset = { selectedMonth = "ALL" },
                        updatedByOptions = reportUpdatedByOptions,
                        updatedByFilter = selectedUpdatedBy,
                        onUpdatedByChange = { selectedUpdatedBy = it },
                        onUpdatedByReset = { selectedUpdatedBy = "ALL" }
                    )
                } else if (selectedReport == "PURCHASE_PRODUCT_DETAILS") {
                    purchaseProductDetailReportItems(
                        context = context,
                        state = state,
                        rows = purchaseProductDetailRows,
                        productIdFilter = purchaseDetailProductFilter,
                        onProductChange = { purchaseDetailProductFilter = it },
                        vendorFilter = purchaseDetailVendorFilter,
                        onVendorChange = { purchaseDetailVendorFilter = it },
                        monthOptions = monthOptions,
                        monthKeyFilter = selectedMonth,
                        onMonthChange = { selectedMonth = it },
                        onMonthReset = { selectedMonth = "ALL" },
                        updatedByOptions = reportUpdatedByOptions,
                        updatedByFilter = selectedUpdatedBy,
                        onUpdatedByChange = { selectedUpdatedBy = it },
                        onUpdatedByReset = { selectedUpdatedBy = "ALL" }
                    )
                } else {
                    // Single-line horizontal filter bar for standard reports
                    item(key = "report_single_line_filters") {
                        val hasStdFilters = selectedMonth != "ALL" ||
                            (selectedReport != "STATEMENTS" && selectedUpdatedBy != "ALL")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReportFilterDropdown(
                                label = "Month",
                                selectedValue = if (selectedMonth == "ALL") "All" else selectedMonthLabel,
                                icon = Icons.Filled.CalendarMonth,
                                options = monthOptions,
                                selectedKey = selectedMonth,
                                isActive = selectedMonth != "ALL",
                                onSelect = { selectedMonth = it },
                                testTag = "report_month_filter",
                                compact = true,
                                inline = true
                            )
                            if (selectedReport != "STATEMENTS") {
                                ReportFilterDropdown(
                                    label = "Updated By",
                                    selectedValue = if (selectedUpdatedBy == "ALL") "All" else selectedUpdatedBy,
                                    icon = Icons.Filled.Person,
                                    options = reportUpdatedByOptions,
                                    selectedKey = selectedUpdatedBy,
                                    isActive = selectedUpdatedBy != "ALL",
                                    onSelect = { selectedUpdatedBy = it },
                                    testTag = "report_updated_by_filter",
                                    compact = true,
                                    inline = true
                                )
                            }
                            if (hasStdFilters) {
                                IconButton(
                                    onClick = {
                                        selectedMonth = "ALL"
                                        selectedUpdatedBy = "ALL"
                                    },
                                    modifier = Modifier.size(38.dp).testTag("report_reset_filters")
                                ) {
                                    Icon(
                                        Icons.Filled.RestartAlt,
                                        contentDescription = "Reset filters",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    item(key = "report_standard_exports") {
                        val activeTitle = currentTitle ?: "Report"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = !isExporting,
                                onClick = {
                                    if (isExporting) return@Button
                                    isExporting = true
                                    scope.launch {
                                        try {
                                            val res = if (selectedReport == "STATEMENTS") {
                                                ExportManager.exportFinancialStatementsPdfAndShareAsync(
                                                    context = context,
                                                    shop = state.activeShop,
                                                    reportTitle = if (selectedMonth == "ALL") "Financial Statements" else "Financial Statements ($selectedMonthLabel)",
                                                    sections = statementSections
                                                )
                                            } else {
                                                ExportManager.exportReportPdfAndShareAsync(
                                                    context = context,
                                                    shopName = state.activeShop.shopName,
                                                    reportTitle = activeTitle,
                                                    headers = headers,
                                                    rows = rows,
                                                    filterSummary = buildList {
                                                        add("Month: $selectedMonthLabel")
                                                        if (selectedUpdatedBy != "ALL") add("Updated By: $selectedUpdatedBy")
                                                    }.joinToString(" • ")
                                                )
                                            }
                                            res.onFailure { err ->
                                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        } finally {
                                            isExporting = false
                                        }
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
                                enabled = !isExporting,
                                onClick = {
                                    if (isExporting) return@OutlinedButton
                                    isExporting = true
                                    scope.launch {
                                        try {
                                            ExportManager.exportCsvAndShareAsync(context, activeTitle, headers, rows).onFailure { err ->
                                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        } finally {
                                            isExporting = false
                                        }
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

            if (
                selectedReport == null ||
                selectedReport == "STOCK_REPORT" ||
                selectedReport == "INVENTORY_MOVEMENT" ||
                selectedReport == "SALES_PRODUCT_DETAILS" ||
                selectedReport == "PURCHASE_PRODUCT_DETAILS"
            ) {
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
                                        enabled = !isExporting,
                                        onClick = {
                                            if (isExporting) return@TextButton
                                            isExporting = true
                                            scope.launch {
                                                try {
                                                    ExportManager.exportFinancialStatementsPdfAndShareAsync(
                                                        context = context,
                                                        shop = state.activeShop,
                                                        reportTitle = if (selectedMonth == "ALL") secTitle else "$secTitle ($selectedMonthLabel)",
                                                        sections = listOf(secTitle to secRows)
                                                    ).onFailure { err ->
                                                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                    }
                                                } finally {
                                                    isExporting = false
                                                }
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
