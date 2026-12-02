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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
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
import com.example.data.model.SaleRecord
import com.example.data.remote.ErpTradeRepository
import com.example.data.remote.ExportManager
import com.example.domain.AppLanguage
import com.example.domain.AuditTrailEngine
import com.example.domain.DashboardPeriod
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.SaleStatus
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
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

@Composable
fun SalesScreen(
    state: ErpUiState,
    onCreateSale: (
        saleMode: String, customerId: String, customerName: String,
        lines: List<ErpTradeRepository.CartLineInput>, applyVat: Boolean,
        cashPaisa: Long, bankPaisa: Long, mfsPaisa: Long, note: String,
        locationName: String, customPayments: List<Pair<String, Long>>,
        referenceNumber: String
    ) -> Unit,
    onAdvanceOrder: (saleId: String, action: String, customDeliveryQtys: Map<Int, Long>) -> Unit,
    onReturnSale: (saleId: String) -> Unit,
    onCollectPayment: (contactId: String, contactName: String, saleId: String, methodCode: String, amountPaisa: Long, note: String) -> Unit,
    onDeleteSales: (List<String>, String) -> Unit,
    onQuickCreateCustomer: (name: String, mobile: String, address: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteSales = remember(state.activeRole, state.activeShop.rolePermissions) {
        PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_SALES, state.activeShop.rolePermissions)
    }

    val monthOptions = remember(state.sales) {
        InventoryReportEngine.collectMonthOptions(state.sales.map { it.dateEpochMs })
    }
    val latestMonthKey = remember(monthOptions) {
        monthOptions.firstOrNull { it.first != "ALL" }?.first
            ?: InventoryReportEngine.monthKeyOf(System.currentTimeMillis())
    }

    var statusFilter by remember { mutableStateOf("ALL") }
    var monthFilter by remember(state.activeShop.id) { mutableStateOf(latestMonthKey) }
    var updatedByFilter by remember(state.activeShop.id) { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showNewSaleDialog by remember { mutableStateOf(false) }
    var initialSaleMode by remember { mutableStateOf("POS") }
    var previewSale by remember { mutableStateOf<SaleRecord?>(null) }
    var historySale by remember { mutableStateOf<SaleRecord?>(null) }
    var collectDueSale by remember { mutableStateOf<SaleRecord?>(null) }
    var partialDeliverSale by remember { mutableStateOf<SaleRecord?>(null) }

    // Single & Multi-Select Deletion State
    var selectionMode by remember { mutableStateOf(false) }
    var selectedSaleIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    if (!canDeleteSales && selectionMode) {
        selectionMode = false
        selectedSaleIds = emptySet()
    }
    val statusOptions = listOf(
        "ALL" to "All Sales",
        "POS" to "Quick POS",
        "ORDER" to "Sales Orders",
        "DUE" to "Collect Due",
        "DRAFT" to "Draft Orders",
        "CONFIRMED" to "Confirmed",
        "PARTIAL_DELIVERED" to "Partial Delivered",
        "DELIVERED" to "Delivered",
        "INVOICED" to "Invoiced",
        "RETURNED" to "Returns"
    )
    val updatedByOptions = remember(state.sales, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.sales.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }
    val selectedStatusLabel = statusOptions.firstOrNull { it.first == statusFilter }?.second ?: "All Sales"
    val hasActiveFilters = statusFilter != "ALL" || monthFilter != "ALL" || updatedByFilter != "ALL" || searchQuery.isNotBlank()

    val filteredSales = remember(state.sales, statusFilter, monthFilter, updatedByFilter, searchQuery) {
        state.sales.filter { s ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "POS" -> s.saleMode.equals("POS", ignoreCase = true)
                "ORDER" -> s.saleMode.equals("ORDER", ignoreCase = true)
                "DUE" -> s.duePaisa > 0L && s.status != SaleStatus.RETURNED.name && s.status != SaleStatus.CANCELLED.name
                else -> s.status == statusFilter
            }
            val matchMonth = InventoryReportEngine.matchesMonth(s.dateEpochMs, monthFilter)
            val matchUpdatedBy = matchesUpdatedBy(s.lastUpdatedBy, updatedByFilter)
            val matchSearch = searchQuery.isBlank() ||
                s.invoiceNumber.contains(searchQuery, ignoreCase = true) ||
                s.effectiveReference().contains(searchQuery, ignoreCase = true) ||
                s.saleTypeLabel().contains(searchQuery, ignoreCase = true) ||
                s.customerName.contains(searchQuery, ignoreCase = true) ||
                s.locationName.contains(searchQuery, ignoreCase = true) ||
                s.lastUpdatedBy.contains(searchQuery, ignoreCase = true)
            matchStatus && matchMonth && matchUpdatedBy && matchSearch
        }
    }

    val todaySales = remember(state.sales) {
        val (todayStart, todayEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.TODAY)
        state.sales.filter {
            it.status != SaleStatus.RETURNED.name &&
                it.status != SaleStatus.CANCELLED.name &&
                it.dateEpochMs in todayStart..todayEnd
        }
    }
    val todaySalesPaisa = remember(todaySales) { todaySales.sumOf { it.totalPaisa } }
    val todayPaidPaisa = remember(todaySales) { todaySales.sumOf { it.paidPaisa } }
    val todayDuePaisa = remember(todaySales) { todaySales.sumOf { it.duePaisa } }
    val dueSalesCount = remember(state.sales) {
        state.sales.count { it.duePaisa > 0L && it.status != SaleStatus.RETURNED.name && it.status != SaleStatus.CANCELLED.name }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!selectionMode) {
                SmallFloatingActionButton(
                    onClick = { initialSaleMode = "POS"; showNewSaleDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("new_pos_sale_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "New POS Sale",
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
            // 1. Compact Executive Today's Sales Summary Banner + Quick Actions
            item(key = "sales_banner") {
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
                                        text = "Today's Sales",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(todaySalesPaisa, lang),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${todaySales.size} Orders • Paid: ${MoneyUtils.formatBdt(todayPaidPaisa, lang, compact = true)} • Due: ${MoneyUtils.formatBdt(todayDuePaisa, lang, compact = true)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (dueSalesCount > 0) {
                                    Surface(
                                        onClick = { statusFilter = if (statusFilter == "DUE") "ALL" else "DUE" },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (statusFilter == "DUE") AmberWarning else Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier.testTag("sales_due_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = "Filter Due Sales",
                                                tint = if (statusFilter == "DUE") Color(0xFF1E293B) else Color(0xFFFDE68A),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "$dueSalesCount Due",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (statusFilter == "DUE") Color(0xFF1E293B) else Color.White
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
                                    onClick = { initialSaleMode = "POS"; showNewSaleDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    modifier = Modifier.weight(1f).height(34.dp).testTag("quick_pos_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.PointOfSale, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Quick POS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = RoyalBlue)
                                    }
                                }
                                Surface(
                                    onClick = { initialSaleMode = "ORDER"; showNewSaleDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.weight(1f).height(34.dp).testTag("new_sales_order_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Receipt, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Sales Order", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Single-Line Search + Status + Month + Updated By Filter Row
            item(key = "sales_search_and_filters_row") {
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
                        placeholder = "Search invoice, customer...",
                        contentDescription = "Search sales",
                        testTag = "sales_search_input",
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
                        testTag = "sales_status_filter",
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
                        testTag = "sales_month_filter",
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
                        testTag = "sales_updated_by_filter",
                        compact = true,
                        inline = true
                    )
                }
            }

            // 4. Compact List Header: Count + Reset + Multi-Select Toggle
            item(key = "sales_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Sales", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${filteredSales.size} of ${state.sales.size}",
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
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp).testTag("sales_reset_filters")
                                ) {
                                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (canDeleteSales && filteredSales.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        selectionMode = !selectionMode
                                        if (!selectionMode) selectedSaleIds = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp).testTag("sales_select_mode_button")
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

            // Bulk Selection Action Bar
            if (selectionMode) {
                item(key = "sales_bulk_bar") {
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
                            Text(
                                "${selectedSaleIds.size} selected",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    selectedSaleIds = if (selectedSaleIds.size == filteredSales.size) emptySet()
                                    else filteredSales.map { it.id }.toSet()
                                }) {
                                    Text(if (selectedSaleIds.size == filteredSales.size) "Clear" else "Select All")
                                }
                                Button(
                                    enabled = selectedSaleIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                    onClick = { pendingDeleteIds = selectedSaleIds.toList() },
                                    modifier = Modifier.testTag("sales_bulk_delete_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete (${selectedSaleIds.size})")
                                }
                            }
                        }
                    }
                }
            }

            if (filteredSales.isEmpty()) {
                item(key = "sales_empty") {
                    EmptyStateCard(
                        icon = Icons.Filled.PointOfSale,
                        title = "No sales found",
                        subtitle = "Tap Quick POS or Sales Order above, or reset your active filters."
                    )
                }
            } else {
                items(filteredSales, key = { it.id }) { sale ->
                    val isChecked = sale.id in selectedSaleIds
                    val isPos = sale.saleMode.equals("POS", ignoreCase = true)
                    val accentColor = when {
                        sale.status == SaleStatus.RETURNED.name || sale.status == SaleStatus.CANCELLED.name -> CrimsonAlert
                        sale.duePaisa > 0L && sale.status == SaleStatus.INVOICED.name -> AmberWarning
                        else -> statusColorFor(sale.status)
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
                                selectedSaleIds = if (isChecked) selectedSaleIds - sale.id else selectedSaleIds + sale.id
                            } else {
                                previewSale = sale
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
                                                selectedSaleIds = if (checked) selectedSaleIds + sale.id else selectedSaleIds - sale.id
                                            },
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = "${sale.invoiceNumber} • ${sale.customerName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${MoneyUtils.formatDateTime(sale.dateEpochMs)} • ${sale.locationName.ifBlank { "Main Warehouse" }} • ${sale.paymentMethod}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = (if (isPos) CobaltBlue else IndigoAccent).copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = sale.saleTypeLabel(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isPos) CobaltBlue else IndigoAccent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = "Ref: ${sale.effectiveReference()}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            StatusPill(sale.status.replace("_", " "), statusColorFor(sale.status))
                                            if (!selectionMode && canDeleteSales) {
                                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                                    IconButton(
                                                        onClick = { pendingDeleteIds = listOf(sale.id) },
                                                        modifier = Modifier.size(30.dp).testTag("delete_sale_${sale.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = "Delete Sale", tint = CrimsonAlert, modifier = Modifier.size(17.dp))
                                                    }
                                                }
                                            }
                                        }
                                        if (sale.status == SaleStatus.INVOICED.name && sale.duePaisa > 0L) {
                                            Text(
                                                text = "Due Pending",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = CrimsonAlert
                                            )
                                        }
                                    }
                                }

                                // Show ONLY product lines with pending delivery (hide once fully delivered)
                                val pendingDeliveryLines = if (
                                    sale.status == SaleStatus.CANCELLED.name ||
                                    sale.status == SaleStatus.RETURNED.name
                                ) {
                                    emptyList()
                                } else {
                                    sale.lines.filter { line ->
                                        line.effectiveDeliveredQty(sale.delivered) < line.quantity
                                    }
                                }
                                if (pendingDeliveryLines.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        pendingDeliveryLines.forEach { line ->
                                            val delQty = line.effectiveDeliveredQty(sale.delivered)
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    text = line.productName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = "Del $delQty/${line.quantity} @ ${MoneyUtils.formatBdt(line.unitPricePaisa, lang)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = AmberWarning
                                                )
                                            }
                                        }
                                    }
                                }

                                // Inline Side-by-Side Totals Strip (Total: ... Paid: ... Due: ...)
                                val dueDisplay = if (sale.status == SaleStatus.RETURNED.name) 0L else sale.duePaisa
                                InlineTradeTotalsBar(
                                    totalPaisa = sale.totalPaisa,
                                    paidPaisa = sale.paidPaisa,
                                    duePaisa = dueDisplay,
                                    lang = lang
                                )
                                LastUpdatedByTag(sale.lastUpdatedBy)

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
                                            when (sale.status) {
                                                SaleStatus.DRAFT.name -> {
                                                    Button(
                                                        onClick = { onAdvanceOrder(sale.id, "CONFIRM", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Confirm Order", style = MaterialTheme.typography.labelMedium) }
                                                    OutlinedButton(
                                                        onClick = { onAdvanceOrder(sale.id, "CANCEL", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Cancel", style = MaterialTheme.typography.labelMedium) }
                                                }
                                                SaleStatus.CONFIRMED.name -> {
                                                    Button(
                                                        onClick = { onAdvanceOrder(sale.id, "DELIVER", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Deliver All", style = MaterialTheme.typography.labelMedium) }
                                                    OutlinedButton(
                                                        onClick = { partialDeliverSale = sale },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp).testTag("partial_delivery_${sale.id}")
                                                    ) { Text("Partial Delivery", style = MaterialTheme.typography.labelMedium) }
                                                    OutlinedButton(
                                                        onClick = { onAdvanceOrder(sale.id, "CANCEL", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Cancel", style = MaterialTheme.typography.labelMedium) }
                                                }
                                                SaleStatus.PARTIAL_DELIVERED.name -> {
                                                    Button(
                                                        onClick = { onAdvanceOrder(sale.id, "DELIVER", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Deliver Remaining", style = MaterialTheme.typography.labelMedium) }
                                                    OutlinedButton(
                                                        onClick = { partialDeliverSale = sale },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp).testTag("partial_delivery_${sale.id}")
                                                    ) { Text("Partial Delivery", style = MaterialTheme.typography.labelMedium) }
                                                    TextButton(
                                                        onClick = { onReturnSale(sale.id) },
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Return", color = CrimsonAlert, style = MaterialTheme.typography.labelMedium) }
                                                }
                                                SaleStatus.DELIVERED.name -> {
                                                    Button(
                                                        onClick = { onAdvanceOrder(sale.id, "INVOICE", emptyMap()) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Post Invoice", style = MaterialTheme.typography.labelMedium) }
                                                    TextButton(
                                                        onClick = { onReturnSale(sale.id) },
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Return", color = CrimsonAlert, style = MaterialTheme.typography.labelMedium) }
                                                }
                                                SaleStatus.INVOICED.name -> {
                                                    if (sale.duePaisa > 0L) {
                                                        Button(
                                                            onClick = { collectDueSale = sale },
                                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                                            shape = btnShape,
                                                            contentPadding = compactPadding,
                                                            modifier = Modifier.height(30.dp).testTag("collect_due_${sale.id}")
                                                        ) { Text("Collect Due", style = MaterialTheme.typography.labelMedium) }
                                                    }
                                                    TextButton(
                                                        onClick = { onReturnSale(sale.id) },
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(30.dp)
                                                    ) { Text("Return", color = CrimsonAlert, style = MaterialTheme.typography.labelMedium) }
                                                }
                                            }
                                            // Always-visible PDF button from DRAFT onwards
                                            OutlinedButton(
                                                enabled = !isExporting,
                                                onClick = {
                                                    if (isExporting) return@OutlinedButton
                                                    isExporting = true
                                                    scope.launch {
                                                        try {
                                                            ExportManager.exportInvoicePdfAndShareAsync(context, state.activeShop, sale, lang).onFailure { err ->
                                                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } finally {
                                                            isExporting = false
                                                        }
                                                    }
                                                },
                                                shape = btnShape,
                                                contentPadding = compactPadding,
                                                modifier = Modifier.height(30.dp).testTag("pdf_sale_${sale.id}")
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

    // Pre-Deletion Audit Review Gate for Single / Bulk Sales
    if (pendingDeleteIds.isNotEmpty()) {
        val targetSales = remember(state.sales, pendingDeleteIds) {
            state.sales.filter { it.id in pendingDeleteIds }
        }
        val targetIdsSet = remember(targetSales) { targetSales.map { it.id }.toSet() }
        val linkedJournalIds = remember(state.journalEntries, targetIdsSet) {
            state.journalEntries.filter { it.referenceId in targetIdsSet }.map { it.id }.toSet()
        }
        val linkedPaymentIds = remember(state.payments, targetIdsSet) {
            state.payments.filter { it.referenceId in targetIdsSet }.map { it.id }.toSet()
        }
        val historyLogs = remember(state.auditLogs, targetSales, linkedJournalIds, linkedPaymentIds) {
            AuditTrailEngine.historyForEntities(
                auditLogs = state.auditLogs,
                entityIds = targetIdsSet,
                entityRefs = targetSales.map { it.invoiceNumber }.toSet(),
                linkedJournalIds = linkedJournalIds,
                linkedPaymentIds = linkedPaymentIds
            )
        }
        PreDeletionAuditDialog(
            title = "Review & Delete ${pendingDeleteIds.size} Sale(s)",
            impactSummary = "Permanently deletes the selected sale(s) along with ${linkedJournalIds.size} linked journal(s), ${linkedPaymentIds.size} receipt(s), and stock movements. Product stock, customer dues, and ledger balances will be rolled back automatically.",
            targets = targetSales.map { s ->
                DeletionTargetPreview(
                    id = s.id,
                    refLabel = "${s.invoiceNumber} • ${s.customerName}",
                    subtitle = "${s.saleTypeLabel()} • ${s.status} • ${MoneyUtils.formatDateTime(s.dateEpochMs)}",
                    amountLabel = MoneyUtils.formatBdt(s.totalPaisa, lang),
                    impactNote = "Paid ${MoneyUtils.formatBdt(s.paidPaisa, lang)} • Due ${MoneyUtils.formatBdt(s.duePaisa, lang)}"
                )
            },
            historyLogs = historyLogs,
            fallbackProvenance = targetSales.joinToString("\n") { AuditTrailEngine.saleSnapshot(it) },
            confirmButtonTestTag = "confirm_delete_sales_button",
            onDismiss = { pendingDeleteIds = emptyList() },
            onConfirmDelete = { reason ->
                onDeleteSales(pendingDeleteIds, reason)
                selectedSaleIds = selectedSaleIds - pendingDeleteIds.toSet()
                if (selectedSaleIds.isEmpty()) selectionMode = false
                pendingDeleteIds = emptyList()
            }
        )
    }

    if (showNewSaleDialog) {
        NewSalePosDialog(
            state = state,
            initialMode = initialSaleMode,
            onDismiss = { showNewSaleDialog = false },
            onQuickCreateCustomer = onQuickCreateCustomer,
            onSubmit = { mode, custId, custName, lines, vat, cash, bank, mfs, note, loc, customPays, refNo ->
                onCreateSale(mode, custId, custName, lines, vat, cash, bank, mfs, note, loc, customPays, refNo)
                showNewSaleDialog = false
            }
        )
    }

    val activePreview = previewSale
    if (activePreview != null) {
        AlertDialog(
            onDismissRequest = { previewSale = null },
            title = { Text("Invoice ${activePreview.invoiceNumber}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(state.activeShop.shopName, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sale Type:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            text = activePreview.saleTypeLabel(),
                            color = if (activePreview.saleMode == "POS") CobaltBlue else IndigoAccent
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Reference:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(activePreview.effectiveReference(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    Text("Customer: ${activePreview.customerName}", style = MaterialTheme.typography.bodySmall)
                    Text("Location: ${activePreview.locationName.ifBlank { "Main Warehouse" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Date: ${MoneyUtils.formatDateTime(activePreview.dateEpochMs)}", style = MaterialTheme.typography.bodySmall)
                    LastUpdatedByTag(activePreview.lastUpdatedBy)
                    HorizontalDivider()
                    activePreview.lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${line.productName} x${line.quantity}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(MoneyUtils.formatBdt(line.lineTotalPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyUtils.formatBdt(activePreview.subtotalPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    if (activePreview.discountPaisa > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Discount", style = MaterialTheme.typography.bodySmall)
                            Text("-${MoneyUtils.formatBdt(activePreview.discountPaisa, lang)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    if (activePreview.vatPaisa > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("VAT", style = MaterialTheme.typography.bodySmall)
                            Text(MoneyUtils.formatBdt(activePreview.vatPaisa, lang), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Grand Total", style = MaterialTheme.typography.titleSmall)
                        Text(MoneyUtils.formatBdt(activePreview.totalPaisa, lang), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Paid / Due", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${MoneyUtils.formatBdt(activePreview.paidPaisa, lang)} / ${MoneyUtils.formatBdt(activePreview.duePaisa, lang)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                        )
                    }
                    val saleMethodBreakdown = remember(state.payments, activePreview, state.activeShop) {
                        val linked = state.payments.filter { p ->
                            p.direction == "CUSTOMER_RECEIPT" &&
                                (p.referenceId == activePreview.id ||
                                    (p.referenceNumber.isNotBlank() && p.referenceNumber == activePreview.invoiceNumber))
                        }
                        val totals = linkedMapOf<String, Long>()
                        linked.forEach { p ->
                            if (p.amountPaisa > 0L) {
                                val methodLabel = state.activeShop.resolvePaymentMethod(p.method).label
                                totals[methodLabel] = (totals[methodLabel] ?: 0L) + p.amountPaisa
                            }
                        }
                        if (totals.isEmpty() && activePreview.paidPaisa > 0L) {
                            val fallbackLabel = when (activePreview.paymentMethod.uppercase()) {
                                "SPLIT", "CREDIT", "" -> "Paid"
                                else -> state.activeShop.resolvePaymentMethod(activePreview.paymentMethod).label
                            }
                            totals[fallbackLabel] = activePreview.paidPaisa
                        }
                        totals.toList()
                    }
                    PaymentMethodBreakdownCard(
                        methodAmounts = saleMethodBreakdown,
                        duePaisa = if (activePreview.status == SaleStatus.RETURNED.name || activePreview.status == SaleStatus.CANCELLED.name) 0L else activePreview.duePaisa,
                        dueLabel = "Due / Credit",
                        emptyMessage = "No payments received yet",
                        lang = lang
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (activePreview.status == SaleStatus.INVOICED.name && activePreview.duePaisa > 0L) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                            onClick = {
                                val target = activePreview
                                previewSale = null
                                collectDueSale = target
                            }
                        ) { Text("Collect Due") }
                    }
                    Button(
                        enabled = !isExporting,
                        onClick = {
                            if (isExporting) return@Button
                            isExporting = true
                            scope.launch {
                                try {
                                    ExportManager.exportInvoicePdfAndShareAsync(context, state.activeShop, activePreview, lang).onFailure { err ->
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
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val target = activePreview
                            previewSale = null
                            historySale = target
                        },
                        modifier = Modifier.testTag("sale_history_button")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("History")
                    }
                    TextButton(onClick = { previewSale = null }) { Text("Close") }
                }
            }
        )
    }

    historySale?.let { target ->
        val linkedJournalIds = remember(state.journalEntries, target.id) {
            state.journalEntries.filter { it.referenceId == target.id }.map { it.id }.toSet()
        }
        val linkedPaymentIds = remember(state.payments, target.id) {
            state.payments.filter { it.referenceId == target.id }.map { it.id }.toSet()
        }
        val logs = remember(state.auditLogs, target.id, target.invoiceNumber, linkedJournalIds, linkedPaymentIds) {
            AuditTrailEngine.historyForEntities(
                auditLogs = state.auditLogs,
                entityIds = setOf(target.id),
                entityRefs = setOf(target.invoiceNumber),
                linkedJournalIds = linkedJournalIds,
                linkedPaymentIds = linkedPaymentIds
            )
        }
        TransactionAuditHistoryDialog(
            title = "Invoice ${target.invoiceNumber} History",
            subtitle = "${target.customerName} • ${MoneyUtils.formatBdt(target.totalPaisa, lang)}",
            historyLogs = logs,
            emptyFallbackProvenance = AuditTrailEngine.saleSnapshot(target),
            onDismiss = { historySale = null }
        )
    }

    val dueSale = collectDueSale
    if (dueSale != null) {
        var amtText by remember(dueSale.id) { mutableStateOf(MoneyUtils.paisaToEditableBdt(dueSale.duePaisa)) }
        var methodCode by remember(dueSale.id) { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        AlertDialog(
            onDismissRequest = { collectDueSale = null },
            title = { Text("Collect Due — ${dueSale.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${dueSale.saleTypeLabel()} • Ref: ${dueSale.effectiveReference()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Remaining Due: ${MoneyUtils.formatBdt(dueSale.duePaisa, lang)}", style = MaterialTheme.typography.labelLarge, color = CrimsonAlert)
                    OutlinedTextField(
                        value = amtText, onValueChange = { amtText = it },
                        label = { Text("Amount (BDT ৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("collect_due_amount_input")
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
                Button(
                    onClick = {
                        val paisa = MoneyUtils.bdtToPaisa(amtText)
                        if (paisa > 0L) {
                            onCollectPayment(
                                dueSale.customerId,
                                dueSale.customerName,
                                dueSale.id,
                                methodCode,
                                paisa,
                                "Due collection ${dueSale.invoiceNumber} (${dueSale.effectiveReference()})"
                            )
                            collectDueSale = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_collect_due_button")
                ) { Text("Collect Payment") }
            },
            dismissButton = { TextButton(onClick = { collectDueSale = null }) { Text("Cancel") } }
        )
    }

    // Per-Product Partial Delivery Selection Dialog
    val pDeliver = partialDeliverSale
    if (pDeliver != null) {
        val loc = pDeliver.locationName.ifBlank { "Main Warehouse" }
        val prodById = remember(state.products) { state.products.associateBy { it.id } }
        val dialogItems = remember(pDeliver, prodById) {
            pDeliver.lines.mapIndexed { idx, line ->
                val avail = prodById[line.productId]?.stockAt(loc)
                PartialFulfillmentItem(
                    lineIndex = idx,
                    productName = line.productName,
                    orderedQty = line.quantity,
                    alreadyDoneQty = line.effectiveDeliveredQty(pDeliver.delivered),
                    availableAtLocation = avail
                )
            }
        }
        PartialFulfillmentDialog(
            title = "Partial Delivery — ${pDeliver.invoiceNumber}",
            subtitle = "Select which products and how many units to deliver now from $loc.",
            actionLabel = "Deliver Selected",
            doneVerb = "Delivered",
            items = dialogItems,
            onDismiss = { partialDeliverSale = null },
            onConfirm = { qtyMap ->
                onAdvanceOrder(pDeliver.id, "DELIVER_PARTIAL", qtyMap)
                partialDeliverSale = null
            }
        )
    }
}

@Composable
private fun NewSalePosDialog(
    state: ErpUiState,
    initialMode: String,
    onDismiss: () -> Unit,
    onQuickCreateCustomer: (name: String, mobile: String, address: String) -> Unit,
    onSubmit: (
        mode: String, customerId: String, customerName: String,
        lines: List<ErpTradeRepository.CartLineInput>, applyVat: Boolean,
        cash: Long, bank: Long, mfs: Long, note: String,
        locationName: String, customPayments: List<Pair<String, Long>>,
        referenceNumber: String
    ) -> Unit
) {
    val locations = remember(state.activeShop.locations) { state.activeShop.effectiveLocations() }
    val defaultSuffix = remember { (System.currentTimeMillis() % 100000L).toString().padStart(5, '0') }

    var mode by remember { mutableStateOf(initialMode) }
    var selectedCustomerId by remember { mutableStateOf(if (initialMode == "POS") "walkin" else "") }
    var selectedCustomerName by remember { mutableStateOf(if (initialMode == "POS") "Walk-in Customer" else "") }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var quickAddPrefillName by remember { mutableStateOf("") }
    var pendingCreatedCustomerName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.customers, pendingCreatedCustomerName) {
        val target = pendingCreatedCustomerName ?: return@LaunchedEffect
        val match = state.customers.firstOrNull { it.name.equals(target, ignoreCase = true) }
        if (match != null) {
            selectedCustomerId = match.id
            selectedCustomerName = match.name
            pendingCreatedCustomerName = null
        }
    }

    var selectedLocation by remember { mutableStateOf(locations.firstOrNull() ?: "Main Warehouse") }
    var applyVat by remember { mutableStateOf(state.activeShop.defaultVatRateBps > 0) }
    var discountBdt by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }

    val cart = remember { mutableStateListOf<ErpTradeRepository.CartLineInput>() }
    var showSelectProductDialog by remember { mutableStateOf(false) }
    var editingCartIndex by remember { mutableStateOf<Int?>(null) }

    val customerPartnerOptions = remember(state.customers) {
        listOf(
            PartnerOption(
                id = "walkin",
                name = "Walk-in Customer",
                phone = "Counter / Default"
            )
        ) + state.customers.map { c ->
            PartnerOption(
                id = c.id,
                name = c.name,
                phone = c.mobile,
                address = c.address,
                duePaisa = c.currentDuePaisa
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
                defaultPricePaisa = p.salesPricePaisa
            )
        }
    }

    val subtotalPaisa = cart.sumOf { MoneyUtils.computeLineSubtotalPaisa(it.quantity, it.unitPricePaisa) }
    val discPaisa = MoneyUtils.bdtToPaisa(discountBdt).coerceIn(0L, subtotalPaisa)
    val netPaisa = subtotalPaisa - discPaisa
    val vatPaisa = if (applyVat) MoneyUtils.computeVatPaisa(netPaisa, state.activeShop.defaultVatRateBps) else 0L
    val grandTotalPaisa = netPaisa + vatPaisa

    fun switchMode(newMode: String) {
        mode = newMode
        if (newMode == "POS" && selectedCustomerId.isBlank()) {
            selectedCustomerId = "walkin"
            selectedCustomerName = "Walk-in Customer"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == "POS") "Quick POS Sale" else "New Sales Order") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Sale Type chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sale Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == "POS",
                            onClick = { switchMode("POS") },
                            label = { Text("Quick POS") },
                            modifier = Modifier.testTag("sale_type_pos_chip")
                        )
                        FilterChip(
                            selected = mode == "ORDER",
                            onClick = { switchMode("ORDER") },
                            label = { Text("Sales Order") },
                            modifier = Modifier.testTag("sale_type_order_chip")
                        )
                    }
                }

                // 2. Sell From Location
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sell From Location", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        locations.forEach { loc ->
                            FilterChip(
                                selected = selectedLocation == loc,
                                onClick = { selectedLocation = loc },
                                label = { Text(loc) },
                                modifier = Modifier.testTag("sale_loc_${loc.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }

                // 4. Clean Select Customer Dropdown
                PartnerSearchSelectBox(
                    partyLabel = "Customer",
                    selectedId = selectedCustomerId,
                    selectedName = selectedCustomerName,
                    options = customerPartnerOptions,
                    onSelect = { partner ->
                        selectedCustomerId = partner.id
                        selectedCustomerName = partner.name
                    },
                    onRequestAddNew = { prefill ->
                        quickAddPrefillName = prefill
                        showQuickAddCustomer = true
                    },
                    testTagPrefix = "sale"
                )

                // 5. Select Product Button (opens Search Product -> Qty & Price dialog)
                OutlinedButton(
                    onClick = {
                        editingCartIndex = null
                        showSelectProductDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sale_select_product_button")
                ) {
                    Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Select Product", fontWeight = FontWeight.SemiBold)
                }

                // 6. Added Items + Totals
                if (cart.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Order Items (${cart.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        cart.forEachIndexed { idx, line ->
                            val lineTotal = MoneyUtils.computeLineSubtotalPaisa(line.quantity, line.unitPricePaisa)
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
                                            "${line.quantity} × ${MoneyUtils.formatBdt(line.unitPricePaisa)} = ${MoneyUtils.formatBdt(lineTotal)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingCartIndex = idx
                                                showSelectProductDialog = true
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit Item", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { cart.removeAt(idx) },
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
                            Text("Apply VAT (${state.activeShop.defaultVatRateBps / 100.0}%)", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = discountBdt, onValueChange = { discountBdt = it },
                            label = { Text("Order Discount (৳)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )

                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (selectedCustomerName.isNotBlank()) {
                                    Text(
                                        text = "Customer: $selectedCustomerName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Grand Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        MoneyUtils.formatBdt(grandTotalPaisa),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = EmeraldSuccess
                                    )
                                }
                                if (vatPaisa > 0L) {
                                    Text(
                                        text = "Includes VAT: ${MoneyUtils.formatBdt(vatPaisa)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (mode == "POS") {
                            Surface(
                                color = CobaltBlue.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Quick POS will confirm, deduct stock from $selectedLocation, post invoice, and stop at Collect Due so you can receive payment next.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CobaltBlue,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = cart.isNotEmpty() && selectedCustomerId.isNotBlank(),
                onClick = {
                    val linesWithDisc = if (discPaisa > 0L && cart.isNotEmpty()) {
                        cart.mapIndexed { idx, l -> if (idx == 0) l.copy(discountPaisa = discPaisa) else l }
                    } else cart.toList()
                    val autoRef = if (mode == "POS") "POS-REF-$defaultSuffix" else "SO-REF-$defaultSuffix"
                    // Quick POS stops at Collect Due (paid = 0, due = grandTotal, status = INVOICED)
                    onSubmit(
                        mode, selectedCustomerId, selectedCustomerName, linesWithDisc, applyVat,
                        0L, 0L, 0L, note, selectedLocation, emptyList(), autoRef
                    )
                },
                modifier = Modifier.testTag("confirm_sale_button")
            ) { Text(if (mode == "POS") "Post to Collect Due" else "Create Sales Order") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showSelectProductDialog) {
        val editIdx = editingCartIndex
        val existingLine = editIdx?.let { cart.getOrNull(it) }
        val initialProd = existingLine?.let { line -> productOptions.firstOrNull { it.id == line.productId } }
        SelectProductForOrderDialog(
            title = "Select Product",
            priceLabel = "Sales Unit Price (৳)",
            locationName = selectedLocation,
            products = productOptions,
            initialProduct = initialProd,
            initialQty = existingLine?.quantity ?: 1L,
            initialPricePaisa = existingLine?.unitPricePaisa,
            confirmLabel = if (existingLine != null) "Update Item" else "Add to Order",
            onDismiss = {
                showSelectProductDialog = false
                editingCartIndex = null
            },
            onConfirm = { prod, qty, unitPricePaisa ->
                val newLine = ErpTradeRepository.CartLineInput(
                    productId = prod.id,
                    productName = prod.name,
                    quantity = qty,
                    unitPricePaisa = unitPricePaisa
                )
                if (editIdx != null && editIdx in cart.indices) {
                    cart[editIdx] = newLine
                } else {
                    val existingIdx = cart.indexOfFirst { it.productId == prod.id && it.unitPricePaisa == unitPricePaisa }
                    if (existingIdx >= 0) {
                        val old = cart[existingIdx]
                        cart[existingIdx] = old.copy(quantity = old.quantity + qty)
                    } else {
                        cart.add(newLine)
                    }
                }
                showSelectProductDialog = false
                editingCartIndex = null
            }
        )
    }

    if (showQuickAddCustomer) {
        QuickAddContactDialog(
            partyLabel = "Customer",
            initialName = quickAddPrefillName,
            onDismiss = { showQuickAddCustomer = false },
            onSave = { custName, custMobile, custAddr ->
                pendingCreatedCustomerName = custName
                onQuickCreateCustomer(custName, custMobile, custAddr)
                showQuickAddCustomer = false
            }
        )
    }
}

@Composable
internal fun InlineTradeTotalsBar(
    totalPaisa: Long,
    paidPaisa: Long,
    duePaisa: Long,
    lang: AppLanguage,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(7.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            InlineAmountPair(
                label = "Total:",
                value = MoneyUtils.formatBdt(totalPaisa, lang),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            InlineAmountPair(
                label = "Paid:",
                value = MoneyUtils.formatBdt(paidPaisa, lang),
                valueColor = EmeraldSuccess
            )
            InlineAmountPair(
                label = "Due:",
                value = MoneyUtils.formatBdt(duePaisa, lang),
                valueColor = if (duePaisa > 0L) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun InlineAmountPair(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun PaymentMethodBreakdownCard(
    methodAmounts: List<Pair<String, Long>>,
    duePaisa: Long,
    dueLabel: String,
    emptyMessage: String,
    lang: AppLanguage,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth().testTag("payment_method_breakdown_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Payments,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Payment Method Breakdown",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (methodAmounts.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                methodAmounts.forEach { (methodLabel, amountPaisa) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(EmeraldSuccess, CircleShape)
                            )
                            Text(
                                text = methodLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = MoneyUtils.formatBdt(amountPaisa, lang),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = EmeraldSuccess
                        )
                    }
                }
            }
            if (duePaisa > 0L) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(CrimsonAlert, CircleShape)
                        )
                        Text(
                            text = dueLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = CrimsonAlert
                        )
                    }
                    Text(
                        text = MoneyUtils.formatBdt(duePaisa, lang),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = CrimsonAlert
                    )
                }
            }
        }
    }
}

