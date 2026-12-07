package com.example.util

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

fun handleFirestoreError(
    error: Exception,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull()
) {
    val currentUser = auth?.currentUser
    val payload = JSONObject().apply {
        put("error", error.message ?: "Unknown Firestore error")
        put("operationType", operationType.name.lowercase())
        put("path", path ?: "")
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", currentUser?.uid ?: JSONObject.NULL)
                put("email", currentUser?.email ?: JSONObject.NULL)
                put("emailVerified", currentUser?.isEmailVerified ?: false)
                put("isAnonymous", currentUser?.isAnonymous ?: false)
                put(
                    "providerInfo",
                    currentUser?.providerData?.map { info ->
                        JSONObject().apply {
                            put("providerId", info.providerId)
                            put("displayName", info.displayName ?: JSONObject.NULL)
                            put("email", info.email ?: JSONObject.NULL)
                        }
                    } ?: emptyList<JSONObject>()
                )
            }
        )
    }
    Log.e("FirestoreError", payload.toString(), error)
}
