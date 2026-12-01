package com.example.domain

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Exact INR paise formatting and parsing utilities.
 * Uses integer paise (1 INR = 100 paise) exclusively — never binary floating point for money.
 */
object CurrencyFormatter {

    fun formatInr(paise: Long, showSign: Boolean = false, hideZeroPaise: Boolean = true): String {
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()
        val grouped = formatIndianGrouping(rupees)
        val prefix = when {
            isNegative -> "-₹"
            showSign && paise > 0L -> "+₹"
            else -> "₹"
        }
        return if (remPaise == 0 && hideZeroPaise) {
            "$prefix$grouped"
        } else {
            "$prefix$grouped.${remPaise.toString().padStart(2, '0')}"
        }
    }

    fun formatCompactInr(paise: Long): String {
        val sign = if (paise < 0L) "-" else ""
        val rupees = abs(paise) / 100.0
        return when {
            rupees >= 10_000_000.0 -> "${sign}₹${String.format(Locale.US, "%.1fCr", rupees / 10_000_000.0)}"
            rupees >= 100_000.0 -> "${sign}₹${String.format(Locale.US, "%.1fL", rupees / 100_000.0)}"
            rupees >= 1_000.0 -> "${sign}₹${String.format(Locale.US, "%.1fK", rupees / 1_000.0)}"
            else -> formatInr(paise)
        }
    }

    fun formatIndianGrouping(rupees: Long): String {
        val s = abs(rupees).toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        val rest = s.dropLast(3)
        val sb = StringBuilder()
        var rem = rest.length % 2
        if (rem == 0) rem = 2
        sb.append(rest.substring(0, rem))
        var idx = rem
        while (idx < rest.length) {
            sb.append(',').append(rest.substring(idx, idx + 2))
            idx += 2
        }
        sb.append(',').append(lastThree)
        return sb.toString()
    }

    /**
     * Parses a decimal rupee string (e.g., "1250.50", "45") into exact integer paise.
     * Returns null if invalid or negative when [allowNegative] is false.
     */
    fun parseRupeesToPaise(input: String, allowNegative: Boolean = false): Long? {
        val trimmed = input.trim().replace(",", "").replace("₹", "").trim()
        if (trimmed.isEmpty()) return null
        return try {
            val bd = BigDecimal(trimmed)
            if (!allowNegative && bd < BigDecimal.ZERO) return null
            val paise = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            paise.longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatDate(epochMs: Long?, pattern: String = "dd MMM yyyy"): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        return SimpleDateFormat(pattern, Locale.ENGLISH).format(Date(epochMs))
    }

    fun formatDateTime(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(epochMs))
    }
}

/**
 * Exact fixed-point stock quantity arithmetic using milli-units (1 unit = 1000 milli-units).
 * Avoids binary floating-point drift for fractional quantities like 0.5 kg or 0.25 L.
 */
object StockQuantity {
    const val SCALE: Long = 1_000L

    val supportedUnits = listOf("pcs", "kg", "g", "L", "ml", "pkt", "box", "dozen")

    fun parseToMilli(input: String): Long? {
        val trimmed = input.trim().replace(",", "")
        if (trimmed.isEmpty()) return null
        return try {
            val bd = BigDecimal(trimmed)
            if (bd < BigDecimal.ZERO) return null
            bd.multiply(BigDecimal(SCALE)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatQty(qtyMilli: Long): String {
        val neg = qtyMilli < 0L
        val absVal = abs(qtyMilli)
        val whole = absVal / SCALE
        val frac = absVal % SCALE
        val number = if (frac == 0L) {
            whole.toString()
        } else {
            val fracStr = frac.toString().padStart(3, '0').trimEnd('0')
            "$whole.$fracStr"
        }
        val sign = if (neg) "-" else ""
        return "$sign$number"
    }

    fun format(qtyMilli: Long, unit: String): String = "${formatQty(qtyMilli)} $unit"

    /**
     * Converts compatible units accurately using milli-unit integer math.
     * Throws [IllegalArgumentException] if units belong to incompatible families (e.g. kg -> L).
     */
    fun convert(qtyMilli: Long, fromUnit: String, toUnit: String): Long {
        val f = fromUnit.trim().lowercase(Locale.ENGLISH)
        val t = toUnit.trim().lowercase(Locale.ENGLISH)
        if (f == t) return qtyMilli
        return when {
            f == "kg" && t == "g" -> qtyMilli * 1_000L
            f == "g" && t == "kg" -> qtyMilli / 1_000L
            f == "l" && t == "ml" -> qtyMilli * 1_000L
            f == "ml" && t == "l" -> qtyMilli / 1_000L
            f == "dozen" && t == "pcs" -> qtyMilli * 12L
            f == "pcs" && t == "dozen" -> (qtyMilli * 10L / 12L) / 10L
            else -> throw IllegalArgumentException("Incompatible unit conversion: $fromUnit to $toUnit")
        }
    }
}

/**
 * Pure Customer Udhaar Khata Accounting Engine.
 * Convention:
 * - Positive customer balance = customer owes business (Receivable / Udhaar).
 * - Negative customer balance = customer has advance credit with business.
 * - Zero = settled.
 */
object LedgerCalculator {

    data class LedgerApplicationResult(
        val effectiveType: LedgerTxType,
        val signedDeltaPaise: Long,
        val newBalancePaise: Long,
        val creditAddedPaise: Long,
        val paymentRecordedPaise: Long,
        val advanceCreatedPaise: Long
    )

    fun applyTransaction(
        currentBalancePaise: Long,
        requestedType: LedgerTxType,
        amountPaise: Long
    ): LedgerApplicationResult {
        require(amountPaise > 0L) { "Transaction amount must be positive" }

        return when (requestedType) {
            LedgerTxType.UDHAAR, LedgerTxType.DEBIT_ADJUSTMENT -> {
                val newBal = currentBalancePaise + amountPaise
                LedgerApplicationResult(
                    effectiveType = requestedType,
                    signedDeltaPaise = amountPaise,
                    newBalancePaise = newBal,
                    creditAddedPaise = if (requestedType == LedgerTxType.UDHAAR) amountPaise else 0L,
                    paymentRecordedPaise = 0L,
                    advanceCreatedPaise = 0L
                )
            }
            LedgerTxType.PAYMENT_RECEIVED,
            LedgerTxType.PARTIAL_PAYMENT,
            LedgerTxType.FULL_SETTLEMENT,
            LedgerTxType.CUSTOMER_ADVANCE -> {
                val newBal = currentBalancePaise - amountPaise
                val effective = when {
                    currentBalancePaise <= 0L -> LedgerTxType.CUSTOMER_ADVANCE
                    newBal == 0L -> LedgerTxType.FULL_SETTLEMENT
                    newBal < 0L -> LedgerTxType.CUSTOMER_ADVANCE
                    else -> LedgerTxType.PARTIAL_PAYMENT
                }
                val advanceCreated = if (newBal < 0L) {
                    if (currentBalancePaise > 0L) -newBal else amountPaise
                } else 0L
                LedgerApplicationResult(
                    effectiveType = effective,
                    signedDeltaPaise = -amountPaise,
                    newBalancePaise = newBal,
                    creditAddedPaise = 0L,
                    paymentRecordedPaise = amountPaise,
                    advanceCreatedPaise = advanceCreated
                )
            }
            LedgerTxType.CREDIT_ADJUSTMENT, LedgerTxType.RETURN_CREDIT_NOTE -> {
                val newBal = currentBalancePaise - amountPaise
                LedgerApplicationResult(
                    effectiveType = requestedType,
                    signedDeltaPaise = -amountPaise,
                    newBalancePaise = newBal,
                    creditAddedPaise = 0L,
                    paymentRecordedPaise = 0L,
                    advanceCreatedPaise = if (newBal < 0L) -newBal else 0L
                )
            }
            LedgerTxType.REVERSAL -> {
                throw IllegalArgumentException("Use buildReversal() to reverse an existing transaction")
            }
        }
    }

    fun buildReversal(
        currentBalancePaise: Long,
        originalSignedDeltaPaise: Long
    ): LedgerApplicationResult {
        require(originalSignedDeltaPaise != 0L) { "Cannot reverse a zero-delta transaction" }
        val reversalDelta = -originalSignedDeltaPaise
        val newBal = currentBalancePaise + reversalDelta
        return LedgerApplicationResult(
            effectiveType = LedgerTxType.REVERSAL,
            signedDeltaPaise = reversalDelta,
            newBalancePaise = newBal,
            creditAddedPaise = 0L,
            paymentRecordedPaise = 0L,
            advanceCreatedPaise = 0L
        )
    }

    /**
     * Reconciles customer balance strictly from opening balance + chronological transactions.
     */
    fun reconcileBalance(
        openingBalancePaise: Long,
        transactions: List<CustomerTransaction>
    ): Long {
        return transactions.fold(openingBalancePaise) { acc, tx -> acc + tx.signedDeltaPaise }
    }

    /**
     * Computes running balance chronologically (oldest -> newest) for ledger display & auditing.
     */
    fun computeRunningBalances(
        openingBalancePaise: Long,
        transactions: List<CustomerTransaction>
    ): List<Pair<CustomerTransaction, Long>> {
        val sorted = transactions.sortedWith(
            compareBy<CustomerTransaction> { it.transactionDateEpochMs }
                .thenBy { it.createdAt?.seconds ?: 0L }
                .thenBy { it.id }
        )
        var running = openingBalancePaise
        return sorted.map { tx ->
            running += tx.signedDeltaPaise
            tx to running
        }
    }
}

/**
 * Pure Inventory & Moving Weighted-Average Costing (MWAC) Engine.
 */
object InventoryCostingEngine {

    /**
     * Computes new Moving Weighted-Average Cost (in paise per whole unit) upon receiving accepted stock.
     * Damaged or rejected quantities are NEVER added to stock or cost valuation.
     */
    fun computeMovingWeightedAverageCostPaise(
        currentStockMilli: Long,
        currentAvgCostPaise: Long,
        acceptedReceiptMilli: Long,
        receiptUnitCostPaise: Long
    ): Long {
        require(acceptedReceiptMilli >= 0L) { "Accepted quantity cannot be negative" }
        require(receiptUnitCostPaise >= 0L) { "Unit cost cannot be negative" }
        if (acceptedReceiptMilli == 0L) return currentAvgCostPaise
        val effectiveExistingMilli = currentStockMilli.coerceAtLeast(0L)
        if (effectiveExistingMilli == 0L) return receiptUnitCostPaise

        val existingValue = BigInteger.valueOf(effectiveExistingMilli)
            .multiply(BigInteger.valueOf(currentAvgCostPaise))
        val incomingValue = BigInteger.valueOf(acceptedReceiptMilli)
            .multiply(BigInteger.valueOf(receiptUnitCostPaise))
        val totalQty = BigInteger.valueOf(effectiveExistingMilli + acceptedReceiptMilli)
        // Half-up integer division
        val half = totalQty.divide(BigInteger.TWO)
        return existingValue.add(incomingValue).add(half).divide(totalQty).longValueExact()
    }

    /**
     * Computes exact stock value or COGS in paise for [qtyMilli] at [unitCostPaise] per whole unit.
     */
    fun computeValuePaise(qtyMilli: Long, unitCostPaise: Long): Long {
        if (qtyMilli == 0L || unitCostPaise == 0L) return 0L
        val num = BigInteger.valueOf(qtyMilli).multiply(BigInteger.valueOf(unitCostPaise))
        val denom = BigInteger.valueOf(StockQuantity.SCALE)
        val half = denom.divide(BigInteger.TWO)
        return if (num >= BigInteger.ZERO) {
            num.add(half).divide(denom).longValueExact()
        } else {
            num.subtract(half).divide(denom).longValueExact()
        }
    }

    /**
     * Calculates smart refill suggestion: max(0, targetStock - availableStock - alreadyOrderedPending).
     */
    fun suggestRefill(product: Product, openPurchaseOrders: List<PurchaseOrder>): RefillSuggestion {
        val pendingOrderedMilli = openPurchaseOrders
            .filter {
                val status = PurchaseStatus.safeParse(it.status)
                status == PurchaseStatus.PENDING || status == PurchaseStatus.PARTIALLY_RECEIVED
            }
            .flatMap { it.items }
            .filter { it.productId == product.id }
            .sumOf { (it.orderedQtyMilli - it.receivedQtyMilli).coerceAtLeast(0L) }

        val availableMilli = product.stockMilli.coerceAtLeast(0L)
        val rawGap = product.targetStockMilli - availableMilli - pendingOrderedMilli
        val suggested = rawGap.coerceAtLeast(0L)

        val explanation = buildString {
            append("Target ${StockQuantity.format(product.targetStockMilli, product.unit)}")
            append(" - On-hand ${StockQuantity.format(availableMilli, product.unit)}")
            if (pendingOrderedMilli > 0L) {
                append(" - On-order ${StockQuantity.format(pendingOrderedMilli, product.unit)}")
            }
            append(" = ${StockQuantity.format(suggested, product.unit)}")
        }

        return RefillSuggestion(
            product = product,
            pendingOrderedMilli = pendingOrderedMilli,
            suggestedQtyMilli = suggested,
            explanation = explanation
        )
    }

    /**
     * Applies a purchase receipt line cleanly: only [acceptedQtyMilli] increases sellable stock;
     * [damagedQtyMilli] and [rejectedQtyMilli] are tracked for audit without adding to sellable stock.
     */
    data class ReceiptOutcome(
        val updatedStockMilli: Long,
        val updatedAvgCostPaise: Long,
        val updatedItem: PurchaseOrderItem
    )

    fun applyReceiptLine(
        product: Product,
        poItem: PurchaseOrderItem,
        acceptedQtyMilli: Long,
        damagedQtyMilli: Long,
        rejectedQtyMilli: Long
    ): ReceiptOutcome {
        require(acceptedQtyMilli >= 0L && damagedQtyMilli >= 0L && rejectedQtyMilli >= 0L) {
            "Receipt quantities cannot be negative"
        }
        val newAvgCost = computeMovingWeightedAverageCostPaise(
            currentStockMilli = product.stockMilli,
            currentAvgCostPaise = product.avgCostPaise,
            acceptedReceiptMilli = acceptedQtyMilli,
            receiptUnitCostPaise = poItem.unitCostPaise
        )
        val updatedStock = product.stockMilli + acceptedQtyMilli
        val updatedItem = poItem.copy(
            receivedQtyMilli = poItem.receivedQtyMilli + acceptedQtyMilli,
            damagedQtyMilli = poItem.damagedQtyMilli + damagedQtyMilli,
            rejectedQtyMilli = poItem.rejectedQtyMilli + rejectedQtyMilli
        )
        return ReceiptOutcome(
            updatedStockMilli = updatedStock,
            updatedAvgCostPaise = newAvgCost,
            updatedItem = updatedItem
        )
    }
}

/**
 * Pure Sales Checkout & Profit/Loss Financial Engine.
 */
object SalesFinanceCalculator {

    data class SaleCalculation(
        val lineItems: List<SaleLineItem>,
        val subtotalPaise: Long,
        val discountPaise: Long,
        val taxablePaise: Long,
        val taxPaise: Long,
        val grandTotalPaise: Long,
        val cogsPaise: Long
    )

    fun calculateCart(
        cart: List<CartEntry>,
        orderDiscountPaise: Long = 0L,
        defaultTaxBps: Long = 0L
    ): SaleCalculation {
        require(orderDiscountPaise >= 0L) { "Order discount cannot be negative" }
        var subtotal = 0L
        var itemDiscounts = 0L
        var totalCogs = 0L

        val rawLines = cart.map { entry ->
            val grossLine = InventoryCostingEngine.computeValuePaise(entry.qtyMilli, entry.product.sellingPricePaise)
            val lineDisc = entry.lineDiscountPaise.coerceIn(0L, grossLine)
            val netLine = grossLine - lineDisc
            val taxRateBps = if (entry.product.taxRateBps > 0L) entry.product.taxRateBps else defaultTaxBps
            val lineCogs = InventoryCostingEngine.computeValuePaise(entry.qtyMilli, entry.product.avgCostPaise)
            subtotal += grossLine
            itemDiscounts += lineDisc
            totalCogs += lineCogs
            Triple(entry, netLine, taxRateBps) to lineCogs
        }

        val afterItemDiscount = (subtotal - itemDiscounts).coerceAtLeast(0L)
        val clampedOrderDisc = orderDiscountPaise.coerceIn(0L, afterItemDiscount)
        val totalDiscount = itemDiscounts + clampedOrderDisc
        val taxableTotal = (subtotal - totalDiscount).coerceAtLeast(0L)

        var totalTax = 0L
        val builtItems = rawLines.map { (triple, lineCogs) ->
            val (entry, netLine, taxBps) = triple
            val proportionalOrderDisc = if (afterItemDiscount > 0L && clampedOrderDisc > 0L) {
                BigInteger.valueOf(netLine)
                    .multiply(BigInteger.valueOf(clampedOrderDisc))
                    .divide(BigInteger.valueOf(afterItemDiscount))
                    .longValueExact()
            } else 0L
            val lineTaxable = (netLine - proportionalOrderDisc).coerceAtLeast(0L)
            val lineTax = if (taxBps > 0L) {
                BigInteger.valueOf(lineTaxable)
                    .multiply(BigInteger.valueOf(taxBps))
                    .add(BigInteger.valueOf(5_000L))
                    .divide(BigInteger.valueOf(10_000L))
                    .longValueExact()
            } else 0L
            totalTax += lineTax
            SaleLineItem(
                productId = entry.product.id,
                productName = entry.product.name,
                unit = entry.product.unit,
                qtyMilli = entry.qtyMilli,
                unitPricePaise = entry.product.sellingPricePaise,
                unitCostPaise = entry.product.avgCostPaise,
                discountPaise = entry.lineDiscountPaise.coerceIn(0L, InventoryCostingEngine.computeValuePaise(entry.qtyMilli, entry.product.sellingPricePaise)),
                taxRateBps = taxBps,
                taxPaise = lineTax,
                lineTotalPaise = lineTaxable + lineTax
            )
        }

        return SaleCalculation(
            lineItems = builtItems,
            subtotalPaise = subtotal,
            discountPaise = totalDiscount,
            taxablePaise = taxableTotal,
            taxPaise = totalTax,
            grandTotalPaise = taxableTotal + totalTax,
            cogsPaise = totalCogs
        )
    }

    fun determinePaymentStatus(grandTotalPaise: Long, paidNowPaise: Long, creditPaise: Long): SalePaymentStatus {
        return when {
            creditPaise <= 0L && paidNowPaise >= grandTotalPaise -> SalePaymentStatus.PAID
            paidNowPaise <= 0L && creditPaise > 0L -> SalePaymentStatus.CREDIT
            else -> SalePaymentStatus.PARTIAL
        }
    }

    /**
     * Truthful P&L and Cashflow Summary over a period:
     * - Tax collected is excluded from Net Sales and Profit.
     * - Customer credit sales are NOT cash collected.
     * - Supplier credit purchases are NOT cash paid.
     * - Gross Profit = Net Sales (ex-tax) - Net COGS.
     * - Estimated Net Profit = Gross Profit - Operating Expenses.
     */
    fun computeProfitLoss(
        sales: List<Sale>,
        customerTransactions: List<CustomerTransaction>,
        purchases: List<PurchaseOrder>,
        expenses: List<Expense>
    ): ProfitLossSummary {
        var grossSales = 0L
        var discounts = 0L
        var returns = 0L
        var taxCollected = 0L
        var netCogs = 0L
        var cashCol = 0L
        var upiCol = 0L
        var bankCol = 0L
        var otherCol = 0L
        var creditAdded = 0L

        sales.forEach { s ->
            grossSales += s.subtotalPaise
            discounts += s.discountPaise
            returns += s.returnedAmountPaise
            // Exclude returned proportion of tax conservatively
            val effectiveTax = if (s.grandTotalPaise > 0L && s.returnedAmountPaise > 0L) {
                val keptRatio = (s.grandTotalPaise - s.returnedAmountPaise).coerceAtLeast(0L)
                BigInteger.valueOf(s.taxPaise)
                    .multiply(BigInteger.valueOf(keptRatio))
                    .divide(BigInteger.valueOf(s.grandTotalPaise))
                    .longValueExact()
            } else s.taxPaise
            taxCollected += effectiveTax
            netCogs += (s.cogsPaise - s.returnedCogsPaise).coerceAtLeast(0L)
            cashCol += s.cashPaidPaise
            upiCol += s.upiPaidPaise
            bankCol += s.bankPaidPaise
            otherCol += s.otherPaidPaise
            creditAdded += s.creditAmountPaise
        }

        // Net Sales excludes tax collected
        val grossSalesExTax = sales.sumOf { it.taxablePaise }
        val returnsExTax = sales.sumOf { s ->
            if (s.grandTotalPaise > 0L && s.returnedAmountPaise > 0L) {
                BigInteger.valueOf(s.taxablePaise)
                    .multiply(BigInteger.valueOf(s.returnedAmountPaise))
                    .divide(BigInteger.valueOf(s.grandTotalPaise))
                    .longValueExact()
            } else 0L
        }
        val netSalesExTax = (grossSalesExTax - returnsExTax).coerceAtLeast(0L)
        val grossProfit = netSalesExTax - netCogs

        val paidExpenses = expenses.filter { it.paidStatus == "PAID" }.sumOf { it.amountPaise }
        val unpaidBills = expenses.filter { it.paidStatus == "UNPAID_BILL" }.sumOf { it.amountPaise }
        val totalExpenses = paidExpenses + unpaidBills
        val estimatedNetProfit = grossProfit - totalExpenses

        val khataPayments = customerTransactions
            .filter {
                val t = LedgerTxType.safeParse(it.type)
                t == LedgerTxType.PAYMENT_RECEIVED ||
                    t == LedgerTxType.PARTIAL_PAYMENT ||
                    t == LedgerTxType.FULL_SETTLEMENT ||
                    t == LedgerTxType.CUSTOMER_ADVANCE
            }
            .sumOf { it.amountPaise }

        val supplierPayments = purchases
            .filter { PurchaseStatus.safeParse(it.status) != PurchaseStatus.CANCELLED }
            .sumOf { it.paidPaise }

        return ProfitLossSummary(
            grossSalesPaise = grossSales,
            discountsPaise = discounts,
            returnsPaise = returns,
            netSalesExTaxPaise = netSalesExTax,
            taxCollectedPaise = taxCollected,
            cogsPaise = netCogs,
            grossProfitPaise = grossProfit,
            operatingExpensesPaidPaise = paidExpenses,
            unpaidBillsPaise = unpaidBills,
            totalOperatingExpensesPaise = totalExpenses,
            estimatedNetProfitPaise = estimatedNetProfit,
            cashCollectedPaise = cashCol,
            upiCollectedPaise = upiCol,
            bankCollectedPaise = bankCol,
            otherCollectedPaise = otherCol,
            creditSalesAddedPaise = creditAdded,
            khataPaymentsCollectedPaise = khataPayments,
            supplierPaymentsMadePaise = supplierPayments
        )
    }
}
