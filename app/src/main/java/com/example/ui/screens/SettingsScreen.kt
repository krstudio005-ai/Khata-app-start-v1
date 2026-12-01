package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AccountLinkResult
import com.example.data.AccountSummary
import com.example.data.AuthValidation
import com.example.domain.PaymentMethod
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.ThemeAndAccentCustomizationCard
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.BusinessWorkspaceState
import com.example.util.LocalMediaAndBackupManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: BusinessWorkspaceState,
    accountSummary: AccountSummary,
    linkConflict: AccountLinkResult.ConflictAlreadyInUse?,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onSwitchBusiness: (String) -> Unit,
    onCreateBusiness: (String, String, String?, String?, String?, String) -> Unit,
    onUpdateBusinessSettings: (Map<String, Any?>) -> Unit,
    onUpdateBusinessLogo: (String?) -> Unit,
    onImportBackup: (LocalMediaAndBackupManager.ParsedBusinessBackup) -> Unit,
    onUpdateAppearance: (themeMode: String?, accentPreset: String?, customAccentHex: String?, densityMode: String?) -> Unit,
    onLinkGuestWithGoogle: () -> Unit,
    onLinkGuestWithEmail: (email: String, password: String, displayName: String?) -> Unit,
    onClearLinkConflict: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    val biz = state.activeBusiness
    val profile = state.userProfile

    var bizName by remember(biz?.id, biz?.businessName) { mutableStateOf(biz?.businessName ?: "") }
    var appDisplayName by remember(biz?.id, biz?.appDisplayName) { mutableStateOf(biz?.appDisplayName ?: "Khata & Stock Manager") }
    var ownerName by remember(biz?.id, biz?.ownerName) { mutableStateOf(biz?.ownerName ?: "") }
    var phone by remember(biz?.id, biz?.phone) { mutableStateOf(biz?.phone ?: "") }
    var address by remember(biz?.id, biz?.address) { mutableStateOf(biz?.address ?: "") }
    var gstin by remember(biz?.id, biz?.gstin) { mutableStateOf(biz?.gstin ?: "") }

    var invoicePrefix by remember(biz?.id, biz?.invoicePrefix) { mutableStateOf(biz?.invoicePrefix ?: "INV") }
    var defaultUnit by remember(biz?.id, biz?.defaultUnit) { mutableStateOf(biz?.defaultUnit ?: "pcs") }
    var defaultPaymentMethod by remember(biz?.id, biz?.defaultPaymentMethod) { mutableStateOf(biz?.defaultPaymentMethod ?: "CASH") }
    var allowNegativeStock by remember(biz?.id, biz?.allowNegativeStock) { mutableStateOf(biz?.allowNegativeStock ?: false) }
    var allowSaleDiscount by remember(biz?.id, biz?.allowSaleDiscount) { mutableStateOf(biz?.allowSaleDiscount ?: true) }
    var defaultTaxPct by remember(biz?.id, biz?.defaultTaxBps) {
        mutableStateOf(((biz?.defaultTaxBps ?: 0L) / 100.0).toBigDecimal().stripTrailingZeros().toPlainString())
    }
    var countryCode by remember(biz?.id, biz?.defaultCountryCode) { mutableStateOf(biz?.defaultCountryCode ?: "91") }
    var notificationsEnabled by remember(biz?.id, biz?.notificationsEnabled) { mutableStateOf(biz?.notificationsEnabled ?: true) }

    var customHex by remember(profile?.customAccentHex) { mutableStateOf(profile?.customAccentHex ?: "#0B6B4F") }
    var showCreateBizDialog by remember { mutableStateOf(false) }
    var showMwacHelp by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showLinkEmailDialog by remember { mutableStateOf(false) }
    var pendingImportBackup by remember { mutableStateOf<LocalMediaAndBackupManager.ParsedBusinessBackup?>(null) }

    // Android Photo Picker for Business Logo (zero storage permissions, device-local storage)
    val logoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val prevPath = biz?.logoUri
            LocalMediaAndBackupManager.copyPickedImageToAppStorage(context, uri, "logo_${biz?.id ?: "shop"}")
                .onSuccess { savedPath ->
                    LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, prevPath)
                    onUpdateBusinessLogo(savedPath)
                }
                .onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Unable to save logo.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    // SAF JSON Backup Export
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && biz != null) {
            val json = LocalMediaAndBackupManager.buildBusinessBackupJson(
                business = biz,
                customers = state.customers,
                products = state.products,
                suppliers = state.suppliers,
                expenses = state.expenses,
                templates = state.messageTemplates
            )
            LocalMediaAndBackupManager.writeTextToSafUri(context, uri, json)
                .onSuccess {
                    Toast.makeText(context, "Local JSON backup exported safely!", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Export failed.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    // SAF JSON Backup Import
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            LocalMediaAndBackupManager.readTextFromSafUri(context, uri)
                .fold(
                    onSuccess = { raw ->
                        LocalMediaAndBackupManager.parseAndValidateBackupJson(raw)
                            .onSuccess { parsed -> pendingImportBackup = parsed }
                            .onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Invalid backup JSON.", Toast.LENGTH_LONG).show()
                            }
                    },
                    onFailure = { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Unable to open file.", Toast.LENGTH_SHORT).show()
                    }
                )
        }
    }

    val existingLogoFile = remember(biz?.logoUri) {
        LocalMediaAndBackupManager.resolveExistingLocalImage(biz?.logoUri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Customization") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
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
            // 1. ACCOUNT, SECURITY & GUEST UPGRADE
            item {
                KhataSurfaceCard(
                    containerColor = if (accountSummary.isAnonymous) {
                        khataColors.warningContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Account & Security", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusChip(
                                label = accountSummary.providerKind.label,
                                textColor = if (accountSummary.isAnonymous) khataColors.warning else khataColors.collected,
                                containerColor = if (accountSummary.isAnonymous) khataColors.warningContainer else khataColors.collectedContainer
                            )
                        }

                        Text(
                            text = buildString {
                                append(accountSummary.displayName)
                                if (!accountSummary.email.isNullOrBlank()) {
                                    append("\n${accountSummary.email}")
                                }
                                append("\nAccount ID: …${accountSummary.uid.takeLast(8)}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (accountSummary.isAnonymous) {
                            Text(
                                text = "You are using a temporary Guest session. Link Google or Email & Password now to protect your shop data across devices — your exact Account ID and all existing khata, stock, and sales will be preserved.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onLinkGuestWithGoogle,
                                    enabled = !isSubmitting,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_link_google_button")
                                ) {
                                    Text("Link Google")
                                }
                                OutlinedButton(
                                    onClick = { showLinkEmailDialog = true },
                                    enabled = !isSubmitting,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_link_email_button")
                                ) {
                                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Link Email")
                                }
                            }
                        }

                        HorizontalDivider()

                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (accountSummary.isAnonymous) "Sign Out of Guest Session" else "Sign Out Safely")
                        }
                    }
                }
            }

            // 2. MULTI-BUSINESS, PROFILE & DEVICE-LOCAL LOGO
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Business Profile", style = MaterialTheme.typography.titleMedium)
                            }
                            TextButton(onClick = { showCreateBizDialog = true }) {
                                Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Shop")
                            }
                        }

                        // Device-Local Business Logo (Android Photo Picker -> filesDir/media)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (existingLogoFile != null) {
                                    AsyncImage(
                                        model = existingLogoFile,
                                        contentDescription = "Business Logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Storefront,
                                        contentDescription = "Default shop icon",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            logoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.testTag("settings_pick_logo_button")
                                    ) {
                                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (existingLogoFile != null) "Change Logo" else "Pick Logo")
                                    }
                                    if (biz?.logoUri != null) {
                                        IconButton(
                                            onClick = {
                                                LocalMediaAndBackupManager.deleteLocalImageIfOwned(context, biz.logoUri)
                                                onUpdateBusinessLogo(null)
                                            }
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove logo")
                                        }
                                    }
                                }
                                Text(
                                    text = "Stored locally on this device (₹0, no Firebase Storage). Not synced across devices.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (state.businesses.size > 1) {
                            Text("Switch Active Shop:", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.businesses.forEach { b ->
                                    FilterChip(
                                        selected = b.id == biz?.id,
                                        onClick = { onSwitchBusiness(b.id) },
                                        label = { Text(b.businessName) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = bizName,
                            onValueChange = { bizName = it },
                            label = { Text("Shop / Business Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = appDisplayName,
                            onValueChange = { appDisplayName = it },
                            label = { Text("Configurable App Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("Owner Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Shop Phone") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = gstin,
                                onValueChange = { gstin = it.uppercase() },
                                label = { Text("GSTIN") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Shop Address (shown on PDF statements & receipts)") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !isSubmitting && bizName.isNotBlank(),
                            onClick = {
                                onUpdateBusinessSettings(
                                    mapOf(
                                        "businessName" to bizName.trim(),
                                        "appDisplayName" to appDisplayName.trim().ifBlank { "Khata & Stock Manager" },
                                        "ownerName" to ownerName.trim().ifBlank { "Owner" },
                                        "phone" to phone.trim().takeIf { it.isNotEmpty() },
                                        "address" to address.trim().takeIf { it.isNotEmpty() },
                                        "gstin" to gstin.trim().takeIf { it.isNotEmpty() }
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_save_business_button")
                        ) { Text("Save Business Profile") }
                    }
                }
            }

            // 3. LOCAL BACKUP & RESTORE (SAF JSON)
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Local JSON Backup & Restore", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Export your active shop's customers, balances, products, suppliers, expenses, and WhatsApp templates to a local JSON file via Android Storage Access Framework, or restore a backup into a new shop workspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = biz != null && !isSubmitting,
                                onClick = {
                                    val slug = (biz?.businessName ?: "khata").filter { it.isLetterOrDigit() }.take(18).ifBlank { "khata" }
                                    exportBackupLauncher.launch("${slug}_backup.json")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_export_json_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                enabled = !isSubmitting,
                                onClick = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_import_json_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore JSON")
                            }
                        }
                        Text(
                            text = "Note: Device-local logo and product photos are not embedded in JSON backups.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. APPEARANCE & THEME (Per-Shop 7 Accent Presets + Custom HEX + Light/Dark/System)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemeAndAccentCustomizationCard(
                        currentThemeMode = state.effectiveThemeMode,
                        currentAccentPreset = state.effectiveAccentPreset,
                        currentCustomHex = state.effectiveCustomAccentHex,
                        onThemeModeChange = { mode -> onUpdateAppearance(mode, null, null, null) },
                        onAccentPresetSelect = { preset, hex -> onUpdateAppearance(null, preset, hex, null) },
                        onResetDefault = { onUpdateAppearance("SYSTEM", AccentPreset.GREEN.name, null, null) },
                        scopeLabel = biz?.let { "Saved for ${it.businessName}" } ?: "Saved for active shop"
                    )
                    KhataSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Layout Density", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("COMFORTABLE" to "Comfortable", "COMPACT" to "Compact").forEach { (d, label) ->
                                    FilterChip(
                                        selected = (profile?.densityMode ?: "COMFORTABLE").equals(d, ignoreCase = true),
                                        onClick = { onUpdateAppearance(null, null, null, d) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. OPERATIONS & COSTING
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Operations & Billing", style = MaterialTheme.typography.titleMedium)
                            }
                            TextButton(onClick = { showMwacHelp = true }) {
                                Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("MWAC Guide")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = invoicePrefix,
                                onValueChange = { invoicePrefix = it.uppercase() },
                                label = { Text("Invoice Prefix") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = defaultUnit,
                                onValueChange = { defaultUnit = it },
                                label = { Text("Default Unit") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = defaultTaxPct,
                                onValueChange = { defaultTaxPct = it },
                                label = { Text("Default GST %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = countryCode,
                                onValueChange = { countryCode = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Country Code") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Default Payment Mode", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CREDIT).forEach { pm ->
                                FilterChip(
                                    selected = defaultPaymentMethod == pm.name,
                                    onClick = { defaultPaymentMethod = pm.name },
                                    label = { Text(pm.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Allow Negative Stock on Sale", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Warn and allow billing even if on-hand stock hits zero",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = allowNegativeStock, onCheckedChange = { allowNegativeStock = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Allow Order Discounts on Counter", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = allowSaleDiscount, onCheckedChange = { allowSaleDiscount = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable Local Reminder Notifications", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = notificationsEnabled, onCheckedChange = { notificationsEnabled = it })
                        }

                        Button(
                            enabled = !isSubmitting,
                            onClick = {
                                val bps = ((defaultTaxPct.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceIn(0L, 5000L)
                                onUpdateBusinessSettings(
                                    mapOf(
                                        "invoicePrefix" to invoicePrefix.trim().ifBlank { "INV" },
                                        "defaultUnit" to defaultUnit.trim().ifBlank { "pcs" },
                                        "defaultPaymentMethod" to defaultPaymentMethod,
                                        "allowNegativeStock" to allowNegativeStock,
                                        "allowSaleDiscount" to allowSaleDiscount,
                                        "defaultTaxBps" to bps,
                                        "defaultCountryCode" to countryCode.ifBlank { "91" },
                                        "notificationsEnabled" to notificationsEnabled
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Operational Defaults") }
                    }
                }
            }

            // 6. ZERO-COST & SYNC TRANSPARENCY
            item {
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Zero-Cost & Sync Transparency", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "• Designed for ₹0 operation on Firebase Spark (no Cloud Billing, no Blaze upgrade, no Firebase Storage, no runtime AI APIs, no paid WhatsApp API).\n" +
                                "• Customers, ledgers, products, purchases, sales, expenses, templates, and reminders sync via Cloud Firestore within Spark quotas.\n" +
                                "• Business logos and product photos are stored strictly on this device via Android Photo Picker and are not cloud-synced.\n" +
                                "• WhatsApp reminders use free official wa.me Click-to-Chat drafts only — you always review and tap Send manually.\n" +
                                "• Reports & JSON backups use Android FileProvider and Storage Access Framework with zero storage permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    if (showLinkEmailDialog) {
        LinkEmailDialog(
            defaultDisplayName = accountSummary.displayName.takeUnless { it == "Guest Merchant" } ?: "",
            isSubmitting = isSubmitting,
            onDismiss = { showLinkEmailDialog = false },
            onConfirm = { email, password, name ->
                showLinkEmailDialog = false
                onLinkGuestWithEmail(email, password, name)
            }
        )
    }

    linkConflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = onClearLinkConflict,
            title = { Text("${conflict.providerLabel} Account Already Exists") },
            text = {
                Text(
                    text = conflict.message,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearLinkConflict()
                        val slug = (biz?.businessName ?: "guest_shop").filter { it.isLetterOrDigit() }.take(18).ifBlank { "guest_shop" }
                        exportBackupLauncher.launch("${slug}_backup.json")
                    }
                ) { Text("Export JSON Backup") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onClearLinkConflict) { Text("Keep Guest") }
                    TextButton(
                        onClick = {
                            onClearLinkConflict()
                            onSignOut()
                        }
                    ) { Text("Switch Account", color = MaterialTheme.colorScheme.error) }
                }
            }
        )
    }

    pendingImportBackup?.let { parsed ->
        AlertDialog(
            onDismissRequest = { pendingImportBackup = null },
            title = { Text("Restore Backup into New Shop?") },
            text = {
                Text(
                    "Shop: ${parsed.businessName}\n" +
                        "Customers: ${parsed.customers.size}\n" +
                        "Products: ${parsed.products.size}\n" +
                        "Suppliers: ${parsed.suppliers.size}\n" +
                        "Expenses: ${parsed.expenses.size}\n" +
                        "Templates: ${parsed.templates.size}\n\n" +
                        "This creates a new shop named \"${parsed.businessName} (Restored)\" so your existing shops are never overwritten.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        val toRestore = parsed
                        pendingImportBackup = null
                        onImportBackup(toRestore)
                    }
                ) { Text("Restore Shop") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportBackup = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateBizDialog) {
        CreateAnotherBusinessDialog(
            defaultOwnerName = profile?.displayName ?: accountSummary.displayName,
            isSubmitting = isSubmitting,
            onDismiss = { showCreateBizDialog = false },
            onCreate = { n, o, p, a, g, d ->
                onCreateBusiness(n, o, p, a, g, d)
                showCreateBizDialog = false
            }
        )
    }

    if (showMwacHelp) {
        AlertDialog(
            onDismissRequest = { showMwacHelp = false },
            title = { Text("Moving Weighted-Average Costing (MWAC)") },
            text = {
                Text(
                    "Whenever accepted stock arrives from a Purchase Order or Add Stock receipt:\n\n" +
                        "New Avg Cost = (Existing Stock × Old Avg Cost + New Qty × New Unit Cost) ÷ (Existing Stock + New Qty)\n\n" +
                        "• Damaged or rejected delivery quantities never enter sellable stock or distort your unit cost.\n" +
                        "• When you sell an item, Cost of Goods Sold (COGS) is snapshotted at that product's current average cost so historical profit stays accurate even if supplier prices change later.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showMwacHelp = false }) { Text("Got It") }
            }
        )
    }

    if (showSignOutConfirm) {
        if (accountSummary.isAnonymous) {
            AlertDialog(
                onDismissRequest = { showSignOutConfirm = false },
                title = { Text("Guest Account Not Saved Yet") },
                text = {
                    Text(
                        "You are currently signed in as a temporary Guest. If you sign out before linking Google or Email & Password, you will not be able to sign back into this guest session later.\n\n" +
                            "Your records will not be automatically deleted, and you can link an account or export a local JSON backup right now.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showSignOutConfirm = false
                            showLinkEmailDialog = true
                        }
                    ) { Text("Link Email First") }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
                        TextButton(
                            onClick = {
                                showSignOutConfirm = false
                                onSignOut()
                            }
                        ) { Text("Sign Out Anyway", color = MaterialTheme.colorScheme.error) }
                    }
                }
            )
        } else {
            ConfirmActionDialog(
                title = "Sign Out?",
                message = "Your business data remains safely stored in Cloud Firestore under your ${accountSummary.providerKind.label}. You can sign back in anytime.",
                confirmLabel = "Sign Out",
                isDestructive = true,
                onConfirm = {
                    showSignOutConfirm = false
                    onSignOut()
                },
                onDismiss = { showSignOutConfirm = false }
            )
        }
    }
}

@Composable
private fun LinkEmailDialog(
    defaultDisplayName: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (email: String, password: String, displayName: String?) -> Unit
) {
    var displayName by remember { mutableStateOf(defaultDisplayName) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Guest Account with Email") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Links an Email & Password login to your current Guest UID so all existing shop records stay right where they are.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; err = null },
                    label = { Text("Email Address *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; err = null },
                    label = { Text("Password (min 6 chars) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) {
                    Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val eErr = AuthValidation.validateEmail(email)
                    if (eErr != null) {
                        err = eErr
                        return@Button
                    }
                    val pErr = AuthValidation.validatePassword(password, isSignUp = true)
                    if (pErr != null) {
                        err = pErr
                        return@Button
                    }
                    onConfirm(email.trim(), password, displayName.trim().takeIf { it.isNotEmpty() })
                }
            ) { Text("Link Account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateAnotherBusinessDialog(
    defaultOwnerName: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, String?, String?, String?, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf(defaultOwnerName) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Another Business") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; err = null },
                    label = { Text("Business Name *") },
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
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    singleLine = true,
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
                        err = "Business name is required"
                        return@Button
                    }
                    onCreate(
                        name.trim(),
                        owner.trim().ifBlank { "Owner" },
                        phone.trim().takeIf { it.isNotEmpty() },
                        address.trim().takeIf { it.isNotEmpty() },
                        gstin.trim().takeIf { it.isNotEmpty() },
                        "Khata & Stock Manager"
                    )
                }
            ) { Text("Create Shop") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
