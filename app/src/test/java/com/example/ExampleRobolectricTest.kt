package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalPreferencesRepository
import com.example.domain.Business
import com.example.domain.ProfitLossSummary
import com.example.domain.Sale
import com.example.domain.SaleLineItem
import com.example.util.ExportManager
import com.example.worker.ReminderWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app resources contain updated launcher name and named firestore database id`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Khata Stock", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue("Named Firestore database ID should be configured", dbId.isNotBlank())
    }

    @Test
    fun `export manager creates valid CSV report with GST liability separation in cache directory`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val biz = Business(
            id = "biz_1",
            businessName = "Sharma Kirana Store",
            ownerName = "Ramesh Sharma",
            phone = "9876543210",
            gstin = "29ABCDE1234F1Z5"
        )
        val pl = ProfitLossSummary(
            grossSalesPaise = 200_000L,
            discountsPaise = 10_000L,
            returnsPaise = 0L,
            netSalesExTaxPaise = 190_000L,
            taxCollectedPaise = 9_500L,
            cogsPaise = 130_000L,
            grossProfitPaise = 60_000L,
            operatingExpensesPaidPaise = 15_000L,
            unpaidBillsPaise = 5_000L,
            totalOperatingExpensesPaise = 20_000L,
            estimatedNetProfitPaise = 40_000L,
            cashCollectedPaise = 150_000L,
            upiCollectedPaise = 49_500L,
            bankCollectedPaise = 0L,
            otherCollectedPaise = 0L,
            creditSalesAddedPaise = 0L,
            khataPaymentsCollectedPaise = 25_000L,
            supplierPaymentsMadePaise = 40_000L
        )
        val sale = Sale(
            invoiceNumber = "INV-0001",
            customerName = "Anita Verma",
            items = listOf(
                SaleLineItem(
                    productId = "p1",
                    productName = "Basmati Rice",
                    unit = "kg",
                    qtyMilli = 5_000L,
                    unitPricePaise = 10_000L,
                    lineTotalPaise = 50_000L
                )
            ),
            subtotalPaise = 50_000L,
            taxablePaise = 50_000L,
            grandTotalPaise = 50_000L,
            cashPaidPaise = 50_000L,
            saleDateEpochMs = System.currentTimeMillis()
        )

        val csvFile = ExportManager.exportProfitLossCsv(context, biz, "30 Days", pl, listOf(sale))
        assertTrue(csvFile.exists() && csvFile.length() > 0L)
        val csvText = csvFile.readText()
        assertTrue(csvText.contains("Sharma Kirana Store"))
        assertTrue(csvText.contains("29ABCDE1234F1Z5"))
        assertTrue(csvText.contains("GST Collected (Liability)"))
        assertTrue(csvText.contains("Estimated Net Profit"))
        assertTrue(csvText.contains("INV-0001"))
    }

    @Test
    fun `local preferences persist theme mode, accent preset, and business id`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = LocalPreferencesRepository(context)
        repo.setAppearance(
            themeMode = "DARK",
            accentPreset = "TERRACOTTA",
            customAccentHex = "#B45309",
            densityMode = "COMPACT"
        )
        repo.setLastBusinessId("biz_test_123")
        repo.setOnboardingSeen(true)

        val prefs = repo.prefsFlow.first()
        assertEquals("DARK", prefs.themeMode)
        assertEquals("TERRACOTTA", prefs.accentPreset)
        assertEquals("#B45309", prefs.customAccentHex)
        assertEquals("COMPACT", prefs.densityMode)
        assertEquals("biz_test_123", prefs.lastBusinessId)
        assertTrue(prefs.onboardingSeen)
    }

    @Test
    fun `reminder worker ensures notification channel cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ReminderWorker.ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(nm.getNotificationChannel(ReminderWorker.CHANNEL_ID))
    }

    @Test
    fun `local media manager handles missing files gracefully and deletes owned local copies`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missing = com.example.util.LocalMediaAndBackupManager.resolveExistingLocalImage("/nonexistent/path/logo.jpg")
        assertEquals(null, missing)

        // Write a temp source file and copy via content URI
        val tempSrc = java.io.File(context.cacheDir, "sample_logo.jpg")
        tempSrc.writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        val uri = android.net.Uri.fromFile(tempSrc)
        val copiedPath = com.example.util.LocalMediaAndBackupManager
            .copyPickedImageToAppStorage(context, uri, "logo_test")
            .getOrThrow()

        val resolved = com.example.util.LocalMediaAndBackupManager.resolveExistingLocalImage(copiedPath)
        assertNotNull(resolved)
        assertTrue(resolved!!.exists())

        com.example.util.LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, copiedPath)
        assertEquals(null, com.example.util.LocalMediaAndBackupManager.resolveExistingLocalImage(copiedPath))
    }

    @Test
    fun `local json backup round-trips business records and rejects invalid schema versions`() {
        val biz = Business(
            id = "biz_1",
            businessName = "Patel Kirana",
            ownerName = "Kishore Patel",
            phone = "9876543210",
            gstin = "24ABCDE1234F1Z5"
        )
        val customers = listOf(
            com.example.domain.Customer(
                id = "c1",
                fullName = "Raju Bhai",
                mobile = "9876501234",
                currentBalancePaise = 45_000L
            )
        )
        val products = listOf(
            com.example.domain.Product(
                id = "p1",
                name = "Toor Dal 1kg",
                avgCostPaise = 12_000L,
                sellingPricePaise = 14_500L,
                stockMilli = 15_000L,
                unit = "kg"
            )
        )
        val suppliers = listOf(
            com.example.domain.Supplier(id = "s1", name = "Shree Grain Agency", phone = "9820012345")
        )
        val expenses = listOf(
            com.example.domain.Expense(
                id = "e1",
                amountPaise = 50_000L,
                category = "Rent",
                paymentMethod = "UPI",
                paidStatus = "PAID",
                description = "Shop Rent",
                expenseDateEpochMs = 1_700_000_000_000L
            )
        )
        val templates = listOf(
            com.example.domain.MessageTemplate(
                id = "t1",
                templateKey = "payment_reminder",
                title = "Payment Reminder",
                body = "Namaste {customer_name}, due {outstanding_amount}."
            )
        )

        val json = com.example.util.LocalMediaAndBackupManager.buildBusinessBackupJson(
            business = biz,
            customers = customers,
            products = products,
            suppliers = suppliers,
            expenses = expenses,
            templates = templates
        )
        val parsed = com.example.util.LocalMediaAndBackupManager.parseAndValidateBackupJson(json).getOrThrow()
        assertEquals("Patel Kirana", parsed.businessName)
        assertEquals(1, parsed.customers.size)
        assertEquals(45_000L, parsed.customers.first().openingBalancePaise)
        assertEquals(1, parsed.products.size)
        assertEquals("Toor Dal 1kg", parsed.products.first().name)
        assertEquals(1, parsed.suppliers.size)
        assertEquals(1, parsed.expenses.size)
        assertEquals(1, parsed.templates.size)

        val invalidRes = com.example.util.LocalMediaAndBackupManager.parseAndValidateBackupJson("""{"schemaVersion":999}""")
        assertTrue(invalidRes.isFailure)
    }

    @Test
    fun `statement and report exporter generates verified PDF, Markdown, Plain Text, CSV, and JSON locally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val biz = Business(
            id = "biz_export",
            businessName = "Shree Balaji Kirana",
            ownerName = "Mahesh Gupta",
            phone = "9876543210",
            city = "Bengaluru",
            state = "Karnataka",
            pinCode = "560001"
        )
        val cust = com.example.domain.Customer(
            id = "c_exp",
            fullName = "Arjun Kumar",
            mobile = "9900112233",
            address = "MG Road"
        )
        val now = 1_700_000_000_000L
        val txs = listOf(
            com.example.domain.CustomerTransaction(
                id = "t1",
                customerId = "c_exp",
                type = com.example.domain.LedgerTxType.UDHAAR.name,
                amountPaise = 42_000L,
                signedDeltaPaise = 42_000L,
                cycleNumber = 1,
                transactionDateEpochMs = now,
                items = listOf(
                    com.example.domain.UdhaarLineItem(
                        lineId = "li1",
                        name = "Sona Masoori Rice",
                        qtyMilli = 5_000L,
                        unit = "kg",
                        unitPricePaise = 6_400L,
                        lineTotalPaise = 32_000L
                    ),
                    com.example.domain.UdhaarLineItem(
                        lineId = "li2",
                        name = "Toor Dal",
                        qtyMilli = 1_000L,
                        unit = "kg",
                        unitPricePaise = 10_000L,
                        lineTotalPaise = 10_000L
                    )
                )
            ),
            com.example.domain.CustomerTransaction(
                id = "t2",
                customerId = "c_exp",
                type = com.example.domain.LedgerTxType.PARTIAL_PAYMENT.name,
                amountPaise = 20_000L,
                signedDeltaPaise = -20_000L,
                cycleNumber = 1,
                paymentMethod = "UPI",
                allocationMode = "FIFO",
                allocations = listOf(
                    com.example.domain.PaymentAllocationItem(
                        targetTxId = "t1",
                        targetLineId = "li1",
                        targetLabel = "Sona Masoori Rice",
                        allocatedPaise = 20_000L
                    )
                ),
                transactionDateEpochMs = now + 86_400_000L
            )
        )
        val report = com.example.domain.UdhaarCycleEngine.computeCustomerCycles(cust, txs, now + 2 * 86_400_000L)

        // Customer Statements in all 5 formats
        com.example.util.StatementExportFormat.entries.forEach { fmt ->
            val file = com.example.util.StatementAndReportExporter.generateCustomerStatementFile(
                context = context,
                business = biz,
                customer = cust,
                transactions = txs,
                cycleReport = report,
                scope = com.example.util.StatementScope.CurrentOpenCycle,
                includeContactDetails = true,
                format = fmt
            )
            assertTrue("Customer statement ${fmt.name} file must exist and be non-empty", file.exists() && file.length() > 0L)
            if (fmt != com.example.util.StatementExportFormat.PDF) {
                val txt = file.readText()
                assertTrue("${fmt.name} should contain shop name", txt.contains("Shree Balaji Kirana"))
                assertTrue("${fmt.name} should contain customer name", txt.contains("Arjun Kumar"))
                assertTrue("${fmt.name} should contain line item name", txt.contains("Sona Masoori Rice"))
            }
        }

        // Out-of-Stock / To-Buy Checklist in PDF, CSV, Markdown, Plain Text
        val products = listOf(
            com.example.domain.Product(
                id = "p1",
                name = "Sunflower Oil 1L",
                category = "Grocery",
                stockMilli = 0L,
                minStockMilli = 5_000L,
                targetStockMilli = 20_000L,
                unit = "ltr",
                purchaseCostPaise = 12_500L,
                sellingPricePaise = 14_500L,
                preferredSupplierName = "Metro Distributors"
            )
        )
        val restocks = listOf(
            com.example.domain.RestockItem(
                id = "r1",
                name = "Detergent 1kg",
                requestedQtyMilli = 10_000L,
                remainingQtyMilli = 10_000L,
                unit = "pcs",
                supplierName = "Metro Distributors"
            )
        )
        listOf(
            com.example.util.StatementExportFormat.PDF,
            com.example.util.StatementExportFormat.CSV,
            com.example.util.StatementExportFormat.MARKDOWN,
            com.example.util.StatementExportFormat.PLAIN_TEXT
        ).forEach { fmt ->
            val f = com.example.util.StatementAndReportExporter.generateOutOfStockToBuyFile(
                context = context,
                business = biz,
                restockItems = restocks,
                outOfStockProducts = products,
                lowStockProducts = emptyList(),
                format = fmt
            )
            assertTrue("To-Buy ${fmt.name} must exist and be non-empty", f.exists() && f.length() > 0L)
            if (fmt != com.example.util.StatementExportFormat.PDF) {
                val content = f.readText()
                assertTrue(content.contains("Sunflower Oil 1L"))
                assertTrue(content.contains("Detergent 1kg"))
            }
        }

        // Purchase History & Stock Reports in PDF + JSON + CSV
        val po = com.example.domain.PurchaseOrder(
            id = "po_1",
            orderNumber = "PO-2026-001",
            supplierName = "Metro Distributors",
            orderDateEpochMs = now,
            totalPaise = 125_000L,
            paidPaise = 100_000L,
            status = "RECEIVED",
            items = listOf(
                com.example.domain.PurchaseOrderItem(
                    productId = "p1",
                    productName = "Sunflower Oil 1L",
                    orderedQtyMilli = 10_000L,
                    receivedQtyMilli = 10_000L,
                    unit = "ltr",
                    unitCostPaise = 12_500L,
                    lineTotalPaise = 125_000L
                )
            )
        )
        val poJson = com.example.util.StatementAndReportExporter.generatePurchaseHistoryFile(
            context = context,
            business = biz,
            purchaseOrders = listOf(po),
            supplierFilterName = null,
            format = com.example.util.StatementExportFormat.JSON
        )
        assertTrue(poJson.exists() && poJson.readText().contains("PO-2026-001"))

        val stockPdf = com.example.util.StatementAndReportExporter.generateStockReportFile(
            context = context,
            business = biz,
            products = products,
            movements = emptyList(),
            kind = com.example.util.StockReportKind.OUT_OF_STOCK,
            format = com.example.util.StatementExportFormat.PDF
        )
        assertTrue(stockPdf.exists() && stockPdf.length() > 0L)
    }
}

