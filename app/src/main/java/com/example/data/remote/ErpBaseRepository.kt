package com.example.data.remote

import android.content.Context
import com.example.R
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
import com.example.data.model.ShopMasterDefaults
import com.example.data.model.StaffMember
import com.example.data.model.StockMovement
import com.example.data.model.UserProfile
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Core Firestore access layer bound strictly to the provisioned named database ID
 * (`R.string.firestore_database_id`), enforcing user isolation, shop isolation,
 * atomic double-entry journal helpers, and first-launch retail shop initialization.
 */
class ErpBaseRepository(
    val db: FirebaseFirestore,
    val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun userDoc(uid: String): DocumentReference =
        db.collection("users").document(uid)

    fun shopsCol(uid: String): CollectionReference =
        userDoc(uid).collection("shops")

    fun shopDoc(uid: String, shopId: String): DocumentReference =
        shopsCol(uid).document(shopId)

    fun shopSubCol(uid: String, shopId: String, name: String): CollectionReference =
        shopDoc(uid, shopId).collection(name)

    fun accountDoc(uid: String, shopId: String, code: String): DocumentReference =
        shopSubCol(uid, shopId, "accounts").document("acc_$code")

    fun <T : Any> observeSubCollection(
        uid: String,
        shopId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        require(uid.isNotBlank() && shopId.isNotBlank()) { "Valid uid and shopId required" }
        val colPath = "users/$uid/shops/$shopId/$collectionName"
        emitAll(
            shopSubCol(uid, shopId, collectionName)
                .snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, colPath)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeShops(uid: String): Flow<List<Shop>> = flow {
        val path = "users/$uid/shops"
        emitAll(
            shopsCol(uid).snapshots()
                .map { snap -> snap.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProducts(uid: String, shopId: String) = observeSubCollection(uid, shopId, "products", Product::class.java)
    fun observeCategories(uid: String, shopId: String) = observeSubCollection(uid, shopId, "categories", ProductCategory::class.java)
    fun observeStockMovements(uid: String, shopId: String) = observeSubCollection(uid, shopId, "stock_movements", StockMovement::class.java)
    fun observeContacts(uid: String, shopId: String) = observeSubCollection(uid, shopId, "contacts", Contact::class.java)
    fun observeSales(uid: String, shopId: String) = observeSubCollection(uid, shopId, "sales", SaleRecord::class.java)
    fun observePurchases(uid: String, shopId: String) = observeSubCollection(uid, shopId, "purchases", PurchaseRecord::class.java)
    fun observePayments(uid: String, shopId: String) = observeSubCollection(uid, shopId, "payments", PaymentRecord::class.java)
    fun observeExpenses(uid: String, shopId: String) = observeSubCollection(uid, shopId, "expenses", ExpenseRecord::class.java)
    fun observeAccounts(uid: String, shopId: String) = observeSubCollection(uid, shopId, "accounts", LedgerAccount::class.java)
    fun observeJournalEntries(uid: String, shopId: String) = observeSubCollection(uid, shopId, "journal_entries", JournalEntry::class.java)
    fun observeAuditLogs(uid: String, shopId: String) = observeSubCollection(uid, shopId, "audit_logs", AuditLog::class.java)
    fun observeStaff(uid: String, shopId: String) = observeSubCollection(uid, shopId, "staff", StaffMember::class.java)

    /**
     * Reads all referenced LedgerAccount docs inside a Firestore transaction BEFORE writes.
     */
    fun readAccountsInTx(
        tx: Transaction,
        uid: String,
        shopId: String,
        accountCodes: Set<String>
    ): Map<String, DocumentSnapshot> {
        return accountCodes.associateWith { code -> tx.get(accountDoc(uid, shopId, code)) }
    }

    /**
     * Writes balanced double-entry journal and updates all affected Chart of Accounts balances
     * inside an already-open Firestore transaction.
     */
    fun writeJournalAndUpdateAccountsInTx(
        tx: Transaction,
        uid: String,
        shopId: String,
        accountSnapshots: Map<String, DocumentSnapshot>,
        validated: AccountingEngine.ValidatedJournal,
        entryDocId: String,
        entryNumber: String,
        referenceType: String,
        referenceId: String,
        description: String,
        dateEpochMs: Long,
        idempotencyKey: String
    ) {
        // Accumulate per-account net balance delta
        val deltasByCode = mutableMapOf<String, Long>()
        for (line in validated.lines) {
            val snap = accountSnapshots[line.accountCode]
            val acctTypeStr = snap?.getString("accountType")
                ?: ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == line.accountCode }?.accountType?.name
                ?: "ASSET"
            val acctType = AccountType.fromRaw(acctTypeStr)
            val delta = AccountingEngine.computeAccountBalanceDelta(acctType, line.debitPaisa, line.creditPaisa)
            deltasByCode[line.accountCode] = (deltasByCode[line.accountCode] ?: 0L) + delta
        }

        // Update or lazily initialize each affected account
        for ((code, delta) in deltasByCode) {
            val ref = accountDoc(uid, shopId, code)
            val snap = accountSnapshots[code]
            if (snap != null && snap.exists()) {
                val oldBal = snap.getLong("balancePaisa") ?: 0L
                tx.update(
                    ref,
                    mapOf(
                        "balancePaisa" to (oldBal + delta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val spec = ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == code }
                tx.set(
                    ref,
                    mapOf(
                        "shopId" to shopId,
                        "code" to code,
                        "name" to (spec?.name ?: "Account $code"),
                        "accountType" to (spec?.accountType?.name ?: "ASSET"),
                        "subType" to (spec?.subType ?: "GENERAL"),
                        "balancePaisa" to delta,
                        "systemAccount" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        // Write immutable POSTED journal entry
        val jeRef = shopSubCol(uid, shopId, "journal_entries").document(entryDocId)
        tx.set(
            jeRef,
            mapOf(
                "shopId" to shopId,
                "entryNumber" to entryNumber,
                "dateEpochMs" to dateEpochMs,
                "referenceType" to referenceType,
                "referenceId" to referenceId,
                "description" to description.take(300),
                "status" to "POSTED",
                "reversedByEntryId" to "",
                "totalDebitPaisa" to validated.totalDebitPaisa,
                "totalCreditPaisa" to validated.totalCreditPaisa,
                "lines" to validated.lines.map {
                    mapOf(
                        "accountCode" to it.accountCode,
                        "accountName" to it.accountName,
                        "debitPaisa" to it.debitPaisa,
                        "creditPaisa" to it.creditPaisa
                    )
                },
                "idempotencyKey" to idempotencyKey,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
    }

    fun writeAuditLogInTx(
        tx: Transaction,
        uid: String,
        shopId: String,
        role: UserRole,
        action: String,
        module: String,
        entityId: String,
        summary: String,
        changeType: String? = null,
        entityRef: String? = null,
        beforeSnapshot: String? = null,
        afterSnapshot: String? = null,
        reason: String? = null
    ) {
        val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val ref = shopSubCol(uid, shopId, "audit_logs").document(logId)
        val payload = linkedMapOf<String, Any>(
            "shopId" to shopId,
            "actorUid" to uid,
            "actorRole" to role.name,
            "action" to action.take(60),
            "module" to module.take(40),
            "entityId" to entityId.take(128),
            "summary" to summary.take(300),
            "createdAt" to FieldValue.serverTimestamp()
        )
        val validChangeType = changeType?.trim()?.uppercase()
        if (validChangeType in setOf("CREATED", "MODIFIED", "REVERSED", "DELETED")) {
            payload["changeType"] = validChangeType!!
        }
        entityRef?.trim()?.takeIf { it.isNotBlank() }?.let { payload["entityRef"] = it.take(120) }
        beforeSnapshot?.trim()?.takeIf { it.isNotBlank() }?.let { payload["beforeSnapshot"] = it.take(600) }
        afterSnapshot?.trim()?.takeIf { it.isNotBlank() }?.let { payload["afterSnapshot"] = it.take(600) }
        reason?.trim()?.takeIf { it.isNotBlank() }?.let { payload["reason"] = it.take(250) }
        tx.set(ref, payload)
    }

    /**
     * Queries a shop sub-collection for all documents whose `referenceId` is in [referenceIds].
     * Uses single-field `whereIn` chunks of 10 (no custom composite indexes required).
     */
    suspend fun findRelatedDocIdsByReferenceIds(
        uid: String,
        shopId: String,
        subCollection: String,
        referenceIds: Collection<String>
    ): List<String> {
        val cleanRefs = referenceIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanRefs.isEmpty()) return emptyList()
        val found = linkedSetOf<String>()
        for (chunk in cleanRefs.chunked(10)) {
            val snap = shopSubCol(uid, shopId, subCollection)
                .whereIn("referenceId", chunk)
                .get()
                .await()
            for (doc in snap.documents) {
                found.add(doc.id)
            }
        }
        return found.toList()
    }

    /**
     * Given an initial set of journal entry IDs, also discovers any REVERSAL journal entries
     * whose `referenceId` points to any of them (or vice versa via `reversedByEntryId`).
     */
    suspend fun expandJournalIdsWithReversals(
        uid: String,
        shopId: String,
        seedJournalIds: Collection<String>
    ): List<String> {
        val allIds = linkedSetOf<String>()
        allIds.addAll(seedJournalIds.filter { it.isNotBlank() })
        if (allIds.isEmpty()) return emptyList()

        val reversalIds = findRelatedDocIdsByReferenceIds(uid, shopId, "journal_entries", allIds)
        allIds.addAll(reversalIds)
        return allIds.toList()
    }

    /**
     * Extracts all Chart of Accounts codes referenced across the given journal entry snapshots.
     */
    @Suppress("UNCHECKED_CAST")
    fun extractAccountCodesFromJournalSnaps(jeSnaps: List<DocumentSnapshot>): Set<String> {
        val codes = mutableSetOf<String>()
        for (snap in jeSnaps) {
            if (!snap.exists()) continue
            val rawLines = (snap.get("lines") as? List<Map<String, Any?>>).orEmpty()
            for (l in rawLines) {
                (l["accountCode"] as? String)?.takeIf { it.isNotBlank() }?.let { codes.add(it) }
            }
        }
        return codes
    }

    /**
     * Rolls back account balance impacts for all given journal entry snapshots and deletes them
     * inside an already-open Firestore transaction. Every stored journal entry (POSTED or REVERSED)
     * applied its debit/credit lines once upon creation, so reversing every deleted entry keeps
     * the Trial Balance strictly balanced (even when deleting both an entry and its reversal).
     */
    @Suppress("UNCHECKED_CAST")
    fun rollbackJournalsAndAccountsInTx(
        tx: Transaction,
        jeSnaps: List<DocumentSnapshot>,
        acctSnaps: Map<String, DocumentSnapshot>
    ) {
        val rollbackDeltas = mutableMapOf<String, Long>()
        for (snap in jeSnaps) {
            if (!snap.exists()) continue
            val rawLines = (snap.get("lines") as? List<Map<String, Any?>>).orEmpty()
            for (l in rawLines) {
                val code = l["accountCode"] as? String ?: continue
                val dr = (l["debitPaisa"] as? Number)?.toLong() ?: 0L
                val cr = (l["creditPaisa"] as? Number)?.toLong() ?: 0L
                val typeStr = acctSnaps[code]?.getString("accountType")
                    ?: ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == code }?.accountType?.name
                    ?: "ASSET"
                val originalDelta = AccountingEngine.computeAccountBalanceDelta(AccountType.fromRaw(typeStr), dr, cr)
                rollbackDeltas[code] = (rollbackDeltas[code] ?: 0L) - originalDelta
            }
        }

        for ((code, delta) in rollbackDeltas) {
            val snap = acctSnaps[code]
            if (snap != null && snap.exists() && delta != 0L) {
                val oldBal = snap.getLong("balancePaisa") ?: 0L
                tx.update(
                    snap.reference,
                    mapOf("balancePaisa" to (oldBal + delta), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
        }
        for (snap in jeSnaps) {
            if (snap.exists()) tx.delete(snap.reference)
        }
    }

    /**
     * Rolls back product currentStock & locationStocks for all given stock_movement snapshots
     * and deletes those movement documents inside an already-open Firestore transaction.
     */
    @Suppress("UNCHECKED_CAST")
    fun rollbackStockMovementsAndProductsInTx(
        tx: Transaction,
        movSnaps: List<DocumentSnapshot>,
        prodSnaps: Map<String, DocumentSnapshot>
    ) {
        data class ProdMutableState(
            val snap: DocumentSnapshot,
            var currentStock: Long,
            val locStocks: MutableMap<String, Long>,
            var dirty: Boolean = false
        )

        val states = mutableMapOf<String, ProdMutableState>()
        for ((prodId, snap) in prodSnaps) {
            if (!snap.exists()) continue
            val curStock = snap.getLong("currentStock") ?: 0L
            val fallbackLoc = (snap.getString("locationName") ?: "Main Store").ifBlank { "Main Store" }
            val rawLoc = snap.get("locationStocks") as? Map<String, Any?>
            val locMap = linkedMapOf<String, Long>()
            if (rawLoc.isNullOrEmpty()) {
                locMap[fallbackLoc] = curStock
            } else {
                for ((k, v) in rawLoc) {
                    val qty = (v as? Number)?.toLong() ?: 0L
                    if (k.isNotBlank()) locMap[k] = qty
                }
            }
            states[prodId] = ProdMutableState(snap, curStock, locMap)
        }

        for (mov in movSnaps) {
            if (!mov.exists()) continue
            val prodId = mov.getString("productId") ?: ""
            val qtyDelta = mov.getLong("quantityDelta") ?: 0L
            val locFrom = mov.getString("locationFrom") ?: ""
            val locTo = mov.getString("locationTo") ?: ""
            val st = states[prodId]
            if (st != null && qtyDelta != 0L) {
                st.currentStock = maxOf(0L, st.currentStock - qtyDelta)
                val defaultLoc = (st.snap.getString("locationName") ?: "Main Store").ifBlank { "Main Store" }
                if (qtyDelta < 0L) {
                    // Stock previously left locationFrom -> restore it back
                    val loc = locFrom.ifBlank { defaultLoc }
                    st.locStocks[loc] = (st.locStocks[loc] ?: 0L) + (-qtyDelta)
                } else {
                    // Stock previously entered locationTo -> deduct it back
                    val loc = locTo.ifBlank { defaultLoc }
                    st.locStocks[loc] = maxOf(0L, (st.locStocks[loc] ?: 0L) - qtyDelta)
                }
                st.dirty = true
            }
            tx.delete(mov.reference)
        }

        for ((_, st) in states) {
            if (st.dirty) {
                tx.update(
                    st.snap.reference,
                    mapOf(
                        "currentStock" to st.currentStock,
                        "locationStocks" to st.locStocks,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
    }

    /**
     * Ensures the authenticated user has a profile, an active shop, default Chart of Accounts,
     * and realistic initial sample Dhaka retail shop data (idempotent: executes once per account).
     */
    suspend fun ensureInitializedWorkspace(): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            val userSnap = userDoc(uid).get().await()
            if (userSnap.exists()) {
                val activeShopId = userSnap.getString("activeShopId").orEmpty()
                if (activeShopId.isNotBlank()) {
                    val shopSnap = shopDoc(uid, activeShopId).get().await()
                    if (shopSnap.exists()) {
                        return Result.success(activeShopId)
                    }
                }
            }

            val shopId = "shop_primary"
            val user = auth.currentUser
            val displayName = user?.displayName?.takeIf { it.isNotBlank() } ?: "Shop Owner"
            val email = user?.email.orEmpty()
            val now = System.currentTimeMillis()
            val batch = db.batch()

            // 1. User Profile
            batch.set(
                userDoc(uid),
                mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName.take(100),
                    "activeShopId" to shopId,
                    "activeRole" to UserRole.ADMIN.name,
                    "language" to "EN",
                    "darkMode" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. Active Shop Profile
            batch.set(
                shopDoc(uid, shopId),
                mapOf(
                    "ownerId" to uid,
                    "shopName" to "Dhaka Smart Mart",
                    "address" to "House 14, Road 11, Banani, Dhaka-1213",
                    "phone" to "+880 1711-004580",
                    "currencyCode" to "BDT",
                    "currencySymbol" to "৳",
                    "timezone" to "Asia/Dhaka",
                    "invoicePrefix" to "INV",
                    "defaultVatRateBps" to 500,
                    "allowNegativeStock" to false,
                    "requireExpenseApproval" to true,
                    "financialYear" to "2026-2027",
                    "fiscalLockEpochMs" to 0L,
                    "seeded" to true,
                    "rolePermissions" to PermissionGuard.defaultRolePermissionsMap(),
                    "unitsOfMeasure" to ShopMasterDefaults.DEFAULT_UNITS,
                    "locations" to ShopMasterDefaults.DEFAULT_LOCATIONS,
                    "paymentMethods" to ShopMasterDefaults.DEFAULT_PAYMENT_METHODS.map { it.toMap() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Default Chart of Accounts with balanced opening equity
            // Assets: Cash 125,000 + Bank 250,000 + MFS 45,000 + Inventory 266,500 + AR 18,500 = 705,000 BDT
            // Liabilities: AP 25,000 BDT -> Owner's Equity = 680,000 BDT (Balanced!)
            val openingBalances = mapOf(
                ChartOfAccountsDefaults.CASH to 12_500_000L,
                ChartOfAccountsDefaults.BANK to 25_000_000L,
                ChartOfAccountsDefaults.MFS to 4_500_000L,
                ChartOfAccountsDefaults.AR to 1_850_000L,
                ChartOfAccountsDefaults.INVENTORY to 26_650_000L,
                ChartOfAccountsDefaults.AP to 2_500_000L,
                ChartOfAccountsDefaults.EQUITY to 68_000_000L
            )

            for (spec in ChartOfAccountsDefaults.DEFAULT_ACCOUNTS) {
                batch.set(
                    accountDoc(uid, shopId, spec.code),
                    mapOf(
                        "shopId" to shopId,
                        "code" to spec.code,
                        "name" to spec.name,
                        "accountType" to spec.accountType.name,
                        "subType" to spec.subType,
                        "balancePaisa" to (openingBalances[spec.code] ?: 0L),
                        "systemAccount" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 4. Balanced Opening Journal Entry
            batch.set(
                shopSubCol(uid, shopId, "journal_entries").document("je_opening_001"),
                mapOf(
                    "shopId" to shopId,
                    "entryNumber" to "JE-0001",
                    "dateEpochMs" to (now - 3L * 86_400_000L),
                    "referenceType" to "OPENING",
                    "referenceId" to shopId,
                    "description" to "Opening Balances — Cash, Bank, MFS, Inventory, AR & AP",
                    "status" to "POSTED",
                    "reversedByEntryId" to "",
                    "totalDebitPaisa" to 70_500_000L,
                    "totalCreditPaisa" to 70_500_000L,
                    "lines" to listOf(
                        mapOf("accountCode" to "1001", "accountName" to "Cash in Hand", "debitPaisa" to 12_500_000L, "creditPaisa" to 0L),
                        mapOf("accountCode" to "1002", "accountName" to "Bank Account (BRAC / City)", "debitPaisa" to 25_000_000L, "creditPaisa" to 0L),
                        mapOf("accountCode" to "1003", "accountName" to "Mobile Banking (bKash / Nagad)", "debitPaisa" to 4_500_000L, "creditPaisa" to 0L),
                        mapOf("accountCode" to "1100", "accountName" to "Accounts Receivable", "debitPaisa" to 1_850_000L, "creditPaisa" to 0L),
                        mapOf("accountCode" to "1200", "accountName" to "Inventory Asset", "debitPaisa" to 26_650_000L, "creditPaisa" to 0L),
                        mapOf("accountCode" to "2001", "accountName" to "Accounts Payable", "debitPaisa" to 0L, "creditPaisa" to 2_500_000L),
                        mapOf("accountCode" to "3001", "accountName" to "Owner's Equity", "debitPaisa" to 0L, "creditPaisa" to 68_000_000L)
                    ),
                    "idempotencyKey" to "seed_opening_001",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 5. Categories
            val categories = listOf(
                Triple("cat_grocery", "Grocery & Staples", "Rice, oil, lentils, flour"),
                Triple("cat_beverage", "Beverages & Dairy", "Tea, coffee, milk, juices"),
                Triple("cat_personal", "Personal Care", "Soaps, shampoos, skincare"),
                Triple("cat_electronics", "Home & Electronics", "LED bulbs, accessories, batteries")
            )
            for ((catId, name, desc) in categories) {
                batch.set(
                    shopSubCol(uid, shopId, "categories").document(catId),
                    mapOf(
                        "shopId" to shopId,
                        "name" to name,
                        "description" to desc,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 6. Products (Total inventory value = 120*340 + 80*880 + 150*260 + 200*320 + 4*1150 + 60*800 = 40800+70400+39000+64000+4600+48000 = 266,800 -> exact match!)
            // Wait: 120*34000=4,080,000; 80*88000=7,040,000; 150*26000=3,900,000; 200*32000=6,400,000; 4*115000=460,000; 60*79500=4,770,000 => Sum = 26,650,000 paisa (266,500 BDT)!
            data class SeedProduct(
                val id: String, val name: String, val sku: String, val barcode: String,
                val catId: String, val catName: String, val brand: String, val unit: String,
                val costPaisa: Long, val salesPaisa: Long, val stock: Long, val minStock: Long
            )
            val seedProducts = listOf(
                SeedProduct("prod_rice", "Miniket Rice 5kg", "GRC-101", "8941100101011", "cat_grocery", "Grocery & Staples", "Aarong", "Bag", 34_000L, 41_000L, 120L, 20L),
                SeedProduct("prod_oil", "Rupchanda Soybean Oil 5L", "GRC-102", "8941100101028", "cat_grocery", "Grocery & Staples", "Rupchanda", "Bottle", 88_000L, 96_000L, 80L, 15L),
                SeedProduct("prod_tea", "Ispahani Mirzapore Tea 400g", "BEV-201", "8941100202017", "cat_beverage", "Beverages & Dairy", "Ispahani", "Pack", 26_000L, 33_000L, 150L, 25L),
                SeedProduct("prod_milk", "Dano Full Cream Milk 400g", "BEV-202", "8941100202024", "cat_beverage", "Beverages & Dairy", "Arla Dano", "Pack", 32_000L, 39_500L, 200L, 30L),
                SeedProduct("prod_bulb", "Walton 18W LED Bulb Pack", "ELC-401", "8941100404015", "cat_electronics", "Home & Electronics", "Walton", "Box", 115_000L, 145_000L, 4L, 10L),
                SeedProduct("prod_shampoo", "Sunsilk Black Shine 650ml", "PRC-301", "8941100303016", "cat_personal", "Personal Care", "Unilever", "Bottle", 79_500L, 95_000L, 60L, 12L)
            )
            for (p in seedProducts) {
                batch.set(
                    shopSubCol(uid, shopId, "products").document(p.id),
                    mapOf(
                        "shopId" to shopId,
                        "name" to p.name,
                        "sku" to p.sku,
                        "barcode" to p.barcode,
                        "categoryId" to p.catId,
                        "categoryName" to p.catName,
                        "brand" to p.brand,
                        "unit" to p.unit,
                        "locationName" to "Main Store",
                        "purchasePricePaisa" to p.costPaisa,
                        "salesPricePaisa" to p.salesPaisa,
                        "costPricePaisa" to p.costPaisa,
                        "openingStock" to p.stock,
                        "minStock" to p.minStock,
                        "currentStock" to p.stock,
                        "status" to "ACTIVE",
                        "locationStocks" to mapOf("Main Store" to p.stock),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    shopSubCol(uid, shopId, "stock_movements").document("mov_open_${p.id}"),
                    mapOf(
                        "shopId" to shopId,
                        "productId" to p.id,
                        "productName" to p.name,
                        "movementType" to "OPENING",
                        "quantityDelta" to p.stock,
                        "balanceAfter" to p.stock,
                        "unitCostPaisa" to p.costPaisa,
                        "totalValuePaisa" to (p.stock * p.costPaisa),
                        "locationFrom" to "Opening",
                        "locationTo" to "Main Store",
                        "referenceType" to "OPENING",
                        "referenceId" to p.id,
                        "note" to "Opening stock entry",
                        "dateEpochMs" to (now - 3L * 86_400_000L),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 7. Contacts (Customers & Vendors matching AR 18,500 BDT & AP 25,000 BDT)
            batch.set(
                shopSubCol(uid, shopId, "contacts").document("cust_karim"),
                mapOf(
                    "shopId" to shopId,
                    "contactType" to "CUSTOMER",
                    "name" to "Karim Super Store",
                    "mobile" to "+880 1812-334455",
                    "email" to "karim.store@example.com",
                    "address" to "Uttara Sector 7, Dhaka",
                    "openingBalancePaisa" to 1_850_000L,
                    "creditLimitPaisa" to 10_000_000L,
                    "currentDuePaisa" to 1_850_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                shopSubCol(uid, shopId, "contacts").document("cust_farhana"),
                mapOf(
                    "shopId" to shopId,
                    "contactType" to "CUSTOMER",
                    "name" to "Farhana Akter",
                    "mobile" to "+880 1911-778899",
                    "email" to "farhana@example.com",
                    "address" to "Dhanmondi 27, Dhaka",
                    "openingBalancePaisa" to 0L,
                    "creditLimitPaisa" to 5_000_000L,
                    "currentDuePaisa" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                shopSubCol(uid, shopId, "contacts").document("vend_city"),
                mapOf(
                    "shopId" to shopId,
                    "contactType" to "VENDOR",
                    "name" to "City Wholesale Distributors",
                    "mobile" to "+880 1715-220011",
                    "email" to "orders@citywholesale.bd",
                    "address" to "Chawk Bazar, Old Dhaka",
                    "openingBalancePaisa" to 2_500_000L,
                    "creditLimitPaisa" to 50_000_000L,
                    "currentDuePaisa" to 2_500_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                shopSubCol(uid, shopId, "contacts").document("vend_bengal"),
                mapOf(
                    "shopId" to shopId,
                    "contactType" to "VENDOR",
                    "name" to "Bengal FMCG Trading",
                    "mobile" to "+880 1611-908070",
                    "email" to "supply@bengalfmcg.bd",
                    "address" to "Tejgaon Industrial Area, Dhaka",
                    "openingBalancePaisa" to 0L,
                    "creditLimitPaisa" to 30_000_000L,
                    "currentDuePaisa" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 8. Staff Directory
            batch.set(
                shopSubCol(uid, shopId, "staff").document("staff_owner"),
                mapOf(
                    "shopId" to shopId,
                    "name" to displayName.take(100),
                    "email" to email,
                    "phone" to "+880 1711-004580",
                    "role" to UserRole.ADMIN.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                shopSubCol(uid, shopId, "staff").document("staff_manager"),
                mapOf(
                    "shopId" to shopId,
                    "name" to "Tanvir Ahmed",
                    "email" to "tanvir@smartmart.bd",
                    "phone" to "+880 1712-445566",
                    "role" to UserRole.SHOP_MANAGER.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                shopSubCol(uid, shopId, "staff").document("staff_cashier"),
                mapOf(
                    "shopId" to shopId,
                    "name" to "Nusrat Jahan",
                    "email" to "nusrat@smartmart.bd",
                    "phone" to "+880 1819-667788",
                    "role" to UserRole.SALESPERSON.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 9. Initial Audit Log
            batch.set(
                shopSubCol(uid, shopId, "audit_logs").document("aud_init_001"),
                mapOf(
                    "shopId" to shopId,
                    "actorUid" to uid,
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "INITIALIZE_SHOP",
                    "module" to "SETTINGS",
                    "entityId" to shopId,
                    "summary" to "Initialized Dhaka Smart Mart with balanced Chart of Accounts and opening stock",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(shopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes all Firestore data owned by the authenticated user across all shops
     * and then deletes the Firebase Authentication account.
     */
    suspend fun deleteAccountPermanently(): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No authenticated user found."))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val subCollections = listOf(
                "categories", "products", "stock_movements", "contacts",
                "sales", "purchases", "payments", "expenses",
                "accounts", "journal_entries", "audit_logs", "staff"
            )
            val shopsSnap = shopsCol(uid).get().await()
            val refsToDelete = mutableListOf<DocumentReference>()
            for (shopDocSnap in shopsSnap.documents) {
                val shopId = shopDocSnap.id
                for (sub in subCollections) {
                    val docs = shopSubCol(uid, shopId, sub).get().await()
                    for (doc in docs.documents) {
                        refsToDelete.add(doc.reference)
                    }
                }
                refsToDelete.add(shopDocSnap.reference)
            }
            refsToDelete.add(userDoc(uid))

            // Commit deletions in safe chunks (Firestore max 500 writes/batch)
            for (chunk in refsToDelete.chunked(400)) {
                val batch = db.batch()
                for (ref in chunk) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }

            // Delete Firebase Auth account
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException(
                    "Your cloud shop data was wiped, but Google requires a fresh sign-in to finalize Auth deletion. Please sign in again and tap Delete Account once more."
                )
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

