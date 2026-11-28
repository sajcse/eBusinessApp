package com.example.ui.state

import androidx.compose.runtime.Immutable
import com.example.data.model.AuditLog
import com.example.data.model.Contact
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.LedgerAccount
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleRecord
import com.example.data.model.Shop
import com.example.data.model.StaffMember
import com.example.data.model.StockMovement
import com.example.data.model.UserProfile
import com.example.domain.AppLanguage
import com.example.domain.DashboardPeriod
import com.example.domain.UserRole

@Immutable
data class DashboardKpis(
    val periodSalesPaisa: Long = 0L,
    val periodPurchasePaisa: Long = 0L,
    val periodExpensesPaisa: Long = 0L,
    val periodCollectionsPaisa: Long = 0L,
    val periodPaymentsPaisa: Long = 0L,
    val cashBalancePaisa: Long = 0L,
    val bankAndMfsBalancePaisa: Long = 0L,
    val customerReceivablesPaisa: Long = 0L,
    val vendorPayablesPaisa: Long = 0L,
    val totalInventoryValuePaisa: Long = 0L,
    val lowStockCount: Int = 0,
    val estimatedGrossProfitPaisa: Long = 0L
)

@Immutable
data class ChartBucket(
    val label: String,
    val primaryValue: Long,
    val secondaryValue: Long = 0L
)

@Immutable
data class TopProductStat(
    val productId: String,
    val productName: String,
    val unitsSold: Long,
    val revenuePaisa: Long,
    val grossProfitPaisa: Long
)

@Immutable
data class TopCustomerStat(
    val customerKey: String,
    val customerName: String,
    val orderCount: Int,
    val totalSalesPaisa: Long,
    val duePaisa: Long
)

@Immutable
data class FinancialStatements(
    val trialBalanceDebitPaisa: Long = 0L,
    val trialBalanceCreditPaisa: Long = 0L,
    val grossSalesRevenuePaisa: Long = 0L,
    val salesReturnsPaisa: Long = 0L,
    val totalRevenuePaisa: Long = 0L,
    val totalCogsPaisa: Long = 0L,
    val grossProfitPaisa: Long = 0L,
    val totalOperatingExpensesPaisa: Long = 0L,
    val netProfitPaisa: Long = 0L,
    val cashAndBankPaisa: Long = 0L,
    val accountsReceivablePaisa: Long = 0L,
    val inventoryAssetPaisa: Long = 0L,
    val otherAssetsPaisa: Long = 0L,
    val totalAssetsPaisa: Long = 0L,
    val accountsPayablePaisa: Long = 0L,
    val otherLiabilitiesPaisa: Long = 0L,
    val totalLiabilitiesPaisa: Long = 0L,
    val ownerEquityPaisa: Long = 0L,
    val totalEquityWithProfitPaisa: Long = 0L,
    val openingCashPaisa: Long = 0L,
    val cashInflowPaisa: Long = 0L,
    val cashOutflowPaisa: Long = 0L,
    val netCashFlowPaisa: Long = 0L,
    val closingCashPaisa: Long = 0L
)

@Immutable
data class ErpUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val isDemoMode: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val userProfile: UserProfile? = null,
    val activeStaffMember: StaffMember? = null,
    val isStaffSessionLocked: Boolean = false,
    val sessionLockReason: String? = null,
    val workspaceDeletedExternally: Boolean = false,
    val authRevalidationNonce: Int = 0,
    val shops: List<Shop> = emptyList(),
    val activeShop: Shop = Shop(),
    val activeRole: UserRole = UserRole.ADMIN,
    val language: AppLanguage = AppLanguage.EN,
    val darkMode: Boolean = false,
    val selectedPeriod: DashboardPeriod = DashboardPeriod.TODAY,
    val customStartMs: Long = System.currentTimeMillis() - 7L * 86_400_000L,
    val customEndMs: Long = System.currentTimeMillis(),
    val products: List<Product> = emptyList(),
    val categories: List<ProductCategory> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val sales: List<SaleRecord> = emptyList(),
    val purchases: List<PurchaseRecord> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val expenses: List<ExpenseRecord> = emptyList(),
    val accounts: List<LedgerAccount> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val staff: List<StaffMember> = emptyList(),
    val kpis: DashboardKpis = DashboardKpis(),
    val dailySalesTrend: List<ChartBucket> = emptyList(),
    val purchaseVsSales: List<ChartBucket> = emptyList(),
    val expensesByCategory: List<ChartBucket> = emptyList(),
    val topSellingProducts: List<TopProductStat> = emptyList(),
    val topCustomers: List<TopCustomerStat> = emptyList(),
    val statements: FinancialStatements = FinancialStatements(),
    val customers: List<Contact> = contacts.filter { it.contactType == "CUSTOMER" },
    val vendors: List<Contact> = contacts.filter { it.contactType == "VENDOR" },
    val lowStockProducts: List<Product> = products.filter { it.status == "ACTIVE" && it.currentStock <= it.minStock },
    val dueCustomersCount: Int = customers.count { it.currentDuePaisa > 0L },
    val unpaidVendorsCount: Int = vendors.count { it.currentDuePaisa > 0L }
) {
    fun withContacts(newContacts: List<Contact>): ErpUiState {
        val custs = ArrayList<Contact>(newContacts.size)
        val vends = ArrayList<Contact>(newContacts.size)
        var dueCusts = 0
        var unpaidVends = 0
        for (c in newContacts) {
            if (c.contactType == "CUSTOMER") {
                custs.add(c)
                if (c.currentDuePaisa > 0L) dueCusts++
            } else if (c.contactType == "VENDOR") {
                vends.add(c)
                if (c.currentDuePaisa > 0L) unpaidVends++
            }
        }
        return copy(
            contacts = newContacts,
            customers = custs,
            vendors = vends,
            dueCustomersCount = dueCusts,
            unpaidVendorsCount = unpaidVends
        )
    }

    fun withProducts(newProducts: List<Product>): ErpUiState {
        val lowStock = ArrayList<Product>()
        for (p in newProducts) {
            if (p.status == "ACTIVE" && p.currentStock <= p.minStock) {
                lowStock.add(p)
            }
        }
        return copy(
            products = newProducts,
            lowStockProducts = lowStock
        )
    }

    val activeUserDisplayName: String
        get() = activeStaffMember?.name?.trim()?.takeIf { it.isNotBlank() }
            ?: userProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: userProfile?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: if (isDemoMode) "Demo Owner" else "Shop Owner"
    val activeUserContact: String
        get() = activeStaffMember?.email?.takeIf { it.isNotBlank() }
            ?: activeStaffMember?.phone?.takeIf { it.isNotBlank() }
            ?: userProfile?.email?.takeIf { it.isNotBlank() }
            ?: ""
    val userNameWithRole: String
        get() = "$activeUserDisplayName • ${activeRole.label}"
}
