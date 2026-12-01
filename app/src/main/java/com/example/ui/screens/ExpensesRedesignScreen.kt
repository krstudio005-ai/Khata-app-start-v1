package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CancelScheduleSend
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.KhataRedesignRepository
import com.example.domain.CurrencyFormatter
import com.example.domain.Expense
import com.example.domain.ExpenseCategories
import com.example.domain.ExpensePaidStatus
import com.example.domain.ExpenseRecurrenceType
import com.example.domain.PaymentMethod
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.ProfitPeriod
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

@Composable
fun ExpensesRedesignScreen(
    state: BusinessWorkspaceState,
    isSubmitting: Boolean,
    openAddDialogInitially: Boolean = false,
    onAddExpenseFull: (KhataRedesignRepository.NewExpenseInput) -> Unit,
    onRecordExpensePayment: (
        expense: Expense,
        additionalPaidPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        nextDueDateEpochMs: Long?
    ) -> Unit,
    onCancelRecurrence: (String) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val khataColors = LocalKhataColors.current
    var showAddDialog by remember { mutableStateOf(openAddDialogInitially) }
    var paymentTarget by remember { mutableStateOf<Expense?>(null) }
    var deleteTarget by remember { mutableStateOf<Expense?>(null) }

    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var periodFilter by rememberSaveable { mutableStateOf("ALL") }
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    var methodFilter by rememberSaveable { mutableStateOf("ALL") }

    val nowMs = System.currentTimeMillis()
    val todayWin = remember(nowMs) { ProfitAnalyticsEngine.windowFor(ProfitPeriod.TODAY, nowMs) }
    val weekWin = remember(nowMs) { ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_WEEK, nowMs) }
    val monthWin = remember(nowMs) { ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_MONTH, nowMs) }

    val todayTotal = remember(state.expenses) { state.expenses.filter { it.expenseDateEpochMs in todayWin.startMs until todayWin.endMsExclusive }.sumOf { it.amountPaise } }
    val weekTotal = remember(state.expenses) { state.expenses.filter { it.expenseDateEpochMs in weekWin.startMs until weekWin.endMsExclusive }.sumOf { it.amountPaise } }
    val monthTotal = remember(state.expenses) { state.expenses.filter { it.expenseDateEpochMs in monthWin.startMs until monthWin.endMsExclusive }.sumOf { it.amountPaise } }
    val paidTotal = remember(state.expenses) { state.expenses.sumOf { it.effectivePaidPaise } }
    val unpaidTotal = remember(state.expenses) { state.expenses.sumOf { it.effectiveRemainingPaise } }
    val upcomingCount = remember(state.expenses) { state.expenses.count { it.isUpcomingAt(nowMs) } }
    val overdueCount = remember(state.expenses) { state.expenses.count { it.isOverdueAt(nowMs) } }

    val allCategories = remember(state.expenses) {
        (ExpenseCategories.builtIn + state.expenses.map { it.category }).distinct()
    }

    val filtered = remember(state.expenses, statusFilter, periodFilter, categoryFilter, methodFilter) {
        state.expenses.filter { e ->
            val matchStatus = when (statusFilter) {
                "PAID" -> ExpensePaidStatus.safeParse(e.paidStatus) == ExpensePaidStatus.PAID
                "UNPAID" -> ExpensePaidStatus.safeParse(e.paidStatus) == ExpensePaidStatus.UNPAID_BILL
                "PARTIAL" -> ExpensePaidStatus.safeParse(e.paidStatus) == ExpensePaidStatus.PARTIALLY_PAID
                "OVERDUE" -> e.isOverdueAt(nowMs)
                "RECURRING" -> ExpenseRecurrenceType.safeParse(e.recurrenceType) != ExpenseRecurrenceType.ONE_TIME
                else -> true
            }
            val matchPeriod = when (periodFilter) {
                "TODAY" -> e.expenseDateEpochMs in todayWin.startMs until todayWin.endMsExclusive
                "WEEK" -> e.expenseDateEpochMs in weekWin.startMs until weekWin.endMsExclusive
                "MONTH" -> e.expenseDateEpochMs in monthWin.startMs until monthWin.endMsExclusive
                else -> true
            }
            val matchCat = categoryFilter == "ALL" || e.category.equals(categoryFilter, ignoreCase = true)
            val matchMethod = methodFilter == "ALL" || e.paymentMethod.equals(methodFilter, ignoreCase = true)
            matchStatus && matchPeriod && matchCat && matchMethod
        }
    }

    Scaffold(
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text("Expenses & Bills", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Track paid, unpaid, partially paid, and recurring shop expenses",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Summary Tiles Strip (Today, Week, Month, Paid, Unpaid, Upcoming, Overdue)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpenseSummaryMiniCard("Today", CurrencyFormatter.formatInr(todayTotal), MaterialTheme.colorScheme.onSurface)
                    ExpenseSummaryMiniCard("This Week", CurrencyFormatter.formatInr(weekTotal), MaterialTheme.colorScheme.onSurface)
                    ExpenseSummaryMiniCard("This Month", CurrencyFormatter.formatInr(monthTotal), MaterialTheme.colorScheme.primary)
                    ExpenseSummaryMiniCard("Total Paid", CurrencyFormatter.formatInr(paidTotal), khataColors.collected)
                    ExpenseSummaryMiniCard("Outstanding", CurrencyFormatter.formatInr(unpaidTotal), if (unpaidTotal > 0L) khataColors.receivable else khataColors.collected)
                    ExpenseSummaryMiniCard("Upcoming", "$upcomingCount bills", khataColors.warning)
                    ExpenseSummaryMiniCard("Overdue", "$overdueCount bills", if (overdueCount > 0) khataColors.receivable else khataColors.collected)
                }
            }

            // Status Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "ALL" to "All (${state.expenses.size})",
                            "PAID" to "Paid",
                            "UNPAID" to "Unpaid",
                            "PARTIAL" to "Partial",
                            "OVERDUE" to "Overdue ($overdueCount)",
                            "RECURRING" to "Recurring"
                        ).forEach { (k, lbl) ->
                            FilterChip(selected = statusFilter == k, onClick = { statusFilter = k }, label = { Text(lbl) })
                        }
                    }

                    // Period & Payment Method Quick Filters
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL" to "Any Date", "TODAY" to "Today", "WEEK" to "This Week", "MONTH" to "This Month").forEach { (k, lbl) ->
                            FilterChip(selected = periodFilter == k, onClick = { periodFilter = k }, label = { Text(lbl) })
                        }
                        Spacer(Modifier.width(4.dp))
                        FilterChip(selected = methodFilter == "ALL", onClick = { methodFilter = "ALL" }, label = { Text("Any Method") })
                        PaymentMethod.expenseMethods.forEach { pm ->
                            FilterChip(selected = methodFilter == pm.name, onClick = { methodFilter = pm.name }, label = { Text(pm.label) })
                        }
                    }

                    // Category Filter Row
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(selected = categoryFilter == "ALL", onClick = { categoryFilter = "ALL" }, label = { Text("All Categories") })
                        allCategories.forEach { cat ->
                            FilterChip(selected = categoryFilter == cat, onClick = { categoryFilter = cat }, label = { Text(cat) })
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = if (state.expenses.isEmpty()) "No expenses recorded yet" else "No matching expenses",
                        description = "Record shop rent, electricity, salaries, transport, or recurring bills in seconds.",
                        actionLabel = "Add Expense",
                        onActionClick = { showAddDialog = true }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { exp ->
                    ExpenseRecordCard(
                        expense = exp,
                        nowMs = nowMs,
                        onRecordPayment = { paymentTarget = exp },
                        onCancelRecurrence = { onCancelRecurrence(exp.id) },
                        onDelete = { deleteTarget = exp }
                    )
                }
            }

            item { Spacer(Modifier.height(76.dp)) }
        }
    }

    if (showAddDialog) {
        AddExpenseRedesignDialog(
            isSubmitting = isSubmitting,
            customCategories = allCategories,
            onDismiss = { showAddDialog = false },
            onSave = { input ->
                onAddExpenseFull(input)
                showAddDialog = false
            }
        )
    }

    paymentTarget?.let { exp ->
        RecordExpensePaymentDialog(
            expense = exp,
            isSubmitting = isSubmitting,
            onDismiss = { paymentTarget = null },
            onConfirm = { amt, method, customMethod, ref, nextDue ->
                onRecordExpensePayment(exp, amt, method, customMethod, ref, nextDue)
                paymentTarget = null
            }
        )
    }

    deleteTarget?.let { exp ->
        ConfirmActionDialog(
            title = "Delete Expense?",
            message = "Remove '${exp.description.ifBlank { exp.category }}' (${CurrencyFormatter.formatInr(exp.amountPaise)})?",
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
private fun ExpenseSummaryMiniCard(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    KhataSurfaceCard(
        modifier = Modifier.width(126.dp),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = AmountSmallStyle, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ExpenseRecordCard(
    expense: Expense,
    nowMs: Long,
    onRecordPayment: () -> Unit,
    onCancelRecurrence: () -> Unit,
    onDelete: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val statusEnum = ExpensePaidStatus.safeParse(expense.paidStatus)
    val recEnum = ExpenseRecurrenceType.safeParse(expense.recurrenceType)
    val isOverdue = expense.isOverdueAt(nowMs)
    val (statusFg, statusBg) = when {
        isOverdue -> khataColors.receivable to khataColors.receivableContainer
        statusEnum == ExpensePaidStatus.PAID -> khataColors.collected to khataColors.collectedContainer
        statusEnum == ExpensePaidStatus.PARTIALLY_PAID -> khataColors.warning to khataColors.warningContainer
        else -> khataColors.receivable to khataColors.receivableContainer
    }

    KhataSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(expense.description.ifBlank { expense.category }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(
                            expense.category,
                            expense.vendorName,
                            CurrencyFormatter.formatDate(expense.expenseDateEpochMs),
                            expense.displayPaymentMethod
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(CurrencyFormatter.formatInr(expense.amountPaise), style = AmountMediumStyle)
                    StatusChip(
                        label = if (isOverdue) "Overdue" else statusEnum.label,
                        textColor = statusFg,
                        containerColor = statusBg
                    )
                }
            }

            if (statusEnum == ExpensePaidStatus.PARTIALLY_PAID || expense.effectiveRemainingPaise > 0L) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid: ${CurrencyFormatter.formatInr(expense.effectivePaidPaise)}", style = MaterialTheme.typography.labelSmall, color = khataColors.collected)
                    Text("Remaining: ${CurrencyFormatter.formatInr(expense.effectiveRemainingPaise)}", style = MaterialTheme.typography.labelSmall, color = khataColors.receivable, fontWeight = FontWeight.SemiBold)
                }
            }

            val metaBits = buildList {
                expense.dueDateEpochMs?.takeIf { expense.effectiveRemainingPaise > 0L }?.let {
                    add("Due: ${CurrencyFormatter.formatDate(it)}")
                }
                expense.billNumber?.let { add("Bill #$it") }
                expense.referenceNumber?.let { add("Ref: $it") }
                if (recEnum != ExpenseRecurrenceType.ONE_TIME) {
                    add(if (expense.recurrenceActive) "Repeats: ${recEnum.label}" else "Recurring (Ended)")
                }
                if (!expense.receiptUri.isNullOrBlank()) add("Bill photo attached")
            }
            if (metaBits.isNotEmpty()) {
                Text(metaBits.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            if (!expense.notes.isNullOrBlank()) {
                Text(expense.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (expense.effectiveRemainingPaise > 0L) {
                    OutlinedButton(onClick = onRecordPayment) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Record Payment")
                    }
                }
                if (recEnum != ExpenseRecurrenceType.ONE_TIME && expense.recurrenceActive && expense.parentRecurrenceId == null) {
                    OutlinedButton(onClick = onCancelRecurrence) {
                        Icon(Icons.Rounded.CancelScheduleSend, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop Future")
                    }
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseRedesignDialog(
    isSubmitting: Boolean,
    customCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (KhataRedesignRepository.NewExpenseInput) -> Unit
) {
    val context = LocalContext.current
    var amountStr by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategories.builtIn.first()) }
    var customCategory by remember { mutableStateOf("") }
    var paidStatus by remember { mutableStateOf(ExpensePaidStatus.PAID) }
    var paidAmountStr by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var customPaymentMethod by remember { mutableStateOf("") }

    var showMoreDetails by remember { mutableStateOf(false) }
    var showRecurrenceSection by remember { mutableStateOf(false) }

    var description by remember { mutableStateOf("") }
    var vendorName by remember { mutableStateOf("") }
    var billNumber by remember { mutableStateOf("") }
    var referenceNumber by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var receiptPath by remember { mutableStateOf<String?>(null) }

    var expenseDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dueDateMs by remember { mutableStateOf<Long?>(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L) }
    var reminderEnabled by remember { mutableStateOf(true) }

    var recurrenceType by remember { mutableStateOf(ExpenseRecurrenceType.ONE_TIME) }
    var customIntervalDaysStr by remember { mutableStateOf("30") }
    var recurrenceEndMs by remember { mutableStateOf<Long?>(null) }

    var activeDatePickerTarget by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            LocalMediaAndBackupManager.copyPickedImageToAppStorage(context, uri, "expense_bill")
                .onSuccess { receiptPath = it }
        }
    }

    val parsedAmount = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false) ?: 0L
    val parsedPaidNow = CurrencyFormatter.parseRupeesToPaise(paidAmountStr, allowNegative = false) ?: 0L
    val liveRemaining = (parsedAmount - parsedPaidNow).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Expense") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // REQUIRED: Amount & Category
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; error = null },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )

                Text("Category *", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    customCategories.forEach { cat ->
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
                    label = { Text("Or Custom Category (unlimited)") },
                    placeholder = { Text("e.g., Tea & Snacks, Shop Security") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // PAYMENT STATUS: Paid / Unpaid / Partially Paid
                Text("Payment Status", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpensePaidStatus.entries.forEach { st ->
                        FilterChip(
                            selected = paidStatus == st,
                            onClick = { paidStatus = st },
                            label = { Text(st.label) },
                            modifier = Modifier.testTag("expense_status_${st.name.lowercase()}")
                        )
                    }
                }

                // Conditional fields by status
                if (paidStatus == ExpensePaidStatus.PARTIALLY_PAID) {
                    OutlinedTextField(
                        value = paidAmountStr,
                        onValueChange = { paidAmountStr = it; error = null },
                        label = { Text("Amount Paid Now (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        supportingText = {
                            if (parsedAmount > 0L) {
                                Text("Remaining Due: ${CurrencyFormatter.formatInr(liveRemaining)}")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("expense_partial_paid_input")
                    )
                }

                if (paidStatus == ExpensePaidStatus.PAID || paidStatus == ExpensePaidStatus.PARTIALLY_PAID) {
                    Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PaymentMethod.expenseMethods.forEach { pm ->
                            FilterChip(
                                selected = paymentMethod == pm,
                                onClick = { paymentMethod = pm },
                                label = { Text(pm.label) }
                            )
                        }
                    }
                    if (paymentMethod == PaymentMethod.OTHER) {
                        OutlinedTextField(
                            value = customPaymentMethod,
                            onValueChange = { customPaymentMethod = it; error = null },
                            label = { Text("Specify Payment Method *") },
                            placeholder = { Text("e.g., Paytm Wallet, Cash Voucher") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("expense_custom_method_input")
                        )
                    }
                }

                if (paidStatus == ExpensePaidStatus.UNPAID_BILL || paidStatus == ExpensePaidStatus.PARTIALLY_PAID) {
                    OutlinedButton(
                        onClick = { activeDatePickerTarget = "DUE" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (paidStatus == ExpensePaidStatus.PARTIALLY_PAID) "Next Due Date: ${dueDateMs?.let { CurrencyFormatter.formatDate(it) } ?: "Set"}" else "Due Date: ${dueDateMs?.let { CurrencyFormatter.formatDate(it) } ?: "Set"}")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Remind before due date", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                    }
                }

                HorizontalDivider()

                // PROGRESSIVE DISCLOSURE 1: Optional Details
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMoreDetails = !showMoreDetails }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Additional Details (Optional)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Icon(if (showMoreDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }

                if (showMoreDetails) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        placeholder = { Text("e.g., Shop rent for this month") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = vendorName,
                        onValueChange = { vendorName = it },
                        label = { Text("Merchant / Vendor Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = billNumber,
                            onValueChange = { billNumber = it },
                            label = { Text("Bill No.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = referenceNumber,
                            onValueChange = { referenceNumber = it },
                            label = { Text("Ref / UTR") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = { activeDatePickerTarget = "EXPENSE_DATE" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Expense Date: ${CurrencyFormatter.formatDate(expenseDateMs)}")
                    }
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (receiptPath != null) "Bill Photo Attached (Change)" else "Attach Bill Photo")
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // PROGRESSIVE DISCLOSURE 2: Recurring Schedule
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRecurrenceSection = !showRecurrenceSection }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Recurrence: ${recurrenceType.label}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Icon(if (showRecurrenceSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }

                if (showRecurrenceSection) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExpenseRecurrenceType.entries.forEach { rt ->
                            FilterChip(selected = recurrenceType == rt, onClick = { recurrenceType = rt }, label = { Text(rt.label) })
                        }
                    }
                    if (recurrenceType == ExpenseRecurrenceType.CUSTOM) {
                        OutlinedTextField(
                            value = customIntervalDaysStr,
                            onValueChange = { customIntervalDaysStr = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Repeat every (days)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (recurrenceType != ExpenseRecurrenceType.ONE_TIME) {
                        OutlinedButton(
                            onClick = { activeDatePickerTarget = "REC_END" },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("End Date: ${recurrenceEndMs?.let { CurrencyFormatter.formatDate(it) } ?: "No end date"}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false)
                    if (paise == null || paise <= 0L) {
                        error = "Enter a valid positive amount"
                        return@Button
                    }
                    if ((paidStatus == ExpensePaidStatus.PAID || paidStatus == ExpensePaidStatus.PARTIALLY_PAID) &&
                        paymentMethod == PaymentMethod.OTHER && customPaymentMethod.isBlank()
                    ) {
                        error = "Specify the payment method name for Other"
                        return@Button
                    }
                    val paidAmt = if (paidStatus == ExpensePaidStatus.PARTIALLY_PAID) {
                        val p = CurrencyFormatter.parseRupeesToPaise(paidAmountStr, allowNegative = false)
                        if (p == null || p <= 0L || p >= paise) {
                            error = "Enter partial paid amount between ₹1 and total"
                            return@Button
                        }
                        p
                    } else null
                    val finalCat = customCategory.trim().ifBlank { category }
                    onSave(
                        KhataRedesignRepository.NewExpenseInput(
                            amountPaise = paise,
                            category = finalCat,
                            paymentMethod = paymentMethod.name,
                            customPaymentMethod = if (paymentMethod == PaymentMethod.OTHER) customPaymentMethod.trim() else null,
                            paidStatus = paidStatus.name,
                            paidAmountPaise = paidAmt,
                            description = description.trim().ifBlank { finalCat },
                            vendorName = vendorName.trim().takeIf { it.isNotEmpty() },
                            billNumber = billNumber.trim().takeIf { it.isNotEmpty() },
                            referenceNumber = referenceNumber.trim().takeIf { it.isNotEmpty() },
                            notes = notes.trim().takeIf { it.isNotEmpty() },
                            receiptUri = receiptPath,
                            expenseDateEpochMs = expenseDateMs,
                            dueDateEpochMs = if (paidStatus != ExpensePaidStatus.PAID) dueDateMs else null,
                            reminderEnabled = reminderEnabled,
                            recurrenceType = recurrenceType.name,
                            recurrenceIntervalDays = customIntervalDaysStr.toLongOrNull()?.coerceAtLeast(1L),
                            recurrenceStartEpochMs = expenseDateMs,
                            recurrenceEndEpochMs = recurrenceEndMs
                        )
                    )
                },
                modifier = Modifier.testTag("save_expense_btn")
            ) { Text("Save Expense") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    activeDatePickerTarget?.let { target ->
        val initial = when (target) {
            "DUE" -> dueDateMs ?: System.currentTimeMillis()
            "REC_END" -> recurrenceEndMs ?: (System.currentTimeMillis() + 90L * 24L * 60L * 60L * 1000L)
            else -> expenseDateMs
        }
        val statePicker = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { activeDatePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    statePicker.selectedDateMillis?.let { chosen ->
                        when (target) {
                            "DUE" -> dueDateMs = chosen
                            "REC_END" -> recurrenceEndMs = chosen
                            else -> expenseDateMs = chosen
                        }
                    }
                    activeDatePickerTarget = null
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { activeDatePickerTarget = null }) { Text("Cancel") } }
        ) {
            DatePicker(state = statePicker)
        }
    }
}

@Composable
private fun RecordExpensePaymentDialog(
    expense: Expense,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, String?, String?, Long?) -> Unit
) {
    val rem = expense.effectiveRemainingPaise
    var amountStr by remember { mutableStateOf((rem / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()) }
    var method by remember { mutableStateOf(PaymentMethod.safeParse(expense.paymentMethod)) }
    var customMethod by remember { mutableStateOf(expense.customPaymentMethod ?: "") }
    var ref by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Expense Bill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${expense.description.ifBlank { expense.category }} • Remaining: ${CurrencyFormatter.formatInr(rem)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; err = null },
                    label = { Text("Payment Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.expenseMethods.forEach { pm ->
                        FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm.label) })
                    }
                }
                if (method == PaymentMethod.OTHER) {
                    OutlinedTextField(
                        value = customMethod,
                        onValueChange = { customMethod = it },
                        label = { Text("Specify Payment Method *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it },
                    label = { Text("Transaction Reference (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false)
                    if (paise == null || paise <= 0L) {
                        err = "Enter a valid positive amount"
                        return@Button
                    }
                    if (method == PaymentMethod.OTHER && customMethod.isBlank()) {
                        err = "Specify payment method name"
                        return@Button
                    }
                    onConfirm(paise, method.name, customMethod.trim().takeIf { it.isNotEmpty() }, ref.trim().takeIf { it.isNotEmpty() }, expense.dueDateEpochMs)
                }
            ) { Text("Record Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
