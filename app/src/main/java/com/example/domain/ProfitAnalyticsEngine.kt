package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class ProfitPeriod(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    PREVIOUS_MONTH("Last Month"),
    CUSTOM("Custom Range")
}

enum class HeatmapViewMode(val label: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
    YEARLY("Yearly")
}

data class DateWindow(
    val startMs: Long,
    val endMsExclusive: Long,
    val label: String
)

/**
 * Keeps Calculated Profit strictly separate from Manually Recorded Profit so the app never
 * silently combines, fabricates, or double-counts profit figures.
 */
data class ProfitBreakdown(
    val periodLabel: String,
    val salesCount: Int,
    val expenseCount: Int,
    val grossSalesPaise: Long,
    val netSalesExTaxPaise: Long,
    val cogsPaise: Long,
    val returnsPaise: Long,
    val expensesPaise: Long,
    val calculatedNetProfitPaise: Long,
    val isCalculatedIncomplete: Boolean,
    val incompleteReason: String?,
    val manualProfitPaise: Long,
    val manualEntryCount: Int
) {
    val hasCalculatedActivity: Boolean get() = salesCount > 0 || expenseCount > 0
    val hasManualActivity: Boolean get() = manualEntryCount > 0
    val hasAnyActivity: Boolean get() = hasCalculatedActivity || hasManualActivity

    /**
     * Primary display figure for dashboard tiles:
     * - If calculated sales/expense data exists and no manual entry exists -> Calculated Profit
     * - If only manual profit entries exist -> Manual Profit (clearly labeled "Manual")
     * - If both exist -> Calculated Profit is shown as primary and Manual Profit is shown as a distinct companion line (never silently double-counted)
     */
    val primaryDisplayPaise: Long
        get() = when {
            hasCalculatedActivity -> calculatedNetProfitPaise
            hasManualActivity -> manualProfitPaise
            else -> 0L
        }

    val primarySourceLabel: String
        get() = when {
            hasCalculatedActivity && hasManualActivity -> "Calculated (Manual kept separate)"
            hasCalculatedActivity && isCalculatedIncomplete -> "Calculated (Partial cost/sales)"
            hasCalculatedActivity -> "Calculated"
            hasManualActivity -> "Manual Record"
            else -> "No activity"
        }
}

data class ProfitHistoryRow(
    val key: String,
    val label: String,
    val startMs: Long,
    val breakdown: ProfitBreakdown
)

data class HeatmapDayCell(
    val dateKey: String,
    val displayNumber: String,
    val fullLabel: String,
    val epochMs: Long,
    val calculatedProfitPaise: Long,
    val manualProfitPaise: Long,
    val salesPaise: Long,
    val expensesPaise: Long,
    val salesCount: Int,
    val expenseCount: Int,
    val manualCount: Int,
    val intensityLevel: Int // -3..-1 loss, 0 neutral/no activity, 1..4 positive profit
) {
    val hasActivity: Boolean get() = salesCount > 0 || expenseCount > 0 || manualCount > 0
    val headlineProfitPaise: Long
        get() = when {
            salesCount > 0 || expenseCount > 0 -> calculatedProfitPaise
            manualCount > 0 -> manualProfitPaise
            else -> 0L
        }
}

object ProfitAnalyticsEngine {

    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    fun formatDateKey(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = timeZone
        return sdf.format(Date(epochMs))
    }

    fun startOfDayMs(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = epochMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun windowFor(
        period: ProfitPeriod,
        nowMs: Long = System.currentTimeMillis(),
        customStartMs: Long? = null,
        customEndMs: Long? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): DateWindow {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = startOfDayMs(nowMs, timeZone)
        return when (period) {
            ProfitPeriod.TODAY -> {
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, 1)
                DateWindow(start, cal.timeInMillis, "Today")
            }
            ProfitPeriod.YESTERDAY -> {
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, -1)
                DateWindow(cal.timeInMillis, end, "Yesterday")
            }
            ProfitPeriod.THIS_WEEK -> {
                val tomorrow = cal.timeInMillis + ONE_DAY_MS
                cal.firstDayOfWeek = Calendar.MONDAY
                cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                if (cal.timeInMillis > startOfDayMs(nowMs, timeZone)) {
                    cal.add(Calendar.DAY_OF_MONTH, -7)
                }
                DateWindow(cal.timeInMillis, tomorrow, "This Week")
            }
            ProfitPeriod.THIS_MONTH -> {
                val tomorrow = cal.timeInMillis + ONE_DAY_MS
                cal.set(Calendar.DAY_OF_MONTH, 1)
                DateWindow(cal.timeInMillis, tomorrow, "This Month")
            }
            ProfitPeriod.PREVIOUS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val end = cal.timeInMillis
                cal.add(Calendar.MONTH, -1)
                DateWindow(cal.timeInMillis, end, "Last Month")
            }
            ProfitPeriod.CUSTOM -> {
                val s = startOfDayMs(customStartMs ?: (nowMs - 29L * ONE_DAY_MS), timeZone)
                val e = startOfDayMs(customEndMs ?: nowMs, timeZone) + ONE_DAY_MS
                DateWindow(minOf(s, e - ONE_DAY_MS), maxOf(e, s + ONE_DAY_MS), "Custom Range")
            }
        }
    }

    fun computeBreakdown(
        window: DateWindow,
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>
    ): ProfitBreakdown {
        val periodSales = sales.filter { it.saleDateEpochMs in window.startMs until window.endMsExclusive }
        val periodExpenses = expenses.filter { it.expenseDateEpochMs in window.startMs until window.endMsExclusive }
        val periodManual = manualProfits.filter { it.dateEpochMs in window.startMs until window.endMsExclusive }

        var grossSales = 0L
        var netSalesExTax = 0L
        var totalCogs = 0L
        var totalReturns = 0L
        var missingCostLines = 0

        periodSales.forEach { s ->
            grossSales += s.grandTotalPaise
            totalReturns += s.returnedAmountPaise
            val netSaleTotal = (s.grandTotalPaise - s.returnedAmountPaise).coerceAtLeast(0L)
            val effectiveTax = if (s.paymentStatus == SalePaymentStatus.RETURNED.name) 0L else s.taxPaise
            netSalesExTax += (netSaleTotal - effectiveTax).coerceAtLeast(0L)
            totalCogs += (s.cogsPaise - s.returnedCogsPaise).coerceAtLeast(0L)
            if (s.paymentStatus != SalePaymentStatus.RETURNED.name &&
                s.items.any { it.unitPricePaise > 0L && it.unitCostPaise <= 0L }
            ) {
                missingCostLines++
            }
        }

        val totalExpenses = periodExpenses.sumOf { it.amountPaise }
        val calculatedNet = (netSalesExTax - totalCogs) - totalExpenses
        val manualSum = periodManual.sumOf { it.amountPaise }

        val incompleteReason = when {
            periodSales.isEmpty() && periodExpenses.isNotEmpty() ->
                "Expenses recorded without sales in this period"
            missingCostLines > 0 ->
                "Purchase cost missing on $missingCostLines sale(s); calculated profit is partial"
            else -> null
        }

        return ProfitBreakdown(
            periodLabel = window.label,
            salesCount = periodSales.size,
            expenseCount = periodExpenses.size,
            grossSalesPaise = grossSales,
            netSalesExTaxPaise = netSalesExTax,
            cogsPaise = totalCogs,
            returnsPaise = totalReturns,
            expensesPaise = totalExpenses,
            calculatedNetProfitPaise = calculatedNet,
            isCalculatedIncomplete = incompleteReason != null,
            incompleteReason = incompleteReason,
            manualProfitPaise = manualSum,
            manualEntryCount = periodManual.size
        )
    }

    fun buildDailyHistory(
        daysCount: Int,
        nowMs: Long = System.currentTimeMillis(),
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ProfitHistoryRow> {
        val labelFmt = SimpleDateFormat("dd MMM", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startOfDayMs(nowMs, timeZone) }
        val rows = mutableListOf<ProfitHistoryRow>()
        for (i in 0 until daysCount) {
            val start = cal.timeInMillis
            val nextCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            val end = nextCal.timeInMillis
            val label = labelFmt.format(Date(start))
            val bd = computeBreakdown(DateWindow(start, end, label), sales, expenses, manualProfits)
            rows.add(ProfitHistoryRow(formatDateKey(start, timeZone), label, start, bd))
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return rows
    }

    fun buildMonthlyHistory(
        monthsCount: Int,
        nowMs: Long = System.currentTimeMillis(),
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ProfitHistoryRow> {
        val labelFmt = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { this.timeZone = timeZone }
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfDayMs(nowMs, timeZone)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val rows = mutableListOf<ProfitHistoryRow>()
        for (i in 0 until monthsCount) {
            val start = cal.timeInMillis
            val nextCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val end = nextCal.timeInMillis
            val label = labelFmt.format(Date(start))
            val bd = computeBreakdown(DateWindow(start, end, label), sales, expenses, manualProfits)
            rows.add(ProfitHistoryRow(keyFmt.format(Date(start)), label, start, bd))
            cal.add(Calendar.MONTH, -1)
        }
        return rows
    }

    fun buildMonthlyHeatmap(
        year: Int,
        monthZeroBased: Int,
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<HeatmapDayCell> {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val fullFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.ENGLISH).apply { this.timeZone = timeZone }

        val raw = mutableListOf<HeatmapDayCell>()
        for (day in 1..daysInMonth) {
            val start = cal.timeInMillis
            val next = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
            val bd = computeBreakdown(DateWindow(start, next, fullFmt.format(Date(start))), sales, expenses, manualProfits)
            raw.add(
                HeatmapDayCell(
                    dateKey = formatDateKey(start, timeZone),
                    displayNumber = day.toString(),
                    fullLabel = fullFmt.format(Date(start)),
                    epochMs = start,
                    calculatedProfitPaise = bd.calculatedNetProfitPaise,
                    manualProfitPaise = bd.manualProfitPaise,
                    salesPaise = bd.grossSalesPaise,
                    expensesPaise = bd.expensesPaise,
                    salesCount = bd.salesCount,
                    expenseCount = bd.expenseCount,
                    manualCount = bd.manualEntryCount,
                    intensityLevel = 0
                )
            )
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return applyIntensityLevels(raw)
    }

    fun buildWeeklyHeatmap(
        weekAnchorEpochMs: Long,
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<HeatmapDayCell> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfDayMs(weekAnchorEpochMs, timeZone)
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            if (timeInMillis > startOfDayMs(weekAnchorEpochMs, timeZone)) {
                add(Calendar.DAY_OF_MONTH, -7)
            }
        }
        val dayShortFmt = SimpleDateFormat("EEE", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val fullFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val raw = mutableListOf<HeatmapDayCell>()
        for (i in 0 until 7) {
            val start = cal.timeInMillis
            val next = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
            val bd = computeBreakdown(DateWindow(start, next, fullFmt.format(Date(start))), sales, expenses, manualProfits)
            raw.add(
                HeatmapDayCell(
                    dateKey = formatDateKey(start, timeZone),
                    displayNumber = "${dayShortFmt.format(Date(start))} ${cal.get(Calendar.DAY_OF_MONTH)}",
                    fullLabel = fullFmt.format(Date(start)),
                    epochMs = start,
                    calculatedProfitPaise = bd.calculatedNetProfitPaise,
                    manualProfitPaise = bd.manualProfitPaise,
                    salesPaise = bd.grossSalesPaise,
                    expensesPaise = bd.expensesPaise,
                    salesCount = bd.salesCount,
                    expenseCount = bd.expenseCount,
                    manualCount = bd.manualEntryCount,
                    intensityLevel = 0
                )
            )
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return applyIntensityLevels(raw)
    }

    fun buildYearlyHeatmap(
        year: Int,
        sales: List<Sale>,
        expenses: List<Expense>,
        manualProfits: List<ManualProfitEntry>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<HeatmapDayCell> {
        val shortFmt = SimpleDateFormat("MMM", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val fullFmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).apply { this.timeZone = timeZone }
        val raw = mutableListOf<HeatmapDayCell>()
        for (m in 0..11) {
            val cal = Calendar.getInstance(timeZone).apply {
                clear()
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, m)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val start = cal.timeInMillis
            val next = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
            val bd = computeBreakdown(DateWindow(start, next, fullFmt.format(Date(start))), sales, expenses, manualProfits)
            raw.add(
                HeatmapDayCell(
                    dateKey = "$year-${(m + 1).toString().padStart(2, '0')}",
                    displayNumber = shortFmt.format(Date(start)),
                    fullLabel = fullFmt.format(Date(start)),
                    epochMs = start,
                    calculatedProfitPaise = bd.calculatedNetProfitPaise,
                    manualProfitPaise = bd.manualProfitPaise,
                    salesPaise = bd.grossSalesPaise,
                    expensesPaise = bd.expensesPaise,
                    salesCount = bd.salesCount,
                    expenseCount = bd.expenseCount,
                    manualCount = bd.manualEntryCount,
                    intensityLevel = 0
                )
            )
        }
        return applyIntensityLevels(raw)
    }

    private fun applyIntensityLevels(cells: List<HeatmapDayCell>): List<HeatmapDayCell> {
        val maxPos = cells.filter { it.hasActivity && it.headlineProfitPaise > 0L }
            .maxOfOrNull { it.headlineProfitPaise } ?: 0L
        val maxNeg = cells.filter { it.hasActivity && it.headlineProfitPaise < 0L }
            .maxOfOrNull { abs(it.headlineProfitPaise) } ?: 0L

        return cells.map { cell ->
            val level = when {
                !cell.hasActivity || cell.headlineProfitPaise == 0L -> 0
                cell.headlineProfitPaise > 0L -> {
                    val ratio = if (maxPos > 0L) cell.headlineProfitPaise.toDouble() / maxPos.toDouble() else 1.0
                    when {
                        ratio <= 0.25 -> 1
                        ratio <= 0.55 -> 2
                        ratio <= 0.80 -> 3
                        else -> 4
                    }
                }
                else -> {
                    val ratio = if (maxNeg > 0L) abs(cell.headlineProfitPaise).toDouble() / maxNeg.toDouble() else 1.0
                    when {
                        ratio <= 0.35 -> -1
                        ratio <= 0.75 -> -2
                        else -> -3
                    }
                }
            }
            cell.copy(intensityLevel = level)
        }
    }
}

/**
 * Pure recurring expense scheduler.
 * Generates deterministic occurrence IDs so recurring bills are never duplicated.
 */
object RecurringExpenseEngine {

    data class DueOccurrence(
        val deterministicId: String,
        val parentExpense: Expense,
        val occurrenceEpochMs: Long,
        val nextDueAfterThisMs: Long
    )

    fun advanceDate(
        fromEpochMs: Long,
        recurrenceType: ExpenseRecurrenceType,
        customIntervalDays: Long?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = fromEpochMs }
        when (recurrenceType) {
            ExpenseRecurrenceType.DAILY -> cal.add(Calendar.DAY_OF_MONTH, 1)
            ExpenseRecurrenceType.WEEKLY -> cal.add(Calendar.DAY_OF_MONTH, 7)
            ExpenseRecurrenceType.MONTHLY -> cal.add(Calendar.MONTH, 1)
            ExpenseRecurrenceType.YEARLY -> cal.add(Calendar.YEAR, 1)
            ExpenseRecurrenceType.CUSTOM -> cal.add(Calendar.DAY_OF_MONTH, (customIntervalDays ?: 30L).coerceAtLeast(1L).toInt())
            ExpenseRecurrenceType.ONE_TIME -> Unit
        }
        return cal.timeInMillis
    }

    fun computeDueOccurrences(
        existingExpenses: List<Expense>,
        nowMs: Long = System.currentTimeMillis(),
        maxPerSeries: Int = 6,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DueOccurrence> {
        val existingIds = existingExpenses.map { it.id }.toSet()
        val result = mutableListOf<DueOccurrence>()

        existingExpenses
            .filter {
                it.recurrenceActive &&
                    it.parentRecurrenceId == null &&
                    ExpenseRecurrenceType.safeParse(it.recurrenceType) != ExpenseRecurrenceType.ONE_TIME
            }
            .forEach { template ->
                val rType = ExpenseRecurrenceType.safeParse(template.recurrenceType)
                var cursor = template.nextDueDateEpochMs
                    ?: advanceDate(template.recurrenceStartEpochMs ?: template.expenseDateEpochMs, rType, template.recurrenceIntervalDays, timeZone)
                val endCap = template.recurrenceEndEpochMs
                var generated = 0
                while (cursor <= nowMs && generated < maxPerSeries) {
                    if (endCap != null && cursor > endCap) break
                    val dateKey = ProfitAnalyticsEngine.formatDateKey(cursor, timeZone).replace("-", "")
                    val detId = "rec_${template.id.take(16)}_$dateKey"
                    val nextCursor = advanceDate(cursor, rType, template.recurrenceIntervalDays, timeZone)
                    if (detId !in existingIds) {
                        result.add(
                            DueOccurrence(
                                deterministicId = detId,
                                parentExpense = template,
                                occurrenceEpochMs = cursor,
                                nextDueAfterThisMs = nextCursor
                            )
                        )
                    }
                    cursor = nextCursor
                    generated++
                }
            }
        return result
    }
}

object CustomerFormValidator {
    data class ValidationResult(
        val valid: Boolean,
        val errorMessage: String? = null
    )

    /**
     * Requirement: Full name is required AND at least ONE of mobile, WhatsApp, or address must be provided.
     */
    fun validate(
        fullName: String,
        mobile: String?,
        whatsappNumber: String?,
        address: String?
    ): ValidationResult {
        if (fullName.trim().isEmpty()) {
            return ValidationResult(false, "Full name is required.")
        }
        val hasContactOrAddress = !mobile.isNullOrBlank() ||
            !whatsappNumber.isNullOrBlank() ||
            !address.isNullOrBlank()
        if (!hasContactOrAddress) {
            return ValidationResult(false, "Enter at least one of Mobile, WhatsApp, or Address.")
        }
        return ValidationResult(true)
    }
}

object RestockMatchingEngine {
    fun normalizeName(name: String): String =
        name.trim().lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ")

    fun findMatchingProduct(itemName: String, products: List<Product>): Product? {
        val target = normalizeName(itemName)
        if (target.isEmpty()) return null
        return products.firstOrNull { !it.archived && normalizeName(it.name) == target }
    }

    /**
     * Automatic low-stock detection ONLY when quantity info is tracked and threshold > 0.
     * Excludes expired/damaged/unavailable stock from healthy available count.
     */
    fun isLowStock(product: Product, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (product.archived || product.isExpiredAt(nowMs)) return false
        if (!product.quantityTracked) return false
        return product.minStockMilli > 0L && product.stockMilli > 0L && product.stockMilli <= product.minStockMilli
    }

    fun isOutOfStock(product: Product, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (product.archived) return false
        if (product.isExpiredAt(nowMs)) return true
        if (product.stockStatus.equals("UNAVAILABLE", ignoreCase = true)) return true
        return product.quantityTracked && product.stockMilli <= 0L
    }

    fun isExpiringSoon(product: Product, nowMs: Long = System.currentTimeMillis(), windowDays: Long = 30L): Boolean {
        if (product.archived) return false
        val exp = product.expiryDateEpochMs ?: return false
        val windowMs = windowDays * 24L * 60L * 60L * 1000L
        return exp <= (nowMs + windowMs)
    }
}

object ProductCsvEngine {
    data class CsvProductRow(
        val name: String,
        val category: String?,
        val brand: String?,
        val unit: String,
        val purchaseCostPaise: Long,
        val sellingPricePaise: Long,
        val openingStockMilli: Long,
        val minStockMilli: Long,
        val barcode: String?,
        val sku: String?
    )

    data class CsvImportResult(
        val rows: List<CsvProductRow>,
        val skippedRows: Int,
        val errors: List<String>
    )

    fun generateTemplateCsv(): String = buildString {
        appendLine("Name,Category,Brand,Unit,PurchaseCostINR,SellingPriceINR,StockQty,MinStockAlert,Barcode,SKU")
        appendLine("Aashirvaad Atta 5kg,Groceries,ITC,bag,210,245,15,5,8901725121112,ATTA-5KG")
        appendLine("Tata Salt 1kg,Groceries,Tata,pkt,24,28,30,10,8904043901015,SALT-1KG")
        appendLine("Fortune Sunflower Oil 1L,Edible Oil,Fortune,ltr,132,148,12,4,,OIL-1L")
    }

    fun exportProductsToCsv(products: List<Product>): String = buildString {
        appendLine("Name,Category,Brand,Unit,PurchaseCostINR,SellingPriceINR,StockQty,MinStockAlert,Barcode,SKU")
        products.filter { !it.archived }.forEach { p ->
            appendLine(
                listOf(
                    escape(p.name),
                    escape(p.category ?: ""),
                    escape(p.brand ?: ""),
                    escape(p.unit),
                    (p.purchaseCostPaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString(),
                    (p.sellingPricePaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString(),
                    StockQuantity.formatQty(p.stockMilli),
                    StockQuantity.formatQty(p.minStockMilli),
                    escape(p.barcode ?: ""),
                    escape(p.sku ?: "")
                ).joinToString(",")
            )
        }
    }

    fun parseCsv(rawCsv: String): CsvImportResult {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return CsvImportResult(emptyList(), 0, listOf("CSV file is empty"))
        val startIndex = if (lines.first().lowercase(Locale.ENGLISH).startsWith("name,")) 1 else 0
        val rows = mutableListOf<CsvProductRow>()
        val errors = mutableListOf<String>()
        var skipped = 0

        for (i in startIndex until lines.size) {
            val cols = parseCsvLine(lines[i])
            val name = cols.getOrNull(0)?.trim().orEmpty()
            if (name.isEmpty()) {
                skipped++
                errors.add("Row ${i + 1}: Missing product name")
                continue
            }
            val category = cols.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val brand = cols.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
            val unit = cols.getOrNull(3)?.trim()?.ifBlank { "pcs" } ?: "pcs"
            val costPaise = CurrencyFormatter.parseRupeesToPaise(cols.getOrNull(4).orEmpty())?.coerceAtLeast(0L) ?: 0L
            val sellPaise = CurrencyFormatter.parseRupeesToPaise(cols.getOrNull(5).orEmpty())?.coerceAtLeast(0L) ?: 0L
            val stockMilli = StockQuantity.parseToMilli(cols.getOrNull(6).orEmpty())?.coerceAtLeast(0L) ?: 0L
            val minMilli = StockQuantity.parseToMilli(cols.getOrNull(7).orEmpty())?.coerceAtLeast(0L) ?: 0L
            val barcode = cols.getOrNull(8)?.trim()?.takeIf { it.isNotEmpty() }
            val sku = cols.getOrNull(9)?.trim()?.takeIf { it.isNotEmpty() }
            rows.add(
                CsvProductRow(
                    name = name,
                    category = category,
                    brand = brand,
                    unit = unit,
                    purchaseCostPaise = costPaise,
                    sellingPricePaise = sellPaise,
                    openingStockMilli = stockMilli,
                    minStockMilli = minMilli,
                    barcode = barcode,
                    sku = sku
                )
            )
        }
        return CsvImportResult(rows, skipped, errors)
    }

    private fun escape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) "\"$clean\"" else clean
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var idx = 0
        while (idx < line.length) {
            val ch = line[idx]
            when {
                ch == '"' && inQuotes && idx + 1 < line.length && line[idx + 1] == '"' -> {
                    cur.append('"')
                    idx++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            idx++
        }
        out.add(cur.toString())
        return out
    }
}
