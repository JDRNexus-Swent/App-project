// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Covers [GroupCoverRow] and [GroupCoverDialog] on their own. */
@RunWith(AndroidJUnit4::class)
class GroupCoverPickerTest {
  @get:Rule val composeTestRule = createComposeRule()

  // Each image row is clickable, so its thumbnail and check mark are merged into it: they are
  // looked up in the unmerged tree.
  private val alpha = CoverImage("alpha", "Alpha", "https://storage.test/alpha")
  private val beta = CoverImage("beta", "Beta", null)

  private val chosen = mutableListOf<String>()
  private var removals = 0
  private var retries = 0
  private var dismissals = 0

  private fun setDialog(
      images: List<CoverImage> = listOf(alpha, beta),
      load: CoverImagesLoad = CoverImagesLoad.LOADED,
      current: CoverImage? = null,
      isSaving: Boolean = false,
      saveFailed: Boolean = false,
      isOnline: Boolean = true,
  ) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GroupCoverDialog(
            images = images,
            load = load,
            current = current,
            isSaving = isSaving,
            saveFailed = saveFailed,
            isOnline = isOnline,
            renderAsWindow = false,
            onChoose = { chosen += it },
            onRemove = { removals++ },
            onRetry = { retries++ },
            onDismiss = { dismissals++ },
        )
      }
    }
  }

  @Test
  fun listsTheImagesWithTheCurrentCoverChecked() {
    setDialog(current = beta)

    composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
    composeTestRule.onNodeWithText("Beta").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.groupCoverImageSelected("beta"), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.groupCoverImageSelected("alpha"), useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule.onNodeWithContentDescription("Current cover").assertIsDisplayed()
  }

  @Test
  fun anImageWithALinkDrawsItsPictureAndOneWithoutKeepsTheDefaultIcon() {
    setDialog()

    composeTestRule
        .onAllNodesWithTag(C.Tag.groupCoverImagePicture("alpha"), useUnmergedTree = true)
        .assertCountEquals(1)
    composeTestRule
        .onAllNodesWithTag(C.Tag.groupCoverImagePicture("beta"), useUnmergedTree = true)
        .assertCountEquals(0)
  }

  @Test
  fun tappingAnImageChoosesIt() {
    setDialog()

    composeTestRule.onNodeWithTag(C.Tag.groupCoverImage("alpha")).performClick()

    assertEquals(listOf("alpha"), chosen)
  }

  @Test
  fun theRemoveButtonShowsOnlyWithACurrentCover() {
    setDialog(current = null)

    composeTestRule.onAllNodesWithTag(C.Tag.group_cover_remove).assertCountEquals(0)
  }

  @Test
  fun theRemoveButtonRemovesTheCover() {
    setDialog(current = alpha)

    composeTestRule.onNodeWithTag(C.Tag.group_cover_remove).performClick()

    assertEquals(1, removals)
  }

  @Test
  fun showsProgressWhileTheImagesLoad() {
    setDialog(images = emptyList(), load = CoverImagesLoad.LOADING)

    composeTestRule.onNodeWithTag(C.Tag.group_cover_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.group_cover_empty).assertCountEquals(0)
  }

  @Test
  fun aLoadFailureOffersRetry() {
    setDialog(images = emptyList(), load = CoverImagesLoad.FAILED)

    composeTestRule.onNodeWithTag(C.Tag.group_cover_load_failed).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun aGroupWithoutVisibleImagesSaysSo() {
    setDialog(images = emptyList())

    composeTestRule.onNodeWithTag(C.Tag.group_cover_empty).assertIsDisplayed()
  }

  @Test
  fun whileSavingNothingCanBeChosenRemovedOrClosed() {
    setDialog(current = alpha, isSaving = true)

    composeTestRule.onNodeWithTag(C.Tag.groupCoverImage("beta")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_remove).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_close).assertIsNotEnabled()

    assertEquals(emptyList<String>(), chosen)
  }

  @Test
  fun offlineTheHintShowsAndNothingCanBeChosen() {
    setDialog(current = alpha, isOnline = false)

    composeTestRule.onNodeWithTag(C.Tag.group_cover_needs_connection).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupCoverImage("beta")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_remove).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_close).assertIsEnabled()

    assertEquals(emptyList<String>(), chosen)
  }

  @Test
  fun aFailedSaveIsShown() {
    setDialog(saveFailed = true)

    composeTestRule.onNodeWithTag(C.Tag.group_cover_failed).assertIsDisplayed()
  }

  @Test
  fun theCloseButtonDismisses() {
    setDialog()

    composeTestRule.onNodeWithTag(C.Tag.group_cover_close).performClick()

    assertEquals(1, dismissals)
  }

  @Test
  fun theRowShowsTheCoverPictureOnceItHasALinkAndOpensThePicker() {
    var cover by mutableStateOf<CoverImage?>(beta)
    var openings = 0
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GroupCoverRow(groupId = "group", cover = cover, enabled = true, onChoose = { openings++ })
      }
    }
    // No link yet: the default picture only.
    composeTestRule.onNodeWithText("Beta").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_cover_picture).assertCountEquals(0)

    cover = alpha
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_cover_picture).assertCountEquals(1)
    composeTestRule.onNodeWithTag(C.Tag.group_management_choose_cover).performClick()
    assertEquals(1, openings)
  }

  @Test
  fun aDisabledRowCannotOpenThePicker() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GroupCoverRow(groupId = "group", cover = null, enabled = false, onChoose = {})
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.group_management_choose_cover).assertIsNotEnabled()
  }
}
