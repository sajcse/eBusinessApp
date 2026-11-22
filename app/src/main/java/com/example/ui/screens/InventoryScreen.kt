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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily

@Composable
fun InventoryScreen(
    state: ErpUiState,
    initialLowStockFilter: Boolean = false,
    onSaveProduct: (
        existingId: String?, name: String, sku: String, barcode: String,
        catId: String, catName: String, brand: String, unit: String, location: String,
        purchasePaisa: Long, salesPaisa: Long, openingStock: Long, minStock: Long, active: Boolean
    ) -> Unit,
    onAddCategory: (name: String, description: String) -> Unit,
    onAdjustOrTransfer: (Product, mode: String, qty: Long, unitCostPaisa: Long, targetLoc: String, note: String, fromLoc: String) -> Unit,
    onAddUnitOfMeasure: (String) -> Unit,
    onRemoveUnitOfMeasure: (String) -> Unit,
    onAddLocation: (String) -> Unit,
    onRemoveLocation: (String) -> Unit
) {
    val lang = state.language
    val units = remember(state.activeShop.unitsOfMeasure) { state.activeShop.effectiveUnits() }
    val locations = remember(state.activeShop.locations) { state.activeShop.effectiveLocations() }
    val canDeleteInventory = remember(state.activeRole, state.activeShop.rolePermissions) {
        PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_INVENTORY, state.activeShop.rolePermissions)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedLocation by remember { mutableStateOf("ALL") }
    var lowStockOnly by remember(initialLowStockFilter) { mutableStateOf(initialLowStockFilter) }
    var showAddProduct by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddCategory by remember { mutableStateOf(false) }
    var showUnitsDialog by remember { mutableStateOf(false) }
    var showLocationsDialog by remember { mutableStateOf(false) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var selectedProductForLedger by remember { mutableStateOf<Product?>(null) }

    val filteredProducts = remember(state.products, searchQuery, selectedCategory, selectedLocation, lowStockOnly) {
        state.products.filter { p ->
            val matchSearch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                p.barcode.contains(searchQuery, ignoreCase = true) ||
                p.brand.contains(searchQuery, ignoreCase = true)
            val matchCat = selectedCategory == "ALL" || p.categoryName == selectedCategory
            val matchLoc = selectedLocation == "ALL" ||
                p.stockAt(selectedLocation) > 0L ||
                p.locationName.equals(selectedLocation, ignoreCase = true)
            val matchLow = !lowStockOnly || p.currentStock <= p.minStock
            matchSearch && matchCat && matchLoc && matchLow
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingProduct = null; showAddProduct = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("add_product_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Product")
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
            // Inventory Valuation Summary Header
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Total Inventory Valuation (WAC)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(
                                    text = MoneyUtils.formatBdt(state.kpis.totalInventoryValuePaisa, lang),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${state.products.size} Products • ${locations.size} Locations • ${state.lowStockProducts.size} Low Stock",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { showBarcodeDialog = true },
                                    modifier = Modifier.testTag("barcode_lookup_button")
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Barcode Lookup", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                IconButton(
                                    onClick = { showAddCategory = true },
                                    modifier = Modifier.testTag("add_category_button")
                                ) {
                                    Icon(Icons.Filled.Category, contentDescription = "Add Category", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                        // Quick Master Setup Buttons for UoM & Locations
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showUnitsDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("manage_uom_button")
                            ) {
                                Icon(Icons.Filled.Straighten, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Units (${units.size})", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { showLocationsDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("manage_locations_button")
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Locations (${locations.size})", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Search Box
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search product name, SKU, barcode, brand...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("inventory_search_input")
                )
            }

            // Location Filter Chips (Location-Wise Inventory View)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Filter by Location", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val totalQty = state.products.sumOf { it.currentStock }
                        FilterChip(
                            selected = selectedLocation == "ALL",
                            onClick = { selectedLocation = "ALL" },
                            label = { Text("All Locations ($totalQty)") },
                            modifier = Modifier.testTag("loc_filter_all")
                        )
                        locations.forEach { loc ->
                            val locQty = state.products.sumOf { it.stockAt(loc) }
                            FilterChip(
                                selected = selectedLocation == loc,
                                onClick = { selectedLocation = loc },
                                label = { Text("$loc ($locQty)") },
                                modifier = Modifier.testTag("loc_filter_${loc.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            // Category & Low Stock Filter Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = lowStockOnly,
                        onClick = { lowStockOnly = !lowStockOnly },
                        label = { Text("Low Stock (${state.lowStockProducts.size})") }
                    )
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("All Categories") }
                    )
                    state.categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.name,
                            onClick = { selectedCategory = cat.name },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Inventory2,
                        title = "No matching products",
                        subtitle = "Tap the + button to add a new product or clear your location/category filters."
                    )
                }
            } else {
                items(filteredProducts, key = { it.id }) { prod ->
                    val isLow = prod.currentStock <= prod.minStock
                    val locMap = prod.normalizedLocationStocks()
                    val displayStock = if (selectedLocation == "ALL") prod.currentStock else prod.stockAt(selectedLocation)
                    val valuation = InventoryEngine.computeValuationPaisa(displayStock, prod.costPricePaisa)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedProductForLedger = prod }
                            .testTag("product_card_${prod.sku}")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${prod.sku} • ${prod.categoryName} • Default: ${prod.locationName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (selectedLocation == "ALL") "${prod.currentStock} ${prod.unit}" else "$displayStock ${prod.unit} @ $selectedLocation",
                                    color = if (isLow) CrimsonAlert else EmeraldSuccess
                                )
                            }
                            // Location-wise breakdown pills
                            val nonZeroLocs = locMap.filterValues { it != 0L }
                            if (nonZeroLocs.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    nonZeroLocs.forEach { (locName, qty) ->
                                        Surface(
                                            color = CobaltBlue.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "$locName: $qty ${prod.unit}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = CobaltBlue,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "WAC: ${MoneyUtils.formatBdt(prod.costPricePaisa, lang)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Sale: ${MoneyUtils.formatBdt(prod.salesPricePaisa, lang)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Val: ${MoneyUtils.formatBdt(valuation, lang, compact = true)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    // Add / Edit Product Dialog
    if (showAddProduct) {
        ProductEditorDialog(
            existing = editingProduct,
            categories = state.categories.map { it.id to it.name },
            unitsOfMeasure = units,
            locations = locations,
            onAddUnit = onAddUnitOfMeasure,
            onAddLocation = onAddLocation,
            onDismiss = { showAddProduct = false },
            onSave = { name, sku, barcode, catId, catName, brand, unit, loc, buyPaisa, sellPaisa, openQty, minQty ->
                onSaveProduct(editingProduct?.id, name, sku, barcode, catId, catName, brand, unit, loc, buyPaisa, sellPaisa, openQty, minQty, true)
                showAddProduct = false
            }
        )
    }

    // Manage Units of Measure Dialog
    if (showUnitsDialog) {
        var newUnit by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUnitsDialog = false },
            title = { Text("Units of Measure (UoM)") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newUnit,
                            onValueChange = { newUnit = it },
                            label = { Text("New Unit (e.g., Gram, Tin, Set)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("new_uom_input")
                        )
                        Button(
                            enabled = newUnit.isNotBlank(),
                            onClick = {
                                onAddUnitOfMeasure(newUnit.trim())
                                newUnit = ""
                            },
                            modifier = Modifier.testTag("add_uom_confirm_button")
                        ) { Text("Add") }
                    }
                    HorizontalDivider()
                    Text("Available Units (${units.size})", style = MaterialTheme.typography.labelMedium)
                    units.forEach { u ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(u, style = MaterialTheme.typography.bodyMedium)
                            if (canDeleteInventory && units.size > 1) {
                                IconButton(
                                    onClick = { onRemoveUnitOfMeasure(u) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove $u", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { OutlinedButton(onClick = { showUnitsDialog = false }) { Text("Done") } }
        )
    }

    // Manage Locations Dialog
    if (showLocationsDialog) {
        var newLoc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLocationsDialog = false },
            title = { Text("Shop Locations & Warehouses") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newLoc,
                            onValueChange = { newLoc = it },
                            label = { Text("New Location (e.g., Branch 2)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("new_location_input")
                        )
                        Button(
                            enabled = newLoc.isNotBlank(),
                            onClick = {
                                onAddLocation(newLoc.trim())
                                newLoc = ""
                            },
                            modifier = Modifier.testTag("add_location_confirm_button")
                        ) { Text("Add") }
                    }
                    HorizontalDivider()
                    Text("Active Locations (${locations.size})", style = MaterialTheme.typography.labelMedium)
                    locations.forEach { loc ->
                        val locStock = state.products.sumOf { it.stockAt(loc) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(loc, style = MaterialTheme.typography.bodyMedium)
                                Text("$locStock total units stored", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (canDeleteInventory && locations.size > 1) {
                                IconButton(
                                    onClick = { onRemoveLocation(loc) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove $loc", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { OutlinedButton(onClick = { showLocationsDialog = false }) { Text("Done") } }
        )
    }

    // Add Category Dialog
    if (showAddCategory) {
        var catName by remember { mutableStateOf("") }
        var catDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategory = false },
            title = { Text("New Product Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = catName, onValueChange = { catName = it }, label = { Text("Category Name") }, singleLine = true)
                    OutlinedTextField(value = catDesc, onValueChange = { catDesc = it }, label = { Text("Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (catName.isNotBlank()) {
                        onAddCategory(catName, catDesc)
                        showAddCategory = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("Cancel") } }
        )
    }

    // Quick Barcode Lookup Dialog
    if (showBarcodeDialog) {
        var code by remember { mutableStateOf("") }
        val matched = state.products.firstOrNull {
            code.isNotBlank() && (it.barcode.equals(code.trim(), ignoreCase = true) || it.sku.equals(code.trim(), ignoreCase = true))
        }
        AlertDialog(
            onDismissRequest = { showBarcodeDialog = false },
            title = { Text("Barcode / SKU Lookup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scan with hardware barcode reader or type barcode / SKU:", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Barcode or SKU (e.g. 8941100101011)") },
                        singleLine = true
                    )
                    if (matched != null) {
                        StatusPill("Found: ${matched.name} (${matched.currentStock} ${matched.unit})", EmeraldSuccess)
                    } else if (code.isNotBlank()) {
                        StatusPill("No product matches \"$code\"", CrimsonAlert)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = matched != null,
                    onClick = {
                        selectedProductForLedger = matched
                        showBarcodeDialog = false
                    }
                ) { Text("Open Ledger") }
            },
            dismissButton = { TextButton(onClick = { showBarcodeDialog = false }) { Text("Close") } }
        )
    }

    // Product Stock Ledger & Location-Wise Adjustment / Transfer Dialog
    val activeProd = selectedProductForLedger?.let { sel -> state.products.firstOrNull { it.id == sel.id } ?: sel }
    if (activeProd != null) {
        val prodMovements = state.stockMovements.filter { it.productId == activeProd.id }
        ProductLedgerDialog(
            product = activeProd,
            movements = prodMovements,
            locations = locations,
            language = lang,
            onDismiss = { selectedProductForLedger = null },
            onEditProduct = {
                editingProduct = activeProd
                selectedProductForLedger = null
                showAddProduct = true
            },
            onAdjustOrTransfer = { mode, qty, costPaisa, targetLoc, note, fromLoc ->
                onAdjustOrTransfer(activeProd, mode, qty, costPaisa, targetLoc, note, fromLoc)
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    existing: Product?,
    categories: List<Pair<String, String>>,
    unitsOfMeasure: List<String>,
    locations: List<String>,
    onAddUnit: (String) -> Unit,
    onAddLocation: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, Long, Long, Long, Long) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: "") }
    var categoryName by remember { mutableStateOf(existing?.categoryName ?: categories.firstOrNull()?.second ?: "General") }
    var brand by remember { mutableStateOf(existing?.brand ?: "") }
    var unit by remember { mutableStateOf(existing?.unit ?: unitsOfMeasure.firstOrNull() ?: "Pcs") }
    var location by remember { mutableStateOf(existing?.locationName ?: locations.firstOrNull() ?: "Main Store") }
    var buyPrice by remember { mutableStateOf(existing?.let { MoneyUtils.paisaToEditableBdt(it.purchasePricePaisa) } ?: "") }
    var sellPrice by remember { mutableStateOf(existing?.let { MoneyUtils.paisaToEditableBdt(it.salesPricePaisa) } ?: "") }
    var openingStock by remember { mutableStateOf(existing?.openingStock?.toString() ?: "0") }
    var minStock by remember { mutableStateOf(existing?.minStock?.toString() ?: "5") }

    var showInlineAddUnit by remember { mutableStateOf(false) }
    var customUnitText by remember { mutableStateOf("") }
    var showInlineAddLoc by remember { mutableStateOf(false) }
    var customLocText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add New Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("Barcode") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                // Unit of Measure Selector Chips + Inline Quick Create
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Unit of Measure: $unit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showInlineAddUnit = !showInlineAddUnit }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text(if (showInlineAddUnit) "Hide" else "+ New Unit", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (unitsOfMeasure + unit).distinct().forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
                if (showInlineAddUnit) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customUnitText, onValueChange = { customUnitText = it },
                            label = { Text("Custom Unit") }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = customUnitText.isNotBlank(),
                            onClick = {
                                val u = customUnitText.trim()
                                onAddUnit(u)
                                unit = u
                                customUnitText = ""
                                showInlineAddUnit = false
                            }
                        ) { Text("Add") }
                    }
                }

                // Category Selector Chips
                if (categories.isNotEmpty()) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { (_, cName) ->
                            FilterChip(selected = categoryName == cName, onClick = { categoryName = cName }, label = { Text(cName) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = categoryName, onValueChange = { categoryName = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                // Stock Location Selector Chips + Inline Quick Create
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (existing == null) "Opening Stock Location: $location" else "Default Location: $location",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { showInlineAddLoc = !showInlineAddLoc }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text(if (showInlineAddLoc) "Hide" else "+ New Location", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (locations + location).distinct().forEach { loc ->
                        FilterChip(selected = location == loc, onClick = { location = loc }, label = { Text(loc) })
                    }
                }
                if (showInlineAddLoc) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customLocText, onValueChange = { customLocText = it },
                            label = { Text("New Location Name") }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = customLocText.isNotBlank(),
                            onClick = {
                                val l = customLocText.trim()
                                onAddLocation(l)
                                location = l
                                customLocText = ""
                                showInlineAddLoc = false
                            }
                        ) { Text("Add") }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice, onValueChange = { buyPrice = it },
                        label = { Text("Purchase ৳") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellPrice, onValueChange = { sellPrice = it },
                        label = { Text("Sale ৳") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(
                            value = openingStock, onValueChange = { openingStock = it },
                            label = { Text("Opening Qty") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = minStock, onValueChange = { minStock = it },
                        label = { Text("Min Alert Qty") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank() && sku.isNotBlank()) {
                    val matchedCatId = categories.firstOrNull { it.second.equals(categoryName, true) }?.first ?: "cat_custom"
                    onSave(
                        name, sku, barcode, matchedCatId, categoryName, brand, unit, location,
                        MoneyUtils.bdtToPaisa(buyPrice),
                        MoneyUtils.bdtToPaisa(sellPrice),
                        openingStock.toLongOrNull() ?: 0L,
                        minStock.toLongOrNull() ?: 5L
                    )
                }
            }) { Text("Save Product") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProductLedgerDialog(
    product: Product,
    movements: List<StockMovement>,
    locations: List<String>,
    language: com.example.domain.AppLanguage,
    onDismiss: () -> Unit,
    onEditProduct: () -> Unit,
    onAdjustOrTransfer: (mode: String, qty: Long, costPaisa: Long, targetLoc: String, note: String, fromLoc: String) -> Unit
) {
    val allLocations = remember(locations, product.locationStocks, product.locationName) {
        (locations + product.normalizedLocationStocks().keys + product.locationName).distinct()
    }
    var mode by remember { mutableStateOf("IN") }
    var qtyText by remember { mutableStateOf("5") }
    var fromLoc by remember(product.id) { mutableStateOf(product.locationName.ifBlank { allLocations.firstOrNull() ?: "Main Store" }) }
    var targetLoc by remember(product.id) {
        mutableStateOf(allLocations.firstOrNull { it != product.locationName } ?: allLocations.firstOrNull() ?: "Main Store")
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text("Total: ${product.currentStock} ${product.unit} • WAC ${MoneyUtils.formatBdt(product.costPricePaisa, language)}", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onEditProduct) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit Product")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Location-wise inventory stock breakdown
                Text("Location-Wise Stock", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val locStocks = product.normalizedLocationStocks()
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allLocations.forEach { loc ->
                        val q = locStocks[loc] ?: 0L
                        StatusPill("$loc: $q ${product.unit}", if (q > 0L) EmeraldSuccess else CobaltBlue)
                    }
                }

                HorizontalDivider()
                Text("Quick Stock Operation", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("IN" to "Stock In", "OUT" to "Stock Out", "TRANSFER" to "Transfer").forEach { (key, label) ->
                        FilterChip(selected = mode == key, onClick = { mode = key }, label = { Text(label) })
                    }
                }

                if (mode == "OUT" || mode == "TRANSFER") {
                    Text("From Location (Avail: ${product.stockAt(fromLoc)} ${product.unit})", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allLocations.forEach { loc ->
                            FilterChip(
                                selected = fromLoc == loc,
                                onClick = { fromLoc = loc },
                                label = { Text("$loc (${product.stockAt(loc)})") }
                            )
                        }
                    }
                }
                if (mode == "IN" || mode == "TRANSFER") {
                    Text(if (mode == "TRANSFER") "To Location" else "Store In Location", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allLocations.forEach { loc ->
                            FilterChip(
                                selected = targetLoc == loc,
                                onClick = { targetLoc = loc },
                                label = { Text(loc) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText, onValueChange = { qtyText = it },
                        label = { Text("Qty (${product.unit})") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("Audit Reason / Note") }, singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        val qty = qtyText.toLongOrNull() ?: 0L
                        if (qty > 0L) {
                            onAdjustOrTransfer(mode, qty, product.costPricePaisa, targetLoc, note, fromLoc)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        when (mode) {
                            "TRANSFER" -> "Transfer $fromLoc -> $targetLoc"
                            "IN" -> "Stock In -> $targetLoc"
                            else -> "Stock Out <- $fromLoc"
                        }
                    )
                }

                HorizontalDivider()
                Text("Product Stock Ledger (${movements.size})", style = MaterialTheme.typography.titleSmall)
                if (movements.isEmpty()) {
                    Text("No stock movements recorded.", style = MaterialTheme.typography.bodySmall)
                } else {
                    movements.take(12).forEach { mov ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(mov.movementType.replace("_", " "), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${MoneyUtils.formatDateTime(mov.dateEpochMs)} • ${mov.locationFrom}${if (mov.locationTo.isNotBlank() && mov.locationTo != mov.locationFrom) " -> ${mov.locationTo}" else ""} • ${mov.note}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val prefix = if (mov.quantityDelta > 0) "+" else ""
                                Text(
                                    "$prefix${mov.quantityDelta}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                    color = if (mov.quantityDelta > 0) EmeraldSuccess else CrimsonAlert
                                )
                                Text("Bal: ${mov.balanceAfter}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { OutlinedButton(onClick = onDismiss) { Text("Done") } }
    )
}
