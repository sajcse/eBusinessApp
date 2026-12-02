package com.example

import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.AppLanguage
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive automated unit tests covering ERP Inventory, Double-Entry Accounting,
 * Weighted Average Cost, Returns, Payments, Expenses, Fiscal Locks, Decimal-Safe BDT, and RBAC.
 */
class ErpBusinessLogicTest {

    @Test
    fun `stock increase recalculates weighted average cost accurately`() {
        // 10 units @ 100.00 BDT (10,000 paisa) + 10 units @ 200.00 BDT (20,000 paisa) => 20 units @ 150.00 BDT
        val res = InventoryEngine.applyStockIn(
            currentStock = 10L,
            currentCostPaisa = 10_000L,
            incomingQty = 10L,
            incomingUnitCostPaisa = 20_000L
        )
        assertEquals(20L, res.newQuantity)
        assertEquals(15_000L, res.newUnitCostPaisa)
        assertEquals(200_000L, res.movementValuePaisa)
        assertEquals(300_000L, InventoryEngine.computeValuationPaisa(res.newQuantity, res.newUnitCostPaisa))
    }

    @Test
    fun `partial purchase receipt updates stock and WAC incrementally`() {
        val afterFirstReceipt = InventoryEngine.applyStockIn(0L, 0L, 5L, 34_000L)
        assertEquals(5L, afterFirstReceipt.newQuantity)
        assertEquals(34_000L, afterFirstReceipt.newUnitCostPaisa)

        val afterSecondReceipt = InventoryEngine.applyStockIn(
            afterFirstReceipt.newQuantity,
            afterFirstReceipt.newUnitCostPaisa,
            5L,
            38_000L
        )
        assertEquals(10L, afterSecondReceipt.newQuantity)
        assertEquals(36_000L, afterSecondReceipt.newUnitCostPaisa)
    }

    @Test
    fun `stock decrease blocks negative stock by default and allows authorized manager override`() {
        // Blocked when allowNegativeStock = false
        assertThrows(IllegalStateException::class.java) {
            InventoryEngine.applyStockOut(3L, 10_000L, 5L, allowNegativeStock = false, actorRole = UserRole.ADMIN)
        }
        // Blocked for Salesperson even if shop toggle enabled (RBAC enforced!)
        assertThrows(IllegalStateException::class.java) {
            InventoryEngine.applyStockOut(3L, 10_000L, 5L, allowNegativeStock = true, actorRole = UserRole.SALESPERSON)
        }
        // Allowed for Shop Manager when shop toggle enabled
        val overrideRes = InventoryEngine.applyStockOut(3L, 10_000L, 5L, allowNegativeStock = true, actorRole = UserRole.SHOP_MANAGER)
        assertEquals(-2L, overrideRes.newQuantity)
        assertEquals(50_000L, overrideRes.movementValuePaisa)
    }

    @Test
    fun `double entry journal rejects unbalanced entries and enforces debit equals credit`() {
        assertThrows(IllegalArgumentException::class.java) {
            AccountingEngine.validateBalanced(
                listOf(
                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.CASH, "Cash", debitPaisa = 50_000L),
                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.SALES_REVENUE, "Sales", creditPaisa = 45_000L)
                )
            )
        }

        val balanced = AccountingEngine.buildSaleInvoiceJournal(
            netSalesPaisa = 100_000L,
            vatPaisa = 5_000L,
            cashPaidPaisa = 50_000L,
            bankPaidPaisa = 25_000L,
            mfsPaidPaisa = 10_000L,
            duePaisa = 20_000L,
            cogsPaisa = 70_000L,
            includeCogs = true
        )
        assertEquals(balanced.totalDebitPaisa, balanced.totalCreditPaisa)
        assertEquals(175_000L, balanced.totalDebitPaisa)
    }

    @Test
    fun `delivery and invoice split never double counts COGS`() {
        val deliveryJe = AccountingEngine.buildDeliveryCogsJournal(cogsPaisa = 60_000L)
        assertEquals(60_000L, deliveryJe.totalDebitPaisa)
        assertEquals(60_000L, deliveryJe.totalCreditPaisa)

        val invoiceJe = AccountingEngine.buildSaleInvoiceJournal(
            netSalesPaisa = 100_000L,
            vatPaisa = 5_000L,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            duePaisa = 105_000L,
            cogsPaisa = 60_000L,
            includeCogs = false // Already posted at delivery!
        )
        assertEquals(105_000L, invoiceJe.totalDebitPaisa)
        assertTrue(invoiceJe.lines.none { it.accountCode == ChartOfAccountsDefaults.COGS })
    }

    @Test
    fun `sales return and purchase return journals stay strictly balanced`() {
        val salesRet = AccountingEngine.buildSalesReturnJournal(
            netSalesPaisa = 100_000L,
            vatPaisa = 5_000L,
            refundAccountCode = ChartOfAccountsDefaults.CASH,
            refundAmountPaisa = 55_000L,
            arReductionPaisa = 50_000L,
            cogsPaisa = 72_000L
        )
        assertEquals(salesRet.totalDebitPaisa, salesRet.totalCreditPaisa)
        assertEquals(177_000L, salesRet.totalDebitPaisa)

        val purchaseRetBilled = AccountingEngine.buildPurchaseReturnJournal(
            subtotalPaisa = 80_000L,
            inputVatPaisa = 4_000L,
            wasBilled = true
        )
        assertEquals(purchaseRetBilled.totalDebitPaisa, purchaseRetBilled.totalCreditPaisa)
        assertEquals(84_000L, purchaseRetBilled.totalDebitPaisa)
    }

    @Test
    fun `customer partial payments, vendor payments, and paid vs unpaid expenses balance cleanly`() {
        val custPay = AccountingEngine.buildCustomerPaymentJournal(ChartOfAccountsDefaults.MFS, 15_000L)
        assertEquals(15_000L, custPay.totalDebitPaisa)
        assertEquals(15_000L, custPay.totalCreditPaisa)

        val vendPay = AccountingEngine.buildVendorPaymentJournal(ChartOfAccountsDefaults.BANK, 40_000L)
        assertEquals(40_000L, vendPay.totalDebitPaisa)
        assertEquals(40_000L, vendPay.totalCreditPaisa)

        val paidExp = AccountingEngine.buildExpenseJournal(25_000L, ChartOfAccountsDefaults.CASH, paid = true)
        assertTrue(paidExp.lines.any { it.accountCode == ChartOfAccountsDefaults.CASH && it.creditPaisa == 25_000L })

        val unpaidExp = AccountingEngine.buildExpenseJournal(25_000L, null, paid = false)
        assertTrue(unpaidExp.lines.any { it.accountCode == ChartOfAccountsDefaults.AP && it.creditPaisa == 25_000L })
    }

    @Test
    fun `journal reversal creates exact mirror entry and fiscal lock blocks backdated postings`() {
        val original = AccountingEngine.buildVendorPaymentJournal(ChartOfAccountsDefaults.CASH, 30_000L)
        val reversal = AccountingEngine.buildReversalJournal(original.lines)
        assertEquals(original.totalDebitPaisa, reversal.totalDebitPaisa)
        assertEquals(30_000L, reversal.lines.first { it.accountCode == ChartOfAccountsDefaults.CASH }.debitPaisa)
        assertEquals(30_000L, reversal.lines.first { it.accountCode == ChartOfAccountsDefaults.AP }.creditPaisa)

        // Account balance normal side check
        assertEquals(10_000L, AccountingEngine.computeAccountBalanceDelta(AccountType.ASSET, 10_000L, 0L))
        assertEquals(10_000L, AccountingEngine.computeAccountBalanceDelta(AccountType.LIABILITY, 0L, 10_000L))

        // Fiscal period lock check
        assertThrows(IllegalStateException::class.java) {
            AccountingEngine.checkFiscalLock(transactionDateEpochMs = 1_700_000_000_000L, fiscalLockEpochMs = 1_700_000_000_000L)
        }
    }

    @Test
    fun `role based permissions enforce Admin, Manager, Salesperson, and Accountant boundaries`() {
        assertTrue(PermissionGuard.hasPermission(UserRole.ADMIN, Permission.MANAGE_USERS))
        assertTrue(PermissionGuard.hasPermission(UserRole.SHOP_MANAGER, Permission.APPROVE_EXPENSE))
        assertFalse(PermissionGuard.hasPermission(UserRole.SHOP_MANAGER, Permission.MANAGE_SETTINGS))

        assertTrue(PermissionGuard.hasPermission(UserRole.SALESPERSON, Permission.MANAGE_SALES))
        assertFalse(PermissionGuard.hasPermission(UserRole.SALESPERSON, Permission.MANAGE_ACCOUNTING))
        assertThrows(SecurityException::class.java) {
            PermissionGuard.requirePermission(UserRole.SALESPERSON, Permission.MANAGE_PURCHASES)
        }

        assertTrue(PermissionGuard.hasPermission(UserRole.ACCOUNTANT, Permission.REVERSE_JOURNAL))
        assertFalse(PermissionGuard.hasPermission(UserRole.ACCOUNTANT, Permission.MANAGE_INVENTORY))
    }

    @Test
    fun `decimal safe BDT formatting and Bangla digit localization work accurately`() {
        assertEquals(125_050L, MoneyUtils.bdtToPaisa("1250.50"))
        assertEquals(5_000L, MoneyUtils.computeVatPaisa(100_000L, 500))
        assertEquals("৳1,25,000.50", MoneyUtils.formatBdt(12_500_050L, AppLanguage.EN))
        assertEquals("৳১,২৫,০০০.৫০", MoneyUtils.formatBdt(12_500_050L, AppLanguage.BN))
    }

    @Test
    fun `custom role permissions dynamically control access and protect admin from lockout`() {
        val customMatrix = mapOf(
            UserRole.SALESPERSON.name to listOf(
                Permission.MANAGE_SALES.name,
                Permission.MANAGE_INVENTORY.name,
                Permission.OVERRIDE_NEGATIVE_STOCK.name
            ),
            UserRole.ADMIN.name to listOf(Permission.MANAGE_SALES.name)
        )

        // Salesperson now granted Inventory & Negative Stock Override
        assertTrue(PermissionGuard.hasPermission(UserRole.SALESPERSON, Permission.MANAGE_INVENTORY, customMatrix))
        assertFalse(PermissionGuard.hasPermission(UserRole.SALESPERSON, Permission.MANAGE_CONTACTS, customMatrix))
        val negRes = InventoryEngine.applyStockOut(
            currentStock = 2L,
            currentCostPaisa = 10_000L,
            outgoingQty = 4L,
            allowNegativeStock = true,
            actorRole = UserRole.SALESPERSON,
            rolePermissions = customMatrix
        )
        assertEquals(-2L, negRes.newQuantity)

        // Admin retains MANAGE_SETTINGS & MANAGE_USERS even if omitted from custom matrix
        assertTrue(PermissionGuard.hasPermission(UserRole.ADMIN, Permission.MANAGE_SETTINGS, customMatrix))
        assertTrue(PermissionGuard.hasPermission(UserRole.ADMIN, Permission.MANAGE_USERS, customMatrix))
        assertFalse(PermissionGuard.hasPermission(UserRole.ADMIN, Permission.MANAGE_PURCHASES, customMatrix))
    }

    @Test
    fun `demo sandbox initializes with balanced trial balance and enforces configured role rules`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())

        assertTrue(snap.isDemoMode)
        assertTrue(snap.products.isNotEmpty())
        assertTrue(snap.sales.isNotEmpty())

        // Verify opening Trial Balance is strictly balanced (Total Debits == Total Credits)
        var debit = 0L
        var credit = 0L
        for (acct in snap.accounts) {
            val type = AccountType.fromRaw(acct.accountType)
            if (type.debitNormal) {
                if (acct.balancePaisa >= 0L) debit += acct.balancePaisa else credit += -acct.balancePaisa
            } else {
                if (acct.balancePaisa >= 0L) credit += acct.balancePaisa else debit += -acct.balancePaisa
            }
        }
        assertEquals(debit, credit)

        // Configure Salesperson to disallow MANAGE_SALES and verify sandbox enforces it
        assertTrue(sandbox.updateRolePermissions(UserRole.SALESPERSON, emptySet()).isSuccess)
        assertTrue(sandbox.switchRole(UserRole.SALESPERSON).isSuccess)
        val firstProd = snap.products.first()
        val blockedSale = sandbox.createSale(
            saleMode = "POS",
            customerId = "walkin",
            customerName = "Walk-in",
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(firstProd.id, firstProd.name, 1L, firstProd.salesPricePaisa)),
            applyVat = true,
            cashPaidPaisa = firstProd.salesPricePaisa,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Should be blocked"
        )
        assertTrue(blockedSale.isFailure)
    }

    @Test
    fun `custom ledger accounts and payment methods work end to end and block deleting system or non-zero accounts`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()

        // Add custom ASSET ledger account
        assertTrue(sandbox.addLedgerAccount("1035", "CellFin Wallet", AccountType.ASSET, "MFS").isSuccess)
        // Duplicate code rejected
        assertTrue(sandbox.addLedgerAccount("1035", "Duplicate", AccountType.ASSET, "MFS").isFailure)

        // Add custom payment method linked to 1035
        assertTrue(sandbox.addPaymentMethod("CellFin", "CELLFIN", "1035").isSuccess)
        val snapAfterPm = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertTrue(snapAfterPm.activeShop.effectivePaymentMethods().any { it.code == "CELLFIN" && it.accountCode == "1035" })

        // Complete POS sale using CELLFIN custom payment method
        val prod = snapAfterPm.products.first()
        val saleRes = sandbox.createSale(
            saleMode = "POS",
            customerId = "walkin",
            customerName = "Walk-in",
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(prod.id, prod.name, 1L, prod.salesPricePaisa)),
            applyVat = false,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "CellFin sale",
            locationName = "Main Store",
            customPayments = listOf("CELLFIN" to prod.salesPricePaisa)
        )
        assertTrue(saleRes.isSuccess)

        val snapAfterSale = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val cellfinAcct = snapAfterSale.accounts.first { it.code == "1035" }
        assertEquals(prod.salesPricePaisa, cellfinAcct.balancePaisa)

        // Cannot delete custom account while balance != 0
        assertTrue(sandbox.deleteLedgerAccount(cellfinAcct.id).isFailure)
        // Cannot delete system account
        val cashAcct = snapAfterSale.accounts.first { it.code == ChartOfAccountsDefaults.CASH }
        assertTrue(sandbox.deleteLedgerAccount(cashAcct.id).isFailure)

        // Can add and delete a zero-balance custom account
        assertTrue(sandbox.addLedgerAccount("5099", "Temp Expense", AccountType.EXPENSE, "TEMP").isSuccess)
        val tempAcct = sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == "5099" }
        assertTrue(sandbox.deleteLedgerAccount(tempAcct.id).isSuccess)

        // Used custom payment method cannot be removed once referenced in a sale
        assertTrue(sandbox.removePaymentMethod("CELLFIN").isFailure)
        assertTrue(sandbox.snapshot(com.example.ui.state.ErpUiState()).activeShop.effectivePaymentMethods().any { it.code == "CELLFIN" })

        // Unused custom payment method can be added and removed cleanly
        assertTrue(sandbox.addPaymentMethod("Upay", "UPAY", "1035").isSuccess)
        assertTrue(sandbox.removePaymentMethod("UPAY").isSuccess)
        assertFalse(sandbox.snapshot(com.example.ui.state.ErpUiState()).activeShop.effectivePaymentMethods().any { it.code == "UPAY" })
    }

    @Test
    fun `units of measure and location-wise inventory, sales, purchases, and transfers stay accurate`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()

        // Add & remove UoM and Location
        assertTrue(sandbox.addUnitOfMeasure("Tin").isSuccess)
        assertTrue(sandbox.addLocation("Uttara Branch").isSuccess)
        var snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertTrue("Tin" in snap.activeShop.effectiveUnits())
        assertTrue("Uttara Branch" in snap.activeShop.effectiveLocations())

        // Create product with opening stock in Uttara Branch using unit Tin
        assertTrue(
            sandbox.saveProduct(
                existingId = null,
                name = "Ghee 1kg",
                sku = "GHEE-01",
                barcode = "8941100999999",
                catId = "cat_1",
                catName = "Groceries",
                brand = "Aarong",
                unit = "Tin",
                loc = "Uttara Branch",
                purchasePaisa = 120_000L,
                salesPaisa = 150_000L,
                openingStock = 20L,
                minStock = 5L,
                active = true
            ).isSuccess
        )
        snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val ghee = snap.products.first { it.sku == "GHEE-01" }
        assertEquals(20L, ghee.stockAt("Uttara Branch"))
        assertEquals(0L, ghee.stockAt("Main Store"))

        // Transfer 6 Tins from Uttara Branch -> Main Store
        assertTrue(sandbox.adjustOrTransferStock(ghee, "TRANSFER", 6L, ghee.costPricePaisa, "Main Store", "Branch restock", "Uttara Branch").isSuccess)
        val afterTransfer = sandbox.snapshot(com.example.ui.state.ErpUiState()).products.first { it.sku == "GHEE-01" }
        assertEquals(14L, afterTransfer.stockAt("Uttara Branch"))
        assertEquals(6L, afterTransfer.stockAt("Main Store"))
        assertEquals(20L, afterTransfer.currentStock)

        // POS Sale of 2 Tins from Main Store deducts specifically from Main Store
        assertTrue(
            sandbox.createSale(
                saleMode = "POS",
                customerId = "walkin",
                customerName = "Walk-in",
                lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(afterTransfer.id, afterTransfer.name, 2L, afterTransfer.salesPricePaisa)),
                applyVat = false,
                cashPaidPaisa = 300_000L,
                bankPaidPaisa = 0L,
                mfsPaidPaisa = 0L,
                note = "Main store sale",
                locationName = "Main Store"
            ).isSuccess
        )
        val afterSale = sandbox.snapshot(com.example.ui.state.ErpUiState()).products.first { it.sku == "GHEE-01" }
        assertEquals(4L, afterSale.stockAt("Main Store"))
        assertEquals(14L, afterSale.stockAt("Uttara Branch"))

        // Purchase Order into Warehouse A receives stock specifically into Warehouse A
        val vendor = snap.vendors.first()
        val poRes = sandbox.createPurchaseOrder(
            vendorId = vendor.id,
            vendorName = vendor.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.PurchaseLineInput(afterSale.id, afterSale.name, 10L, 120_000L)),
            applyVat = false,
            note = "Warehouse restock",
            locationName = "Warehouse A"
        )
        assertTrue(poRes.isSuccess)
        val createdPo = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.poNumber == poRes.getOrThrow() }
        assertEquals("Warehouse A", createdPo.locationName)
        assertTrue(sandbox.processPurchaseAction(createdPo.id, "CONFIRM").isSuccess)
        assertTrue(sandbox.processPurchaseAction(createdPo.id, "RECEIVE_ALL").isSuccess)

        val afterReceive = sandbox.snapshot(com.example.ui.state.ErpUiState()).products.first { it.sku == "GHEE-01" }
        assertEquals(10L, afterReceive.stockAt("Warehouse A"))
        assertEquals(28L, afterReceive.currentStock)

        // Used UoM cannot be removed while a product uses it
        assertTrue(sandbox.removeUnitOfMeasure("Tin").isFailure)
        assertTrue("Tin" in sandbox.snapshot(com.example.ui.state.ErpUiState()).activeShop.effectiveUnits())

        // Unused UoM can be added and removed cleanly
        assertTrue(sandbox.addUnitOfMeasure("Crate").isSuccess)
        assertTrue(sandbox.removeUnitOfMeasure("Crate").isSuccess)
        assertFalse("Crate" in sandbox.snapshot(com.example.ui.state.ErpUiState()).activeShop.effectiveUnits())
    }

    @Test
    fun `single and bulk transaction deletion removes records and journal deletion rolls back balances keeping trial balance equal`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())

        // Bulk delete sales
        val saleIds = before.sales.map { it.id }
        assertTrue(saleIds.isNotEmpty())
        val delSales = sandbox.deleteSales(saleIds)
        assertEquals(saleIds.size, delSales.getOrThrow())
        assertTrue(sandbox.snapshot(com.example.ui.state.ErpUiState()).sales.isEmpty())

        // Single delete purchase
        val poId = before.purchases.first().id
        assertEquals(1, sandbox.deletePurchases(listOf(poId)).getOrThrow())
        assertFalse(sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.any { it.id == poId })

        // Single delete expense
        val expId = before.expenses.first().id
        assertEquals(1, sandbox.deleteExpenses(listOf(expId)).getOrThrow())
        assertFalse(sandbox.snapshot(com.example.ui.state.ErpUiState()).expenses.any { it.id == expId })

        // Post a manual journal, then delete it and verify account balances roll back & Trial Balance remains balanced!
        val cashBefore = sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == ChartOfAccountsDefaults.CASH }.balancePaisa
        assertTrue(sandbox.postManualJournal(ChartOfAccountsDefaults.CASH, ChartOfAccountsDefaults.EQUITY, 50_000L, "Capital top-up").isSuccess)
        val afterPost = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals(cashBefore + 50_000L, afterPost.accounts.first { it.code == ChartOfAccountsDefaults.CASH }.balancePaisa)

        val newJournal = afterPost.journalEntries.first { it.description == "Capital top-up" }
        assertEquals(1, sandbox.deleteJournalEntries(listOf(newJournal.id)).getOrThrow())

        val afterDeleteJournal = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals(cashBefore, afterDeleteJournal.accounts.first { it.code == ChartOfAccountsDefaults.CASH }.balancePaisa)

        var debit = 0L
        var credit = 0L
        for (acct in afterDeleteJournal.accounts) {
            val type = AccountType.fromRaw(acct.accountType)
            if (type.debitNormal) {
                if (acct.balancePaisa >= 0L) debit += acct.balancePaisa else credit += -acct.balancePaisa
            } else {
                if (acct.balancePaisa >= 0L) credit += acct.balancePaisa else debit += -acct.balancePaisa
            }
        }
        assertEquals(debit, credit)
    }

    @Test
    fun `quick pos stops at collect due with explicit sale type and reference and settles cleanly on collect due`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = before.products.first()
        val initialLocStock = prod.stockAt("Main Store")

        // Create Quick POS sale with 0 immediate payment -> stops at INVOICED / Collect Due
        val posInv = sandbox.createSale(
            saleMode = "POS",
            customerId = "walkin",
            customerName = "Walk-in Customer",
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(prod.id, prod.name, 2L, prod.salesPricePaisa)),
            applyVat = false,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Counter sale",
            locationName = "Main Store",
            customPayments = emptyList(),
            referenceNumber = "POS-REF-88001"
        ).getOrThrow()

        val afterPos = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val posSale = afterPos.sales.first { it.invoiceNumber == posInv }
        assertEquals("Quick POS", posSale.saleTypeLabel())
        assertEquals("POS-REF-88001", posSale.effectiveReference())
        assertEquals("INVOICED", posSale.status)
        assertTrue(posSale.delivered)
        assertTrue(posSale.invoiced)
        assertEquals(0L, posSale.paidPaisa)
        assertEquals(posSale.totalPaisa, posSale.duePaisa)
        assertEquals(initialLocStock - 2L, afterPos.products.first { it.id == prod.id }.stockAt("Main Store"))

        // Now collect due via CASH -> paidPaisa == totalPaisa, duePaisa == 0, paymentMethod == CASH
        assertTrue(
            sandbox.collectCustomerPayment(
                contactId = posSale.customerId,
                contactName = posSale.customerName,
                saleId = posSale.id,
                methodCode = "CASH",
                amountPaisa = posSale.duePaisa,
                note = "Collected at counter"
            ).isSuccess
        )

        val afterCollect = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val settled = afterCollect.sales.first { it.id == posSale.id }
        assertEquals(settled.totalPaisa, settled.paidPaisa)
        assertEquals(0L, settled.duePaisa)
        assertEquals("CASH", settled.paymentMethod)

        // Create Sales Order with custom reference -> explicit Sale Type = Sales Order
        val soInv = sandbox.createSale(
            saleMode = "ORDER",
            customerId = "walkin",
            customerName = "Walk-in Customer",
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(prod.id, prod.name, 1L, prod.salesPricePaisa)),
            applyVat = false,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Wholesale order",
            locationName = "Main Store",
            customPayments = emptyList(),
            referenceNumber = "SO-REF-99001"
        ).getOrThrow()
        val soSale = sandbox.snapshot(com.example.ui.state.ErpUiState()).sales.first { it.invoiceNumber == soInv }
        assertEquals("Sales Order", soSale.saleTypeLabel())
        assertEquals("SO-REF-99001", soSale.effectiveReference())
        assertEquals("DRAFT", soSale.status)
    }

    @Test
    fun `module wise delete access permissions selectively grant and block deletion per module`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val initial = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val saleId = initial.sales.first().id
        val purchaseId = initial.purchases.first().id
        val expenseId = initial.expenses.first().id
        val journalId = initial.journalEntries.first().id

        // Switch to SHOP_MANAGER — by default has NO module delete permissions
        assertTrue(sandbox.switchRole(UserRole.SHOP_MANAGER).isSuccess)
        assertTrue(sandbox.deleteSales(listOf(saleId)).isFailure)
        assertTrue(sandbox.deletePurchases(listOf(purchaseId)).isFailure)
        assertTrue(sandbox.deleteExpenses(listOf(expenseId)).isFailure)
        assertTrue(sandbox.deleteJournalEntries(listOf(journalId)).isFailure)
        assertTrue(sandbox.removeLocation("Warehouse A").isFailure)
        assertTrue(sandbox.checkDeleteClientAccountPermission().isFailure)

        // Admin grants ONLY DELETE_SALES and DELETE_EXPENSES to SHOP_MANAGER
        assertTrue(sandbox.switchRole(UserRole.ADMIN).isSuccess)
        val managerDefaults = PermissionGuard.defaultPermissionsFor(UserRole.SHOP_MANAGER)
        assertTrue(
            sandbox.updateRolePermissions(
                UserRole.SHOP_MANAGER,
                managerDefaults + setOf(Permission.DELETE_SALES, Permission.DELETE_EXPENSES)
            ).isSuccess
        )

        // Switch back to SHOP_MANAGER -> Sales & Expenses delete succeed; Purchases, Accounting, Inventory, Client Account stay blocked
        assertTrue(sandbox.switchRole(UserRole.SHOP_MANAGER).isSuccess)
        assertEquals(1, sandbox.deleteSales(listOf(saleId)).getOrThrow())
        assertEquals(1, sandbox.deleteExpenses(listOf(expenseId)).getOrThrow())
        assertTrue(sandbox.deletePurchases(listOf(purchaseId)).isFailure)
        assertTrue(sandbox.deleteJournalEntries(listOf(journalId)).isFailure)
        assertTrue(sandbox.removeLocation("Warehouse A").isFailure)
        assertTrue(sandbox.checkDeleteClientAccountPermission().isFailure)
    }

    @Test
    fun `per product partial sales delivery deducts selected quantities posts exact COGS and completes cleanly`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val mainStoreProducts = before.products.filter { it.stockAt("Main Store") >= 10L }
        val p1 = mainStoreProducts[0]
        val p2 = mainStoreProducts[1]
        val p1Start = p1.stockAt("Main Store")
        val p2Start = p2.stockAt("Main Store")

        // Create 2-line Sales Order (5 of p1, 3 of p2)
        val invNo = sandbox.createSale(
            saleMode = "ORDER",
            customerId = "walkin",
            customerName = "Walk-in Customer",
            lines = listOf(
                com.example.data.remote.ErpTradeRepository.CartLineInput(p1.id, p1.name, 5L, p1.salesPricePaisa),
                com.example.data.remote.ErpTradeRepository.CartLineInput(p2.id, p2.name, 3L, p2.salesPricePaisa)
            ),
            applyVat = false,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Partial delivery test",
            locationName = "Main Store"
        ).getOrThrow()

        val sale = sandbox.snapshot(com.example.ui.state.ErpUiState()).sales.first { it.invoiceNumber == invNo }
        assertTrue(sandbox.advanceSalesOrder(sale.id, "CONFIRM").isSuccess)

        // Partial delivery #1: deliver 2 of line 0 (p1), 0 of line 1 (p2)
        assertTrue(sandbox.advanceSalesOrder(sale.id, "DELIVER_PARTIAL", mapOf(0 to 2L, 1 to 0L)).isSuccess)
        val afterPartial1 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val saleP1 = afterPartial1.sales.first { it.id == sale.id }
        assertEquals("PARTIAL_DELIVERED", saleP1.status)
        assertFalse(saleP1.delivered)
        assertEquals(2L, saleP1.lines[0].deliveredQty)
        assertEquals(0L, saleP1.lines[1].deliveredQty)
        assertEquals(2L * p1.costPricePaisa, saleP1.cogsPaisa)
        assertEquals(p1Start - 2L, afterPartial1.products.first { it.id == p1.id }.stockAt("Main Store"))
        assertEquals(p2Start, afterPartial1.products.first { it.id == p2.id }.stockAt("Main Store"))

        // Partial delivery #2: deliver remaining 3 of line 0 and 3 of line 1 -> transitions to DELIVERED
        assertTrue(sandbox.advanceSalesOrder(sale.id, "DELIVER_PARTIAL", mapOf(0 to 3L, 1 to 3L)).isSuccess)
        val afterPartial2 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val saleDone = afterPartial2.sales.first { it.id == sale.id }
        assertEquals("DELIVERED", saleDone.status)
        assertTrue(saleDone.delivered)
        assertEquals(5L, saleDone.lines[0].deliveredQty)
        assertEquals(3L, saleDone.lines[1].deliveredQty)
        assertEquals(5L * p1.costPricePaisa + 3L * p2.costPricePaisa, saleDone.cogsPaisa)
        assertEquals(p1Start - 5L, afterPartial2.products.first { it.id == p1.id }.stockAt("Main Store"))
        assertEquals(p2Start - 3L, afterPartial2.products.first { it.id == p2.id }.stockAt("Main Store"))

        // Invoicing after full delivery does not double-post COGS
        val cogsBeforeInvoice = afterPartial2.accounts.first { it.code == ChartOfAccountsDefaults.COGS }.balancePaisa
        assertTrue(sandbox.advanceSalesOrder(sale.id, "INVOICE").isSuccess)
        val afterInvoice = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals("INVOICED", afterInvoice.sales.first { it.id == sale.id }.status)
        assertEquals(cogsBeforeInvoice, afterInvoice.accounts.first { it.code == ChartOfAccountsDefaults.COGS }.balancePaisa)
    }

    @Test
    fun `per product partial purchase receipt receives selected quantities and updates stock per line`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val vendor = before.vendors.first()
        val p1 = before.products[0]
        val p2 = before.products[1]
        val p1Start = p1.stockAt("Warehouse A")
        val p2Start = p2.stockAt("Warehouse A")

        val poNo = sandbox.createPurchaseOrder(
            vendorId = vendor.id,
            vendorName = vendor.name,
            lines = listOf(
                com.example.data.remote.ErpTradeRepository.PurchaseLineInput(p1.id, p1.name, 10L, p1.purchasePricePaisa),
                com.example.data.remote.ErpTradeRepository.PurchaseLineInput(p2.id, p2.name, 6L, p2.purchasePricePaisa)
            ),
            applyVat = false,
            note = "Partial receipt test",
            locationName = "Warehouse A"
        ).getOrThrow()

        val po = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.poNumber == poNo }
        assertTrue(sandbox.processPurchaseAction(po.id, "CONFIRM").isSuccess)

        // Partial receipt #1: receive 4 of line 0 only
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_PARTIAL", mapOf(0 to 4L, 1 to 0L)).isSuccess)
        val afterR1 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val poR1 = afterR1.purchases.first { it.id == po.id }
        assertEquals("PARTIAL_RECEIVED", poR1.status)
        assertEquals(4L, poR1.lines[0].receivedQty)
        assertEquals(0L, poR1.lines[1].receivedQty)
        assertEquals(p1Start + 4L, afterR1.products.first { it.id == p1.id }.stockAt("Warehouse A"))
        assertEquals(p2Start, afterR1.products.first { it.id == p2.id }.stockAt("Warehouse A"))

        // Partial receipt #2: receive remaining 6 of line 0 and 6 of line 1 -> transitions to RECEIVED
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_PARTIAL", mapOf(0 to 6L, 1 to 6L)).isSuccess)
        val afterR2 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val poDone = afterR2.purchases.first { it.id == po.id }
        assertEquals("RECEIVED", poDone.status)
        assertEquals(10L, poDone.lines[0].receivedQty)
        assertEquals(6L, poDone.lines[1].receivedQty)
        assertEquals(p1Start + 10L, afterR2.products.first { it.id == p1.id }.stockAt("Warehouse A"))
        assertEquals(p2Start + 6L, afterR2.products.first { it.id == p2.id }.stockAt("Warehouse A"))
    }

    @Test
    fun `deleting a sale cascades and rolls back journals payments stock movements stock customer due and balances`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = before.products.first { it.stockAt("Main Store") >= 10L }
        val cust = before.customers.first()
        val startStock = prod.currentStock
        val startLocStock = prod.stockAt("Main Store")
        val startCustDue = cust.currentDuePaisa
        val startAccountBalances = before.accounts.associate { it.code to it.balancePaisa }
        val startJournalIds = before.journalEntries.map { it.id }.toSet()
        val startPaymentIds = before.payments.map { it.id }.toSet()
        val startMovIds = before.stockMovements.map { it.id }.toSet()

        // Create Quick POS Sale -> stops at Collect Due, then collect partial payment
        val invNo = sandbox.createSale(
            saleMode = "POS",
            customerId = cust.id,
            customerName = cust.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(prod.id, prod.name, 4L, prod.salesPricePaisa)),
            applyVat = true,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Mistaken POS sale",
            locationName = "Main Store"
        ).getOrThrow()
        val createdSale = sandbox.snapshot(com.example.ui.state.ErpUiState()).sales.first { it.invoiceNumber == invNo }
        val partialPay = createdSale.totalPaisa / 2L
        assertTrue(sandbox.collectCustomerPayment(cust.id, cust.name, createdSale.id, "CASH", partialPay, "Partial due").isSuccess)

        // Verify state mutated before deletion
        val mid = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals(startStock - 4L, mid.products.first { it.id == prod.id }.currentStock)
        assertTrue(mid.journalEntries.any { it.referenceId == createdSale.id })
        assertTrue(mid.payments.any { it.referenceId == createdSale.id })
        assertTrue(mid.stockMovements.any { it.referenceId == createdSale.id })

        // Now delete the mistaken Sale -> EVERYTHING related must be deleted & rolled back identically
        assertEquals(1, sandbox.deleteSales(listOf(createdSale.id)).getOrThrow())

        val after = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertFalse(after.sales.any { it.id == createdSale.id })
        assertEquals(startJournalIds, after.journalEntries.map { it.id }.toSet())
        assertEquals(startPaymentIds, after.payments.map { it.id }.toSet())
        assertEquals(startMovIds, after.stockMovements.map { it.id }.toSet())
        assertEquals(startStock, after.products.first { it.id == prod.id }.currentStock)
        assertEquals(startLocStock, after.products.first { it.id == prod.id }.stockAt("Main Store"))
        assertEquals(startCustDue, after.customers.first { it.id == cust.id }.currentDuePaisa)
        assertEquals(startAccountBalances, after.accounts.associate { it.code to it.balancePaisa })
        assertEquals(after.statements.trialBalanceDebitPaisa, after.statements.trialBalanceCreditPaisa)
    }

    @Test
    fun `deleting a purchase cascades and rolls back journals vendor payments stock movements stock vendor due and balances`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = before.products.first()
        val vendor = before.vendors.first()
        val startStock = prod.currentStock
        val startLocStock = prod.stockAt("Warehouse A")
        val startVendDue = vendor.currentDuePaisa
        val startAccountBalances = before.accounts.associate { it.code to it.balancePaisa }
        val startJournalIds = before.journalEntries.map { it.id }.toSet()
        val startPaymentIds = before.payments.map { it.id }.toSet()
        val startMovIds = before.stockMovements.map { it.id }.toSet()

        // Create PO -> Confirm -> Receive -> Bill -> Pay partial to vendor
        val poNo = sandbox.createPurchaseOrder(
            vendorId = vendor.id,
            vendorName = vendor.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.PurchaseLineInput(prod.id, prod.name, 5L, prod.purchasePricePaisa)),
            applyVat = true,
            note = "Mistaken PO",
            locationName = "Warehouse A"
        ).getOrThrow()
        val po = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.poNumber == poNo }
        assertTrue(sandbox.processPurchaseAction(po.id, "CONFIRM").isSuccess)
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_ALL").isSuccess)
        assertTrue(sandbox.processPurchaseAction(po.id, "BILL").isSuccess)
        val billedPo = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.id == po.id }
        assertTrue(sandbox.payVendor(vendor.id, vendor.name, po.id, "BANK", billedPo.totalPaisa / 2L, "Partial vendor pay").isSuccess)

        // Delete the mistaken PO -> EVERYTHING related must be deleted & rolled back cleanly
        assertEquals(1, sandbox.deletePurchases(listOf(po.id)).getOrThrow())

        val after = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertFalse(after.purchases.any { it.id == po.id })
        assertEquals(startJournalIds, after.journalEntries.map { it.id }.toSet())
        assertEquals(startPaymentIds, after.payments.map { it.id }.toSet())
        assertEquals(startMovIds, after.stockMovements.map { it.id }.toSet())
        assertEquals(startStock, after.products.first { it.id == prod.id }.currentStock)
        assertEquals(startLocStock, after.products.first { it.id == prod.id }.stockAt("Warehouse A"))
        assertEquals(startVendDue, after.vendors.first { it.id == vendor.id }.currentDuePaisa)
        assertEquals(startAccountBalances, after.accounts.associate { it.code to it.balancePaisa })
        assertEquals(after.statements.trialBalanceDebitPaisa, after.statements.trialBalanceCreditPaisa)
    }

    @Test
    fun `deleting an expense cascades and rolls back its journal entries and ledger account balances`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val startAccountBalances = before.accounts.associate { it.code to it.balancePaisa }
        val startJournalIds = before.journalEntries.map { it.id }.toSet()

        assertTrue(sandbox.createExpense("Transport", "Mistaken courier bill", 75_000L, "CASH", "VCH-99", true).isSuccess)
        val mid = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val createdExp = mid.expenses.first { it.description == "Mistaken courier bill" }
        assertTrue(mid.journalEntries.any { it.referenceId == createdExp.id })
        assertEquals(startAccountBalances[ChartOfAccountsDefaults.CASH]!! - 75_000L, mid.accounts.first { it.code == ChartOfAccountsDefaults.CASH }.balancePaisa)

        // Delete mistaken expense -> rolls back journal & Cash + Operating Expenses identically
        assertEquals(1, sandbox.deleteExpenses(listOf(createdExp.id)).getOrThrow())

        val after = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertFalse(after.expenses.any { it.id == createdExp.id })
        assertEquals(startJournalIds, after.journalEntries.map { it.id }.toSet())
        assertEquals(startAccountBalances, after.accounts.associate { it.code to it.balancePaisa })
        assertEquals(after.statements.trialBalanceDebitPaisa, after.statements.trialBalanceCreditPaisa)
    }

    @Test
    fun `ledger account can be deleted only when zero transactions exist and deleted default account lazily recreates if later used`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        // 1. Create a mistaken custom account with 0 transactions -> deletion succeeds
        assertTrue(sandbox.addLedgerAccount("1099", "Mistaken Bank", AccountType.ASSET, "BANK").isSuccess)
        val mistakenAcct = sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == "1099" }
        assertTrue(sandbox.deleteLedgerAccount(mistakenAcct.id).isSuccess)
        assertFalse(sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.any { it.code == "1099" })

        // 2. Unused default account with zero transactions (e.g. 5200 Stock Adjustment) can be deleted,
        //    and if a journal later uses it, it is lazily re-created while keeping Trial Balance balanced
        val snapBeforeUnused = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val usedCodes = buildSet {
            snapBeforeUnused.journalEntries.forEach { je -> je.lines.forEach { add(it.accountCode.uppercase()) } }
            snapBeforeUnused.payments.forEach { p -> add(p.fromAccountCode.uppercase()); add(p.toAccountCode.uppercase()) }
        }
        val unusedDefault = snapBeforeUnused.accounts.first {
            it.systemAccount && it.balancePaisa == 0L && it.code.uppercase() !in usedCodes
        }
        assertTrue(sandbox.deleteLedgerAccount(unusedDefault.id).isSuccess)
        assertFalse(sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.any { it.code == unusedDefault.code })

        // Posting a manual journal referencing the deleted default code lazily recreates it & stays balanced
        assertTrue(sandbox.postManualJournal(unusedDefault.code, ChartOfAccountsDefaults.CASH, 10_000L, "Use recreated account").isSuccess)
        val snapAfterRecreate = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertTrue(snapAfterRecreate.accounts.any { it.code == unusedDefault.code })
        assertEquals(snapAfterRecreate.statements.trialBalanceDebitPaisa, snapAfterRecreate.statements.trialBalanceCreditPaisa)

        // 3. Create another custom account, post DR 500 and CR 500 (so balance returns to 0, yet transactions exist) -> deletion MUST fail!
        assertTrue(sandbox.addLedgerAccount("1098", "Used Bank", AccountType.ASSET, "BANK").isSuccess)
        val usedAcct = sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == "1098" }
        assertTrue(sandbox.postManualJournal("1098", ChartOfAccountsDefaults.CASH, 50_000L, "Deposit to Used Bank").isSuccess)
        assertTrue(sandbox.postManualJournal(ChartOfAccountsDefaults.CASH, "1098", 50_000L, "Withdraw from Used Bank").isSuccess)
        assertEquals(0L, sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == "1098" }.balancePaisa)

        val blockedResult = sandbox.deleteLedgerAccount(usedAcct.id)
        assertTrue(blockedResult.isFailure)
        assertTrue(sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.any { it.code == "1098" })
    }

    @Test
    fun `inventory movement report filters by type, location, product and summarizes units and cost`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val initialSnap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = initialSnap.products.first { it.stockAt("Main Store") >= 10L }

        // Perform a location transfer from Main Store -> Warehouse A so TRANSFER movement is recorded
        assertTrue(
            sandbox.adjustOrTransferStock(
                product = prod,
                mode = "TRANSFER",
                quantity = 5L,
                unitCostPaisa = prod.costPricePaisa,
                targetLocation = "Warehouse A",
                note = "Restock Warehouse A",
                fromLocation = "Main Store"
            ).isSuccess
        )

        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())

        // Filter by TRANSFER type
        val transferReport = com.example.domain.InventoryReportEngine.buildMovementReport(
            movements = snap.stockMovements,
            products = snap.products,
            typeFilter = com.example.domain.MovementFilterType.TRANSFER,
            locationFilter = "Warehouse A",
            productIdFilter = prod.id
        )
        assertEquals(1, transferReport.totalMovements)
        assertEquals(5L, transferReport.totalTransferUnits)
        assertEquals("Main Store", transferReport.rows.first().fromLabel)
        assertEquals("Warehouse A", transferReport.rows.first().toLabel)
        assertEquals(InventoryEngine.computeValuationPaisa(5L, prod.costPricePaisa), transferReport.totalCostValuePaisa)

        // Filter by SALE type
        val saleReport = com.example.domain.InventoryReportEngine.buildMovementReport(
            movements = snap.stockMovements,
            products = snap.products,
            typeFilter = com.example.domain.MovementFilterType.SALE
        )
        assertTrue(saleReport.totalMovements > 0)
        assertTrue(saleReport.totalOutUnits > 0L)
        assertTrue(saleReport.rows.all { it.movement.movementType == "SALE_OUT" })
    }

    @Test
    fun `current stock report accurately filters by location, category, product and stock status`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val sampleProd = snap.products.first()

        // 1. All locations total matches product stock sum
        val allReport = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap.products
        )
        assertEquals(snap.products.size, allReport.totalProducts)
        assertEquals(snap.products.sumOf { maxOf(0L, it.currentStock) }, allReport.totalUnits)

        // 2. Specific location filter computes location-only qty and valuation
        val whReport = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap.products,
            locationFilter = "Warehouse A"
        )
        val expectedWhUnits = snap.products.sumOf { maxOf(0L, it.stockAt("Warehouse A")) }
        val expectedWhValue = snap.products.sumOf { InventoryEngine.computeValuationPaisa(it.stockAt("Warehouse A"), it.costPricePaisa) }
        assertEquals(expectedWhUnits, whReport.totalUnits)
        assertEquals(expectedWhValue, whReport.totalCostValuePaisa)

        // 3. Category + Product combined filter isolates exact product
        val specificReport = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap.products,
            categoryFilter = sampleProd.categoryName,
            productIdFilter = sampleProd.id
        )
        assertEquals(1, specificReport.totalProducts)
        assertEquals(sampleProd.id, specificReport.rows.first().product.id)

        // 4. Out-of-stock filter at a non-existent/empty location marks all as out of stock
        val emptyLocOutReport = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap.products,
            locationFilter = "Empty Branch",
            statusFilter = com.example.domain.StockStatusFilter.OUT_OF_STOCK
        )
        assertEquals(snap.products.size, emptyLocOutReport.outOfStockCount)
        assertEquals(0L, emptyLocOutReport.totalUnits)
    }

    @Test
    fun `month filter accurately filters movements and reconstructs historical month-end stock`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val currentMonthKey = com.example.domain.InventoryReportEngine.monthKeyOf(System.currentTimeMillis())

        val thisMonthMovs = com.example.domain.InventoryReportEngine.buildMovementReport(
            movements = snap.stockMovements,
            products = snap.products,
            monthKeyFilter = currentMonthKey
        )
        assertTrue(thisMonthMovs.totalMovements > 0)
        assertTrue(thisMonthMovs.rows.all { com.example.domain.InventoryReportEngine.matchesMonth(it.movement.dateEpochMs, currentMonthKey) })

        // Far-future month has zero movements
        val emptyMonthMovs = com.example.domain.InventoryReportEngine.buildMovementReport(
            movements = snap.stockMovements,
            products = snap.products,
            monthKeyFilter = "2099-01"
        )
        assertEquals(0, emptyMonthMovs.totalMovements)

        // Past month before all movements rolls back later net additions cleanly
        val pastStock = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap.products,
            movements = snap.stockMovements,
            monthKeyFilter = "2020-01"
        )
        assertEquals(snap.products.size, pastStock.totalProducts)
    }

    @Test
    fun `audit trail records structured before after snapshots and reasons for accounting modifications and deletions`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()

        // 1. Add, rename (MODIFIED), and delete (DELETED) a custom ledger account
        assertTrue(sandbox.addLedgerAccount("1091", "Petty Cash Desk", AccountType.ASSET, "CASH").isSuccess)
        val acct = sandbox.snapshot(com.example.ui.state.ErpUiState()).accounts.first { it.code == "1091" }
        assertTrue(sandbox.renameLedgerAccount(acct.id, "Front Desk Petty Cash", "Standardized chart name").isSuccess)
        assertTrue(sandbox.deleteLedgerAccount(acct.id, "Duplicate account cleanup").isSuccess)

        val snapAfterAcct = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val acctHistory = com.example.domain.AuditTrailEngine.historyForEntities(
            snapAfterAcct.auditLogs,
            setOf(acct.id),
            setOf("1091")
        )
        assertTrue(acctHistory.any { it.changeType == "CREATED" && it.action == "ADD_ACCOUNT" })
        val renameLog = acctHistory.first { it.changeType == "MODIFIED" && it.action == "RENAME_ACCOUNT" }
        assertTrue(renameLog.beforeSnapshot.contains("Petty Cash Desk"))
        assertTrue(renameLog.afterSnapshot.contains("Front Desk Petty Cash"))
        assertEquals("Standardized chart name", renameLog.reason)

        val deleteAcctLog = acctHistory.first { it.changeType == "DELETED" && it.action == "DELETE_ACCOUNT" }
        assertTrue(deleteAcctLog.beforeSnapshot.contains("Front Desk Petty Cash"))
        assertEquals("Duplicate account cleanup", deleteAcctLog.reason)

        // 2. Create, modify, and delete an expense with reason
        assertTrue(sandbox.createExpense("Utilities", "Initial internet bill", 120_000L, "UNPAID", "INV-NET-1", false).isSuccess)
        val exp = sandbox.snapshot(com.example.ui.state.ErpUiState()).expenses.first { it.description == "Initial internet bill" }
        assertTrue(sandbox.updateExpense(exp.id, "Updated fiber internet bill", "INV-NET-1A", "CASH", "Corrected voucher ref").isSuccess)
        assertEquals(1, sandbox.deleteExpenses(listOf(exp.id), "Duplicate entry").getOrThrow())

        val snapFinal = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val expHistory = com.example.domain.AuditTrailEngine.historyForEntities(
            snapFinal.auditLogs,
            setOf(exp.id),
            setOf(exp.expenseNumber)
        )
        assertTrue(expHistory.any { it.changeType == "MODIFIED" && it.reason == "Corrected voucher ref" })
        assertTrue(expHistory.any { it.changeType == "DELETED" && it.reason == "Duplicate entry" })

        val summary = com.example.domain.AuditTrailEngine.summarize(snapFinal.auditLogs)
        assertTrue(summary.deletions >= 2)
        assertTrue(summary.modifications >= 2)
    }

    @Test
    fun `minimum one active admin invariant blocks demoting deactivating or deleting the last active admin`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val snap0 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val admins = snap0.staff.filter { UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active }
        assertEquals(1, admins.size)
        val soleAdmin = admins.first()

        // Cannot demote sole active Admin
        assertTrue(
            sandbox.updateStaff(soleAdmin.id, soleAdmin.name, soleAdmin.email, soleAdmin.phone, UserRole.SHOP_MANAGER, true).isFailure
        )
        // Cannot deactivate sole active Admin
        assertTrue(
            sandbox.updateStaff(soleAdmin.id, soleAdmin.name, soleAdmin.email, soleAdmin.phone, UserRole.ADMIN, false).isFailure
        )
        // Cannot delete sole active Admin
        assertTrue(sandbox.deleteStaff(soleAdmin.id, soleAdmin.name).isFailure)

        // Add a second active Admin -> now demoting or deleting the first Admin is allowed
        assertTrue(sandbox.addStaff("Second Owner", "owner2@shop.com", "+8801700000002", UserRole.ADMIN).isSuccess)
        assertTrue(
            sandbox.updateStaff(soleAdmin.id, soleAdmin.name, soleAdmin.email, soleAdmin.phone, UserRole.SHOP_MANAGER, true).isSuccess
        )

        // Now the second Admin is the sole active Admin -> deleting them MUST fail
        val snap1 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val remainingAdmin = snap1.staff.first { UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active }
        assertTrue(sandbox.deleteStaff(remainingAdmin.id, remainingAdmin.name).isFailure)
    }

    @Test
    fun `only admin can change the active session role when admin enforcement is enabled`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        // Admin can switch session role to Shop Manager
        assertTrue(sandbox.switchRole(UserRole.SHOP_MANAGER, requireAdminSession = true).isSuccess)
        assertEquals(UserRole.SHOP_MANAGER, sandbox.snapshot(com.example.ui.state.ErpUiState()).activeRole)

        // Non-Admin (Shop Manager) is strictly blocked from changing the active session role
        assertTrue(sandbox.switchRole(UserRole.ADMIN, requireAdminSession = true).isFailure)
        assertTrue(sandbox.switchRole(UserRole.SALESPERSON, requireAdminSession = true).isFailure)
        assertEquals(UserRole.SHOP_MANAGER, sandbox.snapshot(com.example.ui.state.ErpUiState()).activeRole)
    }

    @Test
    fun `lastUpdatedBy stamps active user on every create and update and filters inventory reports accurately`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        sandbox.setActiveActorName("Nusrat Jahan")

        // Create product as Nusrat Jahan
        assertTrue(
            sandbox.saveProduct(
                existingId = null,
                name = "Organic Honey 500g",
                sku = "HNY-500",
                barcode = "",
                catId = "cat_groceries",
                catName = "Groceries",
                brand = "Sundarban",
                unit = "Jar",
                loc = "Main Store",
                purchasePaisa = 40_000L,
                salesPaisa = 55_000L,
                openingStock = 12L,
                minStock = 3L,
                active = true
            ).isSuccess
        )
        // Create contact, expense, and manual journal as Nusrat Jahan
        assertTrue(sandbox.saveContact(null, "CUSTOMER", "Kamal Traders", "01711000011", "", "Dhaka", 500_000L, 0L).isSuccess)
        assertTrue(sandbox.createExpense("Utilities", "Office Wi-Fi", 15_000L, "CASH", "WIFI-1", true).isSuccess)
        assertTrue(sandbox.postManualJournal(ChartOfAccountsDefaults.CASH, ChartOfAccountsDefaults.EQUITY, 20_000L, "Owner cash injection").isSuccess)

        val snap1 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val honey = snap1.products.first { it.sku == "HNY-500" }
        assertEquals("Nusrat Jahan", honey.lastUpdatedBy)
        assertEquals("Nusrat Jahan", snap1.contacts.first { it.name == "Kamal Traders" }.lastUpdatedBy)
        assertEquals("Nusrat Jahan", snap1.expenses.first { it.description == "Office Wi-Fi" }.lastUpdatedBy)
        assertEquals("Nusrat Jahan", snap1.journalEntries.first { it.description == "Owner cash injection" }.lastUpdatedBy)

        // Stock & Movement reports filtered by updatedByFilter = "Nusrat Jahan" isolate her records
        val nusratStock = com.example.domain.InventoryReportEngine.buildCurrentStockReport(
            products = snap1.products,
            updatedByFilter = "Nusrat Jahan"
        )
        assertTrue(nusratStock.rows.any { it.product.id == honey.id })
        assertTrue(nusratStock.rows.all { it.product.lastUpdatedBy == "Nusrat Jahan" })

        val nusratMovements = com.example.domain.InventoryReportEngine.buildMovementReport(
            movements = snap1.stockMovements,
            products = snap1.products,
            updatedByFilter = "Nusrat Jahan"
        )
        assertTrue(nusratMovements.rows.any { it.movement.productId == honey.id })
        assertTrue(nusratMovements.rows.all { it.movement.lastUpdatedBy == "Nusrat Jahan" })

        // Switch actor to Tanvir Ahmed and edit product + create a sale -> lastUpdatedBy updates to Tanvir Ahmed
        sandbox.setActiveActorName("Tanvir Ahmed")
        assertTrue(
            sandbox.saveProduct(
                existingId = honey.id,
                name = "Organic Honey 500g Premium",
                sku = "HNY-500",
                barcode = "",
                catId = "cat_groceries",
                catName = "Groceries",
                brand = "Sundarban",
                unit = "Jar",
                loc = "Main Store",
                purchasePaisa = 40_000L,
                salesPaisa = 60_000L,
                openingStock = 12L,
                minStock = 3L,
                active = true
            ).isSuccess
        )
        val invNo = sandbox.createSale(
            saleMode = "POS",
            customerId = "walkin",
            customerName = "Walk-in",
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(honey.id, "Organic Honey 500g Premium", 2L, 60_000L)),
            applyVat = false,
            cashPaidPaisa = 120_000L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Counter sale",
            locationName = "Main Store"
        ).getOrThrow()

        val snap2 = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals("Tanvir Ahmed", snap2.products.first { it.id == honey.id }.lastUpdatedBy)
        assertEquals("Tanvir Ahmed", snap2.sales.first { it.invoiceNumber == invNo }.lastUpdatedBy)
        assertTrue(
            com.example.domain.InventoryReportEngine.buildCurrentStockReport(
                products = snap2.products,
                updatedByFilter = "Tanvir Ahmed"
            ).rows.any { it.product.id == honey.id }
        )
        assertFalse(
            com.example.domain.InventoryReportEngine.buildCurrentStockReport(
                products = snap2.products,
                updatedByFilter = "Nusrat Jahan"
            ).rows.any { it.product.id == honey.id }
        )
    }

    @Test
    fun `newly created shop starts completely fresh with zero transactions and 5 default payment methods`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        assertTrue(sandbox.createShop("Fresh Retail Store", "Mirpur, Dhaka", "01711223344").isSuccess)

        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        assertEquals("Fresh Retail Store", snap.activeShop.shopName)
        assertTrue(snap.products.isEmpty())
        assertTrue(snap.categories.isEmpty())
        assertTrue(snap.contacts.isEmpty())
        assertTrue(snap.sales.isEmpty())
        assertTrue(snap.purchases.isEmpty())
        assertTrue(snap.payments.isEmpty())
        assertTrue(snap.expenses.isEmpty())
        assertTrue(snap.stockMovements.isEmpty())
        assertTrue(snap.journalEntries.isEmpty())
        assertTrue(snap.auditLogs.isEmpty())
        assertTrue(snap.accounts.all { it.balancePaisa == 0L })

        val methods = snap.activeShop.effectivePaymentMethods()
        assertEquals(
            listOf("Cash", "Bank", "Bkash", "Nagad", "Rocket"),
            methods.map { it.label }
        )
        assertEquals(
            listOf("1001", "1002", "1003", "1004", "1005"),
            methods.map { it.accountCode }
        )
        // Legacy MFS code still resolves cleanly to Bkash (1003)
        assertEquals("1003", snap.activeShop.resolvePaymentMethod("MFS").accountCode)

        val st = com.example.domain.FinancialStatementEngine.computeAllTime(snap.accounts, snap.journalEntries)
        assertEquals(0L, st.trialBalanceDebitPaisa)
        assertEquals(0L, st.trialBalanceCreditPaisa)
        assertEquals(0L, st.totalAssetsPaisa)
        assertEquals(0L, st.totalLiabilitiesPaisa)
        assertEquals(0L, st.totalEquityWithProfitPaisa)
        assertEquals(0L, st.cashInflowPaisa)
        assertEquals(0L, st.cashOutflowPaisa)
        assertEquals(0L, st.closingCashPaisa)
    }

    @Test
    fun `financial statement engine accurately reconciles custom accounts expenses transfers reversals and monthly statements`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        assertTrue(sandbox.createShop("Audit Test Shop", "Banani", "01700000000").isSuccess)

        // 1. Capital injection into Nagad (1004)
        assertTrue(sandbox.postManualJournal(ChartOfAccountsDefaults.NAGAD, ChartOfAccountsDefaults.EQUITY, 1_000_000L, "Capital in Nagad").isSuccess)

        // 2. Internal fund transfer from Nagad (1004) -> Rocket (1005): MUST NOT inflate Cash Flow inflows/outflows!
        assertTrue(sandbox.transferFunds("NAGAD", "ROCKET", 250_000L, "Move to Rocket").isSuccess)

        // 3. Add custom Expense account & custom Revenue account and post entries
        assertTrue(sandbox.addLedgerAccount("4050", "Service Commission", AccountType.REVENUE, "OTHER_REVENUE").isSuccess)
        assertTrue(sandbox.addLedgerAccount("5250", "Delivery Rider Cost", AccountType.EXPENSE, "DELIVERY").isSuccess)
        assertTrue(sandbox.postManualJournal(ChartOfAccountsDefaults.BKASH, "4050", 300_000L, "Commission via Bkash").isSuccess)
        assertTrue(sandbox.postManualJournal("5250", ChartOfAccountsDefaults.ROCKET, 80_000L, "Rider payout via Rocket").isSuccess)

        // 4. Create an expense paid via Nagad -> must appear in both All-Time and Monthly Cash Outflows!
        assertTrue(sandbox.createExpense("Electricity", "DESCO Bill", 120_000L, "NAGAD", "REF-1", true).isSuccess)

        // 5. Post a mistaken journal & reverse it -> must net to 0 in Trial Balance, P&L, AND Monthly Statements (no double-negative!)
        assertTrue(sandbox.postManualJournal("5250", ChartOfAccountsDefaults.CASH, 50_000L, "Mistaken cash cost").isSuccess)
        val mistakenJe = sandbox.snapshot(com.example.ui.state.ErpUiState()).journalEntries.first { it.description == "Mistaken cash cost" }
        assertTrue(sandbox.reverseJournalEntry(mistakenJe).isSuccess)

        val snap = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val allTime = com.example.domain.FinancialStatementEngine.computeAllTime(snap.accounts, snap.journalEntries)

        // Trial Balance strictly equal
        assertEquals(allTime.trialBalanceDebitPaisa, allTime.trialBalanceCreditPaisa)
        // P&L includes custom revenue (300,000) and custom + operating expense (80,000 + 120,000 = 200,000), reversal nets to 0
        assertEquals(300_000L, allTime.totalRevenuePaisa)
        assertEquals(200_000L, allTime.totalOperatingExpensesPaisa)
        assertEquals(100_000L, allTime.netProfitPaisa)
        // Balance Sheet equation strictly holds: Assets == Liabilities + Owner's Equity + Net Profit
        assertEquals(1_100_000L, allTime.totalAssetsPaisa)
        assertEquals(1_100_000L, allTime.cashAndBankPaisa)
        assertEquals(0L, allTime.totalLiabilitiesPaisa)
        assertEquals(1_000_000L, allTime.ownerEquityPaisa)
        assertEquals(1_100_000L, allTime.totalEquityWithProfitPaisa)
        assertEquals(allTime.totalAssetsPaisa, allTime.totalLiabilitiesPaisa + allTime.totalEquityWithProfitPaisa)
        // Cash Flow excludes internal transfer (250,000) and paired reversal (50,000), includes capital (1,000,000) + commission (300,000) inflow and rider (80,000) + electricity (120,000) outflow
        assertEquals(1_300_000L, allTime.cashInflowPaisa)
        assertEquals(200_000L, allTime.cashOutflowPaisa)
        assertEquals(1_100_000L, allTime.netCashFlowPaisa)
        assertEquals(1_100_000L, allTime.closingCashPaisa)
        assertEquals(allTime.closingCashPaisa, allTime.openingCashPaisa + allTime.netCashFlowPaisa)

        // Monthly statements for current month must match identically and NOT double-reverse!
        val currentMonthKey = com.example.domain.InventoryReportEngine.monthKeyOf(snap.journalEntries.first().dateEpochMs)
        val monthly = com.example.domain.FinancialStatementEngine.computeForMonth(snap.accounts, snap.journalEntries, currentMonthKey)
        assertEquals(monthly.trialBalanceDebitPaisa, monthly.trialBalanceCreditPaisa)
        assertEquals(300_000L, monthly.totalRevenuePaisa)
        assertEquals(200_000L, monthly.totalOperatingExpensesPaisa)
        assertEquals(100_000L, monthly.netProfitPaisa)
        assertEquals(monthly.totalAssetsPaisa, monthly.totalLiabilitiesPaisa + monthly.totalEquityWithProfitPaisa)
        assertEquals(1_300_000L, monthly.cashInflowPaisa)
        assertEquals(200_000L, monthly.cashOutflowPaisa)
        assertEquals(1_100_000L, monthly.closingCashPaisa)
        assertEquals(monthly.closingCashPaisa, monthly.openingCashPaisa + monthly.netCashFlowPaisa)
    }

    @Test
    fun `purchase return on partially paid billed purchase refunds paid account reduces remaining due and preserves trial balance`() {
        val mixedReturnJe = AccountingEngine.buildPurchaseReturnJournal(
            subtotalPaisa = 100_000L,
            inputVatPaisa = 5_000L,
            wasBilled = true,
            refundAccountCode = ChartOfAccountsDefaults.BANK,
            refundAmountPaisa = 40_000L,
            apReductionPaisa = 65_000L
        )
        assertEquals(105_000L, mixedReturnJe.totalDebitPaisa)
        assertEquals(105_000L, mixedReturnJe.totalCreditPaisa)
        assertEquals(40_000L, mixedReturnJe.lines.first { it.accountCode == ChartOfAccountsDefaults.BANK }.debitPaisa)
        assertEquals(65_000L, mixedReturnJe.lines.first { it.accountCode == ChartOfAccountsDefaults.AP }.debitPaisa)

        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = before.products.first()
        val vendor = before.vendors.first()
        val startVendDue = vendor.currentDuePaisa
        val startBankBalance = before.accounts.first { it.code == ChartOfAccountsDefaults.BANK }.balancePaisa
        val startApBalance = before.accounts.first { it.code == ChartOfAccountsDefaults.AP }.balancePaisa
        val startStock = prod.stockAt("Main Store")

        val unitPrice = 10_000L
        val poNo = sandbox.createPurchaseOrder(
            vendorId = vendor.id,
            vendorName = vendor.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.PurchaseLineInput(prod.id, prod.name, 10L, unitPrice)),
            applyVat = true,
            note = "Partially paid PO return test",
            locationName = "Main Store"
        ).getOrThrow()

        val po = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.poNumber == poNo }
        assertTrue(sandbox.processPurchaseAction(po.id, "CONFIRM").isSuccess)
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_ALL").isSuccess)
        assertTrue(sandbox.processPurchaseAction(po.id, "BILL").isSuccess)

        val billedPo = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.id == po.id }
        val partialPay = 40_000L
        assertTrue(sandbox.payVendor(vendor.id, vendor.name, po.id, "BANK", partialPay, "Partial vendor bank payment").isSuccess)

        // Return full PO after partial payment: BANK gets 40,000 back; vendor due drops only by remaining 65,000
        assertTrue(sandbox.processPurchaseAction(po.id, "RETURN").isSuccess)

        val after = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val returnedPo = after.purchases.first { it.id == po.id }
        assertEquals("RETURNED", returnedPo.status)
        assertEquals(0L, returnedPo.duePaisa)
        assertEquals(startVendDue, after.vendors.first { it.id == vendor.id }.currentDuePaisa)
        assertEquals(startBankBalance, after.accounts.first { it.code == ChartOfAccountsDefaults.BANK }.balancePaisa)
        assertEquals(startApBalance, after.accounts.first { it.code == ChartOfAccountsDefaults.AP }.balancePaisa)
        assertEquals(startStock, after.products.first { it.id == prod.id }.stockAt("Main Store"))
        assertEquals(after.statements.trialBalanceDebitPaisa, after.statements.trialBalanceCreditPaisa)
    }

    @Test
    fun `partially received purchase order blocks billing until full quantity is received`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val vendor = before.vendors.first()
        val prod = before.products.first()

        val poNo = sandbox.createPurchaseOrder(
            vendorId = vendor.id,
            vendorName = vendor.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.PurchaseLineInput(prod.id, prod.name, 10L, prod.purchasePricePaisa)),
            applyVat = false,
            note = "Partial PO bill gate test",
            locationName = "Main Store"
        ).getOrThrow()

        val po = sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.poNumber == poNo }
        assertTrue(sandbox.processPurchaseAction(po.id, "CONFIRM").isSuccess)
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_PARTIAL", mapOf(0 to 4L)).isSuccess)
        assertEquals("PARTIAL_RECEIVED", sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.id == po.id }.status)

        // Billing while PARTIAL_RECEIVED must be rejected
        assertTrue(sandbox.processPurchaseAction(po.id, "BILL").isFailure)

        // Complete receiving -> Billing now succeeds
        assertTrue(sandbox.processPurchaseAction(po.id, "RECEIVE_PARTIAL", mapOf(0 to 6L)).isSuccess)
        assertEquals("RECEIVED", sandbox.snapshot(com.example.ui.state.ErpUiState()).purchases.first { it.id == po.id }.status)
        assertTrue(sandbox.processPurchaseAction(po.id, "BILL").isSuccess)
    }

    @Test
    fun `deleting all customer payments on a sale restores due and resets payment method to CREDIT`() {
        val sandbox = com.example.data.demo.DemoErpSandbox()
        val before = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val prod = before.products.first { it.stockAt("Main Store") >= 5L }
        val cust = before.customers.first()

        val invNo = sandbox.createSale(
            saleMode = "POS",
            customerId = cust.id,
            customerName = cust.name,
            lines = listOf(com.example.data.remote.ErpTradeRepository.CartLineInput(prod.id, prod.name, 2L, prod.salesPricePaisa)),
            applyVat = false,
            cashPaidPaisa = 0L,
            bankPaidPaisa = 0L,
            mfsPaidPaisa = 0L,
            note = "Credit payment delete test",
            locationName = "Main Store"
        ).getOrThrow()

        val created = sandbox.snapshot(com.example.ui.state.ErpUiState()).sales.first { it.invoiceNumber == invNo }
        assertEquals("CREDIT", created.paymentMethod)

        assertTrue(sandbox.collectCustomerPayment(cust.id, cust.name, created.id, "CASH", created.totalPaisa, "Full cash payment").isSuccess)
        val afterPay = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val paidSale = afterPay.sales.first { it.id == created.id }
        assertEquals("CASH", paidSale.paymentMethod)
        assertEquals(0L, paidSale.duePaisa)

        val payRecord = afterPay.payments.first { it.referenceId == created.id }
        assertEquals(1, sandbox.deletePayments(listOf(payRecord.id)).getOrThrow())

        val afterDeletePay = sandbox.snapshot(com.example.ui.state.ErpUiState())
        val revertedSale = afterDeletePay.sales.first { it.id == created.id }
        assertEquals(0L, revertedSale.paidPaisa)
        assertEquals(created.totalPaisa, revertedSale.duePaisa)
        assertEquals("CREDIT", revertedSale.paymentMethod)
        assertEquals(afterDeletePay.statements.trialBalanceDebitPaisa, afterDeletePay.statements.trialBalanceCreditPaisa)
    }
}



