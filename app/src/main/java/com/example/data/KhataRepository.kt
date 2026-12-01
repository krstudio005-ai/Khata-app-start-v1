package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.Business
import com.example.domain.BusinessMode
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.DashboardWidgetKeys
import com.example.domain.Expense
import com.example.domain.InventoryCostingEngine
import com.example.domain.InventoryMovement
import com.example.domain.LedgerCalculator
import com.example.domain.LedgerTxType
import com.example.domain.MessageTemplate
import com.example.domain.PaymentAllocationItem
import com.example.domain.Product
import com.example.domain.PurchaseOrder
import com.example.domain.ReminderTask
import com.example.domain.Sale
import com.example.domain.StockMovementType
import com.example.domain.Supplier
import com.example.domain.UdhaarLineItem
import com.example.domain.UserProfile
import com.example.domain.WhatsAppEngine
import com.example.util.LocalMediaAndBackupManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class KhataRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> observeCollection(
        businessId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/$collectionName"
        emitAll(
            db.collection("businesses").document(businessId).collection(collectionName)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeBusinesses(userId: String): Flow<List<Business>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user business query" }
        emitAll(
            db.collection("businesses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, "businesses")
                    }
                    throw error
                }
        )
    }

    fun observeCustomers(businessId: String) = observeCollection(businessId, "customers", Customer::class.java)
    fun observeCustomerTransactions(businessId: String) = observeCollection(businessId, "customerTransactions", CustomerTransaction::class.java)
    fun observeProducts(businessId: String) = observeCollection(businessId, "products", Product::class.java)
    fun observeInventoryMovements(businessId: String) = observeCollection(businessId, "inventoryMovements", InventoryMovement::class.java)
    fun observeSuppliers(businessId: String) = observeCollection(businessId, "suppliers", Supplier::class.java)
    fun observePurchases(businessId: String) = observeCollection(businessId, "purchases", PurchaseOrder::class.java)
    fun observeSales(businessId: String) = observeCollection(businessId, "sales", Sale::class.java)
    fun observeExpenses(businessId: String) = observeCollection(businessId, "expenses", Expense::class.java)
    fun observeMessageTemplates(businessId: String) = observeCollection(businessId, "messageTemplates", MessageTemplate::class.java)
    fun observeReminders(businessId: String) = observeCollection(businessId, "reminders", ReminderTask::class.java)

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "Shop Owner" }.take(100),
                    "email" to email?.take(160),
                    "themeMode" to "SYSTEM",
                    "accentPreset" to "EMERALD",
                    "densityMode" to "COMFORTABLE",
                    "languageCode" to "en",
                    "onboardingCompleted" to false,
                    "checklistDismissed" to false,
                    "dashboardWidgets" to DashboardWidgetKeys.defaultOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        activeBusinessId: String? = null,
        themeMode: String? = null,
        accentPreset: String? = null,
        customAccentHex: String? = null,
        densityMode: String? = null,
        dashboardLayout: String? = null,
        defaultDateRange: String? = null,
        languageCode: String? = null,
        onboardingCompleted: Boolean? = null,
        checklistDismissed: Boolean? = null,
        dashboardWidgets: List<String>? = null
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            activeBusinessId?.let { updates["activeBusinessId"] = it.take(128) }
            themeMode?.let { updates["themeMode"] = it }
            accentPreset?.let { updates["accentPreset"] = it }
            customAccentHex?.let { updates["customAccentHex"] = it.take(12) }
            densityMode?.let { updates["densityMode"] = it }
            dashboardLayout?.let { updates["dashboardLayout"] = it }
            defaultDateRange?.let { updates["defaultDateRange"] = it }
            languageCode?.let { updates["languageCode"] = it }
            onboardingCompleted?.let { updates["onboardingCompleted"] = it }
            checklistDismissed?.let { updates["checklistDismissed"] = it }
            dashboardWidgets?.let { updates["dashboardWidgets"] = it.take(20) }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically creates a new business, its OWNER membership record, its 10 default WhatsApp
     * templates, and sets it as the user's activeBusinessId.
     */
    suspend fun createBusiness(
        businessName: String,
        ownerName: String,
        phone: String?,
        address: String?,
        gstin: String?,
        appDisplayName: String = "Khata & Stock Manager",
        businessMode: BusinessMode = BusinessMode.UDHAAR_AND_STOCK,
        whatsappNumber: String? = null,
        city: String? = null,
        state: String? = null,
        pinCode: String? = null,
        businessCategory: String? = null,
        businessDescription: String? = null,
        logoUri: String? = null,
        defaultLanguage: String = "en"
    ): Result<String> {
        val bizId = "biz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/$bizId"
        return try {
            val uid = requireUserId()
            require(businessName.isNotBlank()) { "Business name is required" }
            ensureUserProfile(ownerName.ifBlank { auth.currentUser?.displayName ?: "Owner" }, auth.currentUser?.email)
            val safeOwner = ownerName.ifBlank { auth.currentUser?.displayName ?: "Owner" }.take(100)
            val batch = db.batch()
            val bizRef = db.collection("businesses").document(bizId)
            val bizPayload = mapOf(
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "appDisplayName" to appDisplayName.ifBlank { "Khata & Stock Manager" }.take(60),
                "businessName" to businessName.trim().take(120),
                "ownerName" to safeOwner,
                "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "whatsappNumber" to whatsappNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "address" to address?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "city" to city?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "state" to state?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "pinCode" to pinCode?.trim()?.takeIf { it.isNotEmpty() }?.take(16),
                "businessCategory" to businessCategory?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "businessDescription" to businessDescription?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "gstin" to gstin?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()?.take(32),
                "logoUri" to logoUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "businessMode" to businessMode.name,
                "modeSelectionConfirmed" to true,
                "defaultLanguage" to defaultLanguage.takeIf { it in listOf("en", "hi", "kn") }.orEmpty().ifBlank { "en" },
                "currencyCode" to "INR",
                "dateFormat" to "dd MMM yyyy",
                "defaultPaymentMethod" to "CASH",
                "defaultLowStockMilli" to 5_000L,
                "defaultTargetStockMilli" to 20_000L,
                "allowNegativeStock" to false,
                "defaultUnit" to "pcs",
                "defaultCreditLimitPaise" to 500_000L,
                "invoicePrefix" to "INV",
                "nextInvoiceNumber" to 1L,
                "defaultTaxBps" to 0L,
                "allowSaleDiscount" to true,
                "costingMethod" to "MOVING_WEIGHTED_AVERAGE",
                "defaultCountryCode" to "91",
                "notificationsEnabled" to true,
                "quietHoursStart" to 22L,
                "quietHoursEnd" to 7L,
                "licenseStatus" to "DEMO",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(bizRef, bizPayload)

            val memberRef = bizRef.collection("members").document(uid)
            val memberPayload = mapOf(
                "userId" to uid,
                "businessId" to bizId,
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "role" to "OWNER",
                "displayName" to safeOwner,
                "email" to auth.currentUser?.email?.take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(memberRef, memberPayload)

            // Seed the 10 editable WhatsApp templates atomically
            WhatsAppEngine.defaultTemplates.forEach { tpl ->
                val tplRef = bizRef.collection("messageTemplates").document(tpl.key)
                batch.set(
                    tplRef,
                    mapOf(
                        "businessId" to bizId,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "templateKey" to tpl.key,
                        "title" to tpl.title,
                        "body" to tpl.body,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Update user's activeBusinessId & onboardingCompleted
            val userRef = db.collection("users").document(uid)
            batch.update(
                userRef,
                mapOf(
                    "activeBusinessId" to bizId,
                    "onboardingCompleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(bizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSettings(
        businessId: String,
        updates: Map<String, Any?>
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUserId()
            val clean = buildMap<String, Any> {
                updates.forEach { (k, v) -> if (v != null) put(k, v) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("businesses").document(businessId).update(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * One-time mode confirmation for existing/legacy businesses created before Dual Business Modes.
     * Enforced by Firestore rules so modeSelectionConfirmed can only transition from unset/false -> true once.
     */
    suspend fun confirmLegacyBusinessMode(
        businessId: String,
        mode: BusinessMode
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .update(
                    mapOf(
                        "businessMode" to mode.name,
                        "modeSelectionConfirmed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CUSTOMERS & KHATA LEDGER ---

    suspend fun createCustomer(
        business: Business,
        fullName: String,
        mobile: String?,
        whatsappNumber: String?,
        address: String?,
        email: String?,
        openingBalancePaise: Long,
        creditLimitPaise: Long?,
        category: String?,
        tags: List<String>,
        notes: String?,
        dueDateEpochMs: Long? = null,
        udhaarFrequency: String? = null,
        repaymentFrequency: String? = null,
        expectedPaymentDateEpochMs: Long? = null,
        preferredLanguage: String = "en",
        preferredPaymentMethod: String? = null
    ): Result<String> {
        val custId = "cust_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/customers/$custId"
        return try {
            requireUserId()
            require(fullName.isNotBlank()) { "Customer name is required" }
            val effectiveWhatsapp = whatsappNumber?.trim()?.takeIf { it.isNotEmpty() }
            val nowMs = System.currentTimeMillis()
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "fullName" to fullName.trim().take(120),
                "mobile" to mobile?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "whatsappNumber" to effectiveWhatsapp?.take(30),
                "address" to address?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "email" to email?.trim()?.takeIf { it.isNotEmpty() }?.take(160),
                "openingBalancePaise" to openingBalancePaise,
                "currentBalancePaise" to openingBalancePaise,
                "totalCreditPaise" to if (openingBalancePaise > 0L) openingBalancePaise else 0L,
                "totalPaidPaise" to 0L,
                "totalSalesPaise" to 0L,
                "creditLimitPaise" to creditLimitPaise,
                "category" to category?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                "tags" to tags.map { it.trim() }.filter { it.isNotEmpty() }.take(10),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "udhaarFrequency" to udhaarFrequency?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                "repaymentFrequency" to repaymentFrequency?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                "expectedPaymentDateEpochMs" to expectedPaymentDateEpochMs,
                "preferredLanguage" to preferredLanguage.takeIf { it in listOf("en", "hi", "kn") }.orEmpty().ifBlank { "en" },
                "preferredPaymentMethod" to preferredPaymentMethod?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "currentCycleNumber" to 1,
                "whatsappOptOut" to false,
                "archived" to false,
                "dueDateEpochMs" to (dueDateEpochMs ?: expectedPaymentDateEpochMs),
                "lastTransactionEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("businesses").document(business.id)
                .collection("customers").document(custId)
                .set(payload)
                .await()
            Result.success(custId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerProfile(
        businessId: String,
        customerId: String,
        updates: Map<String, Any?>
    ): Result<Unit> {
        val path = "businesses/$businessId/customers/$customerId"
        return try {
            requireUserId()
            val clean = buildMap<String, Any> {
                updates.forEach { (k, v) -> if (v != null) put(k, v) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("businesses").document(businessId)
                .collection("customers").document(customerId)
                .update(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically records a customer ledger transaction (Udhaar, Payment, Settlement, Adjustment)
     * with idempotency protection so balance projection and ledger entries can never diverge.
     */
    suspend fun recordCustomerTransaction(
        business: Business,
        customerId: String,
        requestedType: LedgerTxType,
        amountPaise: Long,
        description: String?,
        paymentMethod: String?,
        referenceNumber: String?,
        transactionDateEpochMs: Long = System.currentTimeMillis(),
        idempotencyKey: String = "tx_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    ): Result<String> {
        val path = "businesses/${business.id}/customerTransactions"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Amount must be greater than zero" }
            val bizRef = db.collection("businesses").document(business.id)
            val custRef = bizRef.collection("customers").document(customerId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)
            val txId = "ctx_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val txRef = bizRef.collection("customerTransactions").document(txId)

            db.runTransaction { tr ->
                val idemSnap = tr.get(idemRef)
                if (idemSnap.exists()) return@runTransaction // Idempotent replay protection

                val custSnap = tr.get(custRef)
                val currentBalance = custSnap.getLong("currentBalancePaise")
                    ?: throw IllegalStateException("Customer record not found")
                val totalCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                val totalPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                val totalSales = custSnap.getLong("totalSalesPaise") ?: 0L
                val customerName = custSnap.getString("fullName") ?: "Customer"

                val outcome = LedgerCalculator.applyTransaction(
                    currentBalancePaise = currentBalance,
                    requestedType = requestedType,
                    amountPaise = amountPaise
                )

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "CUSTOMER_TX_${outcome.effectiveType.name}",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val txPayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "customerId" to customerId,
                    "customerName" to customerName,
                    "type" to outcome.effectiveType.name,
                    "amountPaise" to amountPaise,
                    "signedDeltaPaise" to outcome.signedDeltaPaise,
                    "balanceAfterPaise" to outcome.newBalancePaise,
                    "currencyCode" to business.currencyCode,
                    "transactionDateEpochMs" to transactionDateEpochMs,
                    "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                    "paymentMethod" to paymentMethod?.takeIf { it.isNotBlank() }?.take(40),
                    "referenceNumber" to referenceNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                    "createdByUid" to uid,
                    "idempotencyKey" to idempotencyKey,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tr.set(txRef, txPayload)

                tr.update(
                    custRef,
                    mapOf(
                        "currentBalancePaise" to outcome.newBalancePaise,
                        "totalCreditPaise" to (totalCredit + outcome.creditAddedPaise),
                        "totalPaidPaise" to (totalPaid + outcome.paymentRecordedPaise),
                        "totalSalesPaise" to totalSales,
                        "lastTransactionEpochMs" to transactionDateEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically reverses an existing erroneous customer ledger entry via a new auditable REVERSAL entry.
     * Never deletes or overwrites historical entries.
     */
    suspend fun reverseCustomerTransaction(
        business: Business,
        original: CustomerTransaction,
        reason: String
    ): Result<String> {
        val idemKey = "rev_${original.id}"
        val path = "businesses/${business.id}/customerTransactions"
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val custRef = bizRef.collection("customers").document(original.customerId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idemKey)
            val txId = "rev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val txRef = bizRef.collection("customerTransactions").document(txId)
            val nowMs = System.currentTimeMillis()

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction
                val custSnap = tr.get(custRef)
                val currentBalance = custSnap.getLong("currentBalancePaise") ?: 0L
                val totalCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                val totalPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                val totalSales = custSnap.getLong("totalSalesPaise") ?: 0L

                val outcome = LedgerCalculator.buildReversal(currentBalance, original.signedDeltaPaise)

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "REVERSE_CUSTOMER_TX",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tr.set(
                    txRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "customerId" to original.customerId,
                        "customerName" to original.customerName,
                        "type" to LedgerTxType.REVERSAL.name,
                        "amountPaise" to original.amountPaise,
                        "signedDeltaPaise" to outcome.signedDeltaPaise,
                        "balanceAfterPaise" to outcome.newBalancePaise,
                        "currencyCode" to business.currencyCode,
                        "transactionDateEpochMs" to nowMs,
                        "description" to "Reversal: ${reason.trim().ifBlank { "Correction of ${original.type}" }}".take(300),
                        "reversedTransactionId" to original.id,
                        "createdByUid" to uid,
                        "idempotencyKey" to idemKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tr.update(
                    custRef,
                    mapOf(
                        "currentBalancePaise" to outcome.newBalancePaise,
                        "totalCreditPaise" to totalCredit,
                        "totalPaidPaise" to totalPaid,
                        "totalSalesPaise" to totalSales,
                        "lastTransactionEpochMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically records a multi-item Udhaar transaction:
     * - Stores immutable item snapshots (`items`) so later product price edits never rewrite history.
     * - Deducts stock and writes append-only `inventoryMovements` ONLY for items linked to a catalog `productId`.
     * - Custom items (productId == null) never modify inventory.
     */
    suspend fun recordMultiItemUdhaar(
        business: Business,
        customerId: String,
        items: List<UdhaarLineItem>,
        cycleNumber: Int,
        notes: String?,
        transactionDateEpochMs: Long = System.currentTimeMillis(),
        idempotencyKey: String = "mud_${UUID.randomUUID().toString().replace("-", "").take(18)}"
    ): Result<String> {
        val path = "businesses/${business.id}/customerTransactions"
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty()) { "Add at least one item" }
            val totalPaise = items.sumOf { it.lineTotalPaise }
            require(totalPaise > 0L) { "Total Udhaar amount must be greater than ₹0" }

            val bizRef = db.collection("businesses").document(business.id)
            val custRef = bizRef.collection("customers").document(customerId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)
            val txId = "ctx_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val txRef = bizRef.collection("customerTransactions").document(txId)

            val catalogProductIds = items.mapNotNull { it.productId?.takeIf { id -> id.isNotBlank() } }.distinct()

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction

                // Firestore transactions require all reads before writes
                val custSnap = tr.get(custRef)
                val currentBalance = custSnap.getLong("currentBalancePaise")
                    ?: throw IllegalStateException("Customer record not found")
                val totalCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                val totalPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                val totalSales = custSnap.getLong("totalSalesPaise") ?: 0L
                val customerName = custSnap.getString("fullName") ?: "Customer"

                val productSnapshots = catalogProductIds.associateWith { pid ->
                    tr.get(bizRef.collection("products").document(pid))
                }

                val outcome = LedgerCalculator.applyTransaction(
                    currentBalancePaise = currentBalance,
                    requestedType = LedgerTxType.UDHAAR,
                    amountPaise = totalPaise
                )

                val summaryDesc = buildString {
                    val names = items.take(3).joinToString(", ") { it.name }
                    append(names)
                    if (items.size > 3) append(" +${items.size - 3} more")
                    if (!notes.isNullOrBlank()) append(" • ${notes.trim()}")
                }.take(480)

                val serializedItems = items.mapIndexed { idx, line ->
                    buildMap<String, Any> {
                        put("lineId", line.lineId.ifBlank { "ln_${idx + 1}" })
                        line.productId?.takeIf { it.isNotBlank() }?.let { put("productId", it) }
                        put("name", line.name.trim().take(120))
                        put("qtyMilli", line.qtyMilli.coerceAtLeast(1L))
                        put("unit", line.unit.trim().ifBlank { "pcs" }.take(24))
                        put("unitPricePaise", line.unitPricePaise.coerceAtLeast(0L))
                        put("discountPaise", line.discountPaise.coerceAtLeast(0L))
                        put("lineTotalPaise", line.lineTotalPaise.coerceAtLeast(0L))
                        line.note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("note", it.take(160)) }
                    }
                }

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "MULTI_ITEM_UDHAAR",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tr.set(
                    txRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "customerId" to customerId,
                        "customerName" to customerName,
                        "type" to LedgerTxType.UDHAAR.name,
                        "amountPaise" to totalPaise,
                        "signedDeltaPaise" to outcome.signedDeltaPaise,
                        "balanceAfterPaise" to outcome.newBalancePaise,
                        "currencyCode" to business.currencyCode,
                        "transactionDateEpochMs" to transactionDateEpochMs,
                        "description" to summaryDesc,
                        "cycleNumber" to cycleNumber.coerceAtLeast(1),
                        "items" to serializedItems,
                        "createdByUid" to uid,
                        "idempotencyKey" to idempotencyKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tr.update(
                    custRef,
                    mapOf(
                        "currentBalancePaise" to outcome.newBalancePaise,
                        "totalCreditPaise" to (totalCredit + outcome.creditAddedPaise),
                        "totalPaidPaise" to totalPaid,
                        "totalSalesPaise" to (totalSales + totalPaise),
                        "currentCycleNumber" to cycleNumber.coerceAtLeast(1),
                        "lastTransactionEpochMs" to transactionDateEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Deduct stock for catalog-linked items (aggregated by productId)
                val qtyByProduct = items
                    .filter { !it.productId.isNullOrBlank() }
                    .groupBy { it.productId!! }
                    .mapValues { (_, list) -> list.sumOf { it.qtyMilli } }

                qtyByProduct.forEach { (pid, deductMilli) ->
                    val pSnap = productSnapshots[pid]
                    if (pSnap != null && pSnap.exists() && deductMilli > 0L) {
                        val tracked = pSnap.getBoolean("quantityTracked") ?: true
                        if (tracked) {
                            val currentStock = pSnap.getLong("stockMilli") ?: 0L
                            val avgCost = pSnap.getLong("avgCostPaise") ?: 0L
                            val purchaseCost = pSnap.getLong("purchaseCostPaise") ?: 0L
                            val pName = pSnap.getString("name") ?: "Product"
                            val pUnit = pSnap.getString("unit") ?: "pcs"
                            val newStock = if (business.allowNegativeStock) {
                                currentStock - deductMilli
                            } else {
                                (currentStock - deductMilli).coerceAtLeast(0L)
                            }
                            val actualDelta = newStock - currentStock
                            if (actualDelta != 0L) {
                                tr.update(
                                    bizRef.collection("products").document(pid),
                                    mapOf(
                                        "stockMilli" to newStock,
                                        "avgCostPaise" to avgCost,
                                        "purchaseCostPaise" to purchaseCost,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                                val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                                tr.set(
                                    bizRef.collection("inventoryMovements").document(movId),
                                    mapOf(
                                        "businessId" to business.id,
                                        "ownerId" to business.ownerId,
                                        "memberUids" to business.memberUids,
                                        "productId" to pid,
                                        "productName" to pName,
                                        "deltaMilli" to actualDelta,
                                        "stockAfterMilli" to newStock,
                                        "unit" to pUnit,
                                        "unitCostPaise" to avgCost,
                                        "movementType" to StockMovementType.SALE_DEDUCTION.name,
                                        "sourceReference" to txId,
                                        "reason" to "Udhaar to $customerName".take(200),
                                        "actorUid" to uid,
                                        "idempotencyKey" to "${idempotencyKey}_$pid",
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                    }
                }
            }.await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically records a customer payment with explicit FIFO or Manual item allocations,
     * customer advance tracking, and automatic settlement cycle progression.
     */
    suspend fun recordAllocatedPayment(
        business: Business,
        customerId: String,
        amountPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        notes: String?,
        receiptUri: String?,
        cycleNumber: Int,
        allocationMode: String,
        allocations: List<PaymentAllocationItem>,
        advanceCreatedPaise: Long,
        closesCycle: Boolean,
        transactionDateEpochMs: Long = System.currentTimeMillis(),
        idempotencyKey: String = "pay_${UUID.randomUUID().toString().replace("-", "").take(18)}"
    ): Result<String> {
        val path = "businesses/${business.id}/customerTransactions"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Payment amount must be greater than ₹0" }
            val bizRef = db.collection("businesses").document(business.id)
            val custRef = bizRef.collection("customers").document(customerId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)
            val txId = "ctx_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val txRef = bizRef.collection("customerTransactions").document(txId)

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction

                val custSnap = tr.get(custRef)
                val currentBalance = custSnap.getLong("currentBalancePaise")
                    ?: throw IllegalStateException("Customer record not found")
                val totalCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                val totalPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                val totalSales = custSnap.getLong("totalSalesPaise") ?: 0L
                val customerName = custSnap.getString("fullName") ?: "Customer"

                val outcome = LedgerCalculator.applyTransaction(
                    currentBalancePaise = currentBalance,
                    requestedType = LedgerTxType.PAYMENT_RECEIVED,
                    amountPaise = amountPaise
                )

                val serializedAllocations = allocations.map { alloc ->
                    buildMap<String, Any> {
                        put("targetTxId", alloc.targetTxId)
                        alloc.targetLineId?.let { put("targetLineId", it) }
                        put("targetLabel", alloc.targetLabel.take(120))
                        put("allocatedPaise", alloc.allocatedPaise.coerceAtLeast(0L))
                    }
                }

                val nextCycleNumber = if (closesCycle) cycleNumber + 1 else cycleNumber.coerceAtLeast(1)

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "ALLOCATED_PAYMENT",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val txPayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "customerId" to customerId,
                    "customerName" to customerName,
                    "type" to outcome.effectiveType.name,
                    "amountPaise" to amountPaise,
                    "signedDeltaPaise" to outcome.signedDeltaPaise,
                    "balanceAfterPaise" to outcome.newBalancePaise,
                    "currencyCode" to business.currencyCode,
                    "transactionDateEpochMs" to transactionDateEpochMs,
                    "description" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(480),
                    "paymentMethod" to paymentMethod.take(40),
                    "customPaymentMethod" to customPaymentMethod?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                    "referenceNumber" to referenceNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                    "cycleNumber" to cycleNumber.coerceAtLeast(1),
                    "allocations" to serializedAllocations,
                    "allocationMode" to allocationMode.take(24),
                    "advanceCreatedPaise" to advanceCreatedPaise.coerceAtLeast(0L),
                    "receiptUri" to receiptUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "createdByUid" to uid,
                    "idempotencyKey" to idempotencyKey,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tr.set(txRef, txPayload)

                tr.update(
                    custRef,
                    mapOf(
                        "currentBalancePaise" to outcome.newBalancePaise,
                        "totalCreditPaise" to totalCredit,
                        "totalPaidPaise" to (totalPaid + outcome.paymentRecordedPaise),
                        "totalSalesPaise" to totalSales,
                        "currentCycleNumber" to nextCycleNumber,
                        "lastTransactionEpochMs" to transactionDateEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- PRODUCTS & INVENTORY MOVEMENTS ---

    suspend fun createProduct(
        business: Business,
        name: String,
        sku: String?,
        barcode: String?,
        category: String?,
        brand: String?,
        purchaseCostPaise: Long,
        sellingPricePaise: Long,
        taxRateBps: Long,
        openingStockMilli: Long,
        minStockMilli: Long,
        targetStockMilli: Long,
        unit: String,
        preferredSupplierId: String?,
        preferredSupplierName: String?,
        expiryDateEpochMs: Long?,
        description: String?
    ): Result<String> {
        val prodId = "prod_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/products/$prodId"
        return try {
            val uid = requireUserId()
            require(name.isNotBlank()) { "Product name is required" }
            val bizRef = db.collection("businesses").document(business.id)
            val prodRef = bizRef.collection("products").document(prodId)
            val batch = db.batch()
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "name" to name.trim().take(140),
                "sku" to sku?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "barcode" to barcode?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "category" to category?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "brand" to brand?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "purchaseCostPaise" to purchaseCostPaise.coerceAtLeast(0L),
                "avgCostPaise" to purchaseCostPaise.coerceAtLeast(0L),
                "sellingPricePaise" to sellingPricePaise.coerceAtLeast(0L),
                "taxRateBps" to taxRateBps.coerceAtLeast(0L),
                "stockMilli" to openingStockMilli.coerceAtLeast(0L),
                "minStockMilli" to minStockMilli.coerceAtLeast(0L),
                "targetStockMilli" to targetStockMilli.coerceAtLeast(0L),
                "unit" to unit.trim().ifBlank { "pcs" }.take(32),
                "preferredSupplierId" to preferredSupplierId?.takeIf { it.isNotBlank() },
                "preferredSupplierName" to preferredSupplierName?.takeIf { it.isNotBlank() }?.take(120),
                "expiryDateEpochMs" to expiryDateEpochMs,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(prodRef, payload)

            if (openingStockMilli > 0L) {
                val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val movRef = bizRef.collection("inventoryMovements").document(movId)
                batch.set(
                    movRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to prodId,
                        "productName" to name.trim().take(140),
                        "deltaMilli" to openingStockMilli,
                        "stockAfterMilli" to openingStockMilli,
                        "unit" to unit.trim().ifBlank { "pcs" }.take(32),
                        "unitCostPaise" to purchaseCostPaise.coerceAtLeast(0L),
                        "movementType" to StockMovementType.OPENING_STOCK.name,
                        "reason" to "Initial opening stock",
                        "actorUid" to uid,
                        "idempotencyKey" to "open_$prodId",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(prodId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProductDetails(
        businessId: String,
        productId: String,
        updates: Map<String, Any?>
    ): Result<Unit> {
        val path = "businesses/$businessId/products/$productId"
        return try {
            requireUserId()
            val clean = buildMap<String, Any> {
                updates.forEach { (k, v) -> if (v != null) put(k, v) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("businesses").document(businessId)
                .collection("products").document(productId)
                .update(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically applies an auditable stock movement (Add, Reduce, Damaged, Expired, Physical Count).
     * Never silently overwrites stock without an inventoryMovement document.
     */
    suspend fun recordStockMovement(
        business: Business,
        productId: String,
        movementType: StockMovementType,
        qtyMilli: Long,
        unitCostPaise: Long? = null,
        reason: String? = null,
        isPhysicalCountTarget: Boolean = false,
        idempotencyKey: String = "stk_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    ): Result<Unit> {
        val path = "businesses/${business.id}/inventoryMovements"
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val prodRef = bizRef.collection("products").document(productId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)
            val movRef = bizRef.collection("inventoryMovements").document("mov_${UUID.randomUUID().toString().replace("-", "").take(16)}")

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction
                val pSnap = tr.get(prodRef)
                val currentStock = pSnap.getLong("stockMilli") ?: 0L
                val currentAvgCost = pSnap.getLong("avgCostPaise") ?: 0L
                val currentPurchaseCost = pSnap.getLong("purchaseCostPaise") ?: 0L
                val prodName = pSnap.getString("name") ?: "Product"
                val unit = pSnap.getString("unit") ?: "pcs"

                val delta = if (isPhysicalCountTarget) {
                    qtyMilli - currentStock
                } else if (movementType.isInbound) {
                    qtyMilli
                } else {
                    -qtyMilli
                }

                val newStock = currentStock + delta
                if (newStock < 0L && !business.allowNegativeStock) {
                    throw IllegalStateException("Insufficient stock for $prodName. Enable negative-stock override in Settings if needed.")
                }

                val effectiveCost = unitCostPaise ?: currentPurchaseCost
                val newAvgCost = if (delta > 0L && (movementType == StockMovementType.ADD_STOCK || movementType == StockMovementType.PURCHASE_RECEIPT)) {
                    InventoryCostingEngine.computeMovingWeightedAverageCostPaise(
                        currentStockMilli = currentStock,
                        currentAvgCostPaise = currentAvgCost,
                        acceptedReceiptMilli = delta,
                        receiptUnitCostPaise = effectiveCost
                    )
                } else currentAvgCost

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "STOCK_${movementType.name}",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val movPayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "productId" to productId,
                    "productName" to prodName,
                    "deltaMilli" to delta,
                    "stockAfterMilli" to newStock,
                    "unit" to unit,
                    "unitCostPaise" to effectiveCost,
                    "movementType" to movementType.name,
                    "reason" to reason?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                    "actorUid" to uid,
                    "idempotencyKey" to idempotencyKey,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tr.set(movRef, movPayload)

                tr.update(
                    prodRef,
                    mapOf(
                        "stockMilli" to newStock,
                        "avgCostPaise" to newAvgCost,
                        "purchaseCostPaise" to if (unitCostPaise != null && delta > 0L) unitCostPaise else currentPurchaseCost,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Updates the signed-in user's profile displayName and email after linking a Guest
     * account to Google or Email/Password. Preserves the exact same UID and all businesses.
     */
    suspend fun syncLinkedUserIdentity(
        displayName: String,
        email: String?
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return ensureUserProfile(displayName, email)
            }
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.ifBlank { "Shop Owner" }.take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!email.isNullOrBlank()) {
                updates["email"] = email.trim().take(160)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessLogoPath(
        businessId: String,
        localPath: String?
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUserId()
            val cleanValue: Any = if (localPath.isNullOrBlank()) FieldValue.delete() else localPath.take(500)
            db.collection("businesses").document(businessId)
                .update(
                    mapOf(
                        "logoUri" to cleanValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProductImagePath(
        businessId: String,
        productId: String,
        localPath: String?
    ): Result<Unit> {
        val path = "businesses/$businessId/products/$productId"
        return try {
            requireUserId()
            val cleanValue: Any = if (localPath.isNullOrBlank()) FieldValue.delete() else localPath.take(500)
            db.collection("businesses").document(businessId)
                .collection("products").document(productId)
                .update(
                    mapOf(
                        "imageUri" to cleanValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Imports a user-confirmed, schema-validated local JSON backup as a new business under the
     * current user's UID — never silently overwriting or merging into an existing business.
     */
    suspend fun importValidatedBackup(
        backup: LocalMediaAndBackupManager.ParsedBusinessBackup,
        ops: KhataOperationsRepository
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val restoredName = "${backup.businessName} (Restored)".take(120)
            val newBizId = createBusiness(
                businessName = restoredName,
                ownerName = backup.ownerName,
                phone = backup.phone,
                address = backup.address,
                gstin = backup.gstin,
                appDisplayName = backup.appDisplayName
            ).getOrThrow()

            val restoredBiz = Business(
                id = newBizId,
                ownerId = uid,
                memberUids = listOf(uid),
                businessName = restoredName,
                ownerName = backup.ownerName,
                appDisplayName = backup.appDisplayName
            )

            backup.customers.forEach { c ->
                createCustomer(
                    business = restoredBiz,
                    fullName = c.fullName,
                    mobile = c.mobile,
                    whatsappNumber = c.whatsappNumber,
                    address = c.address,
                    email = c.email,
                    openingBalancePaise = c.openingBalancePaise,
                    creditLimitPaise = c.creditLimitPaise,
                    category = c.category,
                    tags = emptyList(),
                    notes = c.notes
                ).getOrThrow()
            }

            backup.products.forEach { p ->
                createProduct(
                    business = restoredBiz,
                    name = p.name,
                    sku = p.sku,
                    barcode = p.barcode,
                    category = p.category,
                    brand = p.brand,
                    purchaseCostPaise = p.purchaseCostPaise,
                    sellingPricePaise = p.sellingPricePaise,
                    taxRateBps = p.taxRateBps,
                    openingStockMilli = p.stockMilli,
                    minStockMilli = p.minStockMilli,
                    targetStockMilli = p.targetStockMilli,
                    unit = p.unit,
                    preferredSupplierId = null,
                    preferredSupplierName = null,
                    expiryDateEpochMs = null,
                    description = p.description
                ).getOrThrow()
            }

            backup.suppliers.forEach { s ->
                ops.createSupplier(
                    business = restoredBiz,
                    name = s.name,
                    phone = s.phone,
                    whatsappNumber = s.whatsappNumber,
                    address = s.address,
                    gstin = s.gstin,
                    contactPerson = s.contactPerson,
                    notes = s.notes
                ).getOrThrow()
            }

            backup.expenses.forEach { e ->
                ops.addExpense(
                    business = restoredBiz,
                    amountPaise = e.amountPaise,
                    category = e.category,
                    paymentMethod = e.paymentMethod,
                    paidStatus = e.paidStatus,
                    description = e.description,
                    notes = e.notes,
                    expenseDateEpochMs = e.expenseDateEpochMs
                ).getOrThrow()
            }

            backup.templates.forEach { t ->
                ops.saveMessageTemplate(
                    business = restoredBiz,
                    templateKey = t.templateKey,
                    title = t.title,
                    body = t.body
                ).getOrThrow()
            }

            Result.success(newBizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/import")
            Result.failure(e)
        }
    }
}
