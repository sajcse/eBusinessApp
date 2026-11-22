package com.example.data.remote

import com.example.data.model.CustomPaymentMethod
import com.example.data.model.JournalEntry
import com.example.data.model.Shop
import com.example.data.model.ShopMasterDefaults
import com.example.domain.AccountType
import com.example.domain.AccountingEngine
import com.example.domain.AppLanguage
import com.example.domain.AuditTrailEngine
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.ExpenseStatus
import com.example.domain.MoneyUtils
import com.example.domain.PaymentMethod
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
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
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (custSnap != null && custSnap.exists()) {
                    val oldDue = custSnap.getLong("currentDuePaisa") ?: 0L
                    tx.update(
                        custRef,
                        mapOf("currentDuePaisa" to maxOf(0L, oldDue - amountPaisa), "updatedAt" to FieldValue.serverTimestamp())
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
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (vendSnap.exists()) {
                    val oldDue = vendSnap.getLong("currentDuePaisa") ?: 0L
                    tx.update(
                        vendRef,
                        mapOf("currentDuePaisa" to maxOf(0L, oldDue - amountPaisa), "updatedAt" to FieldValue.serverTimestamp())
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
        paymentMethod: String, // "CASH", "BANK", "MFS", "UNPAID"
        receiptRef: String,
        payImmediatelyIfAllowed: Boolean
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

            val initialStatus = when {
                canAutoPost && paymentMethod == "UNPAID" -> ExpenseStatus.UNPAID.name
                canAutoPost -> ExpenseStatus.PAID.name
                else -> ExpenseStatus.SUBMITTED.name
            }

            base.db.runTransaction { tx ->
                val creditCode = if (paymentMethod == "UNPAID") {
                    ChartOfAccountsDefaults.AP
                } else {
                    shop.resolvePaymentMethod(paymentMethod).accountCode
                }
                val accts = if (canAutoPost) {
                    base.readAccountsInTx(tx, uid, shop.id, setOf(ChartOfAccountsDefaults.OPERATING_EXPENSE, creditCode))
                } else emptyMap()

                tx.set(
                    base.shopSubCol(uid, shop.id, "expenses").document(expId),
                    mapOf(
                        "shopId" to shop.id,
                        "expenseNumber" to expNo,
                        "category" to category.take(60),
                        "description" to description.trim().take(300),
                        "amountPaisa" to amountPaisa,
                        "paymentMethod" to paymentMethod,
                        "status" to initialStatus,
                        "dateEpochMs" to now,
                        "receiptRef" to receiptRef.trim().take(200),
                        "idempotencyKey" to expId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (canAutoPost) {
                    val je = AccountingEngine.buildExpenseJournal(
                        amountPaisa = amountPaisa,
                        paymentAccountCode = creditCode,
                        paid = paymentMethod != "UNPAID"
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
                base.writeAuditLogInTx(tx, uid, shop.id, role, "CREATE_EXPENSE", "EXPENSES", expId, "$expNo $category (${MoneyUtils.formatBdt(amountPaisa)}) [$initialStatus]")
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
        payMethodCode: String = "CASH"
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

                when (action) {
                    "APPROVE" -> {
                        require(status == ExpenseStatus.SUBMITTED.name || status == ExpenseStatus.DRAFT.name) {
                            "Only submitted expenses can be approved."
                        }
                        tx.update(expRef, mapOf("status" to ExpenseStatus.APPROVED.name, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    "REJECT" -> {
                        require(status != ExpenseStatus.PAID.name) { "Paid expenses cannot be rejected." }
                        tx.update(expRef, mapOf("status" to ExpenseStatus.REJECTED.name, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    "PAY" -> {
                        require(status == ExpenseStatus.APPROVED.name || status == ExpenseStatus.UNPAID.name) {
                            "Approve expense before posting payment."
                        }
                        val debitCode = if (status == ExpenseStatus.UNPAID.name) {
                            ChartOfAccountsDefaults.AP
                        } else {
                            ChartOfAccountsDefaults.OPERATING_EXPENSE
                        }
                        val accts = base.readAccountsInTx(tx, uid, shop.id, setOf(debitCode, resolved.accountCode))
                        val je = AccountingEngine.validateBalanced(
                            listOf(
                                AccountingEngine.DraftJournalLine(debitCode, AccountingEngine.accountNameForCode(debitCode), debitPaisa = amount),
                                AccountingEngine.DraftJournalLine(resolved.accountCode, resolved.label, creditPaisa = amount)
                            )
                        )
                        base.writeJournalAndUpdateAccountsInTx(
                            tx, uid, shop.id, accts, je,
                            entryDocId = "je_pay_$expenseId",
                            entryNumber = "JE-${(now % 100000L).toString().padStart(5, '0')}",
                            referenceType = "EXPENSE_PAYMENT",
                            referenceId = expenseId,
                            description = "Paid Expense $expNo ($category) via ${resolved.label}",
                            dateEpochMs = now,
                            idempotencyKey = "je_pay_$expenseId"
                        )
                        tx.update(
                            expRef,
                            mapOf(
                                "status" to ExpenseStatus.PAID.name,
                                "paymentMethod" to resolved.code.take(40),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                val nextStatus = when (action) {
                    "APPROVE" -> ExpenseStatus.APPROVED.name
                    "REJECT" -> ExpenseStatus.REJECTED.name
                    "PAY" -> ExpenseStatus.PAID.name
                    else -> status
                }
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "EXPENSE_$action", "EXPENSES", expenseId,
                    "$action on $expNo (${MoneyUtils.formatBdt(amount)})",
                    changeType = "MODIFIED",
                    entityRef = expNo,
                    beforeSnapshot = "$expNo [$status] | $category | ${MoneyUtils.formatBdt(amount)}",
                    afterSnapshot = "$expNo [$nextStatus] | $category | ${MoneyUtils.formatBdt(amount)}${if (action == "PAY") " via ${resolved.label}" else ""}"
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

    /**
     * Edits editable fields of a non-PAID, non-REJECTED expense and records before/after audit snapshots.
     */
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
            PermissionGuard.requirePermission(role, Permission.MANAGE_EXPENSES, shop.rolePermissions)
            val uid = base.requireUserId()
            val cleanDesc = description.trim().take(250)
            val cleanRef = receiptRef.trim().take(80)
            val cleanMethod = if (paymentMethod.equals("UNPAID", ignoreCase = true)) {
                "UNPAID"
            } else {
                shop.resolvePaymentMethod(paymentMethod).code.take(40)
            }
            base.db.runTransaction { tx ->
                val expRef = base.shopSubCol(uid, shop.id, "expenses").document(expenseId)
                val snap = tx.get(expRef)
                require(snap.exists()) { "Expense not found." }
                val status = snap.getString("status") ?: ""
                require(status != ExpenseStatus.PAID.name && status != ExpenseStatus.REJECTED.name) {
                    "Paid or rejected expenses cannot be modified."
                }
                val expNo = snap.getString("expenseNumber") ?: expenseId
                val oldDesc = snap.getString("description") ?: ""
                val oldRef = snap.getString("receiptRef") ?: ""
                val oldMethod = snap.getString("paymentMethod") ?: "CASH"
                val amount = snap.getLong("amountPaisa") ?: 0L

                tx.update(
                    expRef,
                    mapOf(
                        "description" to cleanDesc,
                        "receiptRef" to cleanRef,
                        "paymentMethod" to cleanMethod,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "UPDATE_EXPENSE", "EXPENSES", expenseId,
                    "Modified expense $expNo (${MoneyUtils.formatBdt(amount)})",
                    changeType = "MODIFIED",
                    entityRef = expNo,
                    beforeSnapshot = "Method: $oldMethod | Desc: ${oldDesc.ifBlank { "-" }} | Ref: ${oldRef.ifBlank { "-" }}",
                    afterSnapshot = "Method: $cleanMethod | Desc: ${cleanDesc.ifBlank { "-" }} | Ref: ${cleanRef.ifBlank { "-" }}",
                    reason = reason.ifBlank { null }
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
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "POST_MANUAL_JOURNAL", "ACCOUNTING", id,
                    "Posted $entryNo (${MoneyUtils.formatBdt(amountPaisa)}): ${description.trim().take(180)}",
                    changeType = "CREATED",
                    entityRef = entryNo,
                    afterSnapshot = "$entryNo [POSTED] | DR $debitAccountCode / CR $creditAccountCode ${MoneyUtils.formatBdt(amountPaisa)}"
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
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "REVERSE_JOURNAL", "ACCOUNTING", entry.id,
                    "Reversed ${entry.entryNumber} (${MoneyUtils.formatBdt(entry.totalDebitPaisa)}) via REV-${entry.entryNumber}",
                    changeType = "REVERSED",
                    entityRef = entry.entryNumber,
                    beforeSnapshot = AuditTrailEngine.journalSnapshot(entry),
                    afterSnapshot = "${entry.entryNumber} [REVERSED] -> Offset by REV-${entry.entryNumber}"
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
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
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

    suspend fun addStaffMember(
        shopId: String,
        actorRole: UserRole,
        name: String,
        email: String,
        phone: String,
        staffRole: UserRole,
        rolePermissions: Map<String, List<String>> = emptyMap()
    ): Result<Unit> {
        val path = "shops/$shopId/staff"
        return try {
            PermissionGuard.requirePermission(actorRole, Permission.MANAGE_USERS, rolePermissions)
            require(name.trim().length in 1..100) { "Staff name required." }
            val uid = base.requireUserId()
            val id = "staff_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            base.db.runTransaction { tx ->
                tx.set(
                    base.shopSubCol(uid, shopId, "staff").document(id),
                    mapOf(
                        "shopId" to shopId,
                        "name" to name.trim(),
                        "email" to email.trim().take(120),
                        "phone" to phone.trim().take(30),
                        "role" to staffRole.name,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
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
            base.db.runTransaction { tx ->
                tx.update(
                    base.shopSubCol(uid, shopId, "staff").document(staffId),
                    mapOf(
                        "name" to name.trim(),
                        "email" to email.trim().take(120),
                        "phone" to phone.trim().take(30),
                        "role" to staffRole.name,
                        "active" to active,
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
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "ADD_ACCOUNT", "ACCOUNTING", "acc_$cleanCode",
                    "Added ledger account $cleanCode — ${name.trim()}",
                    changeType = "CREATED",
                    entityRef = "$cleanCode • ${name.trim()}",
                    afterSnapshot = "$cleanCode • ${name.trim()} (${accountType.name}/$safeSubType) | Balance: ৳0.00"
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
            val cleanName = newName.trim().take(100)
            require(cleanName.isNotBlank()) { "Account name is required." }
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                val acctRef = base.shopSubCol(uid, shop.id, "accounts").document(accountId)
                val snap = tx.get(acctRef)
                require(snap.exists()) { "Account not found." }
                val code = snap.getString("code") ?: accountId
                val oldName = snap.getString("name") ?: code
                val balance = snap.getLong("balancePaisa") ?: 0L
                require(!oldName.equals(cleanName, ignoreCase = false)) { "New name is unchanged." }

                tx.update(
                    acctRef,
                    mapOf(
                        "name" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "RENAME_ACCOUNT", "ACCOUNTING", accountId,
                    "Renamed account $code: '$oldName' -> '$cleanName'",
                    changeType = "MODIFIED",
                    entityRef = "$code • $cleanName",
                    beforeSnapshot = "$code • $oldName | Balance: ${MoneyUtils.formatBdt(balance)}",
                    afterSnapshot = "$code • $cleanName | Balance: ${MoneyUtils.formatBdt(balance)}",
                    reason = reason.ifBlank { null }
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
                val acctType = snap.getString("accountType") ?: ""
                val subType = snap.getString("subType") ?: ""
                require(balance == 0L) { "Account '$name' has a non-zero balance (${MoneyUtils.formatBdt(balance)}). Clear balance before removing." }
                tx.delete(acctRef)
                base.writeAuditLogInTx(
                    tx, uid, shop.id, role, "DELETE_ACCOUNT", "ACCOUNTING", accountId,
                    "Deleted ledger account $code — $name",
                    changeType = "DELETED",
                    entityRef = "$code • $name",
                    beforeSnapshot = "$code • $name ($acctType/$subType) | Balance: ${MoneyUtils.formatBdt(balance)}",
                    afterSnapshot = "DELETED from Chart of Accounts",
                    reason = reason.ifBlank { null }
                )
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
            val updated = current.filterNot { it.code.equals(code, ignoreCase = true) }
            require(updated.size < current.size) { "Payment method not found." }
            val uid = base.requireUserId()

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf(
                        "paymentMethods" to updated.map { it.toMap() },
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
                    mapOf("unitsOfMeasure" to updated, "updatedAt" to FieldValue.serverTimestamp())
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

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf("unitsOfMeasure" to updated, "updatedAt" to FieldValue.serverTimestamp())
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
                    mapOf("locations" to updated, "updatedAt" to FieldValue.serverTimestamp())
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

            base.db.runTransaction { tx ->
                tx.update(
                    base.shopDoc(uid, shop.id),
                    mapOf("locations" to updated, "updatedAt" to FieldValue.serverTimestamp())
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
                    val expStatus = expSnap.getString("status") ?: ""
                    val expMethod = expSnap.getString("paymentMethod") ?: ""
                    val expAmt = expSnap.getLong("amountPaisa") ?: 0L
                    val expDesc = expSnap.getString("description") ?: ""
                    val jeRolledBack = jeSnaps.count { it.exists() }

                    // --- ALL READS COMPLETE; BEGIN ATOMIC ROLLBACK WRITES ---
                    base.rollbackJournalsAndAccountsInTx(tx, jeSnaps, acctSnaps)
                    for (pSnap in paySnaps) {
                        if (pSnap.exists()) tx.delete(pSnap.reference)
                    }
                    tx.delete(expRef)

                    base.writeAuditLogInTx(
                        tx, uid, shop.id, role, "DELETE_EXPENSE", "EXPENSES", expId,
                        "Deleted expense $expNo ($expCat, ${MoneyUtils.formatBdt(expAmt)}) & rolled back $jeRolledBack journal(s)",
                        changeType = "DELETED",
                        entityRef = expNo,
                        beforeSnapshot = "$expNo [$expStatus] | $expCat | ${MoneyUtils.formatBdt(expAmt)} ($expMethod) | ${expDesc.ifBlank { "No desc" }}",
                        afterSnapshot = "DELETED ($jeRolledBack journal(s) rolled back)",
                        reason = reason.ifBlank { null }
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
     * back account balances so the Trial Balance remains strictly balanced, recording an immutable
     * per-entry audit trail log for every deleted journal entry.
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

                    for (jeSnap in entrySnaps) {
                        if (!jeSnap.exists()) continue
                        val entryNo = jeSnap.getString("entryNumber") ?: jeSnap.id
                        val refType = jeSnap.getString("referenceType") ?: ""
                        val status = jeSnap.getString("status") ?: "POSTED"
                        val desc = jeSnap.getString("description") ?: ""
                        val totalDebit = jeSnap.getLong("totalDebitPaisa") ?: 0L
                        @Suppress("UNCHECKED_CAST")
                        val rawLines = (jeSnap.get("lines") as? List<Map<String, Any?>>).orEmpty()
                        val linesSummary = rawLines.joinToString("; ") { l ->
                            val code = l["accountCode"] as? String ?: ""
                            val name = l["accountName"] as? String ?: ""
                            val dr = (l["debitPaisa"] as? Number)?.toLong() ?: 0L
                            val cr = (l["creditPaisa"] as? Number)?.toLong() ?: 0L
                            if (dr > 0L) "$code $name DR ${MoneyUtils.formatBdt(dr)}" else "$code $name CR ${MoneyUtils.formatBdt(cr)}"
                        }
                        base.writeAuditLogInTx(
                            tx, uid, shop.id, role, "DELETE_JOURNAL", "ACCOUNTING", jeSnap.id,
                            "Deleted journal $entryNo ($refType, ${MoneyUtils.formatBdt(totalDebit)}) with balance rollback",
                            changeType = "DELETED",
                            entityRef = entryNo,
                            beforeSnapshot = "$entryNo [$status] ($refType) | DR=CR ${MoneyUtils.formatBdt(totalDebit)} | $linesSummary | $desc",
                            afterSnapshot = "DELETED (Account balances rolled back)",
                            reason = reason.ifBlank { null }
                        )
                    }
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
                            tx.update(
                                linkedOrderSnap.reference,
                                mapOf(
                                    "paidPaisa" to newPaid,
                                    "duePaisa" to newDue,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }

                    if (contactSnap != null && contactSnap.exists() && amountPaisa > 0L) {
                        val oldDue = contactSnap.getLong("currentDuePaisa") ?: 0L
                        tx.update(
                            contactSnap.reference,
                            mapOf(
                                "currentDuePaisa" to (oldDue + amountPaisa),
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

    suspend fun deleteUserAccountPermanently(shop: Shop, role: UserRole): Result<Unit> {
        return try {
            PermissionGuard.requirePermission(role, Permission.DELETE_CLIENT_ACCOUNT, shop.rolePermissions)
            base.deleteAccountPermanently()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

