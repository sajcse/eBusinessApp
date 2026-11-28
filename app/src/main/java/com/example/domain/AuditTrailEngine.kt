package com.example.domain

import com.example.data.model.AuditLog
import com.example.data.model.ExpenseRecord
import com.example.data.model.LedgerAccount
import com.example.data.model.PurchaseRecord
import com.example.data.model.SaleRecord

object AuditTrailEngine {

    data class AuditSummary(
        val total: Int,
        val creations: Int,
        val modifications: Int,
        val deletions: Int
    )

    fun inferChangeType(action: String, explicitChangeType: String = ""): String {
        if (explicitChangeType.isNotBlank()) return explicitChangeType.uppercase()
        val upper = action.uppercase()
        return when {
            upper.contains("DELETE") || upper.contains("REMOVE") || upper.contains("VOID") -> "DELETED"
            upper.contains("UPDATE") || upper.contains("RENAME") || upper.contains("EDIT") ||
                upper.contains("MODIFY") || upper.contains("ADVANCE") || upper.contains("REVERSE") ||
                upper.contains("RETURN") || upper.contains("RESET") -> "MODIFIED"
            else -> "CREATED"
        }
    }

    fun historyForEntities(
        auditLogs: List<AuditLog>,
        entityIds: Set<String>,
        entityRefs: Set<String> = emptySet(),
        linkedJournalIds: Set<String> = emptySet(),
        linkedPaymentIds: Set<String> = emptySet()
    ): List<AuditLog> {
        val allIds = (entityIds + linkedJournalIds + linkedPaymentIds).filter { it.isNotBlank() }.toSet()
        val cleanRefs = entityRefs.filter { it.isNotBlank() }.toSet()
        return auditLogs.filter { log ->
            (log.entityId.isNotBlank() && log.entityId in allIds) ||
                cleanRefs.any { ref ->
                    log.summary.contains(ref, ignoreCase = true) ||
                        log.beforeSnapshot.contains(ref, ignoreCase = true) ||
                        log.afterSnapshot.contains(ref, ignoreCase = true)
                }
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun summarize(auditLogs: List<AuditLog>): AuditSummary {
        var creations = 0
        var modifications = 0
        var deletions = 0
        for (log in auditLogs) {
            when (inferChangeType(log.action, log.changeType)) {
                "DELETED" -> deletions++
                "MODIFIED" -> modifications++
                else -> creations++
            }
        }
        return AuditSummary(
            total = auditLogs.size,
            creations = creations,
            modifications = modifications,
            deletions = deletions
        )
    }

    fun saleSnapshot(sale: SaleRecord): String =
        "${sale.invoiceNumber} • ${sale.customerName} • ${sale.status} • Total ${MoneyUtils.formatBdt(sale.totalPaisa)} (Paid ${MoneyUtils.formatBdt(sale.paidPaisa)}, Due ${MoneyUtils.formatBdt(sale.duePaisa)})"

    fun purchaseSnapshot(po: PurchaseRecord): String =
        "${po.poNumber} • ${po.vendorName} • ${po.status} • Total ${MoneyUtils.formatBdt(po.totalPaisa)} (Paid ${MoneyUtils.formatBdt(po.paidPaisa)}, Due ${MoneyUtils.formatBdt(po.duePaisa)})"

    fun expenseSnapshot(exp: ExpenseRecord): String =
        "${exp.expenseNumber} • ${exp.category} • ${exp.description} • ${MoneyUtils.formatBdt(exp.amountPaisa)} (Paid ${MoneyUtils.formatBdt(exp.effectivePaidPaisa())}, ${exp.paymentMethod}, ${exp.status})"

    fun accountSnapshot(acct: LedgerAccount): String =
        "${acct.code} • ${acct.name} (${acct.accountType}) • Bal ${MoneyUtils.formatBdt(acct.balancePaisa)}"
}
