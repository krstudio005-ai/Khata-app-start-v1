package com.example.data

import com.example.domain.Business
import com.example.domain.BusinessLicense
import com.example.domain.Expense
import com.example.domain.ExpensePaidStatus
import com.example.domain.ExpenseRecurrenceType
import com.example.domain.InventoryCostingEngine
import com.example.domain.ManualProfitEntry
import com.example.domain.PlanPricingConfig
import com.example.domain.Product
import com.example.domain.ProductCsvEngine
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.RecurringExpenseEngine
import com.example.domain.RestockActionType
import com.example.domain.RestockHistoryEntry
import com.example.domain.RestockItem
import com.example.domain.RestockMatchingEngine
import com.example.domain.RestockStatus
import com.example.domain.StockMovementType
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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

/**
 * Repository extension supporting the redesigned workflows:
 * - Manual / Historical Profit entries (strictly separate from calculated profit)
 * - Smart Stock To Bring checklist (full + partial purchase, auto-matching catalog product, append-only history)
 * - Redesigned Expenses (partial payments, custom payment methods, recurring bills, reminders, bill photos)
 * - Bulk CSV import & bulk product edits for the Dukan catalog
 * - Read-only observation of admin-managed B2B BusinessLicense records
 */
class KhataRedesignRepository(private val base: KhataRepository) {

    private val db get() = base.db

    private fun <T> observeSubcollection(
        businessId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = base.requireUserId()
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
                    if (toLog != null) handleFirestoreError(toLog, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeManualProfits(businessId: String): Flow<List<ManualProfitEntry>> =
        observeSubcollection(businessId, "manualProfits", ManualProfitEntry::class.java)

    fun observeRestockItems(businessId: String): Flow<List<RestockItem>> =
        observeSubcollection(businessId, "restockItems", RestockItem::class.java)

    fun observeRestockHistory(businessId: String): Flow<List<RestockHistoryEntry>> =
        observeSubcollection(businessId, "restockHistory", RestockHistoryEntry::class.java)

    fun observeBusinessLicense(businessId: String): Flow<BusinessLicense?> = flow {
        base.requireUserId()
        emitAll(
            db.collection("businessLicenses").document(businessId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(BusinessLicense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    // Missing/unprovisioned license doc is normal for existing shops; emit null gracefully
                    emit(null)
                }
        )
    }

    fun observePlanPricing(): Flow<PlanPricingConfig> = flow {
        base.requireUserId()
        emitAll(
            db.collection("appConfig").document("pricing")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PlanPricingConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: PlanPricingConfig()
                    } else {
                        PlanPricingConfig()
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(PlanPricingConfig())
                }
        )
    }

    // --- MANUAL / HISTORICAL PROFIT RECORDS ---

    suspend fun addManualProfitEntry(
        business: Business,
        dateEpochMs: Long,
        amountPaise: Long,
        description: String,
        notes: String?,
        source: String,
        attachmentUri: String?
    ): Result<String> {
        val entryId = "mp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/manualProfits/$entryId"
        return try {
            val uid = base.requireUserId()
            require(description.isNotBlank()) { "Description is required" }
            val dateKey = ProfitAnalyticsEngine.formatDateKey(dateEpochMs)
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "dateEpochMs" to dateEpochMs,
                "dateKey" to dateKey,
                "amountPaise" to amountPaise,
                "description" to description.trim().take(300),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "source" to source.trim().ifBlank { "Manual Record" }.take(80),
                "attachmentUri" to attachmentUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(business.id)
                .collection("manualProfits").document(entryId)
                .set(payload).await()
            Result.success(entryId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteManualProfitEntry(businessId: String, entryId: String): Result<Unit> {
        val path = "businesses/$businessId/manualProfits/$entryId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("manualProfits").document(entryId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- REDESIGNED EXPENSES (PARTIAL PAYMENTS, CUSTOM METHOD, RECURRENCE, ATTACHMENTS) ---

    data class NewExpenseInput(
        val amountPaise: Long,
        val category: String,
        val paymentMethod: String,
        val customPaymentMethod: String? = null,
        val paidStatus: String,
        val paidAmountPaise: Long? = null,
        val description: String = "",
        val vendorName: String? = null,
        val billNumber: String? = null,
        val referenceNumber: String? = null,
        val notes: String? = null,
        val receiptUri: String? = null,
        val expenseDateEpochMs: Long = System.currentTimeMillis(),
        val paidDateEpochMs: Long? = null,
        val dueDateEpochMs: Long? = null,
        val reminderEnabled: Boolean = false,
        val recurrenceType: String = ExpenseRecurrenceType.ONE_TIME.name,
        val recurrenceIntervalDays: Long? = null,
        val recurrenceStartEpochMs: Long? = null,
        val recurrenceEndEpochMs: Long? = null,
        val nextDueDateEpochMs: Long? = null
    )

    suspend fun addExpenseFull(
        business: Business,
        input: NewExpenseInput
    ): Result<String> {
        val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/expenses/$expId"
        return try {
            val uid = base.requireUserId()
            require(input.amountPaise > 0L) { "Expense amount must be positive" }
            val safeCategory = input.category.trim().ifBlank { "Other" }.take(64)
            val safeDesc = input.description.trim().ifBlank { safeCategory }.take(300)
            val statusEnum = ExpensePaidStatus.safeParse(input.paidStatus)
            val effectivePaid = when (statusEnum) {
                ExpensePaidStatus.PAID -> input.amountPaise
                ExpensePaidStatus.UNPAID_BILL -> 0L
                ExpensePaidStatus.PARTIALLY_PAID -> (input.paidAmountPaise ?: 0L).coerceIn(0L, input.amountPaise)
            }
            val effectiveRemaining = (input.amountPaise - effectivePaid).coerceAtLeast(0L)
            val finalStatus = when {
                effectiveRemaining == 0L -> ExpensePaidStatus.PAID.name
                effectivePaid > 0L -> ExpensePaidStatus.PARTIALLY_PAID.name
                else -> ExpensePaidStatus.UNPAID_BILL.name
            }
            val recEnum = ExpenseRecurrenceType.safeParse(input.recurrenceType)
            val computedNextDue = if (recEnum != ExpenseRecurrenceType.ONE_TIME) {
                input.nextDueDateEpochMs ?: RecurringExpenseEngine.advanceDate(
                    fromEpochMs = input.recurrenceStartEpochMs ?: input.expenseDateEpochMs,
                    recurrenceType = recEnum,
                    customIntervalDays = input.recurrenceIntervalDays
                )
            } else null

            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "amountPaise" to input.amountPaise,
                "category" to safeCategory,
                "paymentMethod" to input.paymentMethod,
                "customPaymentMethod" to input.customPaymentMethod?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "paidStatus" to finalStatus,
                "paidAmountPaise" to effectivePaid,
                "remainingAmountPaise" to effectiveRemaining,
                "description" to safeDesc,
                "vendorName" to input.vendorName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "billNumber" to input.billNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "referenceNumber" to input.referenceNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "notes" to input.notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "receiptUri" to input.receiptUri?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "expenseDateEpochMs" to input.expenseDateEpochMs,
                "paidDateEpochMs" to if (effectivePaid > 0L) (input.paidDateEpochMs ?: System.currentTimeMillis()) else null,
                "dueDateEpochMs" to if (effectiveRemaining > 0L) input.dueDateEpochMs else null,
                "reminderEnabled" to input.reminderEnabled,
                "recurrenceType" to recEnum.name,
                "recurrenceIntervalDays" to if (recEnum == ExpenseRecurrenceType.CUSTOM) (input.recurrenceIntervalDays ?: 30L).coerceAtLeast(1L) else null,
                "recurrenceStartEpochMs" to if (recEnum != ExpenseRecurrenceType.ONE_TIME) (input.recurrenceStartEpochMs ?: input.expenseDateEpochMs) else null,
                "recurrenceEndEpochMs" to if (recEnum != ExpenseRecurrenceType.ONE_TIME) input.recurrenceEndEpochMs else null,
                "nextDueDateEpochMs" to computedNextDue,
                "recurrenceActive" to (recEnum != ExpenseRecurrenceType.ONE_TIME),
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("businesses").document(business.id)
                .collection("expenses").document(expId)
                .set(payload).await()
            Result.success(expId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordExpensePayment(
        businessId: String,
        expense: Expense,
        additionalPaidPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        nextDueDateEpochMs: Long?
    ): Result<Unit> {
        val path = "businesses/$businessId/expenses/${expense.id}"
        return try {
            base.requireUserId()
            require(additionalPaidPaise > 0L) { "Payment amount must be positive" }
            val newPaid = (expense.effectivePaidPaise + additionalPaidPaise).coerceAtMost(expense.amountPaise)
            val newRemaining = (expense.amountPaise - newPaid).coerceAtLeast(0L)
            val newStatus = if (newRemaining == 0L) ExpensePaidStatus.PAID.name else ExpensePaidStatus.PARTIALLY_PAID.name
            val updates = mutableMapOf<String, Any>(
                "paidStatus" to newStatus,
                "paidAmountPaise" to newPaid,
                "remainingAmountPaise" to newRemaining,
                "paymentMethod" to paymentMethod,
                "paidDateEpochMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!customPaymentMethod.isNullOrBlank()) {
                updates["customPaymentMethod"] = customPaymentMethod.trim().take(64)
            }
            if (!referenceNumber.isNullOrBlank()) {
                updates["referenceNumber"] = referenceNumber.trim().take(80)
            }
            if (newRemaining > 0L && nextDueDateEpochMs != null) {
                updates["dueDateEpochMs"] = nextDueDateEpochMs
            }
            db.collection("businesses").document(businessId)
                .collection("expenses").document(expense.id)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelExpenseRecurrence(businessId: String, expenseId: String): Result<Unit> {
        val path = "businesses/$businessId/expenses/$expenseId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("expenses").document(expenseId)
                .update(
                    mapOf(
                        "recurrenceActive" to false,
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
     * Writes due recurring expense occurrences idempotently using deterministic document IDs
     * so duplicate occurrences are never generated.
     */
    suspend fun materializeDueRecurringExpenses(
        business: Business,
        dueOccurrences: List<RecurringExpenseEngine.DueOccurrence>
    ): Result<Int> {
        if (dueOccurrences.isEmpty()) return Result.success(0)
        val path = "businesses/${business.id}/expenses"
        return try {
            val uid = base.requireUserId()
            val expCol = db.collection("businesses").document(business.id).collection("expenses")
            val batch = db.batch()
            val latestNextDueByParent = mutableMapOf<String, Long>()

            dueOccurrences.forEach { occ ->
                val parent = occ.parentExpense
                val docRef = expCol.document(occ.deterministicId)
                val payload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "amountPaise" to parent.amountPaise,
                    "category" to parent.category,
                    "paymentMethod" to parent.paymentMethod,
                    "customPaymentMethod" to parent.customPaymentMethod,
                    "paidStatus" to ExpensePaidStatus.UNPAID_BILL.name,
                    "paidAmountPaise" to 0L,
                    "remainingAmountPaise" to parent.amountPaise,
                    "description" to parent.description,
                    "vendorName" to parent.vendorName,
                    "notes" to parent.notes,
                    "expenseDateEpochMs" to occ.occurrenceEpochMs,
                    "dueDateEpochMs" to occ.occurrenceEpochMs,
                    "reminderEnabled" to parent.reminderEnabled,
                    "recurrenceType" to parent.recurrenceType,
                    "parentRecurrenceId" to parent.id,
                    "recurrenceActive" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(docRef, payload)
                latestNextDueByParent[parent.id] = maxOf(
                    latestNextDueByParent[parent.id] ?: 0L,
                    occ.nextDueAfterThisMs
                )
            }

            latestNextDueByParent.forEach { (parentId, nextDueMs) ->
                batch.update(
                    expCol.document(parentId),
                    mapOf(
                        "nextDueDateEpochMs" to nextDueMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(dueOccurrences.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SMART STOCK TO BRING & IMMUTABLE STOCK HISTORY ---

    suspend fun addRestockItem(
        business: Business,
        name: String,
        requestedQtyMilli: Long?,
        unit: String?,
        supplierId: String?,
        supplierName: String?,
        estimatedCostPaise: Long?,
        notes: String?,
        linkedProductId: String? = null
    ): Result<String> {
        val itemId = "rst_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/restockItems/$itemId"
        return try {
            val uid = base.requireUserId()
            require(name.isNotBlank()) { "Item name is required" }
            val cleanName = name.trim().take(140)
            val normName = RestockMatchingEngine.normalizeName(cleanName)
            val cleanQty = requestedQtyMilli?.takeIf { it > 0L }
            val cleanUnit = unit?.trim()?.takeIf { it.isNotEmpty() }?.take(32)
            val nowMs = System.currentTimeMillis()
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()

            val itemPayload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "name" to cleanName,
                "normalizedName" to normName,
                "requestedQtyMilli" to cleanQty,
                "purchasedQtyMilli" to 0L,
                "remainingQtyMilli" to cleanQty,
                "unit" to cleanUnit,
                "supplierId" to supplierId?.takeIf { it.isNotBlank() },
                "supplierName" to supplierName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "estimatedCostPaise" to estimatedCostPaise?.takeIf { it >= 0L },
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "status" to RestockStatus.PENDING.name,
                "linkedProductId" to linkedProductId?.takeIf { it.isNotBlank() },
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(bizRef.collection("restockItems").document(itemId), itemPayload)

            val histId = "rh_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val histPayload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "restockItemId" to itemId,
                "productId" to linkedProductId?.takeIf { it.isNotBlank() },
                "itemName" to cleanName,
                "actionType" to RestockActionType.ADDED_TO_BRING.name,
                "qtyMilli" to cleanQty,
                "unit" to cleanUnit,
                "purchasePricePaise" to estimatedCostPaise?.takeIf { it >= 0L },
                "supplierName" to supplierName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "statusAfter" to RestockStatus.PENDING.name,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "eventEpochMs" to nowMs,
                "actorUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(bizRef.collection("restockHistory").document(histId), histPayload)

            batch.commit().await()
            Result.success(itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks a Stock To Bring item as fully or partially brought:
     * - If bought quantity < remaining requested quantity -> stays in To Bring as PARTIALLY_BOUGHT with remaining qty!
     * - Automatically matches an existing catalog product (by linkedProductId or normalized name) to prevent duplicates,
     *   OR creates a minimal available product record without blocking completion.
     * - Updates stock & MWAC cost when quantity/cost is available; writes append-only restockHistory & inventoryMovement.
     */
    suspend fun markRestockItemBought(
        business: Business,
        item: RestockItem,
        existingProducts: List<Product>,
        boughtQtyMilli: Long?,
        unitOverride: String?,
        purchasePricePaise: Long?,
        supplierName: String?,
        expiryDateEpochMs: Long?,
        conditionStatus: String = "AVAILABLE", // AVAILABLE, DAMAGED, EXPIRED, UNAVAILABLE
        notes: String?
    ): Result<Unit> {
        val path = "businesses/${business.id}/restockItems/${item.id}"
        return try {
            val uid = base.requireUserId()
            val nowMs = System.currentTimeMillis()
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()

            val effectiveBoughtQty = boughtQtyMilli?.takeIf { it > 0L }
            val effectiveUnit = unitOverride?.trim()?.takeIf { it.isNotEmpty() }
                ?: item.unit?.takeIf { it.isNotBlank() }
                ?: business.defaultUnit
            val effectiveSupplier = supplierName?.trim()?.takeIf { it.isNotEmpty() } ?: item.supplierName
            val effectiveCost = purchasePricePaise?.takeIf { it >= 0L } ?: item.estimatedCostPaise
            val isSellable = conditionStatus.equals("AVAILABLE", ignoreCase = true)

            val newPurchasedTotal = item.purchasedQtyMilli + (effectiveBoughtQty ?: 0L)
            val remainingAfter: Long? = when {
                item.requestedQtyMilli != null && effectiveBoughtQty != null ->
                    (item.requestedQtyMilli - newPurchasedTotal).coerceAtLeast(0L)
                else -> 0L
            }
            val isPartial = remainingAfter != null && remainingAfter > 0L
            val newStatus = if (isPartial) RestockStatus.PARTIALLY_BOUGHT.name else RestockStatus.BOUGHT.name

            // Match existing catalog product (avoid duplicates)
            val matchedProduct = existingProducts.firstOrNull { it.id == item.linkedProductId && !it.archived }
                ?: RestockMatchingEngine.findMatchingProduct(item.name, existingProducts)

            val resolvedProductId: String
            if (matchedProduct != null) {
                resolvedProductId = matchedProduct.id
                val prodRef = bizRef.collection("products").document(matchedProduct.id)
                val addQty = if (isSellable) (effectiveBoughtQty ?: 0L) else 0L
                val newStockMilli = matchedProduct.stockMilli + addQty
                val newAvgCost = if (addQty > 0L && effectiveCost != null && effectiveCost > 0L) {
                    InventoryCostingEngine.computeMovingWeightedAverageCostPaise(
                        currentStockMilli = matchedProduct.stockMilli,
                        currentAvgCostPaise = matchedProduct.avgCostPaise,
                        acceptedReceiptMilli = addQty,
                        receiptUnitCostPaise = effectiveCost
                    )
                } else matchedProduct.avgCostPaise

                val prodUpdates = mutableMapOf<String, Any>(
                    "stockMilli" to newStockMilli,
                    "avgCostPaise" to newAvgCost,
                    "purchaseCostPaise" to (effectiveCost ?: matchedProduct.purchaseCostPaise),
                    "quantityTracked" to (matchedProduct.quantityTracked || effectiveBoughtQty != null),
                    "stockStatus" to if (isSellable) "AVAILABLE" else conditionStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (expiryDateEpochMs != null) prodUpdates["expiryDateEpochMs"] = expiryDateEpochMs
                if (!effectiveSupplier.isNullOrBlank()) prodUpdates["preferredSupplierName"] = effectiveSupplier.take(120)
                batch.update(prodRef, prodUpdates)

                if (effectiveBoughtQty != null && effectiveBoughtQty > 0L) {
                    val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    batch.set(
                        bizRef.collection("inventoryMovements").document(movId),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to matchedProduct.id,
                            "productName" to matchedProduct.name,
                            "deltaMilli" to if (isSellable) effectiveBoughtQty else 0L,
                            "stockAfterMilli" to newStockMilli,
                            "unit" to matchedProduct.unit,
                            "unitCostPaise" to (effectiveCost ?: matchedProduct.purchaseCostPaise),
                            "movementType" to when (conditionStatus.uppercase()) {
                                "DAMAGED" -> StockMovementType.DAMAGED.name
                                "EXPIRED" -> StockMovementType.EXPIRED.name
                                else -> StockMovementType.PURCHASE_RECEIPT.name
                            },
                            "reason" to (notes?.trim()?.takeIf { it.isNotEmpty() } ?: "Brought via Stock To Bring").take(300),
                            "actorUid" to uid,
                            "idempotencyKey" to "rstbuy_${item.id}_$nowMs",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                // Auto-create minimal available catalog product using available details (never blocking!)
                resolvedProductId = "prod_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val tracked = effectiveBoughtQty != null && effectiveBoughtQty > 0L
                val initialStock = if (isSellable && tracked) effectiveBoughtQty!! else 0L
                val cost = effectiveCost ?: 0L
                val prodPayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "name" to item.name.trim().take(140),
                    "purchaseCostPaise" to cost,
                    "avgCostPaise" to cost,
                    "sellingPricePaise" to 0L,
                    "taxRateBps" to business.defaultTaxBps,
                    "stockMilli" to initialStock,
                    "minStockMilli" to 0L, // Never invent fake low-stock thresholds
                    "targetStockMilli" to 0L,
                    "unit" to effectiveUnit.take(32),
                    "preferredSupplierId" to item.supplierId,
                    "preferredSupplierName" to effectiveSupplier?.take(120),
                    "expiryDateEpochMs" to expiryDateEpochMs,
                    "description" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "quantityTracked" to tracked,
                    "stockStatus" to conditionStatus,
                    "archived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(bizRef.collection("products").document(resolvedProductId), prodPayload)

                if (initialStock > 0L) {
                    val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    batch.set(
                        bizRef.collection("inventoryMovements").document(movId),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to resolvedProductId,
                            "productName" to item.name.trim().take(140),
                            "deltaMilli" to initialStock,
                            "stockAfterMilli" to initialStock,
                            "unit" to effectiveUnit.take(32),
                            "unitCostPaise" to cost,
                            "movementType" to StockMovementType.PURCHASE_RECEIPT.name,
                            "reason" to "Brought via Stock To Bring",
                            "actorUid" to uid,
                            "idempotencyKey" to "rstnew_${item.id}_$nowMs",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // Update RestockItem
            val itemUpdates = mutableMapOf<String, Any>(
                "purchasedQtyMilli" to newPurchasedTotal,
                "status" to newStatus,
                "linkedProductId" to resolvedProductId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (remainingAfter != null) itemUpdates["remainingQtyMilli"] = remainingAfter
            if (!effectiveSupplier.isNullOrBlank()) itemUpdates["supplierName"] = effectiveSupplier.take(120)
            if (effectiveCost != null) itemUpdates["estimatedCostPaise"] = effectiveCost
            batch.update(bizRef.collection("restockItems").document(item.id), itemUpdates)

            // Append immutable RestockHistoryEntry
            val actionType = when {
                conditionStatus.equals("DAMAGED", ignoreCase = true) -> RestockActionType.MARKED_DAMAGED
                conditionStatus.equals("EXPIRED", ignoreCase = true) -> RestockActionType.MARKED_EXPIRED
                isPartial -> RestockActionType.PARTIALLY_PURCHASED
                else -> RestockActionType.MARKED_BOUGHT
            }
            val histId = "rh_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val histPayload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "restockItemId" to item.id,
                "productId" to resolvedProductId,
                "itemName" to item.name.trim().take(140),
                "actionType" to actionType.name,
                "qtyMilli" to effectiveBoughtQty,
                "unit" to effectiveUnit.take(32),
                "purchasePricePaise" to effectiveCost,
                "supplierName" to effectiveSupplier?.take(120),
                "statusAfter" to newStatus,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "eventEpochMs" to nowMs,
                "actorUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(bizRef.collection("restockHistory").document(histId), histPayload)

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRestockItem(businessId: String, itemId: String): Result<Unit> {
        val path = "businesses/$businessId/restockItems/$itemId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("restockItems").document(itemId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks stock expired or damaged, excluding expired quantity from available sellable stock
     * and recording both an inventoryMovement and an immutable restockHistory entry.
     */
    suspend fun markProductExpiredOrDamaged(
        business: Business,
        product: Product,
        affectedQtyMilli: Long,
        isExpired: Boolean,
        notes: String?
    ): Result<Unit> {
        val path = "businesses/${business.id}/products/${product.id}"
        return try {
            val uid = base.requireUserId()
            val nowMs = System.currentTimeMillis()
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            val deduct = affectedQtyMilli.coerceAtLeast(0L)
            val newStock = if (product.quantityTracked) (product.stockMilli - deduct).coerceAtLeast(0L) else 0L
            val newStatus = if (newStock <= 0L) (if (isExpired) "EXPIRED" else "DAMAGED") else product.stockStatus

            batch.update(
                bizRef.collection("products").document(product.id),
                mapOf(
                    "stockMilli" to newStock,
                    "avgCostPaise" to product.avgCostPaise,
                    "purchaseCostPaise" to product.purchaseCostPaise,
                    "stockStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (deduct > 0L) {
                val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                batch.set(
                    bizRef.collection("inventoryMovements").document(movId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to product.id,
                        "productName" to product.name,
                        "deltaMilli" to -deduct,
                        "stockAfterMilli" to newStock,
                        "unit" to product.unit,
                        "unitCostPaise" to product.avgCostPaise,
                        "movementType" to if (isExpired) StockMovementType.EXPIRED.name else StockMovementType.DAMAGED.name,
                        "reason" to (notes?.trim()?.takeIf { it.isNotEmpty() } ?: if (isExpired) "Marked expired" else "Marked damaged").take(300),
                        "actorUid" to uid,
                        "idempotencyKey" to "exp_${product.id}_$nowMs",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val histId = "rh_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                bizRef.collection("restockHistory").document(histId),
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "productId" to product.id,
                    "itemName" to product.name,
                    "actionType" to if (isExpired) RestockActionType.MARKED_EXPIRED.name else RestockActionType.MARKED_DAMAGED.name,
                    "qtyMilli" to deduct.takeIf { it > 0L },
                    "unit" to product.unit,
                    "statusAfter" to newStatus,
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "eventEpochMs" to nowMs,
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- DUKAN CATALOG BULK CSV IMPORT & BULK EDIT ---

    suspend fun bulkImportCsvProducts(
        business: Business,
        existingProducts: List<Product>,
        rows: List<ProductCsvEngine.CsvProductRow>
    ): Result<Int> {
        val path = "businesses/${business.id}/products"
        return try {
            base.requireUserId()
            var imported = 0
            val existingByNorm = existingProducts.filter { !it.archived }
                .associateBy { RestockMatchingEngine.normalizeName(it.name) }

            rows.forEach { row ->
                val existing = existingByNorm[RestockMatchingEngine.normalizeName(row.name)]
                if (existing != null) {
                    val updates = mutableMapOf<String, Any?>(
                        "category" to row.category,
                        "brand" to row.brand,
                        "unit" to row.unit,
                        "purchaseCostPaise" to row.purchaseCostPaise,
                        "sellingPricePaise" to row.sellingPricePaise,
                        "minStockMilli" to row.minStockMilli,
                        "barcode" to row.barcode,
                        "sku" to row.sku
                    )
                    base.updateProductDetails(business.id, existing.id, updates).getOrThrow()
                } else {
                    base.createProduct(
                        business = business,
                        name = row.name,
                        sku = row.sku,
                        barcode = row.barcode,
                        category = row.category,
                        brand = row.brand,
                        purchaseCostPaise = row.purchaseCostPaise,
                        sellingPricePaise = row.sellingPricePaise,
                        taxRateBps = business.defaultTaxBps,
                        openingStockMilli = row.openingStockMilli,
                        minStockMilli = row.minStockMilli,
                        targetStockMilli = (row.minStockMilli * 3L).coerceAtLeast(row.openingStockMilli),
                        unit = row.unit,
                        preferredSupplierId = null,
                        preferredSupplierName = null,
                        expiryDateEpochMs = null,
                        description = "Imported via CSV"
                    ).getOrThrow()
                }
                imported++
            }
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkUpdateProducts(
        businessId: String,
        productIds: List<String>,
        categoryOverride: String?,
        minStockMilliOverride: Long?,
        sellingPricePaiseOverride: Long?
    ): Result<Int> {
        val path = "businesses/$businessId/products"
        return try {
            base.requireUserId()
            if (productIds.isEmpty()) return Result.success(0)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!categoryOverride.isNullOrBlank()) updates["category"] = categoryOverride.trim().take(64)
            if (minStockMilliOverride != null && minStockMilliOverride >= 0L) updates["minStockMilli"] = minStockMilliOverride
            if (sellingPricePaiseOverride != null && sellingPricePaiseOverride >= 0L) updates["sellingPricePaise"] = sellingPricePaiseOverride
            if (updates.size <= 1) return Result.success(0)

            val prodCol = db.collection("businesses").document(businessId).collection("products")
            productIds.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { pid ->
                    batch.update(prodCol.document(pid), updates)
                }
                batch.commit().await()
            }
            Result.success(productIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
