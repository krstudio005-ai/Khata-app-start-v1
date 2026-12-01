package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.TableChart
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.CurrencyFormatter
import com.example.domain.Customer
import com.example.domain.DateRangePreset
import com.example.domain.InsightCategory
import com.example.domain.InsightSeverity
import com.example.domain.ReminderStatus
import com.example.domain.ReminderTask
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
import com.example.util.ExportManager
import com.example.worker.ReminderWorker

// =================================================================================================
// REPORTS, ANALYTICS, LOCAL EXPORTS & DETERMINISTIC ZERO-COST BUSINESS INSIGHTS
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: BusinessWorkspaceState,
    onBack: () -> Unit,
    onSelectDateRange: (DateRangePreset) -> Unit
) {
    val context = LocalContext.current
    val biz = state.activeBusiness
    val khataColors = LocalKhataColors.current
    val pl = remember(state.sales, state.customerTransactions, state.purchases, state.expenses, state.selectedDateRange) {
        state.profitLossForRange()
    }
    val allInsights = remember(
        state.activeBusiness?.id,
        state.sales,
        state.customerTransactions,
        state.purchases,
        state.expenses,
        state.customers,
        state.products,
        state.selectedDateRange
    ) {
        state.localInsights()
    }
    var selectedCategory by rememberSaveable { mutableStateOf(InsightCategory.ALL) }
    val filteredInsights = remember(allInsights, selectedCategory) {
        if (selectedCategory == InsightCategory.ALL) allInsights
        else allInsights.filter { it.category == selectedCategory }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && biz != null) {
            runCatching {
                val generated = ExportManager.exportProfitLossPdf(
                    context = context,
                    business = biz,
                    periodLabel = state.selectedDateRange.label,
                    pl = pl,
                    receivablesPaise = state.totalReceivablesPaise,
                    payablesPaise = state.totalPayablesPaise,
                    stockValuationPaise = state.totalStockValuePaise
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    generated.inputStream().use { input -> input.copyTo(out) }
                }
                Toast.makeText(context, "PDF report saved locally on device.", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.localizedMessage ?: "Failed to save PDF.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reports & Analytics") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DateRangePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.selectedDateRange == preset,
                            onClick = { onSelectDateRange(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }

            // Hero P&L Summary
            item {
                HeroGradientCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Estimated Net Profit (${state.selectedDateRange.label})",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = CurrencyFormatter.formatInr(pl.estimatedNetProfitPaise),
                            style = AmountHeroStyle,
                            color = Color.White
                        )
                        Text(
                            text = "Based on recorded sales, Moving Weighted-Average COGS, and logged expenses. Excludes GST liability.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Local Export Actions (SAF Save + Share)
            if (biz != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val pdf = ExportManager.exportProfitLossPdf(
                                        context = context,
                                        business = biz,
                                        periodLabel = state.selectedDateRange.label,
                                        pl = pl,
                                        receivablesPaise = state.totalReceivablesPaise,
                                        payablesPaise = state.totalPayablesPaise,
                                        stockValuationPaise = state.totalStockValuePaise
                                    )
                                    ExportManager.shareFile(context, pdf, "application/pdf", "Share P&L Report PDF")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reports_export_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    val cutoff = state.cutoffEpochMs()
                                    val csv = ExportManager.exportProfitLossCsv(
                                        context = context,
                                        business = biz,
                                        periodLabel = state.selectedDateRange.label,
                                        pl = pl,
                                        sales = state.sales.filter { it.saleDateEpochMs >= cutoff }
                                    )
                                    ExportManager.shareFile(context, csv, "text/csv", "Share Sales & P&L CSV")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reports_export_csv_button")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share CSV")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val slug = biz.businessName.filter { it.isLetterOrDigit() }.take(18).ifBlank { "shop" }
                                savePdfLauncher.launch("${slug}_pnl_${state.selectedDateRange.name.lowercase()}.pdf")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reports_save_pdf_saf_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save PDF Report to Device")
                        }
                        Text(
                            text = "Reports are generated on-device and saved/shared locally (never uploaded to Firebase Storage).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Profit & Loss Breakdown
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Profit & Loss Statement", subtitle = "Exact paise accounting")
                        ReportLineRow("Gross Sales", CurrencyFormatter.formatInr(pl.grossSalesPaise))
                        ReportLineRow("Less: Discounts", "-${CurrencyFormatter.formatInr(pl.discountsPaise)}", khataColors.warning)
                        ReportLineRow("Less: Sales Returns", "-${CurrencyFormatter.formatInr(pl.returnsPaise)}", khataColors.receivable)
                        HorizontalDivider()
                        ReportLineRow("Net Sales (Excl. GST)", CurrencyFormatter.formatInr(pl.netSalesExTaxPaise), bold = true)
                        ReportLineRow("Less: COGS (Avg Cost)", "-${CurrencyFormatter.formatInr(pl.cogsPaise)}")
                        ReportLineRow("Gross Profit", CurrencyFormatter.formatInr(pl.grossProfitPaise), khataColors.collected, bold = true)
                        ReportLineRow("Operating Expenses (Paid)", "-${CurrencyFormatter.formatInr(pl.operatingExpensesPaidPaise)}")
                        ReportLineRow("Operating Expenses (Unpaid Bills)", "-${CurrencyFormatter.formatInr(pl.unpaidBillsPaise)}", khataColors.warning)
                        HorizontalDivider()
                        ReportLineRow(
                            "Estimated Net Profit",
                            CurrencyFormatter.formatInr(pl.estimatedNetProfitPaise),
                            if (pl.estimatedNetProfitPaise >= 0L) khataColors.collected else khataColors.receivable,
                            bold = true
                        )
                    }
                }
            }

            // GST & Cashflow
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Tax Liability & Cash Flow", subtitle = "GST is never counted as profit")
                        ReportLineRow("GST Collected (Liability)", CurrencyFormatter.formatInr(pl.taxCollectedPaise), khataColors.advance, bold = true)
                        HorizontalDivider()
                        ReportLineRow("Cash Sales Collected", CurrencyFormatter.formatInr(pl.cashCollectedPaise))
                        ReportLineRow("UPI Sales Collected", CurrencyFormatter.formatInr(pl.upiCollectedPaise))
                        ReportLineRow("Bank / Other Sales", CurrencyFormatter.formatInr(pl.bankCollectedPaise + pl.otherCollectedPaise))
                        ReportLineRow("Khata Payments Collected", CurrencyFormatter.formatInr(pl.khataPaymentsCollectedPaise), khataColors.collected)
                        ReportLineRow("Total Cash/Bank Inflow", CurrencyFormatter.formatInr(pl.totalCashInflowPaise), khataColors.collected, bold = true)
                        HorizontalDivider()
                        ReportLineRow("New Credit (Udhaar) Sales", CurrencyFormatter.formatInr(pl.creditSalesAddedPaise), khataColors.receivable)
                        ReportLineRow("Supplier Payments Made", CurrencyFormatter.formatInr(pl.supplierPaymentsMadePaise), khataColors.warning)
                    }
                }
            }

            // Balance Position
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Current Balance Snapshot")
                        ReportLineRow("Customer Udhaar Receivables", CurrencyFormatter.formatInr(state.totalReceivablesPaise), khataColors.receivable)
                        ReportLineRow("Customer Advances Held", CurrencyFormatter.formatInr(state.totalAdvancesPaise), khataColors.advance)
                        ReportLineRow("Supplier Payables", CurrencyFormatter.formatInr(state.totalPayablesPaise), khataColors.warning)
                        ReportLineRow("Inventory Valuation (Avg Cost)", CurrencyFormatter.formatInr(state.totalStockValuePaise), MaterialTheme.colorScheme.primary, bold = true)
                    }
                }
            }

            // Deterministic Zero-Cost Local Business Insights (No runtime AI/API calls)
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Insights, contentDescription = "Local Business Insights", tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Local Business Insights", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "100% on-device rule-based analysis (zero API cost)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusChip("₹0 Local", khataColors.collected, khataColors.collectedContainer)
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InsightCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.label) },
                                    modifier = Modifier.testTag("insight_cat_${cat.name.lowercase()}")
                                )
                            }
                        }

                        if (filteredInsights.isEmpty()) {
                            Text(
                                text = "No alerts in this category right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredInsights.forEach { card ->
                                val (badgeLabel, tint, bg) = when (card.severity) {
                                    InsightSeverity.POSITIVE -> Triple("Healthy", khataColors.collected, khataColors.collectedContainer)
                                    InsightSeverity.INFO -> Triple("Summary", khataColors.advance, khataColors.advanceContainer)
                                    InsightSeverity.ATTENTION -> Triple("Watch", khataColors.warning, khataColors.warningContainer)
                                    InsightSeverity.URGENT -> Triple("Action", khataColors.receivable, khataColors.receivableContainer)
                                }
                                KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = card.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            StatusChip(badgeLabel, tint, bg)
                                        }
                                        Text(
                                            text = card.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tip: ${card.actionHint}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
        }
    }
}

@Composable
private fun ReportLineRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = if (bold) AmountMediumStyle else AmountSmallStyle,
            color = valueColor
        )
    }
}

// =================================================================================================
// WHATSAPP & REMINDER CENTRE (100% FREE MANUAL-SEND wa.me CLICK-TO-CHAT ONLY)
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommsAndRemindersScreen(
    state: BusinessWorkspaceState,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onSaveTemplate: (key: String, title: String, body: String) -> Unit,
    onCreateReminder: (
        targetType: String, targetId: String, targetName: String,
        phone: String?, templateKey: String?, messagePreview: String,
        amountPaise: Long, scheduledEpochMs: Long, status: ReminderStatus
    ) -> Unit,
    onUpdateReminderStatus: (String, ReminderStatus) -> Unit
) {
    val context = LocalContext.current
    val biz = state.activeBusiness
    val khataColors = LocalKhataColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var editingTemplate by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var reviewingReminder by remember { mutableStateOf<ReminderTask?>(null) }
    var showCreateReminder by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val effectiveTemplates = remember(state.messageTemplates) {
        val byKey = state.messageTemplates.associateBy { it.templateKey }
        WhatsAppEngine.defaultTemplates.map { spec ->
            val saved = byKey[spec.key]
            Triple(spec.key, saved?.title ?: spec.title, saved?.body ?: spec.body)
        }
    }

    // Batch Queue State (customer-by-customer manual review only)
    var batchTemplateKey by rememberSaveable { mutableStateOf("payment_reminder") }
    val selectedBatchTpl = effectiveTemplates.firstOrNull { it.first == batchTemplateKey } ?: effectiveTemplates.first()
    val batchResult = remember(state.activeCustomers, selectedBatchTpl.third, biz?.businessName, biz?.phone, biz?.defaultCountryCode) {
        WhatsAppEngine.buildManualBatchQueue(
            customers = state.activeCustomers,
            templateBody = selectedBatchTpl.third,
            businessName = biz?.businessName ?: "Our Shop",
            businessPhone = biz?.phone,
            defaultCountryCode = biz?.defaultCountryCode ?: "91"
        )
    }
    var batchIndex by rememberSaveable(batchResult.entries.size, batchTemplateKey) { mutableIntStateOf(0) }
    val batchDraftEdits = remember(batchTemplateKey) { mutableStateMapOf<String, String>() }
    val batchOpenedIds = remember(batchTemplateKey) { mutableStateMapOf<String, Boolean>() }
    val batchCompletedIds = remember(batchTemplateKey) { mutableStateMapOf<String, Boolean>() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WhatsApp & Reminders") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("comms_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        showCreateReminder = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("comms_add_reminder_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Reminder")
                }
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
                    text = { Text("Reminders (${state.reminders.size})") },
                    modifier = Modifier.testTag("comms_tab_reminders")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Queue (${batchResult.entries.size})") },
                    modifier = Modifier.testTag("comms_tab_queue")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Templates") },
                    modifier = Modifier.testTag("comms_tab_templates")
                )
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Free Manual Click-to-Chat (wa.me)", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Opening WhatsApp via wa.me prepares a prefilled draft on your phone at ₹0 cost. You always review and press Send manually — this app never auto-sends or claims Sent/Delivered/Read status.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (state.reminders.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "No reminders scheduled",
                                    description = "Create customer payment follow-ups with local Android reminder notifications and one-tap WhatsApp draft links.",
                                    actionLabel = "Create Reminder",
                                    onActionClick = { showCreateReminder = true }
                                )
                            }
                        } else {
                            items(state.reminders, key = { it.id }) { rem ->
                                val status = ReminderStatus.safeParse(rem.status)
                                val (stText, stBg) = when (status) {
                                    ReminderStatus.MANUALLY_COMPLETED -> khataColors.collected to khataColors.collectedContainer
                                    ReminderStatus.OPENED_BY_MERCHANT -> khataColors.advance to khataColors.advanceContainer
                                    ReminderStatus.OPTED_OUT -> khataColors.receivable to khataColors.receivableContainer
                                    else -> khataColors.warning to khataColors.warningContainer
                                }
                                KhataSurfaceCard(onClick = { reviewingReminder = rem }) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(rem.targetName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "Scheduled: ${CurrencyFormatter.formatDateTime(rem.scheduledEpochMs)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StatusChip(status.label, stText, stBg)
                                        }
                                        Text(
                                            rem.messagePreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            val waUrl = WhatsAppEngine.buildClickToChatUrl(
                                                rem.phone,
                                                rem.messagePreview,
                                                biz?.defaultCountryCode ?: "91"
                                            )
                                            if (waUrl != null && status != ReminderStatus.OPTED_OUT) {
                                                Button(
                                                    onClick = { reviewingReminder = rem },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Review & Open")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Reminder", rem.messagePreview))
                                                    Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                            }
                                            if (status != ReminderStatus.MANUALLY_COMPLETED) {
                                                OutlinedButton(
                                                    onClick = { onUpdateReminderStatus(rem.id, ReminderStatus.MANUALLY_COMPLETED) }
                                                ) {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark Handled", modifier = Modifier.size(16.dp))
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

                // TAB 1: CUSTOMER-BY-CUSTOMER MANUAL BATCH REMINDER QUEUE
                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Customer-by-Customer Manual Reminder Queue", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Step through customers with pending Udhaar one by one. Review or edit each draft and tap Open WhatsApp to hand off to WhatsApp manually — never bulk or background sending.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (batchResult.skippedOptOutCount > 0 || batchResult.skippedMissingPhoneCount > 0) {
                                        Text(
                                            text = "Automatically skipped: ${batchResult.skippedOptOutCount} opted-out, ${batchResult.skippedMissingPhoneCount} missing/invalid phone.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = khataColors.warning
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Template for Queue", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    effectiveTemplates.filter {
                                        it.first in listOf("payment_reminder", "overdue_reminder", "account_statement", "custom_message")
                                    }.forEach { tpl ->
                                        FilterChip(
                                            selected = batchTemplateKey == tpl.first,
                                            onClick = { batchTemplateKey = tpl.first },
                                            label = { Text(tpl.second) }
                                        )
                                    }
                                }
                            }
                        }

                        if (batchResult.entries.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Queue,
                                    title = "No Eligible Customers in Queue",
                                    description = "Customers with positive Udhaar balances, valid phone numbers, and WhatsApp reminders enabled will appear here for step-by-step review."
                                )
                            }
                        } else {
                            val safeIdx = batchIndex.coerceIn(0, batchResult.entries.lastIndex)
                            val entry = batchResult.entries[safeIdx]
                            val currentDraft = batchDraftEdits[entry.customerId] ?: entry.draftMessage
                            val isOpened = batchOpenedIds[entry.customerId] == true
                            val isDone = batchCompletedIds[entry.customerId] == true
                            val completedCount = batchResult.entries.count { batchCompletedIds[it.customerId] == true }

                            item {
                                KhataSurfaceCard {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Customer ${safeIdx + 1} of ${batchResult.entries.size}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            StatusChip(
                                                label = when {
                                                    isDone -> "Marked Handled"
                                                    isOpened -> "Opened in WhatsApp"
                                                    else -> "Draft Ready"
                                                },
                                                textColor = when {
                                                    isDone -> khataColors.collected
                                                    isOpened -> khataColors.advance
                                                    else -> khataColors.warning
                                                },
                                                containerColor = when {
                                                    isDone -> khataColors.collectedContainer
                                                    isOpened -> khataColors.advanceContainer
                                                    else -> khataColors.warningContainer
                                                }
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.customerName, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "WhatsApp: +${entry.normalizedPhone}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                CurrencyFormatter.formatInr(entry.balancePaise),
                                                style = AmountMediumStyle,
                                                color = khataColors.receivable
                                            )
                                        }

                                        OutlinedTextField(
                                            value = currentDraft,
                                            onValueChange = { batchDraftEdits[entry.customerId] = it },
                                            label = { Text("Editable Draft Message") },
                                            minLines = 3,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("batch_queue_draft_input")
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = {
                                                    val waUrl = WhatsAppEngine.buildClickToChatUrl(
                                                        rawPhone = entry.rawPhone,
                                                        message = currentDraft.trim(),
                                                        defaultCountryCode = biz?.defaultCountryCode ?: "91"
                                                    )
                                                    if (waUrl != null) {
                                                        batchOpenedIds[entry.customerId] = true
                                                        onCreateReminder(
                                                            "CUSTOMER",
                                                            entry.customerId,
                                                            entry.customerName,
                                                            entry.rawPhone,
                                                            selectedBatchTpl.first,
                                                            currentDraft.trim(),
                                                            entry.balancePaise,
                                                            System.currentTimeMillis(),
                                                            ReminderStatus.OPENED_BY_MERCHANT
                                                        )
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                                    }
                                                },
                                                enabled = currentDraft.isNotBlank(),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("batch_open_whatsapp_button")
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Open WhatsApp")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("WhatsApp Draft", currentDraft))
                                                    Toast.makeText(context, "Draft copied", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Draft", modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { if (safeIdx > 0) batchIndex = safeIdx - 1 },
                                                enabled = safeIdx > 0
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Prev")
                                            }
                                            TextButton(
                                                onClick = {
                                                    batchCompletedIds[entry.customerId] = true
                                                    if (safeIdx < batchResult.entries.lastIndex) {
                                                        batchIndex = safeIdx + 1
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isDone) "Done" else "Mark Handled")
                                            }
                                            OutlinedButton(
                                                onClick = { if (safeIdx < batchResult.entries.lastIndex) batchIndex = safeIdx + 1 },
                                                enabled = safeIdx < batchResult.entries.lastIndex,
                                                modifier = Modifier.testTag("batch_next_customer_button")
                                            ) {
                                                Text("Next")
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        Text(
                                            text = "Progress: $completedCount of ${batchResult.entries.size} marked handled in this session.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item { Spacer(Modifier.height(64.dp)) }
                    }
                }

                // TAB 2: EDITABLE TEMPLATES
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                "Placeholders: {customer_name}, {business_name}, {previous_balance}, {transaction_amount}, {amount_paid}, {outstanding_amount}, {transaction_date}, {receipt_number}, {business_phone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(effectiveTemplates, key = { it.first }) { (key, title, body) ->
                            KhataSurfaceCard(onClick = { editingTemplate = Triple(key, title, body) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(title, style = MaterialTheme.typography.titleSmall)
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit $title", modifier = Modifier.size(18.dp))
                                    }
                                    Text(
                                        body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(64.dp)) }
                    }
                }
            }
        }
    }

    reviewingReminder?.let { rem ->
        val remStatus = ReminderStatus.safeParse(rem.status)
        var draftText by remember(rem.id) { mutableStateOf(rem.messagePreview) }
        val waUrl = WhatsAppEngine.buildClickToChatUrl(rem.phone, draftText.trim(), biz?.defaultCountryCode ?: "91")
        AlertDialog(
            onDismissRequest = { reviewingReminder = null },
            title = { Text("Review Draft — ${rem.targetName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Status: ${remStatus.label}. Opening WhatsApp via wa.me prepares this draft for your manual review before sending.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Message Draft") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                if (waUrl != null && remStatus != ReminderStatus.OPTED_OUT) {
                    Button(
                        enabled = draftText.isNotBlank(),
                        onClick = {
                            onUpdateReminderStatus(rem.id, ReminderStatus.OPENED_BY_MERCHANT)
                            reviewingReminder = null
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                        }
                    ) { Text("Open WhatsApp") }
                } else {
                    Button(onClick = { reviewingReminder = null }) { Text("Close") }
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewingReminder = null }) { Text("Cancel") }
            }
        )
    }

    editingTemplate?.let { (key, title, body) ->
        EditTemplateDialog(
            title = title,
            initialBody = body,
            businessName = biz?.businessName ?: "My Shop",
            businessPhone = biz?.phone ?: "9876543210",
            isSubmitting = isSubmitting,
            onDismiss = { editingTemplate = null },
            onSave = { newTitle, newBody ->
                onSaveTemplate(key, newTitle, newBody)
                editingTemplate = null
            }
        )
    }

    if (showCreateReminder) {
        CreateReminderDialog(
            customers = state.activeCustomers,
            templates = effectiveTemplates,
            businessName = biz?.businessName ?: "My Shop",
            businessPhone = biz?.phone ?: "",
            isSubmitting = isSubmitting,
            onDismiss = { showCreateReminder = false },
            onSave = { cust, tplKey, msg, delayMinutes ->
                val scheduledMs = System.currentTimeMillis() + delayMinutes * 60_000L
                val status = if (cust?.whatsappOptOut == true) ReminderStatus.OPTED_OUT else ReminderStatus.READY_TO_OPEN
                onCreateReminder(
                    "CUSTOMER",
                    cust?.id ?: "manual",
                    cust?.fullName ?: "Customer Follow-up",
                    cust?.whatsappNumber ?: cust?.mobile,
                    tplKey,
                    msg,
                    cust?.currentBalancePaise?.coerceAtLeast(0L) ?: 0L,
                    scheduledMs,
                    status
                )
                if (biz?.notificationsEnabled != false && delayMinutes > 0L) {
                    ReminderWorker.scheduleReminder(
                        context = context,
                        title = "Payment Follow-up: ${cust?.fullName ?: "Customer"}",
                        body = msg.take(140),
                        delayMs = delayMinutes * 60_000L,
                        destination = "more/comms"
                    )
                }
                showCreateReminder = false
            }
        )
    }
}

@Composable
private fun EditTemplateDialog(
    title: String,
    initialBody: String,
    businessName: String,
    businessPhone: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var editTitle by remember { mutableStateOf(title) }
    var editBody by remember { mutableStateOf(initialBody) }

    val preview = remember(editBody) {
        WhatsAppEngine.renderTemplate(
            templateBody = editBody,
            customerName = "Ramesh Kumar",
            businessName = businessName,
            previousBalance = "₹1,200",
            transactionAmount = "₹450",
            amountPaid = "₹500",
            outstandingAmount = "₹1,150",
            transactionDate = CurrencyFormatter.formatDate(System.currentTimeMillis()),
            receiptNumber = "INV-104",
            businessPhone = businessPhone
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Message Template") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("Template Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editBody,
                    onValueChange = { editBody = it },
                    label = { Text("Message Body") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Live Preview:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && editBody.isNotBlank(),
                onClick = { onSave(editTitle.trim().ifBlank { title }, editBody.trim()) }
            ) { Text("Save Template") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateReminderDialog(
    customers: List<Customer>,
    templates: List<Triple<String, String, String>>,
    businessName: String,
    businessPhone: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (Customer?, String?, String, Long) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(customers.firstOrNull { it.currentBalancePaise > 0L } ?: customers.firstOrNull()) }
    var selectedTemplate by remember { mutableStateOf(templates.firstOrNull { it.first == "payment_reminder" } ?: templates.first()) }
    var delayMinutes by remember { mutableStateOf(60L) }

    val rendered = remember(selectedCustomer, selectedTemplate) {
        val c = selectedCustomer
        WhatsAppEngine.renderTemplate(
            templateBody = selectedTemplate.third,
            customerName = c?.fullName ?: "Customer",
            businessName = businessName,
            outstandingAmount = CurrencyFormatter.formatInr(c?.currentBalancePaise?.coerceAtLeast(0L) ?: 0L),
            transactionDate = CurrencyFormatter.formatDate(System.currentTimeMillis()),
            businessPhone = businessPhone
        )
    }
    var customMessage by remember(rendered) { mutableStateOf(rendered) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (customers.isNotEmpty()) {
                    Text("Customer:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        customers.forEach { c ->
                            FilterChip(
                                selected = selectedCustomer?.id == c.id,
                                onClick = { selectedCustomer = c },
                                label = { Text(c.fullName) }
                            )
                        }
                    }
                }
                Text("Template:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.take(6).forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplate.first == tpl.first,
                            onClick = { selectedTemplate = tpl },
                            label = { Text(tpl.second) }
                        )
                    }
                }
                Text("Local Android Notification:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Save Only", 15L to "15 min", 60L to "1 hr", 1440L to "Tomorrow").forEach { (mins, label) ->
                        FilterChip(
                            selected = delayMinutes == mins,
                            onClick = { delayMinutes = mins },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it },
                    label = { Text("Message Draft") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && customMessage.isNotBlank(),
                onClick = { onSave(selectedCustomer, selectedTemplate.first, customMessage.trim(), delayMinutes) }
            ) { Text("Save Reminder") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
