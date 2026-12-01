package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.CurrencyFormatter
import com.example.domain.InventoryCostingEngine
import com.example.domain.InventoryMovement
import com.example.domain.Product
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.ProfitPeriod
import com.example.domain.PurchaseOrderItem
import com.example.domain.RestockActionType
import com.example.domain.RestockHistoryEntry
import com.example.domain.RestockItem
import com.example.domain.RestockStatus
import com.example.domain.StockMovementType
import com.example.domain.StockQuantity
import com.example.domain.Supplier
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

private enum class StockTab(val label: String) {
    TO_BRING("To Bring"),
    AVAILABLE("Available"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock"),
    EXPIRING("Expiring Soon"),
    HISTORY("History")
}

private enum class HistoryPeriodFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    WEEK("This Week"),
    MONTH("This Month")
}

@Composable
fun InventoryScreen(
    state: BusinessWorkspaceState,
    isSubmitting: Boolean = false,
    openAddToBringInitially: Boolean = false,
    onSelectProduct: (String) -> Unit,
    onOpenDukanCatalog: () -> Unit,
    onOpenRefillPlanner: () -> Unit,
    onOpenExports: () -> Unit = {},
    onAddRestockItem: (
        name: String,
        requestedQtyMilli: Long?,
        unit: String?,
        supplierId: String?,
        supplierName: String?,
        estimatedCostPaise: Long?,
        notes: String?,
        linkedProductId: String?
    ) -> Unit,
    onMarkRestockBought: (
        item: RestockItem,
        boughtQtyMilli: Long?,
        unitOverride: String?,
        purchasePricePaise: Long?,
        supplierName: String?,
        expiryDateEpochMs: Long?,
        conditionStatus: String,
        notes: String?
    ) -> Unit,
    onDeleteRestockItem: (String) -> Unit,
    onMarkProductExpiredOrDamaged: (
        product: Product,
        affectedQtyMilli: Long,
        isExpired: Boolean,
        notes: String?
    ) -> Unit
) {
    val khataColors = LocalKhataColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var showAddBringDialog by remember { mutableStateOf(openAddToBringInitially) }
    var prefillProductForBring by remember { mutableStateOf<Product?>(null) }
    var markBoughtTarget by remember { mutableStateOf<RestockItem?>(null) }
    var deleteBringTarget by remember { mutableStateOf<RestockItem?>(null) }
    var expireDamageTarget by remember { mutableStateOf<Pair<Product, Boolean>?>(null) }

    // History filters
    var historyActionFilter by rememberSaveable { mutableStateOf("ALL") }
    var historyPeriodFilter by rememberSaveable { mutableStateOf(HistoryPeriodFilter.ALL) }

    val nowMs = System.currentTimeMillis()
    val pendingBring = remember(state.pendingRestockItems, search) {
        state.pendingRestockItems.filter {
            search.isBlank() ||
                it.name.contains(search, ignoreCase = true) ||
                (it.supplierName?.contains(search, ignoreCase = true) == true) ||
                (it.notes?.contains(search, ignoreCase = true) == true)
        }
    }
    val availableList = remember(state.availableProducts, search) {
        state.availableProducts.filter { p -> matchesProductSearch(p, search) }
    }
    val lowList = remember(state.lowStockProducts, search) {
        state.lowStockProducts.filter { p -> matchesProductSearch(p, search) }
    }
    val outList = remember(state.outOfStockProducts, search) {
        state.outOfStockProducts.filter { p -> matchesProductSearch(p, search) }
    }
    val expiringList = remember(state.expiringProducts, search) {
        state.expiringProducts.filter { p -> matchesProductSearch(p, search) }
    }

    val filteredHistory = remember(state.restockHistory, historyActionFilter, historyPeriodFilter, search) {
        val window = when (historyPeriodFilter) {
            HistoryPeriodFilter.ALL -> null
            HistoryPeriodFilter.TODAY -> ProfitAnalyticsEngine.windowFor(ProfitPeriod.TODAY)
            HistoryPeriodFilter.WEEK -> ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_WEEK)
            HistoryPeriodFilter.MONTH -> ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_MONTH)
        }
        state.restockHistory.filter { h ->
            val matchAction = historyActionFilter == "ALL" || h.actionType == historyActionFilter
            val matchPeriod = window == null || h.eventEpochMs in window.startMs until window.endMsExclusive
            val matchQuery = search.isBlank() ||
                h.itemName.contains(search, ignoreCase = true) ||
                (h.supplierName?.contains(search, ignoreCase = true) == true) ||
                (h.notes?.contains(search, ignoreCase = true) == true)
            matchAction && matchPeriod && matchQuery
        }
    }

    val tabCounts = listOf(
        state.pendingRestockItems.size,
        state.availableProducts.size,
        state.lowStockProducts.size,
        state.outOfStockProducts.size,
        state.expiringProducts.size,
        state.restockHistory.size
    )

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    prefillProductForBring = null
                    showAddBringDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("stock_add_to_bring_fab")
            ) {
                Icon(Icons.Rounded.AddShoppingCart, contentDescription = "Add to Bring List")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            // Friendly Shopkeeper Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stock & Bring List", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Your stock management starts here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onOpenExports,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("stock_open_exports_btn")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export Stock", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = onOpenDukanCatalog,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_dukan_catalog_btn")
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Catalog", style = MaterialTheme.typography.labelMedium)
                        }
                        if (state.refillSuggestions.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onOpenRefillPlanner,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("open_refill_planner_btn")
                            ) {
                                Icon(Icons.Rounded.AutoAwesomeMotion, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PO (${state.refillSuggestions.size})", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Prominent Primary Action: + Add to Bring List
                Button(
                    onClick = {
                        prefillProductForBring = null
                        showAddBringDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stock_add_to_bring_primary_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add to Bring List", style = MaterialTheme.typography.labelLarge)
                }

                // Search bar
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search items, supplier, category, barcode...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_search_input")
                )
            }

            // 6 Tabs
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp
            ) {
                StockTab.entries.forEachIndexed { idx, tab ->
                    val count = tabCounts[idx]
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        modifier = Modifier.testTag("stock_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(if (count > 0) "${tab.label} ($count)" else tab.label)
                        }
                    )
                }
            }

            // Tab Body
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (StockTab.entries[selectedTab]) {
                    StockTab.TO_BRING -> {
                        if (pendingBring.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.AddShoppingCart,
                                    title = "Your Stock Bring List Is Clear",
                                    description = "Jot down anything running low in your shop — no product setup needed. Mark items bought (full or partial) right after market purchase.",
                                    actionLabel = "+ Add to Bring List",
                                    onActionClick = {
                                        prefillProductForBring = null
                                        showAddBringDialog = true
                                    }
                                )
                            }
                        } else {
                            items(pendingBring, key = { it.id }) { item ->
                                RestockChecklistCard(
                                    item = item,
                                    onMarkBought = { markBoughtTarget = item },
                                    onDelete = { deleteBringTarget = item }
                                )
                            }
                        }
                    }

                    StockTab.AVAILABLE -> {
                        if (availableList.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "No Available Stock Recorded Yet",
                                    description = "Items marked bought from your Bring List or added in Dukan Catalog appear here automatically.",
                                    actionLabel = "+ Add to Bring List",
                                    onActionClick = {
                                        prefillProductForBring = null
                                        showAddBringDialog = true
                                    }
                                )
                            }
                        } else {
                            items(availableList, key = { it.id }) { prod ->
                                SmartProductCard(
                                    product = prod,
                                    nowMs = nowMs,
                                    onClick = { onSelectProduct(prod.id) },
                                    onAddToBring = {
                                        prefillProductForBring = prod
                                        showAddBringDialog = true
                                    },
                                    onMarkExpired = { expireDamageTarget = prod to true },
                                    onMarkDamaged = { expireDamageTarget = prod to false }
                                )
                            }
                        }
                    }

                    StockTab.LOW_STOCK -> {
                        if (lowList.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "No Low-Stock Items",
                                    description = "Tracked items whose stock drops to or below their minimum alert level show up here for one-tap restocking."
                                )
                            }
                        } else {
                            items(lowList, key = { it.id }) { prod ->
                                SmartProductCard(
                                    product = prod,
                                    nowMs = nowMs,
                                    onClick = { onSelectProduct(prod.id) },
                                    onAddToBring = {
                                        prefillProductForBring = prod
                                        showAddBringDialog = true
                                    },
                                    onMarkExpired = { expireDamageTarget = prod to true },
                                    onMarkDamaged = { expireDamageTarget = prod to false }
                                )
                            }
                        }
                    }

                    StockTab.OUT_OF_STOCK -> {
                        if (outList.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "Nothing Out of Stock",
                                    description = "Items that reach zero stock or expire are listed here so you can reorder quickly."
                                )
                            }
                        } else {
                            items(outList, key = { it.id }) { prod ->
                                SmartProductCard(
                                    product = prod,
                                    nowMs = nowMs,
                                    onClick = { onSelectProduct(prod.id) },
                                    onAddToBring = {
                                        prefillProductForBring = prod
                                        showAddBringDialog = true
                                    },
                                    onMarkExpired = if (!prod.isExpiredAt(nowMs)) ({ expireDamageTarget = prod to true }) else null,
                                    onMarkDamaged = null
                                )
                            }
                        }
                    }

                    StockTab.EXPIRING -> {
                        if (expiringList.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.EventBusy,
                                    title = "No Expiring Stock Within 30 Days",
                                    description = "Add an optional expiry date when marking items bought or editing products in Dukan Catalog to track shelf life."
                                )
                            }
                        } else {
                            items(expiringList, key = { it.id }) { prod ->
                                val isAlreadyExpired = prod.isExpiredAt(nowMs)
                                KhataSurfaceCard(
                                    onClick = { onSelectProduct(prod.id) },
                                    containerColor = if (isAlreadyExpired) khataColors.receivableContainer.copy(alpha = 0.45f)
                                    else khataColors.warningContainer.copy(alpha = 0.45f)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(prod.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = "Expiry: ${prod.expiryDateEpochMs?.let { CurrencyFormatter.formatDate(it) } ?: "Not set"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isAlreadyExpired) khataColors.receivable else khataColors.warning
                                                )
                                            }
                                            StatusChip(
                                                label = if (isAlreadyExpired) "Expired" else "Expiring Soon",
                                                textColor = if (isAlreadyExpired) khataColors.receivable else khataColors.warning,
                                                containerColor = if (isAlreadyExpired) khataColors.receivableContainer else khataColors.warningContainer
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { expireDamageTarget = prod to true },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.EventBusy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Mark Expired")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    prefillProductForBring = prod
                                                    showAddBringDialog = true
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("+ Bring Fresh")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StockTab.HISTORY -> {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    HistoryPeriodFilter.entries.forEach { pf ->
                                        FilterChip(
                                            selected = historyPeriodFilter == pf,
                                            onClick = { historyPeriodFilter = pf },
                                            label = { Text(pf.label) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = historyActionFilter == "ALL",
                                        onClick = { historyActionFilter = "ALL" },
                                        label = { Text("All Actions") }
                                    )
                                    RestockActionType.entries.forEach { act ->
                                        FilterChip(
                                            selected = historyActionFilter == act.name,
                                            onClick = { historyActionFilter = act.name },
                                            label = { Text(act.label) }
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredHistory.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = "No Stock History Matching Filters",
                                    description = "Every item added to your Bring List, purchased (full or partial), or marked expired/damaged is permanently logged here."
                                )
                            }
                        } else {
                            items(filteredHistory, key = { it.id }) { entry ->
                                RestockHistoryCard(entry = entry)
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(76.dp)) }
            }
        }
    }

    // Add to Bring List Dialog
    if (showAddBringDialog) {
        AddToBringListDialog(
            prefillProduct = prefillProductForBring,
            existingProducts = state.activeProducts,
            suppliers = state.activeSuppliers,
            defaultUnit = state.activeBusiness?.defaultUnit ?: "pcs",
            isSubmitting = isSubmitting,
            onDismiss = {
                showAddBringDialog = false
                prefillProductForBring = null
            },
            onSave = { name, qtyMilli, unit, supId, supName, estCost, notes, linkedProdId ->
                showAddBringDialog = false
                prefillProductForBring = null
                onAddRestockItem(name, qtyMilli, unit, supId, supName, estCost, notes, linkedProdId)
            }
        )
    }

    // Mark Brought (Full or Partial) Dialog
    markBoughtTarget?.let { item ->
        MarkItemBoughtDialog(
            item = item,
            suppliers = state.activeSuppliers,
            defaultUnit = item.unit ?: state.activeBusiness?.defaultUnit ?: "pcs",
            isSubmitting = isSubmitting,
            onDismiss = { markBoughtTarget = null },
            onConfirm = { boughtMilli, unitOverride, pricePaise, supName, expiryMs, condition, notes ->
                markBoughtTarget = null
                onMarkRestockBought(item, boughtMilli, unitOverride, pricePaise, supName, expiryMs, condition, notes)
            }
        )
    }

    // Delete Bring Item Confirmation
    deleteBringTarget?.let { item ->
        ConfirmActionDialog(
            title = "Remove from Bring List?",
            message = "Remove '${item.name}' from your To Bring list? Past stock history entries remain intact.",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = {
                val id = item.id
                deleteBringTarget = null
                onDeleteRestockItem(id)
            },
            onDismiss = { deleteBringTarget = null }
        )
    }

    // Mark Product Expired / Damaged Dialog
    expireDamageTarget?.let { (product, isExpired) ->
        MarkExpiredOrDamagedDialog(
            product = product,
            isExpired = isExpired,
            isSubmitting = isSubmitting,
            onDismiss = { expireDamageTarget = null },
            onConfirm = { affectedMilli, notes ->
                expireDamageTarget = null
                onMarkProductExpiredOrDamaged(product, affectedMilli, isExpired, notes)
            }
        )
    }
}

private fun matchesProductSearch(p: Product, search: String): Boolean {
    if (search.isBlank()) return true
    return p.name.contains(search, ignoreCase = true) ||
        (p.sku?.contains(search, ignoreCase = true) == true) ||
        (p.barcode?.contains(search, ignoreCase = true) == true) ||
        (p.category?.contains(search, ignoreCase = true) == true) ||
        (p.preferredSupplierName?.contains(search, ignoreCase = true) == true)
}

@Composable
private fun RestockChecklistCard(
    item: RestockItem,
    onMarkBought: () -> Unit,
    onDelete: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val status = RestockStatus.safeParse(item.status)
    val unitLabel = item.unit ?: "pcs"
    val isPartial = status == RestockStatus.PARTIALLY_BOUGHT
    val remMilli = item.remainingQtyMilli ?: item.requestedQtyMilli?.let { (it - item.purchasedQtyMilli).coerceAtLeast(0L) }
    val qtySummary = when {
        item.requestedQtyMilli != null && item.purchasedQtyMilli > 0L && remMilli != null ->
            "Remaining: ${StockQuantity.format(remMilli, unitLabel)} of ${StockQuantity.format(item.requestedQtyMilli, unitLabel)}"
        item.requestedQtyMilli != null ->
            "To bring: ${StockQuantity.format(item.requestedQtyMilli, unitLabel)}"
        else -> "Quantity flexible"
    }

    KhataSurfaceCard(modifier = Modifier.testTag("restock_item_${item.id}")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(qtySummary, style = AmountSmallStyle, color = MaterialTheme.colorScheme.primary)
                }
                StatusChip(
                    label = if (isPartial) "Partial" else "To Bring",
                    textColor = if (isPartial) khataColors.advance else khataColors.warning,
                    containerColor = if (isPartial) khataColors.advanceContainer else khataColors.warningContainer
                )
            }

            val meta = listOfNotNull(
                item.supplierName?.let { "Supplier: $it" },
                item.estimatedCostPaise?.takeIf { it > 0L }?.let { "Est: ${CurrencyFormatter.formatInr(it)}" },
                item.notes
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onMarkBought,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_brought_btn_${item.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPartial) "Buy Remaining" else "Mark Brought")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${item.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartProductCard(
    product: Product,
    nowMs: Long,
    onClick: () -> Unit,
    onAddToBring: () -> Unit,
    onMarkExpired: (() -> Unit)?,
    onMarkDamaged: (() -> Unit)?
) {
    val khataColors = LocalKhataColors.current
    val isExpired = product.isExpiredAt(nowMs)
    val (chipText, chipColor, chipBg) = when {
        isExpired -> Triple("Expired", khataColors.receivable, khataColors.receivableContainer)
        !product.quantityTracked -> Triple("Available", khataColors.collected, khataColors.collectedContainer)
        product.stockMilli <= 0L -> Triple("Out of Stock", khataColors.receivable, khataColors.receivableContainer)
        product.stockMilli <= product.minStockMilli -> Triple("Low Stock", khataColors.warning, khataColors.warningContainer)
        else -> Triple("In Stock", khataColors.collected, khataColors.collectedContainer)
    }

    KhataSurfaceCard(
        onClick = onClick,
        modifier = Modifier.testTag("product_card_${product.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val details = listOfNotNull(
                        product.category,
                        product.preferredSupplierName,
                        product.expiryDateEpochMs?.let { "Exp ${CurrencyFormatter.formatDate(it)}" }
                    ).joinToString(" • ")
                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (product.sellingPricePaise > 0L || product.avgCostPaise > 0L) {
                        Text(
                            text = buildString {
                                if (product.sellingPricePaise > 0L) append("Sell ${CurrencyFormatter.formatInr(product.sellingPricePaise)}/${product.unit}")
                                if (product.avgCostPaise > 0L) {
                                    if (isNotEmpty()) append(" • ")
                                    append("Cost ${CurrencyFormatter.formatInr(product.avgCostPaise)}")
                                }
                            },
                            style = AmountSmallStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (product.quantityTracked) StockQuantity.format(product.stockMilli, product.unit) else "Qty not tracked",
                        style = if (product.quantityTracked) AmountMediumStyle else MaterialTheme.typography.labelMedium,
                        color = chipColor
                    )
                    StatusChip(label = chipText, textColor = chipColor, containerColor = chipBg)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onAddToBring,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("+ Bring", style = MaterialTheme.typography.labelSmall)
                }
                if (onMarkExpired != null) {
                    OutlinedButton(
                        onClick = onMarkExpired,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Expired", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (onMarkDamaged != null) {
                    OutlinedButton(
                        onClick = onMarkDamaged,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Damaged", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun RestockHistoryCard(entry: RestockHistoryEntry) {
    val khataColors = LocalKhataColors.current
    val action = RestockActionType.safeParse(entry.actionType)
    val (chipColor, chipBg) = when (action) {
        RestockActionType.MARKED_BOUGHT -> khataColors.collected to khataColors.collectedContainer
        RestockActionType.PARTIALLY_PURCHASED -> khataColors.advance to khataColors.advanceContainer
        RestockActionType.ADDED_TO_BRING, RestockActionType.EXPIRING_ALERT -> khataColors.warning to khataColors.warningContainer
        RestockActionType.MARKED_EXPIRED, RestockActionType.MARKED_DAMAGED, RestockActionType.MARKED_OUT_OF_STOCK ->
            khataColors.receivable to khataColors.receivableContainer
        RestockActionType.STOCK_ADJUSTED, RestockActionType.STOCK_REDUCED ->
            MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    }

    KhataSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.itemName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(label = action.label, textColor = chipColor, containerColor = chipBg)
            }
            val qtyStr: String? = entry.qtyMilli?.let { StockQuantity.format(it, entry.unit ?: "pcs") }
            val priceStr: String? = entry.purchasePricePaise?.takeIf { it > 0L }?.let { CurrencyFormatter.formatInr(it) }
            val line2 = listOfNotNull(
                qtyStr?.let { "Qty: $it" },
                priceStr?.let { "Price: $it" },
                entry.supplierName?.let { "Supplier: $it" }
            ).joinToString(" • ")
            if (line2.isNotBlank()) {
                Text(line2, style = AmountSmallStyle, color = MaterialTheme.colorScheme.onSurface)
            }
            if (!entry.notes.isNullOrBlank()) {
                Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "${CurrencyFormatter.formatDateTime(entry.eventEpochMs)} • ${entry.statusAfter}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddToBringListDialog(
    prefillProduct: Product?,
    existingProducts: List<Product>,
    suppliers: List<Supplier>,
    defaultUnit: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        qtyMilli: Long?,
        unit: String?,
        supplierId: String?,
        supplierName: String?,
        estCostPaise: Long?,
        notes: String?,
        linkedProductId: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf(prefillProduct?.name ?: "") }
    var qtyStr by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(prefillProduct?.unit ?: defaultUnit) }
    var supplierName by remember { mutableStateOf(prefillProduct?.preferredSupplierName ?: "") }
    var selectedSupplierId by remember { mutableStateOf(prefillProduct?.preferredSupplierId) }
    var estCostStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val matchedExisting = remember(name, existingProducts) {
        if (name.isBlank()) null
        else existingProducts.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Stock Bring List") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Item / Product Name *") },
                    placeholder = { Text("e.g., Fortune Oil 1L, Toor Dal, Parle-G") },
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } } ?: matchedExisting?.let {
                        { Text("Matches catalog item (${if (it.quantityTracked) StockQuantity.format(it.stockMilli, it.unit) else "Available"})") }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bring_item_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Quantity (Optional)") },
                        placeholder = { Text("e.g. 20") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("bring_item_qty_input")
                    )
                    OutlinedTextField(
                        value = estCostStr,
                        onValueChange = { estCostStr = it },
                        label = { Text("Est. Price ₹ (Opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Unit", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockQuantity.supportedUnits.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }

                if (suppliers.isNotEmpty()) {
                    Text("Quick Pick Supplier (Optional)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.forEach { sup ->
                            FilterChip(
                                selected = selectedSupplierId == sup.id,
                                onClick = {
                                    if (selectedSupplierId == sup.id) {
                                        selectedSupplierId = null
                                        supplierName = ""
                                    } else {
                                        selectedSupplierId = sup.id
                                        supplierName = sup.name
                                    }
                                },
                                label = { Text(sup.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = supplierName,
                    onValueChange = {
                        supplierName = it
                        selectedSupplierId = null
                    },
                    label = { Text("Supplier / Mandi Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Brand, pack size, urgent...)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = "Enter an item name"
                        return@Button
                    }
                    val qtyMilli = qtyStr.trim().takeIf { it.isNotEmpty() }?.let { StockQuantity.parseToMilli(it) }
                    if (qtyStr.isNotBlank() && (qtyMilli == null || qtyMilli <= 0L)) {
                        error = "Enter a valid quantity or leave blank"
                        return@Button
                    }
                    val estCost = estCostStr.trim().takeIf { it.isNotEmpty() }?.let { CurrencyFormatter.parseRupeesToPaise(it) }
                    onSave(
                        trimmed,
                        qtyMilli,
                        unit,
                        selectedSupplierId,
                        supplierName.trim().takeIf { it.isNotEmpty() },
                        estCost,
                        notes.trim().takeIf { it.isNotEmpty() },
                        prefillProduct?.id ?: matchedExisting?.id
                    )
                },
                modifier = Modifier.testTag("bring_item_save_btn")
            ) { Text("Add to List") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarkItemBoughtDialog(
    item: RestockItem,
    suppliers: List<Supplier>,
    defaultUnit: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        boughtQtyMilli: Long?,
        unitOverride: String?,
        purchasePricePaise: Long?,
        supplierName: String?,
        expiryDateEpochMs: Long?,
        conditionStatus: String,
        notes: String?
    ) -> Unit
) {
    val remQtyMilli: Long? = item.remainingQtyMilli ?: item.requestedQtyMilli?.let { (it - item.purchasedQtyMilli).coerceAtLeast(0L) }
    val remainingDefault = remQtyMilli?.takeIf { it > 0L }?.let {
        (it / 1000.0).toBigDecimal().stripTrailingZeros().toPlainString()
    } ?: ""
    var qtyStr by remember { mutableStateOf(remainingDefault) }
    var unit by remember { mutableStateOf(defaultUnit) }
    var priceStr by remember {
        mutableStateOf(
            item.estimatedCostPaise?.takeIf { it > 0L }?.let {
                (it / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()
            } ?: ""
        )
    }
    var supplierName by remember { mutableStateOf(item.supplierName ?: "") }
    var expiryDateMs by remember { mutableStateOf<Long?>(null) }
    var showExpiryPicker by remember { mutableStateOf(false) }
    var condition by remember { mutableStateOf("AVAILABLE") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedQty = StockQuantity.parseToMilli(qtyStr)
    val isPartialPreview = remQtyMilli != null && parsedQty != null && parsedQty > 0L && parsedQty < remQtyMilli
    val remAfterPreview = if (isPartialPreview && remQtyMilli != null && parsedQty != null) {
        (remQtyMilli - parsedQty).coerceAtLeast(0L)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark Brought: ${item.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.requestedQtyMilli != null && remQtyMilli != null) {
                    Text(
                        text = "Requested: ${StockQuantity.format(item.requestedQtyMilli, defaultUnit)} • Remaining: ${StockQuantity.format(remQtyMilli, defaultUnit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it; error = null },
                    label = { Text("Quantity Purchased (Leave blank if untracked)") },
                    placeholder = { Text("Enter full or partial qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = when {
                        error != null -> { { Text(error!!) } }
                        remAfterPreview != null -> {
                            { Text("Partial purchase — ${StockQuantity.format(remAfterPreview, unit)} will stay in To Bring list.") }
                        }
                        else -> null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mark_bought_qty_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockQuantity.supportedUnits.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }

                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it },
                    label = { Text("Purchase Price per $unit ₹ (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = supplierName,
                    onValueChange = { supplierName = it },
                    label = { Text("Supplier (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (suppliers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.take(6).forEach { sup ->
                            FilterChip(
                                selected = supplierName.equals(sup.name, ignoreCase = true),
                                onClick = { supplierName = sup.name },
                                label = { Text(sup.name) }
                            )
                        }
                    }
                }

                // Optional Expiry Date
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExpiryPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = expiryDateMs?.let { "Expiry: ${CurrencyFormatter.formatDate(it)}" } ?: "Set Expiry Date (Optional)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (expiryDateMs != null) {
                            TextButton(onClick = { expiryDateMs = null }) { Text("Clear") }
                        }
                    }
                }

                Text("Received Stock Condition", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("AVAILABLE" to "Good / Available", "DAMAGED" to "Damaged", "EXPIRED" to "Expired").forEach { (key, label) ->
                        FilterChip(
                            selected = condition == key,
                            onClick = { condition = key },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val qty = qtyStr.trim().takeIf { it.isNotEmpty() }?.let { StockQuantity.parseToMilli(it) }
                    if (qtyStr.isNotBlank() && (qty == null || qty <= 0L)) {
                        error = "Enter a valid positive quantity or leave blank"
                        return@Button
                    }
                    val price = priceStr.trim().takeIf { it.isNotEmpty() }?.let { CurrencyFormatter.parseRupeesToPaise(it) }
                    onConfirm(
                        qty,
                        unit,
                        price,
                        supplierName.trim().takeIf { it.isNotEmpty() },
                        expiryDateMs,
                        condition,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                },
                modifier = Modifier.testTag("confirm_mark_bought_btn")
            ) { Text(if (isPartialPreview) "Save Partial" else "Confirm Brought") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showExpiryPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = expiryDateMs ?: (System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L)
        )
        DatePickerDialog(
            onDismissRequest = { showExpiryPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    expiryDateMs = pickerState.selectedDateMillis
                    showExpiryPicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showExpiryPicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun MarkExpiredOrDamagedDialog(
    product: Product,
    isExpired: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (affectedQtyMilli: Long, notes: String?) -> Unit
) {
    val defaultQty = if (product.quantityTracked && product.stockMilli > 0L) {
        (product.stockMilli / 1000.0).toBigDecimal().stripTrailingZeros().toPlainString()
    } else "1"
    var qtyStr by remember { mutableStateOf(defaultQty) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isExpired) "Mark Expired: ${product.name}" else "Mark Damaged: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isExpired) {
                        "Expired stock is deducted and excluded from Available Stock automatically. An immutable history record is saved."
                    } else {
                        "Damaged stock is deducted from Available Stock and recorded permanently in Stock History."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it; error = null },
                    label = { Text("Affected Quantity (${product.unit}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Reason / Batch Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val milli = StockQuantity.parseToMilli(qtyStr)
                    if (milli == null || milli <= 0L) {
                        error = "Enter a valid quantity"
                        return@Button
                    }
                    onConfirm(milli, notes.trim().takeIf { it.isNotEmpty() })
                }
            ) { Text(if (isExpired) "Mark Expired" else "Mark Damaged") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    product: Product,
    movements: List<InventoryMovement>,
    onBack: () -> Unit,
    onUpdateProductImage: (String?) -> Unit,
    onAdjustStock: (
        type: StockMovementType,
        qtyMilli: Long,
        unitCostPaise: Long?,
        reason: String?,
        isPhysicalCount: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    var showAdjustType by remember { mutableStateOf<StockMovementType?>(null) }
    val valuationPaise = InventoryCostingEngine.computeValuePaise(product.stockMilli.coerceAtLeast(0L), product.avgCostPaise)
    val existingPhoto = remember(product.imageUri) {
        LocalMediaAndBackupManager.resolveExistingLocalImage(product.imageUri)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val prev = product.imageUri
            LocalMediaAndBackupManager.copyPickedImageToAppStorage(context, uri, "prod_${product.id}")
                .onSuccess { savedPath ->
                    LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, prev)
                    onUpdateProductImage(savedPath)
                }
                .onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Could not save photo.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(product.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("On-Hand Stock", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (product.quantityTracked) StockQuantity.format(product.stockMilli, product.unit) else "Available (Untracked)",
                                    style = MaterialTheme.typography.headlineSmall
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Stock Valuation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(CurrencyFormatter.formatInr(valuationPaise), style = AmountMediumStyle, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("MWAC Avg Cost: ${CurrencyFormatter.formatInr(product.avgCostPaise)}", style = MaterialTheme.typography.bodySmall)
                            Text("Selling Price: ${CurrencyFormatter.formatInr(product.sellingPricePaise)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Min Alert: ${StockQuantity.format(product.minStockMilli, product.unit)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Target: ${StockQuantity.format(product.targetStockMilli, product.unit)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (product.expiryDateEpochMs != null) {
                            Text(
                                text = "Expiry Date: ${CurrencyFormatter.formatDate(product.expiryDateEpochMs)}" +
                                    if (product.isExpiredAt()) " (EXPIRED)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (product.isExpiredAt()) khataColors.receivable else khataColors.warning
                            )
                        }
                        if (!product.preferredSupplierName.isNullOrBlank()) {
                            Text("Preferred Supplier: ${product.preferredSupplierName}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Device-local Product Photo
            item {
                KhataSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (existingPhoto != null) {
                                AsyncImage(
                                    model = existingPhoto,
                                    contentDescription = product.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Inventory2,
                                    contentDescription = "No product photo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("product_pick_photo_button")
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (existingPhoto != null) "Change Photo" else "Add Photo")
                                }
                                if (product.imageUri != null) {
                                    IconButton(
                                        onClick = {
                                            LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, product.imageUri)
                                            onUpdateProductImage(null)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove product photo")
                                    }
                                }
                            }
                            Text(
                                text = "Saved on this device only (₹0, no Firebase Storage).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Auditable Stock Operations
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showAdjustType = StockMovementType.ADD_STOCK },
                            modifier = Modifier.weight(1f).testTag("stock_add_btn")
                        ) { Text("+ Add Stock") }
                        OutlinedButton(
                            onClick = { showAdjustType = StockMovementType.REDUCE_STOCK },
                            modifier = Modifier.weight(1f)
                        ) { Text("- Reduce") }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { showAdjustType = StockMovementType.DAMAGED }) { Text("Log Damaged") }
                        OutlinedButton(onClick = { showAdjustType = StockMovementType.EXPIRED }) { Text("Log Expired") }
                        OutlinedButton(onClick = { showAdjustType = StockMovementType.PHYSICAL_COUNT }) { Text("Physical Count") }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Stock Movement History (${movements.size})",
                    subtitle = "Every change is immutably logged"
                )
            }

            if (movements.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        title = "No Movements Logged Yet",
                        description = "Add stock, record sales, or receive purchase orders to see an auditable movement timeline."
                    )
                }
            } else {
                items(movements, key = { it.id }) { mov ->
                    val type = StockMovementType.safeParse(mov.movementType)
                    val isPlus = mov.deltaMilli >= 0L
                    KhataSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(type.label, style = MaterialTheme.typography.titleSmall)
                                if (!mov.reason.isNullOrBlank()) {
                                    Text(mov.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "After: ${StockQuantity.format(mov.stockAfterMilli, mov.unit)}",
                                    style = AmountSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${if (isPlus) "+" else ""}${StockQuantity.format(mov.deltaMilli, mov.unit)}",
                                style = AmountMediumStyle,
                                color = if (isPlus) khataColors.collected else khataColors.receivable
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    showAdjustType?.let { type ->
        var qtyStr by remember { mutableStateOf("") }
        var costStr by remember { mutableStateOf((product.purchaseCostPaise / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()) }
        var reason by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val isPhysical = type == StockMovementType.PHYSICAL_COUNT

        AlertDialog(
            onDismissRequest = { showAdjustType = null },
            title = { Text(type.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it; error = null },
                        label = {
                            Text(if (isPhysical) "Actual Counted Stock (${product.unit}) *" else "Quantity (${product.unit}) *")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = error != null,
                        supportingText = error?.let { e -> { Text(e) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (type == StockMovementType.ADD_STOCK) {
                        OutlinedTextField(
                            value = costStr,
                            onValueChange = { costStr = it },
                            label = { Text("Purchase Cost per ${product.unit} (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason / Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val milli = StockQuantity.parseToMilli(qtyStr)
                    if (milli == null || (!isPhysical && milli <= 0L)) {
                        error = "Enter a valid quantity"
                        return@Button
                    }
                    val costPaise = if (type == StockMovementType.ADD_STOCK) CurrencyFormatter.parseRupeesToPaise(costStr) else null
                    showAdjustType = null
                    onAdjustStock(type, milli, costPaise, reason.trim().takeIf { it.isNotEmpty() }, isPhysical)
                }) { Text("Save Movement") }
            },
            dismissButton = { TextButton(onClick = { showAdjustType = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefillPlannerScreen(
    state: BusinessWorkspaceState,
    onBack: () -> Unit,
    onCreateRefillPo: (supplierId: String, supplierName: String, items: List<PurchaseOrderItem>, notes: String?) -> Unit,
    onGoAddSupplier: () -> Unit
) {
    val suggestions = state.refillSuggestions
    val selectedIds = remember(suggestions) {
        mutableStateMapOf<String, Boolean>().apply {
            suggestions.forEach { put(it.product.id, true) }
        }
    }
    val customQtys = remember(suggestions) {
        mutableStateMapOf<String, String>().apply {
            suggestions.forEach {
                val whole = it.suggestedQtyMilli / 1000.0
                put(it.product.id, whole.toBigDecimal().stripTrailingZeros().toPlainString())
            }
        }
    }
    var selectedSupplier by remember(state.activeSuppliers) {
        mutableStateOf(state.activeSuppliers.firstOrNull())
    }
    var notes by remember { mutableStateOf("Auto-planned refill order") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Smart Refill Planner") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (suggestions.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.WarningAmber,
                        title = "No Refills Needed Right Now",
                        description = "All tracked products are at or above target stock (accounting for open purchase orders)."
                    )
                }
            } else {
                item {
                    KhataSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Select Supplier for Refill Order", style = MaterialTheme.typography.titleSmall)
                            if (state.activeSuppliers.isEmpty()) {
                                Text(
                                    "Add at least one supplier before generating a purchase order.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Button(onClick = onGoAddSupplier) { Text("Go to Suppliers") }
                            } else {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    state.activeSuppliers.forEach { sup ->
                                        FilterChip(
                                            selected = selectedSupplier?.id == sup.id,
                                            onClick = { selectedSupplier = sup },
                                            label = { Text(sup.name) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(suggestions, key = { it.product.id }) { sug ->
                    val checked = selectedIds[sug.product.id] == true
                    val qtyText = customQtys[sug.product.id] ?: "1"
                    KhataSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { selectedIds[sug.product.id] = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sug.product.name, style = MaterialTheme.typography.titleSmall)
                                    Text(sug.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (checked) {
                                OutlinedTextField(
                                    value = qtyText,
                                    onValueChange = { customQtys[sug.product.id] = it },
                                    label = { Text("Order Qty (${sug.product.unit}) @ ${CurrencyFormatter.formatInr(sug.product.purchaseCostPaise)}") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Order Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    val supplier = selectedSupplier
                    Button(
                        onClick = {
                            if (supplier == null) return@Button
                            val items = suggestions.mapNotNull { sug ->
                                if (selectedIds[sug.product.id] != true) return@mapNotNull null
                                val milli = StockQuantity.parseToMilli(customQtys[sug.product.id] ?: "") ?: return@mapNotNull null
                                if (milli <= 0L) return@mapNotNull null
                                PurchaseOrderItem(
                                    productId = sug.product.id,
                                    productName = sug.product.name,
                                    unit = sug.product.unit,
                                    orderedQtyMilli = milli,
                                    unitCostPaise = sug.product.purchaseCostPaise,
                                    lineTotalPaise = InventoryCostingEngine.computeValuePaise(milli, sug.product.purchaseCostPaise)
                                )
                            }
                            if (items.isNotEmpty()) {
                                onCreateRefillPo(supplier.id, supplier.name, items, notes.trim().takeIf { it.isNotEmpty() })
                                onBack()
                            }
                        },
                        enabled = supplier != null && selectedIds.values.any { it },
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("confirm_refill_po_btn")
                    ) {
                        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Confirm & Create Purchase Order")
                    }
                }
            }
            item { Spacer(Modifier.height(64.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddProductDialog(
    suppliers: List<Supplier>,
    defaultUnit: String,
    defaultMinMilli: Long,
    defaultTargetMilli: Long,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sku: String?,
        barcode: String?,
        category: String?,
        brand: String?,
        costPaise: Long,
        sellPaise: Long,
        taxBps: Long,
        openQtyMilli: Long,
        minQtyMilli: Long,
        targetQtyMilli: Long,
        unit: String,
        supId: String?,
        supName: String?,
        expiryMs: Long?,
        desc: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Groceries") }
    var brand by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(defaultUnit) }
    var costStr by remember { mutableStateOf("") }
    var sellStr by remember { mutableStateOf("") }
    var taxStr by remember { mutableStateOf("0") }
    var openingStr by remember { mutableStateOf("10") }
    var minStr by remember { mutableStateOf((defaultMinMilli / 1000L).toString()) }
    var targetStr by remember { mutableStateOf((defaultTargetMilli / 1000L).toString()) }
    var selectedSup by remember { mutableStateOf<Supplier?>(null) }
    var expiryMs by remember { mutableStateOf<Long?>(null) }
    var showExpiryPicker by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Catalog Product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Product Name *") },
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_product_name")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockQuantity.supportedUnits.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = it },
                        label = { Text("Cost (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellStr,
                        onValueChange = { sellStr = it },
                        label = { Text("Sell Price (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingStr,
                        onValueChange = { openingStr = it },
                        label = { Text("Opening Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStr,
                        onValueChange = { minStr = it },
                        label = { Text("Min Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetStr,
                        onValueChange = { targetStr = it },
                        label = { Text("Target") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxStr,
                        onValueChange = { taxStr = it },
                        label = { Text("GST %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Brand (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExpiryPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = expiryMs?.let { "Expiry: ${CurrencyFormatter.formatDate(it)}" } ?: "Set Expiry Date (Optional)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (expiryMs != null) {
                            TextButton(onClick = { expiryMs = null }) { Text("Clear") }
                        }
                    }
                }
                if (suppliers.isNotEmpty()) {
                    Text("Preferred Supplier (Optional)", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.forEach { sup ->
                            FilterChip(
                                selected = selectedSup?.id == sup.id,
                                onClick = { selectedSup = if (selectedSup?.id == sup.id) null else sup },
                                label = { Text(sup.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes / Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = "Product name is required"
                        return@Button
                    }
                    val costPaise = CurrencyFormatter.parseRupeesToPaise(costStr) ?: 0L
                    val sellPaise = CurrencyFormatter.parseRupeesToPaise(sellStr) ?: 0L
                    val taxBps = ((taxStr.toDoubleOrNull() ?: 0.0) * 100).toLong().coerceIn(0L, 5000L)
                    val openMilli = StockQuantity.parseToMilli(openingStr) ?: 0L
                    val minMilli = StockQuantity.parseToMilli(minStr) ?: defaultMinMilli
                    val targetMilli = StockQuantity.parseToMilli(targetStr) ?: defaultTargetMilli
                    onSave(
                        trimmed,
                        sku.trim().takeIf { it.isNotEmpty() },
                        barcode.trim().takeIf { it.isNotEmpty() },
                        category.trim().takeIf { it.isNotEmpty() },
                        brand.trim().takeIf { it.isNotEmpty() },
                        costPaise,
                        sellPaise,
                        taxBps,
                        openMilli,
                        minMilli,
                        targetMilli,
                        unit,
                        selectedSup?.id,
                        selectedSup?.name,
                        expiryMs,
                        description.trim().takeIf { it.isNotEmpty() }
                    )
                },
                modifier = Modifier.testTag("dialog_save_product_btn")
            ) { Text("Save Product") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showExpiryPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = expiryMs ?: (System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L)
        )
        DatePickerDialog(
            onDismissRequest = { showExpiryPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    expiryMs = pickerState.selectedDateMillis
                    showExpiryPicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showExpiryPicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
