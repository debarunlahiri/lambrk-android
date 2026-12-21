package com.lambrk.android.ui.components.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.lambrk.android.core.config.AppConfig

sealed interface GoogleSignInResult {
    data class Success(val idToken: String) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Failure(val message: String) : GoogleSignInResult
}

/**
 * Launches the "Sign in with Google" sheet via Credential Manager and returns the ID token.
 * [activityContext] must be an Activity context.
 */
suspend fun requestGoogleIdToken(activityContext: Context): GoogleSignInResult {
    val clientId = AppConfig.GOOGLE_WEB_CLIENT_ID
    if (clientId.isBlank()) {
        return GoogleSignInResult.Failure("Google sign-in isn't available right now. Please sign in another way.")
    }
    val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleSignInResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            GoogleSignInResult.Failure(com.lambrk.android.core.common.UserMessages.SIGN_IN_FAILED)
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleSignInResult.Cancelled
    } catch (e: GetCredentialException) {
        GoogleSignInResult.Failure(com.lambrk.android.core.common.UserMessages.SIGN_IN_FAILED)
    }
}
