package com.example.data.remote

import com.example.data.model.Product
import com.example.data.model.PurchaseLine
import com.example.data.model.SaleLine
import com.example.data.model.Shop
import com.example.domain.AccountingEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.PaymentMethod
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.domain.SaleStatus
import com.example.domain.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * ACID transactional repository for Inventory (location-wise stock), Sales (POS + Sales Order Lifecycle),
 * and Purchases (PO -> Receipt -> Vendor Bill -> Return), including single & bulk transaction delete.
 */
class ErpTradeRepository(private val base: ErpBaseRepository) {

    @Suppress("UNCHECKED_CAST")
    private fun extractLocationStocks(
        snap: DocumentSnapshot,
        fallbackLocation: String,
        fallbackStock: Long
    ): MutableMap<String, Long> {
        val raw = snap.get("locationStocks") as? Map<String, Any?>
        if (raw.isNullOrEmpty()) {
            return mutableMapOf(fallbackLocation.ifBlank { "Main Warehouse" } to fallbackStock)
        }
        val map = linkedMapOf<String, Long>()
        for ((k, v) in raw) {
            val qty = (v as? Number)?.toLong() ?: 0L
            map[k] = qty
        }
        return map
    }

    // --- INVENTORY MODULE ---

    suspend fun saveCategory(
        shopId: String,
        role: UserRole,
        name: String,
        description: String,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/categories"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_INVENTORY, rolePermissions)
            val uid = base.requireUserId()
            require(name.trim().length in 1..80) { "Category name must be 1–80 characters." }
            val docId = "cat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            base.shopSubCol(uid, shopId, "categories").document(docId).set(
                mapOf(
                    "shopId" to shopId,
                    "name" to name.trim(),
                    "description" to description.trim().take(200),
                    "lastUpdatedBy" to base.currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addOrUpdateProduct(
        shopId: String,
        role: UserRole,
        existingId: String?,
        name: String,
        sku: String,
        barcode: String,
        categoryId: String,
        categoryName: String,
        brand: String,
        unit: String,
        locationName: String,
        purchasePricePaisa: Long,
        salesPricePaisa: Long,
        openingStock: Long,
        minStock: Long,
        active: Boolean,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/products"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_INVENTORY, rolePermissions)
            val uid = base.requireUserId()
            require(name.trim().length in 1..120) { "Product name required (1–120 chars)." }
            require(sku.trim().length in 1..50) { "SKU required (1–50 chars)." }
            require(purchasePricePaisa >= 0L && salesPricePaisa >= 0L) { "Prices cannot be negative." }

            if (existingId.isNullOrBlank()) {
                val prodId = "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val now = System.currentTimeMillis()
                base.db.runTransaction { tx ->
                    val acctCodes = setOf(ChartOfAccountsDefaults.INVENTORY, ChartOfAccountsDefaults.EQUITY)
                    val accts = base.readAccountsInTx(tx, uid, shopId, acctCodes)

                    val safeLoc = locationName.trim().ifBlank { "Main Warehouse" }.take(80)
                    val safeOpen = maxOf(0L, openingStock)
                    val prodRef = base.shopSubCol(uid, shopId, "products").document(prodId)
                    tx.set(
                        prodRef,
                        mapOf(
                            "shopId" to shopId,
                            "name" to name.trim(),
                            "sku" to sku.trim().uppercase(),
                            "barcode" to barcode.trim().take(64),
                            "categoryId" to categoryId.ifBlank { "cat_general" },
                            "categoryName" to categoryName.ifBlank { "General" }.take(80),
                            "brand" to brand.trim().take(80),
                            "unit" to unit.trim().ifBlank { "Pcs" }.take(30),
                            "locationName" to safeLoc,
                            "purchasePricePaisa" to purchasePricePaisa,
                            "salesPricePaisa" to salesPricePaisa,
                            "costPricePaisa" to purchasePricePaisa,
                            "openingStock" to safeOpen,
                            "minStock" to maxOf(0L, minStock),
                            "currentStock" to safeOpen,
                            "status" to if (active) "ACTIVE" else "INACTIVE",
                            "locationStocks" to mapOf(safeLoc to safeOpen),
                            "lastUpdatedBy" to base.currentActorName(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    if (openingStock > 0L) {
                        val openingVal = InventoryEngine.computeValuationPaisa(openingStock, purchasePricePaisa)
                        val movId = "mov_open_${prodId}"
                        tx.set(
                            base.shopSubCol(uid, shopId, "stock_movements").document(movId),
                            mapOf(
                                "shopId" to shopId,
                                "productId" to prodId,
                                "productName" to name.trim(),
                                "movementType" to "OPENING",
                                "quantityDelta" to openingStock,
                                "balanceAfter" to openingStock,
                                "unitCostPaisa" to purchasePricePaisa,
                                "totalValuePaisa" to openingVal,
                                "locationFrom" to "Opening",
                                "locationTo" to locationName.ifBlank { "Main Warehouse" },
                                "referenceType" to "OPENING",
                                "referenceId" to prodId,
                                "note" to "Opening stock on product creation",
                                "dateEpochMs" to now,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        if (openingVal > 0L) {
                            val je = AccountingEngine.validateBalanced(
                                listOf(
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = openingVal),
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.EQUITY, "Owner's Equity", creditPaisa = openingVal)
                                )
                            )
                            base.writeJournalAndUpdateAccountsInTx(
                                tx, uid, shopId, accts, je,
                                entryDocId = "je_open_$prodId",
                                entryNumber = "JE-${now.toString().takeLast(5)}",
                                referenceType = "OPENING_STOCK",
                                referenceId = prodId,
                                description = "Opening stock for ${name.trim()} ($openingStock units)",
                                dateEpochMs = now,
                                idempotencyKey = "open_$prodId"
                            )
                        }
                    }

                    base.writeAuditLogInTx(tx, uid, shopId, role, "CREATE_PRODUCT", "INVENTORY", prodId, "Created product ${name.trim()} ($sku)")
                }.await()
            } else {
                val safeLoc = locationName.trim().ifBlank { "Main Warehouse" }.take(80)
                val prodRef = base.shopSubCol(uid, shopId, "products").document(existingId)
                base.db.runTransaction { tx ->
                    val snap = tx.get(prodRef)
                    val curStock = snap.getLong("currentStock") ?: 0L
                    val prevLoc = snap.getString("locationName") ?: "Main Warehouse"
                    val locStocks = extractLocationStocks(snap, prevLoc, curStock)
                    if (locStocks.size <= 1 && prevLoc != safeLoc) {
                        locStocks.clear()
                        locStocks[safeLoc] = curStock
                    } else if (!locStocks.containsKey(safeLoc)) {
                        locStocks[safeLoc] = 0L
                    }
                    tx.update(
                        prodRef,
                        mapOf(
                            "name" to name.trim(),
                            "sku" to sku.trim().uppercase(),
                            "barcode" to barcode.trim().take(64),
                            "categoryId" to categoryId.ifBlank { "cat_general" },
                            "categoryName" to categoryName.ifBlank { "General" }.take(80),
                            "brand" to brand.trim().take(80),
                            "unit" to unit.trim().ifBlank { "Pcs" }.take(30),
                            "locationName" to safeLoc,
                            "locationStocks" to locStocks,
                            "purchasePricePaisa" to purchasePricePaisa,
                            "salesPricePaisa" to salesPricePaisa,
                            "minStock" to maxOf(0L, minStock),
                            "status" to if (active) "ACTIVE" else "INACTIVE",
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Performs Stock Adjustment (In / Out) or Stock Transfer between Locations atomically
     * with immutable StockMovement ledger, Accounting adjustment entry, and Audit log.
     */
    suspend fun adjustOrTransferStock(
        shop: Shop,
        role: UserRole,
        product: Product,
        mode: String, // "IN", "OUT", "TRANSFER"
        quantity: Long,
        unitCostPaisa: Long,
        targetLocation: String,
        note: String,
        fromLocation: String = product.locationName
    ): Result<Unit> {
        val path = "shops/${shop.id}/products/${product.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_INVENTORY, shop.rolePermissions)
            require(quantity > 0L) { "Quantity must be greater than zero." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val prodRef = base.shopSubCol(uid, shop.id, "products").document(product.id)
                val prodSnap = tx.get(prodRef)
                val curStock = prodSnap.getLong("currentStock") ?: 0L
                val curCost = prodSnap.getLong("costPricePaisa") ?: product.costPricePaisa
                val curLoc = prodSnap.getString("locationName") ?: product.locationName
                val locStocks = extractLocationStocks(prodSnap, curLoc, curStock)

                val acctCodes = setOf(ChartOfAccountsDefaults.INVENTORY, ChartOfAccountsDefaults.INVENTORY_ADJ)
                val accts = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(14)}"

                when (mode) {
                    "IN" -> {
                        val destLoc = targetLocation.trim().ifBlank { curLoc }.take(80)
                        val effectiveCost = if (unitCostPaisa > 0L) unitCostPaisa else curCost
                        val res = InventoryEngine.applyStockIn(curStock, curCost, quantity, effectiveCost)
                        locStocks[destLoc] = (locStocks[destLoc] ?: 0L) + quantity
                        tx.update(
                            prodRef,
                            mapOf(
                                "currentStock" to res.newQuantity,
                                "costPricePaisa" to res.newUnitCostPaisa,
                                "locationStocks" to locStocks,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            base.shopSubCol(uid, shop.id, "stock_movements").document(movId),
                            mapOf(
                                "shopId" to shop.id,
                                "productId" to product.id,
                                "productName" to product.name,
                                "movementType" to "ADJUSTMENT_IN",
                                "quantityDelta" to quantity,
                                "balanceAfter" to res.newQuantity,
                                "unitCostPaisa" to effectiveCost,
                                "totalValuePaisa" to res.movementValuePaisa,
                                "locationFrom" to "Adjustment",
                                "locationTo" to destLoc,
                                "referenceType" to "ADJUSTMENT",
                                "referenceId" to movId,
                                "note" to note.ifBlank { "Manual stock-in at $destLoc" }.take(250),
                                "dateEpochMs" to now,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        if (res.movementValuePaisa > 0L) {
                            val je = AccountingEngine.buildStockAdjustmentJournal(res.movementValuePaisa, increase = true)
                            base.writeJournalAndUpdateAccountsInTx(
                                tx, uid, shop.id, accts, je,
                                entryDocId = "je_$movId",
                                entryNumber = "JE-${now.toString().takeLast(5)}",
                                referenceType = "STOCK_ADJUSTMENT",
                                referenceId = movId,
                                description = "Stock adjustment (+) ${product.name} x$quantity [$destLoc]",
                                dateEpochMs = now,
                                idempotencyKey = "adj_$movId"
                            )
                        }
                    }
                    "OUT" -> {
                        val srcLoc = fromLocation.trim().ifBlank { curLoc }.take(80)
                        val srcAvailable = locStocks[srcLoc] ?: 0L
                        val allowNegOverride = shop.allowNegativeStock &&
                            PermissionGuard.hasPermission(role, Permission.OVERRIDE_NEGATIVE_STOCK, shop.rolePermissions)
                        if (!allowNegOverride && srcAvailable < quantity) {
                            throw IllegalStateException("Insufficient stock at $srcLoc (available: $srcAvailable, requested: $quantity).")
                        }
                        val res = InventoryEngine.applyStockOut(curStock, curCost, quantity, shop.allowNegativeStock, role, shop.rolePermissions)
                        locStocks[srcLoc] = srcAvailable - quantity
                        tx.update(
                            prodRef,
                            mapOf(
                                "currentStock" to res.newQuantity,
                                "locationStocks" to locStocks,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            base.shopSubCol(uid, shop.id, "stock_movements").document(movId),
                            mapOf(
                                "shopId" to shop.id,
                                "productId" to product.id,
                                "productName" to product.name,
                                "movementType" to "ADJUSTMENT_OUT",
                                "quantityDelta" to -quantity,
                                "balanceAfter" to res.newQuantity,
                                "unitCostPaisa" to curCost,
                                "totalValuePaisa" to res.movementValuePaisa,
                                "locationFrom" to srcLoc,
                                "locationTo" to "Write-off",
                                "referenceType" to "ADJUSTMENT",
                                "referenceId" to movId,
                                "note" to note.ifBlank { "Manual stock-out from $srcLoc" }.take(250),
                                "dateEpochMs" to now,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        if (res.movementValuePaisa > 0L) {
                            val je = AccountingEngine.buildStockAdjustmentJournal(res.movementValuePaisa, increase = false)
                            base.writeJournalAndUpdateAccountsInTx(
                                tx, uid, shop.id, accts, je,
                                entryDocId = "je_$movId",
                                entryNumber = "JE-${now.toString().takeLast(5)}",
                                referenceType = "STOCK_ADJUSTMENT",
                                referenceId = movId,
                                description = "Stock adjustment (-) ${product.name} x$quantity [$srcLoc]",
                                dateEpochMs = now,
                                idempotencyKey = "adj_$movId"
                            )
                        }
                    }
                    "TRANSFER" -> {
                        val srcLoc = fromLocation.trim().ifBlank { curLoc }.take(80)
                        val destLoc = targetLocation.trim().ifBlank { "Warehouse A" }.take(80)
                        require(destLoc != srcLoc) { "Destination location must differ from source location." }
                        val srcAvailable = locStocks[srcLoc] ?: 0L
                        val allowNegOverride = shop.allowNegativeStock &&
                            PermissionGuard.hasPermission(role, Permission.OVERRIDE_NEGATIVE_STOCK, shop.rolePermissions)
                        if (!allowNegOverride && srcAvailable < quantity) {
                            throw IllegalStateException("Insufficient stock at $srcLoc (available: $srcAvailable, requested: $quantity).")
                        }
                        locStocks[srcLoc] = srcAvailable - quantity
                        locStocks[destLoc] = (locStocks[destLoc] ?: 0L) + quantity
                        val primaryLoc = if ((locStocks[curLoc] ?: 0L) <= 0L) destLoc else curLoc
                        val valPaisa = InventoryEngine.computeValuationPaisa(quantity, curCost)
                        tx.update(
                            prodRef,
                            mapOf(
                                "locationName" to primaryLoc,
                                "locationStocks" to locStocks,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            base.shopSubCol(uid, shop.id, "stock_movements").document(movId),
                            mapOf(
                                "shopId" to shop.id,
                                "productId" to product.id,
                                "productName" to product.name,
                                "movementType" to "TRANSFER_IN",
                                "quantityDelta" to quantity,
                                "balanceAfter" to curStock,
                                "unitCostPaisa" to curCost,
                                "totalValuePaisa" to valPaisa,
                                "locationFrom" to srcLoc,
                                "locationTo" to destLoc,
                                "referenceType" to "TRANSFER",
                                "referenceId" to movId,
                                "note" to note.ifBlank { "Transferred $quantity from $srcLoc to $destLoc" }.take(250),
                                "dateEpochMs" to now,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                base.writeAuditLogInTx(tx, uid, shop.id, role, "STOCK_$mode", "INVENTORY", product.id, "$mode $quantity x ${product.name}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SALES MODULE (POS + FULL SALES ORDER LIFECYCLE) ---

    data class CartLineInput(
        val productId: String,
        val productName: String,
        val quantity: Long,
        val unitPricePaisa: Long,
        val discountPaisa: Long = 0L
    )

    /**
     * Completes a Quick POS Sale or creates a Draft/Confirmed Sales Order atomically.
     * - POS mode: deducts stock, posts COGS, posts revenue + VAT + cash/bank/MFS/AR, updates customer due.
     * - ORDER mode: creates DRAFT Sales Order WITHOUT deducting stock or posting accounting yet!
     */
    suspend fun createSale(
        shop: Shop,
        role: UserRole,
        saleMode: String, // "POS" or "ORDER"
        customerId: String,
        customerName: String,
        lines: List<CartLineInput>,
        applyVat: Boolean,
        cashPaidPaisa: Long,
        bankPaidPaisa: Long,
        mfsPaidPaisa: Long,
        note: String,
        locationName: String = shop.effectiveLocations().firstOrNull() ?: "Main Warehouse",
        customPayments: List<Pair<String, Long>> = emptyList(),
        referenceNumber: String = "",
        idempotencyKey: String = "sale_${UUID.randomUUID().toString().replace("-", "").take(14)}"
    ): Result<String> {
        val path = "shops/${shop.id}/sales"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SALES, shop.rolePermissions)
            require(lines.isNotEmpty()) { "Add at least one product to the sale." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            val safeLoc = locationName.trim().ifBlank { "Main Warehouse" }.take(80)
            val saleDocId = idempotencyKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
            val invoiceNo = "${shop.invoicePrefix}-${(now % 100000L).toString().padStart(5, '0')}"

            // Normalize payments: customPayments list or legacy Cash/Bank/MFS split
            val rawPaymentParts: List<Pair<String, Long>> = if (customPayments.isNotEmpty()) {
                customPayments.filter { it.second > 0L }
            } else {
                buildList {
                    if (cashPaidPaisa > 0L) add("CASH" to cashPaidPaisa)
                    if (bankPaidPaisa > 0L) add("BANK" to bankPaidPaisa)
                    if (mfsPaidPaisa > 0L) add("MFS" to mfsPaidPaisa)
                }
            }
            val paymentAccountCodes = rawPaymentParts.map { shop.resolvePaymentMethod(it.first).accountCode }.toSet()

            base.db.runTransaction { tx ->
                // Idempotency check
                val saleRef = base.shopSubCol(uid, shop.id, "sales").document(saleDocId)
                if (tx.get(saleRef).exists()) {
                    return@runTransaction
                }

                // Read all products first
                val productSnaps = lines.associate { line ->
                    line.productId to tx.get(base.shopSubCol(uid, shop.id, "products").document(line.productId))
                }
                val custSnap = if (customerId.isNotBlank() && customerId != "walkin") {
                    tx.get(base.shopSubCol(uid, shop.id, "contacts").document(customerId))
                } else null

                val acctCodes = setOf(
                    ChartOfAccountsDefaults.CASH,
                    ChartOfAccountsDefaults.BANK,
                    ChartOfAccountsDefaults.MFS,
                    ChartOfAccountsDefaults.AR,
                    ChartOfAccountsDefaults.SALES_REVENUE,
                    ChartOfAccountsDefaults.OUTPUT_VAT,
                    ChartOfAccountsDefaults.COGS,
                    ChartOfAccountsDefaults.INVENTORY
                ) + paymentAccountCodes
                val accts = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                // Compute totals with decimal-safe arithmetic
                var subtotalPaisa = 0L
                var discountPaisa = 0L
                var cogsPaisa = 0L
                val builtLines = mutableListOf<SaleLine>()
                val stockUpdates = mutableListOf<Triple<String, Pair<InventoryEngine.StockUpdateResult, Map<String, Long>>, SaleLine>>()

                for (input in lines) {
                    val pSnap = productSnaps[input.productId]
                        ?: throw IllegalStateException("Product ${input.productName} not found.")
                    val curStock = pSnap.getLong("currentStock") ?: 0L
                    val unitCost = pSnap.getLong("costPricePaisa") ?: 0L
                    val curProdLoc = pSnap.getString("locationName") ?: "Main Warehouse"
                    val locStocks = extractLocationStocks(pSnap, curProdLoc, curStock)
                    val lineSub = MoneyUtils.computeLineSubtotalPaisa(input.quantity, input.unitPricePaisa)
                    val safeDiscount = input.discountPaisa.coerceIn(0L, lineSub)
                    val lineNet = lineSub - safeDiscount

                    subtotalPaisa += lineSub
                    discountPaisa += safeDiscount

                    val saleLine = SaleLine(
                        productId = input.productId,
                        productName = input.productName,
                        quantity = input.quantity,
                        deliveredQty = if (saleMode == "POS") input.quantity else 0L,
                        unitPricePaisa = input.unitPricePaisa,
                        discountPaisa = safeDiscount,
                        unitCostPaisa = unitCost,
                        lineTotalPaisa = lineNet
                    )
                    builtLines.add(saleLine)

                    if (saleMode == "POS") {
                        val locAvail = locStocks[safeLoc] ?: 0L
                        val allowNegOverride = shop.allowNegativeStock &&
                            PermissionGuard.hasPermission(role, Permission.OVERRIDE_NEGATIVE_STOCK, shop.rolePermissions)
                        if (!allowNegOverride && locAvail < input.quantity) {
                            throw IllegalStateException("Insufficient stock for ${input.productName} at $safeLoc (available: $locAvail, requested: ${input.quantity}).")
                        }
                        val stockRes = InventoryEngine.applyStockOut(
                            currentStock = curStock,
                            currentCostPaisa = unitCost,
                            outgoingQty = input.quantity,
                            allowNegativeStock = shop.allowNegativeStock,
                            actorRole = role,
                            rolePermissions = shop.rolePermissions
                        )
                        locStocks[safeLoc] = locAvail - input.quantity
                        cogsPaisa += stockRes.movementValuePaisa
                        stockUpdates.add(Triple(input.productId, stockRes to locStocks.toMap(), saleLine))
                    }
                }

                val netSalesPaisa = subtotalPaisa - discountPaisa
                val vatPaisa = if (applyVat) MoneyUtils.computeVatPaisa(netSalesPaisa, shop.defaultVatRateBps) else 0L
                val totalPaisa = netSalesPaisa + vatPaisa

                val totalPaidInput = rawPaymentParts.sumOf { it.second }
                val effectivePaid = if (saleMode == "POS") totalPaidInput.coerceIn(0L, totalPaisa) else 0L
                val duePaisa = if (saleMode == "POS") totalPaisa - effectivePaid else totalPaisa

                // Cap excess tendered change from the first payment entry
                val adjustedParts = mutableListOf<Pair<String, Long>>()
                if (saleMode == "POS" && effectivePaid > 0L) {
                    var remainingToAllocate = effectivePaid
                    for ((code, amt) in rawPaymentParts) {
                        if (remainingToAllocate <= 0L) break
                        val alloc = minOf(amt, remainingToAllocate)
                        if (alloc > 0L) {
                            adjustedParts.add(code to alloc)
                            remainingToAllocate -= alloc
                        }
                    }
                }

                val methodLabel = when {
                    saleMode == "ORDER" || effectivePaid == 0L -> PaymentMethod.CREDIT.name
                    adjustedParts.size > 1 || (effectivePaid > 0L && duePaisa > 0L) -> PaymentMethod.SPLIT.name
                    adjustedParts.size == 1 -> adjustedParts.first().first.take(40)
                    else -> PaymentMethod.CASH.name
                }

                val defaultRefPrefix = if (saleMode == "POS") "POS-REF" else "SO-REF"
                val safeRef = referenceNumber.trim()
                    .ifBlank { "$defaultRefPrefix-${(now % 100000L).toString().padStart(5, '0')}" }
                    .take(60)

                // Write Sale document
                tx.set(
                    saleRef,
                    mapOf(
                        "shopId" to shop.id,
                        "invoiceNumber" to invoiceNo,
                        "saleMode" to saleMode,
                        "status" to if (saleMode == "POS") SaleStatus.INVOICED.name else SaleStatus.DRAFT.name,
                        "customerId" to customerId.ifBlank { "walkin" },
                        "customerName" to customerName.ifBlank { "Walk-in Customer" }.take(120),
                        "dateEpochMs" to now,
                        "lines" to builtLines.map { it.toMap() },
                        "subtotalPaisa" to subtotalPaisa,
                        "discountPaisa" to discountPaisa,
                        "vatPaisa" to vatPaisa,
                        "totalPaisa" to totalPaisa,
                        "paidPaisa" to effectivePaid,
                        "duePaisa" to duePaisa,
                        "cogsPaisa" to if (saleMode == "POS") cogsPaisa else 0L,
                        "paymentMethod" to methodLabel,
                        "locationName" to safeLoc,
                        "referenceNumber" to safeRef,
                        "delivered" to (saleMode == "POS"),
                        "invoiced" to (saleMode == "POS"),
                        "idempotencyKey" to idempotencyKey,
                        "note" to note.trim().take(300),
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (saleMode == "POS") {
                    // Deduct stock + create stock ledger entries
                    for ((idx, triple) in stockUpdates.withIndex()) {
                        val (prodId, resAndMap, sLine) = triple
                        val (stockRes, updatedLocMap) = resAndMap
                        val prodRef = base.shopSubCol(uid, shop.id, "products").document(prodId)
                        tx.update(
                            prodRef,
                            mapOf(
                                "currentStock" to stockRes.newQuantity,
                                "locationStocks" to updatedLocMap,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val movId = "mov_${saleDocId}_$idx"
                        tx.set(
                            base.shopSubCol(uid, shop.id, "stock_movements").document(movId),
                            mapOf(
                                "shopId" to shop.id,
                                "productId" to prodId,
                                "productName" to sLine.productName,
                                "movementType" to "SALE_OUT",
                                "quantityDelta" to -sLine.quantity,
                                "balanceAfter" to stockRes.newQuantity,
                                "unitCostPaisa" to stockRes.newUnitCostPaisa,
                                "totalValuePaisa" to stockRes.movementValuePaisa,
                                "locationFrom" to safeLoc,
                                "locationTo" to "Customer",
                                "referenceType" to "POS_SALE",
                                "referenceId" to saleDocId,
                                "note" to "POS $invoiceNo ($safeLoc)",
                                "dateEpochMs" to now,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    // Update Customer Due if credit/partial
                    if (duePaisa > 0L && custSnap != null && custSnap.exists()) {
                        val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                        tx.update(
                            custSnap.reference,
                            mapOf(
                                "currentDuePaisa" to (oldDue + duePaisa),
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    // Record Payments & build debit map by ledger account code
                    val debitByAcct = linkedMapOf<String, Long>()
                    adjustedParts.forEachIndexed { idx, (methodCode, amount) ->
                        val resolved = shop.resolvePaymentMethod(methodCode)
                        debitByAcct[resolved.accountCode] = (debitByAcct[resolved.accountCode] ?: 0L) + amount
                        val payId = "pay_${saleDocId}_$idx"
                        tx.set(
                            base.shopSubCol(uid, shop.id, "payments").document(payId),
                            mapOf(
                                "shopId" to shop.id,
                                "paymentNumber" to "RCV-${(now % 100000L).toString().padStart(5, '0')}",
                                "direction" to "CUSTOMER_RECEIPT",
                                "contactId" to customerId.ifBlank { "walkin" },
                                "contactName" to customerName.ifBlank { "Walk-in Customer" }.take(120),
                                "referenceId" to saleDocId,
                                "referenceNumber" to invoiceNo,
                                "fromAccountCode" to ChartOfAccountsDefaults.AR,
                                "toAccountCode" to resolved.accountCode,
                                "method" to resolved.code.take(40),
                                "amountPaisa" to amount,
                                "dateEpochMs" to now,
                                "note" to "POS Payment (${resolved.label}) for $invoiceNo",
                                "idempotencyKey" to payId,
                                "lastUpdatedBy" to base.currentActorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    // Balanced Double-Entry Journal (Sales Revenue + VAT + Payment/AR + COGS/Inventory)
                    val je = AccountingEngine.buildSaleInvoiceJournal(
                        netSalesPaisa = netSalesPaisa,
                        vatPaisa = vatPaisa,
                        cashPaidPaisa = 0L,
                        bankPaidPaisa = 0L,
                        mfsPaidPaisa = 0L,
                        duePaisa = duePaisa,
                        cogsPaisa = cogsPaisa,
                        includeCogs = true,
                        customPaymentDebits = debitByAcct
                    )
                    base.writeJournalAndUpdateAccountsInTx(
                        tx, uid, shop.id, accts, je,
                        entryDocId = "je_$saleDocId",
                        entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                        referenceType = "POS_SALE",
                        referenceId = saleDocId,
                        description = "Quick POS $invoiceNo ($safeRef) [$safeLoc] — ${customerName.ifBlank { "Walk-in" }}",
                        dateEpochMs = now,
                        idempotencyKey = "je_$saleDocId"
                    )
                }

                base.writeAuditLogInTx(
                    tx, uid, shop.id, role,
                    action = if (saleMode == "POS") "COMPLETE_POS_SALE" else "CREATE_SALES_ORDER",
                    module = "SALES",
                    entityId = saleDocId,
                    summary = "${if (saleMode == "POS") "Quick POS" else "Sales Order"} $invoiceNo ($safeRef) [$safeLoc] (${MoneyUtils.formatBdt(totalPaisa)})"
                )
            }.await()

            Result.success(invoiceNo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Advances a Sales Order through Confirm -> Deliver (deducts stock + COGS) -> Invoice (posts AR + Revenue + VAT).
     * Guarantees COGS is NEVER recognized twice!
     */
    suspend fun advanceSalesOrder(
        shop: Shop,
        role: UserRole,
        saleId: String,
        targetAction: String, // "CONFIRM", "DELIVER", "DELIVER_PARTIAL", "INVOICE", "CANCEL"
        customDeliveryQtys: Map<Int, Long> = emptyMap()
    ): Result<Unit> {
        val path = "shops/${shop.id}/sales/$saleId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SALES, shop.rolePermissions)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val saleRef = base.shopSubCol(uid, shop.id, "sales").document(saleId)
                val saleSnap = tx.get(saleRef)
                val status = saleSnap.getString("status") ?: "DRAFT"
                val invoiceNo = saleSnap.getString("invoiceNumber") ?: saleId
                val delivered = saleSnap.getBoolean("delivered") ?: false
                val invoiced = saleSnap.getBoolean("invoiced") ?: false
                val customerId = saleSnap.getString("customerId") ?: "walkin"
                val customerName = saleSnap.getString("customerName") ?: "Walk-in Customer"
                val subtotal = saleSnap.getLong("subtotalPaisa") ?: 0L
                val discount = saleSnap.getLong("discountPaisa") ?: 0L
                val vat = saleSnap.getLong("vatPaisa") ?: 0L
                val total = saleSnap.getLong("totalPaisa") ?: 0L
                val prevCogs = saleSnap.getLong("cogsPaisa") ?: 0L

                @Suppress("UNCHECKED_CAST")
                val rawLines = (saleSnap.get("lines") as? List<Map<String, Any?>>).orEmpty()

                when (targetAction) {
                    "CONFIRM" -> {
                        require(status == SaleStatus.DRAFT.name) { "Only Draft orders can be confirmed." }
                        tx.update(
                            saleRef,
                            mapOf(
                                "status" to SaleStatus.CONFIRMED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "CANCEL" -> {
                        require(!delivered && status != SaleStatus.PARTIAL_DELIVERED.name && !invoiced) {
                            "Cannot cancel after delivery or invoicing; use Sales Return."
                        }
                        tx.update(
                            saleRef,
                            mapOf(
                                "status" to SaleStatus.CANCELLED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "DELIVER", "DELIVER_PARTIAL" -> {
                        require(
                            (status == SaleStatus.CONFIRMED.name || status == SaleStatus.PARTIAL_DELIVERED.name) && !delivered
                        ) { "Order must be Confirmed or Partially Delivered and not yet fully delivered." }
                        val uniqueProductIds = rawLines.mapNotNull { (it["productId"] as? String)?.takeIf { id -> id.isNotBlank() } }.distinct()
                        val prodSnaps = uniqueProductIds.associateWith { pid ->
                            tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                        }
                        val accts = base.readAccountsInTx(
                            tx, uid, shop.id,
                            setOf(ChartOfAccountsDefaults.COGS, ChartOfAccountsDefaults.INVENTORY)
                        )

                        val saleLoc = saleSnap.getString("locationName")?.takeIf { it.isNotBlank() }
                        val allowNegOverride = shop.allowNegativeStock &&
                            PermissionGuard.hasPermission(role, Permission.OVERRIDE_NEGATIVE_STOCK, shop.rolePermissions)

                        // Track mutable stock state per product in case the same SKU appears on multiple lines
                        val prodStockState = mutableMapOf<String, Pair<Long, MutableMap<String, Long>>>()
                        val prodMeta = mutableMapOf<String, Pair<Long, String>>()
                        for ((pid, pSnap) in prodSnaps) {
                            val curStock = pSnap.getLong("currentStock") ?: 0L
                            val unitCost = pSnap.getLong("costPricePaisa") ?: 0L
                            val prodLoc = pSnap.getString("locationName") ?: "Main Warehouse"
                            prodStockState[pid] = curStock to extractLocationStocks(pSnap, prodLoc, curStock)
                            prodMeta[pid] = unitCost to prodLoc
                        }

                        var deliveryCogs = 0L
                        var totalDeliverNow = 0L
                        var allDelivered = true
                        val updatedLines = mutableListOf<Map<String, Any>>()
                        val movementPayloads = mutableListOf<Pair<String, MutableMap<String, Any>>>()

                        rawLines.forEachIndexed { idx, line ->
                            val pid = line["productId"] as? String ?: ""
                            val pname = line["productName"] as? String ?: "Item"
                            val qty = (line["quantity"] as? Number)?.toLong() ?: 0L
                            val prevDelivered = (line["deliveredQty"] as? Number)?.toLong() ?: 0L
                            val unitPrice = (line["unitPricePaisa"] as? Number)?.toLong() ?: 0L
                            val lineDiscount = (line["discountPaisa"] as? Number)?.toLong() ?: 0L
                            val lineUnitCost = (line["unitCostPaisa"] as? Number)?.toLong() ?: 0L
                            val lineTotal = (line["lineTotalPaisa"] as? Number)?.toLong() ?: 0L
                            val remaining = maxOf(0L, qty - prevDelivered)

                            val deliverNow = when {
                                remaining == 0L -> 0L
                                targetAction == "DELIVER_PARTIAL" -> (customDeliveryQtys[idx] ?: 0L).coerceIn(0L, remaining)
                                else -> remaining
                            }
                            val newDelivered = prevDelivered + deliverNow
                            if (newDelivered < qty) allDelivered = false
                            totalDeliverNow += deliverNow

                            updatedLines.add(
                                mapOf(
                                    "productId" to pid,
                                    "productName" to pname,
                                    "quantity" to qty,
                                    "deliveredQty" to newDelivered,
                                    "unitPricePaisa" to unitPrice,
                                    "discountPaisa" to lineDiscount,
                                    "unitCostPaisa" to lineUnitCost,
                                    "lineTotalPaisa" to lineTotal
                                )
                            )

                            if (deliverNow > 0L) {
                                val state = prodStockState[pid]
                                    ?: throw IllegalStateException("Product $pname not found.")
                                val (unitCost, prodLoc) = prodMeta[pid] ?: (lineUnitCost to "Main Warehouse")
                                val (curStock, locStocks) = state
                                val loc = saleLoc ?: prodLoc
                                val locAvail = locStocks[loc] ?: 0L
                                if (!allowNegOverride && locAvail < deliverNow) {
                                    throw IllegalStateException("Insufficient stock for $pname at $loc (available: $locAvail, requested: $deliverNow).")
                                }
                                val stockRes = InventoryEngine.applyStockOut(curStock, unitCost, deliverNow, shop.allowNegativeStock, role, shop.rolePermissions)
                                locStocks[loc] = locAvail - deliverNow
                                prodStockState[pid] = stockRes.newQuantity to locStocks
                                deliveryCogs += stockRes.movementValuePaisa

                                val movId = "mov_del_${saleId}_${now}_$idx"
                                movementPayloads.add(
                                    movId to mutableMapOf<String, Any>(
                                        "shopId" to shop.id,
                                        "productId" to pid,
                                        "productName" to pname,
                                        "movementType" to "SALE_OUT",
                                        "quantityDelta" to -deliverNow,
                                        "balanceAfter" to stockRes.newQuantity,
                                        "unitCostPaisa" to unitCost,
                                        "totalValuePaisa" to stockRes.movementValuePaisa,
                                        "locationFrom" to loc,
                                        "locationTo" to "Customer",
                                        "referenceType" to "SALES_DELIVERY",
                                        "referenceId" to saleId,
                                        "note" to "Delivery for $invoiceNo ($loc)",
                                        "dateEpochMs" to now,
                                        "lastUpdatedBy" to base.currentActorName(),
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        require(totalDeliverNow > 0L) { "Select at least 1 unit to deliver." }

                        val deliveryLabel = if (allDelivered) "Delivery" else "Partial Delivery"
                        for ((_, payload) in movementPayloads) {
                            val loc = payload["locationFrom"] as? String ?: "Main Warehouse"
                            payload["note"] = "$deliveryLabel for $invoiceNo ($loc)"
                        }

                        // Commit all product updates & movement ledger records
                        for ((pid, pSnap) in prodSnaps) {
                            val (newQty, locStocks) = prodStockState[pid] ?: continue
                            if (newQty != (pSnap.getLong("currentStock") ?: 0L)) {
                                tx.update(
                                    pSnap.reference,
                                    mapOf(
                                        "currentStock" to newQty,
                                        "locationStocks" to locStocks,
                                        "lastUpdatedBy" to base.currentActorName(),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                        for ((movId, payload) in movementPayloads) {
                            tx.set(base.shopSubCol(uid, shop.id, "stock_movements").document(movId), payload)
                        }

                        if (deliveryCogs > 0L) {
                            val je = AccountingEngine.buildDeliveryCogsJournal(deliveryCogs)
                            val jeId = "je_del_${saleId}_${now}"
                            base.writeJournalAndUpdateAccountsInTx(
                                tx, uid, shop.id, accts, je,
                                entryDocId = jeId,
                                entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                                referenceType = "SALES_DELIVERY",
                                referenceId = saleId,
                                description = "COGS on $deliveryLabel $invoiceNo",
                                dateEpochMs = now,
                                idempotencyKey = jeId
                            )
                        }
                        tx.update(
                            saleRef,
                            mapOf(
                                "lines" to updatedLines,
                                "status" to if (allDelivered) SaleStatus.DELIVERED.name else SaleStatus.PARTIAL_DELIVERED.name,
                                "delivered" to allDelivered,
                                "cogsPaisa" to (prevCogs + deliveryCogs),
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "INVOICE" -> {
                        require(delivered && !invoiced) { "Deliver products first before posting invoice (prevents duplicate invoice)." }
                        val custSnap = if (customerId.isNotBlank() && customerId != "walkin") {
                            tx.get(base.shopSubCol(uid, shop.id, "contacts").document(customerId))
                        } else null
                        val accts = base.readAccountsInTx(
                            tx, uid, shop.id,
                            setOf(ChartOfAccountsDefaults.AR, ChartOfAccountsDefaults.SALES_REVENUE, ChartOfAccountsDefaults.OUTPUT_VAT)
                        )
                        // Note: includeCogs = false because COGS was already recognized at delivery!
                        val je = AccountingEngine.buildSaleInvoiceJournal(
                            netSalesPaisa = subtotal - discount,
                            vatPaisa = vat,
                            cashPaidPaisa = 0L,
                            bankPaidPaisa = 0L,
                            mfsPaidPaisa = 0L,
                            duePaisa = total,
                            cogsPaisa = 0L,
                            includeCogs = false
                        )
                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = "je_inv_$saleId",
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "SALES_INVOICE",
                            referenceId = saleId,
                            description = "Credit Invoice $invoiceNo — $customerName",
                            dateEpochMs = now,
                            idempotencyKey = "je_inv_$saleId"
                        )
                        if (custSnap != null && custSnap.exists()) {
                            val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                            tx.update(
                                custSnap.reference,
                                mapOf(
                                    "currentDuePaisa" to (oldDue + total),
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        tx.update(
                            saleRef,
                            mapOf(
                                "status" to SaleStatus.INVOICED.name,
                                "invoiced" to true,
                                "duePaisa" to total,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                base.writeAuditLogInTx(tx, uid, shop.id, role, "SALE_$targetAction", "SALES", saleId, "$targetAction on $invoiceNo")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Processes a Sales Return: restores inventory stock, writes SALE_RETURN_IN movement,
     * reduces customer due / refunds cash, and posts balanced reversal journal!
     */
    suspend fun returnSale(
        shop: Shop,
        role: UserRole,
        saleId: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/sales/$saleId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SALES, shop.rolePermissions)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val saleRef = base.shopSubCol(uid, shop.id, "sales").document(saleId)
                val saleSnap = tx.get(saleRef)
                val status = saleSnap.getString("status") ?: ""
                require(
                    status == SaleStatus.INVOICED.name ||
                        status == SaleStatus.DELIVERED.name ||
                        status == SaleStatus.PARTIAL_DELIVERED.name
                ) {
                    "Only delivered/invoiced sales can be returned."
                }
                val deliveredFlag = saleSnap.getBoolean("delivered") ?: (status == SaleStatus.INVOICED.name || status == SaleStatus.DELIVERED.name)
                val invoiceNo = saleSnap.getString("invoiceNumber") ?: saleId
                val customerId = saleSnap.getString("customerId") ?: "walkin"
                val subtotal = saleSnap.getLong("subtotalPaisa") ?: 0L
                val discount = saleSnap.getLong("discountPaisa") ?: 0L
                val vat = saleSnap.getLong("vatPaisa") ?: 0L
                val paid = saleSnap.getLong("paidPaisa") ?: 0L
                val due = saleSnap.getLong("duePaisa") ?: 0L
                val cogs = saleSnap.getLong("cogsPaisa") ?: 0L
                val rawMethod = saleSnap.getString("paymentMethod") ?: "CASH"
                val refundAcct = shop.resolvePaymentMethod(rawMethod).accountCode
                val saleLoc = saleSnap.getString("locationName")?.takeIf { it.isNotBlank() }

                @Suppress("UNCHECKED_CAST")
                val rawLines = (saleSnap.get("lines") as? List<Map<String, Any?>>).orEmpty()
                val uniqueProductIds = rawLines.mapNotNull { (it["productId"] as? String)?.takeIf { id -> id.isNotBlank() } }.distinct()
                val prodSnaps = uniqueProductIds.associateWith { pid ->
                    tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                }
                val custSnap = if (customerId.isNotBlank() && customerId != "walkin") {
                    tx.get(base.shopSubCol(uid, shop.id, "contacts").document(customerId))
                } else null
                val accts = base.readAccountsInTx(
                    tx, uid, shop.id,
                    setOf(
                        ChartOfAccountsDefaults.SALES_RETURNS,
                        ChartOfAccountsDefaults.OUTPUT_VAT,
                        refundAcct,
                        ChartOfAccountsDefaults.AR,
                        ChartOfAccountsDefaults.INVENTORY,
                        ChartOfAccountsDefaults.COGS
                    )
                )

                // Track mutable product state so multiple lines referencing the same SKU accumulate cleanly
                val prodState = mutableMapOf<String, Triple<Long, Long, MutableMap<String, Long>>>()
                val prodPrimaryLoc = mutableMapOf<String, String>()
                val dirtyProdIds = mutableSetOf<String>()
                for ((pid, pSnap) in prodSnaps) {
                    if (pSnap.exists()) {
                        val curStock = pSnap.getLong("currentStock") ?: 0L
                        val curCost = pSnap.getLong("costPricePaisa") ?: 0L
                        val prodLoc = pSnap.getString("locationName") ?: "Main Warehouse"
                        prodState[pid] = Triple(curStock, curCost, extractLocationStocks(pSnap, prodLoc, curStock))
                        prodPrimaryLoc[pid] = prodLoc
                    }
                }
                val movementPayloads = mutableListOf<Pair<String, Map<String, Any>>>()

                // Restore physical stock into sale's location (only delivered units)
                rawLines.forEachIndexed { idx, line ->
                    val pid = line["productId"] as? String ?: return@forEachIndexed
                    val pname = line["productName"] as? String ?: "Item"
                    val orderedQty = (line["quantity"] as? Number)?.toLong() ?: 0L
                    val rawDelivered = (line["deliveredQty"] as? Number)?.toLong() ?: 0L
                    val qty = if (rawDelivered > 0L) rawDelivered else if (deliveredFlag) orderedQty else 0L
                    if (qty <= 0L) return@forEachIndexed
                    val lineCost = (line["unitCostPaisa"] as? Number)?.toLong() ?: 0L
                    val st = prodState[pid] ?: return@forEachIndexed
                    val (curStock, curCost, locStocks) = st
                    val prodLoc = prodPrimaryLoc[pid] ?: "Main Warehouse"
                    val loc = saleLoc ?: prodLoc

                    val stockRes = InventoryEngine.applyStockIn(curStock, curCost, qty, if (lineCost > 0L) lineCost else curCost)
                    locStocks[loc] = (locStocks[loc] ?: 0L) + qty
                    prodState[pid] = Triple(stockRes.newQuantity, stockRes.newUnitCostPaisa, locStocks)
                    dirtyProdIds.add(pid)
                    movementPayloads.add(
                        "mov_sret_${saleId}_$idx" to mapOf(
                            "shopId" to shop.id,
                            "productId" to pid,
                            "productName" to pname,
                            "movementType" to "SALE_RETURN_IN",
                            "quantityDelta" to qty,
                            "balanceAfter" to stockRes.newQuantity,
                            "unitCostPaisa" to stockRes.newUnitCostPaisa,
                            "totalValuePaisa" to stockRes.movementValuePaisa,
                            "locationFrom" to "Customer",
                            "locationTo" to loc,
                            "referenceType" to "SALES_RETURN",
                            "referenceId" to saleId,
                            "note" to "Sales return for $invoiceNo ($loc)",
                            "dateEpochMs" to now,
                            "lastUpdatedBy" to base.currentActorName(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                for (pid in dirtyProdIds) {
                    val pSnap = prodSnaps[pid] ?: continue
                    val (newQty, newCost, locStocks) = prodState[pid] ?: continue
                    tx.update(
                        pSnap.reference,
                        mapOf(
                            "currentStock" to newQty,
                            "costPricePaisa" to newCost,
                            "locationStocks" to locStocks,
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                for ((movId, payload) in movementPayloads) {
                    tx.set(base.shopSubCol(uid, shop.id, "stock_movements").document(movId), payload)
                }

                val invoiced = saleSnap.getBoolean("invoiced") ?: (status == SaleStatus.INVOICED.name)
                // Adjust customer receivable only if invoice was posted
                if (invoiced && due > 0L && custSnap != null && custSnap.exists()) {
                    val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                    tx.update(
                        custSnap.reference,
                        mapOf(
                            "currentDuePaisa" to maxOf(0L, oldDue - due),
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Post balanced Sales Return reversal journal
                val je = if (invoiced) {
                    AccountingEngine.buildSalesReturnJournal(
                        netSalesPaisa = subtotal - discount,
                        vatPaisa = vat,
                        refundAccountCode = refundAcct,
                        refundAmountPaisa = paid,
                        arReductionPaisa = due,
                        cogsPaisa = cogs
                    )
                } else if (cogs > 0L) {
                    AccountingEngine.validateBalanced(
                        listOf(
                            AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = cogs),
                            AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.COGS, "Cost of Goods Sold", creditPaisa = cogs)
                        )
                    )
                } else {
                    null
                }
                if (je != null) {
                    base.writeJournalAndUpdateAccountsInTx(
                        tx, uid, shop.id, accts, je,
                        entryDocId = "je_sret_$saleId",
                        entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                        referenceType = "SALES_RETURN",
                        referenceId = saleId,
                        description = "Sales Return reversal for $invoiceNo",
                        dateEpochMs = now,
                        idempotencyKey = "je_sret_$saleId"
                    )
                }

                tx.update(
                    saleRef,
                    mapOf(
                        "status" to SaleStatus.RETURNED.name,
                        "duePaisa" to 0L,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "SALES_RETURN", "SALES", saleId, "Returned sale $invoiceNo")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PURCHASE MODULE (PO -> CONFIRM -> RECEIVE -> VENDOR BILL -> RETURN) ---

    data class PurchaseLineInput(
        val productId: String,
        val productName: String,
        val orderedQty: Long,
        val unitPricePaisa: Long
    )

    suspend fun createPurchaseOrder(
        shop: Shop,
        role: UserRole,
        vendorId: String,
        vendorName: String,
        lines: List<PurchaseLineInput>,
        applyVat: Boolean,
        note: String,
        locationName: String = shop.effectiveLocations().firstOrNull() ?: "Main Warehouse"
    ): Result<String> {
        val path = "shops/${shop.id}/purchases"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_PURCHASES, shop.rolePermissions)
            require(vendorId.isNotBlank()) { "Select a vendor." }
            require(lines.isNotEmpty()) { "Add at least one item to the purchase order." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            val safeLoc = locationName.trim().ifBlank { "Main Warehouse" }.take(80)
            val poId = "po_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val poNo = "PO-${(now % 100000L).toString().padStart(5, '0')}"

            val builtLines = lines.map {
                val lineTot = MoneyUtils.computeLineSubtotalPaisa(it.orderedQty, it.unitPricePaisa)
                PurchaseLine(
                    productId = it.productId,
                    productName = it.productName,
                    orderedQty = it.orderedQty,
                    receivedQty = 0L,
                    unitPricePaisa = it.unitPricePaisa,
                    lineTotalPaisa = lineTot
                )
            }
            val subtotal = builtLines.sumOf { it.lineTotalPaisa }
            val vat = if (applyVat) MoneyUtils.computeVatPaisa(subtotal, shop.defaultVatRateBps) else 0L
            val total = subtotal + vat

            base.db.runTransaction { tx ->
                tx.set(
                    base.shopSubCol(uid, shop.id, "purchases").document(poId),
                    mapOf(
                        "shopId" to shop.id,
                        "poNumber" to poNo,
                        "status" to PurchaseStatus.DRAFT.name,
                        "vendorId" to vendorId,
                        "vendorName" to vendorName.take(120),
                        "dateEpochMs" to now,
                        "lines" to builtLines.map { it.toMap() },
                        "subtotalPaisa" to subtotal,
                        "vatPaisa" to vat,
                        "totalPaisa" to total,
                        "paidPaisa" to 0L,
                        "duePaisa" to total,
                        "billed" to false,
                        "idempotencyKey" to poId,
                        "note" to note.trim().take(300),
                        "locationName" to safeLoc,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "CREATE_PO", "PURCHASE", poId, "Created $poNo [$safeLoc] for $vendorName")
            }.await()
            Result.success(poNo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Purchase workflow:
     * - CONFIRM: Does NOT increase stock!
     * - RECEIVE (supports partial or full receipt): Increases stock, recalculates Weighted Average Cost (WAC), debits Inventory / credits Stock Interim!
     * - BILL: Posts Vendor Bill (clears Stock Interim + Input VAT -> Accounts Payable) and updates Vendor Payable balance!
     * - RETURN: Dispatches stock out and reverses Inventory / AP!
     */
    suspend fun processPurchaseAction(
        shop: Shop,
        role: UserRole,
        purchaseId: String,
        action: String, // "CONFIRM", "RECEIVE_PARTIAL", "RECEIVE_ALL", "BILL", "RETURN", "CANCEL"
        customReceiveQtys: Map<Int, Long> = emptyMap()
    ): Result<Unit> {
        val path = "shops/${shop.id}/purchases/$purchaseId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_PURCHASES, shop.rolePermissions)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            val relatedPayIds = if (action == "RETURN") {
                base.findRelatedDocIdsByReferenceIds(uid, shop.id, "payments", listOf(purchaseId))
            } else {
                emptyList()
            }

            base.db.runTransaction { tx ->
                val poRef = base.shopSubCol(uid, shop.id, "purchases").document(purchaseId)
                val poSnap = tx.get(poRef)
                val status = poSnap.getString("status") ?: "DRAFT"
                val poNo = poSnap.getString("poNumber") ?: purchaseId
                val vendorId = poSnap.getString("vendorId") ?: ""
                val vendorName = poSnap.getString("vendorName") ?: ""
                val subtotal = poSnap.getLong("subtotalPaisa") ?: 0L
                val vat = poSnap.getLong("vatPaisa") ?: 0L
                val total = poSnap.getLong("totalPaisa") ?: 0L
                val paidPaisa = poSnap.getLong("paidPaisa") ?: 0L
                val duePaisa = poSnap.getLong("duePaisa") ?: total
                val billed = poSnap.getBoolean("billed") ?: false

                @Suppress("UNCHECKED_CAST")
                val rawLines = (poSnap.get("lines") as? List<Map<String, Any?>>).orEmpty()

                when (action) {
                    "CONFIRM" -> {
                        require(status == PurchaseStatus.DRAFT.name) { "Only Draft POs can be confirmed." }
                        // Business rule: Confirming PO MUST NOT increase stock!
                        tx.update(
                            poRef,
                            mapOf(
                                "status" to PurchaseStatus.CONFIRMED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "CANCEL" -> {
                        require(status == PurchaseStatus.DRAFT.name || status == PurchaseStatus.CONFIRMED.name) {
                            "Cannot cancel after receiving goods."
                        }
                        tx.update(
                            poRef,
                            mapOf(
                                "status" to PurchaseStatus.CANCELLED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "RECEIVE_PARTIAL", "RECEIVE_ALL" -> {
                        require(status == PurchaseStatus.CONFIRMED.name || status == PurchaseStatus.PARTIAL_RECEIVED.name) {
                            "Confirm Purchase Order before receiving goods."
                        }
                        val uniqueProductIds = rawLines.mapNotNull { (it["productId"] as? String)?.takeIf { id -> id.isNotBlank() } }.distinct()
                        val prodSnaps = uniqueProductIds.associateWith { pid ->
                            tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                        }
                        val accts = base.readAccountsInTx(
                            tx, uid, shop.id,
                            setOf(ChartOfAccountsDefaults.INVENTORY, ChartOfAccountsDefaults.STOCK_INTERIM)
                        )

                        // Cache mutable product state in-tx to support multiple lines referencing the same product
                        val prodState = mutableMapOf<String, Triple<Long, Long, MutableMap<String, Long>>>()
                        val prodPurchasePrice = mutableMapOf<String, Long>()
                        val prodPrimaryLoc = mutableMapOf<String, String>()
                        for ((pid, pSnap) in prodSnaps) {
                            if (pSnap.exists()) {
                                val curStock = pSnap.getLong("currentStock") ?: 0L
                                val curCost = pSnap.getLong("costPricePaisa") ?: 0L
                                val prodLoc = pSnap.getString("locationName") ?: "Main Warehouse"
                                prodState[pid] = Triple(curStock, curCost, extractLocationStocks(pSnap, prodLoc, curStock))
                                prodPrimaryLoc[pid] = prodLoc
                            }
                        }

                        var receivedValTotal = 0L
                        var totalReceivedNow = 0L
                        var allFullyReceived = true
                        val updatedLines = mutableListOf<Map<String, Any>>()
                        val movementPayloads = mutableListOf<Pair<String, MutableMap<String, Any>>>()

                        rawLines.forEachIndexed { idx, line ->
                            val pid = line["productId"] as? String ?: ""
                            val pname = line["productName"] as? String ?: "Item"
                            val ordered = (line["orderedQty"] as? Number)?.toLong() ?: 0L
                            val prevRec = (line["receivedQty"] as? Number)?.toLong() ?: 0L
                            val unitPrice = (line["unitPricePaisa"] as? Number)?.toLong() ?: 0L
                            val lineTotal = (line["lineTotalPaisa"] as? Number)?.toLong() ?: 0L
                            val remaining = maxOf(0L, ordered - prevRec)
                            val receiveNow = when {
                                remaining == 0L -> 0L
                                action == "RECEIVE_PARTIAL" -> {
                                    if (customReceiveQtys.isNotEmpty()) (customReceiveQtys[idx] ?: 0L).coerceIn(0L, remaining)
                                    else maxOf(1L, remaining / 2L)
                                }
                                else -> remaining
                            }

                            val newRec = prevRec + receiveNow
                            if (newRec < ordered) allFullyReceived = false
                            totalReceivedNow += receiveNow

                            updatedLines.add(
                                mapOf(
                                    "productId" to pid,
                                    "productName" to pname,
                                    "orderedQty" to ordered,
                                    "receivedQty" to newRec,
                                    "unitPricePaisa" to unitPrice,
                                    "lineTotalPaisa" to lineTotal
                                )
                            )

                            if (receiveNow > 0L) {
                                val state = prodState[pid]
                                if (state != null) {
                                    val (curStock, curCost, locStocks) = state
                                    val prodLoc = prodPrimaryLoc[pid] ?: "Main Warehouse"
                                    val loc = poSnap.getString("locationName")?.takeIf { it.isNotBlank() } ?: prodLoc
                                    val wacRes = InventoryEngine.applyStockIn(curStock, curCost, receiveNow, unitPrice)
                                    locStocks[loc] = (locStocks[loc] ?: 0L) + receiveNow
                                    prodState[pid] = Triple(wacRes.newQuantity, wacRes.newUnitCostPaisa, locStocks)
                                    prodPurchasePrice[pid] = unitPrice
                                    receivedValTotal += wacRes.movementValuePaisa

                                    val movId = "mov_rec_${purchaseId}_${now}_$idx"
                                    movementPayloads.add(
                                        movId to mutableMapOf(
                                            "shopId" to shop.id,
                                            "productId" to pid,
                                            "productName" to pname,
                                            "movementType" to "PURCHASE_IN",
                                            "quantityDelta" to receiveNow,
                                            "balanceAfter" to wacRes.newQuantity,
                                            "unitCostPaisa" to unitPrice,
                                            "totalValuePaisa" to wacRes.movementValuePaisa,
                                            "locationFrom" to vendorName.take(80),
                                            "locationTo" to loc,
                                            "referenceType" to "PURCHASE_RECEIPT",
                                            "referenceId" to purchaseId,
                                            "note" to "Goods Receipt for $poNo ($loc)",
                                            "dateEpochMs" to now,
                                            "lastUpdatedBy" to base.currentActorName(),
                                            "createdAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                }
                            }
                        }

                        require(totalReceivedNow > 0L) { "Select at least 1 unit to receive." }

                        val receiptLabel = if (allFullyReceived) "Goods Receipt" else "Partial Receipt"
                        for ((_, payload) in movementPayloads) {
                            val loc = payload["locationTo"] as? String ?: "Main Warehouse"
                            payload["note"] = "$receiptLabel for $poNo ($loc)"
                        }

                        for ((pid, pSnap) in prodSnaps) {
                            val newPurchasePrice = prodPurchasePrice[pid] ?: continue
                            val (newStock, newCost, locStocks) = prodState[pid] ?: continue
                            tx.update(
                                pSnap.reference,
                                mapOf(
                                    "currentStock" to newStock,
                                    "costPricePaisa" to newCost,
                                    "purchasePricePaisa" to newPurchasePrice,
                                    "locationStocks" to locStocks,
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        for ((movId, payload) in movementPayloads) {
                            tx.set(base.shopSubCol(uid, shop.id, "stock_movements").document(movId), payload)
                        }

                        if (receivedValTotal > 0L) {
                            val je = AccountingEngine.buildPurchaseReceiptJournal(receivedValTotal)
                            val jeId = "je_rec_${purchaseId}_${now}"
                            base.writeJournalAndUpdateAccountsInTx(
                                tx, uid, shop.id, accts, je,
                                entryDocId = jeId,
                                entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                                referenceType = "PURCHASE_RECEIPT",
                                referenceId = purchaseId,
                                description = "$receiptLabel $poNo — $vendorName",
                                dateEpochMs = now,
                                idempotencyKey = jeId
                            )
                        }
                        tx.update(
                            poRef,
                            mapOf(
                                "lines" to updatedLines,
                                "status" to if (allFullyReceived) PurchaseStatus.RECEIVED.name else PurchaseStatus.PARTIAL_RECEIVED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "BILL" -> {
                        require(!billed && status == PurchaseStatus.RECEIVED.name) {
                            "Receive all goods first before posting Vendor Bill."
                        }
                        val vendSnap = tx.get(base.shopSubCol(uid, shop.id, "contacts").document(vendorId))
                        val accts = base.readAccountsInTx(
                            tx, uid, shop.id,
                            setOf(ChartOfAccountsDefaults.STOCK_INTERIM, ChartOfAccountsDefaults.INPUT_VAT, ChartOfAccountsDefaults.AP)
                        )
                        val je = AccountingEngine.buildVendorBillJournal(
                            subtotalPaisa = subtotal,
                            inputVatPaisa = vat,
                            alreadyReceived = true
                        )
                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = "je_bill_$purchaseId",
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "VENDOR_BILL",
                            referenceId = purchaseId,
                            description = "Vendor Bill $poNo — $vendorName",
                            dateEpochMs = now,
                            idempotencyKey = "je_bill_$purchaseId"
                        )
                        if (vendSnap.exists()) {
                            val oldDue = vendSnap.getLong("currentDuePaisa") ?: 0L
                            tx.update(
                                vendSnap.reference,
                                mapOf(
                                    "currentDuePaisa" to (oldDue + total),
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        tx.update(
                            poRef,
                            mapOf(
                                "status" to PurchaseStatus.BILLED.name,
                                "billed" to true,
                                "duePaisa" to total,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    "RETURN" -> {
                        require(status == PurchaseStatus.RECEIVED.name || status == PurchaseStatus.BILLED.name) {
                            "Only received or billed purchases can be returned."
                        }
                        val uniqueProductIds = rawLines.mapNotNull { (it["productId"] as? String)?.takeIf { id -> id.isNotBlank() } }.distinct()
                        val prodSnaps = uniqueProductIds.associateWith { pid ->
                            tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                        }
                        val paySnaps = relatedPayIds.map { tx.get(base.shopSubCol(uid, shop.id, "payments").document(it)) }
                        val latestVendorPay = paySnaps
                            .filter { it.exists() && it.getString("direction") == "VENDOR_PAYMENT" }
                            .maxByOrNull { it.getLong("dateEpochMs") ?: 0L }
                        val refundAcct = latestVendorPay?.getString("fromAccountCode")?.takeIf { it.isNotBlank() }
                            ?: ChartOfAccountsDefaults.CASH

                        val vendSnap = tx.get(base.shopSubCol(uid, shop.id, "contacts").document(vendorId))
                        val accts = base.readAccountsInTx(
                            tx, uid, shop.id,
                            setOf(
                                ChartOfAccountsDefaults.AP,
                                ChartOfAccountsDefaults.STOCK_INTERIM,
                                ChartOfAccountsDefaults.INVENTORY,
                                ChartOfAccountsDefaults.INPUT_VAT,
                                refundAcct
                            )
                        )

                        val poLoc = poSnap.getString("locationName")?.takeIf { it.isNotBlank() }
                        val allowNegOverride = shop.allowNegativeStock &&
                            PermissionGuard.hasPermission(role, Permission.OVERRIDE_NEGATIVE_STOCK, shop.rolePermissions)

                        // Cache mutable product state in-tx so duplicate SKU lines don't clobber each other
                        val prodState = mutableMapOf<String, Triple<Long, Long, MutableMap<String, Long>>>()
                        val prodPrimaryLoc = mutableMapOf<String, String>()
                        val dirtyProdIds = mutableSetOf<String>()
                        for ((pid, pSnap) in prodSnaps) {
                            if (pSnap.exists()) {
                                val curStock = pSnap.getLong("currentStock") ?: 0L
                                val curCost = pSnap.getLong("costPricePaisa") ?: 0L
                                val prodLoc = pSnap.getString("locationName") ?: "Main Warehouse"
                                prodState[pid] = Triple(curStock, curCost, extractLocationStocks(pSnap, prodLoc, curStock))
                                prodPrimaryLoc[pid] = prodLoc
                            }
                        }
                        val movementPayloads = mutableListOf<Pair<String, Map<String, Any>>>()

                        rawLines.forEachIndexed { idx, line ->
                            val pid = line["productId"] as? String ?: return@forEachIndexed
                            val pname = line["productName"] as? String ?: "Item"
                            val recQty = (line["receivedQty"] as? Number)?.toLong() ?: 0L
                            if (recQty <= 0L) return@forEachIndexed
                            val st = prodState[pid] ?: return@forEachIndexed
                            val (curStock, curCost, locStocks) = st
                            val prodLoc = prodPrimaryLoc[pid] ?: "Main Warehouse"
                            val loc = poLoc ?: prodLoc
                            val locAvail = locStocks[loc] ?: 0L
                            if (!allowNegOverride && locAvail < recQty) {
                                throw IllegalStateException("Insufficient stock for $pname at $loc (available: $locAvail, return: $recQty).")
                            }
                            val outRes = InventoryEngine.applyStockOut(curStock, curCost, recQty, shop.allowNegativeStock, role, shop.rolePermissions)
                            locStocks[loc] = locAvail - recQty
                            prodState[pid] = Triple(outRes.newQuantity, curCost, locStocks)
                            dirtyProdIds.add(pid)
                            movementPayloads.add(
                                "mov_pret_${purchaseId}_$idx" to mapOf(
                                    "shopId" to shop.id,
                                    "productId" to pid,
                                    "productName" to pname,
                                    "movementType" to "PURCHASE_RETURN_OUT",
                                    "quantityDelta" to -recQty,
                                    "balanceAfter" to outRes.newQuantity,
                                    "unitCostPaisa" to curCost,
                                    "totalValuePaisa" to outRes.movementValuePaisa,
                                    "locationFrom" to loc,
                                    "locationTo" to vendorName.take(80),
                                    "referenceType" to "PURCHASE_RETURN",
                                    "referenceId" to purchaseId,
                                    "note" to "Purchase return for $poNo ($loc)",
                                    "dateEpochMs" to now,
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }

                        for (pid in dirtyProdIds) {
                            val pSnap = prodSnaps[pid] ?: continue
                            val (newQty, _, locStocks) = prodState[pid] ?: continue
                            tx.update(
                                pSnap.reference,
                                mapOf(
                                    "currentStock" to newQty,
                                    "locationStocks" to locStocks,
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        for ((movId, payload) in movementPayloads) {
                            tx.set(base.shopSubCol(uid, shop.id, "stock_movements").document(movId), payload)
                        }

                        val refundAmount = if (billed) paidPaisa.coerceIn(0L, total) else 0L
                        val apReduction = if (billed) duePaisa.coerceIn(0L, maxOf(0L, total - refundAmount)) else 0L
                        if (billed && apReduction > 0L && vendSnap.exists()) {
                            val oldDue = vendSnap.getLong("currentDuePaisa") ?: 0L
                            tx.update(
                                vendSnap.reference,
                                mapOf(
                                    "currentDuePaisa" to maxOf(0L, oldDue - apReduction),
                                    "lastUpdatedBy" to base.currentActorName(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        val je = AccountingEngine.buildPurchaseReturnJournal(
                            subtotalPaisa = subtotal,
                            inputVatPaisa = vat,
                            wasBilled = billed,
                            refundAccountCode = refundAcct,
                            refundAmountPaisa = refundAmount,
                            apReductionPaisa = apReduction
                        )
                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = "je_pret_$purchaseId",
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "PURCHASE_RETURN",
                            referenceId = purchaseId,
                            description = "Purchase Return reversal $poNo — $vendorName",
                            dateEpochMs = now,
                            idempotencyKey = "je_pret_$purchaseId"
                        )
                        tx.update(
                            poRef,
                            mapOf(
                                "status" to PurchaseStatus.RETURNED.name,
                                "duePaisa" to 0L,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                base.writeAuditLogInTx(tx, uid, shop.id, role, "PO_$action", "PURCHASE", purchaseId, "$action on $poNo")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SINGLE & BULK CASCADING TRANSACTION DELETION ---

    suspend fun deleteSales(
        shop: Shop,
        role: UserRole,
        saleIds: List<String>,
        reason: String = ""
    ): Result<Int> {
        val path = "shops/${shop.id}/sales"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_SALES, shop.rolePermissions)
            val ids = saleIds.distinct().filter { it.isNotBlank() }
            require(ids.isNotEmpty()) { "Select at least one sale to delete." }
            val uid = base.requireUserId()

            var deletedCount = 0
            for (saleId in ids) {
                val relatedPayIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "payments", listOf(saleId))
                val relatedMovIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "stock_movements", listOf(saleId))
                val seedJeIds = base.findRelatedDocIdsByReferenceIds(
                    uid, shop.id, "journal_entries", listOf(saleId) + relatedPayIds
                )
                val allJeIds = base.expandJournalIdsWithReversals(uid, shop.id, seedJeIds)

                base.db.runTransaction { tx ->
                    val saleRef = base.shopSubCol(uid, shop.id, "sales").document(saleId)
                    val saleSnap = tx.get(saleRef)
                    if (!saleSnap.exists()) return@runTransaction

                    val paySnaps = relatedPayIds.map { tx.get(base.shopSubCol(uid, shop.id, "payments").document(it)) }
                    val movSnaps = relatedMovIds.map { tx.get(base.shopSubCol(uid, shop.id, "stock_movements").document(it)) }
                    val jeSnaps = allJeIds.map { tx.get(base.shopSubCol(uid, shop.id, "journal_entries").document(it)) }

                    val acctCodes = base.extractAccountCodesFromJournalSnaps(jeSnaps)
                    val acctSnaps = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                    val prodIds = movSnaps.mapNotNull { it.takeIf { s -> s.exists() }?.getString("productId") }
                        .filter { it.isNotBlank() }
                        .distinct()
                    val prodSnaps = prodIds.associateWith { pid ->
                        tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                    }

                    val invoiced = saleSnap.getBoolean("invoiced") ?: false
                    val duePaisa = saleSnap.getLong("duePaisa") ?: 0L
                    val customerId = saleSnap.getString("customerId") ?: ""
                    val invNo = saleSnap.getString("invoiceNumber") ?: saleId
                    val custRef = if (invoiced && duePaisa > 0L && customerId.isNotBlank() && customerId != "walkin") {
                        base.shopSubCol(uid, shop.id, "contacts").document(customerId)
                    } else null
                    val custSnap = custRef?.let { tx.get(it) }

                    // --- ALL READS COMPLETE; BEGIN ATOMIC ROLLBACK WRITES ---
                    base.rollbackJournalsAndAccountsInTx(tx, jeSnaps, acctSnaps)
                    base.rollbackStockMovementsAndProductsInTx(tx, movSnaps, prodSnaps)

                    if (custSnap != null && custSnap.exists()) {
                        val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                        tx.update(
                            custSnap.reference,
                            mapOf(
                                "currentDuePaisa" to maxOf(0L, oldDue - duePaisa),
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    for (pSnap in paySnaps) {
                        if (pSnap.exists()) tx.delete(pSnap.reference)
                    }
                    tx.delete(saleRef)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_SALE", "SALES", saleId,
                        "Deleted sale $invNo & rolled back ${jeSnaps.count { it.exists() }} journal(s), ${paySnaps.count { it.exists() }} payment(s), ${movSnaps.count { it.exists() }} stock mov(s)"
                    )
                }.await()
                deletedCount += 1
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePurchases(
        shop: Shop,
        role: UserRole,
        purchaseIds: List<String>,
        reason: String = ""
    ): Result<Int> {
        val path = "shops/${shop.id}/purchases"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_PURCHASES, shop.rolePermissions)
            val ids = purchaseIds.distinct().filter { it.isNotBlank() }
            require(ids.isNotEmpty()) { "Select at least one purchase order to delete." }
            val uid = base.requireUserId()

            var deletedCount = 0
            for (poId in ids) {
                val relatedPayIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "payments", listOf(poId))
                val relatedMovIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "stock_movements", listOf(poId))
                val seedJeIds = base.findRelatedDocIdsByReferenceIds(
                    uid, shop.id, "journal_entries", listOf(poId) + relatedPayIds
                )
                val allJeIds = base.expandJournalIdsWithReversals(uid, shop.id, seedJeIds)

                base.db.runTransaction { tx ->
                    val poRef = base.shopSubCol(uid, shop.id, "purchases").document(poId)
                    val poSnap = tx.get(poRef)
                    if (!poSnap.exists()) return@runTransaction

                    val paySnaps = relatedPayIds.map { tx.get(base.shopSubCol(uid, shop.id, "payments").document(it)) }
                    val movSnaps = relatedMovIds.map { tx.get(base.shopSubCol(uid, shop.id, "stock_movements").document(it)) }
                    val jeSnaps = allJeIds.map { tx.get(base.shopSubCol(uid, shop.id, "journal_entries").document(it)) }

                    val acctCodes = base.extractAccountCodesFromJournalSnaps(jeSnaps)
                    val acctSnaps = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                    val prodIds = movSnaps.mapNotNull { it.takeIf { s -> s.exists() }?.getString("productId") }
                        .filter { it.isNotBlank() }
                        .distinct()
                    val prodSnaps = prodIds.associateWith { pid ->
                        tx.get(base.shopSubCol(uid, shop.id, "products").document(pid))
                    }

                    val billed = poSnap.getBoolean("billed") ?: false
                    val duePaisa = poSnap.getLong("duePaisa") ?: 0L
                    val vendorId = poSnap.getString("vendorId") ?: ""
                    val poNo = poSnap.getString("poNumber") ?: poId
                    val vendRef = if (billed && duePaisa > 0L && vendorId.isNotBlank()) {
                        base.shopSubCol(uid, shop.id, "contacts").document(vendorId)
                    } else null
                    val vendSnap = vendRef?.let { tx.get(it) }

                    // --- ALL READS COMPLETE; BEGIN ATOMIC ROLLBACK WRITES ---
                    base.rollbackJournalsAndAccountsInTx(tx, jeSnaps, acctSnaps)
                    base.rollbackStockMovementsAndProductsInTx(tx, movSnaps, prodSnaps)

                    if (vendSnap != null && vendSnap.exists()) {
                        val oldDue = vendSnap.getLong("currentDuePaisa") ?: 0L
                        tx.update(
                            vendSnap.reference,
                            mapOf(
                                "currentDuePaisa" to maxOf(0L, oldDue - duePaisa),
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    for (pSnap in paySnaps) {
                        if (pSnap.exists()) tx.delete(pSnap.reference)
                    }
                    tx.delete(poRef)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_PURCHASE", "PURCHASE", poId,
                        "Deleted purchase $poNo & rolled back ${jeSnaps.count { it.exists() }} journal(s), ${paySnaps.count { it.exists() }} payment(s), ${movSnaps.count { it.exists() }} stock mov(s)"
                    )
                }.await()
                deletedCount += 1
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

