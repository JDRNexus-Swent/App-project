// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.authentication

import kotlinx.coroutines.flow.Flow

/**
 * The account currently signed in to the app.
 *
 * @property uid Firebase Authentication id of the account; other repositories key user data by it.
 * @property email email address of the account, or `null` when the provider does not share one.
 * @property username name the user chose at sign-up (or their Google display name), or `null` if
 *   the account never set one.
 */
data class AuthUser(val uid: String, val email: String?, val username: String?)

/**
 * Why an authentication step failed, with the message the sign-in and sign-up screens show for it.
 *
 * The repository returns the values for the failures its backend reports; `AuthViewModel` also uses
 * some of them for the checks it runs before calling the repository, such as [INVALID_EMAIL] and
 * [EMPTY_PASSWORD].
 *
 * @property message the sentence shown to the user.
 */
enum class AuthError(val message: String) {
  /** The email is empty or not shaped like an address. */
  INVALID_EMAIL("Enter a valid email address."),
  /** The password does not match the account. */
  WRONG_PASSWORD("The password is incorrect."),
  /**
   * The server rejected the credentials (email and password, or a Google credential) without saying
   * which part is wrong.
   */
  INVALID_CREDENTIALS("The email or password is incorrect."),
  /** No account exists for this email. */
  USER_NOT_FOUND("No account exists for this email address."),
  /** Sign-up used an email that already has an account. */
  EMAIL_ALREADY_IN_USE("An account with this email address already exists."),
  /** The email already has an account created through another provider (email or Google). */
  ACCOUNT_EXISTS_WITH_DIFFERENT_PROVIDER(
      "An account already exists for this email using a different sign-in method."
  ),
  /** The server refused the password as too weak, or no password was given. */
  WEAK_PASSWORD("Choose a stronger password."),
  /** The sign-up username is blank. */
  INVALID_USERNAME("Enter a username."),
  /** Sign-in was attempted with an empty password. */
  EMPTY_PASSWORD("Enter your password."),
  /**
   * No signed-in account matches the request: it was deleted or disabled, its session was revoked,
   * or nobody is signed in.
   */
  SESSION_NOT_FOUND("The signed-in account is no longer available."),
  /** The Google ID token is blank, so it cannot be verified. */
  INVALID_GOOGLE_CREDENTIAL("Google sign-in could not be verified. Try again."),
  /** The device could not reach the server. */
  NETWORK_ERROR("Couldn't connect. Check your internet connection and try again."),
  /** The server blocked the request after too many attempts. */
  TOO_MANY_REQUESTS("Too many attempts. Wait a little and try again."),
  /** Any failure the other values do not describe. */
  UNKNOWN("Something went wrong. Please try again."),
}

/** Outcome of an [AuthRepository] call. */
sealed interface AuthResult<out T> {
  /** The call succeeded and produced [value]. */
  data class Success<T>(val value: T) : AuthResult<T>

  /** The call failed for [error]. */
  data class Failure(val error: AuthError) : AuthResult<Nothing>

  /**
   * Sign-up created the account, then saving the username failed, and the cleanup (deleting the
   * account, then signing out) did not fully succeed. If the deletion failed, the account still
   * exists, so retrying sign-up with the same email would fail with
   * [AuthError.EMAIL_ALREADY_IN_USE]; the screen tells the user to sign in instead.
   *
   * @property usernameError why saving the username failed.
   * @property accountDeletionError why deleting the account failed, or `null` if it was deleted.
   * @property signOutError why signing out failed, or `null` if the user was signed out.
   */
  data class AccountCreatedNeedsRecovery(
      val usernameError: AuthError,
      val accountDeletionError: AuthError?,
      val signOutError: AuthError?,
  ) : AuthResult<Nothing> {
    /** What the screen tells the user: sign in with this email instead of retrying sign-up. */
    val message: String =
        "Your account was created, but setup and cleanup did not finish. Do not retry sign-up; " +
            "try signing in with this email or contact support."
  }
}

/**
 * Signs users up, in and out.
 *
 * Implementations never throw for an authentication failure: they return [AuthResult.Failure] with
 * an [AuthError] instead. Cancelling the calling coroutine still cancels the request.
 */
interface AuthRepository {
  /** The signed-in account, or `null` when nobody is signed in. Emits again on every change. */
  val authState: Flow<AuthUser?>

  /**
   * Creates an email account and saves [username], trimmed, on it. A [username] that is blank after
   * trimming returns [AuthResult.Failure] with [AuthError.INVALID_USERNAME] without any request.
   *
   * If the username cannot be saved, the new account is deleted and signed out so the user can
   * retry; if that cleanup fails too, the result is [AuthResult.AccountCreatedNeedsRecovery]. If
   * the calling coroutine is cancelled after the account was created, the cleanup still runs before
   * the cancellation propagates.
   *
   * @return the new [AuthUser], or a failure such as [AuthError.EMAIL_ALREADY_IN_USE].
   */
  suspend fun signUpWithEmail(
      email: String,
      password: String,
      username: String,
  ): AuthResult<AuthUser>

  /**
   * Signs in with an existing email account. Common failures are [AuthError.WRONG_PASSWORD],
   * [AuthError.INVALID_CREDENTIALS], [AuthError.USER_NOT_FOUND] and [AuthError.NETWORK_ERROR].
   */
  suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser>

  /**
   * Signs in with the ID token returned by the Google picker, creating the account on first use. A
   * blank [idToken] fails with [AuthError.INVALID_GOOGLE_CREDENTIAL] without any request.
   */
  suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser>

  /** Signs the current user out; if a user was signed in, [authState] then emits `null`. */
  suspend fun signOut(): AuthResult<Unit>

  /**
   * Checks with the server that the session kept from a previous launch is still valid.
   *
   * If the account was deleted or disabled, or its session revoked, the user is signed out (so
   * [authState] emits `null`) and [AuthError.SESSION_NOT_FOUND] is returned; it is also returned,
   * with nothing to sign out, when nobody is signed in. Any other failure, such as
   * [AuthError.NETWORK_ERROR] while offline, keeps the session. The default implementation, for
   * repositories with no server to ask, accepts the session as it is.
   */
  suspend fun refreshSession(): AuthResult<Unit> = AuthResult.Success(Unit)
}
