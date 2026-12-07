// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.github.se.jdrnexus.resources.C

/**
 * Default bound on the end-to-end waits: long enough for the Firebase emulators on a slow CI
 * machine, short enough that a broken step fails instead of hanging.
 */
const val E2E_TIMEOUT_MS = 40_000L

/** Password of the accounts the end-to-end tests create. */
const val E2E_PASSWORD = "Passw0rd123"

/** Waits until a node with [tag] is on screen; fails after [timeout] milliseconds. */
fun ComposeTestRule.waitForTag(tag: String, timeout: Long = E2E_TIMEOUT_MS) =
    waitUntil(timeout) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

/** Waits until a node showing [text] is on screen; fails after [timeout] milliseconds. */
fun ComposeTestRule.waitForText(text: String, timeout: Long = E2E_TIMEOUT_MS) =
    waitUntil(timeout) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

/**
 * Creates an account through the real screens: from SignIn, opens SignUp, fills [username], [email]
 * and [password], and submits. Does not wait for Home: the caller waits for what it needs. Scrolls
 * to each button first, since both screens scroll on small screens.
 */
fun ComposeTestRule.signUpNewUser(
    username: String,
    email: String,
    password: String = E2E_PASSWORD,
) {
  waitForTag(C.Tag.sign_in_sign_up)
  onNodeWithTag(C.Tag.sign_in_scroll_container)
      .performScrollToNode(hasTestTag(C.Tag.sign_in_sign_up))
  onNodeWithTag(C.Tag.sign_in_sign_up).performClick()

  waitForTag(C.Tag.sign_up_username)
  onNodeWithTag(C.Tag.sign_up_username).performTextInput(username)
  onNodeWithTag(C.Tag.sign_up_email).performTextInput(email)
  onNodeWithTag(C.Tag.sign_up_password).performTextInput(password)
  onNodeWithTag(C.Tag.sign_up_scroll_container)
      .performScrollToNode(hasTestTag(C.Tag.sign_up_submit))
  onNodeWithTag(C.Tag.sign_up_submit).performClick()
}
