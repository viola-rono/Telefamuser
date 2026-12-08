package com.developersforrum.company.app.security

import android.content.Context
import android.content.MutableContextWrapper
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.developersforrum.company.app.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.SecureRandom

sealed interface GoogleAuthOutcome {
    data class Success(val idToken: String, val nonce: String) : GoogleAuthOutcome
    data object Cancelled : GoogleAuthOutcome
    data class Failure(val reason: String) : GoogleAuthOutcome
}

object GoogleSignInHelper {

    private fun generateSecureNonce(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    suspend fun requestGoogleSignIn(activityContext: Context): GoogleAuthOutcome {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (webClientId.isBlank() || webClientId == "YOUR_GOOGLE_WEB_CLIENT_ID") {
            return GoogleAuthOutcome.Failure("google_client_not_configured")
        }

        val nonce = generateSecureNonce()
        val option = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
            .setNonce(nonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        val mutableContext = MutableContextWrapper(activityContext)

        return try {
            val response = credentialManager.getCredential(
                context = mutableContext,
                request = request
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleAuthOutcome.Success(idToken = googleCred.idToken, nonce = nonce)
            } else {
                GoogleAuthOutcome.Failure("unexpected_credential_type")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleAuthOutcome.Cancelled
        } catch (_: GetCredentialException) {
            GoogleAuthOutcome.Failure("credential_error")
        } catch (_: Exception) {
            GoogleAuthOutcome.Failure("unexpected_error")
        }
    }

    suspend fun clearSession(context: Context) {
        runCatching {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
