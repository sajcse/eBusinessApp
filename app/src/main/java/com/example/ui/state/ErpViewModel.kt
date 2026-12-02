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
import com.example.domain.FinancialStatementEngine
import com.example.domain.InventoryEngine
import com.example.domain.MoneyUtils
import com.example.domain.PasswordHasher
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.PurchaseStatus
import com.example.domain.SaleStatus
import com.example.domain.StaffLoginResult
import com.example.domain.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val loadedStreams = mutableSetOf<String>()
    private val activeActionKeys = mutableSetOf<String>()
    private var profileListenerJob: Job? = null
    private var shopsListenerJob: Job? = null
    private var analyticsJob: Job? = null
    private var hadUserProfile: Boolean = false
    private var selfDeletingAccount: Boolean = false

    init {
        if (demoSandbox != null) {
            syncDemoState()
        } else {
            bootstrapAndObserve()
        }
    }

    fun stopAllListeners() {
        shopListenerJobs.forEach { it.cancel() }
        shopListenerJobs.clear()
        profileListenerJob?.cancel()
        profileListenerJob = null
        shopsListenerJob?.cancel()
        shopsListenerJob = null
        analyticsJob?.cancel()
        analyticsJob = null
        observedShopId = null
    }

    override fun onCleared() {
        stopAllListeners()
        super.onCleared()
    }

    private fun syncActiveActor(state: ErpUiState = _uiState.value) {
        val actorName = state.activeUserDisplayName
        baseRepo?.setActiveActorName(actorName)
        demoSandbox?.setActiveActorName(actorName)
    }

    private fun syncDemoState() {
        val sandbox = demoSandbox ?: return
        _uiState.update { prev -> recomputeAnalytics(sandbox.snapshot(prev)) }
        syncActiveActor()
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
            profileListenerJob?.cancel()
            profileListenerJob = launch {
                repo.observeUserProfile(currentUserId)
                    .catch { handleStreamError("profile", it) }
                    .collect { profile ->
                        if (profile != null) {
                            hadUserProfile = true
                            val profileRole = UserRole.fromRaw(profile.activeRole)
                            val lang = AppLanguage.fromRaw(profile.language)
                            _uiState.update { prev ->
                                val effectiveRole = prev.activeStaffMember?.let { UserRole.fromRaw(it.role) } ?: profileRole
                                prev.copy(
                                    userProfile = profile,
                                    activeRole = effectiveRole,
                                    language = lang,
                                    darkMode = profile.darkMode
                                )
                            }
                            syncActiveActor()
                            if (profile.activeShopId.isNotBlank() && profile.activeShopId != observedShopId) {
                                attachShopStreams(profile.activeShopId)
                            }
                        } else if (hadUserProfile && !selfDeletingAccount) {
                            _uiState.update { it.copy(workspaceDeletedExternally = true) }
                        }
                    }
            }

            // Observe Shops
            shopsListenerJob?.cancel()
            shopsListenerJob = launch {
                repo.observeShops(currentUserId)
                    .catch { handleStreamError("shops", it) }
                    .collect { shops ->
                        val activeId = _uiState.value.userProfile?.activeShopId?.ifBlank { observedShopId } ?: observedShopId
                        val currentShop = shops.firstOrNull { it.id == activeId } ?: shops.firstOrNull() ?: Shop()
                        _uiState.update { prev ->
                            val shouldStopLoading = observedShopId == null && shops.isEmpty()
                            prev.copy(
                                shops = shops,
                                activeShop = currentShop,
                                loading = if (shouldStopLoading) false else prev.loading
                            )
                        }
                    }
            }
        }
    }

    private fun scheduleAnalyticsRecompute(debounceMs: Long = 24L) {
        analyticsJob?.cancel()
        analyticsJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val snapshot = _uiState.value
            val computed = withContext(Dispatchers.Default) {
                computeAnalyticsPayload(snapshot)
            }
            _uiState.update { cur ->
                cur.copy(
                    kpis = computed.kpis,
                    dailySalesTrend = computed.dailyTrend,
                    purchaseVsSales = computed.dailyTrend,
                    expensesByCategory = computed.expByCat,
                    topSellingProducts = computed.topProducts,
                    topCustomers = computed.topCustomers,
                    statements = computed.statements
                )
            }
        }
    }

    private fun attachShopStreams(shopId: String) {
        val repo = baseRepo ?: return
        if (observedShopId == shopId) return
        val shopIdForRun = shopId
        val isSwitchingShops = observedShopId != null
        shopListenerJobs.forEach { it.cancel() }
        shopListenerJobs.clear()
        loadedStreams.clear()
        analyticsJob?.cancel()
        observedShopId = shopIdForRun

        // Immediately clear previous shop's transactions, lists, and analytics so a newly created
        // or switched shop always opens cleanly without stale data flashing from another shop.
        if (isSwitchingShops) {
            _uiState.update { prev ->
                val targetShop = prev.shops.firstOrNull { it.id == shopIdForRun } ?: prev.activeShop
                prev.withProducts(emptyList())
                    .withContacts(emptyList())
                    .copy(
                        loading = true,
                        activeShop = targetShop,
                        categories = emptyList(),
                        stockMovements = emptyList(),
                        sales = emptyList(),
                        purchases = emptyList(),
                        payments = emptyList(),
                        expenses = emptyList(),
                        accounts = emptyList(),
                        journalEntries = emptyList(),
                        auditLogs = emptyList(),
                        staff = emptyList(),
                        kpis = DashboardKpis(),
                        dailySalesTrend = emptyList(),
                        purchaseVsSales = emptyList(),
                        expensesByCategory = emptyList(),
                        topSellingProducts = emptyList(),
                        topCustomers = emptyList(),
                        statements = FinancialStatements()
                    )
            }
        }

        // Safety net so initial spinner never hangs if one Firestore listener is delayed offline
        shopListenerJobs += viewModelScope.launch {
            delay(3_000L)
            if (observedShopId == shopIdForRun && _uiState.value.loading) {
                _uiState.update { it.copy(loading = false) }
            }
        }

        fun <T> launchStream(
            tag: String,
            flow: kotlinx.coroutines.flow.Flow<List<T>>,
            affectsAnalytics: Boolean,
            transformList: (List<T>) -> List<T>,
            onData: (ErpUiState, List<T>) -> ErpUiState
        ) {
            shopListenerJobs += viewModelScope.launch {
                flow
                    .map(transformList)
                    .flowOn(Dispatchers.Default)
                    .catch { handleStreamError(tag, it) }
                    .collect { sortedList ->
                        if (observedShopId != shopIdForRun) return@collect
                        loadedStreams += tag
                        val coreReady = loadedStreams.containsAll(CORE_STREAMS)
                        _uiState.update { state ->
                            val updated = onData(state, sortedList)
                            updated.copy(
                                loading = if (coreReady) false else updated.loading,
                                errorMessage = null
                            )
                        }
                        if (affectsAnalytics) {
                            scheduleAnalyticsRecompute()
                        }
                    }
            }
        }

        launchStream("products", repo.observeProducts(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedBy { it.name.lowercase() } }
        ) { s, list -> s.withProducts(list) }

        launchStream("categories", repo.observeCategories(currentUserId, shopId), affectsAnalytics = false,
            transformList = { list -> list.sortedBy { it.name.lowercase() } }
        ) { s, list -> s.copy(categories = list) }

        launchStream("movements", repo.observeStockMovements(currentUserId, shopId), affectsAnalytics = false,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(stockMovements = list) }

        launchStream("contacts", repo.observeContacts(currentUserId, shopId), affectsAnalytics = false,
            transformList = { list -> list.sortedBy { it.name.lowercase() } }
        ) { s, list -> s.withContacts(list) }

        launchStream("sales", repo.observeSales(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(sales = list) }

        launchStream("purchases", repo.observePurchases(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(purchases = list) }

        launchStream("payments", repo.observePayments(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(payments = list) }

        launchStream("expenses", repo.observeExpenses(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(expenses = list) }

        launchStream("accounts", repo.observeAccounts(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedBy { it.code } }
        ) { s, list -> s.copy(accounts = list) }

        launchStream("journals", repo.observeJournalEntries(currentUserId, shopId), affectsAnalytics = true,
            transformList = { list -> list.sortedByDescending { it.dateEpochMs } }
        ) { s, list -> s.copy(journalEntries = list) }

        launchStream("audit_logs", repo.observeAuditLogs(currentUserId, shopId), affectsAnalytics = false,
            transformList = { list -> list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L } }
        ) { s, list -> s.copy(auditLogs = list) }

        launchStream("staff", repo.observeStaff(currentUserId, shopId), affectsAnalytics = false,
            transformList = { list -> list.sortedBy { it.name.lowercase() } }
        ) { s, sorted ->
            val currentStaff = s.activeStaffMember
            if (currentStaff != null) {
                val updated = sorted.firstOrNull { it.id == currentStaff.id }
                val passwordChanged = updated != null &&
                    currentStaff.passwordHash.isNotBlank() &&
                    updated.passwordHash != currentStaff.passwordHash
                if (updated == null || !updated.active || passwordChanged) {
                    val reason = when {
                        updated == null -> "Your staff account was deleted from Firebase. Please sign in with an active account."
                        !updated.active -> "Your staff account was deactivated. Contact your Shop Admin."
                        else -> "Your password was updated. Please sign in again with your new password."
                    }
                    s.copy(
                        staff = sorted,
                        activeStaffMember = null,
                        isStaffSessionLocked = true,
                        sessionLockReason = reason,
                        snackbarMessage = reason
                    )
                } else {
                    s.copy(
                        staff = sorted,
                        activeStaffMember = updated,
                        activeRole = UserRole.fromRaw(updated.role)
                    ).also { syncActiveActor(it) }
                }
            } else {
                s.copy(staff = sorted).also { syncActiveActor(it) }
            }
        }
    }

    private fun handleStreamError(streamName: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $streamName", rootError)
        val shouldRevalidateAuth = firestoreError != null &&
            (firestoreError.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                firestoreError.code == FirebaseFirestoreException.Code.UNAUTHENTICATED)
        _uiState.update {
            it.copy(
                loading = false,
                errorMessage = rootError.message ?: "Error syncing $streamName",
                authRevalidationNonce = if (shouldRevalidateAuth) it.authRevalidationNonce + 1 else it.authRevalidationNonce
            )
        }
    }

    fun selectPeriod(period: DashboardPeriod, customStart: Long? = null, customEnd: Long? = null) {
        _uiState.update { state ->
            state.copy(
                selectedPeriod = period,
                customStartMs = customStart ?: state.customStartMs,
                customEndMs = customEnd ?: state.customEndMs
            )
        }
        scheduleAnalyticsRecompute(debounceMs = 0L)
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
            delay(120L)
            _uiState.update { it.copy(refreshing = false) }
            scheduleAnalyticsRecompute(debounceMs = 0L)
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun runAction(
        successMessage: String,
        actionKey: String = successMessage,
        block: suspend () -> Result<Any>
    ) {
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val res = block()
                res.onSuccess {
                    if (isDemo) syncDemoState()
                    showSnackbar(successMessage)
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Operation failed")
                }
            } finally {
                activeActionKeys.remove(actionKey)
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
        locationName: String = _uiState.value.activeShop.effectiveLocations().firstOrNull() ?: "Main Warehouse",
        customPayments: List<Pair<String, Long>> = emptyList(),
        referenceNumber: String = ""
    ) {
        val actionKey = "create_sale"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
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
            } finally {
                activeActionKeys.remove(actionKey)
            }
        }
    }

    fun advanceSalesOrder(
        saleId: String,
        action: String,
        customDeliveryQtys: Map<Int, Long> = emptyMap()
    ) = runAction(
        successMessage = if (action == "DELIVER_PARTIAL") "Partial delivery recorded" else "Sales order updated ($action)",
        actionKey = "sale_action_${saleId}_$action"
    ) {
        val s = _uiState.value
        demoSandbox?.advanceSalesOrder(saleId, action, customDeliveryQtys)
            ?: tradeRepo!!.advanceSalesOrder(s.activeShop, s.activeRole, saleId, action, customDeliveryQtys)
    }

    fun returnSale(saleId: String) = runAction(
        successMessage = "Sales return processed & reversed",
        actionKey = "return_sale_$saleId"
    ) {
        val s = _uiState.value
        demoSandbox?.returnSale(saleId)
            ?: tradeRepo!!.returnSale(s.activeShop, s.activeRole, saleId)
    }

    fun deleteSales(saleIds: List<String>, reason: String = "") {
        if (saleIds.isEmpty()) return
        val actionKey = "delete_sales"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.deleteSales(saleIds, reason)
                    ?: tradeRepo!!.deleteSales(s.activeShop, s.activeRole, saleIds, reason)
                res.onSuccess { count ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Deleted $count sale transaction(s)")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to delete sales")
                }
            } finally {
                activeActionKeys.remove(actionKey)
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
        locationName: String = _uiState.value.activeShop.effectiveLocations().firstOrNull() ?: "Main Warehouse"
    ) {
        val actionKey = "create_po"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.createPurchaseOrder(vendorId, vendorName, lines, applyVat, note, locationName)
                    ?: tradeRepo!!.createPurchaseOrder(s.activeShop, s.activeRole, vendorId, vendorName, lines, applyVat, note, locationName)
                res.onSuccess { po ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Purchase Order $po created")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to create PO")
                }
            } finally {
                activeActionKeys.remove(actionKey)
            }
        }
    }

    fun processPurchaseAction(
        purchaseId: String,
        action: String,
        customReceiveQtys: Map<Int, Long> = emptyMap()
    ) = runAction(
        successMessage = if (action == "RECEIVE_PARTIAL") "Partial goods receipt recorded" else "Purchase updated ($action)",
        actionKey = "purchase_action_${purchaseId}_$action"
    ) {
        val s = _uiState.value
        demoSandbox?.processPurchaseAction(purchaseId, action, customReceiveQtys)
            ?: tradeRepo!!.processPurchaseAction(s.activeShop, s.activeRole, purchaseId, action, customReceiveQtys)
    }

    fun deletePurchases(purchaseIds: List<String>, reason: String = "") {
        if (purchaseIds.isEmpty()) return
        val actionKey = "delete_purchases"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.deletePurchases(purchaseIds, reason)
                    ?: tradeRepo!!.deletePurchases(s.activeShop, s.activeRole, purchaseIds, reason)
                res.onSuccess { count ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Deleted $count purchase transaction(s)")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to delete purchases")
                }
            } finally {
                activeActionKeys.remove(actionKey)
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
        payNow: Boolean,
        initialPaidPaisa: Long? = null
    ) = runAction("Expense recorded") {
        val s = _uiState.value
        demoSandbox?.createExpense(category, description, amountPaisa, paymentMethod, receiptRef, payNow, initialPaidPaisa)
            ?: financeRepo!!.createExpense(s.activeShop, s.activeRole, category, description, amountPaisa, paymentMethod, receiptRef, payNow, initialPaidPaisa)
    }

    fun advanceExpense(
        expenseId: String,
        action: String,
        methodCode: String = "CASH",
        payAmountPaisa: Long? = null
    ) =
        runAction(if (action == "PAY") "Expense payment posted" else "Expense $action completed") {
            val s = _uiState.value
            demoSandbox?.advanceExpense(expenseId, action, methodCode, payAmountPaisa)
                ?: financeRepo!!.advanceExpense(s.activeShop, s.activeRole, expenseId, action, methodCode, payAmountPaisa)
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
        val actionKey = "delete_expenses"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.deleteExpenses(expenseIds, reason)
                    ?: financeRepo!!.deleteExpenses(s.activeShop, s.activeRole, expenseIds, reason)
                res.onSuccess { count ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Deleted $count expense record(s)")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to delete expenses")
                }
            } finally {
                activeActionKeys.remove(actionKey)
            }
        }
    }

    fun postManualJournal(debitCode: String, creditCode: String, amountPaisa: Long, description: String) =
        runAction("Balanced journal entry posted") {
            val s = _uiState.value
            demoSandbox?.postManualJournal(debitCode, creditCode, amountPaisa, description)
                ?: financeRepo!!.postManualJournal(s.activeShop, s.activeRole, debitCode, creditCode, amountPaisa, description)
        }

    fun reverseJournalEntry(entry: JournalEntry) = runAction(
        successMessage = "Journal entry reversed with mirror entry",
        actionKey = "reverse_journal_${entry.id}"
    ) {
        val s = _uiState.value
        demoSandbox?.reverseJournalEntry(entry)
            ?: financeRepo!!.reverseJournalEntry(s.activeShop, s.activeRole, entry)
    }

    fun deleteJournalEntries(entryIds: List<String>, reason: String = "") {
        if (entryIds.isEmpty()) return
        val actionKey = "delete_journals"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.deleteJournalEntries(entryIds, reason)
                    ?: financeRepo!!.deleteJournalEntries(s.activeShop, s.activeRole, entryIds, reason)
                res.onSuccess { count ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Deleted $count journal entry(ies) & rolled back balances")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to delete journal entries")
                }
            } finally {
                activeActionKeys.remove(actionKey)
            }
        }
    }

    fun deletePayments(paymentIds: List<String>) {
        if (paymentIds.isEmpty()) return
        val actionKey = "delete_payments"
        if (!activeActionKeys.add(actionKey)) return
        viewModelScope.launch {
            try {
                syncActiveActor()
                val s = _uiState.value
                val res = demoSandbox?.deletePayments(paymentIds)
                    ?: financeRepo!!.deletePayments(s.activeShop, s.activeRole, paymentIds)
                res.onSuccess { count ->
                    if (isDemo) syncDemoState()
                    showSnackbar("Deleted $count payment record(s)")
                }.onFailure { err ->
                    showSnackbar(err.localizedMessage ?: "Failed to delete payments")
                }
            } finally {
                activeActionKeys.remove(actionKey)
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

    fun deleteAccountPermanently(
        reauthenticateIfNeeded: (suspend () -> Result<Unit>)? = null,
        onBeforeDelete: () -> Unit = {},
        onDeleteFailed: () -> Unit = {},
        onDeleted: suspend () -> Unit
    ) {
        val s = _uiState.value
        if (s.isDeletingAccount) return
        if (!PermissionGuard.hasPermission(s.activeRole, Permission.DELETE_CLIENT_ACCOUNT, s.activeShop.rolePermissions)) {
            showSnackbar("Access denied: ${s.activeRole.label} lacks '${Permission.DELETE_CLIENT_ACCOUNT.label}' permission.")
            return
        }
        if (isDemo) {
            viewModelScope.launch { onDeleted() }
            return
        }
        viewModelScope.launch {
            selfDeletingAccount = true
            _uiState.update { it.copy(isDeletingAccount = true) }
            onBeforeDelete()

            // Cancel all live Firestore listeners so partial deletes never emit transient UI states
            val prevShopId = observedShopId
            shopListenerJobs.forEach { it.cancel() }
            shopListenerJobs.clear()
            profileListenerJob?.cancel()
            shopsListenerJob?.cancel()

            val res = withContext(NonCancellable) {
                val deleteResult = financeRepo!!.deleteUserAccountPermanently(
                    shop = s.activeShop,
                    role = s.activeRole,
                    reauthenticateIfNeeded = reauthenticateIfNeeded
                )
                if (deleteResult.isSuccess) {
                    onDeleted()
                }
                deleteResult
            }
            res.onFailure { err ->
                selfDeletingAccount = false
                _uiState.update { it.copy(isDeletingAccount = false) }
                onDeleteFailed()
                // Re-attach streams cleanly if deletion was cancelled or failed
                observedShopId = null
                if (!prevShopId.isNullOrBlank()) {
                    attachShopStreams(prevShopId)
                }
                bootstrapAndObserve()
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

    suspend fun loginWithShopCredentials(identifier: String, password: String): String? {
        val staffSnapshot = _uiState.value.staff
        val result = withContext(Dispatchers.Default) {
            PasswordHasher.authenticateStaff(staffSnapshot, identifier, password)
        }
        return when (result) {
            is StaffLoginResult.Success -> {
                val member = result.member
                val memberRole = UserRole.fromRaw(member.role)
                demoSandbox?.switchRole(memberRole)
                _uiState.update {
                    it.copy(
                        activeStaffMember = member,
                        activeRole = memberRole,
                        isStaffSessionLocked = false,
                        sessionLockReason = null,
                        snackbarMessage = "Signed in as ${member.name} (${memberRole.label})"
                    )
                }
                syncActiveActor()
                null
            }
            is StaffLoginResult.Error -> result.message
        }
    }

    fun lockSessionForUserSwitch() {
        _uiState.update {
            it.copy(isStaffSessionLocked = true, sessionLockReason = null)
        }
    }

    fun resumeAsGoogleOwner() {
        val profileRole = _uiState.value.userProfile?.activeRole?.let { UserRole.fromRaw(it) } ?: UserRole.ADMIN
        demoSandbox?.switchRole(UserRole.ADMIN)
        _uiState.update {
            it.copy(
                activeStaffMember = null,
                activeRole = if (isDemo) UserRole.ADMIN else profileRole,
                isStaffSessionLocked = false,
                sessionLockReason = null,
                snackbarMessage = "Signed in as Shop Owner"
            )
        }
        syncActiveActor()
    }

    fun switchShop(shopId: String) = runAction("Switched active shop") {
        demoSandbox?.switchShop(shopId) ?: financeRepo!!.updateUserPreferences(activeShopId = shopId)
    }

    fun createNewShop(name: String, address: String, phone: String) = runAction("New shop created") {
        val s = _uiState.value
        demoSandbox?.createShop(name, address, phone)
            ?: financeRepo!!.createAdditionalShop(s.activeRole, name, address, phone, s.activeShop.rolePermissions)
    }

    fun deleteShop(shopId: String) = runAction("Shop deleted") {
        val s = _uiState.value
        if (s.shops.size <= 1) {
            return@runAction Result.failure(
                IllegalStateException("Minimum 1 shop is required. Create another shop before deleting this one.")
            )
        }
        demoSandbox?.deleteShop(shopId)
            ?: financeRepo!!.deleteShop(shopId, s.activeRole, s.activeShop.rolePermissions)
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

    fun addStaffMember(name: String, email: String, phone: String, staffRole: UserRole, initialPassword: String = "") =
        runAction("Staff member added") {
            val s = _uiState.value
            val sandbox = demoSandbox
            if (sandbox != null) {
                withContext(Dispatchers.Default) { sandbox.addStaff(name, email, phone, staffRole, initialPassword) }
            } else {
                financeRepo!!.addStaffMember(s.activeShop.id, s.activeRole, name, email, phone, staffRole, s.activeShop.rolePermissions, initialPassword)
            }
        }

    fun changeStaffPassword(staffId: String, staffName: String, newPassword: String) =
        runAction("Password updated for $staffName") {
            val s = _uiState.value
            val sandbox = demoSandbox
            if (sandbox != null) {
                withContext(Dispatchers.Default) { sandbox.changeStaffPassword(staffId, staffName, newPassword) }
            } else {
                financeRepo!!.changeStaffPassword(s.activeShop.id, s.activeRole, staffId, staffName, newPassword, s.activeShop.rolePermissions)
            }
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

    suspend fun buildBackupJsonAsync(): String = withContext(Dispatchers.Default) {
        buildBackupJson()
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

    private data class AnalyticsPayload(
        val kpis: DashboardKpis,
        val dailyTrend: List<ChartBucket>,
        val expByCat: List<ChartBucket>,
        val topProducts: List<TopProductStat>,
        val topCustomers: List<TopCustomerStat>,
        val statements: FinancialStatements
    )

    private fun recomputeAnalytics(state: ErpUiState): ErpUiState {
        val computed = computeAnalyticsPayload(state)
        return state.copy(
            kpis = computed.kpis,
            dailySalesTrend = computed.dailyTrend,
            purchaseVsSales = computed.dailyTrend,
            expensesByCategory = computed.expByCat,
            topSellingProducts = computed.topProducts,
            topCustomers = computed.topCustomers,
            statements = computed.statements
        )
    }

    private fun computeAnalyticsPayload(state: ErpUiState): AnalyticsPayload {
        val nowMs = System.currentTimeMillis()
        val (startMs, endMs) = MoneyUtils.dateRangeForPeriod(
            state.selectedPeriod,
            nowMs = nowMs,
            customStartMs = state.customStartMs,
            customEndMs = state.customEndMs
        )

        // Compute start of the 7-day rolling window once (zero Calendar.clone calls)
        val cal = Calendar.getInstance(MoneyUtils.DHAKA_TZ).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        val firstDayStartMs = cal.timeInMillis
        val sevenDayEndMs = firstDayStartMs + 7L * 86_400_000L
        val dailySales = LongArray(7)
        val dailyPurchases = LongArray(7)

        // Single pass over sales: period totals + 7-day buckets + top products (by units) + top 10 customers (by sales)
        var periodSalesTotal = 0L
        var periodNetSales = 0L
        var periodCogs = 0L
        val topMap = HashMap<String, TopProductStat>(32)
        val customerMap = HashMap<String, TopCustomerStat>(32)
        for (sale in state.sales) {
            val st = sale.status
            if (st == SaleStatus.DRAFT.name || st == SaleStatus.CANCELLED.name || st == SaleStatus.RETURNED.name) continue
            val ts = sale.dateEpochMs
            if (ts in startMs..endMs) {
                periodSalesTotal += sale.totalPaisa
                periodNetSales += (sale.subtotalPaisa - sale.discountPaisa)
                periodCogs += sale.cogsPaisa
            }
            if (ts in firstDayStartMs until sevenDayEndMs) {
                val bucket = ((ts - firstDayStartMs) / 86_400_000L).toInt()
                if (bucket in 0..6) dailySales[bucket] += sale.totalPaisa
            }
            val custName = sale.customerName.trim().ifBlank { "Walk-in Customer" }
            val custKey = sale.customerId.trim().ifBlank { "name:${custName.lowercase()}" }
            val prevCust = customerMap[custKey]
            customerMap[custKey] = TopCustomerStat(
                customerKey = custKey,
                customerName = prevCust?.customerName ?: custName,
                orderCount = (prevCust?.orderCount ?: 0) + 1,
                totalSalesPaisa = (prevCust?.totalSalesPaisa ?: 0L) + sale.totalPaisa,
                duePaisa = (prevCust?.duePaisa ?: 0L) + sale.duePaisa
            )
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
        val topProducts = topMap.values
            .sortedWith(compareByDescending<TopProductStat> { it.unitsSold }.thenByDescending { it.revenuePaisa })
            .take(6)
        val topCustomers = customerMap.values
            .sortedWith(compareByDescending<TopCustomerStat> { it.totalSalesPaisa }.thenByDescending { it.orderCount })
            .take(10)

        // Single pass over purchases: period total + 7-day buckets
        var periodPurchaseTotal = 0L
        for (po in state.purchases) {
            val st = po.status
            if (st == PurchaseStatus.DRAFT.name || st == PurchaseStatus.CANCELLED.name || st == PurchaseStatus.RETURNED.name) continue
            val ts = po.dateEpochMs
            if (ts in startMs..endMs) {
                periodPurchaseTotal += po.totalPaisa
            }
            if (ts in firstDayStartMs until sevenDayEndMs) {
                val bucket = ((ts - firstDayStartMs) / 86_400_000L).toInt()
                if (bucket in 0..6) dailyPurchases[bucket] += po.totalPaisa
            }
        }

        // Build 7-day chart buckets in O(7)
        val dailyTrend = List(7) { idx ->
            ChartBucket(
                label = MoneyUtils.formatDate(firstDayStartMs + idx * 86_400_000L, "dd MMM"),
                primaryValue = dailySales[idx],
                secondaryValue = dailyPurchases[idx]
            )
        }

        // Single pass over expenses: period total + category breakdown
        var periodExpensesTotal = 0L
        val expByCatTotals = HashMap<String, Long>(16)
        for (exp in state.expenses) {
            val isPaid = exp.status == ExpenseStatus.PAID.name
            val isPartial = exp.status == ExpenseStatus.PARTIAL_PAID.name
            val isPosted = isPaid || isPartial || exp.status == ExpenseStatus.UNPAID.name
            if (!isPosted) continue
            if (exp.dateEpochMs in startMs..endMs) {
                periodExpensesTotal += exp.amountPaisa
            }
            expByCatTotals[exp.category] = (expByCatTotals[exp.category] ?: 0L) + exp.amountPaisa
        }
        val expByCat = expByCatTotals.entries
            .map { (cat, total) -> ChartBucket(label = cat, primaryValue = total) }
            .sortedByDescending { it.primaryValue }

        // Single pass over payments: period customer collections & vendor payments
        var periodCollections = 0L
        var periodVendorPaid = 0L
        for (pay in state.payments) {
            if (pay.dateEpochMs !in startMs..endMs) continue
            when (pay.direction) {
                "CUSTOMER_RECEIPT" -> periodCollections += pay.amountPaisa
                "VENDOR_PAYMENT" -> periodVendorPaid += pay.amountPaisa
            }
        }

        // Single pass over products: inventory valuation + low stock count
        var totalInventoryVal = 0L
        var lowStockCount = 0
        for (prod in state.products) {
            totalInventoryVal += InventoryEngine.computeValuationPaisa(prod.currentStock, prod.costPricePaisa)
            if (prod.status == "ACTIVE" && prod.currentStock <= prod.minStock) {
                lowStockCount++
            }
        }

        // Aggregate liquid KPI balances across ALL Cash, Bank, Bkash, Nagad, Rocket & custom accounts
        var cashBal = 0L
        var bankAndMfsBal = 0L
        for (acct in state.accounts) {
            when {
                FinancialStatementEngine.isCashAccount(acct) -> cashBal += acct.balancePaisa
                FinancialStatementEngine.isBankOrMfsAccount(acct) -> bankAndMfsBal += acct.balancePaisa
            }
        }

        // Authoritative Double-Entry Financial Statements (Trial Balance, P&L, Balance Sheet, Cash Flow)
        val statements = FinancialStatementEngine.computeAllTime(
            accounts = state.accounts,
            journalEntries = state.journalEntries
        )

        val kpis = DashboardKpis(
            periodSalesPaisa = periodSalesTotal,
            periodPurchasePaisa = periodPurchaseTotal,
            periodExpensesPaisa = periodExpensesTotal,
            periodCollectionsPaisa = periodCollections,
            periodPaymentsPaisa = periodVendorPaid,
            cashBalancePaisa = cashBal,
            bankAndMfsBalancePaisa = bankAndMfsBal,
            customerReceivablesPaisa = statements.accountsReceivablePaisa,
            vendorPayablesPaisa = statements.accountsPayablePaisa,
            totalInventoryValuePaisa = totalInventoryVal,
            lowStockCount = lowStockCount,
            estimatedGrossProfitPaisa = periodNetSales - periodCogs
        )

        return AnalyticsPayload(
            kpis = kpis,
            dailyTrend = dailyTrend,
            expByCat = expByCat,
            topProducts = topProducts,
            topCustomers = topCustomers,
            statements = statements
        )
    }

    private companion object {
        const val TAG = "ErpViewModel"
        val CORE_STREAMS = setOf("products", "sales", "purchases", "expenses", "accounts", "journals")
    }
}
