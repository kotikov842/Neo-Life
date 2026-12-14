package com.example

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.auth.GoogleSignInOutcome
import com.example.auth.classifyCancellation
import com.example.auth.mapAuthThrowableToOutcome
import com.example.auth.mapFirebaseErrorCodeToMessage
import com.example.auth.shouldFallbackToWebGoogleSignIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthHelperTest {

    @Test
    fun genuineUserCancellation_afterDialogShown_returnsCancelled_andDoesNotFallback() {
        val outcome = classifyCancellation(
            rawMessage = "activity is cancelled by the user.",
            elapsedMs = 1800L
        )
        assertEquals(GoogleSignInOutcome.Cancelled, outcome)
        assertFalse(shouldFallbackToWebGoogleSignIn(outcome))
    }

    @Test
    fun instantCancellation_underThreshold_triggersWebFallback() {
        val outcome = classifyCancellation(
            rawMessage = "activity is cancelled by the user.",
            elapsedMs = 80L
        )
        assertTrue(outcome is GoogleSignInOutcome.TechnicalRejection)
        assertTrue(shouldFallbackToWebGoogleSignIn(outcome))
    }

    @Test
    fun technicalCancellation_developerConsoleError_triggersWebFallback() {
        val outcome = classifyCancellation(
            rawMessage = "16: Developer console is not set up correctly",
            elapsedMs = 900L
        )
        assertTrue(outcome is GoogleSignInOutcome.TechnicalRejection)
        assertTrue(shouldFallbackToWebGoogleSignIn(outcome))
    }

    @Test
    fun cooldownBlockedCancellation_triggersWebFallback() {
        val outcome = classifyCancellation(
            rawMessage = "Caller has been temporarily blocked due to too many canceled sign-in prompts",
            elapsedMs = 500L
        )
        assertTrue(outcome is GoogleSignInOutcome.TechnicalRejection)
        assertTrue(shouldFallbackToWebGoogleSignIn(outcome))
    }

    @Test
    fun credentialExceptions_mapAndFallbackCorrectly() {
        val noCred = mapAuthThrowableToOutcome(NoCredentialException("No credentials"), 200L)
        assertEquals(GoogleSignInOutcome.NoCredentials, noCred)
        assertTrue(shouldFallbackToWebGoogleSignIn(noCred))

        val unsupported = mapAuthThrowableToOutcome(GetCredentialUnsupportedException("unsupported"), 200L)
        assertTrue(unsupported is GoogleSignInOutcome.TechnicalRejection)
        assertTrue(shouldFallbackToWebGoogleSignIn(unsupported))

        val noProvider = mapAuthThrowableToOutcome(GetCredentialProviderConfigurationException("no provider"), 200L)
        assertTrue(noProvider is GoogleSignInOutcome.TechnicalRejection)
        assertTrue(shouldFallbackToWebGoogleSignIn(noProvider))

        val interrupted = mapAuthThrowableToOutcome(GetCredentialInterruptedException("interrupted"), 200L)
        assertTrue(interrupted is GoogleSignInOutcome.Failure)
        assertFalse(shouldFallbackToWebGoogleSignIn(interrupted))

        val cancelled = mapAuthThrowableToOutcome(
            GetCredentialCancellationException("activity is cancelled by the user"),
            1200L
        )
        assertEquals(GoogleSignInOutcome.Cancelled, cancelled)
    }

    @Test
    fun firebaseAuthErrorCodes_andWebCancel_mapCorrectly() {
        assertTrue(mapFirebaseErrorCodeToMessage("ERROR_OPERATION_NOT_ALLOWED").contains("Firebase Console"))
        assertTrue(mapFirebaseErrorCodeToMessage("ERROR_INVALID_CREDENTIAL").contains("Web Client ID"))
        assertTrue(mapFirebaseErrorCodeToMessage("ERROR_USER_DISABLED").contains("отключён"))
        assertTrue(mapFirebaseErrorCodeToMessage("ERROR_NETWORK_REQUEST_FAILED").contains("интернет"))
        assertTrue(mapFirebaseErrorCodeToMessage("ERROR_WEB_INTERNAL_ERROR").contains("браузера"))
        assertEquals(
            GoogleSignInOutcome.Cancelled,
            mapAuthThrowableToOutcome(IllegalStateException("The web operation was canceled by the user."), 1500L)
        )
    }
}
