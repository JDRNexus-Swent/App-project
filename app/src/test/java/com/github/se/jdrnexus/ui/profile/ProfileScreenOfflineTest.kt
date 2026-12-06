// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.profile

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.LOADED_PROFILE_STATE
import com.github.se.jdrnexus.utils.RecordingProfileViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The profile screen without a connection: saving and changing the picture are disabled. */
@RunWith(AndroidJUnit4::class)
class ProfileScreenOfflineTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** The edit form with a valid changed draft, which Save would send online. */
  private val editingState =
      LOADED_PROFILE_STATE.copy(isEditing = true, usernameDraft = "Morgan", canSave = true)

  @Test
  fun offlineSaveAndThePicturePickerAreDisabledAndTheFormSaysWhy() {
    setContent(RecordingProfileViewModel(editingState, isOnline = false))

    composeTestRule.onNodeWithTag(C.Tag.profile_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.profile_pick_picture).assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_needs_connection)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNode(
            hasText("Needs a connection") and
                hasAnyAncestor(hasTestTag(C.Tag.profile_needs_connection))
        )
        .assertIsDisplayed()
  }

  @Test
  fun offlineTheDraftsCanStillBeTypedAndTheFormCancelled() {
    val viewModel = RecordingProfileViewModel(editingState, isOnline = false)
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.profile_username).performTextReplacement("Morgana")
    composeTestRule.onNodeWithTag(C.Tag.profile_cancel).performScrollTo().performClick()

    assertEquals(1, viewModel.cancelEditingCalls)
    assertEquals(emptyList<Pair<String, String>>(), viewModel.savedDrafts)
  }

  @Test
  fun onlineSaveAndThePickerAreEnabledWithoutHint() {
    setContent(RecordingProfileViewModel(editingState, isOnline = true))

    composeTestRule.onNodeWithTag(C.Tag.profile_save).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.profile_pick_picture).assertIsEnabled()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_needs_connection).assertCountEquals(0)
  }

  @Test
  fun goingOfflineWhileEditingDisablesSave() {
    val viewModel = RecordingProfileViewModel(editingState, isOnline = true)
    setContent(viewModel)
    composeTestRule.onNodeWithTag(C.Tag.profile_save).assertIsEnabled()

    viewModel.isOnline.value = false

    composeTestRule.onNodeWithTag(C.Tag.profile_save).assertIsNotEnabled()
  }

  @Test
  fun theConnectionErrorIsLeftToTheHintOfflineAndShownOnceBackOnline() {
    val viewModel =
        RecordingProfileViewModel(
            editingState.copy(errorMessage = NEEDS_CONNECTION),
            isOnline = false,
        )
    setContent(viewModel)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_error).assertCountEquals(0)

    viewModel.isOnline.value = true

    composeTestRule.onNodeWithTag(C.Tag.profile_error).assertTextContains(NEEDS_CONNECTION)
  }

  @Test
  fun otherErrorsStayShownOffline() {
    setContent(
        RecordingProfileViewModel(
            LOADED_PROFILE_STATE.copy(errorMessage = "Unable to load the profile."),
            isOnline = false,
        )
    )

    composeTestRule
        .onNodeWithTag(C.Tag.profile_error)
        .assertTextContains("Unable to load the profile.")
  }

  @Test
  fun outsideTheEditFormOfflineNoHintIsShown() {
    setContent(RecordingProfileViewModel(LOADED_PROFILE_STATE, isOnline = false))

    composeTestRule.onNodeWithTag(C.Tag.profile_edit).performScrollTo().assertIsEnabled()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_needs_connection).assertCountEquals(0)
  }

  private fun setContent(viewModel: ProfileViewModelInterface) {
    composeTestRule.setContent {
      SampleAppTheme { ProfileScreen(viewModel = viewModel, onBack = {}, onTabSelected = {}) }
    }
  }
}
