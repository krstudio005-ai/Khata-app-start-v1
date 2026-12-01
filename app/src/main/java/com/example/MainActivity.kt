package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.KhataOperationsRepository
import com.example.data.KhataRepository
import com.example.data.LocalAppPrefs
import com.example.data.LocalPreferencesRepository
import com.example.data.configureAppCheck
import com.example.ui.screens.AuthWelcomeScreen
import com.example.ui.screens.CommsAndRemindersScreen
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.DukanStoreScreen
import com.example.ui.screens.ExistingBusinessModeMigrationScreen
import com.example.ui.screens.ExpensesRedesignScreen
import com.example.ui.screens.ExportCentreScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.KhataScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.screens.RefillPlannerScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopOnboardingScreen
import com.example.ui.screens.StockOnlyDashboardScreen
import com.example.ui.screens.SuppliersAndPurchasesScreen
import com.example.ui.screens.signOutWithCleanup
import com.example.ui.theme.KhataStockTheme
import com.example.ui.viewmodel.KhataViewModel
import com.example.worker.EXTRA_NAV_DESTINATION
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore

object Routes {
    const val HOME = "home"
    const val DUKAN = "dukan"
    const val NEW_SHOP = "dukan/new_shop"
    const val KHATA = "khata"
    const val KHATA_ADD = "khata?add=true"
    const val CUSTOMER_DETAIL = "khata/{customerId}"
    const val STOCK = "stock"
    const val STOCK_ADD = "stock?add=true"
    const val PRODUCT_DETAIL = "stock/{productId}"
    const val REFILL = "stock/refill"
    const val EXPENSES = "expenses"
    const val EXPENSES_ADD = "expenses?add=true"
    const val MORE = "more"
    const val SALES = "more/sales"
    const val SUPPLIERS = "more/suppliers"
    const val REPORTS = "more/reports"
    const val EXPORT_CENTRE = "more/exports"
    const val COMMS = "more/comms"
    const val SETTINGS = "more/settings"

    fun customerDetail(customerId: String) = "khata/$customerId"
    fun productDetail(productId: String) = "stock/$productId"

    fun parentTabFor(route: String, isStockOnly: Boolean = false): String {
        val base = route.substringBefore("?")
        if (isStockOnly) {
            return when {
                base == HOME || base == DUKAN || base == NEW_SHOP -> HOME
                base.startsWith("stock") || base.startsWith("inventory") -> STOCK
                base == SUPPLIERS -> SUPPLIERS
                base.startsWith("expenses") -> EXPENSES
                else -> MORE
            }
        }
        return when {
            base == HOME || base == DUKAN || base == NEW_SHOP -> HOME
            base.startsWith("khata") -> KHATA
            base.startsWith("stock") || base.startsWith("inventory") -> STOCK
            base.startsWith("expenses") -> EXPENSES
            else -> MORE
        }
    }

    fun normalizeDeepLink(raw: String): String = when (raw) {
        "inventory" -> STOCK
        "inventory/refill" -> REFILL
        "more/expenses" -> EXPENSES
        "sales" -> SALES
        else -> raw
    }
}

private data class PrimaryNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val UdhaarAndStockNavItems = listOf(
    PrimaryNavItem(Routes.HOME, "Home", Icons.Rounded.Home, "nav_home"),
    PrimaryNavItem(Routes.KHATA, "Khata", Icons.Rounded.AccountBalanceWallet, "nav_khata"),
    PrimaryNavItem(Routes.STOCK, "Stock", Icons.Rounded.Inventory2, "nav_stock"),
    PrimaryNavItem(Routes.EXPENSES, "Expenses", Icons.Rounded.ReceiptLong, "nav_expenses"),
    PrimaryNavItem(Routes.MORE, "More", Icons.Rounded.GridView, "nav_more")
)

private val StockOnlyNavItems = listOf(
    PrimaryNavItem(Routes.HOME, "Home", Icons.Rounded.Home, "nav_home"),
    PrimaryNavItem(Routes.STOCK, "Stock", Icons.Rounded.Inventory2, "nav_stock"),
    PrimaryNavItem(Routes.SUPPLIERS, "Purchases", Icons.Rounded.LocalShipping, "nav_purchases"),
    PrimaryNavItem(Routes.EXPENSES, "Expenses", Icons.Rounded.ReceiptLong, "nav_expenses"),
    PrimaryNavItem(Routes.MORE, "More", Icons.Rounded.GridView, "nav_more")
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CRITICAL: Initialize Firebase App Check FIRST before any Firestore access.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val initialDeepLink = intent?.getStringExtra(EXTRA_NAV_DESTINATION)

        setContent {
            val context = LocalContext.current
            val localPrefsRepo = remember(context) { LocalPreferencesRepository(context.applicationContext) }
            val localPrefs by localPrefsRepo.prefsFlow.collectAsStateWithLifecycle(initialValue = LocalAppPrefs())

            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            if (currentUser == null) {
                KhataStockTheme(
                    themeMode = localPrefs.themeMode,
                    accentPresetKey = localPrefs.accentPreset,
                    customAccentHex = localPrefs.customAccentHex.takeIf { it.isNotBlank() },
                    densityMode = localPrefs.densityMode
                ) {
                    AuthWelcomeScreen(
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        }
                    )
                }
            } else {
                val user = currentUser!!
                key(user.uid) {
                    AuthenticatedAppHost(
                        user = user,
                        localPrefsRepo = localPrefsRepo,
                        localPrefs = localPrefs,
                        initialDeepLink = initialDeepLink
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedAppHost(
    user: FirebaseUser,
    localPrefsRepo: LocalPreferencesRepository,
    localPrefs: LocalAppPrefs,
    initialDeepLink: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: KhataViewModel = viewModel(
        key = user.uid,
        factory = remember(user.uid) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val databaseId = context.getString(R.string.firestore_database_id)
                    val db = Firebase.firestore(databaseId)
                    val repo = KhataRepository(db = db, auth = Firebase.auth)
                    val ops = KhataOperationsRepository(base = repo)
                    val initialName = user.displayName?.takeIf { it.isNotBlank() }
                        ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                        ?: if (user.isAnonymous) "Guest Merchant" else "Merchant"
                    return KhataViewModel(
                        repository = repo,
                        ops = ops,
                        localPrefs = localPrefsRepo,
                        currentUserId = user.uid,
                        userDisplayName = initialName,
                        userEmail = user.email
                    ) as T
                }
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val accountSummary by viewModel.accountSummary.collectAsStateWithLifecycle()
    val guestBannerDismissed by viewModel.guestBannerDismissed.collectAsStateWithLifecycle()
    val linkConflict by viewModel.linkConflict.collectAsStateWithLifecycle()

    val profile = uiState.userProfile
    val themeMode = if (uiState.activeBusiness != null) uiState.effectiveThemeMode else (profile?.themeMode ?: localPrefs.themeMode)
    val accentPreset = if (uiState.activeBusiness != null) uiState.effectiveAccentPreset else (profile?.accentPreset ?: localPrefs.accentPreset)
    val customHex = if (uiState.activeBusiness != null) uiState.effectiveCustomAccentHex else (profile?.customAccentHex ?: localPrefs.customAccentHex.takeIf { it.isNotBlank() })
    val densityMode = profile?.densityMode ?: localPrefs.densityMode

    KhataStockTheme(
        themeMode = themeMode,
        accentPresetKey = accentPreset,
        customAccentHex = customHex,
        densityMode = densityMode
    ) {
        when {
            uiState.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Syncing your shop workspace...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            uiState.activeBusiness == null -> {
                ShopOnboardingScreen(
                    defaultOwnerName = accountSummary.displayName.takeUnless { it == "Guest Merchant" } ?: "Owner",
                    planPricing = uiState.planPricing,
                    isSubmitting = isSubmitting,
                    errorMessage = bannerMessage ?: uiState.error,
                    canCancel = false,
                    onCreateBusiness = { name, owner, mode, phone, wa, addr, city, stateName, pin, cat, gstin, desc, logo, lang ->
                        viewModel.createBusiness(
                            businessName = name,
                            ownerName = owner,
                            phone = phone,
                            address = addr,
                            gstin = gstin,
                            businessMode = mode,
                            whatsappNumber = wa,
                            city = city,
                            state = stateName,
                            pinCode = pin,
                            businessCategory = cat,
                            businessDescription = desc,
                            logoUri = logo,
                            defaultLanguage = lang
                        )
                    }
                )
            }

            uiState.needsModeMigration -> {
                ExistingBusinessModeMigrationScreen(
                    business = uiState.activeBusiness!!,
                    planPricing = uiState.planPricing,
                    isSubmitting = isSubmitting,
                    errorMessage = bannerMessage ?: uiState.error,
                    onConfirmMode = { mode ->
                        viewModel.confirmLegacyBusinessMode(mode)
                    }
                )
            }

            else -> {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                val isStockOnly = uiState.isStockOnlyMode
                val primaryNavItems = if (isStockOnly) StockOnlyNavItems else UdhaarAndStockNavItems

                LaunchedEffect(bannerMessage) {
                    val msg = bannerMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearBanner()
                }

                LaunchedEffect(initialDeepLink, isStockOnly) {
                    if (!initialDeepLink.isNullOrBlank()) {
                        val dest = Routes.normalizeDeepLink(initialDeepLink)
                        val blocked = isStockOnly && (dest.startsWith("khata") || dest == Routes.COMMS)
                        if (!blocked) {
                            runCatching { navController.navigate(dest) }
                        }
                    }
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
                val activeParentTab = Routes.parentTabFor(currentRoute, isStockOnly)

                LaunchedEffect(isStockOnly, currentRoute) {
                    if (isStockOnly && (currentRoute.startsWith("khata") || currentRoute == Routes.COMMS)) {
                        navController.navigate(Routes.HOME) {
                            popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }

                fun navigatePrimaryTab(route: String) {
                    val alreadyInTab = activeParentTab == route
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = !alreadyInTab
                        }
                        launchSingleTop = true
                        restoreState = !alreadyInTab
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail) {
                            NavigationRail {
                                Spacer(Modifier.height(12.dp))
                                primaryNavItems.forEach { item ->
                                    val selected = activeParentTab == item.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigatePrimaryTab(item.route) },
                                        icon = { Icon(item.icon, contentDescription = item.label) },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        Scaffold(
                            modifier = Modifier.weight(1f),
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar {
                                        primaryNavItems.forEach { item ->
                                            val selected = activeParentTab == item.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigatePrimaryTab(item.route) },
                                                icon = { Icon(item.icon, contentDescription = item.label) },
                                                label = { Text(item.label) },
                                                modifier = Modifier.testTag(item.testTag)
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = Routes.HOME,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .consumeWindowInsets(innerPadding)
                            ) {
                                composable(Routes.HOME) {
                                    if (isStockOnly) {
                                        StockOnlyDashboardScreen(
                                            state = uiState,
                                            accountSummary = accountSummary,
                                            guestBannerDismissed = guestBannerDismissed,
                                            onSelectThemeMode = { mode -> viewModel.updateAppearance(themeMode = mode) },
                                            onOpenDukan = { navController.navigate(Routes.DUKAN) },
                                            onOpenStock = { navigatePrimaryTab(Routes.STOCK) },
                                            onOpenAddToBring = { navController.navigate(Routes.STOCK_ADD) },
                                            onOpenPurchases = { navigatePrimaryTab(Routes.SUPPLIERS) },
                                            onOpenExpenses = { navigatePrimaryTab(Routes.EXPENSES) },
                                            onOpenExports = { navController.navigate(Routes.EXPORT_CENTRE) },
                                            onSelectProduct = { id -> navController.navigate(Routes.productDetail(id)) },
                                            onOpenGuestUpgrade = { navController.navigate(Routes.SETTINGS) },
                                            onDismissGuestBanner = viewModel::dismissGuestBanner,
                                            onResumeAfterQuotaPause = viewModel::resumeAfterQuotaPause
                                        )
                                    } else {
                                        HomeDashboardScreen(
                                            state = uiState,
                                            accountSummary = accountSummary,
                                            guestBannerDismissed = guestBannerDismissed,
                                            isSubmitting = isSubmitting,
                                            onOpenDukan = { navController.navigate(Routes.DUKAN) },
                                            onOpenKhata = { navigatePrimaryTab(Routes.KHATA) },
                                            onOpenAddCustomer = { navController.navigate(Routes.KHATA_ADD) },
                                            onOpenStockToBring = { navController.navigate(Routes.STOCK_ADD) },
                                            onOpenExpenses = { navigatePrimaryTab(Routes.EXPENSES) },
                                            onOpenAddExpense = { navController.navigate(Routes.EXPENSES_ADD) },
                                            onOpenReports = { navController.navigate(Routes.REPORTS) },
                                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                            onSelectCustomer = { id -> navController.navigate(Routes.customerDetail(id)) },
                                            onQuickCustomerTx = { custId, type, amount, desc, method ->
                                                viewModel.recordCustomerTx(custId, type, amount, desc, method, null)
                                            },
                                            onAddManualProfit = { dateMs, amountPaise, desc, notes, source, attachmentUri ->
                                                viewModel.addManualProfitEntry(dateMs, amountPaise, desc, notes, source, attachmentUri)
                                            },
                                            onDeleteManualProfit = viewModel::deleteManualProfitEntry,
                                            onSaveDashboardCustomization = { widgets, layout, defaultRange ->
                                                viewModel.updateDashboardCustomization(widgets, layout, defaultRange)
                                            },
                                            onOpenGuestUpgrade = { navController.navigate(Routes.SETTINGS) },
                                            onDismissGuestBanner = viewModel::dismissGuestBanner,
                                            onResumeAfterQuotaPause = viewModel::resumeAfterQuotaPause,
                                            onSelectThemeMode = { mode -> viewModel.updateAppearance(themeMode = mode) }
                                        )
                                    }
                                }

                                composable(Routes.DUKAN) {
                                    DukanStoreScreen(
                                        state = uiState,
                                        accountSummary = accountSummary,
                                        isSubmitting = isSubmitting,
                                        onBack = { navController.popBackStack() },
                                        onSelectProduct = { id -> navController.navigate(Routes.productDetail(id)) },
                                        onAddProduct = { name, sku, barcode, cat, brand, cost, sell, taxBps, openQty, minQty, targetQty, unit, supId, supName, expiry, desc ->
                                            viewModel.addProduct(
                                                name = name,
                                                sku = sku,
                                                barcode = barcode,
                                                category = cat,
                                                brand = brand,
                                                purchaseCostPaise = cost,
                                                sellingPricePaise = sell,
                                                taxRateBps = taxBps,
                                                openingStockMilli = openQty,
                                                minStockMilli = minQty,
                                                targetStockMilli = targetQty,
                                                unit = unit,
                                                preferredSupplierId = supId,
                                                preferredSupplierName = supName,
                                                expiryDateEpochMs = expiry,
                                                description = desc
                                            )
                                        },
                                        onBulkImportProducts = { rows -> viewModel.bulkImportProducts(rows) },
                                        onBulkUpdateProducts = { ids, cat, minMilli, sellPaise ->
                                            viewModel.bulkUpdateProducts(ids, cat, minMilli, sellPaise)
                                        },
                                        onUpdateBusinessLogo = viewModel::updateBusinessLogo,
                                        onUpdateBusinessSettings = viewModel::updateBusinessSettings,
                                        onUpdateAppearance = viewModel::updateAppearance,
                                        onSwitchBusiness = viewModel::switchBusiness,
                                        onCreateBusiness = { n, o, p, a, g, d ->
                                            viewModel.createBusiness(n, o, p, a, g, d)
                                        },
                                        onNavigateSuppliers = { navController.navigate(Routes.SUPPLIERS) },
                                        onNavigateSettings = { navController.navigate(Routes.SETTINGS) },
                                        onNavigateExports = { navController.navigate(Routes.EXPORT_CENTRE) },
                                        onNavigateNewShop = { navController.navigate(Routes.NEW_SHOP) }
                                    )
                                }

                                composable(Routes.NEW_SHOP) {
                                    ShopOnboardingScreen(
                                        defaultOwnerName = uiState.activeBusiness?.ownerName ?: accountSummary.displayName,
                                        planPricing = uiState.planPricing,
                                        isSubmitting = isSubmitting,
                                        errorMessage = bannerMessage ?: uiState.error,
                                        canCancel = true,
                                        onCancel = { navController.popBackStack() },
                                        onCreateBusiness = { name, owner, mode, phone, wa, addr, city, stateName, pin, cat, gstin, desc, logo, lang ->
                                            viewModel.createBusiness(
                                                businessName = name,
                                                ownerName = owner,
                                                phone = phone,
                                                address = addr,
                                                gstin = gstin,
                                                businessMode = mode,
                                                whatsappNumber = wa,
                                                city = city,
                                                state = stateName,
                                                pinCode = pin,
                                                businessCategory = cat,
                                                businessDescription = desc,
                                                logoUri = logo,
                                                defaultLanguage = lang,
                                                onDone = {
                                                    navController.popBackStack(Routes.HOME, inclusive = false)
                                                }
                                            )
                                        }
                                    )
                                }

                                composable(
                                    route = "khata?add={add}",
                                    arguments = listOf(navArgument("add") { type = NavType.BoolType; defaultValue = false })
                                ) { entry ->
                                    val openAdd = entry.arguments?.getBoolean("add") ?: false
                                    KhataScreen(
                                        state = uiState,
                                        openAddDialogInitially = openAdd,
                                        onSelectCustomer = { id -> navController.navigate(Routes.customerDetail(id)) },
                                        onAddCustomer = { name, mob, wa, addr, email, openBal, limit, cat, tags, notes, udhFreq, repFreq, expDateMs ->
                                            viewModel.addCustomer(
                                                fullName = name,
                                                mobile = mob,
                                                whatsapp = wa,
                                                address = addr,
                                                email = email,
                                                openingBalancePaise = openBal,
                                                creditLimitPaise = limit,
                                                category = cat,
                                                tags = tags,
                                                notes = notes,
                                                udhaarFrequency = udhFreq,
                                                repaymentFrequency = repFreq,
                                                expectedPaymentDateEpochMs = expDateMs
                                            )
                                        }
                                    )
                                }

                                composable(
                                    route = Routes.CUSTOMER_DETAIL,
                                    arguments = listOf(navArgument("customerId") { type = NavType.StringType })
                                ) { entry ->
                                    val customerId = entry.arguments?.getString("customerId").orEmpty()
                                    val biz = uiState.activeBusiness
                                    val customer = uiState.customers.firstOrNull { it.id == customerId }
                                    if (biz != null && customer != null) {
                                        CustomerDetailScreen(
                                            business = biz,
                                            customer = customer,
                                            transactions = uiState.customerTransactions.filter { it.customerId == customerId },
                                            products = uiState.products,
                                            templates = uiState.messageTemplates,
                                            isSubmitting = isSubmitting,
                                            onBack = { navController.popBackStack() },
                                            onUpdateCustomer = { updates ->
                                                viewModel.updateCustomer(customerId, updates)
                                            },
                                            onRecordTx = { type, amount, desc, method, ref ->
                                                viewModel.recordCustomerTx(customerId, type, amount, desc, method, ref)
                                            },
                                            onRecordMultiItemUdhaar = { items, cycleNum, desc, txDateMs ->
                                                viewModel.recordMultiItemUdhaar(
                                                    customerId = customerId,
                                                    items = items,
                                                    cycleNumber = cycleNum,
                                                    notes = desc,
                                                    transactionDateEpochMs = txDateMs
                                                )
                                            },
                                            onRecordAllocatedPayment = { amount, method, customMethod, ref, desc, cycleNum, allocs, allocMode, adv, closes, recUri ->
                                                viewModel.recordAllocatedPayment(
                                                    customerId = customerId,
                                                    amountPaise = amount,
                                                    paymentMethod = method,
                                                    customPaymentMethod = customMethod,
                                                    referenceNumber = ref,
                                                    notes = desc,
                                                    receiptUri = recUri,
                                                    cycleNumber = cycleNum,
                                                    allocationMode = allocMode,
                                                    allocations = allocs,
                                                    advanceCreatedPaise = adv,
                                                    closesCycle = closes
                                                )
                                            },
                                            onReverseTx = { tx, reason ->
                                                viewModel.reverseCustomerTx(tx, reason)
                                            },
                                            onToggleOptOut = { optOut ->
                                                viewModel.updateCustomer(customerId, mapOf("whatsappOptOut" to optOut))
                                            },
                                            onLogWhatsAppReminder = { tplKey, msg, status ->
                                                viewModel.createReminder(
                                                    targetType = "CUSTOMER",
                                                    targetId = customer.id,
                                                    targetName = customer.fullName,
                                                    phone = customer.whatsappNumber ?: customer.mobile,
                                                    templateKey = tplKey,
                                                    messagePreview = msg,
                                                    amountPaise = customer.currentBalancePaise.coerceAtLeast(0L),
                                                    scheduledEpochMs = System.currentTimeMillis(),
                                                    status = status
                                                )
                                            }
                                        )
                                    }
                                }

                                composable(
                                    route = "stock?add={add}",
                                    arguments = listOf(navArgument("add") { type = NavType.BoolType; defaultValue = false })
                                ) { entry ->
                                    val openAdd = entry.arguments?.getBoolean("add") ?: false
                                    InventoryScreen(
                                        state = uiState,
                                        isSubmitting = isSubmitting,
                                        openAddToBringInitially = openAdd,
                                        onSelectProduct = { id -> navController.navigate(Routes.productDetail(id)) },
                                        onOpenDukanCatalog = { navController.navigate(Routes.DUKAN) },
                                        onOpenRefillPlanner = { navController.navigate(Routes.REFILL) },
                                        onOpenExports = { navController.navigate(Routes.EXPORT_CENTRE) },
                                        onAddRestockItem = { name, qty, unit, supId, supName, estCost, notes, linkedProdId ->
                                            viewModel.addRestockItem(name, qty, unit, supId, supName, estCost, notes, linkedProdId)
                                        },
                                        onMarkRestockBought = { item, boughtQty, unitOverride, pricePaise, supName, expiryMs, condition, notes ->
                                            viewModel.markRestockItemBought(item, boughtQty, unitOverride, pricePaise, supName, expiryMs, condition, notes)
                                        },
                                        onDeleteRestockItem = viewModel::deleteRestockItem,
                                        onMarkProductExpiredOrDamaged = { prod, qtyMilli, isExpired, notes ->
                                            viewModel.markProductExpiredOrDamaged(prod, qtyMilli, isExpired, notes)
                                        }
                                    )
                                }

                                composable(Routes.REFILL) {
                                    RefillPlannerScreen(
                                        state = uiState,
                                        onBack = { navController.popBackStack() },
                                        onCreateRefillPo = { supId, supName, items, notes ->
                                            viewModel.createPurchaseOrder(
                                                supplierId = supId,
                                                supplierName = supName,
                                                items = items,
                                                notes = notes,
                                                onDone = { navController.navigate(Routes.SUPPLIERS) }
                                            )
                                        },
                                        onGoAddSupplier = { navController.navigate(Routes.SUPPLIERS) }
                                    )
                                }

                                composable(
                                    route = Routes.PRODUCT_DETAIL,
                                    arguments = listOf(navArgument("productId") { type = NavType.StringType })
                                ) { entry ->
                                    val productId = entry.arguments?.getString("productId").orEmpty()
                                    val product = uiState.products.firstOrNull { it.id == productId }
                                    if (product != null) {
                                        ProductDetailScreen(
                                            product = product,
                                            movements = uiState.inventoryMovements.filter { it.productId == productId },
                                            onBack = { navController.popBackStack() },
                                            onUpdateProductImage = { localPath ->
                                                viewModel.updateProductImage(productId, localPath)
                                            },
                                            onAdjustStock = { type, qtyMilli, unitCost, reason, isPhysical ->
                                                viewModel.adjustStock(productId, type, qtyMilli, unitCost, reason, isPhysical)
                                            }
                                        )
                                    }
                                }

                                composable(
                                    route = "expenses?add={add}",
                                    arguments = listOf(navArgument("add") { type = NavType.BoolType; defaultValue = false })
                                ) { entry ->
                                    val openAdd = entry.arguments?.getBoolean("add") ?: false
                                    ExpensesRedesignScreen(
                                        state = uiState,
                                        isSubmitting = isSubmitting,
                                        openAddDialogInitially = openAdd,
                                        onAddExpenseFull = { input -> viewModel.addExpenseFull(input) },
                                        onRecordExpensePayment = { exp, addPaid, method, customMethod, ref, nextDue ->
                                            viewModel.recordExpensePayment(exp, addPaid, method, customMethod, ref, nextDue)
                                        },
                                        onCancelRecurrence = viewModel::cancelExpenseRecurrence,
                                        onDeleteExpense = viewModel::deleteExpense
                                    )
                                }

                                composable(Routes.MORE) {
                                    MoreHubScreen(
                                        state = uiState,
                                        onNavigateSales = { navController.navigate(Routes.SALES) },
                                        onNavigateDukan = { navController.navigate(Routes.DUKAN) },
                                        onNavigateSuppliers = { navController.navigate(Routes.SUPPLIERS) },
                                        onNavigateExpenses = { navigatePrimaryTab(Routes.EXPENSES) },
                                        onNavigateReports = { navController.navigate(Routes.REPORTS) },
                                        onNavigateExports = { navController.navigate(Routes.EXPORT_CENTRE) },
                                        onNavigateComms = { navController.navigate(Routes.COMMS) },
                                        onNavigateRefill = { navController.navigate(Routes.REFILL) },
                                        onNavigateSettings = { navController.navigate(Routes.SETTINGS) }
                                    )
                                }

                                composable(Routes.EXPORT_CENTRE) {
                                    ExportCentreScreen(
                                        state = uiState,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(Routes.SALES) {
                                    SalesScreen(
                                        state = uiState,
                                        cart = cart,
                                        isSubmitting = isSubmitting,
                                        onBack = { navController.popBackStack() },
                                        onAddToCart = viewModel::addToCart,
                                        onUpdateCartItem = viewModel::updateCartItem,
                                        onClearCart = viewModel::clearCart,
                                        onCheckout = { disc, cash, upi, bank, other, credit, custId, custName, notes, onCompleted ->
                                            viewModel.checkoutSale(
                                                orderDiscountPaise = disc,
                                                cashPaidPaise = cash,
                                                upiPaidPaise = upi,
                                                bankPaidPaise = bank,
                                                otherPaidPaise = other,
                                                creditAmountPaise = credit,
                                                customerId = custId,
                                                customerName = custName,
                                                notes = notes,
                                                onCompleted = onCompleted
                                            )
                                        },
                                        onReturnSale = { sale, reason, resalable ->
                                            viewModel.returnSale(sale, reason, resalable)
                                        }
                                    )
                                }

                                composable(Routes.SUPPLIERS) {
                                    SuppliersAndPurchasesScreen(
                                        state = uiState,
                                        isSubmitting = isSubmitting,
                                        onBack = { navController.popBackStack() },
                                        onAddSupplier = { n, p, w, a, g, cp, notes ->
                                            viewModel.addSupplier(n, p, w, a, g, cp, notes)
                                        },
                                        onCreatePo = { supId, supName, items, disc, tax, paid, method, notes ->
                                            viewModel.createPurchaseOrder(
                                                supplierId = supId,
                                                supplierName = supName,
                                                items = items,
                                                discountPaise = disc,
                                                taxPaise = tax,
                                                paidUpfrontPaise = paid,
                                                paymentMethod = method,
                                                notes = notes
                                            )
                                        },
                                        onReceiveDelivery = { po, lines ->
                                            viewModel.receiveDelivery(po, lines)
                                        },
                                        onPaySupplier = { po, amount, method ->
                                            viewModel.paySupplier(po, amount, method)
                                        }
                                    )
                                }

                                composable(Routes.REPORTS) {
                                    ReportsScreen(
                                        state = uiState,
                                        onBack = { navController.popBackStack() },
                                        onSelectDateRange = viewModel::setDateRange
                                    )
                                }

                                composable(Routes.COMMS) {
                                    CommsAndRemindersScreen(
                                        state = uiState,
                                        isSubmitting = isSubmitting,
                                        onBack = { navController.popBackStack() },
                                        onSaveTemplate = { key, title, body ->
                                            viewModel.saveTemplate(key, title, body)
                                        },
                                        onCreateReminder = { tType, tId, tName, phone, tplKey, preview, amt, sched, status ->
                                            viewModel.createReminder(tType, tId, tName, phone, tplKey, preview, amt, sched, status)
                                        },
                                        onUpdateReminderStatus = viewModel::updateReminderStatus
                                    )
                                }

                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        state = uiState,
                                        accountSummary = accountSummary,
                                        linkConflict = linkConflict,
                                        isSubmitting = isSubmitting,
                                        onBack = { navController.popBackStack() },
                                        onSwitchBusiness = viewModel::switchBusiness,
                                        onCreateBusiness = { n, o, p, a, g, d ->
                                            viewModel.createBusiness(n, o, p, a, g, d)
                                        },
                                        onUpdateBusinessSettings = viewModel::updateBusinessSettings,
                                        onUpdateBusinessLogo = viewModel::updateBusinessLogo,
                                        onImportBackup = { parsed ->
                                            viewModel.importLocalBackup(parsed)
                                        },
                                        onUpdateAppearance = viewModel::updateAppearance,
                                        onLinkGuestWithGoogle = {
                                            viewModel.linkGuestWithGoogle(context, credentialManager)
                                        },
                                        onLinkGuestWithEmail = { email, password, name ->
                                            viewModel.linkGuestWithEmail(email, password, name)
                                        },
                                        onClearLinkConflict = viewModel::clearLinkConflict,
                                        onSignOut = {
                                            signOutWithCleanup(
                                                credentialManager = credentialManager,
                                                scope = scope
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
