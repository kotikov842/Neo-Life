package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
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
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

private sealed interface GoogleSignInOutcome {
    data object Success : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data object NoCredentials : GoogleSignInOutcome
    data class Failure(val message: String) : GoogleSignInOutcome
}

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun ensureFirebaseReady(context: Context): Boolean = try {
    val appContext = context.applicationContext
    if (FirebaseApp.getApps(appContext).isEmpty()) {
        FirebaseApp.initializeApp(appContext) != null
    } else {
        true
    }
} catch (e: Exception) {
    Log.e(AUTH_TAG, "Firebase is not initialized (check app/google-services.json)", e)
    false
}

private fun resolveWebClientId(context: Context): String? = try {
    context.getString(R.string.default_web_client_id)
        .trim()
        .takeIf { it.isNotEmpty() }
} catch (e: Resources.NotFoundException) {
    Log.e(AUTH_TAG, "Missing R.string.default_web_client_id (check app/google-services.json)", e)
    null
} catch (e: Exception) {
    Log.e(AUTH_TAG, "Failed to resolve default_web_client_id", e)
    null
}

private suspend fun executeGoogleCredentialSignIn(
    activity: Activity,
    credentialManager: CredentialManager,
    request: GetCredentialRequest
): GoogleSignInOutcome {
    return try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleSignInOutcome.Failure("Неожиданный тип учётных данных Google.")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        if (idToken.isBlank()) {
            return GoogleSignInOutcome.Failure("Получен пустой токен авторизации Google.")
        }
        Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()
        GoogleSignInOutcome.Success
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        GoogleSignInOutcome.Cancelled
    } catch (e: NoCredentialException) {
        Log.w(AUTH_TAG, "No Google credentials available on device: ${e.message}", e)
        GoogleSignInOutcome.NoCredentials
    } catch (e: CancellationException) {
        // Rethrow so LeftCompositionCancellationException on AuthScreen unmount never logs as failure
        throw e
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "Credential Manager error during Google Sign-In", e)
        GoogleSignInOutcome.Failure(
            e.localizedMessage ?: "Не удалось получить учётные данные Google."
        )
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Google Sign-In failed", e)
        GoogleSignInOutcome.Failure(
            e.localizedMessage ?: "Не удалось выполнить вход через Google."
        )
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (!ensureFirebaseReady(context)) {
        onUnauthenticated()
        return
    }
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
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
        when (executeGoogleCredentialSignIn(activity, credentialManager, request)) {
            GoogleSignInOutcome.Success -> onAuthSuccess()
            else -> onUnauthenticated()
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
    if (!ensureFirebaseReady(context)) {
        onAuthError("Firebase не настроен: отсутствует конфигурация app/google-services.json.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Не удалось запустить вход: отсутствует контекст Activity.")
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError(
            "Не найдена конфигурация входа Google (default_web_client_id). Проверьте app/google-services.json."
        )
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        when (val outcome = executeGoogleCredentialSignIn(activity, credentialManager, request)) {
            GoogleSignInOutcome.Success -> onAuthSuccess()
            GoogleSignInOutcome.Cancelled -> onAuthCancelled()
            GoogleSignInOutcome.NoCredentials -> onAuthError(
                "На устройстве не найден аккаунт Google или не добавлен SHA-1 отпечаток в Firebase Console."
            )
            is GoogleSignInOutcome.Failure -> onAuthError(outcome.message)
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
