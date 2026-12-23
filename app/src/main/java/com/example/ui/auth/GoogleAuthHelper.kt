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
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleAuthResult {
    data class Success(val user: FirebaseUser) : GoogleAuthResult
    data object Cancelled : GoogleAuthResult
    data class Error(val message: String) : GoogleAuthResult
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun attemptAutoSignIn(context: Context): GoogleAuthResult {
    val auth = FirebaseAuth.getInstance()
    auth.currentUser?.let { return GoogleAuthResult.Success(it) }

    val activity = context.findActivity()
        ?: return GoogleAuthResult.Cancelled

    val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        .orEmpty()
    if (webClientId.isBlank()) {
        return GoogleAuthResult.Cancelled
    }

    return try {
        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
            if (user != null) GoogleAuthResult.Success(user) else GoogleAuthResult.Cancelled
        } else {
            GoogleAuthResult.Cancelled
        }
    } catch (_: NoCredentialException) {
        GoogleAuthResult.Cancelled
    } catch (_: GetCredentialCancellationException) {
        Log.w("Auth", "Silent Google sign-in cancelled by user")
        GoogleAuthResult.Cancelled
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Auth", "Silent sign-in unavailable: ${e.message}")
        GoogleAuthResult.Cancelled
    }
}

suspend fun signInWithGoogleInteractive(context: Context): GoogleAuthResult {
    val activity = context.findActivity()
        ?: return GoogleAuthResult.Error("No se encontró una ventana activa para iniciar sesión.")

    val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        .orEmpty()
    if (webClientId.isBlank()) {
        return GoogleAuthResult.Error("Falta la configuración OAuth de Google en el proyecto.")
    }

    return try {
        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
            val user = authResult.user
            if (user != null) {
                GoogleAuthResult.Success(user)
            } else {
                GoogleAuthResult.Error("No se pudo obtener la sesión de Google.")
            }
        } else {
            GoogleAuthResult.Error("Tipo de credencial no compatible.")
        }
    } catch (_: GetCredentialCancellationException) {
        Log.w("Auth", "Google sign-in cancelled by user")
        GoogleAuthResult.Cancelled
    } catch (e: GetCredentialException) {
        Log.e("Auth", "CredentialManager error", e)
        GoogleAuthResult.Error("No se pudo completar el acceso con Google: ${e.localizedMessage ?: "intenta de nuevo"}")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("Auth", "Unexpected Google sign-in error", e)
        GoogleAuthResult.Error("Error al iniciar sesión: ${e.localizedMessage ?: "intenta nuevamente"}")
    }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
        FirebaseAuth.getInstance().signOut()
    }
}
