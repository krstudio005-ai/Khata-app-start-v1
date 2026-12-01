package com.example

import com.example.data.AccountLinkResult
import com.example.data.AuthLinkGateway
import com.example.data.AuthProviderKind
import com.example.data.AuthValidation
import com.example.data.GuestAccountUpgradeCoordinator
import com.example.domain.CartEntry
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.Expense
import com.example.domain.InsightCategory
import com.example.domain.InsightSeverity
import com.example.domain.InventoryCostingEngine
import com.example.domain.LedgerCalculator
import com.example.domain.LedgerTxType
import com.example.domain.LocalBusinessInsightsEngine
import com.example.domain.Product
import com.example.domain.ProfitLossSummary
import com.example.domain.PurchaseOrder
import com.example.domain.PurchaseOrderItem
import com.example.domain.PurchaseStatus
import com.example.domain.Sale
import com.example.domain.SalePaymentStatus
import com.example.domain.SalesFinanceCalculator
import com.example.domain.StockQuantity
import com.example.domain.WhatsAppEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import com.example.domain.CustomerFormValidator
import com.example.domain.ExpenseRecurrenceType
import com.example.domain.ManualProfitEntry
import com.example.domain.ProductCsvEngine
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.ProfitPeriod
import com.example.domain.RecurringExpenseEngine
import com.example.domain.RestockMatchingEngine
import com.example.domain.SaleLineItem
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainAccountingTests {

    // =========================================================================
    // 1. CURRENCY & INDIAN GROUPING EXACT INTEGER PAISE TESTS
    // =========================================================================

    @Test
    fun `currency formatter applies Indian grouping and exact paise`() {
        assertEquals("₹0", CurrencyFormatter.formatInr(0L))
        assertEquals("₹999", CurrencyFormatter.formatInr(99_900L))
        assertEquals("₹1,000", CurrencyFormatter.formatInr(100_000L))
        assertEquals("₹1,25,000", CurrencyFormatter.formatInr(12_500_000L))
        assertEquals("₹12,34,567.89", CurrencyFormatter.formatInr(123_456_789L))
        assertEquals("-₹500.50", CurrencyFormatter.formatInr(-50_050L))
        assertEquals("+₹250", CurrencyFormatter.formatInr(25_000L, showSign = true))
    }

    @Test
    fun `currency parser converts decimal strings to exact paise without float drift`() {
        assertEquals(1999L, CurrencyFormatter.parseRupeesToPaise("19.99"))
        assertEquals(125_050L, CurrencyFormatter.parseRupeesToPaise("₹1,250.50"))
        assertEquals(10_000L, CurrencyFormatter.parseRupeesToPaise("100"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("-50", allowNegative = false))
        assertEquals(-5_000L, CurrencyFormatter.parseRupeesToPaise("-50", allowNegative = true))
        assertNull(CurrencyFormatter.parseRupeesToPaise("abc"))
    }

    // =========================================================================
    // 2. CUSTOMER UDHAAR LEDGER, SETTLEMENT, ADVANCE, REVERSAL & RECONCILIATION
    // =========================================================================

    @Test
    fun `customer ledger handles udhaar, partial payment, full settlement, overpayment advance, and reversal`() {
        // Opening balance 0 -> add ₹1,000 Udhaar
        val r1 = LedgerCalculator.applyTransaction(0L, LedgerTxType.UDHAAR, 100_000L)
        assertEquals(LedgerTxType.UDHAAR, r1.effectiveType)
        assertEquals(100_000L, r1.newBalancePaise)
        assertEquals(100_000L, r1.signedDeltaPaise)

        // Partial payment ₹400 -> ₹600 remaining
        val r2 = LedgerCalculator.applyTransaction(r1.newBalancePaise, LedgerTxType.PAYMENT_RECEIVED, 40_000L)
        assertEquals(LedgerTxType.PARTIAL_PAYMENT, r2.effectiveType)
        assertEquals(60_000L, r2.newBalancePaise)
        assertEquals(-40_000L, r2.signedDeltaPaise)
        assertEquals(0L, r2.advanceCreatedPaise)

        // Full settlement ₹600 -> ₹0
        val r3 = LedgerCalculator.applyTransaction(r2.newBalancePaise, LedgerTxType.PAYMENT_RECEIVED, 60_000L)
        assertEquals(LedgerTxType.FULL_SETTLEMENT, r3.effectiveType)
        assertEquals(0L, r3.newBalancePaise)

        // Add ₹300 Udhaar, then overpay ₹500 -> -₹200 customer advance
        val r4 = LedgerCalculator.applyTransaction(r3.newBalancePaise, LedgerTxType.UDHAAR, 30_000L)
        val r5 = LedgerCalculator.applyTransaction(r4.newBalancePaise, LedgerTxType.PAYMENT_RECEIVED, 50_000L)
        assertEquals(LedgerTxType.CUSTOMER_ADVANCE, r5.effectiveType)
        assertEquals(-20_000L, r5.newBalancePaise)
        assertEquals(20_000L, r5.advanceCreatedPaise)

        // Auditable reversal of the ₹500 overpayment restores balance to +₹300
        val rev = LedgerCalculator.buildReversal(r5.newBalancePaise, r5.signedDeltaPaise)
        assertEquals(LedgerTxType.REVERSAL, rev.effectiveType)
        assertEquals(50_000L, rev.signedDeltaPaise)
        assertEquals(30_000L, rev.newBalancePaise)
    }

    @Test
    fun `ledger reconciliation and running balances match chronological sequence`() {
        val opening = 50_000L // ₹500 opening due
        val txs = listOf(
            CustomerTransaction(id = "t2", signedDeltaPaise = -20_000L, amountPaise = 20_000L, transactionDateEpochMs = 2000L),
            CustomerTransaction(id = "t1", signedDeltaPaise = 30_000L, amountPaise = 30_000L, transactionDateEpochMs = 1000L),
            CustomerTransaction(id = "t3", signedDeltaPaise = 10_000L, amountPaise = 10_000L, transactionDateEpochMs = 3000L)
        )
        assertEquals(70_000L, LedgerCalculator.reconcileBalance(opening, txs))

        val running = LedgerCalculator.computeRunningBalances(opening, txs)
        assertEquals(listOf("t1", "t2", "t3"), running.map { it.first.id })
        assertEquals(listOf(80_000L, 60_000L, 70_000L), running.map { it.second })
    }

    // =========================================================================
    // 3. INVENTORY, MILLI-UNITS, MWAC COSTING, DELIVERY RECEIPTS & REFILL
    // =========================================================================

    @Test
    fun `stock quantity parses, formats, converts compatible units, and rejects incompatible units`() {
        assertEquals(500L, StockQuantity.parseToMilli("0.5"))
        assertEquals("0.5 kg", StockQuantity.format(500L, "kg"))
        assertEquals("12 pcs", StockQuantity.format(12_000L, "pcs"))

        assertEquals(2_500_000L, StockQuantity.convert(2_500L, "kg", "g"))
        assertEquals(2_000L, StockQuantity.convert(2_000_000L, "ml", "L"))
        assertEquals(24_000L, StockQuantity.convert(2_000L, "dozen", "pcs"))

        var threw = false
        try {
            StockQuantity.convert(1_000L, "kg", "L")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Incompatible unit conversion kg -> L must throw", threw)
    }

    @Test
    fun `moving weighted average costing computes exact unit cost and excludes damaged or rejected goods`() {
        // 10 kg at ₹100/kg + 10 kg at ₹140/kg -> ₹120/kg
        val avg1 = InventoryCostingEngine.computeMovingWeightedAverageCostPaise(
            currentStockMilli = 10_000L,
            currentAvgCostPaise = 10_000L,
            acceptedReceiptMilli = 10_000L,
            receiptUnitCostPaise = 14_000L
        )
        assertEquals(12_000L, avg1)

        // Delivery receipt: ordered 20, accepted 10, damaged 4, rejected 2
        val prod = Product(id = "p1", name = "Atta", stockMilli = 10_000L, avgCostPaise = 10_000L, unit = "kg")
        val poItem = PurchaseOrderItem(
            productId = "p1",
            productName = "Atta",
            unit = "kg",
            orderedQtyMilli = 20_000L,
            unitCostPaise = 14_000L,
            lineTotalPaise = 280_000L
        )
        val outcome = InventoryCostingEngine.applyReceiptLine(
            product = prod,
            poItem = poItem,
            acceptedQtyMilli = 10_000L,
            damagedQtyMilli = 4_000L,
            rejectedQtyMilli = 2_000L
        )
        // Stock increases ONLY by accepted 10 kg (10 + 10 = 20 kg), NOT 16 kg!
        assertEquals(20_000L, outcome.updatedStockMilli)
        assertEquals(12_000L, outcome.updatedAvgCostPaise)
        assertEquals(10_000L, outcome.updatedItem.receivedQtyMilli)
        assertEquals(4_000L, outcome.updatedItem.damagedQtyMilli)
        assertEquals(2_000L, outcome.updatedItem.rejectedQtyMilli)
    }

    @Test
    fun `smart refill planner subtracts on-hand stock and open pending purchase orders`() {
        val product = Product(
            id = "p_oil",
            name = "Mustard Oil",
            stockMilli = 5_000L,
            minStockMilli = 8_000L,
            targetStockMilli = 25_000L,
            unit = "L"
        )
        val openPo = PurchaseOrder(
            id = "po1",
            status = PurchaseStatus.PARTIALLY_RECEIVED.name,
            items = listOf(
                PurchaseOrderItem(
                    productId = "p_oil",
                    orderedQtyMilli = 12_000L,
                    receivedQtyMilli = 4_000L // 8 L still pending
                )
            )
        )
        val cancelledPo = PurchaseOrder(
            id = "po2",
            status = PurchaseStatus.CANCELLED.name,
            items = listOf(
                PurchaseOrderItem(productId = "p_oil", orderedQtyMilli = 50_000L, receivedQtyMilli = 0L)
            )
        )
        val suggestion = InventoryCostingEngine.suggestRefill(product, listOf(openPo, cancelledPo))
        // Target 25 - On-hand 5 - Pending 8 = 12 L suggested (cancelled PO ignored)
        assertEquals(8_000L, suggestion.pendingOrderedMilli)
        assertEquals(12_000L, suggestion.suggestedQtyMilli)
    }

    // =========================================================================
    // 4. SALES CART, GST SEPARATION, RETURNS & TRUTHFUL P&L
    // =========================================================================

    @Test
    fun `sales cart calculates item discounts, order discounts, GST separation, and COGS accurately`() {
        val rice = Product(
            id = "p_rice",
            name = "Basmati Rice",
            avgCostPaise = 8_000L, // ₹80/kg cost
            sellingPricePaise = 10_000L, // ₹100/kg selling
            taxRateBps = 500L, // 5% GST
            unit = "kg"
        )
        val calc = SalesFinanceCalculator.calculateCart(
            cart = listOf(CartEntry(product = rice, qtyMilli = 2_000L, lineDiscountPaise = 1_000L)), // 2kg = ₹200 - ₹10 = ₹190
            orderDiscountPaise = 1_000L // additional ₹10 order discount -> ₹180 taxable
        )
        assertEquals(20_000L, calc.subtotalPaise)
        assertEquals(2_000L, calc.discountPaise)
        assertEquals(18_000L, calc.taxablePaise)
        assertEquals(900L, calc.taxPaise) // 5% of ₹180 = ₹9
        assertEquals(18_900L, calc.grandTotalPaise)
        assertEquals(16_000L, calc.cogsPaise) // 2kg * ₹80 = ₹160

        assertEquals(SalePaymentStatus.PAID, SalesFinanceCalculator.determinePaymentStatus(18_900L, 18_900L, 0L))
        assertEquals(SalePaymentStatus.PARTIAL, SalesFinanceCalculator.determinePaymentStatus(18_900L, 10_000L, 8_900L))
        assertEquals(SalePaymentStatus.CREDIT, SalesFinanceCalculator.determinePaymentStatus(18_900L, 0L, 18_900L))
    }

    @Test
    fun `profit and loss excludes GST from revenue and separates credit from cash inflow`() {
        val cashSale = Sale(
            subtotalPaise = 100_000L, // ₹1,000
            discountPaise = 0L,
            taxablePaise = 100_000L,
            taxPaise = 18_000L, // ₹180 GST (must NOT be profit)
            grandTotalPaise = 118_000L,
            cogsPaise = 70_000L, // ₹700 COGS
            cashPaidPaise = 118_000L,
            creditAmountPaise = 0L
        )
        val creditSale = Sale(
            subtotalPaise = 50_000L, // ₹500
            discountPaise = 0L,
            taxablePaise = 50_000L,
            taxPaise = 0L,
            grandTotalPaise = 50_000L,
            cogsPaise = 35_000L,
            cashPaidPaise = 0L,
            creditAmountPaise = 50_000L // Udhaar — NOT cash inflow!
        )
        val creditPo = PurchaseOrder(
            status = PurchaseStatus.RECEIVED.name,
            totalPaise = 80_000L,
            paidPaise = 20_000L, // Only ₹200 paid to supplier
            payablePaise = 60_000L
        )
        val expenses = listOf(
            Expense(amountPaise = 10_000L, paidStatus = "PAID"),
            Expense(amountPaise = 5_000L, paidStatus = "UNPAID_BILL")
        )
        val khataPayment = CustomerTransaction(
            type = LedgerTxType.PARTIAL_PAYMENT.name,
            amountPaise = 15_000L,
            signedDeltaPaise = -15_000L
        )

        val pl = SalesFinanceCalculator.computeProfitLoss(
            sales = listOf(cashSale, creditSale),
            customerTransactions = listOf(khataPayment),
            purchases = listOf(creditPo),
            expenses = expenses
        )

        // Net Sales (ex-GST) = ₹1,000 + ₹500 = ₹1,500 (GST ₹180 excluded!)
        assertEquals(150_000L, pl.netSalesExTaxPaise)
        assertEquals(18_000L, pl.taxCollectedPaise)
        // COGS = ₹700 + ₹350 = ₹1,050; Gross Profit = ₹450
        assertEquals(105_000L, pl.cogsPaise)
        assertEquals(45_000L, pl.grossProfitPaise)
        // Expenses: Paid ₹100 + Unpaid ₹50 = ₹150 -> Estimated Net Profit = ₹300
        assertEquals(10_000L, pl.operatingExpensesPaidPaise)
        assertEquals(5_000L, pl.unpaidBillsPaise)
        assertEquals(30_000L, pl.estimatedNetProfitPaise)
        // Cash Inflow = Cash Sale ₹1,180 + Khata Payment ₹150 = ₹1,330 (excludes ₹500 Udhaar credit!)
        assertEquals(133_000L, pl.totalCashInflowPaise)
        assertEquals(50_000L, pl.creditSalesAddedPaise)
        // Supplier cash paid = ₹200 (excludes ₹600 credit payable)
        assertEquals(20_000L, pl.supplierPaymentsMadePaise)
    }

    // =========================================================================
    // 5. WHATSAPP CLICK-TO-CHAT, PHONE NORMALIZATION & TEMPLATE ENGINE
    // =========================================================================

    @Test
    fun `whatsapp phone normalization handles Indian formats and rejects invalid numbers`() {
        assertEquals("919876543210", WhatsAppEngine.normalizePhoneNumber("9876543210"))
        assertEquals("919876543210", WhatsAppEngine.normalizePhoneNumber("09876543210"))
        assertEquals("919876543210", WhatsAppEngine.normalizePhoneNumber("+91 98765-43210"))
        assertNull(WhatsAppEngine.normalizePhoneNumber("12345"))
        assertNull(WhatsAppEngine.normalizePhoneNumber("   "))
    }

    @Test
    fun `whatsapp template rendering and url encoding work cleanly with default multilingual templates`() = runBlocking {
        assertEquals(12, WhatsAppEngine.defaultTemplates.size)

        val tpl = WhatsAppEngine.defaultTemplates.first { it.key == "payment_reminder" }
        val rendered = WhatsAppEngine.renderTemplate(
            templateBody = tpl.body,
            customerName = "Ramesh Sharma",
            businessName = "Gupta Kirana",
            outstandingAmount = "₹1,250",
            transactionDate = "30 Nov 2026",
            businessPhone = "9876543210"
        )
        assertTrue(rendered.contains("Ramesh Sharma"))
        assertTrue(rendered.contains("Gupta Kirana"))
        assertTrue(rendered.contains("₹1,250"))

        val url = WhatsAppEngine.buildClickToChatUrl("9876543210", rendered)
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://wa.me/919876543210?text="))
        assertTrue(!url.contains(" "))
    }

    @Test
    fun `whatsapp manual batch queue skips opted-out and invalid-phone customers cleanly`() {
        val tpl = WhatsAppEngine.defaultTemplates.first { it.key == "payment_reminder" }.body
        val customers = listOf(
            Customer(id = "c1", fullName = "Asha Devi", mobile = "9876543210", currentBalancePaise = 120_000L, whatsappOptOut = false),
            Customer(id = "c2", fullName = "Opted Out User", mobile = "9876500000", currentBalancePaise = 80_000L, whatsappOptOut = true),
            Customer(id = "c3", fullName = "No Phone User", mobile = "123", currentBalancePaise = 50_000L, whatsappOptOut = false),
            Customer(id = "c4", fullName = "Settled User", mobile = "9999988888", currentBalancePaise = 0L, whatsappOptOut = false)
        )
        val queue = WhatsAppEngine.buildManualBatchQueue(
            customers = customers,
            templateBody = tpl,
            businessName = "Gupta Kirana",
            businessPhone = "9876543210",
            dateLabel = "30 Nov 2026"
        )
        assertEquals(1, queue.entries.size)
        assertEquals("c1", queue.entries.first().customerId)
        assertEquals("919876543210", queue.entries.first().normalizedPhone)
        assertTrue(queue.entries.first().draftMessage.contains("₹1,200"))
        assertEquals(1, queue.skippedOptOutCount)
        assertEquals(1, queue.skippedMissingPhoneCount)
    }

    // =========================================================================
    // 6. DETERMINISTIC ZERO-COST LOCAL BUSINESS INSIGHTS ENGINE
    // =========================================================================

    @Test
    fun `local business insights engine generates deterministic zero-cost insights`() {
        val now = 1_750_000_000_000L
        val currentPl = ProfitLossSummary(
            grossSalesPaise = 500_000L,
            discountsPaise = 10_000L,
            returnsPaise = 0L,
            netSalesExTaxPaise = 490_000L,
            taxCollectedPaise = 24_500L,
            cogsPaise = 350_000L,
            grossProfitPaise = 140_000L,
            operatingExpensesPaidPaise = 20_000L,
            unpaidBillsPaise = 15_000L,
            totalOperatingExpensesPaise = 35_000L,
            estimatedNetProfitPaise = 105_000L,
            cashCollectedPaise = 200_000L,
            upiCollectedPaise = 50_000L,
            bankCollectedPaise = 0L,
            otherCollectedPaise = 0L,
            creditSalesAddedPaise = 264_500L,
            khataPaymentsCollectedPaise = 30_000L,
            supplierPaymentsMadePaise = 100_000L
        )
        val prevPl = currentPl.copy(netSalesExTaxPaise = 400_000L)
        val overdueCust = Customer(
            id = "c_od",
            fullName = "Ramesh Traders",
            currentBalancePaise = 150_000L,
            dueDateEpochMs = now - 86_400_000L
        )
        val outProduct = Product(
            id = "p_out",
            name = "Sugar 1kg",
            stockMilli = 0L,
            minStockMilli = 10_000L,
            targetStockMilli = 50_000L,
            unit = "kg"
        )
        val refill = InventoryCostingEngine.suggestRefill(outProduct, emptyList())

        val cards = LocalBusinessInsightsEngine.generateInsights(
            businessName = "Sharma Kirana",
            periodLabel = "30 Days",
            currentPl = currentPl,
            previousPl = prevPl,
            customers = listOf(overdueCust),
            products = listOf(outProduct),
            refillSuggestions = listOf(refill),
            nowEpochMs = now
        )

        assertTrue(cards.any { it.id == "sales_comparison" && it.severity == InsightSeverity.POSITIVE })
        assertTrue(cards.any { it.id == "overdue_udhaar" && it.severity == InsightSeverity.URGENT })
        assertTrue(cards.any { it.id == "credit_share_high" && it.category == InsightCategory.COLLECTIONS })
        assertTrue(cards.any { it.id == "stock_refill_alert" && it.severity == InsightSeverity.URGENT })
        assertTrue(cards.any { it.id == "gross_margin" && it.actionHint.contains("GST") })
        assertTrue(cards.any { it.id == "unpaid_bills" })
    }

    // =========================================================================
    // 7. AUTH VALIDATION & UID-PRESERVING GUEST ACCOUNT UPGRADE
    // =========================================================================

    @Test
    fun `auth validation catches malformed emails and short passwords`() {
        assertNull(AuthValidation.validateEmail("owner@kiranashop.in"))
        assertNotNull(AuthValidation.validateEmail("not-an-email"))
        assertNotNull(AuthValidation.validateEmail("   "))
        assertNull(AuthValidation.validatePassword("Secret123", isSignUp = true))
        assertNotNull(AuthValidation.validatePassword("12345", isSignUp = true))
        assertNotNull(AuthValidation.validatePassword("", isSignUp = false))
    }

    @Test
    fun `guest upgrade preserves exact Firebase UID on email and google linking and never merges conflicts`() = runBlocking {
        val guestUid = "guest_uid_preserved_001"
        var syncedUid: String? = null
        var syncedEmail: String? = null

        val fakeGateway = object : AuthLinkGateway {
            var shouldCollide = false
            override fun currentUid(): String = guestUid
            override fun isCurrentUserAnonymous(): Boolean = true

            override suspend fun linkEmailCredential(email: String, password: String, displayName: String?): AccountLinkResult {
                if (shouldCollide) {
                    return AccountLinkResult.ConflictAlreadyInUse("Email & Password", "Email already in use")
                }
                return AccountLinkResult.Success(guestUid, displayName ?: "Owner", email, AuthProviderKind.EMAIL_PASSWORD)
            }

            override suspend fun linkGoogleIdToken(idToken: String): AccountLinkResult {
                if (shouldCollide) {
                    return AccountLinkResult.ConflictAlreadyInUse("Google", "Google account already linked")
                }
                return AccountLinkResult.Success(guestUid, "Google Owner", "owner@gmail.com", AuthProviderKind.GOOGLE)
            }
        }

        val coordinator = GuestAccountUpgradeCoordinator(fakeGateway) { uid, _, email ->
            syncedUid = uid
            syncedEmail = email
        }

        // 1. Email link preserves UID & syncs profile
        val emailRes = coordinator.upgradeWithEmail("shop@example.com", "StrongPass1", "Sharma Ji")
        assertTrue(emailRes is AccountLinkResult.Success)
        assertEquals(guestUid, (emailRes as AccountLinkResult.Success).uid)
        assertEquals(guestUid, syncedUid)
        assertEquals("shop@example.com", syncedEmail)

        // 2. Google link preserves UID
        syncedUid = null
        val googleRes = coordinator.upgradeWithGoogleIdToken("valid_google_id_token")
        assertTrue(googleRes is AccountLinkResult.Success)
        assertEquals(guestUid, (googleRes as AccountLinkResult.Success).uid)
        assertEquals(guestUid, syncedUid)

        // 3. Collision returns ConflictAlreadyInUse and NEVER calls profile sync or overwrites data
        syncedUid = null
        fakeGateway.shouldCollide = true
        val conflictRes = coordinator.upgradeWithGoogleIdToken("existing_account_token")
        assertTrue(conflictRes is AccountLinkResult.ConflictAlreadyInUse)
        assertNull(syncedUid)
        assertFalse(conflictRes is AccountLinkResult.Success)
    }

    // =========================================================================
    // 8. REDESIGNED PROFIT ANALYTICS, HEATMAP, RECURRING EXPENSES,
    //    CUSTOMER VALIDATION, SMART STOCK MATCHING & PRODUCT CSV
    // =========================================================================

    @Test
    fun `profit analytics keeps calculated profit and manual profit strictly separate and detects incomplete data`() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 11, 0, 0)
        }
        val todayNoon = cal.timeInMillis
        val window = ProfitAnalyticsEngine.windowFor(ProfitPeriod.TODAY, nowMs = todayNoon, timeZone = tz)

        val saleWithCost = Sale(
            id = "s1",
            grandTotalPaise = 105_000L, // ₹1,050 incl ₹50 GST
            taxPaise = 5_000L,
            cogsPaise = 70_000L,
            saleDateEpochMs = todayNoon,
            items = listOf(SaleLineItem(productName = "Atta", unitPricePaise = 100_000L, unitCostPaise = 70_000L))
        )
        val expense = Expense(
            id = "e1",
            amountPaise = 10_000L, // ₹100
            expenseDateEpochMs = todayNoon
        )
        val manual = ManualProfitEntry(
            id = "m1",
            dateEpochMs = todayNoon,
            amountPaise = 50_000L, // ₹500 manual record
            description = "Manual daily register"
        )

        val bd = ProfitAnalyticsEngine.computeBreakdown(window, listOf(saleWithCost), listOf(expense), listOf(manual))
        // Calculated net profit = (1000 - 700) - 100 = ₹200 (20_000 paise)
        assertEquals(20_000L, bd.calculatedNetProfitPaise)
        // Manual profit kept strictly separate (never double-counted into calculated profit!)
        assertEquals(50_000L, bd.manualProfitPaise)
        assertEquals(20_000L, bd.primaryDisplayPaise)
        assertFalse(bd.isCalculatedIncomplete)

        // When only manual entries exist, primary displays manual with explicit Manual label
        val manualOnly = ProfitAnalyticsEngine.computeBreakdown(window, emptyList(), emptyList(), listOf(manual))
        assertEquals(50_000L, manualOnly.primaryDisplayPaise)
        assertEquals("Manual Record", manualOnly.primarySourceLabel)

        // When a sale is missing unit cost, breakdown flags incomplete transparently
        val missingCostSale = saleWithCost.copy(
            items = listOf(SaleLineItem(productName = "Loose Item", unitPricePaise = 50_000L, unitCostPaise = 0L))
        )
        val incompleteBd = ProfitAnalyticsEngine.computeBreakdown(window, listOf(missingCostSale), emptyList(), emptyList())
        assertTrue(incompleteBd.isCalculatedIncomplete)
        assertNotNull(incompleteBd.incompleteReason)
    }

    @Test
    fun `profit heatmap generates monthly, weekly, and yearly cells with neutral empty days`() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val day5 = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 5, 14, 0, 0)
        }.timeInMillis
        val day6 = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 6, 14, 0, 0)
        }.timeInMillis

        val profitSale = Sale(id = "s_pos", grandTotalPaise = 100_000L, cogsPaise = 60_000L, saleDateEpochMs = day5)
        val lossExpense = Expense(id = "e_neg", amountPaise = 30_000L, expenseDateEpochMs = day6)

        val monthly = ProfitAnalyticsEngine.buildMonthlyHeatmap(2026, Calendar.NOVEMBER, listOf(profitSale), listOf(lossExpense), emptyList(), tz)
        assertEquals(30, monthly.size)
        val cell5 = monthly[4]
        val cell6 = monthly[5]
        val cell1 = monthly[0]
        assertTrue("Profit day should have positive intensity", cell5.intensityLevel > 0)
        assertTrue("Loss day should have negative intensity", cell6.intensityLevel < 0)
        assertEquals("Empty day must stay neutral (level 0)", 0, cell1.intensityLevel)

        val weekly = ProfitAnalyticsEngine.buildWeeklyHeatmap(day5, listOf(profitSale), listOf(lossExpense), emptyList(), tz)
        assertEquals(7, weekly.size)

        val yearly = ProfitAnalyticsEngine.buildYearlyHeatmap(2026, listOf(profitSale), listOf(lossExpense), emptyList(), tz)
        assertEquals(12, yearly.size)
        assertEquals(40_000L - 30_000L, yearly[Calendar.NOVEMBER].calculatedProfitPaise)
    }

    @Test
    fun `recurring expense engine generates deterministic non-duplicating occurrences and respects cancellation`() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val day1 = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.OCTOBER, 1, 9, 0, 0)
        }.timeInMillis
        val nov1 = RecurringExpenseEngine.advanceDate(day1, ExpenseRecurrenceType.MONTHLY, null, tz)
        val dec5 = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 5, 9, 0, 0)
        }.timeInMillis

        val rentTemplate = Expense(
            id = "exp_rent_001",
            amountPaise = 1_500_000L,
            category = "Rent",
            description = "Shop Rent",
            expenseDateEpochMs = day1,
            recurrenceType = ExpenseRecurrenceType.MONTHLY.name,
            recurrenceActive = true,
            recurrenceStartEpochMs = day1,
            nextDueDateEpochMs = nov1
        )

        val due1 = RecurringExpenseEngine.computeDueOccurrences(listOf(rentTemplate), nowMs = dec5, timeZone = tz)
        assertEquals(2, due1.size) // Nov 1 and Dec 1

        // Re-running with materialized occurrences present produces zero duplicates
        val materialized = due1.map {
            Expense(id = it.deterministicId, parentRecurrenceId = rentTemplate.id, expenseDateEpochMs = it.occurrenceEpochMs)
        }
        val due2 = RecurringExpenseEngine.computeDueOccurrences(listOf(rentTemplate) + materialized, nowMs = dec5, timeZone = tz)
        assertEquals(0, due2.size)

        // Cancelled recurrence generates no future occurrences
        val cancelled = rentTemplate.copy(recurrenceActive = false)
        val dueCancelled = RecurringExpenseEngine.computeDueOccurrences(listOf(cancelled), nowMs = dec5, timeZone = tz)
        assertEquals(0, dueCancelled.size)
    }

    @Test
    fun `customer form validator requires full name plus at least one of mobile, whatsapp, or address`() {
        assertFalse(CustomerFormValidator.validate("", "9876543210", null, null).valid)
        assertFalse(CustomerFormValidator.validate("Ramesh", null, null, null).valid)
        assertFalse(CustomerFormValidator.validate("Ramesh", "   ", "", "  ").valid)
        assertTrue(CustomerFormValidator.validate("Ramesh", "9876543210", null, null).valid)
        assertTrue(CustomerFormValidator.validate("Ramesh", null, "9876543210", null).valid)
        assertTrue(CustomerFormValidator.validate("Ramesh", null, null, "Main Bazar Road").valid)
    }

    @Test
    fun `restock matching engine handles case-insensitive match, untracked items, and expiry exclusion`() {
        val now = 1_760_000_000_000L
        val trackedLow = Product(id = "p1", name = "Fortune Oil 1L", quantityTracked = true, stockMilli = 3_000L, minStockMilli = 5_000L)
        val untracked = Product(id = "p2", name = "Loose Papad", quantityTracked = false, stockMilli = 0L, minStockMilli = 5_000L)
        val expired = Product(id = "p3", name = "Old Milk", quantityTracked = true, stockMilli = 10_000L, minStockMilli = 2_000L, expiryDateEpochMs = now - 86_400_000L)

        val matched = RestockMatchingEngine.findMatchingProduct("  fortune   oil 1l ", listOf(trackedLow, untracked, expired))
        assertEquals("p1", matched?.id)

        assertTrue(RestockMatchingEngine.isLowStock(trackedLow, now))
        assertFalse("Untracked item must NOT auto-trigger low stock", RestockMatchingEngine.isLowStock(untracked, now))
        assertFalse("Untracked item must NOT auto-trigger out of stock", RestockMatchingEngine.isOutOfStock(untracked, now))
        assertTrue("Expired item must be flagged out of stock / unavailable", RestockMatchingEngine.isOutOfStock(expired, now))
        assertFalse("Expired item must be excluded from available stock", expired.isAvailableForSaleAt(now))
    }

    @Test
    fun `product csv engine generates template and round-trips quoted product names cleanly`() {
        val template = ProductCsvEngine.generateTemplateCsv()
        val parsedTemplate = ProductCsvEngine.parseCsv(template)
        assertEquals(3, parsedTemplate.rows.size)
        assertEquals(0, parsedTemplate.skippedRows)

        val products = listOf(
            Product(
                id = "p1",
                name = "Atta, Premium 5kg",
                category = "Groceries",
                brand = "ITC",
                unit = "bag",
                purchaseCostPaise = 21_000L,
                sellingPricePaise = 24_550L,
                stockMilli = 12_500L,
                minStockMilli = 4_000L,
                barcode = "890123456",
                sku = "ATTA-5"
            )
        )
        val exported = ProductCsvEngine.exportProductsToCsv(products)
        val roundTripped = ProductCsvEngine.parseCsv(exported)
        assertEquals(1, roundTripped.rows.size)
        assertEquals("Atta, Premium 5kg", roundTripped.rows.first().name)
        assertEquals(24_550L, roundTripped.rows.first().sellingPricePaise)
        assertEquals(12_500L, roundTripped.rows.first().openingStockMilli)
    }
}
