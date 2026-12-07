package com.example.util

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "GoogleAccountHelper"

data class SignedInAccountInfo(
    val uid: String,
    val firstName: String?,
    val displayName: String?,
    val email: String?
)

object GoogleAccountHelper {

    fun getCurrentSignedInAccount(): SignedInAccountInfo? {
        val user = try {
            Firebase.auth.currentUser
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth unavailable yet", e)
            null
        } ?: return null

        return user.toSignedInInfo()
    }

    fun extractFirstName(displayName: String?): String? {
        val clean = displayName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val firstToken = clean.split(Regex("""\s+""")).firstOrNull()?.trim()
        return firstToken?.takeIf { it.isNotBlank() }
    }

    private fun FirebaseUser.toSignedInInfo(): SignedInAccountInfo {
        return SignedInAccountInfo(
            uid = uid,
            firstName = extractFirstName(displayName),
            displayName = displayName?.trim()?.takeIf { it.isNotBlank() },
            email = email?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    private fun getWebClientIdOrNull(context: Context): String? {
        return try {
            context.getString(R.string.default_web_client_id).trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String? {
        return try {
            val user = Firebase.auth.currentUser ?: return null
            user.getIdToken(forceRefresh).await()?.token?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to retrieve Firebase ID token", e)
            null
        }
    }

    /**
     * Checks if an authorized Google account on the phone can auto-sign-in silently.
     * Uses a single GetGoogleIdOption in its own GetCredentialRequest per Credential Manager rules.
     */
    suspend fun trySilentGoogleSignIn(context: Context): SignedInAccountInfo? {
        getCurrentSignedInAccount()?.let { return it }
        val webClientId = getWebClientIdOrNull(context) ?: return null

        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .setServerClientId(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            handleCredentialResult(result.credential)
        } catch (_: NoCredentialException) {
            null
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent Google check skipped: ${e.message}")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google check failed", e)
            null
        }
    }

    /**
     * Interactive Google Sign-In using GetSignInWithGoogleOption (strictly 1 option per request).
     */
    suspend fun signInWithGoogleInteractive(activityContext: Context): Result<SignedInAccountInfo> {
        val webClientId = getWebClientIdOrNull(activityContext)
            ?: return Result.failure(IllegalStateException("Google Sign-In client ID not configured."))

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val info = handleCredentialResult(result.credential)
            if (info != null) {
                Result.success(info)
            } else {
                Result.failure(IllegalStateException("No Google account details returned."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled by user or config", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Interactive Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signOutGoogle(context: Context? = null) {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w(TAG, "Firebase sign-out error", e)
            }
            if (context != null) {
                try {
                    CredentialManager.create(context)
                        .clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "CredentialManager clear state skipped", e)
                }
            }
        }
    }

    private suspend fun handleCredentialResult(credential: androidx.credentials.Credential): SignedInAccountInfo? {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
            if (user != null) {
                return user.toSignedInInfo()
            }
            val fallbackName = extractFirstName(googleIdTokenCredential.displayName)
                ?: extractFirstName(googleIdTokenCredential.givenName)
            return SignedInAccountInfo(
                uid = googleIdTokenCredential.id,
                firstName = fallbackName,
                displayName = googleIdTokenCredential.displayName,
                email = googleIdTokenCredential.id
            )
        }
        return null
    }
}
