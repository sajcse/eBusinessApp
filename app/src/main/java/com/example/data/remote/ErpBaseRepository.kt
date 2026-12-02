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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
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

    @Volatile
    private var activeActorNameOverride: String? = null

    fun setActiveActorName(name: String?) {
        activeActorNameOverride = name?.trim()?.take(100)?.takeIf { it.isNotBlank() }
    }

    fun currentActorName(): String {
        activeActorNameOverride?.let { return it }
        val user = auth.currentUser
        val name = user?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.trim()?.takeIf { it.isNotBlank() }
            ?: "Shop Owner"
        return name.take(100)
    }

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
    }.flowOn(Dispatchers.Default)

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
    }.flowOn(Dispatchers.Default)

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
    }.flowOn(Dispatchers.Default)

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
        val actor = currentActorName()
        for ((code, delta) in deltasByCode) {
            val ref = accountDoc(uid, shopId, code)
            val snap = accountSnapshots[code]
            if (snap != null && snap.exists()) {
                val oldBal = snap.getLong("balancePaisa") ?: 0L
                tx.update(
                    ref,
                    mapOf(
                        "balancePaisa" to (oldBal + delta),
                        "lastUpdatedBy" to actor,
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
                        "lastUpdatedBy" to actor,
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
                "lastUpdatedBy" to actor,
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
        summary: String
    ) {
        val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val ref = shopSubCol(uid, shopId, "audit_logs").document(logId)
        tx.set(
            ref,
            mapOf(
                "shopId" to shopId,
                "actorUid" to uid,
                "actorRole" to role.name,
                "action" to action.take(60),
                "module" to module.take(40),
                "entityId" to entityId.take(128),
                "summary" to summary.take(300),
                "lastUpdatedBy" to currentActorName(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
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

        val actor = currentActorName()
        for ((code, delta) in rollbackDeltas) {
            val snap = acctSnaps[code]
            if (snap != null && snap.exists() && delta != 0L) {
                val oldBal = snap.getLong("balancePaisa") ?: 0L
                tx.update(
                    snap.reference,
                    mapOf(
                        "balancePaisa" to (oldBal + delta),
                        "lastUpdatedBy" to actor,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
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
            val fallbackLoc = (snap.getString("locationName") ?: "Main Warehouse").ifBlank { "Main Warehouse" }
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
            val movType = mov.getString("movementType") ?: ""
            val qtyDelta = mov.getLong("quantityDelta") ?: 0L
            val locFrom = mov.getString("locationFrom") ?: ""
            val locTo = mov.getString("locationTo") ?: ""
            val st = states[prodId]
            if (st != null && qtyDelta != 0L) {
                val defaultLoc = (st.snap.getString("locationName") ?: "Main Warehouse").ifBlank { "Main Warehouse" }
                if (movType.startsWith("TRANSFER")) {
                    // Internal warehouse transfer: total stock did not change; restore source & deduct destination
                    val transferQty = kotlin.math.abs(qtyDelta)
                    val fromL = locFrom.ifBlank { defaultLoc }
                    val toL = locTo.ifBlank { defaultLoc }
                    st.locStocks[fromL] = (st.locStocks[fromL] ?: 0L) + transferQty
                    st.locStocks[toL] = maxOf(0L, (st.locStocks[toL] ?: 0L) - transferQty)
                } else {
                    st.currentStock = maxOf(0L, st.currentStock - qtyDelta)
                    if (qtyDelta < 0L) {
                        // Stock previously left locationFrom -> restore it back
                        val loc = locFrom.ifBlank { defaultLoc }
                        st.locStocks[loc] = (st.locStocks[loc] ?: 0L) + (-qtyDelta)
                    } else {
                        // Stock previously entered locationTo -> deduct it back
                        val loc = locTo.ifBlank { defaultLoc }
                        st.locStocks[loc] = maxOf(0L, (st.locStocks[loc] ?: 0L) - qtyDelta)
                    }
                }
                st.dirty = true
            }
            tx.delete(mov.reference)
        }

        val actor = currentActorName()
        for ((_, st) in states) {
            if (st.dirty) {
                tx.update(
                    st.snap.reference,
                    mapOf(
                        "currentStock" to st.currentStock,
                        "locationStocks" to st.locStocks,
                        "lastUpdatedBy" to actor,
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
                        cleanupLegacySeededStaff(uid, activeShopId)
                        return Result.success(activeShopId)
                    }
                }
            }

            val shopId = "shop_primary"
            val user = auth.currentUser
            val displayName = user?.displayName?.takeIf { it.isNotBlank() } ?: "Shop Owner"
            val email = user?.email.orEmpty()
            val ownerPhone = user?.phoneNumber?.trim()?.take(30).orEmpty()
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

            // 2. Active Shop Profile (completely fresh first-time shop with default payment methods & Main Warehouse)
            val actor = displayName.take(100)
            batch.set(
                shopDoc(uid, shopId),
                mapOf(
                    "ownerId" to uid,
                    "shopName" to "My Shop",
                    "address" to "",
                    "phone" to ownerPhone,
                    "currencyCode" to "BDT",
                    "currencySymbol" to "৳",
                    "timezone" to "Asia/Dhaka",
                    "invoicePrefix" to "INV",
                    "defaultVatRateBps" to 500,
                    "allowNegativeStock" to false,
                    "requireExpenseApproval" to true,
                    "financialYear" to "2026-2027",
                    "fiscalLockEpochMs" to 0L,
                    "seeded" to false,
                    "rolePermissions" to PermissionGuard.defaultRolePermissionsMap(),
                    "unitsOfMeasure" to ShopMasterDefaults.DEFAULT_UNITS,
                    "locations" to ShopMasterDefaults.DEFAULT_LOCATIONS,
                    "paymentMethods" to ShopMasterDefaults.DEFAULT_PAYMENT_METHODS.map { it.toMap() },
                    "lastUpdatedBy" to actor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Default Chart of Accounts (clean zero opening balances)
            for (spec in ChartOfAccountsDefaults.DEFAULT_ACCOUNTS) {
                batch.set(
                    accountDoc(uid, shopId, spec.code),
                    mapOf(
                        "shopId" to shopId,
                        "code" to spec.code,
                        "name" to spec.name,
                        "accountType" to spec.accountType.name,
                        "subType" to spec.subType,
                        "balancePaisa" to 0L,
                        "systemAccount" to true,
                        "lastUpdatedBy" to actor,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 4. Staff Directory (only the signed-in Google owner as Admin — completely fresh, zero transactions/logs)
            batch.set(
                shopSubCol(uid, shopId, "staff").document("staff_owner"),
                mapOf(
                    "shopId" to shopId,
                    "name" to displayName.take(100),
                    "email" to email,
                    "phone" to ownerPhone,
                    "role" to UserRole.ADMIN.name,
                    "active" to true,
                    "lastUpdatedBy" to actor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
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
     * Removes untouched legacy sample staff documents (`staff_manager` / `staff_cashier`)
     * that older versions auto-seeded during initial Google sign-in.
     */
    private suspend fun cleanupLegacySeededStaff(uid: String, shopId: String) {
        try {
            val legacySeeds = listOf(
                Triple("staff_manager", "Tanvir Ahmed", "tanvir@smartmart.bd"),
                Triple("staff_cashier", "Nusrat Jahan", "nusrat@smartmart.bd")
            )
            val refsToDelete = mutableListOf<DocumentReference>()
            for ((docId, expectedName, expectedEmail) in legacySeeds) {
                val ref = shopSubCol(uid, shopId, "staff").document(docId)
                val snap = ref.get().await()
                if (snap.exists()) {
                    val name = snap.getString("name").orEmpty()
                    val email = snap.getString("email").orEmpty()
                    val passwordHash = snap.getString("passwordHash").orEmpty()
                    if (name == expectedName && email.equals(expectedEmail, ignoreCase = true) && passwordHash.isBlank()) {
                        refsToDelete.add(ref)
                    }
                }
            }
            if (refsToDelete.isNotEmpty()) {
                val batch = db.batch()
                refsToDelete.forEach { batch.delete(it) }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal cleanup; never block workspace initialization
        }
    }

    /**
     * Permanently deletes all Firestore data owned by the authenticated user across all shops
     * and then deletes the Firebase Authentication account.
     * Proactively re-authenticates via [reauthenticateIfNeeded] when the last sign-in is older
     * than 4 minutes so Firestore data is never wiped without also completing Auth deletion.
     */
    suspend fun deleteAccountPermanently(
        reauthenticateIfNeeded: (suspend () -> Result<Unit>)? = null
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No authenticated user found."))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            // 1. Proactively verify fresh Google sign-in before deleting any Firestore data
            val lastSignInMs = user.metadata?.lastSignInTimestamp ?: 0L
            val sessionAgeMs = System.currentTimeMillis() - lastSignInMs
            if (reauthenticateIfNeeded != null && (lastSignInMs == 0L || sessionAgeMs > 4L * 60_000L)) {
                val reauthRes = reauthenticateIfNeeded()
                if (reauthRes.isFailure) {
                    return Result.failure(
                        reauthRes.exceptionOrNull()
                            ?: IllegalStateException("Google verification required before deleting account.")
                    )
                }
            }

            // 2. Delete every subcollection across every shop, every shop doc, and the root user doc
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

            // 3. Permanently delete Firebase Auth account (with automatic re-auth retry if required)
            try {
                user.delete().await()
            } catch (recentErr: FirebaseAuthRecentLoginRequiredException) {
                if (reauthenticateIfNeeded != null) {
                    val retryReauth = reauthenticateIfNeeded()
                    if (retryReauth.isFailure) {
                        return Result.failure(
                            retryReauth.exceptionOrNull()
                                ?: IllegalStateException("Google verification required to finish deleting your login account.")
                        )
                    }
                    user.delete().await()
                } else {
                    throw recentErr
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException(
                    "Google requires a fresh sign-in to finalize account deletion. Please sign in again and tap Delete Account once more."
                )
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

