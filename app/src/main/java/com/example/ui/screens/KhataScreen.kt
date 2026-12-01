package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.Business
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.CustomerFormValidator
import com.example.domain.CustomerPresets
import com.example.domain.CustomerTransaction
import com.example.domain.ItemAllocationStatus
import com.example.domain.LedgerCalculator
import com.example.domain.LedgerTxType
import com.example.domain.MessageTemplate
import com.example.domain.PaymentAllocationItem
import com.example.domain.PaymentMethod
import com.example.domain.Product
import com.example.domain.ReminderStatus
import com.example.domain.StockQuantity
import com.example.domain.SupportedLanguage
import com.example.domain.UdhaarCycleEngine
import com.example.domain.UdhaarLineItem
import com.example.domain.WhatsAppEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HeroGradientCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountHeroStyle
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.StatementAndReportExporter
import com.example.util.StatementExportFormat
import com.example.util.StatementScope

private enum class KhataFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    OVERDUE("Overdue"),
    PARTIAL("Partial"),
    SETTLED("Settled"),
    ADVANCE("Advances")
}

private enum class KhataSort(val label: String) {
    HIGHEST_DUE("Highest Due"),
    LATEST_ACTIVITY("Latest Activity"),
    OLDEST_UNPAID("Oldest Unpaid"),
    NAME_AZ("Name A-Z")
}

@Composable
fun KhataScreen(
    state: BusinessWorkspaceState,
    openAddDialogInitially: Boolean = false,
    onSelectCustomer: (String) -> Unit,
    onAddCustomer: (
        fullName: String,
        mobile: String?,
        whatsapp: String?,
        address: String?,
        email: String?,
        openingBalancePaise: Long,
        creditLimitPaise: Long?,
        category: String?,
        tags: List<String>,
        notes: String?,
        udhaarFrequency: String?,
        repaymentFrequency: String?,
        expectedPaymentDateEpochMs: Long?
    ) -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(KhataFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(KhataSort.HIGHEST_DUE) }
    var categoryFilter by rememberSaveable { mutableStateOf("All") }
    var showAddCustomer by remember { mutableStateOf(openAddDialogInitially) }
    val khataColors = LocalKhataColors.current
    val nowMs = System.currentTimeMillis()

    val availableCategories = remember(state.activeCustomers) {
        listOf("All") + state.activeCustomers.mapNotNull { it.category?.takeIf { c -> c.isNotBlank() } }.distinct().sorted()
    }

    val filteredCustomers = remember(state.activeCustomers, search, filter, sortMode, categoryFilter) {
        state.activeCustomers
            .filter { c ->
                val matchesQuery = search.isBlank() ||
                    c.fullName.contains(search, ignoreCase = true) ||
                    (c.mobile?.contains(search, ignoreCase = true) == true) ||
                    (c.whatsappNumber?.contains(search, ignoreCase = true) == true) ||
                    (c.address?.contains(search, ignoreCase = true) == true) ||
                    (c.category?.contains(search, ignoreCase = true) == true)
                val matchesCategory = categoryFilter == "All" || c.category.equals(categoryFilter, ignoreCase = true)
                val matchesFilter = when (filter) {
                    KhataFilter.ALL -> true
                    KhataFilter.PENDING -> c.currentBalancePaise > 0L
                    KhataFilter.OVERDUE -> c.currentBalancePaise > 0L && (c.dueDateEpochMs != null && c.dueDateEpochMs < nowMs)
                    KhataFilter.PARTIAL -> c.currentBalancePaise > 0L && c.totalPaidPaise > 0L
                    KhataFilter.SETTLED -> c.currentBalancePaise == 0L
                    KhataFilter.ADVANCE -> c.currentBalancePaise < 0L
                }
                matchesQuery && matchesCategory && matchesFilter
            }
            .let { list ->
                when (sortMode) {
                    KhataSort.HIGHEST_DUE -> list.sortedByDescending { it.currentBalancePaise }
                    KhataSort.LATEST_ACTIVITY -> list.sortedByDescending { it.lastTransactionEpochMs ?: 0L }
                    KhataSort.OLDEST_UNPAID -> list.sortedWith(
                        compareByDescending<Customer> { it.currentBalancePaise > 0L }
                            .thenBy { it.lastTransactionEpochMs ?: Long.MAX_VALUE }
                    )
                    KhataSort.NAME_AZ -> list.sortedBy { it.fullName.lowercase() }
                }
            }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddCustomer = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("khata_add_customer_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Customer")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text("Udhaar Khata", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${state.activeCustomers.size} customers • Instant Udhaar & payment tracking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KhataSurfaceCard(
                        modifier = Modifier.weight(1f),
                        containerColor = khataColors.receivableContainer
                    ) {
                        Column {
                            Text("To Collect (Udhaar)", style = MaterialTheme.typography.labelSmall, color = khataColors.receivable)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                CurrencyFormatter.formatInr(state.totalReceivablesPaise),
                                style = AmountMediumStyle,
                                color = khataColors.receivable
                            )
                        }
                    }
                    KhataSurfaceCard(
                        modifier = Modifier.weight(1f),
                        containerColor = khataColors.collectedContainer
                    ) {
                        Column {
                            Text("Total Paid", style = MaterialTheme.typography.labelSmall, color = khataColors.collected)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                CurrencyFormatter.formatInr(state.totalUdhaarPaidPaise),
                                style = AmountMediumStyle,
                                color = khataColors.collected
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search name, phone, address...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("khata_search_input")
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KhataFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KhataSort.entries.forEach { s ->
                            FilterChip(
                                selected = sortMode == s,
                                onClick = { sortMode = s },
                                label = { Text("Sort: ${s.label}") }
                            )
                        }
                        if (availableCategories.size > 1) {
                            availableCategories.forEach { cat ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = cat },
                                    label = { Text(if (cat == "All") "All Categories" else cat) }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = if (state.activeCustomers.isEmpty()) "No Khata Customers Yet" else "No Matching Customers",
                        description = "Add a customer with just their name and phone or address to start tracking Udhaar and payments.",
                        actionLabel = "Add Customer",
                        onActionClick = { showAddCustomer = true }
                    )
                }
            } else {
                items(filteredCustomers, key = { it.id }) { customer ->
                    CustomerRowCard(
                        customer = customer,
                        onClick = { onSelectCustomer(customer.id) }
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddCustomer) {
        CustomerFormDialog(
            title = "Add Customer",
            existingCustomer = null,
            defaultCreditLimitPaise = state.activeBusiness?.defaultCreditLimitPaise,
            onDismiss = { showAddCustomer = false },
            onSave = { name, mob, wa, addr, openBal, limit, cat, notes, udhFreq, repFreq, expDateMs ->
                showAddCustomer = false
                onAddCustomer(name, mob, wa, addr, null, openBal, limit, cat, emptyList(), notes, udhFreq, repFreq, expDateMs)
            }
        )
    }
}

@Composable
private fun CustomerRowCard(
    customer: Customer,
    onClick: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val (balColor, balBg, statusLabel) = when {
        customer.currentBalancePaise > 0L -> Triple(khataColors.receivable, khataColors.receivableContainer, "Due")
        customer.currentBalancePaise < 0L -> Triple(khataColors.advance, khataColors.advanceContainer, "Advance")
        else -> Triple(khataColors.collected, khataColors.collectedContainer, "Settled")
    }
    KhataSurfaceCard(
        onClick = onClick,
        modifier = Modifier.testTag("customer_card_${customer.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(balBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = customer.fullName.take(2).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = balColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = customer.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        customer.mobile ?: customer.whatsappNumber ?: customer.address,
                        customer.category,
                        customer.repaymentFrequency?.takeIf { it != "Not specified" }
                    ).joinToString(" • ").ifBlank { "Tap to open profile" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = CurrencyFormatter.formatInr(kotlin.math.abs(customer.currentBalancePaise)),
                    style = AmountMediumStyle,
                    color = balColor
                )
                StatusChip(label = statusLabel, textColor = balColor, containerColor = balBg)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailScreen(
    business: Business,
    customer: Customer,
    transactions: List<CustomerTransaction>,
    products: List<Product>,
    templates: List<MessageTemplate>,
    isSubmitting: Boolean = false,
    onBack: () -> Unit,
    onUpdateCustomer: (Map<String, Any?>) -> Unit,
    onRecordTx: (
        type: LedgerTxType,
        amountPaise: Long,
        description: String?,
        paymentMethod: String?,
        reference: String?
    ) -> Unit,
    onRecordMultiItemUdhaar: (
        items: List<UdhaarLineItem>,
        cycleNumber: Int,
        description: String?,
        txDateEpochMs: Long
    ) -> Unit,
    onRecordAllocatedPayment: (
        amountPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        description: String?,
        cycleNumber: Int,
        allocations: List<PaymentAllocationItem>,
        allocationMode: String,
        advanceCreatedPaise: Long,
        closesCycle: Boolean,
        receiptUri: String?
    ) -> Unit,
    onReverseTx: (CustomerTransaction, String) -> Unit,
    onToggleOptOut: (Boolean) -> Unit,
    onLogWhatsAppReminder: (templateKey: String, message: String, status: ReminderStatus) -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showMultiUdhaarDialog by remember { mutableStateOf(false) }
    var showAllocatedPaymentDialog by remember { mutableStateOf(false) }
    var prefillFullSettlement by remember { mutableStateOf(false) }
    var showTxDialogType by remember { mutableStateOf<LedgerTxType?>(null) }
    var txToReverse by remember { mutableStateOf<CustomerTransaction?>(null) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var showEditCustomer by remember { mutableStateOf(false) }
    var exportStatementScope by remember { mutableStateOf<StatementScope?>(null) }
    var lastPaymentReceiptSummary by remember { mutableStateOf<String?>(null) }
    var quickNoteInput by remember(customer.notes) { mutableStateOf(customer.notes ?: "") }
    var expandedCycles by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val tabs = listOf("Overview", "Ledger", "Payments", "History", "Notes")

    val cycleReport: UdhaarCycleEngine.CustomerCycleReport = remember(customer, transactions) {
        UdhaarCycleEngine.computeCustomerCycles(customer, transactions)
    }
    val itemStatusByTxId = remember(cycleReport) {
        cycleReport.cycles.flatMap { it.obligations }.groupBy { it.txId }
    }
    val runningList = remember(customer.openingBalancePaise, transactions) {
        LedgerCalculator.computeRunningBalances(customer.openingBalancePaise, transactions).reversed()
    }
    val paymentsOnly = remember(runningList) {
        runningList.filter { (tx, _) ->
            LedgerTxType.safeParse(tx.type) in listOf(
                LedgerTxType.PAYMENT_RECEIVED,
                LedgerTxType.PARTIAL_PAYMENT,
                LedgerTxType.FULL_SETTLEMENT,
                LedgerTxType.CUSTOMER_ADVANCE
            )
        }
    }
    val reconciledBalance = remember(customer.openingBalancePaise, transactions) {
        LedgerCalculator.reconcileBalance(customer.openingBalancePaise, transactions)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(customer.fullName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                customer.mobile,
                                customer.category,
                                "Cycle ${cycleReport.currentCycle.cycleNumber}"
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("customer_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditCustomer = true }, modifier = Modifier.testTag("edit_customer_btn")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Customer")
                    }
                    IconButton(
                        onClick = { exportStatementScope = StatementScope.CurrentOpenCycle },
                        modifier = Modifier.testTag("customer_export_statement_btn")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export Statement")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Balance Hero Summary Card
            item {
                HeroGradientCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    cycleReport.totalOutstandingPaise > 0L -> "Current Cycle Outstanding"
                                    cycleReport.customerAdvancePaise > 0L -> "Customer Advance Credit"
                                    else -> "Account Settled"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            StatusChip(
                                label = "Cycle ${cycleReport.currentCycle.cycleNumber}",
                                textColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.2f)
                            )
                        }
                        Text(
                            text = CurrencyFormatter.formatInr(
                                if (cycleReport.totalOutstandingPaise > 0L) cycleReport.totalOutstandingPaise
                                else cycleReport.customerAdvancePaise
                            ),
                            style = AmountHeroStyle,
                            color = Color.White
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Lifetime Udhaar", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(CurrencyFormatter.formatInr(cycleReport.lifetimeUdhaarPaise), style = AmountSmallStyle, color = Color.White)
                            }
                            Column {
                                Text("Lifetime Paid", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(CurrencyFormatter.formatInr(cycleReport.lifetimePaidPaise), style = AmountSmallStyle, color = Color(0xFFA7F3D0))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Settled Cycles", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text("${cycleReport.settledCycles.size}", style = AmountSmallStyle, color = Color.White)
                            }
                        }
                        if (cycleReport.customerAdvancePaise > 0L && cycleReport.totalOutstandingPaise > 0L) {
                            Text(
                                "Available Advance: ${CurrencyFormatter.formatInr(cycleReport.customerAdvancePaise)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0)
                            )
                        }
                    }
                }
            }

            // Primary Action Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showMultiUdhaarDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = khataColors.receivable),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("add_udhaar_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Udhaar")
                        }
                        Button(
                            onClick = {
                                prefillFullSettlement = false
                                showAllocatedPaymentDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = khataColors.collected),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("receive_payment_button")
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Receive Pay")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cycleReport.totalOutstandingPaise > 0L) {
                            OutlinedButton(onClick = {
                                prefillFullSettlement = true
                                showAllocatedPaymentDialog = true
                            }) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Full Settle")
                            }
                        }
                        OutlinedButton(
                            onClick = { showWhatsAppDialog = true },
                            enabled = !customer.whatsappOptOut,
                            modifier = Modifier.testTag("customer_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, tint = khataColors.whatsapp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (customer.whatsappOptOut) "WA Opted Out" else "WhatsApp")
                        }
                        OutlinedButton(onClick = { exportStatementScope = StatementScope.CurrentOpenCycle }) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Statement")
                        }
                        OutlinedButton(onClick = { showTxDialogType = LedgerTxType.CREDIT_ADJUSTMENT }) {
                            Text("Adjustment")
                        }
                    }
                }
            }

            // 5 Profile Tabs: Overview, Ledger, Payments, History, Notes
            item {
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title) },
                            modifier = Modifier.testTag("customer_tab_${title.lowercase()}")
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> { // OVERVIEW
                    item {
                        val active = cycleReport.currentCycle
                        val hasOpenCycle = !active.isSettled && (active.obligations.isNotEmpty() || active.outstandingPaise > 0L)
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Current Cycle Overview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (hasOpenCycle) {
                                    ProfileInfoLine("Active Cycle", "Cycle ${active.cycleNumber}")
                                    ProfileInfoLine("Started On", active.openedAtEpochMs?.let { CurrencyFormatter.formatDate(it) } ?: "Today")
                                    ProfileInfoLine("Days Open", "${active.daysOpen} day(s)")
                                    ProfileInfoLine("Cycle Udhaar", CurrencyFormatter.formatInr(active.totalUdhaarPaise))
                                    ProfileInfoLine("Cycle Paid", CurrencyFormatter.formatInr(active.totalPaidPaise))
                                    ProfileInfoLine("Cycle Remaining Due", CurrencyFormatter.formatInr(active.outstandingPaise))
                                } else {
                                    Text(
                                        "All cycles are settled (₹0 due). Adding new Udhaar will automatically open Cycle ${cycleReport.nextCycleNumberForNewUdhaar}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = khataColors.collected
                                    )
                                }
                            }
                        }
                    }
                    item {
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Contact & Profile Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                ProfileInfoLine("Mobile", customer.mobile ?: "Not provided")
                                ProfileInfoLine("WhatsApp", customer.whatsappNumber ?: "Not provided")
                                ProfileInfoLine("Address", customer.address ?: "Not provided")
                                ProfileInfoLine("Category", customer.category ?: "Regular")
                                ProfileInfoLine("Preferred Language", SupportedLanguage.fromCode(customer.preferredLanguage ?: business.defaultLanguage).nativeLabel)
                                ProfileInfoLine("Preferred Method", PaymentMethod.safeParse(customer.preferredPaymentMethod ?: business.defaultPaymentMethod).label)
                                ProfileInfoLine("Credit Limit", customer.creditLimitPaise?.let { CurrencyFormatter.formatInr(it) } ?: "Not set")
                                ProfileInfoLine("Last Transaction", customer.lastTransactionEpochMs?.let { CurrencyFormatter.formatDateTime(it) } ?: "No transactions yet")
                            }
                        }
                    }
                    item {
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Udhaar Behaviour & Reminders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                ProfileInfoLine("Udhaar Frequency", customer.udhaarFrequency ?: "Not specified")
                                ProfileInfoLine("Repayment Frequency", customer.repaymentFrequency ?: "Not specified")
                                ProfileInfoLine(
                                    "Expected Payment Date",
                                    customer.expectedPaymentDateEpochMs?.let { CurrencyFormatter.formatDate(it) } ?: "Not set"
                                )
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("WhatsApp reminders opt-out", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = customer.whatsappOptOut, onCheckedChange = onToggleOptOut)
                                }
                            }
                        }
                    }
                }

                1 -> { // LEDGER (Itemized with Paid / Partial / Unpaid Badges)
                    if (runningList.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.History,
                                title = "No Ledger Entries Yet",
                                description = "Add multi-item Udhaar or record a payment above. Every item shows Paid / Partial / Unpaid status."
                            )
                        }
                    } else {
                        items(runningList, key = { it.first.id }) { (tx, runningBal) ->
                            LedgerEntryCard(
                                tx = tx,
                                runningBal = runningBal,
                                itemObligations = itemStatusByTxId[tx.id].orEmpty(),
                                onReverse = { txToReverse = tx }
                            )
                        }
                    }
                }

                2 -> { // PAYMENTS (With Allocation Breakdown)
                    if (paymentsOnly.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Payments,
                                title = "No Payments Recorded Yet",
                                description = "Payments show FIFO or manual item allocation breakdown and receipt details.",
                                actionLabel = "Receive Payment",
                                onActionClick = {
                                    prefillFullSettlement = false
                                    showAllocatedPaymentDialog = true
                                }
                            )
                        }
                    } else {
                        items(paymentsOnly, key = { "pay_${it.first.id}" }) { (tx, runningBal) ->
                            LedgerEntryCard(
                                tx = tx,
                                runningBal = runningBal,
                                itemObligations = emptyList(),
                                onReverse = { txToReverse = tx }
                            )
                        }
                    }
                }

                3 -> { // HISTORY (Udhaar Settlement Cycles Accordion + Export per Cycle)
                    item {
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Udhaar Settlement Cycles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = { exportStatementScope = StatementScope.CompleteLifetime }) {
                                        Text("Export Lifetime")
                                    }
                                }
                                Text(
                                    "${cycleReport.cycles.size} cycle(s) • ${cycleReport.settledCycles.size} settled • Reconciled Bal: ${CurrencyFormatter.formatInr(reconciledBalance)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (cycleReport.cycles.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.History,
                                title = "No Udhaar Cycles Yet",
                                description = "When Udhaar is added and settled to ₹0, each cycle is preserved neatly here."
                            )
                        }
                    } else {
                        items(cycleReport.cycles.reversed(), key = { "cycle_${it.cycleNumber}" }) { cyc ->
                            val isExpanded = expandedCycles.contains(cyc.cycleNumber)
                            KhataSurfaceCard(
                                onClick = {
                                    expandedCycles = if (isExpanded) expandedCycles - cyc.cycleNumber else expandedCycles + cyc.cycleNumber
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Cycle ${cyc.cycleNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            StatusChip(
                                                label = if (cyc.isSettled) "Settled" else "Active",
                                                textColor = if (cyc.isSettled) khataColors.collected else khataColors.warning,
                                                containerColor = if (cyc.isSettled) khataColors.collectedContainer else khataColors.warningContainer
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = "Toggle Cycle"
                                        )
                                    }
                                    Text(
                                        buildString {
                                            append("Started ${cyc.openedAtEpochMs?.let { CurrencyFormatter.formatDate(it) } ?: "—"}")
                                            cyc.settledAtEpochMs?.let { append(" • Settled ${CurrencyFormatter.formatDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Udhaar: ${CurrencyFormatter.formatInr(cyc.totalUdhaarPaise)}", style = MaterialTheme.typography.bodySmall)
                                        Text("Paid: ${CurrencyFormatter.formatInr(cyc.totalPaidPaise)}", style = MaterialTheme.typography.bodySmall, color = khataColors.collected)
                                        Text("Due: ${CurrencyFormatter.formatInr(cyc.outstandingPaise)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider()
                                        cyc.obligations.forEach { ob ->
                                            val (fg, bg) = when (ob.status) {
                                                ItemAllocationStatus.PAID -> khataColors.collected to khataColors.collectedContainer
                                                ItemAllocationStatus.PARTIALLY_PAID -> khataColors.warning to khataColors.warningContainer
                                                ItemAllocationStatus.UNPAID -> khataColors.receivable to khataColors.receivableContainer
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(ob.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        "${CurrencyFormatter.formatDate(ob.dateEpochMs)} • Paid ${CurrencyFormatter.formatInr(ob.paidPaise)} / ${CurrencyFormatter.formatInr(ob.originalPaise)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                StatusChip(label = ob.status.label, textColor = fg, containerColor = bg)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { exportStatementScope = StatementScope.HistoricalCycle(cyc.cycleNumber) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Export Cycle ${cyc.cycleNumber} Statement")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> { // NOTES & CUSTOMER PREFERENCES
                    item {
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Reminder Language Preference", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val activeLang = customer.preferredLanguage ?: business.defaultLanguage
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SupportedLanguage.entries.forEach { lang ->
                                        FilterChip(
                                            selected = activeLang == lang.code,
                                            onClick = { onUpdateCustomer(mapOf("preferredLanguage" to lang.code)) },
                                            label = { Text(lang.nativeLabel) }
                                        )
                                    }
                                }
                                HorizontalDivider()
                                Text("Preferred Payment Method", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val activeMethod = customer.preferredPaymentMethod ?: business.defaultPaymentMethod
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CARD, PaymentMethod.CHEQUE).forEach { pm ->
                                        FilterChip(
                                            selected = activeMethod == pm.name,
                                            onClick = { onUpdateCustomer(mapOf("preferredPaymentMethod" to pm.name)) },
                                            label = { Text(pm.label) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Customer Notes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(
                                    value = quickNoteInput,
                                    onValueChange = { quickNoteInput = it },
                                    label = { Text("Notes about ${customer.fullName}") },
                                    placeholder = { Text("e.g., Pays every Saturday after market, prefers UPI...") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onUpdateCustomer(mapOf("notes" to quickNoteInput.trim().take(500)))
                                    },
                                    modifier = Modifier.align(Alignment.End)
                                ) { Text("Save Notes") }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // MULTI-ITEM ADD UDHAAR DIALOG
    if (showMultiUdhaarDialog) {
        val targetCycle = cycleReport.nextCycleNumberForNewUdhaar
        AddMultiItemUdhaarDialog(
            customer = customer,
            cycleNumber = targetCycle,
            products = products,
            recentCustomerTransactions = transactions,
            isSubmitting = isSubmitting,
            onDismiss = { showMultiUdhaarDialog = false },
            onSubmit = { items, desc, txDateMs ->
                showMultiUdhaarDialog = false
                onRecordMultiItemUdhaar(items, targetCycle, desc, txDateMs)
            }
        )
    }

    // RECEIVE ALLOCATED PAYMENT DIALOG (FIFO + MANUAL)
    if (showAllocatedPaymentDialog) {
        val payCycle = cycleReport.currentCycle.cycleNumber
        ReceiveAllocatedPaymentDialog(
            business = business,
            customer = customer,
            cycleReport = cycleReport,
            prefillFullSettlement = prefillFullSettlement,
            isSubmitting = isSubmitting,
            onDismiss = { showAllocatedPaymentDialog = false },
            onSubmit = { amount, method, customMethod, ref, desc, allocs, allocMode, adv, closes, recUri ->
                showAllocatedPaymentDialog = false
                onRecordAllocatedPayment(amount, method, customMethod, ref, desc, payCycle, allocs, allocMode, adv, closes, recUri)
                val remaining = (cycleReport.totalOutstandingPaise - allocs.sumOf { it.allocatedPaise }).coerceAtLeast(0L)
                lastPaymentReceiptSummary = buildString {
                    appendLine("Payment Receipt — ${business.businessName}")
                    appendLine("Customer: ${customer.fullName}")
                    appendLine("Paid: ${CurrencyFormatter.formatInr(amount)} via ${customMethod ?: method}")
                    if (!ref.isNullOrBlank()) appendLine("Ref: $ref")
                    if (allocs.isNotEmpty()) {
                        appendLine("Allocated ($allocMode):")
                        allocs.forEach { appendLine("• ${it.targetLabel}: ${CurrencyFormatter.formatInr(it.allocatedPaise)}") }
                    }
                    appendLine("Remaining Due: ${CurrencyFormatter.formatInr(remaining)}")
                    if (closes) appendLine("Status: Udhaar Cycle Settled!")
                }
            }
        )
    }

    // POST-SAVE PAYMENT RECEIPT DIALOG
    lastPaymentReceiptSummary?.let { receiptText ->
        AlertDialog(
            onDismissRequest = { lastPaymentReceiptSummary = null },
            title = { Text("Payment Saved • Receipt", fontWeight = FontWeight.Bold) },
            text = {
                Text(receiptText, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = {
                Button(onClick = {
                    val waUrl = WhatsAppEngine.buildClickToChatUrl(
                        customer.whatsappNumber ?: customer.mobile,
                        receiptText,
                        business.defaultCountryCode
                    )
                    if (waUrl != null) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl))) }
                    } else {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, receiptText)
                        }
                        context.startActivity(Intent.createChooser(send, "Share Payment Receipt"))
                    }
                    lastPaymentReceiptSummary = null
                }) { Text("Share Receipt") }
            },
            dismissButton = {
                TextButton(onClick = { lastPaymentReceiptSummary = null }) { Text("Done") }
            }
        )
    }

    // EXPORT CUSTOMER STATEMENT DIALOG
    exportStatementScope?.let { scope ->
        CustomerStatementExportDialog(
            business = business,
            customer = customer,
            transactions = transactions,
            cycleReport = cycleReport,
            initialScope = scope,
            onDismiss = { exportStatementScope = null }
        )
    }

    if (showEditCustomer) {
        CustomerFormDialog(
            title = "Edit Customer",
            existingCustomer = customer,
            defaultCreditLimitPaise = business.defaultCreditLimitPaise,
            onDismiss = { showEditCustomer = false },
            onSave = { name, mob, wa, addr, _, limit, cat, notes, udhFreq, repFreq, expDateMs ->
                showEditCustomer = false
                onUpdateCustomer(
                    mapOf(
                        "fullName" to name,
                        "mobile" to mob,
                        "whatsappNumber" to wa,
                        "address" to addr,
                        "creditLimitPaise" to limit,
                        "category" to cat,
                        "notes" to notes,
                        "udhaarFrequency" to udhFreq,
                        "repaymentFrequency" to repFreq,
                        "expectedPaymentDateEpochMs" to expDateMs,
                        "dueDateEpochMs" to expDateMs
                    )
                )
            }
        )
    }

    showTxDialogType?.let { initialType ->
        RecordCustomerTxDialog(
            initialType = initialType,
            customer = customer,
            onDismiss = { showTxDialogType = null },
            onSubmit = { type, amountPaise, desc, method, ref ->
                showTxDialogType = null
                onRecordTx(type, amountPaise, desc, method, ref)
            }
        )
    }

    txToReverse?.let { original ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { txToReverse = null },
            title = { Text("Create Auditable Reversal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Historical ledger entries are never deleted. This posts a reversal entry for ${CurrencyFormatter.formatInr(original.amountPaise)}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason for correction") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = original
                    txToReverse = null
                    onReverseTx(target, reason)
                }) { Text("Post Reversal") }
            },
            dismissButton = { TextButton(onClick = { txToReverse = null }) { Text("Cancel") } }
        )
    }

    if (showWhatsAppDialog) {
        WhatsAppPreviewDialog(
            business = business,
            customer = customer,
            transactions = transactions,
            cycleReport = cycleReport,
            templates = templates,
            onDismiss = { showWhatsAppDialog = false },
            onOpenedWhatsApp = { key, msg ->
                onLogWhatsAppReminder(key, msg, ReminderStatus.OPENED_BY_MERCHANT)
            },
            onSaveDraft = { key, msg ->
                onLogWhatsAppReminder(key, msg, ReminderStatus.READY_TO_OPEN)
            }
        )
    }
}

@Composable
private fun ProfileInfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LedgerEntryCard(
    tx: CustomerTransaction,
    runningBal: Long,
    itemObligations: List<UdhaarCycleEngine.TrackedObligation>,
    onReverse: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val type = LedgerTxType.safeParse(tx.type)
    val isDebit = tx.signedDeltaPaise > 0L
    KhataSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(type.label, style = MaterialTheme.typography.titleSmall)
                        StatusChip(
                            label = "C${tx.cycleNumber}",
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        tx.displayPaymentMethod.takeUnless { it == "—" }?.let { pm ->
                            StatusChip(
                                label = pm,
                                textColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        }
                    }
                    Text(
                        CurrencyFormatter.formatDateTime(tx.transactionDateEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!tx.description.isNullOrBlank()) {
                        Text(tx.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CurrencyFormatter.formatInr(tx.signedDeltaPaise, showSign = true),
                        style = AmountMediumStyle,
                        color = if (isDebit) khataColors.receivable else khataColors.collected
                    )
                    if (type != LedgerTxType.REVERSAL) {
                        TextButton(
                            onClick = onReverse,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Reverse", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Reverse", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Multi-item Udhaar line items + Paid / Partial / Unpaid badge
            if (tx.items.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                tx.items.forEach { li ->
                    val ob = itemObligations.firstOrNull { it.lineId == li.lineId }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "• ${li.name} (${StockQuantity.formatQty(li.qtyMilli)} ${li.unit} × ${CurrencyFormatter.formatInr(li.unitPricePaise)})",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = CurrencyFormatter.formatInr(li.lineTotalPaise),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (ob != null) {
                            Spacer(Modifier.width(6.dp))
                            val (fg, bg) = when (ob.status) {
                                ItemAllocationStatus.PAID -> khataColors.collected to khataColors.collectedContainer
                                ItemAllocationStatus.PARTIALLY_PAID -> khataColors.warning to khataColors.warningContainer
                                ItemAllocationStatus.UNPAID -> khataColors.receivable to khataColors.receivableContainer
                            }
                            StatusChip(label = ob.status.label, textColor = fg, containerColor = bg)
                        }
                    }
                }
            }

            // Payment allocations breakdown
            if (tx.allocations.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    "Allocated (${tx.allocationMode}):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = khataColors.collected
                )
                tx.allocations.forEach { al ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("→ ${al.targetLabel}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        Text(CurrencyFormatter.formatInr(al.allocatedPaise), style = MaterialTheme.typography.labelSmall, color = khataColors.collected)
                    }
                }
            }

            Text(
                "Running Bal: ${CurrencyFormatter.formatInr(runningBal)}",
                style = AmountSmallStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerFormDialog(
    title: String,
    existingCustomer: Customer?,
    defaultCreditLimitPaise: Long?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        mobile: String?,
        whatsapp: String?,
        address: String?,
        openingBalPaise: Long,
        creditLimitPaise: Long?,
        category: String?,
        notes: String?,
        udhaarFreq: String?,
        repaymentFreq: String?,
        expectedPaymentDateMs: Long?
    ) -> Unit
) {
    var name by remember { mutableStateOf(existingCustomer?.fullName ?: "") }
    var mobile by remember { mutableStateOf(existingCustomer?.mobile ?: "") }
    var sameAsMobile by remember {
        mutableStateOf(
            existingCustomer == null ||
                (!existingCustomer.mobile.isNullOrBlank() && existingCustomer.mobile == existingCustomer.whatsappNumber)
        )
    }
    var whatsapp by remember { mutableStateOf(existingCustomer?.whatsappNumber ?: "") }
    var address by remember { mutableStateOf(existingCustomer?.address ?: "") }
    var openingStr by remember { mutableStateOf("") }

    var showAdditional by remember { mutableStateOf(existingCustomer != null) }
    var limitStr by remember {
        mutableStateOf(
            (existingCustomer?.creditLimitPaise ?: defaultCreditLimitPaise)?.let { (it / 100).toString() } ?: ""
        )
    }
    var category by remember { mutableStateOf(existingCustomer?.category ?: "Regular") }
    var customCategory by remember { mutableStateOf("") }
    var udhaarFreq by remember { mutableStateOf(existingCustomer?.udhaarFrequency ?: "Regularly") }
    var customUdhaarFreq by remember { mutableStateOf("") }
    var repaymentFreq by remember { mutableStateOf(existingCustomer?.repaymentFrequency ?: "Not specified") }
    var customRepaymentFreq by remember { mutableStateOf("") }
    var expectedPayDateMs by remember { mutableStateOf(existingCustomer?.expectedPaymentDateEpochMs) }
    var showDatePicker by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(existingCustomer?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_customer_name")
                )

                Text(
                    "Provide at least ONE of Mobile, WhatsApp, or Address:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = mobile,
                    onValueChange = {
                        mobile = it
                        error = null
                        if (sameAsMobile) whatsapp = it
                    },
                    label = { Text("Mobile Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_customer_mobile")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WhatsApp same as mobile", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = sameAsMobile,
                        onCheckedChange = { checked ->
                            sameAsMobile = checked
                            if (checked) whatsapp = mobile
                        }
                    )
                }

                OutlinedTextField(
                    value = whatsapp,
                    onValueChange = {
                        whatsapp = it
                        error = null
                        if (it != mobile) sameAsMobile = false
                    },
                    label = { Text("WhatsApp Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_customer_whatsapp")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; error = null },
                    label = { Text("Address / Shop / Area") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_customer_address")
                )

                if (existingCustomer == null) {
                    OutlinedTextField(
                        value = openingStr,
                        onValueChange = { openingStr = it },
                        label = { Text("Opening Udhaar Balance (₹, Optional)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdditional = !showAdditional }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Category, Behaviour & Notes (Optional)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Icon(if (showAdditional) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }

                if (showAdditional) {
                    Text("Customer Category", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CustomerPresets.categories.forEach { c ->
                            FilterChip(
                                selected = category == c && customCategory.isBlank(),
                                onClick = { category = c; customCategory = "" },
                                label = { Text(c) }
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
                        value = limitStr,
                        onValueChange = { limitStr = it },
                        label = { Text("Credit Limit (₹, Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Udhaar Taking Frequency (Informational)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CustomerPresets.udhaarFrequencies.forEach { f ->
                            FilterChip(selected = udhaarFreq == f, onClick = { udhaarFreq = f }, label = { Text(f) })
                        }
                    }
                    if (udhaarFreq == "Custom") {
                        OutlinedTextField(
                            value = customUdhaarFreq,
                            onValueChange = { customUdhaarFreq = it },
                            label = { Text("Describe Udhaar Frequency") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("Repayment Frequency (Informational)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CustomerPresets.repaymentFrequencies.forEach { f ->
                            FilterChip(selected = repaymentFreq == f, onClick = { repaymentFreq = f }, label = { Text(f) })
                        }
                    }
                    if (repaymentFreq == "Custom") {
                        OutlinedTextField(
                            value = customRepaymentFreq,
                            onValueChange = { customRepaymentFreq = it },
                            label = { Text("Describe Repayment Frequency") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Expected Payment Date: ${expectedPayDateMs?.let { CurrencyFormatter.formatDate(it) } ?: "Optional"}")
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveWa = if (sameAsMobile && mobile.isNotBlank()) mobile.trim() else whatsapp.trim()
                    val validation = CustomerFormValidator.validate(name, mobile, effectiveWa, address)
                    if (!validation.valid) {
                        error = validation.errorMessage
                        return@Button
                    }
                    val openPaise = if (existingCustomer != null || openingStr.isBlank()) 0L
                    else CurrencyFormatter.parseRupeesToPaise(openingStr, allowNegative = true) ?: run {
                        error = "Enter a valid opening balance"
                        return@Button
                    }
                    val limitPaise = if (limitStr.isBlank()) null
                    else CurrencyFormatter.parseRupeesToPaise(limitStr, allowNegative = false)
                    val finalCat = customCategory.trim().ifBlank { category }
                    val finalUdh = if (udhaarFreq == "Custom") customUdhaarFreq.trim().ifBlank { "Custom" } else udhaarFreq
                    val finalRep = if (repaymentFreq == "Custom") customRepaymentFreq.trim().ifBlank { "Custom" } else repaymentFreq

                    onSave(
                        name.trim(),
                        mobile.trim().takeIf { it.isNotEmpty() },
                        effectiveWa.takeIf { it.isNotEmpty() },
                        address.trim().takeIf { it.isNotEmpty() },
                        openPaise,
                        limitPaise,
                        finalCat.takeIf { it.isNotEmpty() },
                        notes.trim().takeIf { it.isNotEmpty() },
                        finalUdh,
                        finalRep,
                        expectedPayDateMs
                    )
                },
                modifier = Modifier.testTag("dialog_save_customer_btn")
            ) { Text("Save Customer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showDatePicker) {
        val statePicker = rememberDatePickerState(initialSelectedDateMillis = expectedPayDateMs ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    expectedPayDateMs = statePicker.selectedDateMillis
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = statePicker)
        }
    }
}

@Composable
private fun RecordCustomerTxDialog(
    initialType: LedgerTxType,
    customer: Customer,
    onDismiss: () -> Unit,
    onSubmit: (LedgerTxType, Long, String?, String?, String?) -> Unit
) {
    var selectedType by remember { mutableStateOf(initialType) }
    var amountStr by remember {
        mutableStateOf(
            if ((initialType == LedgerTxType.PAYMENT_RECEIVED || initialType == LedgerTxType.FULL_SETTLEMENT) && customer.currentBalancePaise > 0L)
                (customer.currentBalancePaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()
            else ""
        )
    }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var description by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val availableTypes = if (initialType == LedgerTxType.CREDIT_ADJUSTMENT) {
        listOf(LedgerTxType.CREDIT_ADJUSTMENT, LedgerTxType.DEBIT_ADJUSTMENT, LedgerTxType.RETURN_CREDIT_NOTE)
    } else {
        listOf(LedgerTxType.UDHAAR, LedgerTxType.PAYMENT_RECEIVED, LedgerTxType.PARTIAL_PAYMENT, LedgerTxType.FULL_SETTLEMENT)
    }

    val isPaymentType = selectedType in listOf(
        LedgerTxType.PAYMENT_RECEIVED,
        LedgerTxType.PARTIAL_PAYMENT,
        LedgerTxType.FULL_SETTLEMENT
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(selectedType.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableTypes.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                if (t == LedgerTxType.FULL_SETTLEMENT && customer.currentBalancePaise > 0L) {
                                    amountStr = (customer.currentBalancePaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()
                                }
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; error = null },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
                )
                if (isPaymentType) {
                    Text(
                        "Current due: ${CurrencyFormatter.formatInr(customer.currentBalancePaise)}. Excess over due is recorded as Customer Advance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CARD, PaymentMethod.CHEQUE, PaymentMethod.OTHER).forEach { pm ->
                            FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(pm.label) })
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Receipt / Bill Ref (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false)
                    if (paise == null || paise <= 0L) {
                        error = "Enter a valid positive amount"
                        return@Button
                    }
                    onSubmit(
                        selectedType,
                        paise,
                        description.trim().takeIf { it.isNotEmpty() },
                        if (isPaymentType) paymentMethod.name else null,
                        reference.trim().takeIf { it.isNotEmpty() }
                    )
                },
                modifier = Modifier.testTag("tx_confirm_button")
            ) { Text("Record Entry") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun WhatsAppPreviewDialog(
    business: Business,
    customer: Customer,
    transactions: List<CustomerTransaction>,
    cycleReport: UdhaarCycleEngine.CustomerCycleReport,
    templates: List<MessageTemplate>,
    onDismiss: () -> Unit,
    onOpenedWhatsApp: (String, String) -> Unit,
    onSaveDraft: (String, String) -> Unit
) {
    val context = LocalContext.current
    var selectedLang by remember {
        mutableStateOf(SupportedLanguage.fromCode(customer.preferredLanguage ?: business.defaultLanguage))
    }
    var selectedTone by remember { mutableStateOf(WhatsAppEngine.ReminderTone.FRIENDLY) }
    val lastPaymentDateStr = remember(transactions) {
        transactions
            .filter { it.signedDeltaPaise < 0L && it.type != LedgerTxType.REVERSAL.name }
            .maxByOrNull { it.transactionDateEpochMs }
            ?.let { CurrencyFormatter.formatDate(it.transactionDateEpochMs, business.dateFormat) }
            ?: "N/A"
    }

    var renderedMessage by remember(selectedLang, selectedTone) {
        val rawBody = WhatsAppEngine.getMultilingualTemplate(selectedLang, selectedTone)
        mutableStateOf(
            WhatsAppEngine.renderTemplate(
                templateBody = rawBody,
                customerName = customer.fullName,
                businessName = business.businessName,
                previousBalance = CurrencyFormatter.formatInr(customer.openingBalancePaise),
                transactionAmount = CurrencyFormatter.formatInr(kotlin.math.abs(customer.currentBalancePaise)),
                amountPaid = CurrencyFormatter.formatInr(customer.totalPaidPaise),
                outstandingAmount = CurrencyFormatter.formatInr(cycleReport.totalOutstandingPaise),
                transactionDate = CurrencyFormatter.formatDate(System.currentTimeMillis(), business.dateFormat),
                receiptNumber = "KHATA",
                businessPhone = business.phone ?: "",
                lastPaymentDate = lastPaymentDateStr
            )
        )
    }

    val phone = customer.whatsappNumber ?: customer.mobile
    val waUrl = WhatsAppEngine.buildClickToChatUrl(phone, renderedMessage, business.defaultCountryCode)
    val tplKey = "${selectedTone.name.lowercase()}_${selectedLang.code}"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WhatsApp Reminder (${selectedLang.nativeLabel})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Language", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupportedLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("wa_lang_${lang.code}")
                        )
                    }
                }
                Text("Reminder Tone", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WhatsAppEngine.ReminderTone.entries.forEach { tone ->
                        FilterChip(
                            selected = selectedTone == tone,
                            onClick = { selectedTone = tone },
                            label = { Text(tone.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = renderedMessage,
                    onValueChange = { renderedMessage = it },
                    label = { Text("Editable Message (Manual wa.me Send)") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val pdfFile = StatementAndReportExporter.generateCustomerStatementFile(
                            context = context,
                            business = business,
                            customer = customer,
                            transactions = transactions,
                            cycleReport = cycleReport,
                            scope = StatementScope.CurrentOpenCycle,
                            includeContactDetails = true,
                            format = StatementExportFormat.PDF
                        )
                        StatementAndReportExporter.shareFileWithChooser(
                            context = context,
                            file = pdfFile,
                            mimeType = StatementExportFormat.PDF.mimeType,
                            subject = "Udhaar Statement — ${customer.fullName}",
                            textBody = renderedMessage
                        )
                        onOpenedWhatsApp("${tplKey}_pdf", renderedMessage)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("wa_share_statement_pdf_btn")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Statement PDF via WhatsApp / Share Sheet")
                }
                if (waUrl == null) {
                    Text(
                        "Add a valid WhatsApp or mobile number on this customer profile to open WhatsApp directly. You can still copy or share the PDF above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    "Free Click-to-Chat handoff: review the message in WhatsApp and tap Send manually.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clip.setPrimaryClip(ClipData.newPlainText("WhatsApp Message", renderedMessage))
                    Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                    onSaveDraft(tplKey, renderedMessage)
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                Button(
                    enabled = waUrl != null,
                    onClick = {
                        waUrl?.let { url ->
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            runCatching { context.startActivity(intent) }
                                .onFailure { Toast.makeText(context, "WhatsApp not installed", Toast.LENGTH_SHORT).show() }
                            onOpenedWhatsApp(tplKey, renderedMessage)
                            onDismiss()
                        }
                    }
                ) { Text("Open WhatsApp") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
