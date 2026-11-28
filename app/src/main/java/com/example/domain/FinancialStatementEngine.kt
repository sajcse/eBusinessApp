package com.example.domain

import com.example.data.model.JournalEntry
import com.example.data.model.LedgerAccount
import com.example.ui.state.FinancialStatements

/**
 * Pure, double-entry Financial Statement Engine for both All-Time and Monthly reporting.
 *
 * Guarantees:
 * - Trial Balance includes every ledger account (default + custom) on its proper debit/credit side.
 * - Profit & Loss aggregates ALL Revenue and Expense accounts (including custom accounts and sales returns).
 * - Balance Sheet strictly satisfies Assets == Liabilities + Owner's Equity + Net Profit.
 * - Cash Flow derives from posted journal entries touching liquid accounts (Cash, Bank, Bkash, Nagad, Rocket,
 *   and custom Cash/Bank/MFS accounts), excluding internal fund transfers and offsetting paired reversals,
 *   and reconciles Opening Cash + Net Cash Flow == Closing Cash & Bank/MFS.
 */
object FinancialStatementEngine {

    private val DEFAULT_BANK_MFS_CODES = setOf(
        ChartOfAccountsDefaults.BANK,
        ChartOfAccountsDefaults.BKASH,
        ChartOfAccountsDefaults.NAGAD,
        ChartOfAccountsDefaults.ROCKET
    )

    fun isCashAccount(account: LedgerAccount): Boolean =
        AccountType.fromRaw(account.accountType) == AccountType.ASSET &&
            (account.subType.equals("CASH", ignoreCase = true) || account.code == ChartOfAccountsDefaults.CASH)

    fun isBankOrMfsAccount(account: LedgerAccount): Boolean =
        AccountType.fromRaw(account.accountType) == AccountType.ASSET &&
            (account.subType.equals("BANK", ignoreCase = true) ||
                account.subType.equals("MFS", ignoreCase = true) ||
                account.code in DEFAULT_BANK_MFS_CODES)

    fun isLiquidCode(code: String, accountsByCode: Map<String, LedgerAccount>): Boolean {
        val acct = accountsByCode[code]
        if (acct != null) {
            return isCashAccount(acct) || isBankOrMfsAccount(acct)
        }
        return code == ChartOfAccountsDefaults.CASH || code in DEFAULT_BANK_MFS_CODES
    }

    private fun accountTypeForCode(code: String, accountsByCode: Map<String, LedgerAccount>): AccountType {
        accountsByCode[code]?.let { return AccountType.fromRaw(it.accountType) }
        ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == code }?.let { return it.accountType }
        return AccountType.ASSET
    }

    private fun isCogsAccount(code: String, subType: String): Boolean =
        code == ChartOfAccountsDefaults.COGS || subType.equals("COGS", ignoreCase = true)

    private fun isSalesReturnAccount(code: String, subType: String): Boolean =
        code == ChartOfAccountsDefaults.SALES_RETURNS || subType.equals("SALES_RETURN", ignoreCase = true)

    /**
     * Computes complete All-Time Financial Statements from authoritative LedgerAccount balances
     * and Double-Entry JournalEntries.
     */
    fun computeAllTime(
        accounts: List<LedgerAccount>,
        journalEntries: List<JournalEntry>
    ): FinancialStatements {
        val accountsByCode = accounts.associateBy { it.code }
        val position = computePositionFromBalances(accounts) { it.balancePaisa }

        val (inflow, outflow) = computeJournalCashFlows(
            journals = journalEntries,
            accountsByCode = accountsByCode,
            excludeOpening = true
        )
        val netCashFlow = inflow - outflow
        val closingCash = position.cashAndBankPaisa
        val openingCash = closingCash - netCashFlow

        return FinancialStatements(
            trialBalanceDebitPaisa = position.tbDebitPaisa,
            trialBalanceCreditPaisa = position.tbCreditPaisa,
            grossSalesRevenuePaisa = position.grossSalesRevenuePaisa,
            salesReturnsPaisa = position.salesReturnsPaisa,
            totalRevenuePaisa = position.netRevenuePaisa,
            totalCogsPaisa = position.totalCogsPaisa,
            grossProfitPaisa = position.grossProfitPaisa,
            totalOperatingExpensesPaisa = position.totalOperatingExpensesPaisa,
            netProfitPaisa = position.netProfitPaisa,
            cashAndBankPaisa = position.cashAndBankPaisa,
            accountsReceivablePaisa = position.accountsReceivablePaisa,
            inventoryAssetPaisa = position.inventoryAssetPaisa,
            otherAssetsPaisa = position.otherAssetsPaisa,
            totalAssetsPaisa = position.totalAssetsPaisa,
            accountsPayablePaisa = position.accountsPayablePaisa,
            otherLiabilitiesPaisa = position.otherLiabilitiesPaisa,
            totalLiabilitiesPaisa = position.totalLiabilitiesPaisa,
            ownerEquityPaisa = position.ownerEquityPaisa,
            totalEquityWithProfitPaisa = position.ownerEquityPaisa + position.netProfitPaisa,
            openingCashPaisa = openingCash,
            cashInflowPaisa = inflow,
            cashOutflowPaisa = outflow,
            netCashFlowPaisa = netCashFlow,
            closingCashPaisa = closingCash
        )
    }

    /**
     * Computes Monthly Financial Statements for a given "YYYY-MM" [monthKey].
     * - Trial Balance: period debits & credits across ALL journals in the month (including paired reversals,
     *   which naturally cancel out to zero without double-reversing!).
     * - Profit & Loss: exact monthly net revenue, sales returns, COGS, gross profit, operating expenses, and net profit.
     * - Balance Sheet: As-Of end of [monthKey] (current balances rolled back by any journals dated after [monthKey]),
     *   guaranteeing Assets == Liabilities + Equity + Cumulative Net Profit.
     * - Cash Flow: exact monthly liquid inflows/outflows (excluding internal transfers & paired same-month reversals),
     *   reconciling Opening Cash + Net Cash Flow == Closing Cash as of month end.
     */
    fun computeForMonth(
        accounts: List<LedgerAccount>,
        journalEntries: List<JournalEntry>,
        monthKey: String
    ): FinancialStatements {
        if (monthKey == "ALL" || monthKey.isBlank()) {
            return computeAllTime(accounts, journalEntries)
        }
        val accountsByCode = accounts.associateBy { it.code }

        // 1. Period Activity (Trial Balance & Profit & Loss) from journals inside monthKey
        //    Do NOT filter out status == "REVERSED" — original + reversal entries offset cleanly to 0!
        var periodDr = 0L
        var periodCr = 0L
        var grossSalesRev = 0L
        var salesReturnsSigned = 0L
        var periodCogs = 0L
        var periodOpEx = 0L

        val monthJournals = mutableListOf<JournalEntry>()
        val laterDeltaByCode = HashMap<String, Long>()

        for (je in journalEntries) {
            val jeMonth = InventoryReportEngine.monthKeyOf(je.dateEpochMs)
            when {
                jeMonth == monthKey -> {
                    monthJournals.add(je)
                    for (line in je.lines) {
                        periodDr += line.debitPaisa
                        periodCr += line.creditPaisa
                        val acct = accountsByCode[line.accountCode]
                        val type = accountTypeForCode(line.accountCode, accountsByCode)
                        val subType = acct?.subType
                            ?: ChartOfAccountsDefaults.DEFAULT_ACCOUNTS.firstOrNull { it.code == line.accountCode }?.subType
                            ?: ""
                        val delta = AccountingEngine.computeAccountBalanceDelta(type, line.debitPaisa, line.creditPaisa)
                        when (type) {
                            AccountType.REVENUE -> {
                                if (isSalesReturnAccount(line.accountCode, subType)) {
                                    salesReturnsSigned += delta
                                } else {
                                    grossSalesRev += delta
                                }
                            }
                            AccountType.EXPENSE -> {
                                if (isCogsAccount(line.accountCode, subType)) {
                                    periodCogs += delta
                                } else {
                                    periodOpEx += delta
                                }
                            }
                            else -> {}
                        }
                    }
                }
                jeMonth.isNotBlank() && jeMonth > monthKey -> {
                    for (line in je.lines) {
                        val type = accountTypeForCode(line.accountCode, accountsByCode)
                        val delta = AccountingEngine.computeAccountBalanceDelta(type, line.debitPaisa, line.creditPaisa)
                        laterDeltaByCode[line.accountCode] = (laterDeltaByCode[line.accountCode] ?: 0L) + delta
                    }
                }
            }
        }

        val periodNetRevenue = grossSalesRev + salesReturnsSigned
        val periodSalesReturns = -salesReturnsSigned
        val periodGrossProfit = periodNetRevenue - periodCogs
        val periodNetProfit = periodGrossProfit - periodOpEx

        // 2. Balance Sheet As-Of end of monthKey: roll back any journals dated strictly after monthKey
        val asOfPosition = computePositionFromBalances(accounts) { acct ->
            acct.balancePaisa - (laterDeltaByCode[acct.code] ?: 0L)
        }

        // 3. Monthly Cash Flow from monthJournals, reconciled against As-Of Closing Cash
        val (inflow, outflow) = computeJournalCashFlows(
            journals = monthJournals,
            accountsByCode = accountsByCode,
            excludeOpening = true
        )
        val netCashFlow = inflow - outflow
        val closingCash = asOfPosition.cashAndBankPaisa
        val openingCash = closingCash - netCashFlow

        return FinancialStatements(
            trialBalanceDebitPaisa = periodDr,
            trialBalanceCreditPaisa = periodCr,
            grossSalesRevenuePaisa = grossSalesRev,
            salesReturnsPaisa = periodSalesReturns,
            totalRevenuePaisa = periodNetRevenue,
            totalCogsPaisa = periodCogs,
            grossProfitPaisa = periodGrossProfit,
            totalOperatingExpensesPaisa = periodOpEx,
            netProfitPaisa = periodNetProfit,
            cashAndBankPaisa = asOfPosition.cashAndBankPaisa,
            accountsReceivablePaisa = asOfPosition.accountsReceivablePaisa,
            inventoryAssetPaisa = asOfPosition.inventoryAssetPaisa,
            otherAssetsPaisa = asOfPosition.otherAssetsPaisa,
            totalAssetsPaisa = asOfPosition.totalAssetsPaisa,
            accountsPayablePaisa = asOfPosition.accountsPayablePaisa,
            otherLiabilitiesPaisa = asOfPosition.otherLiabilitiesPaisa,
            totalLiabilitiesPaisa = asOfPosition.totalLiabilitiesPaisa,
            ownerEquityPaisa = asOfPosition.ownerEquityPaisa,
            totalEquityWithProfitPaisa = asOfPosition.ownerEquityPaisa + asOfPosition.netProfitPaisa,
            openingCashPaisa = openingCash,
            cashInflowPaisa = inflow,
            cashOutflowPaisa = outflow,
            netCashFlowPaisa = netCashFlow,
            closingCashPaisa = closingCash
        )
    }

    /**
     * Computes gross cash inflows and cash outflows from a list of journal entries.
     * - Cancels paired reversed entries + their reversal entries when both are in [journals]
     *   so reversed transactions do not artificially inflate both inflows and outflows.
     * - Sums net liquid delta per journal entry so internal transfers (e.g. Cash -> Bkash) net to 0.
     */
    private fun computeJournalCashFlows(
        journals: List<JournalEntry>,
        accountsByCode: Map<String, LedgerAccount>,
        excludeOpening: Boolean
    ): Pair<Long, Long> {
        val idsInScope = journals.mapTo(HashSet(journals.size)) { it.id }
        val cancelledIds = HashSet<String>()
        for (je in journals) {
            if (je.status == "REVERSED" && je.reversedByEntryId.isNotBlank() && je.reversedByEntryId in idsInScope) {
                cancelledIds.add(je.id)
                cancelledIds.add(je.reversedByEntryId)
            }
        }

        var inflow = 0L
        var outflow = 0L
        for (je in journals) {
            if (je.id in cancelledIds) continue
            if (excludeOpening && je.referenceType.equals("OPENING", ignoreCase = true)) continue
            var liquidDelta = 0L
            for (line in je.lines) {
                if (isLiquidCode(line.accountCode, accountsByCode)) {
                    liquidDelta += line.debitPaisa - line.creditPaisa
                }
            }
            if (liquidDelta > 0L) {
                inflow += liquidDelta
            } else if (liquidDelta < 0L) {
                outflow += -liquidDelta
            }
        }
        return inflow to outflow
    }

    private data class LedgerPosition(
        val tbDebitPaisa: Long,
        val tbCreditPaisa: Long,
        val grossSalesRevenuePaisa: Long,
        val salesReturnsPaisa: Long,
        val netRevenuePaisa: Long,
        val totalCogsPaisa: Long,
        val grossProfitPaisa: Long,
        val totalOperatingExpensesPaisa: Long,
        val netProfitPaisa: Long,
        val cashAndBankPaisa: Long,
        val accountsReceivablePaisa: Long,
        val inventoryAssetPaisa: Long,
        val otherAssetsPaisa: Long,
        val totalAssetsPaisa: Long,
        val accountsPayablePaisa: Long,
        val otherLiabilitiesPaisa: Long,
        val totalLiabilitiesPaisa: Long,
        val ownerEquityPaisa: Long
    )

    private inline fun computePositionFromBalances(
        accounts: List<LedgerAccount>,
        balanceSelector: (LedgerAccount) -> Long
    ): LedgerPosition {
        var tbDebit = 0L
        var tbCredit = 0L
        var grossSalesRev = 0L
        var salesReturnsSigned = 0L
        var totalCogs = 0L
        var totalOpEx = 0L
        var cashAndBank = 0L
        var ar = 0L
        var inventory = 0L
        var otherAssets = 0L
        var ap = 0L
        var otherLiabilities = 0L
        var ownerEquity = 0L

        for (acct in accounts) {
            val bal = balanceSelector(acct)
            val type = AccountType.fromRaw(acct.accountType)
            if (type.debitNormal) {
                if (bal >= 0L) tbDebit += bal else tbCredit += -bal
            } else {
                if (bal >= 0L) tbCredit += bal else tbDebit += -bal
            }
            when (type) {
                AccountType.ASSET -> when {
                    isCashAccount(acct) || isBankOrMfsAccount(acct) -> cashAndBank += bal
                    acct.code == ChartOfAccountsDefaults.AR || acct.subType.equals("RECEIVABLE", ignoreCase = true) -> ar += bal
                    acct.code == ChartOfAccountsDefaults.INVENTORY || acct.subType.equals("INVENTORY", ignoreCase = true) -> inventory += bal
                    else -> otherAssets += bal
                }
                AccountType.LIABILITY -> when {
                    acct.code == ChartOfAccountsDefaults.AP || acct.subType.equals("PAYABLE", ignoreCase = true) -> ap += bal
                    else -> otherLiabilities += bal
                }
                AccountType.EQUITY -> ownerEquity += bal
                AccountType.REVENUE -> {
                    if (isSalesReturnAccount(acct.code, acct.subType)) {
                        salesReturnsSigned += bal
                    } else {
                        grossSalesRev += bal
                    }
                }
                AccountType.EXPENSE -> {
                    if (isCogsAccount(acct.code, acct.subType)) {
                        totalCogs += bal
                    } else {
                        totalOpEx += bal
                    }
                }
            }
        }

        val netRevenue = grossSalesRev + salesReturnsSigned
        val salesReturns = -salesReturnsSigned
        val grossProfit = netRevenue - totalCogs
        val netProfit = grossProfit - totalOpEx

        return LedgerPosition(
            tbDebitPaisa = tbDebit,
            tbCreditPaisa = tbCredit,
            grossSalesRevenuePaisa = grossSalesRev,
            salesReturnsPaisa = salesReturns,
            netRevenuePaisa = netRevenue,
            totalCogsPaisa = totalCogs,
            grossProfitPaisa = grossProfit,
            totalOperatingExpensesPaisa = totalOpEx,
            netProfitPaisa = netProfit,
            cashAndBankPaisa = cashAndBank,
            accountsReceivablePaisa = ar,
            inventoryAssetPaisa = inventory,
            otherAssetsPaisa = otherAssets,
            totalAssetsPaisa = cashAndBank + ar + inventory + otherAssets,
            accountsPayablePaisa = ap,
            otherLiabilitiesPaisa = otherLiabilities,
            totalLiabilitiesPaisa = ap + otherLiabilities,
            ownerEquityPaisa = ownerEquity
        )
    }

    /**
     * Formats a [FinancialStatements] snapshot into structured display/export sections shared by
     * both Accounting -> Statements and Reports -> Financial Statements.
     */
    fun toDisplaySections(
        st: FinancialStatements,
        lang: AppLanguage,
        periodSuffix: String? = null
    ): List<Pair<String, List<Pair<String, String>>>> {
        val suffix = periodSuffix?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        val tbVariance = st.trialBalanceDebitPaisa - st.trialBalanceCreditPaisa
        val tbStatus = if (tbVariance == 0L) "BALANCED ✓" else "VARIANCE (${MoneyUtils.formatBdt(tbVariance, lang)})"

        val pnlRows = buildList {
            if (st.salesReturnsPaisa != 0L) {
                add("Gross Sales Revenue" to MoneyUtils.formatBdt(st.grossSalesRevenuePaisa, lang))
                add("Less: Sales Returns" to MoneyUtils.formatBdt(st.salesReturnsPaisa, lang))
            }
            add("Net Sales Revenue" to MoneyUtils.formatBdt(st.totalRevenuePaisa, lang))
            add("Less: Cost of Goods Sold (COGS)" to MoneyUtils.formatBdt(st.totalCogsPaisa, lang))
            add("Gross Profit" to MoneyUtils.formatBdt(st.grossProfitPaisa, lang))
            add("Less: Operating Expenses" to MoneyUtils.formatBdt(st.totalOperatingExpensesPaisa, lang))
            add("Net Profit / (Loss)" to MoneyUtils.formatBdt(st.netProfitPaisa, lang))
        }

        val liabPlusEquity = st.totalLiabilitiesPaisa + st.totalEquityWithProfitPaisa
        val bsBalanced = st.totalAssetsPaisa == liabPlusEquity
        val bsTitle = if (periodSuffix.isNullOrBlank()) "Balance Sheet" else "Balance Sheet (As of $periodSuffix)"
        val balanceSheetRows = buildList {
            add("Cash, Bank & MFS" to MoneyUtils.formatBdt(st.cashAndBankPaisa, lang))
            add("Accounts Receivable" to MoneyUtils.formatBdt(st.accountsReceivablePaisa, lang))
            add("Inventory Asset" to MoneyUtils.formatBdt(st.inventoryAssetPaisa, lang))
            if (st.otherAssetsPaisa != 0L) {
                add("Input VAT & Other Assets" to MoneyUtils.formatBdt(st.otherAssetsPaisa, lang))
            }
            add("Total Assets" to MoneyUtils.formatBdt(st.totalAssetsPaisa, lang))
            add("Accounts Payable" to MoneyUtils.formatBdt(st.accountsPayablePaisa, lang))
            if (st.otherLiabilitiesPaisa != 0L) {
                add("Tax & Other Liabilities" to MoneyUtils.formatBdt(st.otherLiabilitiesPaisa, lang))
            }
            add("Total Liabilities" to MoneyUtils.formatBdt(st.totalLiabilitiesPaisa, lang))
            add("Owner's Equity" to MoneyUtils.formatBdt(st.ownerEquityPaisa, lang))
            val retainedProfit = st.totalEquityWithProfitPaisa - st.ownerEquityPaisa
            add("Net Profit / Retained Earnings" to MoneyUtils.formatBdt(retainedProfit, lang))
            add("Total Liabilities + Equity" to MoneyUtils.formatBdt(liabPlusEquity, lang))
            add("Balance Check" to if (bsBalanced) "BALANCED ✓" else "CHECK VARIANCE")
        }

        val cashFlowRows = buildList {
            if (st.openingCashPaisa != 0L || !periodSuffix.isNullOrBlank()) {
                add("Opening Cash & Bank/MFS" to MoneyUtils.formatBdt(st.openingCashPaisa, lang))
            }
            add("Total Cash Inflows" to MoneyUtils.formatBdt(st.cashInflowPaisa, lang))
            add("Total Cash Outflows" to MoneyUtils.formatBdt(st.cashOutflowPaisa, lang))
            add("Net Cash Flow" to MoneyUtils.formatBdt(st.netCashFlowPaisa, lang))
            add("Closing Cash & Bank/MFS" to MoneyUtils.formatBdt(st.closingCashPaisa, lang))
        }

        val trialBalanceRows = listOf(
            (if (periodSuffix.isNullOrBlank()) "Total Debits" else "Period Total Debits") to MoneyUtils.formatBdt(st.trialBalanceDebitPaisa, lang),
            (if (periodSuffix.isNullOrBlank()) "Total Credits" else "Period Total Credits") to MoneyUtils.formatBdt(st.trialBalanceCreditPaisa, lang),
            "Ledger Status" to tbStatus
        )

        return listOf(
            "Trial Balance$suffix" to trialBalanceRows,
            "Profit & Loss (Income Statement)$suffix" to pnlRows,
            bsTitle to balanceSheetRows,
            "Cash Flow Summary$suffix" to cashFlowRows
        )
    }
}
