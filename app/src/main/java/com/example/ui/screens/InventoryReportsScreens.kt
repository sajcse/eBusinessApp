package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ExportManager
import com.example.domain.AppLanguage
import com.example.domain.CurrentStockReportResult
import com.example.domain.CurrentStockRow
import com.example.domain.EnrichedStockMovement
import com.example.domain.ErpStrings
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.MovementFilterType
import com.example.domain.MovementReportResult
import com.example.domain.StockStatusFilter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Inventory Movement Menu Screen (accessible from More → Inventory Movement).
 * Reuses the exact same filter state, summary KPIs, date-grouped movement list, and PDF/CSV export as ReportsScreen.
 */
@Composable
fun InventoryMovementScreen(
    state: ErpUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    var movementTypeFilter by remember { mutableStateOf(MovementFilterType.ALL) }
    var locationFilter by remember { mutableStateOf("ALL") }
    var productIdFilter by remember { mutableStateOf("ALL") }
    var monthKeyFilter by remember { mutableStateOf("ALL") }
    var updatedByFilter by remember(state.activeShop.id) { mutableStateOf("ALL") }

    val locations = remember(state.activeShop.locations, state.products, state.stockMovements) {
        InventoryReportEngine.collectAllLocations(state.activeShop.effectiveLocations(), state.products, state.stockMovements)
    }
    val monthOptions = remember(state.stockMovements) {
        InventoryReportEngine.collectMonthOptions(state.stockMovements.map { it.dateEpochMs })
    }
    val report = remember(state.stockMovements, state.products, movementTypeFilter, locationFilter, productIdFilter, monthKeyFilter, updatedByFilter) {
        InventoryReportEngine.buildMovementReport(
            movements = state.stockMovements,
            products = state.products,
            typeFilter = movementTypeFilter,
            locationFilter = locationFilter,
            productIdFilter = productIdFilter,
            monthKeyFilter = monthKeyFilter,
            updatedByFilter = updatedByFilter
        )
    }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = ErpStrings.inventoryMovement(lang),
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            inventoryMovementReportItems(
                context = context,
                state = state,
                locations = locations,
                report = report,
                movementTypeFilter = movementTypeFilter,
                onMovementTypeChange = { movementTypeFilter = it },
                locationFilter = locationFilter,
                onLocationChange = { locationFilter = it },
                productIdFilter = productIdFilter,
                onProductChange = { productIdFilter = it },
                monthOptions = monthOptions,
                monthKeyFilter = monthKeyFilter,
                onMonthChange = { monthKeyFilter = it },
                onMonthReset = { monthKeyFilter = "ALL" },
                updatedByFilter = updatedByFilter,
                onUpdatedByChange = { updatedByFilter = it }
            )
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

private val shortDateGroupFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
}

private val shortTimeOnlyFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
}

private fun formatShortDateGroup(epochMs: Long): String {
    if (epochMs <= 0L) return "Undated"
    return shortDateGroupFormat.get()!!.format(Date(epochMs))
}

private fun formatShortTimeOnly(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return shortTimeOnlyFormat.get()!!.format(Date(epochMs))
}

fun LazyListScope.inventoryMovementReportItems(
    context: Context,
    state: ErpUiState,
    locations: List<String>,
    report: MovementReportResult,
    movementTypeFilter: MovementFilterType,
    onMovementTypeChange: (MovementFilterType) -> Unit,
    locationFilter: String,
    onLocationChange: (String) -> Unit,
    productIdFilter: String,
    onProductChange: (String) -> Unit,
    monthOptions: List<Pair<String, String>> = listOf("ALL" to "All Months"),
    monthKeyFilter: String = "ALL",
    onMonthChange: (String) -> Unit = {},
    onMonthReset: () -> Unit = {},
    updatedByFilter: String = "ALL",
    onUpdatedByChange: (String) -> Unit = {}
) {
    val lang = state.language
    val hasActiveFilters = movementTypeFilter != MovementFilterType.ALL ||
        locationFilter != "ALL" ||
        productIdFilter != "ALL" ||
        monthKeyFilter != "ALL" ||
        updatedByFilter != "ALL"

    val selectedProductName = if (productIdFilter == "ALL") {
        "All"
    } else {
        state.products.firstOrNull { it.id == productIdFilter }?.name ?: "Product"
    }

    // All Inventory Movement Filters on ONE Single Horizontal Line
    item(key = "mov_single_line_filters") {
        val updatedByOptions = remember(state.stockMovements, state.staff, state.activeUserDisplayName) {
            collectUpdatedByOptions(
                recordValues = state.stockMovements.map { it.lastUpdatedBy },
                staffNames = state.staff.map { it.name },
                activeUserName = state.activeUserDisplayName
            )
        }
        val locationOptions = remember(locations) {
            listOf("ALL" to "All Locations") + locations.map { it to it }
        }
        val productOptions = remember(state.products) {
            listOf("ALL" to "All Products") + state.products.sortedBy { it.name.lowercase() }.map { it.id to "${it.name} (${it.sku})" }
        }
        val typeOptions = remember {
            MovementFilterType.entries.map { it.name to it.label }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReportFilterDropdown(
                label = "Month",
                selectedValue = if (monthKeyFilter == "ALL") "All" else InventoryReportEngine.formatMonthLabel(monthKeyFilter),
                icon = Icons.Filled.CalendarMonth,
                options = monthOptions,
                selectedKey = monthKeyFilter,
                isActive = monthKeyFilter != "ALL",
                onSelect = onMonthChange,
                testTag = "movement_month_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Type",
                selectedValue = movementTypeFilter.label,
                icon = Icons.Filled.SwapHoriz,
                options = typeOptions,
                selectedKey = movementTypeFilter.name,
                isActive = movementTypeFilter != MovementFilterType.ALL,
                onSelect = { key ->
                    val chosen = MovementFilterType.entries.firstOrNull { it.name == key } ?: MovementFilterType.ALL
                    onMovementTypeChange(chosen)
                },
                testTag = "movement_type_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Location",
                selectedValue = if (locationFilter == "ALL") "All" else locationFilter,
                icon = Icons.Filled.LocationOn,
                options = locationOptions,
                selectedKey = locationFilter,
                isActive = locationFilter != "ALL",
                onSelect = onLocationChange,
                testTag = "movement_location_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Product",
                selectedValue = selectedProductName,
                icon = Icons.Filled.Inventory2,
                options = productOptions,
                selectedKey = productIdFilter,
                isActive = productIdFilter != "ALL",
                onSelect = onProductChange,
                testTag = "movement_product_filter",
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
                onSelect = onUpdatedByChange,
                testTag = "movement_updated_by_filter",
                compact = true,
                inline = true
            )
        }
    }

    // Compact Unified Summary Strip
    item(key = "mov_kpi_strip") {
        CompactKpiSummaryBar(
            metrics = listOf(
                Triple("Entries", report.totalMovements.toString(), CobaltBlue),
                Triple("In", "+${report.totalInUnits}", EmeraldSuccess),
                Triple("Out", "-${report.totalOutUnits}", CrimsonAlert),
                Triple("Total Cost", MoneyUtils.formatBdt(report.totalCostValuePaisa, lang), IndigoAccent)
            )
        )
    }

    // Export PDF & CSV + Reset Filters Row
    item(key = "mov_export_actions") {
        val scope = rememberCoroutineScope()
        var isExporting by remember { mutableStateOf(false) }
        val headers = remember {
            listOf("Date", "Product", "Type", "From -> To", "Qty", "Unit Cost", "Total Cost", "Updated By", "Ref / Note")
        }
        val tableRows = remember(report.rows, lang) {
            report.rows.map { item ->
                val sign = when {
                    item.isTransfer -> ""
                    item.isInbound -> "+"
                    else -> "-"
                }
                listOf(
                    MoneyUtils.formatDateTime(item.movement.dateEpochMs),
                    if (item.sku.isNotBlank()) "${item.movement.productName} (${item.sku})" else item.movement.productName,
                    item.movement.movementType.replace("_", " "),
                    "${item.fromLabel} -> ${item.toLabel}",
                    "$sign${item.absUnits} ${item.unit}",
                    MoneyUtils.formatBdt(item.movement.unitCostPaisa, lang, false),
                    MoneyUtils.formatBdt(item.effectiveTotalCostPaisa, lang, false),
                    item.movement.lastUpdatedBy.ifBlank { "—" },
                    item.movement.note.ifBlank { item.movement.referenceType }
                )
            }
        }
        val filterSummary = remember(monthKeyFilter, movementTypeFilter, locationFilter, selectedProductName, updatedByFilter) {
            buildList {
                add("Month: ${InventoryReportEngine.formatMonthLabel(monthKeyFilter)}")
                add("Type: ${movementTypeFilter.label}")
                add("Location: ${if (locationFilter == "ALL") "All Locations" else locationFilter}")
                add("Product: $selectedProductName")
                if (updatedByFilter != "ALL") add("Updated By: $updatedByFilter")
            }.joinToString(" • ")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                enabled = !isExporting,
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportReportPdfAndShareAsync(
                                context = context,
                                shopName = state.activeShop.shopName,
                                reportTitle = "Inventory Movement Report",
                                headers = headers,
                                rows = tableRows,
                                filterSummary = filterSummary,
                                summaryMetrics = listOf(
                                    "Movements" to report.totalMovements.toString(),
                                    "Units In" to "+${report.totalInUnits}",
                                    "Units Out" to "-${report.totalOutUnits}",
                                    "Transfers" to "${report.totalTransferUnits}",
                                    "Total Cost" to MoneyUtils.formatBdt(report.totalCostValuePaisa, lang)
                                ),
                                columnWeights = listOf(1.0f, 1.6f, 0.9f, 1.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.3f),
                                landscape = true
                            ).onFailure { err ->
                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_movement_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export PDF", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                enabled = !isExporting,
                onClick = {
                    if (isExporting) return@OutlinedButton
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportCsvAndShareAsync(context, "Inventory_Movement_Report", headers, tableRows).onFailure { err ->
                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_movement_csv_button")
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV", style = MaterialTheme.typography.labelLarge)
            }
            if (hasActiveFilters) {
                IconButton(
                    onClick = {
                        onMovementTypeChange(MovementFilterType.ALL)
                        onLocationChange("ALL")
                        onProductChange("ALL")
                        onUpdatedByChange("ALL")
                        onMonthReset()
                    },
                    modifier = Modifier.size(44.dp).testTag("movement_reset_filters")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset filters", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    // Date-grouped Scannable Movement List
    if (report.rows.isEmpty()) {
        item(key = "mov_empty") {
            EmptyStateCard(
                icon = Icons.Filled.SwapHoriz,
                title = "No inventory movements found",
                subtitle = "Try clearing filters or record a purchase receipt, sale, transfer, or stock adjustment."
            )
        }
    } else {
        val groupedByDate = report.rows.groupBy { formatShortDateGroup(it.movement.dateEpochMs) }
        groupedByDate.forEach { (dateHeader, dayRows) ->
            item(key = "mov_date_$dateHeader") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateHeader,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${dayRows.size} ${if (dayRows.size == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            items(
                items = dayRows,
                key = { item ->
                    item.movement.id.ifBlank { "${item.movement.productId}_${item.movement.dateEpochMs}_${item.movement.quantityDelta}_${item.fromLabel}_${item.toLabel}" }
                }
            ) { item ->
                MovementListItemCard(item = item, lang = lang)
            }
        }
    }
}

@Composable
private fun MovementListItemCard(
    item: EnrichedStockMovement,
    lang: AppLanguage
) {
    var expanded by rememberSaveable(item.movement.id) { mutableStateOf(false) }

    val accentColor = when {
        item.isTransfer -> AmberWarning
        item.isInbound -> EmeraldSuccess
        else -> CrimsonAlert
    }
    val directionIcon = when {
        item.isTransfer -> Icons.Filled.SwapHoriz
        item.isInbound -> Icons.Filled.ArrowDownward
        else -> Icons.Filled.ArrowUpward
    }
    val qtyPrefix = when {
        item.isTransfer -> ""
        item.isInbound -> "+"
        else -> "-"
    }
    val typeLabel = item.movement.movementType.replace("_", " ")
    val timeOnly = formatShortTimeOnly(item.movement.dateEpochMs)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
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
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Primary scannable row: Direction icon + Product & Route + Qty & Total Cost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = directionIcon,
                            contentDescription = typeLabel,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = item.movement.productName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        // Inline From -> To route
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.fromLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "to",
                                tint = accentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = item.toLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$qtyPrefix${item.absUnits} ${item.unit}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor
                        )
                        Text(
                            text = MoneyUtils.formatBdt(item.effectiveTotalCostPaisa, lang),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Compact bottom meta bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = accentColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = typeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            Text(
                                text = item.movement.note.ifBlank { item.movement.referenceType },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "@ ${MoneyUtils.formatBdt(item.movement.unitCostPaisa, lang)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (expanded) "Collapse details" else "Expand details",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                LastUpdatedByTag(item.movement.lastUpdatedBy)

                // Expandable full audit details on tap
                AnimatedVisibility(visible = expanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailCell(label = "SKU / Category", value = listOf(item.sku, item.categoryName).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "—" }, modifier = Modifier.weight(1f))
                            DetailCell(label = "Time", value = timeOnly.ifBlank { "—" }, alignEnd = true)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailCell(label = "Unit Cost", value = MoneyUtils.formatBdt(item.movement.unitCostPaisa, lang), mono = true, modifier = Modifier.weight(1f))
                            DetailCell(label = "Stock After", value = if (item.movement.balanceAfter > 0L) "${item.movement.balanceAfter} ${item.unit}" else "—", mono = true, alignEnd = true)
                        }
                        if (item.movement.note.isNotBlank()) {
                            DetailCell(label = "Reference / Note", value = item.movement.note)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Current Stock Report LazyListScope items with Location, Category, Product, and Stock Status filters + PDF/CSV export.
 */
fun LazyListScope.currentStockReportItems(
    context: Context,
    state: ErpUiState,
    locations: List<String>,
    categories: List<String>,
    report: CurrentStockReportResult,
    locationFilter: String,
    onLocationChange: (String) -> Unit,
    categoryFilter: String,
    onCategoryChange: (String) -> Unit,
    productIdFilter: String,
    onProductChange: (String) -> Unit,
    statusFilter: StockStatusFilter,
    onStatusChange: (StockStatusFilter) -> Unit,
    monthOptions: List<Pair<String, String>> = listOf("ALL" to "All Months"),
    monthKeyFilter: String = "ALL",
    onMonthChange: (String) -> Unit = {},
    onMonthReset: () -> Unit = {},
    updatedByFilter: String = "ALL",
    onUpdatedByChange: (String) -> Unit = {}
) {
    val lang = state.language
    val hasActiveFilters = locationFilter != "ALL" ||
        categoryFilter != "ALL" ||
        productIdFilter != "ALL" ||
        statusFilter != StockStatusFilter.ALL ||
        monthKeyFilter != "ALL" ||
        updatedByFilter != "ALL"

    val selectedProductName = if (productIdFilter == "ALL") {
        "All"
    } else {
        state.products.firstOrNull { it.id == productIdFilter }?.name ?: "Product"
    }

    // All Stock Report Filters on ONE Single Horizontal Line
    item(key = "stock_single_line_filters") {
        val updatedByOptions = remember(state.products, state.staff, state.activeUserDisplayName) {
            collectUpdatedByOptions(
                recordValues = state.products.map { it.lastUpdatedBy },
                staffNames = state.staff.map { it.name },
                activeUserName = state.activeUserDisplayName
            )
        }
        val locationOptions = remember(locations) {
            listOf("ALL" to "All Locations") + locations.map { it to it }
        }
        val categoryOptions = remember(categories) {
            listOf("ALL" to "All Categories") + categories.map { it to it }
        }
        val productDropdownOptions = remember(state.products, categoryFilter) {
            val prods = state.products
                .filter { categoryFilter == "ALL" || it.categoryName.equals(categoryFilter, ignoreCase = true) }
                .sortedBy { it.name.lowercase() }
            listOf("ALL" to "All Products") + prods.map { it.id to "${it.name} (${it.sku})" }
        }
        val statusOptions = remember {
            StockStatusFilter.entries.map { it.name to it.label }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReportFilterDropdown(
                label = "Month",
                selectedValue = if (monthKeyFilter == "ALL") "All" else InventoryReportEngine.formatMonthLabel(monthKeyFilter),
                icon = Icons.Filled.CalendarMonth,
                options = monthOptions,
                selectedKey = monthKeyFilter,
                isActive = monthKeyFilter != "ALL",
                onSelect = onMonthChange,
                testTag = "stock_month_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Location",
                selectedValue = if (locationFilter == "ALL") "All" else locationFilter,
                icon = Icons.Filled.LocationOn,
                options = locationOptions,
                selectedKey = locationFilter,
                isActive = locationFilter != "ALL",
                onSelect = onLocationChange,
                testTag = "stock_location_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Category",
                selectedValue = if (categoryFilter == "ALL") "All" else categoryFilter,
                icon = Icons.Filled.Category,
                options = categoryOptions,
                selectedKey = categoryFilter,
                isActive = categoryFilter != "ALL",
                onSelect = { newCat ->
                    onCategoryChange(newCat)
                    if (productIdFilter != "ALL") {
                        val stillMatches = state.products.any {
                            it.id == productIdFilter && (newCat == "ALL" || it.categoryName.equals(newCat, ignoreCase = true))
                        }
                        if (!stillMatches) onProductChange("ALL")
                    }
                },
                testTag = "stock_category_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Product",
                selectedValue = selectedProductName,
                icon = Icons.Filled.Inventory2,
                options = productDropdownOptions,
                selectedKey = productIdFilter,
                isActive = productIdFilter != "ALL",
                onSelect = onProductChange,
                testTag = "stock_product_filter",
                compact = true,
                inline = true
            )
            ReportFilterDropdown(
                label = "Status",
                selectedValue = statusFilter.label,
                icon = Icons.Filled.Check,
                options = statusOptions,
                selectedKey = statusFilter.name,
                isActive = statusFilter != StockStatusFilter.ALL,
                onSelect = { key ->
                    val chosen = StockStatusFilter.entries.firstOrNull { it.name == key } ?: StockStatusFilter.ALL
                    onStatusChange(chosen)
                },
                testTag = "stock_status_filter",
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
                onSelect = onUpdatedByChange,
                testTag = "stock_updated_by_filter",
                compact = true,
                inline = true
            )
        }
    }

    // Compact Unified KPI Summary Bar
    item(key = "stock_kpi_strip") {
        CompactKpiSummaryBar(
            metrics = listOf(
                Triple("Products", report.totalProducts.toString(), CobaltBlue),
                Triple("Units", report.totalUnits.toString(), EmeraldSuccess),
                Triple("Stock Value", MoneyUtils.formatBdt(report.totalCostValuePaisa, lang), IndigoAccent),
                Triple(
                    "Low / Out",
                    "${report.lowStockCount}/${report.outOfStockCount}",
                    if (report.outOfStockCount > 0 || report.lowStockCount > 0) CrimsonAlert else EmeraldSuccess
                )
            )
        )
    }

    // Export PDF & CSV + Reset Row
    item(key = "stock_export_actions") {
        val scope = rememberCoroutineScope()
        var isExporting by remember { mutableStateOf(false) }
        val headers = remember {
            listOf("SKU", "Product", "Category", "Location", "Stock", "Unit Cost", "Sell Price", "Stock Value", "Status", "Updated By")
        }
        val tableRows = remember(report.rows, lang) {
            report.rows.map { row ->
                listOf(
                    row.product.sku,
                    row.product.name,
                    row.product.categoryName.ifBlank { "General" },
                    row.locationLabel,
                    "${row.effectiveQty} ${row.product.unit}",
                    MoneyUtils.formatBdt(row.unitCostPaisa, lang, false),
                    MoneyUtils.formatBdt(row.sellingPricePaisa, lang, false),
                    MoneyUtils.formatBdt(row.totalCostValuePaisa, lang, false),
                    row.statusLabel,
                    row.product.lastUpdatedBy.ifBlank { "—" }
                )
            }
        }
        val filterSummary = remember(monthKeyFilter, locationFilter, categoryFilter, selectedProductName, statusFilter, updatedByFilter) {
            buildList {
                add("Month: ${InventoryReportEngine.formatMonthLabel(monthKeyFilter)}")
                add("Location: ${if (locationFilter == "ALL") "All Locations" else locationFilter}")
                add("Category: ${if (categoryFilter == "ALL") "All Categories" else categoryFilter}")
                add("Product: $selectedProductName")
                add("Status: ${statusFilter.label}")
                if (updatedByFilter != "ALL") add("Updated By: $updatedByFilter")
            }.joinToString(" • ")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                enabled = !isExporting,
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportReportPdfAndShareAsync(
                                context = context,
                                shopName = state.activeShop.shopName,
                                reportTitle = "Current Stock Report",
                                headers = headers,
                                rows = tableRows,
                                filterSummary = filterSummary,
                                summaryMetrics = listOf(
                                    "Products" to report.totalProducts.toString(),
                                    "Total Units" to report.totalUnits.toString(),
                                    "Stock Value" to MoneyUtils.formatBdt(report.totalCostValuePaisa, lang),
                                    "Low / Out" to "${report.lowStockCount} / ${report.outOfStockCount}"
                                ),
                                columnWeights = listOf(0.75f, 1.5f, 0.9f, 1.4f, 0.75f, 0.85f, 0.85f, 0.95f, 0.85f, 1.0f),
                                landscape = true
                            ).onFailure { err ->
                                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_stock_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export PDF", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                enabled = !isExporting,
                onClick = {
                    if (isExporting) return@OutlinedButton
                    isExporting = true
                    scope.launch {
                        try {
                            ExportManager.exportCsvAndShareAsync(context, "Current_Stock_Report", headers, tableRows).onFailure { err ->
                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("export_stock_csv_button")
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV", style = MaterialTheme.typography.labelLarge)
            }
            if (hasActiveFilters) {
                IconButton(
                    onClick = {
                        onLocationChange("ALL")
                        onCategoryChange("ALL")
                        onProductChange("ALL")
                        onStatusChange(StockStatusFilter.ALL)
                        onUpdatedByChange("ALL")
                        onMonthReset()
                    },
                    modifier = Modifier.size(44.dp).testTag("stock_reset_filters")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset filters", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    // Current Stock Cards
    if (report.rows.isEmpty()) {
        item(key = "stock_empty") {
            EmptyStateCard(
                icon = Icons.Filled.Inventory2,
                title = "No stock items match filters",
                subtitle = "Adjust your location, category, product, or status filter to view current inventory."
            )
        }
    } else {
        items(report.rows, key = { it.product.id }) { row ->
            CurrentStockListItemCard(row = row, locationFilter = locationFilter, lang = lang)
        }
    }
}

@Composable
private fun CurrentStockListItemCard(
    row: CurrentStockRow,
    locationFilter: String,
    lang: AppLanguage
) {
    var expanded by rememberSaveable(row.product.id) { mutableStateOf(false) }

    val statusColor = when {
        row.isOutOfStock -> CrimsonAlert
        row.isLowStock -> AmberWarning
        else -> EmeraldSuccess
    }
    val monogram = row.product.name.trim().take(2).uppercase().ifBlank { "PR" }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left status accent bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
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
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = row.product.name,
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
                                text = "${row.product.sku} • ${row.product.categoryName.ifBlank { "General" }}",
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
                                    text = row.statusLabel,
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
                            text = "${row.effectiveQty} ${row.product.unit}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = statusColor
                        )
                        Text(
                            text = MoneyUtils.formatBdt(row.totalCostValuePaisa, lang),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Location breakdown pills + expand chevron
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (locationFilter != "ALL") {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "$locationFilter: ${row.effectiveQty} ${row.product.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            row.locationBreakdown.forEach { (loc, qty) ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "$loc: $qty",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse stock details" else "Expand stock details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).size(18.dp)
                    )
                }
                LastUpdatedByTag(row.product.lastUpdatedBy)

                // Expandable unit cost / selling price / reorder details
                AnimatedVisibility(visible = expanded) {
                    val marginPaisa = row.sellingPricePaisa - row.unitCostPaisa
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailCell(label = "Unit Cost (WAC)", value = MoneyUtils.formatBdt(row.unitCostPaisa, lang), mono = true, modifier = Modifier.weight(1f))
                            DetailCell(label = "Selling Price", value = MoneyUtils.formatBdt(row.sellingPricePaisa, lang), mono = true, modifier = Modifier.weight(1f))
                            DetailCell(label = "Margin/Unit", value = MoneyUtils.formatBdt(marginPaisa, lang), mono = true, alignEnd = true)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailCell(label = "Min Reorder Level", value = "${row.product.minStock} ${row.product.unit}", mono = true, modifier = Modifier.weight(1f))
                            DetailCell(
                                label = "Brand / Barcode",
                                value = listOf(row.product.brand, row.product.barcode).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "—" },
                                alignEnd = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactKpiSummaryBar(
    metrics: List<Triple<String, String, Color>>
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            metrics.forEachIndexed { idx, (label, value, accent) ->
                if (idx > 0) {
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight().padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailCell(
    label: String,
    value: String,
    mono: Boolean = false,
    alignEnd: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun ReportFilterDropdown(
    label: String,
    selectedValue: String,
    icon: ImageVector,
    options: List<Pair<String, String>>,
    selectedKey: String,
    isActive: Boolean = false,
    onSelect: (String) -> Unit,
    testTag: String,
    compact: Boolean = false,
    inline: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val borderColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(if (isActive) 1.4.dp else 1.dp, borderColor),
            modifier = (if (inline) Modifier.widthIn(min = 104.dp, max = 148.dp) else Modifier.fillMaxWidth())
                .heightIn(min = if (compact) 38.dp else 42.dp)
                .testTag(testTag)
        ) {
            if (inline) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedValue,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 108.dp)
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Select $label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else if (compact) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedValue,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Select $label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Column {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = selectedValue,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Select $label",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .widthIn(min = 180.dp)
                .heightIn(max = 320.dp)
        ) {
            options.forEach { (key, title) ->
                val selected = key == selectedKey
                DropdownMenuItem(
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    onClick = {
                        onSelect(key)
                        expanded = false
                    }
                )
            }
        }
    }
}
