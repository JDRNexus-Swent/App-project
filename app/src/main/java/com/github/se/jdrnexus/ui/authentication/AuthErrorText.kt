// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MAX_LENGTH
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MIN_LENGTH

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
      // Same rule and sentence as the profile editor's username.
      AuthError.USERNAME_TOO_SHORT ->
          pluralStringResource(
              R.plurals.profile_error_username_too_short,
              USERNAME_MIN_LENGTH,
              USERNAME_MIN_LENGTH,
          )
      AuthError.USERNAME_TOO_LONG ->
          pluralStringResource(
              R.plurals.profile_error_username_too_long,
              USERNAME_MAX_LENGTH,
              USERNAME_MAX_LENGTH,
          )
      AuthError.EMPTY_PASSWORD -> stringResource(R.string.auth_error_empty_password)
      AuthError.SESSION_NOT_FOUND -> stringResource(R.string.auth_error_session_not_found)
      AuthError.INVALID_GOOGLE_CREDENTIAL ->
          stringResource(R.string.auth_error_invalid_google_credential)
      AuthError.NETWORK_ERROR -> stringResource(R.string.auth_error_network_error)
      AuthError.TOO_MANY_REQUESTS -> stringResource(R.string.auth_error_too_many_requests)
      AuthError.UNKNOWN -> stringResource(R.string.auth_error_unknown)
      AuthError.PASSWORD_TOO_SHORT ->
          pluralStringResource(
              R.plurals.auth_error_password_too_short,
              AuthViewModel.MIN_PASSWORD_LENGTH,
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
