package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.Business
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.InventoryMovement
import com.example.domain.LedgerTxType
import com.example.domain.Product
import com.example.domain.PurchaseOrder
import com.example.domain.RestockItem
import com.example.domain.RestockStatus
import com.example.domain.StockQuantity
import com.example.domain.UdhaarCycleEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StatementExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    PDF("PDF", "pdf", "application/pdf"),
    MARKDOWN("Markdown (.md)", "md", "text/markdown"),
    PLAIN_TEXT("Plain Text (.txt)", "txt", "text/plain"),
    CSV("CSV (.csv)", "csv", "text/csv"),
    JSON("JSON (.json)", "json", "application/json")
}

enum class StockReportKind(val label: String) {
    COMPLETE_CATALOG("Complete Product Catalogue"),
    CURRENT_STOCK("Current Stock Snapshot"),
    LOW_STOCK("Low Stock Report"),
    OUT_OF_STOCK("Out-of-Stock Report"),
    EXPIRING_STOCK("Expiring Stock Report"),
    STOCK_MOVEMENTS("Stock Movements Audit")
}

sealed interface StatementScope {
    data object CurrentOpenCycle : StatementScope
    data class HistoricalCycle(val cycleNumber: Int) : StatementScope
    data object CompleteLifetime : StatementScope
    data class CustomDateRange(val startEpochMs: Long, val endEpochMs: Long) : StatementScope
}

/**
 * 100% Local, ₹0 Export Engine for Customer Udhaar Statements, Out-of-Stock / To-Buy Checklists,
 * Purchase History Reports, and Stock Reports.
 * Generates real PDFs via Android PdfDocument + Markdown + Plain Text + CSV + JSON.
 */
object StatementAndReportExporter {

    private val dateKeyFmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    private val timeFmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
    private val fullStampFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    private val fileStampFmt = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeFileName(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "export" }
    }

    private fun csvEscape(value: String?): String {
        val v = value.orEmpty()
        return if (v.contains(',') || v.contains('"') || v.contains('\n')) {
            "\"${v.replace("\"", "\"\"")}\""
        } else v
    }

    private data class ResolvedStatementData(
        val scopeLabel: String,
        val openingBalancePaise: Long,
        val totalUdhaarPaise: Long,
        val totalPaidPaise: Long,
        val closingOutstandingPaise: Long,
        val advancePaise: Long,
        val transactions: List<CustomerTransaction>
    )

    private fun resolveStatementData(
        customer: Customer,
        allTransactions: List<CustomerTransaction>,
        cycleReport: UdhaarCycleEngine.CustomerCycleReport,
        scope: StatementScope
    ): ResolvedStatementData {
        val sortedAll = allTransactions
            .filter { it.type != LedgerTxType.REVERSAL.name }
            .sortedBy { it.transactionDateEpochMs }

        return when (scope) {
            is StatementScope.CurrentOpenCycle -> {
                val active = cycleReport.currentCycle
                ResolvedStatementData(
                    scopeLabel = "Cycle ${active.cycleNumber} (${if (active.isSettled) "Settled" else "Current Open Cycle"})",
                    openingBalancePaise = active.openingCarryPaise,
                    totalUdhaarPaise = active.totalUdhaarPaise,
                    totalPaidPaise = active.totalPaidPaise,
                    closingOutstandingPaise = active.outstandingPaise,
                    advancePaise = cycleReport.customerAdvancePaise,
                    transactions = active.transactions.sortedBy { it.transactionDateEpochMs }
                )
            }

            is StatementScope.HistoricalCycle -> {
                val found = cycleReport.cycles.firstOrNull { it.cycleNumber == scope.cycleNumber }
                if (found != null) {
                    val statusText = if (found.isSettled) "Settled" else "Open"
                    ResolvedStatementData(
                        scopeLabel = "Cycle ${found.cycleNumber} ($statusText)",
                        openingBalancePaise = found.openingCarryPaise,
                        totalUdhaarPaise = found.totalUdhaarPaise,
                        totalPaidPaise = found.totalPaidPaise,
                        closingOutstandingPaise = found.outstandingPaise,
                        advancePaise = found.advanceBalancePaise,
                        transactions = found.transactions.sortedBy { it.transactionDateEpochMs }
                    )
                } else {
                    ResolvedStatementData(
                        scopeLabel = "Cycle ${scope.cycleNumber}",
                        openingBalancePaise = 0L,
                        totalUdhaarPaise = 0L,
                        totalPaidPaise = 0L,
                        closingOutstandingPaise = 0L,
                        advancePaise = 0L,
                        transactions = emptyList()
                    )
                }
            }

            is StatementScope.CompleteLifetime -> {
                ResolvedStatementData(
                    scopeLabel = "Complete Lifetime Ledger",
                    openingBalancePaise = customer.openingBalancePaise.coerceAtLeast(0L),
                    totalUdhaarPaise = cycleReport.lifetimeUdhaarPaise,
                    totalPaidPaise = cycleReport.lifetimePaidPaise,
                    closingOutstandingPaise = cycleReport.totalOutstandingPaise,
                    advancePaise = cycleReport.customerAdvancePaise,
                    transactions = sortedAll
                )
            }

            is StatementScope.CustomDateRange -> {
                val filtered = sortedAll.filter { it.transactionDateEpochMs in scope.startEpochMs..scope.endEpochMs }
                val udhaar = filtered.filter { it.signedDeltaPaise > 0L }.sumOf { it.signedDeltaPaise }
                val paid = filtered.filter { it.signedDeltaPaise < 0L }.sumOf { -it.signedDeltaPaise }
                val priorDelta = sortedAll.filter { it.transactionDateEpochMs < scope.startEpochMs }.sumOf { it.signedDeltaPaise }
                val open = (customer.openingBalancePaise + priorDelta).coerceAtLeast(0L)
                val close = (open + udhaar - paid).coerceAtLeast(0L)
                ResolvedStatementData(
                    scopeLabel = "${dateKeyFmt.format(Date(scope.startEpochMs))} to ${dateKeyFmt.format(Date(scope.endEpochMs))}",
                    openingBalancePaise = open,
                    totalUdhaarPaise = udhaar,
                    totalPaidPaise = paid,
                    closingOutstandingPaise = close,
                    advancePaise = if (open + udhaar - paid < 0L) -(open + udhaar - paid) else 0L,
                    transactions = filtered
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. CUSTOMER UDHAAR STATEMENT (PDF, Markdown, Plain Text, CSV, JSON)
    // -------------------------------------------------------------------------

    fun buildCustomerStatementText(
        business: Business,
        customer: Customer,
        transactions: List<CustomerTransaction>,
        cycleReport: UdhaarCycleEngine.CustomerCycleReport,
        scope: StatementScope,
        includeContactDetails: Boolean,
        format: StatementExportFormat
    ): String {
        val resolved = resolveStatementData(customer, transactions, cycleReport, scope)
        val generatedAt = fullStampFmt.format(Date())
        val shopContact = if (includeContactDetails) {
            listOfNotNull(business.phone, business.fullAddressSummary().takeIf { it.isNotBlank() }).joinToString(" | ").takeIf { it.isNotBlank() }
        } else null
        val customerContact = if (includeContactDetails) {
            listOfNotNull(customer.mobile ?: customer.whatsappNumber, customer.address).joinToString(" | ").takeIf { it.isNotBlank() }
        } else null

        return when (format) {
            StatementExportFormat.JSON -> {
                val root = JSONObject().apply {
                    put("generatedAt", generatedAt)
                    put("shopName", business.businessName)
                    put("shopContact", shopContact ?: JSONObject.NULL)
                    put("customerName", customer.fullName)
                    put("customerContact", customerContact ?: JSONObject.NULL)
                    put("scopeLabel", resolved.scopeLabel)
                    put("openingBalancePaise", resolved.openingBalancePaise)
                    put("totalUdhaarPaise", resolved.totalUdhaarPaise)
                    put("totalPaidPaise", resolved.totalPaidPaise)
                    put("closingOutstandingPaise", resolved.closingOutstandingPaise)
                    put("advancePaise", resolved.advancePaise)
                    val txArr = JSONArray()
                    resolved.transactions.forEach { tx ->
                        val txObj = JSONObject().apply {
                            put("id", tx.id)
                            put("date", dateKeyFmt.format(Date(tx.transactionDateEpochMs)))
                            put("time", timeFmt.format(Date(tx.transactionDateEpochMs)))
                            put("type", LedgerTxType.safeParse(tx.type).label)
                            put("cycleNumber", tx.cycleNumber)
                            put("amountPaise", tx.amountPaise)
                            put("paymentMethod", tx.displayPaymentMethod.takeUnless { it == "—" } ?: JSONObject.NULL)
                            put("description", tx.description ?: JSONObject.NULL)
                            val itemsArr = JSONArray()
                            tx.items.forEach { li ->
                                itemsArr.put(
                                    JSONObject().apply {
                                        put("itemName", li.name)
                                        put("qtyMilli", li.qtyMilli)
                                        put("unit", li.unit)
                                        put("unitPricePaise", li.unitPricePaise)
                                        put("discountPaise", li.discountPaise)
                                        put("lineTotalPaise", li.lineTotalPaise)
                                    }
                                )
                            }
                            put("items", itemsArr)
                            val allocArr = JSONArray()
                            tx.allocations.forEach { al ->
                                allocArr.put(
                                    JSONObject().apply {
                                        put("targetLabel", al.targetLabel)
                                        put("allocatedPaise", al.allocatedPaise)
                                    }
                                )
                            }
                            put("allocations", allocArr)
                        }
                        txArr.put(txObj)
                    }
                    put("transactions", txArr)
                }
                root.toString(2)
            }

            StatementExportFormat.CSV -> {
                buildString {
                    appendLine("Shop,${csvEscape(business.businessName)}")
                    appendLine("Customer,${csvEscape(customer.fullName)}")
                    appendLine("Scope,${csvEscape(resolved.scopeLabel)}")
                    appendLine("Generated,${csvEscape(generatedAt)}")
                    appendLine()
                    appendLine("Date,Time,Cycle,Type,Item / Description,Qty,Unit,Unit Price (INR),Line Total (INR),Payment Method,Transaction Delta (INR)")
                    if (resolved.openingBalancePaise > 0L) {
                        appendLine(",,,Opening Balance,Opening Carry-Forward,,,,${CurrencyFormatter.formatInr(resolved.openingBalancePaise)},,${CurrencyFormatter.formatInr(resolved.openingBalancePaise)}")
                    }
                    resolved.transactions.forEach { tx ->
                        val d = dateKeyFmt.format(Date(tx.transactionDateEpochMs))
                        val t = timeFmt.format(Date(tx.transactionDateEpochMs))
                        val typeLabel = LedgerTxType.safeParse(tx.type).label
                        val methodLabel = tx.displayPaymentMethod.takeUnless { it == "—" }.orEmpty()
                        if (tx.items.isNotEmpty()) {
                            tx.items.forEach { li ->
                                appendLine(
                                    listOf(
                                        d, t, "Cycle ${tx.cycleNumber}", typeLabel,
                                        li.name,
                                        StockQuantity.formatQty(li.qtyMilli),
                                        li.unit,
                                        CurrencyFormatter.formatInr(li.unitPricePaise),
                                        CurrencyFormatter.formatInr(li.lineTotalPaise),
                                        methodLabel,
                                        CurrencyFormatter.formatInr(li.lineTotalPaise)
                                    ).joinToString(",") { csvEscape(it) }
                                )
                            }
                        } else {
                            appendLine(
                                listOf(
                                    d, t, "Cycle ${tx.cycleNumber}", typeLabel,
                                    tx.description.orEmpty().ifBlank { typeLabel },
                                    "1", "entry",
                                    CurrencyFormatter.formatInr(tx.amountPaise),
                                    CurrencyFormatter.formatInr(tx.amountPaise),
                                    methodLabel,
                                    CurrencyFormatter.formatInr(tx.signedDeltaPaise, showSign = true)
                                ).joinToString(",") { csvEscape(it) }
                            )
                        }
                    }
                    appendLine(",,,SUMMARY,Closing Outstanding,,,,,,${CurrencyFormatter.formatInr(resolved.closingOutstandingPaise)}")
                }
            }

            StatementExportFormat.MARKDOWN -> {
                buildString {
                    appendLine("# Customer Udhaar Statement")
                    appendLine("**Shop:** ${business.businessName}")
                    if (!shopContact.isNullOrBlank()) appendLine("**Shop Contact:** $shopContact")
                    if (includeContactDetails && !business.gstin.isNullOrBlank()) appendLine("**GSTIN:** ${business.gstin}")
                    appendLine("**Customer:** ${customer.fullName}")
                    if (!customerContact.isNullOrBlank()) appendLine("**Customer Contact:** $customerContact")
                    appendLine("**Statement Scope:** ${resolved.scopeLabel}")
                    appendLine("**Generated:** $generatedAt")
                    appendLine()
                    appendLine("## Financial Summary")
                    appendLine("- **Opening Balance:** ${CurrencyFormatter.formatInr(resolved.openingBalancePaise)}")
                    appendLine("- **Total Udhaar (Credit):** ${CurrencyFormatter.formatInr(resolved.totalUdhaarPaise)}")
                    appendLine("- **Total Paid:** ${CurrencyFormatter.formatInr(resolved.totalPaidPaise)}")
                    appendLine("- **Closing Outstanding:** ${CurrencyFormatter.formatInr(resolved.closingOutstandingPaise)}")
                    if (resolved.advancePaise > 0L) {
                        appendLine("- **Customer Advance Credit:** ${CurrencyFormatter.formatInr(resolved.advancePaise)}")
                    }
                    appendLine()
                    appendLine("## Date-Grouped Udhaar Transactions")
                    val udhaarTxs = resolved.transactions.filter { it.signedDeltaPaise > 0L }
                    if (udhaarTxs.isEmpty()) {
                        appendLine("_No Udhaar entries in this scope._")
                    } else {
                        val byDate = udhaarTxs.groupBy { dateKeyFmt.format(Date(it.transactionDateEpochMs)) }
                        byDate.forEach { (dateLabel, dayTxs) ->
                            appendLine("### $dateLabel")
                            var dailyTotal = 0L
                            dayTxs.forEach { tx ->
                                val stamp = timeFmt.format(Date(tx.transactionDateEpochMs))
                                dailyTotal += tx.signedDeltaPaise
                                if (tx.items.isNotEmpty()) {
                                    tx.items.forEach { li ->
                                        appendLine("- [$stamp] ${li.name} — ${StockQuantity.formatQty(li.qtyMilli)} ${li.unit} × ${CurrencyFormatter.formatInr(li.unitPricePaise)} = **${CurrencyFormatter.formatInr(li.lineTotalPaise)}**")
                                    }
                                } else {
                                    appendLine("- [$stamp] ${tx.description?.takeIf { it.isNotBlank() } ?: LedgerTxType.safeParse(tx.type).label} = **${CurrencyFormatter.formatInr(tx.signedDeltaPaise)}**")
                                }
                            }
                            appendLine("> **Daily Total:** ${CurrencyFormatter.formatInr(dailyTotal)}")
                            appendLine()
                        }
                    }

                    appendLine("## Payment History")
                    val paymentTxs = resolved.transactions.filter { it.signedDeltaPaise < 0L }
                    if (paymentTxs.isEmpty()) {
                        appendLine("_No payments recorded in this scope._")
                    } else {
                        paymentTxs.forEach { tx ->
                            val d = fullStampFmt.format(Date(tx.transactionDateEpochMs))
                            val m = tx.displayPaymentMethod.takeUnless { it == "—" }?.let { " via $it" }.orEmpty()
                            val modeTag = tx.allocationMode?.let { " ($it)" }.orEmpty()
                            appendLine("- **$d:** Paid ${CurrencyFormatter.formatInr(-tx.signedDeltaPaise)}$m$modeTag")
                            tx.allocations.forEach { al ->
                                appendLine("  - Allocated ${CurrencyFormatter.formatInr(al.allocatedPaise)} → ${al.targetLabel}")
                            }
                        }
                    }
                }
            }

            StatementExportFormat.PLAIN_TEXT, StatementExportFormat.PDF -> {
                buildString {
                    appendLine("==========================================")
                    appendLine("CUSTOMER UDHAAR STATEMENT")
                    appendLine("Shop: ${business.businessName}")
                    if (!shopContact.isNullOrBlank()) appendLine("Shop Contact: $shopContact")
                    appendLine("Customer: ${customer.fullName}")
                    if (!customerContact.isNullOrBlank()) appendLine("Customer Contact: $customerContact")
                    appendLine("Scope: ${resolved.scopeLabel}")
                    appendLine("Generated: $generatedAt")
                    appendLine("==========================================")
                    appendLine("SUMMARY")
                    appendLine("Opening Balance    : ${CurrencyFormatter.formatInr(resolved.openingBalancePaise)}")
                    appendLine("Total Udhaar       : ${CurrencyFormatter.formatInr(resolved.totalUdhaarPaise)}")
                    appendLine("Total Paid         : ${CurrencyFormatter.formatInr(resolved.totalPaidPaise)}")
                    appendLine("Closing Outstanding: ${CurrencyFormatter.formatInr(resolved.closingOutstandingPaise)}")
                    if (resolved.advancePaise > 0L) {
                        appendLine("Customer Advance   : ${CurrencyFormatter.formatInr(resolved.advancePaise)}")
                    }
                    appendLine("------------------------------------------")
                    appendLine("UDHAAR ENTRIES (GROUPED BY DATE)")
                    val udhaarTxs = resolved.transactions.filter { it.signedDeltaPaise > 0L }
                    if (udhaarTxs.isEmpty()) {
                        appendLine("No Udhaar entries in this scope.")
                    } else {
                        udhaarTxs.groupBy { dateKeyFmt.format(Date(it.transactionDateEpochMs)) }.forEach { (dateLabel, dayTxs) ->
                            appendLine()
                            appendLine("Date: $dateLabel")
                            var dailyTotal = 0L
                            dayTxs.forEach { tx ->
                                val stamp = timeFmt.format(Date(tx.transactionDateEpochMs))
                                dailyTotal += tx.signedDeltaPaise
                                if (tx.items.isNotEmpty()) {
                                    tx.items.forEach { li ->
                                        appendLine("  [$stamp] ${li.name} - ${StockQuantity.formatQty(li.qtyMilli)} ${li.unit} x ${CurrencyFormatter.formatInr(li.unitPricePaise)} = ${CurrencyFormatter.formatInr(li.lineTotalPaise)}")
                                    }
                                } else {
                                    appendLine("  [$stamp] ${tx.description?.takeIf { it.isNotBlank() } ?: LedgerTxType.safeParse(tx.type).label} = ${CurrencyFormatter.formatInr(tx.signedDeltaPaise)}")
                                }
                            }
                            appendLine("  Daily Total: ${CurrencyFormatter.formatInr(dailyTotal)}")
                        }
                    }
                    appendLine("------------------------------------------")
                    appendLine("PAYMENT HISTORY")
                    val paymentTxs = resolved.transactions.filter { it.signedDeltaPaise < 0L }
                    if (paymentTxs.isEmpty()) {
                        appendLine("No payments recorded in this scope.")
                    } else {
                        paymentTxs.forEach { tx ->
                            val d = fullStampFmt.format(Date(tx.transactionDateEpochMs))
                            val m = tx.displayPaymentMethod.takeUnless { it == "—" }?.let { " ($it)" }.orEmpty()
                            appendLine("  $d | Paid ${CurrencyFormatter.formatInr(-tx.signedDeltaPaise)}$m")
                            tx.allocations.forEach { al ->
                                appendLine("    -> ${al.targetLabel}: ${CurrencyFormatter.formatInr(al.allocatedPaise)}")
                            }
                        }
                    }
                    appendLine("==========================================")
                }
            }
        }
    }

    fun generateCustomerStatementFile(
        context: Context,
        business: Business,
        customer: Customer,
        transactions: List<CustomerTransaction>,
        cycleReport: UdhaarCycleEngine.CustomerCycleReport,
        scope: StatementScope,
        includeContactDetails: Boolean,
        format: StatementExportFormat
    ): File {
        val stamp = fileStampFmt.format(Date())
        val base = "statement_${safeFileName(customer.fullName)}_$stamp.${format.extension}"
        val outFile = File(exportsDir(context), base)
        val content = buildCustomerStatementText(
            business = business,
            customer = customer,
            transactions = transactions,
            cycleReport = cycleReport,
            scope = scope,
            includeContactDetails = includeContactDetails,
            format = format
        )
        if (format == StatementExportFormat.PDF) {
            writeTextToMultipagePdf(
                file = outFile,
                title = "Customer Udhaar Statement — ${customer.fullName}",
                subtitle = "${business.businessName} • Generated ${fullStampFmt.format(Date())}",
                lines = content.lines()
            )
        } else {
            outFile.writeText(content)
        }
        return outFile
    }

    // -------------------------------------------------------------------------
    // 2. OUT-OF-STOCK / STOCK TO-BUY CHECKLIST (PDF, CSV, Markdown, Plain Text)
    // -------------------------------------------------------------------------

    fun buildOutOfStockToBuyText(
        business: Business,
        restockItems: List<RestockItem>,
        outOfStockProducts: List<Product>,
        lowStockProducts: List<Product>,
        format: StatementExportFormat
    ): String {
        val generatedAt = fullStampFmt.format(Date())
        data class ChecklistRow(
            val name: String,
            val requiredQty: String,
            val availableQty: String,
            val remainingToBuy: String,
            val unit: String,
            val supplier: String,
            val notes: String
        )

        val rows = mutableListOf<ChecklistRow>()
        val linkedProductIds = mutableSetOf<String>()

        restockItems
            .filter {
                val st = RestockStatus.safeParse(it.status)
                st == RestockStatus.PENDING || st == RestockStatus.PARTIALLY_BOUGHT
            }
            .forEach { item ->
                item.linkedProductId?.let { linkedProductIds.add(it) }
                val req = item.requestedQtyMilli
                val rem = item.remainingQtyMilli ?: req
                rows.add(
                    ChecklistRow(
                        name = item.name,
                        requiredQty = req?.let { StockQuantity.formatQty(it) } ?: "-",
                        availableQty = StockQuantity.formatQty(item.purchasedQtyMilli),
                        remainingToBuy = rem?.let { StockQuantity.formatQty(it) } ?: "Needed",
                        unit = item.unit.orEmpty().ifBlank { "pcs" },
                        supplier = item.supplierName.orEmpty().ifBlank { "-" },
                        notes = item.notes.orEmpty().ifBlank { "On To-Buy List" }
                    )
                )
            }

        (outOfStockProducts + lowStockProducts)
            .distinctBy { it.id }
            .filter { it.id !in linkedProductIds }
            .forEach { prod ->
                val target = if (prod.targetStockMilli > prod.stockMilli) prod.targetStockMilli else prod.minStockMilli.coerceAtLeast(1000L)
                val need = (target - prod.stockMilli).coerceAtLeast(1000L)
                rows.add(
                    ChecklistRow(
                        name = prod.name,
                        requiredQty = StockQuantity.formatQty(target),
                        availableQty = StockQuantity.formatQty(prod.stockMilli),
                        remainingToBuy = StockQuantity.formatQty(need),
                        unit = prod.unit,
                        supplier = prod.preferredSupplierName.orEmpty().ifBlank { "-" },
                        notes = if (prod.stockMilli <= 0L) "Out of Stock" else "Low Stock"
                    )
                )
            }

        return when (format) {
            StatementExportFormat.CSV -> buildString {
                appendLine("Product Name,Required Qty,Available Qty,Remaining To Buy,Unit,Supplier,Notes")
                rows.forEach { r ->
                    appendLine(
                        listOf(r.name, r.requiredQty, r.availableQty, r.remainingToBuy, r.unit, r.supplier, r.notes)
                            .joinToString(",") { csvEscape(it) }
                    )
                }
            }

            StatementExportFormat.MARKDOWN -> buildString {
                appendLine("# Stock To-Buy & Out-of-Stock Checklist")
                appendLine("**Shop:** ${business.businessName}")
                appendLine("**Generated:** $generatedAt")
                appendLine("**Total Items to Purchase:** ${rows.size}")
                appendLine()
                if (rows.isEmpty()) {
                    appendLine("_All stock levels are healthy. Nothing to buy right now._")
                } else {
                    appendLine("| [ ] | Product | Available | Need To Buy | Supplier | Notes |")
                    appendLine("|---|---|---|---|---|---|")
                    rows.forEach { r ->
                        appendLine("| ☐ | ${r.name} | ${r.availableQty} ${r.unit} | **${r.remainingToBuy} ${r.unit}** | ${r.supplier} | ${r.notes} |")
                    }
                }
            }

            StatementExportFormat.JSON -> {
                val rowsArr = JSONArray()
                rows.forEach { r ->
                    rowsArr.put(
                        JSONObject().apply {
                            put("product", r.name)
                            put("requiredQty", r.requiredQty)
                            put("availableQty", r.availableQty)
                            put("remainingToBuy", r.remainingToBuy)
                            put("unit", r.unit)
                            put("supplier", r.supplier)
                            put("notes", r.notes)
                        }
                    )
                }
                JSONObject().apply {
                    put("generatedAt", generatedAt)
                    put("shopName", business.businessName)
                    put("reportKind", "OUT_OF_STOCK_TO_BUY")
                    put("totalRecords", rows.size)
                    put("rows", rowsArr)
                }.toString(2)
            }

            StatementExportFormat.PLAIN_TEXT, StatementExportFormat.PDF -> buildString {
                appendLine("==========================================")
                appendLine("STOCK TO-BUY / OUT-OF-STOCK CHECKLIST")
                appendLine("Shop: ${business.businessName}")
                appendLine("Generated: $generatedAt")
                appendLine("Total Items: ${rows.size}")
                appendLine("==========================================")
                if (rows.isEmpty()) {
                    appendLine("All stock levels look healthy. No items pending.")
                } else {
                    rows.forEachIndexed { idx, r ->
                        appendLine("${idx + 1}. [ ] ${r.name}")
                        appendLine("    Buy: ${r.remainingToBuy} ${r.unit} (Avail: ${r.availableQty} / Target: ${r.requiredQty})")
                        appendLine("    Supplier: ${r.supplier} | Note: ${r.notes}")
                    }
                }
                appendLine("==========================================")
            }
        }
    }

    fun generateOutOfStockToBuyFile(
        context: Context,
        business: Business,
        restockItems: List<RestockItem>,
        outOfStockProducts: List<Product>,
        lowStockProducts: List<Product>,
        format: StatementExportFormat
    ): File {
        val stamp = fileStampFmt.format(Date())
        val outFile = File(exportsDir(context), "stock_to_buy_${safeFileName(business.businessName)}_$stamp.${format.extension}")
        val content = buildOutOfStockToBuyText(business, restockItems, outOfStockProducts, lowStockProducts, format)
        if (format == StatementExportFormat.PDF) {
            writeTextToMultipagePdf(
                file = outFile,
                title = "Stock To-Buy Checklist",
                subtitle = "${business.businessName} • Generated ${fullStampFmt.format(Date())}",
                lines = content.lines()
            )
        } else {
            outFile.writeText(content)
        }
        return outFile
    }

    // -------------------------------------------------------------------------
    // 3. PURCHASE HISTORY EXPORT (PDF, CSV, Markdown, Plain Text, JSON)
    // -------------------------------------------------------------------------

    fun buildPurchaseHistoryText(
        business: Business,
        purchaseOrders: List<PurchaseOrder>,
        supplierFilterName: String?,
        format: StatementExportFormat
    ): String {
        val generatedAt = fullStampFmt.format(Date())
        val filtered = purchaseOrders
            .filter { supplierFilterName.isNullOrBlank() || it.supplierName.equals(supplierFilterName, ignoreCase = true) }
            .sortedByDescending { it.orderDateEpochMs }
        val totalCost = filtered.sumOf { it.totalPaise }
        val totalPaid = filtered.sumOf { it.paidPaise }
        val totalPending = (totalCost - totalPaid).coerceAtLeast(0L)
        val filterLabel = supplierFilterName?.takeIf { it.isNotBlank() }?.let { "Supplier: $it" } ?: "All Suppliers"

        return when (format) {
            StatementExportFormat.JSON -> {
                val root = JSONObject().apply {
                    put("generatedAt", generatedAt)
                    put("shopName", business.businessName)
                    put("filterLabel", filterLabel)
                    put("totalPurchaseCostPaise", totalCost)
                    put("totalPaidPaise", totalPaid)
                    put("totalPendingPaise", totalPending)
                    val ordersArr = JSONArray()
                    filtered.forEach { po ->
                        val itemsArr = JSONArray()
                        po.items.forEach { item ->
                            itemsArr.put(
                                JSONObject().apply {
                                    put("itemName", item.productName)
                                    put("qtyMilli", item.orderedQtyMilli)
                                    put("unit", item.unit)
                                    put("unitPricePaise", item.unitCostPaise)
                                    put("discountPaise", 0L)
                                    put("lineTotalPaise", item.lineTotalPaise)
                                }
                            )
                        }
                        ordersArr.put(
                            JSONObject().apply {
                                put("orderNumber", po.orderNumber)
                                put("supplierName", po.supplierName)
                                put("date", dateKeyFmt.format(Date(po.orderDateEpochMs)))
                                put("time", timeFmt.format(Date(po.orderDateEpochMs)))
                                put("status", po.status)
                                put("totalPaise", po.totalPaise)
                                put("paidPaise", po.paidPaise)
                                put("items", itemsArr)
                            }
                        )
                    }
                    put("orders", ordersArr)
                }
                root.toString(2)
            }

            StatementExportFormat.CSV -> buildString {
                appendLine("Date,Time,PO Number,Supplier,Status,Item Name,Qty,Unit,Unit Cost (INR),Line Total (INR),PO Total (INR),Paid (INR)")
                filtered.forEach { po ->
                    val d = dateKeyFmt.format(Date(po.orderDateEpochMs))
                    val t = timeFmt.format(Date(po.orderDateEpochMs))
                    if (po.items.isNotEmpty()) {
                        po.items.forEach { li ->
                            appendLine(
                                listOf(
                                    d, t, po.orderNumber, po.supplierName, po.status,
                                    li.productName, StockQuantity.formatQty(li.orderedQtyMilli), li.unit,
                                    CurrencyFormatter.formatInr(li.unitCostPaise),
                                    CurrencyFormatter.formatInr(li.lineTotalPaise),
                                    CurrencyFormatter.formatInr(po.totalPaise),
                                    CurrencyFormatter.formatInr(po.paidPaise)
                                ).joinToString(",") { csvEscape(it) }
                            )
                        }
                    } else {
                        appendLine(
                            listOf(
                                d, t, po.orderNumber, po.supplierName, po.status,
                                "(Purchase Order)", "1", "order",
                                CurrencyFormatter.formatInr(po.totalPaise),
                                CurrencyFormatter.formatInr(po.totalPaise),
                                CurrencyFormatter.formatInr(po.totalPaise),
                                CurrencyFormatter.formatInr(po.paidPaise)
                            ).joinToString(",") { csvEscape(it) }
                        )
                    }
                }
            }

            StatementExportFormat.MARKDOWN -> buildString {
                appendLine("# Purchase History Report")
                appendLine("**Shop:** ${business.businessName}")
                appendLine("**Filter:** $filterLabel")
                appendLine("**Generated:** $generatedAt")
                appendLine("- **Total Purchases:** ${CurrencyFormatter.formatInr(totalCost)}")
                appendLine("- **Total Paid:** ${CurrencyFormatter.formatInr(totalPaid)}")
                appendLine("- **Pending Payable:** ${CurrencyFormatter.formatInr(totalPending)}")
                appendLine()
                val byDate = filtered.groupBy { dateKeyFmt.format(Date(it.orderDateEpochMs)) }
                byDate.forEach { (dateLabel, dayPos) ->
                    appendLine("### $dateLabel")
                    dayPos.forEach { po ->
                        val t = timeFmt.format(Date(po.orderDateEpochMs))
                        appendLine("- **${po.orderNumber}** [$t] — ${po.supplierName} (${po.status}) | Total: **${CurrencyFormatter.formatInr(po.totalPaise)}**")
                        po.items.forEach { li ->
                            appendLine("  - ${li.productName}: ${StockQuantity.formatQty(li.orderedQtyMilli)} ${li.unit} × ${CurrencyFormatter.formatInr(li.unitCostPaise)} = ${CurrencyFormatter.formatInr(li.lineTotalPaise)}")
                        }
                    }
                    appendLine()
                }
            }

            StatementExportFormat.PLAIN_TEXT, StatementExportFormat.PDF -> buildString {
                appendLine("==========================================")
                appendLine("PURCHASE HISTORY REPORT")
                appendLine("Shop: ${business.businessName}")
                appendLine("Filter: $filterLabel | Generated: $generatedAt")
                appendLine("Total Cost: ${CurrencyFormatter.formatInr(totalCost)} | Paid: ${CurrencyFormatter.formatInr(totalPaid)} | Due: ${CurrencyFormatter.formatInr(totalPending)}")
                appendLine("==========================================")
                if (filtered.isEmpty()) {
                    appendLine("No purchase orders found for this filter.")
                } else {
                    filtered.groupBy { dateKeyFmt.format(Date(it.orderDateEpochMs)) }.forEach { (dateLabel, dayPos) ->
                        appendLine()
                        appendLine("Date: $dateLabel")
                        dayPos.forEach { po ->
                            val t = timeFmt.format(Date(po.orderDateEpochMs))
                            appendLine("  [$t] ${po.orderNumber} | ${po.supplierName} (${po.status}) | Total: ${CurrencyFormatter.formatInr(po.totalPaise)}")
                            po.items.forEach { li ->
                                appendLine("    - ${li.productName}: ${StockQuantity.formatQty(li.orderedQtyMilli)} ${li.unit} x ${CurrencyFormatter.formatInr(li.unitCostPaise)} = ${CurrencyFormatter.formatInr(li.lineTotalPaise)}")
                            }
                        }
                    }
                }
                appendLine("==========================================")
            }
        }
    }

    fun generatePurchaseHistoryFile(
        context: Context,
        business: Business,
        purchaseOrders: List<PurchaseOrder>,
        supplierFilterName: String?,
        format: StatementExportFormat
    ): File {
        val stamp = fileStampFmt.format(Date())
        val outFile = File(exportsDir(context), "purchase_history_${safeFileName(business.businessName)}_$stamp.${format.extension}")
        val content = buildPurchaseHistoryText(business, purchaseOrders, supplierFilterName, format)
        if (format == StatementExportFormat.PDF) {
            writeTextToMultipagePdf(
                file = outFile,
                title = "Purchase History Report",
                subtitle = "${business.businessName} • Generated ${fullStampFmt.format(Date())}",
                lines = content.lines()
            )
        } else {
            outFile.writeText(content)
        }
        return outFile
    }

    // -------------------------------------------------------------------------
    // 4. STOCK REPORTS EXPORT (Complete Catalog, Current, Low, Out, Expiring, Movements)
    // -------------------------------------------------------------------------

    fun buildStockReportText(
        business: Business,
        products: List<Product>,
        movements: List<InventoryMovement>,
        kind: StockReportKind,
        format: StatementExportFormat
    ): String {
        val generatedAt = fullStampFmt.format(Date())
        val now = System.currentTimeMillis()
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L

        if (kind == StockReportKind.STOCK_MOVEMENTS) {
            val sorted = movements.sortedByDescending { it.createdAt?.seconds ?: 0L }
            return when (format) {
                StatementExportFormat.CSV -> buildString {
                    appendLine("Date,Time,Product,Type,Quantity Delta,Reason")
                    sorted.forEach { mv ->
                        val ms = mv.createdAt?.seconds?.times(1000L) ?: now
                        appendLine(
                            listOf(
                                dateKeyFmt.format(Date(ms)),
                                timeFmt.format(Date(ms)),
                                mv.productName,
                                mv.movementType,
                                StockQuantity.formatQty(mv.deltaMilli),
                                mv.reason.orEmpty()
                            ).joinToString(",") { csvEscape(it) }
                        )
                    }
                }
                StatementExportFormat.JSON -> {
                    val rowsArr = JSONArray()
                    sorted.forEach { mv ->
                        val ms = mv.createdAt?.seconds?.times(1000L) ?: now
                        rowsArr.put(
                            JSONObject().apply {
                                put("date", fullStampFmt.format(Date(ms)))
                                put("product", mv.productName)
                                put("type", mv.movementType)
                                put("delta", StockQuantity.formatQty(mv.deltaMilli))
                                put("reason", mv.reason.orEmpty())
                            }
                        )
                    }
                    JSONObject().apply {
                        put("generatedAt", generatedAt)
                        put("shopName", business.businessName)
                        put("reportKind", kind.name)
                        put("totalRecords", sorted.size)
                        put("rows", rowsArr)
                    }.toString(2)
                }
                StatementExportFormat.MARKDOWN -> buildString {
                    appendLine("# Stock Movements Audit")
                    appendLine("**Shop:** ${business.businessName} | **Generated:** $generatedAt")
                    appendLine()
                    sorted.forEach { mv ->
                        val ms = mv.createdAt?.seconds?.times(1000L) ?: now
                        appendLine("- **${fullStampFmt.format(Date(ms))}** — ${mv.productName} (${mv.movementType}): **${StockQuantity.formatQty(mv.deltaMilli)}** ${mv.reason?.let { "— $it" }.orEmpty()}")
                    }
                }
                else -> buildString {
                    appendLine("STOCK MOVEMENTS AUDIT — ${business.businessName}")
                    appendLine("Generated: $generatedAt | Entries: ${sorted.size}")
                    appendLine("------------------------------------------")
                    sorted.forEach { mv ->
                        val ms = mv.createdAt?.seconds?.times(1000L) ?: now
                        appendLine("${fullStampFmt.format(Date(ms))} | ${mv.productName} | ${mv.movementType} | Delta: ${StockQuantity.formatQty(mv.deltaMilli)} | ${mv.reason.orEmpty()}")
                    }
                }
            }
        }

        val active = products.filter { !it.archived }
        val filtered = when (kind) {
            StockReportKind.COMPLETE_CATALOG -> products
            StockReportKind.CURRENT_STOCK -> active
            StockReportKind.LOW_STOCK -> active.filter { it.stockMilli > 0L && it.stockMilli <= it.minStockMilli }
            StockReportKind.OUT_OF_STOCK -> active.filter { it.stockMilli <= 0L }
            StockReportKind.EXPIRING_STOCK -> active.filter { it.expiryDateEpochMs != null && it.expiryDateEpochMs <= now + thirtyDaysMs }
            StockReportKind.STOCK_MOVEMENTS -> emptyList()
        }.sortedBy { it.name.lowercase(Locale.US) }

        return when (format) {
            StatementExportFormat.CSV -> buildString {
                appendLine("Product Name,Category,SKU,Current Stock,Min Stock,Unit,Cost (INR),Selling Price (INR),Supplier,Expiry Date")
                filtered.forEach { p ->
                    appendLine(
                        listOf(
                            p.name,
                            p.category.orEmpty(),
                            p.sku.orEmpty(),
                            StockQuantity.formatQty(p.stockMilli),
                            StockQuantity.formatQty(p.minStockMilli),
                            p.unit,
                            CurrencyFormatter.formatInr(p.purchaseCostPaise),
                            CurrencyFormatter.formatInr(p.sellingPricePaise),
                            p.preferredSupplierName.orEmpty(),
                            p.expiryDateEpochMs?.let { dateKeyFmt.format(Date(it)) }.orEmpty()
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
            StatementExportFormat.JSON -> {
                val rowsArr = JSONArray()
                filtered.forEach { p ->
                    rowsArr.put(
                        JSONObject().apply {
                            put("name", p.name)
                            put("category", p.category.orEmpty())
                            put("stock", "${StockQuantity.formatQty(p.stockMilli)} ${p.unit}")
                            put("minStock", "${StockQuantity.formatQty(p.minStockMilli)} ${p.unit}")
                            put("costInr", CurrencyFormatter.formatInr(p.purchaseCostPaise))
                            put("sellInr", CurrencyFormatter.formatInr(p.sellingPricePaise))
                            put("supplier", p.preferredSupplierName.orEmpty())
                        }
                    )
                }
                JSONObject().apply {
                    put("generatedAt", generatedAt)
                    put("shopName", business.businessName)
                    put("reportKind", kind.name)
                    put("totalRecords", filtered.size)
                    put("rows", rowsArr)
                }.toString(2)
            }
            StatementExportFormat.MARKDOWN -> buildString {
                appendLine("# ${kind.label}")
                appendLine("**Shop:** ${business.businessName} | **Generated:** $generatedAt | **Count:** ${filtered.size}")
                appendLine()
                filtered.forEach { p ->
                    appendLine("- **${p.name}** (${p.category ?: "General"}) — Stock: **${StockQuantity.formatQty(p.stockMilli)} ${p.unit}** (Min: ${StockQuantity.formatQty(p.minStockMilli)}) | Sell: ${CurrencyFormatter.formatInr(p.sellingPricePaise)}")
                }
            }
            else -> buildString {
                appendLine("==========================================")
                appendLine(kind.label.uppercase(Locale.US))
                appendLine("Shop: ${business.businessName} | Generated: $generatedAt")
                appendLine("Total Products: ${filtered.size}")
                appendLine("==========================================")
                filtered.forEachIndexed { idx, p ->
                    appendLine("${idx + 1}. ${p.name} [${p.category ?: "General"}]")
                    appendLine("   Stock: ${StockQuantity.formatQty(p.stockMilli)} ${p.unit} (Min: ${StockQuantity.formatQty(p.minStockMilli)}) | Cost: ${CurrencyFormatter.formatInr(p.purchaseCostPaise)} | Sell: ${CurrencyFormatter.formatInr(p.sellingPricePaise)}")
                }
            }
        }
    }

    fun generateStockReportFile(
        context: Context,
        business: Business,
        products: List<Product>,
        movements: List<InventoryMovement>,
        kind: StockReportKind,
        format: StatementExportFormat
    ): File {
        val stamp = fileStampFmt.format(Date())
        val outFile = File(exportsDir(context), "stock_${kind.name.lowercase(Locale.US)}_$stamp.${format.extension}")
        val content = buildStockReportText(business, products, movements, kind, format)
        if (format == StatementExportFormat.PDF) {
            writeTextToMultipagePdf(
                file = outFile,
                title = kind.label,
                subtitle = "${business.businessName} • Generated ${fullStampFmt.format(Date())}",
                lines = content.lines()
            )
        } else {
            outFile.writeText(content)
        }
        return outFile
    }

    // -------------------------------------------------------------------------
    // PDF RENDERER, SAF WRITER & FILEPROVIDER SHARE HELPER
    // -------------------------------------------------------------------------

    private fun writeTextToMultipagePdf(
        file: File,
        title: String,
        subtitle: String,
        lines: List<String>
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 36f
        val topMargin = 44f
        val bottomMargin = 42f
        val maxCharsPerLine = 84

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        val wrappedLines = lines.flatMap { raw ->
            if (raw.length <= maxCharsPerLine) listOf(raw)
            else raw.chunked(maxCharsPerLine)
        }

        try {
            val doc = PdfDocument()
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = doc.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            fun drawHeader(c: Canvas, pNum: Int): Float {
                var y = topMargin
                c.drawText(title, marginX, y, titlePaint)
                y += 16f
                c.drawText("$subtitle   |   Page $pNum", marginX, y, subtitlePaint)
                y += 10f
                c.drawLine(marginX, y, pageWidth - marginX, y, dividerPaint)
                return y + 16f
            }

            var cursorY = drawHeader(canvas, pageNum)
            val lineHeight = 13.5f

            wrappedLines.forEach { line ->
                if (cursorY > pageHeight - bottomMargin) {
                    doc.finishPage(page)
                    pageNum += 1
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    cursorY = drawHeader(canvas, pageNum)
                }
                canvas.drawText(line, marginX, cursorY, bodyPaint)
                cursorY += lineHeight
            }

            doc.finishPage(page)
            file.outputStream().use { out -> doc.writeTo(out) }
            doc.close()
        } catch (_: Throwable) {
            writeFallbackMultipagePdf14(file, title, subtitle, wrappedLines)
        }
    }

    /**
     * Spec-compliant multipage PDF 1.4 fallback used only if Android native PdfDocument is
     * unavailable (e.g., headless JVM / Robolectric SDK 36 tests or broken native Skia PDF).
     */
    private fun writeFallbackMultipagePdf14(
        file: File,
        title: String,
        subtitle: String,
        wrappedLines: List<String>
    ) {
        fun pdfEscape(s: String): String {
            val ascii = s.replace("₹", "Rs. ")
                .map { ch -> if (ch.code in 32..126) ch else '?' }
                .joinToString("")
            return ascii.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
        }

        val linesPerPage = 52
        val chunks = wrappedLines.chunked(linesPerPage).ifEmpty { listOf(emptyList()) }
        val objects = mutableListOf<String>()

        // 1: Catalog, 2: Pages, 3: Font (Courier)
        val pageCount = chunks.size
        val firstPageObjNum = 4
        val pageKids = (0 until pageCount).joinToString(" ") { idx -> "${firstPageObjNum + idx * 2} 0 R" }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [ $pageKids ] /Count $pageCount >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>")

        chunks.forEachIndexed { pageIndex, pageLines ->
            val pageObjNum = firstPageObjNum + pageIndex * 2
            val contentObjNum = pageObjNum + 1
            val stream = buildString {
                appendLine("BT")
                appendLine("/F1 12 Tf")
                appendLine("36 800 Td")
                appendLine("(${pdfEscape(title)}) Tj")
                appendLine("/F1 9 Tf")
                appendLine("0 -16 Td")
                appendLine("(${pdfEscape("$subtitle | Page ${pageIndex + 1}")}) Tj")
                appendLine("0 -18 Td")
                pageLines.forEach { l ->
                    appendLine("(${pdfEscape(l)}) Tj")
                    appendLine("0 -13 Td")
                }
                appendLine("ET")
            }
            val streamBytes = stream.toByteArray(Charsets.US_ASCII)
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjNum 0 R >>")
            objects.add("<< /Length ${streamBytes.size} >>\nstream\n${stream}endstream")
        }

        val out = java.io.ByteArrayOutputStream()
        fun writeAscii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))
        writeAscii("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { idx, body ->
            offsets.add(out.size())
            writeAscii("${idx + 1} 0 obj\n$body\nendobj\n")
        }
        val xrefPos = out.size()
        writeAscii("xref\n0 ${objects.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        offsets.forEach { off ->
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        writeAscii("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        file.writeBytes(out.toByteArray())
    }

    fun writeFileToSafUri(context: Context, sourceFile: File, targetUri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFileWithChooser(
        context: Context,
        file: File,
        mimeType: String,
        subject: String,
        textBody: String? = null
    ) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            if (!textBody.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, textBody)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $subject").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
