package com.example.domain

import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Pure deterministic Udhaar Settlement Cycles & Payment Allocation Engine.
 *
 * Guarantees:
 * - Exact integer paise arithmetic (never floating point).
 * - Automatic cycle closure when current cycle outstanding hits exactly ₹0 (0 paise).
 * - Next Udhaar entry after a settled cycle starts Cycle N+1 cleanly without mixing cycles.
 * - Item-level & transaction-level tracking of Paid / Partially Paid / Unpaid status.
 * - Supports Automatic FIFO Allocation (default) AND Manual Item Selection.
 * - Overpayments create a tracked Customer Advance (unallocated credit) rather than
 *   producing a negative outstanding balance.
 * - Backward compatible with legacy opening balances and legacy CustomerTransaction records
 *   that predate line items or explicit cycle numbers.
 */
object UdhaarCycleEngine {

    const val OPENING_BALANCE_KEY = "OPENING_BALANCE"

    data class TrackedObligation(
        val key: String,
        val txId: String,
        val lineId: String?,
        val label: String,
        val unitSummary: String?,
        val dateEpochMs: Long,
        val originalPaise: Long,
        val paidPaise: Long,
        val remainingPaise: Long,
        val status: ItemAllocationStatus,
        val cycleNumber: Int
    )

    data class CycleSummary(
        val cycleNumber: Int,
        val isSettled: Boolean,
        val openedAtEpochMs: Long?,
        val settledAtEpochMs: Long?,
        val openingCarryPaise: Long,
        val totalUdhaarPaise: Long,
        val totalPaidPaise: Long,
        val totalAdjustmentsPaise: Long,
        val outstandingPaise: Long,
        val advanceBalancePaise: Long,
        val daysOpen: Int,
        val transactions: List<CustomerTransaction>,
        val obligations: List<TrackedObligation>,
        val lastPaymentEpochMs: Long?,
        val lastTransactionEpochMs: Long?
    )

    data class CustomerCycleReport(
        val cycles: List<CycleSummary>,
        val currentCycle: CycleSummary,
        val settledCycles: List<CycleSummary>,
        val nextCycleNumberForNewUdhaar: Int,
        val totalOutstandingPaise: Long,
        val customerAdvancePaise: Long,
        val lifetimeUdhaarPaise: Long,
        val lifetimePaidPaise: Long,
        val oldestUnpaidEpochMs: Long?,
        val lastPaymentEpochMs: Long?,
        val lastTransactionEpochMs: Long?,
        val reconciledNetBalancePaise: Long
    )

    data class AllocationPreview(
        val allocations: List<PaymentAllocationItem>,
        val totalAllocatedPaise: Long,
        val remainingOutstandingAfterPaise: Long,
        val unappliedAdvanceCreatedPaise: Long,
        val willSettleCurrentCycle: Boolean,
        val validationError: String? = null
    )

    private class MutableObligation(
        val key: String,
        val txId: String,
        val lineId: String?,
        val label: String,
        val unitSummary: String?,
        val dateEpochMs: Long,
        val originalPaise: Long,
        val cycleNumber: Int,
        var paidPaise: Long = 0L
    ) {
        val remainingPaise: Long get() = (originalPaise - paidPaise).coerceAtLeast(0L)
        fun toImmutable(): TrackedObligation {
            val rem = remainingPaise
            val status = when {
                rem <= 0L && originalPaise > 0L -> ItemAllocationStatus.PAID
                paidPaise > 0L -> ItemAllocationStatus.PARTIALLY_PAID
                else -> ItemAllocationStatus.UNPAID
            }
            return TrackedObligation(
                key = key,
                txId = txId,
                lineId = lineId,
                label = label,
                unitSummary = unitSummary,
                dateEpochMs = dateEpochMs,
                originalPaise = originalPaise,
                paidPaise = paidPaise.coerceAtMost(originalPaise),
                remainingPaise = rem,
                status = status,
                cycleNumber = cycleNumber
            )
        }
    }

    /**
     * Computes complete deterministic cycles, item-level statuses, advances, and lifetime stats
     * purely from the customer's opening balance and chronological immutable ledger transactions.
     */
    fun computeCustomerCycles(
        customer: Customer,
        transactions: List<CustomerTransaction>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CustomerCycleReport {
        val sorted = transactions.sortedWith(
            compareBy<CustomerTransaction> { it.transactionDateEpochMs }
                .thenBy { it.createdAt?.seconds ?: 0L }
                .thenBy { it.id }
        )

        var currentCycleNo = 1
        var cycleOpenedMs: Long? = null
        var cycleOpeningCarry = 0L
        var cycleUdhaar = 0L
        var cyclePaid = 0L
        var cycleAdj = 0L
        var cycleTxs = mutableListOf<CustomerTransaction>()
        var cycleObs = mutableListOf<MutableObligation>()
        var cycleLastPaymentMs: Long? = null
        var cycleLastTxMs: Long? = null

        var runningNetBalance = customer.openingBalancePaise
        var customerAdvance = if (customer.openingBalancePaise < 0L) -customer.openingBalancePaise else 0L
        var lifetimeUdhaar = if (customer.openingBalancePaise > 0L) customer.openingBalancePaise else 0L
        var lifetimePaid = 0L
        var globalLastPaymentMs: Long? = null
        var globalLastTxMs: Long? = null

        val completedCycles = mutableListOf<CycleSummary>()

        if (customer.openingBalancePaise > 0L) {
            val createdMs = customer.createdAt?.toDate()?.time
                ?: sorted.firstOrNull()?.transactionDateEpochMs
                ?: nowEpochMs
            cycleOpenedMs = createdMs
            cycleOpeningCarry = customer.openingBalancePaise
            cycleObs.add(
                MutableObligation(
                    key = OPENING_BALANCE_KEY,
                    txId = OPENING_BALANCE_KEY,
                    lineId = null,
                    label = "Opening Balance",
                    unitSummary = null,
                    dateEpochMs = createdMs,
                    originalPaise = customer.openingBalancePaise,
                    cycleNumber = 1
                )
            )
        }

        fun applyCreditPoolFifo(poolPaise: Long): Long {
            var remainingPool = poolPaise
            for (ob in cycleObs) {
                if (remainingPool <= 0L) break
                val due = ob.remainingPaise
                if (due > 0L) {
                    val take = minOf(due, remainingPool)
                    ob.paidPaise += take
                    remainingPool -= take
                }
            }
            return remainingPool
        }

        fun closeCurrentCycle(settledAtMs: Long) {
            val opened = cycleOpenedMs ?: settledAtMs
            val days = TimeUnit.MILLISECONDS.toDays((settledAtMs - opened).coerceAtLeast(0L)).toInt()
            completedCycles.add(
                CycleSummary(
                    cycleNumber = currentCycleNo,
                    isSettled = true,
                    openedAtEpochMs = opened,
                    settledAtEpochMs = settledAtMs,
                    openingCarryPaise = cycleOpeningCarry,
                    totalUdhaarPaise = cycleUdhaar,
                    totalPaidPaise = cyclePaid,
                    totalAdjustmentsPaise = cycleAdj,
                    outstandingPaise = 0L,
                    advanceBalancePaise = customerAdvance,
                    daysOpen = days,
                    transactions = cycleTxs.toList(),
                    obligations = cycleObs.map { it.toImmutable() },
                    lastPaymentEpochMs = cycleLastPaymentMs,
                    lastTransactionEpochMs = cycleLastTxMs
                )
            )
            currentCycleNo += 1
            cycleOpenedMs = null
            cycleOpeningCarry = 0L
            cycleUdhaar = 0L
            cyclePaid = 0L
            cycleAdj = 0L
            cycleTxs = mutableListOf()
            cycleObs = mutableListOf()
            cycleLastPaymentMs = null
            cycleLastTxMs = null
        }

        for (tx in sorted) {
            val txType = LedgerTxType.safeParse(tx.type)
            val txTime = tx.transactionDateEpochMs.takeIf { it > 0L } ?: nowEpochMs
            if (cycleOpenedMs == null) cycleOpenedMs = txTime
            cycleLastTxMs = txTime
            globalLastTxMs = txTime

            val taggedTx = if (tx.cycleNumber == currentCycleNo) tx else tx.copy(cycleNumber = currentCycleNo)
            cycleTxs.add(taggedTx)

            runningNetBalance += tx.signedDeltaPaise

            if (tx.signedDeltaPaise > 0L) {
                val debitAmount = tx.signedDeltaPaise
                if (txType == LedgerTxType.UDHAAR) {
                    cycleUdhaar += debitAmount
                    lifetimeUdhaar += debitAmount
                } else {
                    cycleAdj += debitAmount
                }

                // Expand line items or create single obligation
                if (tx.items.isNotEmpty()) {
                    tx.items.forEachIndexed { index, item ->
                        val lineKey = "${tx.id}::${item.lineId.ifBlank { "line_$index" }}"
                        val qtyStr = "${StockQuantity.format(item.qtyMilli, item.unit)} × ${CurrencyFormatter.formatInr(item.unitPricePaise)}"
                        cycleObs.add(
                            MutableObligation(
                                key = lineKey,
                                txId = tx.id,
                                lineId = item.lineId.ifBlank { "line_$index" },
                                label = item.name.ifBlank { "Item ${index + 1}" },
                                unitSummary = qtyStr,
                                dateEpochMs = txTime,
                                originalPaise = item.lineTotalPaise.coerceAtLeast(0L),
                                cycleNumber = currentCycleNo
                            )
                        )
                    }
                } else {
                    cycleObs.add(
                        MutableObligation(
                            key = tx.id,
                            txId = tx.id,
                            lineId = null,
                            label = tx.description?.takeIf { it.isNotBlank() } ?: txType.label,
                            unitSummary = null,
                            dateEpochMs = txTime,
                            originalPaise = debitAmount,
                            cycleNumber = currentCycleNo
                        )
                    )
                }

                // Automatically apply any existing Customer Advance to newly added Udhaar
                if (customerAdvance > 0L) {
                    customerAdvance = applyCreditPoolFifo(customerAdvance)
                }
            } else if (tx.signedDeltaPaise < 0L) {
                val creditAmount = abs(tx.signedDeltaPaise)
                val isPayment = txType == LedgerTxType.PAYMENT_RECEIVED ||
                    txType == LedgerTxType.PARTIAL_PAYMENT ||
                    txType == LedgerTxType.FULL_SETTLEMENT ||
                    txType == LedgerTxType.CUSTOMER_ADVANCE

                if (isPayment) {
                    cyclePaid += creditAmount
                    lifetimePaid += creditAmount
                    cycleLastPaymentMs = txTime
                    globalLastPaymentMs = txTime
                } else {
                    cycleAdj -= creditAmount
                }

                // Apply explicit allocations if present (manual or recorded FIFO), then FIFO any remainder
                var remainingCredit = creditAmount
                if (tx.allocations.isNotEmpty()) {
                    for (alloc in tx.allocations) {
                        if (remainingCredit <= 0L) break
                        val target = cycleObs.firstOrNull { ob ->
                            if (alloc.targetLineId != null) {
                                ob.txId == alloc.targetTxId && ob.lineId == alloc.targetLineId
                            } else {
                                ob.txId == alloc.targetTxId || ob.key == alloc.targetTxId
                            }
                        }
                        if (target != null && target.remainingPaise > 0L) {
                            val applyAmt = minOf(alloc.allocatedPaise, target.remainingPaise, remainingCredit)
                            if (applyAmt > 0L) {
                                target.paidPaise += applyAmt
                                remainingCredit -= applyAmt
                            }
                        }
                    }
                }
                if (remainingCredit > 0L) {
                    remainingCredit = applyCreditPoolFifo(remainingCredit)
                }
                if (remainingCredit > 0L) {
                    customerAdvance += remainingCredit
                }
            }

            // Check if current cycle is now settled (outstanding == 0 and had at least one obligation or debit)
            val currentOutstanding = cycleObs.sumOf { it.remainingPaise }
            if (currentOutstanding == 0L && (cycleObs.isNotEmpty() || cyclePaid > 0L)) {
                closeCurrentCycle(txTime)
            }
        }

        val openOutstanding = cycleObs.sumOf { it.remainingPaise }
        val currentOpenSummary = if (cycleTxs.isNotEmpty() || cycleObs.isNotEmpty()) {
            val opened = cycleOpenedMs ?: nowEpochMs
            val days = TimeUnit.MILLISECONDS.toDays((nowEpochMs - opened).coerceAtLeast(0L)).toInt()
            CycleSummary(
                cycleNumber = currentCycleNo,
                isSettled = false,
                openedAtEpochMs = opened,
                settledAtEpochMs = null,
                openingCarryPaise = cycleOpeningCarry,
                totalUdhaarPaise = cycleUdhaar,
                totalPaidPaise = cyclePaid,
                totalAdjustmentsPaise = cycleAdj,
                outstandingPaise = openOutstanding,
                advanceBalancePaise = customerAdvance,
                daysOpen = days,
                transactions = cycleTxs.toList(),
                obligations = cycleObs.map { it.toImmutable() },
                lastPaymentEpochMs = cycleLastPaymentMs,
                lastTransactionEpochMs = cycleLastTxMs
            )
        } else {
            // No open obligations — ready for a fresh cycle
            CycleSummary(
                cycleNumber = currentCycleNo,
                isSettled = completedCycles.isNotEmpty(),
                openedAtEpochMs = null,
                settledAtEpochMs = completedCycles.lastOrNull()?.settledAtEpochMs,
                openingCarryPaise = 0L,
                totalUdhaarPaise = 0L,
                totalPaidPaise = 0L,
                totalAdjustmentsPaise = 0L,
                outstandingPaise = 0L,
                advanceBalancePaise = customerAdvance,
                daysOpen = 0,
                transactions = emptyList(),
                obligations = emptyList(),
                lastPaymentEpochMs = globalLastPaymentMs,
                lastTransactionEpochMs = globalLastTxMs
            )
        }

        val allCycles = buildList {
            addAll(completedCycles)
            if (cycleTxs.isNotEmpty() || cycleObs.isNotEmpty() || completedCycles.isEmpty()) {
                add(currentOpenSummary)
            }
        }

        val oldestUnpaid = currentOpenSummary.obligations
            .filter { it.remainingPaise > 0L }
            .minOfOrNull { it.dateEpochMs }

        return CustomerCycleReport(
            cycles = allCycles,
            currentCycle = currentOpenSummary,
            settledCycles = completedCycles.reversed(),
            nextCycleNumberForNewUdhaar = currentCycleNo,
            totalOutstandingPaise = openOutstanding,
            customerAdvancePaise = customerAdvance,
            lifetimeUdhaarPaise = lifetimeUdhaar,
            lifetimePaidPaise = lifetimePaid,
            oldestUnpaidEpochMs = oldestUnpaid,
            lastPaymentEpochMs = globalLastPaymentMs,
            lastTransactionEpochMs = globalLastTxMs,
            reconciledNetBalancePaise = runningNetBalance
        )
    }

    /**
     * Previews Automatic FIFO Allocation across currently open obligations (oldest unpaid first).
     */
    fun previewFifoAllocation(
        openObligations: List<TrackedObligation>,
        paymentAmountPaise: Long
    ): AllocationPreview {
        if (paymentAmountPaise <= 0L) {
            return AllocationPreview(
                allocations = emptyList(),
                totalAllocatedPaise = 0L,
                remainingOutstandingAfterPaise = openObligations.sumOf { it.remainingPaise },
                unappliedAdvanceCreatedPaise = 0L,
                willSettleCurrentCycle = false,
                validationError = "Payment amount must be greater than ₹0"
            )
        }
        val unpaid = openObligations
            .filter { it.remainingPaise > 0L }
            .sortedBy { it.dateEpochMs }

        val totalDue = unpaid.sumOf { it.remainingPaise }
        var pool = paymentAmountPaise
        val allocations = mutableListOf<PaymentAllocationItem>()
        var totalAllocated = 0L

        for (ob in unpaid) {
            if (pool <= 0L) break
            val take = minOf(ob.remainingPaise, pool)
            if (take > 0L) {
                allocations.add(
                    PaymentAllocationItem(
                        targetTxId = ob.txId,
                        targetLineId = ob.lineId,
                        targetLabel = ob.label,
                        allocatedPaise = take
                    )
                )
                totalAllocated += take
                pool -= take
            }
        }

        val remainingDueAfter = (totalDue - totalAllocated).coerceAtLeast(0L)
        return AllocationPreview(
            allocations = allocations,
            totalAllocatedPaise = totalAllocated,
            remainingOutstandingAfterPaise = remainingDueAfter,
            unappliedAdvanceCreatedPaise = pool.coerceAtLeast(0L),
            willSettleCurrentCycle = totalDue > 0L && remainingDueAfter == 0L
        )
    }

    /**
     * Validates and previews Manual Item Selection allocation.
     * Prevents over-allocating any item beyond its remaining due or exceeding [paymentAmountPaise].
     */
    fun validateManualAllocation(
        openObligations: List<TrackedObligation>,
        manualAmountsByKey: Map<String, Long>,
        paymentAmountPaise: Long
    ): AllocationPreview {
        val totalDue = openObligations.sumOf { it.remainingPaise }
        if (paymentAmountPaise <= 0L) {
            return AllocationPreview(
                allocations = emptyList(),
                totalAllocatedPaise = 0L,
                remainingOutstandingAfterPaise = totalDue,
                unappliedAdvanceCreatedPaise = 0L,
                willSettleCurrentCycle = false,
                validationError = "Payment amount must be greater than ₹0"
            )
        }

        val allocations = mutableListOf<PaymentAllocationItem>()
        var totalAllocated = 0L

        for (ob in openObligations) {
            val requested = manualAmountsByKey[ob.key] ?: 0L
            if (requested < 0L) {
                return AllocationPreview(
                    allocations = emptyList(),
                    totalAllocatedPaise = 0L,
                    remainingOutstandingAfterPaise = totalDue,
                    unappliedAdvanceCreatedPaise = 0L,
                    willSettleCurrentCycle = false,
                    validationError = "Negative allocation is not allowed for ${ob.label}"
                )
            }
            if (requested > ob.remainingPaise) {
                return AllocationPreview(
                    allocations = emptyList(),
                    totalAllocatedPaise = 0L,
                    remainingOutstandingAfterPaise = totalDue,
                    unappliedAdvanceCreatedPaise = 0L,
                    willSettleCurrentCycle = false,
                    validationError = "Allocated amount for ${ob.label} exceeds remaining ${CurrencyFormatter.formatInr(ob.remainingPaise)}"
                )
            }
            if (requested > 0L) {
                allocations.add(
                    PaymentAllocationItem(
                        targetTxId = ob.txId,
                        targetLineId = ob.lineId,
                        targetLabel = ob.label,
                        allocatedPaise = requested
                    )
                )
                totalAllocated += requested
            }
        }

        if (totalAllocated > paymentAmountPaise) {
            return AllocationPreview(
                allocations = allocations,
                totalAllocatedPaise = totalAllocated,
                remainingOutstandingAfterPaise = totalDue,
                unappliedAdvanceCreatedPaise = 0L,
                willSettleCurrentCycle = false,
                validationError = "Total allocated (${CurrencyFormatter.formatInr(totalAllocated)}) exceeds payment entered (${CurrencyFormatter.formatInr(paymentAmountPaise)})"
            )
        }

        val unallocated = paymentAmountPaise - totalAllocated
        val remainingDueAfter = (totalDue - totalAllocated).coerceAtLeast(0L)
        // If unallocated remains while other items still have due, warn or treat surplus beyond totalDue as advance
        val advanceCreated = if (remainingDueAfter == 0L) unallocated else 0L
        return AllocationPreview(
            allocations = allocations,
            totalAllocatedPaise = totalAllocated,
            remainingOutstandingAfterPaise = remainingDueAfter,
            unappliedAdvanceCreatedPaise = advanceCreated,
            willSettleCurrentCycle = totalDue > 0L && remainingDueAfter == 0L
        )
    }

    /**
     * Calculates exact integer paise line total for an Udhaar line item.
     */
    fun computeLineTotalPaise(
        qtyMilli: Long,
        unitPricePaise: Long,
        discountPaise: Long = 0L
    ): Long {
        val gross = InventoryCostingEngine.computeValuePaise(qtyMilli.coerceAtLeast(0L), unitPricePaise.coerceAtLeast(0L))
        return (gross - discountPaise.coerceIn(0L, gross)).coerceAtLeast(0L)
    }
}
