// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MAX_LENGTH
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MIN_LENGTH
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the sign-in and sign-up screens show.
 *
 * @property email text in the email field.
 * @property password text in the password field.
 * @property username text in the sign-up username field.
 * @property emailError why the email field is invalid, or `null` when there is nothing to show.
 * @property passwordError why the password field is invalid, or `null` when there is nothing to
 *   show.
 * @property usernameError why the username field is invalid, or `null` when there is nothing to
 *   show.
 * @property status state of the last authentication request.
 */
data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val username: String = "",
    val emailError: AuthError? = null,
    val passwordError: AuthError? = null,
    val usernameError: AuthError? = null,
    val status: AuthStatus = AuthStatus.Idle,
    /** The user asked to sign out while some changes have not reached the server yet. */
    val isSignOutWarningShown: Boolean = false,
    /**
     * A sign-out has just succeeded, and the screen has not left yet; it calls
     * [AuthViewModel.onSignedOutHandled] once it has. A flag rather than the status, since a
     * sign-out that ends at once goes from [AuthStatus.Idle] back to [AuthStatus.Idle].
     */
    val isSignedOut: Boolean = false,
)

/** State of the last authentication request. */
sealed interface AuthStatus {
  /** No request is running and nothing failed. */
  data object Idle : AuthStatus

  /** A request is running; the screens disable their buttons. */
  data object Loading : AuthStatus

  /** [user] is signed in. */
  data class Success(val user: AuthUser) : AuthStatus

  /** The last request or form check failed for [error]; the screens pick the text shown. */
  data class Error(val error: AuthError) : AuthStatus
}

/** Whether a user is signed in, as reported by [AuthRepository.authState]. */
sealed interface SessionState {
  /** The repository has not reported the session yet. */
  data object Checking : SessionState

  /** An account is signed in. */
  data object SignedIn : SessionState

  /** Nobody is signed in. */
  data object SignedOut : SessionState
}

/**
 * Validates the sign-in and sign-up forms and runs email, Google and sign-out requests. Errors are
 * exposed as [AuthError] values, in [AuthStatus.Error] and the field errors of [AuthUiState]. It
 * also reports the session found at launch ([launchSession]) and when a signed-in session ends
 * ([sessionEnded]).
 *
 * @param repository Authenticates the user.
 * @param workspaceRepository Tells, before signing out, whether changes made offline have not
 *   reached the server yet (see [requestSignOut]).
 */
class AuthViewModel(
    private val repository: AuthRepository,
    private val workspaceRepository: WorkspaceRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AuthUiState())
  /** The form and request state the screens render. */
  val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

  // The last session the repository reported; only used to spot a session that ends.
  private var currentSession: SessionState = SessionState.Checking

  private val _launchSession = MutableStateFlow<SessionState>(SessionState.Checking)

  /**
   * The session found when the app started. It leaves [SessionState.Checking] once and then never
   * changes, so the app can pick its first screen from it without reacting to later sign-ins.
   */
  val launchSession: StateFlow<SessionState> = _launchSession.asStateFlow()

  private val _sessionEnded = MutableStateFlow(false)

  /**
   * True from the moment a signed-in session ends (sign-out, expired token, deleted account) until
   * [onSessionEndHandled] is called. Kept as state, not as a transition to observe, so a screen
   * that starts collecting after the session ended still sees it.
   */
  val sessionEnded: StateFlow<Boolean> = _sessionEnded.asStateFlow()

  /** Marks the end of the session as handled, once the app has left the signed-in screens. */
  fun onSessionEndHandled() {
    _sessionEnded.value = false
  }

  init {
    viewModelScope.launch { observeSession() }
  }

  private suspend fun observeSession() {
    // A failing auth state is treated as signed out: the user can still sign in again.
    repository.authState
        .catch { failure ->
          if (failure is CancellationException) throw failure
          Log.e("AuthViewModel", "Auth state unavailable", failure)
          emit(null)
        }
        .collect { user ->
          val previous = currentSession
          val session = if (user == null) SessionState.SignedOut else SessionState.SignedIn
          currentSession = session
          if (_launchSession.value == SessionState.Checking) {
            _launchSession.value = session
            // Checked in the background: the user is not kept waiting, even offline.
            if (session == SessionState.SignedIn) viewModelScope.launch { refreshSession() }
          }
          val ended = previous == SessionState.SignedIn && session == SessionState.SignedOut
          if (session == SessionState.SignedIn) _sessionEnded.value = false
          if (ended) _sessionEnded.value = true
          // The session ended outside a request of this ViewModel (expired, deleted account):
          // forget the previous user's form. A running request handles its own state.
          if (ended && _uiState.value.status !is AuthStatus.Loading) {
            // Keeps a sign-out of this ViewModel that Home has not handled yet.
            _uiState.update { AuthUiState(isSignedOut = it.isSignedOut) }
          }
        }
  }

  private suspend fun refreshSession() {
    try {
      // An invalid session is signed out by the repository and reported through authState.
      repository.refreshSession()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (failure: Exception) {
      Log.e("AuthViewModel", "Session check failed", failure)
    }
  }

  /**
   * Updates the email field and clears its error once the address is valid. Any [AuthStatus.Error]
   * goes back to [AuthStatus.Idle], unless a request is running or succeeded.
   */
  fun onEmailChange(email: String) = updateInput { copy(email = email) }

  /**
   * Updates the password field and clears its error once the rule behind it is met: the sign-in
   * [AuthError.EMPTY_PASSWORD] error at the first character, the sign-up length error at
   * [MIN_PASSWORD_LENGTH] characters. Any [AuthStatus.Error] goes back to [AuthStatus.Idle], unless
   * a request is running or succeeded.
   */
  fun onPasswordChange(password: String) = updateInput { copy(password = password) }

  /**
   * Updates the username field and clears its error once the rule that produced it is met. Any
   * [AuthStatus.Error] goes back to [AuthStatus.Idle], unless a request is running or succeeded.
   */
  fun onUsernameChange(username: String) = updateInput { copy(username = username) }

  /**
   * Removes the field errors and turns an [AuthStatus.Error] back into [AuthStatus.Idle], keeping
   * the typed email, password and username.
   *
   * [SignInScreen] and [SignUpScreen] share one instance of this ViewModel in `JDRNexusApp`, so
   * each of them calls this before switching to the other; otherwise an error from one screen would
   * show on the other. A running request ([AuthStatus.Loading]) or a finished one
   * ([AuthStatus.Success]) is left untouched.
   */
  fun clearErrors() {
    _uiState.update {
      it.copy(
          emailError = null,
          passwordError = null,
          usernameError = null,
          status = if (it.status is AuthStatus.Error) AuthStatus.Idle else it.status,
      )
    }
  }

  /**
   * Validates the form for sign-up (valid email, password of at least [MIN_PASSWORD_LENGTH]
   * characters, a username of [USERNAME_MIN_LENGTH] to [USERNAME_MAX_LENGTH] characters) and
   * creates the account. Ignored while a request is running or after a sign-in or sign-up has
   * succeeded. If validation fails, sets the field errors (and the status to [AuthStatus.Error] for
   * the first of them) and sends no request.
   */
  fun signUp() {
    if (isAuthenticationLocked()) return
    val form = _uiState.value
    validate(form, isSignUp = true)?.let {
      setStatus(AuthStatus.Error(it))
      return
    }

    authenticate {
      repository.signUpWithEmail(
          email = form.email.trim(),
          password = form.password,
          username = form.username.trim(),
      )
    }
  }

  /**
   * Validates the email and a non-empty password, then signs in. Ignored while a request is running
   * or after a sign-in or sign-up has succeeded. If validation fails, sets the field errors (and
   * the status to [AuthStatus.Error] for the first of them) and sends no request.
   */
  fun signIn() {
    if (isAuthenticationLocked()) return
    val form = _uiState.value
    validate(form, isSignUp = false)?.let {
      setStatus(AuthStatus.Error(it))
      return
    }

    authenticate { repository.signInWithEmail(form.email.trim(), form.password) }
  }

  /**
   * Signs out, unless some changes made offline have not reached the server yet: signing out would
   * lose them, so [AuthUiState.isSignOutWarningShown] becomes true instead, and the screen asks the
   * user to [confirmSignOut] or [dismissSignOutWarning].
   *
   * The status is [AuthStatus.Loading] from the call, through the check, until the sign-out ends;
   * it goes back to [AuthStatus.Idle] when the warning opens. Ignored while already loading.
   */
  fun requestSignOut() {
    if (_uiState.value.status is AuthStatus.Loading) return
    setStatus(AuthStatus.Loading)
    viewModelScope.launch {
      if (workspaceRepository.hasPendingWrites()) {
        _uiState.update { it.copy(status = AuthStatus.Idle, isSignOutWarningShown = true) }
      } else {
        performSignOut()
      }
    }
  }

  /** Closes the unsynced-changes warning and signs out anyway; the unsynced changes are lost. */
  fun confirmSignOut() {
    _uiState.update { it.copy(isSignOutWarningShown = false) }
    signOut()
  }

  /** Closes the unsynced-changes warning and stays signed in. */
  fun dismissSignOutWarning() {
    _uiState.update { it.copy(isSignOutWarningShown = false) }
  }

  /** Signs out at once, without checking for unsynced changes; see [requestSignOut]. */
  fun signOut() {
    if (_uiState.value.status is AuthStatus.Loading) return
    setStatus(AuthStatus.Loading)
    viewModelScope.launch { performSignOut() }
  }

  /** The screen has left after [AuthUiState.isSignedOut]; clears that flag. */
  fun onSignedOutHandled() {
    _uiState.update { it.copy(isSignedOut = false) }
  }

  /**
   * Signs out with the repository, the status being already [AuthStatus.Loading]. Success clears
   * the form and sets [AuthUiState.isSignedOut].
   */
  private suspend fun performSignOut() {
    val status =
        try {
          when (val result = repository.signOut()) {
            is AuthResult.Success -> AuthStatus.Idle
            is AuthResult.Failure -> AuthStatus.Error(result.error)
            is AuthResult.AccountCreatedNeedsRecovery ->
                AuthStatus.Error(AuthError.ACCOUNT_NEEDS_RECOVERY)
          }
        } catch (cancellation: CancellationException) {
          setStatus(AuthStatus.Idle)
          throw cancellation
        } catch (_: Exception) {
          AuthStatus.Error(AuthError.UNKNOWN)
        }

    // Idle here only after a successful sign-out; a cancellation never reaches this line.
    _uiState.update {
      if (status == AuthStatus.Idle) {
        // Nothing typed by the signed-out user stays in the shared sign-in form.
        AuthUiState(isSignedOut = true)
      } else {
        it.copy(status = status)
      }
    }
  }

  /**
   * Opens the Google account picker through [credentialManager] and signs in with the chosen
   * account. Closing the picker returns to [AuthStatus.Idle] without an error. Ignored while a
   * request is running or after a sign-in or sign-up has succeeded.
   */
  fun googleSignIn(
      context: Context,
      credentialManager: CredentialManager,
  ) {
    if (isAuthenticationLocked()) return
    setStatus(AuthStatus.Loading)

    viewModelScope.launch {
      try {
        val googleOption =
            GetSignInWithGoogleOption.Builder(
                    serverClientId = context.getString(R.string.default_web_client_id)
                )
                .build()

        val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()

        val credential =
            credentialManager
                .getCredential(
                    context = context,
                    request = request,
                )
                .credential

        if (
            credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
          val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
          if (googleCredential.idToken.isBlank()) {
            setStatus(AuthStatus.Error(AuthError.INVALID_GOOGLE_CREDENTIAL))
          } else {
            setStatus(authenticateRequest { repository.signInWithGoogle(googleCredential.idToken) })
          }
        } else {
          setStatus(AuthStatus.Error(AuthError.UNSUPPORTED_GOOGLE_CREDENTIAL))
        }
      } catch (e: GetCredentialCancellationException) {
        // Closing the Google picker is not an authentication failure.
        setStatus(AuthStatus.Idle)
        Log.d("AuthViewModel", "Google sign-in cancelled", e)
      } catch (e: NoCredentialException) {
        setStatus(AuthStatus.Error(AuthError.NO_GOOGLE_ACCOUNT))
        Log.e("AuthViewModel", "No Google credential available", e)
      } catch (e: GetCredentialException) {
        setStatus(AuthStatus.Error(AuthError.GOOGLE_SIGN_IN_UNAVAILABLE))
        Log.e("AuthViewModel", "Credential Manager error", e)
      } catch (e: CancellationException) {
        setStatus(AuthStatus.Idle)
        throw e
      } catch (e: Exception) {
        setStatus(AuthStatus.Error(AuthError.GOOGLE_SIGN_IN_FAILED))
        Log.e("AuthViewModel", "Unexpected Google sign-in error", e)
      }
    }
  }

  /**
   * Signs in with a Google ID [token] already obtained; a blank token fails without a request.
   * Ignored while a request is running or after a sign-in or sign-up has succeeded.
   */
  fun signInWithGoogle(token: String) {
    if (isAuthenticationLocked()) return
    if (token.isBlank()) {
      setStatus(AuthStatus.Error(AuthError.INVALID_GOOGLE_CREDENTIAL))
      return
    }

    authenticate { repository.signInWithGoogle(token) }
  }

  private fun authenticate(request: suspend () -> AuthResult<AuthUser>) {
    if (isAuthenticationLocked()) return
    setStatus(AuthStatus.Loading)

    viewModelScope.launch {
      try {
        setStatus(authenticateRequest(request))
      } catch (cancellation: CancellationException) {
        setStatus(AuthStatus.Idle)
        throw cancellation
      }
    }
  }

  private suspend fun authenticateRequest(request: suspend () -> AuthResult<AuthUser>): AuthStatus =
      try {
        when (val result = request()) {
          is AuthResult.Success -> AuthStatus.Success(result.value)
          is AuthResult.Failure -> AuthStatus.Error(result.error)
          is AuthResult.AccountCreatedNeedsRecovery ->
              AuthStatus.Error(AuthError.ACCOUNT_NEEDS_RECOVERY)
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        AuthStatus.Error(AuthError.UNKNOWN)
      }

  /**
   * Whether a request is running ([AuthStatus.Loading]) or has already signed the user in
   * ([AuthStatus.Success]). Reads the current state, not the last value a screen composed.
   */
  fun isAuthenticationLocked(): Boolean =
      _uiState.value.status.let { it is AuthStatus.Loading || it is AuthStatus.Success }

  private fun validate(form: AuthUiState, isSignUp: Boolean): AuthError? {
    val emailError = if (!isValidEmail(form.email)) AuthError.INVALID_EMAIL else null
    // The length rule is a sign-up policy. On sign-in, any non-empty password goes to the
    // repository, which reports a wrong one as AuthError.INVALID_CREDENTIALS.
    val passwordError =
        when {
          isSignUp && form.password.length < MIN_PASSWORD_LENGTH -> AuthError.PASSWORD_TOO_SHORT
          !isSignUp && form.password.isEmpty() -> AuthError.EMPTY_PASSWORD
          else -> null
        }
    val usernameError = if (isSignUp) usernameError(form.username) else null

    _uiState.update {
      it.copy(
          emailError = emailError,
          passwordError = passwordError,
          usernameError = usernameError,
      )
    }
    return emailError ?: passwordError ?: usernameError
  }

  private fun updateInput(update: AuthUiState.() -> AuthUiState) {
    _uiState.update { state ->
      state.update().let { updated ->
        updated.copy(
            emailError = updated.emailError?.takeUnless { isValidEmail(updated.email) },
            // Each password error disappears once the rule that produced it is met: any
            // character for the sign-in "empty" error, the full length for the sign-up one.
            passwordError =
                updated.passwordError?.takeUnless { error ->
                  if (error == AuthError.EMPTY_PASSWORD) {
                    updated.password.isNotEmpty()
                  } else {
                    updated.password.length >= MIN_PASSWORD_LENGTH
                  }
                },
            // The username error stays only while the same rule still fails, so it disappears as
            // soon as the typed name meets the rule that produced it.
            usernameError = updated.usernameError?.takeIf { it == usernameError(updated.username) },
            status =
                if (updated.status is AuthStatus.Loading || updated.status is AuthStatus.Success) {
                  updated.status
                } else {
                  AuthStatus.Idle
                },
        )
      }
    }
  }

  private fun isValidEmail(email: String): Boolean = EMAIL_PATTERN.matches(email.trim())

  /**
   * The sign-up error of [username], or `null` when it is valid: blank, then shorter than
   * [USERNAME_MIN_LENGTH] or longer than [USERNAME_MAX_LENGTH] once trimmed, the profile's rules.
   */
  private fun usernameError(username: String): AuthError? {
    val length = username.trim().length
    return when {
      username.isBlank() -> AuthError.INVALID_USERNAME
      length < USERNAME_MIN_LENGTH -> AuthError.USERNAME_TOO_SHORT
      length > USERNAME_MAX_LENGTH -> AuthError.USERNAME_TOO_LONG
      else -> null
    }
  }

  private fun setStatus(status: AuthStatus) {
    _uiState.update { it.copy(status = status) }
  }

  companion object {
    /** Shortest password sign-up accepts. */
    const val MIN_PASSWORD_LENGTH = 6
    /** Pattern an email must match before any request is sent. */
    val EMAIL_PATTERN = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
  }
}
