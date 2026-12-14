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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthHelperTest {

    @Test
    fun genuineUserCancellation_afterDialogShown_returnsCancelled() {
        val outcome = classifyCancellation(
            rawMessage = "activity is cancelled by the user.",
            elapsedMs = 1800L
        )
        assertEquals(GoogleSignInOutcome.Cancelled, outcome)
    }

    @Test
    fun instantCancellation_underThreshold_returnsActionableFailure() {
        val outcome = classifyCancellation(
            rawMessage = "activity is cancelled by the user.",
            elapsedMs = 80L
        )
        assertTrue(outcome is GoogleSignInOutcome.Failure)
        val msg = (outcome as GoogleSignInOutcome.Failure).message
        assertTrue(msg.contains("SHA-1"))
    }

    @Test
    fun technicalCancellation_developerConsoleError_returnsFailure() {
        val outcome = classifyCancellation(
            rawMessage = "16: Developer console is not set up correctly",
            elapsedMs = 900L
        )
        assertTrue(outcome is GoogleSignInOutcome.Failure)
    }

    @Test
    fun cooldownBlockedCancellation_returnsCooldownMessage() {
        val outcome = classifyCancellation(
            rawMessage = "Caller has been temporarily blocked due to too many canceled sign-in prompts",
            elapsedMs = 500L
        )
        assertTrue(outcome is GoogleSignInOutcome.Failure)
        val msg = (outcome as GoogleSignInOutcome.Failure).message
        assertTrue(msg.contains("временно ограничил"))
    }

    @Test
    fun credentialExceptions_mapToClearRussianOutcomes() {
        assertEquals(
            GoogleSignInOutcome.NoCredentials,
            mapAuthThrowableToOutcome(NoCredentialException("No credentials"), 200L)
        )
        assertTrue(
            mapAuthThrowableToOutcome(GetCredentialInterruptedException("interrupted"), 200L)
                is GoogleSignInOutcome.Failure
        )
        assertTrue(
            mapAuthThrowableToOutcome(GetCredentialUnsupportedException("unsupported"), 200L)
                is GoogleSignInOutcome.Failure
        )
        assertTrue(
            mapAuthThrowableToOutcome(GetCredentialProviderConfigurationException("no provider"), 200L)
                is GoogleSignInOutcome.Failure
        )
        assertTrue(
            mapAuthThrowableToOutcome(GetCredentialCancellationException("activity is cancelled by the user"), 1200L)
                is GoogleSignInOutcome.Cancelled
        )
    }

    @Test
    fun firebaseAuthErrorCodes_andCustomExceptions_mapToActionableRussianMessages() {
        assertTrue(
            mapFirebaseErrorCodeToMessage("ERROR_OPERATION_NOT_ALLOWED").contains("Firebase Console")
        )
        assertTrue(
            mapFirebaseErrorCodeToMessage("ERROR_INVALID_CREDENTIAL").contains("Web Client ID")
        )
        assertTrue(
            mapFirebaseErrorCodeToMessage("ERROR_USER_DISABLED").contains("отключён")
        )
        assertTrue(
            mapFirebaseErrorCodeToMessage("ERROR_NETWORK_REQUEST_FAILED").contains("интернет")
        )
        assertTrue(
            mapFirebaseErrorCodeToMessage("ERROR_TOO_MANY_REQUESTS").contains("Слишком много")
        )
        val unknownOutcome = mapAuthThrowableToOutcome(IllegalStateException("network failure"), 300L)
        assertTrue(unknownOutcome is GoogleSignInOutcome.Failure)
    }
}
