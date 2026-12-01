package com.example.data

import com.example.domain.Business
import com.example.domain.CartEntry
import com.example.domain.InventoryCostingEngine
import com.example.domain.LedgerCalculator
import com.example.domain.LedgerTxType
import com.example.domain.Product
import com.example.domain.PurchaseOrder
import com.example.domain.PurchaseOrderItem
import com.example.domain.PurchaseStatus
import com.example.domain.ReminderStatus
import com.example.domain.Sale
import com.example.domain.SalePaymentStatus
import com.example.domain.SalesFinanceCalculator
import com.example.domain.StockMovementType
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Handles atomic multi-document operations for Suppliers, Purchase Orders, POS Sales,
 * Sales Returns, Expenses, Message Templates, and Reminders.
 */
class KhataOperationsRepository(private val base: KhataRepository) {

    private val db get() = base.db

    // --- SUPPLIERS ---

    suspend fun createSupplier(
        business: Business,
        name: String,
        phone: String?,
        whatsappNumber: String?,
        address: String?,
        gstin: String?,
        contactPerson: String?,
        notes: String?
    ): Result<String> {
        val supId = "sup_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/suppliers/$supId"
        return try {
            base.requireUserId()
            require(name.isNotBlank()) { "Supplier name is required" }
            val effectiveWa = whatsappNumber?.trim()?.takeIf { it.isNotEmpty() }
                ?: phone?.trim()?.takeIf { it.isNotEmpty() }
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "name" to name.trim().take(120),
                "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "whatsappNumber" to effectiveWa?.take(30),
                "address" to address?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "gstin" to gstin?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()?.take(32),
                "contactPerson" to contactPerson?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "totalPurchasedPaise" to 0L,
                "totalPaidPaise" to 0L,
                "payableBalancePaise" to 0L,
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(business.id)
                .collection("suppliers").document(supId).set(payload).await()
            Result.success(supId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- PURCHASE ORDERS & STOCK RECEIPTS ---

    suspend fun createPurchaseOrder(
        business: Business,
        supplierId: String,
        supplierName: String,
        items: List<PurchaseOrderItem>,
        discountPaise: Long = 0L,
        taxPaise: Long = 0L,
        paidUpfrontPaise: Long = 0L,
        paymentMethod: String = "CREDIT",
        expectedDeliveryEpochMs: Long? = null,
        notes: String? = null
    ): Result<String> {
        val poId = "po_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/purchases/$poId"
        return try {
            val uid = base.requireUserId()
            require(items.isNotEmpty()) { "Add at least one product to the purchase order" }
            val subtotal = items.sumOf { it.lineTotalPaise }
            val total = (subtotal - discountPaise.coerceAtLeast(0L) + taxPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
            val paid = paidUpfrontPaise.coerceIn(0L, total)
            val payable = total - paid
            val orderNum = "PO-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"

            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(poId)
            val supRef = bizRef.collection("suppliers").document(supplierId)

            db.runTransaction { tr ->
                val supSnap = tr.get(supRef)
                val oldPurchased = supSnap.getLong("totalPurchasedPaise") ?: 0L
                val oldPaid = supSnap.getLong("totalPaidPaise") ?: 0L
                val oldPayable = supSnap.getLong("payableBalancePaise") ?: 0L

                val itemsMaps = items.map { item ->
                    mapOf(
                        "productId" to item.productId,
                        "productName" to item.productName,
                        "unit" to item.unit,
                        "orderedQtyMilli" to item.orderedQtyMilli,
                        "receivedQtyMilli" to 0L,
                        "damagedQtyMilli" to 0L,
                        "rejectedQtyMilli" to 0L,
                        "unitCostPaise" to item.unitCostPaise,
                        "lineTotalPaise" to item.lineTotalPaise
                    )
                }

                val poPayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "orderNumber" to orderNum,
                    "supplierId" to supplierId,
                    "supplierName" to supplierName.take(120),
                    "status" to PurchaseStatus.PENDING.name,
                    "items" to itemsMaps,
                    "subtotalPaise" to subtotal,
                    "discountPaise" to discountPaise.coerceAtLeast(0L),
                    "taxPaise" to taxPaise.coerceAtLeast(0L),
                    "totalPaise" to total,
                    "paidPaise" to paid,
                    "payablePaise" to payable,
                    "paymentMethod" to paymentMethod.take(40),
                    "expectedDeliveryEpochMs" to expectedDeliveryEpochMs,
                    "orderDateEpochMs" to System.currentTimeMillis(),
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "receiptKeys" to emptyList<String>(),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tr.set(poRef, poPayload)

                tr.update(
                    supRef,
                    mapOf(
                        "totalPurchasedPaise" to (oldPurchased + total),
                        "totalPaidPaise" to (oldPaid + paid),
                        "payableBalancePaise" to (oldPayable + payable),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(poId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    data class ReceiptLineInput(
        val productId: String,
        val acceptedQtyMilli: Long,
        val damagedQtyMilli: Long = 0L,
        val rejectedQtyMilli: Long = 0L
    )

    /**
     * Atomically records a delivery receipt against a Purchase Order.
     * - Only [acceptedQtyMilli] increases sellable product stock and updates MWAC cost.
     * - [damagedQtyMilli] and [rejectedQtyMilli] are tracked on the PO without adding to sellable stock.
     * - Protected by idempotency key so retries never double-increment stock.
     */
    suspend fun receivePurchaseDelivery(
        business: Business,
        purchaseOrder: PurchaseOrder,
        receiptLines: List<ReceiptLineInput>,
        receiptIdempotencyKey: String = "rcpt_${UUID.randomUUID().toString().replace("-", "").take(18)}"
    ): Result<Unit> {
        val path = "businesses/${business.id}/purchases/${purchaseOrder.id}"
        return try {
            val uid = base.requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(purchaseOrder.id)
            val idemRef = bizRef.collection("idempotencyKeys").document(receiptIdempotencyKey)

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction
                val poSnap = tr.get(poRef)
                val currentPo = poSnap.toObject(PurchaseOrder::class.java)
                    ?: throw IllegalStateException("Purchase order not found")
                if (currentPo.status == PurchaseStatus.CANCELLED.name) {
                    throw IllegalStateException("Cannot receive delivery for a cancelled order")
                }

                // Read all affected products BEFORE performing any writes (Firestore transaction rule)
                val lineByProduct = receiptLines.associateBy { it.productId }
                val productSnaps = currentPo.items.mapNotNull { item ->
                    val input = lineByProduct[item.productId]
                    if (input != null && (input.acceptedQtyMilli > 0L || input.damagedQtyMilli > 0L || input.rejectedQtyMilli > 0L)) {
                        val ref = bizRef.collection("products").document(item.productId)
                        item.productId to (ref to tr.get(ref))
                    } else null
                }.toMap()

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "PURCHASE_RECEIPT",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val updatedItems = currentPo.items.map { item ->
                    val input = lineByProduct[item.productId]
                    if (input == null || (input.acceptedQtyMilli == 0L && input.damagedQtyMilli == 0L && input.rejectedQtyMilli == 0L)) {
                        item
                    } else {
                        val pair = productSnaps[item.productId]
                            ?: throw IllegalStateException("Product ${item.productName} not found")
                        val prodRef = pair.first
                        val prodSnap = pair.second
                        val currentProd = Product(
                            id = item.productId,
                            name = prodSnap.getString("name") ?: item.productName,
                            stockMilli = prodSnap.getLong("stockMilli") ?: 0L,
                            avgCostPaise = prodSnap.getLong("avgCostPaise") ?: item.unitCostPaise,
                            purchaseCostPaise = prodSnap.getLong("purchaseCostPaise") ?: item.unitCostPaise,
                            unit = prodSnap.getString("unit") ?: item.unit
                        )
                        val outcome = InventoryCostingEngine.applyReceiptLine(
                            product = currentProd,
                            poItem = item,
                            acceptedQtyMilli = input.acceptedQtyMilli,
                            damagedQtyMilli = input.damagedQtyMilli,
                            rejectedQtyMilli = input.rejectedQtyMilli
                        )

                        if (input.acceptedQtyMilli > 0L) {
                            tr.update(
                                prodRef,
                                mapOf(
                                    "stockMilli" to outcome.updatedStockMilli,
                                    "avgCostPaise" to outcome.updatedAvgCostPaise,
                                    "purchaseCostPaise" to item.unitCostPaise,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            val movRef = bizRef.collection("inventoryMovements")
                                .document("mov_${UUID.randomUUID().toString().replace("-", "").take(16)}")
                            tr.set(
                                movRef,
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to business.memberUids,
                                    "productId" to item.productId,
                                    "productName" to currentProd.name,
                                    "deltaMilli" to input.acceptedQtyMilli,
                                    "stockAfterMilli" to outcome.updatedStockMilli,
                                    "unit" to currentProd.unit,
                                    "unitCostPaise" to item.unitCostPaise,
                                    "movementType" to StockMovementType.PURCHASE_RECEIPT.name,
                                    "sourceReference" to currentPo.orderNumber,
                                    "reason" to buildString {
                                        append("Delivery receipt for ${currentPo.orderNumber}")
                                        if (input.damagedQtyMilli > 0L) append(" (Damaged excluded: ${input.damagedQtyMilli / 1000.0})")
                                        if (input.rejectedQtyMilli > 0L) append(" (Rejected excluded: ${input.rejectedQtyMilli / 1000.0})")
                                    }.take(300),
                                    "actorUid" to uid,
                                    "idempotencyKey" to "${receiptIdempotencyKey}_${item.productId}",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        outcome.updatedItem
                    }
                }

                val allFulfilled = updatedItems.all {
                    (it.receivedQtyMilli + it.damagedQtyMilli + it.rejectedQtyMilli) >= it.orderedQtyMilli
                }
                val anyReceived = updatedItems.any { it.receivedQtyMilli > 0L }
                val newStatus = when {
                    allFulfilled -> PurchaseStatus.RECEIVED.name
                    anyReceived -> PurchaseStatus.PARTIALLY_RECEIVED.name
                    else -> currentPo.status
                }

                val itemsMaps = updatedItems.map { item ->
                    mapOf(
                        "productId" to item.productId,
                        "productName" to item.productName,
                        "unit" to item.unit,
                        "orderedQtyMilli" to item.orderedQtyMilli,
                        "receivedQtyMilli" to item.receivedQtyMilli,
                        "damagedQtyMilli" to item.damagedQtyMilli,
                        "rejectedQtyMilli" to item.rejectedQtyMilli,
                        "unitCostPaise" to item.unitCostPaise,
                        "lineTotalPaise" to item.lineTotalPaise
                    )
                }

                tr.update(
                    poRef,
                    mapOf(
                        "status" to newStatus,
                        "items" to itemsMaps,
                        "receiptKeys" to (currentPo.receiptKeys + receiptIdempotencyKey).takeLast(50),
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

    suspend fun recordSupplierPayment(
        business: Business,
        purchaseOrder: PurchaseOrder,
        paymentAmountPaise: Long,
        paymentMethod: String,
        idempotencyKey: String = "suppay_${UUID.randomUUID().toString().replace("-", "").take(18)}"
    ): Result<Unit> {
        val path = "businesses/${business.id}/purchases/${purchaseOrder.id}"
        return try {
            val uid = base.requireUserId()
            require(paymentAmountPaise > 0L) { "Payment amount must be positive" }
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(purchaseOrder.id)
            val supRef = bizRef.collection("suppliers").document(purchaseOrder.supplierId)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction
                val poSnap = tr.get(poRef)
                val supSnap = tr.get(supRef)
                val oldPoPaid = poSnap.getLong("paidPaise") ?: 0L
                val poTotal = poSnap.getLong("totalPaise") ?: 0L
                val oldSupPaid = supSnap.getLong("totalPaidPaise") ?: 0L
                val oldSupPayable = supSnap.getLong("payableBalancePaise") ?: 0L

                val newPoPaid = oldPoPaid + paymentAmountPaise
                val newPoPayable = (poTotal - newPoPaid).coerceAtLeast(0L)

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "SUPPLIER_PAYMENT",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tr.update(
                    poRef,
                    mapOf(
                        "paidPaise" to newPoPaid,
                        "payablePaise" to newPoPayable,
                        "paymentMethod" to paymentMethod.take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tr.update(
                    supRef,
                    mapOf(
                        "totalPurchasedPaise" to (supSnap.getLong("totalPurchasedPaise") ?: 0L),
                        "totalPaidPaise" to (oldSupPaid + paymentAmountPaise),
                        "payableBalancePaise" to (oldSupPayable - paymentAmountPaise),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- POS SALES & RETURNS ---

    data class SaleCheckoutResult(
        val saleId: String,
        val invoiceNumber: String
    )

    /**
     * Atomically submits a POS sale:
     * 1. Guards against duplicate tap/retry via idempotency key.
     * 2. Validates stock availability against business.allowNegativeStock policy.
     * 3. Deducts stock and writes append-only SALE_DEDUCTION inventory movements.
     * 4. Records Sale invoice with exact paise totals, tax separation, and MWAC COGS.
     * 5. If creditAmountPaise > 0, atomically posts an Udhaar entry to the linked customer's ledger.
     * 6. Increments the business invoice sequence number.
     */
    suspend fun submitSale(
        business: Business,
        cart: List<CartEntry>,
        orderDiscountPaise: Long,
        cashPaidPaise: Long,
        upiPaidPaise: Long,
        bankPaidPaise: Long,
        otherPaidPaise: Long,
        creditAmountPaise: Long,
        customerId: String?,
        customerName: String?,
        notes: String?,
        idempotencyKey: String = "sale_${UUID.randomUUID().toString().replace("-", "").take(18)}"
    ): Result<SaleCheckoutResult> {
        val saleId = "sale_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/sales/$saleId"
        return try {
            val uid = base.requireUserId()
            require(cart.isNotEmpty()) { "Cart cannot be empty" }
            if (creditAmountPaise > 0L) {
                require(!customerId.isNullOrBlank()) { "Select a customer to record an Udhaar/credit sale" }
            }

            val calc = SalesFinanceCalculator.calculateCart(
                cart = cart,
                orderDiscountPaise = orderDiscountPaise,
                defaultTaxBps = business.defaultTaxBps
            )
            val paidNow = cashPaidPaise + upiPaidPaise + bankPaidPaise + otherPaidPaise
            require(paidNow + creditAmountPaise == calc.grandTotalPaise) {
                "Payment split (${paidNow + creditAmountPaise}p) must equal bill total (${calc.grandTotalPaise}p)"
            }
            val paymentStatus = SalesFinanceCalculator.determinePaymentStatus(
                grandTotalPaise = calc.grandTotalPaise,
                paidNowPaise = paidNow,
                creditPaise = creditAmountPaise
            )

            val bizRef = db.collection("businesses").document(business.id)
            val idemRef = bizRef.collection("idempotencyKeys").document(idempotencyKey)
            val saleRef = bizRef.collection("sales").document(saleId)
            val custRef = customerId?.takeIf { it.isNotBlank() }?.let { bizRef.collection("customers").document(it) }
            val nowMs = System.currentTimeMillis()
            var generatedInvoice = ""

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction

                // READ PHASE: Business, Customer (if any), and all Cart Products
                val bizSnap = tr.get(bizRef)
                val nextInvNum = bizSnap.getLong("nextInvoiceNumber") ?: 1L
                val invPrefix = bizSnap.getString("invoicePrefix") ?: "INV"
                val allowNeg = bizSnap.getBoolean("allowNegativeStock") ?: false
                generatedInvoice = "$invPrefix-${nextInvNum.toString().padStart(4, '0')}"

                val custSnap = custRef?.let { tr.get(it) }
                val prodReads = cart.map { entry ->
                    val ref = bizRef.collection("products").document(entry.product.id)
                    entry to (ref to tr.get(ref))
                }

                // Validate stock for every line before writing
                prodReads.forEach { (entry, pair) ->
                    val snap = pair.second
                    val currentStock = snap.getLong("stockMilli") ?: 0L
                    if (currentStock - entry.qtyMilli < 0L && !allowNeg) {
                        throw IllegalStateException(
                            "Insufficient stock for ${entry.product.name} (Available: ${currentStock / 1000.0} ${entry.product.unit})"
                        )
                    }
                }

                // WRITE PHASE
                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "SUBMIT_SALE",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                // Deduct stock and log movements
                prodReads.forEach { (entry, pair) ->
                    val prodRef = pair.first
                    val snap = pair.second
                    val currentStock = snap.getLong("stockMilli") ?: 0L
                    val currentAvgCost = snap.getLong("avgCostPaise") ?: entry.product.avgCostPaise
                    val currentPurchaseCost = snap.getLong("purchaseCostPaise") ?: entry.product.purchaseCostPaise
                    val newStock = currentStock - entry.qtyMilli
                    tr.update(
                        prodRef,
                        mapOf(
                            "stockMilli" to newStock,
                            "avgCostPaise" to currentAvgCost,
                            "purchaseCostPaise" to currentPurchaseCost,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val movRef = bizRef.collection("inventoryMovements")
                        .document("mov_${UUID.randomUUID().toString().replace("-", "").take(16)}")
                    tr.set(
                        movRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to entry.product.id,
                            "productName" to entry.product.name,
                            "deltaMilli" to -entry.qtyMilli,
                            "stockAfterMilli" to newStock,
                            "unit" to entry.product.unit,
                            "unitCostPaise" to currentAvgCost,
                            "movementType" to StockMovementType.SALE_DEDUCTION.name,
                            "sourceReference" to generatedInvoice,
                            "reason" to "Sale $generatedInvoice",
                            "actorUid" to uid,
                            "idempotencyKey" to "${idempotencyKey}_${entry.product.id}",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Write Sale document
                val lineMaps = calc.lineItems.map { li ->
                    mapOf(
                        "productId" to li.productId,
                        "productName" to li.productName,
                        "unit" to li.unit,
                        "qtyMilli" to li.qtyMilli,
                        "unitPricePaise" to li.unitPricePaise,
                        "unitCostPaise" to li.unitCostPaise,
                        "discountPaise" to li.discountPaise,
                        "taxRateBps" to li.taxRateBps,
                        "taxPaise" to li.taxPaise,
                        "lineTotalPaise" to li.lineTotalPaise
                    )
                }
                val salePayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "invoiceNumber" to generatedInvoice,
                    "customerId" to customerId?.takeIf { it.isNotBlank() },
                    "customerName" to customerName?.takeIf { it.isNotBlank() }?.take(120),
                    "items" to lineMaps,
                    "subtotalPaise" to calc.subtotalPaise,
                    "discountPaise" to calc.discountPaise,
                    "taxablePaise" to calc.taxablePaise,
                    "taxPaise" to calc.taxPaise,
                    "grandTotalPaise" to calc.grandTotalPaise,
                    "cogsPaise" to calc.cogsPaise,
                    "cashPaidPaise" to cashPaidPaise,
                    "upiPaidPaise" to upiPaidPaise,
                    "bankPaidPaise" to bankPaidPaise,
                    "otherPaidPaise" to otherPaidPaise,
                    "creditAmountPaise" to creditAmountPaise,
                    "paymentStatus" to paymentStatus.name,
                    "returnedAmountPaise" to 0L,
                    "returnedCogsPaise" to 0L,
                    "saleDateEpochMs" to nowMs,
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "createdByUid" to uid,
                    "idempotencyKey" to idempotencyKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tr.set(saleRef, salePayload)

                // Update linked customer sales & credit/Udhaar ledger if applicable
                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val curBal = custSnap.getLong("currentBalancePaise") ?: 0L
                    val curCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                    val curPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                    val curSales = custSnap.getLong("totalSalesPaise") ?: 0L
                    val cName = custSnap.getString("fullName") ?: customerName ?: "Customer"

                    if (creditAmountPaise > 0L) {
                        val ledger = LedgerCalculator.applyTransaction(curBal, LedgerTxType.UDHAAR, creditAmountPaise)
                        val txRef = bizRef.collection("customerTransactions")
                            .document("ctx_${UUID.randomUUID().toString().replace("-", "").take(18)}")
                        tr.set(
                            txRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "customerId" to custRef.id,
                                "customerName" to cName,
                                "type" to LedgerTxType.UDHAAR.name,
                                "amountPaise" to creditAmountPaise,
                                "signedDeltaPaise" to ledger.signedDeltaPaise,
                                "balanceAfterPaise" to ledger.newBalancePaise,
                                "currencyCode" to business.currencyCode,
                                "transactionDateEpochMs" to nowMs,
                                "description" to "Credit sale $generatedInvoice",
                                "paymentMethod" to "CREDIT",
                                "referenceNumber" to generatedInvoice,
                                "createdByUid" to uid,
                                "idempotencyKey" to "${idempotencyKey}_udhaar",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tr.update(
                            custRef,
                            mapOf(
                                "currentBalancePaise" to ledger.newBalancePaise,
                                "totalCreditPaise" to (curCredit + creditAmountPaise),
                                "totalPaidPaise" to curPaid,
                                "totalSalesPaise" to (curSales + calc.grandTotalPaise),
                                "lastTransactionEpochMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tr.update(
                            custRef,
                            mapOf(
                                "currentBalancePaise" to curBal,
                                "totalCreditPaise" to curCredit,
                                "totalPaidPaise" to curPaid,
                                "totalSalesPaise" to (curSales + calc.grandTotalPaise),
                                "lastTransactionEpochMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                // Increment next invoice number
                tr.update(
                    bizRef,
                    mapOf(
                        "nextInvoiceNumber" to (nextInvNum + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(SaleCheckoutResult(saleId, generatedInvoice))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically processes a full sales return.
     * Restocks items ONLY when [resalable] is confirmed true by the merchant.
     * If linked to a customer, posts an auditable RETURN_CREDIT_NOTE ledger entry.
     */
    suspend fun processSaleReturn(
        business: Business,
        sale: Sale,
        reason: String,
        resalable: Boolean
    ): Result<Unit> {
        val path = "businesses/${business.id}/sales/${sale.id}"
        val idemKey = "sret_${sale.id}"
        return try {
            val uid = base.requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val saleRef = bizRef.collection("sales").document(sale.id)
            val idemRef = bizRef.collection("idempotencyKeys").document(idemKey)
            val custRef = sale.customerId?.takeIf { it.isNotBlank() }?.let { bizRef.collection("customers").document(it) }
            val nowMs = System.currentTimeMillis()

            db.runTransaction { tr ->
                if (tr.get(idemRef).exists()) return@runTransaction
                val saleSnap = tr.get(saleRef)
                if (saleSnap.getString("paymentStatus") == SalePaymentStatus.RETURNED.name) {
                    throw IllegalStateException("This sale has already been returned")
                }

                val custSnap = custRef?.let { tr.get(it) }
                val prodSnaps = if (resalable) {
                    sale.items.map { item ->
                        val ref = bizRef.collection("products").document(item.productId)
                        item to (ref to tr.get(ref))
                    }
                } else emptyList()

                tr.set(
                    idemRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "operation" to "SALE_RETURN",
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tr.update(
                    saleRef,
                    mapOf(
                        "paymentStatus" to SalePaymentStatus.RETURNED.name,
                        "returnedAmountPaise" to sale.grandTotalPaise,
                        "returnedCogsPaise" to if (resalable) sale.cogsPaise else 0L,
                        "returnReason" to reason.trim().ifBlank { "Customer return" }.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Restock ONLY if confirmed resalable
                prodSnaps.forEach { (item, pair) ->
                    val prodRef = pair.first
                    val snap = pair.second
                    if (snap.exists()) {
                        val curStock = snap.getLong("stockMilli") ?: 0L
                        val curAvg = snap.getLong("avgCostPaise") ?: item.unitCostPaise
                        val curPur = snap.getLong("purchaseCostPaise") ?: item.unitCostPaise
                        val newStock = curStock + item.qtyMilli
                        tr.update(
                            prodRef,
                            mapOf(
                                "stockMilli" to newStock,
                                "avgCostPaise" to curAvg,
                                "purchaseCostPaise" to curPur,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val movRef = bizRef.collection("inventoryMovements")
                            .document("mov_${UUID.randomUUID().toString().replace("-", "").take(16)}")
                        tr.set(
                            movRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to item.productId,
                                "productName" to item.productName,
                                "deltaMilli" to item.qtyMilli,
                                "stockAfterMilli" to newStock,
                                "unit" to item.unit,
                                "unitCostPaise" to item.unitCostPaise,
                                "movementType" to StockMovementType.CUSTOMER_RETURN.name,
                                "sourceReference" to sale.invoiceNumber,
                                "reason" to "Resalable return: ${reason.take(120)}",
                                "actorUid" to uid,
                                "idempotencyKey" to "${idemKey}_${item.productId}",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                // If credit sale was linked to customer, post RETURN_CREDIT_NOTE for the credit portion
                if (custRef != null && custSnap != null && custSnap.exists() && sale.creditAmountPaise > 0L) {
                    val curBal = custSnap.getLong("currentBalancePaise") ?: 0L
                    val curCredit = custSnap.getLong("totalCreditPaise") ?: 0L
                    val curPaid = custSnap.getLong("totalPaidPaise") ?: 0L
                    val curSales = custSnap.getLong("totalSalesPaise") ?: 0L
                    val cName = custSnap.getString("fullName") ?: sale.customerName ?: "Customer"

                    val outcome = LedgerCalculator.applyTransaction(
                        currentBalancePaise = curBal,
                        requestedType = LedgerTxType.RETURN_CREDIT_NOTE,
                        amountPaise = sale.creditAmountPaise
                    )
                    val txRef = bizRef.collection("customerTransactions")
                        .document("ctx_${UUID.randomUUID().toString().replace("-", "").take(18)}")
                    tr.set(
                        txRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "customerId" to custRef.id,
                            "customerName" to cName,
                            "type" to LedgerTxType.RETURN_CREDIT_NOTE.name,
                            "amountPaise" to sale.creditAmountPaise,
                            "signedDeltaPaise" to outcome.signedDeltaPaise,
                            "balanceAfterPaise" to outcome.newBalancePaise,
                            "currencyCode" to business.currencyCode,
                            "transactionDateEpochMs" to nowMs,
                            "description" to "Return credit note for ${sale.invoiceNumber}: ${reason.take(120)}",
                            "referenceNumber" to sale.invoiceNumber,
                            "createdByUid" to uid,
                            "idempotencyKey" to "${idemKey}_cn",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tr.update(
                        custRef,
                        mapOf(
                            "currentBalancePaise" to outcome.newBalancePaise,
                            "totalCreditPaise" to curCredit,
                            "totalPaidPaise" to curPaid,
                            "totalSalesPaise" to curSales,
                            "lastTransactionEpochMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- EXPENSES ---

    suspend fun addExpense(
        business: Business,
        amountPaise: Long,
        category: String,
        paymentMethod: String,
        paidStatus: String,
        description: String,
        notes: String?,
        expenseDateEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/expenses/$expId"
        return try {
            val uid = base.requireUserId()
            require(amountPaise > 0L) { "Expense amount must be positive" }
            require(description.isNotBlank()) { "Description is required" }
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "amountPaise" to amountPaise,
                "category" to category.trim().ifBlank { "Miscellaneous" }.take(64),
                "paymentMethod" to paymentMethod,
                "paidStatus" to paidStatus,
                "description" to description.trim().take(300),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "expenseDateEpochMs" to expenseDateEpochMs,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(business.id)
                .collection("expenses").document(expId).set(payload).await()
            Result.success(expId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markExpensePaid(businessId: String, expenseId: String): Result<Unit> {
        val path = "businesses/$businessId/expenses/$expenseId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("expenses").document(expenseId)
                .update(mapOf("paidStatus" to "PAID", "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(businessId: String, expenseId: String): Result<Unit> {
        val path = "businesses/$businessId/expenses/$expenseId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- WHATSAPP TEMPLATES & REMINDERS ---

    suspend fun saveMessageTemplate(
        business: Business,
        templateKey: String,
        title: String,
        body: String
    ): Result<Unit> {
        val path = "businesses/${business.id}/messageTemplates/$templateKey"
        return try {
            base.requireUserId()
            val ref = db.collection("businesses").document(business.id)
                .collection("messageTemplates").document(templateKey)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "title" to title.trim().take(100),
                        "body" to body.trim().take(1500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "templateKey" to templateKey.take(64),
                        "title" to title.trim().take(100),
                        "body" to body.trim().take(1500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createReminderTask(
        business: Business,
        targetType: String,
        targetId: String,
        targetName: String,
        phone: String?,
        templateKey: String?,
        messagePreview: String,
        amountPaise: Long,
        scheduledEpochMs: Long,
        status: ReminderStatus = ReminderStatus.READY_TO_OPEN
    ): Result<String> {
        val remId = "rem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/${business.id}/reminders/$remId"
        return try {
            base.requireUserId()
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "targetType" to targetType,
                "targetId" to targetId.take(128),
                "targetName" to targetName.trim().take(120),
                "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "templateKey" to templateKey?.take(64),
                "messagePreview" to messagePreview.trim().take(1500),
                "amountPaise" to amountPaise,
                "scheduledEpochMs" to scheduledEpochMs,
                "status" to status.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(business.id)
                .collection("reminders").document(remId).set(payload).await()
            Result.success(remId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReminderStatus(
        businessId: String,
        reminderId: String,
        status: ReminderStatus
    ): Result<Unit> {
        val path = "businesses/$businessId/reminders/$reminderId"
        return try {
            base.requireUserId()
            db.collection("businesses").document(businessId)
                .collection("reminders").document(reminderId)
                .update(
                    mapOf(
                        "status" to status.name,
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
}
