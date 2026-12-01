package com.example.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

private const val AUTH_TAG = "AuthAccountManager"

enum class AuthProviderKind(val label: String) {
    GOOGLE("Google Account"),
    EMAIL_PASSWORD("Email & Password"),
    GUEST_ANONYMOUS("Guest (Temporary)")
}

data class AccountSummary(
    val uid: String,
    val displayName: String,
    val email: String?,
    val isAnonymous: Boolean,
    val providerKind: AuthProviderKind,
    val linkedProviderIds: List<String>
)

fun FirebaseUser.toAccountSummary(): AccountSummary {
    val providers = providerData.mapNotNull { it.providerId }.filter { it != "firebase" }
    val kind = when {
        isAnonymous -> AuthProviderKind.GUEST_ANONYMOUS
        GoogleAuthProvider.PROVIDER_ID in providers -> AuthProviderKind.GOOGLE
        EmailAuthProvider.PROVIDER_ID in providers -> AuthProviderKind.EMAIL_PASSWORD
        else -> AuthProviderKind.GOOGLE
    }
    val safeName = displayName?.takeIf { it.isNotBlank() }
        ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: if (isAnonymous) "Guest Merchant" else "Merchant"
    return AccountSummary(
        uid = uid,
        displayName = safeName,
        email = email,
        isAnonymous = isAnonymous,
        providerKind = kind,
        linkedProviderIds = providers
    )
}

sealed interface AccountLinkResult {
    data class Success(
        val uid: String,
        val displayName: String,
        val email: String?,
        val providerKind: AuthProviderKind
    ) : AccountLinkResult

    data class ConflictAlreadyInUse(
        val providerLabel: String,
        val message: String
    ) : AccountLinkResult

    data class AlreadyLinked(val message: String) : AccountLinkResult
    data object Cancelled : AccountLinkResult
    data class Error(val message: String) : AccountLinkResult
}

object AuthValidation {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateEmail(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Please enter your email address."
        if (!EMAIL_REGEX.matches(trimmed)) return "Please enter a valid email address."
        return null
    }

    fun validatePassword(raw: String, isSignUp: Boolean): String? {
        if (raw.isEmpty()) return "Please enter your password."
        if (isSignUp && raw.length < 6) return "Password must be at least 6 characters."
        if (!isSignUp && raw.length < 6) return "Password must be at least 6 characters."
        return null
    }

    fun mapAuthErrorMessage(error: Throwable): String {
        val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
        return when {
            error is FirebaseNetworkException ->
                "No internet connection. Please check your network and try again."
            error is FirebaseAuthWeakPasswordException || code == "ERROR_WEAK_PASSWORD" ->
                "Password is too weak. Please choose at least 6 characters with letters and numbers."
            error is FirebaseAuthUserCollisionException || code == "ERROR_EMAIL_ALREADY_IN_USE" || code == "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                "This account is already registered. Sign in with that existing account instead, or export a local JSON backup first so no data is lost."
            code == "ERROR_PROVIDER_ALREADY_LINKED" ->
                "This sign-in method is already linked to your account."
            error is FirebaseAuthInvalidUserException || code == "ERROR_USER_NOT_FOUND" ->
                "No account found with this email. Tap Create Account to register."
            error is FirebaseAuthInvalidCredentialsException || code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_CREDENTIAL" ->
                "Incorrect email or password. Please check your credentials or use Forgot Password."
            code == "ERROR_INVALID_EMAIL" ->
                "Please enter a valid email address."
            code == "ERROR_OPERATION_NOT_ALLOWED" || code == "ERROR_ADMIN_RESTRICTED_OPERATION" ->
                "This sign-in provider is not yet enabled in Firebase Console. Enable it for free under Firebase Console -> Authentication -> Sign-in method (Spark no-cost plan)."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a minute before trying again."
            else -> error.localizedMessage?.take(180) ?: "Authentication failed. Please try again."
        }
    }
}

/**
 * Abstract gateway for guest-to-permanent credential linking so UID preservation and
 * conflict handling can be deterministically verified in JVM unit tests.
 */
interface AuthLinkGateway {
    fun currentUid(): String?
    fun isCurrentUserAnonymous(): Boolean
    suspend fun linkEmailCredential(email: String, password: String, displayName: String?): AccountLinkResult
    suspend fun linkGoogleIdToken(idToken: String): AccountLinkResult
}

/**
 * Coordinates upgrading an anonymous guest account to Google or Email/Password
 * while verifying that the Firebase UID is strictly preserved (never signing out
 * to create a new UID or silently merging conflicting accounts).
 */
class GuestAccountUpgradeCoordinator(
    private val gateway: AuthLinkGateway,
    private val onProfileSynced: suspend (uid: String, displayName: String, email: String?) -> Unit
) {
    suspend fun upgradeWithEmail(email: String, password: String, displayName: String?): AccountLinkResult {
        val emailErr = AuthValidation.validateEmail(email)
        if (emailErr != null) return AccountLinkResult.Error(emailErr)
        val passErr = AuthValidation.validatePassword(password, isSignUp = true)
        if (passErr != null) return AccountLinkResult.Error(passErr)

        val beforeUid = gateway.currentUid()
            ?: return AccountLinkResult.Error("No active guest session found.")

        val result = gateway.linkEmailCredential(email.trim(), password, displayName?.trim())
        if (result is AccountLinkResult.Success) {
            check(result.uid == beforeUid) {
                "Account link must preserve the existing Firebase UID ($beforeUid != ${result.uid})."
            }
            onProfileSynced(result.uid, result.displayName, result.email)
        }
        return result
    }

    suspend fun upgradeWithGoogleIdToken(idToken: String): AccountLinkResult {
        if (idToken.isBlank()) return AccountLinkResult.Error("Google ID token was empty.")
        val beforeUid = gateway.currentUid()
            ?: return AccountLinkResult.Error("No active guest session found.")

        val result = gateway.linkGoogleIdToken(idToken)
        if (result is AccountLinkResult.Success) {
            check(result.uid == beforeUid) {
                "Account link must preserve the existing Firebase UID ($beforeUid != ${result.uid})."
            }
            onProfileSynced(result.uid, result.displayName, result.email)
        }
        return result
    }
}

object FirebaseAuthAccountService : AuthLinkGateway {

    override fun currentUid(): String? = Firebase.auth.currentUser?.uid
    override fun isCurrentUserAnonymous(): Boolean = Firebase.auth.currentUser?.isAnonymous == true

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        val emailErr = AuthValidation.validateEmail(email)
        if (emailErr != null) return Result.failure(IllegalArgumentException(emailErr))
        val passErr = AuthValidation.validatePassword(password, isSignUp = false)
        if (passErr != null) return Result.failure(IllegalArgumentException(passErr))

        return try {
            val res = Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = res.user ?: return Result.failure(IllegalStateException("Sign-in succeeded without a user session."))
            Result.success(user)
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Email sign-in failed", e)
            Result.failure(IllegalStateException(AuthValidation.mapAuthErrorMessage(e), e))
        }
    }

    suspend fun registerWithEmail(displayName: String, email: String, password: String): Result<FirebaseUser> {
        val emailErr = AuthValidation.validateEmail(email)
        if (emailErr != null) return Result.failure(IllegalArgumentException(emailErr))
        val passErr = AuthValidation.validatePassword(password, isSignUp = true)
        if (passErr != null) return Result.failure(IllegalArgumentException(passErr))

        return try {
            val res = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = res.user ?: return Result.failure(IllegalStateException("Registration succeeded without a user session."))
            val safeName = displayName.trim().ifBlank { email.trim().substringBefore("@") }
            runCatching {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(safeName).build()
                ).await()
            }
            Result.success(user)
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Email registration failed", e)
            Result.failure(IllegalStateException(AuthValidation.mapAuthErrorMessage(e), e))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val emailErr = AuthValidation.validateEmail(email)
        if (emailErr != null) return Result.failure(IllegalArgumentException(emailErr))
        return try {
            Firebase.auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Password reset failed", e)
            Result.failure(IllegalStateException(AuthValidation.mapAuthErrorMessage(e), e))
        }
    }

    suspend fun signInAsGuest(): Result<FirebaseUser> {
        return try {
            val res = Firebase.auth.signInAnonymously().await()
            val user = res.user ?: return Result.failure(IllegalStateException("Guest session could not be created."))
            Result.success(user)
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Guest sign-in failed", e)
            Result.failure(IllegalStateException(AuthValidation.mapAuthErrorMessage(e), e))
        }
    }

    override suspend fun linkEmailCredential(
        email: String,
        password: String,
        displayName: String?
    ): AccountLinkResult {
        val user = Firebase.auth.currentUser
            ?: return AccountLinkResult.Error("You must be signed in to link an email.")
        val cred = EmailAuthProvider.getCredential(email.trim(), password)
        return try {
            val linked = user.linkWithCredential(cred).await().user ?: user
            if (!displayName.isNullOrBlank()) {
                runCatching {
                    linked.updateProfile(
                        UserProfileChangeRequest.Builder().setDisplayName(displayName.trim()).build()
                    ).await()
                }
            }
            val summary = linked.toAccountSummary()
            AccountLinkResult.Success(
                uid = linked.uid,
                displayName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: summary.displayName,
                email = linked.email ?: email.trim(),
                providerKind = AuthProviderKind.EMAIL_PASSWORD
            )
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(AUTH_TAG, "Email link collision", e)
            AccountLinkResult.ConflictAlreadyInUse(
                providerLabel = "Email & Password",
                message = "An account with $email already exists. Your guest data has NOT been deleted or overwritten. Export a local JSON backup first if you want to move your guest shop records before signing in to that existing account."
            )
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_PROVIDER_ALREADY_LINKED") {
                AccountLinkResult.AlreadyLinked("Email & Password is already linked to this account.")
            } else {
                AccountLinkResult.Error(AuthValidation.mapAuthErrorMessage(e))
            }
        } catch (e: Exception) {
            AccountLinkResult.Error(AuthValidation.mapAuthErrorMessage(e))
        }
    }

    override suspend fun linkGoogleIdToken(idToken: String): AccountLinkResult {
        val user = Firebase.auth.currentUser
            ?: return AccountLinkResult.Error("You must be signed in to link Google.")
        val cred = GoogleAuthProvider.getCredential(idToken, null)
        return try {
            val linked = user.linkWithCredential(cred).await().user ?: user
            val summary = linked.toAccountSummary()
            AccountLinkResult.Success(
                uid = linked.uid,
                displayName = summary.displayName,
                email = linked.email,
                providerKind = AuthProviderKind.GOOGLE
            )
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(AUTH_TAG, "Google link collision", e)
            AccountLinkResult.ConflictAlreadyInUse(
                providerLabel = "Google",
                message = "That Google account is already linked to another Khata & Stock profile. Your guest data is still intact and was NOT overwritten or merged. Export a local JSON backup first if you want to transfer this guest shop before switching accounts."
            )
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_PROVIDER_ALREADY_LINKED") {
                AccountLinkResult.AlreadyLinked("Google is already linked to this account.")
            } else {
                AccountLinkResult.Error(AuthValidation.mapAuthErrorMessage(e))
            }
        } catch (e: Exception) {
            AccountLinkResult.Error(AuthValidation.mapAuthErrorMessage(e))
        }
    }

    suspend fun requestGoogleIdTokenForLinking(
        context: Context,
        credentialManager: CredentialManager
    ): Result<String?> {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing (default_web_client_id)."))
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val activity = context as? Activity
                ?: return Result.failure(IllegalStateException("Activity context required for Google account picker."))
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type received from Google."))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.success(null) // Cancelled by user
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
