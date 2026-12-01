package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.UdhaarCycleEngine
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.StatementAndReportExporter
import com.example.util.StatementExportFormat
import com.example.util.StatementScope
import com.example.util.StockReportKind
import java.io.File

/**
 * Centralized, Mode-Aware Local Export Centre (₹0 on-device generation).
 * - Mode A (STOCK_ONLY): To-Buy / Out-of-Stock, Stock Reports, Purchase History.
 * - Mode B (UDHAAR_AND_STOCK): Also includes Customer Udhaar Statements.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportCentreScreen(
    state: BusinessWorkspaceState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val biz = state.activeBusiness ?: return

    val tabs = remember(state.isStockOnlyMode) {
        if (state.isStockOnlyMode) {
            listOf("To-Buy List", "Stock Reports", "Purchase History")
        } else {
            listOf("To-Buy List", "Stock Reports", "Purchase History", "Customer Statements")
        }
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedFormat by remember { mutableStateOf(StatementExportFormat.PDF) }
    var selectedStockKind by remember { mutableStateOf(StockReportKind.CURRENT_STOCK) }
    var selectedSupplierFilter by remember { mutableStateOf<String?>(null) }
    var selectedCustomerId by remember(state.activeCustomers) { mutableStateOf(state.activeCustomers.firstOrNull()?.id ?: "") }
    var includeContact by remember { mutableStateOf(true) }
    var customerScopeKey by remember { mutableStateOf("CURRENT") } // CURRENT or LIFETIME
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = StatementAndReportExporter.writeFileToSafUri(context, src, uri)
            Toast.makeText(
                context,
                if (ok) "Saved to device successfully!" else "Failed to save file.",
                Toast.LENGTH_SHORT
            ).show()
        }
        pendingSaveFile = null
    }

    val safeTab = selectedTab.coerceIn(0, tabs.lastIndex)
    val availableFormats = remember(safeTab) {
        if (safeTab == 0) {
            // Out-of-stock / To-Buy checklist: PDF, CSV, Markdown, Plain Text
            listOf(StatementExportFormat.PDF, StatementExportFormat.CSV, StatementExportFormat.MARKDOWN, StatementExportFormat.PLAIN_TEXT)
        } else {
            StatementExportFormat.entries
        }
    }
    val activeFormat = if (selectedFormat in availableFormats) selectedFormat else availableFormats.first()

    val selectedCustomer = remember(state.activeCustomers, selectedCustomerId) {
        state.activeCustomers.firstOrNull { it.id == selectedCustomerId } ?: state.activeCustomers.firstOrNull()
    }

    val previewText = remember(
        biz, safeTab, activeFormat, selectedStockKind, selectedSupplierFilter,
        selectedCustomer, includeContact, customerScopeKey,
        state.restockItems, state.products, state.inventoryMovements, state.purchases, state.customerTransactions
    ) {
        when (safeTab) {
            0 -> StatementAndReportExporter.buildOutOfStockToBuyText(
                business = biz,
                restockItems = state.restockItems,
                outOfStockProducts = state.outOfStockProducts,
                lowStockProducts = state.lowStockProducts,
                format = activeFormat
            )
            1 -> StatementAndReportExporter.buildStockReportText(
                business = biz,
                products = state.products,
                movements = state.inventoryMovements,
                kind = selectedStockKind,
                format = activeFormat
            )
            2 -> StatementAndReportExporter.buildPurchaseHistoryText(
                business = biz,
                purchaseOrders = state.purchases,
                supplierFilterName = selectedSupplierFilter,
                format = activeFormat
            )
            else -> {
                if (selectedCustomer == null) {
                    "No customers available to generate statement."
                } else {
                    val txs = state.customerTransactions.filter { it.customerId == selectedCustomer.id }
                    val report = UdhaarCycleEngine.computeCustomerCycles(selectedCustomer, txs)
                    val scope = if (customerScopeKey == "LIFETIME") StatementScope.CompleteLifetime else StatementScope.CurrentOpenCycle
                    StatementAndReportExporter.buildCustomerStatementText(
                        business = biz,
                        customer = selectedCustomer,
                        transactions = txs,
                        cycleReport = report,
                        scope = scope,
                        includeContactDetails = includeContact,
                        format = activeFormat
                    )
                }
            }
        }
    }

    fun generateActiveFile(): Pair<File, String>? {
        return when (safeTab) {
            0 -> StatementAndReportExporter.generateOutOfStockToBuyFile(
                context, biz, state.restockItems, state.outOfStockProducts, state.lowStockProducts, activeFormat
            ) to "Stock To-Buy Checklist"
            1 -> StatementAndReportExporter.generateStockReportFile(
                context, biz, state.products, state.inventoryMovements, selectedStockKind, activeFormat
            ) to selectedStockKind.label
            2 -> StatementAndReportExporter.generatePurchaseHistoryFile(
                context, biz, state.purchases, selectedSupplierFilter, activeFormat
            ) to "Purchase History Report"
            else -> {
                val cust = selectedCustomer ?: return null
                val txs = state.customerTransactions.filter { it.customerId == cust.id }
                val report = UdhaarCycleEngine.computeCustomerCycles(cust, txs)
                val scope = if (customerScopeKey == "LIFETIME") StatementScope.CompleteLifetime else StatementScope.CurrentOpenCycle
                StatementAndReportExporter.generateCustomerStatementFile(
                    context, biz, cust, txs, report, scope, includeContact, activeFormat
                ) to "Udhaar Statement — ${cust.fullName}"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Export Centre", fontWeight = FontWeight.Bold)
                        Text(
                            "${biz.businessName} • 100% Local ₹0 Exports",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("export_centre_back")) {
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
                .padding(innerPadding)
                .testTag("export_centre_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ScrollableTabRow(selectedTabIndex = safeTab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = safeTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title) }
                        )
                    }
                }
            }

            // Tab-Specific Options
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (safeTab) {
                            0 -> {
                                Text("Out-of-Stock & To-Buy Checklist", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Combines your pending To-Buy list with low-stock and out-of-stock catalogue items.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            1 -> {
                                Text("Select Stock Report Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StockReportKind.entries.forEach { kind ->
                                        FilterChip(
                                            selected = selectedStockKind == kind,
                                            onClick = { selectedStockKind = kind },
                                            label = { Text(kind.label) }
                                        )
                                    }
                                }
                            }
                            2 -> {
                                Text("Filter Purchase History by Supplier", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val supplierNames = remember(state.purchases) {
                                    state.purchases.map { it.supplierName }.distinct().sorted()
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedSupplierFilter == null,
                                        onClick = { selectedSupplierFilter = null },
                                        label = { Text("All Suppliers") }
                                    )
                                    supplierNames.forEach { sup ->
                                        FilterChip(
                                            selected = selectedSupplierFilter == sup,
                                            onClick = { selectedSupplierFilter = sup },
                                            label = { Text(sup) }
                                        )
                                    }
                                }
                            }
                            else -> {
                                Text("Select Customer & Scope", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    state.activeCustomers.forEach { c ->
                                        FilterChip(
                                            selected = selectedCustomer?.id == c.id,
                                            onClick = { selectedCustomerId = c.id },
                                            label = { Text(c.fullName) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = customerScopeKey == "CURRENT",
                                        onClick = { customerScopeKey = "CURRENT" },
                                        label = { Text("Current Open Cycle") }
                                    )
                                    FilterChip(
                                        selected = customerScopeKey == "LIFETIME",
                                        onClick = { customerScopeKey = "LIFETIME" },
                                        label = { Text("Complete Lifetime") }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Include Shop & Customer Contact", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = includeContact, onCheckedChange = { includeContact = it })
                                }
                            }
                        }

                        Text("Export Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableFormats.forEach { fmt ->
                                FilterChip(
                                    selected = activeFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Actions: Save to Device (SAF) & Share
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val generated = generateActiveFile() ?: return@OutlinedButton
                            pendingSaveFile = generated.first
                            safLauncher.launch(generated.first.name)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_save_device_btn")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Device")
                    }
                    Button(
                        onClick = {
                            val generated = generateActiveFile() ?: return@Button
                            StatementAndReportExporter.shareFileWithChooser(
                                context = context,
                                file = generated.first,
                                mimeType = activeFormat.mimeType,
                                subject = generated.second,
                                textBody = "${generated.second} — ${biz.businessName}"
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }

            // Live Preview Panel
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Live Export Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = previewText.take(2600) + if (previewText.length > 2600) "\n\n... (complete file generated on Save / Share)" else "",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
