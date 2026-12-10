// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DivideWithDiamonds
import com.github.se.jdrnexus.ui.components.JdrNexusLogo
import com.github.se.jdrnexus.ui.components.darkFieldColors

@Composable
fun SignUpScreen(
    signUpViewModel: AuthViewModel = viewModel(),
    onRegister: () -> Unit = {},
    onSignInScreen: () -> Unit = {},
) {
  // Observe the state exposed by AuthViewModel.
  val uiState by signUpViewModel.uiState.collectAsState()

  // Use the application's Material 3 theme colors.
  val colors = MaterialTheme.colorScheme

  // Authentication state.
  val isLoading = uiState.status is AuthStatus.Loading
  val isAuthenticationLocked = isLoading || uiState.status is AuthStatus.Success
  val errorMessage =
      (uiState.status as? AuthStatus.Error)?.message?.takeUnless {
        it == uiState.usernameError || it == uiState.emailError || it == uiState.passwordError
      }

  // Keeps track of whether the password should be visible or masked.
  var passwordVisible by remember { mutableStateOf(false) }

  val canAct = authActionGuard(signUpViewModel)
  // Leaving for the sign-in screen clears this screen's errors, which would otherwise show there
  // because both screens use the same AuthViewModel.
  val goToSignIn = {
    signUpViewModel.clearErrors()
    onSignInScreen()
  }
  // System back follows the same guard as the "Log in" link: while a sign-up request runs, leaving
  // would let its result (an error, or the signed-in user) land on the sign-in screen.
  BackHandler { if (canAct()) goToSignIn() }

  // Navigate to the next screen after successful registration.
  LaunchedEffect(uiState.status) {
    if (uiState.status is AuthStatus.Success) {
      onRegister()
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
                .testTag(C.Tag.sign_up_scroll_container),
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
      Text(
          text = stringResource(R.string.auth_tagline),
          fontSize = 13.sp,
          color = colors.tertiary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      DivideWithDiamonds(colors.primary)
      Spacer(modifier = Modifier.height(8.dp))

      // Sign-up introduction.
      Text(
          text = stringResource(R.string.sign_up_welcome),
          fontSize = 22.sp,
          fontFamily = FontFamily.Serif,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
          text = stringResource(R.string.sign_up_subtitle),
          color = colors.tertiary,
          fontSize = 12.sp,
          modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(16.dp))
      // Username field.
      Text(
          text = stringResource(R.string.auth_username_label),
          fontWeight = FontWeight.Medium,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
          value = uiState.username,
          onValueChange = { signUpViewModel.onUsernameChange(it) },
          enabled = !isAuthenticationLocked,
          shape = RoundedCornerShape(45.dp),
          placeholder = {
            Text(text = stringResource(R.string.auth_username_label), color = colors.tertiary)
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.sign_up_username),
          colors =
              darkFieldColors(
                  container = colors.surfaceContainerHighest,
                  border = colors.outline,
                  textPrimary = colors.onSecondary,
                  primary = colors.primary,
              ),
          isError = uiState.usernameError != null,
          supportingText = { uiState.usernameError?.let { error -> Text(text = error) } },
      )
      Spacer(Modifier.height(20.dp))

      // Email field.
      Text(
          text = stringResource(R.string.auth_email_label),
          fontWeight = FontWeight.Medium,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(Modifier.height(10.dp))

      OutlinedTextField(
          value = uiState.email,
          onValueChange = { signUpViewModel.onEmailChange(it) },
          enabled = !isAuthenticationLocked,
          shape = RoundedCornerShape(45.dp),
          leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Email,
                contentDescription = null,
                tint = colors.primary,
            )
          },
          placeholder = {
            Text(text = stringResource(R.string.auth_email_placeholder), color = colors.tertiary)
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.sign_up_email),
          colors =
              darkFieldColors(
                  container = colors.surfaceContainerHighest,
                  border = colors.outline,
                  textPrimary = colors.onSecondary,
                  primary = colors.primary,
              ),
          isError = uiState.emailError != null,
          supportingText = { uiState.emailError?.let { error -> Text(text = error) } },
      )
      Spacer(modifier = Modifier.height(20.dp))

      // Password field.
      Text(
          text = stringResource(R.string.auth_password_label),
          fontWeight = FontWeight.Medium,
          modifier = Modifier.fillMaxWidth(),
          color = colors.onSecondary,
      )
      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
          value = uiState.password,
          onValueChange = { signUpViewModel.onPasswordChange(it) },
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
                modifier = Modifier.testTag(C.Tag.sign_up_password_visibility),
            ) {
              Icon(
                  imageVector = Icons.Outlined.Visibility,
                  contentDescription = stringResource(R.string.auth_toggle_password_visibility),
                  tint = colors.primary,
              )
            }
          },
          visualTransformation =
              if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          placeholder = {
            Text(text = stringResource(R.string.auth_password_placeholder), color = colors.tertiary)
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.sign_up_password),
          colors =
              darkFieldColors(
                  container = colors.surfaceContainerHighest,
                  border = colors.outline,
                  textPrimary = colors.onSecondary,
                  primary = colors.primary,
              ),
          isError = uiState.passwordError != null,
          supportingText = { uiState.passwordError?.let { error -> Text(text = error) } },
      )
      errorMessage?.let { error ->
        Text(text = error, modifier = Modifier.fillMaxWidth(), color = colors.error)
      }
      Spacer(modifier = Modifier.height(8.dp))
      DivideWithDiamonds(colors.primary)
      Spacer(Modifier.height(8.dp))

      // Register button.
      Button(
          onClick = { if (canAct()) signUpViewModel.signUp() },
          enabled = !isAuthenticationLocked,
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag(C.Tag.sign_up_submit),
          shape = RoundedCornerShape(18.dp),
          colors = ButtonDefaults.buttonColors(colors.primary, colors.onPrimary),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
              modifier = Modifier.size(24.dp),
              color = colors.onPrimary,
              strokeWidth = 2.dp,
          )
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.sign_up_register),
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

      // Link to the Sign In screen if the user already have an account
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.sign_up_already_account),
            color = colors.tertiary,
        )

        TextButton(
            onClick = { if (canAct()) goToSignIn() },
            enabled = !isAuthenticationLocked,
            modifier = Modifier.testTag(C.Tag.sign_up_sign_in),
            contentPadding = PaddingValues(2.dp),
        ) {
          Text(
              stringResource(R.string.sign_up_log_in),
              color = colors.primary,
              fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}
