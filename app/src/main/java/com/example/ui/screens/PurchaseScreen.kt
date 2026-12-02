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
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.PurchaseRecord
import com.example.data.remote.ErpTradeRepository
import com.example.data.remote.ExportManager
import com.example.domain.AuditTrailEngine
import com.example.domain.DashboardPeriod
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.DeletionTargetPreview
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.OrderProductOption
import com.example.ui.components.PartialFulfillmentDialog
import com.example.ui.components.PartialFulfillmentItem
import com.example.ui.components.PartnerOption
import com.example.ui.components.PartnerSearchSelectBox
import com.example.ui.components.PreDeletionAuditDialog
import com.example.ui.components.QuickAddContactDialog
import com.example.ui.components.SelectProductForOrderDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.TransactionAuditHistoryDialog
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.components.statusColorFor
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

@Composable
fun PurchaseScreen(
    state: ErpUiState,
    onCreatePurchaseOrder: (
        vendorId: String, vendorName: String,
        lines: List<ErpTradeRepository.PurchaseLineInput>, applyVat: Boolean,
        note: String, locationName: String
    ) -> Unit,
    onProcessPurchaseAction: (purchaseId: String, action: String, customReceiveQtys: Map<Int, Long>) -> Unit,
    onPayVendor: (vendorId: String, vendorName: String, purchaseId: String, methodCode: String, amountPaisa: Long, note: String) -> Unit,
    onDeletePurchases: (List<String>, String) -> Unit,
    onQuickCreateVendor: (name: String, mobile: String, address: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeletePurchases = remember(state.activeRole, state.activeShop.rolePermissions) {
        PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_PURCHASES, state.activeShop.rolePermissions)
    }

    val monthOptions = remember(state.purchases) {
        InventoryReportEngine.collectMonthOptions(state.purchases.map { it.dateEpochMs })
    }
    val latestMonthKey = remember(monthOptions) {
        monthOptions.firstOrNull { it.first != "ALL" }?.first
            ?: InventoryReportEngine.monthKeyOf(System.currentTimeMillis())
    }

    var statusFilter by remember { mutableStateOf("ALL") }
    var monthFilter by remember(state.activeShop.id) { mutableStateOf(latestMonthKey) }
    var updatedByFilter by remember(state.activeShop.id) { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreatePo by remember { mutableStateOf(false) }
    var previewPurchase by remember { mutableStateOf<PurchaseRecord?>(null) }
    var historyPurchase by remember { mutableStateOf<PurchaseRecord?>(null) }
    var payingPurchase by remember { mutableStateOf<PurchaseRecord?>(null) }
    var partialReceivePo by remember { mutableStateOf<PurchaseRecord?>(null) }

    // Single & Multi-Select Deletion State
    var selectionMode by remember { mutableStateOf(false) }
    var selectedPurchaseIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    if (!canDeletePurchases && selectionMode) {
        selectionMode = false
        selectedPurchaseIds = emptySet()
    }
    val statusOptions = listOf(
        "ALL" to "All Orders",
        "UNPAID" to "Unpaid Bills",
        "DRAFT" to "Draft",
        "CONFIRMED" to "Confirmed",
        "PARTIAL_RECEIVED" to "Partial Received",
        "RECEIVED" to "Received",
        "BILLED" to "Billed",
        "RETURNED" to "Returned"
    )
    val updatedByOptions = remember(state.purchases, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.purchases.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }
    val selectedStatusLabel = statusOptions.firstOrNull { it.first == statusFilter }?.second ?: "All Orders"
    val hasActiveFilters = statusFilter != "ALL" || monthFilter != "ALL" || updatedByFilter != "ALL" || searchQuery.isNotBlank()

    val filtered = remember(state.purchases, statusFilter, monthFilter, updatedByFilter, searchQuery) {
        state.purchases.filter { p ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "UNPAID" -> p.billed && p.duePaisa > 0L && p.status != PurchaseStatus.RETURNED.name
                else -> p.status == statusFilter
            }
            val matchMonth = InventoryReportEngine.matchesMonth(p.dateEpochMs, monthFilter)
            val matchUpdatedBy = matchesUpdatedBy(p.lastUpdatedBy, updatedByFilter)
            val matchSearch = searchQuery.isBlank() ||
                p.poNumber.contains(searchQuery, ignoreCase = true) ||
                p.vendorName.contains(searchQuery, ignoreCase = true) ||
                p.locationName.contains(searchQuery, ignoreCase = true) ||
                p.lastUpdatedBy.contains(searchQuery, ignoreCase = true) ||
                p.lines.any { it.productName.contains(searchQuery, ignoreCase = true) }
            matchStatus && matchMonth && matchUpdatedBy && matchSearch
        }
    }

    val todayPurchases = remember(state.purchases) {
        val (todayStart, todayEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.TODAY)
        state.purchases.filter {
            it.status != PurchaseStatus.RETURNED.name &&
                it.status != PurchaseStatus.CANCELLED.name &&
                it.dateEpochMs in todayStart..todayEnd
        }
    }
    val todayPurchasePaisa = remember(todayPurchases) { todayPurchases.sumOf { it.totalPaisa } }
    val todayPaidPaisa = remember(todayPurchases) { todayPurchases.sumOf { it.paidPaisa } }
    val todayDuePaisa = remember(todayPurchases) { todayPurchases.sumOf { it.duePaisa } }
    val unpaidCount = remember(state.purchases) {
        state.purchases.count { it.billed && it.duePaisa > 0L && it.status != PurchaseStatus.RETURNED.name }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!selectionMode) {
                SmallFloatingActionButton(
                    onClick = { showCreatePo = true },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("new_po_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Create Purchase Order",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // 1. Compact Executive Today's Purchase Summary Banner
            item(key = "purchase_banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(RoyalBlue, CobaltBlue)))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Today's Purchases",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(todayPurchasePaisa, lang),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${todayPurchases.size} POs • Paid: ${MoneyUtils.formatBdt(todayPaidPaisa, lang, compact = true)} • Due: ${MoneyUtils.formatBdt(todayDuePaisa, lang, compact = true)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (unpaidCount > 0) {
                                    Surface(
                                        onClick = { statusFilter = if (statusFilter == "UNPAID") "ALL" else "UNPAID" },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (statusFilter == "UNPAID") AmberWarning else Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier.testTag("purchase_unpaid_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = "Filter Unpaid POs",
                                                tint = if (statusFilter == "UNPAID") Color(0xFF1E293B) else Color(0xFFFDE68A),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "$unpaidCount Unpaid",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (statusFilter == "UNPAID") Color(0xFF1E293B) else Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { showCreatePo = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .testTag("create_po_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "New PO",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBlue,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { statusFilter = if (statusFilter == "UNPAID") "ALL" else "UNPAID" },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .testTag("purchase_payables_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Payable: ${MoneyUtils.formatBdt(state.kpis.vendorPayablesPaisa, lang, compact = true)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Single-Line Search + Status + Month + Updated By Filter Row
            item(key = "purchase_search_and_filters_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactSearchBar(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search PO #, vendor, item...",
                        contentDescription = "Search purchases",
                        testTag = "purchase_search_input",
                        modifier = Modifier.width(165.dp)
                    )
                    ReportFilterDropdown(
                        label = "Status",
                        selectedValue = selectedStatusLabel,
                        icon = Icons.Filled.FilterList,
                        options = statusOptions,
                        selectedKey = statusFilter,
                        isActive = statusFilter != "ALL",
                        onSelect = { statusFilter = it },
                        testTag = "purchase_status_filter",
                        compact = true,
                        inline = true
                    )
                    ReportFilterDropdown(
                        label = "Month",
                        selectedValue = if (monthFilter == "ALL") "All" else InventoryReportEngine.formatMonthLabel(monthFilter),
                        icon = Icons.Filled.CalendarMonth,
                        options = monthOptions,
                        selectedKey = monthFilter,
                        isActive = monthFilter != "ALL",
                        onSelect = { monthFilter = it },
                        testTag = "purchase_month_filter",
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
                        onSelect = { updatedByFilter = it },
                        testTag = "purchase_updated_by_filter",
                        compact = true,
                        inline = true
                    )
                }
            }

            // 4. Compact List Header: Count + Reset + Multi-Select Toggle
            item(key = "purchase_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Purchase Orders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${filtered.size} of ${state.purchases.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasActiveFilters) {
                                TextButton(
                                    onClick = {
                                        statusFilter = "ALL"
                                        monthFilter = "ALL"
                                        updatedByFilter = "ALL"
                                        searchQuery = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("purchase_reset_filters")
                                ) {
                                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (canDeletePurchases && filtered.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        selectionMode = !selectionMode
                                        if (!selectionMode) selectedPurchaseIds = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("purchases_select_mode_button")
                                ) {
                                    Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (selectionMode) "Done" else "Select", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            if (selectionMode) {
                item(key = "purchase_bulk_bar") {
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
                            Text("${selectedPurchaseIds.size} selected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    selectedPurchaseIds = if (selectedPurchaseIds.size == filtered.size) emptySet()
                                    else filtered.map { it.id }.toSet()
                                }) {
                                    Text(if (selectedPurchaseIds.size == filtered.size) "Clear" else "Select All")
                                }
                                Button(
                                    enabled = selectedPurchaseIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                    onClick = { pendingDeleteIds = selectedPurchaseIds.toList() },
                                    modifier = Modifier.testTag("purchases_bulk_delete_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete (${selectedPurchaseIds.size})")
                                }
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "purchase_empty") {
                    EmptyStateCard(
                        icon = Icons.Filled.ShoppingCart,
                        title = "No purchase orders found",
                        subtitle = "Tap + New PO to create a purchase order or reset your active filters."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { po ->
                    val isChecked = po.id in selectedPurchaseIds
                    val accentColor = when {
                        po.status == PurchaseStatus.RETURNED.name || po.status == PurchaseStatus.CANCELLED.name -> CrimsonAlert
                        po.duePaisa > 0L && po.billed -> AmberWarning
                        else -> statusColorFor(po.status)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (selectionMode) {
                                selectedPurchaseIds = if (isChecked) selectedPurchaseIds - po.id else selectedPurchaseIds + po.id
                            } else {
                                previewPurchase = po
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left color-coded status accent bar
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
                                                selectedPurchaseIds = if (checked) selectedPurchaseIds + po.id else selectedPurchaseIds - po.id
                                            },
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = "${po.poNumber} • ${po.vendorName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${MoneyUtils.formatDateTime(po.dateEpochMs)} • ${po.locationName.ifBlank { "Main Warehouse" }} • ${po.lines.size} ${if (po.lines.size == 1) "item" else "items"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        StatusPill(po.status.replace("_", " "), statusColorFor(po.status))
                                        if (!selectionMode && canDeletePurchases) {
                                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                                IconButton(
                                                    onClick = { pendingDeleteIds = listOf(po.id) },
                                                    modifier = Modifier.size(30.dp).testTag("delete_purchase_${po.id}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Purchase", tint = CrimsonAlert, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Show ONLY product lines with pending receipt (hide once fully received)
                                val pendingReceiptLines = if (
                                    po.status == PurchaseStatus.CANCELLED.name ||
                                    po.status == PurchaseStatus.RETURNED.name
                                ) {
                                    emptyList()
                                } else {
                                    po.lines.filter { l -> l.receivedQty < l.orderedQty }
                                }
                                if (pendingReceiptLines.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        pendingReceiptLines.forEach { l ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    text = l.productName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = "Rec ${l.receivedQty}/${l.orderedQty} @ ${MoneyUtils.formatBdt(l.unitPricePaisa, lang)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = AmberWarning
                                                )
                                            }
                                        }
                                    }
                                }

                                // Inline Side-by-Side Totals Strip (Total: ... Paid: ... Due: ...)
                                val dueDisplay = if (po.status == PurchaseStatus.RETURNED.name) 0L else po.duePaisa
                                InlineTradeTotalsBar(
                                    totalPaisa = po.totalPaisa,
                                    paidPaisa = po.paidPaisa,
                                    duePaisa = dueDisplay,
                                    lang = lang
                                )
                                LastUpdatedByTag(po.lastUpdatedBy)

                                // Compact Action Row (zero wasted vertical space, always-visible PDF)
                                if (!selectionMode) {
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                            val btnShape = RoundedCornerShape(9.dp)
                                            when (po.status) {
                                                PurchaseStatus.DRAFT.name -> {
                                                    Button(
                                                        onClick = { onProcessPurchaseAction(po.id, "CONFIRM", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Confirm PO", style = MaterialTheme.typography.labelMedium) }
                                                    OutlinedButton(
                                                        onClick = { onProcessPurchaseAction(po.id, "CANCEL", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Cancel", style = MaterialTheme.typography.labelMedium) }
                                                }
                                                PurchaseStatus.CONFIRMED.name, PurchaseStatus.PARTIAL_RECEIVED.name -> {
                                                    Button(
                                                        onClick = { onProcessPurchaseAction(po.id, "RECEIVE_ALL", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) {
                                                        Text(
                                                            if (po.status == PurchaseStatus.PARTIAL_RECEIVED.name) "Receive Remaining" else "Receive All",
                                                            style = MaterialTheme.typography.labelMedium
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { partialReceivePo = po },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp).testTag("partial_receipt_${po.id}")
                                                    ) { Text("Partial Receipt", style = MaterialTheme.typography.labelMedium) }
                                                }
                                                PurchaseStatus.RECEIVED.name -> {
                                                    Button(
                                                        onClick = { onProcessPurchaseAction(po.id, "BILL", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Post Vendor Bill", style = MaterialTheme.typography.labelMedium) }
                                                    TextButton(
                                                        onClick = { onProcessPurchaseAction(po.id, "RETURN", emptyMap()) },
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Return", color = CrimsonAlert, style = MaterialTheme.typography.labelMedium) }
                                                }
                                                PurchaseStatus.BILLED.name -> {
                                                    if (po.duePaisa > 0L) {
                                                        Button(
                                                            onClick = { payingPurchase = po },
                                                            shape = btnShape,
                                                            contentPadding = compactPadding,
                                                            modifier = Modifier.height(30.dp)
                                                        ) { Text("Pay Vendor", style = MaterialTheme.typography.labelMedium) }
                                                    }
                                                    TextButton(
                                                        onClick = { onProcessPurchaseAction(po.id, "RETURN", emptyMap()) },
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Return", color = CrimsonAlert, style = MaterialTheme.typography.labelMedium) }
                                                }
                                            }
                                            // Always-visible PDF button starting from DRAFT onwards
                                            OutlinedButton(
                                                enabled = !isExporting,
                                                onClick = {
                                                    if (isExporting) return@OutlinedButton
                                                    isExporting = true
                                                    scope.launch {
                                                        try {
                                                            ExportManager.exportPurchasePdfAndShareAsync(context, state.activeShop, po, lang).onFailure { err ->
                                                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } finally {
                                                            isExporting = false
                                                        }
                                                    }
                                                },
                                                shape = btnShape,
                                                contentPadding = compactPadding,
                                                modifier = Modifier.height(30.dp).testTag("pdf_purchase_${po.id}")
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
            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    // Pre-Deletion Audit Review Gate for Single / Bulk Purchases
    if (pendingDeleteIds.isNotEmpty()) {
        val targetPurchases = remember(state.purchases, pendingDeleteIds) {
            state.purchases.filter { it.id in pendingDeleteIds }
        }
        val targetIdsSet = remember(targetPurchases) { targetPurchases.map { it.id }.toSet() }
        val linkedJournalIds = remember(state.journalEntries, targetIdsSet) {
            state.journalEntries.filter { it.referenceId in targetIdsSet }.map { it.id }.toSet()
        }
        val linkedPaymentIds = remember(state.payments, targetIdsSet) {
            state.payments.filter { it.referenceId in targetIdsSet }.map { it.id }.toSet()
        }
        val historyLogs = remember(state.auditLogs, targetPurchases, linkedJournalIds, linkedPaymentIds) {
            AuditTrailEngine.historyForEntities(
                auditLogs = state.auditLogs,
                entityIds = targetIdsSet,
                entityRefs = targetPurchases.map { it.poNumber }.toSet(),
                linkedJournalIds = linkedJournalIds,
                linkedPaymentIds = linkedPaymentIds
            )
        }
        PreDeletionAuditDialog(
            title = "Review & Delete ${pendingDeleteIds.size} Purchase(s)",
            impactSummary = "Permanently deletes the selected purchase order(s) along with ${linkedJournalIds.size} linked journal(s), ${linkedPaymentIds.size} payment(s), and stock movements. Product stock, vendor payables, and ledger balances will be rolled back automatically.",
            targets = targetPurchases.map { po ->
                DeletionTargetPreview(
                    id = po.id,
                    refLabel = "${po.poNumber} • ${po.vendorName}",
                    subtitle = "${po.status} • ${MoneyUtils.formatDateTime(po.dateEpochMs)}",
                    amountLabel = MoneyUtils.formatBdt(po.totalPaisa, lang),
                    impactNote = "Paid ${MoneyUtils.formatBdt(po.paidPaisa, lang)} • Due ${MoneyUtils.formatBdt(po.duePaisa, lang)}"
                )
            },
            historyLogs = historyLogs,
            fallbackProvenance = targetPurchases.joinToString("\n") { AuditTrailEngine.purchaseSnapshot(it) },
            confirmButtonTestTag = "confirm_delete_purchases_button",
            onDismiss = { pendingDeleteIds = emptyList() },
            onConfirmDelete = { reason ->
                onDeletePurchases(pendingDeleteIds, reason)
                selectedPurchaseIds = selectedPurchaseIds - pendingDeleteIds.toSet()
                if (selectedPurchaseIds.isEmpty()) selectionMode = false
                pendingDeleteIds = emptyList()
            }
        )
    }

    if (showCreatePo) {
        CreatePurchaseOrderDialog(
            state = state,
            onDismiss = { showCreatePo = false },
            onQuickCreateVendor = onQuickCreateVendor,
            onSubmit = { vId, vName, lines, vat, note, loc ->
                onCreatePurchaseOrder(vId, vName, lines, vat, note, loc)
                showCreatePo = false
            }
        )
    }

    val activePreviewPo = previewPurchase
    if (activePreviewPo != null) {
        AlertDialog(
            onDismissRequest = { previewPurchase = null },
            title = { Text("Purchase ${activePreviewPo.poNumber}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(state.activeShop.shopName, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Status:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        StatusPill(activePreviewPo.status.replace("_", " "), statusColorFor(activePreviewPo.status))
                    }
                    Text("Vendor: ${activePreviewPo.vendorName}", style = MaterialTheme.typography.bodySmall)
                    Text("Location: ${activePreviewPo.locationName.ifBlank { "Main Warehouse" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Date: ${MoneyUtils.formatDateTime(activePreviewPo.dateEpochMs)}", style = MaterialTheme.typography.bodySmall)
                    LastUpdatedByTag(activePreviewPo.lastUpdatedBy)
                    if (activePreviewPo.note.isNotBlank()) {
                        Text("Note: ${activePreviewPo.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                    activePreviewPo.lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${line.productName} (Rec ${line.receivedQty}/${line.orderedQty})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(MoneyUtils.formatBdt(line.lineTotalPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyUtils.formatBdt(activePreviewPo.subtotalPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    if (activePreviewPo.vatPaisa > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("VAT", style = MaterialTheme.typography.bodySmall)
                            Text(MoneyUtils.formatBdt(activePreviewPo.vatPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Grand Total", style = MaterialTheme.typography.titleSmall)
                        Text(MoneyUtils.formatBdt(activePreviewPo.totalPaisa, lang), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Paid / Due", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${MoneyUtils.formatBdt(activePreviewPo.paidPaisa, lang)} / ${MoneyUtils.formatBdt(activePreviewPo.duePaisa, lang)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                        )
                    }
                    val purchaseMethodBreakdown = remember(state.payments, activePreviewPo, state.activeShop) {
                        val linked = state.payments.filter { p ->
                            p.direction == "VENDOR_PAYMENT" &&
                                (p.referenceId == activePreviewPo.id ||
                                    (p.referenceNumber.isNotBlank() && p.referenceNumber == activePreviewPo.poNumber))
                        }
                        val totals = linkedMapOf<String, Long>()
                        linked.forEach { p ->
                            if (p.amountPaisa > 0L) {
                                val methodLabel = state.activeShop.resolvePaymentMethod(p.method).label
                                totals[methodLabel] = (totals[methodLabel] ?: 0L) + p.amountPaisa
                            }
                        }
                        if (totals.isEmpty() && activePreviewPo.paidPaisa > 0L) {
                            totals["Paid"] = activePreviewPo.paidPaisa
                        }
                        totals.toList()
                    }
                    PaymentMethodBreakdownCard(
                        methodAmounts = purchaseMethodBreakdown,
                        duePaisa = if (activePreviewPo.status == PurchaseStatus.RETURNED.name || activePreviewPo.status == PurchaseStatus.CANCELLED.name) 0L else activePreviewPo.duePaisa,
                        dueLabel = "Due / Payable",
                        emptyMessage = "No vendor payments recorded yet",
                        lang = lang
                    )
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
                                ExportManager.exportPurchasePdfAndShareAsync(context, state.activeShop, activePreviewPo, lang).onFailure { err ->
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
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val target = activePreviewPo
                            previewPurchase = null
                            historyPurchase = target
                        },
                        modifier = Modifier.testTag("purchase_history_button")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("History")
                    }
                    TextButton(onClick = { previewPurchase = null }) { Text("Close") }
                }
            }
        )
    }

    historyPurchase?.let { target ->
        val linkedJournalIds = remember(state.journalEntries, target.id) {
            state.journalEntries.filter { it.referenceId == target.id }.map { it.id }.toSet()
        }
        val linkedPaymentIds = remember(state.payments, target.id) {
            state.payments.filter { it.referenceId == target.id }.map { it.id }.toSet()
        }
        val logs = remember(state.auditLogs, target.id, target.poNumber, linkedJournalIds, linkedPaymentIds) {
            AuditTrailEngine.historyForEntities(
                auditLogs = state.auditLogs,
                entityIds = setOf(target.id),
                entityRefs = setOf(target.poNumber),
                linkedJournalIds = linkedJournalIds,
                linkedPaymentIds = linkedPaymentIds
            )
        }
        TransactionAuditHistoryDialog(
            title = "PO ${target.poNumber} History",
            subtitle = "${target.vendorName} • ${MoneyUtils.formatBdt(target.totalPaisa, lang)}",
            historyLogs = logs,
            emptyFallbackProvenance = AuditTrailEngine.purchaseSnapshot(target),
            onDismiss = { historyPurchase = null }
        )
    }

    val payPo = payingPurchase
    if (payPo != null) {
        var amtText by remember(payPo.id) { mutableStateOf(MoneyUtils.paisaToEditableBdt(payPo.duePaisa)) }
        var methodCode by remember(payPo.id) { mutableStateOf(paymentMethods.firstOrNull { it.code == "BANK" }?.code ?: paymentMethods.firstOrNull()?.code ?: "CASH") }
        AlertDialog(
            onDismissRequest = { payingPurchase = null },
            title = { Text("Vendor Payment — ${payPo.poNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Vendor: ${payPo.vendorName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Bill Due: ${MoneyUtils.formatBdt(payPo.duePaisa, lang)}", style = MaterialTheme.typography.labelLarge, color = CrimsonAlert)
                    OutlinedTextField(
                        value = amtText, onValueChange = { amtText = it },
                        label = { Text("Payment Amount (৳)") },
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
                    val paisa = MoneyUtils.bdtToPaisa(amtText)
                    if (paisa > 0L) {
                        onPayVendor(payPo.vendorId, payPo.vendorName, payPo.id, methodCode, paisa, "Bill settlement ${payPo.poNumber}")
                        payingPurchase = null
                    }
                }) { Text("Post Payment") }
            },
            dismissButton = { TextButton(onClick = { payingPurchase = null }) { Text("Cancel") } }
        )
    }

    // Per-Product Partial Receipt Selection Dialog
    val pRec = partialReceivePo
    if (pRec != null) {
        val loc = pRec.locationName.ifBlank { "Main Warehouse" }
        val dialogItems = remember(pRec) {
            pRec.lines.mapIndexed { idx, line ->
                PartialFulfillmentItem(
                    lineIndex = idx,
                    productName = line.productName,
                    orderedQty = line.orderedQty,
                    alreadyDoneQty = line.receivedQty,
                    availableAtLocation = null
                )
            }
        }
        PartialFulfillmentDialog(
            title = "Partial Goods Receipt — ${pRec.poNumber}",
            subtitle = "Select which products and how many units to receive into $loc.",
            actionLabel = "Receive Selected",
            doneVerb = "Received",
            items = dialogItems,
            onDismiss = { partialReceivePo = null },
            onConfirm = { qtyMap ->
                onProcessPurchaseAction(pRec.id, "RECEIVE_PARTIAL", qtyMap)
                partialReceivePo = null
            }
        )
    }
}

@Composable
private fun CreatePurchaseOrderDialog(
    state: ErpUiState,
    onDismiss: () -> Unit,
    onQuickCreateVendor: (name: String, mobile: String, address: String) -> Unit,
    onSubmit: (
        vendorId: String, vendorName: String,
        lines: List<ErpTradeRepository.PurchaseLineInput>, applyVat: Boolean,
        note: String, locationName: String
    ) -> Unit
) {
    val locations = remember(state.activeShop.locations) { state.activeShop.effectiveLocations() }
    var selectedVendorId by remember { mutableStateOf("") }
    var selectedVendorName by remember { mutableStateOf("") }
    var showQuickAddVendor by remember { mutableStateOf(false) }
    var quickAddPrefillName by remember { mutableStateOf("") }
    var pendingCreatedVendorName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.vendors, pendingCreatedVendorName) {
        val target = pendingCreatedVendorName ?: return@LaunchedEffect
        val match = state.vendors.firstOrNull { it.name.equals(target, ignoreCase = true) }
        if (match != null) {
            selectedVendorId = match.id
            selectedVendorName = match.name
            pendingCreatedVendorName = null
        }
    }

    var selectedLocation by remember { mutableStateOf(locations.firstOrNull() ?: "Main Warehouse") }
    var applyVat by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<ErpTradeRepository.PurchaseLineInput>() }

    var showSelectProductDialog by remember { mutableStateOf(false) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }

    val vendorPartnerOptions = remember(state.vendors) {
        state.vendors.map { v ->
            PartnerOption(
                id = v.id,
                name = v.name,
                phone = v.mobile,
                address = v.address,
                duePaisa = v.currentDuePaisa
            )
        }
    }

    val productOptions = remember(state.products, selectedLocation) {
        state.products.filter { it.status == "ACTIVE" }.map { p ->
            OrderProductOption(
                id = p.id,
                name = p.name,
                sku = p.sku,
                barcode = p.barcode,
                unit = p.unit,
                stockAtLocation = p.stockAt(selectedLocation),
                totalStock = p.currentStock,
                defaultPricePaisa = p.purchasePricePaisa
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Purchase Order") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Receive Into Location
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Receive Into Location", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        locations.forEach { loc ->
                            FilterChip(
                                selected = selectedLocation == loc,
                                onClick = { selectedLocation = loc },
                                label = { Text(loc) },
                                modifier = Modifier.testTag("po_loc_${loc.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }

                // 2. Clean Select Vendor Dropdown (defaults to "Select Vendor")
                PartnerSearchSelectBox(
                    partyLabel = "Vendor",
                    selectedId = selectedVendorId,
                    selectedName = selectedVendorName,
                    options = vendorPartnerOptions,
                    onSelect = { partner ->
                        selectedVendorId = partner.id
                        selectedVendorName = partner.name
                    },
                    onRequestAddNew = { prefill ->
                        quickAddPrefillName = prefill
                        showQuickAddVendor = true
                    },
                    testTagPrefix = "po"
                )

                // 3. Select Product Button (opens Search Product -> Qty & Price dialog)
                OutlinedButton(
                    onClick = {
                        editingLineIndex = null
                        showSelectProductDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("po_select_product_button")
                ) {
                    Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Select Product", fontWeight = FontWeight.SemiBold)
                }

                // 4. Added Order Items List (tap Edit to adjust Qty / Price)
                if (lines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Order Items (${lines.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        lines.forEachIndexed { idx, line ->
                            val lineTotal = MoneyUtils.computeLineSubtotalPaisa(line.orderedQty, line.unitPricePaisa)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                                border = CardDefaults.outlinedCardBorder(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(line.productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${line.orderedQty} × ${MoneyUtils.formatBdt(line.unitPricePaisa)} = ${MoneyUtils.formatBdt(lineTotal)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingLineIndex = idx
                                                showSelectProductDialog = true
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit Item", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { lines.removeAt(idx) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove Item", modifier = Modifier.size(16.dp), tint = CrimsonAlert)
                                        }
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = applyVat, onCheckedChange = { applyVat = it })
                            Text("Include Input VAT (${state.activeShop.defaultVatRateBps / 100.0}%)", style = MaterialTheme.typography.bodySmall)
                        }

                        val sub = lines.sumOf { MoneyUtils.computeLineSubtotalPaisa(it.orderedQty, it.unitPricePaisa) }
                        val vat = if (applyVat) MoneyUtils.computeVatPaisa(sub, state.activeShop.defaultVatRateBps) else 0L
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (selectedVendorName.isNotBlank()) {
                                    Text(
                                        text = "Vendor: $selectedVendorName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("PO Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        MoneyUtils.formatBdt(sub + vat),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Reference / Note
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reference / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = selectedVendorId.isNotBlank() && lines.isNotEmpty(),
                onClick = { onSubmit(selectedVendorId, selectedVendorName, lines.toList(), applyVat, note, selectedLocation) },
                modifier = Modifier.testTag("confirm_create_po_button")
            ) { Text("Create Draft PO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showSelectProductDialog) {
        val editIdx = editingLineIndex
        val existingLine = editIdx?.let { lines.getOrNull(it) }
        val initialProd = existingLine?.let { line -> productOptions.firstOrNull { it.id == line.productId } }
        SelectProductForOrderDialog(
            title = "Select Product",
            priceLabel = "Purchase Unit Price (৳)",
            locationName = selectedLocation,
            products = productOptions,
            initialProduct = initialProd,
            initialQty = existingLine?.orderedQty ?: 1L,
            initialPricePaisa = existingLine?.unitPricePaisa,
            confirmLabel = if (existingLine != null) "Update Item" else "Add to PO",
            onDismiss = {
                showSelectProductDialog = false
                editingLineIndex = null
            },
            onConfirm = { prod, qty, unitPricePaisa ->
                val newLine = ErpTradeRepository.PurchaseLineInput(
                    productId = prod.id,
                    productName = prod.name,
                    orderedQty = qty,
                    unitPricePaisa = unitPricePaisa
                )
                if (editIdx != null && editIdx in lines.indices) {
                    lines[editIdx] = newLine
                } else {
                    val existingIdx = lines.indexOfFirst { it.productId == prod.id && it.unitPricePaisa == unitPricePaisa }
                    if (existingIdx >= 0) {
                        val old = lines[existingIdx]
                        lines[existingIdx] = old.copy(orderedQty = old.orderedQty + qty)
                    } else {
                        lines.add(newLine)
                    }
                }
                showSelectProductDialog = false
                editingLineIndex = null
            }
        )
    }

    if (showQuickAddVendor) {
        QuickAddContactDialog(
            partyLabel = "Vendor",
            initialName = quickAddPrefillName,
            onDismiss = { showQuickAddVendor = false },
            onSave = { vName, vMobile, vAddr ->
                pendingCreatedVendorName = vName
                onQuickCreateVendor(vName, vMobile, vAddr)
                showQuickAddVendor = false
            }
        )
    }
}
