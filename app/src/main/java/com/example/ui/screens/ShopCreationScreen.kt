package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Straighten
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.model.Shop
import com.example.domain.ErpStrings
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue

private enum class MasterListType(val title: String) {
    PAYMENT_METHOD("Payment Method"),
    UNIT_OF_MEASURE("Unit of Measure"),
    LOCATION("Location / Warehouse")
}

private data class MasterItemDeleteRequest(
    val type: MasterListType,
    val key: String,
    val displayName: String,
    val usageSummary: String?
)

@Composable
fun ShopCreationScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onSwitchShop: (String) -> Unit,
    onCreateShop: (name: String, address: String, phone: String) -> Unit,
    onDeleteShop: (String) -> Unit,
    onUpdateShopSettings: (
        shopName: String, address: String, phone: String, prefix: String,
        vatBps: Int, allowNegStock: Boolean, reqApproval: Boolean, fy: String, lockEpochMs: Long
    ) -> Unit,
    onAddPaymentMethod: (label: String, code: String, accountCode: String) -> Unit,
    onRemovePaymentMethod: (code: String) -> Unit,
    onAddUnitOfMeasure: (String) -> Unit,
    onRemoveUnitOfMeasure: (String) -> Unit,
    onAddLocation: (String) -> Unit,
    onRemoveLocation: (String) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val shop = state.activeShop
    val paymentMethods = remember(shop.paymentMethods) { shop.effectivePaymentMethods() }
    val units = remember(shop.unitsOfMeasure) { shop.effectiveUnits() }
    val locations = remember(shop.locations) { shop.effectiveLocations() }
    val canDeleteInventory = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_INVENTORY, shop.rolePermissions)
    val canManageSettings = PermissionGuard.hasPermission(state.activeRole, Permission.MANAGE_SETTINGS, shop.rolePermissions)

    var expandedShopId by remember { mutableStateOf<String?>(null) }
    var showNewShopDialog by remember { mutableStateOf(false) }
    var deletingShop by remember { mutableStateOf<Shop?>(null) }
    var pendingMasterDelete by remember { mutableStateOf<MasterItemDeleteRequest?>(null) }
    var showAddPaymentMethodDialog by remember { mutableStateOf(false) }
    var showAddUnitDialog by remember { mutableStateOf(false) }
    var showAddLocationDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.shopCreation(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Create New Isolated Shop Hero Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalBlue.copy(alpha = 0.08f)),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(24.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Multi-Shop & Branch Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Each shop has its own isolated inventory, Chart of Accounts, sales, purchases, and role matrix.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = { showNewShopDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_new_shop_button")
                        ) {
                            Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create New Shop / Branch")
                        }
                    }
                }
            }

            // 2. Your Shops & Expandable Shop Profile / Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Your Shops (${state.shops.size})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tap a shop to show or hide its address & settings",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.shops.forEach { s ->
                            val isActive = s.id == shop.id
                            val isExpanded = expandedShopId == s.id
                            Surface(
                                color = if (isActive) RoyalBlue.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (isExpanded) BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.4f)) else null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!isActive) {
                                                    onSwitchShop(s.id)
                                                    expandedShopId = s.id
                                                } else {
                                                    expandedShopId = if (isExpanded) null else s.id
                                                }
                                            }
                                            .padding(12.dp)
                                            .testTag("switch_shop_${s.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = s.shopName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                                            )
                                            if (isActive) {
                                                StatusPill("ACTIVE", EmeraldSuccess)
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    listOf(s.address, s.phone).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Bangladesh • BDT (৳)" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                LastUpdatedByTag(s.lastUpdatedBy)
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isActive) {
                                                    Icon(Icons.Filled.CheckCircle, contentDescription = "Active Shop", tint = EmeraldSuccess, modifier = Modifier.size(19.dp))
                                                } else {
                                                    Text("Switch", style = MaterialTheme.typography.labelMedium, color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                                                }
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                                    contentDescription = if (isExpanded) "Hide shop settings" else "Show shop settings",
                                                    tint = RoyalBlue,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                if (canManageSettings) {
                                                    val canDeleteThis = state.shops.size > 1
                                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                                        IconButton(
                                                            onClick = {
                                                                if (canDeleteThis) {
                                                                    deletingShop = s
                                                                } else {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "Minimum 1 shop is required. Create another shop first.",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            },
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .testTag("delete_shop_${s.id}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Delete,
                                                                contentDescription = "Delete ${s.shopName}",
                                                                tint = if (canDeleteThis) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    AnimatedVisibility(visible = isExpanded) {
                                        var editShopName by remember(s.id, s.shopName) { mutableStateOf(s.shopName) }
                                        var editAddress by remember(s.id, s.address) { mutableStateOf(s.address) }
                                        var editPhone by remember(s.id, s.phone) { mutableStateOf(s.phone) }
                                        var editInvoicePrefix by remember(s.id, s.invoicePrefix) { mutableStateOf(s.invoicePrefix) }
                                        var editVatPercent by remember(s.id, s.defaultVatRateBps) { mutableStateOf((s.defaultVatRateBps / 100.0).toString()) }
                                        var editFinancialYear by remember(s.id, s.financialYear) { mutableStateOf(s.financialYear) }
                                        var editAllowNegativeStock by remember(s.id, s.allowNegativeStock) { mutableStateOf(s.allowNegativeStock) }
                                        var editRequireExpenseApproval by remember(s.id, s.requireExpenseApproval) { mutableStateOf(s.requireExpenseApproval) }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            HorizontalDivider(color = RoyalBlue.copy(alpha = 0.18f))
                                            Text(
                                                "Shop Profile & Accounting Controls",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = RoyalBlue
                                            )
                                            OutlinedTextField(
                                                value = editShopName,
                                                onValueChange = { editShopName = it },
                                                label = { Text("Shop Name") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("edit_shop_name_input")
                                            )
                                            OutlinedTextField(
                                                value = editAddress,
                                                onValueChange = { editAddress = it },
                                                label = { Text("Shop Address") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("edit_shop_address_input")
                                            )
                                            OutlinedTextField(
                                                value = editPhone,
                                                onValueChange = { editPhone = it },
                                                label = { Text("Contact Number") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("edit_shop_phone_input")
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = editInvoicePrefix,
                                                    onValueChange = { editInvoicePrefix = it },
                                                    label = { Text("Invoice Prefix") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = editVatPercent,
                                                    onValueChange = { editVatPercent = it },
                                                    label = { Text("Default VAT %") },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            OutlinedTextField(
                                                value = editFinancialYear,
                                                onValueChange = { editFinancialYear = it },
                                                label = { Text("Financial Year") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("Allow Negative Stock Override", style = MaterialTheme.typography.bodyMedium)
                                                    Text("Requires role with 'Negative Stock Override' permission", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(checked = editAllowNegativeStock, onCheckedChange = { editAllowNegativeStock = it })
                                            }
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("Require Expense Approval", style = MaterialTheme.typography.bodyMedium)
                                                    Text("Submitted expenses wait for approval before payment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(checked = editRequireExpenseApproval, onCheckedChange = { editRequireExpenseApproval = it })
                                            }

                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        val bps = ((editVatPercent.toDoubleOrNull() ?: 5.0) * 100).toInt().coerceIn(0, 5000)
                                                        onUpdateShopSettings(
                                                            editShopName, editAddress, editPhone, editInvoicePrefix, bps,
                                                            editAllowNegativeStock, editRequireExpenseApproval, editFinancialYear, s.fiscalLockEpochMs
                                                        )
                                                    },
                                                    enabled = canManageSettings,
                                                    modifier = Modifier.weight(1f).testTag("save_shop_settings_button")
                                                ) { Text("Save Shop") }
                                                OutlinedButton(
                                                    onClick = {
                                                        val newLock = if (s.fiscalLockEpochMs > 0L) 0L else System.currentTimeMillis() - 86_400_000L
                                                        val bps = ((editVatPercent.toDoubleOrNull() ?: 5.0) * 100).toInt().coerceIn(0, 5000)
                                                        onUpdateShopSettings(
                                                            editShopName, editAddress, editPhone, editInvoicePrefix, bps,
                                                            editAllowNegativeStock, editRequireExpenseApproval, editFinancialYear, newLock
                                                        )
                                                    },
                                                    enabled = canManageSettings
                                                ) {
                                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (s.fiscalLockEpochMs > 0L) "Unlock Period" else "Lock Yesterday")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Shop Master Lists: Payment Methods, Units of Measure & Locations
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Shop Master Lists (Payments, Units & Locations)", style = MaterialTheme.typography.titleMedium)

                        // Payment Methods
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Payment, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                Text("Payment Methods (${paymentMethods.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { showAddPaymentMethodDialog = true },
                                enabled = canManageSettings,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("settings_add_payment_method_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        paymentMethods.forEach { pm ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(pm.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("Code: ${pm.code} • Ledger Acct: ${pm.accountCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (paymentMethods.size > 1 && canManageSettings) {
                                    IconButton(
                                        onClick = {
                                            val salesCount = state.sales.count {
                                                it.paymentMethod.equals(pm.code, ignoreCase = true) ||
                                                    it.paymentMethod.equals(pm.label, ignoreCase = true)
                                            }
                                            val paymentsCount = state.payments.count {
                                                it.method.equals(pm.code, ignoreCase = true) ||
                                                    it.method.equals(pm.label, ignoreCase = true)
                                            }
                                            val expensesCount = state.expenses.count {
                                                it.paymentMethod.equals(pm.code, ignoreCase = true) ||
                                                    it.paymentMethod.equals(pm.label, ignoreCase = true)
                                            }
                                            val usageParts = buildList {
                                                if (salesCount > 0) add("$salesCount ${if (salesCount == 1) "sale" else "sales"}")
                                                if (paymentsCount > 0) add("$paymentsCount ${if (paymentsCount == 1) "payment" else "payments"}")
                                                if (expensesCount > 0) add("$expensesCount ${if (expensesCount == 1) "expense" else "expenses"}")
                                            }
                                            pendingMasterDelete = MasterItemDeleteRequest(
                                                type = MasterListType.PAYMENT_METHOD,
                                                key = pm.code,
                                                displayName = "${pm.label} (${pm.code})",
                                                usageSummary = usageParts.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                            )
                                        },
                                        modifier = Modifier.size(36.dp).testTag("remove_pm_${pm.code.lowercase()}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove ${pm.label}", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // Units of Measure
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Straighten, contentDescription = null, tint = CobaltBlue, modifier = Modifier.size(18.dp))
                                Text("Units of Measure (${units.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { showAddUnitDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("settings_add_uom_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            units.forEach { u ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 10.dp, end = if (units.size > 1 && canDeleteInventory) 4.dp else 10.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Text(u, style = MaterialTheme.typography.labelMedium)
                                        if (units.size > 1 && canDeleteInventory) {
                                            IconButton(
                                                onClick = {
                                                    val matchingProducts = state.products.filter { it.unit.equals(u, ignoreCase = true) }
                                                    val productIds = matchingProducts.map { it.id }.toSet()
                                                    val salesCount = if (productIds.isEmpty()) 0 else state.sales.count { s -> s.lines.any { it.productId in productIds } }
                                                    val purchasesCount = if (productIds.isEmpty()) 0 else state.purchases.count { p -> p.lines.any { it.productId in productIds } }
                                                    val movementsCount = if (productIds.isEmpty()) 0 else state.stockMovements.count { it.productId in productIds }
                                                    val usageParts = buildList {
                                                        if (matchingProducts.isNotEmpty()) add("${matchingProducts.size} ${if (matchingProducts.size == 1) "product" else "products"}")
                                                        if (salesCount > 0) add("$salesCount ${if (salesCount == 1) "sale" else "sales"}")
                                                        if (purchasesCount > 0) add("$purchasesCount ${if (purchasesCount == 1) "purchase" else "purchases"}")
                                                        if (movementsCount > 0) add("$movementsCount ${if (movementsCount == 1) "stock movement" else "stock movements"}")
                                                    }
                                                    pendingMasterDelete = MasterItemDeleteRequest(
                                                        type = MasterListType.UNIT_OF_MEASURE,
                                                        key = u,
                                                        displayName = u,
                                                        usageSummary = usageParts.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                                    )
                                                },
                                                modifier = Modifier.size(28.dp).testTag("remove_uom_${u.lowercase().replace(" ", "_")}")
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = "Remove $u", tint = CrimsonAlert, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // Locations / Warehouses
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                Text("Locations / Warehouses (${locations.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { showAddLocationDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("settings_add_location_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        locations.forEach { loc ->
                            val locUnits = state.products.sumOf { it.stockAt(loc) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("$locUnits total units stored", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (locations.size > 1 && canDeleteInventory) {
                                    IconButton(
                                        onClick = {
                                            val salesCount = state.sales.count { it.locationName.equals(loc, ignoreCase = true) }
                                            val purchasesCount = state.purchases.count { it.locationName.equals(loc, ignoreCase = true) }
                                            val movementsCount = state.stockMovements.count {
                                                it.locationFrom.equals(loc, ignoreCase = true) || it.locationTo.equals(loc, ignoreCase = true)
                                            }
                                            val productsCount = state.products.count {
                                                it.locationName.equals(loc, ignoreCase = true) || it.stockAt(loc) > 0L
                                            }
                                            val usageParts = buildList {
                                                if (salesCount > 0) add("$salesCount ${if (salesCount == 1) "sale" else "sales"}")
                                                if (purchasesCount > 0) add("$purchasesCount ${if (purchasesCount == 1) "purchase" else "purchases"}")
                                                if (movementsCount > 0) add("$movementsCount ${if (movementsCount == 1) "stock movement" else "stock movements"}")
                                                if (productsCount > 0) add("$productsCount ${if (productsCount == 1) "product" else "products"}")
                                            }
                                            pendingMasterDelete = MasterItemDeleteRequest(
                                                type = MasterListType.LOCATION,
                                                key = loc,
                                                displayName = loc,
                                                usageSummary = usageParts.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                            )
                                        },
                                        modifier = Modifier.size(36.dp).testTag("remove_loc_${loc.lowercase().replace(" ", "_")}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove $loc", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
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

    pendingMasterDelete?.let { req ->
        val blocked = req.usageSummary != null
        AlertDialog(
            onDismissRequest = { pendingMasterDelete = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (blocked) Icons.Filled.Block else Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = if (blocked) AmberWarning else CrimsonAlert,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (blocked) "Cannot Delete ${req.type.title}" else "Delete ${req.type.title}?",
                        fontWeight = FontWeight.Bold,
                        color = if (blocked) MaterialTheme.colorScheme.onSurface else CrimsonAlert
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (blocked) {
                        Text(
                            text = "\"${req.displayName}\" cannot be deleted because it is already used in existing transactions or records.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Linked records: ${req.usageSummary}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "No transactions or records are linked to \"${req.displayName}\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Are you sure you want to delete this ${req.type.title.lowercase()}?",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                if (blocked) {
                    Button(
                        onClick = { pendingMasterDelete = null },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("master_delete_blocked_ok")
                    ) {
                        Text("OK")
                    }
                } else {
                    Button(
                        onClick = {
                            when (req.type) {
                                MasterListType.PAYMENT_METHOD -> onRemovePaymentMethod(req.key)
                                MasterListType.UNIT_OF_MEASURE -> onRemoveUnitOfMeasure(req.key)
                                MasterListType.LOCATION -> onRemoveLocation(req.key)
                            }
                            pendingMasterDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("confirm_delete_master_item_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Confirm Delete", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (!blocked) {
                    TextButton(onClick = { pendingMasterDelete = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showNewShopDialog) {
        var name by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("Dhaka, Bangladesh") }
        var ph by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewShopDialog = false },
            title = { Text("Create New Isolated Shop") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Shop Name *") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_shop_name_input")
                    )
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ph, onValueChange = { ph = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateShop(name, addr, ph)
                        showNewShopDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_shop_button")
                ) { Text("Create Shop") }
            },
            dismissButton = { TextButton(onClick = { showNewShopDialog = false }) { Text("Cancel") } }
        )
    }

    deletingShop?.let { targetShop ->
        var acknowledged by remember(targetShop.id) { mutableStateOf(false) }
        val isDeletingActive = targetShop.id == shop.id
        AlertDialog(
            onDismissRequest = { deletingShop = null },
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(22.dp))
                    Text("Delete Shop?", fontWeight = FontWeight.Bold, color = CrimsonAlert)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "You are about to permanently delete \"${targetShop.shopName}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        color = CrimsonAlert.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "All records inside this shop will be permanently erased:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = CrimsonAlert
                            )
                            Text(
                                "• Inventory products, categories & stock movements\n• Sales invoices, purchase orders & expenses\n• Customers, vendors, payments & journal entries\n• Shop staff accounts & audit logs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (isDeletingActive) {
                        Text(
                            "Since this is your active shop, the app will automatically switch to another remaining shop.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { acknowledged = !acknowledged }
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = { acknowledged = it },
                            modifier = Modifier.testTag("confirm_delete_shop_checkbox")
                        )
                        Text(
                            "I understand this action cannot be undone",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = acknowledged,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        onDeleteShop(targetShop.id)
                        deletingShop = null
                    },
                    modifier = Modifier.testTag("confirm_delete_shop_button")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete Shop", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingShop = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddPaymentMethodDialog) {
        val assetAccounts = remember(state.accounts) {
            state.accounts.filter { it.accountType == "ASSET" }.ifEmpty { state.accounts }
        }
        var pmLabel by remember { mutableStateOf("") }
        var pmCode by remember { mutableStateOf("") }
        var linkedAcct by remember { mutableStateOf(assetAccounts.firstOrNull()?.code ?: "1010") }
        AlertDialog(
            onDismissRequest = { showAddPaymentMethodDialog = false },
            title = { Text("Add Payment Method") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pmLabel, onValueChange = { pmLabel = it },
                        label = { Text("Method Name * (e.g., Rocket, City Card)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_pm_label_input")
                    )
                    OutlinedTextField(
                        value = pmCode, onValueChange = { pmCode = it },
                        label = { Text("Short Code (optional, e.g., ROCKET)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Link to Ledger Account", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        assetAccounts.forEach { acct ->
                            FilterChip(
                                selected = linkedAcct == acct.code,
                                onClick = { linkedAcct = acct.code },
                                label = { Text("${acct.code} ${acct.name.take(14)}") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pmLabel.isNotBlank(),
                    onClick = {
                        onAddPaymentMethod(pmLabel.trim(), pmCode.trim(), linkedAcct)
                        showAddPaymentMethodDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_pm_button")
                ) { Text("Add Method") }
            },
            dismissButton = { TextButton(onClick = { showAddPaymentMethodDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddUnitDialog) {
        var unitText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddUnitDialog = false },
            title = { Text("Add Unit of Measure") },
            text = {
                OutlinedTextField(
                    value = unitText, onValueChange = { unitText = it },
                    label = { Text("Unit Name * (e.g., Gram, Tin, Meter)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_new_uom_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = unitText.isNotBlank(),
                    onClick = {
                        onAddUnitOfMeasure(unitText.trim())
                        showAddUnitDialog = false
                    }
                ) { Text("Add Unit") }
            },
            dismissButton = { TextButton(onClick = { showAddUnitDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddLocationDialog) {
        var locText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLocationDialog = false },
            title = { Text("Add Shop Location / Warehouse") },
            text = {
                OutlinedTextField(
                    value = locText, onValueChange = { locText = it },
                    label = { Text("Location Name * (e.g., Uttara Branch)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_new_location_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = locText.isNotBlank(),
                    onClick = {
                        onAddLocation(locText.trim())
                        showAddLocationDialog = false
                    }
                ) { Text("Add Location") }
            },
            dismissButton = { TextButton(onClick = { showAddLocationDialog = false }) { Text("Cancel") } }
        )
    }
}
