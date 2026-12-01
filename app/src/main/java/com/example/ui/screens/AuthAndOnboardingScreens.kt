package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.AuthValidation
import com.example.data.FirebaseAuthAccountService
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.KhataSurfaceCard
import com.example.ui.theme.LocalKhataColors
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val activity = context as? Activity
            if (activity == null) {
                onUnauthenticated()
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val activity = context as? Activity
                ?: throw IllegalStateException("Activity context required for Google Sign-In")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(AuthValidation.mapAuthErrorMessage(e))
        }
    }
}

fun signOutWithCleanup(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthWelcomeScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var activeAction by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var showEmailForm by rememberSaveable { mutableStateOf(false) }
    var isEmailSignUp by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val khataColors = LocalKhataColors.current
    val isBusy = activeAction != null

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Artwork Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_onboarding_hero),
                        contentDescription = "Khata & Stock Manager Kirana Store Illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xCC072B1F))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Surface(
                            color = Color(0xFFF59E0B),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "MADE FOR INDIAN SHOPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1F1600),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.app_default_display_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.onboarding_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Feature Highlights
                KhataSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OnboardingFeatureRow(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Accurate Udhaar Khata & Free WhatsApp Drafts",
                            subtitle = "Exact paise ledger, partial settlements, and manual Click-to-Chat wa.me reminder drafts."
                        )
                        OnboardingFeatureRow(
                            icon = Icons.Rounded.Inventory2,
                            title = "Inventory, Low-Stock & Smart Refill",
                            subtitle = "Moving weighted-average costing, supplier purchase orders, and delivery reconciliation."
                        )
                        OnboardingFeatureRow(
                            icon = Icons.Rounded.PointOfSale,
                            title = "Counter Billing, Expenses & Local Insights",
                            subtitle = "Cash/UPI/Split/Udhaar checkout, GST separation, PDF/CSV/JSON exports, and rule-based insights."
                        )
                    }
                }

                if (errorMsg != null) {
                    ErrorBannerCard(message = errorMsg!!)
                }

                if (infoMsg != null) {
                    KhataSurfaceCard(containerColor = khataColors.collectedContainer) {
                        Text(
                            text = infoMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = khataColors.collected
                        )
                    }
                }

                // 1. CONTINUE WITH GOOGLE
                Button(
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        activeAction = "google"
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                activeAction = null
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                activeAction = null
                                errorMsg = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                activeAction = null
                            }
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    if (activeAction == "google") {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.sign_in_google),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                // 2. CONTINUE WITH EMAIL + PASSWORD
                OutlinedButton(
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        showEmailForm = !showEmailForm
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("email_sign_in_toggle_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sign_in_email),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                AnimatedVisibility(visible = showEmailForm) {
                    KhataSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !isEmailSignUp,
                                    onClick = {
                                        isEmailSignUp = false
                                        errorMsg = null
                                        infoMsg = null
                                    },
                                    label = { Text("Sign In") },
                                    modifier = Modifier.testTag("email_mode_signin_chip")
                                )
                                FilterChip(
                                    selected = isEmailSignUp,
                                    onClick = {
                                        isEmailSignUp = true
                                        errorMsg = null
                                        infoMsg = null
                                    },
                                    label = { Text("Create Account") },
                                    modifier = Modifier.testTag("email_mode_signup_chip")
                                )
                            }

                            if (isEmailSignUp) {
                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    label = { Text("Your Name / Shopkeeper Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("email_display_name_input")
                                )
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    errorMsg = null
                                },
                                label = { Text("Email Address *") },
                                placeholder = { Text("shop@example.com") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_address_input")
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    errorMsg = null
                                },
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_password_input")
                            )

                            Button(
                                onClick = {
                                    errorMsg = null
                                    infoMsg = null
                                    val emailErr = AuthValidation.validateEmail(email)
                                    if (emailErr != null) {
                                        errorMsg = emailErr
                                        return@Button
                                    }
                                    val passErr = AuthValidation.validatePassword(password, isSignUp = isEmailSignUp)
                                    if (passErr != null) {
                                        errorMsg = passErr
                                        return@Button
                                    }
                                    activeAction = "email"
                                    scope.launch {
                                        val res = if (isEmailSignUp) {
                                            FirebaseAuthAccountService.registerWithEmail(displayName, email, password)
                                        } else {
                                            FirebaseAuthAccountService.signInWithEmail(email, password)
                                        }
                                        activeAction = null
                                        res.onSuccess { onAuthSuccess() }
                                            .onFailure { err -> errorMsg = err.localizedMessage ?: "Email sign-in failed." }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("email_submit_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (activeAction == "email") {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(if (isEmailSignUp) "Create Email Account" else "Sign In with Email")
                                }
                            }

                            if (!isEmailSignUp) {
                                TextButton(
                                    onClick = {
                                        errorMsg = null
                                        infoMsg = null
                                        val emailErr = AuthValidation.validateEmail(email)
                                        if (emailErr != null) {
                                            errorMsg = "Enter your email address above first to reset your password."
                                            return@TextButton
                                        }
                                        activeAction = "reset"
                                        scope.launch {
                                            val res = FirebaseAuthAccountService.sendPasswordReset(email)
                                            activeAction = null
                                            res.onSuccess {
                                                infoMsg = "Password reset link sent to ${email.trim()}. Check your inbox or spam folder."
                                            }.onFailure { err ->
                                                errorMsg = err.localizedMessage ?: "Could not send password reset email."
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .testTag("email_forgot_password_button")
                                ) {
                                    Text("Forgot Password?")
                                }
                            }
                        }
                    }
                }

                // 3. CONTINUE AS GUEST (ANONYMOUS)
                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            errorMsg = null
                            infoMsg = null
                            activeAction = "guest"
                            scope.launch {
                                val res = FirebaseAuthAccountService.signInAsGuest()
                                activeAction = null
                                res.onSuccess { onAuthSuccess() }
                                    .onFailure { err ->
                                        errorMsg = err.localizedMessage ?: "Unable to start guest session."
                                    }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("guest_sign_in_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (activeAction == "guest") {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.PersonOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.continue_as_guest),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.guest_temporary_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Secure cloud sync",
                        tint = khataColors.collected,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.auth_security_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ShopOnboardingScreen(
    defaultOwnerName: String,
    planPricing: com.example.domain.PlanPricingConfig,
    isSubmitting: Boolean,
    errorMessage: String?,
    canCancel: Boolean = false,
    onCancel: () -> Unit = {},
    onCreateBusiness: (
        businessName: String,
        ownerName: String,
        businessMode: com.example.domain.BusinessMode,
        phone: String?,
        whatsappNumber: String?,
        address: String?,
        city: String?,
        stateName: String?,
        pinCode: String?,
        businessCategory: String?,
        gstin: String?,
        businessDescription: String?,
        logoUri: String?,
        defaultLanguage: String
    ) -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current

    var currentStep by rememberSaveable { mutableStateOf(1) } // 1..4
    var businessName by rememberSaveable { mutableStateOf("") }
    var ownerName by rememberSaveable { mutableStateOf(defaultOwnerName) }
    var phone by rememberSaveable { mutableStateOf("") }
    var whatsappNumber by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var stateName by rememberSaveable { mutableStateOf("") }
    var pinCode by rememberSaveable { mutableStateOf("") }
    var businessCategory by rememberSaveable { mutableStateOf("Kirana / Grocery") }
    var gstin by rememberSaveable { mutableStateOf("") }
    var businessDescription by rememberSaveable { mutableStateOf("") }
    var logoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var defaultLanguage by rememberSaveable { mutableStateOf(com.example.domain.SupportedLanguage.ENGLISH.code) }
    var showMoreDetails by rememberSaveable { mutableStateOf(false) }

    var selectedModeName by rememberSaveable { mutableStateOf<String?>(null) }
    var showYearlyPricing by rememberSaveable { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var modeError by remember { mutableStateOf<String?>(null) }

    val selectedMode = selectedModeName?.let { com.example.domain.BusinessMode.safeParse(it) }
    val logoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = com.example.util.LocalMediaAndBackupManager
                .copyPickedImageToAppStorage(context, uri, "shop_logo")
                .getOrNull()
            if (savedPath != null) {
                logoUri = savedPath
            }
        }
    }

    val categories = remember {
        listOf("Kirana / Grocery", "Wholesale", "Medical / Pharmacy", "Hardware", "Stationery", "Electronics", "General Store")
    }

    androidx.activity.compose.BackHandler(enabled = currentStep > 1 || canCancel) {
        if (currentStep > 1) {
            currentStep -= 1
        } else if (canCancel) {
            onCancel()
        }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Step Progress Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step $currentStep of 4",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (canCancel) {
                        TextButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { currentStep / 4f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )

                if (!errorMessage.isNullOrBlank()) {
                    ErrorBannerCard(message = errorMessage)
                }

                when (currentStep) {
                    1 -> {
                        // STEP 1: WELCOME
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(24.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_onboarding_hero),
                                contentDescription = "Welcome to Khata Stock",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color(0xCC06281E))
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(18.dp)
                            ) {
                                Text(
                                    text = "Welcome to Khata Stock",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Let's set up your shop.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }

                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Tailored for your shop workflow",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OnboardingFeatureRow(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Choose Your Business Mode",
                                    subtitle = "Run a focused Stock Management workspace or full Udhaar + Stock Management."
                                )
                                OnboardingFeatureRow(
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    title = "Clean Daily Operations",
                                    subtitle = "Track stock, restock lists, purchases, expenses, and itemized customer credit with zero clutter."
                                )
                                OnboardingFeatureRow(
                                    icon = Icons.Rounded.Storefront,
                                    title = "Multi-Shop & Instant Exports",
                                    subtitle = "Manage multiple shops with their own theme, language, and professional PDF/CSV statements."
                                )
                            }
                        }

                        Button(
                            onClick = { currentStep = 2 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("onboarding_step1_continue_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Set Up My Shop", style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    2 -> {
                        // STEP 2: SHOP INFORMATION
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Tell us about your shop",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Only your shop name is required right now. You can add or edit other details anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = businessName,
                                    onValueChange = {
                                        businessName = it
                                        nameError = null
                                    },
                                    label = { Text("Shop / Business Name *") },
                                    placeholder = { Text("e.g., Sharma Kirana & General Store") },
                                    isError = nameError != null,
                                    supportingText = nameError?.let { err -> { Text(err) } },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("setup_business_name_input")
                                )

                                OutlinedTextField(
                                    value = ownerName,
                                    onValueChange = { ownerName = it },
                                    label = { Text("Owner's Full Name (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = phone,
                                    onValueChange = { phone = it },
                                    label = { Text("Phone Number (Optional)") },
                                    placeholder = { Text("10-digit mobile number") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Business Category Chips
                                Text(
                                    text = "Business Category",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    categories.forEach { cat ->
                                        FilterChip(
                                            selected = businessCategory == cat,
                                            onClick = { businessCategory = cat },
                                            label = { Text(cat) }
                                        )
                                    }
                                }

                                // Default Reminder / Shop Language
                                Text(
                                    text = "Preferred Shop Language (Reminders & Templates)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    com.example.domain.SupportedLanguage.entries.forEach { lang ->
                                        FilterChip(
                                            selected = defaultLanguage == lang.code,
                                            onClick = { defaultLanguage = lang.code },
                                            label = { Text(lang.nativeLabel) }
                                        )
                                    }
                                }

                                // Expandable More Shop Details
                                TextButton(
                                    onClick = { showMoreDetails = !showMoreDetails },
                                    modifier = Modifier.testTag("onboarding_more_details_toggle")
                                ) {
                                    Text(if (showMoreDetails) "Hide More Shop Details" else "+ More Shop Details (Address, GSTIN, Logo, WhatsApp)")
                                }

                                AnimatedVisibility(visible = showMoreDetails) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = whatsappNumber,
                                            onValueChange = { whatsappNumber = it },
                                            label = { Text("WhatsApp Number") },
                                            placeholder = { Text("Leave blank if same as phone") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = address,
                                            onValueChange = { address = it },
                                            label = { Text("Shop Street Address") },
                                            maxLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = city,
                                                onValueChange = { city = it },
                                                label = { Text("City") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = stateName,
                                                onValueChange = { stateName = it },
                                                label = { Text("State") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = pinCode,
                                                onValueChange = { pinCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                                label = { Text("PIN Code") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = gstin,
                                                onValueChange = { gstin = it.uppercase() },
                                                label = { Text("GSTIN (Optional)") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1.3f)
                                            )
                                        }
                                        OutlinedTextField(
                                            value = businessDescription,
                                            onValueChange = { businessDescription = it },
                                            label = { Text("Business Description / Tagline") },
                                            maxLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Shop Logo (Stored locally)", style = MaterialTheme.typography.labelLarge)
                                                Text(
                                                    if (logoUri != null) "Logo attached for statements & headers" else "Optional — add from gallery",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    logoPicker.launch(
                                                        androidx.activity.result.PickVisualMediaRequest(
                                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                                        )
                                                    )
                                                }
                                            ) {
                                                Text(if (logoUri != null) "Change Logo" else "Pick Logo")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { currentStep = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Back")
                            }
                            Button(
                                onClick = {
                                    if (businessName.isBlank()) {
                                        nameError = "Please enter your shop or business name"
                                        return@Button
                                    }
                                    currentStep = 3
                                },
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(52.dp)
                                    .testTag("onboarding_step2_continue_btn"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Continue")
                            }
                        }
                    }

                    3 -> {
                        // STEP 3: CHOOSE YOUR BUSINESS SYSTEM (MODE SELECTION)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Choose Your Business System",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Select the workflow that matches how you run ${businessName.trim().ifBlank { "your shop" }}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Monthly / Yearly Reference Pricing Toggle
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !showYearlyPricing,
                                onClick = { showYearlyPricing = false },
                                label = { Text("Monthly Reference") }
                            )
                            FilterChip(
                                selected = showYearlyPricing,
                                onClick = { showYearlyPricing = true },
                                label = { Text("Yearly Reference (Save 2 Months)") }
                            )
                        }

                        BusinessModePlanCard(
                            title = "Stock Management",
                            badge = "MODE A • INVENTORY FOCUSED",
                            priceLabel = if (showYearlyPricing) "₹${planPricing.stockOnlyYearlyInr}/year per shop" else "₹${planPricing.stockOnlyMonthlyInr}/month per shop",
                            subtitle = "Best for cash/UPI shops that want clean stock control without customer credit ledgers.",
                            features = listOf(
                                "Stock dashboard, low-stock & out-of-stock alerts",
                                "Smart Stock To-Buy checklist & restock history",
                                "Suppliers, purchase orders & price history",
                                "Business expenses & stock/purchase exports (PDF, CSV, MD, TXT)",
                                "Clean interface with zero Udhaar/Khata clutter"
                            ),
                            selected = selectedMode == com.example.domain.BusinessMode.STOCK_ONLY,
                            onClick = {
                                selectedModeName = com.example.domain.BusinessMode.STOCK_ONLY.name
                                modeError = null
                            },
                            testTagName = "mode_card_stock_only"
                        )

                        BusinessModePlanCard(
                            title = "Udhaar + Stock Management",
                            badge = "MODE B • COMPLETE SHOP SUITE",
                            priceLabel = if (showYearlyPricing) "₹${planPricing.udhaarAndStockYearlyInr}/year per shop" else "₹${planPricing.udhaarAndStockMonthlyInr}/month per shop",
                            subtitle = "Best for shops giving customer credit (Udhaar) alongside full inventory & expense tracking.",
                            features = listOf(
                                "Everything in Stock Management included",
                                "Multi-item Udhaar with catalogue or custom items",
                                "FIFO & manual payment allocation with automatic Udhaar Cycles",
                                "English, Hindi & Kannada WhatsApp reminders + Statement PDFs",
                                "Customer statement exports (PDF, MD, TXT, CSV, JSON)"
                            ),
                            selected = selectedMode == com.example.domain.BusinessMode.UDHAAR_AND_STOCK,
                            onClick = {
                                selectedModeName = com.example.domain.BusinessMode.UDHAAR_AND_STOCK.name
                                modeError = null
                            },
                            testTagName = "mode_card_udhaar_and_stock"
                        )

                        if (modeError != null) {
                            ErrorBannerCard(message = modeError!!)
                        }

                        KhataSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
                            Text(
                                text = "Pricing displayed is indicative plan reference only. No payment is charged in-app; mode changes after setup are managed securely through authorized workspace licensing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { currentStep = 2 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Back")
                            }
                            Button(
                                onClick = {
                                    if (selectedMode == null) {
                                        modeError = "Please choose either Stock Management or Udhaar + Stock Management to continue."
                                        return@Button
                                    }
                                    currentStep = 4
                                },
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(52.dp)
                                    .testTag("onboarding_step3_continue_btn"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Review & Confirm")
                            }
                        }
                    }

                    else -> {
                        // STEP 4: CONFIRMATION
                        val confirmedMode = selectedMode ?: com.example.domain.BusinessMode.UDHAAR_AND_STOCK
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Ready to launch your shop!",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Confirm your details below. Your workspace will open directly in your selected mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        KhataSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SummaryConfirmRow("Shop Name", businessName.trim())
                                SummaryConfirmRow("Owner", ownerName.trim().ifBlank { "Owner" })
                                SummaryConfirmRow("Business Mode", confirmedMode.label)
                                SummaryConfirmRow("Category", businessCategory)
                                SummaryConfirmRow(
                                    "Language",
                                    com.example.domain.SupportedLanguage.fromCode(defaultLanguage).nativeLabel
                                )
                                if (phone.isNotBlank()) SummaryConfirmRow("Phone", phone.trim())
                                val loc = listOf(city.trim(), stateName.trim(), pinCode.trim()).filter { it.isNotEmpty() }.joinToString(", ")
                                if (loc.isNotBlank()) SummaryConfirmRow("Location", loc)
                                if (gstin.isNotBlank()) SummaryConfirmRow("GSTIN", gstin.trim())
                            }
                        }

                        KhataSurfaceCard(containerColor = khataColors.collectedContainer) {
                            Text(
                                text = if (confirmedMode == com.example.domain.BusinessMode.STOCK_ONLY) {
                                    "Stock Management Mode selected: You'll get a clean inventory, restock, purchase, and expense workspace with zero Udhaar clutter."
                                } else {
                                    "Udhaar + Stock Management Mode selected: You'll get the complete customer Khata, multi-item Udhaar, FIFO payment cycles, multilingual reminders, and inventory suite."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = khataColors.collected
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { currentStep = 3 },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Back")
                            }
                            Button(
                                onClick = {
                                    onCreateBusiness(
                                        businessName.trim(),
                                        ownerName.trim().ifBlank { "Owner" },
                                        confirmedMode,
                                        phone.trim().takeIf { it.isNotEmpty() },
                                        whatsappNumber.trim().takeIf { it.isNotEmpty() },
                                        address.trim().takeIf { it.isNotEmpty() },
                                        city.trim().takeIf { it.isNotEmpty() },
                                        stateName.trim().takeIf { it.isNotEmpty() },
                                        pinCode.trim().takeIf { it.isNotEmpty() },
                                        businessCategory.takeIf { it.isNotBlank() },
                                        gstin.trim().takeIf { it.isNotEmpty() },
                                        businessDescription.trim().takeIf { it.isNotEmpty() },
                                        logoUri,
                                        defaultLanguage
                                    )
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .weight(1.6f)
                                    .height(54.dp)
                                    .testTag("setup_create_business_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Text("Create Shop Workspace", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExistingBusinessModeMigrationScreen(
    business: com.example.domain.Business,
    planPricing: com.example.domain.PlanPricingConfig,
    isSubmitting: Boolean,
    errorMessage: String?,
    onConfirmMode: (com.example.domain.BusinessMode) -> Unit
) {
    val khataColors = LocalKhataColors.current
    var selectedMode by rememberSaveable { mutableStateOf(com.example.domain.BusinessMode.UDHAAR_AND_STOCK.name) }
    var showYearly by rememberSaveable { mutableStateOf(false) }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Choose Mode for ${business.businessName}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Khata Stock now supports two tailored business modes. Pick your preferred workspace once — all your existing records stay 100% safe and untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!errorMessage.isNullOrBlank()) {
                    ErrorBannerCard(message = errorMessage)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showYearly, onClick = { showYearly = false }, label = { Text("Monthly Ref") })
                    FilterChip(selected = showYearly, onClick = { showYearly = true }, label = { Text("Yearly Ref") })
                }

                BusinessModePlanCard(
                    title = "Udhaar + Stock Management (Recommended for existing Khata)",
                    badge = "MODE B • FULL SUITE",
                    priceLabel = if (showYearly) "₹${planPricing.udhaarAndStockYearlyInr}/yr per shop" else "₹${planPricing.udhaarAndStockMonthlyInr}/mo per shop",
                    subtitle = "Keep all customer Udhaar ledgers, multi-item credit, FIFO payment cycles, and inventory together.",
                    features = listOf(
                        "Preserves & displays all existing Customer Khata ledgers",
                        "New Multi-Item Udhaar, FIFO/Manual Allocation & Cycles",
                        "Multilingual EN/HI/KN WhatsApp reminders & PDF Statements"
                    ),
                    selected = selectedMode == com.example.domain.BusinessMode.UDHAAR_AND_STOCK.name,
                    onClick = { selectedMode = com.example.domain.BusinessMode.UDHAAR_AND_STOCK.name },
                    testTagName = "migration_mode_udhaar_stock"
                )

                BusinessModePlanCard(
                    title = "Stock Management Only",
                    badge = "MODE A • INVENTORY FOCUSED",
                    priceLabel = if (showYearly) "₹${planPricing.stockOnlyYearlyInr}/yr per shop" else "₹${planPricing.stockOnlyMonthlyInr}/mo per shop",
                    subtitle = "Focus purely on Stock, To-Buy Checklist, Purchases, Suppliers, and Expenses.",
                    features = listOf(
                        "Clean stock-only dashboard & navigation",
                        "Any existing Udhaar records remain safely stored in Firestore (never deleted)",
                        "Fast To-Buy, Stock, and Purchase History exports"
                    ),
                    selected = selectedMode == com.example.domain.BusinessMode.STOCK_ONLY.name,
                    onClick = { selectedMode = com.example.domain.BusinessMode.STOCK_ONLY.name },
                    testTagName = "migration_mode_stock_only"
                )

                KhataSurfaceCard(containerColor = khataColors.collectedContainer) {
                    Text(
                        text = "Your existing customer, inventory, purchase, and expense records will NOT be deleted regardless of which mode you select.",
                        style = MaterialTheme.typography.bodySmall,
                        color = khataColors.collected
                    )
                }

                Button(
                    onClick = {
                        onConfirmMode(com.example.domain.BusinessMode.safeParse(selectedMode))
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("migration_confirm_mode_btn"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text("Confirm & Open Workspace", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessModePlanCard(
    title: String,
    badge: String,
    priceLabel: String,
    subtitle: String,
    features: List<String>,
    selected: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (selected) {
                    Text(
                        text = "SELECTED",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = priceLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                features.forEach { feat ->
                    Text(
                        text = "• $feat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryConfirmRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

