package com.example

import com.example.domain.BusinessMode
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.ItemAllocationStatus
import com.example.domain.LedgerTxType
import com.example.domain.PaymentAllocationItem
import com.example.domain.SupportedLanguage
import com.example.domain.UdhaarCycleEngine
import com.example.domain.UdhaarLineItem
import com.example.domain.WhatsAppEngine
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.normalizeHexOrNull
import com.example.ui.theme.parseHexColorOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UdhaarCycleAndDualModeTests {

    private fun sampleCustomer(openingPaise: Long = 0L) = Customer(
        id = "cust_1",
        fullName = "Suresh Rao",
        mobile = "9876543210",
        openingBalancePaise = openingPaise,
        currentCycleNumber = 1
    )

    @Test
    fun `line item total calculation uses exact integer paise math`() {
        // 2.5 kg * ₹80.00 - ₹10.00 discount = ₹190.00 (19_000 paise)
        val total = UdhaarCycleEngine.computeLineTotalPaise(
            qtyMilli = 2_500L,
            unitPricePaise = 8_000L,
            discountPaise = 1_000L
        )
        assertEquals(19_000L, total)

        // Discount exceeding gross clamps to 0 (never negative)
        val clamped = UdhaarCycleEngine.computeLineTotalPaise(
            qtyMilli = 1_000L,
            unitPricePaise = 5_000L,
            discountPaise = 9_999L
        )
        assertEquals(0L, clamped)
    }

    @Test
    fun `multi-item Udhaar with partial FIFO payment marks oldest Paid, next Partial, last Unpaid`() {
        val baseTime = 1_700_000_000_000L
        val tx1 = CustomerTransaction(
            id = "tx_u1",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 35_000L,
            signedDeltaPaise = 35_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime,
            items = listOf(
                UdhaarLineItem(lineId = "l1", name = "Atta 5kg", qtyMilli = 1_000L, unit = "bag", unitPricePaise = 20_000L, lineTotalPaise = 20_000L),
                UdhaarLineItem(lineId = "l2", name = "Cooking Oil 1L", qtyMilli = 1_000L, unit = "ltr", unitPricePaise = 15_000L, lineTotalPaise = 15_000L)
            )
        )
        val tx2 = CustomerTransaction(
            id = "tx_u2",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 10_000L,
            signedDeltaPaise = 10_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime + 86_400_000L,
            items = listOf(
                UdhaarLineItem(lineId = "l3", name = "Sugar 2kg", qtyMilli = 2_000L, unit = "kg", unitPricePaise = 5_000L, lineTotalPaise = 10_000L)
            )
        )
        // Customer pays ₹250.00 (25_000 paise) -> FIFO pays Atta (20_000) in full, Oil (5_000 of 15_000) partial, Sugar (0) unpaid
        val pay1 = CustomerTransaction(
            id = "tx_p1",
            customerId = "cust_1",
            type = LedgerTxType.PARTIAL_PAYMENT.name,
            amountPaise = 25_000L,
            signedDeltaPaise = -25_000L,
            cycleNumber = 1,
            allocationMode = "FIFO",
            transactionDateEpochMs = baseTime + 2 * 86_400_000L
        )

        val report = UdhaarCycleEngine.computeCustomerCycles(
            customer = sampleCustomer(),
            transactions = listOf(tx1, tx2, pay1),
            nowEpochMs = baseTime + 3 * 86_400_000L
        )

        assertEquals(1, report.cycles.size)
        assertFalse(report.currentCycle.isSettled)
        assertEquals(20_000L, report.totalOutstandingPaise)
        assertEquals(0L, report.customerAdvancePaise)
        assertEquals(45_000L, report.lifetimeUdhaarPaise)
        assertEquals(25_000L, report.lifetimePaidPaise)

        val obs = report.currentCycle.obligations
        assertEquals(3, obs.size)
        assertEquals(ItemAllocationStatus.PAID, obs[0].status)
        assertEquals(0L, obs[0].remainingPaise)
        assertEquals(ItemAllocationStatus.PARTIALLY_PAID, obs[1].status)
        assertEquals(5_000L, obs[1].paidPaise)
        assertEquals(10_000L, obs[1].remainingPaise)
        assertEquals(ItemAllocationStatus.UNPAID, obs[2].status)
        assertEquals(10_000L, obs[2].remainingPaise)
    }

    @Test
    fun `full settlement automatically closes Cycle 1 and next Udhaar opens Cycle 2 cleanly`() {
        val baseTime = 1_700_000_000_000L
        val c1Udhaar = CustomerTransaction(
            id = "u1",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 50_000L,
            signedDeltaPaise = 50_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime
        )
        val c1Settle = CustomerTransaction(
            id = "p1",
            customerId = "cust_1",
            type = LedgerTxType.FULL_SETTLEMENT.name,
            amountPaise = 50_000L,
            signedDeltaPaise = -50_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime + 86_400_000L
        )
        val afterSettle = UdhaarCycleEngine.computeCustomerCycles(
            customer = sampleCustomer(),
            transactions = listOf(c1Udhaar, c1Settle),
            nowEpochMs = baseTime + 2 * 86_400_000L
        )
        assertTrue(afterSettle.currentCycle.isSettled)
        assertEquals(0L, afterSettle.totalOutstandingPaise)
        assertEquals(1, afterSettle.settledCycles.size)
        assertEquals(2, afterSettle.nextCycleNumberForNewUdhaar)

        // Add new Udhaar -> opens Cycle 2 without mixing Cycle 1 items
        val c2Udhaar = CustomerTransaction(
            id = "u2",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 18_000L,
            signedDeltaPaise = 18_000L,
            cycleNumber = 2,
            transactionDateEpochMs = baseTime + 3 * 86_400_000L,
            items = listOf(
                UdhaarLineItem(lineId = "c2_l1", name = "Tea Pack", qtyMilli = 1_000L, unit = "pcs", unitPricePaise = 18_000L, lineTotalPaise = 18_000L)
            )
        )
        val afterC2 = UdhaarCycleEngine.computeCustomerCycles(
            customer = sampleCustomer(),
            transactions = listOf(c1Udhaar, c1Settle, c2Udhaar),
            nowEpochMs = baseTime + 4 * 86_400_000L
        )
        assertEquals(2, afterC2.cycles.size)
        assertEquals(1, afterC2.settledCycles.size)
        assertEquals(2, afterC2.currentCycle.cycleNumber)
        assertFalse(afterC2.currentCycle.isSettled)
        assertEquals(18_000L, afterC2.totalOutstandingPaise)
        assertEquals(1, afterC2.currentCycle.obligations.size)
        assertEquals("Tea Pack", afterC2.currentCycle.obligations.first().label)
    }

    @Test
    fun `overpayment creates Customer Advance instead of negative outstanding and auto-applies to next Udhaar`() {
        val baseTime = 1_700_000_000_000L
        val u1 = CustomerTransaction(
            id = "u1",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 30_000L,
            signedDeltaPaise = 30_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime
        )
        // Pays ₹500 against ₹300 due -> ₹200 advance
        val p1 = CustomerTransaction(
            id = "p1",
            customerId = "cust_1",
            type = LedgerTxType.PAYMENT_RECEIVED.name,
            amountPaise = 50_000L,
            signedDeltaPaise = -50_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime + 10_000L
        )
        val report1 = UdhaarCycleEngine.computeCustomerCycles(sampleCustomer(), listOf(u1, p1), baseTime + 20_000L)
        assertEquals(0L, report1.totalOutstandingPaise)
        assertEquals(20_000L, report1.customerAdvancePaise)
        assertTrue(report1.currentCycle.isSettled)

        // Next Udhaar ₹350 automatically consumes ₹200 advance -> ₹150 remaining due
        val u2 = CustomerTransaction(
            id = "u2",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 35_000L,
            signedDeltaPaise = 35_000L,
            cycleNumber = 2,
            transactionDateEpochMs = baseTime + 30_000L
        )
        val report2 = UdhaarCycleEngine.computeCustomerCycles(sampleCustomer(), listOf(u1, p1, u2), baseTime + 40_000L)
        assertEquals(15_000L, report2.totalOutstandingPaise)
        assertEquals(0L, report2.customerAdvancePaise)
    }

    @Test
    fun `manual allocation validation rejects over-allocation and honors exact user selections`() {
        val baseTime = 1_700_000_000_000L
        val tx = CustomerTransaction(
            id = "tx_m1",
            customerId = "cust_1",
            type = LedgerTxType.UDHAAR.name,
            amountPaise = 30_000L,
            signedDeltaPaise = 30_000L,
            cycleNumber = 1,
            transactionDateEpochMs = baseTime,
            items = listOf(
                UdhaarLineItem(lineId = "a", name = "Item A", qtyMilli = 1_000L, unit = "pcs", unitPricePaise = 10_000L, lineTotalPaise = 10_000L),
                UdhaarLineItem(lineId = "b", name = "Item B", qtyMilli = 1_000L, unit = "pcs", unitPricePaise = 20_000L, lineTotalPaise = 20_000L)
            )
        )
        val report = UdhaarCycleEngine.computeCustomerCycles(sampleCustomer(), listOf(tx), baseTime + 1_000L)
        val obs = report.currentCycle.obligations

        // Valid manual allocation directly to Item B
        val validPreview = UdhaarCycleEngine.validateManualAllocation(
            openObligations = obs,
            manualAmountsByKey = mapOf(obs[1].key to 15_000L),
            paymentAmountPaise = 15_000L
        )
        assertNull(validPreview.validationError)
        assertEquals(15_000L, validPreview.totalAllocatedPaise)
        assertEquals(15_000L, validPreview.remainingOutstandingAfterPaise)
        assertEquals("Item B", validPreview.allocations.single().targetLabel)

        // Invalid: exceeds item remaining balance
        val overItem = UdhaarCycleEngine.validateManualAllocation(
            openObligations = obs,
            manualAmountsByKey = mapOf(obs[0].key to 15_000L), // Item A is only ₹100
            paymentAmountPaise = 15_000L
        )
        assertNotNull(overItem.validationError)

        // Invalid: total allocated exceeds payment amount
        val overPayment = UdhaarCycleEngine.validateManualAllocation(
            openObligations = obs,
            manualAmountsByKey = mapOf(obs[1].key to 12_000L),
            paymentAmountPaise = 10_000L
        )
        assertNotNull(overPayment.validationError)
    }

    @Test
    fun `multilingual WhatsApp reminders render accurately in English, Hindi, and Kannada`() {
        SupportedLanguage.entries.forEach { lang ->
            val raw = WhatsAppEngine.getMultilingualTemplate(lang, WhatsAppEngine.ReminderTone.PAYMENT_DUE)
            val rendered = WhatsAppEngine.renderTemplate(
                templateBody = raw,
                customerName = "Ramesh",
                businessName = "Shree Ganesh Kirana",
                previousBalance = "₹0.00",
                transactionAmount = "₹1,250.00",
                amountPaid = "₹500.00",
                outstandingAmount = "₹1,250.00",
                transactionDate = "10 Oct 2026",
                receiptNumber = "KHATA",
                businessPhone = "9876543210",
                lastPaymentDate = "01 Oct 2026"
            )
            assertTrue("Rendered ${lang.name} should include customer name", rendered.contains("Ramesh"))
            assertTrue("Rendered ${lang.name} should include shop name", rendered.contains("Shree Ganesh Kirana"))
            assertTrue("Rendered ${lang.name} should include outstanding amount", rendered.contains("₹1,250.00"))
            assertFalse("No unresolved placeholders in ${lang.name}", rendered.contains("{customer_name}") || rendered.contains("{shop_name}"))
        }

        val waUrl = WhatsAppEngine.buildClickToChatUrl("9876543210", "Namaste Ramesh", "+91")
        assertNotNull(waUrl)
        assertTrue(waUrl!!.startsWith("https://wa.me/919876543210?text="))
    }

    @Test
    fun `accent presets support all 7 modern presets, legacy aliases, and custom HEX validation`() {
        val corePresets = AccentPreset.entries.filter { it != AccentPreset.CUSTOM }
        assertEquals(7, corePresets.size)
        assertEquals(AccentPreset.GREEN, AccentPreset.fromKey("EMERALD"))
        assertEquals(AccentPreset.BLUE, AccentPreset.fromKey("SAPPHIRE"))
        assertEquals(AccentPreset.ORANGE, AccentPreset.fromKey("TERRACOTTA"))
        assertEquals(AccentPreset.PURPLE, AccentPreset.fromKey("PLUM"))
        assertEquals(AccentPreset.ROSE, AccentPreset.fromKey("ROSE"))
        assertEquals(AccentPreset.INDIGO, AccentPreset.fromKey("INDIGO"))
        assertEquals(AccentPreset.TEAL, AccentPreset.fromKey("TEAL"))

        assertEquals("#1A73E8", normalizeHexOrNull("1a73e8"))
        assertEquals("#0B6B4F", normalizeHexOrNull("#0b6b4f"))
        assertNull(normalizeHexOrNull("#12345"))
        assertNull(normalizeHexOrNull("not-a-hex"))
        assertNotNull(parseHexColorOrNull("#E11D48"))
        assertNull(parseHexColorOrNull("ZZZZZZ"))
    }

    @Test
    fun `dual business mode navigation maps routes cleanly for Stock Only vs Udhaar and Stock`() {
        assertEquals(BusinessMode.STOCK_ONLY, BusinessMode.safeParse("STOCK_ONLY"))
        assertEquals(BusinessMode.UDHAAR_AND_STOCK, BusinessMode.safeParse("UDHAAR_AND_STOCK"))
        assertEquals(BusinessMode.UDHAAR_AND_STOCK, BusinessMode.safeParse(null))

        // In STOCK_ONLY mode, SUPPLIERS is the primary Purchases tab; KHATA is not mapped to a primary tab
        assertEquals(Routes.SUPPLIERS, Routes.parentTabFor(Routes.SUPPLIERS, isStockOnly = true))
        assertEquals(Routes.STOCK, Routes.parentTabFor(Routes.REFILL, isStockOnly = true))
        assertEquals(Routes.MORE, Routes.parentTabFor(Routes.EXPORT_CENTRE, isStockOnly = true))

        // In UDHAAR_AND_STOCK mode, KHATA maps to Khata tab and SUPPLIERS lives under More
        assertEquals(Routes.KHATA, Routes.parentTabFor(Routes.customerDetail("c1"), isStockOnly = false))
        assertEquals(Routes.MORE, Routes.parentTabFor(Routes.SUPPLIERS, isStockOnly = false))
    }
}
