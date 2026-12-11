// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.endToEnd

import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.signUpNewUser
import com.github.se.jdrnexus.utils.waitForTag
import com.github.se.jdrnexus.utils.waitForText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterEditionE2ETest {
  companion object {

    private const val SEEDED_NAME = "E2E seeded hero"
    private const val EDITED_NAME = "E2E edited"
    private const val TIMEOUT_MS = 40_000L

    @BeforeClass @JvmStatic fun configureFirebaseEmulators() = TestFirebaseEmulators.configure()
  }

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun setUp() {
    FirebaseAuth.getInstance().signOut()
  }

  @After
  fun cleanUp() {
    runBlocking {
      val auth = FirebaseAuth.getInstance()
      val user = auth.currentUser ?: return@runBlocking
      try {
        withTimeout(15_000) {
          TestFirebaseEmulators.clearUserDocuments(FirebaseFirestore.getInstance(), user.uid)
          user.delete().await()
        }
      } catch (e: Exception) {
        Log.w("E2E", "Cleanup failed for ${user.email}", e)
      } finally {
        auth.signOut()
      }
    }
  }

  @Test
  fun new_user_can_sign_up_and_open_personal_space_add_menu() {
    signUpNewUser()
    openPersonalSpace()

    composeRule.waitForText("Your personal space is empty.")
    composeRule.onNodeWithText("Your personal space is empty.").assertIsDisplayed()

    composeRule.onNodeWithContentDescription("Add item").performClick()
    composeRule.onNodeWithText("New folder").assertIsDisplayed()
    composeRule.onNodeWithText("New character sheet").assertIsDisplayed()
    composeRule.onNodeWithText("New lore sheet").assertIsDisplayed()
  }

  @Test
  fun new_user_can_edit_a_prefilled_character_from_personal_space() {
    signUpNewUser()
    composeRule.waitForTag(C.Tag.home_title)

    val fileId = seedCharacter()

    composeRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    composeRule.waitForText("CHARACTER") // collect file from firestore
    composeRule.onNodeWithText("1 item").assertIsDisplayed()

    // Tap the name itself, as a user does: the card's centre may be on its edit and delete
    // buttons.
    composeRule.onNodeWithText(SEEDED_NAME, useUnmergedTree = true).performClick()
    composeRule.waitForTag(C.Tag.edit_character_list)

    // name modification
    composeRule.onNodeWithTag(C.Tag.edit_character_name).performTextReplacement(EDITED_NAME)
    // Close the keyboard: while it slides in, it can cover the save button.
    Espresso.closeSoftKeyboard()

    composeRule
        .onNodeWithTag(C.Tag.edit_character_list)
        .performScrollToNode(hasTestTag(C.Tag.edit_character_save))
    composeRule.onNodeWithTag(C.Tag.edit_character_save).performClick()

    // The editor only navigates back once the repository write has succeeded.
    waitForContentDescription("Add item")
    composeRule.onNodeWithTag(C.Tag.edit_character_list).assertDoesNotExist()
    composeRule.onNodeWithText("CHARACTER").assertIsDisplayed()
    composeRule.onNodeWithText("1 item").assertIsDisplayed()

    // The file name mirrors the sheet name (the source of truth); every other field is kept.
    val updatedFile = runBlocking {
      WorkspaceRepositoryProvider.repository.getFile(fileId).getOrThrow()
    }
    assertEquals(EDITED_NAME, updatedFile?.name)
    assertEquals(
        CharacterFile(
            name = EDITED_NAME,
            stats = emptyList(),
            actions = emptyList(),
            hp = CharacterHealthPoints(current = 10, max = 10),
        ),
        JDRFileJsonCodec.deserializeCharacter(updatedFile!!.content),
    )

    // Reopening the character shows the edited name.
    composeRule.onNodeWithText("CHARACTER", useUnmergedTree = true).performClick()
    composeRule.waitForTag(C.Tag.edit_character_list)
    composeRule
        .onNode(hasTestTag(C.Tag.edit_character_name) and hasText(EDITED_NAME))
        .assertIsDisplayed()
  }

  private fun seedCharacter(): String {
    var fileId = ""
    runBlocking {
      val user = FirebaseAuth.getInstance().currentUser!!
      val repo = WorkspaceRepositoryProvider.repository
      fileId = repo.getNewUid()
      val file =
          JDRFile(
              id = fileId,
              name = SEEDED_NAME,
              ownerId = user.uid,
              personalParentId = "",
              type = DocumentType.CHARACTER,
              content =
                  """{"version":1,"type":"character","character":{"name":"$SEEDED_NAME","stats":[],"actions":[],"hp":{"current":10,"max":10}}}""",
          )
      repo.createFile(file).getOrThrow()
    }
    return fileId
  }

  private fun signUpNewUser() {
    val suffix = System.currentTimeMillis()
    composeRule.signUpNewUser("e2e_user_$suffix", "e2e_$suffix@example.com")
  }

  private fun openPersonalSpace() {
    composeRule.waitForTag(C.Tag.home_title)
    composeRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForContentDescription("Add item")
  }

  private fun waitForContentDescription(desc: String, timeout: Long = TIMEOUT_MS) =
      composeRule.waitUntil(timeout) {
        composeRule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
      }
}
