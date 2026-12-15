// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.endToEnd

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.E2E_PASSWORD
import com.github.se.jdrnexus.utils.createGroupThroughUi
import com.github.se.jdrnexus.utils.deleteSignedInUserData
import com.github.se.jdrnexus.utils.findLedGroupId
import com.github.se.jdrnexus.utils.markCampaignsHelpSeen
import com.github.se.jdrnexus.utils.signUpNewUser
import com.github.se.jdrnexus.utils.waitForTag
import com.github.se.jdrnexus.utils.waitForText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampaignGroupWorkspaceE2ETest {

  companion object {
    @BeforeClass @JvmStatic fun configureFirebaseEmulators() = TestFirebaseEmulators.configure()
  }

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun setUp() {
    FirebaseAuth.getInstance().signOut()
  }

  @After fun cleanUp() = deleteSignedInUserData()

  @Test
  fun userCanCreateCampaignGroupOpenWorkspaceAndAddFile() {
    val suffix = UUID.randomUUID().toString()
    val email = "campaign_group_e2e_$suffix@example.com"
    // Sign-up accepts at most UserProfile.USERNAME_MAX_LENGTH characters.
    val username = "campaign_e2e_${suffix.take(8)}"
    val groupName = "E2E campaign $suffix"
    val fileName = "E2E notes $suffix"

    // Register a unique emulator account as setup for the required sign-in flow.
    composeRule.signUpNewUser(username, email)
    composeRule.waitForTag(C.Tag.home_title)
    composeRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeRule.waitForTag(C.Tag.sign_in_submit)

    // Verify that the user can sign in through the existing authentication UI.
    composeRule.onNodeWithTag(C.Tag.sign_in_email).performTextReplacement(email)
    composeRule.onNodeWithTag(C.Tag.sign_in_password).performTextReplacement(E2E_PASSWORD)
    composeRule
        .onNodeWithTag(C.Tag.sign_in_scroll_container)
        .performScrollToNode(hasTestTag(C.Tag.sign_in_submit))
    composeRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    composeRule.waitForTag(C.Tag.home_title)
    assertEquals(email, FirebaseAuth.getInstance().currentUser?.email)
    composeRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()

    markCampaignsHelpSeen()

    // Seed one isolated personal file for the workspace add-file UI to offer.
    val fileId = seedPersonalFile(fileName)

    // Verify that the user can create a campaign group from the application UI.
    composeRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    composeRule.createGroupThroughUi(groupName)
    composeRule.onNodeWithText(groupName).assertIsDisplayed()
    val groupId = findLedGroupId(groupName)
    runBlocking {
      assertEquals(
          groupName,
          FirebaseFirestore.getInstance()
              .collection("campaign_groups")
              .document(groupId)
              .get()
              .await()
              .getString("name"),
      )
    }

    // Verify that the newly created campaign group opens its workspace.
    composeRule.onNodeWithTag(C.Tag.enter_workspace_button).performScrollTo().performClick()
    composeRule.waitForTag(C.Tag.workspace_actions_fab)
    composeRule.onNodeWithTag(C.Tag.workspace_actions_fab).assertIsDisplayed()

    // Verify that the user can add the personal file through the workspace UI.
    composeRule.onNodeWithTag(C.Tag.workspace_actions_fab).performClick()
    composeRule.onNodeWithTag(C.Tag.workspace_add_file).performClick()
    composeRule.onNodeWithTag(C.Tag.workspace_add_files_dialog).assertIsDisplayed()
    composeRule.waitForText(fileName)
    composeRule.onNodeWithText(fileName).assertIsDisplayed().performClick()

    composeRule.waitForTag(C.Tag.workspaceItem(fileId))
    composeRule.onNodeWithTag(C.Tag.workspaceItem(fileId)).assertIsDisplayed()
    // Verify that the visible workspace file has the expected persisted Firestore metadata.
    runBlocking {
      val storedFile =
          FirebaseFirestore.getInstance().collection("documents").document(fileId).get().await()
      assertTrue(storedFile.exists())
      assertEquals(fileName, storedFile.getString("name"))
      assertEquals(
          requireNotNull(FirebaseAuth.getInstance().currentUser).uid,
          storedFile.getString("ownerId"),
      )
      assertEquals(listOf(groupId), storedFile.get("sharedGroupsIds"))
      val placement = storedFile.get("placements") as? Map<*, *>
      assertEquals(
          groupId,
          (placement?.get(groupId) as? Map<*, *>)?.get("folderId"),
      )
    }
  }

  private fun seedPersonalFile(fileName: String): String {
    val userId = requireNotNull(FirebaseAuth.getInstance().currentUser).uid
    val fileId = WorkspaceRepositoryProvider.repository.getNewUid()
    runBlocking {
      WorkspaceRepositoryProvider.repository
          .createFile(
              JDRFile(
                  id = fileId,
                  name = fileName,
                  ownerId = userId,
                  type = DocumentType.TEXT,
                  content = "Created for campaign workspace E2E testing.",
              )
          )
          .getOrThrow()
    }
    return fileId
  }
}
