package com.example.ui.screens

import java.util.Locale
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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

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
    var updatedByFilter by remember(state.activeShop.id) { mutableStateOf("ALL") }
    // "ALL" | "IN_STOCK" | "LOW_STOCK" | "OUT_OF_STOCK"
    var stockFilter by remember(initialLowStockFilter) {
        mutableStateOf(if (initialLowStockFilter) "LOW_STOCK" else "ALL")
    }
    var showAddProduct by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddCategory by remember { mutableStateOf(false) }
    var showUnitsDialog by remember { mutableStateOf(false) }
    var showLocationsDialog by remember { mutableStateOf(false) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var selectedProductForLedger by remember { mutableStateOf<Product?>(null) }

    val totalUnitsAll = remember(state.products) { state.products.sumOf { it.currentStock } }
    val outOfStockCount = remember(state.products) { state.products.count { it.currentStock <= 0L } }
    val lowStockCount = state.lowStockProducts.size

    val categoryOptions = remember(state.categories, state.products) {
        val names = (state.categories.map { it.name } + state.products.map { it.categoryName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        listOf("ALL" to "All Categories") + names.map { it to it }
    }
    val locationOptions = remember(locations, state.products) {
        listOf("ALL" to "All Locations ($totalUnitsAll)") + locations.map { loc ->
            val locQty = state.products.sumOf { it.stockAt(loc) }
            loc to "$loc ($locQty)"
        }
    }
    val stockStatusOptions = remember(lowStockCount, outOfStockCount) {
        listOf(
            "ALL" to "All Stock",
            "IN_STOCK" to "In Stock",
            "LOW_STOCK" to "Low Stock ($lowStockCount)",
            "OUT_OF_STOCK" to "Out of Stock ($outOfStockCount)"
        )
    }
    val updatedByOptions = remember(state.products, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.products.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }
    val stockFilterDisplayLabel = when (stockFilter) {
        "IN_STOCK" -> "In Stock"
        "LOW_STOCK" -> "Low"
        "OUT_OF_STOCK" -> "Out"
        else -> "All"
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        selectedLocation != "ALL" ||
        selectedCategory != "ALL" ||
        stockFilter != "ALL" ||
        updatedByFilter != "ALL"

    val filteredProducts = remember(state.products, searchQuery, selectedCategory, selectedLocation, stockFilter, updatedByFilter) {
        state.products.filter { p ->
            val matchSearch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                p.barcode.contains(searchQuery, ignoreCase = true) ||
                p.brand.contains(searchQuery, ignoreCase = true) ||
                p.categoryName.contains(searchQuery, ignoreCase = true) ||
                p.lastUpdatedBy.contains(searchQuery, ignoreCase = true)
            val matchCat = selectedCategory == "ALL" || p.categoryName.equals(selectedCategory, ignoreCase = true)
            val matchLoc = selectedLocation == "ALL" ||
                p.stockAt(selectedLocation) > 0L ||
                p.locationName.equals(selectedLocation, ignoreCase = true)
            val effectiveQty = if (selectedLocation == "ALL") p.currentStock else p.stockAt(selectedLocation)
            val matchStatus = when (stockFilter) {
                "IN_STOCK" -> effectiveQty > p.minStock
                "LOW_STOCK" -> effectiveQty <= p.minStock
                "OUT_OF_STOCK" -> effectiveQty <= 0L
                else -> true
            }
            val matchUpdatedBy = matchesUpdatedBy(p.lastUpdatedBy, updatedByFilter)
            matchSearch && matchCat && matchLoc && matchStatus && matchUpdatedBy
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            SmallFloatingActionButton(
                onClick = { editingProduct = null; showAddProduct = true },
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_product_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add Product",
                    modifier = Modifier.size(20.dp)
                )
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
            // 1. Compact Executive Inventory Banner
            item(key = "inv_banner") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                                        text = "Inventory Valuation (WAC)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(state.kpis.totalInventoryValuePaisa, lang),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${state.products.size} Products • $totalUnitsAll Units • ${locations.size} Locations",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                if (lowStockCount > 0) {
                                    Surface(
                                        onClick = {
                                            stockFilter = if (stockFilter == "LOW_STOCK") "ALL" else "LOW_STOCK"
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (stockFilter == "LOW_STOCK") AmberWarning else Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier.testTag("banner_low_stock_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = "Filter Low Stock",
                                                tint = if (stockFilter == "LOW_STOCK") Color(0xFF1E293B) else Color(0xFFFDE68A),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "$lowStockCount Low",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (stockFilter == "LOW_STOCK") Color(0xFF1E293B) else Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            // Labelled Quick Tools Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                InventoryBannerToolChip(
                                    label = "Scan",
                                    icon = Icons.Filled.QrCodeScanner,
                                    onClick = { showBarcodeDialog = true },
                                    testTag = "barcode_lookup_button"
                                )
                                InventoryBannerToolChip(
                                    label = "Category",
                                    icon = Icons.Filled.Category,
                                    onClick = { showAddCategory = true },
                                    testTag = "add_category_button"
                                )
                                InventoryBannerToolChip(
                                    label = "Units (${units.size})",
                                    icon = Icons.Filled.Straighten,
                                    onClick = { showUnitsDialog = true },
                                    testTag = "manage_uom_button"
                                )
                                InventoryBannerToolChip(
                                    label = "Locations (${locations.size})",
                                    icon = Icons.Filled.LocationOn,
                                    onClick = { showLocationsDialog = true },
                                    testTag = "manage_locations_button"
                                )
                            }
                        }
                    }
                }
            }

            // 2. Single-Line Search + Location • Category • Status • Updated By Filters
            item(key = "inv_search_and_filters_row") {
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
                        placeholder = "Search product, SKU...",
                        contentDescription = "Search products",
                        testTag = "inventory_search_input",
                        modifier = Modifier.width(165.dp)
                    )
                    ReportFilterDropdown(
                        label = "Location",
                        selectedValue = if (selectedLocation == "ALL") "All" else selectedLocation,
                        icon = Icons.Filled.LocationOn,
                        options = locationOptions,
                        selectedKey = selectedLocation,
                        isActive = selectedLocation != "ALL",
                        onSelect = { selectedLocation = it },
                        testTag = "loc_filter_all",
                        compact = true,
                        inline = true
                    )
                    ReportFilterDropdown(
                        label = "Category",
                        selectedValue = if (selectedCategory == "ALL") "All" else selectedCategory,
                        icon = Icons.Filled.Category,
                        options = categoryOptions,
                        selectedKey = selectedCategory,
                        isActive = selectedCategory != "ALL",
                        onSelect = { selectedCategory = it },
                        testTag = "inv_category_filter",
                        compact = true,
                        inline = true
                    )
                    ReportFilterDropdown(
                        label = "Status",
                        selectedValue = stockFilterDisplayLabel,
                        icon = Icons.Filled.FilterList,
                        options = stockStatusOptions,
                        selectedKey = stockFilter,
                        isActive = stockFilter != "ALL",
                        onSelect = { stockFilter = it },
                        testTag = "inv_status_filter",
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
                        testTag = "inv_updated_by_filter",
                        compact = true,
                        inline = true
                    )
                }
            }

            // 4. Compact List Header with Count & Quick Reset
            item(key = "inv_list_header") {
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
                            text = "Products",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${filteredProducts.size} of ${state.products.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (hasActiveFilters) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            TextButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedLocation = "ALL"
                                    selectedCategory = "ALL"
                                    stockFilter = "ALL"
                                    updatedByFilter = "ALL"
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp).testTag("inv_reset_filters")
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Reset", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item(key = "inv_empty") {
                    EmptyStateCard(
                        icon = Icons.Filled.Inventory2,
                        title = "No matching products",
                        subtitle = "Tap + Add Product to create an item or reset your filters above."
                    )
                }
            } else {
                items(filteredProducts, key = { it.id }) { prod ->
                    val displayStock = if (selectedLocation == "ALL") prod.currentStock else prod.stockAt(selectedLocation)
                    val isOut = displayStock <= 0L
                    val isLow = !isOut && displayStock <= prod.minStock
                    val statusColor = when {
                        isOut -> CrimsonAlert
                        isLow -> AmberWarning
                        else -> EmeraldSuccess
                    }
                    val statusTag = when {
                        isOut -> "Out of Stock"
                        isLow -> "Low Stock"
                        else -> "In Stock"
                    }
                    val locMap = prod.normalizedLocationStocks()
                    val valuation = InventoryEngine.computeValuationPaisa(displayStock, prod.costPricePaisa)
                    val monogram = prod.name.trim().take(2).uppercase().ifBlank { "PR" }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedProductForLedger = prod }
                            .testTag("product_card_${prod.sku}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left stock-health accent bar
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(statusColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Header Row: Monogram + Name/Meta + Stock Quantity
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(statusColor.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = monogram,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = prod.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${prod.sku} • ${prod.categoryName.ifBlank { "General" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                color = statusColor.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = statusTag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusColor,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "$displayStock ${prod.unit}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = statusColor
                                        )
                                        Text(
                                            text = if (selectedLocation == "ALL") "Total Stock" else selectedLocation,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Compact Inline Pricing & Valuation Strip (matches Sales/Purchase style)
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
                                            label = "Cost:",
                                            value = MoneyUtils.formatBdt(prod.costPricePaisa, lang),
                                            valueColor = MaterialTheme.colorScheme.onSurface
                                        )
                                        InlineAmountPair(
                                            label = "Sale:",
                                            value = MoneyUtils.formatBdt(prod.salesPricePaisa, lang),
                                            valueColor = MaterialTheme.colorScheme.primary
                                        )
                                        InlineAmountPair(
                                            label = "Value:",
                                            value = MoneyUtils.formatBdt(valuation, lang, compact = true),
                                            valueColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Location Pills + Direct Quick Actions (Edit & Adjust/Transfer)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val nonZeroLocs = locMap.filterValues { it != 0L }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp)
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (nonZeroLocs.isEmpty()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "${prod.locationName}: 0",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        } else {
                                            nonZeroLocs.forEach { (locName, qty) ->
                                                val isFocusedLoc = selectedLocation == locName
                                                Surface(
                                                    color = if (isFocusedLoc) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        CobaltBlue.copy(alpha = 0.09f)
                                                    },
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = "$locName: $qty",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                        fontWeight = if (isFocusedLoc) FontWeight.Bold else FontWeight.Medium,
                                                        color = CobaltBlue,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    editingProduct = prod
                                                    showAddProduct = true
                                                },
                                                shape = RoundedCornerShape(9.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("edit_product_${prod.sku}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit ${prod.name}", modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("Edit", style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = { selectedProductForLedger = prod },
                                                shape = RoundedCornerShape(9.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("adjust_product_${prod.sku}")
                                            ) {
                                                Icon(Icons.Filled.SwapHoriz, contentDescription = "Stock Adjust or Transfer", modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("Adjust", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                                LastUpdatedByTag(prod.lastUpdatedBy)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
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
        val matched = remember(state.products, code) {
            val q = code.trim()
            if (q.isEmpty()) null else state.products.firstOrNull {
                it.barcode.equals(q, ignoreCase = true) || it.sku.equals(q, ignoreCase = true)
            }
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
        val prodMovements = remember(state.stockMovements, activeProd.id) {
            state.stockMovements.filter { it.productId == activeProd.id }
        }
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
    val preservedBrand = existing?.brand ?: ""
    var unit by remember { mutableStateOf(existing?.unit ?: unitsOfMeasure.firstOrNull() ?: "Pcs") }
    var location by remember { mutableStateOf(existing?.locationName ?: locations.firstOrNull() ?: "Main Warehouse") }
    var buyPrice by remember { mutableStateOf(existing?.let { MoneyUtils.paisaToEditableBdt(it.purchasePricePaisa) } ?: "") }
    var sellPrice by remember { mutableStateOf(existing?.let { MoneyUtils.paisaToEditableBdt(it.salesPricePaisa) } ?: "") }
    var openingStock by remember { mutableStateOf(existing?.openingStock?.toString() ?: "0") }
    var minStock by remember { mutableStateOf(existing?.minStock?.toString() ?: "5") }

    val categoryOptions = remember(categories, categoryName) {
        (categories.map { it.second } + categoryName).filter { it.isNotBlank() }.distinct().map { it to it }
    }
    val unitOptions = remember(unitsOfMeasure, unit) {
        (unitsOfMeasure + unit).filter { it.isNotBlank() }.distinct().map { it to it }
    }
    val locationOptions = remember(locations, location) {
        (locations + location).filter { it.isNotBlank() }.distinct().map { it to it }
    }

    val buyPaisaPreview = MoneyUtils.bdtToPaisa(buyPrice)
    val sellPaisaPreview = MoneyUtils.bdtToPaisa(sellPrice)
    val marginPaisa = sellPaisaPreview - buyPaisaPreview
    val marginPct = if (buyPaisaPreview > 0L) (marginPaisa.toDouble() / buyPaisaPreview.toDouble()) * 100.0 else 0.0
    val canSave = name.isNotBlank() && sku.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (existing == null) Icons.Filled.Inventory2 else Icons.Filled.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = if (existing == null) "Add New Product" else "Edit Product",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Product details, pricing & stock setup",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Identity
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("product_sku_input")
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("product_barcode_input")
                    )
                }

                // 2. Category, Unit & Stock Location (Clean dropdowns — no clipped chip rows)
                ReportFilterDropdown(
                    label = "Category",
                    selectedValue = categoryName,
                    selectedKey = categoryName,
                    options = categoryOptions,
                    icon = Icons.Filled.Category,
                    onSelect = { categoryName = it },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "product_category_dropdown"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportFilterDropdown(
                        label = "Unit",
                        selectedValue = unit,
                        selectedKey = unit,
                        options = unitOptions,
                        icon = Icons.Filled.Straighten,
                        onSelect = { unit = it },
                        modifier = Modifier.weight(1f),
                        testTag = "product_unit_dropdown",
                        compact = true
                    )
                    ReportFilterDropdown(
                        label = if (existing == null) "Location" else "Default Loc",
                        selectedValue = location,
                        selectedKey = location,
                        options = locationOptions,
                        icon = Icons.Filled.LocationOn,
                        onSelect = { location = it },
                        modifier = Modifier.weight(1f),
                        testTag = "product_location_dropdown",
                        compact = true
                    )
                }

                // 3. Pricing + Live Margin Preview
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice,
                        onValueChange = { buyPrice = it },
                        label = { Text("Purchase (৳)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_buy_price_input")
                    )
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it },
                        label = { Text("Sale (৳)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_sell_price_input")
                    )
                }

                if (buyPaisaPreview > 0L && sellPaisaPreview > 0L) {
                    val isProfit = marginPaisa >= 0L
                    val badgeColor = if (isProfit) EmeraldSuccess else CrimsonAlert
                    Surface(
                        color = badgeColor.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isProfit) "Est. Profit / $unit" else "Loss / $unit",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${MoneyUtils.formatBdt(marginPaisa)} (${String.format(Locale.US, "%+.1f%%", marginPct)})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = badgeColor
                            )
                        }
                    }
                }

                // 4. Stock Quantities
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(
                            value = openingStock,
                            onValueChange = { openingStock = it },
                            label = { Text("Opening Qty") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("product_opening_qty_input")
                        )
                    }
                    OutlinedTextField(
                        value = minStock,
                        onValueChange = { minStock = it },
                        label = { Text("Min Alert Qty") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("product_min_alert_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    val matchedCatId = categories.firstOrNull { it.second.equals(categoryName, true) }?.first ?: "cat_custom"
                    onSave(
                        name.trim(), sku.trim(), barcode.trim(), matchedCatId, categoryName, preservedBrand, unit, location,
                        MoneyUtils.bdtToPaisa(buyPrice),
                        MoneyUtils.bdtToPaisa(sellPrice),
                        openingStock.toLongOrNull() ?: 0L,
                        minStock.toLongOrNull() ?: 5L
                    )
                },
                modifier = Modifier.testTag("save_product_button")
            ) { Text("Save Product", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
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
    var fromLoc by remember(product.id) { mutableStateOf(product.locationName.ifBlank { allLocations.firstOrNull() ?: "Main Warehouse" }) }
    var targetLoc by remember(product.id) {
        mutableStateOf(allLocations.firstOrNull { it != product.locationName } ?: allLocations.firstOrNull() ?: "Main Warehouse")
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
                                LastUpdatedByTag(mov.lastUpdatedBy)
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

@Composable
private fun InventoryBannerToolChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = Color.White.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
