package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.AccountSummary
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.DashboardWidgetKeys
import com.example.domain.DateRangePreset
import com.example.domain.LedgerTxType
import com.example.domain.LicenseStatus
import com.example.domain.PaymentMethod
import com.example.domain.ProfitBreakdown
import com.example.ui.components.HeroGradientCard
import com.example.ui.components.HomeThemeModeToggleButton
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.MetricTileCard
import com.example.ui.components.ProfitHeatmapCard
import com.example.ui.components.ProfitHistoryDialog
import com.example.ui.components.QuickActionPill
import com.example.ui.components.RecordManualProfitDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountHeroStyle
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.LocalKhataSpacing
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

@Composable
fun HomeDashboardScreen(
    state: BusinessWorkspaceState,
    accountSummary: AccountSummary,
    guestBannerDismissed: Boolean,
    isSubmitting: Boolean,
    onOpenDukan: () -> Unit,
    onOpenKhata: () -> Unit,
    onOpenAddCustomer: () -> Unit,
    onOpenStockToBring: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenAddExpense: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectCustomer: (String) -> Unit,
    onQuickCustomerTx: (customerId: String, type: LedgerTxType, amountPaise: Long, desc: String?, method: String?) -> Unit,
    onAddManualProfit: (dateMs: Long, amountPaise: Long, desc: String, notes: String?, source: String, attachmentUri: String?) -> Unit,
    onDeleteManualProfit: (String) -> Unit,
    onSaveDashboardCustomization: (widgets: List<String>, layout: String, defaultRange: String) -> Unit,
    onOpenGuestUpgrade: () -> Unit,
    onDismissGuestBanner: () -> Unit,
    onResumeAfterQuotaPause: () -> Unit,
    onSelectThemeMode: (String) -> Unit
) {
    val khataColors = LocalKhataColors.current
    val spacing = LocalKhataSpacing.current
    val biz = state.activeBusiness ?: return

    var showCustomizeDialog by remember { mutableStateOf(false) }
    var quickTxMode by remember { mutableStateOf<LedgerTxType?>(null) }
    var showManualProfitDialog by remember { mutableStateOf(false) }
    var manualProfitInitialDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showProfitHistoryDialog by remember { mutableStateOf(false) }

    val todayProfit = remember(state.sales, state.expenses, state.manualProfits) { state.todayProfit }
    val weekProfit = remember(state.sales, state.expenses, state.manualProfits) { state.weekProfit }
    val monthProfit = remember(state.sales, state.expenses, state.manualProfits) { state.monthProfit }
    val isCompactLayout = state.dashboardLayout == "COMPACT"

    val logoFile = remember(biz.logoUri) { LocalMediaAndBackupManager.resolveExistingLocalImage(biz.logoUri) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = spacing.screenPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. TOP-LEFT STORE IDENTITY (OPENS DUKAN / STORE HUB) + CUSTOMIZE BUTTON
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenDukan)
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                        .testTag("home_store_profile_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoFile != null) {
                            Image(
                                painter = rememberAsyncImagePainter(logoFile),
                                contentDescription = biz.businessName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = "Dukan Profile",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = biz.businessName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Open Dukan",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Dukan • Products & Store",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            val lic = state.effectiveLicenseStatus
                            val (licFg, licBg) = when (lic) {
                                LicenseStatus.ACTIVE -> khataColors.collected to khataColors.collectedContainer
                                LicenseStatus.SUSPENDED -> khataColors.receivable to khataColors.receivableContainer
                                else -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
                            }
                            StatusChip(label = lic.label, textColor = licFg, containerColor = licBg)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HomeThemeModeToggleButton(
                        currentThemeMode = state.effectiveThemeMode,
                        onSelectThemeMode = onSelectThemeMode
                    )
                    IconButton(
                        onClick = { showCustomizeDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("customize_dashboard_btn")
                    ) {
                        Icon(Icons.Rounded.DashboardCustomize, contentDescription = "Customize Dashboard")
                    }
                }
            }
        }

        // Suspended workspace warning if admin suspended the license
        if (state.isWorkspaceSuspended) {
            item {
                KhataSurfaceCard(containerColor = khataColors.receivableContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = khataColors.receivable)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Business Access Suspended", style = MaterialTheme.typography.titleSmall, color = khataColors.receivable)
                            Text(
                                state.businessLicense?.note ?: biz.licenseNote ?: "Your administrator has paused writes for this store. Existing records remain viewable.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Spark Quota Pause Banner
        if (state.quotaPaused) {
            item {
                KhataSurfaceCard(containerColor = khataColors.warningContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = khataColors.warning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Free Cloud Quota Reached", style = MaterialTheme.typography.titleSmall, color = khataColors.warning)
                            Text("Cloud writes paused to keep operation ₹0. Retry when quota resets.", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = onResumeAfterQuotaPause) { Text("Resume") }
                    }
                }
            }
        }

        // Guest Upgrade Banner (preserves UID & shop data)
        if (accountSummary.isAnonymous && !guestBannerDismissed) {
            item {
                KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Demo / Guest Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Link Google or Email anytime to keep your shop data safe across devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Button(
                                onClick = onOpenGuestUpgrade,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("home_upgrade_guest_btn")
                            ) { Text("Save") }
                            TextButton(onClick = onDismissGuestBanner, contentPadding = PaddingValues(0.dp)) {
                                Text("Later", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 2. FIVE PRIORITY QUICK ACTIONS ONLY (Add Udhaar, Receive Payment, Add Customer, Add Expense, Stock To Bring)
        item {
            KhataSurfaceCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickActionPill(
                        label = "Add Udhaar",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        tint = khataColors.receivable,
                        containerColor = khataColors.receivableContainer,
                        onClick = {
                            if (state.activeCustomers.isEmpty()) onOpenAddCustomer()
                            else quickTxMode = LedgerTxType.UDHAAR
                        },
                        testTagName = "qa_add_udhaar"
                    )
                    QuickActionPill(
                        label = "Receive Pay",
                        icon = Icons.Rounded.Payments,
                        tint = khataColors.collected,
                        containerColor = khataColors.collectedContainer,
                        onClick = {
                            if (state.activeCustomers.isEmpty()) onOpenKhata()
                            else quickTxMode = LedgerTxType.PAYMENT_RECEIVED
                        },
                        testTagName = "qa_receive_payment"
                    )
                    QuickActionPill(
                        label = "Add Customer",
                        icon = Icons.Rounded.PersonAdd,
                        tint = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenAddCustomer,
                        testTagName = "qa_add_customer"
                    )
                    QuickActionPill(
                        label = "Add Expense",
                        icon = Icons.Rounded.ReceiptLong,
                        tint = khataColors.warning,
                        containerColor = khataColors.warningContainer,
                        onClick = onOpenAddExpense,
                        testTagName = "qa_add_expense"
                    )
                    QuickActionPill(
                        label = "Stock To Bring",
                        icon = Icons.Rounded.AddShoppingCart,
                        tint = MaterialTheme.colorScheme.tertiary,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        onClick = onOpenStockToBring,
                        testTagName = "qa_stock_to_bring"
                    )
                }
            }
        }

        // 3. CUSTOMIZABLE DASHBOARD WIDGETS IN USER-CHOSEN ORDER
        state.visibleWidgets.forEach { widgetKey ->
            when (widgetKey) {
                DashboardWidgetKeys.PROFIT_HERO -> item(key = widgetKey) {
                    HeroProfitOverviewCard(
                        todayProfit = todayProfit,
                        monthProfit = monthProfit,
                        udhaarPendingPaise = state.totalReceivablesPaise,
                        expensesThisMonthPaise = state.expensesThisMonthPaise,
                        onRecordManualProfit = {
                            manualProfitInitialDateMs = System.currentTimeMillis()
                            showManualProfitDialog = true
                        },
                        onOpenHistory = { showProfitHistoryDialog = true }
                    )
                }

                DashboardWidgetKeys.PROFIT_METRICS -> item(key = widgetKey) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Profit Performance",
                            subtitle = "Calculated & manual records shown transparently",
                            actionLabel = "History",
                            onActionClick = { showProfitHistoryDialog = true }
                        )
                        if (isCompactLayout) {
                            CompactMetricRow("Today's Profit", CurrencyFormatter.formatInr(todayProfit.primaryDisplayPaise, showSign = todayProfit.hasAnyActivity), todayProfit.primarySourceLabel, khataColors.collected) { showProfitHistoryDialog = true }
                            CompactMetricRow("This Week's Profit", CurrencyFormatter.formatInr(weekProfit.primaryDisplayPaise, showSign = weekProfit.hasAnyActivity), weekProfit.primarySourceLabel, khataColors.collected) { showProfitHistoryDialog = true }
                            CompactMetricRow("This Month's Net Profit", CurrencyFormatter.formatInr(monthProfit.primaryDisplayPaise, showSign = monthProfit.hasAnyActivity), monthProfit.primarySourceLabel, MaterialTheme.colorScheme.primary) { showProfitHistoryDialog = true }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricTileCard(
                                    title = "Today's Profit",
                                    value = CurrencyFormatter.formatInr(todayProfit.primaryDisplayPaise, showSign = todayProfit.hasAnyActivity),
                                    subtitle = todayProfit.primarySourceLabel,
                                    icon = Icons.Rounded.TrendingUp,
                                    tint = if (todayProfit.primaryDisplayPaise >= 0L) khataColors.collected else khataColors.receivable,
                                    tintBg = if (todayProfit.primaryDisplayPaise >= 0L) khataColors.collectedContainer else khataColors.receivableContainer,
                                    onClick = { showProfitHistoryDialog = true },
                                    modifier = Modifier.weight(1f).testTag("metric_today_profit")
                                )
                                MetricTileCard(
                                    title = "This Week's Profit",
                                    value = CurrencyFormatter.formatInr(weekProfit.primaryDisplayPaise, showSign = weekProfit.hasAnyActivity),
                                    subtitle = weekProfit.primarySourceLabel,
                                    icon = Icons.Rounded.CalendarMonth,
                                    tint = if (weekProfit.primaryDisplayPaise >= 0L) khataColors.collected else khataColors.receivable,
                                    tintBg = if (weekProfit.primaryDisplayPaise >= 0L) khataColors.collectedContainer else khataColors.receivableContainer,
                                    onClick = { showProfitHistoryDialog = true },
                                    modifier = Modifier.weight(1f).testTag("metric_week_profit")
                                )
                            }
                            MetricTileCard(
                                title = "This Month's Net Profit",
                                value = CurrencyFormatter.formatInr(monthProfit.primaryDisplayPaise, showSign = monthProfit.hasAnyActivity),
                                subtitle = buildString {
                                    append(monthProfit.primarySourceLabel)
                                    if (monthProfit.hasCalculatedActivity && monthProfit.hasManualActivity) {
                                        append(" • Manual: ${CurrencyFormatter.formatInr(monthProfit.manualProfitPaise, showSign = true)}")
                                    }
                                },
                                icon = Icons.Rounded.TrendingUp,
                                tint = if (monthProfit.primaryDisplayPaise >= 0L) MaterialTheme.colorScheme.primary else khataColors.receivable,
                                tintBg = if (monthProfit.primaryDisplayPaise >= 0L) MaterialTheme.colorScheme.primaryContainer else khataColors.receivableContainer,
                                onClick = { showProfitHistoryDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("metric_month_profit")
                            )
                        }
                    }
                }

                DashboardWidgetKeys.UDHAAR_METRICS -> item(key = widgetKey) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Customer Udhaar Summary",
                            actionLabel = "Open Khata",
                            onActionClick = onOpenKhata
                        )
                        if (isCompactLayout) {
                            CompactMetricRow("Customer Udhaar Pending", CurrencyFormatter.formatInr(state.totalReceivablesPaise), "${state.activeCustomers.count { it.currentBalancePaise > 0L }} customers", khataColors.receivable, onOpenKhata)
                            CompactMetricRow("Customer Udhaar Paid", CurrencyFormatter.formatInr(state.totalUdhaarPaidPaise), "This month: ${CurrencyFormatter.formatInr(state.udhaarPaidThisMonthPaise)}", khataColors.collected, onOpenKhata)
                            CompactMetricRow("Udhaar Given This Month", CurrencyFormatter.formatInr(state.udhaarGivenThisMonthPaise), "Recorded credit entries", khataColors.warning, onOpenKhata)
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricTileCard(
                                    title = "Udhaar Pending",
                                    value = CurrencyFormatter.formatInr(state.totalReceivablesPaise),
                                    subtitle = "${state.activeCustomers.count { it.currentBalancePaise > 0L }} accounts due",
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    tint = khataColors.receivable,
                                    tintBg = khataColors.receivableContainer,
                                    onClick = onOpenKhata,
                                    modifier = Modifier.weight(1f).testTag("metric_udhaar_pending")
                                )
                                MetricTileCard(
                                    title = "Udhaar Paid",
                                    value = CurrencyFormatter.formatInr(state.totalUdhaarPaidPaise),
                                    subtitle = "Month: ${CurrencyFormatter.formatInr(state.udhaarPaidThisMonthPaise)}",
                                    icon = Icons.Rounded.CheckCircle,
                                    tint = khataColors.collected,
                                    tintBg = khataColors.collectedContainer,
                                    onClick = onOpenKhata,
                                    modifier = Modifier.weight(1f).testTag("metric_udhaar_paid")
                                )
                            }
                            MetricTileCard(
                                title = "Total Udhaar Given This Month",
                                value = CurrencyFormatter.formatInr(state.udhaarGivenThisMonthPaise),
                                subtitle = "Tap to view customer ledgers & reminders",
                                icon = Icons.Rounded.Payments,
                                tint = khataColors.warning,
                                tintBg = khataColors.warningContainer,
                                onClick = onOpenKhata,
                                modifier = Modifier.fillMaxWidth().testTag("metric_udhaar_given_month")
                            )
                        }
                    }
                }

                DashboardWidgetKeys.EXPENSE_SALES_METRICS -> item(key = widgetKey) {
                    if (isCompactLayout) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactMetricRow("Total Expenses This Month", CurrencyFormatter.formatInr(state.expensesThisMonthPaise), "${state.expenses.count { it.effectiveRemainingPaise > 0L }} unpaid/partial", khataColors.warning, onOpenExpenses)
                            CompactMetricRow("Total Sales Today", CurrencyFormatter.formatInr(state.salesTodayPaise), "View reports & history", MaterialTheme.colorScheme.primary, onOpenReports)
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTileCard(
                                title = "Expenses This Month",
                                value = CurrencyFormatter.formatInr(state.expensesThisMonthPaise),
                                subtitle = "${state.expenses.count { it.effectiveRemainingPaise > 0L }} bills due",
                                icon = Icons.Rounded.ReceiptLong,
                                tint = khataColors.warning,
                                tintBg = khataColors.warningContainer,
                                onClick = onOpenExpenses,
                                modifier = Modifier.weight(1f).testTag("metric_expenses_month")
                            )
                            MetricTileCard(
                                title = "Total Sales Today",
                                value = CurrencyFormatter.formatInr(state.salesTodayPaise),
                                subtitle = "Net of returns",
                                icon = Icons.Rounded.PointOfSale,
                                tint = MaterialTheme.colorScheme.primary,
                                tintBg = MaterialTheme.colorScheme.primaryContainer,
                                onClick = onOpenReports,
                                modifier = Modifier.weight(1f).testTag("metric_sales_today")
                            )
                        }
                    }
                }

                DashboardWidgetKeys.STOCK_HEALTH_METRICS -> item(key = widgetKey) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTileCard(
                            title = "Low Stock Items",
                            value = "${state.lowStockProducts.size}",
                            subtitle = "${state.pendingRestockItems.size} on Bring List",
                            icon = Icons.Rounded.WarningAmber,
                            tint = khataColors.warning,
                            tintBg = khataColors.warningContainer,
                            onClick = onOpenStockToBring,
                            modifier = Modifier.weight(1f).testTag("metric_low_stock")
                        )
                        MetricTileCard(
                            title = "Out-of-Stock Items",
                            value = "${state.outOfStockProducts.size}",
                            subtitle = if (state.expiringProducts.isNotEmpty()) "${state.expiringProducts.size} expiring soon" else "Tap to restock",
                            icon = Icons.Rounded.RemoveShoppingCart,
                            tint = khataColors.receivable,
                            tintBg = khataColors.receivableContainer,
                            onClick = onOpenStockToBring,
                            modifier = Modifier.weight(1f).testTag("metric_out_of_stock")
                        )
                    }
                }

                DashboardWidgetKeys.PROFIT_HEATMAP -> item(key = widgetKey) {
                    ProfitHeatmapCard(
                        sales = state.sales,
                        expenses = state.expenses,
                        manualProfits = state.manualProfits,
                        onAddManualProfitForDate = { dateMs ->
                            manualProfitInitialDateMs = dateMs
                            showManualProfitDialog = true
                        },
                        onOpenFullHistory = { showProfitHistoryDialog = true }
                    )
                }

                DashboardWidgetKeys.RECENT_ACTIVITY -> item(key = widgetKey) {
                    RecentBusinessActivityCard(
                        state = state,
                        onSelectCustomer = onSelectCustomer,
                        onOpenExpenses = onOpenExpenses
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Quick Add Udhaar / Receive Payment Dialog from Dashboard
    quickTxMode?.let { mode ->
        QuickDashboardCustomerTxDialog(
            mode = mode,
            customers = state.activeCustomers,
            isSubmitting = isSubmitting,
            onDismiss = { quickTxMode = null },
            onConfirm = { custId, amount, desc, method ->
                onQuickCustomerTx(custId, mode, amount, desc, method)
                quickTxMode = null
            }
        )
    }

    if (showManualProfitDialog) {
        RecordManualProfitDialog(
            initialDateEpochMs = manualProfitInitialDateMs,
            isSubmitting = isSubmitting,
            onDismiss = { showManualProfitDialog = false },
            onSave = { dateMs, amount, desc, notes, source, uri ->
                onAddManualProfit(dateMs, amount, desc, notes, source, uri)
                showManualProfitDialog = false
            }
        )
    }

    if (showProfitHistoryDialog) {
        ProfitHistoryDialog(
            sales = state.sales,
            expenses = state.expenses,
            manualProfits = state.manualProfits,
            onAddManualProfit = {
                manualProfitInitialDateMs = System.currentTimeMillis()
                showManualProfitDialog = true
            },
            onDeleteManualProfit = onDeleteManualProfit,
            onDismiss = { showProfitHistoryDialog = false }
        )
    }

    if (showCustomizeDialog) {
        DashboardCustomizeDialog(
            currentWidgets = state.visibleWidgets,
            currentLayout = state.dashboardLayout,
            currentRange = state.userProfile?.defaultDateRange ?: DateRangePreset.MONTH.name,
            onOpenAppearanceSettings = {
                showCustomizeDialog = false
                onOpenSettings()
            },
            onDismiss = { showCustomizeDialog = false },
            onSave = { widgets, layout, range ->
                onSaveDashboardCustomization(widgets, layout, range)
                showCustomizeDialog = false
            }
        )
    }
}

@Composable
private fun HeroProfitOverviewCard(
    todayProfit: ProfitBreakdown,
    monthProfit: ProfitBreakdown,
    udhaarPendingPaise: Long,
    expensesThisMonthPaise: Long,
    onRecordManualProfit: () -> Unit,
    onOpenHistory: () -> Unit
) {
    HeroGradientCard(modifier = Modifier.testTag("home_hero_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "This Month's Net Profit",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        text = CurrencyFormatter.formatInr(monthProfit.primaryDisplayPaise, showSign = monthProfit.hasAnyActivity),
                        style = AmountHeroStyle,
                        color = Color.White
                    )
                    Text(
                        text = monthProfit.primarySourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.clickable(onClick = onRecordManualProfit).testTag("hero_record_profit_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Log Profit", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenHistory)) {
                    Text("Today's Profit", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                    Text(
                        CurrencyFormatter.formatInr(todayProfit.primaryDisplayPaise, showSign = todayProfit.hasAnyActivity),
                        style = AmountSmallStyle,
                        color = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Udhaar Pending", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                    Text(CurrencyFormatter.formatInr(udhaarPendingPaise), style = AmountSmallStyle, color = Color(0xFFFDE68A))
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Month Expenses", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                    Text(CurrencyFormatter.formatInr(expensesThisMonthPaise), style = AmountSmallStyle, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CompactMetricRow(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    KhataSurfaceCard(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = AmountMediumStyle, color = accent)
        }
    }
}

@Composable
private fun RecentBusinessActivityCard(
    state: BusinessWorkspaceState,
    onSelectCustomer: (String) -> Unit,
    onOpenExpenses: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val recentTx = state.customerTransactions.take(4)
    val recentExp = state.expenses.take(3)

    KhataSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "Recent Activity", subtitle = "Latest Udhaar & Expense updates")
            if (recentTx.isEmpty() && recentExp.isEmpty()) {
                Text(
                    "Your recent Udhaar entries, customer payments, and shop expenses will appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                recentTx.forEach { tx ->
                    val isCredit = tx.signedDeltaPaise > 0L
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectCustomer(tx.customerId) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.customerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${LedgerTxType.safeParse(tx.type).label} • ${CurrencyFormatter.formatDate(tx.transactionDateEpochMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            CurrencyFormatter.formatInr(tx.signedDeltaPaise, showSign = true),
                            style = AmountSmallStyle,
                            color = if (isCredit) khataColors.receivable else khataColors.collected
                        )
                    }
                }
                recentExp.forEach { exp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenExpenses)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.description.ifBlank { exp.category }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Expense (${exp.category}) • ${CurrencyFormatter.formatDate(exp.expenseDateEpochMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "-${CurrencyFormatter.formatInr(exp.amountPaise)}",
                            style = AmountSmallStyle,
                            color = khataColors.warning
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickDashboardCustomerTxDialog(
    mode: LedgerTxType,
    customers: List<Customer>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, Long, String?, String?) -> Unit
) {
    var selectedId by remember { mutableStateOf(customers.firstOrNull()?.id ?: "") }
    var search by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var desc by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    val matches = remember(customers, search) {
        if (search.isBlank()) customers.take(8)
        else customers.filter { it.fullName.contains(search, ignoreCase = true) || (it.mobile?.contains(search) == true) }.take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == LedgerTxType.UDHAAR) "Quick Add Udhaar" else "Quick Receive Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search Customer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matches.forEach { c ->
                        FilterChip(
                            selected = selectedId == c.id,
                            onClick = { selectedId = c.id },
                            label = { Text("${c.fullName} (${CurrencyFormatter.formatCompactInr(c.currentBalancePaise)})") }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; err = null },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (mode == LedgerTxType.PAYMENT_RECEIVED) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER).forEach { pm ->
                            FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm.label) })
                        }
                    }
                }
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && selectedId.isNotBlank(),
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false)
                    if (paise == null || paise <= 0L) {
                        err = "Enter a valid positive amount"
                        return@Button
                    }
                    onConfirm(selectedId, paise, desc.trim().takeIf { it.isNotEmpty() }, if (mode == LedgerTxType.PAYMENT_RECEIVED) method.name else null)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DashboardCustomizeDialog(
    currentWidgets: List<String>,
    currentLayout: String,
    currentRange: String,
    onOpenAppearanceSettings: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (List<String>, String, String) -> Unit
) {
    val allOrdered = remember(currentWidgets) {
        (currentWidgets + DashboardWidgetKeys.defaultOrder.filterNot { it in currentWidgets }).distinct()
    }
    var orderedList by remember { mutableStateOf(allOrdered) }
    var enabledSet by remember { mutableStateOf(currentWidgets.toSet()) }
    var layout by remember { mutableStateOf(currentLayout) }
    var range by remember { mutableStateOf(currentRange) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Dashboard") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Layout Style", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = layout == "GRID", onClick = { layout = "GRID" }, label = { Text("Card Grid") })
                    FilterChip(selected = layout == "COMPACT", onClick = { layout = "COMPACT" }, label = { Text("Compact List") })
                }

                Text("Default Time Period", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DateRangePreset.entries.forEach { r ->
                        FilterChip(selected = range == r.name, onClick = { range = r.name }, label = { Text(r.label) })
                    }
                }

                Text("Show & Reorder Sections", style = MaterialTheme.typography.labelLarge)
                orderedList.forEachIndexed { idx, key ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(
                                checked = key in enabledSet,
                                onCheckedChange = { checked ->
                                    enabledSet = if (checked) enabledSet + key else (enabledSet - key).ifEmpty { setOf(key) }
                                }
                            )
                            Text(DashboardWidgetKeys.labelFor(key), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row {
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val copy = orderedList.toMutableList()
                                    val moved = copy.removeAt(idx)
                                    copy.add(idx - 1, moved)
                                    orderedList = copy
                                },
                                modifier = Modifier.size(32.dp)
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp)) }
                            IconButton(
                                enabled = idx < orderedList.lastIndex,
                                onClick = {
                                    val copy = orderedList.toMutableList()
                                    val moved = copy.removeAt(idx)
                                    copy.add(idx + 1, moved)
                                    orderedList = copy
                                },
                                modifier = Modifier.size(32.dp)
                            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp)) }
                        }
                    }
                }

                OutlinedButton(onClick = onOpenAppearanceSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Customize Accent Colors & Theme")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val finalWidgets = orderedList.filter { it in enabledSet }.ifEmpty { DashboardWidgetKeys.defaultOrder }
                onSave(finalWidgets, layout, range)
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
