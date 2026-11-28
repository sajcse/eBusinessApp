package com.example.domain

enum class AppLanguage {
    EN, BN;

    companion object {
        fun fromRaw(raw: String): AppLanguage =
            entries.firstOrNull { it.name == raw } ?: EN
    }
}

enum class UserRole(val label: String) {
    ADMIN("Admin"),
    SHOP_MANAGER("Shop Manager"),
    SALESPERSON("Salesperson"),
    ACCOUNTANT("Accountant");

    companion object {
        fun fromRaw(raw: String): UserRole =
            entries.firstOrNull { it.name == raw } ?: ADMIN
    }
}

enum class Permission(
    val label: String,
    val module: String,
    val description: String,
    val deleteAccess: Boolean = false
) {
    MANAGE_SALES("Create & Manage Sales", "Sales", "POS checkout, sales orders, deliveries, invoices & returns"),
    COLLECT_CUSTOMER_PAYMENT("Collect Customer Payments", "Sales", "Receive due payments against customer invoices"),
    DELETE_SALES("Delete Sales & Invoices", "Sales", "Single or bulk delete sales transactions and orders", deleteAccess = true),
    MANAGE_PURCHASES("Manage Purchases & Vendor Bills", "Purchases", "Create POs, receive goods, post bills & vendor payments"),
    DELETE_PURCHASES("Delete Purchases & POs", "Purchases", "Single or bulk delete purchase orders and vendor bills", deleteAccess = true),
    MANAGE_INVENTORY("Manage Products & Stock", "Inventory", "Add/edit products, categories, adjustments & transfers"),
    OVERRIDE_NEGATIVE_STOCK("Negative Stock Override", "Inventory", "Sell or dispatch items below zero when shop toggle is on"),
    DELETE_INVENTORY("Delete Units & Locations", "Inventory", "Remove units of measure and shop inventory locations", deleteAccess = true),
    MANAGE_ACCOUNTING("Accounting & Journals", "Accounting", "Post manual journal entries, add accounts & fund transfers"),
    REVERSE_JOURNAL("Reverse Posted Journals", "Accounting", "Create offsetting reversal entries for posted journals"),
    DELETE_ACCOUNTING("Delete Accounts & Journals", "Accounting", "Remove custom ledger accounts and delete journal/payment entries", deleteAccess = true),
    CREATE_EXPENSE("Record Expenses", "Expenses", "Create and submit daily shop expenses"),
    APPROVE_EXPENSE("Approve / Reject Expenses", "Expenses", "Approve or reject submitted expense requests"),
    PAY_EXPENSE("Pay Expenses", "Expenses", "Disburse cash/bank/MFS for approved expenses"),
    DELETE_EXPENSES("Delete Expenses", "Expenses", "Single or bulk delete shop expense records", deleteAccess = true),
    VIEW_REPORTS("View & Export Reports", "Reports", "Access financial reports, PDF & CSV exports"),
    MANAGE_CONTACTS("Manage Customers & Vendors", "Contacts", "Add and edit customer and vendor directories"),
    MANAGE_SETTINGS("Shop Creation & Settings", "Administration", "Create/edit shops, VAT, payment methods & fiscal period lock"),
    MANAGE_USERS("User Access & Staff", "Administration", "Configure role permissions and manage staff accounts"),
    DELETE_CLIENT_ACCOUNT("Delete Client Account Permanently", "Administration", "Permanently erase client account, shops, and all ERP data", deleteAccess = true)
}

/**
 * Role-Based Access Control (RBAC) policy engine enforced inside repositories and domain workflows
 * (never solely by hiding UI buttons). Supports per-shop customizable role permission matrices.
 */
object PermissionGuard {
    private val defaultRolePermissions: Map<UserRole, Set<Permission>> = mapOf(
        UserRole.ADMIN to Permission.entries.toSet(),
        UserRole.SHOP_MANAGER to setOf(
            Permission.MANAGE_SALES,
            Permission.COLLECT_CUSTOMER_PAYMENT,
            Permission.MANAGE_PURCHASES,
            Permission.MANAGE_INVENTORY,
            Permission.OVERRIDE_NEGATIVE_STOCK,
            Permission.CREATE_EXPENSE,
            Permission.APPROVE_EXPENSE,
            Permission.PAY_EXPENSE,
            Permission.VIEW_REPORTS,
            Permission.MANAGE_CONTACTS
        ),
        UserRole.SALESPERSON to setOf(
            Permission.MANAGE_SALES,
            Permission.COLLECT_CUSTOMER_PAYMENT,
            Permission.MANAGE_CONTACTS
        ),
        UserRole.ACCOUNTANT to setOf(
            Permission.COLLECT_CUSTOMER_PAYMENT,
            Permission.MANAGE_ACCOUNTING,
            Permission.REVERSE_JOURNAL,
            Permission.CREATE_EXPENSE,
            Permission.APPROVE_EXPENSE,
            Permission.PAY_EXPENSE,
            Permission.VIEW_REPORTS,
            Permission.MANAGE_CONTACTS
        )
    )

    private val protectedAdminPermissions: Set<Permission> = setOf(
        Permission.MANAGE_SETTINGS,
        Permission.MANAGE_USERS
    )

    fun defaultPermissionsFor(role: UserRole): Set<Permission> =
        defaultRolePermissions[role] ?: emptySet()

    fun defaultRolePermissionsMap(): Map<String, List<String>> =
        UserRole.entries.associate { role ->
            role.name to defaultPermissionsFor(role).map { it.name }.sorted()
        }

    fun effectivePermissions(
        role: UserRole,
        customMatrix: Map<String, List<String>>? = null
    ): Set<Permission> {
        val raw = customMatrix?.get(role.name)
        val base = if (raw != null) {
            raw.mapNotNull { name -> Permission.entries.firstOrNull { it.name == name } }.toSet()
        } else {
            defaultPermissionsFor(role)
        }
        return if (role == UserRole.ADMIN) base + protectedAdminPermissions else base
    }

    fun isLockedForRole(role: UserRole, permission: Permission): Boolean =
        role == UserRole.ADMIN && permission in protectedAdminPermissions

    fun hasPermission(
        role: UserRole,
        permission: Permission,
        customMatrix: Map<String, List<String>>? = null
    ): Boolean = effectivePermissions(role, customMatrix).contains(permission)

    fun requirePermission(
        role: UserRole,
        permission: Permission,
        customMatrix: Map<String, List<String>>? = null
    ) {
        if (!hasPermission(role, permission, customMatrix)) {
            throw SecurityException("Access denied: ${role.label} lacks permission '${permission.label}'")
        }
    }
}

enum class DashboardPeriod(val labelEn: String, val labelBn: String) {
    TODAY("Today", "আজ"),
    YESTERDAY("Yesterday", "গতকাল"),
    LAST_7_DAYS("Last 7 Days", "গত ৭ দিন"),
    THIS_MONTH("This Month", "এই মাস"),
    LAST_MONTH("Last Month", "গত মাস"),
    CUSTOM("Custom", "কাস্টম")
}

enum class PaymentMethod(val label: String, val accountCode: String) {
    CASH("Cash", ChartOfAccountsDefaults.CASH),
    BANK("Bank", ChartOfAccountsDefaults.BANK),
    BKASH("Bkash", ChartOfAccountsDefaults.BKASH),
    NAGAD("Nagad", ChartOfAccountsDefaults.NAGAD),
    ROCKET("Rocket", ChartOfAccountsDefaults.ROCKET),
    MFS("Bkash", ChartOfAccountsDefaults.MFS),
    CREDIT("Credit / Due", ChartOfAccountsDefaults.AR),
    SPLIT("Split Payment", ChartOfAccountsDefaults.CASH);

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class SaleStatus(val label: String) {
    DRAFT("Draft"),
    CONFIRMED("Confirmed"),
    PARTIAL_DELIVERED("Partial Delivered"),
    DELIVERED("Delivered"),
    INVOICED("Invoiced"),
    RETURNED("Returned"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): SaleStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class PurchaseStatus(val label: String) {
    DRAFT("Draft"),
    CONFIRMED("Confirmed"),
    PARTIAL_RECEIVED("Partial Received"),
    RECEIVED("Received"),
    BILLED("Billed"),
    RETURNED("Returned"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): PurchaseStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class ExpenseStatus(val label: String) {
    DRAFT("Draft"),
    SUBMITTED("Submitted"),
    APPROVED("Approved"),
    PARTIAL_PAID("Partial Paid"),
    PAID("Paid"),
    UNPAID("Unpaid"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String): ExpenseStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class MovementType(val label: String) {
    OPENING("Opening Stock"),
    PURCHASE_IN("Purchase Receipt"),
    SALE_OUT("Sale Delivery"),
    SALE_RETURN_IN("Sales Return"),
    PURCHASE_RETURN_OUT("Purchase Return"),
    ADJUSTMENT_IN("Stock Adjustment (+)"),
    ADJUSTMENT_OUT("Stock Adjustment (-)"),
    TRANSFER_IN("Transfer In"),
    TRANSFER_OUT("Transfer Out");

    companion object {
        fun fromRaw(raw: String): MovementType =
            entries.firstOrNull { it.name == raw } ?: ADJUSTMENT_IN
    }
}

enum class AccountType(val label: String, val debitNormal: Boolean) {
    ASSET("Asset", true),
    LIABILITY("Liability", false),
    EQUITY("Equity", false),
    REVENUE("Revenue", false),
    EXPENSE("Expense", true);

    companion object {
        fun fromRaw(raw: String): AccountType =
            entries.firstOrNull { it.name == raw } ?: ASSET
    }
}

object ChartOfAccountsDefaults {
    const val CASH = "1001"
    const val BANK = "1002"
    const val BKASH = "1003"
    const val MFS = "1003" // Legacy alias for Bkash / MFS
    const val NAGAD = "1004"
    const val ROCKET = "1005"
    const val AR = "1100"
    const val INVENTORY = "1200"
    const val STOCK_INTERIM = "1210"
    const val INPUT_VAT = "1300"
    const val AP = "2001"
    const val OUTPUT_VAT = "2100"
    const val EQUITY = "3001"
    const val SALES_REVENUE = "4001"
    const val SALES_RETURNS = "4002"
    const val COGS = "5001"
    const val INVENTORY_ADJ = "5002"
    const val OPERATING_EXPENSE = "5100"

    data class DefaultAccountSpec(
        val code: String,
        val name: String,
        val accountType: AccountType,
        val subType: String
    )

    val DEFAULT_ACCOUNTS: List<DefaultAccountSpec> = listOf(
        DefaultAccountSpec(CASH, "Cash in Hand", AccountType.ASSET, "CASH"),
        DefaultAccountSpec(BANK, "Bank Account", AccountType.ASSET, "BANK"),
        DefaultAccountSpec(BKASH, "Bkash", AccountType.ASSET, "MFS"),
        DefaultAccountSpec(NAGAD, "Nagad", AccountType.ASSET, "MFS"),
        DefaultAccountSpec(ROCKET, "Rocket", AccountType.ASSET, "MFS"),
        DefaultAccountSpec(AR, "Accounts Receivable", AccountType.ASSET, "RECEIVABLE"),
        DefaultAccountSpec(INVENTORY, "Inventory Asset", AccountType.ASSET, "INVENTORY"),
        DefaultAccountSpec(STOCK_INTERIM, "Stock Interim (Received)", AccountType.LIABILITY, "STOCK_INTERIM"),
        DefaultAccountSpec(INPUT_VAT, "Input VAT Receivable", AccountType.ASSET, "VAT_IN"),
        DefaultAccountSpec(AP, "Accounts Payable", AccountType.LIABILITY, "PAYABLE"),
        DefaultAccountSpec(OUTPUT_VAT, "Output VAT Payable", AccountType.LIABILITY, "VAT_OUT"),
        DefaultAccountSpec(EQUITY, "Owner's Equity", AccountType.EQUITY, "EQUITY"),
        DefaultAccountSpec(SALES_REVENUE, "Sales Revenue", AccountType.REVENUE, "SALES"),
        DefaultAccountSpec(SALES_RETURNS, "Sales Returns & Allowances", AccountType.REVENUE, "SALES_RETURN"),
        DefaultAccountSpec(COGS, "Cost of Goods Sold (COGS)", AccountType.EXPENSE, "COGS"),
        DefaultAccountSpec(INVENTORY_ADJ, "Inventory Shrinkage / Adj", AccountType.EXPENSE, "INVENTORY_ADJ"),
        DefaultAccountSpec(OPERATING_EXPENSE, "Operating Expenses", AccountType.EXPENSE, "OPERATING_EXPENSE")
    )

    val EXPENSE_CATEGORIES: List<String> = listOf(
        "Shop Rent",
        "Electricity",
        "Employee Salary",
        "Transportation",
        "Internet",
        "Packaging",
        "Marketing",
        "Maintenance",
        "Other Expenses"
    )
}
