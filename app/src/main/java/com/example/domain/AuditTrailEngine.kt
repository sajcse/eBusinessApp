package com.example.domain

import com.example.data.model.AuditLog
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.PaymentRecord
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleRecord

enum class AuditChangeType(val code: String, val label: String) {
    CREATED("CREATED", "Created"),
    MODIFIED("MODIFIED", "Modified"),
    REVERSED("REVERSED", "Reversed"),
    DELETED("DELETED", "Deleted");

    companion object {
        fun fromCode(raw: String): AuditChangeType? =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) }
    }
}

data class AuditSummary(
    val totalEvents: Int,
    val deletions: Int,
    val modifications: Int,
    val reversals: Int,
    val creations: Int
)

/**
 * Pure domain engine for classifying, matching, summarizing, and formatting
 * immutable accounting audit trail events across Journals, Accounts, Expenses,
 * Sales, Purchases, and Payments.
 */
object AuditTrailEngine {

    private val ACCOUNTING_MODULES = setOf("ACCOUNTING", "EXPENSES", "SALES", "PURCHASE")

    fun inferChangeType(log: AuditLog): AuditChangeType {
        AuditChangeType.fromCode(log.changeType)?.let { return it }
        val act = log.action.trim().uppercase()
        return when {
            act.startsWith("DELETE_") || act.startsWith("REMOVE_") -> AuditChangeType.DELETED
            act.startsWith("REVERSE_") || act.contains("RETURN") -> AuditChangeType.REVERSED
            act.startsWith("UPDATE_") ||
                act.startsWith("EDIT_") ||
                act.startsWith("RENAME_") ||
                act.startsWith("CONFIGURE_") ||
                act.startsWith("RESET_") ||
                act.startsWith("EXPENSE_") ||
                act.startsWith("SALE_") ||
                act.startsWith("PO_") -> AuditChangeType.MODIFIED
            else -> AuditChangeType.CREATED
        }
    }

    fun isAccountingAuditLog(log: AuditLog): Boolean {
        val mod = log.module.trim().uppercase()
        if (mod in ACCOUNTING_MODULES) return true
        val act = log.action.trim().uppercase()
        return act.contains("JOURNAL") ||
            act.contains("ACCOUNT") ||
            act.contains("PAYMENT") ||
            act.contains("EXPENSE") ||
            act.contains("TRANSFER") ||
            act.contains("SALE") ||
            act.contains("PURCHASE")
    }

    fun summarize(logs: List<AuditLog>): AuditSummary {
        var del = 0
        var mod = 0
        var rev = 0
        var cre = 0
        for (l in logs) {
            when (inferChangeType(l)) {
                AuditChangeType.DELETED -> del++
                AuditChangeType.MODIFIED -> mod++
                AuditChangeType.REVERSED -> rev++
                AuditChangeType.CREATED -> cre++
            }
        }
        return AuditSummary(
            totalEvents = logs.size,
            deletions = del,
            modifications = mod,
            reversals = rev,
            creations = cre
        )
    }

    fun filterAuditLogs(
        logs: List<AuditLog>,
        changeTypeFilter: String = "ALL",
        moduleFilter: String = "ALL",
        searchQuery: String = "",
        accountingOnly: Boolean = true
    ): List<AuditLog> {
        val q = searchQuery.trim()
        return logs.filter { log ->
            val matchScope = !accountingOnly || isAccountingAuditLog(log)
            val matchType = changeTypeFilter == "ALL" ||
                inferChangeType(log).code.equals(changeTypeFilter, ignoreCase = true)
            val matchModule = moduleFilter == "ALL" ||
                log.module.equals(moduleFilter, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                log.entityRef.contains(q, ignoreCase = true) ||
                log.entityId.contains(q, ignoreCase = true) ||
                log.action.contains(q, ignoreCase = true) ||
                log.module.contains(q, ignoreCase = true) ||
                log.summary.contains(q, ignoreCase = true) ||
                log.beforeSnapshot.contains(q, ignoreCase = true) ||
                log.afterSnapshot.contains(q, ignoreCase = true) ||
                log.reason.contains(q, ignoreCase = true) ||
                log.actorRole.contains(q, ignoreCase = true)
            matchScope && matchType && matchModule && matchQuery
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    /**
     * Collects every recorded audit trail event related to the given target entities,
     * including direct entityId matches, human-readable entityRef matches, and any linked
     * journal entries or payment records (so users see full accounting lineage before deletion).
     */
    fun historyForEntities(
        auditLogs: List<AuditLog>,
        entityIds: Set<String>,
        entityRefs: Set<String> = emptySet(),
        linkedJournalIds: Set<String> = emptySet(),
        linkedPaymentIds: Set<String> = emptySet()
    ): List<AuditLog> {
        val allIds = (entityIds + linkedJournalIds + linkedPaymentIds)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
        val cleanRefs = entityRefs
            .map { it.trim() }
            .filter { it.length >= 3 }
            .toSet()
        if (allIds.isEmpty() && cleanRefs.isEmpty()) return emptyList()

        return auditLogs.filter { log ->
            val idMatch = log.entityId.isNotBlank() && log.entityId in allIds
            val refMatch = cleanRefs.any { ref ->
                log.entityRef.equals(ref, ignoreCase = true) ||
                    log.entityRef.contains(ref, ignoreCase = true) ||
                    log.summary.contains(ref, ignoreCase = true)
            }
            idMatch || refMatch
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun formatActionLabel(action: String): String =
        action.trim()
            .replace("_", " ")
            .lowercase()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
            .ifBlank { "Activity" }

    // --- SNAPSHOT FORMATTERS (bounded to <= 580 chars to stay strictly within firestore.rules) ---

    fun journalLinesSummary(lines: List<JournalLine>): String =
        lines.joinToString("; ") { l ->
            if (l.debitPaisa > 0L) {
                "${l.accountCode} ${l.accountName} DR ${MoneyUtils.formatBdt(l.debitPaisa)}"
            } else {
                "${l.accountCode} ${l.accountName} CR ${MoneyUtils.formatBdt(l.creditPaisa)}"
            }
        }

    fun journalSnapshot(entry: JournalEntry): String {
        val linesText = journalLinesSummary(entry.lines)
        return "${entry.entryNumber} [${entry.status}] (${entry.referenceType}) | DR=CR ${MoneyUtils.formatBdt(entry.totalDebitPaisa)} | $linesText"
            .take(580)
    }

    fun expenseSnapshot(exp: ExpenseRecord): String {
        val descPart = exp.description.ifBlank { "No description" }
        val refPart = if (exp.receiptRef.isNotBlank()) " | Ref: ${exp.receiptRef}" else ""
        return "${exp.expenseNumber} [${exp.status}] | ${exp.category} | ${MoneyUtils.formatBdt(exp.amountPaisa)} (${exp.paymentMethod}) | $descPart$refPart"
            .take(580)
    }

    fun saleSnapshot(sale: SaleRecord): String =
        "${sale.invoiceNumber} [${sale.status}] | ${sale.customerName} | Total ${MoneyUtils.formatBdt(sale.totalPaisa)} | Paid ${MoneyUtils.formatBdt(sale.paidPaisa)} | Due ${MoneyUtils.formatBdt(sale.duePaisa)} | ${sale.paymentMethod}"
            .take(580)

    fun purchaseSnapshot(po: PurchaseRecord): String =
        "${po.poNumber} [${po.status}] | ${po.vendorName} | Total ${MoneyUtils.formatBdt(po.totalPaisa)} | Paid ${MoneyUtils.formatBdt(po.paidPaisa)} | Due ${MoneyUtils.formatBdt(po.duePaisa)}"
            .take(580)

    fun accountSnapshot(acct: LedgerAccount): String =
        "${acct.code} • ${acct.name} (${acct.accountType}/${acct.subType}) | Balance: ${MoneyUtils.formatBdt(acct.balancePaisa)}"
            .take(580)

    fun paymentSnapshot(pay: PaymentRecord): String =
        "${pay.paymentNumber} [${pay.direction}] | ${pay.contactName.ifBlank { "Internal" }} | ${MoneyUtils.formatBdt(pay.amountPaisa)} (${pay.method}) | ${pay.fromAccountCode} -> ${pay.toAccountCode}"
            .take(580)
}
