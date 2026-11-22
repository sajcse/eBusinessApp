package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure Inventory Valuation & Stock Movement Engine.
 * Uses Weighted Average Cost (WAC) with decimal-safe BigDecimal arithmetic rounded to Long paisa.
 */
object InventoryEngine {

    data class StockUpdateResult(
        val newQuantity: Long,
        val newUnitCostPaisa: Long,
        val movementValuePaisa: Long
    )

    /**
     * Computes new stock balance and Weighted Average Cost upon receiving goods.
     */
    fun applyStockIn(
        currentStock: Long,
        currentCostPaisa: Long,
        incomingQty: Long,
        incomingUnitCostPaisa: Long
    ): StockUpdateResult {
        require(incomingQty > 0L) { "Incoming quantity must be positive." }
        require(incomingUnitCostPaisa >= 0L) { "Incoming unit cost cannot be negative." }

        val effectiveCurrentStock = maxOf(0L, currentStock)
        val existingValue = BigDecimal(effectiveCurrentStock).multiply(BigDecimal(currentCostPaisa))
        val incomingValue = BigDecimal(incomingQty).multiply(BigDecimal(incomingUnitCostPaisa))
        val newTotalStock = currentStock + incomingQty
        val wacDenominator = effectiveCurrentStock + incomingQty

        val newWacPaisa = if (wacDenominator > 0L) {
            existingValue.add(incomingValue)
                .divide(BigDecimal(wacDenominator), 0, RoundingMode.HALF_UP)
                .longValueExact()
        } else {
            incomingUnitCostPaisa
        }

        return StockUpdateResult(
            newQuantity = newTotalStock,
            newUnitCostPaisa = newWacPaisa,
            movementValuePaisa = incomingValue.longValueExact()
        )
    }

    /**
     * Computes new stock balance and COGS / dispatch value on outgoing stock.
     * Prevents negative stock by default unless shop allows it AND user role has override permission.
     */
    fun applyStockOut(
        currentStock: Long,
        currentCostPaisa: Long,
        outgoingQty: Long,
        allowNegativeStock: Boolean,
        actorRole: UserRole,
        rolePermissions: Map<String, List<String>>? = null
    ): StockUpdateResult {
        require(outgoingQty > 0L) { "Outgoing quantity must be positive." }
        val newStock = currentStock - outgoingQty
        if (newStock < 0L) {
            val canOverride = allowNegativeStock &&
                PermissionGuard.hasPermission(actorRole, Permission.OVERRIDE_NEGATIVE_STOCK, rolePermissions)
            if (!canOverride) {
                throw IllegalStateException(
                    "Insufficient stock (available: $currentStock, requested: $outgoingQty). Negative stock is blocked."
                )
            }
        }
        val valuePaisa = BigDecimal(outgoingQty)
            .multiply(BigDecimal(currentCostPaisa))
            .longValueExact()

        return StockUpdateResult(
            newQuantity = newStock,
            newUnitCostPaisa = currentCostPaisa,
            movementValuePaisa = valuePaisa
        )
    }

    /**
     * Computes total stock valuation in paisa for a product.
     */
    fun computeValuationPaisa(currentStock: Long, unitCostPaisa: Long): Long {
        if (currentStock <= 0L || unitCostPaisa <= 0L) return 0L
        return BigDecimal(currentStock).multiply(BigDecimal(unitCostPaisa)).longValueExact()
    }
}
