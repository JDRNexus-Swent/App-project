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
 * Why an authentication step failed; the sign-in and sign-up screens pick the text shown for it.
 *
 * The repository returns the values for the failures its backend reports; `AuthViewModel` also uses
 * some of them for the checks it runs before calling the repository, such as [INVALID_EMAIL] and
 * [EMPTY_PASSWORD], and adds the ones about the password length, the Google picker and an account
 * that needs recovery ([ACCOUNT_NEEDS_RECOVERY]).
 */
enum class AuthError {
  /** The email is empty or not shaped like an address. */
  INVALID_EMAIL,
  /** The password does not match the account. */
  WRONG_PASSWORD,
  /**
   * The server rejected the credentials (email and password, or a Google credential) without saying
   * which part is wrong.
   */
  INVALID_CREDENTIALS,
  /** No account exists for this email. */
  USER_NOT_FOUND,
  /** Sign-up used an email that already has an account. */
  EMAIL_ALREADY_IN_USE,
  /** The email already has an account created through another provider (email or Google). */
  ACCOUNT_EXISTS_WITH_DIFFERENT_PROVIDER,
  /** The server refused the password as too weak, or no password was given. */
  WEAK_PASSWORD,
  /** The sign-up username is blank. */
  INVALID_USERNAME,
  /** The trimmed sign-up username is shorter than `UserProfile.USERNAME_MIN_LENGTH`. */
  USERNAME_TOO_SHORT,
  /** The trimmed sign-up username is longer than `UserProfile.USERNAME_MAX_LENGTH`. */
  USERNAME_TOO_LONG,
  /** Sign-in was attempted with an empty password. */
  EMPTY_PASSWORD,
  /**
   * No signed-in account matches the request: it was deleted or disabled, its session was revoked,
   * or nobody is signed in.
   */
  SESSION_NOT_FOUND,
  /** The Google ID token is blank, so it cannot be verified. */
  INVALID_GOOGLE_CREDENTIAL,
  /** The device could not reach the server. */
  NETWORK_ERROR,
  /** The server blocked the request after too many attempts. */
  TOO_MANY_REQUESTS,
  /** Any failure the other values do not describe. */
  UNKNOWN,
  /** The sign-up password is shorter than `AuthViewModel.MIN_PASSWORD_LENGTH`. */
  PASSWORD_TOO_SHORT,
  /** The Google picker returned a credential that is not a Google ID token. */
  UNSUPPORTED_GOOGLE_CREDENTIAL,
  /** The device has no Google account to sign in with. */
  NO_GOOGLE_ACCOUNT,
  /** The Google picker could not be started. */
  GOOGLE_SIGN_IN_UNAVAILABLE,
  /** Google sign-in failed in a way the other Google values do not describe. */
  GOOGLE_SIGN_IN_FAILED,
  /**
   * Sign-up created the account but could not finish or clean up. Never returned by a repository:
   * `AuthViewModel` produces it from [AuthResult.AccountCreatedNeedsRecovery].
   */
  ACCOUNT_NEEDS_RECOVERY,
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
  ) : AuthResult<Nothing>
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
