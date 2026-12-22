package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

const val NEXUS_ACCOUNT_ALREADY_EXISTS_MSG =
    "Ce compte existe déjà dans la famille Nexus. Veuillez vous connecter seulement."

private fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>()
        .firstOrNull()

fun isCloudSignInAvailable(context: Context): Boolean = runCatching {
    val appCtx = context.applicationContext
    val clientId = appCtx.getString(R.string.default_web_client_id)
    if (clientId.isBlank()) return@runCatching false
    FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
}.getOrDefault(false)

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    if (credentialManager == null) {
        onUnauthenticated()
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
            val hostContext = context.findActivity() ?: context
            val cred = credentialManager.getCredential(hostContext, request).credential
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

fun onNexusCloudSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    isSignUpAttempt: Boolean = false,
    onAccountAlreadyExists: ((String) -> Unit)? = null
) {
    if (credentialManager == null) {
        onAuthError("Service d'authentification Cloud indisponible sur cet appareil.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        ""
    }
    if (clientId.isBlank()) {
        onAuthError("Configuration Cloud manquante : default_web_client_id introuvable.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activityContext = context.findActivity()
                ?: throw IllegalStateException("Contexte Activity requis pour la connexion Nexus.")
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .await()
                val signedInUser = authResult.user
                if (isSignUpAttempt && signedInUser != null) {
                    val isReturningAuthUser = authResult.additionalUserInfo?.isNewUser == false
                    val firestoreDocExists = runCatching {
                        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        withTimeoutOrNull(4500L) {
                            db.collection("users").document(signedInUser.uid).get().await().exists()
                        } ?: false
                    }.getOrDefault(false)

                    if (isReturningAuthUser || firestoreDocExists) {
                        runCatching { Firebase.auth.signOut() }
                        runCatching {
                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                        }
                        if (onAccountAlreadyExists != null) {
                            onAccountAlreadyExists(NEXUS_ACCOUNT_ALREADY_EXISTS_MSG)
                        } else {
                            onAuthError(NEXUS_ACCOUNT_ALREADY_EXISTS_MSG)
                        }
                        return@launch
                    }
                }
                onAuthSuccess()
            } else {
                onAuthError("Type d'identifiant Nexus inattendu.")
            }
        } catch (_: FirebaseAuthUserCollisionException) {
            runCatching { Firebase.auth.signOut() }
            if (onAccountAlreadyExists != null) {
                onAccountAlreadyExists(NEXUS_ACCOUNT_ALREADY_EXISTS_MSG)
            } else {
                onAuthError(NEXUS_ACCOUNT_ALREADY_EXISTS_MSG)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Nexus Cloud sign-in cancelled: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Nexus Cloud sign-in failed", e)
            val detail = e.localizedMessage ?: "La connexion Nexus Cloud a échoué."
            val hint = if (detail.contains("developer", ignoreCase = true) ||
                detail.contains("10", ignoreCase = true) ||
                detail.contains("SHA", ignoreCase = true) ||
                detail.contains("NoCredentialException", ignoreCase = true)
            ) {
                "$detail — Vérifiez la connexion Internet ou l'empreinte SHA-1 Release dans la console Cloud."
            } else {
                detail
            }
            onAuthError(hint)
        }
    }
}

fun signOut(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
