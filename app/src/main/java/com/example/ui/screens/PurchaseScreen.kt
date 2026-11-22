package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PurchaseRecord
import com.example.data.remote.ErpTradeRepository
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OrderProductOption
import com.example.ui.components.PartialFulfillmentDialog
import com.example.ui.components.PartialFulfillmentItem
import com.example.ui.components.PartnerOption
import com.example.ui.components.PartnerSearchSelectBox
import com.example.ui.components.QuickAddContactDialog
import com.example.ui.components.SelectProductForOrderDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.state.ErpUiState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily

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
    onDeletePurchases: (List<String>) -> Unit,
    onQuickCreateVendor: (name: String, mobile: String, address: String) -> Unit = { _, _, _ -> }
) {
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeletePurchases = remember(state.activeRole, state.activeShop.rolePermissions) {
        PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_PURCHASES, state.activeShop.rolePermissions)
    }

    var statusFilter by remember { mutableStateOf("ALL") }
    var showCreatePo by remember { mutableStateOf(false) }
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

    val filtered = remember(state.purchases, statusFilter) {
        state.purchases.filter { p ->
            when (statusFilter) {
                "ALL" -> true
                "UNPAID" -> p.billed && p.duePaisa > 0L && p.status != PurchaseStatus.RETURNED.name
                else -> p.status == statusFilter
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(
                    onClick = { showCreatePo = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("new_po_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Create Purchase Order")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Vendor Payables Balance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                text = MoneyUtils.formatBdt(state.kpis.vendorPayablesPaisa, lang),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${state.purchases.size} Purchase Orders • ${state.vendors.size} Vendors",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Button(onClick = { showCreatePo = true }, modifier = Modifier.testTag("create_po_button")) {
                            Text("New PO")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "All",
                            "DRAFT" to "Draft",
                            "CONFIRMED" to "Confirmed",
                            "PARTIAL_RECEIVED" to "Partial Rec.",
                            "RECEIVED" to "Received",
                            "BILLED" to "Billed",
                            "UNPAID" to "Unpaid"
                        ).forEach { (k, label) ->
                            FilterChip(selected = statusFilter == k, onClick = { statusFilter = k }, label = { Text(label) })
                        }
                    }
                    if (canDeletePurchases && filtered.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedPurchaseIds = emptySet()
                            },
                            modifier = Modifier.testTag("purchases_select_mode_button")
                        ) {
                            Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (selectionMode) "Done" else "Select")
                        }
                    }
                }
            }

            if (selectionMode) {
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
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.ShoppingCart,
                        title = "No purchase orders yet",
                        subtitle = "Create a Purchase Order, confirm it, validate goods receipt into your location to update WAC stock, then post Vendor Bill."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { po ->
                    val isChecked = po.id in selectedPurchaseIds
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable(enabled = selectionMode) {
                            selectedPurchaseIds = if (isChecked) selectedPurchaseIds - po.id else selectedPurchaseIds + po.id
                        }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedPurchaseIds = if (checked) selectedPurchaseIds + po.id else selectedPurchaseIds - po.id
                                        }
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("${po.poNumber} • ${po.vendorName}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${MoneyUtils.formatDateTime(po.dateEpochMs)} • ${po.locationName.ifBlank { "Main Store" }} • ${po.lines.size} items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(po.status.replace("_", " "), statusColorFor(po.status))
                                    if (!selectionMode && canDeletePurchases) {
                                        IconButton(
                                            onClick = { pendingDeleteIds = listOf(po.id) },
                                            modifier = Modifier.size(36.dp).testTag("delete_purchase_${po.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete Purchase", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            po.lines.forEach { l ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(l.productName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(
                                        "Rec ${l.receivedQty}/${l.orderedQty} @ ${MoneyUtils.formatBdt(l.unitPricePaisa, lang)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = if (l.receivedQty >= l.orderedQty) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total: ${MoneyUtils.formatBdt(po.totalPaisa, lang)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily))
                                Text("Paid: ${MoneyUtils.formatBdt(po.paidPaisa, lang)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = EmeraldSuccess)
                                if (po.duePaisa > 0L && po.status != PurchaseStatus.RETURNED.name) {
                                    Text("Due: ${MoneyUtils.formatBdt(po.duePaisa, lang)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = CrimsonAlert)
                                }
                            }

                            if (!selectionMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when (po.status) {
                                        PurchaseStatus.DRAFT.name -> {
                                            Button(onClick = { onProcessPurchaseAction(po.id, "CONFIRM", emptyMap()) }) { Text("Confirm PO") }
                                            OutlinedButton(onClick = { onProcessPurchaseAction(po.id, "CANCEL", emptyMap()) }) { Text("Cancel") }
                                        }
                                        PurchaseStatus.CONFIRMED.name, PurchaseStatus.PARTIAL_RECEIVED.name -> {
                                            Button(onClick = { onProcessPurchaseAction(po.id, "RECEIVE_ALL", emptyMap()) }) {
                                                Text(if (po.status == PurchaseStatus.PARTIAL_RECEIVED.name) "Receive Remaining" else "Receive All")
                                            }
                                            OutlinedButton(
                                                onClick = { partialReceivePo = po },
                                                modifier = Modifier.testTag("partial_receipt_${po.id}")
                                            ) { Text("Partial Receipt") }
                                        }
                                        PurchaseStatus.RECEIVED.name -> {
                                            Button(onClick = { onProcessPurchaseAction(po.id, "BILL", emptyMap()) }) { Text("Post Vendor Bill") }
                                            TextButton(onClick = { onProcessPurchaseAction(po.id, "RETURN", emptyMap()) }) { Text("Return", color = CrimsonAlert) }
                                        }
                                        PurchaseStatus.BILLED.name -> {
                                            if (po.duePaisa > 0L) {
                                                Button(onClick = { payingPurchase = po }) { Text("Pay Vendor") }
                                            }
                                            TextButton(onClick = { onProcessPurchaseAction(po.id, "RETURN", emptyMap()) }) { Text("Return", color = CrimsonAlert) }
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

    if (pendingDeleteIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = emptyList() },
            title = { Text("Delete ${pendingDeleteIds.size} Purchase Transaction(s)?") },
            text = {
                Text("This permanently deletes the selected purchase order(s) along with ALL related journal entries, vendor payments, and stock movements — automatically rolling back product stock, vendor payable, and ledger account balances. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeletePurchases(pendingDeleteIds)
                        selectedPurchaseIds = selectedPurchaseIds - pendingDeleteIds.toSet()
                        if (selectedPurchaseIds.isEmpty()) selectionMode = false
                        pendingDeleteIds = emptyList()
                    },
                    modifier = Modifier.testTag("confirm_delete_purchases_button")
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteIds = emptyList() }) { Text("Cancel") } }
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
        val loc = pRec.locationName.ifBlank { "Main Store" }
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

    var selectedLocation by remember { mutableStateOf(locations.firstOrNull() ?: "Main Store") }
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
