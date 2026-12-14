package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"
private const val INSTANT_CANCEL_THRESHOLD_MS = 400L

internal sealed interface GoogleSignInOutcome {
    data object Success : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data object NoCredentials : GoogleSignInOutcome
    data class TechnicalRejection(val diagnostic: String, val userMessage: String) : GoogleSignInOutcome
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

@Suppress("DEPRECATION")
private fun getInstalledApkSha1(context: Context): String? = try {
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
        info.signingInfo?.let {
            if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
        }
    } else {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNATURES
        ).signatures
    }
    val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
    MessageDigest.getInstance("SHA-1")
        .digest(certBytes)
        .joinToString(":") { "%02X".format(it) }
} catch (_: Exception) {
    null
}

internal fun classifyCancellation(
    rawMessage: String?,
    elapsedMs: Long
): GoogleSignInOutcome {
    val normalized = rawMessage.orEmpty().lowercase()

    if (normalized.contains("blocked") || normalized.contains("cooldown") || normalized.contains("too many")) {
        return GoogleSignInOutcome.TechnicalRejection(
            diagnostic = "CM_COOLDOWN",
            userMessage = "Google временно ограничил системные запросы Credential Manager из-за частых отмен."
        )
    }

    val isTechnicalRejection =
        normalized.contains("developer") ||
            normalized.contains("not set up") ||
            normalized.contains("not authorized") ||
            normalized.contains("caller") ||
            normalized.contains("reauth") ||
            normalized.contains("sha") ||
            normalized.contains("10:") ||
            normalized.contains("16:") ||
            normalized.contains("284") ||
            normalized.contains("network") ||
            normalized.contains("play services") ||
            normalized.contains("client id") ||
            normalized.contains("no credential")

    if (isTechnicalRejection || elapsedMs in 0 until INSTANT_CANCEL_THRESHOLD_MS) {
        return GoogleSignInOutcome.TechnicalRejection(
            diagnostic = "CM_INSTANT_OR_OAUTH_${elapsedMs}ms",
            userMessage = "Системное окно Credential Manager не открылось или было отклонено сервисами Google."
        )
    }

    return GoogleSignInOutcome.Cancelled
}

internal fun mapFirebaseErrorCodeToMessage(errorCode: String?): String = when (errorCode) {
    "ERROR_OPERATION_NOT_ALLOWED" ->
        "Вход через Google отключён в Firebase Console. Включите провайдер Google в разделе Authentication → Sign-in method."
    "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_CUSTOM_TOKEN", "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
        "Недействительные учётные данные OAuth. Проверьте Web Client ID (default_web_client_id) и файл google-services.json."
    "ERROR_USER_DISABLED" ->
        "Этот аккаунт Google отключён администратором в Firebase Authentication."
    "ERROR_NETWORK_REQUEST_FAILED" ->
        "Нет подключения к серверам Firebase. Проверьте интернет-соединение и повторите попытку."
    "ERROR_TOO_MANY_REQUESTS" ->
        "Слишком много попыток входа подряд. Подождите немного и попробуйте снова."
    "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
        "Окно авторизации Google уже открыто. Подождите секунду и попробуйте снова."
    "ERROR_WEB_INTERNAL_ERROR" ->
        "Ошибка браузера при авторизации Google. Убедитесь, что на устройстве установлен и включён Chrome или системный браузер."
    else ->
        "Ошибка Firebase Authentication${if (!errorCode.isNullOrBlank()) " ($errorCode)" else ""}. Проверьте настройки проекта и интернет."
}

internal fun mapAuthThrowableToOutcome(
    throwable: Throwable,
    elapsedMs: Long
): GoogleSignInOutcome = when (throwable) {
    is GetCredentialCancellationException ->
        classifyCancellation(throwable.errorMessage?.toString() ?: throwable.message, elapsedMs)

    is NoCredentialException ->
        GoogleSignInOutcome.NoCredentials

    is GetCredentialInterruptedException ->
        GoogleSignInOutcome.Failure(
            "Процесс входа Google был прерван системой. Пожалуйста, нажмите кнопку ещё раз."
        )

    is GetCredentialUnsupportedException ->
        GoogleSignInOutcome.TechnicalRejection(
            diagnostic = "CM_UNSUPPORTED",
            userMessage = "Credential Manager не поддерживается текущей версией Google Play Services на устройстве."
        )

    is GetCredentialProviderConfigurationException ->
        GoogleSignInOutcome.TechnicalRejection(
            diagnostic = "CM_NO_PROVIDER",
            userMessage = "На устройстве не настроен провайдер Google для Credential Manager."
        )

    is GoogleIdTokenParsingException ->
        GoogleSignInOutcome.Failure(
            "Не удалось разобрать Google ID Token. Попробуйте повторить вход или обновить Google Play Services."
        )

    is FirebaseNetworkException ->
        GoogleSignInOutcome.Failure(
            "Ошибка сети при авторизации. Проверьте подключение к интернету и попробуйте снова."
        )

    is FirebaseAuthException -> {
        val code = throwable.errorCode
        val msgLower = throwable.message.orEmpty().lowercase()
        if (code == "ERROR_WEB_CONTEXT_CANCELED" || msgLower.contains("web operation was canceled")) {
            GoogleSignInOutcome.Cancelled
        } else {
            GoogleSignInOutcome.Failure(mapFirebaseErrorCodeToMessage(code))
        }
    }

    is GetCredentialCustomException -> {
        val msg = throwable.errorMessage?.toString().orEmpty().lowercase()
        if (msg.contains("network")) {
            GoogleSignInOutcome.Failure("Ошибка сети при обращении к Google. Проверьте интернет и повторите попытку.")
        } else {
            GoogleSignInOutcome.TechnicalRejection(
                diagnostic = throwable.type.substringAfterLast('.'),
                userMessage = "Сервисы Google отклонили запрос Credential Manager."
            )
        }
    }

    is GetCredentialException ->
        GoogleSignInOutcome.TechnicalRejection(
            diagnostic = throwable.type.substringAfterLast('.'),
            userMessage = "Не удалось открыть системное окно Credential Manager."
        )

    else -> {
        val msgLower = throwable.message.orEmpty().lowercase()
        if (msgLower.contains("web operation was canceled") || msgLower.contains("canceled by the user")) {
            GoogleSignInOutcome.Cancelled
        } else {
            GoogleSignInOutcome.Failure(
                "Не удалось выполнить вход через Google (${throwable::class.java.simpleName}). Проверьте интернет и попробуйте снова."
            )
        }
    }
}

internal fun shouldFallbackToWebGoogleSignIn(outcome: GoogleSignInOutcome): Boolean =
    outcome is GoogleSignInOutcome.NoCredentials || outcome is GoogleSignInOutcome.TechnicalRejection

private suspend fun executeGoogleCredentialSignIn(
    activity: Activity,
    credentialManager: CredentialManager,
    request: GetCredentialRequest,
    isSilentAutoSignIn: Boolean = false
): GoogleSignInOutcome {
    val startTimeMs = SystemClock.elapsedRealtime()
    return try {
        val credential = credentialManager.getCredential(
            context = activity,
            request = request
        ).credential

        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Log.e(AUTH_TAG, "Unexpected credential type returned by CredentialManager: ${credential.type}")
            return GoogleSignInOutcome.Failure("Получен неподдерживаемый тип учётных данных Google.")
        }

        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        if (idToken.isBlank()) {
            Log.e(AUTH_TAG, "Received blank Google ID token")
            return GoogleSignInOutcome.Failure("Получен пустой токен авторизации Google.")
        }

        val authResult = Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()

        if (authResult.user == null && Firebase.auth.currentUser == null) {
            Log.e(AUTH_TAG, "Firebase signInWithCredential completed without an authenticated user")
            return GoogleSignInOutcome.Failure("Firebase не вернул пользователя после входа. Попробуйте снова.")
        }

        Log.i(AUTH_TAG, "Firebase Google Sign-In succeeded via CredentialManager.")
        GoogleSignInOutcome.Success
    } catch (e: NoCredentialException) {
        val elapsedMs = SystemClock.elapsedRealtime() - startTimeMs
        if (isSilentAutoSignIn) {
            Log.d(AUTH_TAG, "Silent auto sign-in skipped: no previously authorized credentials (${elapsedMs}ms).")
        } else {
            Log.w(AUTH_TAG, "No Google credentials available after ${elapsedMs}ms: ${e.message}")
        }
        GoogleSignInOutcome.NoCredentials
    } catch (e: GetCredentialCancellationException) {
        val elapsedMs = SystemClock.elapsedRealtime() - startTimeMs
        Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed after ${elapsedMs}ms: ${e.message}", e)
        mapAuthThrowableToOutcome(e, elapsedMs)
    } catch (e: CancellationException) {
        // Rethrow so LeftCompositionCancellationException on AuthScreen unmount never logs as failure
        throw e
    } catch (e: Exception) {
        val elapsedMs = SystemClock.elapsedRealtime() - startTimeMs
        if (isSilentAutoSignIn) {
            Log.d(AUTH_TAG, "Silent auto sign-in unavailable (${e::class.java.simpleName}) after ${elapsedMs}ms.")
        } else {
            Log.e(AUTH_TAG, "Google Sign-In failed (${e::class.java.simpleName}) after ${elapsedMs}ms", e)
        }
        mapAuthThrowableToOutcome(e, elapsedMs)
    }
}

private suspend fun executeFirebaseGoogleOAuthSignIn(activity: Activity): GoogleSignInOutcome {
    val startTimeMs = SystemClock.elapsedRealtime()
    return try {
        val auth = Firebase.auth
        val pendingTask = auth.pendingAuthResult
        val authResult = if (pendingTask != null) {
            Log.i(AUTH_TAG, "Resuming pending Firebase Google OAuth sign-in result.")
            pendingTask.await()
        } else {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            Log.i(AUTH_TAG, "Launching Firebase Google OAuth provider fallback.")
            auth.startActivityForSignInWithProvider(activity, provider).await()
        }

        if (authResult.user == null && auth.currentUser == null) {
            GoogleSignInOutcome.Failure("Firebase не вернул пользователя после входа через Google.")
        } else {
            Log.i(AUTH_TAG, "Firebase Google Sign-In succeeded via Firebase OAuthProvider.")
            GoogleSignInOutcome.Success
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val elapsedMs = SystemClock.elapsedRealtime() - startTimeMs
        val outcome = mapAuthThrowableToOutcome(e, elapsedMs)
        if (outcome is GoogleSignInOutcome.Cancelled) {
            Log.w(AUTH_TAG, "Firebase Google OAuth flow cancelled by user after ${elapsedMs}ms.")
        } else {
            Log.e(AUTH_TAG, "Firebase Google OAuth fallback failed (${e::class.java.simpleName})", e)
        }
        outcome
    }
}

fun checkPendingGoogleSignIn(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
): Job? {
    if (!ensureFirebaseReady(context)) return null
    val pendingTask = runCatching { Firebase.auth.pendingAuthResult }.getOrNull() ?: return null
    return scope.launch {
        try {
            val result = pendingTask.await()
            if (result.user != null || Firebase.auth.currentUser != null) {
                onAuthSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val outcome = mapAuthThrowableToOutcome(e, 1000L)
            if (outcome is GoogleSignInOutcome.Failure) {
                onAuthError(outcome.message)
            }
        }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
): Job? {
    if (!ensureFirebaseReady(context)) {
        onUnauthenticated()
        return null
    }
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return null
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        when (executeGoogleCredentialSignIn(activity, credentialManager, request, isSilentAutoSignIn = true)) {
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
): Job? {
    if (!ensureFirebaseReady(context)) {
        onAuthError("Firebase не инициализирован: отсутствует корректная конфигурация app/google-services.json.")
        return null
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Не удалось запустить вход: отсутствует контекст Activity.")
        return null
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError(
            "Не найден Web Client ID (default_web_client_id). Проверьте app/google-services.json и настройки OAuth в Firebase Console."
        )
        return null
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return scope.launch {
        val primaryOutcome = executeGoogleCredentialSignIn(activity, credentialManager, primaryRequest)
        val finalOutcome = if (shouldFallbackToWebGoogleSignIn(primaryOutcome)) {
            Log.i(AUTH_TAG, "CredentialManager could not display Google picker ($primaryOutcome); switching to Firebase Google OAuth flow.")
            executeFirebaseGoogleOAuthSignIn(activity)
        } else {
            primaryOutcome
        }

        when (finalOutcome) {
            GoogleSignInOutcome.Success -> onAuthSuccess()
            GoogleSignInOutcome.Cancelled -> onAuthCancelled()
            GoogleSignInOutcome.NoCredentials -> onAuthError(
                "На устройстве не найден доступный аккаунт Google. Добавьте аккаунт Google в настройках Android."
            )
            is GoogleSignInOutcome.TechnicalRejection -> {
                val sha1 = getInstalledApkSha1(context)
                val suffix = if (sha1 != null) "\nSHA-1 APK: $sha1" else ""
                onAuthError("${finalOutcome.userMessage} (${finalOutcome.diagnostic})$suffix")
            }
            is GoogleSignInOutcome.Failure -> {
                val sha1 = getInstalledApkSha1(context)
                val suffix = if (sha1 != null) "\nSHA-1 APK: $sha1" else ""
                onAuthError("${finalOutcome.message}$suffix")
            }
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
                try {
                    Firebase.auth.signOut()
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Firebase signOut warning: ${e.message}")
                }
                onSignOutComplete()
            }
        }
    }
}
