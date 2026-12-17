// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.authentication

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthErrorTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun everyAuthErrorShowsItsOwnSentence() {
    val shown = mutableMapOf<AuthError, String>()

    composeTestRule.setContent { AuthError.entries.forEach { shown[it] = it.text() } }
    composeTestRule.waitForIdle()

    assertEquals(SENTENCE_OF_EACH_ERROR, shown)
  }

  private companion object {
    /** The exact sentence the sign-in and sign-up screens show for each [AuthError]. */
    val SENTENCE_OF_EACH_ERROR =
        mapOf(
            AuthError.INVALID_EMAIL to "Enter a valid email address.",
            AuthError.WRONG_PASSWORD to "The password is incorrect.",
            AuthError.INVALID_CREDENTIALS to "The email or password is incorrect.",
            AuthError.USER_NOT_FOUND to "No account exists for this email address.",
            AuthError.EMAIL_ALREADY_IN_USE to "An account with this email address already exists.",
            AuthError.ACCOUNT_EXISTS_WITH_DIFFERENT_PROVIDER to
                "An account already exists for this email using a different sign-in method.",
            AuthError.WEAK_PASSWORD to "Choose a stronger password.",
            AuthError.INVALID_USERNAME to "Enter a username.",
            AuthError.USERNAME_TOO_SHORT to "The username needs at least 3 characters.",
            AuthError.USERNAME_TOO_LONG to "The username holds at most 30 characters.",
            AuthError.EMPTY_PASSWORD to "Enter your password.",
            AuthError.SESSION_NOT_FOUND to "The signed-in account is no longer available.",
            AuthError.INVALID_GOOGLE_CREDENTIAL to
                "Google sign-in could not be verified. Try again.",
            AuthError.NETWORK_ERROR to
                "Couldn't connect. Check your internet connection and try again.",
            AuthError.TOO_MANY_REQUESTS to "Too many attempts. Wait a little and try again.",
            AuthError.UNKNOWN to "Something went wrong. Please try again.",
            AuthError.PASSWORD_TOO_SHORT to "Password must be at least 6 characters.",
            AuthError.UNSUPPORTED_GOOGLE_CREDENTIAL to
                "Unsupported Google credential. Please try again.",
            AuthError.NO_GOOGLE_ACCOUNT to "No available Google account was found.",
            AuthError.GOOGLE_SIGN_IN_UNAVAILABLE to
                "Unable to start Google sign-in. Please try again.",
            AuthError.GOOGLE_SIGN_IN_FAILED to "Google sign-in failed. Please try again.",
            AuthError.ACCOUNT_NEEDS_RECOVERY to
                "Your account was created, but setup and cleanup did not finish. Do not retry " +
                    "sign-up; try signing in with this email or contact support.",
        )
  }
}
