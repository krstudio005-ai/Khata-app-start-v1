package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CartEntry
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.Product
import com.example.domain.Sale
import com.example.domain.SalePaymentStatus
import com.example.domain.SalesFinanceCalculator
import com.example.domain.StockQuantity
import com.example.domain.WhatsAppEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.ExportManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(
    state: BusinessWorkspaceState,
    cart: List<CartEntry>,
    isSubmitting: Boolean,
    onBack: (() -> Unit)? = null,
    onAddToCart: (Product, Long) -> Unit,
    onUpdateCartItem: (String, Long, Long) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: (
        orderDiscountPaise: Long,
        cashPaise: Long,
        upiPaise: Long,
        bankPaise: Long,
        otherPaise: Long,
        creditPaise: Long,
        customerId: String?,
        customerName: String?,
        notes: String?,
        onCompleted: (String) -> Unit
    ) -> Unit,
    onReturnSale: (Sale, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val biz = state.activeBusiness ?: return
    val khataColors = LocalKhataColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var saleToReturn by remember { mutableStateOf<Sale?>(null) }
    var receiptSale by remember { mutableStateOf<Sale?>(null) }

    val cartCalc = remember(cart, biz.defaultTaxBps) {
        SalesFinanceCalculator.calculateCart(cart, orderDiscountPaise = 0L, defaultTaxBps = biz.defaultTaxBps)
    }

    val filteredProducts = remember(state.activeProducts, search) {
        state.activeProducts.filter { p ->
            search.isBlank() || p.name.contains(search, ignoreCase = true) ||
                (p.barcode?.contains(search, ignoreCase = true) == true) ||
                (p.sku?.contains(search, ignoreCase = true) == true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (onBack != null) {
            TopAppBar(
                title = { Text("Sales & Transactions") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("sales_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Counter Billing") },
                modifier = Modifier.testTag("sales_pos_tab")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("History (${state.sales.size})") },
                modifier = Modifier.testTag("sales_history_tab")
            )
        }

        if (selectedTab == 0) {
            Column(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search item or barcode to bill...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pos_search_input")
                        )
                    }

                    if (filteredProducts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.PointOfSale,
                                title = "No Products Ready for Billing",
                                description = "Add items in Inventory first so you can tap them here for fast counter billing."
                            )
                        }
                    } else {
                        items(filteredProducts, key = { it.id }) { prod ->
                            val inCart = cart.firstOrNull { it.product.id == prod.id }
                            val isOut = prod.stockMilli <= 0L && !biz.allowNegativeStock
                            KhataSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${CurrencyFormatter.formatInr(prod.sellingPricePaise)} / ${prod.unit} • Stock: ${StockQuantity.format(prod.stockMilli, prod.unit)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isOut) khataColors.receivable else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (inCart == null) {
                                        Button(
                                            onClick = { onAddToCart(prod, 1_000L) },
                                            enabled = !isOut,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("pos_add_${prod.id}")
                                        ) {
                                            Text(if (isOut) "Out" else "Add")
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { onUpdateCartItem(prod.id, inCart.qtyMilli - 1_000L, inCart.lineDiscountPaise) }) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                            }
                                            Text(
                                                StockQuantity.format(inCart.qtyMilli, prod.unit),
                                                style = AmountSmallStyle
                                            )
                                            IconButton(onClick = { onAddToCart(prod, 1_000L) }) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Sticky Cart Summary Bar
                if (cart.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 4.dp,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "${cart.size} item(s) in bill",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    CurrencyFormatter.formatInr(cartCalc.grandTotalPaise),
                                    style = AmountMediumStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(onClick = onClearCart) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear cart")
                                }
                                Button(
                                    onClick = { showCheckoutDialog = true },
                                    modifier = Modifier.testTag("pos_checkout_button")
                                ) {
                                    Icon(Icons.Rounded.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Checkout")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Sales History Tab
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.sales.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "No Sales Recorded Yet",
                            description = "Bills created from Counter Billing appear here with PDF receipts, WhatsApp sharing, and return processing."
                        )
                    }
                } else {
                    items(state.sales, key = { it.id }) { sale ->
                        val status = SalePaymentStatus.safeParse(sale.paymentStatus)
                        val (chipColor, chipBg) = when (status) {
                            SalePaymentStatus.PAID -> khataColors.collected to khataColors.collectedContainer
                            SalePaymentStatus.CREDIT -> khataColors.receivable to khataColors.receivableContainer
                            SalePaymentStatus.PARTIAL -> khataColors.warning to khataColors.warningContainer
                            else -> khataColors.advance to khataColors.advanceContainer
                        }
                        KhataSurfaceCard(onClick = { receiptSale = sale }) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${sale.invoiceNumber} • ${sale.customerName ?: "Walk-in"}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${CurrencyFormatter.formatDateTime(sale.saleDateEpochMs)} • ${sale.items.size} item(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(CurrencyFormatter.formatInr(sale.grandTotalPaise), style = AmountMediumStyle)
                                        StatusChip(label = status.label, textColor = chipColor, containerColor = chipBg)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        val pdf = ExportManager.exportSaleReceiptPdf(context, biz, sale)
                                        ExportManager.shareFile(context, pdf, "application/pdf", "Share Receipt")
                                    }) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF Receipt")
                                    }
                                    if (status != SalePaymentStatus.RETURNED) {
                                        TextButton(onClick = { saleToReturn = sale }) {
                                            Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Return")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCheckoutDialog && cart.isNotEmpty()) {
        PosCheckoutDialog(
            cart = cart,
            customers = state.activeCustomers,
            defaultTaxBps = biz.defaultTaxBps,
            allowDiscount = biz.allowSaleDiscount,
            isSubmitting = isSubmitting,
            onDismiss = { showCheckoutDialog = false },
            onConfirm = { disc, cash, upi, bank, other, credit, custId, custName, notes ->
                onCheckout(disc, cash, upi, bank, other, credit, custId, custName, notes) { newSaleId ->
                    showCheckoutDialog = false
                    selectedTab = 1
                }
            }
        )
    }

    saleToReturn?.let { s ->
        var reason by remember { mutableStateOf("") }
        var resalable by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { saleToReturn = null },
            title = { Text("Process Sale Return (${s.invoiceNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Total bill: ${CurrencyFormatter.formatInr(s.grandTotalPaise)}. If linked to a customer on Udhaar, a Return Credit Note will adjust their ledger automatically.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Return Reason *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = resalable, onCheckedChange = { resalable = it })
                        Text("Items are resalable (add back to inventory stock)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = s
                    saleToReturn = null
                    onReturnSale(target, reason.ifBlank { "Customer return" }, resalable)
                }) { Text("Confirm Return") }
            },
            dismissButton = { TextButton(onClick = { saleToReturn = null }) { Text("Cancel") } }
        )
    }

    receiptSale?.let { s ->
        val linkedCust = state.activeCustomers.firstOrNull { it.id == s.customerId }
        val waMsg = WhatsAppEngine.renderTemplate(
            templateBody = WhatsAppEngine.defaultTemplates.first { it.key == "sale_receipt" }.body,
            customerName = s.customerName ?: "Customer",
            businessName = biz.businessName,
            transactionAmount = CurrencyFormatter.formatInr(s.grandTotalPaise),
            amountPaid = CurrencyFormatter.formatInr(s.totalCashLikePaidPaise),
            outstandingAmount = CurrencyFormatter.formatInr(s.creditAmountPaise),
            transactionDate = CurrencyFormatter.formatDate(s.saleDateEpochMs, biz.dateFormat),
            receiptNumber = s.invoiceNumber,
            businessPhone = biz.phone ?: ""
        )
        val waUrl = WhatsAppEngine.buildClickToChatUrl(linkedCust?.whatsappNumber ?: linkedCust?.mobile, waMsg, biz.defaultCountryCode)
        AlertDialog(
            onDismissRequest = { receiptSale = null },
            title = { Text("Invoice ${s.invoiceNumber}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Customer: ${s.customerName ?: "Walk-in"}", style = MaterialTheme.typography.titleSmall)
                    Text("Date: ${CurrencyFormatter.formatDateTime(s.saleDateEpochMs)}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    s.items.forEach { li ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${li.productName} (${StockQuantity.format(li.qtyMilli, li.unit)})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(CurrencyFormatter.formatInr(li.lineTotalPaise), style = AmountSmallStyle)
                        }
                    }
                    HorizontalDivider()
                    Text("Subtotal: ${CurrencyFormatter.formatInr(s.subtotalPaise)}", style = MaterialTheme.typography.bodySmall)
                    if (s.discountPaise > 0L) Text("Discount: -${CurrencyFormatter.formatInr(s.discountPaise)}", style = MaterialTheme.typography.bodySmall)
                    if (s.taxPaise > 0L) Text("GST: ${CurrencyFormatter.formatInr(s.taxPaise)}", style = MaterialTheme.typography.bodySmall)
                    Text("Grand Total: ${CurrencyFormatter.formatInr(s.grandTotalPaise)}", style = AmountMediumStyle)
                    Text("Paid: ${CurrencyFormatter.formatInr(s.totalCashLikePaidPaise)} | Udhaar: ${CurrencyFormatter.formatInr(s.creditAmountPaise)}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (waUrl != null) {
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp")
                        }
                    }
                    Button(onClick = {
                        val pdf = ExportManager.exportSaleReceiptPdf(context, biz, s)
                        ExportManager.shareFile(context, pdf, "application/pdf", "Share Receipt")
                    }) { Text("PDF") }
                }
            },
            dismissButton = { TextButton(onClick = { receiptSale = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun PosCheckoutDialog(
    cart: List<CartEntry>,
    customers: List<Customer>,
    defaultTaxBps: Long,
    allowDiscount: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long, Long, Long, Long, Long, String?, String?, String?) -> Unit
) {
    var discountStr by remember { mutableStateOf("0") }
    val orderDiscountPaise = CurrencyFormatter.parseRupeesToPaise(discountStr.ifBlank { "0" }) ?: 0L
    val calc = remember(cart, orderDiscountPaise, defaultTaxBps) {
        SalesFinanceCalculator.calculateCart(cart, orderDiscountPaise, defaultTaxBps)
    }
    var paymentMode by remember { mutableStateOf("CASH") } // CASH, UPI, BANK, CREDIT, SPLIT
    var splitCashStr by remember { mutableStateOf("") }
    var splitUpiStr by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete Sale") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                    Text(CurrencyFormatter.formatInr(calc.subtotalPaise), style = AmountSmallStyle)
                }
                if (allowDiscount) {
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text("Order Discount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (calc.taxPaise > 0L) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("GST / Tax", style = MaterialTheme.typography.bodySmall)
                        Text(CurrencyFormatter.formatInr(calc.taxPaise), style = AmountSmallStyle)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Grand Total", style = MaterialTheme.typography.titleMedium)
                    Text(CurrencyFormatter.formatInr(calc.grandTotalPaise), style = AmountMediumStyle, color = MaterialTheme.colorScheme.primary)
                }

                HorizontalDivider()
                Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("CASH" to "Cash", "UPI" to "UPI", "BANK" to "Bank", "CREDIT" to "Udhaar", "SPLIT" to "Split / Partial").forEach { (key, lbl) ->
                        FilterChip(selected = paymentMode == key, onClick = { paymentMode = key; error = null }, label = { Text(lbl) })
                    }
                }

                if (paymentMode == "SPLIT") {
                    OutlinedTextField(
                        value = splitCashStr,
                        onValueChange = { splitCashStr = it; error = null },
                        label = { Text("Cash Paid Now (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = splitUpiStr,
                        onValueChange = { splitUpiStr = it; error = null },
                        label = { Text("UPI Paid Now (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val cNow = CurrencyFormatter.parseRupeesToPaise(splitCashStr.ifBlank { "0" }) ?: 0L
                    val uNow = CurrencyFormatter.parseRupeesToPaise(splitUpiStr.ifBlank { "0" }) ?: 0L
                    val remCredit = (calc.grandTotalPaise - cNow - uNow).coerceAtLeast(0L)
                    Text("Remaining goes to Customer Udhaar: ${CurrencyFormatter.formatInr(remCredit)}", style = MaterialTheme.typography.bodySmall)
                }

                Text(
                    if (paymentMode == "CREDIT" || paymentMode == "SPLIT") "Link Customer (Required for Udhaar)" else "Link Customer (Optional)",
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCustomer == null,
                        onClick = { selectedCustomer = null },
                        label = { Text("Walk-in") }
                    )
                    customers.forEach { c ->
                        FilterChip(
                            selected = selectedCustomer?.id == c.id,
                            onClick = { selectedCustomer = c; error = null },
                            label = { Text(c.fullName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Bill Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = calc.grandTotalPaise
                    var cash = 0L; var upi = 0L; var bank = 0L; var other = 0L; var credit = 0L
                    when (paymentMode) {
                        "CASH" -> cash = total
                        "UPI" -> upi = total
                        "BANK" -> bank = total
                        "CREDIT" -> credit = total
                        "SPLIT" -> {
                            cash = CurrencyFormatter.parseRupeesToPaise(splitCashStr.ifBlank { "0" }) ?: 0L
                            upi = CurrencyFormatter.parseRupeesToPaise(splitUpiStr.ifBlank { "0" }) ?: 0L
                            if (cash + upi > total) {
                                error = "Paid amounts exceed grand total"
                                return@Button
                            }
                            credit = total - cash - upi
                        }
                    }
                    if (credit > 0L && selectedCustomer == null) {
                        error = "Please select a customer for Udhaar/credit balance"
                        return@Button
                    }
                    onConfirm(
                        orderDiscountPaise, cash, upi, bank, other, credit,
                        selectedCustomer?.id, selectedCustomer?.fullName,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("pos_confirm_checkout_btn")
            ) { Text("Confirm Bill") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
