// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DivideWithDiamonds
import com.github.se.jdrnexus.ui.components.JdrNexusLogo
import com.github.se.jdrnexus.ui.components.darkFieldColors

@Composable
fun SignInScreen(
    signInViewModel: AuthViewModel = viewModel(),
    credentialManager: CredentialManager = CredentialManager.create(LocalContext.current),
    onSignInSuccess: () -> Unit = {},
    onSignUp: () -> Unit = {},
) {
  val uiState by signInViewModel.uiState.collectAsState()
  // Get the colors defined by the application's Material theme.
  val colors = MaterialTheme.colorScheme

  val email = uiState.email
  val password = uiState.password

  //  var isGooglePickerLoading by remember { mutableStateOf(false) }
  var googleErrorMessage by remember { mutableStateOf<String?>(null) }

  val isLoading = uiState.status is AuthStatus.Loading
  val isAuthenticationLocked = isLoading || uiState.status is AuthStatus.Success
  val errorMessage =
      (uiState.status as? AuthStatus.Error)?.error?.takeUnless {
        it == uiState.emailError || it == uiState.passwordError
      }

  // Keeps track of whether the password should be visible or masked.
  var passwordVisible by remember { mutableStateOf(false) }
  val context = LocalContext.current

  val canAct = authActionGuard(signInViewModel)

  LaunchedEffect(uiState.status) {
    if (uiState.status is AuthStatus.Success) {
      onSignInSuccess()
    }
  }

  Surface(
      modifier = Modifier.fillMaxSize(),
      color = colors.background,
  ) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(24.dp)
                .testTag(C.Tag.sign_in_scroll_container),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {

      // Application logo.
      Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
      ) {
        JdrNexusLogo(
            modifier = Modifier.size(140.dp),
        )
      }
      // Application name and subtitle.
      Text(
          text = "JDRNexus",
          fontFamily = FontFamily.Serif,
          fontSize = 40.sp,
          textAlign = TextAlign.Center,
          color = colors.onSecondary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
          text = "Your next chapter awaits",
          fontSize = 13.sp,
          color = colors.tertiary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      DivideWithDiamonds(colors.primary)
      Spacer(modifier = Modifier.height(8.dp))

      // Sign-in introduction.
      Text(
          text = "Welcome back, adventurer.",
          fontSize = 22.sp,
          fontFamily = FontFamily.Serif,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
          text = "Sign in to continue your story.",
          color = colors.tertiary,
          fontSize = 13.sp,
          modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(16.dp))

      // Email field.
      Text(
          text = "Email address",
          fontWeight = FontWeight.Medium,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(Modifier.height(10.dp))

      OutlinedTextField(
          value = email,
          onValueChange = { signInViewModel.onEmailChange(it) },
          enabled = !isAuthenticationLocked,
          shape = RoundedCornerShape(45.dp),
          leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Email,
                contentDescription = null,
                tint = colors.primary,
            )
          },
          placeholder = { Text(text = "You@example.com", color = colors.tertiary) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.sign_in_email),
          colors =
              darkFieldColors(
                  container = colors.surfaceContainerHighest,
                  border = colors.outline,
                  textPrimary = colors.onSecondary,
                  primary = colors.primary,
              ),
          isError = uiState.emailError != null,
          supportingText = { uiState.emailError?.let { error -> Text(text = error.text()) } },
      )
      Spacer(modifier = Modifier.height(20.dp))

      // Password field.
      Text(
          text = "Password",
          fontWeight = FontWeight.Medium,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )

      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
          value = password,
          onValueChange = { signInViewModel.onPasswordChange(it) },
          enabled = !isAuthenticationLocked,
          keyboardOptions =
              KeyboardOptions(
                  keyboardType = KeyboardType.Password,
                  autoCorrectEnabled = false,
              ),
          shape = RoundedCornerShape(45.dp),
          leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = colors.primary,
            )
          },
          trailingIcon = {
            // Toggle between visible and masked password.
            IconButton(
                onClick = { passwordVisible = !passwordVisible },
                enabled = !isAuthenticationLocked,
                modifier = Modifier.testTag(C.Tag.sign_in_password_visibility),
            ) {
              Icon(
                  imageVector = Icons.Outlined.Visibility,
                  contentDescription = "Toggle password visibility",
                  tint = colors.primary,
              )
            }
          },
          visualTransformation =
              if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          placeholder = { Text(text = "Enter your password", color = colors.tertiary) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.sign_in_password),
          colors =
              darkFieldColors(
                  container = colors.surfaceContainerHighest,
                  border = colors.outline,
                  textPrimary = colors.onSecondary,
                  primary = colors.primary,
              ),
          isError = uiState.passwordError != null,
          supportingText = { uiState.passwordError?.let { error -> Text(text = error.text()) } },
      )
      errorMessage?.let { error ->
        Text(text = error.text(), modifier = Modifier.fillMaxWidth(), color = colors.error)
      }

      Spacer(Modifier.height(4.dp))
      // Sign-in button to sign in to the app .
      Button(
          onClick = {
            if (canAct()) {
              googleErrorMessage = null
              signInViewModel.signIn()
            }
          },
          enabled = !isAuthenticationLocked,
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag(C.Tag.sign_in_submit),
          shape = RoundedCornerShape(18.dp),
          colors = ButtonDefaults.buttonColors(colors.primary, colors.onPrimary),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
              Modifier.size(24.dp),
              color = colors.onPrimary,
              strokeWidth = 2.dp,
          )
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Sign In",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
            )
          }
        }
      }
      Spacer(Modifier.height(8.dp))

      Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = colors.tertiary.copy(alpha = .3f),
        )

        Text(
            text = " or continue with ",
            color = colors.tertiary,
        )

        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = colors.tertiary.copy(alpha = .3f),
        )
      }
      Spacer(Modifier.height(8.dp))

      //  Sign in with Google for users who already have an account.
      GoogleSignInButton(
          click = {
            if (canAct()) {
              signInViewModel.googleSignIn(context, credentialManager)
            }
          },
          border = colors.outline,
          logo = colors.primary,
          textColor = colors.onSecondary,
          container = colors.surfaceContainerHighest,
          enabled = !isAuthenticationLocked,
      )
      Spacer(modifier = Modifier.height(2.dp))

      // Link to the Sign-Up screen if the user doesn't have an account yet
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "New to the realm? ",
            color = colors.tertiary,
        )

        TextButton(
            onClick = {
              if (canAct()) {
                signInViewModel.clearErrors()
                onSignUp()
              }
            },
            enabled = !isAuthenticationLocked,
            modifier = Modifier.testTag(C.Tag.sign_in_sign_up),
            contentPadding = PaddingValues(2.dp),
        ) {
          Text(
              "Sign up",
              color = colors.primary,
              fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

/**
 * Returns the check that [SignInScreen] and [SignUpScreen] run at the start of every button action:
 * true only while this screen is at least STARTED and [viewModel] has no request running or
 * finished.
 *
 * The buttons' `enabled` flag is not enough: two buttons tapped in the same frame both run before
 * recomposition disables the other one. When the first tap starts a request, [viewModel] is locked
 * at once; when it navigates, the NavController moves this screen to CREATED at once. Either way
 * the second tap is ignored. The screen being opened is STARTED during its enter animation, so it
 * accepts taps right away.
 */
@Composable
internal fun authActionGuard(viewModel: AuthViewModel): () -> Boolean {
  val lifecycleOwner = LocalLifecycleOwner.current
  return {
    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
        !viewModel.isAuthenticationLocked()
  }
}

/**
 * Reusable Google sign-in button.
 *
 * The button receives its colors and click action from the SignInScreen so that the authentication
 * logic remains outside this UI component.
 *
 * @param click Action executed when the button is pressed.
 * @param border Border color of the button.
 * @param logo Color applied to the Google logo.
 * @param textColor Color of the button text.
 * @param container Background color of the button.
 */
@Composable
fun GoogleSignInButton(
    click: () -> Unit,
    border: Color,
    logo: Color,
    textColor: Color,
    container: Color,
    enabled: Boolean = true,
) {
  Button(
      onClick = click,
      enabled = enabled,
      colors = ButtonDefaults.buttonColors(containerColor = container),
      shape = RoundedCornerShape(50),
      border = BorderStroke(1.dp, border),
      modifier = Modifier.padding(8.dp).height(48.dp).testTag(C.Tag.sign_in_google),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
      Image(
          painter = painterResource(id = R.drawable.google_logo),
          contentDescription = "Google Logo",
          modifier = Modifier.size(30.dp).padding(end = 8.dp),
          colorFilter = ColorFilter.tint(logo),
      )

      Text(
          text = "Sign in with Google",
          color = textColor,
          fontSize = 16.sp,
      )
    }
  }
}

/** The sentence the sign-in and sign-up screens show for this error. */
@Composable
internal fun AuthError.text(): String =
    when (this) {
      AuthError.INVALID_EMAIL -> stringResource(R.string.auth_error_invalid_email)
      AuthError.WRONG_PASSWORD -> stringResource(R.string.auth_error_wrong_password)
      AuthError.INVALID_CREDENTIALS -> stringResource(R.string.auth_error_invalid_credentials)
      AuthError.USER_NOT_FOUND -> stringResource(R.string.auth_error_user_not_found)
      AuthError.EMAIL_ALREADY_IN_USE -> stringResource(R.string.auth_error_email_already_in_use)
      AuthError.ACCOUNT_EXISTS_WITH_DIFFERENT_PROVIDER ->
          stringResource(R.string.auth_error_account_exists_with_different_provider)
      AuthError.WEAK_PASSWORD -> stringResource(R.string.auth_error_weak_password)
      AuthError.INVALID_USERNAME -> stringResource(R.string.auth_error_invalid_username)
      AuthError.EMPTY_PASSWORD -> stringResource(R.string.auth_error_empty_password)
      AuthError.SESSION_NOT_FOUND -> stringResource(R.string.auth_error_session_not_found)
      AuthError.INVALID_GOOGLE_CREDENTIAL ->
          stringResource(R.string.auth_error_invalid_google_credential)
      AuthError.NETWORK_ERROR -> stringResource(R.string.auth_error_network_error)
      AuthError.TOO_MANY_REQUESTS -> stringResource(R.string.auth_error_too_many_requests)
      AuthError.UNKNOWN -> stringResource(R.string.auth_error_unknown)
      AuthError.PASSWORD_TOO_SHORT ->
          stringResource(
              R.string.auth_error_password_too_short,
              AuthViewModel.MIN_PASSWORD_LENGTH,
          )
      AuthError.UNSUPPORTED_GOOGLE_CREDENTIAL ->
          stringResource(R.string.auth_error_unsupported_google_credential)
      AuthError.NO_GOOGLE_ACCOUNT -> stringResource(R.string.auth_error_no_google_account)
      AuthError.GOOGLE_SIGN_IN_UNAVAILABLE ->
          stringResource(R.string.auth_error_google_sign_in_unavailable)
      AuthError.GOOGLE_SIGN_IN_FAILED -> stringResource(R.string.auth_error_google_sign_in_failed)
      AuthError.ACCOUNT_NEEDS_RECOVERY -> stringResource(R.string.auth_error_account_needs_recovery)
    }
