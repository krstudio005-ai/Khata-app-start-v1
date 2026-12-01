package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LedgerTxType(val label: String, val isCreditToCustomer: Boolean) {
    UDHAAR("Udhaar Added", false),
    PAYMENT_RECEIVED("Payment Received", true),
    PARTIAL_PAYMENT("Partial Payment", true),
    FULL_SETTLEMENT("Full Settlement", true),
    CUSTOMER_ADVANCE("Customer Advance", true),
    DEBIT_ADJUSTMENT("Debit Adjustment", false),
    CREDIT_ADJUSTMENT("Credit Adjustment", true),
    RETURN_CREDIT_NOTE("Return Credit Note", true),
    REVERSAL("Reversal Entry", true);

    companion object {
        fun safeParse(raw: String?): LedgerTxType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UDHAAR
    }
}

enum class StockMovementType(val label: String, val isInbound: Boolean) {
    OPENING_STOCK("Opening Stock", true),
    ADD_STOCK("Stock Added", true),
    REDUCE_STOCK("Stock Reduced", false),
    ADJUSTMENT("Stock Adjustment", true),
    DAMAGED("Damaged Stock", false),
    EXPIRED("Expired Stock", false),
    CUSTOMER_RETURN("Customer Return", true),
    SUPPLIER_RETURN("Supplier Return", false),
    PURCHASE_RECEIPT("Purchase Receipt", true),
    SALE_DEDUCTION("Sale Deduction", false),
    PHYSICAL_COUNT("Physical Count", true);

    companion object {
        fun safeParse(raw: String?): StockMovementType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ADJUSTMENT
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer"),
    CARD("Card"),
    CHEQUE("Cheque"),
    CREDIT("Udhaar"),
    OTHER("Other");

    companion object {
        fun safeParse(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH

        val expenseMethods: List<PaymentMethod> = listOf(CASH, UPI, BANK_TRANSFER, CARD, CHEQUE, OTHER)
    }
}

enum class ExpensePaidStatus(val label: String) {
    PAID("Paid"),
    UNPAID_BILL("Unpaid"),
    PARTIALLY_PAID("Partially Paid");

    companion object {
        fun safeParse(raw: String?): ExpensePaidStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAID
    }
}

enum class ExpenseRecurrenceType(val label: String) {
    ONE_TIME("One-time"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    CUSTOM("Custom");

    companion object {
        fun safeParse(raw: String?): ExpenseRecurrenceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ONE_TIME
    }
}

object ExpenseCategories {
    val builtIn: List<String> = listOf(
        "Rent",
        "Electricity",
        "Water",
        "Transportation",
        "Employee salary",
        "Packaging",
        "Maintenance",
        "Internet",
        "Telephone",
        "Purchases",
        "Marketing",
        "Other"
    )
}

object CustomerPresets {
    val categories: List<String> = listOf(
        "Regular", "Wholesale", "Retail", "One-time", "VIP", "Other"
    )
    val udhaarFrequencies: List<String> = listOf(
        "Regularly", "Occasionally", "One-time only", "Custom"
    )
    val repaymentFrequencies: List<String> = listOf(
        "Daily", "Weekly", "Every 15 days", "Monthly", "Irregularly", "Custom", "Not specified"
    )
}

enum class BusinessMode(val label: String, val shortLabel: String, val tagline: String) {
    STOCK_ONLY(
        label = "Stock Management",
        shortLabel = "Stock Only",
        tagline = "Inventory, restocking, purchases, suppliers, expenses & reports"
    ),
    UDHAAR_AND_STOCK(
        label = "Udhaar + Stock Management",
        shortLabel = "Udhaar + Stock",
        tagline = "Complete customer Khata, multi-item Udhaar, reminders, billing & inventory"
    );

    companion object {
        fun safeParse(raw: String?): BusinessMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UDHAAR_AND_STOCK
    }
}

enum class SupportedLanguage(val code: String, val displayName: String, val nativeLabel: String) {
    ENGLISH("en", "English", "English"),
    HINDI("hi", "Hindi", "हिन्दी"),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ");

    companion object {
        fun fromCode(raw: String?): SupportedLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: ENGLISH
    }
}

enum class ItemAllocationStatus(val label: String) {
    UNPAID("Unpaid"),
    PARTIALLY_PAID("Partially Paid"),
    PAID("Paid")
}

@Keep
@IgnoreExtraProperties
data class PlanPricingConfig(
    @DocumentId val id: String = "pricing",
    val stockOnlyMonthlyInr: Long = 149L,
    val stockOnlyYearlyInr: Long = 1490L,
    val udhaarAndStockMonthlyInr: Long = 249L,
    val udhaarAndStockYearlyInr: Long = 2490L,
    val currencySymbol: String = "₹",
    val pricingNote: String = "Indicative per-shop pricing. Final activation and mode authorization are managed by administrator."
)

enum class LicenseStatus(val label: String) {
    ACTIVE("Licensed"),
    DEMO("Demo Workspace"),
    PENDING("Pending Activation"),
    SUSPENDED("Suspended");

    companion object {
        fun safeParse(raw: String?): LicenseStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEMO
    }
}

enum class RestockStatus(val label: String) {
    PENDING("To Bring"),
    PARTIALLY_BOUGHT("Partial"),
    BOUGHT("Brought"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String?): RestockStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class RestockActionType(val label: String) {
    ADDED_TO_BRING("Added to Bring List"),
    PARTIALLY_PURCHASED("Partially Purchased"),
    MARKED_BOUGHT("Marked as Brought"),
    STOCK_ADJUSTED("Stock Adjusted"),
    STOCK_REDUCED("Stock Reduced"),
    MARKED_DAMAGED("Marked Damaged"),
    MARKED_EXPIRED("Marked Expired"),
    MARKED_OUT_OF_STOCK("Out of Stock"),
    EXPIRING_ALERT("Expiring Soon");

    companion object {
        fun safeParse(raw: String?): RestockActionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOCK_ADJUSTED
    }
}

enum class PurchaseStatus(val label: String) {
    PENDING("Pending"),
    PARTIALLY_RECEIVED("Partial"),
    RECEIVED("Received"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String?): PurchaseStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class SalePaymentStatus(val label: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    CREDIT("Udhaar"),
    RETURNED("Returned"),
    PARTIALLY_RETURNED("Part Return");

    companion object {
        fun safeParse(raw: String?): SalePaymentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAID
    }
}

enum class ReminderStatus(val label: String) {
    DRAFT("Draft"),
    READY_TO_OPEN("Ready to Open"),
    OPENED_BY_MERCHANT("Opened in WhatsApp"),
    MANUALLY_COMPLETED("Marked Handled"),
    OPTED_OUT("Opted Out");

    companion object {
        fun safeParse(raw: String?): ReminderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class DateRangePreset(val label: String, val days: Int) {
    TODAY("Today", 1),
    WEEK("7 Days", 7),
    MONTH("30 Days", 30),
    YEAR("1 Year", 365)
}

object DashboardWidgetKeys {
    const val PROFIT_HERO = "PROFIT_HERO"
    const val PROFIT_METRICS = "PROFIT_METRICS"
    const val UDHAAR_METRICS = "UDHAAR_METRICS"
    const val EXPENSE_SALES_METRICS = "EXPENSE_SALES_METRICS"
    const val STOCK_HEALTH_METRICS = "STOCK_HEALTH_METRICS"
    const val PROFIT_HEATMAP = "PROFIT_HEATMAP"
    const val RECENT_ACTIVITY = "RECENT_ACTIVITY"

    // Legacy keys retained for safe migration if stored in existing user profiles
    const val TODAY_SALES = "TODAY_SALES"
    const val TODAY_COLLECTION = "TODAY_COLLECTION"
    const val KHATA_RECEIVABLES = "KHATA_RECEIVABLES"
    const val SUPPLIER_PAYABLES = "SUPPLIER_PAYABLES"
    const val STOCK_VALUE = "STOCK_VALUE"
    const val LOW_STOCK_ALERTS = "LOW_STOCK_ALERTS"
    const val EXPENSES_PURCHASES = "EXPENSES_PURCHASES"
    const val ESTIMATED_PROFIT = "ESTIMATED_PROFIT"
    const val SALES_CHART = "SALES_CHART"
    const val REFILL_SUGGESTIONS = "REFILL_SUGGESTIONS"
    const val UPCOMING_REMINDERS = "UPCOMING_REMINDERS"

    val defaultOrder = listOf(
        PROFIT_HERO,
        PROFIT_METRICS,
        UDHAAR_METRICS,
        EXPENSE_SALES_METRICS,
        STOCK_HEALTH_METRICS,
        PROFIT_HEATMAP,
        RECENT_ACTIVITY
    )

    val allNewKeys = defaultOrder.toSet()

    fun normalizeSavedWidgets(saved: List<String>?): List<String> {
        if (saved.isNullOrEmpty()) return defaultOrder
        val valid = saved.filter { it in allNewKeys }.distinct()
        return if (valid.isEmpty()) defaultOrder else valid
    }

    fun labelFor(key: String): String = when (key) {
        PROFIT_HERO -> "Business Profit & Udhaar Hero"
        PROFIT_METRICS -> "Profit (Today, Week, Month)"
        UDHAAR_METRICS -> "Customer Udhaar (Pending, Paid, Given)"
        EXPENSE_SALES_METRICS -> "Monthly Expenses & Today's Sales"
        STOCK_HEALTH_METRICS -> "Low Stock & Out of Stock Alerts"
        PROFIT_HEATMAP -> "Profit Calendar Heatmap"
        RECENT_ACTIVITY -> "Recent Activity Feed"
        else -> key
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val activeBusinessId: String? = null,
    val themeMode: String = "SYSTEM",
    val accentPreset: String = "EMERALD",
    val customAccentHex: String? = null,
    val densityMode: String = "COMFORTABLE",
    val dashboardLayout: String = "GRID",
    val defaultDateRange: String = "MONTH",
    val languageCode: String = "en",
    val onboardingCompleted: Boolean = false,
    val checklistDismissed: Boolean = false,
    val dashboardWidgets: List<String> = DashboardWidgetKeys.defaultOrder,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val appDisplayName: String = "Khata & Stock Manager",
    val businessName: String = "",
    val ownerName: String = "",
    val phone: String? = null,
    val whatsappNumber: String? = null,
    val address: String? = null,
    val city: String? = null,
    val state: String? = null,
    val pinCode: String? = null,
    val businessCategory: String? = null,
    val businessDescription: String? = null,
    val gstin: String? = null,
    val logoUri: String? = null,
    val businessMode: String = BusinessMode.UDHAAR_AND_STOCK.name,
    val modeSelectionConfirmed: Boolean = false,
    val defaultLanguage: String = "en",
    val themeMode: String? = null,
    val accentPreset: String? = null,
    val customAccentHex: String? = null,
    val currencyCode: String = "INR",
    val dateFormat: String = "dd MMM yyyy",
    val defaultPaymentMethod: String = "CASH",
    val defaultLowStockMilli: Long = 5_000L,
    val defaultTargetStockMilli: Long = 20_000L,
    val allowNegativeStock: Boolean = false,
    val defaultUnit: String = "pcs",
    val defaultCreditLimitPaise: Long = 500_000L,
    val invoicePrefix: String = "INV",
    val nextInvoiceNumber: Long = 1L,
    val defaultTaxBps: Long = 0L,
    val allowSaleDiscount: Boolean = true,
    val costingMethod: String = "MOVING_WEIGHTED_AVERAGE",
    val defaultCountryCode: String = "91",
    val notificationsEnabled: Boolean = true,
    val quietHoursStart: Long = 22L,
    val quietHoursEnd: Long = 7L,
    val licenseStatus: String = LicenseStatus.DEMO.name,
    val licenseNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun fullAddressSummary(): String = listOfNotNull(
        address?.takeIf { it.isNotBlank() },
        city?.takeIf { it.isNotBlank() },
        state?.takeIf { it.isNotBlank() },
        pinCode?.takeIf { it.isNotBlank() }
    ).joinToString(", ")
}

@Keep
@IgnoreExtraProperties
data class BusinessLicense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val status: String = LicenseStatus.PENDING.name,
    val authorizedMode: String? = null,
    val authorizedUids: List<String> = emptyList(),
    val authorizedEmails: List<String> = emptyList(),
    val planName: String? = null,
    val monthlyPriceInr: Long? = null,
    val yearlyPriceInr: Long? = null,
    val note: String? = null,
    val validUntilEpochMs: Long? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val fullName: String = "",
    val mobile: String? = null,
    val whatsappNumber: String? = null,
    val address: String? = null,
    val email: String? = null,
    val photoUri: String? = null,
    val openingBalancePaise: Long = 0L,
    val currentBalancePaise: Long = 0L,
    val totalCreditPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val totalSalesPaise: Long = 0L,
    val creditLimitPaise: Long? = null,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val notes: String? = null,
    val udhaarFrequency: String? = null,
    val repaymentFrequency: String? = null,
    val expectedPaymentDateEpochMs: Long? = null,
    val preferredLanguage: String = "en",
    val preferredPaymentMethod: String? = null,
    val currentCycleNumber: Int = 1,
    val whatsappOptOut: Boolean = false,
    val archived: Boolean = false,
    val dueDateEpochMs: Long? = null,
    val lastTransactionEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UdhaarLineItem(
    val lineId: String = "",
    val productId: String? = null,
    val name: String = "",
    val qtyMilli: Long = 1_000L,
    val unit: String = "pcs",
    val unitPricePaise: Long = 0L,
    val discountPaise: Long = 0L,
    val lineTotalPaise: Long = 0L,
    val note: String? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentAllocationItem(
    val targetTxId: String = "",
    val targetLineId: String? = null,
    val targetLabel: String = "",
    val allocatedPaise: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class CustomerTransaction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val customerId: String = "",
    val customerName: String = "",
    val type: String = LedgerTxType.UDHAAR.name,
    val amountPaise: Long = 0L,
    val signedDeltaPaise: Long = 0L,
    val balanceAfterPaise: Long = 0L,
    val currencyCode: String = "INR",
    val transactionDateEpochMs: Long = 0L,
    val description: String? = null,
    val paymentMethod: String? = null,
    val customPaymentMethod: String? = null,
    val referenceNumber: String? = null,
    val reversedTransactionId: String? = null,
    val cycleNumber: Int = 1,
    val items: List<UdhaarLineItem> = emptyList(),
    val allocations: List<PaymentAllocationItem> = emptyList(),
    val allocationMode: String? = null,
    val advanceCreatedPaise: Long = 0L,
    val advanceAppliedPaise: Long = 0L,
    val receiptUri: String? = null,
    val createdByUid: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val displayPaymentMethod: String
        get() = if (paymentMethod.equals(PaymentMethod.OTHER.name, ignoreCase = true) && !customPaymentMethod.isNullOrBlank()) {
            customPaymentMethod
        } else if (!paymentMethod.isNullOrBlank()) {
            PaymentMethod.safeParse(paymentMethod).label
        } else {
            "—"
        }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val imageUri: String? = null,
    val sku: String? = null,
    val barcode: String? = null,
    val category: String? = null,
    val brand: String? = null,
    val purchaseCostPaise: Long = 0L,
    val avgCostPaise: Long = 0L,
    val sellingPricePaise: Long = 0L,
    val taxRateBps: Long = 0L,
    val stockMilli: Long = 0L,
    val minStockMilli: Long = 5_000L,
    val targetStockMilli: Long = 20_000L,
    val unit: String = "pcs",
    val preferredSupplierId: String? = null,
    val preferredSupplierName: String? = null,
    val expiryDateEpochMs: Long? = null,
    val mfgDateEpochMs: Long? = null,
    val description: String? = null,
    val quantityTracked: Boolean = true,
    val stockStatus: String = "AVAILABLE",
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpiredAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        stockStatus.equals("EXPIRED", ignoreCase = true) ||
            (expiryDateEpochMs != null && expiryDateEpochMs <= nowMs)

    fun isAvailableForSaleAt(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (archived) return false
        if (isExpiredAt(nowMs)) return false
        if (stockStatus.equals("DAMAGED", ignoreCase = true) || stockStatus.equals("UNAVAILABLE", ignoreCase = true)) return false
        return if (quantityTracked) stockMilli > 0L else true
    }
}

@Keep
@IgnoreExtraProperties
data class InventoryMovement(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val deltaMilli: Long = 0L,
    val stockAfterMilli: Long = 0L,
    val unit: String = "pcs",
    val unitCostPaise: Long? = null,
    val movementType: String = StockMovementType.ADJUSTMENT.name,
    val sourceReference: String? = null,
    val reason: String? = null,
    val actorUid: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RestockItem(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val normalizedName: String = "",
    val requestedQtyMilli: Long? = null,
    val purchasedQtyMilli: Long = 0L,
    val remainingQtyMilli: Long? = null,
    val unit: String? = null,
    val supplierId: String? = null,
    val supplierName: String? = null,
    val estimatedCostPaise: Long? = null,
    val notes: String? = null,
    val status: String = RestockStatus.PENDING.name,
    val linkedProductId: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RestockHistoryEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val restockItemId: String? = null,
    val productId: String? = null,
    val itemName: String = "",
    val actionType: String = RestockActionType.ADDED_TO_BRING.name,
    val qtyMilli: Long? = null,
    val unit: String? = null,
    val purchasePricePaise: Long? = null,
    val supplierName: String? = null,
    val statusAfter: String = RestockStatus.PENDING.name,
    val notes: String? = null,
    val eventEpochMs: Long = 0L,
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ManualProfitEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val dateEpochMs: Long = 0L,
    val dateKey: String = "",
    val amountPaise: Long = 0L, // Positive = profit, negative = loss
    val description: String = "",
    val notes: String? = null,
    val source: String = "Manual Record",
    val attachmentUri: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String? = null,
    val whatsappNumber: String? = null,
    val address: String? = null,
    val gstin: String? = null,
    val contactPerson: String? = null,
    val notes: String? = null,
    val totalPurchasedPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val payableBalancePaise: Long = 0L,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseOrderItem(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val orderedQtyMilli: Long = 0L,
    val receivedQtyMilli: Long = 0L,
    val damagedQtyMilli: Long = 0L,
    val rejectedQtyMilli: Long = 0L,
    val unitCostPaise: Long = 0L,
    val lineTotalPaise: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class PurchaseOrder(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val orderNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val status: String = PurchaseStatus.PENDING.name,
    val items: List<PurchaseOrderItem> = emptyList(),
    val subtotalPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val totalPaise: Long = 0L,
    val paidPaise: Long = 0L,
    val payablePaise: Long = 0L,
    val paymentMethod: String? = null,
    val expectedDeliveryEpochMs: Long? = null,
    val orderDateEpochMs: Long = 0L,
    val notes: String? = null,
    val receiptKeys: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SaleLineItem(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val qtyMilli: Long = 0L,
    val unitPricePaise: Long = 0L,
    val unitCostPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxRateBps: Long = 0L,
    val taxPaise: Long = 0L,
    val lineTotalPaise: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class Sale(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceNumber: String = "",
    val customerId: String? = null,
    val customerName: String? = null,
    val items: List<SaleLineItem> = emptyList(),
    val subtotalPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxablePaise: Long = 0L,
    val taxPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val cogsPaise: Long = 0L,
    val cashPaidPaise: Long = 0L,
    val upiPaidPaise: Long = 0L,
    val bankPaidPaise: Long = 0L,
    val otherPaidPaise: Long = 0L,
    val creditAmountPaise: Long = 0L,
    val paymentStatus: String = SalePaymentStatus.PAID.name,
    val returnedAmountPaise: Long = 0L,
    val returnedCogsPaise: Long = 0L,
    val returnReason: String? = null,
    val saleDateEpochMs: Long = 0L,
    val notes: String? = null,
    val createdByUid: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalCashLikePaidPaise: Long
        get() = cashPaidPaise + upiPaidPaise + bankPaidPaise + otherPaidPaise
}

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val amountPaise: Long = 0L,
    val category: String = "Other",
    val paymentMethod: String = "CASH",
    val customPaymentMethod: String? = null,
    val paidStatus: String = "PAID",
    val paidAmountPaise: Long? = null,
    val remainingAmountPaise: Long? = null,
    val description: String = "",
    val vendorName: String? = null,
    val billNumber: String? = null,
    val referenceNumber: String? = null,
    val notes: String? = null,
    val receiptUri: String? = null,
    val expenseDateEpochMs: Long = 0L,
    val paidDateEpochMs: Long? = null,
    val dueDateEpochMs: Long? = null,
    val reminderEnabled: Boolean = false,
    val recurrenceType: String = ExpenseRecurrenceType.ONE_TIME.name,
    val recurrenceIntervalDays: Long? = null,
    val recurrenceStartEpochMs: Long? = null,
    val recurrenceEndEpochMs: Long? = null,
    val nextDueDateEpochMs: Long? = null,
    val parentRecurrenceId: String? = null,
    val recurrenceActive: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectivePaidPaise: Long
        get() = when (ExpensePaidStatus.safeParse(paidStatus)) {
            ExpensePaidStatus.PAID -> amountPaise
            ExpensePaidStatus.UNPAID_BILL -> 0L
            ExpensePaidStatus.PARTIALLY_PAID -> (paidAmountPaise ?: 0L).coerceIn(0L, amountPaise)
        }

    val effectiveRemainingPaise: Long
        get() = (amountPaise - effectivePaidPaise).coerceAtLeast(0L)

    val displayPaymentMethod: String
        get() = if (paymentMethod.equals(PaymentMethod.OTHER.name, ignoreCase = true) && !customPaymentMethod.isNullOrBlank()) {
            customPaymentMethod
        } else {
            PaymentMethod.safeParse(paymentMethod).label
        }

    fun isOverdueAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        effectiveRemainingPaise > 0L && dueDateEpochMs != null && dueDateEpochMs < nowMs

    fun isUpcomingAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        effectiveRemainingPaise > 0L && dueDateEpochMs != null && dueDateEpochMs >= nowMs
}

@Keep
@IgnoreExtraProperties
data class MessageTemplate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val templateKey: String = "",
    val title: String = "",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReminderTask(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val targetType: String = "CUSTOMER",
    val targetId: String = "",
    val targetName: String = "",
    val phone: String? = null,
    val templateKey: String? = null,
    val messagePreview: String = "",
    val amountPaise: Long = 0L,
    val scheduledEpochMs: Long = 0L,
    val status: String = ReminderStatus.READY_TO_OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Helper for UI Cart before Checkout
data class CartEntry(
    val product: Product,
    val qtyMilli: Long,
    val lineDiscountPaise: Long = 0L
)

data class RefillSuggestion(
    val product: Product,
    val pendingOrderedMilli: Long,
    val suggestedQtyMilli: Long,
    val explanation: String
)

data class ProfitLossSummary(
    val grossSalesPaise: Long,
    val discountsPaise: Long,
    val returnsPaise: Long,
    val netSalesExTaxPaise: Long,
    val taxCollectedPaise: Long,
    val cogsPaise: Long,
    val grossProfitPaise: Long,
    val operatingExpensesPaidPaise: Long,
    val unpaidBillsPaise: Long,
    val totalOperatingExpensesPaise: Long,
    val estimatedNetProfitPaise: Long,
    val cashCollectedPaise: Long,
    val upiCollectedPaise: Long,
    val bankCollectedPaise: Long,
    val otherCollectedPaise: Long,
    val creditSalesAddedPaise: Long,
    val khataPaymentsCollectedPaise: Long,
    val supplierPaymentsMadePaise: Long
) {
    val totalCashInflowPaise: Long
        get() = cashCollectedPaise + upiCollectedPaise + bankCollectedPaise + otherCollectedPaise + khataPaymentsCollectedPaise
}
