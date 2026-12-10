// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.PendingWritesWorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  @Test
  fun inputChangesAreExposedThroughState() {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())

    viewModel.onEmailChange("player@example.com")
    viewModel.onPasswordChange("password")
    viewModel.onUsernameChange("Player")

    assertEquals(
        AuthUiState(
            email = "player@example.com",
            password = "password",
            username = "Player",
        ),
        viewModel.uiState.value,
    )
  }

  @Test
  fun signUpRejectsInvalidEmailWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, email = "invalid")

    viewModel.signUp()

    assertEquals(AuthStatus.Error(AuthError.INVALID_EMAIL.message), viewModel.uiState.value.status)
    assertEquals(0, repository.signUpCalls)
  }

  @Test
  fun signUpRejectsShortPasswordWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, password = "12345")

    viewModel.signUp()

    assertEquals(
        AuthStatus.Error(
            "Password must be at least ${AuthViewModel.MIN_PASSWORD_LENGTH} characters."
        ),
        viewModel.uiState.value.status,
    )
    assertEquals(0, repository.signUpCalls)
  }

  @Test
  fun signUpRejectsBlankUsernameWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, username = "  ")

    viewModel.signUp()

    assertEquals(
        AuthStatus.Error(AuthError.INVALID_USERNAME.message),
        viewModel.uiState.value.status,
    )
    assertEquals(0, repository.signUpCalls)
  }

  @Test
  fun signUpExposesValidationErrorsOnTheirFieldsAndClearsThemWhenValid() {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())

    viewModel.signUp()

    assertEquals(AuthError.INVALID_EMAIL.message, viewModel.uiState.value.emailError)
    assertEquals(
        "Password must be at least ${AuthViewModel.MIN_PASSWORD_LENGTH} characters.",
        viewModel.uiState.value.passwordError,
    )
    assertEquals(AuthError.INVALID_USERNAME.message, viewModel.uiState.value.usernameError)

    viewModel.onEmailChange("player@example.com")
    assertEquals(null, viewModel.uiState.value.emailError)
    assertEquals(
        "Password must be at least ${AuthViewModel.MIN_PASSWORD_LENGTH} characters.",
        viewModel.uiState.value.passwordError,
    )
    assertEquals(AuthError.INVALID_USERNAME.message, viewModel.uiState.value.usernameError)

    viewModel.onPasswordChange("password")
    assertEquals(null, viewModel.uiState.value.passwordError)
    assertEquals(AuthError.INVALID_USERNAME.message, viewModel.uiState.value.usernameError)

    viewModel.onUsernameChange("Player")
    assertEquals(null, viewModel.uiState.value.usernameError)
  }

  @Test
  fun validationErrorsRemainWhileInputsAreInvalid() {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())

    viewModel.signUp()
    viewModel.onEmailChange("still-invalid")
    viewModel.onPasswordChange("short")
    viewModel.onUsernameChange("  ")

    assertEquals(AuthError.INVALID_EMAIL.message, viewModel.uiState.value.emailError)
    assertEquals(
        "Password must be at least ${AuthViewModel.MIN_PASSWORD_LENGTH} characters.",
        viewModel.uiState.value.passwordError,
    )
    assertEquals(AuthError.INVALID_USERNAME.message, viewModel.uiState.value.usernameError)
  }

  @Test
  fun editingInputsWhileLoadingKeepsLoadingStatus() = runTest {
    val repository = FakeAuthRepository().apply { signInGate = CompletableDeferred() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signIn()
    runCurrent()
    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)

    viewModel.onEmailChange("updated@example.com")
    viewModel.onPasswordChange("updated-password")
    viewModel.onUsernameChange("Updated")

    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)
    assertEquals("updated@example.com", viewModel.uiState.value.email)
    assertEquals("updated-password", viewModel.uiState.value.password)
    assertEquals("Updated", viewModel.uiState.value.username)

    repository.signInGate?.complete(Unit)
    runCurrent()
    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)
  }

  @Test
  fun rapidAuthenticationRequestsAreIgnoredWhileOneIsRunning() = runTest {
    val signUpRepository = FakeAuthRepository().apply { signUpResponse = CompletableDeferred() }
    val signUpViewModel = AuthViewModel(signUpRepository, PendingWritesWorkspaceRepository())
    fillForm(signUpViewModel)

    signUpViewModel.signUp()
    signUpViewModel.signUp()
    runCurrent()

    assertEquals(1, signUpRepository.signUpCalls)
    assertEquals(AuthStatus.Loading, signUpViewModel.uiState.value.status)

    val signInRepository = FakeAuthRepository().apply { signInGate = CompletableDeferred() }
    val signInViewModel = AuthViewModel(signInRepository, PendingWritesWorkspaceRepository())
    fillForm(signInViewModel)

    signInViewModel.signIn()
    signInViewModel.signIn()
    runCurrent()

    assertEquals(1, signInRepository.signInCalls)
    assertEquals(AuthStatus.Loading, signInViewModel.uiState.value.status)

    val googleRepository = FakeAuthRepository()
    val googleViewModel = AuthViewModel(googleRepository, PendingWritesWorkspaceRepository())

    googleViewModel.signInWithGoogle("id-token")
    googleViewModel.signInWithGoogle("id-token")
    runCurrent()

    assertEquals(1, googleRepository.googleSignInCalls)
  }

  @Test
  fun signUpSetsLoadingAndSuccessAndPassesTrimmedFormValues() = runTest {
    val repository = FakeAuthRepository()
    val response = CompletableDeferred<AuthResult<AuthUser>>()
    repository.signUpResponse = response
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, email = " player@example.com ", username = " Player ")

    viewModel.signUp()
    runCurrent()

    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)
    assertEquals(
        Triple("Player", "player@example.com", "password"),
        repository.lastSignUpArguments,
    )

    response.complete(AuthResult.Success(USER))
    runCurrent()

    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)
  }

  @Test
  fun signUpExposesRepositoryErrorMessage() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signUpResponse = CompletableDeferred(AuthResult.Failure(AuthError.EMAIL_ALREADY_IN_USE))
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signUp()
    runCurrent()

    assertEquals(
        AuthStatus.Error(AuthError.EMAIL_ALREADY_IN_USE.message),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun signUpRecoveryFailureUsesItsUserFriendlyMessage() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signUpResponse =
              CompletableDeferred(
                  AuthResult.AccountCreatedNeedsRecovery(
                      usernameError = AuthError.UNKNOWN,
                      accountDeletionError = AuthError.NETWORK_ERROR,
                      signOutError = null,
                  )
              )
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signUp()
    runCurrent()

    assertEquals(
        AuthStatus.Error(
            "Your account was created, but setup and cleanup did not finish. Do not retry sign-up; " +
                "try signing in with this email or contact support."
        ),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun signInRejectsEmptyEmailWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, email = "")

    viewModel.signIn()

    assertEquals(AuthStatus.Error(AuthError.INVALID_EMAIL.message), viewModel.uiState.value.status)
    assertEquals(0, repository.signInCalls)
  }

  @Test
  fun signInSendsShortPasswordToRepositoryAndShowsItsError() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signInResponse = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, password = "12345")

    viewModel.signIn()
    runCurrent()

    assertEquals("player@example.com" to "12345", repository.lastSignInArguments)
    assertEquals(
        AuthStatus.Error(AuthError.INVALID_CREDENTIALS.message),
        viewModel.uiState.value.status,
    )
    assertEquals(null, viewModel.uiState.value.passwordError)
  }

  @Test
  fun signInRejectsEmptyPasswordWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, password = "")

    viewModel.signIn()

    assertEquals(
        AuthStatus.Error(AuthError.EMPTY_PASSWORD.message),
        viewModel.uiState.value.status,
    )
    assertEquals(AuthError.EMPTY_PASSWORD.message, viewModel.uiState.value.passwordError)
    assertEquals(0, repository.signInCalls)
  }

  @Test
  fun emptyPasswordErrorStaysUntilOneCharacterIsTyped() {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())
    fillForm(viewModel, password = "")
    viewModel.signIn()

    viewModel.onEmailChange("other@example.com")
    assertEquals(AuthError.EMPTY_PASSWORD.message, viewModel.uiState.value.passwordError)

    viewModel.onPasswordChange("a")
    assertEquals(null, viewModel.uiState.value.passwordError)
  }

  @Test
  fun clearErrorsRemovesErrorsAndKeepsTypedValues() {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())
    fillForm(viewModel, email = "invalid", password = "123", username = " ")
    viewModel.signUp()

    viewModel.clearErrors()

    assertEquals(
        AuthUiState(email = "invalid", password = "123", username = " "),
        viewModel.uiState.value,
    )
  }

  @Test
  fun clearErrorsLeavesRunningRequestAlone() = runTest {
    val repository = FakeAuthRepository().apply { signInGate = CompletableDeferred() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)
    viewModel.signIn()
    runCurrent()

    viewModel.clearErrors()

    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)
  }

  @Test
  fun signInDoesNotRequireUsername() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel, username = "")

    viewModel.signIn()
    runCurrent()

    assertEquals(1, repository.signInCalls)
    assertEquals("player@example.com" to "password", repository.lastSignInArguments)
    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)
    assertEquals(null, viewModel.uiState.value.usernameError)
  }

  @Test
  fun signInExposesSuccessfulUser() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signIn()
    runCurrent()

    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)
    assertEquals("player@example.com" to "password", repository.lastSignInArguments)
  }

  @Test
  fun googleSignInPassesTokenAndExposesSuccessfulUser() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signInWithGoogle("id-token")
    runCurrent()

    assertEquals(1, repository.googleSignInCalls)
    assertEquals("id-token", repository.lastGoogleToken)
    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)
  }

  @Test
  fun googleSignInRejectsBlankTokenWithoutCallingRepository() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signInWithGoogle("")

    assertEquals(
        AuthStatus.Error(AuthError.INVALID_GOOGLE_CREDENTIAL.message),
        viewModel.uiState.value.status,
    )
    assertEquals(0, repository.googleSignInCalls)
  }

  @Test
  fun requestSignOutSignsOutDirectlyWithoutUnsyncedChanges() = runTest {
    val repository = FakeAuthRepository()
    val workspace = PendingWritesWorkspaceRepository(pendingWrites = false)
    val viewModel = AuthViewModel(repository, workspace)

    viewModel.requestSignOut()
    runCurrent()

    assertEquals(1, workspace.pendingWritesChecks)
    assertEquals(1, repository.signOutCalls)
    assertFalse(viewModel.uiState.value.isSignOutWarningShown)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun requestSignOutWarnsInsteadOfSigningOutWithUnsyncedChanges() = runTest {
    val repository = FakeAuthRepository()
    val viewModel =
        AuthViewModel(repository, PendingWritesWorkspaceRepository(pendingWrites = true))

    viewModel.requestSignOut()
    runCurrent()

    assertTrue(viewModel.uiState.value.isSignOutWarningShown)
    assertEquals(0, repository.signOutCalls)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun confirmSignOutClosesTheWarningAndSignsOut() = runTest {
    val repository = FakeAuthRepository()
    val viewModel =
        AuthViewModel(repository, PendingWritesWorkspaceRepository(pendingWrites = true))
    viewModel.requestSignOut()
    runCurrent()

    viewModel.confirmSignOut()
    runCurrent()

    assertFalse(viewModel.uiState.value.isSignOutWarningShown)
    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun dismissSignOutWarningClosesTheWarningAndStaysSignedIn() = runTest {
    val repository = FakeAuthRepository()
    val viewModel =
        AuthViewModel(repository, PendingWritesWorkspaceRepository(pendingWrites = true))
    viewModel.requestSignOut()
    runCurrent()

    viewModel.dismissSignOutWarning()
    runCurrent()

    assertFalse(viewModel.uiState.value.isSignOutWarningShown)
    assertEquals(0, repository.signOutCalls)
  }

  @Test
  fun requestSignOutIsLoadingFromTheCallUntilTheWarningOpens() = runTest {
    val viewModel =
        AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository(pendingWrites = true))

    viewModel.requestSignOut()
    val afterCall = viewModel.uiState.value.status
    runCurrent()

    assertEquals(AuthStatus.Loading, afterCall)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
    assertTrue(viewModel.uiState.value.isSignOutWarningShown)
  }

  @Test
  fun requestSignOutIsIgnoredWhileSigningOut() = runTest {
    val repository = FakeAuthRepository().apply { signOutResponse = CompletableDeferred() }
    val workspace = PendingWritesWorkspaceRepository(pendingWrites = false)
    val viewModel = AuthViewModel(repository, workspace)
    viewModel.requestSignOut()
    runCurrent()

    viewModel.requestSignOut()
    runCurrent()

    assertEquals(1, workspace.pendingWritesChecks)
    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)
  }

  @Test
  fun requestSignOutWithoutWorkspaceRepositorySignsOutDirectly() = runTest {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.requestSignOut()
    runCurrent()

    assertEquals(1, repository.signOutCalls)
    assertFalse(viewModel.uiState.value.isSignOutWarningShown)
  }

  @Test
  fun signOutCallsRepositoryAndReturnsToIdle() = runTest {
    val repository = FakeAuthRepository()
    val response = CompletableDeferred<AuthResult<Unit>>()
    repository.signOutResponse = response
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signOut()
    runCurrent()

    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)

    response.complete(AuthResult.Success(Unit))
    runCurrent()

    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun signOutIsIgnoredWhileAuthenticationIsInProgressAndAllowedAfterSuccess() = runTest {
    val repository = FakeAuthRepository().apply { signInGate = CompletableDeferred() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signIn()
    runCurrent()
    viewModel.signOut()
    runCurrent()

    assertEquals(1, repository.signInCalls)
    assertEquals(0, repository.signOutCalls)
    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)

    repository.signInGate?.complete(Unit)
    runCurrent()

    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)

    viewModel.signOut()
    runCurrent()

    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun signOutSuccessSetsSignedOutUntilHandled() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())

    viewModel.signOut()
    runCurrent()
    val afterSignOut = viewModel.uiState.value.isSignedOut
    viewModel.onSignedOutHandled()

    assertTrue(afterSignOut)
    assertFalse(viewModel.uiState.value.isSignedOut)
  }

  @Test
  fun signOutFailureDoesNotSetSignedOut() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signOutResponse = CompletableDeferred(AuthResult.Failure(AuthError.UNKNOWN))
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signOut()
    runCurrent()

    assertFalse(viewModel.uiState.value.isSignedOut)
  }

  @Test
  fun unsyncedWarningDoesNotSetSignedOutUntilConfirmed() = runTest {
    val viewModel =
        AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository(pendingWrites = true))

    viewModel.requestSignOut()
    runCurrent()
    val whileWarning = viewModel.uiState.value.isSignedOut
    viewModel.confirmSignOut()
    runCurrent()

    assertFalse(whileWarning)
    assertTrue(viewModel.uiState.value.isSignedOut)
  }

  @Test
  fun signOutExposesRepositoryFailure() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signOutResponse = CompletableDeferred(AuthResult.Failure(AuthError.UNKNOWN))
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signOut()
    runCurrent()

    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Error(AuthError.UNKNOWN.message), viewModel.uiState.value.status)
  }

  @Test
  fun signOutExceptionBecomesGenericFriendlyError() = runTest {
    val repository =
        FakeAuthRepository().apply { signOutFailure = RuntimeException("Network Crash") }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())

    viewModel.signOut()
    runCurrent()

    assertEquals(1, repository.signOutCalls)
    assertEquals(AuthStatus.Error(AuthError.UNKNOWN.message), viewModel.uiState.value.status)
  }

  @Test
  fun repositoryExceptionBecomesGenericFriendlyError() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signInFailure = IllegalStateException("internal implementation detail")
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signIn()
    runCurrent()

    assertEquals(AuthStatus.Error(AuthError.UNKNOWN.message), viewModel.uiState.value.status)
  }

  @Test
  fun cancellationCancelsRequestAndResetsStatus() = runTest {
    val repository =
        FakeAuthRepository().apply { signInFailure = CancellationException("cancelled") }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)
    viewModel.signIn()
    runCurrent()

    assertTrue(repository.signInJob?.isCancelled == true)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun sessionIsCheckingUntilTheRepositoryReportsIt() = runTest {
    val authState = MutableSharedFlow<AuthUser?>()
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    runCurrent()

    assertEquals(SessionState.Checking, viewModel.launchSession.value)

    authState.emit(USER)
    runCurrent()

    assertEquals(SessionState.SignedIn, viewModel.launchSession.value)
  }

  @Test
  fun signedOutLaunchIsReportedWithoutCheckingTheSession() = runTest {
    val repository = FakeAuthRepository(MutableStateFlow(null))
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    runCurrent()

    assertEquals(SessionState.SignedOut, viewModel.launchSession.value)
    assertEquals(0, repository.refreshCalls)
  }

  @Test
  fun launchSessionKeepsTheSessionFoundAtLaunch() = runTest {
    val authState = MutableStateFlow<AuthUser?>(USER)
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    runCurrent()

    authState.value = null
    runCurrent()

    assertEquals(true, viewModel.sessionEnded.value)
    assertEquals(SessionState.SignedIn, viewModel.launchSession.value)
  }

  @Test
  fun persistedSessionIsCheckedOnceAtLaunch() = runTest {
    val authState = MutableStateFlow<AuthUser?>(USER)
    val repository = FakeAuthRepository(authState)
    AuthViewModel(repository, PendingWritesWorkspaceRepository())
    runCurrent()

    assertEquals(1, repository.refreshCalls)

    authState.value = null
    runCurrent()
    authState.value = USER
    runCurrent()

    assertEquals(1, repository.refreshCalls)
  }

  @Test
  fun failedSessionCheckKeepsTheUserSignedIn() = runTest {
    val repository =
        FakeAuthRepository(MutableStateFlow(USER)).apply {
          refreshFailure = IllegalStateException("No network")
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    runCurrent()

    assertEquals(1, repository.refreshCalls)
    // Still signed in: the session was not reported as ended.
    assertEquals(false, viewModel.sessionEnded.value)
    assertEquals(AuthStatus.Idle, viewModel.uiState.value.status)
  }

  @Test
  fun failingAuthStateIsReportedAsSignedOut() = runTest {
    val authState = flow<AuthUser?> { throw IllegalStateException("Auth unavailable") }
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    runCurrent()

    assertEquals(SessionState.SignedOut, viewModel.launchSession.value)
  }

  @Test
  fun sessionEndingOutsideARequestClearsTheSignedInForm() = runTest {
    val authState = MutableStateFlow<AuthUser?>(null)
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    fillForm(viewModel)
    viewModel.signIn()
    authState.value = USER
    runCurrent()
    assertEquals(AuthStatus.Success(USER), viewModel.uiState.value.status)

    authState.value = null
    runCurrent()

    assertEquals(AuthUiState(), viewModel.uiState.value)
  }

  @Test
  fun sessionEndingDuringARequestLeavesItsStateToTheRequest() = runTest {
    val authState = MutableStateFlow<AuthUser?>(USER)
    val repository = FakeAuthRepository(authState).apply { signUpResponse = CompletableDeferred() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    runCurrent()
    fillForm(viewModel)
    viewModel.signUp()
    runCurrent()

    authState.value = null
    runCurrent()

    assertEquals(AuthStatus.Loading, viewModel.uiState.value.status)
    assertEquals("player@example.com", viewModel.uiState.value.email)
  }

  @Test
  fun sessionEndStaysReportedUntilHandled() = runTest {
    val authState = MutableStateFlow<AuthUser?>(USER)
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    runCurrent()
    assertEquals(false, viewModel.sessionEnded.value)

    authState.value = null
    runCurrent()

    assertEquals(true, viewModel.sessionEnded.value)

    viewModel.onSessionEndHandled()

    assertEquals(false, viewModel.sessionEnded.value)
  }

  @Test
  fun signedOutLaunchIsNotReportedAsAnEndedSession() = runTest {
    val viewModel =
        AuthViewModel(
            FakeAuthRepository(MutableStateFlow(null)),
            PendingWritesWorkspaceRepository(),
        )
    runCurrent()

    assertEquals(false, viewModel.sessionEnded.value)
  }

  @Test
  fun signingInAgainClearsAnUnhandledSessionEnd() = runTest {
    val authState = MutableStateFlow<AuthUser?>(USER)
    val viewModel = AuthViewModel(FakeAuthRepository(authState), PendingWritesWorkspaceRepository())
    runCurrent()
    authState.value = null
    runCurrent()

    authState.value = USER
    runCurrent()

    assertEquals(false, viewModel.sessionEnded.value)
  }

  @Test
  fun successfulSignOutClearsTheForm() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signOut()
    runCurrent()

    // Only the signed-out flag is left, for Home to handle.
    assertEquals(AuthUiState(isSignedOut = true), viewModel.uiState.value)
  }

  @Test
  fun failedSignOutKeepsTheForm() = runTest {
    val repository =
        FakeAuthRepository().apply {
          signOutResponse = CompletableDeferred(AuthResult.Failure(AuthError.UNKNOWN))
        }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    fillForm(viewModel)

    viewModel.signOut()
    runCurrent()

    assertEquals("player@example.com", viewModel.uiState.value.email)
    assertEquals(AuthStatus.Error(AuthError.UNKNOWN.message), viewModel.uiState.value.status)
  }

  private fun fillForm(
      viewModel: AuthViewModel,
      email: String = "player@example.com",
      password: String = "password",
      username: String = "Player",
  ) {
    viewModel.onEmailChange(email)
    viewModel.onPasswordChange(password)
    viewModel.onUsernameChange(username)
  }

  private class FakeAuthRepository(
      override val authState: Flow<AuthUser?> = MutableStateFlow(null)
  ) : AuthRepository {
    var refreshCalls = 0
    var refreshFailure: Exception? = null
    var signUpCalls = 0
    var signInCalls = 0
    var googleSignInCalls = 0
    var signOutCalls = 0
    var signInJob: Job? = null
    var signInGate: CompletableDeferred<Unit>? = null
    var signOutFailure: Exception? = null
    var lastSignUpArguments: Triple<String, String, String>? = null
    var lastSignInArguments: Pair<String, String>? = null
    var lastGoogleToken: String? = null
    var signUpResponse: CompletableDeferred<AuthResult<AuthUser>> =
        CompletableDeferred(AuthResult.Success(USER))
    var signInResponse: AuthResult<AuthUser> = AuthResult.Success(USER)
    var googleResponse: AuthResult<AuthUser> = AuthResult.Success(USER)
    var signOutResponse: CompletableDeferred<AuthResult<Unit>> =
        CompletableDeferred(AuthResult.Success(Unit))
    var signInFailure: Exception? = null

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> {
      signUpCalls++
      lastSignUpArguments = Triple(username, email, password)
      return signUpResponse.await()
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> {
      signInCalls++
      lastSignInArguments = email to password
      signInJob = currentCoroutineContext()[Job]
      signInGate?.await()
      signInFailure?.let { throw it }
      return signInResponse
    }

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> {
      googleSignInCalls++
      lastGoogleToken = idToken
      return googleResponse
    }

    override suspend fun signOut(): AuthResult<Unit> {
      signOutCalls++
      signOutFailure?.let { throw it }
      return signOutResponse.await()
    }

    override suspend fun refreshSession(): AuthResult<Unit> {
      refreshCalls++
      refreshFailure?.let { throw it }
      return AuthResult.Success(Unit)
    }
  }

  private companion object {
    val USER = AuthUser(uid = "user-1", email = "player@example.com", username = "Player")
  }
}
