package net.ramadas.caldash.data.tasks

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Wraps Google Identity Services authorization for the Google Tasks scope.
 * Requires an Android OAuth client registered for this package + signing SHA-1.
 */
class GoogleTasksAuth(private val context: Context) {

    sealed interface Result {
        data class Token(val accessToken: String, val email: String?) : Result
        data class NeedsUserConsent(val pendingIntent: PendingIntent) : Result
        data class Failed(val error: Throwable) : Result
    }

    private fun request(accountName: String?): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(TASKS_SCOPE)))
        .apply { if (!accountName.isNullOrBlank()) setAccount(Account(accountName, ACCOUNT_TYPE)) }
        .build()

    /** Authorizes [accountName] (or lets Google pick when null) for the Tasks scope. */
    suspend fun authorize(accountName: String?): Result = try {
        Identity.getAuthorizationClient(context).authorize(request(accountName)).await().toResult(accountName)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.Failed(e)
    }

    fun handleConsentResult(data: Intent?, accountName: String?): Result = try {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).toResult(accountName)
    } catch (e: Exception) {
        Result.Failed(e)
    }

    private fun AuthorizationResult.toResult(accountName: String?): Result {
        val pending = pendingIntent
        if (hasResolution() && pending != null) return Result.NeedsUserConsent(pending)
        val token = accessToken ?: return Result.Failed(IllegalStateException("No access token"))
        return Result.Token(token, accountName)
    }

    companion object {
        const val ACCOUNT_TYPE = "com.google"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"
    }
}
