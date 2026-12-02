package com.example.domain

/**
 * Pure Double-Entry Accounting Engine.
 * Enforces Total Debit == Total Credit, fiscal period locking, perpetual inventory / COGS
 * non-duplication, and reversal-only corrections.
 */
object AccountingEngine {

    data class DraftJournalLine(
        val accountCode: String,
        val accountName: String,
        val debitPaisa: Long = 0L,
        val creditPaisa: Long = 0L
    ) {
        init {
            require(accountCode.isNotBlank()) { "Account code required" }
            require(debitPaisa >= 0L && creditPaisa >= 0L) { "Line amounts cannot be negative" }
            require(!(debitPaisa > 0L && creditPaisa > 0L)) { "A line cannot have both debit and credit" }
            require(debitPaisa > 0L || creditPaisa > 0L) { "A line must have either a debit or credit amount" }
        }
    }

    data class ValidatedJournal(
        val lines: List<DraftJournalLine>,
        val totalDebitPaisa: Long,
        val totalCreditPaisa: Long
    )

    fun checkFiscalLock(transactionDateEpochMs: Long, fiscalLockEpochMs: Long) {
        if (fiscalLockEpochMs > 0L && transactionDateEpochMs <= fiscalLockEpochMs) {
            throw IllegalStateException(
                "Fiscal period is locked through ${MoneyUtils.formatDate(fiscalLockEpochMs)}. Posting rejected."
            )
        }
    }

    fun validateBalanced(lines: List<DraftJournalLine>): ValidatedJournal {
        val nonZero = lines.filter { it.debitPaisa > 0L || it.creditPaisa > 0L }
        require(nonZero.size >= 2) { "A journal entry must have at least two lines." }
        val totalDebit = nonZero.sumOf { it.debitPaisa }
        val totalCredit = nonZero.sumOf { it.creditPaisa }
        require(totalDebit > 0L) { "Journal entry total must be positive." }
        require(totalDebit == totalCredit) {
            "Unbalanced journal entry: Debit ($totalDebit) != Credit ($totalCredit)"
        }
        return ValidatedJournal(nonZero, totalDebit, totalCredit)
    }

    /**
     * Computes the signed balance delta to apply to an account based on its normal balance side.
     * Assets & Expenses increase on Debit (+debit - credit).
     * Liabilities, Equity & Revenue increase on Credit (+credit - debit).
     */
    fun computeAccountBalanceDelta(accountType: AccountType, debitPaisa: Long, creditPaisa: Long): Long =
        if (accountType.debitNormal) debitPaisa - creditPaisa else creditPaisa - debitPaisa

    /**
     * Builds a balanced POS / Sales Invoice journal entry (including optional COGS if delivered now).
     * Never recognizes COGS twice: pass includeCogs = true ONLY when COGS wasn't already posted at delivery.
     */
    fun buildSaleInvoiceJournal(
        netSalesPaisa: Long,
        vatPaisa: Long,
        cashPaidPaisa: Long,
        bankPaidPaisa: Long,
        mfsPaidPaisa: Long,
        duePaisa: Long,
        cogsPaisa: Long,
        includeCogs: Boolean,
        customPaymentDebits: Map<String, Long> = emptyMap()
    ): ValidatedJournal {
        val lines = mutableListOf<DraftJournalLine>()
        if (customPaymentDebits.isNotEmpty()) {
            for ((code, amount) in customPaymentDebits) {
                if (amount > 0L) {
                    lines.add(DraftJournalLine(code, accountNameForCode(code), debitPaisa = amount))
                }
            }
        } else {
            if (cashPaidPaisa > 0L) {
                lines.add(DraftJournalLine(ChartOfAccountsDefaults.CASH, "Cash in Hand", debitPaisa = cashPaidPaisa))
            }
            if (bankPaidPaisa > 0L) {
                lines.add(DraftJournalLine(ChartOfAccountsDefaults.BANK, "Bank Account", debitPaisa = bankPaidPaisa))
            }
            if (mfsPaidPaisa > 0L) {
                lines.add(DraftJournalLine(ChartOfAccountsDefaults.MFS, accountNameForCode(ChartOfAccountsDefaults.MFS), debitPaisa = mfsPaidPaisa))
            }
        }
        if (duePaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.AR, "Accounts Receivable", debitPaisa = duePaisa))
        }
        if (netSalesPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.SALES_REVENUE, "Sales Revenue", creditPaisa = netSalesPaisa))
        }
        if (vatPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.OUTPUT_VAT, "Output VAT Payable", creditPaisa = vatPaisa))
        }
        if (includeCogs && cogsPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.COGS, "Cost of Goods Sold (COGS)", debitPaisa = cogsPaisa))
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", creditPaisa = cogsPaisa))
        }
        return validateBalanced(lines)
    }

    /**
     * Builds perpetual inventory COGS recognition upon Sales Order delivery (before invoicing).
     */
    fun buildDeliveryCogsJournal(cogsPaisa: Long): ValidatedJournal = validateBalanced(
        listOf(
            DraftJournalLine(ChartOfAccountsDefaults.COGS, "Cost of Goods Sold (COGS)", debitPaisa = cogsPaisa),
            DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", creditPaisa = cogsPaisa)
        )
    )

    /**
     * Builds balanced Sales Return reversal journal entry.
     */
    fun buildSalesReturnJournal(
        netSalesPaisa: Long,
        vatPaisa: Long,
        refundAccountCode: String,
        refundAmountPaisa: Long,
        arReductionPaisa: Long,
        cogsPaisa: Long
    ): ValidatedJournal {
        val lines = mutableListOf<DraftJournalLine>()
        if (netSalesPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.SALES_RETURNS, "Sales Returns & Allowances", debitPaisa = netSalesPaisa))
        }
        if (vatPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.OUTPUT_VAT, "Output VAT Payable", debitPaisa = vatPaisa))
        }
        if (refundAmountPaisa > 0L) {
            lines.add(DraftJournalLine(refundAccountCode, accountNameForCode(refundAccountCode), creditPaisa = refundAmountPaisa))
        }
        if (arReductionPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.AR, "Accounts Receivable", creditPaisa = arReductionPaisa))
        }
        if (cogsPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = cogsPaisa))
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.COGS, "Cost of Goods Sold (COGS)", creditPaisa = cogsPaisa))
        }
        return validateBalanced(lines)
    }

    /**
     * Builds perpetual inventory receipt journal: Debit Inventory, Credit Stock Interim.
     */
    fun buildPurchaseReceiptJournal(receivedValuePaisa: Long): ValidatedJournal = validateBalanced(
        listOf(
            DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = receivedValuePaisa),
            DraftJournalLine(ChartOfAccountsDefaults.STOCK_INTERIM, "Stock Interim (Received)", creditPaisa = receivedValuePaisa)
        )
    )

    /**
     * Builds Vendor Bill posting: Clears Stock Interim + Input VAT -> Accounts Payable.
     */
    fun buildVendorBillJournal(
        subtotalPaisa: Long,
        inputVatPaisa: Long,
        alreadyReceived: Boolean
    ): ValidatedJournal {
        val lines = mutableListOf<DraftJournalLine>()
        val debitCode = if (alreadyReceived) ChartOfAccountsDefaults.STOCK_INTERIM else ChartOfAccountsDefaults.INVENTORY
        lines.add(DraftJournalLine(debitCode, accountNameForCode(debitCode), debitPaisa = subtotalPaisa))
        if (inputVatPaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.INPUT_VAT, "Input VAT Receivable", debitPaisa = inputVatPaisa))
        }
        lines.add(DraftJournalLine(ChartOfAccountsDefaults.AP, "Accounts Payable", creditPaisa = subtotalPaisa + inputVatPaisa))
        return validateBalanced(lines)
    }

    /**
     * Builds Purchase Return reversal journal.
     */
    fun buildPurchaseReturnJournal(
        subtotalPaisa: Long,
        inputVatPaisa: Long,
        wasBilled: Boolean
    ): ValidatedJournal = buildPurchaseReturnJournal(
        subtotalPaisa = subtotalPaisa,
        inputVatPaisa = inputVatPaisa,
        wasBilled = wasBilled,
        refundAccountCode = ChartOfAccountsDefaults.CASH,
        refundAmountPaisa = 0L,
        apReductionPaisa = if (wasBilled) subtotalPaisa + inputVatPaisa else 0L
    )

    /**
     * Builds Purchase Return reversal journal handling both Cash/Bank refund (for already-paid portion)
     * and Accounts Payable reduction (for remaining unpaid due).
     */
    fun buildPurchaseReturnJournal(
        subtotalPaisa: Long,
        inputVatPaisa: Long,
        wasBilled: Boolean,
        refundAccountCode: String,
        refundAmountPaisa: Long,
        apReductionPaisa: Long
    ): ValidatedJournal {
        val lines = mutableListOf<DraftJournalLine>()
        val total = subtotalPaisa + inputVatPaisa
        if (wasBilled) {
            val clampedRefund = refundAmountPaisa.coerceIn(0L, total)
            val effectiveAp = (total - clampedRefund).coerceAtLeast(0L)
            val requestedAp = apReductionPaisa.coerceIn(0L, total)
            val finalAp = if (clampedRefund + requestedAp == total) requestedAp else effectiveAp
            val finalRefund = (total - finalAp).coerceAtLeast(0L)
            if (finalRefund > 0L) {
                lines.add(DraftJournalLine(refundAccountCode, accountNameForCode(refundAccountCode), debitPaisa = finalRefund))
            }
            if (finalAp > 0L) {
                lines.add(DraftJournalLine(ChartOfAccountsDefaults.AP, "Accounts Payable", debitPaisa = finalAp))
            }
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", creditPaisa = subtotalPaisa))
            if (inputVatPaisa > 0L) {
                lines.add(DraftJournalLine(ChartOfAccountsDefaults.INPUT_VAT, "Input VAT Receivable", creditPaisa = inputVatPaisa))
            }
        } else {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.STOCK_INTERIM, "Stock Interim (Received)", debitPaisa = subtotalPaisa))
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", creditPaisa = subtotalPaisa))
        }
        return validateBalanced(lines)
    }

    /**
     * Customer Payment: Debit Cash/Bank/MFS, Credit Accounts Receivable.
     */
    fun buildCustomerPaymentJournal(paymentAccountCode: String, amountPaisa: Long): ValidatedJournal = validateBalanced(
        listOf(
            DraftJournalLine(paymentAccountCode, accountNameForCode(paymentAccountCode), debitPaisa = amountPaisa),
            DraftJournalLine(ChartOfAccountsDefaults.AR, "Accounts Receivable", creditPaisa = amountPaisa)
        )
    )

    /**
     * Vendor Payment: Debit Accounts Payable, Credit Cash/Bank/MFS.
     */
    fun buildVendorPaymentJournal(paymentAccountCode: String, amountPaisa: Long): ValidatedJournal = validateBalanced(
        listOf(
            DraftJournalLine(ChartOfAccountsDefaults.AP, "Accounts Payable", debitPaisa = amountPaisa),
            DraftJournalLine(paymentAccountCode, accountNameForCode(paymentAccountCode), creditPaisa = amountPaisa)
        )
    )

    /**
     * Internal Fund Transfer: Debit Destination Account, Credit Source Account.
     */
    fun buildInternalTransferJournal(fromAccountCode: String, toAccountCode: String, amountPaisa: Long): ValidatedJournal {
        require(fromAccountCode != toAccountCode) { "Source and destination accounts must differ." }
        return validateBalanced(
            listOf(
                DraftJournalLine(toAccountCode, accountNameForCode(toAccountCode), debitPaisa = amountPaisa),
                DraftJournalLine(fromAccountCode, accountNameForCode(fromAccountCode), creditPaisa = amountPaisa)
            )
        )
    }

    /**
     * Paid Expense: Debit Operating Expense, Credit Cash/Bank/MFS.
     * Unpaid Expense: Debit Operating Expense, Credit Accounts Payable.
     */
    fun buildExpenseJournal(amountPaisa: Long, paymentAccountCode: String?, paid: Boolean): ValidatedJournal {
        val creditCode = if (paid && !paymentAccountCode.isNullOrBlank()) {
            paymentAccountCode
        } else {
            ChartOfAccountsDefaults.AP
        }
        return validateBalanced(
            listOf(
                DraftJournalLine(ChartOfAccountsDefaults.OPERATING_EXPENSE, "Operating Expenses", debitPaisa = amountPaisa),
                DraftJournalLine(creditCode, accountNameForCode(creditCode), creditPaisa = amountPaisa)
            )
        )
    }

    /**
     * Full, Partial, or Unpaid Expense booking:
     * Debit Operating Expense (full amount),
     * Credit Cash/Bank/MFS (paidPaisa, if > 0),
     * Credit Accounts Payable (remaining duePaisa, if > 0).
     */
    fun buildPartialExpenseJournal(
        totalAmountPaisa: Long,
        paidPaisa: Long,
        paymentAccountCode: String?,
        paymentAccountLabel: String? = null
    ): ValidatedJournal {
        require(totalAmountPaisa > 0L) { "Expense amount must be positive." }
        val clampedPaid = paidPaisa.coerceIn(0L, totalAmountPaisa)
        val duePaisa = totalAmountPaisa - clampedPaid
        val lines = mutableListOf(
            DraftJournalLine(ChartOfAccountsDefaults.OPERATING_EXPENSE, "Operating Expenses", debitPaisa = totalAmountPaisa)
        )
        if (clampedPaid > 0L) {
            val payCode = paymentAccountCode?.takeIf { it.isNotBlank() } ?: ChartOfAccountsDefaults.CASH
            val payName = paymentAccountLabel?.takeIf { it.isNotBlank() } ?: accountNameForCode(payCode)
            lines.add(DraftJournalLine(payCode, payName, creditPaisa = clampedPaid))
        }
        if (duePaisa > 0L) {
            lines.add(DraftJournalLine(ChartOfAccountsDefaults.AP, accountNameForCode(ChartOfAccountsDefaults.AP), creditPaisa = duePaisa))
        }
        return validateBalanced(lines)
    }

    /**
     * Stock Adjustment Journal (Gain or Shrinkage).
     */
    fun buildStockAdjustmentJournal(valuePaisa: Long, increase: Boolean): ValidatedJournal = validateBalanced(
        if (increase) {
            listOf(
                DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", debitPaisa = valuePaisa),
                DraftJournalLine(ChartOfAccountsDefaults.INVENTORY_ADJ, "Inventory Shrinkage / Adj", creditPaisa = valuePaisa)
            )
        } else {
            listOf(
                DraftJournalLine(ChartOfAccountsDefaults.INVENTORY_ADJ, "Inventory Shrinkage / Adj", debitPaisa = valuePaisa),
                DraftJournalLine(ChartOfAccountsDefaults.INVENTORY, "Inventory Asset", creditPaisa = valuePaisa)
            )
        }
    )

    /**
     * Creates an exact mirror reversal for an existing posted journal entry.
     */
    fun buildReversalJournal(originalLines: List<DraftJournalLine>): ValidatedJournal =
        validateBalanced(
            originalLines.map { line ->
                DraftJournalLine(
                    accountCode = line.accountCode,
                    accountName = line.accountName,
                    debitPaisa = line.creditPaisa,
                    creditPaisa = line.debitPaisa
                )
            }
        )

    fun accountNameForCode(code: String): String =
        ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == code }?.name ?: "Account $code"
}
