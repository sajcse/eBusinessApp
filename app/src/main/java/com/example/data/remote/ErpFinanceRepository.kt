package com.example.data.remote

import com.example.data.model.CustomPaymentMethod
import com.example.data.model.JournalEntry
import com.example.data.model.Shop
import com.example.data.model.ShopMasterDefaults
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.AppLanguage
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.ExpenseStatus
import com.example.domain.MoneyUtils
import com.example.domain.PasswordHasher
import com.example.domain.PaymentMethod
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * ACID transactional repository for Payments (Collections, Vendor Settlements, Internal Transfers),
 * Expenses (Submit -> Approve -> Pay / Unpaid), Double-Entry Manual Journals & Reversals,
 * Contacts (Customers & Vendors), Staff RBAC, and Multi-Shop Settings.
 */
class ErpFinanceRepository(private val base: ErpBaseRepository) {

    // --- CONTACTS (CUSTOMERS & VENDORS) ---

    suspend fun saveContact(
        shop: Shop,
        role: UserRole,
        existingId: String?,
        contactType: String, // "CUSTOMER" or "VENDOR"
        name: String,
        mobile: String,
        email: String,
        address: String,
        openingBalancePaisa: Long,
        creditLimitPaisa: Long
    ): Result<Unit> {
        val path = "shops/${shop.id}/contacts"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_CONTACTS, shop.rolePermissions)
            require(name.trim().length in 1..120) { "Contact name is required." }
            val uid = base.requireUserId()

            if (existingId.isNullOrBlank()) {
                val id = "${if (contactType == "VENDOR") "vend" else "cust"}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val now = System.currentTimeMillis()
                base.db.runTransaction { tx ->
                    val acctCodes = setOf(ChartOfAccountsDefaults.AR, ChartOfAccountsDefaults.AP, ChartOfAccountsDefaults.EQUITY)
                    val accts = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                    tx.set(
                        base.shopSubCol(uid, shop.id, "contacts").document(id),
                        mapOf(
                            "shopId" to shop.id,
                            "contactType" to contactType,
                            "name" to name.trim(),
                            "mobile" to mobile.trim().take(30),
                            "email" to email.trim().take(120),
                            "address" to address.trim().take(250),
                            "openingBalancePaisa" to maxOf(0L, openingBalancePaisa),
                            "creditLimitPaisa" to maxOf(0L, creditLimitPaisa),
                            "currentDuePaisa" to maxOf(0L, openingBalancePaisa),
                            "lastUpdatedBy" to base.currentActorName(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (openingBalancePaisa > 0L) {
                        val je = if (contactType == "CUSTOMER") {
                            AccountingEngine.validateBalanced(
                                listOf(
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.AR, "Accounts Receivable", debitPaisa = openingBalancePaisa),
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.EQUITY, "Owner's Equity", creditPaisa = openingBalancePaisa)
                                )
                            )
                        } else {
                            AccountingEngine.validateBalanced(
                                listOf(
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.EQUITY, "Owner's Equity", debitPaisa = openingBalancePaisa),
                                    AccountingEngine.DraftJournalLine(ChartOfAccountsDefaults.AP, "Accounts Payable", creditPaisa = openingBalancePaisa)
                                )
                            )
                        }
                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = "je_open_$id",
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "OPENING_CONTACT",
                            referenceId = id,
                            description = "Opening balance for ${name.trim()}",
                            dateEpochMs = now,
                            idempotencyKey = "open_$id"
                        )
                    }
                    base.writeAuditLogInTx(tx, uid, shop.id, role, "CREATE_$contactType", "CONTACTS", id, "Added $contactType ${name.trim()}")
                }.await()
            } else {
                base.shopSubCol(uid, shop.id, "contacts").document(existingId).update(
                    mapOf(
                        "name" to name.trim(),
                        "mobile" to mobile.trim().take(30),
                        "email" to email.trim().take(120),
                        "address" to address.trim().take(250),
                        "creditLimitPaisa" to maxOf(0L, creditLimitPaisa),
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- PAYMENTS: CUSTOMER RECEIPT, VENDOR PAYMENT, INTERNAL TRANSFER ---

    suspend fun recordCustomerPayment(
        shop: Shop,
        role: UserRole,
        contactId: String,
        contactName: String,
        saleId: String?,
        methodCode: String,
        amountPaisa: Long,
        note: String,
        idempotencyKey: String = "pay_cr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    ): Result<Unit> {
        val path = "shops/${shop.id}/payments"
        return try {
            PermissionGuard.requirePermission(role, Permission.COLLECT_CUSTOMER_PAYMENT, shop.rolePermissions)
            require(amountPaisa > 0L) { "Payment amount must be greater than 0." }
            val resolved = shop.resolvePaymentMethod(methodCode)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val payRef = base.shopSubCol(uid, shop.id, "payments").document(idempotencyKey)
                if (tx.get(payRef).exists()) return@runTransaction

                val custRef = if (contactId.isNotBlank() && contactId != "walkin") {
                    base.shopSubCol(uid, shop.id, "contacts").document(contactId)
                } else null
                val custSnap = custRef?.let { tx.get(it) }
                val saleRef = saleId?.takeIf { it.isNotBlank() }?.let { base.shopSubCol(uid, shop.id, "sales").document(it) }
                val saleSnap = saleRef?.let { tx.get(it) }

                val accts = base.readAccountsInTx(tx, uid, shop.id, setOf(resolved.accountCode, ChartOfAccountsDefaults.AR))

                val payNo = "RCV-${(now % 100000L).toString().padStart(5, '0')}"
                val refNo = saleSnap?.getString("invoiceNumber") ?: "ON-ACCOUNT"

                if (saleSnap != null && saleSnap.exists()) {
                    val oldPaid = saleSnap.getLong("paidPaisa") ?: 0L
                    val oldDue = saleSnap.getLong("duePaisa") ?: 0L
                    val oldMethod = saleSnap.getString("paymentMethod") ?: "CREDIT"
                    require(amountPaisa <= oldDue) { "Payment exceeds invoice due (${MoneyUtils.formatBdt(oldDue)})." }
                    val newMethod = when {
                        oldPaid == 0L || oldMethod == "CREDIT" -> resolved.code.take(40)
                        oldMethod.equals(resolved.code, ignoreCase = true) -> oldMethod
                        else -> "SPLIT"
                    }
                    tx.update(
                        saleRef,
                        mapOf(
                            "paidPaisa" to (oldPaid + amountPaisa),
                            "duePaisa" to (oldDue - amountPaisa),
                            "paymentMethod" to newMethod,
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (custSnap != null && custSnap.exists()) {
                    val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                    tx.update(
                        custRef,
                        mapOf(
                            "currentDuePaisa" to maxOf(0L, oldDue - amountPaisa),
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    payRef,
                    mapOf(
                        "shopId" to shop.id,
                        "paymentNumber" to payNo,
                        "direction" to "CUSTOMER_RECEIPT",
                        "contactId" to contactId.ifBlank { "walkin" },
                        "contactName" to contactName.take(120),
                        "referenceId" to (saleId ?: ""),
                        "referenceNumber" to refNo.take(40),
                        "fromAccountCode" to ChartOfAccountsDefaults.AR,
                        "toAccountCode" to resolved.accountCode,
                        "method" to resolved.code.take(40),
                        "amountPaisa" to amountPaisa,
                        "dateEpochMs" to now,
                        "note" to note.trim().take(250),
                        "idempotencyKey" to idempotencyKey,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val je = AccountingEngine.buildCustomerPaymentJournal(resolved.accountCode, amountPaisa)
                base.writeJournalAndUpdateAccountsInTx(
                    tx, uid, shop.id, accts, je,
                    entryDocId = "je_$idempotencyKey",
                    entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                    referenceType = "CUSTOMER_PAYMENT",
                    referenceId = idempotencyKey,
                    description = "Customer collection $payNo (${resolved.label}) from $contactName",
                    dateEpochMs = now,
                    idempotencyKey = "je_$idempotencyKey"
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "CUSTOMER_RECEIPT", "ACCOUNTING", idempotencyKey, "Collected ${MoneyUtils.formatBdt(amountPaisa)} via ${resolved.label} from $contactName")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordVendorPayment(
        shop: Shop,
        role: UserRole,
        vendorId: String,
        vendorName: String,
        purchaseId: String?,
        methodCode: String,
        amountPaisa: Long,
        note: String,
        idempotencyKey: String = "pay_vp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    ): Result<Unit> {
        val path = "shops/${shop.id}/payments"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_PURCHASES, shop.rolePermissions)
            require(amountPaisa > 0L) { "Payment amount must be greater than 0." }
            val resolved = shop.resolvePaymentMethod(methodCode)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val payRef = base.shopSubCol(uid, shop.id, "payments").document(idempotencyKey)
                if (tx.get(payRef).exists()) return@runTransaction

                val vendRef = base.shopSubCol(uid, shop.id, "contacts").document(vendorId)
                val vendSnap = tx.get(vendRef)
                val poRef = purchaseId?.takeIf { it.isNotBlank() }?.let { base.shopSubCol(uid, shop.id, "purchases").document(it) }
                val poSnap = poRef?.let { tx.get(it) }
                val accts = base.readAccountsInTx(tx, uid, shop.id, setOf(ChartOfAccountsDefaults.AP, resolved.accountCode))

                val payNo = "PAY-${(now % 100000L).toString().padStart(5, '0')}"
                val refNo = poSnap?.getString("poNumber") ?: "ON-ACCOUNT"

                if (poSnap != null && poSnap.exists()) {
                    val oldPaid = poSnap.getLong("paidPaisa") ?: 0L
                    val oldDue = poSnap.getLong("duePaisa") ?: 0L
                    require(amountPaisa <= oldDue) { "Payment exceeds bill due (${MoneyUtils.formatBdt(oldDue)})." }
                    tx.update(
                        poRef,
                        mapOf(
                            "paidPaisa" to (oldPaid + amountPaisa),
                            "duePaisa" to (oldDue - amountPaisa),
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (vendSnap.exists()) {
                    val oldDue = vendSnap.getLong("currentDuePaisa") ?: 0L
                    tx.update(
                        vendRef,
                        mapOf(
                            "currentDuePaisa" to maxOf(0L, oldDue - amountPaisa),
                            "lastUpdatedBy" to base.currentActorName(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    payRef,
                    mapOf(
                        "shopId" to shop.id,
                        "paymentNumber" to payNo,
                        "direction" to "VENDOR_PAYMENT",
                        "contactId" to vendorId,
                        "contactName" to vendorName.take(120),
                        "referenceId" to (purchaseId ?: ""),
                        "referenceNumber" to refNo.take(40),
                        "fromAccountCode" to resolved.accountCode,
                        "toAccountCode" to ChartOfAccountsDefaults.AP,
                        "method" to resolved.code.take(40),
                        "amountPaisa" to amountPaisa,
                        "dateEpochMs" to now,
                        "note" to note.trim().take(250),
                        "idempotencyKey" to idempotencyKey,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val je = AccountingEngine.buildVendorPaymentJournal(resolved.accountCode, amountPaisa)
                base.writeJournalAndUpdateAccountsInTx(
                    tx, uid, shop.id, accts, je,
                    entryDocId = "je_$idempotencyKey",
                    entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                    referenceType = "VENDOR_PAYMENT",
                    referenceId = idempotencyKey,
                    description = "Vendor payment $payNo (${resolved.label}) to $vendorName",
                    dateEpochMs = now,
                    idempotencyKey = "je_$idempotencyKey"
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "VENDOR_PAYMENT", "PURCHASE", idempotencyKey, "Paid ${MoneyUtils.formatBdt(amountPaisa)} via ${resolved.label} to $vendorName")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordInternalFundTransfer(
        shop: Shop,
        role: UserRole,
        fromMethodCode: String,
        toMethodCode: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/payments"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_ACCOUNTING, shop.rolePermissions)
            require(amountPaisa > 0L) { "Transfer amount must be positive." }
            val fromMethod = shop.resolvePaymentMethod(fromMethodCode)
            val toMethod = shop.resolvePaymentMethod(toMethodCode)
            require(fromMethod.accountCode != toMethod.accountCode) { "Select payment methods linked to different ledger accounts." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)
            val id = "trf_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            base.db.runTransaction { tx ->
                val accts = base.readAccountsInTx(tx, uid, shop.id, setOf(fromMethod.accountCode, toMethod.accountCode))
                val payNo = "TRF-${(now % 100000L).toString().padStart(5, '0')}"

                tx.set(
                    base.shopSubCol(uid, shop.id, "payments").document(id),
                    mapOf(
                        "shopId" to shop.id,
                        "paymentNumber" to payNo,
                        "direction" to "INTERNAL_TRANSFER",
                        "contactId" to "",
                        "contactName" to "${fromMethod.label} → ${toMethod.label}".take(120),
                        "referenceId" to "",
                        "referenceNumber" to payNo,
                        "fromAccountCode" to fromMethod.accountCode,
                        "toAccountCode" to toMethod.accountCode,
                        "method" to toMethod.code.take(40),
                        "amountPaisa" to amountPaisa,
                        "dateEpochMs" to now,
                        "note" to note.trim().take(250),
                        "idempotencyKey" to id,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val je = AccountingEngine.buildInternalTransferJournal(fromMethod.accountCode, toMethod.accountCode, amountPaisa)
                base.writeJournalAndUpdateAccountsInTx(
                    tx, uid, shop.id, accts, je,
                    entryDocId = "je_$id",
                    entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                    referenceType = "INTERNAL_TRANSFER",
                    referenceId = id,
                    description = "Fund transfer ${fromMethod.label} → ${toMethod.label}",
                    dateEpochMs = now,
                    idempotencyKey = "je_$id"
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "INTERNAL_TRANSFER", "ACCOUNTING", id, "Transferred ${MoneyUtils.formatBdt(amountPaisa)}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- EXPENSES MODULE (CREATE -> SUBMIT -> APPROVE -> PAY / UNPAID) ---

    suspend fun createExpense(
        shop: Shop,
        role: UserRole,
        category: String,
        description: String,
        amountPaisa: Long,
        paymentMethod: String, // "CASH", "BANK", "MFS", custom code, or "UNPAID"
        receiptRef: String,
        payImmediatelyIfAllowed: Boolean,
        initialPaidPaisa: Long? = null
    ): Result<Unit> {
        val path = "shops/${shop.id}/expenses"
        return try {
            PermissionGuard.requirePermission(role, Permission.CREATE_EXPENSE, shop.rolePermissions)
            require(amountPaisa > 0L) { "Expense amount must be positive." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val expNo = "EXP-${(now % 100000L).toString().padStart(5, '0')}"

            val canAutoPost = payImmediatelyIfAllowed &&
                (!shop.requireExpenseApproval || PermissionGuard.hasPermission(role, Permission.APPROVE_EXPENSE, shop.rolePermissions))

            val targetPaidPaisa = when {
                !canAutoPost -> 0L
                paymentMethod.equals("UNPAID", ignoreCase = true) -> 0L
                else -> (initialPaidPaisa ?: amountPaisa).coerceIn(0L, amountPaisa)
            }

            val initialStatus = when {
                !canAutoPost -> ExpenseStatus.SUBMITTED.name
                targetPaidPaisa <= 0L -> ExpenseStatus.UNPAID.name
                targetPaidPaisa >= amountPaisa -> ExpenseStatus.PAID.name
                else -> ExpenseStatus.PARTIAL_PAID.name
            }

            val storedMethod = when {
                canAutoPost && targetPaidPaisa <= 0L -> "UNPAID"
                paymentMethod.isBlank() -> "CASH"
                else -> paymentMethod.take(40)
            }

            base.db.runTransaction { tx ->
                val resolvedPay = if (targetPaidPaisa > 0L) shop.resolvePaymentMethod(storedMethod) else null
                val neededAccounts = buildSet {
                    if (canAutoPost) {
                        add(ChartOfAccountsDefaults.OPERATING_EXPENSE)
                        if (targetPaidPaisa > 0L && resolvedPay != null) add(resolvedPay.accountCode)
                        if (targetPaidPaisa < amountPaisa) add(ChartOfAccountsDefaults.AP)
                    }
                }
                val accts = if (canAutoPost) {
                    base.readAccountsInTx(tx, uid, shop.id, neededAccounts)
                } else emptyMap()

                tx.set(
                    base.shopSubCol(uid, shop.id, "expenses").document(expId),
                    mapOf(
                        "shopId" to shop.id,
                        "expenseNumber" to expNo,
                        "category" to category.take(60),
                        "description" to description.trim().take(300),
                        "amountPaisa" to amountPaisa,
                        "paidPaisa" to targetPaidPaisa,
                        "paymentMethod" to storedMethod,
                        "status" to initialStatus,
                        "dateEpochMs" to now,
                        "receiptRef" to receiptRef.trim().take(200),
                        "idempotencyKey" to expId,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (canAutoPost) {
                    val je = AccountingEngine.buildPartialExpenseJournal(
                        totalAmountPaisa = amountPaisa,
                        paidPaisa = targetPaidPaisa,
                        paymentAccountCode = resolvedPay?.accountCode,
                        paymentAccountLabel = resolvedPay?.label
                    )
                    base.writeJournalAndUpdateAccountsInTx(
                        tx, uid, shop.id, accts, je,
                        entryDocId = "je_$expId",
                        entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                        referenceType = "EXPENSE",
                        referenceId = expId,
                        description = "Expense $expNo ($category): ${description.take(80)}",
                        dateEpochMs = now,
                        idempotencyKey = "je_$expId"
                    )
                }
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "CREATE_EXPENSE", "EXPENSES", expId,
                    "$expNo $category (${MoneyUtils.formatBdt(amountPaisa)}, Paid ${MoneyUtils.formatBdt(targetPaidPaisa)}) [$initialStatus]"
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun advanceExpense(
        shop: Shop,
        role: UserRole,
        expenseId: String,
        action: String, // "APPROVE", "PAY", "REJECT"
        payMethodCode: String = "CASH",
        payAmountPaisa: Long? = null
    ): Result<Unit> {
        val path = "shops/${shop.id}/expenses/$expenseId"
        return try {
            when (action) {
                "APPROVE", "REJECT" -> PermissionGuard.requirePermission(role, Permission.APPROVE_EXPENSE, shop.rolePermissions)
                "PAY" -> PermissionGuard.requirePermission(role, Permission.PAY_EXPENSE, shop.rolePermissions)
            }
            val resolved = shop.resolvePaymentMethod(payMethodCode)
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            base.db.runTransaction { tx ->
                val expRef = base.shopSubCol(uid, shop.id, "expenses").document(expenseId)
                val snap = tx.get(expRef)
                val status = snap.getString("status") ?: ""
                val expNo = snap.getString("expenseNumber") ?: expenseId
                val category = snap.getString("category") ?: "Expense"
                val amount = snap.getLong("amountPaisa") ?: 0L
                val oldPaid = (snap.getLong("paidPaisa") ?: 0L).coerceIn(0L, amount)
                val oldMethod = snap.getString("paymentMethod") ?: ""

                when (action) {
                    "APPROVE" -> {
                        require(status == ExpenseStatus.SUBMITTED.name || status == ExpenseStatus.DRAFT.name) {
                            "Only submitted expenses can be approved."
                        }
                        tx.update(
                            expRef,
                            mapOf(
                                "status" to ExpenseStatus.APPROVED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        base.writeAuditLogInTx(tx, uid, shop.id, role, "EXPENSE_APPROVE", "EXPENSES", expenseId, "Approved $expNo")
                    }
                    "REJECT" -> {
                        require(status != ExpenseStatus.PAID.name && status != ExpenseStatus.PARTIAL_PAID.name) {
                            "Paid or partially paid expenses cannot be rejected."
                        }
                        tx.update(
                            expRef,
                            mapOf(
                                "status" to ExpenseStatus.REJECTED.name,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        base.writeAuditLogInTx(tx, uid, shop.id, role, "EXPENSE_REJECT", "EXPENSES", expenseId, "Rejected $expNo")
                    }
                    "PAY" -> {
                        require(
                            status == ExpenseStatus.APPROVED.name ||
                                status == ExpenseStatus.UNPAID.name ||
                                status == ExpenseStatus.PARTIAL_PAID.name
                        ) {
                            "Approve expense before posting payment."
                        }
                        val remainingDue = maxOf(0L, amount - oldPaid)
                        require(remainingDue > 0L) { "Expense is already fully paid." }
                        val actualPay = (payAmountPaisa ?: remainingDue).coerceAtMost(remainingDue)
                        require(actualPay > 0L) { "Payment amount must be greater than 0." }

                        val newPaid = oldPaid + actualPay
                        val newDue = maxOf(0L, amount - newPaid)
                        val newStatus = if (newDue == 0L) ExpenseStatus.PAID.name else ExpenseStatus.PARTIAL_PAID.name
                        val newMethod = when {
                            oldPaid == 0L || oldMethod.isBlank() || oldMethod.equals("UNPAID", ignoreCase = true) -> resolved.code.take(40)
                            oldMethod.equals(resolved.code, ignoreCase = true) -> oldMethod
                            else -> "SPLIT"
                        }

                        val je = if (status == ExpenseStatus.APPROVED.name) {
                            AccountingEngine.buildPartialExpenseJournal(
                                totalAmountPaisa = amount,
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
                        val acctCodes = je.lines.map { it.accountCode }.toSet()
                        val accts = base.readAccountsInTx(tx, uid, shop.id, acctCodes)
                        val paySuffix = UUID.randomUUID().toString().replace("-", "").take(8)
                        val jeDocId = "je_pay_${expenseId.take(24)}_$paySuffix"
                        val payTag = if (newDue > 0L) "Partial payment" else "Paid"

                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = jeDocId,
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "EXPENSE_PAYMENT",
                            referenceId = expenseId,
                            description = "$payTag ${MoneyUtils.formatBdt(actualPay)} on $expNo ($category) via ${resolved.label}",
                            dateEpochMs = now,
                            idempotencyKey = jeDocId
                        )
                        tx.update(
                            expRef,
                            mapOf(
                                "status" to newStatus,
                                "paidPaisa" to newPaid,
                                "paymentMethod" to newMethod,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        base.writeAuditLogInTx(
                            tx, uid, shop.id, role, "EXPENSE_PAY", "EXPENSES", expenseId,
                            "$payTag ${MoneyUtils.formatBdt(actualPay)} on $expNo via ${resolved.label} [$newStatus]"
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ACCOUNTING: MANUAL JOURNAL & REVERSAL ---

    suspend fun postManualJournal(
        shop: Shop,
        role: UserRole,
        debitAccountCode: String,
        creditAccountCode: String,
        amountPaisa: Long,
        description: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/journal_entries"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_ACCOUNTING, shop.rolePermissions)
            require(debitAccountCode != creditAccountCode) { "Debit and credit accounts must be different." }
            require(description.isNotBlank()) { "Journal description required." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            val je = AccountingEngine.validateBalanced(
                listOf(
                    AccountingEngine.DraftJournalLine(debitAccountCode, AccountingEngine.accountNameForCode(debitAccountCode), debitPaisa = amountPaisa),
                    AccountingEngine.DraftJournalLine(creditAccountCode, AccountingEngine.accountNameForCode(creditAccountCode), creditPaisa = amountPaisa)
                )
            )
            val id = "je_man_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val entryNo = "JE-${(now % 100000L).toString().padStart(5, '0')}"
            base.db.runTransaction { tx ->
                val accts = base.readAccountsInTx(tx, uid, shop.id, setOf(debitAccountCode, creditAccountCode))
                base.writeJournalAndUpdateAccountsInTx(
                    tx, uid, shop.id, accts, je,
                    entryDocId = id,
                    entryNumber = entryNo,
                    referenceType = "MANUAL",
                    referenceId = id,
                    description = description.trim().take(300),
                    dateEpochMs = now,
                    idempotencyKey = id
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "POST_MANUAL_JOURNAL", "ACCOUNTING", id, "Posted $entryNo: ${description.trim().take(180)}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Reverses a posted Journal Entry without deleting or silently mutating it.
     */
    suspend fun reverseJournalEntry(
        shop: Shop,
        role: UserRole,
        entry: JournalEntry
    ): Result<Unit> {
        val path = "shops/${shop.id}/journal_entries/${entry.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.REVERSE_JOURNAL, shop.rolePermissions)
            require(entry.status == "POSTED") { "Only POSTED entries can be reversed." }
            val uid = base.requireUserId()
            val now = System.currentTimeMillis()
            AccountingEngine.checkFiscalLock(now, shop.fiscalLockEpochMs)

            val revId = "je_rev_${entry.id.take(40)}"
            val originalDraftLines = entry.lines.map {
                AccountingEngine.DraftJournalLine(it.accountCode, it.accountName, it.debitPaisa, it.creditPaisa)
            }
            val revJe = AccountingEngine.buildReversalJournal(originalDraftLines)

            base.db.runTransaction { tx ->
                val origRef = base.shopSubCol(uid, shop.id, "journal_entries").document(entry.id)
                val origSnap = tx.get(origRef)
                require(origSnap.getString("status") == "POSTED") { "Entry is already reversed." }
                val codes = revJe.lines.map { it.accountCode }.toSet()
                val accts = base.readAccountsInTx(tx, uid, shop.id, codes)

                base.writeJournalAndUpdateAccountsInTx(
                    tx, uid, shop.id, accts, revJe,
                    entryDocId = revId,
                    entryNumber = "REV-${entry.entryNumber}",
                    referenceType = "REVERSAL",
                    referenceId = entry.id,
                    description = "Reversal of ${entry.entryNumber}: ${entry.description}",
                    dateEpochMs = now,
                    idempotencyKey = revId
                )
                tx.update(
                    origRef,
                    mapOf(
                        "status" to "REVERSED",
                        "reversedByEntryId" to revId,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "REVERSE_JOURNAL", "ACCOUNTING", entry.id, "Reversed ${entry.entryNumber} via REV-${entry.entryNumber}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SETTINGS, MULTI-SHOP & USER RBAC ---

    suspend fun updateUserPreferences(
        language: AppLanguage? = null,
        darkMode: Boolean? = null,
        activeRole: UserRole? = null,
        activeShopId: String? = null
    ): Result<Unit> {
        val uid = try { base.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            language?.let { updates["language"] = it.name }
            darkMode?.let { updates["darkMode"] = it }
            activeRole?.let { updates["activeRole"] = it.name }
            activeShopId?.let { updates["activeShopId"] = it }
            base.userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShopSettings(
        shopId: String,
        role: UserRole,
        shopName: String,
        address: String,
        phone: String,
        invoicePrefix: String,
        defaultVatRateBps: Int,
        allowNegativeStock: Boolean,
        requireExpenseApproval: Boolean,
        financialYear: String,
        fiscalLockEpochMs: Long,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SETTINGS, rolePermissions)
            val uid = base.requireUserId()
            require(shopName.trim().length in 1..100) { "Shop name is required." }
            require(invoicePrefix.trim().length in 1..15) { "Invoice prefix must be 1–15 chars." }
            require(defaultVatRateBps in 0..5000) { "VAT rate must be between 0% and 50%." }

            base.shopDoc(uid, shopId).update(
                mapOf(
                    "shopName" to shopName.trim(),
                    "address" to address.trim().take(250),
                    "phone" to phone.trim().take(40),
                    "invoicePrefix" to invoicePrefix.trim().uppercase(),
                    "defaultVatRateBps" to defaultVatRateBps,
                    "allowNegativeStock" to allowNegativeStock,
                    "requireExpenseApproval" to requireExpenseApproval,
                    "financialYear" to financialYear.trim().ifBlank { "2026-2027" }.take(20),
                    "fiscalLockEpochMs" to maxOf(0L, fiscalLockEpochMs),
                    "lastUpdatedBy" to base.currentActorName(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createAdditionalShop(
        role: UserRole,
        shopName: String,
        address: String,
        phone: String,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<String> {
        val path = "shops"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SETTINGS, rolePermissions)
            require(shopName.trim().length in 1..100) { "Shop name is required." }
            val uid = base.requireUserId()
            val newShopId = "shop_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val batch = base.db.batch()

            batch.set(
                base.shopDoc(uid, newShopId),
                mapOf(
                    "ownerId" to uid,
                    "shopName" to shopName.trim(),
                    "address" to address.trim().take(250),
                    "phone" to phone.trim().take(40),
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
                    "lastUpdatedBy" to base.currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            for (spec in ChartOfAccountsDefaults.DEFAULT_ACCOUNTS) {
                batch.set(
                    base.accountDoc(uid, newShopId, spec.code),
                    mapOf(
                        "shopId" to newShopId,
                        "code" to spec.code,
                        "name" to spec.name,
                        "accountType" to spec.accountType.name,
                        "subType" to spec.subType,
                        "balancePaisa" to 0L,
                        "systemAccount" to true,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val currentUser = base.auth.currentUser
            val ownerDisplayName = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Shop Owner"
            val ownerEmail = currentUser?.email.orEmpty()
            val ownerPhone = currentUser?.phoneNumber?.trim()?.take(30).orEmpty()
            batch.set(
                base.shopSubCol(uid, newShopId, "staff").document("staff_owner"),
                mapOf(
                    "shopId" to newShopId,
                    "name" to ownerDisplayName.take(100),
                    "email" to ownerEmail,
                    "phone" to ownerPhone,
                    "role" to UserRole.ADMIN.name,
                    "active" to true,
                    "lastUpdatedBy" to base.currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                base.userDoc(uid),
                mapOf("activeShopId" to newShopId, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(newShopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteShop(
        shopId: String,
        role: UserRole,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SETTINGS, rolePermissions)
            val uid = base.requireUserId()
            val shopsSnap = base.shopsCol(uid).get().await()
            if (shopsSnap.documents.size <= 1) {
                return Result.failure(
                    IllegalStateException("Minimum 1 shop is required. Create another shop before deleting this one.")
                )
            }
            val targetDoc = shopsSnap.documents.firstOrNull { it.id == shopId }
                ?: return Result.failure(IllegalArgumentException("Shop not found."))
            val fallbackShopId = shopsSnap.documents.firstOrNull { it.id != shopId }?.id
                ?: return Result.failure(IllegalStateException("Minimum 1 shop is required."))

            // Switch active shop pointer first if deleting the currently active shop
            val userSnap = base.userDoc(uid).get().await()
            if (userSnap.getString("activeShopId") == shopId) {
                base.userDoc(uid).update(
                    mapOf(
                        "activeShopId" to fallbackShopId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Delete all subcollection documents + shop root document in safe batches
            val subCollections = listOf(
                "categories", "products", "stock_movements", "contacts",
                "sales", "purchases", "payments", "expenses",
                "accounts", "journal_entries", "audit_logs", "staff"
            )
            val refsToDelete = mutableListOf<DocumentReference>()
            for (sub in subCollections) {
                val docs = base.shopSubCol(uid, shopId, sub).get().await()
                for (doc in docs.documents) {
                    refsToDelete.add(doc.reference)
                }
            }
            refsToDelete.add(targetDoc.reference)

            for (chunk in refsToDelete.chunked(400)) {
                val batch = base.db.batch()
                for (ref in chunk) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addStaffMember(
        shopId: String,
        actorRole: UserRole,
        name: String,
        email: String,
        phone: String,
        staffRole: UserRole,
        rolePermissions: Map<String, List<String>> = emptyMap(),
        initialPassword: String = ""
    ): Result<Unit> {
        val path = "shops/$shopId/staff"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, rolePermissions)
            require(name.trim().length in 1..100) { "Staff name required." }
            val passwordFields = if (initialPassword.isNotEmpty()) {
                val err = PasswordHasher.validatePassword(initialPassword)
                require(err == null) { err ?: "Invalid password." }
                val (hash, salt) = withContext(Dispatchers.Default) {
                    PasswordHasher.hashPassword(initialPassword)
                }
                mapOf(
                    "passwordHash" to hash,
                    "passwordSalt" to salt,
                    "passwordUpdatedAtEpochMs" to System.currentTimeMillis()
                )
            } else {
                emptyMap()
            }
            val uid = base.requireUserId()
            val id = "staff_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val docPayload = buildMap<String, Any> {
                put("shopId", shopId)
                put("name", name.trim())
                put("email", email.trim().take(120))
                put("phone", phone.trim().take(30))
                put("role", staffRole.name)
                put("active", true)
                putAll(passwordFields)
                put("lastUpdatedBy", base.currentActorName())
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            base.db.runTransaction { tx ->
                tx.set(base.shopSubCol(uid, shopId, "staff").document(id), docPayload)
                base.writeAuditLogInTx(tx, uid, shopId, actorRole, "ADD_STAFF", "USERS", id, "Added ${name.trim()} as ${staffRole.label}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun changeStaffPassword(
        shopId: String,
        actorRole: UserRole,
        staffId: String,
        staffName: String,
        newPassword: String,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/staff/$staffId"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, rolePermissions)
            val validationError = PasswordHasher.validatePassword(newPassword)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }
            val (hash, salt) = withContext(Dispatchers.Default) {
                PasswordHasher.hashPassword(newPassword)
            }
            val nowMs = System.currentTimeMillis()
            val uid = base.requireUserId()
            base.db.runTransaction { tx ->
                tx.update(
                    base.shopSubCol(uid, shopId, "staff").document(staffId),
                    mapOf(
                        "passwordHash" to hash,
                        "passwordSalt" to salt,
                        "passwordUpdatedAtEpochMs" to nowMs,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shopId, actorRole, "CHANGE_PASSWORD", "USERS", staffId,
                    "Updated password for ${staffName.trim()}"
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStaffMember(
        shopId: String,
        actorRole: UserRole,
        staffId: String,
        name: String,
        email: String,
        phone: String,
        staffRole: UserRole,
        active: Boolean,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/staff/$staffId"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, rolePermissions)
            require(name.trim().length in 1..100) { "Staff name required." }
            val uid = base.requireUserId()
            val allStaffDocs = base.shopSubCol(uid, shopId, "staff").get().await().documents
            val existingDoc = allStaffDocs.firstOrNull { it.id == staffId }
            val wasActiveAdmin = existingDoc != null &&
                UserRole.fromRaw(existingDoc.getString("role") ?: "") == UserRole.ADMIN &&
                (existingDoc.getBoolean("active") ?: true)
            if (wasActiveAdmin && (staffRole != UserRole.ADMIN || !active)) {
                val otherActiveAdmins = allStaffDocs.count { doc ->
                    doc.id != staffId &&
                        UserRole.fromRaw(doc.getString("role") ?: "") == UserRole.ADMIN &&
                        (doc.getBoolean("active") ?: true)
                }
                if (otherActiveAdmins < 1) {
                    return Result.failure(
                        IllegalStateException("Minimum 1 active Admin is required. Assign another Admin before changing or deactivating this account.")
                    )
                }
            }
            base.db.runTransaction { tx ->
                tx.update(
                    base.shopSubCol(uid, shopId, "staff").document(staffId),
                    mapOf(
                        "name" to name.trim(),
                        "email" to email.trim().take(120),
                        "phone" to phone.trim().take(30),
                        "role" to staffRole.name,
                        "active" to active,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shopId, actorRole, "UPDATE_STAFF", "USERS", staffId,
                    "Updated ${name.trim()} -> ${staffRole.label} (${if (active) "Active" else "Inactive"})"
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(
        shopId: String,
        actorRole: UserRole,
        staffId: String,
        staffName: String,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/staff/$staffId"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, rolePermissions)
            val uid = base.requireUserId()
            val allStaffDocs = base.shopSubCol(uid, shopId, "staff").get().await().documents
            val existingDoc = allStaffDocs.firstOrNull { it.id == staffId }
            val wasActiveAdmin = existingDoc != null &&
                UserRole.fromRaw(existingDoc.getString("role") ?: "") == UserRole.ADMIN &&
                (existingDoc.getBoolean("active") ?: true)
            if (wasActiveAdmin) {
                val otherActiveAdmins = allStaffDocs.count { doc ->
                    doc.id != staffId &&
                        UserRole.fromRaw(doc.getString("role") ?: "") == UserRole.ADMIN &&
                        (doc.getBoolean("active") ?: true)
                }
                if (otherActiveAdmins < 1) {
                    return Result.failure(
                        IllegalStateException("Minimum 1 active Admin is required. Cannot remove the last active Admin.")
                    )
                }
            }
            base.db.runTransaction { tx ->
                tx.delete(base.shopSubCol(uid, shopId, "staff").document(staffId))
                base.writeAuditLogInTx(tx, uid, shopId, actorRole, "DELETE_STAFF", "USERS", staffId, "Removed staff $staffName")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRolePermissions(
        shop: Shop,
        actorRole: UserRole,
        targetRole: UserRole,
        enabledPermissions: Set<Permission>
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, shop.rolePermissions)
            val uid = base.requireUserId()
            val merged = UserRole.entries.associate { role ->
                val perms = if (role == targetRole) {
                    PermissionGuard.effectivePermissions(
                        role,
                        mapOf(role.name to enabledPermissions.map { it.name })
                    )
                } else {
                    PermissionGuard.effectivePermissions(role, shop.rolePermissions)
                }
                role.name to perms.map { it.name }.sorted()
            }
            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "rolePermissions" to merged,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shop.id, actorRole, "CONFIGURE_ROLE_PERMISSIONS", "RBAC", targetRole.name,
                    "Updated ${targetRole.label} permissions (${merged[targetRole.name]?.size ?: 0}/${Permission.entries.size})"
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetRolePermissions(shop: Shop, actorRole: UserRole): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, shop.rolePermissions)
            val uid = base.requireUserId()
            val defaults = PermissionGuard.defaultRolePermissionsMap()
            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "rolePermissions" to defaults,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, actorRole, "RESET_ROLE_PERMISSIONS", "RBAC", shop.id, "Reset all role permissions to default policy")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CHART OF ACCOUNTS ADD & REMOVE ---

    suspend fun addLedgerAccount(
        shop: Shop,
        role: UserRole,
        code: String,
        name: String,
        accountType: AccountType,
        subType: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/accounts"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_ACCOUNTING, shop.rolePermissions)
            val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9_\\-]"), "")
            require(cleanCode.length in 1..20) { "Account code must be 1–20 alphanumeric characters." }
            require(name.trim().length in 1..100) { "Account name is required." }
            val safeSubType = subType.trim().uppercase().ifBlank { accountType.name }.take(40)
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                val ref = base.accountDoc(uid, shop.id, cleanCode)
                if (tx.get(ref).exists()) {
                    throw IllegalStateException("Account code $cleanCode already exists.")
                }
                tx.set(
                    ref,
                    mapOf(
                        "shopId" to shop.id,
                        "code" to cleanCode,
                        "name" to name.trim().take(100),
                        "accountType" to accountType.name,
                        "subType" to safeSubType,
                        "balancePaisa" to 0L,
                        "systemAccount" to false,
                        "lastUpdatedBy" to base.currentActorName(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "ADD_ACCOUNT", "ACCOUNTING", "acc_$cleanCode", "Added ledger account $cleanCode — ${name.trim()}")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameLedgerAccount(
        shop: Shop,
        role: UserRole,
        accountId: String,
        newName: String,
        reason: String = ""
    ): Result<Unit> {
        val path = "shops/${shop.id}/accounts/$accountId"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_ACCOUNTING, shop.rolePermissions)
            val cleanName = newName.trim()
            require(cleanName.length in 2..80) { "Account name required." }
            val uid = base.requireUserId()
            val acctRef = base.shopSubCol(uid, shop.id, "accounts").document(accountId)
            base.db.runTransaction { tx ->
                val snap = tx.get(acctRef)
                require(snap.exists()) { "Account not found." }
                val code = snap.getString("code") ?: accountId
                val oldName = snap.getString("name") ?: code
                tx.update(
                    acctRef,
                    mapOf(
                        "name" to cleanName,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val suffix = if (reason.isNotBlank()) " — Reason: ${reason.trim()}" else ""
                base.writeAuditLogInTx(tx, uid, shop.id, role, "RENAME_ACCOUNT", "ACCOUNTING", accountId, "Renamed $code: $oldName -> $cleanName$suffix")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        shop: Shop,
        role: UserRole,
        expenseId: String,
        description: String,
        receiptRef: String,
        paymentMethod: String,
        reason: String = ""
    ): Result<Unit> {
        val path = "shops/${shop.id}/expenses/$expenseId"
        return try {
            PermissionGuard.requirePermission(role, Permission.CREATE_EXPENSE, shop.rolePermissions)
            val cleanDesc = description.trim()
            require(cleanDesc.isNotBlank()) { "Expense description required." }
            val uid = base.requireUserId()
            val expRef = base.shopSubCol(uid, shop.id, "expenses").document(expenseId)
            base.db.runTransaction { tx ->
                val snap = tx.get(expRef)
                require(snap.exists()) { "Expense not found." }
                val expNo = snap.getString("expenseNumber") ?: expenseId
                tx.update(
                    expRef,
                    mapOf(
                        "description" to cleanDesc,
                        "receiptRef" to receiptRef.trim(),
                        "paymentMethod" to paymentMethod.trim(),
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val suffix = if (reason.isNotBlank()) " — Reason: ${reason.trim()}" else ""
                base.writeAuditLogInTx(tx, uid, shop.id, role, "UPDATE_EXPENSE", "EXPENSES", expenseId, "Updated $expNo: $cleanDesc$suffix")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLedgerAccount(
        shop: Shop,
        role: UserRole,
        accountId: String,
        reason: String = ""
    ): Result<Unit> {
        val path = "shops/${shop.id}/accounts/$accountId"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_ACCOUNTING, shop.rolePermissions)
            val uid = base.requireUserId()

            val acctRef = base.shopSubCol(uid, shop.id, "accounts").document(accountId)
            val preSnap = acctRef.get().await()
            require(preSnap.exists()) { "Account not found." }
            val preCode = preSnap.getString("code") ?: accountId
            val preName = preSnap.getString("name") ?: preCode

            // Verify zero journal entries reference this account code
            val jeSnaps = base.shopSubCol(uid, shop.id, "journal_entries").get().await()
            @Suppress("UNCHECKED_CAST")
            val hasJournalTx = jeSnaps.documents.any { doc ->
                val rawLines = (doc.get("lines") as? List<Map<String, Any?>>).orEmpty()
                rawLines.any { (it["accountCode"] as? String).equals(preCode, ignoreCase = true) }
            }
            require(!hasJournalTx) {
                "Cannot delete '$preName' ($preCode) because it has existing journal transactions."
            }

            // Verify zero payments reference this account code
            val fromPay = base.shopSubCol(uid, shop.id, "payments")
                .whereEqualTo("fromAccountCode", preCode).limit(1).get().await()
            val toPay = base.shopSubCol(uid, shop.id, "payments")
                .whereEqualTo("toAccountCode", preCode).limit(1).get().await()
            require(fromPay.isEmpty && toPay.isEmpty) {
                "Cannot delete '$preName' ($preCode) because it is used in existing payment transactions."
            }

            base.db.runTransaction { tx ->
                val snap = tx.get(acctRef)
                require(snap.exists()) { "Account not found." }
                val balance = snap.getLong("balancePaisa") ?: 0L
                val code = snap.getString("code") ?: accountId
                val name = snap.getString("name") ?: code
                require(balance == 0L) { "Account '$name' has a non-zero balance (${MoneyUtils.formatBdt(balance)}). Clear balance before removing." }
                tx.delete(acctRef)
                val suffix = if (reason.isNotBlank()) " — Reason: ${reason.trim()}" else ""
                base.writeAuditLogInTx(tx, uid, shop.id, role, "DELETE_ACCOUNT", "ACCOUNTING", accountId, "Deleted ledger account $code — $name$suffix")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- MASTER SETUP: PAYMENT METHODS, UNITS OF MEASURE, LOCATIONS ---

    suspend fun addPaymentMethod(
        shop: Shop,
        role: UserRole,
        label: String,
        code: String,
        accountCode: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SETTINGS, shop.rolePermissions)
            val cleanLabel = label.trim()
            require(cleanLabel.length in 1..40) { "Payment method name required (1–40 chars)." }
            val cleanCode = code.trim().ifBlank { cleanLabel }
                .uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(30)
            require(cleanCode.isNotBlank()) { "Valid payment method code required." }
            val current = shop.effectivePaymentMethods()
            require(current.none { it.code.equals(cleanCode, ignoreCase = true) }) {
                "Payment method '$cleanCode' already exists."
            }
            require(current.size < 30) { "Maximum 30 payment methods allowed per shop." }
            val safeAcctCode = accountCode.trim().ifBlank { ChartOfAccountsDefaults.CASH }.take(20)
            val updated = current + CustomPaymentMethod(cleanCode, cleanLabel, safeAcctCode, systemDefault = false)
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "paymentMethods" to updated.map { it.toMap() },
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "ADD_PAYMENT_METHOD", "SETTINGS", cleanCode, "Added payment method $cleanLabel ($cleanCode -> $safeAcctCode)")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removePaymentMethod(
        shop: Shop,
        role: UserRole,
        code: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_SETTINGS, shop.rolePermissions)
            val current = shop.effectivePaymentMethods()
            require(current.size > 1) { "At least one payment method must remain." }
            val target = current.firstOrNull { it.code.equals(code, ignoreCase = true) }
                ?: error("Payment method not found.")
            val updated = current.filterNot { it.code.equals(code, ignoreCase = true) }
            val uid = base.requireUserId()

            val salesSnap = base.shopDoc(uid, shop.id).collection("sales").get().await()
            val usedInSales = salesSnap.documents.any { doc ->
                val pm = doc.getString("paymentMethod").orEmpty()
                pm.equals(target.code, ignoreCase = true) || pm.equals(target.label, ignoreCase = true)
            }
            val paymentsSnap = base.shopDoc(uid, shop.id).collection("payments").get().await()
            val usedInPayments = paymentsSnap.documents.any { doc ->
                val pm = doc.getString("method").orEmpty()
                pm.equals(target.code, ignoreCase = true) || pm.equals(target.label, ignoreCase = true)
            }
            val expensesSnap = base.shopDoc(uid, shop.id).collection("expenses").get().await()
            val usedInExpenses = expensesSnap.documents.any { doc ->
                val pm = doc.getString("paymentMethod").orEmpty()
                pm.equals(target.code, ignoreCase = true) || pm.equals(target.label, ignoreCase = true)
            }
            require(!usedInSales && !usedInPayments && !usedInExpenses) {
                "Cannot delete '${target.label}' because it is already used in existing transactions."
            }

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "paymentMethods" to updated.map { it.toMap() },
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "REMOVE_PAYMENT_METHOD", "SETTINGS", code, "Removed payment method $code")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addUnitOfMeasure(
        shop: Shop,
        role: UserRole,
        unitName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_INVENTORY, shop.rolePermissions)
            val clean = unitName.trim()
            require(clean.length in 1..30) { "Unit name must be 1–30 characters." }
            val current = shop.effectiveUnits()
            require(current.none { it.equals(clean, ignoreCase = true) }) { "Unit '$clean' already exists." }
            require(current.size < 50) { "Maximum 50 units of measure allowed." }
            val updated = current + clean
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "unitsOfMeasure" to updated,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "ADD_UOM", "INVENTORY", clean, "Added unit of measure '$clean'")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeUnitOfMeasure(
        shop: Shop,
        role: UserRole,
        unitName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_INVENTORY, shop.rolePermissions)
            val current = shop.effectiveUnits()
            require(current.size > 1) { "At least one unit of measure must remain." }
            val updated = current.filterNot { it.equals(unitName, ignoreCase = true) }
            val uid = base.requireUserId()

            val productsSnap = base.shopDoc(uid, shop.id).collection("products").get().await()
            val usedInProducts = productsSnap.documents.any { doc ->
                doc.getString("unit").orEmpty().equals(unitName, ignoreCase = true)
            }
            require(!usedInProducts) {
                "Cannot delete unit '$unitName' because it is used by existing products or transactions."
            }

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "unitsOfMeasure" to updated,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "REMOVE_UOM", "INVENTORY", unitName, "Removed unit of measure '$unitName'")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addLocation(
        shop: Shop,
        role: UserRole,
        locationName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.MANAGE_INVENTORY, shop.rolePermissions)
            val clean = locationName.trim()
            require(clean.length in 1..80) { "Location name must be 1–80 characters." }
            val current = shop.effectiveLocations()
            require(current.none { it.equals(clean, ignoreCase = true) }) { "Location '$clean' already exists." }
            require(current.size < 50) { "Maximum 50 locations allowed." }
            val updated = current + clean
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "locations" to updated,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "ADD_LOCATION", "INVENTORY", clean, "Added inventory location '$clean'")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeLocation(
        shop: Shop,
        role: UserRole,
        locationName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_INVENTORY, shop.rolePermissions)
            val current = shop.effectiveLocations()
            require(current.size > 1) { "At least one location must remain." }
            val updated = current.filterNot { it.equals(locationName, ignoreCase = true) }
            val uid = base.requireUserId()

            val salesSnap = base.shopDoc(uid, shop.id).collection("sales").get().await()
            val usedInSales = salesSnap.documents.any { doc ->
                doc.getString("locationName").orEmpty().equals(locationName, ignoreCase = true)
            }
            val purchasesSnap = base.shopDoc(uid, shop.id).collection("purchases").get().await()
            val usedInPurchases = purchasesSnap.documents.any { doc ->
                doc.getString("locationName").orEmpty().equals(locationName, ignoreCase = true)
            }
            val movementsSnap = base.shopDoc(uid, shop.id).collection("stock_movements").get().await()
            val usedInMovements = movementsSnap.documents.any { doc ->
                doc.getString("locationFrom").orEmpty().equals(locationName, ignoreCase = true) ||
                    doc.getString("locationTo").orEmpty().equals(locationName, ignoreCase = true)
            }
            val productsSnap = base.shopDoc(uid, shop.id).collection("products").get().await()
            val usedInProducts = productsSnap.documents.any { doc ->
                val defaultLoc = doc.getString("locationName").orEmpty()
                val stocksMap = doc.get("locationStocks") as? Map<*, *>
                val stockAtLoc = stocksMap?.entries
                    ?.firstOrNull { it.key?.toString().equals(locationName, ignoreCase = true) }
                    ?.let { (it.value as? Number)?.toLong() ?: 0L } ?: 0L
                defaultLoc.equals(locationName, ignoreCase = true) || stockAtLoc > 0L
            }
            require(!usedInSales && !usedInPurchases && !usedInMovements && !usedInProducts) {
                "Cannot delete location '$locationName' because it is used in existing transactions or inventory."
            }

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "locations" to updated,
                        "lastUpdatedBy" to base.currentActorName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(tx, uid, shop.id, role, "REMOVE_LOCATION", "INVENTORY", locationName, "Removed location '$locationName'")
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SINGLE & BULK CASCADING TRANSACTION DELETION ---

    suspend fun deleteExpenses(
        shop: Shop,
        role: UserRole,
        expenseIds: List<String>,
        reason: String = ""
    ): Result<Int> {
        val path = "shops/${shop.id}/expenses"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_EXPENSES, shop.rolePermissions)
            val ids = expenseIds.distinct().filter { it.isNotBlank() }
            require(ids.isNotEmpty()) { "Select at least one expense to delete." }
            val uid = base.requireUserId()

            var deletedCount = 0
            for (expId in ids) {
                val relatedPayIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "payments", listOf(expId))
                val seedJeIds = base.findRelatedDocIdsByReferenceIds(
                    uid, shop.id, "journal_entries", listOf(expId) + relatedPayIds
                )
                val allJeIds = base.expandJournalIdsWithReversals(uid, shop.id, seedJeIds)

                base.db.runTransaction { tx ->
                    val expRef = base.shopSubCol(uid, shop.id, "expenses").document(expId)
                    val expSnap = tx.get(expRef)
                    if (!expSnap.exists()) return@runTransaction

                    val paySnaps = relatedPayIds.map { tx.get(base.shopSubCol(uid, shop.id, "payments").document(it)) }
                    val jeSnaps = allJeIds.map { tx.get(base.shopSubCol(uid, shop.id, "journal_entries").document(it)) }

                    val acctCodes = base.extractAccountCodesFromJournalSnaps(jeSnaps)
                    val acctSnaps = base.readAccountsInTx(tx, uid, shop.id, acctCodes)
                    val expNo = expSnap.getString("expenseNumber") ?: expId
                    val expCat = expSnap.getString("category") ?: "Expense"

                    // --- ALL READS COMPLETE; BEGIN ATOMIC ROLLBACK WRITES ---
                    base.rollbackJournalsAndAccountsInTx(tx, jeSnaps, acctSnaps)
                    for (pSnap in paySnaps) {
                        if (pSnap.exists()) tx.delete(pSnap.reference)
                    }
                    tx.delete(expRef)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_EXPENSE", "EXPENSES", expId,
                        "Deleted expense $expNo ($expCat) & rolled back ${jeSnaps.count { it.exists() }} journal(s)"
                    )
                }.await()
                deletedCount += 1
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes one or more journal entries (and any linked reversal entries) atomically and rolls
     * back account balances so the Trial Balance remains strictly balanced.
     */
    suspend fun deleteJournalEntries(
        shop: Shop,
        role: UserRole,
        entryIds: List<String>,
        reason: String = ""
    ): Result<Int> {
        val path = "shops/${shop.id}/journal_entries"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_ACCOUNTING, shop.rolePermissions)
            val ids = entryIds.distinct().filter { it.isNotBlank() }
            require(ids.isNotEmpty()) { "Select at least one journal entry to delete." }
            val uid = base.requireUserId()

            val expandedIds = base.expandJournalIdsWithReversals(uid, shop.id, ids)

            for (chunk in expandedIds.chunked(20)) {
                base.db.runTransaction { tx ->
                    val entrySnaps = chunk.map { id ->
                        tx.get(base.shopSubCol(uid, shop.id, "journal_entries").document(id))
                    }
                    val affectedCodes = base.extractAccountCodesFromJournalSnaps(entrySnaps)
                    val acctSnaps = base.readAccountsInTx(tx, uid, shop.id, affectedCodes)

                    base.rollbackJournalsAndAccountsInTx(tx, entrySnaps, acctSnaps)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_JOURNAL", "ACCOUNTING", chunk.first(),
                        "Deleted ${chunk.size} journal entry(ies) with account balance rollback"
                    )
                }.await()
            }
            Result.success(ids.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePayments(
        shop: Shop,
        role: UserRole,
        paymentIds: List<String>
    ): Result<Int> {
        val path = "shops/${shop.id}/payments"
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_ACCOUNTING, shop.rolePermissions)
            val ids = paymentIds.distinct().filter { it.isNotBlank() }
            require(ids.isNotEmpty()) { "Select at least one payment record to delete." }
            val uid = base.requireUserId()

            var deletedCount = 0
            for (payId in ids) {
                val seedJeIds = base.findRelatedDocIdsByReferenceIds(uid, shop.id, "journal_entries", listOf(payId))
                val allJeIds = base.expandJournalIdsWithReversals(uid, shop.id, seedJeIds)

                base.db.runTransaction { tx ->
                    val payRef = base.shopSubCol(uid, shop.id, "payments").document(payId)
                    val paySnap = tx.get(payRef)
                    if (!paySnap.exists()) return@runTransaction

                    val jeSnaps = allJeIds.map { tx.get(base.shopSubCol(uid, shop.id, "journal_entries").document(it)) }
                    val acctCodes = base.extractAccountCodesFromJournalSnaps(jeSnaps)
                    val acctSnaps = base.readAccountsInTx(tx, uid, shop.id, acctCodes)

                    val direction = paySnap.getString("direction") ?: ""
                    val contactId = paySnap.getString("contactId") ?: ""
                    val refId = paySnap.getString("referenceId") ?: ""
                    val amountPaisa = paySnap.getLong("amountPaisa") ?: 0L
                    val payNo = paySnap.getString("paymentNumber") ?: payId

                    val contactRef = if (contactId.isNotBlank() && contactId != "walkin" &&
                        (direction == "CUSTOMER_RECEIPT" || direction == "VENDOR_PAYMENT")
                    ) {
                        base.shopSubCol(uid, shop.id, "contacts").document(contactId)
                    } else null
                    val contactSnap = contactRef?.let { tx.get(it) }

                    val linkedOrderRef = when {
                        direction == "CUSTOMER_RECEIPT" && refId.isNotBlank() ->
                            base.shopSubCol(uid, shop.id, "sales").document(refId)
                        direction == "VENDOR_PAYMENT" && refId.isNotBlank() ->
                            base.shopSubCol(uid, shop.id, "purchases").document(refId)
                        else -> null
                    }
                    val linkedOrderSnap = linkedOrderRef?.let { tx.get(it) }

                    // --- ALL READS COMPLETE; BEGIN ATOMIC ROLLBACK WRITES ---
                    base.rollbackJournalsAndAccountsInTx(tx, jeSnaps, acctSnaps)

                    if (linkedOrderSnap != null && linkedOrderSnap.exists() && amountPaisa > 0L) {
                        val st = linkedOrderSnap.getString("status") ?: ""
                        if (st != "RETURNED" && st != "CANCELLED") {
                            val oldPaid = linkedOrderSnap.getLong("paidPaisa") ?: 0L
                            val oldDue = linkedOrderSnap.getLong("duePaisa") ?: 0L
                            val total = linkedOrderSnap.getLong("totalPaisa") ?: (oldPaid + oldDue)
                            val newPaid = maxOf(0L, oldPaid - amountPaisa)
                            val newDue = minOf(total, oldDue + amountPaisa)
                            val updates = mutableMapOf<String, Any>(
                                "paidPaisa" to newPaid,
                                "duePaisa" to newDue,
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (direction == "CUSTOMER_RECEIPT" && newPaid == 0L) {
                                updates["paymentMethod"] = PaymentMethod.CREDIT.name
                            }
                            tx.update(linkedOrderSnap.reference, updates)
                        }
                    }

                    if (contactSnap != null && contactSnap.exists() && amountPaisa > 0L) {
                        val oldDue = contactSnap.getLong("currentDuePaisa") ?: 0L
                        tx.update(
                            contactSnap.reference,
                            mapOf(
                                "currentDuePaisa" to (oldDue + amountPaisa),
                                "lastUpdatedBy" to base.currentActorName(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    tx.delete(payRef)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_PAYMENTS", "ACCOUNTING", payId,
                        "Deleted payment $payNo & rolled back ${jeSnaps.count { it.exists() }} journal(s)"
                    )
                }.await()
                deletedCount += 1
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PERMANENT CLIENT ACCOUNT DELETION ---

    suspend fun deleteUserAccountPermanently(
        shop: Shop,
        role: UserRole,
        reauthenticateIfNeeded: (suspend () -> Result<Unit>)? = null
    ): Result<Unit> {
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_CLIENT_ACCOUNT, shop.rolePermissions)
            base.deleteAccountPermanently(reauthenticateIfNeeded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

