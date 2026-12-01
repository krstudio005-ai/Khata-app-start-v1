package com.example.util

import android.content.Context
import android.net.Uri
import com.example.domain.Business
import com.example.domain.Customer
import com.example.domain.Expense
import com.example.domain.MessageTemplate
import com.example.domain.Product
import com.example.domain.Supplier
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Zero-cost local media storage (Android Photo Picker -> app-private filesDir/media)
 * and user-initiated Storage Access Framework (SAF) JSON backup/restore utilities.
 *
 * Never uses Firebase Cloud Storage and never stores base64 images inside Firestore.
 */
object LocalMediaAndBackupManager {

    const val BACKUP_SCHEMA_VERSION = 1

    private fun mediaDir(context: Context): File {
        val dir = File(context.filesDir, "media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Copies a user-picked image URI (from Android Photo Picker) into app-private storage
     * for persistent offline display. Returns the absolute local path on success.
     */
    fun copyPickedImageToAppStorage(
        context: Context,
        sourceUri: Uri,
        prefix: String
    ): Result<String> {
        return try {
            val safePrefix = prefix.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { "img" }
            val destFile = File(mediaDir(context), "${safePrefix}_${UUID.randomUUID().toString().take(12)}.jpg")
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: return Result.failure(IllegalStateException("Unable to read selected image."))
            input.use { stream ->
                FileOutputStream(destFile).use { out ->
                    stream.copyTo(out)
                }
            }
            Result.success(destFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Resolves a stored local media path safely. Returns null if empty, missing, or deleted
     * (e.g., when viewing the same Firestore business on another device).
     */
    fun resolveExistingLocalImage(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    fun deleteLocalImageIfOwned(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            val root = mediaDir(context).canonicalPath
            if (file.canonicalPath.startsWith(root) && file.exists()) {
                file.delete()
            }
        }
    }

    // =========================================================================
    // USER-INITIATED LOCAL JSON BACKUP & RESTORE (SAF)
    // =========================================================================

    data class BackupCustomerRecord(
        val fullName: String,
        val mobile: String?,
        val whatsappNumber: String?,
        val address: String?,
        val email: String?,
        val openingBalancePaise: Long,
        val creditLimitPaise: Long?,
        val category: String?,
        val notes: String?
    )

    data class BackupProductRecord(
        val name: String,
        val sku: String?,
        val barcode: String?,
        val category: String?,
        val brand: String?,
        val purchaseCostPaise: Long,
        val sellingPricePaise: Long,
        val taxRateBps: Long,
        val stockMilli: Long,
        val minStockMilli: Long,
        val targetStockMilli: Long,
        val unit: String,
        val description: String?
    )

    data class BackupSupplierRecord(
        val name: String,
        val phone: String?,
        val whatsappNumber: String?,
        val address: String?,
        val gstin: String?,
        val contactPerson: String?,
        val notes: String?
    )

    data class BackupExpenseRecord(
        val amountPaise: Long,
        val category: String,
        val paymentMethod: String,
        val paidStatus: String,
        val description: String,
        val notes: String?,
        val expenseDateEpochMs: Long
    )

    data class BackupTemplateRecord(
        val templateKey: String,
        val title: String,
        val body: String
    )

    data class ParsedBusinessBackup(
        val schemaVersion: Int,
        val exportedAtEpochMs: Long,
        val businessName: String,
        val ownerName: String,
        val phone: String?,
        val address: String?,
        val gstin: String?,
        val appDisplayName: String,
        val customers: List<BackupCustomerRecord>,
        val products: List<BackupProductRecord>,
        val suppliers: List<BackupSupplierRecord>,
        val expenses: List<BackupExpenseRecord>,
        val templates: List<BackupTemplateRecord>
    )

    fun buildBusinessBackupJson(
        business: Business,
        customers: List<Customer>,
        products: List<Product>,
        suppliers: List<Supplier>,
        expenses: List<Expense>,
        templates: List<MessageTemplate>,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", "Khata & Stock Manager")
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAtEpochMs", exportedAtEpochMs)
            put("note", "Local JSON backup. Device-local logo/product image files are not embedded.")
            put("business", JSONObject().apply {
                put("businessName", business.businessName)
                put("ownerName", business.ownerName)
                put("phone", business.phone)
                put("address", business.address)
                put("gstin", business.gstin)
                put("appDisplayName", business.appDisplayName)
                put("currencyCode", business.currencyCode)
                put("invoicePrefix", business.invoicePrefix)
                put("defaultUnit", business.defaultUnit)
            })
            put("customers", JSONArray().apply {
                customers.filter { !it.archived }.forEach { c ->
                    put(JSONObject().apply {
                        put("fullName", c.fullName)
                        put("mobile", c.mobile)
                        put("whatsappNumber", c.whatsappNumber)
                        put("address", c.address)
                        put("email", c.email)
                        put("openingBalancePaise", c.currentBalancePaise)
                        put("creditLimitPaise", c.creditLimitPaise)
                        put("category", c.category)
                        put("notes", c.notes)
                    })
                }
            })
            put("products", JSONArray().apply {
                products.filter { !it.archived }.forEach { p ->
                    put(JSONObject().apply {
                        put("name", p.name)
                        put("sku", p.sku)
                        put("barcode", p.barcode)
                        put("category", p.category)
                        put("brand", p.brand)
                        put("purchaseCostPaise", p.avgCostPaise.takeIf { it > 0L } ?: p.purchaseCostPaise)
                        put("sellingPricePaise", p.sellingPricePaise)
                        put("taxRateBps", p.taxRateBps)
                        put("stockMilli", p.stockMilli.coerceAtLeast(0L))
                        put("minStockMilli", p.minStockMilli)
                        put("targetStockMilli", p.targetStockMilli)
                        put("unit", p.unit)
                        put("description", p.description)
                    })
                }
            })
            put("suppliers", JSONArray().apply {
                suppliers.filter { !it.archived }.forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("phone", s.phone)
                        put("whatsappNumber", s.whatsappNumber)
                        put("address", s.address)
                        put("gstin", s.gstin)
                        put("contactPerson", s.contactPerson)
                        put("notes", s.notes)
                    })
                }
            })
            put("expenses", JSONArray().apply {
                expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("amountPaise", e.amountPaise)
                        put("category", e.category)
                        put("paymentMethod", e.paymentMethod)
                        put("paidStatus", e.paidStatus)
                        put("description", e.description)
                        put("notes", e.notes)
                        put("expenseDateEpochMs", e.expenseDateEpochMs)
                    })
                }
            })
            put("templates", JSONArray().apply {
                templates.forEach { t ->
                    put(JSONObject().apply {
                        put("templateKey", t.templateKey)
                        put("title", t.title)
                        put("body", t.body)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun parseAndValidateBackupJson(rawJson: String): Result<ParsedBusinessBackup> {
        return try {
            val root = JSONObject(rawJson)
            val version = root.optInt("schemaVersion", -1)
            if (version != BACKUP_SCHEMA_VERSION) {
                return Result.failure(IllegalArgumentException("Unsupported or invalid backup file (schemaVersion=$version)."))
            }
            val bizObj = root.optJSONObject("business")
                ?: return Result.failure(IllegalArgumentException("Backup file is missing business profile metadata."))
            val bizName = bizObj.optString("businessName", "").trim()
            if (bizName.isEmpty()) {
                return Result.failure(IllegalArgumentException("Backup business name cannot be empty."))
            }

            fun JSONObject.optNullableString(key: String): String? {
                if (!has(key) || isNull(key)) return null
                return optString(key, "").trim().takeIf { it.isNotEmpty() }
            }

            val customers = mutableListOf<BackupCustomerRecord>()
            val custArr = root.optJSONArray("customers") ?: JSONArray()
            for (i in 0 until custArr.length()) {
                val c = custArr.optJSONObject(i) ?: continue
                val name = c.optString("fullName", "").trim()
                if (name.isEmpty()) continue
                customers.add(
                    BackupCustomerRecord(
                        fullName = name,
                        mobile = c.optNullableString("mobile"),
                        whatsappNumber = c.optNullableString("whatsappNumber"),
                        address = c.optNullableString("address"),
                        email = c.optNullableString("email"),
                        openingBalancePaise = c.optLong("openingBalancePaise", 0L),
                        creditLimitPaise = if (c.has("creditLimitPaise") && !c.isNull("creditLimitPaise")) c.optLong("creditLimitPaise") else null,
                        category = c.optNullableString("category"),
                        notes = c.optNullableString("notes")
                    )
                )
            }

            val products = mutableListOf<BackupProductRecord>()
            val prodArr = root.optJSONArray("products") ?: JSONArray()
            for (i in 0 until prodArr.length()) {
                val p = prodArr.optJSONObject(i) ?: continue
                val name = p.optString("name", "").trim()
                if (name.isEmpty()) continue
                products.add(
                    BackupProductRecord(
                        name = name,
                        sku = p.optNullableString("sku"),
                        barcode = p.optNullableString("barcode"),
                        category = p.optNullableString("category"),
                        brand = p.optNullableString("brand"),
                        purchaseCostPaise = p.optLong("purchaseCostPaise", 0L).coerceAtLeast(0L),
                        sellingPricePaise = p.optLong("sellingPricePaise", 0L).coerceAtLeast(0L),
                        taxRateBps = p.optLong("taxRateBps", 0L).coerceIn(0L, 5000L),
                        stockMilli = p.optLong("stockMilli", 0L).coerceAtLeast(0L),
                        minStockMilli = p.optLong("minStockMilli", 5_000L).coerceAtLeast(0L),
                        targetStockMilli = p.optLong("targetStockMilli", 20_000L).coerceAtLeast(0L),
                        unit = p.optString("unit", "pcs").ifBlank { "pcs" },
                        description = p.optNullableString("description")
                    )
                )
            }

            val suppliers = mutableListOf<BackupSupplierRecord>()
            val supArr = root.optJSONArray("suppliers") ?: JSONArray()
            for (i in 0 until supArr.length()) {
                val s = supArr.optJSONObject(i) ?: continue
                val name = s.optString("name", "").trim()
                if (name.isEmpty()) continue
                suppliers.add(
                    BackupSupplierRecord(
                        name = name,
                        phone = s.optNullableString("phone"),
                        whatsappNumber = s.optNullableString("whatsappNumber"),
                        address = s.optNullableString("address"),
                        gstin = s.optNullableString("gstin"),
                        contactPerson = s.optNullableString("contactPerson"),
                        notes = s.optNullableString("notes")
                    )
                )
            }

            val expenses = mutableListOf<BackupExpenseRecord>()
            val expArr = root.optJSONArray("expenses") ?: JSONArray()
            for (i in 0 until expArr.length()) {
                val e = expArr.optJSONObject(i) ?: continue
                val amt = e.optLong("amountPaise", 0L)
                if (amt <= 0L) continue
                val method = e.optString("paymentMethod", "CASH")
                    .takeIf { it in listOf("CASH", "UPI", "BANK_TRANSFER", "OTHER") } ?: "CASH"
                val paidStatus = e.optString("paidStatus", "PAID")
                    .takeIf { it in listOf("PAID", "UNPAID_BILL") } ?: "PAID"
                expenses.add(
                    BackupExpenseRecord(
                        amountPaise = amt,
                        category = e.optString("category", "Miscellaneous").ifBlank { "Miscellaneous" },
                        paymentMethod = method,
                        paidStatus = paidStatus,
                        description = e.optString("description", "Restored Expense").ifBlank { "Restored Expense" },
                        notes = e.optNullableString("notes"),
                        expenseDateEpochMs = e.optLong("expenseDateEpochMs", System.currentTimeMillis()).coerceAtLeast(1L)
                    )
                )
            }

            val templates = mutableListOf<BackupTemplateRecord>()
            val tplArr = root.optJSONArray("templates") ?: JSONArray()
            for (i in 0 until tplArr.length()) {
                val t = tplArr.optJSONObject(i) ?: continue
                val key = t.optString("templateKey", "").trim()
                val body = t.optString("body", "").trim()
                if (key.isEmpty() || body.isEmpty()) continue
                templates.add(
                    BackupTemplateRecord(
                        templateKey = key,
                        title = t.optString("title", key).ifBlank { key },
                        body = body
                    )
                )
            }

            Result.success(
                ParsedBusinessBackup(
                    schemaVersion = version,
                    exportedAtEpochMs = root.optLong("exportedAtEpochMs", System.currentTimeMillis()),
                    businessName = bizName,
                    ownerName = bizObj.optString("ownerName", "Owner").ifBlank { "Owner" },
                    phone = bizObj.optNullableString("phone"),
                    address = bizObj.optNullableString("address"),
                    gstin = bizObj.optNullableString("gstin"),
                    appDisplayName = bizObj.optString("appDisplayName", "Khata & Stock Manager").ifBlank { "Khata & Stock Manager" },
                    customers = customers,
                    products = products,
                    suppliers = suppliers,
                    expenses = expenses,
                    templates = templates
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid JSON backup file: ${e.localizedMessage ?: "parse error"}", e))
        }
    }

    fun writeTextToSafUri(context: Context, uri: Uri, content: String): Result<Unit> {
        return try {
            val out = context.contentResolver.openOutputStream(uri)
                ?: return Result.failure(IllegalStateException("Could not open selected destination file."))
            out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun readTextFromSafUri(context: Context, uri: Uri): Result<String> {
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Could not open selected backup file."))
            val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
