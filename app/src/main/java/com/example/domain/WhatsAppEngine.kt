package com.example.domain

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Official WhatsApp Click-to-Chat URL builder, phone normalizer, batch review queue builder,
 * and safe template renderer.
 *
 * Zero-cost & truthfulness invariant:
 * - Uses ONLY free official `https://wa.me/91XXXXXXXXXX?text=...` links.
 * - NEVER integrates WhatsApp Business Cloud API, webhooks, tokens, or background sending.
 * - Opening a `wa.me` link ONLY prepares a draft in WhatsApp; the merchant manually reviews
 *   and taps Send. This app NEVER claims Sent, Delivered, or Read status.
 */
object WhatsAppEngine {

    data class DefaultTemplateSpec(
        val key: String,
        val title: String,
        val body: String
    )

    data class BatchQueueEntry(
        val customerId: String,
        val customerName: String,
        val rawPhone: String?,
        val normalizedPhone: String?,
        val balancePaise: Long,
        val draftMessage: String,
        val openedInWhatsApp: Boolean = false,
        val markedComplete: Boolean = false
    )

    data class BatchQueueBuildResult(
        val entries: List<BatchQueueEntry>,
        val skippedOptOutCount: Int,
        val skippedMissingPhoneCount: Int
    )

    enum class ReminderTone(val key: String, val label: String) {
        FRIENDLY("friendly", "Friendly Reminder"),
        PAYMENT_DUE("payment_due", "Payment Due Reminder"),
        OVERDUE("overdue", "Overdue Reminder")
    }

    fun getMultilingualTemplate(
        language: SupportedLanguage,
        tone: ReminderTone
    ): String = when (language) {
        SupportedLanguage.ENGLISH -> when (tone) {
            ReminderTone.FRIENDLY ->
                "Hello {customer_name}, this is a polite reminder regarding your pending Udhaar balance of {outstanding_amount} at {shop_name}. Kindly settle it at your convenience. Thank you."
            ReminderTone.PAYMENT_DUE ->
                "Namaste {customer_name}, your Udhaar balance of {outstanding_amount} at {shop_name} is due for payment (Last payment: {last_payment_date}). Kindly pay via Cash or UPI at your earliest convenience. Contact: {business_phone}."
            ReminderTone.OVERDUE ->
                "Namaste {customer_name}, your Udhaar balance of {outstanding_amount} at {shop_name} is overdue. Please arrange payment soon or contact us at {business_phone}. Thank you."
        }
        SupportedLanguage.HINDI -> when (tone) {
            ReminderTone.FRIENDLY ->
                "नमस्ते {customer_name} जी, {shop_name} में आपका {outstanding_amount} का उधार बाकी है। कृपया सुविधा अनुसार भुगतान करने की कृपा करें। धन्यवाद।"
            ReminderTone.PAYMENT_DUE ->
                "नमस्ते {customer_name} जी, {shop_name} पर आपका कुल {outstanding_amount} उधार बकाया है (अंतिम भुगतान: {last_payment_date})। कृपया शीघ्र भुगतान करें। संपर्क: {business_phone}। धन्यवाद।"
            ReminderTone.OVERDUE ->
                "नमस्ते {customer_name} जी, {shop_name} में आपका {outstanding_amount} उधार समय सीमा से अधिक लंबित है। कृपया जल्द से जल्द भुगतान करें या {business_phone} पर संपर्क करें। धन्यवाद।"
        }
        SupportedLanguage.KANNADA -> when (tone) {
            ReminderTone.FRIENDLY ->
                "ನಮಸ್ಕಾರ {customer_name} ಅವರೇ, {shop_name} ನಲ್ಲಿ ನಿಮ್ಮ ಬಾಕಿ ಉಧಾರ್ ಮೊತ್ತ {outstanding_amount} ಆಗಿದೆ. ದಯವಿಟ್ಟು ನಿಮ್ಮ ಅನುಕೂಲಕ್ಕೆ ತಕ್ಕಂತೆ ಪಾವತಿಸಿ. ಧನ್ಯವಾದಗಳು."
            ReminderTone.PAYMENT_DUE ->
                "ನಮಸ್ಕಾರ {customer_name} ಅವರೇ, {shop_name} ನಲ್ಲಿ ನಿಮ್ಮ {outstanding_amount} ಬಾಕಿ ಪಾವತಿಗೆ ಸಿದ್ಧವಾಗಿದೆ (ಕೊನೆಯ ಪಾವತಿ: {last_payment_date}). ದಯವಿಟ್ಟು ಶೀಘ್ರವಾಗಿ ಪಾವತಿಸಿ. ಸಂಪರ್ಕ: {business_phone}. ಧನ್ಯವಾದಗಳು."
            ReminderTone.OVERDUE ->
                "ನಮಸ್ಕಾರ {customer_name} ಅವರೇ, {shop_name} ನಲ್ಲಿ ನಿಮ್ಮ {outstanding_amount} ಬಾಕಿ ಮೊತ್ತದ ಅವಧಿ ಮೀರಿದೆ. ದಯವಿಟ್ಟು ತಕ್ಷಣ ಪಾವತಿಸಿ ಅಥವಾ {business_phone} ಗೆ ಸಂಪರ್ಕಿಸಿ. ಧನ್ಯವಾದಗಳು."
        }
    }

    val defaultTemplates: List<DefaultTemplateSpec> = listOf(
        DefaultTemplateSpec(
            key = "new_udhaar",
            title = "New Udhaar Confirmation",
            body = "Namaste {customer_name}, an Udhaar entry of {transaction_amount} was added at {shop_name} on {transaction_date}. Previous balance: {previous_balance}. Current balance due: {outstanding_amount}. Ref: {receipt_number}."
        ),
        DefaultTemplateSpec(
            key = "payment_reminder",
            title = "Friendly Payment Reminder (EN)",
            body = getMultilingualTemplate(SupportedLanguage.ENGLISH, ReminderTone.FRIENDLY)
        ),
        DefaultTemplateSpec(
            key = "payment_reminder_hi",
            title = "Friendly Reminder (हिन्दी)",
            body = getMultilingualTemplate(SupportedLanguage.HINDI, ReminderTone.FRIENDLY)
        ),
        DefaultTemplateSpec(
            key = "payment_reminder_kn",
            title = "Friendly Reminder (ಕನ್ನಡ)",
            body = getMultilingualTemplate(SupportedLanguage.KANNADA, ReminderTone.FRIENDLY)
        ),
        DefaultTemplateSpec(
            key = "overdue_reminder",
            title = "Overdue Reminder (EN)",
            body = getMultilingualTemplate(SupportedLanguage.ENGLISH, ReminderTone.OVERDUE)
        ),
        DefaultTemplateSpec(
            key = "partial_payment",
            title = "Partial Payment Acknowledgement",
            body = "Thank you {customer_name}! Received {amount_paid} at {shop_name} on {transaction_date} (Ref: {receipt_number}). Remaining balance: {outstanding_amount}."
        ),
        DefaultTemplateSpec(
            key = "full_settlement",
            title = "Full Settlement Acknowledgement",
            body = "Thank you {customer_name}! Received {amount_paid} at {shop_name} on {transaction_date} (Ref: {receipt_number}). Your khata cycle is now fully settled ({outstanding_amount})."
        ),
        DefaultTemplateSpec(
            key = "account_statement",
            title = "Account Statement Message",
            body = "Account Statement for {customer_name} from {shop_name} as of {transaction_date}. Total Outstanding: {outstanding_amount}. For queries call {business_phone}."
        ),
        DefaultTemplateSpec(
            key = "thank_you",
            title = "Thank-You Message",
            body = "Namaste {customer_name}, thank you for shopping at {shop_name}! We appreciate your continued trust. Call {business_phone} for home orders."
        ),
        DefaultTemplateSpec(
            key = "sale_receipt",
            title = "Sale Receipt",
            body = "Receipt {receipt_number} from {shop_name} ({transaction_date}): Bill Total {transaction_amount}, Paid {amount_paid}, Balance Due {outstanding_amount}. Thank you, {customer_name}!"
        ),
        DefaultTemplateSpec(
            key = "purchase_order",
            title = "Purchase / Order Communication",
            body = "Namaste {customer_name}, purchase order {receipt_number} from {shop_name} dated {transaction_date} for {transaction_amount}. Please confirm dispatch & delivery schedule. Contact: {business_phone}."
        ),
        DefaultTemplateSpec(
            key = "custom_message",
            title = "Custom Message",
            body = "Namaste {customer_name}, message from {shop_name}: "
        )
    )

    /**
     * Normalizes a phone number to E.164 digits without '+', spaces, brackets, or hyphens.
     * For India (defaultCountryCode = "91"):
     * - Strips spaces, hyphens, parentheses, dots, and leading '+'.
     * - Strips leading '0' on 11-digit domestic numbers (09876543210 -> 919876543210).
     * - Prepends '91' to 10-digit Indian subscriber numbers (9876543210 -> 919876543210).
     * Returns null if invalid.
     */
    fun normalizePhoneNumber(raw: String?, defaultCountryCode: String = "91"): String? {
        if (raw.isNullOrBlank()) return null
        val digitsOnly = raw.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return null
        val cc = defaultCountryCode.filter { it.isDigit() }.ifEmpty { "91" }

        val normalized = when {
            digitsOnly.length == 10 -> "$cc$digitsOnly"
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> "$cc${digitsOnly.drop(1)}"
            digitsOnly.startsWith(cc) && digitsOnly.length == cc.length + 10 -> digitsOnly
            digitsOnly.length in 11..15 -> digitsOnly
            else -> return null
        }

        if (cc == "91" && normalized.startsWith("91") && normalized.length != 12) {
            return null
        }
        return normalized
    }

    /**
     * Safe placeholder substitution supporting all documented customer & transaction fields.
     */
    fun renderTemplate(
        templateBody: String,
        customerName: String = "",
        businessName: String = "",
        previousBalance: String = "₹0",
        transactionAmount: String = "₹0",
        amountPaid: String = "₹0",
        outstandingAmount: String = "₹0",
        transactionDate: String = "",
        receiptNumber: String = "—",
        businessPhone: String = "",
        lastPaymentDate: String = "—"
    ): String {
        val safeShop = businessName.ifBlank { "Our Shop" }
        val values = mapOf(
            "{customer_name}" to customerName.ifBlank { "Customer" },
            "{business_name}" to safeShop,
            "{shop_name}" to safeShop,
            "{previous_balance}" to previousBalance,
            "{transaction_amount}" to transactionAmount,
            "{amount_paid}" to amountPaid,
            "{outstanding_amount}" to outstandingAmount,
            "{transaction_date}" to transactionDate,
            "{receipt_number}" to receiptNumber.ifBlank { "—" },
            "{business_phone}" to businessPhone.ifBlank { "—" },
            "{last_payment_date}" to lastPaymentDate.ifBlank { "—" }
        )
        var result = templateBody
        values.forEach { (token, replacement) ->
            result = result.replace(token, replacement)
        }
        return result
    }

    /**
     * Builds the official HTTPS Click-to-Chat URL:
     * https://wa.me/91XXXXXXXXXX?text=URL_ENCODED_MESSAGE
     */
    fun buildClickToChatUrl(
        rawPhone: String?,
        message: String,
        defaultCountryCode: String = "91"
    ): String? {
        val normalized = normalizePhoneNumber(rawPhone, defaultCountryCode) ?: return null
        val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return "https://wa.me/$normalized?text=$encoded"
    }

    /**
     * Prepares a customer-by-customer manual review queue for batch reminders.
     * Automatically skips opted-out customers and customers without a valid WhatsApp/mobile number.
     * Each entry must be individually reviewed and opened by the merchant.
     */
    fun buildManualBatchQueue(
        customers: List<Customer>,
        templateBody: String,
        businessName: String,
        businessPhone: String?,
        defaultCountryCode: String = "91",
        dateLabel: String = CurrencyFormatter.formatDate(System.currentTimeMillis())
    ): BatchQueueBuildResult {
        var skippedOptOut = 0
        var skippedMissingPhone = 0
        val entries = mutableListOf<BatchQueueEntry>()

        customers.filter { !it.archived && it.currentBalancePaise > 0L }.forEach { cust ->
            if (cust.whatsappOptOut) {
                skippedOptOut++
                return@forEach
            }
            val rawPhone = cust.whatsappNumber ?: cust.mobile
            val normalized = normalizePhoneNumber(rawPhone, defaultCountryCode)
            if (normalized == null) {
                skippedMissingPhone++
                return@forEach
            }
            val draft = renderTemplate(
                templateBody = templateBody,
                customerName = cust.fullName,
                businessName = businessName,
                outstandingAmount = CurrencyFormatter.formatInr(cust.currentBalancePaise),
                transactionDate = dateLabel,
                businessPhone = businessPhone.orEmpty()
            )
            entries.add(
                BatchQueueEntry(
                    customerId = cust.id,
                    customerName = cust.fullName,
                    rawPhone = rawPhone,
                    normalizedPhone = normalized,
                    balancePaise = cust.currentBalancePaise,
                    draftMessage = draft
                )
            )
        }
        return BatchQueueBuildResult(
            entries = entries,
            skippedOptOutCount = skippedOptOut,
            skippedMissingPhoneCount = skippedMissingPhone
        )
    }
}
