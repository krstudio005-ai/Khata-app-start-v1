package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AccountSummary
import com.example.domain.Business
import com.example.domain.CurrencyFormatter
import com.example.domain.LicenseStatus
import com.example.domain.PaymentMethod
import com.example.domain.Product
import com.example.domain.ProductCsvEngine
import com.example.domain.StockQuantity
import com.example.domain.SupportedLanguage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.StatusChip
import com.example.ui.components.ThemeAndAccentCustomizationCard
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DukanStoreScreen(
    state: BusinessWorkspaceState,
    accountSummary: AccountSummary,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onSelectProduct: (String) -> Unit,
    onAddProduct: (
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
    ) -> Unit,
    onBulkImportProducts: (List<ProductCsvEngine.CsvProductRow>) -> Unit,
    onBulkUpdateProducts: (
        productIds: List<String>,
        categoryOverride: String?,
        minStockMilliOverride: Long?,
        sellingPricePaiseOverride: Long?
    ) -> Unit,
    onUpdateBusinessLogo: (String?) -> Unit,
    onUpdateBusinessSettings: (Map<String, Any?>) -> Unit = {},
    onUpdateAppearance: (themeMode: String?, accentPreset: String?, customHex: String?, density: String?) -> Unit = { _, _, _, _ -> },
    onSwitchBusiness: (String) -> Unit,
    onCreateBusiness: (
        businessName: String,
        ownerName: String,
        phone: String?,
        address: String?,
        gstin: String?,
        appDisplayName: String
    ) -> Unit,
    onNavigateSuppliers: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateExports: () -> Unit = {},
    onNavigateNewShop: () -> Unit = {}
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    val biz = state.activeBusiness ?: return

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var showAddProduct by remember { mutableStateOf(false) }
    var showCreateStore by remember { mutableStateOf(false) }
    var showEditShopDetails by remember { mutableStateOf(false) }

    // Bulk edit mode state
    var bulkEditMode by remember { mutableStateOf(false) }
    val selectedProductIds = remember { mutableStateMapOf<String, Boolean>() }
    var showBulkEditDialog by remember { mutableStateOf(false) }

    // CSV import preview state
    var parsedCsvPreview by remember { mutableStateOf<ProductCsvEngine.CsvImportResult?>(null) }

    val logoFile = remember(biz.logoUri) { LocalMediaAndBackupManager.resolveExistingLocalImage(biz.logoUri) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val prev = biz.logoUri
            LocalMediaAndBackupManager.copyPickedImageToAppStorage(context, uri, "logo_${biz.id}")
                .onSuccess { savedPath ->
                    LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, prev)
                    onUpdateBusinessLogo(savedPath)
                }
                .onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Could not save store logo.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    val createTemplateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(ProductCsvEngine.generateTemplateCsv().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Sample CSV template saved!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not save template.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportCatalogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(ProductCsvEngine.exportProductsToCsv(state.activeProducts).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Exported ${state.activeProducts.size} products to CSV!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not export catalog CSV.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                parsedCsvPreview = ProductCsvEngine.parseCsv(text)
            }.onFailure {
                Toast.makeText(context, "Unable to read CSV file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val categories = remember(state.activeProducts) {
        state.activeProducts.mapNotNull { it.category?.trim()?.takeIf { c -> c.isNotEmpty() } }
            .distinct()
            .sorted()
    }

    val filteredProducts = remember(state.activeProducts, search, selectedCategory) {
        state.activeProducts.filter { p ->
            val matchCat = selectedCategory == "ALL" || p.category.equals(selectedCategory, ignoreCase = true)
            val matchSearch = search.isBlank() ||
                p.name.contains(search, ignoreCase = true) ||
                (p.sku?.contains(search, ignoreCase = true) == true) ||
                (p.barcode?.contains(search, ignoreCase = true) == true) ||
                (p.brand?.contains(search, ignoreCase = true) == true)
            matchCat && matchSearch
        }
    }

    val licenseStatus = state.effectiveLicenseStatus
    val (licColor, licBg) = when (licenseStatus) {
        LicenseStatus.ACTIVE -> khataColors.collected to khataColors.collectedContainer
        LicenseStatus.DEMO -> khataColors.advance to khataColors.advanceContainer
        LicenseStatus.PENDING -> khataColors.warning to khataColors.warningContainer
        LicenseStatus.SUSPENDED -> khataColors.receivable to khataColors.receivableContainer
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Dukan & Catalog") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("dukan_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateSettings, modifier = Modifier.testTag("dukan_settings_btn")) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Store Settings")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            // Store Identity Banner
            KhataSurfaceCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable {
                                    logoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("dukan_logo_picker"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (logoFile != null) {
                                AsyncImage(
                                    model = logoFile,
                                    contentDescription = biz.businessName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Storefront,
                                    contentDescription = "Tap to set store logo",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = biz.businessName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                StatusChip(label = licenseStatus.label, textColor = licColor, containerColor = licBg)
                            }
                            Text(
                                text = listOfNotNull(
                                    biz.ownerName.takeIf { it.isNotBlank() },
                                    biz.phone,
                                    biz.gstin?.let { "GST: $it" }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!biz.address.isNullOrBlank()) {
                                Text(
                                    text = biz.address,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Multi-Business Switcher Row
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.businesses.forEach { b ->
                            FilterChip(
                                selected = b.id == biz.id,
                                onClick = { if (b.id != biz.id) onSwitchBusiness(b.id) },
                                label = { Text(b.businessName) }
                            )
                        }
                        OutlinedButton(
                            onClick = onNavigateNewShop,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("dukan_add_store_btn")
                        ) {
                            Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Store", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Products (${state.activeProducts.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("CSV Tools") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Store & License") }
                )
            }

            when (selectedTab) {
                0 -> {
                    // PRODUCTS CATALOG TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showAddProduct = true },
                                    modifier = Modifier.weight(1f).testTag("dukan_add_product_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Product")
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (bulkEditMode) {
                                            bulkEditMode = false
                                            selectedProductIds.clear()
                                        } else {
                                            bulkEditMode = true
                                        }
                                    },
                                    modifier = Modifier.testTag("dukan_bulk_edit_toggle")
                                ) {
                                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (bulkEditMode) "Done" else "Bulk Edit")
                                }
                            }
                        }

                        if (bulkEditMode) {
                            val checkedCount = selectedProductIds.values.count { it }
                            item {
                                KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "$checkedCount selected",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = {
                                                filteredProducts.forEach { selectedProductIds[it.id] = true }
                                            }) { Text("Select All") }
                                            Button(
                                                enabled = checkedCount > 0 && !isSubmitting,
                                                onClick = { showBulkEditDialog = true },
                                                modifier = Modifier.testTag("dukan_apply_bulk_edit_btn")
                                            ) { Text("Edit ($checkedCount)") }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                placeholder = { Text("Search catalog by name, SKU, barcode, brand...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("dukan_product_search")
                            )
                        }

                        if (categories.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedCategory == "ALL",
                                        onClick = { selectedCategory = "ALL" },
                                        label = { Text("All (${state.activeProducts.size})") }
                                    )
                                    categories.forEach { cat ->
                                        FilterChip(
                                            selected = selectedCategory == cat,
                                            onClick = { selectedCategory = cat },
                                            label = { Text(cat) }
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredProducts.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Inventory2,
                                    title = if (state.activeProducts.isEmpty()) "Optional Product Catalog" else "No Products Found",
                                    description = "You can run Khata and Bring Lists without adding products here, or add/import your full catalog via CSV for barcode billing and cost tracking.",
                                    actionLabel = "Add Product",
                                    onActionClick = { showAddProduct = true }
                                )
                            }
                        } else {
                            items(filteredProducts, key = { it.id }) { prod ->
                                val isChecked = selectedProductIds[prod.id] == true
                                KhataSurfaceCard(
                                    onClick = {
                                        if (bulkEditMode) {
                                            selectedProductIds[prod.id] = !isChecked
                                        } else {
                                            onSelectProduct(prod.id)
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (bulkEditMode) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { selectedProductIds[prod.id] = it }
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                listOfNotNull(
                                                    prod.category,
                                                    prod.sku?.let { "SKU $it" },
                                                    prod.barcode?.let { "BC $it" }
                                                ).joinToString(" • ").ifBlank { "Unit: ${prod.unit}" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                if (prod.sellingPricePaise > 0L) CurrencyFormatter.formatInr(prod.sellingPricePaise) else "—",
                                                style = AmountSmallStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                if (prod.quantityTracked) StockQuantity.format(prod.stockMilli, prod.unit) else "Untracked",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(64.dp)) }
                    }
                }

                1 -> {
                    // CSV IMPORT / EXPORT TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Bulk Product CSV Management", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Manage hundreds of shop products easily in Excel or Google Sheets. Download the sample template, fill your items, and import directly — 100% free and offline-safe.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { createTemplateLauncher.launch("khata_products_template.csv") },
                                        modifier = Modifier.fillMaxWidth().testTag("csv_download_template_btn")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Download Sample CSV Template")
                                    }
                                    Button(
                                        onClick = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                                        enabled = !isSubmitting,
                                        modifier = Modifier.fillMaxWidth().testTag("csv_import_btn")
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Import Products from CSV")
                                    }
                                    OutlinedButton(
                                        onClick = { exportCatalogLauncher.launch("khata_catalog_${biz.businessName.replace(" ", "_")}.csv") },
                                        enabled = state.activeProducts.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth().testTag("csv_export_btn")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Export Current Catalog (${state.activeProducts.size} items)")
                                    }
                                }
                            }
                        }

                        item {
                            KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Supported CSV Columns", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Name, Category, Brand, Unit, PurchaseCostINR, SellingPriceINR, StockQty, MinStockAlert, Barcode, SKU",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(64.dp)) }
                    }
                }

                2 -> {
                    // STORE & LICENSE TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = licColor)
                                            Text("Business License Status", style = MaterialTheme.typography.titleMedium)
                                        }
                                        StatusChip(label = licenseStatus.label, textColor = licColor, containerColor = licBg)
                                    }
                                    Text(
                                        text = when (licenseStatus) {
                                            LicenseStatus.ACTIVE -> "Your B2B business license is active and verified."
                                            LicenseStatus.DEMO -> "Running in Demo / Standard Workspace mode. Share your Business ID below with your administrator to activate a commercial B2B license."
                                            LicenseStatus.PENDING -> "License activation is pending review by your administrator."
                                            LicenseStatus.SUSPENDED -> "This workspace is currently suspended by your administrator. Existing records are preserved in read-only mode."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Active Business Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        StatusChip(
                                            label = state.effectiveBusinessMode.label,
                                            textColor = MaterialTheme.colorScheme.primary,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                    }
                                    Text(
                                        text = "Business mode is locked after onboarding to preserve plan integrity. Contact your administrator for an authorized mode change.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    state.businessLicense?.planName?.takeIf { it.isNotBlank() }?.let { plan ->
                                        Text("Plan: $plan", style = MaterialTheme.typography.labelMedium)
                                    }
                                    state.businessLicense?.note?.takeIf { it.isNotBlank() }?.let { note ->
                                        Text("Admin Note: $note", style = MaterialTheme.typography.bodySmall)
                                    }
                                    HorizontalDivider()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Business ID (for Admin Activation)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(biz.id, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        }
                                        IconButton(onClick = {
                                            copyToClipboard(context, "Business ID", biz.id)
                                        }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Business ID")
                                        }
                                    }
                                    if (!accountSummary.email.isNullOrBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Owner Account", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(accountSummary.email, style = MaterialTheme.typography.bodySmall)
                                            }
                                            IconButton(onClick = {
                                                copyToClipboard(context, "Account Email", accountSummary.email)
                                            }) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Email")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Shop Profile Details & Edit
                        item {
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Shop Profile Details", style = MaterialTheme.typography.titleMedium)
                                        OutlinedButton(
                                            onClick = { showEditShopDetails = true },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("dukan_edit_shop_btn")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                    }
                                    Text(
                                        listOfNotNull(
                                            biz.businessCategory?.let { "Category: $it" },
                                            biz.whatsappNumber?.let { "WhatsApp: $it" },
                                            listOfNotNull(biz.city, biz.state, biz.pinCode).takeIf { it.isNotEmpty() }?.joinToString(", "),
                                            biz.businessDescription
                                        ).joinToString("\n").ifBlank { "Tap Edit to add shop category, WhatsApp, city/PIN, GSTIN, and description." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Per-Shop Preferences (Language + Default Payment Method)
                        item {
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Shop Preferences", style = MaterialTheme.typography.titleMedium)
                                    Text("Default Reminder Language", style = MaterialTheme.typography.labelMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SupportedLanguage.entries.forEach { lang ->
                                            FilterChip(
                                                selected = biz.defaultLanguage == lang.code,
                                                onClick = { onUpdateBusinessSettings(mapOf("defaultLanguage" to lang.code)) },
                                                label = { Text(lang.nativeLabel) }
                                            )
                                        }
                                    }
                                    Text("Default Payment Method", style = MaterialTheme.typography.labelMedium)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CARD, PaymentMethod.CHEQUE).forEach { pm ->
                                            FilterChip(
                                                selected = biz.defaultPaymentMethod == pm.name,
                                                onClick = { onUpdateBusinessSettings(mapOf("defaultPaymentMethod" to pm.name)) },
                                                label = { Text(pm.label) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Per-Shop Theme & Accent Customization
                        item {
                            ThemeAndAccentCustomizationCard(
                                currentThemeMode = state.effectiveThemeMode,
                                currentAccentPreset = state.effectiveAccentPreset,
                                currentCustomHex = state.effectiveCustomAccentHex,
                                onThemeModeChange = { mode -> onUpdateAppearance(mode, null, null, null) },
                                onAccentPresetSelect = { preset, hex -> onUpdateAppearance(null, preset, hex, null) },
                                onResetDefault = { onUpdateAppearance("SYSTEM", AccentPreset.GREEN.name, null, null) },
                                scopeLabel = "Per-shop theme for ${biz.businessName}"
                            )
                        }

                        // Category Summary
                        item {
                            KhataSurfaceCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Product Categories (${categories.size})", style = MaterialTheme.typography.titleMedium)
                                    }
                                    if (categories.isEmpty()) {
                                        Text("Categories appear automatically as products are added or imported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        categories.forEach { cat ->
                                            val count = state.activeProducts.count { it.category.equals(cat, ignoreCase = true) }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedCategory = cat
                                                        selectedTab = 0
                                                    }
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(cat, style = MaterialTheme.typography.bodyMedium)
                                                Text("$count items", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quick Links
                        item {
                            KhataSurfaceCard(onClick = onNavigateExports) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text("Export Centre (PDF, CSV, MD, TXT, JSON)", style = MaterialTheme.typography.titleSmall)
                                            Text("Export statements, To-Buy checklists, stock & purchase reports", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }

                        item {
                            KhataSurfaceCard(onClick = onNavigateSuppliers) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text("Suppliers & Purchase Orders", style = MaterialTheme.typography.titleSmall)
                                            Text("${state.activeSuppliers.size} active suppliers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }

                        item {
                            KhataSurfaceCard(onClick = onNavigateSettings) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text("Store Details, Themes & Backup", style = MaterialTheme.typography.titleSmall)
                                            Text("Edit store name, GSTIN, invoice prefix, theme accent & JSON backup", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }

                        item { Spacer(Modifier.height(64.dp)) }
                    }
                }
            }
        }
    }

    if (showAddProduct) {
        AddProductDialog(
            suppliers = state.activeSuppliers,
            defaultUnit = biz.defaultUnit,
            defaultMinMilli = biz.defaultLowStockMilli,
            defaultTargetMilli = biz.defaultTargetStockMilli,
            onDismiss = { showAddProduct = false },
            onSave = { name, sku, barcode, cat, brand, cost, sell, tax, openQty, minQty, targetQty, unit, supId, supName, expiry, desc ->
                showAddProduct = false
                onAddProduct(name, sku, barcode, cat, brand, cost, sell, tax, openQty, minQty, targetQty, unit, supId, supName, expiry, desc)
            }
        )
    }

    if (showBulkEditDialog) {
        val ids = selectedProductIds.filterValues { it }.keys.toList()
        BulkEditProductsDialog(
            selectedCount = ids.size,
            isSubmitting = isSubmitting,
            onDismiss = { showBulkEditDialog = false },
            onApply = { cat, minMilli, sellPaise ->
                showBulkEditDialog = false
                bulkEditMode = false
                selectedProductIds.clear()
                onBulkUpdateProducts(ids, cat, minMilli, sellPaise)
            }
        )
    }

    parsedCsvPreview?.let { parsed ->
        AlertDialog(
            onDismissRequest = { parsedCsvPreview = null },
            title = { Text("CSV Import Preview") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Found ${parsed.rows.size} valid product rows ready to import (matching existing product names will be updated, new names created).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (parsed.errors.isNotEmpty()) {
                        Text("Skipped / Warnings (${parsed.errors.size}):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        parsed.errors.take(5).forEach { err ->
                            Text("• $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    parsed.rows.take(8).forEach { row ->
                        Text(
                            "• ${row.name} (${row.category ?: "General"}) — Sell ${CurrencyFormatter.formatInr(row.sellingPricePaise)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (parsed.rows.size > 8) {
                        Text("...and ${parsed.rows.size - 8} more items", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsed.rows.isNotEmpty() && !isSubmitting,
                    onClick = {
                        val rows = parsed.rows
                        parsedCsvPreview = null
                        onBulkImportProducts(rows)
                    }
                ) { Text("Import ${parsed.rows.size} Items") }
            },
            dismissButton = { TextButton(onClick = { parsedCsvPreview = null }) { Text("Cancel") } }
        )
    }

    if (showCreateStore) {
        CreateStoreQuickDialog(
            defaultOwner = biz.ownerName,
            isSubmitting = isSubmitting,
            onDismiss = { showCreateStore = false },
            onSave = { n, o, p, a, g ->
                showCreateStore = false
                onCreateBusiness(n, o, p, a, g, "Khata & Stock Manager")
            }
        )
    }

    if (showEditShopDetails) {
        EditShopDetailsDialog(
            business = biz,
            isSubmitting = isSubmitting,
            onDismiss = { showEditShopDetails = false },
            onSave = { updates ->
                showEditShopDetails = false
                onUpdateBusinessSettings(updates)
            }
        )
    }
}

@Composable
private fun EditShopDetailsDialog(
    business: Business,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (Map<String, Any?>) -> Unit
) {
    var shopName by remember { mutableStateOf(business.businessName) }
    var ownerName by remember { mutableStateOf(business.ownerName) }
    var phone by remember { mutableStateOf(business.phone ?: "") }
    var whatsapp by remember { mutableStateOf(business.whatsappNumber ?: "") }
    var address by remember { mutableStateOf(business.address ?: "") }
    var city by remember { mutableStateOf(business.city ?: "") }
    var stateName by remember { mutableStateOf(business.state ?: "") }
    var pinCode by remember { mutableStateOf(business.pinCode ?: "") }
    var category by remember { mutableStateOf(business.businessCategory ?: "") }
    var gstin by remember { mutableStateOf(business.gstin ?: "") }
    var description by remember { mutableStateOf(business.businessDescription ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Shop Details") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Street Address") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = pinCode, onValueChange = { pinCode = it }, label = { Text("PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.75f))
                }
                OutlinedTextField(value = stateName, onValueChange = { stateName = it }, label = { Text("State") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Business Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("GSTIN (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Shop Description") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && shopName.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        mapOf(
                            "businessName" to shopName.trim(),
                            "ownerName" to ownerName.trim().ifBlank { "Owner" },
                            "phone" to phone.trim().takeIf { it.isNotEmpty() },
                            "whatsappNumber" to whatsapp.trim().takeIf { it.isNotEmpty() },
                            "address" to address.trim().takeIf { it.isNotEmpty() },
                            "city" to city.trim().takeIf { it.isNotEmpty() },
                            "state" to stateName.trim().takeIf { it.isNotEmpty() },
                            "pinCode" to pinCode.trim().takeIf { it.isNotEmpty() },
                            "businessCategory" to category.trim().takeIf { it.isNotEmpty() },
                            "gstin" to gstin.trim().takeIf { it.isNotEmpty() },
                            "businessDescription" to description.trim().takeIf { it.isNotEmpty() }
                        )
                    )
                }
            ) { Text("Save Details") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BulkEditProductsDialog(
    selectedCount: Int,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onApply: (categoryOverride: String?, minStockMilliOverride: Long?, sellingPricePaiseOverride: Long?) -> Unit
) {
    var category by remember { mutableStateOf("") }
    var minStockStr by remember { mutableStateOf("") }
    var sellPriceStr by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk Edit $selectedCount Products") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Leave any field blank to keep each product's existing value unchanged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Set Category (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minStockStr,
                    onValueChange = { minStockStr = it },
                    label = { Text("Set Min Stock Alert Qty (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sellPriceStr,
                    onValueChange = { sellPriceStr = it },
                    label = { Text("Set Selling Price ₹ (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && (category.isNotBlank() || minStockStr.isNotBlank() || sellPriceStr.isNotBlank()),
                onClick = {
                    val cat = category.trim().takeIf { it.isNotEmpty() }
                    val minMilli = minStockStr.trim().takeIf { it.isNotEmpty() }?.let { StockQuantity.parseToMilli(it) }
                    val sellPaise = sellPriceStr.trim().takeIf { it.isNotEmpty() }?.let { CurrencyFormatter.parseRupeesToPaise(it) }
                    onApply(cat, minMilli, sellPaise)
                }
            ) { Text("Apply to All") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateStoreQuickDialog(
    defaultOwner: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String?, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf(defaultOwner) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Store") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; err = null },
                    label = { Text("Store / Dukan Name *") },
                    isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = owner,
                    onValueChange = { owner = it },
                    label = { Text("Owner Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { gstin = it.uppercase() },
                    label = { Text("GSTIN (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    if (name.isBlank()) {
                        err = "Enter a store name"
                        return@Button
                    }
                    onSave(
                        name.trim(),
                        owner.trim().ifBlank { "Owner" },
                        phone.trim().takeIf { it.isNotEmpty() },
                        address.trim().takeIf { it.isNotEmpty() },
                        gstin.trim().takeIf { it.isNotEmpty() }
                    )
                }
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
