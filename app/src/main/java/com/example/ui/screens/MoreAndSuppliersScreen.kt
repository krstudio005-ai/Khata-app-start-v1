package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.KhataOperationsRepository
import com.example.domain.CurrencyFormatter
import com.example.domain.Expense
import com.example.domain.InventoryCostingEngine
import com.example.domain.PaymentMethod
import com.example.domain.Product
import com.example.domain.PurchaseOrder
import com.example.domain.PurchaseOrderItem
import com.example.domain.PurchaseStatus
import com.example.domain.StockQuantity
import com.example.domain.Supplier
import com.example.domain.WhatsAppEngine
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState

@Composable
fun MoreHubScreen(
    state: BusinessWorkspaceState,
    onNavigateSales: () -> Unit,
    onNavigateDukan: () -> Unit,
    onNavigateSuppliers: () -> Unit,
    onNavigateExpenses: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateExports: () -> Unit,
    onNavigateComms: () -> Unit,
    onNavigateRefill: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val biz = state.activeBusiness
    val isStockOnly = state.isStockOnlyMode
    val unpaidBillsCount = state.expenses.count {
        it.paidStatus.equals("UNPAID_BILL", ignoreCase = true) ||
            it.paidStatus.equals("UNPAID", ignoreCase = true) ||
            it.paidStatus.equals("PARTIALLY_PAID", ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("More & Business Tools", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = listOfNotNull(
                        biz?.businessName,
                        state.effectiveBusinessMode.label
                    ).joinToString(" • ").ifBlank { "Manage your shop tools, exports, and preferences" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // SECTION 1: BUSINESS
        item {
            Text(
                text = "BUSINESS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.PointOfSale,
                tint = MaterialTheme.colorScheme.primary,
                tintBg = MaterialTheme.colorScheme.primaryContainer,
                title = "Sales & Transactions",
                subtitle = if (isStockOnly) "Counter billing, cart checkout, Cash/UPI invoices & sales returns"
                else "POS billing, cart checkout, split Cash/UPI/Udhaar invoices & returns",
                badge = state.sales.size.takeIf { it > 0 }?.let { "$it bills" },
                onClick = onNavigateSales,
                testTagName = "more_sales_card"
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.LocalShipping,
                tint = MaterialTheme.colorScheme.primary,
                tintBg = MaterialTheme.colorScheme.primaryContainer,
                title = "Suppliers & Purchase Orders",
                subtitle = "${state.activeSuppliers.size} suppliers • Payable ${CurrencyFormatter.formatInr(state.totalPayablesPaise)}",
                badge = state.purchases.count {
                    it.status == PurchaseStatus.PENDING.name || it.status == PurchaseStatus.PARTIALLY_RECEIVED.name
                }.takeIf { it > 0 }?.let { "$it open PO" },
                onClick = onNavigateSuppliers,
                testTagName = "more_suppliers_card"
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.Analytics,
                tint = khataColors.collected,
                tintBg = khataColors.collectedContainer,
                title = "Reports & Insights",
                subtitle = "P&L statement, GST summary, cashflow & local rule-based insights",
                badge = "₹0",
                onClick = onNavigateReports,
                testTagName = "more_reports_card"
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.ReceiptLong,
                tint = khataColors.warning,
                tintBg = khataColors.warningContainer,
                title = "Expenses & Recurring Bills",
                subtitle = "Rent, electricity, staff, partial payments & recurring schedules",
                badge = unpaidBillsCount.takeIf { it > 0 }?.let { "$it unpaid" },
                onClick = onNavigateExpenses,
                testTagName = "more_expenses_card"
            )
        }

        // SECTION 2: MANAGEMENT
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "MANAGEMENT",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.FileDownload,
                tint = MaterialTheme.colorScheme.primary,
                tintBg = MaterialTheme.colorScheme.primaryContainer,
                title = "Export Centre (PDF, CSV, MD, TXT, JSON)",
                subtitle = if (isStockOnly) "To-Buy checklist, stock reports & purchase history exports"
                else "Customer Udhaar statements, To-Buy list, stock & purchase exports",
                badge = "Local ₹0",
                onClick = onNavigateExports,
                testTagName = "more_exports_card"
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.Storefront,
                tint = khataColors.advance,
                tintBg = khataColors.advanceContainer,
                title = "My Dukan & Product Catalog",
                subtitle = "${state.activeProducts.size} catalog items • Switch shops, per-shop theme & CSV tools",
                badge = state.effectiveLicenseStatus.label,
                onClick = onNavigateDukan,
                testTagName = "more_dukan_card"
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.Inventory2,
                tint = khataColors.receivable,
                tintBg = khataColors.receivableContainer,
                title = "Smart Stock Refill Planner",
                subtitle = "Low-stock replenishment factoring pending purchase orders",
                badge = state.refillSuggestions.size.takeIf { it > 0 }?.let { "${state.refillSuggestions.size} items" },
                onClick = onNavigateRefill,
                testTagName = "more_refill_card"
            )
        }

        if (!isStockOnly) {
            item {
                MoreMenuRowCard(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    tint = khataColors.whatsapp,
                    tintBg = khataColors.collectedContainer,
                    title = "WhatsApp & Reminder Centre",
                    subtitle = "English, Hindi & Kannada templates, scheduled follow-ups & wa.me",
                    badge = state.reminders.size.takeIf { it > 0 }?.let { "$it tasks" },
                    onClick = onNavigateComms,
                    testTagName = "more_comms_card"
                )
            }
        }

        // SECTION 3: PREFERENCES
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "PREFERENCES",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        item {
            MoreMenuRowCard(
                icon = Icons.Rounded.Settings,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                tintBg = MaterialTheme.colorScheme.surfaceVariant,
                title = "Settings, Theme & Backup",
                subtitle = "7 accent colors + Custom HEX, multi-shop, JSON backup & account",
                badge = null,
                onClick = onNavigateSettings,
                testTagName = "more_settings_card"
            )
        }

        item { Spacer(Modifier.height(64.dp)) }
    }
}

@Composable
private fun MoreMenuRowCard(
    icon: ImageVector,
    tint: Color,
    tintBg: Color,
    title: String,
    subtitle: String,
    badge: String?,
    onClick: () -> Unit,
    testTagName: String
) {
    KhataSurfaceCard(
        onClick = onClick,
        modifier = Modifier.testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tintBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badge.isNullOrBlank()) {
                StatusChip(label = badge, textColor = tint, containerColor = tintBg)
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// =================================================================================================
// SUPPLIERS & PURCHASE ORDERS
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuppliersAndPurchasesScreen(
    state: BusinessWorkspaceState,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onAddSupplier: (
        name: String, phone: String?, whatsapp: String?, address: String?,
        gstin: String?, contactPerson: String?, notes: String?
    ) -> Unit,
    onCreatePo: (
        supplierId: String, supplierName: String, items: List<PurchaseOrderItem>,
        discountPaise: Long, taxPaise: Long, paidUpfrontPaise: Long,
        paymentMethod: String, notes: String?
    ) -> Unit,
    onReceiveDelivery: (PurchaseOrder, List<KhataOperationsRepository.ReceiptLineInput>) -> Unit,
    onPaySupplier: (PurchaseOrder, Long, String) -> Unit
) {
    val context = LocalContext.current
    val biz = state.activeBusiness
    val khataColors = LocalKhataColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddSupplier by remember { mutableStateOf(false) }
    var showCreatePo by remember { mutableStateOf(false) }
    var receiveTargetPo by remember { mutableStateOf<PurchaseOrder?>(null) }
    var payTargetPo by remember { mutableStateOf<PurchaseOrder?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Suppliers & Purchases") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("suppliers_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (selectedTab == 0) showAddSupplier = true else showCreatePo = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("suppliers_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = if (selectedTab == 0) "Add Supplier" else "New Purchase Order")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Suppliers (${state.activeSuppliers.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Purchase Orders (${state.purchases.size})") }
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Total Supplier Payables", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        CurrencyFormatter.formatInr(state.totalPayablesPaise),
                                        style = AmountMediumStyle,
                                        color = if (state.totalPayablesPaise > 0L) khataColors.warning else khataColors.collected
                                    )
                                }
                                OutlinedButton(onClick = { showCreatePo = true }) {
                                    Text("New PO")
                                }
                            }
                        }
                    }

                    if (state.activeSuppliers.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Storefront,
                                title = "No suppliers added",
                                description = "Add wholesalers and distributors to track purchase orders, deliveries, and supplier payables.",
                                actionLabel = "Add Supplier",
                                onActionClick = { showAddSupplier = true }
                            )
                        }
                    } else {
                        items(state.activeSuppliers, key = { it.id }) { sup ->
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sup.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                listOfNotNull(sup.contactPerson, sup.phone, sup.gstin?.let { "GST: $it" })
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" • ")
                                                    .ifBlank { "No contact info" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                CurrencyFormatter.formatInr(sup.payableBalancePaise),
                                                style = AmountSmallStyle,
                                                color = if (sup.payableBalancePaise > 0L) khataColors.warning else khataColors.collected
                                            )
                                            Text(
                                                if (sup.payableBalancePaise > 0L) "Payable" else "Settled",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val waPhone = sup.whatsappNumber ?: sup.phone
                                        if (!waPhone.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val msg = "Namaste ${sup.name}, message from ${biz?.businessName ?: "our shop"} regarding stock order / account."
                                                    val url = WhatsAppEngine.buildClickToChatUrl(waPhone, msg, biz?.defaultCountryCode ?: "91")
                                                    if (url != null) {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("WhatsApp")
                                            }
                                        }
                                        Text(
                                            text = "Purchased: ${CurrencyFormatter.formatInr(sup.totalPurchasedPaise)} • Paid: ${CurrencyFormatter.formatInr(sup.totalPaidPaise)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.purchases.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.LocalShipping,
                                title = "No purchase orders yet",
                                description = "Create a purchase order, then record partial or full stock delivery receipts to automatically update inventory and weighted-average cost.",
                                actionLabel = "Create Purchase Order",
                                onActionClick = { showCreatePo = true }
                            )
                        }
                    } else {
                        items(state.purchases, key = { it.id }) { po ->
                            val status = PurchaseStatus.safeParse(po.status)
                            val (sText, sBg) = when (status) {
                                PurchaseStatus.RECEIVED -> khataColors.collected to khataColors.collectedContainer
                                PurchaseStatus.PARTIALLY_RECEIVED -> khataColors.advance to khataColors.advanceContainer
                                PurchaseStatus.CANCELLED -> khataColors.receivable to khataColors.receivableContainer
                                PurchaseStatus.PENDING -> khataColors.warning to khataColors.warningContainer
                            }
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${po.orderNumber} • ${po.supplierName}", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${CurrencyFormatter.formatDate(po.orderDateEpochMs)} • ${po.items.size} items",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusChip(status.label, sText, sBg)
                                    }
                                    po.items.forEach { line ->
                                        Text(
                                            text = "• ${line.productName}: Ord ${StockQuantity.format(line.orderedQtyMilli, line.unit)}, Recd ${StockQuantity.format(line.receivedQtyMilli, line.unit)}" +
                                                if (line.damagedQtyMilli > 0L || line.rejectedQtyMilli > 0L)
                                                    " (Dmg/Rej ${StockQuantity.format(line.damagedQtyMilli + line.rejectedQtyMilli, line.unit)})"
                                                else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    HorizontalDivider()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Total: ${CurrencyFormatter.formatInr(po.totalPaise)}", style = AmountSmallStyle)
                                        Text(
                                            "Paid: ${CurrencyFormatter.formatInr(po.paidPaise)} | Payable: ${CurrencyFormatter.formatInr(po.payablePaise)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (po.payablePaise > 0L) khataColors.warning else khataColors.collected
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (status != PurchaseStatus.RECEIVED && status != PurchaseStatus.CANCELLED) {
                                            Button(
                                                onClick = { receiveTargetPo = po },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Receive Stock")
                                            }
                                        }
                                        if (po.payablePaise > 0L) {
                                            OutlinedButton(
                                                onClick = { payTargetPo = po },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Pay Supplier")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showAddSupplier) {
        AddSupplierDialog(
            isSubmitting = isSubmitting,
            onDismiss = { showAddSupplier = false },
            onSave = { n, p, w, a, g, cp, notes ->
                onAddSupplier(n, p, w, a, g, cp, notes)
                showAddSupplier = false
            }
        )
    }

    if (showCreatePo) {
        CreatePurchaseOrderDialog(
            suppliers = state.activeSuppliers,
            products = state.activeProducts,
            isSubmitting = isSubmitting,
            onDismiss = { showCreatePo = false },
            onSave = { supId, supName, items, disc, tax, paid, method, notes ->
                onCreatePo(supId, supName, items, disc, tax, paid, method, notes)
                showCreatePo = false
            }
        )
    }

    receiveTargetPo?.let { po ->
        ReceiveDeliveryDialog(
            po = po,
            isSubmitting = isSubmitting,
            onDismiss = { receiveTargetPo = null },
            onConfirm = { lines ->
                onReceiveDelivery(po, lines)
                receiveTargetPo = null
            }
        )
    }

    payTargetPo?.let { po ->
        PaySupplierDialog(
            po = po,
            isSubmitting = isSubmitting,
            onDismiss = { payTargetPo = null },
            onConfirm = { amountPaise, method ->
                onPaySupplier(po, amountPaise, method)
                payTargetPo = null
            }
        )
    }
}

@Composable
private fun AddSupplierDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String?, String?, String?, String?, String?, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var contactPerson by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Supplier") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; err = null },
                    label = { Text("Supplier / Agency Name *") },
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactPerson,
                    onValueChange = { contactPerson = it },
                    label = { Text("Contact Person") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = whatsapp,
                    onValueChange = { whatsapp = it },
                    label = { Text("WhatsApp (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { gstin = it.uppercase() },
                    label = { Text("GSTIN (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Credit Terms") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    if (name.isBlank()) {
                        err = "Supplier name is required"
                        return@Button
                    }
                    onSave(
                        name.trim(),
                        phone.trim().takeIf { it.isNotEmpty() },
                        whatsapp.trim().takeIf { it.isNotEmpty() },
                        address.trim().takeIf { it.isNotEmpty() },
                        gstin.trim().takeIf { it.isNotEmpty() },
                        contactPerson.trim().takeIf { it.isNotEmpty() },
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreatePurchaseOrderDialog(
    suppliers: List<Supplier>,
    products: List<Product>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, List<PurchaseOrderItem>, Long, Long, Long, String, String?) -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("10") }
    var unitCostText by remember {
        mutableStateOf(
            products.firstOrNull()?.purchaseCostPaise?.takeIf { it > 0L }?.let { (it / 100.0).toString() } ?: ""
        )
    }
    val draftItems = remember { mutableStateListOf<PurchaseOrderItem>() }
    var paidUpfrontText by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CREDIT.name) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Purchase Order") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (suppliers.isEmpty() || products.isEmpty()) {
                    Text(
                        "Add at least one supplier and one product first to create a purchase order.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text("Select Supplier:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.forEach { sup ->
                            FilterChip(
                                selected = selectedSupplier?.id == sup.id,
                                onClick = { selectedSupplier = sup },
                                label = { Text(sup.name) }
                            )
                        }
                    }

                    HorizontalDivider()
                    Text("Add Product Line:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        products.forEach { prod ->
                            FilterChip(
                                selected = selectedProduct?.id == prod.id,
                                onClick = {
                                    selectedProduct = prod
                                    unitCostText = if (prod.purchaseCostPaise > 0L) (prod.purchaseCostPaise / 100.0).toString() else ""
                                },
                                label = { Text(prod.name) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qty (${selectedProduct?.unit ?: "pcs"})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitCostText,
                            onValueChange = { unitCostText = it },
                            label = { Text("Unit Cost ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val prod = selectedProduct ?: return@OutlinedButton
                            val qtyMilli = StockQuantity.parseToMilli(qtyText) ?: 0L
                            val costPaise = CurrencyFormatter.parseRupeesToPaise(unitCostText) ?: 0L
                            if (qtyMilli <= 0L || costPaise <= 0L) {
                                errorMsg = "Enter valid quantity and unit cost"
                                return@OutlinedButton
                            }
                            errorMsg = null
                            draftItems.add(
                                PurchaseOrderItem(
                                    productId = prod.id,
                                    productName = prod.name,
                                    unit = prod.unit,
                                    orderedQtyMilli = qtyMilli,
                                    unitCostPaise = costPaise,
                                    lineTotalPaise = InventoryCostingEngine.computeValuePaise(qtyMilli, costPaise)
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Item to PO")
                    }

                    if (draftItems.isNotEmpty()) {
                        HorizontalDivider()
                        draftItems.forEachIndexed { idx, line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${line.productName} (${StockQuantity.format(line.orderedQtyMilli, line.unit)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(CurrencyFormatter.formatInr(line.lineTotalPaise), style = AmountSmallStyle)
                                IconButton(onClick = { draftItems.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove line", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        val grandTotal = draftItems.sumOf { it.lineTotalPaise }
                        Text("PO Total: ${CurrencyFormatter.formatInr(grandTotal)}", style = AmountMediumStyle)
                    }

                    OutlinedTextField(
                        value = paidUpfrontText,
                        onValueChange = { paidUpfrontText = it },
                        label = { Text("Paid Upfront ₹ (0 = Full Credit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(PaymentMethod.CREDIT, PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER).forEach { pm ->
                            FilterChip(
                                selected = paymentMethod == pm.name,
                                onClick = { paymentMethod = pm.name },
                                label = { Text(pm.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Order Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMsg != null) {
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && selectedSupplier != null && draftItems.isNotEmpty(),
                onClick = {
                    val sup = selectedSupplier ?: return@Button
                    val paid = CurrencyFormatter.parseRupeesToPaise(paidUpfrontText) ?: 0L
                    onSave(sup.id, sup.name, draftItems.toList(), 0L, 0L, paid, paymentMethod, notes.trim().takeIf { it.isNotEmpty() })
                }
            ) { Text("Create PO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ReceiveDeliveryDialog(
    po: PurchaseOrder,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<KhataOperationsRepository.ReceiptLineInput>) -> Unit
) {
    val acceptedMap = remember(po.id) {
        mutableStateMapOf<String, String>().apply {
            po.items.forEach { item ->
                val rem = (item.orderedQtyMilli - item.receivedQtyMilli - item.damagedQtyMilli - item.rejectedQtyMilli).coerceAtLeast(0L)
                put(item.productId, (rem / 1000.0).toBigDecimal().stripTrailingZeros().toPlainString())
            }
        }
    }
    val damagedMap = remember(po.id) { mutableStateMapOf<String, String>() }
    val rejectedMap = remember(po.id) { mutableStateMapOf<String, String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receive Delivery (${po.orderNumber})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Only Accepted quantity increases sellable inventory and recalculates Moving Weighted-Average Cost. Damaged/Rejected items are logged separately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                po.items.forEach { item ->
                    val rem = (item.orderedQtyMilli - item.receivedQtyMilli - item.damagedQtyMilli - item.rejectedQtyMilli).coerceAtLeast(0L)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${item.productName} • Pending ${StockQuantity.format(rem, item.unit)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = acceptedMap[item.productId] ?: "0",
                                onValueChange = { acceptedMap[item.productId] = it },
                                label = { Text("Accepted") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = damagedMap[item.productId] ?: "0",
                                onValueChange = { damagedMap[item.productId] = it },
                                label = { Text("Damaged") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rejectedMap[item.productId] ?: "0",
                                onValueChange = { rejectedMap[item.productId] = it },
                                label = { Text("Rejected") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val inputs = po.items.map { item ->
                        KhataOperationsRepository.ReceiptLineInput(
                            productId = item.productId,
                            acceptedQtyMilli = StockQuantity.parseToMilli(acceptedMap[item.productId] ?: "0") ?: 0L,
                            damagedQtyMilli = StockQuantity.parseToMilli(damagedMap[item.productId] ?: "0") ?: 0L,
                            rejectedQtyMilli = StockQuantity.parseToMilli(rejectedMap[item.productId] ?: "0") ?: 0L
                        )
                    }.filter { it.acceptedQtyMilli > 0L || it.damagedQtyMilli > 0L || it.rejectedQtyMilli > 0L }
                    if (inputs.isNotEmpty()) onConfirm(inputs)
                }
            ) { Text("Record Receipt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PaySupplierDialog(
    po: PurchaseOrder,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit
) {
    var amountText by remember { mutableStateOf((po.payablePaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()) }
    var method by remember { mutableStateOf(PaymentMethod.UPI.name) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay ${po.supplierName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Payable on ${po.orderNumber}: ${CurrencyFormatter.formatInr(po.payablePaise)}", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; err = null },
                    label = { Text("Payment Amount (₹) *") },
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER).forEach { pm ->
                        FilterChip(
                            selected = method == pm.name,
                            onClick = { method = pm.name },
                            label = { Text(pm.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        err = "Enter a valid positive amount"
                        return@Button
                    }
                    onConfirm(paise, method)
                }
            ) { Text("Confirm Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// =================================================================================================
// EXPENSES & BILLS
// =================================================================================================

private val DefaultExpenseCategories = listOf(
    "Rent", "Electricity", "Transport", "Staff", "Packaging", "Maintenance", "Miscellaneous"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    state: BusinessWorkspaceState,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onAddExpense: (
        amountPaise: Long, category: String, paymentMethod: String,
        paidStatus: String, description: String, notes: String?
    ) -> Unit,
    onMarkPaid: (String) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val khataColors = LocalKhataColors.current
    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Expense?>(null) }

    val filtered = remember(state.expenses, filterMode) {
        when (filterMode) {
            "PAID" -> state.expenses.filter { it.paidStatus.equals("PAID", ignoreCase = true) }
            "UNPAID_BILL" -> state.expenses.filter { it.paidStatus.equals("UNPAID_BILL", ignoreCase = true) }
            else -> state.expenses
        }
    }
    val paidTotal = state.expenses.filter { it.paidStatus.equals("PAID", ignoreCase = true) }.sumOf { it.amountPaise }
    val unpaidTotal = state.expenses.filter { it.paidStatus.equals("UNPAID_BILL", ignoreCase = true) }.sumOf { it.amountPaise }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Expenses & Bills") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("expenses_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("expenses_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Expense")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KhataSurfaceCard(modifier = Modifier.weight(1f)) {
                        Column {
                            Text("Paid Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(CurrencyFormatter.formatInr(paidTotal), style = AmountMediumStyle, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    KhataSurfaceCard(modifier = Modifier.weight(1f)) {
                        Column {
                            Text("Unpaid Bills", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyFormatter.formatInr(unpaidTotal),
                                style = AmountMediumStyle,
                                color = if (unpaidTotal > 0L) khataColors.receivable else khataColors.collected
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All (${state.expenses.size})", "PAID" to "Paid", "UNPAID_BILL" to "Unpaid Bills").forEach { (key, label) ->
                        FilterChip(
                            selected = filterMode == key,
                            onClick = { filterMode = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "No expenses recorded",
                        description = "Track rent, electricity, transport, staff wages, and unpaid bills for accurate net profit reporting.",
                        actionLabel = "Add Expense",
                        onActionClick = { showAddDialog = true }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { exp ->
                    val isUnpaid = exp.paidStatus.equals("UNPAID_BILL", ignoreCase = true)
                    KhataSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.description.ifBlank { exp.category }, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${exp.category} • ${CurrencyFormatter.formatDate(exp.expenseDateEpochMs)} • ${PaymentMethod.safeParse(exp.paymentMethod).label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(CurrencyFormatter.formatInr(exp.amountPaise), style = AmountSmallStyle)
                                    StatusChip(
                                        label = if (isUnpaid) "Unpaid Bill" else "Paid",
                                        textColor = if (isUnpaid) khataColors.receivable else khataColors.collected,
                                        containerColor = if (isUnpaid) khataColors.receivableContainer else khataColors.collectedContainer
                                    )
                                }
                            }
                            if (!exp.notes.isNullOrBlank()) {
                                Text(exp.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isUnpaid) {
                                    OutlinedButton(onClick = { onMarkPaid(exp.id) }) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Paid")
                                    }
                                }
                                TextButton(onClick = { deleteTarget = exp }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        AddExpenseDialog(
            isSubmitting = isSubmitting,
            onDismiss = { showAddDialog = false },
            onSave = { amount, cat, method, status, desc, notes ->
                onAddExpense(amount, cat, method, status, desc, notes)
                showAddDialog = false
            }
        )
    }

    deleteTarget?.let { exp ->
        ConfirmActionDialog(
            title = "Delete Expense?",
            message = "Remove '${exp.description.ifBlank { exp.category }}' (${CurrencyFormatter.formatInr(exp.amountPaise)}) from expense records?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteExpense(exp.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun AddExpenseDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, String, String, String, String, String?) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(DefaultExpenseCategories.first()) }
    var customCategory by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH.name) }
    var isPaid by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Expense / Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; err = null },
                    label = { Text("Amount (₹) *") },
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DefaultExpenseCategories.forEach { cat ->
                        FilterChip(
                            selected = category == cat && customCategory.isBlank(),
                            onClick = { category = cat; customCategory = "" },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customCategory,
                    onValueChange = { customCategory = it },
                    label = { Text("Or Custom Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description *") },
                    placeholder = { Text("e.g., Shop rent for May") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isPaid) "Status: Paid" else "Status: Unpaid Bill", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPaid, onCheckedChange = { isPaid = it })
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.OTHER).forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm.name,
                            onClick = { paymentMethod = pm.name },
                            label = { Text(pm.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        err = "Enter a valid positive amount"
                        return@Button
                    }
                    val finalCat = customCategory.trim().ifBlank { category }
                    val finalDesc = description.trim().ifBlank { finalCat }
                    onSave(
                        paise,
                        finalCat,
                        paymentMethod,
                        if (isPaid) "PAID" else "UNPAID_BILL",
                        finalDesc,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                }
            ) { Text("Save Expense") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
