package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.demo.DemoErpSandbox
import com.example.data.remote.ErpBaseRepository
import com.example.data.remote.ErpFinanceRepository
import com.example.data.remote.ErpTradeRepository
import com.example.domain.AccountType
import com.example.domain.AppLanguage
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.DashboardPeriod
import com.example.domain.ExpenseStatus
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.domain.SaleStatus
import com.example.domain.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

class ErpViewModel(
    private val baseRepo: ErpBaseRepository?,
    private val tradeRepo: ErpTradeRepository?,
    private val financeRepo: ErpFinanceRepository?,
    private val currentUserId: String,
    private val demoSandbox: DemoErpSandbox? = null
) : ViewModel() {

    private val isDemo: Boolean = demoSandbox != null
    private val _uiState = MutableStateFlow(ErpUiState(loading = !isDemo, isDemoMode = isDemo))
    val uiState: StateFlow<ErpUiState> = _uiState.asStateFlow()

    private var observedShopId: String? = null
    private val shopListenerJobs = mutableListOf<Job>()

    init {
        if (demoSandbox != null) {
            syncDemoState()
        } else {
            bootstrapAndObserve()
        }
    }

    private fun syncDemoState() {
        val sandbox = demoSandbox ?: return
        _uiState.update { prev -> recomputeAnalytics(sandbox.snapshot(prev)) }
    }

    private fun bootstrapAndObserve() {
        val repo = baseRepo ?: return
        viewModelScope.launch {
            val initResult = repo.ensureInitializedWorkspace()
            initResult.onFailure { err ->
                _uiState.update { it.copy(loading = false, errorMessage = err.localizedMessage ?: "Failed to initialize ERP workspace") }
                return@launch
            }
            val initialShopId = initResult.getOrNull().orEmpty()
            if (initialShopId.isNotBlank()) {
                attachShopStreams(initialShopId)
            }

            // Observe UserProfile
            launch {
                repo.observeUserProfile(currentUserId)
                    .catch { handleStreamError("profile", it) }
                    .collect { profile ->
                        if (profile != null) {
                            val role = UserRole.fromRaw(profile.activeRole)
                            val lang = AppLanguage.fromRaw(profile.language)
                            _uiState.update {
                                it.copy(
                                    userProfile = profile,
                                    activeRole = role,
                                    language = lang,
                                    darkMode = profile.darkMode
                                )
                            }
                            if (profile.activeShopId.isNotBlank() && profile.activeShopId != observedShopId) {
                                attachShopStreams(profile.activeShopId)
                            }
                        }
                    }
            }

            // Observe Shops
            launch {
                repo.observeShops(currentUserId)
                    .catch { handleStreamError("shops", it) }
                    .collect { shops ->
                        val activeId = _uiState.value.userProfile?.activeShopId?.ifBlank { observedShopId } ?: observedShopId
                        val currentShop = shops.firstOrNull { it.id == activeId } ?: shops.firstOrNull() ?: Shop()
                        _uiState.update {
                            recomputeAnalytics(it.copy(shops = shops, activeShop = currentShop, loading = false))
                        }
                    }
            }
        }
    }

    private fun attachShopStreams(shopId: String) {
        val repo = baseRepo ?: return
        if (observedShopId == shopId) return
        shopListenerJobs.forEach { it.cancel() }
        shopListenerJobs.clear()
        observedShopId = shopId

        fun <T> launchStream(tag: String, flow: kotlinx.coroutines.flow.Flow<List<T>>, onData: (ErpUiState, List<T>) -> ErpUiState) {
            shopListenerJobs += viewModelScope.launch {
                flow.catch { handleStreamError(tag, it) }
                    .collect { list ->
                        _uiState.update { state -> recomputeAnalytics(onData(state, list).copy(loading = false, errorMessage = null)) }
                    }
            }
        }

        launchStream("products", repo.observeProducts(currentUserId, shopId)) { s, list ->
            s.copy(products = list.sortedBy { it.name.lowercase() })
        }
        launchStream("categories", repo.observeCategories(currentUserId, shopId)) { s, list ->
            s.copy(categories = list.sortedBy { it.name.lowercase() })
        }
        launchStream("movements", repo.observeStockMovements(currentUserId, shopId)) { s, list ->
            s.copy(stockMovements = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("contacts", repo.observeContacts(currentUserId, shopId)) { s, list ->
            s.copy(contacts = list.sortedBy { it.name.lowercase() })
        }
        launchStream("sales", repo.observeSales(currentUserId, shopId)) { s, list ->
            s.copy(sales = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("purchases", repo.observePurchases(currentUserId, shopId)) { s, list ->
            s.copy(purchases = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("payments", repo.observePayments(currentUserId, shopId)) { s, list ->
            s.copy(payments = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("expenses", repo.observeExpenses(currentUserId, shopId)) { s, list ->
            s.copy(expenses = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("accounts", repo.observeAccounts(currentUserId, shopId)) { s, list ->
            s.copy(accounts = list.sortedBy { it.code })
        }
        launchStream("journals", repo.observeJournalEntries(currentUserId, shopId)) { s, list ->
            s.copy(journalEntries = list.sortedByDescending { it.dateEpochMs })
        }
        launchStream("audit_logs", repo.observeAuditLogs(currentUserId, shopId)) { s, list ->
            s.copy(auditLogs = list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L })
        }
        launchStream("staff", repo.observeStaff(currentUserId, shopId)) { s, list ->
            s.copy(staff = list.sortedBy { it.name.lowercase() })
        }
    }

    private fun handleStreamError(streamName: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $streamName", rootError)
        _uiState.update {
            it.copy(loading = false, errorMessage = rootError.message ?: "Error syncing $streamName")
        }
    }

    fun selectPeriod(period: DashboardPeriod, customStart: Long? = null, customEnd: Long? = null) {
        _uiState.update { state ->
            recomputeAnalytics(
                state.copy(
                    selectedPeriod = period,
                    customStartMs = customStart ?: state.customStartMs,
                    customEndMs = customEnd ?: state.customEndMs
                )
            )
        }
    }

    fun refreshWorkspace() {
        viewModelScope.launch {
            _uiState.update { it.copy(refreshing = true) }
            if (isDemo) {
                syncDemoState()
            } else {
                val activeId = _uiState.value.activeShop.id.ifBlank { observedShopId.orEmpty() }
                if (activeId.isNotBlank()) {
                    observedShopId = null
                    attachShopStreams(activeId)
                }
            }
            delay(450L)
            _uiState.update { recomputeAnalytics(it.copy(refreshing = false)) }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<Any>) {
        viewModelScope.launch {
            val res = block()
            res.onSuccess {
                if (isDemo) syncDemoState()
                showSnackbar(successMessage)
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Operation failed")
            }
        }
    }

    // --- INVENTORY ACTIONS ---

    fun addCategory(name: String, description: String) = runAction("Category saved") {
        val s = _uiState.value
        demoSandbox?.addCategory(name, description)
            ?: tradeRepo!!.saveCategory(s.activeShop.id, s.activeRole, name, description, s.activeShop.rolePermissions)
    }

    fun saveProduct(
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
        active: Boolean
    ) = runAction(if (existingId == null) "Product created" else "Product updated") {
        val s = _uiState.value
        demoSandbox?.saveProduct(
            existingId, name, sku, barcode, categoryId, categoryName, brand, unit,
            locationName, purchasePricePaisa, salesPricePaisa, openingStock, minStock, active
        ) ?: tradeRepo!!.addOrUpdateProduct(
            s.activeShop.id, s.activeRole, existingId, name, sku, barcode,
            categoryId, categoryName, brand, unit, locationName,
            purchasePricePaisa, salesPricePaisa, openingStock, minStock, active, s.activeShop.rolePermissions
        )
    }

    fun adjustOrTransferStock(
        product: Product,
        mode: String,
        quantity: Long,
        unitCostPaisa: Long,
        targetLocation: String,
        note: String,
        fromLocation: String = product.locationName
    ) = runAction("Stock $mode recorded") {
        val s = _uiState.value
        demoSandbox?.adjustOrTransferStock(product, mode, quantity, unitCostPaisa, targetLocation, note, fromLocation)
            ?: tradeRepo!!.adjustOrTransferStock(s.activeShop, s.activeRole, product, mode, quantity, unitCostPaisa, targetLocation, note, fromLocation)
    }

    // --- SALES ACTIONS ---

    fun createSale(
        saleMode: String,
        customerId: String,
        customerName: String,
        lines: List<ErpTradeRepository.CartLineInput>,
        applyVat: Boolean,
        cashPaidPaisa: Long,
        bankPaidPaisa: Long,
        mfsPaidPaisa: Long,
        note: String,
        locationName: String = _uiState.value.activeShop.effectiveLocations().firstOrNull() ?: "Main Store",
        customPayments: List<Pair<String, Long>> = emptyList(),
        referenceNumber: String = ""
    ) {
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.createSale(
                saleMode, customerId, customerName, lines, applyVat,
                cashPaidPaisa, bankPaidPaisa, mfsPaidPaisa, note, locationName, customPayments, referenceNumber
            ) ?: tradeRepo!!.createSale(
                s.activeShop, s.activeRole, saleMode, customerId, customerName,
                lines, applyVat, cashPaidPaisa, bankPaidPaisa, mfsPaidPaisa, note, locationName, customPayments, referenceNumber
            )
            res.onSuccess { inv ->
                if (isDemo) syncDemoState()
                val paidNow = customPayments.sumOf { it.second } + cashPaidPaisa + bankPaidPaisa + mfsPaidPaisa
                showSnackbar(
                    when {
                        saleMode == "POS" && paidNow == 0L -> "Quick POS $inv ready — tap 'Collect Due' to receive payment"
                        saleMode == "POS" -> "Quick POS $inv completed"
                        else -> "Sales Order $inv created"
                    }
                )
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to save sale")
            }
        }
    }

    fun advanceSalesOrder(
        saleId: String,
        action: String,
        customDeliveryQtys: Map<Int, Long> = emptyMap()
    ) = runAction(if (action == "DELIVER_PARTIAL") "Partial delivery recorded" else "Sales order updated ($action)") {
        val s = _uiState.value
        demoSandbox?.advanceSalesOrder(saleId, action, customDeliveryQtys)
            ?: tradeRepo!!.advanceSalesOrder(s.activeShop, s.activeRole, saleId, action, customDeliveryQtys)
    }

    fun returnSale(saleId: String) = runAction("Sales return processed & reversed") {
        val s = _uiState.value
        demoSandbox?.returnSale(saleId)
            ?: tradeRepo!!.returnSale(s.activeShop, s.activeRole, saleId)
    }

    fun deleteSales(saleIds: List<String>, reason: String = "") {
        if (saleIds.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.deleteSales(saleIds, reason)
                ?: tradeRepo!!.deleteSales(s.activeShop, s.activeRole, saleIds, reason)
            res.onSuccess { count ->
                if (isDemo) syncDemoState()
                showSnackbar("Deleted $count sale transaction(s)")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to delete sales")
            }
        }
    }

    // --- PURCHASE ACTIONS ---

    fun createPurchaseOrder(
        vendorId: String,
        vendorName: String,
        lines: List<ErpTradeRepository.PurchaseLineInput>,
        applyVat: Boolean,
        note: String,
        locationName: String = _uiState.value.activeShop.effectiveLocations().firstOrNull() ?: "Main Store"
    ) {
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.createPurchaseOrder(vendorId, vendorName, lines, applyVat, note, locationName)
                ?: tradeRepo!!.createPurchaseOrder(s.activeShop, s.activeRole, vendorId, vendorName, lines, applyVat, note, locationName)
            res.onSuccess { po ->
                if (isDemo) syncDemoState()
                showSnackbar("Purchase Order $po created")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to create PO")
            }
        }
    }

    fun processPurchaseAction(
        purchaseId: String,
        action: String,
        customReceiveQtys: Map<Int, Long> = emptyMap()
    ) = runAction(if (action == "RECEIVE_PARTIAL") "Partial goods receipt recorded" else "Purchase updated ($action)") {
        val s = _uiState.value
        demoSandbox?.processPurchaseAction(purchaseId, action, customReceiveQtys)
            ?: tradeRepo!!.processPurchaseAction(s.activeShop, s.activeRole, purchaseId, action, customReceiveQtys)
    }

    fun deletePurchases(purchaseIds: List<String>, reason: String = "") {
        if (purchaseIds.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.deletePurchases(purchaseIds, reason)
                ?: tradeRepo!!.deletePurchases(s.activeShop, s.activeRole, purchaseIds, reason)
            res.onSuccess { count ->
                if (isDemo) syncDemoState()
                showSnackbar("Deleted $count purchase transaction(s)")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to delete purchases")
            }
        }
    }

    // --- FINANCE, PAYMENTS, EXPENSES & ACCOUNTING ACTIONS ---

    fun saveContact(
        existingId: String?,
        contactType: String,
        name: String,
        mobile: String,
        email: String,
        address: String,
        openingBalancePaisa: Long,
        creditLimitPaisa: Long
    ) = runAction("Contact saved") {
        val s = _uiState.value
        demoSandbox?.saveContact(existingId, contactType, name, mobile, email, address, openingBalancePaisa, creditLimitPaisa)
            ?: financeRepo!!.saveContact(
                s.activeShop, s.activeRole, existingId, contactType,
                name, mobile, email, address, openingBalancePaisa, creditLimitPaisa
            )
    }

    fun collectCustomerPayment(
        contactId: String,
        contactName: String,
        saleId: String?,
        methodCode: String,
        amountPaisa: Long,
        note: String
    ) = runAction("Customer payment collected") {
        val s = _uiState.value
        demoSandbox?.collectCustomerPayment(contactId, contactName, saleId, methodCode, amountPaisa, note)
            ?: financeRepo!!.recordCustomerPayment(s.activeShop, s.activeRole, contactId, contactName, saleId, methodCode, amountPaisa, note)
    }

    fun payVendor(
        vendorId: String,
        vendorName: String,
        purchaseId: String?,
        methodCode: String,
        amountPaisa: Long,
        note: String
    ) = runAction("Vendor payment posted") {
        val s = _uiState.value
        demoSandbox?.payVendor(vendorId, vendorName, purchaseId, methodCode, amountPaisa, note)
            ?: financeRepo!!.recordVendorPayment(s.activeShop, s.activeRole, vendorId, vendorName, purchaseId, methodCode, amountPaisa, note)
    }

    fun transferFunds(fromMethodCode: String, toMethodCode: String, amountPaisa: Long, note: String) =
        runAction("Fund transfer posted") {
            val s = _uiState.value
            demoSandbox?.transferFunds(fromMethodCode, toMethodCode, amountPaisa, note)
                ?: financeRepo!!.recordInternalFundTransfer(s.activeShop, s.activeRole, fromMethodCode, toMethodCode, amountPaisa, note)
        }

    fun createExpense(
        category: String,
        description: String,
        amountPaisa: Long,
        paymentMethod: String,
        receiptRef: String,
        payNow: Boolean
    ) = runAction("Expense recorded") {
        val s = _uiState.value
        demoSandbox?.createExpense(category, description, amountPaisa, paymentMethod, receiptRef, payNow)
            ?: financeRepo!!.createExpense(s.activeShop, s.activeRole, category, description, amountPaisa, paymentMethod, receiptRef, payNow)
    }

    fun advanceExpense(expenseId: String, action: String, methodCode: String = "CASH") =
        runAction("Expense $action completed") {
            val s = _uiState.value
            demoSandbox?.advanceExpense(expenseId, action, methodCode)
                ?: financeRepo!!.advanceExpense(s.activeShop, s.activeRole, expenseId, action, methodCode)
        }

    fun updateExpense(
        expenseId: String,
        description: String,
        receiptRef: String,
        paymentMethod: String,
        reason: String = ""
    ) = runAction("Expense updated") {
        val s = _uiState.value
        demoSandbox?.updateExpense(expenseId, description, receiptRef, paymentMethod, reason)
            ?: financeRepo!!.updateExpense(s.activeShop, s.activeRole, expenseId, description, receiptRef, paymentMethod, reason)
    }

    fun deleteExpenses(expenseIds: List<String>, reason: String = "") {
        if (expenseIds.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.deleteExpenses(expenseIds, reason)
                ?: financeRepo!!.deleteExpenses(s.activeShop, s.activeRole, expenseIds, reason)
            res.onSuccess { count ->
                if (isDemo) syncDemoState()
                showSnackbar("Deleted $count expense record(s)")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to delete expenses")
            }
        }
    }

    fun postManualJournal(debitCode: String, creditCode: String, amountPaisa: Long, description: String) =
        runAction("Balanced journal entry posted") {
            val s = _uiState.value
            demoSandbox?.postManualJournal(debitCode, creditCode, amountPaisa, description)
                ?: financeRepo!!.postManualJournal(s.activeShop, s.activeRole, debitCode, creditCode, amountPaisa, description)
        }

    fun reverseJournalEntry(entry: JournalEntry) = runAction("Journal entry reversed with mirror entry") {
        val s = _uiState.value
        demoSandbox?.reverseJournalEntry(entry)
            ?: financeRepo!!.reverseJournalEntry(s.activeShop, s.activeRole, entry)
    }

    fun deleteJournalEntries(entryIds: List<String>, reason: String = "") {
        if (entryIds.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.deleteJournalEntries(entryIds, reason)
                ?: financeRepo!!.deleteJournalEntries(s.activeShop, s.activeRole, entryIds, reason)
            res.onSuccess { count ->
                if (isDemo) syncDemoState()
                showSnackbar("Deleted $count journal entry(ies) & rolled back balances")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to delete journal entries")
            }
        }
    }

    fun deletePayments(paymentIds: List<String>) {
        if (paymentIds.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val res = demoSandbox?.deletePayments(paymentIds)
                ?: financeRepo!!.deletePayments(s.activeShop, s.activeRole, paymentIds)
            res.onSuccess { count ->
                if (isDemo) syncDemoState()
                showSnackbar("Deleted $count payment record(s)")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Failed to delete payments")
            }
        }
    }

    // --- CHART OF ACCOUNTS & MASTER SETUP (PAYMENT METHODS, UoM, LOCATIONS) ---

    fun addLedgerAccount(code: String, name: String, accountType: AccountType, subType: String) =
        runAction("Ledger account '$name' added") {
            val s = _uiState.value
            demoSandbox?.addLedgerAccount(code, name, accountType, subType)
                ?: financeRepo!!.addLedgerAccount(s.activeShop, s.activeRole, code, name, accountType, subType)
        }

    fun renameLedgerAccount(accountId: String, newName: String, reason: String = "") =
        runAction("Ledger account renamed") {
            val s = _uiState.value
            demoSandbox?.renameLedgerAccount(accountId, newName, reason)
                ?: financeRepo!!.renameLedgerAccount(s.activeShop, s.activeRole, accountId, newName, reason)
        }

    fun deleteLedgerAccount(accountId: String, reason: String = "") = runAction("Ledger account removed") {
        val s = _uiState.value
        demoSandbox?.deleteLedgerAccount(accountId, reason)
            ?: financeRepo!!.deleteLedgerAccount(s.activeShop, s.activeRole, accountId, reason)
    }

    fun addPaymentMethod(label: String, code: String, accountCode: String) =
        runAction("Payment method '$label' added") {
            val s = _uiState.value
            demoSandbox?.addPaymentMethod(label, code, accountCode)
                ?: financeRepo!!.addPaymentMethod(s.activeShop, s.activeRole, label, code, accountCode)
        }

    fun removePaymentMethod(code: String) = runAction("Payment method removed") {
        val s = _uiState.value
        demoSandbox?.removePaymentMethod(code)
            ?: financeRepo!!.removePaymentMethod(s.activeShop, s.activeRole, code)
    }

    fun addUnitOfMeasure(unitName: String) = runAction("Unit '$unitName' added") {
        val s = _uiState.value
        demoSandbox?.addUnitOfMeasure(unitName)
            ?: financeRepo!!.addUnitOfMeasure(s.activeShop, s.activeRole, unitName)
    }

    fun removeUnitOfMeasure(unitName: String) = runAction("Unit '$unitName' removed") {
        val s = _uiState.value
        demoSandbox?.removeUnitOfMeasure(unitName)
            ?: financeRepo!!.removeUnitOfMeasure(s.activeShop, s.activeRole, unitName)
    }

    fun addLocation(locationName: String) = runAction("Location '$locationName' added") {
        val s = _uiState.value
        demoSandbox?.addLocation(locationName)
            ?: financeRepo!!.addLocation(s.activeShop, s.activeRole, locationName)
    }

    fun removeLocation(locationName: String) = runAction("Location '$locationName' removed") {
        val s = _uiState.value
        demoSandbox?.removeLocation(locationName)
            ?: financeRepo!!.removeLocation(s.activeShop, s.activeRole, locationName)
    }

    fun deleteAccountPermanently(onDeleted: () -> Unit) {
        val s = _uiState.value
        if (!PermissionGuard.hasPermission(s.activeRole, Permission.DELETE_CLIENT_ACCOUNT, s.activeShop.rolePermissions)) {
            showSnackbar("Access denied: ${s.activeRole.label} lacks '${Permission.DELETE_CLIENT_ACCOUNT.label}' permission.")
            return
        }
        if (isDemo) {
            onDeleted()
            return
        }
        viewModelScope.launch {
            shopListenerJobs.forEach { it.cancel() }
            shopListenerJobs.clear()
            val res = financeRepo!!.deleteUserAccountPermanently(s.activeShop, s.activeRole)
            res.onSuccess {
                onDeleted()
            }.onFailure { err ->
                // Re-attach streams if deletion failed (e.g., recent login required)
                val shopId = observedShopId
                observedShopId = null
                if (!shopId.isNullOrBlank()) attachShopStreams(shopId)
                showSnackbar(err.localizedMessage ?: "Account deletion failed")
            }
        }
    }

    // --- SETTINGS, RBAC CONFIGURATION & MULTI-SHOP ---

    fun setLanguage(lang: AppLanguage) = runAction("Language switched to ${lang.name}") {
        demoSandbox?.setLanguage(lang) ?: financeRepo!!.updateUserPreferences(language = lang)
    }

    fun setDarkMode(enabled: Boolean) = runAction(if (enabled) "Dark mode enabled" else "Light mode enabled") {
        demoSandbox?.setDarkMode(enabled) ?: financeRepo!!.updateUserPreferences(darkMode = enabled)
    }

    fun switchRole(role: UserRole) = runAction("Active role set to ${role.label}") {
        demoSandbox?.switchRole(role) ?: financeRepo!!.updateUserPreferences(activeRole = role)
    }

    fun switchShop(shopId: String) = runAction("Switched active shop") {
        demoSandbox?.switchShop(shopId) ?: financeRepo!!.updateUserPreferences(activeShopId = shopId)
    }

    fun createNewShop(name: String, address: String, phone: String) = runAction("New shop created") {
        val s = _uiState.value
        demoSandbox?.createShop(name, address, phone)
            ?: financeRepo!!.createAdditionalShop(s.activeRole, name, address, phone, s.activeShop.rolePermissions)
    }

    fun updateShopSettings(
        shopName: String,
        address: String,
        phone: String,
        invoicePrefix: String,
        defaultVatRateBps: Int,
        allowNegativeStock: Boolean,
        requireExpenseApproval: Boolean,
        financialYear: String,
        fiscalLockEpochMs: Long
    ) = runAction("Shop settings saved") {
        val s = _uiState.value
        demoSandbox?.updateShopSettings(
            shopName, address, phone, invoicePrefix, defaultVatRateBps,
            allowNegativeStock, requireExpenseApproval, financialYear, fiscalLockEpochMs
        ) ?: financeRepo!!.updateShopSettings(
            s.activeShop.id, s.activeRole, shopName, address, phone, invoicePrefix,
            defaultVatRateBps, allowNegativeStock, requireExpenseApproval, financialYear, fiscalLockEpochMs,
            s.activeShop.rolePermissions
        )
    }

    fun updateRolePermissions(targetRole: UserRole, permissions: Set<Permission>) =
        runAction("${targetRole.label} permissions saved") {
            val s = _uiState.value
            demoSandbox?.updateRolePermissions(targetRole, permissions)
                ?: financeRepo!!.updateRolePermissions(s.activeShop, s.activeRole, targetRole, permissions)
        }

    fun resetRolePermissions() = runAction("All role permissions reset to defaults") {
        val s = _uiState.value
        demoSandbox?.resetRolePermissions()
            ?: financeRepo!!.resetRolePermissions(s.activeShop, s.activeRole)
    }

    fun addStaffMember(name: String, email: String, phone: String, staffRole: UserRole) =
        runAction("Staff member added") {
            val s = _uiState.value
            demoSandbox?.addStaff(name, email, phone, staffRole)
                ?: financeRepo!!.addStaffMember(s.activeShop.id, s.activeRole, name, email, phone, staffRole, s.activeShop.rolePermissions)
        }

    fun updateStaffMember(
        staffId: String,
        name: String,
        email: String,
        phone: String,
        staffRole: UserRole,
        active: Boolean
    ) = runAction("Staff member updated") {
        val s = _uiState.value
        val target = s.staff.firstOrNull { it.id == staffId }
        if (target != null && UserRole.fromRaw(target.role) == UserRole.ADMIN && target.active) {
            val otherActiveAdmins = s.staff.count {
                it.id != staffId && UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active
            }
            if ((staffRole != UserRole.ADMIN || !active) && otherActiveAdmins < 1) {
                return@runAction Result.failure(
                    IllegalStateException("Minimum 1 active Admin is required. Assign another Admin before changing or deactivating this account.")
                )
            }
        }
        demoSandbox?.updateStaff(staffId, name, email, phone, staffRole, active)
            ?: financeRepo!!.updateStaffMember(s.activeShop.id, s.activeRole, staffId, name, email, phone, staffRole, active, s.activeShop.rolePermissions)
    }

    fun deleteStaffMember(staffId: String, staffName: String) =
        runAction("Staff member removed") {
            val s = _uiState.value
            val target = s.staff.firstOrNull { it.id == staffId }
            if (target != null && UserRole.fromRaw(target.role) == UserRole.ADMIN && target.active) {
                val otherActiveAdmins = s.staff.count {
                    it.id != staffId && UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active
                }
                if (otherActiveAdmins < 1) {
                    return@runAction Result.failure(
                        IllegalStateException("Minimum 1 active Admin is required. Cannot remove the last active Admin.")
                    )
                }
            }
            demoSandbox?.deleteStaff(staffId, staffName)
                ?: financeRepo!!.deleteStaffMember(s.activeShop.id, s.activeRole, staffId, staffName, s.activeShop.rolePermissions)
        }

    fun buildBackupJson(): String {
        val s = _uiState.value
        return JSONObject().apply {
            put("exportedAt", MoneyUtils.formatDateTime(System.currentTimeMillis()))
            put("shopName", s.activeShop.shopName)
            put("currency", s.activeShop.currencyCode)
            put("productCount", s.products.size)
            put("salesCount", s.sales.size)
            put("purchaseCount", s.purchases.size)
            put("journalCount", s.journalEntries.size)
            put("accounts", JSONArray(s.accounts.map { a ->
                JSONObject().put("code", a.code).put("name", a.name).put("type", a.accountType).put("balancePaisa", a.balancePaisa)
            }))
            put("products", JSONArray(s.products.map { p ->
                JSONObject().put("sku", p.sku).put("name", p.name).put("stock", p.currentStock).put("costPaisa", p.costPricePaisa)
            }))
        }.toString(2)
    }

    // --- LIVE ANALYTICS & FINANCIAL STATEMENTS ENGINE ---

    private fun recomputeAnalytics(state: ErpUiState): ErpUiState {
        val (startMs, endMs) = MoneyUtils.dateRangeForPeriod(
            state.selectedPeriod,
            customStartMs = state.customStartMs,
            customEndMs = state.customEndMs
        )

        val activeSales = state.sales.filter {
            it.status != SaleStatus.DRAFT.name &&
                it.status != SaleStatus.CANCELLED.name &&
                it.status != SaleStatus.RETURNED.name
        }
        val periodSales = activeSales.filter { it.dateEpochMs in startMs..endMs }

        val activePurchases = state.purchases.filter {
            it.status != PurchaseStatus.DRAFT.name &&
                it.status != PurchaseStatus.CANCELLED.name &&
                it.status != PurchaseStatus.RETURNED.name
        }
        val periodPurchases = activePurchases.filter { it.dateEpochMs in startMs..endMs }

        val postedExpenses = state.expenses.filter {
            it.status == ExpenseStatus.PAID.name || it.status == ExpenseStatus.UNPAID.name
        }
        val periodExpenses = postedExpenses.filter { it.dateEpochMs in startMs..endMs }

        val periodPayments = state.payments.filter { it.dateEpochMs in startMs..endMs }
        val periodCollections = periodPayments.filter { it.direction == "CUSTOMER_RECEIPT" }.sumOf { it.amountPaisa }
        val periodVendorPaid = periodPayments.filter { it.direction == "VENDOR_PAYMENT" }.sumOf { it.amountPaisa }

        val acctByCode = state.accounts.associateBy { it.code }
        val cashBal = acctByCode[ChartOfAccountsDefaults.CASH]?.balancePaisa ?: 0L
        val bankBal = acctByCode[ChartOfAccountsDefaults.BANK]?.balancePaisa ?: 0L
        val mfsBal = acctByCode[ChartOfAccountsDefaults.MFS]?.balancePaisa ?: 0L
        val arBal = acctByCode[ChartOfAccountsDefaults.AR]?.balancePaisa ?: 0L
        val apBal = acctByCode[ChartOfAccountsDefaults.AP]?.balancePaisa ?: 0L

        val totalInventoryVal = state.products.sumOf { InventoryEngine.computeValuationPaisa(it.currentStock, it.costPricePaisa) }
        val lowStockCount = state.products.count { it.status == "ACTIVE" && it.currentStock <= it.minStock }
        val periodSalesTotal = periodSales.sumOf { it.totalPaisa }
        val periodNetSales = periodSales.sumOf { it.subtotalPaisa - it.discountPaisa }
        val periodCogs = periodSales.sumOf { it.cogsPaisa }

        val kpis = DashboardKpis(
            periodSalesPaisa = periodSalesTotal,
            periodPurchasePaisa = periodPurchases.sumOf { it.totalPaisa },
            periodExpensesPaisa = periodExpenses.sumOf { it.amountPaisa },
            periodCollectionsPaisa = periodCollections,
            periodPaymentsPaisa = periodVendorPaid,
            cashBalancePaisa = cashBal,
            bankAndMfsBalancePaisa = bankBal + mfsBal,
            customerReceivablesPaisa = arBal,
            vendorPayablesPaisa = apBal,
            totalInventoryValuePaisa = totalInventoryVal,
            lowStockCount = lowStockCount,
            estimatedGrossProfitPaisa = periodNetSales - periodCogs
        )

        // Daily Sales Trend (last 7 days)
        val cal = Calendar.getInstance(MoneyUtils.DHAKA_TZ)
        val dailyTrend = (6 downTo 0).map { offset ->
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            dayCal.set(Calendar.HOUR_OF_DAY, 0); dayCal.set(Calendar.MINUTE, 0); dayCal.set(Calendar.SECOND, 0); dayCal.set(Calendar.MILLISECOND, 0)
            val dStart = dayCal.timeInMillis
            val dEnd = dStart + 86_400_000L - 1L
            val daySales = activeSales.filter { it.dateEpochMs in dStart..dEnd }.sumOf { it.totalPaisa }
            val dayPurchases = activePurchases.filter { it.dateEpochMs in dStart..dEnd }.sumOf { it.totalPaisa }
            ChartBucket(
                label = MoneyUtils.formatDate(dStart, "dd MMM"),
                primaryValue = daySales,
                secondaryValue = dayPurchases
            )
        }

        // Expenses by Category
        val expByCat = postedExpenses
            .groupBy { it.category }
            .map { (cat, list) -> ChartBucket(label = cat, primaryValue = list.sumOf { it.amountPaisa }) }
            .sortedByDescending { it.primaryValue }

        // Top Selling Products
        val topMap = mutableMapOf<String, TopProductStat>()
        for (sale in activeSales) {
            for (line in sale.lines) {
                val prev = topMap[line.productId]
                val lineProfit = line.lineTotalPaisa - (line.quantity * line.unitCostPaisa)
                topMap[line.productId] = TopProductStat(
                    productId = line.productId,
                    productName = line.productName,
                    unitsSold = (prev?.unitsSold ?: 0L) + line.quantity,
                    revenuePaisa = (prev?.revenuePaisa ?: 0L) + line.lineTotalPaisa,
                    grossProfitPaisa = (prev?.grossProfitPaisa ?: 0L) + lineProfit
                )
            }
        }
        val topProducts = topMap.values.sortedByDescending { it.revenuePaisa }.take(6)

        // Financial Statements directly from Chart of Accounts
        var tbDebit = 0L
        var tbCredit = 0L
        for (acct in state.accounts) {
            val type = AccountType.fromRaw(acct.accountType)
            if (type.debitNormal) {
                if (acct.balancePaisa >= 0L) tbDebit += acct.balancePaisa else tbCredit += -acct.balancePaisa
            } else {
                if (acct.balancePaisa >= 0L) tbCredit += acct.balancePaisa else tbDebit += -acct.balancePaisa
            }
        }

        val salesRev = acctByCode[ChartOfAccountsDefaults.SALES_REVENUE]?.balancePaisa ?: 0L
        val salesRet = acctByCode[ChartOfAccountsDefaults.SALES_RETURNS]?.balancePaisa ?: 0L
        val netRevenue = salesRev + salesRet // Sales returns has negative credit balance (debit posted to revenue)
        val cogsBal = acctByCode[ChartOfAccountsDefaults.COGS]?.balancePaisa ?: 0L
        val grossProfit = netRevenue - cogsBal
        val opEx = (acctByCode[ChartOfAccountsDefaults.OPERATING_EXPENSE]?.balancePaisa ?: 0L) +
            (acctByCode[ChartOfAccountsDefaults.INVENTORY_ADJ]?.balancePaisa ?: 0L)
        val netProfit = grossProfit - opEx

        val totalAssets = state.accounts.filter { it.accountType == AccountType.ASSET.name }.sumOf { it.balancePaisa }
        val totalLiabilities = state.accounts.filter { it.accountType == AccountType.LIABILITY.name }.sumOf { it.balancePaisa }
        val equityBase = state.accounts.filter { it.accountType == AccountType.EQUITY.name }.sumOf { it.balancePaisa }

        val cashInflow = state.payments.filter { it.direction == "CUSTOMER_RECEIPT" }.sumOf { it.amountPaisa }
        val cashOutflow = state.payments.filter { it.direction == "VENDOR_PAYMENT" }.sumOf { it.amountPaisa } +
            state.expenses.filter { it.status == ExpenseStatus.PAID.name }.sumOf { it.amountPaisa }

        val statements = FinancialStatements(
            trialBalanceDebitPaisa = tbDebit,
            trialBalanceCreditPaisa = tbCredit,
            totalRevenuePaisa = netRevenue,
            totalCogsPaisa = cogsBal,
            grossProfitPaisa = grossProfit,
            totalOperatingExpensesPaisa = opEx,
            netProfitPaisa = netProfit,
            totalAssetsPaisa = totalAssets,
            totalLiabilitiesPaisa = totalLiabilities,
            totalEquityWithProfitPaisa = equityBase + netProfit,
            cashInflowPaisa = cashInflow,
            cashOutflowPaisa = cashOutflow,
            netCashFlowPaisa = cashInflow - cashOutflow
        )

        return state.copy(
            kpis = kpis,
            dailySalesTrend = dailyTrend,
            purchaseVsSales = dailyTrend,
            expensesByCategory = expByCat,
            topSellingProducts = topProducts,
            statements = statements
        )
    }

    private companion object {
        const val TAG = "ErpViewModel"
    }
}
