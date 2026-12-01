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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.AccountSummary
import com.example.domain.CurrencyFormatter
import com.example.domain.LicenseStatus
import com.example.domain.PurchaseStatus
import com.example.domain.StockQuantity
import com.example.ui.components.HeroGradientCard
import com.example.ui.components.HomeThemeModeToggleButton
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.MetricTileCard
import com.example.ui.components.QuickActionPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmountHeroStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.LocalKhataSpacing
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

/**
 * MODE A — STOCK MANAGEMENT HOME DASHBOARD.
 * Strictly focused on inventory health, restocking, suppliers, purchases, and expenses.
 * Contains ZERO Udhaar, customer credit, or Khata widgets/shortcuts.
 */
@Composable
fun StockOnlyDashboardScreen(
    state: BusinessWorkspaceState,
    accountSummary: AccountSummary,
    guestBannerDismissed: Boolean,
    onSelectThemeMode: (String) -> Unit,
    onOpenDukan: () -> Unit,
    onOpenStock: () -> Unit,
    onOpenAddToBring: () -> Unit,
    onOpenPurchases: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenExports: () -> Unit,
    onSelectProduct: (String) -> Unit,
    onOpenGuestUpgrade: () -> Unit,
    onDismissGuestBanner: () -> Unit,
    onResumeAfterQuotaPause: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val spacing = LocalKhataSpacing.current
    val biz = state.activeBusiness ?: return

    val logoFile = remember(biz.logoUri) { LocalMediaAndBackupManager.resolveExistingLocalImage(biz.logoUri) }
    val pendingPos = remember(state.purchases) {
        state.purchases.filter {
            it.status == PurchaseStatus.PENDING.name || it.status == PurchaseStatus.PARTIALLY_RECEIVED.name
        }
    }
    val stockValuationPaise = remember(state.activeProducts) {
        state.activeProducts.sumOf { prod ->
            (prod.stockMilli.coerceAtLeast(0L) * prod.purchaseCostPaise) / 1000L
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("stock_only_dashboard"),
        contentPadding = PaddingValues(horizontal = spacing.screenPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. HEADER: SHOP IDENTITY + THEME SWITCH + EXPORT BUTTON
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
                        .testTag("stock_home_store_profile_button"),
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
                                contentDescription = "Shop Profile",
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
                                contentDescription = "Open Shop Hub",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusChip(
                                label = "Stock Mode",
                                textColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                            val lic = state.effectiveLicenseStatus
                            if (lic == LicenseStatus.SUSPENDED) {
                                StatusChip(
                                    label = lic.label,
                                    textColor = khataColors.receivable,
                                    containerColor = khataColors.receivableContainer
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HomeThemeModeToggleButton(
                        currentThemeMode = state.effectiveThemeMode,
                        onSelectThemeMode = onSelectThemeMode
                    )
                    IconButton(
                        onClick = onOpenExports,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("stock_home_export_btn")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "Export Stock Reports")
                    }
                }
            }
        }

        // Suspended workspace warning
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
                                state.businessLicense?.note ?: biz.licenseNote ?: "Writes are paused for this store. Existing records remain viewable.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Spark Quota Banner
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

        // Guest Upgrade Banner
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
                                "Link Google or Email anytime to keep your inventory safe across devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Button(onClick = onOpenGuestUpgrade, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                Text("Save")
                            }
                            TextButton(onClick = onDismissGuestBanner, contentPadding = PaddingValues(0.dp)) {
                                Text("Later", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 2. STOCK HERO OVERVIEW CARD
        item {
            HeroGradientCard(modifier = Modifier.testTag("stock_hero_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Stock Catalogue",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "${state.activeProducts.size} Products",
                                style = AmountHeroStyle,
                                color = Color.White
                            )
                            if (stockValuationPaise > 0L) {
                                Text(
                                    text = "Est. Cost Valuation: ${CurrencyFormatter.formatInr(stockValuationPaise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            } else {
                                Text(
                                    text = "Add cost prices in catalogue to track valuation",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.clickable(onClick = onOpenAddToBring).testTag("stock_hero_add_bring_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("To Bring", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenStock)) {
                            Text("To Buy List", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            Text("${state.pendingRestockItems.size} pending", style = AmountSmallStyle, color = Color(0xFFFDE68A))
                        }
                        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenStock)) {
                            Text("Low / Out", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            Text("${state.lowStockProducts.size} / ${state.outOfStockProducts.size}", style = AmountSmallStyle, color = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenPurchases), horizontalAlignment = Alignment.End) {
                            Text("Open POs", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            Text("${pendingPos.size}", style = AmountSmallStyle, color = Color.White)
                        }
                    }
                }
            }
        }

        // 3. SIX STOCK-FOCUSED QUICK ACTIONS
        item {
            KhataSurfaceCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickActionPill(
                        label = "Add To Bring",
                        icon = Icons.Rounded.AddShoppingCart,
                        tint = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenAddToBring,
                        testTagName = "stock_qa_to_bring"
                    )
                    QuickActionPill(
                        label = "Record Purchase",
                        icon = Icons.Rounded.LocalShipping,
                        tint = khataColors.collected,
                        containerColor = khataColors.collectedContainer,
                        onClick = onOpenPurchases,
                        testTagName = "stock_qa_purchase"
                    )
                    QuickActionPill(
                        label = "Adjust Stock",
                        icon = Icons.Rounded.Tune,
                        tint = khataColors.warning,
                        containerColor = khataColors.warningContainer,
                        onClick = onOpenStock,
                        testTagName = "stock_qa_adjust"
                    )
                    QuickActionPill(
                        label = "Products",
                        icon = Icons.Rounded.Inventory2,
                        tint = MaterialTheme.colorScheme.tertiary,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        onClick = onOpenDukan,
                        testTagName = "stock_qa_products"
                    )
                    QuickActionPill(
                        label = "Expenses",
                        icon = Icons.Rounded.ReceiptLong,
                        tint = khataColors.receivable,
                        containerColor = khataColors.receivableContainer,
                        onClick = onOpenExpenses,
                        testTagName = "stock_qa_expenses"
                    )
                    QuickActionPill(
                        label = "Export Stock",
                        icon = Icons.Rounded.FileDownload,
                        tint = MaterialTheme.colorScheme.secondary,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onOpenExports,
                        testTagName = "stock_qa_export"
                    )
                }
            }
        }

        // 4. STOCK HEALTH METRIC TILES
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Stock Health Overview",
                    actionLabel = "Open Stock",
                    onActionClick = onOpenStock
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTileCard(
                        title = "Low Stock",
                        value = "${state.lowStockProducts.size}",
                        subtitle = "Below min threshold",
                        icon = Icons.Rounded.WarningAmber,
                        tint = khataColors.warning,
                        tintBg = khataColors.warningContainer,
                        onClick = onOpenStock,
                        modifier = Modifier.weight(1f).testTag("stock_metric_low")
                    )
                    MetricTileCard(
                        title = "Out of Stock",
                        value = "${state.outOfStockProducts.size}",
                        subtitle = "Needs immediate refill",
                        icon = Icons.Rounded.RemoveShoppingCart,
                        tint = khataColors.receivable,
                        tintBg = khataColors.receivableContainer,
                        onClick = onOpenStock,
                        modifier = Modifier.weight(1f).testTag("stock_metric_out")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTileCard(
                        title = "Expiring Soon",
                        value = "${state.expiringProducts.size}",
                        subtitle = "Within 30 days",
                        icon = Icons.Rounded.EventBusy,
                        tint = khataColors.warning,
                        tintBg = khataColors.warningContainer,
                        onClick = onOpenStock,
                        modifier = Modifier.weight(1f).testTag("stock_metric_expiring")
                    )
                    MetricTileCard(
                        title = "Month Expenses",
                        value = CurrencyFormatter.formatInr(state.expensesThisMonthPaise),
                        subtitle = "${state.suppliers.size} suppliers active",
                        icon = Icons.Rounded.ReceiptLong,
                        tint = MaterialTheme.colorScheme.primary,
                        tintBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenExpenses,
                        modifier = Modifier.weight(1f).testTag("stock_metric_expenses")
                    )
                }
            }
        }

        // 5. PENDING RESTOCKING CHECKLIST PREVIEW
        item {
            KhataSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Restock / To-Buy Checklist",
                        subtitle = "${state.pendingRestockItems.size} items pending",
                        actionLabel = "Export",
                        onActionClick = onOpenExports
                    )
                    if (state.pendingRestockItems.isEmpty()) {
                        Text(
                            text = "Your To-Buy list is clear! Tap 'Add To Bring' whenever you notice an item running low.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.pendingRestockItems.take(5).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenStock)
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.supplierName ?: "Any supplier",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val remQty = item.remainingQtyMilli ?: item.requestedQtyMilli
                                StatusChip(
                                    label = if (remQty != null) StockQuantity.format(remQty, item.unit ?: "pcs") else "Needed",
                                    textColor = khataColors.warning,
                                    containerColor = khataColors.warningContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. RECENT STOCK MOVEMENTS & PURCHASES
        item {
            KhataSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Recent Stock & Purchase Activity",
                        actionLabel = "Purchases",
                        onActionClick = onOpenPurchases
                    )
                    val recentMovements = state.inventoryMovements.take(4)
                    val recentPos = state.purchases.take(3)
                    if (recentMovements.isEmpty() && recentPos.isEmpty()) {
                        Text(
                            text = "Recent stock adjustments, purchases, and supplier deliveries will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        recentMovements.forEach { mv ->
                            val mvDateMs = mv.createdAt?.seconds?.times(1000L) ?: System.currentTimeMillis()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectProduct(mv.productId) }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mv.productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${mv.movementType.replace('_', ' ')} • ${CurrencyFormatter.formatDate(mvDateMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val isIn = mv.deltaMilli >= 0L
                                Text(
                                    text = "${if (isIn) "+" else ""}${StockQuantity.formatQty(mv.deltaMilli)}",
                                    style = AmountSmallStyle,
                                    color = if (isIn) khataColors.collected else khataColors.receivable
                                )
                            }
                        }
                        recentPos.forEach { po ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenPurchases)
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("PO ${po.orderNumber} • ${po.supplierName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${po.status} • ${CurrencyFormatter.formatDate(po.orderDateEpochMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatInr(po.totalPaise),
                                    style = AmountSmallStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
