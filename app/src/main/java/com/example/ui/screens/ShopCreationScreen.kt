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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ErpStrings
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue

@Composable
fun ShopCreationScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onSwitchShop: (String) -> Unit,
    onCreateShop: (name: String, address: String, phone: String) -> Unit,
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
    val lang = state.language
    val shop = state.activeShop
    val paymentMethods = remember(shop.paymentMethods) { shop.effectivePaymentMethods() }
    val units = remember(shop.unitsOfMeasure) { shop.effectiveUnits() }
    val locations = remember(shop.locations) { shop.effectiveLocations() }
    val canDeleteInventory = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_INVENTORY, shop.rolePermissions)
    val canManageSettings = PermissionGuard.hasPermission(state.activeRole, Permission.MANAGE_SETTINGS, shop.rolePermissions)

    var shopName by remember(shop.id, shop.shopName) { mutableStateOf(shop.shopName) }
    var address by remember(shop.id, shop.address) { mutableStateOf(shop.address) }
    var phone by remember(shop.id, shop.phone) { mutableStateOf(shop.phone) }
    var invoicePrefix by remember(shop.id, shop.invoicePrefix) { mutableStateOf(shop.invoicePrefix) }
    var vatPercent by remember(shop.id, shop.defaultVatRateBps) { mutableStateOf((shop.defaultVatRateBps / 100.0).toString()) }
    var financialYear by remember(shop.id, shop.financialYear) { mutableStateOf(shop.financialYear) }
    var allowNegativeStock by remember(shop.id, shop.allowNegativeStock) { mutableStateOf(shop.allowNegativeStock) }
    var requireExpenseApproval by remember(shop.id, shop.requireExpenseApproval) { mutableStateOf(shop.requireExpenseApproval) }

    var showNewShopDialog by remember { mutableStateOf(false) }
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

            // 2. Your Shops & Branch Switcher
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Your Shops (${state.shops.size})", style = MaterialTheme.typography.titleMedium)
                        state.shops.forEach { s ->
                            val isActive = s.id == shop.id
                            Surface(
                                color = if (isActive) RoyalBlue.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (!isActive) onSwitchShop(s.id) }
                                    .testTag("switch_shop_${s.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(s.shopName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            if (isActive) {
                                                StatusPill("ACTIVE", EmeraldSuccess)
                                            }
                                        }
                                        Text(
                                            listOf(s.address, s.phone).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Bangladesh • BDT (৳)" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isActive) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Active Shop", tint = EmeraldSuccess, modifier = Modifier.size(22.dp))
                                    } else {
                                        Text("Switch", style = MaterialTheme.typography.labelMedium, color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Active Shop Profile, Tax & Accounting Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Active Shop Profile & Accounting Controls", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Shop Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Contact Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = vatPercent, onValueChange = { vatPercent = it },
                                label = { Text("Default VAT %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(value = financialYear, onValueChange = { financialYear = it }, label = { Text("Financial Year") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Allow Negative Stock Override", style = MaterialTheme.typography.bodyMedium)
                                Text("Requires role with 'Negative Stock Override' permission", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = allowNegativeStock, onCheckedChange = { allowNegativeStock = it })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Require Expense Approval", style = MaterialTheme.typography.bodyMedium)
                                Text("Submitted expenses wait for approval before payment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = requireExpenseApproval, onCheckedChange = { requireExpenseApproval = it })
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val bps = ((vatPercent.toDoubleOrNull() ?: 5.0) * 100).toInt().coerceIn(0, 5000)
                                    onUpdateShopSettings(
                                        shopName, address, phone, invoicePrefix, bps,
                                        allowNegativeStock, requireExpenseApproval, financialYear, shop.fiscalLockEpochMs
                                    )
                                },
                                enabled = canManageSettings,
                                modifier = Modifier.weight(1f).testTag("save_shop_settings_button")
                            ) { Text("Save Shop") }
                            OutlinedButton(
                                onClick = {
                                    val newLock = if (shop.fiscalLockEpochMs > 0L) 0L else System.currentTimeMillis() - 86_400_000L
                                    val bps = ((vatPercent.toDoubleOrNull() ?: 5.0) * 100).toInt().coerceIn(0, 5000)
                                    onUpdateShopSettings(
                                        shopName, address, phone, invoicePrefix, bps,
                                        allowNegativeStock, requireExpenseApproval, financialYear, newLock
                                    )
                                },
                                enabled = canManageSettings
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (shop.fiscalLockEpochMs > 0L) "Unlock Period" else "Lock Yesterday")
                            }
                        }
                    }
                }
            }

            // 4. Shop Master Lists: Payment Methods, Units of Measure & Locations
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
                                        onClick = { onRemovePaymentMethod(pm.code) },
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
                                                onClick = { onRemoveUnitOfMeasure(u) },
                                                modifier = Modifier.size(28.dp)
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
                                        onClick = { onRemoveLocation(loc) },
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
