package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.Business
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.PaymentAllocationItem
import com.example.domain.PaymentMethod
import com.example.domain.Product
import com.example.domain.StockQuantity
import com.example.domain.UdhaarCycleEngine
import com.example.domain.UdhaarLineItem
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.util.LocalMediaAndBackupManager
import com.example.util.StatementAndReportExporter
import com.example.util.StatementExportFormat
import com.example.util.StatementScope
import java.io.File
import java.util.UUID

/**
 * Multi-item Add Udhaar Dialog (MODE B ONLY).
 * Supports adding multiple items from Product Catalogue (with automatic stock deduction),
 * Recently/Frequently used items, OR Custom items (zero catalogue requirement, no stock impact).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMultiItemUdhaarDialog(
    customer: Customer,
    cycleNumber: Int,
    products: List<Product>,
    recentCustomerTransactions: List<CustomerTransaction>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        items: List<UdhaarLineItem>,
        description: String?,
        txDateEpochMs: Long
    ) -> Unit
) {
    val khataColors = LocalKhataColors.current
    val lineItems = remember { mutableStateListOf<UdhaarLineItem>() }
    var entryTab by remember { mutableStateOf("CATALOG") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    var customName by remember { mutableStateOf("") }
    var customQtyStr by remember { mutableStateOf("1") }
    var customUnit by remember { mutableStateOf("pcs") }
    var customPriceStr by remember { mutableStateOf("") }
    var customDiscountStr by remember { mutableStateOf("") }
    var customNote by remember { mutableStateOf("") }

    var overallNote by remember { mutableStateOf("") }
    var txDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeProducts = remember(products) { products.filter { !it.archived } }
    val categories = remember(activeProducts) {
        listOf("All") + activeProducts.mapNotNull { it.category?.takeIf { c -> c.isNotBlank() } }.distinct().sorted()
    }
    val filteredProducts = remember(activeProducts, searchQuery, selectedCategory) {
        activeProducts.filter { p ->
            val catOk = selectedCategory == "All" || p.category.equals(selectedCategory, ignoreCase = true)
            val qOk = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                (p.sku?.contains(searchQuery, ignoreCase = true) == true)
            catOk && qOk
        }.take(25)
    }

    val frequentItems = remember(recentCustomerTransactions) {
        recentCustomerTransactions
            .flatMap { it.items }
            .groupBy { it.name.lowercase() }
            .values
            .sortedByDescending { it.size }
            .map { it.first() }
            .take(12)
    }

    val totalPaise = lineItems.sumOf { it.lineTotalPaise }
    val totalQtyLabel = "${lineItems.size} item${if (lineItems.size == 1) "" else "s"}"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Add Multi-Item Udhaar", fontWeight = FontWeight.Bold)
                Text(
                    "${customer.fullName} • Cycle $cycleNumber",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = entryTab == "CATALOG",
                        onClick = { entryTab = "CATALOG" },
                        label = { Text("Catalogue (${activeProducts.size})") },
                        modifier = Modifier.testTag("udhaar_tab_catalog")
                    )
                    FilterChip(
                        selected = entryTab == "CUSTOM",
                        onClick = { entryTab = "CUSTOM" },
                        label = { Text("Custom Item") },
                        modifier = Modifier.testTag("udhaar_tab_custom")
                    )
                    if (frequentItems.isNotEmpty()) {
                        FilterChip(
                            selected = entryTab == "RECENT",
                            onClick = { entryTab = "RECENT" },
                            label = { Text("Recent (${frequentItems.size})") }
                        )
                    }
                }

                when (entryTab) {
                    "CATALOG" -> {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search product catalogue...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (categories.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }
                        if (filteredProducts.isEmpty()) {
                            Text(
                                text = "No matching catalogue products. Switch to 'Custom Item' to add any item without catalogue setup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredProducts.take(8).forEach { prod ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prod.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "Sell: ${CurrencyFormatter.formatInr(prod.sellingPricePaise)}/${prod.unit} • Stock: ${StockQuantity.formatQty(prod.stockMilli)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                errorMsg = null
                                                val existingIdx = lineItems.indexOfFirst { it.productId == prod.id }
                                                if (existingIdx >= 0) {
                                                    val cur = lineItems[existingIdx]
                                                    val newQty = cur.qtyMilli + 1000L
                                                    val newTotal = UdhaarCycleEngine.computeLineTotalPaise(newQty, cur.unitPricePaise, cur.discountPaise)
                                                    lineItems[existingIdx] = cur.copy(qtyMilli = newQty, lineTotalPaise = newTotal)
                                                } else {
                                                    val unitPrice = prod.sellingPricePaise.coerceAtLeast(100L)
                                                    lineItems.add(
                                                        UdhaarLineItem(
                                                            lineId = UUID.randomUUID().toString().take(10),
                                                            productId = prod.id,
                                                            name = prod.name,
                                                            qtyMilli = 1000L,
                                                            unit = prod.unit,
                                                            unitPricePaise = unitPrice,
                                                            discountPaise = 0L,
                                                            lineTotalPaise = UdhaarCycleEngine.computeLineTotalPaise(1000L, unitPrice, 0L)
                                                        )
                                                    )
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("Add")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "RECENT" -> {
                        frequentItems.forEach { freq ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(freq.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${CurrencyFormatter.formatInr(freq.unitPricePaise)} / ${freq.unit}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            errorMsg = null
                                            lineItems.add(
                                                freq.copy(
                                                    lineId = UUID.randomUUID().toString().take(10),
                                                    qtyMilli = 1000L,
                                                    lineTotalPaise = UdhaarCycleEngine.computeLineTotalPaise(1000L, freq.unitPricePaise, 0L),
                                                    discountPaise = 0L
                                                )
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) { Text("+ Add") }
                                }
                            }
                        }
                    }

                    "CUSTOM" -> {
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it; errorMsg = null },
                            label = { Text("Item Name *") },
                            placeholder = { Text("e.g., Sugar, Loose Atta, Tea") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("udhaar_custom_item_name")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customQtyStr,
                                onValueChange = { customQtyStr = it },
                                label = { Text("Qty *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customUnit,
                                onValueChange = { customUnit = it },
                                label = { Text("Unit") },
                                placeholder = { Text("kg/pcs") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = customPriceStr,
                                onValueChange = { customPriceStr = it },
                                label = { Text("Rate ₹ *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.2f).testTag("udhaar_custom_item_price")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customDiscountStr,
                                onValueChange = { customDiscountStr = it },
                                label = { Text("Discount ₹ (Opt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customNote,
                                onValueChange = { customNote = it },
                                label = { Text("Note (Opt)") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val name = customName.trim()
                                val qtyMilli = StockQuantity.parseToMilli(customQtyStr) ?: 0L
                                val pricePaise = CurrencyFormatter.parseRupeesToPaise(customPriceStr) ?: 0L
                                val discPaise = CurrencyFormatter.parseRupeesToPaise(customDiscountStr) ?: 0L
                                if (name.isBlank() || qtyMilli <= 0L || pricePaise <= 0L) {
                                    errorMsg = "Enter item name, valid quantity, and unit price."
                                    return@OutlinedButton
                                }
                                errorMsg = null
                                val lineTotal = UdhaarCycleEngine.computeLineTotalPaise(qtyMilli, pricePaise, discPaise)
                                lineItems.add(
                                    UdhaarLineItem(
                                        lineId = UUID.randomUUID().toString().take(10),
                                        productId = null,
                                        name = name,
                                        qtyMilli = qtyMilli,
                                        unit = customUnit.trim().ifBlank { "pcs" },
                                        unitPricePaise = pricePaise,
                                        discountPaise = discPaise,
                                        lineTotalPaise = lineTotal,
                                        note = customNote.trim().takeIf { it.isNotEmpty() }
                                    )
                                )
                                customName = ""
                                customQtyStr = "1"
                                customPriceStr = ""
                                customDiscountStr = ""
                                customNote = ""
                            },
                            modifier = Modifier.fillMaxWidth().testTag("udhaar_add_custom_item_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Custom Item to Udhaar List")
                        }
                    }
                }

                // SELECTED ITEMS CART SUMMARY
                HorizontalDivider()
                Text(
                    "Udhaar Items ($totalQtyLabel)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (lineItems.isEmpty()) {
                    Text(
                        "Add one or more items above from Catalogue or Custom Item.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    lineItems.forEachIndexed { idx, li ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(li.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        StatusChip(
                                            label = if (li.productId != null) "Stock" else "Custom",
                                            textColor = if (li.productId != null) MaterialTheme.colorScheme.primary else khataColors.warning,
                                            containerColor = if (li.productId != null) MaterialTheme.colorScheme.primaryContainer else khataColors.warningContainer
                                        )
                                    }
                                    Text(
                                        "${StockQuantity.formatQty(li.qtyMilli)} ${li.unit} × ${CurrencyFormatter.formatInr(li.unitPricePaise)} = ${CurrencyFormatter.formatInr(li.lineTotalPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { lineItems.removeAt(idx) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove item", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    KhataSurfaceCard(containerColor = khataColors.receivableContainer) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Total Udhaar Credit", style = MaterialTheme.typography.titleSmall, color = khataColors.receivable)
                            Text(CurrencyFormatter.formatInr(totalPaise), style = AmountMediumStyle, color = khataColors.receivable)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Date: ${CurrencyFormatter.formatDate(txDateMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showDatePicker = true }) {
                        Text("Change Date")
                    }
                }

                OutlinedTextField(
                    value = overallNote,
                    onValueChange = { overallNote = it },
                    label = { Text("Transaction Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && lineItems.isNotEmpty() && totalPaise > 0L,
                onClick = {
                    val summaryDesc = overallNote.trim().ifBlank {
                        lineItems.joinToString(", ") { "${it.name} (${StockQuantity.formatQty(it.qtyMilli)} ${it.unit})" }.take(180)
                    }
                    onSubmit(lineItems.toList(), summaryDesc, txDateMs)
                },
                modifier = Modifier.testTag("udhaar_multi_save_btn")
            ) {
                Text("Save Udhaar (${CurrencyFormatter.formatInr(totalPaise)})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = txDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { txDateMs = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/**
 * Receive Payment Dialog with Automatic FIFO Allocation (Default) & Manual Item Selection,
 * Overpayment Advance Handling, Cycle Settlement Preview, Local Receipt Photo, and Custom Method.
 */
@Composable
fun ReceiveAllocatedPaymentDialog(
    business: Business,
    customer: Customer,
    cycleReport: UdhaarCycleEngine.CustomerCycleReport,
    prefillFullSettlement: Boolean = false,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        amountPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        description: String?,
        allocations: List<PaymentAllocationItem>,
        allocationMode: String,
        advanceCreatedPaise: Long,
        closesCycle: Boolean,
        receiptUri: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    val openObligations = remember(cycleReport) {
        cycleReport.currentCycle.obligations.filter { it.remainingPaise > 0L }
    }
    val currentDue = cycleReport.totalOutstandingPaise

    var amountStr by remember {
        mutableStateOf(
            if (prefillFullSettlement && currentDue > 0L) {
                String.format(java.util.Locale.US, "%.2f", currentDue / 100.0).removeSuffix(".00")
            } else ""
        )
    }
    val initialMethod = remember(customer.preferredPaymentMethod, business.defaultPaymentMethod) {
        customer.preferredPaymentMethod ?: business.defaultPaymentMethod
    }
    var selectedMethod by remember { mutableStateOf(initialMethod) }
    var customMethodText by remember { mutableStateOf("") }
    var referenceStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var allocationMode by remember { mutableStateOf("FIFO") }
    val manualInputs = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            receiptUri = LocalMediaAndBackupManager
                .copyPickedImageToAppStorage(context, uri, "payment_receipt")
                .getOrNull()
        }
    }

    val enteredPaise = CurrencyFormatter.parseRupeesToPaise(amountStr) ?: 0L
    val fifoPreview = remember(openObligations, enteredPaise) {
        UdhaarCycleEngine.previewFifoAllocation(openObligations, enteredPaise)
    }

    val manualAmountsPaise: Map<String, Long> = remember(manualInputs.value) {
        manualInputs.value.mapValues { (_, str) -> CurrencyFormatter.parseRupeesToPaise(str) ?: 0L }
    }
    val manualValidation = remember(openObligations, manualAmountsPaise, enteredPaise, allocationMode) {
        if (allocationMode == "MANUAL") {
            UdhaarCycleEngine.validateManualAllocation(openObligations, manualAmountsPaise, enteredPaise)
        } else null
    }

    val activePreview = if (allocationMode == "MANUAL" && manualValidation != null) manualValidation else fifoPreview
    val activeAllocations = activePreview.allocations
    val totalAllocated = activePreview.totalAllocatedPaise
    val advanceCreated = activePreview.unappliedAdvanceCreatedPaise
    val remainingAfter = activePreview.remainingOutstandingAfterPaise
    val closesCycle = activePreview.willSettleCurrentCycle
    val manualIsValid = allocationMode != "MANUAL" || manualValidation?.validationError == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (prefillFullSettlement) "Full Settlement" else "Receive Payment", fontWeight = FontWeight.Bold)
                Text(
                    "${customer.fullName} • Outstanding: ${CurrencyFormatter.formatInr(currentDue)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; errorMsg = null },
                    label = { Text("Payment Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_amount_input")
                )

                if (currentDue > 0L) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = enteredPaise == currentDue,
                            onClick = { amountStr = String.format(java.util.Locale.US, "%.2f", currentDue / 100.0).removeSuffix(".00") },
                            label = { Text("Full Due (${CurrencyFormatter.formatInr(currentDue)})") }
                        )
                        if (currentDue >= 200L) {
                            val half = currentDue / 2L
                            FilterChip(
                                selected = enteredPaise == half,
                                onClick = { amountStr = String.format(java.util.Locale.US, "%.2f", half / 100.0).removeSuffix(".00") },
                                label = { Text("50% (${CurrencyFormatter.formatInr(half)})") }
                            )
                        }
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CARD, PaymentMethod.CHEQUE, PaymentMethod.OTHER).forEach { pm ->
                        FilterChip(
                            selected = selectedMethod == pm.name,
                            onClick = { selectedMethod = pm.name },
                            label = { Text(pm.label) }
                        )
                    }
                }
                if (selectedMethod == PaymentMethod.OTHER.name) {
                    OutlinedTextField(
                        value = customMethodText,
                        onValueChange = { customMethodText = it },
                        label = { Text("Specify Payment Method") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (openObligations.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Payment Allocation Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = allocationMode == "FIFO",
                            onClick = { allocationMode = "FIFO"; errorMsg = null },
                            label = { Text("Auto FIFO (Oldest First)") },
                            modifier = Modifier.testTag("alloc_mode_fifo")
                        )
                        FilterChip(
                            selected = allocationMode == "MANUAL",
                            onClick = { allocationMode = "MANUAL"; errorMsg = null },
                            label = { Text("Manual Item Selection") },
                            modifier = Modifier.testTag("alloc_mode_manual")
                        )
                    }

                    if (allocationMode == "FIFO") {
                        if (fifoPreview.allocations.isEmpty()) {
                            Text(
                                "Enter an amount above to preview automatic oldest-first settlement.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            fifoPreview.allocations.forEach { al ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("• ${al.targetLabel}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(CurrencyFormatter.formatInr(al.allocatedPaise), style = AmountSmallStyle, color = khataColors.collected)
                                }
                            }
                        }
                    } else {
                        Text(
                            "Enter amount to allocate toward each open item (capped at item remaining due):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        openObligations.forEach { ob ->
                            val curStr = manualInputs.value[ob.key] ?: ""
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ob.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Due: ${CurrencyFormatter.formatInr(ob.remainingPaise)} • ${CurrencyFormatter.formatDate(ob.dateEpochMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedTextField(
                                    value = curStr,
                                    onValueChange = { v ->
                                        manualInputs.value = manualInputs.value.toMutableMap().apply { put(ob.key, v) }
                                        errorMsg = null
                                    },
                                    label = { Text("₹") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(104.dp)
                                )
                            }
                        }
                        if (manualValidation?.validationError != null) {
                            Text(manualValidation.validationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Pre-Save Summary", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        PreSaveLine("Current Outstanding", CurrencyFormatter.formatInr(currentDue))
                        PreSaveLine("Payment Entered", CurrencyFormatter.formatInr(enteredPaise))
                        PreSaveLine("Allocated to Open Items", CurrencyFormatter.formatInr(totalAllocated))
                        PreSaveLine("Remaining Outstanding", CurrencyFormatter.formatInr(remainingAfter))
                        if (advanceCreated > 0L) {
                            PreSaveLine("Unapplied Customer Advance", CurrencyFormatter.formatInr(advanceCreated))
                        }
                    }
                }

                if (closesCycle) {
                    KhataSurfaceCard(containerColor = khataColors.collectedContainer) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = khataColors.collected)
                            Text(
                                "This payment settles Cycle ${cycleReport.currentCycle.cycleNumber} completely (₹0 due). Future Udhaar will cleanly start Cycle ${cycleReport.currentCycle.cycleNumber + 1}!",
                                style = MaterialTheme.typography.bodySmall,
                                color = khataColors.collected
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = referenceStr,
                    onValueChange = { referenceStr = it },
                    label = { Text("UPI Ref / Receipt # (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notesStr,
                    onValueChange = { notesStr = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (receiptUri != null) "Receipt photo attached locally" else "Attach receipt photo (optional, local)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = {
                        receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (receiptUri != null) "Change" else "Attach")
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && enteredPaise > 0L && manualIsValid,
                onClick = {
                    if (enteredPaise <= 0L) {
                        errorMsg = "Enter a valid payment amount greater than ₹0."
                        return@Button
                    }
                    if (!manualIsValid) {
                        errorMsg = manualValidation?.validationError ?: "Check manual allocation amounts."
                        return@Button
                    }
                    onSubmit(
                        enteredPaise,
                        selectedMethod,
                        if (selectedMethod == PaymentMethod.OTHER.name) customMethodText.trim().takeIf { it.isNotEmpty() } else null,
                        referenceStr.trim().takeIf { it.isNotEmpty() },
                        notesStr.trim().takeIf { it.isNotEmpty() },
                        activeAllocations,
                        allocationMode,
                        advanceCreated,
                        closesCycle,
                        receiptUri
                    )
                },
                modifier = Modifier.testTag("payment_allocated_confirm_btn")
            ) {
                Text("Save Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PreSaveLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Customer Statement Export Dialog with Scope (Current Cycle / Historical Cycle / Lifetime),
 * Format (PDF / Markdown / Plain Text / CSV / JSON), Contact Toggle, Live Preview, SAF Save & Share.
 */
@Composable
fun CustomerStatementExportDialog(
    business: Business,
    customer: Customer,
    transactions: List<CustomerTransaction>,
    cycleReport: UdhaarCycleEngine.CustomerCycleReport,
    initialScope: StatementScope = StatementScope.CurrentOpenCycle,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedScope by remember { mutableStateOf(initialScope) }
    var selectedFormat by remember { mutableStateOf(StatementExportFormat.PDF) }
    var includeContact by remember { mutableStateOf(true) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = StatementAndReportExporter.writeFileToSafUri(context, src, uri)
            Toast.makeText(
                context,
                if (ok) "Statement saved to device!" else "Could not save file.",
                Toast.LENGTH_SHORT
            ).show()
        }
        pendingSaveFile = null
    }

    val previewText = remember(business, customer, transactions, cycleReport, selectedScope, includeContact, selectedFormat) {
        StatementAndReportExporter.buildCustomerStatementText(
            business = business,
            customer = customer,
            transactions = transactions,
            cycleReport = cycleReport,
            scope = selectedScope,
            includeContactDetails = includeContact,
            format = selectedFormat
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Udhaar Statement", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Statement Scope", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedScope is StatementScope.CurrentOpenCycle,
                        onClick = { selectedScope = StatementScope.CurrentOpenCycle },
                        label = { Text("Current Cycle") }
                    )
                    FilterChip(
                        selected = selectedScope is StatementScope.CompleteLifetime,
                        onClick = { selectedScope = StatementScope.CompleteLifetime },
                        label = { Text("Complete Lifetime") }
                    )
                    cycleReport.cycles.forEach { cyc ->
                        FilterChip(
                            selected = selectedScope is StatementScope.HistoricalCycle &&
                                (selectedScope as StatementScope.HistoricalCycle).cycleNumber == cyc.cycleNumber,
                            onClick = { selectedScope = StatementScope.HistoricalCycle(cyc.cycleNumber) },
                            label = { Text("Cycle ${cyc.cycleNumber}${if (cyc.isSettled) " ✓" else ""}") }
                        )
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatementExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include Shop & Customer Contact", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = includeContact, onCheckedChange = { includeContact = it })
                }

                Text("Live Preview", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText.take(1800) + if (previewText.length > 1800) "\n... (full content included in exported file)" else "",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val file = StatementAndReportExporter.generateCustomerStatementFile(
                                context, business, customer, transactions, cycleReport, selectedScope, includeContact, selectedFormat
                            )
                            pendingSaveFile = file
                            safLauncher.launch(file.name)
                        },
                        modifier = Modifier.weight(1f).testTag("statement_save_device_btn")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                    Button(
                        onClick = {
                            val file = StatementAndReportExporter.generateCustomerStatementFile(
                                context, business, customer, transactions, cycleReport, selectedScope, includeContact, selectedFormat
                            )
                            StatementAndReportExporter.shareFileWithChooser(
                                context = context,
                                file = file,
                                mimeType = selectedFormat.mimeType,
                                subject = "Udhaar Statement — ${customer.fullName}",
                                textBody = "Udhaar Statement for ${customer.fullName} from ${business.businessName}"
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("statement_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
