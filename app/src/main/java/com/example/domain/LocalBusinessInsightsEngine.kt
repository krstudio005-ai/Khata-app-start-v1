package com.example.domain

/**
 * 100% deterministic, on-device, zero-cost business insights engine.
 * Computes actionable shopkeeper observations strictly from already-loaded Firestore records
 * with zero runtime AI/API calls and ₹0 operating cost.
 */
enum class InsightCategory(val label: String) {
    ALL("All"),
    SALES("Sales"),
    COLLECTIONS("Udhaar & Cash"),
    INVENTORY("Stock & Refill"),
    MARGINS("Margins & Bills")
}

enum class InsightSeverity {
    POSITIVE,
    INFO,
    ATTENTION,
    URGENT
}

data class BusinessInsightCard(
    val id: String,
    val category: InsightCategory,
    val severity: InsightSeverity,
    val title: String,
    val summary: String,
    val actionHint: String
)

object LocalBusinessInsightsEngine {

    fun generateInsights(
        businessName: String,
        periodLabel: String,
        currentPl: ProfitLossSummary,
        previousPl: ProfitLossSummary?,
        customers: List<Customer>,
        products: List<Product>,
        refillSuggestions: List<RefillSuggestion>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<BusinessInsightCard> {
        val insights = mutableListOf<BusinessInsightCard>()
        val activeCustomers = customers.filter { !it.archived }
        val activeProducts = products.filter { !it.archived }

        // 1. Period-over-period Sales Comparison
        if (currentPl.netSalesExTaxPaise > 0L) {
            if (previousPl != null && previousPl.netSalesExTaxPaise > 0L) {
                val diff = currentPl.netSalesExTaxPaise - previousPl.netSalesExTaxPaise
                val pct = ((diff * 100L) / previousPl.netSalesExTaxPaise)
                val trend = if (diff >= 0L) "up ${pct}%" else "down ${-pct}%"
                insights.add(
                    BusinessInsightCard(
                        id = "sales_comparison",
                        category = InsightCategory.SALES,
                        severity = if (diff >= 0L) InsightSeverity.POSITIVE else InsightSeverity.ATTENTION,
                        title = "Net Sales $trend vs. Previous $periodLabel",
                        summary = "$businessName recorded ${CurrencyFormatter.formatInr(currentPl.netSalesExTaxPaise)} in net sales (ex-GST) compared to ${CurrencyFormatter.formatInr(previousPl.netSalesExTaxPaise)} in the prior period.",
                        actionHint = if (diff >= 0L) "Keep fast-moving stock replenished to sustain momentum."
                        else "Review top-selling items for stockouts and follow up with regular customers."
                    )
                )
            } else {
                insights.add(
                    BusinessInsightCard(
                        id = "sales_snapshot",
                        category = InsightCategory.SALES,
                        severity = InsightSeverity.INFO,
                        title = "Recorded Net Sales ($periodLabel)",
                        summary = "Net sales (excluding GST) stand at ${CurrencyFormatter.formatInr(currentPl.netSalesExTaxPaise)} with ${CurrencyFormatter.formatInr(currentPl.discountsPaise)} in discounts and ${CurrencyFormatter.formatInr(currentPl.returnsPaise)} in returns.",
                        actionHint = "Continue logging daily counter bills to unlock period-over-period comparisons."
                    )
                )
            }
        } else {
            insights.add(
                BusinessInsightCard(
                    id = "sales_empty",
                    category = InsightCategory.SALES,
                    severity = InsightSeverity.INFO,
                    title = "No Sales Recorded in $periodLabel",
                    summary = "Start billing cash, UPI, or credit sales in the Counter Sales tab to track margins and cashflow automatically.",
                    actionHint = "Add products and record your first sale."
                )
            )
        }

        // 2. Udhaar Collections & Overdue Priority
        val pendingDebtors = activeCustomers.filter { it.currentBalancePaise > 0L }
            .sortedByDescending { it.currentBalancePaise }
        val totalReceivable = pendingDebtors.sumOf { it.currentBalancePaise }
        val overdueDebtors = pendingDebtors.filter { it.dueDateEpochMs != null && it.dueDateEpochMs < nowEpochMs }

        if (overdueDebtors.isNotEmpty()) {
            val overdueSum = overdueDebtors.sumOf { it.currentBalancePaise }
            val topNames = overdueDebtors.take(3).joinToString(", ") {
                "${it.fullName} (${CurrencyFormatter.formatInr(it.currentBalancePaise)})"
            }
            insights.add(
                BusinessInsightCard(
                    id = "overdue_udhaar",
                    category = InsightCategory.COLLECTIONS,
                    severity = InsightSeverity.URGENT,
                    title = "${overdueDebtors.size} Overdue Udhaar Account(s) — ${CurrencyFormatter.formatInr(overdueSum)}",
                    summary = "Highest overdue dues: $topNames.",
                    actionHint = "Use the WhatsApp Reminder Queue in Comms to review and send manual follow-up drafts."
                )
            )
        } else if (totalReceivable > 0L) {
            val topDebtor = pendingDebtors.first()
            insights.add(
                BusinessInsightCard(
                    id = "pending_udhaar",
                    category = InsightCategory.COLLECTIONS,
                    severity = InsightSeverity.ATTENTION,
                    title = "Total Customer Udhaar: ${CurrencyFormatter.formatInr(totalReceivable)}",
                    summary = "${pendingDebtors.size} customer(s) have open balances. Largest balance: ${topDebtor.fullName} (${CurrencyFormatter.formatInr(topDebtor.currentBalancePaise)}).",
                    actionHint = "Set due dates on large Udhaar accounts so reminders stay timely."
                )
            )
        }

        // 3. Cashflow vs. Credit Mix
        val totalPeriodSales = currentPl.cashCollectedPaise + currentPl.upiCollectedPaise +
            currentPl.bankCollectedPaise + currentPl.otherCollectedPaise + currentPl.creditSalesAddedPaise
        if (totalPeriodSales > 0L && currentPl.creditSalesAddedPaise > 0L) {
            val creditSharePct = (currentPl.creditSalesAddedPaise * 100L) / totalPeriodSales
            if (creditSharePct >= 40L) {
                insights.add(
                    BusinessInsightCard(
                        id = "credit_share_high",
                        category = InsightCategory.COLLECTIONS,
                        severity = InsightSeverity.ATTENTION,
                        title = "$creditSharePct% of $periodLabel Sales Were on Credit",
                        summary = "${CurrencyFormatter.formatInr(currentPl.creditSalesAddedPaise)} added to Udhaar vs. ${CurrencyFormatter.formatInr(currentPl.totalCashInflowPaise)} total cash/UPI/bank inflow (including Khata payments).",
                        actionHint = "Prioritize collecting partial settlements before extending new credit limits."
                    )
                )
            }
        }

        // 4. Stockouts, Low-Stock & Expiring Items
        val outOfStock = activeProducts.filter { it.stockMilli <= 0L }
        val lowStock = activeProducts.filter { it.stockMilli > 0L && it.stockMilli <= it.minStockMilli }
        val thirtyDaysAhead = nowEpochMs + 30L * 24L * 60L * 60L * 1000L
        val expiringSoon = activeProducts.filter { it.expiryDateEpochMs != null && it.expiryDateEpochMs <= thirtyDaysAhead }

        if (outOfStock.isNotEmpty() || lowStock.isNotEmpty()) {
            val topRefills = refillSuggestions.take(3).joinToString(", ") {
                "${it.product.name} (+${StockQuantity.format(it.suggestedQtyMilli, it.product.unit)})"
            }.ifBlank { (outOfStock + lowStock).take(3).joinToString(", ") { it.name } }
            insights.add(
                BusinessInsightCard(
                    id = "stock_refill_alert",
                    category = InsightCategory.INVENTORY,
                    severity = if (outOfStock.isNotEmpty()) InsightSeverity.URGENT else InsightSeverity.ATTENTION,
                    title = "${outOfStock.size} Out of Stock, ${lowStock.size} Low Stock",
                    summary = "Priority refills (accounting for pending POs): $topRefills.",
                    actionHint = "Open the Smart Refill Planner to draft a supplier Purchase Order."
                )
            )
        } else if (activeProducts.isNotEmpty()) {
            insights.add(
                BusinessInsightCard(
                    id = "stock_healthy",
                    category = InsightCategory.INVENTORY,
                    severity = InsightSeverity.POSITIVE,
                    title = "Inventory Levels Healthy",
                    summary = "All ${activeProducts.size} active product(s) are above minimum stock thresholds.",
                    actionHint = "Check stock valuation periodically after receiving new supplier batches."
                )
            )
        }

        if (expiringSoon.isNotEmpty()) {
            val expList = expiringSoon.take(3).joinToString(", ") { it.name }
            insights.add(
                BusinessInsightCard(
                    id = "expiring_soon",
                    category = InsightCategory.INVENTORY,
                    severity = InsightSeverity.ATTENTION,
                    title = "${expiringSoon.size} Item(s) Expiring Within 30 Days",
                    summary = "Review shelf dates for: $expList.",
                    actionHint = "Consider front-shelf placement or modest counter discounts before expiry."
                )
            )
        }

        // 5. Gross Margin & Unpaid Operating Bills
        if (currentPl.netSalesExTaxPaise > 0L) {
            val grossMarginPct = (currentPl.grossProfitPaise * 100L) / currentPl.netSalesExTaxPaise
            insights.add(
                BusinessInsightCard(
                    id = "gross_margin",
                    category = InsightCategory.MARGINS,
                    severity = if (grossMarginPct >= 15L) InsightSeverity.POSITIVE else InsightSeverity.ATTENTION,
                    title = "Gross Margin: $grossMarginPct% (${CurrencyFormatter.formatInr(currentPl.grossProfitPaise)})",
                    summary = "Estimated net profit after ${CurrencyFormatter.formatInr(currentPl.totalOperatingExpensesPaise)} operating expenses is ${CurrencyFormatter.formatInr(currentPl.estimatedNetProfitPaise)}.",
                    actionHint = if (currentPl.taxCollectedPaise > 0L) {
                        "Set aside ${CurrencyFormatter.formatInr(currentPl.taxCollectedPaise)} collected GST separately from shop profit."
                    } else {
                        "Keep recording purchase receipts at exact batch cost so MWAC margins stay accurate."
                    }
                )
            )
        }

        if (currentPl.unpaidBillsPaise > 0L) {
            insights.add(
                BusinessInsightCard(
                    id = "unpaid_bills",
                    category = InsightCategory.MARGINS,
                    severity = InsightSeverity.ATTENTION,
                    title = "Unpaid Expense Bills: ${CurrencyFormatter.formatInr(currentPl.unpaidBillsPaise)}",
                    summary = "You have unpaid shop bills already factored into estimated net profit.",
                    actionHint = "Mark bills paid in Expenses once settled so cash balances stay reconciled."
                )
            )
        }

        return insights
    }
}
