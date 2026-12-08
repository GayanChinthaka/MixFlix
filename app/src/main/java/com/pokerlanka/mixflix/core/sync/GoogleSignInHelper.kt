package com.pokerlanka.mixflix.core.sync

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import org.json.JSONObject

/** A Google account the viewer chose, with the ID token Firebase signs in with. */
data class GoogleIdentity(
    val idToken: String,
    val email: String,
    val displayName: String?,
    val givenName: String?
)

/** The viewer closed the Google account chooser. Not an error to show. */
class SignInCancelledException : Exception()

/**
 * Asks for a Google account through Credential Manager. The web client id comes from
 * google-services.json, so it is looked up by name: a build without that file has none.
 */
class GoogleSignInHelper(context: Context) {

    private val appContext = context.applicationContext

    private val webClientId: String? = run {
        val id = appContext.resources.getIdentifier("default_web_client_id", "string", appContext.packageName)
        if (id == 0) null else appContext.getString(id).takeIf { it.isNotBlank() }
    }

    val isAvailable: Boolean get() = webClientId != null && SyncManager.get(appContext).isConfigured

    /**
     * Shows the Google account chooser. With [preferSignedIn], an account already used with
     * this app is picked without asking when there is only one.
     */
    suspend fun signIn(activity: Activity, preferSignedIn: Boolean = false): GoogleIdentity {
        val clientId = webClientId ?: throw SyncException(R.string.sync_error_not_configured)
        val manager = CredentialManager.create(activity)
        if (preferSignedIn) {
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(clientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            try {
                return request(manager, activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
            } catch (_: NoCredentialException) {
                // No account used here before: show the full chooser below.
            }
        }
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        return request(manager, activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
    }

    private suspend fun request(manager: CredentialManager, activity: Activity, request: GetCredentialRequest): GoogleIdentity {
        val credential = try {
            manager.getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw SignInCancelledException()
        } catch (e: NoCredentialException) {
            throw e
        } catch (e: GetCredentialProviderConfigurationException) {
            AppLog.w("Google sign-in is not supported on this device", e)
            throw SyncException(R.string.sync_error_device_unsupported, e)
        } catch (e: GetCredentialUnsupportedException) {
            AppLog.w("Google sign-in is not supported on this device", e)
            throw SyncException(R.string.sync_error_device_unsupported, e)
        } catch (e: GetCredentialException) {
            AppLog.w("Google sign-in failed (${e.type})", e)
            throw SyncException(R.string.sync_error_sign_in, e)
        }
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw SyncException(R.string.sync_error_sign_in)
        }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        return GoogleIdentity(
            idToken = google.idToken,
            email = google.id,
            displayName = google.displayName,
            givenName = google.givenName
        )
    }

    /** Forgets the chosen account, so the chooser shows again next time. */
    suspend fun clear() {
        suspendRunCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
            .onFailure { AppLog.w("Could not clear the Google sign-in", it) }
    }

    companion object {
        /**
         * The email inside a Google ID token, read without checking the token (Firebase checks
         * it on sign-in). Used only to compare with the account a TV is already connected to.
         */
        fun emailInToken(idToken: String): String? = claim(idToken, "email")

        /** The first name inside a Google ID token, to name a new account. */
        fun givenNameInToken(idToken: String): String? = claim(idToken, "given_name") ?: claim(idToken, "name")

        private fun claim(idToken: String, name: String): String? = runCatching {
            val payload = idToken.split('.')[1]
            val flags = android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
            val json = String(android.util.Base64.decode(payload, flags), Charsets.UTF_8)
            JSONObject(json).optString(name).takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
