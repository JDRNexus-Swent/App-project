// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepositoryFirestore
import com.github.se.jdrnexus.model.help.HelpSeenRepositorySharedPreferences
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.campaigns.CAMPAIGNS_HELP_TOPIC
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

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

/**
 * Bound on each Firestore call an end-to-end test makes itself (seeding, reading back, cleaning
 * up): a stuck call fails the test instead of hanging it.
 */
const val E2E_FIRESTORE_TIMEOUT_MS = 10_000L

/**
 * From Campaigns, creates a group named [groupName] through the create-group dialog and waits for
 * its card.
 */
fun ComposeTestRule.createGroupThroughUi(groupName: String) {
  waitForTag(C.Tag.game_management_create_group)
  onNodeWithTag(C.Tag.game_management_create_group).performClick()
  onNodeWithTag(C.Tag.game_management_create_group_dialog).assertIsDisplayed()
  onNodeWithTag(C.Tag.game_management_group_name).performTextInput(groupName)
  onNodeWithTag(C.Tag.game_management_create_group_confirm).performClick()
  waitForText(groupName)
}

/** The id of the group named [groupName] whose Game Master is the signed-in user. */
fun findLedGroupId(groupName: String): String = runBlocking {
  withTimeout(E2E_FIRESTORE_TIMEOUT_MS) {
    ledGroups(signedInUser().uid)
        .whereEqualTo("name", groupName)
        .get()
        .await()
        .documents
        .single()
        .id
  }
}

/**
 * Deletes what an end-to-end test created for the signed-in user, then signs out. For each group
 * the user leads, [beforeGroupDeletion] runs first, for data the deletion does not remove: the
 * Cloud Functions that clean a deleted group's sub-collections do not run in the device tests. Then
 * come the groups, the user's documents and the account. Each step has its own timeout and runs
 * even if an earlier one failed; the first failure is thrown at the end.
 */
fun deleteSignedInUserData(beforeGroupDeletion: suspend (groupId: String) -> Unit = {}) {
  val auth = FirebaseAuth.getInstance()
  val user = auth.currentUser ?: return
  val firestore = FirebaseFirestore.getInstance()
  val failures = mutableListOf<Throwable>()
  suspend fun <T> step(label: String, fallback: T, action: suspend () -> T): T =
      try {
        withTimeout(E2E_FIRESTORE_TIMEOUT_MS) { action() }
      } catch (cancellation: CancellationException) {
        // A timeout is a failure of this step; any other cancellation stops the cleanup.
        if (cancellation !is TimeoutCancellationException) throw cancellation
        failures += cancellation
        Log.e("E2E", "$label failed for ${user.email}", cancellation)
        fallback
      } catch (failure: Exception) {
        failures += failure
        Log.e("E2E", "$label failed for ${user.email}", failure)
        fallback
      }
  try {
    runBlocking {
      val groupIds =
          step("Finding the led groups", emptyList()) {
            ledGroups(user.uid).get().await().documents.map { it.id }
          }
      val groupRepository = GroupRepositoryFirestore(firestore)
      groupIds.forEach { groupId ->
        step("Cleaning group $groupId", Unit) { beforeGroupDeletion(groupId) }
        step("Deleting group $groupId", Unit) { groupRepository.deleteGroup(groupId).getOrThrow() }
      }
      step("Deleting the documents", Unit) {
        firestore
            .collection("documents")
            .whereEqualTo("ownerId", user.uid)
            .get()
            .await()
            .documents
            .chunked(500)
            .forEach { chunk ->
              val batch = firestore.batch()
              chunk.forEach { batch.delete(it.reference) }
              batch.commit().await()
            }
      }
      step("Deleting the account", Unit) { user.delete().await() }
    }
  } finally {
    auth.signOut()
  }
  if (failures.isNotEmpty()) throw AssertionError("E2E cleanup failed", failures.first())
}

/** The current user, who must be signed in. */
fun signedInUser(): FirebaseUser = checkNotNull(FirebaseAuth.getInstance().currentUser)

// The rules only allow queries on the groups the user is a participant of.
private fun ledGroups(userId: String) =
    FirebaseFirestore.getInstance()
        .collection("campaign_groups")
        .whereArrayContains("participantIds", userId)
        .whereEqualTo("gameMasterId", userId)

/**
 * Marks the Campaigns help as seen by the signed-in user: it opens by itself on each account's
 * first visit and would cover the screen. Call it once signed in, before opening Campaigns; it
 * fails when nobody is signed in.
 */
fun markCampaignsHelpSeen() {
  signedInUser()
  runBlocking {
    HelpSeenRepositorySharedPreferences(
            ApplicationProvider.getApplicationContext(),
            AuthRepositoryProvider.repository,
        )
        .markSeen(CAMPAIGNS_HELP_TOPIC)
  }
}
