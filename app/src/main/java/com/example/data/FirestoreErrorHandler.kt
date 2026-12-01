package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun isQuotaExhaustedError(exception: Throwable): Boolean {
    val causes = generateSequence(exception) { it.cause }
    val firestoreErr = causes.firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
    return firestoreErr?.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = try {
        FirebaseAuth.getInstance()
    } catch (_: Exception) {
        null
    }
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("isAnonymous", currentUser?.isAnonymous)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun friendlyErrorMessage(exception: Throwable, fallback: String): String {
    val causes = generateSequence(exception) { it.cause }
    val firestoreErr = causes.firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
    return when (firestoreErr?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Permission denied. Please verify you are signed in to this business account."
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Network unavailable. Changes will sync when reconnected or retry shortly."
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "Request timed out. Please check your connection and retry."
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
            "No-cost Firebase Spark daily quota reached. Cloud operations are paused safely (no paid upgrade will occur). Please retry after quota resets or export a local JSON backup."
        else -> exception.localizedMessage?.take(180) ?: fallback
    }
}
