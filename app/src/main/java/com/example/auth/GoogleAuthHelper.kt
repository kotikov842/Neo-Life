package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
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
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"
private const val INSTANT_CANCEL_THRESHOLD_MS = 350L

internal sealed interface GoogleSignInOutcome {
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

internal fun classifyCancellation(
    rawMessage: String?,
    elapsedMs: Long
): GoogleSignInOutcome {
    val normalized = rawMessage.orEmpty().lowercase()

    if (normalized.contains("blocked") || normalized.contains("cooldown") || normalized.contains("too many")) {
        return GoogleSignInOutcome.Failure(
            "Google временно ограничил запросы входа из-за частых отмен. Подождите немного или перезапустите приложение и попробуйте снова."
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
            normalized.contains("client id")

    if (isTechnicalRejection || elapsedMs in 0 until INSTANT_CANCEL_THRESHOLD_MS) {
        return GoogleSignInOutcome.Failure(
            "Системное окно входа Google не открылось или было отклонено сервисами Google. " +
                "Проверьте интернет, актуальность Google Play Services, вход в Google-аккаунт на смартфоне " +
                "и совпадение SHA-1/SHA-256 ключа подписи APK с настройками Firebase Console."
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
        GoogleSignInOutcome.Failure(
            "Credential Manager не поддерживается текущей версией Google Play Services на устройстве. Обновите Google Play Services."
        )

    is GetCredentialProviderConfigurationException ->
        GoogleSignInOutcome.Failure(
            "На устройстве отсутствует или отключён провайдер Google Play Services для входа. Проверьте Google Play Services."
        )

    is GoogleIdTokenParsingException ->
        GoogleSignInOutcome.Failure(
            "Не удалось разобрать Google ID Token. Попробуйте повторить вход или обновить Google Play Services."
        )

    is FirebaseNetworkException ->
        GoogleSignInOutcome.Failure(
            "Ошибка сети при авторизации. Проверьте подключение к интернету и попробуйте снова."
        )

    is FirebaseAuthException ->
        GoogleSignInOutcome.Failure(mapFirebaseErrorCodeToMessage(throwable.errorCode))

    is GetCredentialCustomException -> {
        val msg = throwable.errorMessage?.toString().orEmpty().lowercase()
        if (msg.contains("network")) {
            GoogleSignInOutcome.Failure("Ошибка сети при обращении к Google. Проверьте интернет и повторите попытку.")
        } else {
            GoogleSignInOutcome.Failure(
                "Сервисы Google вернули ошибку (${throwable.type.substringAfterLast('.')}). Проверьте Google Play Services и настройки OAuth в Firebase Console."
            )
        }
    }

    is GetCredentialException ->
        GoogleSignInOutcome.Failure(
            "Не удалось открыть окно входа Google (${throwable.type.substringAfterLast('.')}). Проверьте интернет и настройки Firebase/OAuth."
        )

    else ->
        GoogleSignInOutcome.Failure(
            "Не удалось выполнить вход через Google. Проверьте интернет-соединение и попробуйте снова."
        )
}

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

        Log.i(AUTH_TAG, "Firebase Google Sign-In succeeded.")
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
        val finalOutcome = if (primaryOutcome is GoogleSignInOutcome.NoCredentials) {
            Log.i(AUTH_TAG, "Primary SIWG returned NoCredentials; trying single-option GoogleId fallback.")
            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            executeGoogleCredentialSignIn(activity, credentialManager, fallbackRequest)
        } else {
            primaryOutcome
        }

        when (finalOutcome) {
            GoogleSignInOutcome.Success -> onAuthSuccess()
            GoogleSignInOutcome.Cancelled -> onAuthCancelled()
            GoogleSignInOutcome.NoCredentials -> onAuthError(
                "На устройстве не найден доступный аккаунт Google или запрос отклонён OAuth. " +
                    "Добавьте аккаунт Google в настройках Android и проверьте SHA-1/SHA-256 в Firebase Console."
            )
            is GoogleSignInOutcome.Failure -> onAuthError(finalOutcome.message)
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
