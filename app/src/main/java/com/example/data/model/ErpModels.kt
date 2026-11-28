package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@Immutable
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeShopId: String = "",
    val activeRole: String = "ADMIN",
    val language: String = "EN",
    val darkMode: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class CustomPaymentMethod(
    val code: String = "",
    val label: String = "",
    val accountCode: String = "1001",
    val systemDefault: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "code" to code,
        "label" to label,
        "accountCode" to accountCode,
        "systemDefault" to systemDefault
    )
}

object ShopMasterDefaults {
    val DEFAULT_UNITS: List<String> = listOf(
        "Pcs", "Bag", "Bottle", "Pack", "Box", "Kg", "Litre", "Dozen", "Carton"
    )
    val DEFAULT_LOCATIONS: List<String> = listOf(
        "Main Warehouse"
    )
    val DEFAULT_PAYMENT_METHODS: List<CustomPaymentMethod> = listOf(
        CustomPaymentMethod(code = "CASH", label = "Cash", accountCode = "1001", systemDefault = true),
        CustomPaymentMethod(code = "BANK", label = "Bank", accountCode = "1002", systemDefault = true),
        CustomPaymentMethod(code = "BKASH", label = "Bkash", accountCode = "1003", systemDefault = true),
        CustomPaymentMethod(code = "NAGAD", label = "Nagad", accountCode = "1004", systemDefault = true),
        CustomPaymentMethod(code = "ROCKET", label = "Rocket", accountCode = "1005", systemDefault = true)
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val shopName: String = "My Shop",
    val address: String = "",
    val phone: String = "",
    val currencyCode: String = "BDT",
    val currencySymbol: String = "৳",
    val timezone: String = "Asia/Dhaka",
    val invoicePrefix: String = "INV",
    val defaultVatRateBps: Int = 500,
    val allowNegativeStock: Boolean = false,
    val requireExpenseApproval: Boolean = true,
    val financialYear: String = "2026-2027",
    val fiscalLockEpochMs: Long = 0L,
    val seeded: Boolean = false,
    val rolePermissions: Map<String, List<String>> = emptyMap(),
    val unitsOfMeasure: List<String> = emptyList(),
    val locations: List<String> = emptyList(),
    val paymentMethods: List<CustomPaymentMethod> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
) {
    fun effectiveUnits(): List<String> =
        unitsOfMeasure.ifEmpty { ShopMasterDefaults.DEFAULT_UNITS }

    fun effectiveLocations(): List<String> =
        locations.ifEmpty { ShopMasterDefaults.DEFAULT_LOCATIONS }

    fun effectivePaymentMethods(): List<CustomPaymentMethod> =
        paymentMethods.ifEmpty { ShopMasterDefaults.DEFAULT_PAYMENT_METHODS }

    fun resolvePaymentMethod(code: String): CustomPaymentMethod =
        effectivePaymentMethods().firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: when (code.uppercase()) {
                "CASH" -> CustomPaymentMethod("CASH", "Cash", "1001", true)
                "BANK" -> CustomPaymentMethod("BANK", "Bank", "1002", true)
                "BKASH", "MFS" -> CustomPaymentMethod("BKASH", "Bkash", "1003", true)
                "NAGAD" -> CustomPaymentMethod("NAGAD", "Nagad", "1004", true)
                "ROCKET" -> CustomPaymentMethod("ROCKET", "Rocket", "1005", true)
                else -> CustomPaymentMethod(code.ifBlank { "CASH" }, code.ifBlank { "Cash" }, "1001", false)
            }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class ProductCategory(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val name: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val categoryId: String = "",
    val categoryName: String = "General",
    val brand: String = "",
    val unit: String = "Pcs",
    val locationName: String = "Main Warehouse",
    val purchasePricePaisa: Long = 0L,
    val salesPricePaisa: Long = 0L,
    val costPricePaisa: Long = 0L,
    val openingStock: Long = 0L,
    val minStock: Long = 5L,
    val currentStock: Long = 0L,
    val status: String = "ACTIVE",
    val locationStocks: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
) {
    fun normalizedLocationStocks(): Map<String, Long> =
        if (locationStocks.isEmpty()) mapOf(locationName.ifBlank { "Main Store" } to currentStock)
        else locationStocks

    fun stockAt(location: String): Long = normalizedLocationStocks()[location] ?: 0L
}

@Keep
@Immutable
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val productId: String = "",
    val productName: String = "",
    val movementType: String = "OPENING",
    val quantityDelta: Long = 0L,
    val balanceAfter: Long = 0L,
    val unitCostPaisa: Long = 0L,
    val totalValuePaisa: Long = 0L,
    val locationFrom: String = "",
    val locationTo: String = "",
    val referenceType: String = "",
    val referenceId: String = "",
    val note: String = "",
    val dateEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class Contact(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val contactType: String = "CUSTOMER",
    val name: String = "",
    val mobile: String = "",
    val email: String = "",
    val address: String = "",
    val openingBalancePaisa: Long = 0L,
    val creditLimitPaisa: Long = 0L,
    val currentDuePaisa: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class SaleLine(
    val productId: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val unitPricePaisa: Long = 0L,
    val discountPaisa: Long = 0L,
    val unitCostPaisa: Long = 0L,
    val lineTotalPaisa: Long = 0L,
    val deliveredQty: Long = 0L
) {
    fun effectiveDeliveredQty(saleDelivered: Boolean): Long =
        when {
            deliveredQty > 0L -> deliveredQty.coerceAtMost(quantity)
            saleDelivered -> quantity
            else -> 0L
        }

    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productName" to productName,
        "quantity" to quantity,
        "unitPricePaisa" to unitPricePaisa,
        "discountPaisa" to discountPaisa,
        "unitCostPaisa" to unitCostPaisa,
        "lineTotalPaisa" to lineTotalPaisa,
        "deliveredQty" to deliveredQty
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class SaleRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val invoiceNumber: String = "",
    val saleMode: String = "POS",
    val status: String = "INVOICED",
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val dateEpochMs: Long = 0L,
    val lines: List<SaleLine> = emptyList(),
    val subtotalPaisa: Long = 0L,
    val discountPaisa: Long = 0L,
    val vatPaisa: Long = 0L,
    val totalPaisa: Long = 0L,
    val paidPaisa: Long = 0L,
    val duePaisa: Long = 0L,
    val cogsPaisa: Long = 0L,
    val paymentMethod: String = "CASH",
    val delivered: Boolean = false,
    val invoiced: Boolean = false,
    val idempotencyKey: String = "",
    val note: String = "",
    val locationName: String = "Main Store",
    val referenceNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
) {
    fun saleTypeLabel(): String = if (saleMode.equals("POS", ignoreCase = true)) "Quick POS" else "Sales Order"
    fun effectiveReference(): String = referenceNumber.ifBlank {
        if (saleMode.equals("POS", ignoreCase = true)) "POS-$invoiceNumber" else "SO-$invoiceNumber"
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class PurchaseLine(
    val productId: String = "",
    val productName: String = "",
    val orderedQty: Long = 1L,
    val receivedQty: Long = 0L,
    val unitPricePaisa: Long = 0L,
    val lineTotalPaisa: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productName" to productName,
        "orderedQty" to orderedQty,
        "receivedQty" to receivedQty,
        "unitPricePaisa" to unitPricePaisa,
        "lineTotalPaisa" to lineTotalPaisa
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class PurchaseRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val poNumber: String = "",
    val status: String = "DRAFT",
    val vendorId: String = "",
    val vendorName: String = "",
    val dateEpochMs: Long = 0L,
    val lines: List<PurchaseLine> = emptyList(),
    val subtotalPaisa: Long = 0L,
    val vatPaisa: Long = 0L,
    val totalPaisa: Long = 0L,
    val paidPaisa: Long = 0L,
    val duePaisa: Long = 0L,
    val billed: Boolean = false,
    val idempotencyKey: String = "",
    val note: String = "",
    val locationName: String = "Main Store",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val paymentNumber: String = "",
    val direction: String = "CUSTOMER_RECEIPT",
    val contactId: String = "",
    val contactName: String = "",
    val referenceId: String = "",
    val referenceNumber: String = "",
    val fromAccountCode: String = "",
    val toAccountCode: String = "",
    val method: String = "CASH",
    val amountPaisa: Long = 0L,
    val dateEpochMs: Long = 0L,
    val note: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val expenseNumber: String = "",
    val category: String = "Other Expenses",
    val description: String = "",
    val amountPaisa: Long = 0L,
    val paymentMethod: String = "CASH",
    val status: String = "DRAFT",
    val dateEpochMs: Long = 0L,
    val receiptRef: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = "",
    val paidPaisa: Long = 0L
) {
    fun effectivePaidPaisa(): Long = when {
        status == "PAID" -> amountPaisa
        paidPaisa > 0L -> paidPaisa.coerceAtMost(amountPaisa)
        else -> 0L
    }

    fun effectiveDuePaisa(): Long = when (status) {
        "PAID", "REJECTED" -> 0L
        else -> maxOf(0L, amountPaisa - effectivePaidPaisa())
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class LedgerAccount(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val code: String = "",
    val name: String = "",
    val accountType: String = "ASSET",
    val subType: String = "",
    val balancePaisa: Long = 0L,
    val systemAccount: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class JournalLine(
    val accountCode: String = "",
    val accountName: String = "",
    val debitPaisa: Long = 0L,
    val creditPaisa: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "accountCode" to accountCode,
        "accountName" to accountName,
        "debitPaisa" to debitPaisa,
        "creditPaisa" to creditPaisa
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val entryNumber: String = "",
    val dateEpochMs: Long = 0L,
    val referenceType: String = "",
    val referenceId: String = "",
    val description: String = "",
    val status: String = "POSTED",
    val reversedByEntryId: String = "",
    val totalDebitPaisa: Long = 0L,
    val totalCreditPaisa: Long = 0L,
    val lines: List<JournalLine> = emptyList(),
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val actorUid: String = "",
    val actorRole: String = "ADMIN",
    val action: String = "",
    val module: String = "",
    val entityId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val changeType: String = "",
    val beforeSnapshot: String = "",
    val afterSnapshot: String = "",
    val reason: String = "",
    val lastUpdatedBy: String = ""
)

@Keep
@Immutable
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "SALESPERSON",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val passwordUpdatedAtEpochMs: Long = 0L,
    val lastUpdatedBy: String = ""
)
