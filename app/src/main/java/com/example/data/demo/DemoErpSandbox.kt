package com.example.data.demo

import com.example.data.model.AuditLog
import com.example.data.model.Contact
import com.example.data.model.CustomPaymentMethod
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.PurchaseLine
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleLine
import com.example.data.model.SaleRecord
import com.example.data.model.Shop
import com.example.data.model.ShopMasterDefaults
import com.example.data.model.StaffMember
import com.example.data.model.StockMovement
import com.example.data.model.UserProfile
import com.example.data.remote.ErpTradeRepository
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.AppLanguage
import com.example.domain.AuditTrailEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.ExpenseStatus
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.PasswordHasher
import com.example.domain.PaymentMethod
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.domain.SaleStatus
import com.example.domain.UserRole
import com.example.ui.state.ErpUiState
import com.google.firebase.Timestamp
import java.util.Date
import java.util.UUID

/**
 * Pure in-memory interactive Demo Sandbox for exploring eBusinessApp without signing in.
 * Performs ZERO Firestore/Firebase Auth calls and executes the exact same domain engines
 * (InventoryEngine, AccountingEngine, PermissionGuard) as the cloud-backed workspace.
 */
class DemoErpSandbox {

    private data class ShopData(
        val shop: Shop,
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
        val staff: List<StaffMember> = emptyList()
    )

    private val shopsById = linkedMapOf<String, ShopData>()
    private var activeShopId: String = "demo_shop_banani"
    private var profile: UserProfile = UserProfile(
        id = "demo_local_user",
        userId = "demo_local_user",
        email = "demo@ebusinessapp.app",
        displayName = "Demo Owner",
        activeShopId = "demo_shop_banani",
        activeRole = UserRole.ADMIN.name,
        language = AppLanguage.EN.name,
        darkMode = false
    )

    @Volatile
    private var activeActorNameOverride: String? = null

    fun setActiveActorName(name: String?) {
        activeActorNameOverride = name?.trim()?.take(100)?.takeIf { it.isNotBlank() }
    }

    fun currentActorName(): String =
        activeActorNameOverride ?: profile.displayName.ifBlank { "Demo Owner" }

    init {
        seedDemoShops()
    }

    private fun nowTs(epochMs: Long = System.currentTimeMillis()): Timestamp = Timestamp(Date(epochMs))

    private fun seedDemoShops() {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val shopId = "demo_shop_banani"

        val primaryShop = Shop(
            id = shopId,
            ownerId = "demo_local_user",
            shopName = "Dhaka Smart Mart (Demo)",
            address = "House 14, Road 11, Banani, Dhaka-1213",
            phone = "+880 1711-004580",
            currencyCode = "BDT",
            currencySymbol = "৳",
            timezone = "Asia/Dhaka",
            invoicePrefix = "INV",
            defaultVatRateBps = 500,
            allowNegativeStock = false,
            requireExpenseApproval = true,
            financialYear = "2026-2027",
            fiscalLockEpochMs = 0L,
            seeded = true,
            rolePermissions = PermissionGuard.defaultRolePermissionsMap(),
            unitsOfMeasure = ShopMasterDefaults.DEFAULT_UNITS,
            locations = listOf("Main Store", "Warehouse A", "Showroom Counter"),
            paymentMethods = ShopMasterDefaults.DEFAULT_PAYMENT_METHODS,
            createdAt = nowTs(now - 5 * day),
            updatedAt = nowTs(now),
            lastUpdatedBy = "Demo Owner"
        )

        val categories = listOf(
            ProductCategory("cat_grocery", shopId, "Grocery & Staples", "Rice, oil, lentils, flour", lastUpdatedBy = "Demo Owner"),
            ProductCategory("cat_beverage", shopId, "Beverages & Dairy", "Tea, coffee, milk, juices", lastUpdatedBy = "Demo Owner"),
            ProductCategory("cat_personal", shopId, "Personal Care", "Soaps, shampoos, skincare", lastUpdatedBy = "Tanvir Ahmed"),
            ProductCategory("cat_electronics", shopId, "Home & Electronics", "LED bulbs, accessories, batteries", lastUpdatedBy = "Tanvir Ahmed")
        )

        val products = listOf(
            Product("prod_rice", shopId, "Miniket Rice 5kg", "GRC-101", "8941100101011", "cat_grocery", "Grocery & Staples", "Aarong", "Bag", "Main Store", 34_000L, 41_000L, 34_000L, 120L, 20L, 108L, "ACTIVE", mapOf("Main Store" to 68L, "Warehouse A" to 40L), lastUpdatedBy = "Demo Owner"),
            Product("prod_oil", shopId, "Rupchanda Soybean Oil 5L", "GRC-102", "8941100101028", "cat_grocery", "Grocery & Staples", "Rupchanda", "Bottle", "Main Store", 88_000L, 96_000L, 88_000L, 80L, 15L, 72L, "ACTIVE", mapOf("Main Store" to 42L, "Warehouse A" to 30L), lastUpdatedBy = "Tanvir Ahmed"),
            Product("prod_tea", shopId, "Ispahani Mirzapore Tea 400g", "BEV-201", "8941100202017", "cat_beverage", "Beverages & Dairy", "Ispahani", "Pack", "Main Store", 26_000L, 33_000L, 26_000L, 150L, 25L, 134L, "ACTIVE", mapOf("Main Store" to 94L, "Showroom Counter" to 40L), lastUpdatedBy = "Nusrat Jahan"),
            Product("prod_milk", shopId, "Dano Full Cream Milk 400g", "BEV-202", "8941100202024", "cat_beverage", "Beverages & Dairy", "Arla Dano", "Pack", "Main Store", 32_000L, 39_500L, 32_000L, 200L, 30L, 190L, "ACTIVE", mapOf("Main Store" to 120L, "Warehouse A" to 70L), lastUpdatedBy = "Demo Owner"),
            Product("prod_bulb", shopId, "Walton 18W LED Bulb Pack", "ELC-401", "8941100404015", "cat_electronics", "Home & Electronics", "Walton", "Box", "Showroom Counter", 115_000L, 145_000L, 115_000L, 14L, 10L, 4L, "ACTIVE", mapOf("Showroom Counter" to 4L), lastUpdatedBy = "Tanvir Ahmed"),
            Product("prod_shampoo", shopId, "Sunsilk Black Shine 650ml", "PRC-301", "8941100303016", "cat_personal", "Personal Care", "Unilever", "Bottle", "Main Store", 79_500L, 95_000L, 79_500L, 60L, 12L, 54L, "ACTIVE", mapOf("Main Store" to 34L, "Showroom Counter" to 20L), lastUpdatedBy = "Nusrat Jahan"),
            Product("prod_sugar", shopId, "Fresh Refined Sugar 1kg", "GRC-103", "8941100101035", "cat_grocery", "Grocery & Staples", "Fresh", "Pack", "Warehouse A", 12_500L, 15_000L, 12_500L, 50L, 15L, 9L, "ACTIVE", mapOf("Warehouse A" to 9L), lastUpdatedBy = "Demo Owner")
        )

        val contacts = listOf(
            Contact("cust_karim", shopId, "CUSTOMER", "Karim Super Store", "+880 1812-334455", "karim@example.com", "Uttara Sector 7, Dhaka", 1_850_000L, 10_000_000L, 2_322_500L, lastUpdatedBy = "Demo Owner"),
            Contact("cust_farhana", shopId, "CUSTOMER", "Farhana Akter", "+880 1911-778899", "farhana@example.com", "Dhanmondi 27, Dhaka", 0L, 5_000_000L, 0L, lastUpdatedBy = "Nusrat Jahan"),
            Contact("vend_city", shopId, "VENDOR", "City Wholesale Distributors", "+880 1715-220011", "orders@citywholesale.bd", "Chawk Bazar, Old Dhaka", 2_500_000L, 50_000_000L, 3_622_000L, lastUpdatedBy = "Tanvir Ahmed"),
            Contact("vend_bengal", shopId, "VENDOR", "Bengal FMCG Trading", "+880 1611-908070", "supply@bengalfmcg.bd", "Tejgaon Industrial Area, Dhaka", 0L, 30_000_000L, 0L, lastUpdatedBy = "Demo Owner")
        )

        val sales = listOf(
            SaleRecord(
                id = "demo_sale_1", shopId = shopId, invoiceNumber = "INV-10021", saleMode = "POS",
                status = SaleStatus.INVOICED.name, customerId = "cust_farhana", customerName = "Farhana Akter",
                dateEpochMs = now - 2 * day,
                lines = listOf(
                    SaleLine("prod_rice", "Miniket Rice 5kg", 6, 41_000L, 0L, 34_000L, 246_000L, deliveredQty = 6),
                    SaleLine("prod_oil", "Rupchanda Soybean Oil 5L", 4, 96_000L, 0L, 88_000L, 384_000L, deliveredQty = 4)
                ),
                subtotalPaisa = 630_000L, discountPaisa = 0L, vatPaisa = 31_500L, totalPaisa = 661_500L,
                paidPaisa = 661_500L, duePaisa = 0L, cogsPaisa = 556_000L,
                paymentMethod = PaymentMethod.CASH.name, delivered = true, invoiced = true, idempotencyKey = "demo_sale_1",
                lastUpdatedBy = "Nusrat Jahan"
            ),
            SaleRecord(
                id = "demo_sale_2", shopId = shopId, invoiceNumber = "INV-10022", saleMode = "POS",
                status = SaleStatus.INVOICED.name, customerId = "cust_karim", customerName = "Karim Super Store",
                dateEpochMs = now - day,
                lines = listOf(
                    SaleLine("prod_tea", "Ispahani Mirzapore Tea 400g", 16, 33_000L, 10_000L, 26_000L, 518_000L, deliveredQty = 16),
                    SaleLine("prod_milk", "Dano Full Cream Milk 400g", 10, 39_500L, 0L, 32_000L, 395_000L, deliveredQty = 10)
                ),
                subtotalPaisa = 923_000L, discountPaisa = 10_000L, vatPaisa = 45_650L, totalPaisa = 958_650L,
                paidPaisa = 486_150L, duePaisa = 472_500L, cogsPaisa = 736_000L,
                paymentMethod = PaymentMethod.SPLIT.name, delivered = true, invoiced = true, idempotencyKey = "demo_sale_2",
                lastUpdatedBy = "Tanvir Ahmed"
            ),
            SaleRecord(
                id = "demo_sale_3", shopId = shopId, invoiceNumber = "INV-10023", saleMode = "POS",
                status = SaleStatus.INVOICED.name, customerId = "walkin", customerName = "Walk-in Customer",
                dateEpochMs = now - 3_600_000L,
                lines = listOf(
                    SaleLine("prod_bulb", "Walton 18W LED Bulb Pack", 5, 145_000L, 0L, 115_000L, 725_000L, deliveredQty = 5),
                    SaleLine("prod_shampoo", "Sunsilk Black Shine 650ml", 6, 95_000L, 0L, 79_500L, 570_000L, deliveredQty = 6)
                ),
                subtotalPaisa = 1_295_000L, discountPaisa = 0L, vatPaisa = 64_750L, totalPaisa = 1_359_750L,
                paidPaisa = 1_359_750L, duePaisa = 0L, cogsPaisa = 1_052_000L,
                paymentMethod = PaymentMethod.BKASH.name, delivered = true, invoiced = true, idempotencyKey = "demo_sale_3",
                lastUpdatedBy = "Demo Owner"
            )
        )

        val purchases = listOf(
            PurchaseRecord(
                id = "demo_po_1", shopId = shopId, poNumber = "PO-00412", status = PurchaseStatus.BILLED.name,
                vendorId = "vend_city", vendorName = "City Wholesale Distributors",
                dateEpochMs = now - 2 * day,
                lines = listOf(
                    PurchaseLine("prod_oil", "Rupchanda Soybean Oil 5L", 12, 12, 88_000L, 1_056_000L),
                    PurchaseLine("prod_sugar", "Fresh Refined Sugar 1kg", 10, 10, 12_500L, 125_000L)
                ),
                subtotalPaisa = 1_181_000L, vatPaisa = 59_050L, totalPaisa = 1_240_050L,
                paidPaisa = 118_050L, duePaisa = 1_122_000L, billed = true, idempotencyKey = "demo_po_1",
                lastUpdatedBy = "Tanvir Ahmed"
            ),
            PurchaseRecord(
                id = "demo_po_2", shopId = shopId, poNumber = "PO-00413", status = PurchaseStatus.CONFIRMED.name,
                vendorId = "vend_bengal", vendorName = "Bengal FMCG Trading",
                dateEpochMs = now - 5_400_000L,
                lines = listOf(PurchaseLine("prod_bulb", "Walton 18W LED Bulb Pack", 20, 0, 115_000L, 2_300_000L)),
                subtotalPaisa = 2_300_000L, vatPaisa = 115_000L, totalPaisa = 2_415_000L,
                paidPaisa = 0L, duePaisa = 2_415_000L, billed = false, idempotencyKey = "demo_po_2",
                note = "Restock low LED bulbs",
                lastUpdatedBy = "Demo Owner"
            )
        )

        val payments = listOf(
            PaymentRecord("demo_pay_1", shopId, "RCV-10021", "CUSTOMER_RECEIPT", "cust_farhana", "Farhana Akter", "demo_sale_1", "INV-10021", "1100", "1001", "CASH", 661_500L, now - 2 * day, "POS Cash Receipt", lastUpdatedBy = "Nusrat Jahan"),
            PaymentRecord("demo_pay_2", shopId, "RCV-10022", "CUSTOMER_RECEIPT", "cust_karim", "Karim Super Store", "demo_sale_2", "INV-10022", "1100", "1002", "BANK", 486_150L, now - day, "Partial Bank Receipt", lastUpdatedBy = "Tanvir Ahmed"),
            PaymentRecord("demo_pay_3", shopId, "RCV-10023", "CUSTOMER_RECEIPT", "walkin", "Walk-in Customer", "demo_sale_3", "INV-10023", "1100", "1003", "BKASH", 1_359_750L, now - 3_600_000L, "Bkash Merchant", lastUpdatedBy = "Demo Owner"),
            PaymentRecord("demo_pay_4", shopId, "PAY-00412", "VENDOR_PAYMENT", "vend_city", "City Wholesale Distributors", "demo_po_1", "PO-00412", "1002", "2001", "BANK", 118_050L, now - day, "Advance Bank Transfer", lastUpdatedBy = "Mahmudul Hasan")
        )

        val expenses = listOf(
            ExpenseRecord("demo_exp_1", shopId, "EXP-00101", "Shop Rent", "Monthly Banani storefront rent", 1_500_000L, "BANK", ExpenseStatus.PAID.name, now - 2 * day, "RENT-NOV", lastUpdatedBy = "Demo Owner", paidPaisa = 1_500_000L),
            ExpenseRecord("demo_exp_2", shopId, "EXP-00102", "Electricity", "DESCO prepaid electricity meter top-up", 320_000L, "CASH", ExpenseStatus.PAID.name, now - day, "DESCO-881", lastUpdatedBy = "Mahmudul Hasan", paidPaisa = 320_000L),
            ExpenseRecord("demo_exp_3", shopId, "EXP-00103", "Internet", "Shop fiber broadband monthly bill", 150_000L, "BKASH", ExpenseStatus.SUBMITTED.name, now - 1_800_000L, "ISP-442", lastUpdatedBy = "Tanvir Ahmed", paidPaisa = 0L)
        )

        // Strictly balanced Chart of Accounts matching Opening + Sales + Purchases + Payments + Expenses
        // Verify: Assets = Cash(12,841,500) + Bank(23,868,100) + MFS(5,859,750) + AR(2,322,500) + Inv(24,522,000) + InputVAT(59,050) = 69,472,900
        // Expenses = COGS(2,344,000) + OpEx(1,820,000) = 4,164,000 -> Total Debits = 73,636,900
        // Liabilities + Equity + Revenue = AP(3,622,000) + OutputVAT(141,900) + Equity(67,035,000) + SalesRev(2,838,000) = 73,636,900!
        val balances = mapOf(
            ChartOfAccountsDefaults.CASH to 12_841_500L,
            ChartOfAccountsDefaults.BANK to 23_868_100L,
            ChartOfAccountsDefaults.MFS to 5_859_750L,
            ChartOfAccountsDefaults.AR to 2_322_500L,
            ChartOfAccountsDefaults.INVENTORY to 24_522_000L,
            ChartOfAccountsDefaults.INPUT_VAT to 59_050L,
            ChartOfAccountsDefaults.AP to 3_622_000L,
            ChartOfAccountsDefaults.OUTPUT_VAT to 141_900L,
            ChartOfAccountsDefaults.EQUITY to 67_035_000L,
            ChartOfAccountsDefaults.SALES_REVENUE to 2_838_000L,
            ChartOfAccountsDefaults.COGS to 2_344_000L,
            ChartOfAccountsDefaults.OPERATING_EXPENSE to 1_820_000L
        )
        val accounts = ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.map { spec ->
            LedgerAccount("acc_${spec.code}", shopId, spec.code, spec.name, spec.accountType.name, spec.subType, balances[spec.code] ?: 0L, true, lastUpdatedBy = "Demo Owner")
        }

        val journals = listOf(
            JournalEntry(
                id = "demo_je_7", shopId = shopId, entryNumber = "JE-00007", dateEpochMs = now - 3_600_000L,
                referenceType = "POS_SALE", referenceId = "demo_sale_3", description = "POS Sale INV-10023 — Walk-in Customer",
                status = "POSTED", totalDebitPaisa = 2_411_750L, totalCreditPaisa = 2_411_750L,
                lines = listOf(
                    JournalLine("1003", "Bkash", 1_359_750L, 0L),
                    JournalLine("4001", "Sales Revenue", 0L, 1_295_000L),
                    JournalLine("2100", "Output VAT Payable", 0L, 64_750L),
                    JournalLine("5001", "Cost of Goods Sold (COGS)", 1_052_000L, 0L),
                    JournalLine("1200", "Inventory Asset", 0L, 1_052_000L)
                ),
                idempotencyKey = "demo_je_7", lastUpdatedBy = "Demo Owner"
            ),
            JournalEntry(
                id = "demo_je_6", shopId = shopId, entryNumber = "JE-00006", dateEpochMs = now - day,
                referenceType = "EXPENSE", referenceId = "demo_exp_2", description = "Expense EXP-00102 — Electricity (CASH)",
                status = "POSTED", totalDebitPaisa = 320_000L, totalCreditPaisa = 320_000L,
                lines = listOf(
                    JournalLine("5100", "Operating Expenses", 320_000L, 0L),
                    JournalLine("1001", "Cash in Hand", 0L, 320_000L)
                ),
                idempotencyKey = "demo_je_6", lastUpdatedBy = "Mahmudul Hasan"
            ),
            JournalEntry(
                id = "demo_je_5", shopId = shopId, entryNumber = "JE-00005", dateEpochMs = now - day,
                referenceType = "VENDOR_PAYMENT", referenceId = "demo_pay_4", description = "Vendor Payment PAY-00412 — City Wholesale Distributors",
                status = "POSTED", totalDebitPaisa = 118_050L, totalCreditPaisa = 118_050L,
                lines = listOf(
                    JournalLine("2001", "Accounts Payable", 118_050L, 0L),
                    JournalLine("1002", "Bank Account", 0L, 118_050L)
                ),
                idempotencyKey = "demo_je_5", lastUpdatedBy = "Mahmudul Hasan"
            ),
            JournalEntry(
                id = "demo_je_4", shopId = shopId, entryNumber = "JE-00004", dateEpochMs = now - day,
                referenceType = "POS_SALE", referenceId = "demo_sale_2", description = "POS Sale INV-10022 — Karim Super Store",
                status = "POSTED", totalDebitPaisa = 1_694_650L, totalCreditPaisa = 1_694_650L,
                lines = listOf(
                    JournalLine("1002", "Bank Account", 486_150L, 0L),
                    JournalLine("1100", "Accounts Receivable", 472_500L, 0L),
                    JournalLine("4001", "Sales Revenue", 0L, 913_000L),
                    JournalLine("2100", "Output VAT Payable", 0L, 45_650L),
                    JournalLine("5001", "Cost of Goods Sold (COGS)", 736_000L, 0L),
                    JournalLine("1200", "Inventory Asset", 0L, 736_000L)
                ),
                idempotencyKey = "demo_je_4", lastUpdatedBy = "Tanvir Ahmed"
            ),
            JournalEntry(
                id = "demo_je_3", shopId = shopId, entryNumber = "JE-00003", dateEpochMs = now - 2 * day,
                referenceType = "EXPENSE", referenceId = "demo_exp_1", description = "Expense EXP-00101 — Shop Rent (BANK)",
                status = "POSTED", totalDebitPaisa = 1_500_000L, totalCreditPaisa = 1_500_000L,
                lines = listOf(
                    JournalLine("5100", "Operating Expenses", 1_500_000L, 0L),
                    JournalLine("1002", "Bank Account", 0L, 1_500_000L)
                ),
                idempotencyKey = "demo_je_3", lastUpdatedBy = "Demo Owner"
            ),
            JournalEntry(
                id = "demo_je_2b", shopId = shopId, entryNumber = "JE-00002B", dateEpochMs = now - 2 * day,
                referenceType = "VENDOR_BILL", referenceId = "demo_po_1", description = "Purchase & Vendor Bill PO-00412 — City Wholesale Distributors",
                status = "POSTED", totalDebitPaisa = 1_240_050L, totalCreditPaisa = 1_240_050L,
                lines = listOf(
                    JournalLine("1200", "Inventory Asset", 1_181_000L, 0L),
                    JournalLine("1300", "Input VAT Receivable", 59_050L, 0L),
                    JournalLine("2001", "Accounts Payable", 0L, 1_240_050L)
                ),
                idempotencyKey = "demo_je_2b", lastUpdatedBy = "Tanvir Ahmed"
            ),
            JournalEntry(
                id = "demo_je_2a", shopId = shopId, entryNumber = "JE-00002A", dateEpochMs = now - 2 * day,
                referenceType = "POS_SALE", referenceId = "demo_sale_1", description = "POS Sale INV-10021 — Farhana Akter",
                status = "POSTED", totalDebitPaisa = 1_217_500L, totalCreditPaisa = 1_217_500L,
                lines = listOf(
                    JournalLine("1001", "Cash in Hand", 661_500L, 0L),
                    JournalLine("4001", "Sales Revenue", 0L, 630_000L),
                    JournalLine("2100", "Output VAT Payable", 0L, 31_500L),
                    JournalLine("5001", "Cost of Goods Sold (COGS)", 556_000L, 0L),
                    JournalLine("1200", "Inventory Asset", 0L, 556_000L)
                ),
                idempotencyKey = "demo_je_2a", lastUpdatedBy = "Nusrat Jahan"
            ),
            JournalEntry(
                id = "demo_je_1", shopId = shopId, entryNumber = "JE-00001", dateEpochMs = now - 3 * day,
                referenceType = "OPENING", referenceId = shopId, description = "Opening Balances — Dhaka Smart Mart (Demo)",
                status = "POSTED", totalDebitPaisa = 69_535_000L, totalCreditPaisa = 69_535_000L,
                lines = listOf(
                    JournalLine("1001", "Cash in Hand", 12_500_000L, 0L),
                    JournalLine("1002", "Bank Account", 25_000_000L, 0L),
                    JournalLine("1003", "Bkash", 4_500_000L, 0L),
                    JournalLine("1100", "Accounts Receivable", 1_850_000L, 0L),
                    JournalLine("1200", "Inventory Asset", 25_685_000L, 0L),
                    JournalLine("2001", "Accounts Payable", 0L, 2_500_000L),
                    JournalLine("3001", "Owner's Equity", 0L, 67_035_000L)
                ),
                idempotencyKey = "demo_je_1", lastUpdatedBy = "Demo Owner"
            )
        )

        val saleMovements = sales.flatMap { s ->
            s.lines.mapIndexed { idx, l ->
                StockMovement(
                    id = "demo_mov_${s.id}_$idx", shopId = shopId, productId = l.productId, productName = l.productName,
                    movementType = "SALE_OUT", quantityDelta = -l.quantity, balanceAfter = 0L,
                    unitCostPaisa = l.unitCostPaisa, totalValuePaisa = l.quantity * l.unitCostPaisa,
                    locationFrom = s.locationName.ifBlank { "Main Store" }, locationTo = s.customerName,
                    referenceType = "POS_SALE", referenceId = s.id,
                    note = "POS Sale ${s.invoiceNumber}", dateEpochMs = s.dateEpochMs, createdAt = nowTs(s.dateEpochMs),
                    lastUpdatedBy = s.lastUpdatedBy
                )
            }
        }
        val purchaseMovements = purchases.filter { it.id == "demo_po_1" }.flatMap { po ->
            po.lines.mapIndexed { idx, l ->
                StockMovement(
                    id = "demo_mov_${po.id}_$idx", shopId = shopId, productId = l.productId, productName = l.productName,
                    movementType = "PURCHASE_IN", quantityDelta = l.receivedQty, balanceAfter = 0L,
                    unitCostPaisa = l.unitPricePaisa, totalValuePaisa = l.receivedQty * l.unitPricePaisa,
                    locationFrom = po.vendorName, locationTo = po.locationName.ifBlank { "Main Store" },
                    referenceType = "PURCHASE_RECEIPT", referenceId = po.id,
                    note = "Goods Receipt ${po.poNumber}", dateEpochMs = po.dateEpochMs, createdAt = nowTs(po.dateEpochMs),
                    lastUpdatedBy = po.lastUpdatedBy
                )
            }
        }
        val movements = saleMovements + purchaseMovements + products.map { p ->
            StockMovement(
                id = "demo_mov_${p.id}", shopId = shopId, productId = p.id, productName = p.name,
                movementType = "OPENING", quantityDelta = p.openingStock, balanceAfter = p.openingStock,
                unitCostPaisa = p.costPricePaisa, totalValuePaisa = p.openingStock * p.costPricePaisa,
                locationFrom = "Opening", locationTo = "Main Store", referenceType = "OPENING", referenceId = p.id,
                note = "Demo opening stock", dateEpochMs = now - 3 * day, createdAt = nowTs(now - 3 * day),
                lastUpdatedBy = p.lastUpdatedBy
            )
        }

        val (demoHash, demoSalt) = cachedDefaultDemoPassword
        val staff = listOf(
            StaffMember("staff_demo_1", shopId, "Demo Owner", "demo@ebusinessapp.app", "+880 1711-004580", UserRole.ADMIN.name, true, passwordHash = demoHash, passwordSalt = demoSalt, passwordUpdatedAtEpochMs = now, lastUpdatedBy = "Demo Owner"),
            StaffMember("staff_demo_2", shopId, "Tanvir Ahmed", "tanvir@smartmart.bd", "+880 1712-445566", UserRole.SHOP_MANAGER.name, true, passwordHash = demoHash, passwordSalt = demoSalt, passwordUpdatedAtEpochMs = now, lastUpdatedBy = "Demo Owner"),
            StaffMember("staff_demo_3", shopId, "Nusrat Jahan", "nusrat@smartmart.bd", "+880 1819-667788", UserRole.SALESPERSON.name, true, passwordHash = demoHash, passwordSalt = demoSalt, passwordUpdatedAtEpochMs = now, lastUpdatedBy = "Demo Owner"),
            StaffMember("staff_demo_4", shopId, "Mahmudul Hasan", "accounts@smartmart.bd", "+880 1719-112233", UserRole.ACCOUNTANT.name, true, passwordHash = demoHash, passwordSalt = demoSalt, passwordUpdatedAtEpochMs = now, lastUpdatedBy = "Demo Owner")
        )

        val logs = listOf(
            AuditLog("demo_aud_1", shopId, "demo_local_user", UserRole.ADMIN.name, "DEMO_SESSION_STARTED", "SETTINGS", shopId, "Started interactive local Demo Sandbox with balanced Dhaka Smart Mart data", nowTs(now), lastUpdatedBy = "Demo Owner")
        )

        shopsById[shopId] = ShopData(primaryShop, products, categories, movements, contacts, sales, purchases, payments, expenses, accounts, journals, logs, staff)

        // Second demo shop to demonstrate multi-shop isolation
        val branchId = "demo_shop_uttara"
        val branchShop = Shop(
            id = branchId, ownerId = "demo_local_user", shopName = "Uttara Express Branch (Demo)",
            address = "Sector 3, Jashimuddin Ave, Uttara, Dhaka", phone = "+880 1711-998877",
            currencyCode = "BDT", currencySymbol = "৳", timezone = "Asia/Dhaka", invoicePrefix = "UTT",
            defaultVatRateBps = 500, allowNegativeStock = false, requireExpenseApproval = true,
            financialYear = "2026-2027", seeded = true, rolePermissions = PermissionGuard.defaultRolePermissionsMap(),
            unitsOfMeasure = ShopMasterDefaults.DEFAULT_UNITS,
            locations = listOf("Main Store", "Warehouse A", "Showroom Counter"),
            paymentMethods = ShopMasterDefaults.DEFAULT_PAYMENT_METHODS,
            createdAt = nowTs(now - day), updatedAt = nowTs(now), lastUpdatedBy = "Demo Owner"
        )
        val branchAccounts = ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.map { spec ->
            val bal = when (spec.code) {
                ChartOfAccountsDefaults.CASH -> 5_000_000L
                ChartOfAccountsDefaults.EQUITY -> 5_000_000L
                else -> 0L
            }
            LedgerAccount("acc_${spec.code}", branchId, spec.code, spec.name, spec.accountType.name, spec.subType, bal, true, lastUpdatedBy = "Demo Owner")
        }
        val branchOpeningJe = JournalEntry(
            id = "demo_utt_je_1", shopId = branchId, entryNumber = "JE-00001", dateEpochMs = now - day,
            referenceType = "OPENING", referenceId = branchId, description = "Opening Balances — Uttara Express Branch (Demo)",
            status = "POSTED", totalDebitPaisa = 5_000_000L, totalCreditPaisa = 5_000_000L,
            lines = listOf(
                JournalLine("1001", "Cash in Hand", 5_000_000L, 0L),
                JournalLine("3001", "Owner's Equity", 0L, 5_000_000L)
            ),
            idempotencyKey = "demo_utt_je_1", lastUpdatedBy = "Demo Owner"
        )
        shopsById[branchId] = ShopData(
            shop = branchShop,
            categories = listOf(ProductCategory("cat_utt_1", branchId, "Express Essentials", "Quick retail essentials", lastUpdatedBy = "Demo Owner")),
            accounts = branchAccounts,
            journalEntries = listOf(branchOpeningJe),
            staff = listOf(StaffMember("staff_utt_1", branchId, "Demo Owner", "demo@ebusinessapp.app", "+880 1711-998877", UserRole.ADMIN.name, true, passwordHash = demoHash, passwordSalt = demoSalt, passwordUpdatedAtEpochMs = now, lastUpdatedBy = "Demo Owner")),
            auditLogs = listOf(AuditLog("aud_utt_1", branchId, "demo_local_user", UserRole.ADMIN.name, "CREATE_SHOP", "SETTINGS", branchId, "Initialized Uttara Express Branch", nowTs(now - day), lastUpdatedBy = "Demo Owner"))
        )
    }

    private fun currentData(): ShopData = shopsById[activeShopId] ?: shopsById.values.first()
    private fun updateCurrentData(transform: (ShopData) -> ShopData) {
        val cur = currentData()
        shopsById[cur.shop.id] = transform(cur)
    }

    private fun activeRole(): UserRole = UserRole.fromRaw(profile.activeRole)

    private fun applyJournal(data: ShopData, je: AccountingEngine.ValidatedJournal, refType: String, refId: String, desc: String, now: Long): ShopData {
        val deltas = mutableMapOf<String, Long>()
        for (line in je.lines) {
            val existing = data.accounts.firstOrNull { it.code == line.accountCode }
            val type = AccountType.fromRaw(
                existing?.accountType
                    ?: ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == line.accountCode }?.accountType?.name
                    ?: "ASSET"
            )
            deltas[line.accountCode] = (deltas[line.accountCode] ?: 0L) + AccountingEngine.computeAccountBalanceDelta(type, line.debitPaisa, line.creditPaisa)
        }
        val actor = currentActorName()
        val existingCodes = data.accounts.map { it.code }.toSet()
        val updatedExisting = data.accounts.map { acct ->
            val d = deltas[acct.code] ?: 0L
            if (d != 0L) acct.copy(balancePaisa = acct.balancePaisa + d, lastUpdatedBy = actor) else acct
        }
        val missingAccounts = deltas.keys
            .filter { it !in existingCodes }
            .map { code ->
                val defaultSpec = ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == code }
                val lineName = je.lines.firstOrNull { it.accountCode == code }?.accountName
                LedgerAccount(
                    id = code,
                    shopId = data.shop.id,
                    code = code,
                    name = defaultSpec?.name ?: lineName ?: "Account $code",
                    accountType = defaultSpec?.accountType?.name ?: AccountType.ASSET.name,
                    subType = defaultSpec?.subType ?: AccountType.ASSET.name,
                    balancePaisa = deltas[code] ?: 0L,
                    systemAccount = defaultSpec != null,
                    lastUpdatedBy = actor
                )
            }
        val updatedAccounts = (updatedExisting + missingAccounts).sortedBy { it.code }
        val entry = JournalEntry(
            id = "demo_je_${UUID.randomUUID().toString().take(8)}",
            shopId = data.shop.id,
            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
            dateEpochMs = now,
            referenceType = refType,
            referenceId = refId,
            description = desc.take(300),
            status = "POSTED",
            totalDebitPaisa = je.totalDebitPaisa,
            totalCreditPaisa = je.totalCreditPaisa,
            lines = je.lines.map { JournalLine(it.accountCode, it.accountName, it.debitPaisa, it.creditPaisa) },
            idempotencyKey = "demo_je_$now",
            lastUpdatedBy = actor
        )
        return data.copy(accounts = updatedAccounts, journalEntries = listOf(entry) + data.journalEntries)
    }

    private fun appendAudit(
        data: ShopData,
        action: String,
        module: String,
        entityId: String,
        summary: String,
        changeType: String = "",
        beforeSnapshot: String = "",
        afterSnapshot: String = "",
        reason: String = ""
    ): ShopData {
        val log = AuditLog(
            id = "aud_${UUID.randomUUID().toString().take(8)}",
            shopId = data.shop.id,
            actorUid = "demo_local_user",
            actorRole = activeRole().name,
            action = action.take(60),
            module = module.take(40),
            entityId = entityId.take(128),
            summary = summary.take(300),
            changeType = AuditTrailEngine.inferChangeType(action, changeType),
            beforeSnapshot = beforeSnapshot.take(400),
            afterSnapshot = afterSnapshot.take(400),
            reason = reason.trim().take(200),
            createdAt = nowTs(),
            lastUpdatedBy = currentActorName()
        )
        return data.copy(auditLogs = listOf(log) + data.auditLogs)
    }

    fun snapshot(previous: ErpUiState): ErpUiState {
        val data = currentData()
        val sortedProducts = data.products.sortedBy { it.name.lowercase() }
        val sortedContacts = data.contacts.sortedBy { it.name.lowercase() }
        return previous
            .withProducts(sortedProducts)
            .withContacts(sortedContacts)
            .copy(
                loading = false,
                errorMessage = null,
                isDemoMode = true,
                userProfile = profile,
                shops = shopsById.values.map { it.shop },
                activeShop = data.shop,
                activeRole = activeRole(),
                language = AppLanguage.fromRaw(profile.language),
                darkMode = profile.darkMode,
                categories = data.categories.sortedBy { it.name.lowercase() },
                stockMovements = data.stockMovements.sortedByDescending { it.dateEpochMs },
                sales = data.sales.sortedByDescending { it.dateEpochMs },
                purchases = data.purchases.sortedByDescending { it.dateEpochMs },
                payments = data.payments.sortedByDescending { it.dateEpochMs },
                expenses = data.expenses.sortedByDescending { it.dateEpochMs },
                accounts = data.accounts.sortedBy { it.code },
                journalEntries = data.journalEntries.sortedByDescending { it.dateEpochMs },
                auditLogs = data.auditLogs,
                staff = data.staff.sortedBy { it.name.lowercase() }
            )
    }

    // --- DEMO MUTATIONS (enforcing identical domain rules) ---

    fun setLanguage(lang: AppLanguage): Result<Unit> {
        profile = profile.copy(language = lang.name)
        return Result.success(Unit)
    }

    fun setDarkMode(enabled: Boolean): Result<Unit> {
        profile = profile.copy(darkMode = enabled)
        return Result.success(Unit)
    }

    fun switchRole(role: UserRole, requireAdminSession: Boolean = false): Result<Unit> = runCatching {
        if (requireAdminSession && activeRole() != UserRole.ADMIN) {
            error("Only an Admin can switch the active session role.")
        }
        profile = profile.copy(activeRole = role.name)
    }

    fun switchShop(shopId: String): Result<Unit> {
        if (shopsById.containsKey(shopId)) {
            activeShopId = shopId
            profile = profile.copy(activeShopId = shopId)
        }
        return Result.success(Unit)
    }

    fun createShop(name: String, address: String, phone: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SETTINGS, cur.shop.rolePermissions)
        require(name.isNotBlank()) { "Shop name is required." }
        val newId = "demo_shop_${UUID.randomUUID().toString().take(8)}"
        val actor = currentActorName()
        val newShop = Shop(
            id = newId, ownerId = "demo_local_user", shopName = name.trim(),
            address = address.trim(), phone = phone.trim(),
            rolePermissions = PermissionGuard.defaultRolePermissionsMap(),
            unitsOfMeasure = ShopMasterDefaults.DEFAULT_UNITS,
            locations = ShopMasterDefaults.DEFAULT_LOCATIONS,
            paymentMethods = ShopMasterDefaults.DEFAULT_PAYMENT_METHODS,
            createdAt = nowTs(), updatedAt = nowTs(), lastUpdatedBy = actor
        )
        val accts = ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.map {
            LedgerAccount("acc_${it.code}", newId, it.code, it.name, it.accountType.name, it.subType, 0L, true, lastUpdatedBy = actor)
        }
        val ownerStaff = listOf(
            StaffMember(
                id = "staff_owner",
                shopId = newId,
                name = profile.displayName.ifBlank { "Shop Owner" },
                email = profile.email,
                phone = phone.trim(),
                role = UserRole.ADMIN.name,
                active = true,
                lastUpdatedBy = actor
            )
        )
        shopsById[newId] = ShopData(
            shop = newShop,
            accounts = accts,
            staff = ownerStaff
        )
        activeShopId = newId
        profile = profile.copy(activeShopId = newId)
    }

    fun deleteShop(shopId: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SETTINGS, cur.shop.rolePermissions)
        if (shopsById.size <= 1) {
            error("Minimum 1 shop is required. Create another shop before deleting this one.")
        }
        if (!shopsById.containsKey(shopId)) {
            error("Shop not found.")
        }
        shopsById.remove(shopId)
        if (activeShopId == shopId) {
            val nextId = shopsById.keys.first()
            activeShopId = nextId
            profile = profile.copy(activeShopId = nextId)
        }
    }

    fun updateShopSettings(
        shopName: String, address: String, phone: String, prefix: String,
        vatBps: Int, allowNeg: Boolean, reqApproval: Boolean, fy: String, lockMs: Long
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SETTINGS, cur.shop.rolePermissions)
        require(shopName.isNotBlank()) { "Shop name is required." }
        updateCurrentData { d ->
            appendAudit(
                d.copy(
                    shop = d.shop.copy(
                        shopName = shopName.trim(), address = address.trim(), phone = phone.trim(),
                        invoicePrefix = prefix.trim().uppercase().ifBlank { "INV" },
                        defaultVatRateBps = vatBps.coerceIn(0, 5000),
                        allowNegativeStock = allowNeg, requireExpenseApproval = reqApproval,
                        financialYear = fy.ifBlank { "2026-2027" }, fiscalLockEpochMs = maxOf(0L, lockMs),
                        lastUpdatedBy = currentActorName()
                    )
                ),
                "UPDATE_SETTINGS", "SETTINGS", d.shop.id, "Updated shop settings"
            )
        }
    }

    fun updateRolePermissions(targetRole: UserRole, enabledPermissions: Set<Permission>): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        val merged = UserRole.entries.associate { role ->
            val perms = if (role == targetRole) {
                PermissionGuard.effectivePermissions(role, mapOf(role.name to enabledPermissions.map { it.name }))
            } else {
                PermissionGuard.effectivePermissions(role, cur.shop.rolePermissions)
            }
            role.name to perms.map { it.name }.sorted()
        }
        updateCurrentData { d ->
            appendAudit(
                d.copy(shop = d.shop.copy(rolePermissions = merged, lastUpdatedBy = currentActorName())),
                "CONFIGURE_ROLE_PERMISSIONS", "RBAC", targetRole.name,
                "Updated ${targetRole.label} permissions (${merged[targetRole.name]?.size ?: 0}/${Permission.entries.size})"
            )
        }
    }

    fun resetRolePermissions(): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        updateCurrentData { d ->
            appendAudit(
                d.copy(shop = d.shop.copy(rolePermissions = PermissionGuard.defaultRolePermissionsMap(), lastUpdatedBy = currentActorName())),
                "RESET_ROLE_PERMISSIONS", "RBAC", d.shop.id, "Reset role permissions to defaults"
            )
        }
    }

    fun addStaff(name: String, email: String, phone: String, staffRole: UserRole, initialPassword: String = ""): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        require(name.isNotBlank()) { "Staff name required." }
        val (hash, salt, updatedAtMs) = if (initialPassword.isNotEmpty()) {
            val err = PasswordHasher.validatePassword(initialPassword)
            require(err == null) { err ?: "Invalid password." }
            val (h, s) = PasswordHasher.hashPassword(initialPassword)
            Triple(h, s, System.currentTimeMillis())
        } else {
            Triple("", "", 0L)
        }
        val member = StaffMember(
            id = "staff_${UUID.randomUUID().toString().take(8)}",
            shopId = cur.shop.id,
            name = name.trim(),
            email = email.trim(),
            phone = phone.trim(),
            role = staffRole.name,
            active = true,
            passwordHash = hash,
            passwordSalt = salt,
            passwordUpdatedAtEpochMs = updatedAtMs,
            lastUpdatedBy = currentActorName()
        )
        updateCurrentData { d -> appendAudit(d.copy(staff = d.staff + member), "ADD_STAFF", "USERS", member.id, "Added ${member.name} as ${staffRole.label}") }
    }

    fun changeStaffPassword(staffId: String, staffName: String, newPassword: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        val err = PasswordHasher.validatePassword(newPassword)
        require(err == null) { err ?: "Invalid password." }
        val (hash, salt) = PasswordHasher.hashPassword(newPassword)
        val nowMs = System.currentTimeMillis()
        updateCurrentData { d ->
            appendAudit(
                d.copy(staff = d.staff.map {
                    if (it.id == staffId) it.copy(passwordHash = hash, passwordSalt = salt, passwordUpdatedAtEpochMs = nowMs, lastUpdatedBy = currentActorName()) else it
                }),
                "CHANGE_PASSWORD", "USERS", staffId, "Updated password for ${staffName.trim()}"
            )
        }
    }

    fun updateStaff(staffId: String, name: String, email: String, phone: String, staffRole: UserRole, active: Boolean): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        require(name.isNotBlank()) { "Staff name required." }
        val existing = cur.staff.firstOrNull { it.id == staffId }
        if (existing != null && UserRole.fromRaw(existing.role) == UserRole.ADMIN && existing.active) {
            val otherActiveAdmins = cur.staff.count {
                it.id != staffId && UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active
            }
            if ((staffRole != UserRole.ADMIN || !active) && otherActiveAdmins < 1) {
                error("Minimum 1 active Admin is required. Assign another Admin before changing or deactivating this account.")
            }
        }
        updateCurrentData { d ->
            appendAudit(
                d.copy(staff = d.staff.map { if (it.id == staffId) it.copy(name = name.trim(), email = email.trim(), phone = phone.trim(), role = staffRole.name, active = active, lastUpdatedBy = currentActorName()) else it }),
                "UPDATE_STAFF", "USERS", staffId, "Updated $name -> ${staffRole.label}"
            )
        }
    }

    fun deleteStaff(staffId: String, staffName: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_USERS, cur.shop.rolePermissions)
        val existing = cur.staff.firstOrNull { it.id == staffId }
        if (existing != null && UserRole.fromRaw(existing.role) == UserRole.ADMIN && existing.active) {
            val otherActiveAdmins = cur.staff.count {
                it.id != staffId && UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active
            }
            if (otherActiveAdmins < 1) {
                error("Minimum 1 active Admin is required. Cannot remove the last active Admin.")
            }
        }
        updateCurrentData { d ->
            appendAudit(d.copy(staff = d.staff.filterNot { it.id == staffId }), "DELETE_STAFF", "USERS", staffId, "Removed staff $staffName")
        }
    }

    fun addCategory(name: String, description: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_INVENTORY, cur.shop.rolePermissions)
        require(name.isNotBlank()) { "Category name required." }
        val cat = ProductCategory("cat_${UUID.randomUUID().toString().take(8)}", cur.shop.id, name.trim(), description.trim(), lastUpdatedBy = currentActorName())
        updateCurrentData { it.copy(categories = it.categories + cat) }
    }

    fun saveProduct(
        existingId: String?, name: String, sku: String, barcode: String, catId: String, catName: String,
        brand: String, unit: String, loc: String, purchasePaisa: Long, salesPaisa: Long,
        openingStock: Long, minStock: Long, active: Boolean
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_INVENTORY, cur.shop.rolePermissions)
        require(name.isNotBlank() && sku.isNotBlank()) { "Product name and SKU required." }
        val now = System.currentTimeMillis()
        val safeLoc = loc.trim().ifBlank { "Main Store" }
        val safeOpen = maxOf(0L, openingStock)
        if (existingId.isNullOrBlank()) {
            val id = "prod_${UUID.randomUUID().toString().take(8)}"
            val prod = Product(
                id, cur.shop.id, name.trim(), sku.trim().uppercase(), barcode.trim(),
                catId.ifBlank { "cat_general" }, catName.ifBlank { "General" }, brand.trim(),
                unit.ifBlank { "Pcs" }, safeLoc,
                purchasePaisa, salesPaisa, purchasePaisa, safeOpen, maxOf(0L, minStock),
                safeOpen, if (active) "ACTIVE" else "INACTIVE",
                locationStocks = mapOf(safeLoc to safeOpen),
                lastUpdatedBy = currentActorName()
            )
            updateCurrentData { d ->
                var next = d.copy(products = d.products + prod)
                if (safeOpen > 0L) {
                    val v = InventoryEngine.computeValuationPaisa(safeOpen, purchasePaisa)
                    next = next.copy(
                        stockMovements = listOf(StockMovement("mov_$id", d.shop.id, id, prod.name, "OPENING", safeOpen, safeOpen, purchasePaisa, v, "Opening", prod.locationName, "OPENING", id, "Opening stock", now, nowTs(now), lastUpdatedBy = currentActorName())) + next.stockMovements
                    )
                    if (v > 0L) {
                        val je = AccountingEngine.validateBalanced(listOf(
                            AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = v),
                            AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.EQUITY, "Owner's Equity", creditPaisa = v)
                        ))
                        next = applyJournal(next, je, "OPENING_STOCK", id, "Opening stock ${prod.name}", now)
                    }
                }
                appendAudit(next, "CREATE_PRODUCT", "INVENTORY", id, "Created ${prod.name}")
            }
        } else {
            updateCurrentData { d ->
                d.copy(products = d.products.map {
                    if (it.id == existingId) {
                        val locMap = it.normalizedLocationStocks().toMutableMap()
                        if (locMap.size <= 1 && it.locationName != safeLoc) {
                            locMap.clear()
                            locMap[safeLoc] = it.currentStock
                        } else if (!locMap.containsKey(safeLoc)) {
                            locMap[safeLoc] = 0L
                        }
                        it.copy(
                            name = name.trim(), sku = sku.trim().uppercase(), barcode = barcode.trim(),
                            categoryId = catId.ifBlank { it.categoryId }, categoryName = catName.ifBlank { it.categoryName },
                            brand = brand.trim(), unit = unit.ifBlank { "Pcs" }, locationName = safeLoc,
                            locationStocks = locMap,
                            purchasePricePaisa = purchasePaisa, salesPricePaisa = salesPaisa,
                            minStock = maxOf(0L, minStock), status = if (active) "ACTIVE" else "INACTIVE",
                            lastUpdatedBy = currentActorName()
                        )
                    } else it
                })
            }
        }
    }

    fun adjustOrTransferStock(
        product: Product,
        mode: String,
        quantity: Long,
        unitCostPaisa: Long,
        targetLocation: String,
        note: String,
        fromLocation: String = product.locationName
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_INVENTORY, cur.shop.rolePermissions)
        require(quantity > 0L) { "Quantity must be greater than zero." }
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val p = cur.products.firstOrNull { it.id == product.id } ?: error("Product not found")
        val locStocks = p.normalizedLocationStocks().toMutableMap()
        val allowNegOverride = cur.shop.allowNegativeStock &&
            PermissionGuard.hasPermission(activeRole(), Permission.OVERRIDE_NEGATIVE_STOCK, cur.shop.rolePermissions)

        updateCurrentData { d ->
            var next = d
            when (mode) {
                "IN" -> {
                    val destLoc = targetLocation.trim().ifBlank { p.locationName }
                    val cost = if (unitCostPaisa > 0L) unitCostPaisa else p.costPricePaisa
                    val res = InventoryEngine.applyStockIn(p.currentStock, p.costPricePaisa, quantity, cost)
                    locStocks[destLoc] = (locStocks[destLoc] ?: 0L) + quantity
                    next = next.copy(
                        products = next.products.map { if (it.id == p.id) it.copy(currentStock = res.newQuantity, costPricePaisa = res.newUnitCostPaisa, locationStocks = locStocks, lastUpdatedBy = currentActorName()) else it },
                        stockMovements = listOf(StockMovement("mov_${UUID.randomUUID().toString().take(8)}", d.shop.id, p.id, p.name, "ADJUSTMENT_IN", quantity, res.newQuantity, cost, res.movementValuePaisa, "Adjustment", destLoc, "ADJUSTMENT", p.id, note.ifBlank { "Stock In at $destLoc" }, now, nowTs(now), lastUpdatedBy = currentActorName())) + next.stockMovements
                    )
                    if (res.movementValuePaisa > 0L) next = applyJournal(next, AccountingEngine.buildStockAdjustmentJournal(res.movementValuePaisa, true), "STOCK_ADJUSTMENT", p.id, "Stock (+) ${p.name} [$destLoc]", now)
                }
                "OUT" -> {
                    val srcLoc = fromLocation.trim().ifBlank { p.locationName }
                    val srcAvail = locStocks[srcLoc] ?: 0L
                    if (!allowNegOverride && srcAvail < quantity) {
                        throw IllegalStateException("Insufficient stock at $srcLoc (available: $srcAvail, requested: $quantity).")
                    }
                    val res = InventoryEngine.applyStockOut(p.currentStock, p.costPricePaisa, quantity, d.shop.allowNegativeStock, activeRole(), d.shop.rolePermissions)
                    locStocks[srcLoc] = srcAvail - quantity
                    next = next.copy(
                        products = next.products.map { if (it.id == p.id) it.copy(currentStock = res.newQuantity, locationStocks = locStocks, lastUpdatedBy = currentActorName()) else it },
                        stockMovements = listOf(StockMovement("mov_${UUID.randomUUID().toString().take(8)}", d.shop.id, p.id, p.name, "ADJUSTMENT_OUT", -quantity, res.newQuantity, p.costPricePaisa, res.movementValuePaisa, srcLoc, "Write-off", "ADJUSTMENT", p.id, note.ifBlank { "Stock Out from $srcLoc" }, now, nowTs(now), lastUpdatedBy = currentActorName())) + next.stockMovements
                    )
                    if (res.movementValuePaisa > 0L) next = applyJournal(next, AccountingEngine.buildStockAdjustmentJournal(res.movementValuePaisa, false), "STOCK_ADJUSTMENT", p.id, "Stock (-) ${p.name} [$srcLoc]", now)
                }
                "TRANSFER" -> {
                    val srcLoc = fromLocation.trim().ifBlank { p.locationName }
                    val destLoc = targetLocation.trim().ifBlank { "Warehouse A" }
                    require(destLoc != srcLoc) { "Destination location must differ from source location." }
                    val srcAvail = locStocks[srcLoc] ?: 0L
                    if (!allowNegOverride && srcAvail < quantity) {
                        throw IllegalStateException("Insufficient stock at $srcLoc (available: $srcAvail, requested: $quantity).")
                    }
                    locStocks[srcLoc] = srcAvail - quantity
                    locStocks[destLoc] = (locStocks[destLoc] ?: 0L) + quantity
                    val primaryLoc = if ((locStocks[p.locationName] ?: 0L) <= 0L) destLoc else p.locationName
                    val v = InventoryEngine.computeValuationPaisa(quantity, p.costPricePaisa)
                    next = next.copy(
                        products = next.products.map { if (it.id == p.id) it.copy(locationName = primaryLoc, locationStocks = locStocks, lastUpdatedBy = currentActorName()) else it },
                        stockMovements = listOf(StockMovement("mov_${UUID.randomUUID().toString().take(8)}", d.shop.id, p.id, p.name, "TRANSFER_IN", quantity, p.currentStock, p.costPricePaisa, v, srcLoc, destLoc, "TRANSFER", p.id, note.ifBlank { "Transfer $quantity: $srcLoc → $destLoc" }, now, nowTs(now), lastUpdatedBy = currentActorName())) + next.stockMovements
                    )
                }
            }
            appendAudit(next, "STOCK_$mode", "INVENTORY", p.id, "$mode $quantity x ${p.name}")
        }
    }

    fun createSale(
        saleMode: String, customerId: String, customerName: String, lines: List<ErpTradeRepository.CartLineInput>,
        applyVat: Boolean, cashPaidPaisa: Long, bankPaidPaisa: Long, mfsPaidPaisa: Long, note: String,
        locationName: String = currentData().shop.effectiveLocations().firstOrNull() ?: "Main Store",
        customPayments: List<Pair<String, Long>> = emptyList(),
        referenceNumber: String = ""
    ): Result<String> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SALES, cur.shop.rolePermissions)
        require(lines.isNotEmpty()) { "Add at least one product." }
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)

        val safeLoc = locationName.trim().ifBlank { "Main Store" }
        val saleId = "demo_sale_${UUID.randomUUID().toString().take(8)}"
        val invoiceNo = "${cur.shop.invoicePrefix}-${(now % 100000L).toString().padStart(5, '0')}"

        val rawParts = if (customPayments.isNotEmpty()) {
            customPayments.filter { it.second > 0L }
        } else {
            buildList {
                if (cashPaidPaisa > 0L) add("CASH" to cashPaidPaisa)
                if (bankPaidPaisa > 0L) add("BANK" to bankPaidPaisa)
                if (mfsPaidPaisa > 0L) add("MFS" to mfsPaidPaisa)
            }
        }

        var subtotal = 0L; var discount = 0L; var cogs = 0L
        val builtLines = mutableListOf<SaleLine>()
        val updatedProducts = cur.products.associateBy { it.id }.toMutableMap()
        val newMovs = mutableListOf<StockMovement>()
        val allowNegOverride = cur.shop.allowNegativeStock &&
            PermissionGuard.hasPermission(activeRole(), Permission.OVERRIDE_NEGATIVE_STOCK, cur.shop.rolePermissions)

        lines.forEachIndexed { idx, input ->
            val prod = updatedProducts[input.productId] ?: error("Product not found")
            val sub = MoneyUtils.computeLineSubtotalPaisa(input.quantity, input.unitPricePaisa)
            val disc = input.discountPaisa.coerceIn(0L, sub)
            subtotal += sub; discount += disc
            builtLines += SaleLine(
                productId = prod.id,
                productName = prod.name,
                quantity = input.quantity,
                unitPricePaisa = input.unitPricePaisa,
                discountPaisa = disc,
                unitCostPaisa = prod.costPricePaisa,
                lineTotalPaisa = sub - disc,
                deliveredQty = if (saleMode == "POS") input.quantity else 0L
            )
            if (saleMode == "POS") {
                val locStocks = prod.normalizedLocationStocks().toMutableMap()
                val locAvail = locStocks[safeLoc] ?: 0L
                if (!allowNegOverride && locAvail < input.quantity) {
                    throw IllegalStateException("Insufficient stock for ${prod.name} at $safeLoc (available: $locAvail, requested: ${input.quantity}).")
                }
                val res = InventoryEngine.applyStockOut(prod.currentStock, prod.costPricePaisa, input.quantity, cur.shop.allowNegativeStock, activeRole(), cur.shop.rolePermissions)
                locStocks[safeLoc] = locAvail - input.quantity
                cogs += res.movementValuePaisa
                updatedProducts[prod.id] = prod.copy(currentStock = res.newQuantity, locationStocks = locStocks, lastUpdatedBy = currentActorName())
                newMovs += StockMovement("mov_${saleId}_$idx", cur.shop.id, prod.id, prod.name, "SALE_OUT", -input.quantity, res.newQuantity, prod.costPricePaisa, res.movementValuePaisa, safeLoc, "Customer", "POS_SALE", saleId, "POS $invoiceNo ($safeLoc)", now, nowTs(now), lastUpdatedBy = currentActorName())
            }
        }
        val net = subtotal - discount
        val vat = if (applyVat) MoneyUtils.computeVatPaisa(net, cur.shop.defaultVatRateBps) else 0L
        val total = net + vat
        val totalPaidIn = rawParts.sumOf { it.second }
        val paid = if (saleMode == "POS") totalPaidIn.coerceIn(0L, total) else 0L
        val due = if (saleMode == "POS") total - paid else total

        val adjustedParts = mutableListOf<Pair<String, Long>>()
        if (saleMode == "POS" && paid > 0L) {
            var rem = paid
            for ((c, amt) in rawParts) {
                if (rem <= 0L) break
                val alloc = minOf(amt, rem)
                if (alloc > 0L) {
                    adjustedParts.add(c to alloc)
                    rem -= alloc
                }
            }
        }
        val method = when {
            saleMode == "ORDER" || paid == 0L -> PaymentMethod.CREDIT.name
            adjustedParts.size > 1 || (paid > 0L && due > 0L) -> PaymentMethod.SPLIT.name
            adjustedParts.size == 1 -> adjustedParts.first().first
            else -> PaymentMethod.CASH.name
        }

        val defaultRefPrefix = if (saleMode == "POS") "POS-REF" else "SO-REF"
        val safeRef = referenceNumber.trim()
            .ifBlank { "$defaultRefPrefix-${(now % 100000L).toString().padStart(5, '0')}" }
            .take(60)

        val sale = SaleRecord(
            id = saleId, shopId = cur.shop.id, invoiceNumber = invoiceNo, saleMode = saleMode,
            status = if (saleMode == "POS") SaleStatus.INVOICED.name else SaleStatus.DRAFT.name,
            customerId = customerId.ifBlank { "walkin" }, customerName = customerName.ifBlank { "Walk-in Customer" },
            dateEpochMs = now, lines = builtLines, subtotalPaisa = subtotal, discountPaisa = discount,
            vatPaisa = vat, totalPaisa = total, paidPaisa = paid, duePaisa = due,
            cogsPaisa = if (saleMode == "POS") cogs else 0L, paymentMethod = method,
            delivered = saleMode == "POS", invoiced = saleMode == "POS",
            idempotencyKey = saleId, note = note, locationName = safeLoc,
            referenceNumber = safeRef,
            lastUpdatedBy = currentActorName()
        )

        updateCurrentData { d ->
            var next = d.copy(sales = listOf(sale) + d.sales)
            if (saleMode == "POS") {
                val debitMap = linkedMapOf<String, Long>()
                val newPays = adjustedParts.mapIndexed { idx, (mCode, amt) ->
                    val resolved = d.shop.resolvePaymentMethod(mCode)
                    debitMap[resolved.accountCode] = (debitMap[resolved.accountCode] ?: 0L) + amt
                    PaymentRecord("pay_${saleId}_$idx", d.shop.id, "RCV-${(now % 100000L)}", "CUSTOMER_RECEIPT", sale.customerId, sale.customerName, saleId, invoiceNo, "1100", resolved.accountCode, resolved.code, amt, now, "POS $invoiceNo (${resolved.label})", lastUpdatedBy = currentActorName())
                }
                next = next.copy(
                    products = updatedProducts.values.toList(),
                    stockMovements = newMovs + next.stockMovements,
                    payments = newPays + next.payments,
                    contacts = if (due > 0L && sale.customerId != "walkin") next.contacts.map { if (it.id == sale.customerId) it.copy(currentDuePaisa = it.currentDuePaisa + due, lastUpdatedBy = currentActorName()) else it } else next.contacts
                )
                val je = AccountingEngine.buildSaleInvoiceJournal(net, vat, 0L, 0L, 0L, due, cogs, includeCogs = true, customPaymentDebits = debitMap)
                next = applyJournal(next, je, "POS_SALE", saleId, "Quick POS $invoiceNo ($safeRef) [$safeLoc]", now)
            }
            appendAudit(next, if (saleMode == "POS") "COMPLETE_POS_SALE" else "CREATE_SALES_ORDER", "SALES", saleId, "${sale.saleTypeLabel()} $invoiceNo ($safeRef) [$safeLoc] (${MoneyUtils.formatBdt(total)})")
        }
        invoiceNo
    }

    fun advanceSalesOrder(
        saleId: String,
        action: String,
        customDeliveryQtys: Map<Int, Long> = emptyMap()
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SALES, cur.shop.rolePermissions)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val sale = cur.sales.firstOrNull { it.id == saleId } ?: error("Sale not found")
        updateCurrentData { d ->
            var next = d
            val actor = currentActorName()
            when (action) {
                "CONFIRM" -> next = next.copy(sales = next.sales.map { if (it.id == saleId) it.copy(status = SaleStatus.CONFIRMED.name, lastUpdatedBy = actor) else it })
                "CANCEL" -> {
                    require(!sale.delivered && sale.status != SaleStatus.PARTIAL_DELIVERED.name && !sale.invoiced) {
                        "Use Sales Return after delivery/invoicing."
                    }
                    next = next.copy(sales = next.sales.map { if (it.id == saleId) it.copy(status = SaleStatus.CANCELLED.name, lastUpdatedBy = actor) else it })
                }
                "DELIVER", "DELIVER_PARTIAL" -> {
                    require(
                        (sale.status == SaleStatus.CONFIRMED.name || sale.status == SaleStatus.PARTIAL_DELIVERED.name) && !sale.delivered
                    ) { "Confirm order before delivery." }
                    var deliveryCogs = 0L
                    var totalDeliverNow = 0L
                    var allDelivered = true
                    val prodMap = next.products.associateBy { it.id }.toMutableMap()
                    val movs = mutableListOf<StockMovement>()
                    val allowNegOverride = d.shop.allowNegativeStock &&
                        PermissionGuard.hasPermission(activeRole(), Permission.OVERRIDE_NEGATIVE_STOCK, d.shop.rolePermissions)
                    val newLines = sale.lines.mapIndexed { idx, line ->
                        val rem = maxOf(0L, line.quantity - line.deliveredQty)
                        val deliverNow = when {
                            rem == 0L -> 0L
                            action == "DELIVER_PARTIAL" -> (customDeliveryQtys[idx] ?: 0L).coerceIn(0L, rem)
                            else -> rem
                        }
                        if (line.deliveredQty + deliverNow < line.quantity) allDelivered = false
                        totalDeliverNow += deliverNow
                        if (deliverNow > 0L) {
                            val p = prodMap[line.productId] ?: error("Product ${line.productName} not found")
                            val loc = sale.locationName.ifBlank { p.locationName }
                            val locStocks = p.normalizedLocationStocks().toMutableMap()
                            val locAvail = locStocks[loc] ?: 0L
                            if (!allowNegOverride && locAvail < deliverNow) {
                                throw IllegalStateException("Insufficient stock for ${p.name} at $loc (available: $locAvail, requested: $deliverNow).")
                            }
                            val res = InventoryEngine.applyStockOut(p.currentStock, p.costPricePaisa, deliverNow, d.shop.allowNegativeStock, activeRole(), d.shop.rolePermissions)
                            locStocks[loc] = locAvail - deliverNow
                            deliveryCogs += res.movementValuePaisa
                            prodMap[p.id] = p.copy(currentStock = res.newQuantity, locationStocks = locStocks, lastUpdatedBy = actor)
                            movs += StockMovement(
                                "mov_del_${saleId}_${now}_$idx",
                                d.shop.id, p.id, p.name, "SALE_OUT", -deliverNow, res.newQuantity, p.costPricePaisa,
                                res.movementValuePaisa, loc, "Customer", "SALES_DELIVERY", saleId,
                                "Delivery ${sale.invoiceNumber} ($loc)",
                                now, nowTs(now), lastUpdatedBy = actor
                            )
                        }
                        line.copy(deliveredQty = line.deliveredQty + deliverNow)
                    }
                    require(totalDeliverNow > 0L) { "Select at least 1 unit to deliver." }
                    val delivPrefix = if (allDelivered) "Delivery" else "Partial Delivery"
                    val finalizedMovs = movs.map { m -> m.copy(note = "$delivPrefix ${sale.invoiceNumber} (${m.locationFrom})") }
                    next = next.copy(
                        products = prodMap.values.toList(),
                        stockMovements = finalizedMovs + next.stockMovements,
                        sales = next.sales.map {
                            if (it.id == saleId) it.copy(
                                lines = newLines,
                                status = if (allDelivered) SaleStatus.DELIVERED.name else SaleStatus.PARTIAL_DELIVERED.name,
                                delivered = allDelivered,
                                cogsPaisa = it.cogsPaisa + deliveryCogs,
                                lastUpdatedBy = actor
                            ) else it
                        }
                    )
                    if (deliveryCogs > 0L) {
                        next = applyJournal(
                            next,
                            AccountingEngine.buildDeliveryCogsJournal(deliveryCogs),
                            "SALES_DELIVERY",
                            saleId,
                            "COGS ${if (allDelivered) "Delivery" else "Partial Delivery"} ${sale.invoiceNumber}",
                            now
                        )
                    }
                }
                "INVOICE" -> {
                    require(sale.delivered && !sale.invoiced) { "Deliver order before invoicing." }
                    val je = AccountingEngine.buildSaleInvoiceJournal(sale.subtotalPaisa - sale.discountPaisa, sale.vatPaisa, 0L, 0L, 0L, sale.totalPaisa, 0L, includeCogs = false)
                    next = applyJournal(next, je, "SALES_INVOICE", saleId, "Credit Invoice ${sale.invoiceNumber}", now)
                    next = next.copy(
                        contacts = if (sale.customerId != "walkin") next.contacts.map { if (it.id == sale.customerId) it.copy(currentDuePaisa = it.currentDuePaisa + sale.totalPaisa, lastUpdatedBy = actor) else it } else next.contacts,
                        sales = next.sales.map { if (it.id == saleId) it.copy(status = SaleStatus.INVOICED.name, invoiced = true, duePaisa = sale.totalPaisa, lastUpdatedBy = actor) else it }
                    )
                }
            }
            appendAudit(next, "SALE_$action", "SALES", saleId, "$action on ${sale.invoiceNumber}")
        }
    }

    fun returnSale(saleId: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SALES, cur.shop.rolePermissions)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val sale = cur.sales.firstOrNull { it.id == saleId } ?: error("Sale not found")
        require(
            sale.status == SaleStatus.INVOICED.name ||
                sale.status == SaleStatus.DELIVERED.name ||
                sale.status == SaleStatus.PARTIAL_DELIVERED.name
        ) { "Only delivered/invoiced sales can be returned." }
        updateCurrentData { d ->
            val actor = currentActorName()
            val prodMap = d.products.associateBy { it.id }.toMutableMap()
            val movs = mutableListOf<StockMovement>()
            sale.lines.forEachIndexed { idx, line ->
                val qty = line.effectiveDeliveredQty(sale.delivered)
                if (qty <= 0L) return@forEachIndexed
                val p = prodMap[line.productId] ?: return@forEachIndexed
                val loc = sale.locationName.ifBlank { p.locationName }
                val locStocks = p.normalizedLocationStocks().toMutableMap()
                val res = InventoryEngine.applyStockIn(p.currentStock, p.costPricePaisa, qty, if (line.unitCostPaisa > 0L) line.unitCostPaisa else p.costPricePaisa)
                locStocks[loc] = (locStocks[loc] ?: 0L) + qty
                prodMap[p.id] = p.copy(currentStock = res.newQuantity, costPricePaisa = res.newUnitCostPaisa, locationStocks = locStocks, lastUpdatedBy = actor)
                movs += StockMovement("mov_sret_${saleId}_$idx", d.shop.id, p.id, p.name, "SALE_RETURN_IN", qty, res.newQuantity, res.newUnitCostPaisa, res.movementValuePaisa, "Customer", loc, "SALES_RETURN", saleId, "Return ${sale.invoiceNumber} ($loc)", now, nowTs(now), lastUpdatedBy = actor)
            }
            var next = d.copy(
                products = prodMap.values.toList(),
                stockMovements = movs + d.stockMovements,
                contacts = if (sale.invoiced && sale.duePaisa > 0L && sale.customerId != "walkin") d.contacts.map { if (it.id == sale.customerId) it.copy(currentDuePaisa = maxOf(0L, it.currentDuePaisa - sale.duePaisa), lastUpdatedBy = actor) else it } else d.contacts,
                sales = d.sales.map { if (it.id == saleId) it.copy(status = SaleStatus.RETURNED.name, duePaisa = 0L, lastUpdatedBy = actor) else it }
            )
            if (sale.invoiced) {
                val refundAcct = d.shop.resolvePaymentMethod(sale.paymentMethod).accountCode
                val je = AccountingEngine.buildSalesReturnJournal(sale.subtotalPaisa - sale.discountPaisa, sale.vatPaisa, refundAcct, sale.paidPaisa, sale.duePaisa, sale.cogsPaisa)
                next = applyJournal(next, je, "SALES_RETURN", saleId, "Sales Return ${sale.invoiceNumber}", now)
            } else if (sale.cogsPaisa > 0L) {
                val je = AccountingEngine.validateBalanced(listOf(
                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = sale.cogsPaisa),
                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.COGS, "Cost of Goods Sold", creditPaisa = sale.cogsPaisa)
                ))
                next = applyJournal(next, je, "SALES_RETURN", saleId, "Sales Return ${sale.invoiceNumber}", now)
            }
            appendAudit(next, "SALES_RETURN", "SALES", saleId, "Returned ${sale.invoiceNumber}")
        }
    }

    fun createPurchaseOrder(
        vendorId: String,
        vendorName: String,
        lines: List<ErpTradeRepository.PurchaseLineInput>,
        applyVat: Boolean,
        note: String,
        locationName: String = currentData().shop.effectiveLocations().firstOrNull() ?: "Main Store"
    ): Result<String> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_PURCHASES, cur.shop.rolePermissions)
        require(vendorId.isNotBlank() && lines.isNotEmpty()) { "Select vendor and at least one product." }
        val now = System.currentTimeMillis()
        val safeLoc = locationName.trim().ifBlank { "Main Store" }
        val poId = "demo_po_${UUID.randomUUID().toString().take(8)}"
        val poNo = "PO-${(now % 100000L).toString().padStart(5, '0')}"
        val built = lines.map { PurchaseLine(it.productId, it.productName, it.orderedQty, 0L, it.unitPricePaisa, MoneyUtils.computeLineSubtotalPaisa(it.orderedQty, it.unitPricePaisa)) }
        val sub = built.sumOf { it.lineTotalPaisa }
        val vat = if (applyVat) MoneyUtils.computeVatPaisa(sub, cur.shop.defaultVatRateBps) else 0L
        val po = PurchaseRecord(poId, cur.shop.id, poNo, PurchaseStatus.DRAFT.name, vendorId, vendorName, now, built, sub, vat, sub + vat, 0L, sub + vat, false, poId, note, locationName = safeLoc, lastUpdatedBy = currentActorName())
        updateCurrentData { d -> appendAudit(d.copy(purchases = listOf(po) + d.purchases), "CREATE_PO", "PURCHASE", poId, "Created $poNo [$safeLoc]") }
        poNo
    }

    fun processPurchaseAction(
        purchaseId: String,
        action: String,
        customReceiveQtys: Map<Int, Long> = emptyMap()
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_PURCHASES, cur.shop.rolePermissions)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val po = cur.purchases.firstOrNull { it.id == purchaseId } ?: error("Purchase Order not found")
        updateCurrentData { d ->
            val actor = currentActorName()
            var next = d
            when (action) {
                "CONFIRM" -> next = next.copy(purchases = next.purchases.map { if (it.id == purchaseId) it.copy(status = PurchaseStatus.CONFIRMED.name, lastUpdatedBy = actor) else it })
                "CANCEL" -> next = next.copy(purchases = next.purchases.map { if (it.id == purchaseId) it.copy(status = PurchaseStatus.CANCELLED.name, lastUpdatedBy = actor) else it })
                "RECEIVE_PARTIAL", "RECEIVE_ALL" -> {
                    require(po.status == PurchaseStatus.CONFIRMED.name || po.status == PurchaseStatus.PARTIAL_RECEIVED.name) {
                        "Confirm Purchase Order before receiving goods."
                    }
                    var recVal = 0L
                    var totalRecNow = 0L
                    var allDone = true
                    val prodMap = next.products.associateBy { it.id }.toMutableMap()
                    val movs = mutableListOf<StockMovement>()
                    val newLines = po.lines.mapIndexed { idx, line ->
                        val rem = maxOf(0L, line.orderedQty - line.receivedQty)
                        val qty = when {
                            rem == 0L -> 0L
                            action == "RECEIVE_PARTIAL" -> {
                                if (customReceiveQtys.isNotEmpty()) (customReceiveQtys[idx] ?: 0L).coerceIn(0L, rem)
                                else maxOf(1L, rem / 2L)
                            }
                            else -> rem
                        }
                        if (line.receivedQty + qty < line.orderedQty) allDone = false
                        totalRecNow += qty
                        if (qty > 0L) {
                            prodMap[line.productId]?.let { p ->
                                val loc = po.locationName.ifBlank { p.locationName }
                                val locStocks = p.normalizedLocationStocks().toMutableMap()
                                val wac = InventoryEngine.applyStockIn(p.currentStock, p.costPricePaisa, qty, line.unitPricePaisa)
                                locStocks[loc] = (locStocks[loc] ?: 0L) + qty
                                recVal += wac.movementValuePaisa
                                prodMap[p.id] = p.copy(currentStock = wac.newQuantity, costPricePaisa = wac.newUnitCostPaisa, purchasePricePaisa = line.unitPricePaisa, locationStocks = locStocks, lastUpdatedBy = actor)
                                movs += StockMovement("mov_rec_${purchaseId}_${now}_$idx", d.shop.id, p.id, p.name, "PURCHASE_IN", qty, wac.newQuantity, line.unitPricePaisa, wac.movementValuePaisa, po.vendorName, loc, "PURCHASE_RECEIPT", purchaseId, "Receipt ${po.poNumber} ($loc)", now, nowTs(now), lastUpdatedBy = actor)
                            }
                        }
                        line.copy(receivedQty = line.receivedQty + qty)
                    }
                    require(totalRecNow > 0L) { "Select at least 1 unit to receive." }
                    val recPrefix = if (allDone) "Receipt" else "Partial Receipt"
                    val finalizedMovs = movs.map { m -> m.copy(note = "$recPrefix ${po.poNumber} (${m.locationTo})") }
                    next = next.copy(
                        products = prodMap.values.toList(),
                        stockMovements = finalizedMovs + next.stockMovements,
                        purchases = next.purchases.map { if (it.id == purchaseId) it.copy(lines = newLines, status = if (allDone) PurchaseStatus.RECEIVED.name else PurchaseStatus.PARTIAL_RECEIVED.name, lastUpdatedBy = actor) else it }
                    )
                    if (recVal > 0L) next = applyJournal(next, AccountingEngine.buildPurchaseReceiptJournal(recVal), "PURCHASE_RECEIPT", purchaseId, "${if (allDone) "Goods Receipt" else "Partial Receipt"} ${po.poNumber}", now)
                }
                "BILL" -> {
                    require(!po.billed && po.status == PurchaseStatus.RECEIVED.name) {
                        "Receive all goods first before posting Vendor Bill."
                    }
                    next = applyJournal(next, AccountingEngine.buildVendorBillJournal(po.subtotalPaisa, po.vatPaisa, true), "VENDOR_BILL", purchaseId, "Vendor Bill ${po.poNumber}", now)
                    next = next.copy(
                        contacts = next.contacts.map { if (it.id == po.vendorId) it.copy(currentDuePaisa = it.currentDuePaisa + po.totalPaisa, lastUpdatedBy = actor) else it },
                        purchases = next.purchases.map { if (it.id == purchaseId) it.copy(status = PurchaseStatus.BILLED.name, billed = true, duePaisa = po.totalPaisa, lastUpdatedBy = actor) else it }
                    )
                }
                "RETURN" -> {
                    require(po.status == PurchaseStatus.RECEIVED.name || po.status == PurchaseStatus.BILLED.name) {
                        "Only received or billed purchases can be returned."
                    }
                    val allowNegOverride = d.shop.allowNegativeStock &&
                        PermissionGuard.hasPermission(activeRole(), Permission.OVERRIDE_NEGATIVE_STOCK, d.shop.rolePermissions)
                    val prodMap = next.products.associateBy { it.id }.toMutableMap()
                    val movs = mutableListOf<StockMovement>()
                    po.lines.forEachIndexed { idx, line ->
                        if (line.receivedQty <= 0L) return@forEachIndexed
                        val p = prodMap[line.productId] ?: return@forEachIndexed
                        val loc = po.locationName.ifBlank { p.locationName }
                        val locStocks = p.normalizedLocationStocks().toMutableMap()
                        val locAvail = locStocks[loc] ?: 0L
                        if (!allowNegOverride && locAvail < line.receivedQty) {
                            throw IllegalStateException("Insufficient stock for ${p.name} at $loc (available: $locAvail, return: ${line.receivedQty}).")
                        }
                        val out = InventoryEngine.applyStockOut(p.currentStock, p.costPricePaisa, line.receivedQty, d.shop.allowNegativeStock, activeRole(), d.shop.rolePermissions)
                        locStocks[loc] = locAvail - line.receivedQty
                        prodMap[p.id] = p.copy(currentStock = out.newQuantity, locationStocks = locStocks, lastUpdatedBy = actor)
                        movs += StockMovement("mov_pret_${purchaseId}_$idx", d.shop.id, p.id, p.name, "PURCHASE_RETURN_OUT", -line.receivedQty, out.newQuantity, p.costPricePaisa, out.movementValuePaisa, loc, po.vendorName, "PURCHASE_RETURN", purchaseId, "Return ${po.poNumber} ($loc)", now, nowTs(now), lastUpdatedBy = actor)
                    }
                    val refundAmount = if (po.billed) po.paidPaisa.coerceIn(0L, po.totalPaisa) else 0L
                    val apReduction = if (po.billed) po.duePaisa.coerceIn(0L, maxOf(0L, po.totalPaisa - refundAmount)) else 0L
                    val refundAcct = next.payments
                        .filter { it.referenceId == purchaseId && it.direction == "VENDOR_PAYMENT" }
                        .maxByOrNull { it.dateEpochMs }
                        ?.fromAccountCode?.ifBlank { ChartOfAccountsDefaults.CASH }
                        ?: ChartOfAccountsDefaults.CASH
                    next = next.copy(
                        products = prodMap.values.toList(),
                        stockMovements = movs + next.stockMovements,
                        contacts = if (po.billed && apReduction > 0L) next.contacts.map { if (it.id == po.vendorId) it.copy(currentDuePaisa = maxOf(0L, it.currentDuePaisa - apReduction), lastUpdatedBy = actor) else it } else next.contacts,
                        purchases = next.purchases.map { if (it.id == purchaseId) it.copy(status = PurchaseStatus.RETURNED.name, duePaisa = 0L, lastUpdatedBy = actor) else it }
                    )
                    next = applyJournal(
                        next,
                        AccountingEngine.buildPurchaseReturnJournal(
                            subtotalPaisa = po.subtotalPaisa,
                            inputVatPaisa = po.vatPaisa,
                            wasBilled = po.billed,
                            refundAccountCode = refundAcct,
                            refundAmountPaisa = refundAmount,
                            apReductionPaisa = apReduction
                        ),
                        "PURCHASE_RETURN",
                        purchaseId,
                        "Purchase Return ${po.poNumber}",
                        now
                    )
                }
            }
            appendAudit(next, "PO_$action", "PURCHASE", purchaseId, "$action on ${po.poNumber}")
        }
    }

    fun saveContact(existingId: String?, type: String, name: String, mobile: String, email: String, address: String, openingPaisa: Long, creditLimitPaisa: Long): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_CONTACTS, cur.shop.rolePermissions)
        require(name.isNotBlank()) { "Contact name required." }
        val actor = currentActorName()
        if (existingId.isNullOrBlank()) {
            val c = Contact("${if (type == "VENDOR") "vend" else "cust"}_${UUID.randomUUID().toString().take(8)}", cur.shop.id, type, name.trim(), mobile.trim(), email.trim(), address.trim(), maxOf(0L, openingPaisa), maxOf(0L, creditLimitPaisa), maxOf(0L, openingPaisa), lastUpdatedBy = actor)
            updateCurrentData { d -> appendAudit(d.copy(contacts = d.contacts + c), "CREATE_$type", "CONTACTS", c.id, "Added ${c.name}") }
        } else {
            updateCurrentData { d ->
                d.copy(contacts = d.contacts.map { if (it.id == existingId) it.copy(name = name.trim(), mobile = mobile.trim(), email = email.trim(), address = address.trim(), creditLimitPaisa = maxOf(0L, creditLimitPaisa), lastUpdatedBy = actor) else it })
            }
        }
    }

    fun collectCustomerPayment(contactId: String, contactName: String, saleId: String?, methodCode: String, amountPaisa: Long, note: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.COLLECT_CUSTOMER_PAYMENT, cur.shop.rolePermissions)
        require(amountPaisa > 0L) { "Amount must be positive." }
        val resolved = cur.shop.resolvePaymentMethod(methodCode)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val payId = "pay_${UUID.randomUUID().toString().take(8)}"
        updateCurrentData { d ->
            val actor = currentActorName()
            val pay = PaymentRecord(payId, d.shop.id, "RCV-${(now % 100000L)}", "CUSTOMER_RECEIPT", contactId, contactName, saleId ?: "", saleId ?: "ON-ACCOUNT", "1100", resolved.accountCode, resolved.code, amountPaisa, now, note, lastUpdatedBy = actor)
            var next = d.copy(
                payments = listOf(pay) + d.payments,
                contacts = d.contacts.map { if (it.id == contactId) it.copy(currentDuePaisa = maxOf(0L, it.currentDuePaisa - amountPaisa), lastUpdatedBy = actor) else it },
                sales = if (saleId != null) d.sales.map { s ->
                    if (s.id == saleId) {
                        val newMethod = when {
                            s.paidPaisa == 0L || s.paymentMethod == "CREDIT" -> resolved.code
                            s.paymentMethod.equals(resolved.code, ignoreCase = true) -> s.paymentMethod
                            else -> "SPLIT"
                        }
                        s.copy(
                            paidPaisa = s.paidPaisa + amountPaisa,
                            duePaisa = maxOf(0L, s.duePaisa - amountPaisa),
                            paymentMethod = newMethod,
                            lastUpdatedBy = actor
                        )
                    } else s
                } else d.sales
            )
            next = applyJournal(next, AccountingEngine.buildCustomerPaymentJournal(resolved.accountCode, amountPaisa), "CUSTOMER_PAYMENT", payId, "Receipt (${resolved.label}) from $contactName", now)
            appendAudit(next, "CUSTOMER_RECEIPT", "ACCOUNTING", payId, "Collected ${MoneyUtils.formatBdt(amountPaisa)} via ${resolved.label} from $contactName")
        }
    }

    fun payVendor(vendorId: String, vendorName: String, purchaseId: String?, methodCode: String, amountPaisa: Long, note: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_PURCHASES, cur.shop.rolePermissions)
        require(amountPaisa > 0L) { "Amount must be positive." }
        val resolved = cur.shop.resolvePaymentMethod(methodCode)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val payId = "pay_${UUID.randomUUID().toString().take(8)}"
        updateCurrentData { d ->
            val actor = currentActorName()
            val pay = PaymentRecord(payId, d.shop.id, "PAY-${(now % 100000L)}", "VENDOR_PAYMENT", vendorId, vendorName, purchaseId ?: "", purchaseId ?: "ON-ACCOUNT", resolved.accountCode, "2001", resolved.code, amountPaisa, now, note, lastUpdatedBy = actor)
            var next = d.copy(
                payments = listOf(pay) + d.payments,
                contacts = d.contacts.map { if (it.id == vendorId) it.copy(currentDuePaisa = maxOf(0L, it.currentDuePaisa - amountPaisa), lastUpdatedBy = actor) else it },
                purchases = if (purchaseId != null) d.purchases.map { if (it.id == purchaseId) it.copy(paidPaisa = it.paidPaisa + amountPaisa, duePaisa = maxOf(0L, it.duePaisa - amountPaisa), lastUpdatedBy = actor) else it } else d.purchases
            )
            next = applyJournal(next, AccountingEngine.buildVendorPaymentJournal(resolved.accountCode, amountPaisa), "VENDOR_PAYMENT", payId, "Payment (${resolved.label}) to $vendorName", now)
            appendAudit(next, "VENDOR_PAYMENT", "PURCHASE", payId, "Paid ${MoneyUtils.formatBdt(amountPaisa)} via ${resolved.label} to $vendorName")
        }
    }

    fun transferFunds(fromMethodCode: String, toMethodCode: String, amountPaisa: Long, note: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_ACCOUNTING, cur.shop.rolePermissions)
        val from = cur.shop.resolvePaymentMethod(fromMethodCode)
        val to = cur.shop.resolvePaymentMethod(toMethodCode)
        require(from.accountCode != to.accountCode) { "Select payment methods linked to different ledger accounts." }
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val id = "trf_${UUID.randomUUID().toString().take(8)}"
        updateCurrentData { d ->
            val pay = PaymentRecord(id, d.shop.id, "TRF-${(now % 100000L)}", "INTERNAL_TRANSFER", "", "${from.label} → ${to.label}", "", "TRF", from.accountCode, to.accountCode, to.code, amountPaisa, now, note, lastUpdatedBy = currentActorName())
            val next = applyJournal(d.copy(payments = listOf(pay) + d.payments), AccountingEngine.buildInternalTransferJournal(from.accountCode, to.accountCode, amountPaisa), "INTERNAL_TRANSFER", id, "Transfer ${from.label} → ${to.label}", now)
            appendAudit(next, "INTERNAL_TRANSFER", "ACCOUNTING", id, "Transferred ${MoneyUtils.formatBdt(amountPaisa)}")
        }
    }

    fun createExpense(
        category: String,
        description: String,
        amountPaisa: Long,
        paymentMethod: String,
        receiptRef: String,
        payNow: Boolean,
        initialPaidPaisa: Long? = null
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.CREATE_EXPENSE, cur.shop.rolePermissions)
        require(amountPaisa > 0L) { "Expense amount must be positive." }
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val id = "exp_${UUID.randomUUID().toString().take(8)}"
        val canAuto = payNow && (!cur.shop.requireExpenseApproval || PermissionGuard.hasPermission(activeRole(), Permission.APPROVE_EXPENSE, cur.shop.rolePermissions))
        val targetPaid = when {
            !canAuto -> 0L
            paymentMethod.equals("UNPAID", ignoreCase = true) -> 0L
            else -> (initialPaidPaisa ?: amountPaisa).coerceIn(0L, amountPaisa)
        }
        val status = when {
            !canAuto -> ExpenseStatus.SUBMITTED.name
            targetPaid <= 0L -> ExpenseStatus.UNPAID.name
            targetPaid >= amountPaisa -> ExpenseStatus.PAID.name
            else -> ExpenseStatus.PARTIAL_PAID.name
        }
        val storedMethod = when {
            canAuto && targetPaid <= 0L -> "UNPAID"
            paymentMethod.isBlank() -> "CASH"
            else -> paymentMethod
        }
        val exp = ExpenseRecord(
            id = id,
            shopId = cur.shop.id,
            expenseNumber = "EXP-${(now % 100000L)}",
            category = category,
            description = description,
            amountPaisa = amountPaisa,
            paymentMethod = storedMethod,
            status = status,
            dateEpochMs = now,
            receiptRef = receiptRef,
            idempotencyKey = id,
            lastUpdatedBy = currentActorName(),
            paidPaisa = targetPaid
        )
        updateCurrentData { d ->
            var next = d.copy(expenses = listOf(exp) + d.expenses)
            if (canAuto) {
                val resolvedPay = if (targetPaid > 0L) d.shop.resolvePaymentMethod(storedMethod) else null
                val je = AccountingEngine.buildPartialExpenseJournal(
                    totalAmountPaisa = amountPaisa,
                    paidPaisa = targetPaid,
                    paymentAccountCode = resolvedPay?.accountCode,
                    paymentAccountLabel = resolvedPay?.label
                )
                next = applyJournal(next, je, "EXPENSE", id, "Expense $category", now)
            }
            appendAudit(next, "CREATE_EXPENSE", "EXPENSES", id, "$category (${MoneyUtils.formatBdt(amountPaisa)}, Paid ${MoneyUtils.formatBdt(targetPaid)}) [$status]")
        }
    }

    fun advanceExpense(
        expenseId: String,
        action: String,
        methodCode: String,
        payAmountPaisa: Long? = null
    ): Result<Unit> = runCatching {
        val cur = currentData()
        when (action) {
            "APPROVE", "REJECT" -> PermissionGuard.requirePermission(activeRole(), Permission.APPROVE_EXPENSE, cur.shop.rolePermissions)
            "PAY" -> PermissionGuard.requirePermission(activeRole(), Permission.PAY_EXPENSE, cur.shop.rolePermissions)
        }
        val resolved = cur.shop.resolvePaymentMethod(methodCode)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val exp = cur.expenses.firstOrNull { it.id == expenseId } ?: error("Expense not found")
        updateCurrentData { d ->
            val actor = currentActorName()
            var next = d
            var auditMsg = "$action on ${exp.expenseNumber}"
            when (action) {
                "APPROVE" -> {
                    require(exp.status == ExpenseStatus.SUBMITTED.name || exp.status == ExpenseStatus.DRAFT.name) {
                        "Only submitted expenses can be approved."
                    }
                    next = next.copy(expenses = next.expenses.map { if (it.id == expenseId) it.copy(status = ExpenseStatus.APPROVED.name, lastUpdatedBy = actor) else it })
                }
                "REJECT" -> {
                    require(exp.status != ExpenseStatus.PAID.name && exp.status != ExpenseStatus.PARTIAL_PAID.name) {
                        "Paid or partially paid expenses cannot be rejected."
                    }
                    next = next.copy(expenses = next.expenses.map { if (it.id == expenseId) it.copy(status = ExpenseStatus.REJECTED.name, lastUpdatedBy = actor) else it })
                }
                "PAY" -> {
                    require(
                        exp.status == ExpenseStatus.APPROVED.name ||
                            exp.status == ExpenseStatus.UNPAID.name ||
                            exp.status == ExpenseStatus.PARTIAL_PAID.name
                    ) {
                        "Approve expense before posting payment."
                    }
                    val oldPaid = exp.effectivePaidPaisa()
                    val remainingDue = maxOf(0L, exp.amountPaisa - oldPaid)
                    require(remainingDue > 0L) { "Expense is already fully paid." }
                    val actualPay = (payAmountPaisa ?: remainingDue).coerceAtMost(remainingDue)
                    require(actualPay > 0L) { "Payment amount must be greater than 0." }
                    val newPaid = oldPaid + actualPay
                    val newDue = maxOf(0L, exp.amountPaisa - newPaid)
                    val newStatus = if (newDue == 0L) ExpenseStatus.PAID.name else ExpenseStatus.PARTIAL_PAID.name
                    val newMethod = when {
                        oldPaid == 0L || exp.paymentMethod.isBlank() || exp.paymentMethod.equals("UNPAID", ignoreCase = true) -> resolved.code
                        exp.paymentMethod.equals(resolved.code, ignoreCase = true) -> exp.paymentMethod
                        else -> "SPLIT"
                    }
                    val je = if (exp.status == ExpenseStatus.APPROVED.name) {
                        AccountingEngine.buildPartialExpenseJournal(
                            totalAmountPaisa = exp.amountPaisa,
                            paidPaisa = actualPay,
                            paymentAccountCode = resolved.accountCode,
                            paymentAccountLabel = resolved.label
                        )
                    } else {
                        AccountingEngine.validateBalanced(
                            listOf(
                                AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.AP, AccountingEngine.accountNameForCode(ChartOfAccountsDefaults.AP), debitPaisa = actualPay),
                                AccountingEngine.DraftJournalLine(resolved.accountCode, resolved.label, creditPaisa = actualPay)
                            )
                        )
                    }
                    val payTag = if (newDue > 0L) "Partial payment" else "Paid"
                    auditMsg = "$payTag ${MoneyUtils.formatBdt(actualPay)} on ${exp.expenseNumber} via ${resolved.label} [$newStatus]"
                    next = applyJournal(
                        next.copy(
                            expenses = next.expenses.map {
                                if (it.id == expenseId) it.copy(
                                    status = newStatus,
                                    paidPaisa = newPaid,
                                    paymentMethod = newMethod,
                                    lastUpdatedBy = actor
                                ) else it
                            }
                        ),
                        je,
                        "EXPENSE_PAYMENT",
                        expenseId,
                        "$payTag ${MoneyUtils.formatBdt(actualPay)} on ${exp.expenseNumber} via ${resolved.label}",
                        now
                    )
                }
            }
            appendAudit(next, "EXPENSE_$action", "EXPENSES", expenseId, auditMsg)
        }
    }

    fun postManualJournal(debitCode: String, creditCode: String, amountPaisa: Long, description: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_ACCOUNTING, cur.shop.rolePermissions)
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val debitName = cur.accounts.firstOrNull { it.code == debitCode }?.name ?: AccountingEngine.accountNameForCode(debitCode)
        val creditName = cur.accounts.firstOrNull { it.code == creditCode }?.name ?: AccountingEngine.accountNameForCode(creditCode)
        val je = AccountingEngine.validateBalanced(listOf(
            AccountingEngine.DraftJournalLine(debitCode, debitName, debitPaisa = amountPaisa),
            AccountingEngine.DraftJournalLine(creditCode, creditName, creditPaisa = amountPaisa)
        ))
        updateCurrentData { d ->
            val next = applyJournal(d, je, "MANUAL", "manual_$now", description, now)
            appendAudit(next, "POST_MANUAL_JOURNAL", "ACCOUNTING", "manual_$now", "Posted manual journal: $description")
        }
    }

    fun reverseJournalEntry(entry: JournalEntry): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.REVERSE_JOURNAL, cur.shop.rolePermissions)
        require(entry.status == "POSTED") { "Only POSTED entries can be reversed." }
        val now = System.currentTimeMillis()
        AccountingEngine.checkFiscalLock(now, cur.shop.fiscalLockEpochMs)
        val revJe = AccountingEngine.buildReversalJournal(entry.lines.map { AccountingEngine.DraftJournalLine(it.accountCode, it.accountName, it.debitPaisa, it.creditPaisa) })
        updateCurrentData { d ->
            val withRev = applyJournal(d, revJe, "REVERSAL", entry.id, "Reversal of ${entry.entryNumber}", now)
            val revId = withRev.journalEntries.first().id
            appendAudit(
                withRev.copy(journalEntries = withRev.journalEntries.map { if (it.id == entry.id) it.copy(status = "REVERSED", reversedByEntryId = revId, lastUpdatedBy = currentActorName()) else it }),
                "REVERSE_JOURNAL", "ACCOUNTING", entry.id, "Reversed ${entry.entryNumber}"
            )
        }
    }

    // --- CHART OF ACCOUNTS ADD & REMOVE ---

    fun addLedgerAccount(code: String, name: String, accountType: AccountType, subType: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_ACCOUNTING, cur.shop.rolePermissions)
        val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9_\\-]"), "")
        require(cleanCode.length in 1..20) { "Account code must be 1–20 alphanumeric chars." }
        require(name.trim().isNotBlank()) { "Account name is required." }
        require(cur.accounts.none { it.code.equals(cleanCode, ignoreCase = true) }) { "Account code $cleanCode already exists." }
        val acct = LedgerAccount(
            id = "acc_$cleanCode",
            shopId = cur.shop.id,
            code = cleanCode,
            name = name.trim(),
            accountType = accountType.name,
            subType = subType.trim().uppercase().ifBlank { accountType.name },
            balancePaisa = 0L,
            systemAccount = false,
            lastUpdatedBy = currentActorName()
        )
        updateCurrentData { d ->
            appendAudit(d.copy(accounts = d.accounts + acct), "ADD_ACCOUNT", "ACCOUNTING", acct.id, "Added custom account $cleanCode — ${acct.name}")
        }
    }

    fun renameLedgerAccount(accountId: String, newName: String, reason: String = ""): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_ACCOUNTING, cur.shop.rolePermissions)
        val cleanName = newName.trim()
        require(cleanName.length in 2..80) { "Account name required." }
        val acct = cur.accounts.firstOrNull { it.id == accountId } ?: error("Account not found.")
        val updated = acct.copy(name = cleanName, lastUpdatedBy = currentActorName())
        updateCurrentData { d ->
            appendAudit(
                data = d.copy(accounts = d.accounts.map { if (it.id == accountId) updated else it }),
                action = "RENAME_ACCOUNT",
                module = "ACCOUNTING",
                entityId = accountId,
                summary = "Renamed ledger account ${acct.code}: ${acct.name} -> $cleanName",
                changeType = "MODIFIED",
                beforeSnapshot = AuditTrailEngine.accountSnapshot(acct),
                afterSnapshot = AuditTrailEngine.accountSnapshot(updated),
                reason = reason
            )
        }
    }

    fun updateExpense(
        expenseId: String,
        description: String,
        receiptRef: String,
        paymentMethod: String,
        reason: String = ""
    ): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.CREATE_EXPENSE, cur.shop.rolePermissions)
        val cleanDesc = description.trim()
        require(cleanDesc.isNotBlank()) { "Expense description required." }
        val exp = cur.expenses.firstOrNull { it.id == expenseId } ?: error("Expense not found.")
        val updated = exp.copy(
            description = cleanDesc,
            receiptRef = receiptRef.trim(),
            paymentMethod = paymentMethod.trim().ifBlank { exp.paymentMethod },
            lastUpdatedBy = currentActorName()
        )
        updateCurrentData { d ->
            appendAudit(
                data = d.copy(expenses = d.expenses.map { if (it.id == expenseId) updated else it }),
                action = "UPDATE_EXPENSE",
                module = "EXPENSES",
                entityId = expenseId,
                summary = "Updated expense ${exp.expenseNumber}: $cleanDesc",
                changeType = "MODIFIED",
                beforeSnapshot = AuditTrailEngine.expenseSnapshot(exp),
                afterSnapshot = AuditTrailEngine.expenseSnapshot(updated),
                reason = reason
            )
        }
    }

    fun deleteLedgerAccount(accountId: String, reason: String = ""): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_ACCOUNTING, cur.shop.rolePermissions)
        val acct = cur.accounts.firstOrNull { it.id == accountId } ?: error("Account not found.")
        val hasJournalTx = cur.journalEntries.any { je ->
            je.lines.any { it.accountCode.equals(acct.code, ignoreCase = true) }
        }
        require(!hasJournalTx) {
            "Cannot delete '${acct.name}' (${acct.code}) because it has existing journal transactions."
        }
        val hasPaymentTx = cur.payments.any { p ->
            p.fromAccountCode.equals(acct.code, ignoreCase = true) ||
                p.toAccountCode.equals(acct.code, ignoreCase = true)
        }
        require(!hasPaymentTx) {
            "Cannot delete '${acct.name}' (${acct.code}) because it is used in existing payment transactions."
        }
        require(acct.balancePaisa == 0L) { "Account '${acct.name}' has a non-zero balance (${MoneyUtils.formatBdt(acct.balancePaisa)})." }
        updateCurrentData { d ->
            appendAudit(
                data = d.copy(accounts = d.accounts.filterNot { it.id == accountId }),
                action = "DELETE_ACCOUNT",
                module = "ACCOUNTING",
                entityId = accountId,
                summary = "Deleted ledger account ${acct.code} — ${acct.name}",
                changeType = "DELETED",
                beforeSnapshot = AuditTrailEngine.accountSnapshot(acct),
                reason = reason
            )
        }
    }

    // --- MASTER SETUP: PAYMENT METHODS, UoM, LOCATIONS ---

    fun addPaymentMethod(label: String, code: String, accountCode: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SETTINGS, cur.shop.rolePermissions)
        val cleanLabel = label.trim()
        require(cleanLabel.isNotBlank()) { "Payment method name is required." }
        val cleanCode = code.trim().ifBlank { cleanLabel }.uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(30)
        val list = cur.shop.effectivePaymentMethods()
        require(list.none { it.code.equals(cleanCode, ignoreCase = true) }) { "Payment method '$cleanCode' already exists." }
        val safeAcct = accountCode.trim().ifBlank { ChartOfAccountsDefaults.CASH }
        val updated = list + CustomPaymentMethod(cleanCode, cleanLabel, safeAcct, false)
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(paymentMethods = updated, lastUpdatedBy = currentActorName())), "ADD_PAYMENT_METHOD", "SETTINGS", cleanCode, "Added payment method $cleanLabel ($cleanCode)")
        }
    }

    fun removePaymentMethod(code: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_SETTINGS, cur.shop.rolePermissions)
        val list = cur.shop.effectivePaymentMethods()
        require(list.size > 1) { "At least one payment method must remain." }
        val target = list.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: error("Payment method not found.")
        val inSales = cur.sales.any {
            it.paymentMethod.equals(target.code, ignoreCase = true) ||
                it.paymentMethod.equals(target.label, ignoreCase = true)
        }
        val inPayments = cur.payments.any {
            it.method.equals(target.code, ignoreCase = true) ||
                it.method.equals(target.label, ignoreCase = true)
        }
        val inExpenses = cur.expenses.any {
            it.paymentMethod.equals(target.code, ignoreCase = true) ||
                it.paymentMethod.equals(target.label, ignoreCase = true)
        }
        require(!inSales && !inPayments && !inExpenses) {
            "Cannot delete '${target.label}' because it is already used in existing transactions."
        }
        val updated = list.filterNot { it.code.equals(code, ignoreCase = true) }
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(paymentMethods = updated, lastUpdatedBy = currentActorName())), "REMOVE_PAYMENT_METHOD", "SETTINGS", code, "Removed payment method $code")
        }
    }

    fun addUnitOfMeasure(unitName: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_INVENTORY, cur.shop.rolePermissions)
        val clean = unitName.trim()
        require(clean.length in 1..30) { "Unit name required." }
        val list = cur.shop.effectiveUnits()
        require(list.none { it.equals(clean, ignoreCase = true) }) { "Unit '$clean' already exists." }
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(unitsOfMeasure = list + clean, lastUpdatedBy = currentActorName())), "ADD_UOM", "INVENTORY", clean, "Added unit '$clean'")
        }
    }

    fun removeUnitOfMeasure(unitName: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_INVENTORY, cur.shop.rolePermissions)
        val list = cur.shop.effectiveUnits()
        require(list.size > 1) { "At least one unit must remain." }
        val inProducts = cur.products.any { it.unit.equals(unitName, ignoreCase = true) }
        require(!inProducts) {
            "Cannot delete unit '$unitName' because it is used by existing products or transactions."
        }
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(unitsOfMeasure = list.filterNot { it.equals(unitName, ignoreCase = true) }, lastUpdatedBy = currentActorName())), "REMOVE_UOM", "INVENTORY", unitName, "Removed unit '$unitName'")
        }
    }

    fun addLocation(locationName: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.MANAGE_INVENTORY, cur.shop.rolePermissions)
        val clean = locationName.trim()
        require(clean.length in 1..80) { "Location name required." }
        val list = cur.shop.effectiveLocations()
        require(list.none { it.equals(clean, ignoreCase = true) }) { "Location '$clean' already exists." }
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(locations = list + clean, lastUpdatedBy = currentActorName())), "ADD_LOCATION", "INVENTORY", clean, "Added location '$clean'")
        }
    }

    fun removeLocation(locationName: String): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_INVENTORY, cur.shop.rolePermissions)
        val list = cur.shop.effectiveLocations()
        require(list.size > 1) { "At least one location must remain." }
        val inSales = cur.sales.any { it.locationName.equals(locationName, ignoreCase = true) }
        val inPurchases = cur.purchases.any { it.locationName.equals(locationName, ignoreCase = true) }
        val inMovements = cur.stockMovements.any {
            it.locationFrom.equals(locationName, ignoreCase = true) ||
                it.locationTo.equals(locationName, ignoreCase = true)
        }
        val inProducts = cur.products.any {
            it.locationName.equals(locationName, ignoreCase = true) || it.stockAt(locationName) > 0L
        }
        require(!inSales && !inPurchases && !inMovements && !inProducts) {
            "Cannot delete location '$locationName' because it is used in existing transactions or inventory."
        }
        updateCurrentData { d ->
            appendAudit(d.copy(shop = d.shop.copy(locations = list.filterNot { it.equals(locationName, ignoreCase = true) }, lastUpdatedBy = currentActorName())), "REMOVE_LOCATION", "INVENTORY", locationName, "Removed location '$locationName'")
        }
    }

    // --- SINGLE & BULK CASCADING TRANSACTION DELETION ---

    private fun rollbackAndRemoveJournals(d: ShopData, seedJournalIds: Set<String>): Pair<ShopData, Int> {
        if (seedJournalIds.isEmpty()) return d to 0
        val expandedIds = seedJournalIds.toMutableSet()
        // Include any reversal entries linked to the matched journals
        val directMatches = d.journalEntries.filter { it.id in expandedIds }
        for (je in directMatches) {
            if (je.reversedByEntryId.isNotBlank()) expandedIds.add(je.reversedByEntryId)
        }
        for (je in d.journalEntries) {
            if (je.referenceId in expandedIds) expandedIds.add(je.id)
        }

        val toDelete = d.journalEntries.filter { it.id in expandedIds }
        if (toDelete.isEmpty()) return d to 0

        val rollbackDeltas = mutableMapOf<String, Long>()
        for (je in toDelete) {
            for (line in je.lines) {
                val acct = d.accounts.firstOrNull { it.code == line.accountCode }
                val type = AccountType.fromRaw(acct?.accountType ?: "ASSET")
                val origDelta = AccountingEngine.computeAccountBalanceDelta(type, line.debitPaisa, line.creditPaisa)
                rollbackDeltas[line.accountCode] = (rollbackDeltas[line.accountCode] ?: 0L) - origDelta
            }
        }
        val actor = currentActorName()
        val updatedAccounts = d.accounts.map { acct ->
            val delta = rollbackDeltas[acct.code] ?: 0L
            if (delta != 0L) acct.copy(balancePaisa = acct.balancePaisa + delta, lastUpdatedBy = actor) else acct
        }
        return d.copy(
            accounts = updatedAccounts,
            journalEntries = d.journalEntries.filterNot { it.id in expandedIds }
        ) to toDelete.size
    }

    private fun rollbackAndRemoveStockMovements(d: ShopData, movementIdsToDelete: Set<String>): Pair<ShopData, Int> {
        if (movementIdsToDelete.isEmpty()) return d to 0
        val toDelete = d.stockMovements.filter { it.id in movementIdsToDelete }
        if (toDelete.isEmpty()) return d to 0

        val actor = currentActorName()
        val prodMap = d.products.associateBy { it.id }.toMutableMap()
        for (mov in toDelete) {
            val prod = prodMap[mov.productId] ?: continue
            val delta = mov.quantityDelta
            if (delta == 0L) continue
            val locStocks = prod.normalizedLocationStocks().toMutableMap()
            val defaultLoc = prod.locationName.ifBlank { "Main Store" }
            val newTotalStock = if (mov.movementType.startsWith("TRANSFER")) {
                val transferQty = kotlin.math.abs(delta)
                val fromL = mov.locationFrom.ifBlank { defaultLoc }
                val toL = mov.locationTo.ifBlank { defaultLoc }
                locStocks[fromL] = (locStocks[fromL] ?: 0L) + transferQty
                locStocks[toL] = maxOf(0L, (locStocks[toL] ?: 0L) - transferQty)
                prod.currentStock
            } else {
                if (delta < 0L) {
                    val loc = mov.locationFrom.ifBlank { defaultLoc }
                    locStocks[loc] = (locStocks[loc] ?: 0L) + (-delta)
                } else {
                    val loc = mov.locationTo.ifBlank { defaultLoc }
                    locStocks[loc] = maxOf(0L, (locStocks[loc] ?: 0L) - delta)
                }
                maxOf(0L, prod.currentStock - delta)
            }
            prodMap[prod.id] = prod.copy(
                currentStock = newTotalStock,
                locationStocks = locStocks,
                lastUpdatedBy = actor
            )
        }
        return d.copy(
            products = prodMap.values.toList(),
            stockMovements = d.stockMovements.filterNot { it.id in movementIdsToDelete }
        ) to toDelete.size
    }

    fun deleteSales(saleIds: List<String>, reason: String = ""): Result<Int> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_SALES, cur.shop.rolePermissions)
        val idSet = saleIds.filter { it.isNotBlank() }.toSet()
        require(idSet.isNotEmpty()) { "Select at least one sale to delete." }
        var actualDeleted = 0
        updateCurrentData { d ->
            val targetSales = d.sales.filter { it.id in idSet }
            actualDeleted = targetSales.size
            if (targetSales.isEmpty()) return@updateCurrentData d

            val relatedPayments = d.payments.filter { it.referenceId in idSet }
            val relatedPayIds = relatedPayments.map { it.id }.toSet()
            val relatedMovIds = d.stockMovements.filter { it.referenceId in idSet }.map { it.id }.toSet()
            val relatedJeIds = d.journalEntries
                .filter { it.referenceId in idSet || it.referenceId in relatedPayIds }
                .map { it.id }
                .toSet()

            val (afterJournals, jeCount) = rollbackAndRemoveJournals(d, relatedJeIds)
            val (afterStock, movCount) = rollbackAndRemoveStockMovements(afterJournals, relatedMovIds)

            val custDueReductions = mutableMapOf<String, Long>()
            for (sale in targetSales) {
                if (sale.invoiced && sale.duePaisa > 0L && sale.customerId.isNotBlank() && sale.customerId != "walkin") {
                    custDueReductions[sale.customerId] = (custDueReductions[sale.customerId] ?: 0L) + sale.duePaisa
                }
            }
            val actor = currentActorName()
            val updatedContacts = afterStock.contacts.map { c ->
                val red = custDueReductions[c.id] ?: 0L
                if (red > 0L) c.copy(currentDuePaisa = maxOf(0L, c.currentDuePaisa - red), lastUpdatedBy = actor) else c
            }

            appendAudit(
                data = afterStock.copy(
                    contacts = updatedContacts,
                    sales = afterStock.sales.filterNot { it.id in idSet },
                    payments = afterStock.payments.filterNot { it.id in relatedPayIds }
                ),
                action = "DELETE_SALE",
                module = "SALES",
                entityId = idSet.first(),
                summary = "Deleted $actualDeleted sale(s) & rolled back $jeCount journal(s), ${relatedPayIds.size} payment(s), $movCount stock mov(s)",
                changeType = "DELETED",
                beforeSnapshot = targetSales.joinToString("; ") { AuditTrailEngine.saleSnapshot(it) },
                reason = reason
            )
        }
        actualDeleted
    }

    fun deletePurchases(purchaseIds: List<String>, reason: String = ""): Result<Int> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_PURCHASES, cur.shop.rolePermissions)
        val idSet = purchaseIds.filter { it.isNotBlank() }.toSet()
        require(idSet.isNotEmpty()) { "Select at least one purchase to delete." }
        var actualDeleted = 0
        updateCurrentData { d ->
            val targetPurchases = d.purchases.filter { it.id in idSet }
            actualDeleted = targetPurchases.size
            if (targetPurchases.isEmpty()) return@updateCurrentData d

            val relatedPayments = d.payments.filter { it.referenceId in idSet }
            val relatedPayIds = relatedPayments.map { it.id }.toSet()
            val relatedMovIds = d.stockMovements.filter { it.referenceId in idSet }.map { it.id }.toSet()
            val relatedJeIds = d.journalEntries
                .filter { it.referenceId in idSet || it.referenceId in relatedPayIds }
                .map { it.id }
                .toSet()

            val (afterJournals, jeCount) = rollbackAndRemoveJournals(d, relatedJeIds)
            val (afterStock, movCount) = rollbackAndRemoveStockMovements(afterJournals, relatedMovIds)

            val vendDueReductions = mutableMapOf<String, Long>()
            for (po in targetPurchases) {
                if (po.billed && po.duePaisa > 0L && po.vendorId.isNotBlank()) {
                    vendDueReductions[po.vendorId] = (vendDueReductions[po.vendorId] ?: 0L) + po.duePaisa
                }
            }
            val actor = currentActorName()
            val updatedContacts = afterStock.contacts.map { c ->
                val red = vendDueReductions[c.id] ?: 0L
                if (red > 0L) c.copy(currentDuePaisa = maxOf(0L, c.currentDuePaisa - red), lastUpdatedBy = actor) else c
            }

            appendAudit(
                data = afterStock.copy(
                    contacts = updatedContacts,
                    purchases = afterStock.purchases.filterNot { it.id in idSet },
                    payments = afterStock.payments.filterNot { it.id in relatedPayIds }
                ),
                action = "DELETE_PURCHASE",
                module = "PURCHASE",
                entityId = idSet.first(),
                summary = "Deleted $actualDeleted purchase(s) & rolled back $jeCount journal(s), ${relatedPayIds.size} payment(s), $movCount stock mov(s)",
                changeType = "DELETED",
                beforeSnapshot = targetPurchases.joinToString("; ") { AuditTrailEngine.purchaseSnapshot(it) },
                reason = reason
            )
        }
        actualDeleted
    }

    fun deleteExpenses(expenseIds: List<String>, reason: String = ""): Result<Int> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_EXPENSES, cur.shop.rolePermissions)
        val idSet = expenseIds.filter { it.isNotBlank() }.toSet()
        require(idSet.isNotEmpty()) { "Select at least one expense to delete." }
        var actualDeleted = 0
        updateCurrentData { d ->
            val targetExpenses = d.expenses.filter { it.id in idSet }
            actualDeleted = targetExpenses.size
            if (targetExpenses.isEmpty()) return@updateCurrentData d

            val relatedPayIds = d.payments.filter { it.referenceId in idSet }.map { it.id }.toSet()
            val relatedJeIds = d.journalEntries
                .filter { it.referenceId in idSet || it.referenceId in relatedPayIds }
                .map { it.id }
                .toSet()

            val (afterJournals, jeCount) = rollbackAndRemoveJournals(d, relatedJeIds)

            appendAudit(
                data = afterJournals.copy(
                    expenses = afterJournals.expenses.filterNot { it.id in idSet },
                    payments = afterJournals.payments.filterNot { it.id in relatedPayIds }
                ),
                action = "DELETE_EXPENSE",
                module = "EXPENSES",
                entityId = idSet.first(),
                summary = "Deleted $actualDeleted expense(s) & rolled back $jeCount journal(s)",
                changeType = "DELETED",
                beforeSnapshot = targetExpenses.joinToString("; ") { AuditTrailEngine.expenseSnapshot(it) },
                reason = reason
            )
        }
        actualDeleted
    }

    fun deleteJournalEntries(entryIds: List<String>, reason: String = ""): Result<Int> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_ACCOUNTING, cur.shop.rolePermissions)
        val idSet = entryIds.filter { it.isNotBlank() }.toSet()
        require(idSet.isNotEmpty()) { "Select at least one journal entry to delete." }
        var deletedCount = 0
        updateCurrentData { d ->
            val (afterJournals, count) = rollbackAndRemoveJournals(d, idSet)
            deletedCount = count
            appendAudit(
                data = afterJournals,
                action = "DELETE_JOURNAL",
                module = "ACCOUNTING",
                entityId = idSet.first(),
                summary = "Deleted $count journal entry(ies) with balance rollback",
                changeType = "DELETED",
                reason = reason
            )
        }
        deletedCount
    }

    fun deletePayments(paymentIds: List<String>): Result<Int> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_ACCOUNTING, cur.shop.rolePermissions)
        val idSet = paymentIds.filter { it.isNotBlank() }.toSet()
        require(idSet.isNotEmpty()) { "Select at least one payment record to delete." }
        var actualDeleted = 0
        updateCurrentData { d ->
            val targetPayments = d.payments.filter { it.id in idSet }
            actualDeleted = targetPayments.size
            if (targetPayments.isEmpty()) return@updateCurrentData d

            val relatedJeIds = d.journalEntries.filter { it.referenceId in idSet }.map { it.id }.toSet()
            val (afterJournals, jeCount) = rollbackAndRemoveJournals(d, relatedJeIds)

            // Roll back linked sale/purchase paidPaisa/duePaisa and contact currentDuePaisa
            val saleRollbacks = mutableMapOf<String, Long>()
            val purchaseRollbacks = mutableMapOf<String, Long>()
            val contactDueAdds = mutableMapOf<String, Long>()

            for (pay in targetPayments) {
                if (pay.amountPaisa <= 0L) continue
                when (pay.direction) {
                    "CUSTOMER_RECEIPT" -> {
                        if (pay.referenceId.isNotBlank()) {
                            saleRollbacks[pay.referenceId] = (saleRollbacks[pay.referenceId] ?: 0L) + pay.amountPaisa
                        }
                        if (pay.contactId.isNotBlank() && pay.contactId != "walkin") {
                            contactDueAdds[pay.contactId] = (contactDueAdds[pay.contactId] ?: 0L) + pay.amountPaisa
                        }
                    }
                    "VENDOR_PAYMENT" -> {
                        if (pay.referenceId.isNotBlank()) {
                            purchaseRollbacks[pay.referenceId] = (purchaseRollbacks[pay.referenceId] ?: 0L) + pay.amountPaisa
                        }
                        if (pay.contactId.isNotBlank()) {
                            contactDueAdds[pay.contactId] = (contactDueAdds[pay.contactId] ?: 0L) + pay.amountPaisa
                        }
                    }
                }
            }

            val actor = currentActorName()
            val updatedSales = afterJournals.sales.map { s ->
                val amt = saleRollbacks[s.id] ?: 0L
                if (amt > 0L && s.status != SaleStatus.RETURNED.name && s.status != SaleStatus.CANCELLED.name) {
                    val newPaid = maxOf(0L, s.paidPaisa - amt)
                    val newDue = minOf(s.totalPaisa, s.duePaisa + amt)
                    s.copy(
                        paidPaisa = newPaid,
                        duePaisa = newDue,
                        paymentMethod = if (newPaid == 0L) PaymentMethod.CREDIT.name else s.paymentMethod,
                        lastUpdatedBy = actor
                    )
                } else s
            }
            val updatedPurchases = afterJournals.purchases.map { p ->
                val amt = purchaseRollbacks[p.id] ?: 0L
                if (amt > 0L && p.status != PurchaseStatus.RETURNED.name && p.status != PurchaseStatus.CANCELLED.name) {
                    p.copy(
                        paidPaisa = maxOf(0L, p.paidPaisa - amt),
                        duePaisa = minOf(p.totalPaisa, p.duePaisa + amt),
                        lastUpdatedBy = actor
                    )
                } else p
            }
            val updatedContacts = afterJournals.contacts.map { c ->
                val add = contactDueAdds[c.id] ?: 0L
                if (add > 0L) c.copy(currentDuePaisa = c.currentDuePaisa + add, lastUpdatedBy = actor) else c
            }

            appendAudit(
                afterJournals.copy(
                    sales = updatedSales,
                    purchases = updatedPurchases,
                    contacts = updatedContacts,
                    payments = afterJournals.payments.filterNot { it.id in idSet }
                ),
                "DELETE_PAYMENTS", "ACCOUNTING", idSet.first(),
                "Deleted $actualDeleted payment(s) & rolled back $jeCount journal(s)"
            )
        }
        actualDeleted
    }

    fun checkDeleteClientAccountPermission(): Result<Unit> = runCatching {
        val cur = currentData()
        PermissionGuard.requirePermission(activeRole(), Permission.DELETE_CLIENT_ACCOUNT, cur.shop.rolePermissions)
    }

    private companion object {
        // Compute the 65,536-iteration PBKDF2 hash for the default demo password once per process
        // instead of 5 separate times on every Demo Mode launch.
        val cachedDefaultDemoPassword: Pair<String, String> by lazy {
            PasswordHasher.hashPassword("123456")
        }
    }
}

