package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.Business
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.LedgerCalculator
import com.example.domain.LedgerTxType
import com.example.domain.ProfitLossSummary
import com.example.domain.Sale
import com.example.domain.StockQuantity
import java.io.File
import java.io.FileOutputStream

/**
 * Generates PDF & CSV exports into app cache and shares via FileProvider.
 * Requires zero storage permissions (Google Play Policy compliant).
 */
object ExportManager {

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun exportProfitLossCsv(
        context: Context,
        business: Business,
        periodLabel: String,
        pl: ProfitLossSummary,
        sales: List<Sale>
    ): File {
        val file = File(exportsDir(context), "khata_report_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.appendLine("Business,\"${business.businessName.replace("\"", "\"\"")}\"")
        if (!business.gstin.isNullOrBlank()) sb.appendLine("GSTIN,${business.gstin}")
        sb.appendLine("Currency,${business.currencyCode}")
        sb.appendLine("Period,$periodLabel")
        sb.appendLine("Generated,${CurrencyFormatter.formatDateTime(System.currentTimeMillis())}")
        sb.appendLine()
        sb.appendLine("Metric,Amount (${business.currencyCode})")
        sb.appendLine("Gross Sales,\"${CurrencyFormatter.formatInr(pl.grossSalesPaise)}\"")
        sb.appendLine("Discounts,\"${CurrencyFormatter.formatInr(pl.discountsPaise)}\"")
        sb.appendLine("Returns,\"${CurrencyFormatter.formatInr(pl.returnsPaise)}\"")
        sb.appendLine("Net Sales (Ex-GST),\"${CurrencyFormatter.formatInr(pl.netSalesExTaxPaise)}\"")
        sb.appendLine("GST Collected (Liability),\"${CurrencyFormatter.formatInr(pl.taxCollectedPaise)}\"")
        sb.appendLine("COGS (Moving Weighted Avg),\"${CurrencyFormatter.formatInr(pl.cogsPaise)}\"")
        sb.appendLine("Gross Profit,\"${CurrencyFormatter.formatInr(pl.grossProfitPaise)}\"")
        sb.appendLine("Operating Expenses Paid,\"${CurrencyFormatter.formatInr(pl.operatingExpensesPaidPaise)}\"")
        sb.appendLine("Unpaid Expense Bills,\"${CurrencyFormatter.formatInr(pl.unpaidBillsPaise)}\"")
        sb.appendLine("Estimated Net Profit,\"${CurrencyFormatter.formatInr(pl.estimatedNetProfitPaise)}\"")
        sb.appendLine()
        sb.appendLine("Invoice,Date,Customer,Status,Grand Total,Paid Now,Udhaar Credit")
        sales.forEach { s ->
            val cust = (s.customerName ?: "Walk-in").replace("\"", "\"\"")
            sb.appendLine(
                "${s.invoiceNumber},${CurrencyFormatter.formatDate(s.saleDateEpochMs)},\"$cust\",${s.paymentStatus}," +
                    "\"${CurrencyFormatter.formatInr(s.grandTotalPaise)}\",\"${CurrencyFormatter.formatInr(s.totalCashLikePaidPaise)}\",\"${CurrencyFormatter.formatInr(s.creditAmountPaise)}\""
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun exportProfitLossPdf(
        context: Context,
        business: Business,
        periodLabel: String,
        pl: ProfitLossSummary,
        receivablesPaise: Long,
        payablesPaise: Long,
        stockValuationPaise: Long
    ): File {
        val lines = listOf(
            "Report Period: $periodLabel",
            "Generated: ${CurrencyFormatter.formatDateTime(System.currentTimeMillis())}",
            "Currency: ${business.currencyCode} | Costing: Moving Weighted-Average",
            "------------------------------------------------------------",
            "PROFIT & LOSS SUMMARY (Based on Recorded Data)",
            "Gross Sales: ${CurrencyFormatter.formatInr(pl.grossSalesPaise)}",
            "Discounts: -${CurrencyFormatter.formatInr(pl.discountsPaise)}",
            "Returns: -${CurrencyFormatter.formatInr(pl.returnsPaise)}",
            "Net Sales (Excl. GST): ${CurrencyFormatter.formatInr(pl.netSalesExTaxPaise)}",
            "Cost of Goods Sold (COGS): -${CurrencyFormatter.formatInr(pl.cogsPaise)}",
            "Gross Profit: ${CurrencyFormatter.formatInr(pl.grossProfitPaise)}",
            "Operating Expenses: -${CurrencyFormatter.formatInr(pl.totalOperatingExpensesPaise)} (Unpaid: ${CurrencyFormatter.formatInr(pl.unpaidBillsPaise)})",
            "Estimated Net Profit: ${CurrencyFormatter.formatInr(pl.estimatedNetProfitPaise)}",
            "------------------------------------------------------------",
            "TAX & CASHFLOW",
            "GST Collected (Not Revenue): ${CurrencyFormatter.formatInr(pl.taxCollectedPaise)}",
            "Cash/UPI/Bank Collected: ${CurrencyFormatter.formatInr(pl.totalCashInflowPaise)}",
            "Credit (Udhaar) Sales in Period: ${CurrencyFormatter.formatInr(pl.creditSalesAddedPaise)}",
            "Supplier Payments Made: ${CurrencyFormatter.formatInr(pl.supplierPaymentsMadePaise)}",
            "------------------------------------------------------------",
            "BALANCE POSITION SNAPSHOT",
            "Customer Receivables (Udhaar Due): ${CurrencyFormatter.formatInr(receivablesPaise)}",
            "Supplier Payables: ${CurrencyFormatter.formatInr(payablesPaise)}",
            "Inventory Valuation (Avg Cost): ${CurrencyFormatter.formatInr(stockValuationPaise)}"
        )
        return renderSimplePdf(
            context = context,
            filePrefix = "pnl_report",
            headerTitle = business.businessName.ifBlank { "Khata & Stock Report" },
            headerSubtitle = listOfNotNull(business.address, business.phone, business.gstin?.let { "GSTIN: $it" })
                .filter { it.isNotBlank() }.joinToString(" | "),
            lines = lines
        )
    }

    fun exportCustomerStatementPdf(
        context: Context,
        business: Business,
        customer: Customer,
        transactions: List<CustomerTransaction>
    ): File {
        val running = LedgerCalculator.computeRunningBalances(customer.openingBalancePaise, transactions)
        val statusLabel = when {
            customer.currentBalancePaise > 0L -> "Amount Due: ${CurrencyFormatter.formatInr(customer.currentBalancePaise)}"
            customer.currentBalancePaise < 0L -> "Customer Advance: ${CurrencyFormatter.formatInr(-customer.currentBalancePaise)}"
            else -> "Account Settled (₹0)"
        }
        val lines = mutableListOf(
            "ACCOUNT STATEMENT — ${customer.fullName}",
            "Phone: ${customer.mobile ?: "—"} | Generated: ${CurrencyFormatter.formatDateTime(System.currentTimeMillis())}",
            "Status: $statusLabel",
            "Opening Balance: ${CurrencyFormatter.formatInr(customer.openingBalancePaise)}",
            "------------------------------------------------------------",
            "Date | Type | Amount | Running Balance"
        )
        running.forEach { (tx, bal) ->
            val typeLabel = LedgerTxType.safeParse(tx.type).label
            val deltaStr = CurrencyFormatter.formatInr(tx.signedDeltaPaise, showSign = true)
            lines.add("${CurrencyFormatter.formatDate(tx.transactionDateEpochMs)} | $typeLabel | $deltaStr | Bal: ${CurrencyFormatter.formatInr(bal)}")
            if (!tx.description.isNullOrBlank()) {
                lines.add("   Note: ${tx.description}")
            }
        }
        return renderSimplePdf(
            context = context,
            filePrefix = "statement_${customer.fullName.filter { it.isLetterOrDigit() }.take(16)}",
            headerTitle = business.businessName.ifBlank { "Account Statement" },
            headerSubtitle = listOfNotNull(business.phone, business.address).filter { it.isNotBlank() }.joinToString(" | "),
            lines = lines
        )
    }

    fun exportSaleReceiptPdf(
        context: Context,
        business: Business,
        sale: Sale
    ): File {
        val lines = mutableListOf(
            "INVOICE / RECEIPT: ${sale.invoiceNumber}",
            "Date: ${CurrencyFormatter.formatDateTime(sale.saleDateEpochMs)}",
            "Customer: ${sale.customerName ?: "Walk-in Customer"}",
            "Payment Status: ${sale.paymentStatus}",
            "------------------------------------------------------------",
            "ITEMS"
        )
        sale.items.forEach { item ->
            lines.add("${item.productName} (${StockQuantity.format(item.qtyMilli, item.unit)} x ${CurrencyFormatter.formatInr(item.unitPricePaise)}) = ${CurrencyFormatter.formatInr(item.lineTotalPaise)}")
        }
        lines.add("------------------------------------------------------------")
        lines.add("Subtotal: ${CurrencyFormatter.formatInr(sale.subtotalPaise)}")
        if (sale.discountPaise > 0L) lines.add("Discount: -${CurrencyFormatter.formatInr(sale.discountPaise)}")
        if (sale.taxPaise > 0L) lines.add("GST / Tax: ${CurrencyFormatter.formatInr(sale.taxPaise)}")
        lines.add("GRAND TOTAL: ${CurrencyFormatter.formatInr(sale.grandTotalPaise)}")
        lines.add("Paid Now: ${CurrencyFormatter.formatInr(sale.totalCashLikePaidPaise)}")
        if (sale.creditAmountPaise > 0L) {
            lines.add("Added to Udhaar Khata: ${CurrencyFormatter.formatInr(sale.creditAmountPaise)}")
        }
        return renderSimplePdf(
            context = context,
            filePrefix = "receipt_${sale.invoiceNumber.filter { it.isLetterOrDigit() }}",
            headerTitle = business.businessName.ifBlank { "Sale Receipt" },
            headerSubtitle = listOfNotNull(business.address, business.phone, business.gstin?.let { "GSTIN: $it" })
                .filter { it.isNotBlank() }.joinToString(" | "),
            lines = lines
        )
    }

    private fun renderSimplePdf(
        context: Context,
        filePrefix: String,
        headerTitle: String,
        headerSubtitle: String,
        lines: List<String>
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B6B4F")
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10f
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            isAntiAlias = true
        }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = 48f

        canvas.drawText(headerTitle, 40f, y, titlePaint)
        y += 18f
        if (headerSubtitle.isNotBlank()) {
            canvas.drawText(headerSubtitle.take(90), 40f, y, subPaint)
            y += 22f
        } else {
            y += 12f
        }

        lines.forEach { rawLine ->
            if (y > pageHeight - 48f) {
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 48f
            }
            canvas.drawText(rawLine.take(86), 40f, y, bodyPaint)
            y += 18f
        }
        doc.finishPage(page)

        val file = File(exportsDir(context), "${filePrefix}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }
}
