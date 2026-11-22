package com.example.ui.state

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

data class ChartBucket(
    val label: String,
    val primaryValue: Long,
    val secondaryValue: Long = 0L
)

data class TopProductStat(
    val productId: String,
    val productName: String,
    val unitsSold: Long,
    val revenuePaisa: Long,
    val grossProfitPaisa: Long
)

data class FinancialStatements(
    val trialBalanceDebitPaisa: Long = 0L,
    val trialBalanceCreditPaisa: Long = 0L,
    val totalRevenuePaisa: Long = 0L,
    val totalCogsPaisa: Long = 0L,
    val grossProfitPaisa: Long = 0L,
    val totalOperatingExpensesPaisa: Long = 0L,
    val netProfitPaisa: Long = 0L,
    val totalAssetsPaisa: Long = 0L,
    val totalLiabilitiesPaisa: Long = 0L,
    val totalEquityWithProfitPaisa: Long = 0L,
    val cashInflowPaisa: Long = 0L,
    val cashOutflowPaisa: Long = 0L,
    val netCashFlowPaisa: Long = 0L
)

data class ErpUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val isDemoMode: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val userProfile: UserProfile? = null,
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
    val statements: FinancialStatements = FinancialStatements()
) {
    val customers: List<Contact> get() = contacts.filter { it.contactType == "CUSTOMER" }
    val vendors: List<Contact> get() = contacts.filter { it.contactType == "VENDOR" }
    val lowStockProducts: List<Product> get() = products.filter { it.status == "ACTIVE" && it.currentStock <= it.minStock }
    val activeUserDisplayName: String
        get() = userProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: userProfile?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: if (isDemoMode) "Demo Owner" else "Shop Owner"
    val userNameWithRole: String
        get() = "$activeUserDisplayName • ${activeRole.label}"
}
