package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.model.Product
import com.example.data.model.StockMovement
import java.util.Calendar
import kotlin.math.abs

enum class MovementFilterType(val label: String) {
    ALL("All"),
    PURCHASE("Purchase"),
    SALE("Sale"),
    TRANSFER("Transfer"),
    ADJUSTMENT("Adjustment"),
    RETURN("Return"),
    OPENING("Opening");

    fun matches(movementType: String): Boolean {
        val raw = movementType.uppercase()
        return when (this) {
            ALL -> true
            PURCHASE -> raw == "PURCHASE_IN" || raw == "PURCHASE"
            SALE -> raw == "SALE_OUT" || raw == "SALE"
            TRANSFER -> raw.startsWith("TRANSFER")
            ADJUSTMENT -> raw.startsWith("ADJUSTMENT")
            RETURN -> raw.contains("RETURN")
            OPENING -> raw == "OPENING"
        }
    }
}

enum class StockStatusFilter(val label: String) {
    ALL("All"),
    IN_STOCK("In Stock"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock")
}

@Immutable
data class EnrichedStockMovement(
    val movement: StockMovement,
    val sku: String,
    val unit: String,
    val categoryName: String,
    val fromLabel: String,
    val toLabel: String,
    val absUnits: Long,
    val isInbound: Boolean,
    val isTransfer: Boolean,
    val effectiveTotalCostPaisa: Long
)

@Immutable
data class MovementReportResult(
    val rows: List<EnrichedStockMovement>,
    val totalMovements: Int,
    val totalInUnits: Long,
    val totalOutUnits: Long,
    val totalTransferUnits: Long,
    val totalCostValuePaisa: Long
)

@Immutable
data class CurrentStockRow(
    val product: Product,
    val effectiveQty: Long,
    val locationLabel: String,
    val locationBreakdown: List<Pair<String, Long>>,
    val unitCostPaisa: Long,
    val totalCostValuePaisa: Long,
    val sellingPricePaisa: Long,
    val statusLabel: String,
    val isOutOfStock: Boolean,
    val isLowStock: Boolean
)

@Immutable
data class CurrentStockReportResult(
    val rows: List<CurrentStockRow>,
    val totalProducts: Int,
    val totalUnits: Long,
    val totalCostValuePaisa: Long,
    val lowStockCount: Int,
    val outOfStockCount: Int
)

/**
 * Pure filtering & aggregation engine for Inventory Movement Report, Current Stock Report, and Month filters.
 */
object InventoryReportEngine {

    private val MONTH_SHORT_NAMES = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val calendarCache = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    /**
     * Converts an epoch timestamp into a sortable "YYYY-MM" key (e.g. "2026-11").
     */
    fun monthKeyOf(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        val cal = calendarCache.get()!!
        cal.timeInMillis = epochMs
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return buildString(7) {
            if (year < 1000) append('0')
            if (year < 100) append('0')
            if (year < 10) append('0')
            append(year)
            append('-')
            if (month < 10) append('0')
            append(month)
        }
    }

    /**
     * Returns true when [monthKeyFilter] is "ALL" or matches [epochMs]'s calendar month.
     */
    fun matchesMonth(epochMs: Long, monthKeyFilter: String): Boolean {
        if (monthKeyFilter == "ALL" || monthKeyFilter.isBlank()) return true
        if (epochMs <= 0L) return false
        return monthKeyOf(epochMs) == monthKeyFilter
    }

    /**
     * Formats a "YYYY-MM" key as a friendly label (e.g. "Nov 2026"), or "All Months" for "ALL".
     */
    fun formatMonthLabel(monthKey: String): String {
        if (monthKey == "ALL" || monthKey.isBlank()) return "All Months"
        val dashIdx = monthKey.indexOf('-')
        if (dashIdx <= 0 || dashIdx >= monthKey.length - 1) return monthKey
        val year = monthKey.substring(0, dashIdx).toIntOrNull() ?: return monthKey
        val month = monthKey.substring(dashIdx + 1).toIntOrNull() ?: return monthKey
        val monthIdx = (month - 1).coerceIn(0, 11)
        return "${MONTH_SHORT_NAMES[monthIdx]} $year"
    }

    /**
     * Collects selectable month options ("All Months" + recent 6 months + every month present in shop transactions),
     * ordered newest-first.
     */
    fun collectMonthOptions(
        timestamps: List<Long>,
        nowMs: Long = System.currentTimeMillis()
    ): List<Pair<String, String>> {
        val keys = linkedSetOf<String>()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        repeat(6) {
            keys.add(monthKeyOf(cal.timeInMillis))
            cal.add(Calendar.MONTH, -1)
        }
        for (ts in timestamps) {
            if (ts > 0L) {
                val k = monthKeyOf(ts)
                if (k.isNotBlank()) keys.add(k)
            }
        }
        val sortedMonths = keys.sortedDescending().map { k -> k to formatMonthLabel(k) }
        return listOf("ALL" to "All Months") + sortedMonths
    }

    fun collectAllLocations(shopLocations: List<String>, products: List<Product>, movements: List<StockMovement> = emptyList()): List<String> {
        val ordered = linkedSetOf<String>()
        shopLocations.filter { it.isNotBlank() }.forEach { ordered.add(it.trim()) }
        products.forEach { p ->
            if (p.locationName.isNotBlank()) ordered.add(p.locationName.trim())
            p.locationStocks.keys.filter { it.isNotBlank() }.forEach { ordered.add(it.trim()) }
        }
        movements.forEach { m ->
            if (m.locationFrom.isNotBlank() && m.locationFrom in ordered) ordered.add(m.locationFrom)
            if (m.locationTo.isNotBlank() && m.locationTo in ordered) ordered.add(m.locationTo)
        }
        return ordered.toList()
    }

    fun collectAllCategories(products: List<Product>, categoryNames: List<String> = emptyList()): List<String> {
        val set = linkedSetOf<String>()
        categoryNames.filter { it.isNotBlank() }.forEach { set.add(it.trim()) }
        products.map { it.categoryName.ifBlank { "General" } }.forEach { set.add(it) }
        return set.sorted()
    }

    fun buildMovementReport(
        movements: List<StockMovement>,
        products: List<Product>,
        typeFilter: MovementFilterType = MovementFilterType.ALL,
        locationFilter: String = "ALL",
        productIdFilter: String = "ALL",
        monthKeyFilter: String = "ALL",
        searchQuery: String = "",
        updatedByFilter: String = "ALL"
    ): MovementReportResult {
        val productById = products.associateBy { it.id }
        val q = searchQuery.trim()

        val filtered = movements
            .sortedByDescending { it.dateEpochMs }
            .mapNotNull { m ->
                if (!matchesMonth(m.dateEpochMs, monthKeyFilter)) return@mapNotNull null
                if (!typeFilter.matches(m.movementType)) return@mapNotNull null
                if (productIdFilter != "ALL" && m.productId != productIdFilter) return@mapNotNull null
                if (updatedByFilter != "ALL" && updatedByFilter.isNotBlank() &&
                    !m.lastUpdatedBy.trim().equals(updatedByFilter.trim(), ignoreCase = true)
                ) return@mapNotNull null

                val fromLabel = m.locationFrom.ifBlank {
                    when {
                        m.movementType.startsWith("PURCHASE") -> "Vendor"
                        m.movementType == "OPENING" -> "Opening"
                        m.movementType.startsWith("SALE_RETURN") -> "Customer"
                        m.movementType.startsWith("ADJUSTMENT") -> "Adjustment"
                        else -> "External"
                    }
                }
                val toLabel = m.locationTo.ifBlank {
                    when {
                        m.movementType.startsWith("SALE_OUT") -> "Customer"
                        m.movementType.startsWith("PURCHASE_RETURN") -> "Vendor"
                        m.movementType == "ADJUSTMENT_OUT" -> "Write-off"
                        else -> "Main Warehouse"
                    }
                }

                if (locationFilter != "ALL") {
                    val matchesLoc = fromLabel.equals(locationFilter, ignoreCase = true) ||
                        toLabel.equals(locationFilter, ignoreCase = true)
                    if (!matchesLoc) return@mapNotNull null
                }

                val prod = productById[m.productId]
                val sku = prod?.sku.orEmpty()
                val unit = prod?.unit?.ifBlank { "Pcs" } ?: "Pcs"
                val categoryName = prod?.categoryName?.ifBlank { "General" } ?: "General"

                if (q.isNotBlank()) {
                    val matchesQuery = m.productName.contains(q, ignoreCase = true) ||
                        sku.contains(q, ignoreCase = true) ||
                        categoryName.contains(q, ignoreCase = true) ||
                        fromLabel.contains(q, ignoreCase = true) ||
                        toLabel.contains(q, ignoreCase = true) ||
                        m.movementType.contains(q, ignoreCase = true) ||
                        m.referenceType.contains(q, ignoreCase = true) ||
                        m.referenceId.contains(q, ignoreCase = true) ||
                        m.note.contains(q, ignoreCase = true) ||
                        m.lastUpdatedBy.contains(q, ignoreCase = true)
                    if (!matchesQuery) return@mapNotNull null
                }

                val absUnits = abs(m.quantityDelta)
                val isTransfer = m.movementType.uppercase().startsWith("TRANSFER")
                val isInbound = !isTransfer && m.quantityDelta >= 0L
                val totalCost = if (m.totalValuePaisa > 0L) {
                    m.totalValuePaisa
                } else {
                    InventoryEngine.computeValuationPaisa(absUnits, m.unitCostPaisa)
                }

                EnrichedStockMovement(
                    movement = m,
                    sku = sku,
                    unit = unit,
                    categoryName = categoryName,
                    fromLabel = fromLabel,
                    toLabel = toLabel,
                    absUnits = absUnits,
                    isInbound = isInbound,
                    isTransfer = isTransfer,
                    effectiveTotalCostPaisa = totalCost
                )
            }

        var inUnits = 0L
        var outUnits = 0L
        var transferUnits = 0L
        var totalCost = 0L
        filtered.forEach { item ->
            when {
                item.isTransfer -> transferUnits += item.absUnits
                item.isInbound -> inUnits += item.absUnits
                else -> outUnits += item.absUnits
            }
            totalCost += item.effectiveTotalCostPaisa
        }

        return MovementReportResult(
            rows = filtered,
            totalMovements = filtered.size,
            totalInUnits = inUnits,
            totalOutUnits = outUnits,
            totalTransferUnits = transferUnits,
            totalCostValuePaisa = totalCost
        )
    }

    fun buildCurrentStockReport(
        products: List<Product>,
        locationFilter: String = "ALL",
        categoryFilter: String = "ALL",
        productIdFilter: String = "ALL",
        statusFilter: StockStatusFilter = StockStatusFilter.ALL,
        searchQuery: String = "",
        movements: List<StockMovement> = emptyList(),
        monthKeyFilter: String = "ALL",
        updatedByFilter: String = "ALL"
    ): CurrentStockReportResult {
        val q = searchQuery.trim()
        val filterByMonth = monthKeyFilter != "ALL" && monthKeyFilter.isNotBlank()
        // Movements strictly after the chosen month are rolled back to reconstruct end-of-month stock
        val laterMovementsByProduct = if (filterByMonth) {
            movements
                .filter { it.dateEpochMs > 0L && monthKeyOf(it.dateEpochMs) > monthKeyFilter }
                .groupBy { it.productId }
        } else emptyMap()

        val rows = products
            .sortedBy { it.name.lowercase() }
            .mapNotNull { p ->
                val cat = p.categoryName.ifBlank { "General" }
                if (categoryFilter != "ALL" && !cat.equals(categoryFilter, ignoreCase = true)) {
                    return@mapNotNull null
                }
                if (productIdFilter != "ALL" && p.id != productIdFilter) {
                    return@mapNotNull null
                }
                if (updatedByFilter != "ALL" && updatedByFilter.isNotBlank() &&
                    !p.lastUpdatedBy.trim().equals(updatedByFilter.trim(), ignoreCase = true)
                ) {
                    return@mapNotNull null
                }

                val adjustedLocMap = p.normalizedLocationStocks().toMutableMap()
                var adjustedTotal = p.currentStock

                if (filterByMonth) {
                    val laterMovs = laterMovementsByProduct[p.id].orEmpty()
                    laterMovs.forEach { m ->
                        val type = m.movementType.uppercase()
                        if (type.startsWith("TRANSFER")) {
                            val qty = abs(m.quantityDelta)
                            if (m.locationFrom.isNotBlank()) {
                                adjustedLocMap[m.locationFrom] = (adjustedLocMap[m.locationFrom] ?: 0L) + qty
                            }
                            if (m.locationTo.isNotBlank()) {
                                adjustedLocMap[m.locationTo] = maxOf(0L, (adjustedLocMap[m.locationTo] ?: 0L) - qty)
                            }
                        } else {
                            adjustedTotal = maxOf(0L, adjustedTotal - m.quantityDelta)
                            val targetLoc = if (m.quantityDelta >= 0L) m.locationTo else m.locationFrom
                            if (targetLoc.isNotBlank() && adjustedLocMap.containsKey(targetLoc)) {
                                adjustedLocMap[targetLoc] = maxOf(0L, (adjustedLocMap[targetLoc] ?: 0L) - m.quantityDelta)
                            }
                        }
                    }
                }

                val effectiveQty = if (locationFilter == "ALL") {
                    adjustedTotal
                } else {
                    adjustedLocMap.entries.firstOrNull { it.key.equals(locationFilter, ignoreCase = true) }?.value ?: 0L
                }

                val isOut = effectiveQty <= 0L
                val isLow = !isOut && effectiveQty <= p.minStock

                val matchesStatus = when (statusFilter) {
                    StockStatusFilter.ALL -> true
                    StockStatusFilter.IN_STOCK -> !isOut && !isLow
                    StockStatusFilter.LOW_STOCK -> isLow
                    StockStatusFilter.OUT_OF_STOCK -> isOut
                }
                if (!matchesStatus) return@mapNotNull null

                if (q.isNotBlank()) {
                    val matchesQuery = p.name.contains(q, ignoreCase = true) ||
                        p.sku.contains(q, ignoreCase = true) ||
                        p.barcode.contains(q, ignoreCase = true) ||
                        p.brand.contains(q, ignoreCase = true) ||
                        cat.contains(q, ignoreCase = true) ||
                        p.lastUpdatedBy.contains(q, ignoreCase = true) ||
                        adjustedLocMap.keys.any { it.contains(q, ignoreCase = true) }
                    if (!matchesQuery) return@mapNotNull null
                }

                val breakdown = adjustedLocMap.entries
                    .filter { it.value != 0L }
                    .sortedBy { it.key }
                    .map { it.key to it.value }
                    .ifEmpty { listOf(p.locationName.ifBlank { "Main Warehouse" } to effectiveQty) }

                val locLabel = if (locationFilter != "ALL") {
                    locationFilter
                } else {
                    breakdown.joinToString(", ") { "${it.first}: ${it.second}" }
                }

                val statusLabel = when {
                    isOut -> "OUT OF STOCK"
                    isLow -> "LOW STOCK"
                    else -> "IN STOCK"
                }

                CurrentStockRow(
                    product = p,
                    effectiveQty = effectiveQty,
                    locationLabel = locLabel,
                    locationBreakdown = breakdown,
                    unitCostPaisa = p.costPricePaisa,
                    totalCostValuePaisa = InventoryEngine.computeValuationPaisa(effectiveQty, p.costPricePaisa),
                    sellingPricePaisa = p.salesPricePaisa,
                    statusLabel = statusLabel,
                    isOutOfStock = isOut,
                    isLowStock = isLow
                )
            }

        return CurrentStockReportResult(
            rows = rows,
            totalProducts = rows.size,
            totalUnits = rows.sumOf { maxOf(0L, it.effectiveQty) },
            totalCostValuePaisa = rows.sumOf { it.totalCostValuePaisa },
            lowStockCount = rows.count { it.isLowStock },
            outOfStockCount = rows.count { it.isOutOfStock }
        )
    }
}
