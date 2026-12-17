// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.soundboard.AmbiencePlaylist
import com.github.se.jdrnexus.model.soundboard.AudioFile
import com.github.se.jdrnexus.model.soundboard.SoundEffect
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Covers [SoundboardListScreen] rendered from a [FakeSoundboardListViewModel]: each load state, the
 * cards and their actions, the delete confirmation dialog and the shared bars.
 */
@RunWith(AndroidJUnit4::class)
// A tall window, so every card of the list is composed without scrolling.
@Config(qualifiers = "w411dp-h1600dp")
class SoundboardListScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private fun effect(id: String) = SoundEffect(id, AudioFile(id, "/a/$id.mp3", 3_000))

  /** Two playlists, one effect: plural then singular in its summary. */
  private val tavern =
      Soundboard(
          id = TAVERN_ID,
          name = "Tavern nights",
          playlists = listOf(AmbiencePlaylist("inn", "Inn"), AmbiencePlaylist("cellar", "Cellar")),
          effects = listOf(effect("door")),
      )

  /** One playlist, three effects: singular then plural in its summary. */
  private val dungeon =
      Soundboard(
          id = DUNGEON_ID,
          name = "The Sunken Crown",
          playlists = listOf(AmbiencePlaylist("crypt", "Crypt")),
          effects = listOf(effect("drip"), effect("bones"), effect("chains")),
      )

  /** Nothing in it: both counts are zero. */
  private val blank = Soundboard(id = BLANK_ID, name = "Blank")

  private val ready =
      SoundboardListUiState(
          soundboards = listOf(tavern, dungeon, blank),
          loadState = SoundboardLoadState.Ready,
      )

  private companion object {
    const val TAVERN_ID = "tavern"
    const val DUNGEON_ID = "dungeon"
    const val BLANK_ID = "blank"
  }

  private var backs = 0
  private val opens = mutableListOf<String>()
  private val edits = mutableListOf<String?>()
  private val tabs = mutableListOf<String>()

  // ============ Load states ============

  @Test
  fun loadingShowsASpinnerWithoutListOrAddButton() {
    composeTestRule.mainClock.autoAdvance = false

    setContent(SoundboardListUiState())
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_loading).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_content).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_add).assertDoesNotExist()
  }

  @Test
  fun failedLoadShowsThatTheSoundboardNoLongerExists() {
    setContent(failed(SoundboardError.SOUNDBOARD_NOT_FOUND))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_error)
        .assertTextEquals(context.getString(R.string.soundboard_error_soundboard_not_found))
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_retry)
        .assertTextEquals(context.getString(R.string.soundboard_retry))
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_add).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_content).assertDoesNotExist()
  }

  @Test
  fun failedLoadAsksToSignInWhenSignedOut() {
    setContent(failed(SoundboardError.NOT_SIGNED_IN))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_error)
        .assertTextEquals(context.getString(R.string.soundboard_error_not_signed_in))
  }

  @Test
  fun retryAfterAFailedLoadCallsRetryOnce() {
    val vm = setContent(failed(SoundboardError.UNKNOWN))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_retry).performClick()

    assertEquals(1, vm.retries)
    assertEquals(emptyList<String?>(), edits)
  }

  @Test
  fun emptyListShowsItsHintAndNoAddButton() {
    setContent(SoundboardListUiState(loadState = SoundboardLoadState.Empty))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_empty)
        .assertTextEquals(context.getString(R.string.soundboard_list_empty))
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_new)
        .assertTextEquals(context.getString(R.string.soundboard_list_new))
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_add).assertDoesNotExist()
  }

  @Test
  fun emptyListNewSoundboardOpensTheEditorOnANewBoard() {
    setContent(SoundboardListUiState(loadState = SoundboardLoadState.Empty))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_new).performClick()

    assertEquals(listOf<String?>(null), edits)
  }

  // ============ Ready list ============

  @Test
  fun readyListCountsItsBoards() {
    setContent(ready)

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_count)
        .assertTextEquals(
            context.resources.getQuantityString(R.plurals.soundboard_list_count, 3, 3)
        )
  }

  @Test
  fun readyListWithOneBoardUsesTheSingular() {
    setContent(ready.copy(soundboards = listOf(tavern)))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_count)
        .assertTextEquals(
            context.resources.getQuantityString(R.plurals.soundboard_list_count, 1, 1)
        )
  }

  @Test
  fun eachCardShowsLabelNameAndContents() {
    setContent(ready)
    val label = context.getString(R.string.soundboard_list_label)

    composeTestRule
        .onNodeWithTag(C.Tag.soundboardListItem(TAVERN_ID))
        .assertTextEquals(label, "Tavern nights", "2 playlists · 1 sound effect")
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardListItem(DUNGEON_ID))
        .assertTextEquals(label, "The Sunken Crown", "1 playlist · 3 sound effects")
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardListItem(BLANK_ID))
        .assertTextEquals(label, "Blank", "0 playlists · 0 sound effects")
  }

  @Test
  fun cardsFollowTheOrderOfTheState() {
    setContent(ready.copy(soundboards = listOf(dungeon, blank, tavern)))

    val topToBottom =
        listOf(TAVERN_ID, DUNGEON_ID, BLANK_ID).sortedBy {
          composeTestRule
              .onNodeWithTag(C.Tag.soundboardListItem(it))
              .getUnclippedBoundsInRoot()
              .top
              .value
        }

    assertEquals(listOf(DUNGEON_ID, BLANK_ID, TAVERN_ID), topToBottom)
  }

  @Test
  fun tappingACardOpensThatBoard() {
    setContent(ready)

    // On the music note tile, away from the card's own buttons.
    composeTestRule.onNodeWithTag(C.Tag.soundboardListItem(DUNGEON_ID)).performTouchInput {
      click(percentOffset(0.05f, 0.5f))
    }

    assertEquals(listOf(DUNGEON_ID), opens)
    assertEquals(emptyList<String?>(), edits)
  }

  @Test
  fun arrowOpensThatBoard() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboardListOpen(BLANK_ID)).performClick()

    assertEquals(listOf(BLANK_ID), opens)
  }

  @Test
  fun editButtonOpensTheEditorOnThatBoard() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboardListEdit(DUNGEON_ID)).performClick()

    assertEquals(listOf<String?>(DUNGEON_ID), edits)
    assertEquals(emptyList<String>(), opens)
  }

  @Test
  fun deleteButtonRequestsTheDeletionOfThatBoard() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboardListDelete(TAVERN_ID)).performClick()

    assertEquals(listOf(TAVERN_ID), vm.deleteRequests)
    assertEquals(emptyList<String>(), opens)
  }

  @Test
  fun addButtonOpensTheEditorOnANewBoard() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_add).performClick()

    assertEquals(listOf<String?>(null), edits)
  }

  // ============ Delete dialog ============

  @Test
  fun noDialogWhileNoDeletionIsPending() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_dialog).assertDoesNotExist()
  }

  @Test
  fun pendingDeletionShowsADialogNamingTheBoard() {
    setContent(ready.copy(pendingDeletion = dungeon))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_delete_message)
        .assertTextEquals(
            context.getString(R.string.soundboard_list_delete_message, "The Sunken Crown")
        )
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_delete_confirm)
        .assertTextEquals(context.getString(R.string.soundboard_list_delete_confirm))
        .assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_cancel).assertIsEnabled()
  }

  @Test
  fun confirmingTheDialogConfirmsTheDeletion() {
    val vm = setContent(ready.copy(pendingDeletion = dungeon))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_confirm).performClick()

    assertEquals(1, vm.confirms)
    assertEquals(0, vm.dismissals)
  }

  @Test
  fun cancellingTheDialogDismissesTheDeletion() {
    val vm = setContent(ready.copy(pendingDeletion = dungeon))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_cancel).performClick()

    assertEquals(1, vm.dismissals)
    assertEquals(0, vm.confirms)
  }

  @Test
  fun deleteErrorIsShownInTheDialog() {
    setContent(
        ready.copy(pendingDeletion = dungeon, deleteError = SoundboardError.SOUNDBOARD_NOT_FOUND)
    )

    composeTestRule
        .onNodeWithText(context.getString(R.string.soundboard_error_soundboard_not_found))
        .assertIsDisplayed()
  }

  @Test
  fun runningDeletionShowsProgressAndDisablesTheDialogButtons() {
    composeTestRule.mainClock.autoAdvance = false

    setContent(ready.copy(pendingDeletion = dungeon, isDeleting = true))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_delete_progress, useUnmergedTree = true)
        .assertExists()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_cancel).assertIsNotEnabled()
  }

  @Test
  fun runningDeletionDisablesTheCardActions() {
    composeTestRule.mainClock.autoAdvance = false

    setContent(ready.copy(pendingDeletion = dungeon, isDeleting = true))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboardListItem(TAVERN_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboardListOpen(TAVERN_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboardListEdit(TAVERN_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboardListDelete(TAVERN_ID)).assertIsNotEnabled()
  }

  // ============ Bars ============

  @Test
  fun backButtonLeavesTheScreen() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun bottomBarMarksCampaignsAndForwardsTabSelections() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    assertEquals(listOf("Files"), tabs)
  }

  // ============ Landscape ============

  @Test
  // The size of LandscapeTestSizes.PHONE: too short to show every card at once.
  @Config(qualifiers = "w844dp-h390dp")
  fun lastCardIsReachableInLandscape() {
    val many = (1..6).map { Soundboard(id = "board$it", name = "Board $it") }
    setContent(ready.copy(soundboards = many))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_list_content)
        .performScrollToNode(hasTestTag(C.Tag.soundboardListItem("board6")))
    // On the music note tile: the "+" button floats over the right end of the last card.
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardListItem("board6"))
        .assertIsDisplayed()
        .performTouchInput { click(percentOffset(0.05f, 0.5f)) }

    assertEquals(listOf("board6"), opens)
  }

  // ============ Helpers ============

  private fun failed(reason: SoundboardError) =
      SoundboardListUiState(loadState = SoundboardLoadState.Failed(reason))

  private fun setContent(uiState: SoundboardListUiState): FakeSoundboardListViewModel {
    val vm = FakeSoundboardListViewModel(uiState)
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        SoundboardListScreen(
            viewModel = vm,
            onBack = { backs++ },
            onOpen = { opens += it },
            onEdit = { edits += it },
            onTabSelected = { tabs += it },
        )
      }
    }
    composeTestRule.waitForIdle()
    return vm
  }
}

/**
 * A [SoundboardListViewModelInterface] whose state the test sets through [state], and which counts
 * or records each call.
 */
private class FakeSoundboardListViewModel(initial: SoundboardListUiState) :
    SoundboardListViewModelInterface {
  val state = MutableStateFlow(initial)
  override val uiState = state
  var retries = 0
  val deleteRequests = mutableListOf<String>()
  var dismissals = 0
  var confirms = 0

  override fun retry() {
    retries++
  }

  override fun requestDelete(soundboardId: String) {
    deleteRequests += soundboardId
  }

  override fun dismissDelete() {
    dismissals++
  }

  override fun confirmDelete() {
    confirms++
  }
}
