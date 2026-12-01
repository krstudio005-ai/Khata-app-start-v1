package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountLinkResult
import com.example.data.AccountSummary
import com.example.data.AuthProviderKind
import com.example.data.FirebaseAuthAccountService
import com.example.data.GuestAccountUpgradeCoordinator
import com.example.data.KhataOperationsRepository
import com.example.data.KhataRedesignRepository
import com.example.data.KhataRepository
import com.example.data.LocalPreferencesRepository
import com.example.data.friendlyErrorMessage
import com.example.data.isQuotaExhaustedError
import com.example.data.toAccountSummary
import com.example.domain.Business
import com.example.domain.BusinessInsightCard
import com.example.domain.BusinessLicense
import com.example.domain.BusinessMode
import com.example.domain.CartEntry
import com.example.domain.Customer
import com.example.domain.CustomerTransaction
import com.example.domain.DashboardWidgetKeys
import com.example.domain.DateRangePreset
import com.example.domain.Expense
import com.example.domain.InventoryCostingEngine
import com.example.domain.InventoryMovement
import com.example.domain.LedgerTxType
import com.example.domain.LicenseStatus
import com.example.domain.LocalBusinessInsightsEngine
import com.example.domain.ManualProfitEntry
import com.example.domain.MessageTemplate
import com.example.domain.PaymentAllocationItem
import com.example.domain.PlanPricingConfig
import com.example.domain.Product
import com.example.domain.ProductCsvEngine
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.ProfitBreakdown
import com.example.domain.ProfitLossSummary
import com.example.domain.ProfitPeriod
import com.example.domain.PurchaseOrder
import com.example.domain.PurchaseOrderItem
import com.example.domain.RecurringExpenseEngine
import com.example.domain.RefillSuggestion
import com.example.domain.ReminderStatus
import com.example.domain.ReminderTask
import com.example.domain.RestockHistoryEntry
import com.example.domain.RestockItem
import com.example.domain.RestockMatchingEngine
import com.example.domain.RestockStatus
import com.example.domain.Sale
import com.example.domain.SalesFinanceCalculator
import com.example.domain.StockMovementType
import com.example.domain.Supplier
import com.example.domain.SupportedLanguage
import com.example.domain.UdhaarLineItem
import com.example.domain.UserProfile
import com.example.util.LocalMediaAndBackupManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val VM_TAG = "KhataViewModel"

data class BusinessWorkspaceState(
    val loading: Boolean = true,
    val error: String? = null,
    val quotaPaused: Boolean = false,
    val userProfile: UserProfile? = null,
    val businesses: List<Business> = emptyList(),
    val activeBusiness: Business? = null,
    val businessLicense: BusinessLicense? = null,
    val planPricing: PlanPricingConfig = PlanPricingConfig(),
    val customers: List<Customer> = emptyList(),
    val customerTransactions: List<CustomerTransaction> = emptyList(),
    val products: List<Product> = emptyList(),
    val inventoryMovements: List<InventoryMovement> = emptyList(),
    val restockItems: List<RestockItem> = emptyList(),
    val restockHistory: List<RestockHistoryEntry> = emptyList(),
    val manualProfits: List<ManualProfitEntry> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<PurchaseOrder> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val messageTemplates: List<MessageTemplate> = emptyList(),
    val reminders: List<ReminderTask> = emptyList(),
    val selectedDateRange: DateRangePreset = DateRangePreset.MONTH
) {
    val activeCustomers: List<Customer> get() = customers.filter { !it.archived }
    val activeProducts: List<Product> get() = products.filter { !it.archived }
    val activeSuppliers: List<Supplier> get() = suppliers.filter { !it.archived }

    val effectiveLicenseStatus: LicenseStatus
        get() = when {
            businessLicense != null -> LicenseStatus.safeParse(businessLicense.status)
            activeBusiness != null -> LicenseStatus.safeParse(activeBusiness.licenseStatus)
            else -> LicenseStatus.DEMO
        }

    val effectiveBusinessMode: BusinessMode
        get() = when {
            !businessLicense?.authorizedMode.isNullOrBlank() ->
                BusinessMode.safeParse(businessLicense?.authorizedMode)
            activeBusiness != null ->
                BusinessMode.safeParse(activeBusiness.businessMode)
            else -> BusinessMode.UDHAAR_AND_STOCK
        }

    val isStockOnlyMode: Boolean
        get() = effectiveBusinessMode == BusinessMode.STOCK_ONLY

    val needsModeMigration: Boolean
        get() = activeBusiness != null &&
            !activeBusiness.modeSelectionConfirmed &&
            businessLicense?.authorizedMode.isNullOrBlank()

    val effectiveThemeMode: String
        get() = activeBusiness?.themeMode?.takeIf { it.isNotBlank() }
            ?: userProfile?.themeMode
            ?: "SYSTEM"

    val effectiveAccentPreset: String
        get() = activeBusiness?.accentPreset?.takeIf { it.isNotBlank() }
            ?: userProfile?.accentPreset
            ?: "GREEN"

    val effectiveCustomAccentHex: String?
        get() = activeBusiness?.customAccentHex?.takeIf { it.isNotBlank() }
            ?: userProfile?.customAccentHex

    val effectiveLanguage: SupportedLanguage
        get() = SupportedLanguage.fromCode(
            activeBusiness?.defaultLanguage?.takeIf { it.isNotBlank() }
                ?: userProfile?.languageCode
        )

    val isWorkspaceSuspended: Boolean
        get() = effectiveLicenseStatus == LicenseStatus.SUSPENDED

    // --- PRIMARY DASHBOARD METRICS (ALL 10 REQUIRED) ---

    fun profitBreakdownFor(
        period: ProfitPeriod,
        customStartMs: Long? = null,
        customEndMs: Long? = null
    ): ProfitBreakdown {
        val window = ProfitAnalyticsEngine.windowFor(period, customStartMs = customStartMs, customEndMs = customEndMs)
        return ProfitAnalyticsEngine.computeBreakdown(window, sales, expenses, manualProfits)
    }

    val todayProfit: ProfitBreakdown get() = profitBreakdownFor(ProfitPeriod.TODAY)
    val yesterdayProfit: ProfitBreakdown get() = profitBreakdownFor(ProfitPeriod.YESTERDAY)
    val weekProfit: ProfitBreakdown get() = profitBreakdownFor(ProfitPeriod.THIS_WEEK)
    val monthProfit: ProfitBreakdown get() = profitBreakdownFor(ProfitPeriod.THIS_MONTH)
    val previousMonthProfit: ProfitBreakdown get() = profitBreakdownFor(ProfitPeriod.PREVIOUS_MONTH)

    val totalReceivablesPaise: Long
        get() = activeCustomers.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }

    val totalAdvancesPaise: Long
        get() = activeCustomers.filter { it.currentBalancePaise < 0L }.sumOf { -it.currentBalancePaise }

    val totalUdhaarPaidPaise: Long
        get() = activeCustomers.sumOf { it.totalPaidPaise }

    val udhaarGivenThisMonthPaise: Long
        get() {
            val win = ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_MONTH)
            return customerTransactions
                .filter { it.transactionDateEpochMs in win.startMs until win.endMsExclusive && it.signedDeltaPaise > 0L }
                .sumOf { it.signedDeltaPaise }
        }

    val udhaarPaidThisMonthPaise: Long
        get() {
            val win = ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_MONTH)
            return customerTransactions
                .filter {
                    it.transactionDateEpochMs in win.startMs until win.endMsExclusive &&
                        LedgerTxType.safeParse(it.type) in listOf(
                            LedgerTxType.PAYMENT_RECEIVED,
                            LedgerTxType.PARTIAL_PAYMENT,
                            LedgerTxType.FULL_SETTLEMENT,
                            LedgerTxType.CUSTOMER_ADVANCE
                        )
                }
                .sumOf { it.amountPaise }
        }

    val expensesThisMonthPaise: Long
        get() {
            val win = ProfitAnalyticsEngine.windowFor(ProfitPeriod.THIS_MONTH)
            return expenses
                .filter { it.expenseDateEpochMs in win.startMs until win.endMsExclusive }
                .sumOf { it.amountPaise }
        }

    val salesTodayPaise: Long
        get() {
            val win = ProfitAnalyticsEngine.windowFor(ProfitPeriod.TODAY)
            return sales
                .filter { it.saleDateEpochMs in win.startMs until win.endMsExclusive }
                .sumOf { (it.grandTotalPaise - it.returnedAmountPaise).coerceAtLeast(0L) }
        }

    // --- SECONDARY / REPORTS METRICS (PRESERVED OUTSIDE PRIMARY DASHBOARD) ---

    val totalPayablesPaise: Long
        get() = activeSuppliers.filter { it.payableBalancePaise > 0L }.sumOf { it.payableBalancePaise }

    val totalStockValuePaise: Long
        get() = activeProducts.filter { !it.isExpiredAt() }.sumOf {
            InventoryCostingEngine.computeValuePaise(it.stockMilli.coerceAtLeast(0L), it.avgCostPaise)
        }

    // --- SMART STOCK & INVENTORY FILTERS ---

    val pendingRestockItems: List<RestockItem>
        get() = restockItems.filter {
            val st = RestockStatus.safeParse(it.status)
            st == RestockStatus.PENDING || st == RestockStatus.PARTIALLY_BOUGHT
        }

    val availableProducts: List<Product>
        get() {
            val now = System.currentTimeMillis()
            return activeProducts.filter { it.isAvailableForSaleAt(now) }
        }

    val lowStockProducts: List<Product>
        get() {
            val now = System.currentTimeMillis()
            return activeProducts.filter { RestockMatchingEngine.isLowStock(it, now) }
        }

    val outOfStockProducts: List<Product>
        get() {
            val now = System.currentTimeMillis()
            return activeProducts.filter { RestockMatchingEngine.isOutOfStock(it, now) }
        }

    val expiringProducts: List<Product>
        get() {
            val now = System.currentTimeMillis()
            return activeProducts.filter { RestockMatchingEngine.isExpiringSoon(it, now, 30L) }
        }

    val refillSuggestions: List<RefillSuggestion>
        get() = activeProducts
            .filter { it.quantityTracked && !it.isExpiredAt() }
            .map { InventoryCostingEngine.suggestRefill(it, purchases) }
            .filter { it.suggestedQtyMilli > 0L }
            .sortedByDescending { it.suggestedQtyMilli }

    fun cutoffEpochMs(range: DateRangePreset = selectedDateRange): Long {
        val now = System.currentTimeMillis()
        val millisPerDay = 24L * 60L * 60L * 1000L
        return if (range == DateRangePreset.TODAY) {
            ProfitAnalyticsEngine.startOfDayMs(now)
        } else {
            now - range.days.toLong() * millisPerDay
        }
    }

    fun profitLossForRange(range: DateRangePreset = selectedDateRange): ProfitLossSummary {
        val cutoff = cutoffEpochMs(range)
        return SalesFinanceCalculator.computeProfitLoss(
            sales = sales.filter { it.saleDateEpochMs >= cutoff },
            customerTransactions = customerTransactions.filter { it.transactionDateEpochMs >= cutoff },
            purchases = purchases.filter { it.orderDateEpochMs >= cutoff },
            expenses = expenses.filter { it.expenseDateEpochMs >= cutoff }
        )
    }

    fun previousPeriodProfitLossForRange(range: DateRangePreset = selectedDateRange): ProfitLossSummary? {
        val cutoff = cutoffEpochMs(range)
        val spanMs = range.days.toLong() * 24L * 60L * 60L * 1000L
        val prevStart = cutoff - spanMs
        val prevSales = sales.filter { it.saleDateEpochMs in prevStart until cutoff }
        if (prevSales.isEmpty()) return null
        return SalesFinanceCalculator.computeProfitLoss(
            sales = prevSales,
            customerTransactions = customerTransactions.filter { it.transactionDateEpochMs in prevStart until cutoff },
            purchases = purchases.filter { it.orderDateEpochMs in prevStart until cutoff },
            expenses = expenses.filter { it.expenseDateEpochMs in prevStart until cutoff }
        )
    }

    fun localInsights(range: DateRangePreset = selectedDateRange): List<BusinessInsightCard> {
        val biz = activeBusiness ?: return emptyList()
        return LocalBusinessInsightsEngine.generateInsights(
            businessName = biz.businessName,
            periodLabel = range.label,
            currentPl = profitLossForRange(range),
            previousPl = previousPeriodProfitLossForRange(range),
            customers = activeCustomers,
            products = activeProducts,
            refillSuggestions = refillSuggestions
        )
    }

    val visibleWidgets: List<String>
        get() = DashboardWidgetKeys.normalizeSavedWidgets(userProfile?.dashboardWidgets)

    val dashboardLayout: String
        get() = userProfile?.dashboardLayout ?: "GRID"
}

@OptIn(ExperimentalCoroutinesApi::class)
class KhataViewModel(
    private val repository: KhataRepository,
    private val ops: KhataOperationsRepository,
    private val localPrefs: LocalPreferencesRepository,
    val currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) : ViewModel() {

    private val redesignRepo = KhataRedesignRepository(repository)

    private val _selectedRange = MutableStateFlow(DateRangePreset.MONTH)
    private val _streamError = MutableStateFlow<String?>(null)
    private val _quotaPaused = MutableStateFlow(false)
    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    // POS Cart State
    private val _cart = MutableStateFlow<List<CartEntry>>(emptyList())
    val cart: StateFlow<List<CartEntry>> = _cart.asStateFlow()

    // Active Account & Guest Upgrade State
    private val _accountSummary = MutableStateFlow(
        Firebase.auth.currentUser?.toAccountSummary() ?: AccountSummary(
            uid = currentUserId,
            displayName = userDisplayName,
            email = userEmail,
            isAnonymous = false,
            providerKind = AuthProviderKind.GOOGLE,
            linkedProviderIds = emptyList()
        )
    )
    val accountSummary: StateFlow<AccountSummary> = _accountSummary.asStateFlow()

    private val _guestBannerDismissed = MutableStateFlow(false)
    val guestBannerDismissed: StateFlow<Boolean> = _guestBannerDismissed.asStateFlow()

    private val _linkConflict = MutableStateFlow<AccountLinkResult.ConflictAlreadyInUse?>(null)
    val linkConflict: StateFlow<AccountLinkResult.ConflictAlreadyInUse?> = _linkConflict.asStateFlow()

    private var recurringSyncBusinessId: String? = null

    private val upgradeCoordinator = GuestAccountUpgradeCoordinator(
        gateway = FirebaseAuthAccountService,
        onProfileSynced = { _, displayName, email ->
            repository.syncLinkedUserIdentity(displayName, email)
        }
    )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName, userEmail).onFailure { err ->
                if (isQuotaExhaustedError(err)) _quotaPaused.value = true
                _bannerMessage.value = friendlyErrorMessage(err, "Unable to initialize user profile.")
            }
        }
    }

    fun refreshAccountSummary() {
        Firebase.auth.currentUser?.let { _accountSummary.value = it.toAccountSummary() }
    }

    fun dismissGuestBanner() { _guestBannerDismissed.value = true }
    fun clearLinkConflict() { _linkConflict.value = null }

    fun resumeAfterQuotaPause() {
        _quotaPaused.value = false
        _streamError.value = null
        _bannerMessage.value = "Cloud operations resumed."
    }

    private fun <T> Flow<T>.safeUnwrap(fallback: T, tag: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(VM_TAG, "Stream error in $tag", root)
        if (isQuotaExhaustedError(root)) {
            _quotaPaused.value = true
        }
        _streamError.value = friendlyErrorMessage(root, "Failed to sync $tag")
        emit(fallback)
    }

    private val profileFlow: Flow<UserProfile?> =
        repository.observeUserProfile(currentUserId).safeUnwrap(null, "profile")

    private val businessesFlow: Flow<List<Business>> =
        repository.observeBusinesses(currentUserId).safeUnwrap(emptyList(), "businesses")

    private val activeBusinessFlow: Flow<Triple<UserProfile?, List<Business>, Business?>> =
        combine(profileFlow, businessesFlow) { profile, businesses ->
            val active = businesses.firstOrNull { it.id == profile?.activeBusinessId }
                ?: businesses.firstOrNull()
            Triple(profile, businesses, active)
        }

    private val pricingFlow: Flow<PlanPricingConfig> =
        redesignRepo.observePlanPricing().safeUnwrap(PlanPricingConfig(), "plan pricing")

    val uiState: StateFlow<BusinessWorkspaceState> = activeBusinessFlow
        .flatMapLatest { (profile, businesses, activeBiz) ->
            if (activeBiz == null) {
                combine(_selectedRange, _streamError, _quotaPaused, pricingFlow) { range, err, quotaPaused, pricing ->
                    BusinessWorkspaceState(
                        loading = false,
                        error = err,
                        quotaPaused = quotaPaused,
                        userProfile = profile,
                        businesses = businesses,
                        activeBusiness = null,
                        planPricing = pricing,
                        selectedDateRange = range
                    )
                }
            } else {
                val bizId = activeBiz.id
                val coreFlow = combine(
                    repository.observeCustomers(bizId).safeUnwrap(emptyList(), "customers"),
                    repository.observeCustomerTransactions(bizId).safeUnwrap(emptyList(), "ledger"),
                    repository.observeProducts(bizId).safeUnwrap(emptyList(), "products"),
                    repository.observeInventoryMovements(bizId).safeUnwrap(emptyList(), "stock movements"),
                    repository.observeSuppliers(bizId).safeUnwrap(emptyList(), "suppliers")
                ) { cust, tx, prod, mov, sup ->
                    CoreData(cust, tx, prod, mov, sup)
                }
                val opsFlow = combine(
                    repository.observePurchases(bizId).safeUnwrap(emptyList(), "purchases"),
                    repository.observeSales(bizId).safeUnwrap(emptyList(), "sales"),
                    repository.observeExpenses(bizId).safeUnwrap(emptyList(), "expenses"),
                    repository.observeMessageTemplates(bizId).safeUnwrap(emptyList(), "templates"),
                    repository.observeReminders(bizId).safeUnwrap(emptyList(), "reminders")
                ) { po, sales, exp, tpl, rem ->
                    OpsData(po, sales, exp, tpl, rem)
                }
                val redesignFlow = combine(
                    redesignRepo.observeManualProfits(bizId).safeUnwrap(emptyList(), "manual profits"),
                    redesignRepo.observeRestockItems(bizId).safeUnwrap(emptyList(), "stock to bring"),
                    redesignRepo.observeRestockHistory(bizId).safeUnwrap(emptyList(), "stock history"),
                    redesignRepo.observeBusinessLicense(bizId).safeUnwrap(null, "license"),
                    pricingFlow
                ) { mp, ri, rh, lic, pricing ->
                    RedesignData(mp, ri, rh, lic, pricing)
                }
                val metaFlow = combine(_selectedRange, _streamError, _quotaPaused) { range, err, quotaPaused ->
                    Triple(range, err, quotaPaused)
                }

                combine(coreFlow, opsFlow, redesignFlow, metaFlow) { core, opsData, redData, (range, err, quotaPaused) ->
                    // Materialize any due recurring expenses safely once per business session
                    if (recurringSyncBusinessId != bizId && !quotaPaused && LicenseStatus.safeParse(redData.license?.status ?: activeBiz.licenseStatus) != LicenseStatus.SUSPENDED) {
                        val due = RecurringExpenseEngine.computeDueOccurrences(opsData.expenses)
                        if (due.isNotEmpty()) {
                            recurringSyncBusinessId = bizId
                            viewModelScope.launch {
                                redesignRepo.materializeDueRecurringExpenses(activeBiz, due)
                            }
                        }
                    }

                    BusinessWorkspaceState(
                        loading = false,
                        error = err,
                        quotaPaused = quotaPaused,
                        userProfile = profile,
                        businesses = businesses,
                        activeBusiness = activeBiz,
                        businessLicense = redData.license,
                        planPricing = redData.pricing,
                        customers = core.customers.sortedByDescending { it.currentBalancePaise },
                        customerTransactions = core.transactions.sortedByDescending { it.transactionDateEpochMs },
                        products = core.products.sortedBy { it.name.lowercase() },
                        inventoryMovements = core.movements.sortedByDescending { it.createdAt?.seconds ?: 0L },
                        restockItems = redData.restockItems.sortedByDescending { it.createdAt?.seconds ?: 0L },
                        restockHistory = redData.restockHistory.sortedByDescending { it.eventEpochMs },
                        manualProfits = redData.manualProfits.sortedByDescending { it.dateEpochMs },
                        suppliers = core.suppliers.sortedBy { it.name.lowercase() },
                        purchases = opsData.purchases.sortedByDescending { it.orderDateEpochMs },
                        sales = opsData.sales.sortedByDescending { it.saleDateEpochMs },
                        expenses = opsData.expenses.sortedByDescending { it.expenseDateEpochMs },
                        messageTemplates = opsData.templates.sortedBy { it.title },
                        reminders = opsData.reminders.sortedByDescending { it.scheduledEpochMs },
                        selectedDateRange = range
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = BusinessWorkspaceState(loading = true)
        )

    private data class CoreData(
        val customers: List<Customer>,
        val transactions: List<CustomerTransaction>,
        val products: List<Product>,
        val movements: List<InventoryMovement>,
        val suppliers: List<Supplier>
    )

    private data class OpsData(
        val purchases: List<PurchaseOrder>,
        val sales: List<Sale>,
        val expenses: List<Expense>,
        val templates: List<MessageTemplate>,
        val reminders: List<ReminderTask>
    )

    private data class RedesignData(
        val manualProfits: List<ManualProfitEntry>,
        val restockItems: List<RestockItem>,
        val restockHistory: List<RestockHistoryEntry>,
        val license: BusinessLicense?,
        val pricing: PlanPricingConfig
    )

    fun clearBanner() { _bannerMessage.value = null }
    fun clearError() { _streamError.value = null }
    fun setDateRange(range: DateRangePreset) { _selectedRange.value = range }

    private fun launchMutation(successMsg: String, block: suspend () -> Result<*>, onSuccess: () -> Unit = {}) {
        if (_quotaPaused.value) {
            _bannerMessage.value = "Cloud writes are paused due to Firebase Spark daily quota. Tap Resume Sync to retry."
            return
        }
        if (uiState.value.isWorkspaceSuspended) {
            _bannerMessage.value = "This business workspace is suspended by your administrator. Contact admin to restore access."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = block()
            _isSubmitting.value = false
            res.onSuccess {
                if (successMsg.isNotBlank()) _bannerMessage.value = successMsg
                onSuccess()
            }.onFailure { err ->
                if (isQuotaExhaustedError(err)) {
                    _quotaPaused.value = true
                }
                _bannerMessage.value = friendlyErrorMessage(err, "Operation failed. Please retry.")
            }
        }
    }

    // --- GUEST ACCOUNT LINKING (PRESERVES UID & EXISTING BUSINESS DATA) ---

    fun linkGuestWithEmail(
        email: String,
        password: String,
        displayName: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = upgradeCoordinator.upgradeWithEmail(email, password, displayName)
            _isSubmitting.value = false
            when (result) {
                is AccountLinkResult.Success -> {
                    refreshAccountSummary()
                    _bannerMessage.value = "Account saved with Email & Password! All shop data preserved."
                    onDone()
                }
                is AccountLinkResult.ConflictAlreadyInUse -> {
                    _linkConflict.value = result
                }
                is AccountLinkResult.AlreadyLinked -> {
                    refreshAccountSummary()
                    _bannerMessage.value = result.message
                    onDone()
                }
                is AccountLinkResult.Cancelled -> Unit
                is AccountLinkResult.Error -> {
                    _bannerMessage.value = result.message
                }
            }
        }
    }

    fun linkGuestWithGoogle(
        context: Context,
        credentialManager: CredentialManager,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val tokenRes = FirebaseAuthAccountService.requestGoogleIdTokenForLinking(context, credentialManager)
            val idToken = tokenRes.getOrElse { err ->
                _isSubmitting.value = false
                _bannerMessage.value = err.localizedMessage ?: "Google sign-in failed."
                return@launch
            }
            if (idToken == null) {
                _isSubmitting.value = false
                return@launch
            }
            val result = upgradeCoordinator.upgradeWithGoogleIdToken(idToken)
            _isSubmitting.value = false
            when (result) {
                is AccountLinkResult.Success -> {
                    refreshAccountSummary()
                    _bannerMessage.value = "Account saved with Google! All shop data preserved."
                    onDone()
                }
                is AccountLinkResult.ConflictAlreadyInUse -> {
                    _linkConflict.value = result
                }
                is AccountLinkResult.AlreadyLinked -> {
                    refreshAccountSummary()
                    _bannerMessage.value = result.message
                    onDone()
                }
                is AccountLinkResult.Cancelled -> Unit
                is AccountLinkResult.Error -> {
                    _bannerMessage.value = result.message
                }
            }
        }
    }

    // --- BUSINESS, LOCAL MEDIA & LOCAL JSON BACKUP ---

    fun createBusiness(
        businessName: String,
        ownerName: String,
        phone: String?,
        address: String?,
        gstin: String?,
        appDisplayName: String = "Khata & Stock Manager",
        businessMode: BusinessMode = BusinessMode.UDHAAR_AND_STOCK,
        whatsappNumber: String? = null,
        city: String? = null,
        state: String? = null,
        pinCode: String? = null,
        businessCategory: String? = null,
        businessDescription: String? = null,
        logoUri: String? = null,
        defaultLanguage: String = "en",
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.createBusiness(
                businessName = businessName,
                ownerName = ownerName,
                phone = phone,
                address = address,
                gstin = gstin,
                appDisplayName = appDisplayName,
                businessMode = businessMode,
                whatsappNumber = whatsappNumber,
                city = city,
                state = state,
                pinCode = pinCode,
                businessCategory = businessCategory,
                businessDescription = businessDescription,
                logoUri = logoUri,
                defaultLanguage = defaultLanguage
            )
            _isSubmitting.value = false
            res.onSuccess { bizId ->
                localPrefs.setLastBusinessId(bizId)
                localPrefs.setOnboardingSeen(true)
                _bannerMessage.value = "Shop '${businessName.trim()}' created in ${businessMode.label} mode!"
                onDone()
            }.onFailure { err ->
                if (isQuotaExhaustedError(err)) _quotaPaused.value = true
                _bannerMessage.value = friendlyErrorMessage(err, "Unable to create store profile.")
            }
        }
    }

    fun confirmLegacyBusinessMode(mode: BusinessMode, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.confirmLegacyBusinessMode(biz.id, mode)
            _isSubmitting.value = false
            res.onSuccess {
                _bannerMessage.value = "Configured '${biz.businessName}' for ${mode.label}. All existing data preserved."
                onDone()
            }.onFailure { err ->
                if (isQuotaExhaustedError(err)) _quotaPaused.value = true
                _bannerMessage.value = friendlyErrorMessage(err, "Could not confirm business mode.")
            }
        }
    }

    fun switchBusiness(businessId: String) {
        recurringSyncBusinessId = null
        viewModelScope.launch {
            localPrefs.setLastBusinessId(businessId)
            repository.updateUserPreferences(activeBusinessId = businessId).onSuccess {
                _bannerMessage.value = "Switched active store"
            }
        }
    }

    fun updateBusinessLogo(localPath: String?) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation(
            if (localPath == null) "Business logo removed" else "Business logo saved on this device",
            { repository.updateBusinessLogoPath(biz.id, localPath) }
        )
    }

    fun updateProductImage(productId: String, localPath: String?) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation(
            if (localPath == null) "Product photo removed" else "Product photo saved on this device",
            { repository.updateProductImagePath(biz.id, productId, localPath) }
        )
    }

    fun importLocalBackup(
        backup: LocalMediaAndBackupManager.ParsedBusinessBackup,
        onDone: () -> Unit = {}
    ) {
        launchMutation("Restored '${backup.businessName}' into a new shop workspace!", {
            val res = repository.importValidatedBackup(backup, ops)
            res.onSuccess { newBizId ->
                localPrefs.setLastBusinessId(newBizId)
            }
            res
        }, onDone)
    }

    fun updateAppearance(
        themeMode: String? = null,
        accentPreset: String? = null,
        customAccentHex: String? = null,
        densityMode: String? = null
    ) {
        val biz = uiState.value.activeBusiness
        viewModelScope.launch {
            localPrefs.setAppearance(themeMode, accentPreset, customAccentHex, densityMode)
            if (!_quotaPaused.value) {
                repository.updateUserPreferences(
                    themeMode = themeMode,
                    accentPreset = accentPreset,
                    customAccentHex = customAccentHex,
                    densityMode = densityMode
                )
                // Persist per-shop theme & accent preferences on activeBusiness as well
                if (biz != null && !uiState.value.isWorkspaceSuspended && (themeMode != null || accentPreset != null || customAccentHex != null)) {
                    val shopUpdates = mutableMapOf<String, Any?>()
                    themeMode?.let { shopUpdates["themeMode"] = it }
                    accentPreset?.let { shopUpdates["accentPreset"] = it }
                    if (accentPreset == "CUSTOM" && customAccentHex != null) {
                        shopUpdates["customAccentHex"] = customAccentHex
                    }
                    if (shopUpdates.isNotEmpty()) {
                        repository.updateBusinessSettings(biz.id, shopUpdates)
                    }
                }
            }
        }
    }

    fun updateDashboardCustomization(
        widgets: List<String>? = null,
        layout: String? = null,
        defaultDateRange: String? = null
    ) {
        launchMutation("Dashboard customized", {
            repository.updateUserPreferences(
                dashboardWidgets = widgets,
                dashboardLayout = layout,
                defaultDateRange = defaultDateRange
            )
        })
    }

    fun updateDashboardWidgets(widgets: List<String>) {
        updateDashboardCustomization(widgets = widgets)
    }

    fun dismissChecklist(dismissed: Boolean) {
        viewModelScope.launch {
            if (!_quotaPaused.value) {
                repository.updateUserPreferences(checklistDismissed = dismissed)
            }
        }
    }

    fun updateBusinessSettings(updates: Map<String, Any?>) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Store settings saved", {
            repository.updateBusinessSettings(biz.id, updates)
        })
    }

    // --- MANUAL / HISTORICAL PROFIT ---

    fun addManualProfitEntry(
        dateEpochMs: Long,
        amountPaise: Long,
        description: String,
        notes: String?,
        source: String,
        attachmentUri: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Profit record saved", {
            redesignRepo.addManualProfitEntry(biz, dateEpochMs, amountPaise, description, notes, source, attachmentUri)
        }, onDone)
    }

    fun deleteManualProfitEntry(entryId: String) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Manual profit entry removed", {
            redesignRepo.deleteManualProfitEntry(biz.id, entryId)
        })
    }

    // --- CUSTOMERS & KHATA ---

    fun addCustomer(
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
        dueDateEpochMs: Long? = null,
        udhaarFrequency: String? = null,
        repaymentFrequency: String? = null,
        expectedPaymentDateEpochMs: Long? = null,
        preferredLanguage: String = "en",
        preferredPaymentMethod: String? = null,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Customer added", {
            repository.createCustomer(
                biz, fullName, mobile, whatsapp, address, email,
                openingBalancePaise, creditLimitPaise, category, tags, notes,
                dueDateEpochMs, udhaarFrequency, repaymentFrequency, expectedPaymentDateEpochMs,
                preferredLanguage, preferredPaymentMethod
            )
        }, onDone)
    }

    fun updateCustomer(customerId: String, updates: Map<String, Any?>, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Customer updated", {
            repository.updateCustomerProfile(biz.id, customerId, updates)
        }, onDone)
    }

    fun recordCustomerTx(
        customerId: String,
        type: LedgerTxType,
        amountPaise: Long,
        description: String?,
        paymentMethod: String?,
        referenceNumber: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("${type.label} recorded", {
            repository.recordCustomerTransaction(
                business = biz,
                customerId = customerId,
                requestedType = type,
                amountPaise = amountPaise,
                description = description,
                paymentMethod = paymentMethod,
                referenceNumber = referenceNumber
            )
        }, onDone)
    }

    fun recordMultiItemUdhaar(
        customerId: String,
        items: List<UdhaarLineItem>,
        cycleNumber: Int,
        notes: String?,
        transactionDateEpochMs: Long = System.currentTimeMillis(),
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Udhaar (${items.size} item${if (items.size == 1) "" else "s"}) recorded", {
            repository.recordMultiItemUdhaar(
                business = biz,
                customerId = customerId,
                items = items,
                cycleNumber = cycleNumber,
                notes = notes,
                transactionDateEpochMs = transactionDateEpochMs
            )
        }, onDone)
    }

    fun recordAllocatedPayment(
        customerId: String,
        amountPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        notes: String?,
        receiptUri: String?,
        cycleNumber: Int,
        allocationMode: String,
        allocations: List<PaymentAllocationItem>,
        advanceCreatedPaise: Long,
        closesCycle: Boolean,
        transactionDateEpochMs: Long = System.currentTimeMillis(),
        onDone: (String) -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        if (_quotaPaused.value) {
            _bannerMessage.value = "Cloud writes are paused due to Firebase Spark daily quota."
            return
        }
        if (uiState.value.isWorkspaceSuspended) {
            _bannerMessage.value = "This business workspace is suspended by your administrator."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.recordAllocatedPayment(
                business = biz,
                customerId = customerId,
                amountPaise = amountPaise,
                paymentMethod = paymentMethod,
                customPaymentMethod = customPaymentMethod,
                referenceNumber = referenceNumber,
                notes = notes,
                receiptUri = receiptUri,
                cycleNumber = cycleNumber,
                allocationMode = allocationMode,
                allocations = allocations,
                advanceCreatedPaise = advanceCreatedPaise,
                closesCycle = closesCycle,
                transactionDateEpochMs = transactionDateEpochMs
            )
            _isSubmitting.value = false
            res.onSuccess { txId ->
                _bannerMessage.value = if (closesCycle) {
                    "Payment saved! Cycle $cycleNumber settled in full."
                } else {
                    "Payment recorded & allocated."
                }
                onDone(txId)
            }.onFailure { err ->
                if (isQuotaExhaustedError(err)) _quotaPaused.value = true
                _bannerMessage.value = friendlyErrorMessage(err, "Unable to record payment.")
            }
        }
    }

    fun reverseCustomerTx(tx: CustomerTransaction, reason: String) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Auditable reversal entry recorded", {
            repository.reverseCustomerTransaction(biz, tx, reason)
        })
    }

    // --- SMART STOCK TO BRING & INVENTORY ---

    fun addRestockItem(
        name: String,
        requestedQtyMilli: Long?,
        unit: String?,
        supplierId: String?,
        supplierName: String?,
        estimatedCostPaise: Long?,
        notes: String?,
        linkedProductId: String? = null,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Added to Bring List", {
            redesignRepo.addRestockItem(biz, name, requestedQtyMilli, unit, supplierId, supplierName, estimatedCostPaise, notes, linkedProductId)
        }, onDone)
    }

    fun markRestockItemBought(
        item: RestockItem,
        boughtQtyMilli: Long?,
        unitOverride: String?,
        purchasePricePaise: Long?,
        supplierName: String?,
        expiryDateEpochMs: Long?,
        conditionStatus: String = "AVAILABLE",
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        val products = uiState.value.products
        launchMutation("Stock updated & recorded in history", {
            redesignRepo.markRestockItemBought(
                biz, item, products, boughtQtyMilli, unitOverride,
                purchasePricePaise, supplierName, expiryDateEpochMs, conditionStatus, notes
            )
        }, onDone)
    }

    fun deleteRestockItem(itemId: String) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Item removed from Bring List", {
            redesignRepo.deleteRestockItem(biz.id, itemId)
        })
    }

    fun markProductExpiredOrDamaged(
        product: Product,
        affectedQtyMilli: Long,
        isExpired: Boolean,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation(if (isExpired) "Marked expired & excluded from available stock" else "Marked damaged", {
            redesignRepo.markProductExpiredOrDamaged(biz, product, affectedQtyMilli, isExpired, notes)
        }, onDone)
    }

    fun addProduct(
        name: String,
        sku: String?,
        barcode: String?,
        category: String?,
        brand: String?,
        purchaseCostPaise: Long,
        sellingPricePaise: Long,
        taxRateBps: Long,
        openingStockMilli: Long,
        minStockMilli: Long,
        targetStockMilli: Long,
        unit: String,
        preferredSupplierId: String?,
        preferredSupplierName: String?,
        expiryDateEpochMs: Long?,
        description: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Product added to catalog", {
            repository.createProduct(
                biz, name, sku, barcode, category, brand,
                purchaseCostPaise, sellingPricePaise, taxRateBps,
                openingStockMilli, minStockMilli, targetStockMilli,
                unit, preferredSupplierId, preferredSupplierName, expiryDateEpochMs, description
            )
        }, onDone)
    }

    fun updateProduct(productId: String, updates: Map<String, Any?>, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Product updated", {
            repository.updateProductDetails(biz.id, productId, updates)
        }, onDone)
    }

    fun bulkImportProducts(rows: List<ProductCsvEngine.CsvProductRow>, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        val existing = uiState.value.products
        launchMutation("Imported ${rows.size} products into Dukan catalog", {
            redesignRepo.bulkImportCsvProducts(biz, existing, rows)
        }, onDone)
    }

    fun bulkUpdateProducts(
        productIds: List<String>,
        categoryOverride: String?,
        minStockMilliOverride: Long?,
        sellingPricePaiseOverride: Long?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Updated ${productIds.size} products", {
            redesignRepo.bulkUpdateProducts(biz.id, productIds, categoryOverride, minStockMilliOverride, sellingPricePaiseOverride)
        }, onDone)
    }

    fun adjustStock(
        productId: String,
        type: StockMovementType,
        qtyMilli: Long,
        unitCostPaise: Long? = null,
        reason: String? = null,
        isPhysicalCountTarget: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("${type.label} saved", {
            repository.recordStockMovement(biz, productId, type, qtyMilli, unitCostPaise, reason, isPhysicalCountTarget)
        }, onDone)
    }

    // --- SUPPLIERS & PURCHASES ---

    fun addSupplier(
        name: String,
        phone: String?,
        whatsapp: String?,
        address: String?,
        gstin: String?,
        contactPerson: String?,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Supplier saved", {
            ops.createSupplier(biz, name, phone, whatsapp, address, gstin, contactPerson, notes)
        }, onDone)
    }

    fun createPurchaseOrder(
        supplierId: String,
        supplierName: String,
        items: List<PurchaseOrderItem>,
        discountPaise: Long = 0L,
        taxPaise: Long = 0L,
        paidUpfrontPaise: Long = 0L,
        paymentMethod: String = "CREDIT",
        expectedDeliveryEpochMs: Long? = null,
        notes: String? = null,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Purchase order created", {
            ops.createPurchaseOrder(
                biz, supplierId, supplierName, items, discountPaise, taxPaise,
                paidUpfrontPaise, paymentMethod, expectedDeliveryEpochMs, notes
            )
        }, onDone)
    }

    fun receiveDelivery(
        po: PurchaseOrder,
        lines: List<KhataOperationsRepository.ReceiptLineInput>,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Stock receipt recorded", {
            ops.receivePurchaseDelivery(biz, po, lines)
        }, onDone)
    }

    fun paySupplier(po: PurchaseOrder, amountPaise: Long, method: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Supplier payment recorded", {
            ops.recordSupplierPayment(biz, po, amountPaise, method)
        }, onDone)
    }

    // --- POS CART & SALES (PRESERVED UNDER MORE -> SALES & TRANSACTIONS) ---

    fun addToCart(product: Product, qtyMilli: Long = 1_000L) {
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.product.id == product.id }
        if (idx >= 0) {
            val existing = current[idx]
            current[idx] = existing.copy(qtyMilli = existing.qtyMilli + qtyMilli)
        } else {
            current.add(CartEntry(product, qtyMilli))
        }
        _cart.value = current
    }

    fun updateCartItem(productId: String, newQtyMilli: Long, lineDiscountPaise: Long = 0L) {
        if (newQtyMilli <= 0L) {
            _cart.value = _cart.value.filterNot { it.product.id == productId }
        } else {
            _cart.value = _cart.value.map {
                if (it.product.id == productId) it.copy(qtyMilli = newQtyMilli, lineDiscountPaise = lineDiscountPaise)
                else it
            }
        }
    }

    fun clearCart() { _cart.value = emptyList() }

    fun checkoutSale(
        orderDiscountPaise: Long,
        cashPaidPaise: Long,
        upiPaidPaise: Long,
        bankPaidPaise: Long,
        otherPaidPaise: Long,
        creditAmountPaise: Long,
        customerId: String?,
        customerName: String?,
        notes: String?,
        onCompleted: (String) -> Unit = {}
    ) {
        if (_quotaPaused.value) {
            _bannerMessage.value = "Cloud writes are paused due to Firebase Spark daily quota. Tap Resume Sync to retry."
            return
        }
        if (uiState.value.isWorkspaceSuspended) {
            _bannerMessage.value = "This business workspace is suspended by your administrator."
            return
        }
        val biz = uiState.value.activeBusiness ?: return
        val items = _cart.value
        if (items.isEmpty()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = ops.submitSale(
                biz, items, orderDiscountPaise,
                cashPaidPaise, upiPaidPaise, bankPaidPaise, otherPaidPaise, creditAmountPaise,
                customerId, customerName, notes
            )
            _isSubmitting.value = false
            res.onSuccess { out ->
                _cart.value = emptyList()
                _bannerMessage.value = "Sale ${out.invoiceNumber} completed!"
                onCompleted(out.saleId)
            }.onFailure { err ->
                if (isQuotaExhaustedError(err)) _quotaPaused.value = true
                _bannerMessage.value = friendlyErrorMessage(err, "Checkout failed.")
            }
        }
    }

    fun returnSale(sale: Sale, reason: String, resalable: Boolean, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Sales return processed", {
            ops.processSaleReturn(biz, sale, reason, resalable)
        }, onDone)
    }

    // --- REDESIGNED EXPENSES, TEMPLATES & REMINDERS ---

    fun addExpenseFull(input: KhataRedesignRepository.NewExpenseInput, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Expense recorded", {
            redesignRepo.addExpenseFull(biz, input)
        }, onDone)
    }

    fun addExpense(
        amountPaise: Long,
        category: String,
        paymentMethod: String,
        paidStatus: String,
        description: String,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        addExpenseFull(
            KhataRedesignRepository.NewExpenseInput(
                amountPaise = amountPaise,
                category = category,
                paymentMethod = paymentMethod,
                paidStatus = paidStatus,
                description = description,
                notes = notes
            ),
            onDone = onDone
        )
    }

    fun recordExpensePayment(
        expense: Expense,
        additionalPaidPaise: Long,
        paymentMethod: String,
        customPaymentMethod: String?,
        referenceNumber: String?,
        nextDueDateEpochMs: Long?,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Payment recorded on expense", {
            redesignRepo.recordExpensePayment(
                biz.id, expense, additionalPaidPaise, paymentMethod, customPaymentMethod, referenceNumber, nextDueDateEpochMs
            )
        }, onDone)
    }

    fun cancelExpenseRecurrence(expenseId: String) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Future recurrence cancelled (past records preserved)", {
            redesignRepo.cancelExpenseRecurrence(biz.id, expenseId)
        })
    }

    fun markExpensePaid(expenseId: String) {
        val biz = uiState.value.activeBusiness ?: return
        val exp = uiState.value.expenses.firstOrNull { it.id == expenseId }
        if (exp != null) {
            recordExpensePayment(exp, exp.effectiveRemainingPaise.coerceAtLeast(1L), exp.paymentMethod, exp.customPaymentMethod, null, null)
        } else {
            launchMutation("Bill marked paid", { ops.markExpensePaid(biz.id, expenseId) })
        }
    }

    fun deleteExpense(expenseId: String) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Expense removed", { ops.deleteExpense(biz.id, expenseId) })
    }

    fun saveTemplate(key: String, title: String, body: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Template saved", { ops.saveMessageTemplate(biz, key, title, body) }, onDone)
    }

    fun createReminder(
        targetType: String,
        targetId: String,
        targetName: String,
        phone: String?,
        templateKey: String?,
        messagePreview: String,
        amountPaise: Long,
        scheduledEpochMs: Long,
        status: ReminderStatus = ReminderStatus.READY_TO_OPEN,
        onDone: () -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Reminder saved", {
            ops.createReminderTask(
                biz, targetType, targetId, targetName, phone,
                templateKey, messagePreview, amountPaise, scheduledEpochMs, status
            )
        }, onDone)
    }

    fun updateReminderStatus(reminderId: String, status: ReminderStatus) {
        val biz = uiState.value.activeBusiness ?: return
        launchMutation("Status updated to ${status.label}", {
            ops.updateReminderStatus(biz.id, reminderId, status)
        })
    }
}
