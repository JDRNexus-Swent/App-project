// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.soundboard

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.soundboard.AmbiencePlaylist
import com.github.se.jdrnexus.model.soundboard.AmbienceTrack
import com.github.se.jdrnexus.model.soundboard.AudioFile
import com.github.se.jdrnexus.model.soundboard.SoundEffect
import com.github.se.jdrnexus.model.soundboard.SoundEffectIcon
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import com.github.se.jdrnexus.utils.TestScreenLifecycleOwner
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Covers [SoundboardEditScreen] rendered from a [FakeSoundboardEditViewModel]. */
@RunWith(AndroidJUnit4::class)
// A tall window, so every card of the list is composed without scrolling.
@Config(qualifiers = "w411dp-h1600dp")
class SoundboardEditScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val byTheFire = AmbienceTrack("By the Fire", AudioFile("fire", "/a/fire.mp3", 492_000))
  private val tavern = AmbiencePlaylist("tavern", "Tavern", listOf(byTheFire))
  private val dungeon = AmbiencePlaylist("dungeon", "Dungeon")
  private val sword =
      SoundEffect("Sword Clash", AudioFile("sword", "/a/s.mp3", 3_000), SoundEffectIcon.SWORD)

  private val draft =
      Soundboard(
          id = "board",
          name = "Tides",
          playlists = listOf(tavern, dungeon),
          effects = listOf(sword),
      )

  private val ready =
      SoundboardEditUiState(
          draft = draft,
          loadState = SoundboardEditLoadState.Ready,
          selectedPlaylistId = "tavern",
          canSave = true,
      )

  private val rain = AmbienceTrack("Rain", AudioFile("rain", "/a/rain.mp3", 60_000))
  private val wind = AmbienceTrack("Wind", AudioFile("wind", "/a/wind.mp3", 60_000))
  private val forest = AmbiencePlaylist("forest", "Forest")
  private val door =
      SoundEffect("Door", AudioFile("door", "/a/d.mp3", 1_000), SoundEffectIcon.SPEAKER)
  private val scream =
      SoundEffect("Scream", AudioFile("scream", "/a/c.mp3", 1_000), SoundEffectIcon.SKULL)

  /** Three playlists, tracks and effects, so each list has a first, a middle and a last item. */
  private val threeOfEach =
      ready.copy(
          draft =
              draft.copy(
                  playlists =
                      listOf(tavern.copy(tracks = listOf(byTheFire, rain, wind)), dungeon, forest),
                  effects = listOf(sword, door, scream),
              )
      )

  /** The move actions each tab and handle of [threeOfEach] offers while the draft is editable. */
  private val offeredMoveActions =
      mapOf(
          C.Tag.soundboardPlaylist("tavern") to listOf("Move right"),
          C.Tag.soundboardPlaylist("dungeon") to listOf("Move left", "Move right"),
          C.Tag.soundboardPlaylist("forest") to listOf("Move left"),
          C.Tag.soundboardEditTrackDrag("fire") to listOf("Move down"),
          C.Tag.soundboardEditTrackDrag("rain") to listOf("Move up", "Move down"),
          C.Tag.soundboardEditTrackDrag("wind") to listOf("Move up"),
          C.Tag.soundboardEditEffectDrag("sword") to listOf("Move down"),
          C.Tag.soundboardEditEffectDrag("door") to listOf("Move up", "Move down"),
          C.Tag.soundboardEditEffectDrag("scream") to listOf("Move up"),
      )

  private val picked = Uri.parse("content://picker/audio/1")
  private val picker = RecordingPickerOwner()
  private var dones = 0
  private val tabs = mutableListOf<String>()

  // ============ Load states ============

  @Test
  fun loadsTheRequestedSoundboard() {
    val vm = setContent(ready, "board")

    assertEquals(listOf("loadSoundboard(board)"), vm.calls)
  }

  @Test
  fun loadsANewDraftWhenNoIdIsGiven() {
    val vm = setContent(ready, null)

    assertEquals(listOf("loadSoundboard(null)"), vm.calls)
  }

  @Test
  fun loadingShowsASpinner() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(SoundboardEditUiState())
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_loading).assertExists()
  }

  @Test
  fun failedLoadShowsItsReasonAndRetryReloads() {
    val vm =
        setContent(
            SoundboardEditUiState(
                loadState = SoundboardEditLoadState.Failed(SoundboardError.SOUNDBOARD_NOT_FOUND)
            )
        )

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_error)
        .assertTextContains("This soundboard no longer exists.")
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_retry).performClick()

    assertEquals(listOf("loadSoundboard(board)"), vm.callsAfterLoad())
  }

  // ============ Leaving ============

  @Test
  fun topBarBackAsksTheViewModelToLeave() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(listOf("requestLeave(null)"), vm.callsAfterLoad())
    assertEquals(0, dones)
  }

  @Test
  fun systemBackAsksTheViewModelToLeave() {
    val vm = setContent(ready)

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(listOf("requestLeave(null)"), vm.callsAfterLoad())
  }

  @Test
  fun discardDialogIsHiddenUntilTheViewModelShowsIt() {
    setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_dialog).assertDoesNotExist()
  }

  @Test
  fun confirmingTheDialogDiscardsTheDraft() {
    val vm = setContent(ready.copy(hasUnsavedChanges = true, isDiscardDialogVisible = true))

    composeTestRule.onNodeWithText("Discard changes?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_confirm).performClick()

    assertEquals(listOf("discard"), vm.callsAfterLoad())
  }

  @Test
  fun cancellingTheDialogKeepsEditing() {
    val vm = setContent(ready.copy(hasUnsavedChanges = true, isDiscardDialogVisible = true))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_cancel).performClick()

    assertEquals(listOf("dismissDiscardDialog"), vm.callsAfterLoad())
  }

  @Test
  fun editorClosesOnceWhenSaved() {
    val vm = setContent(ready)

    vm.state.value = ready.copy(status = SoundboardEditStatus.SAVED)
    composeTestRule.waitForIdle()
    // A later state that is still SAVED must not close the editor a second time.
    vm.state.value = vm.state.value.copy(canSave = false)
    composeTestRule.waitForIdle()

    assertEquals(1, dones)
  }

  @Test
  fun editorClosesWhenAlreadyDiscarded() {
    val vm = setContent(ready.copy(status = SoundboardEditStatus.DISCARDED))

    assertEquals(1, dones)
    assertEquals(listOf("loadSoundboard(board)"), vm.calls)
  }

  @Test
  fun editorWaitsUntilResumedToLeaveAfterDiscarding() {
    val owner = TestScreenLifecycleOwner().apply { moveTo(Lifecycle.State.STARTED) }
    val vm = setContent(ready, lifecycleOwner = owner)

    vm.state.value = ready.copy(status = SoundboardEditStatus.DISCARDED)
    composeTestRule.runOnIdle { assertEquals(0, dones) }
    composeTestRule.runOnIdle { owner.moveTo(Lifecycle.State.RESUMED) }

    composeTestRule.runOnIdle { assertEquals(1, dones) }
  }

  @Test
  fun bottomTabNavigatesOnlyAfterDiscarding() {
    val dirty = ready.copy(hasUnsavedChanges = true)
    val vm = setContent(dirty)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()

    assertEquals(listOf("requestLeave(Home)"), vm.callsAfterLoad())
    assertEquals(emptyList<String>(), tabs)
    assertEquals(0, dones)

    vm.state.value = dirty.copy(isDiscardDialogVisible = true, leaveTab = "Home")
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_confirm).performClick()
    vm.state.value = dirty.copy(status = SoundboardEditStatus.DISCARDED, leaveTab = "Home")
    composeTestRule.waitForIdle()

    assertEquals(listOf("requestLeave(Home)", "discard"), vm.callsAfterLoad())
    assertEquals(listOf("Home"), tabs)
    assertEquals(0, dones)
  }

  @Test
  fun editorUsesTheDiscardedTabFromAnExistingViewModel() {
    val vm = setContent(ready.copy(status = SoundboardEditStatus.DISCARDED, leaveTab = "Files"))

    assertEquals(listOf("Files"), tabs)
    assertEquals(0, dones)
    assertEquals(listOf("loadSoundboard(board)"), vm.calls)
  }

  // ============ Name ============

  @Test
  fun typingTheNameRenamesTheSoundboard() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).performTextReplacement("Depths")

    assertEquals(listOf("renameSoundboard(Depths)"), vm.callsAfterLoad())
  }

  @Test
  fun emptyNameErrorIsShownUnderTheField() {
    setContent(ready.copy(nameError = SoundboardNameError.EMPTY))

    composeTestRule.onNodeWithText("Give the soundboard a name.").assertIsDisplayed()
  }

  @Test
  fun tooLongNameErrorNamesTheLimit() {
    setContent(ready.copy(nameError = SoundboardNameError.TOO_LONG))

    composeTestRule.onNodeWithText("At most 80 characters.").assertIsDisplayed()
  }

  // ============ Ambience ============

  @Test
  fun playlistTabsSelectAndAddPlaylists() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithText("1 track").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.soundboardPlaylist("dungeon")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_playlist).performClick()

    assertEquals(
        listOf("selectPlaylist(dungeon)", "addPlaylist(New playlist)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun addPlaylistSitsUnderTheTabs() {
    setContent(ready)

    val tab =
        composeTestRule.onNodeWithTag(C.Tag.soundboardPlaylist("tavern")).getUnclippedBoundsInRoot()
    val add =
        composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_playlist).getUnclippedBoundsInRoot()
    assertTrue(add.top >= tab.bottom)
  }

  @Test
  fun typingThePlaylistNameRenamesTheSelectedPlaylist() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_playlist_name).performTextReplacement("Inn")

    assertEquals(listOf("renamePlaylist(tavern, Inn)"), vm.callsAfterLoad())
  }

  @Test
  fun removePlaylistRemovesTheSelectedPlaylist() {
    val vm = setContent(ready.copy(selectedPlaylistId = "dungeon"))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_remove_playlist).performClick()

    assertEquals(listOf("removePlaylist(dungeon)"), vm.callsAfterLoad())
  }

  @Test
  fun removePlaylistNamesTheSelectedPlaylist() {
    setContent(ready.copy(selectedPlaylistId = "dungeon"))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_remove_playlist)
        .assertContentDescriptionEquals("Remove playlist Dungeon")
  }

  @Test
  fun removePlaylistOfABlankPlaylistSaysUnnamedPlaylist() {
    setContent(ready.copy(draft = draft.copy(playlists = listOf(tavern.copy(name = "")))))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_remove_playlist)
        .assertContentDescriptionEquals("Remove unnamed playlist")
  }

  @Test
  fun newPlaylistNameFieldStartsWithTheCursorAtTheStart() {
    val vm = setContent(ready)
    moveSelectedPlaylistCursorTo(3)
    val added = AmbiencePlaylist("new", "New playlist")

    vm.state.value =
        ready.copy(
            draft = draft.copy(playlists = listOf(tavern, dungeon, added)),
            selectedPlaylistId = "new",
        )

    val field =
        composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_playlist_name).fetchSemanticsNode()
    assertEquals("New playlist", field.config[SemanticsProperties.EditableText].text)
    assertEquals(TextRange(0), field.config[SemanticsProperties.TextSelectionRange])
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_playlist_name).performTextInput("A ")
    assertEquals(listOf("renamePlaylist(new, A New playlist)"), vm.callsAfterLoad())
  }

  @Test
  fun selectedPlaylistNameFieldStartsWithTheCursorAtTheStart() {
    val vm = setContent(ready)
    moveSelectedPlaylistCursorTo(3)

    vm.state.value = ready.copy(selectedPlaylistId = "dungeon")

    val field =
        composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_playlist_name).fetchSemanticsNode()
    assertEquals("Dungeon", field.config[SemanticsProperties.EditableText].text)
    assertEquals(TextRange(0), field.config[SemanticsProperties.TextSelectionRange])
  }

  @Test
  fun withoutPlaylistsAddTrackIsDisabled() {
    setContent(ready.copy(draft = draft.copy(playlists = emptyList()), selectedPlaylistId = null))

    composeTestRule.onNodeWithText("Add a playlist to add ambience tracks.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).assertIsNotEnabled()
  }

  @Test
  fun noPlaylistHintIsHiddenWhilePlaylistsExist() {
    setContent(ready.copy(selectedPlaylistId = null))

    composeTestRule.onNodeWithText("Add a playlist to add ambience tracks.").assertDoesNotExist()
  }

  @Test
  fun tracksAreRenamedInPlaceAndRemoved() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithText("08:12 · Ambience track").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditTrackName("fire"))
        .performTextReplacement("Hearth")
    composeTestRule.onNodeWithTag(C.Tag.soundboardEditTrackRemove("fire")).performClick()

    assertEquals(
        listOf("renameTrack(tavern, fire, Hearth)", "removeTrack(tavern, fire)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun pickedFileIsImportedIntoTheSelectedPlaylist() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).performClick()
    answerPicker(picked)

    assertEquals(listOf("importTrack(tavern, $picked)"), vm.callsAfterLoad())
    assertEquals(listOf("audio/mpeg"), picker.inputs)
  }

  @Test
  fun cancelledPickerImportsNothing() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).performClick()
    answerPicker(null)

    assertEquals(emptyList<String>(), vm.callsAfterLoad())
  }

  @Test
  fun trackImportShowsItsSpinnerAndBlocksOtherImportsAndSave() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(ready.copy(status = SoundboardEditStatus.IMPORTING_TRACK))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track_progress).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_sound_progress).assertDoesNotExist()
    assertImportBlocksOtherImportsAndSave()
  }

  @Test
  fun trackImportErrorIsShownUnderAddTrack() {
    setContent(
        ready.copy(error = SoundboardEditError.ImportTrack(SoundboardError.UNSUPPORTED_FORMAT))
    )

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_track_error)
        .assertTextContains("Only mp3 files are supported.")
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_effect_error).assertDoesNotExist()
  }

  @Test
  fun emptyPlaylistSaysItHasNoTracks() {
    setContent(
        ready.copy(draft = draft.copy(playlists = listOf(tavern.copy(tracks = emptyList()))))
    )

    composeTestRule.onNodeWithText("No tracks in this playlist").assertIsDisplayed()
  }

  // ============ Sound effects ============

  @Test
  fun effectsAreRenamedInPlaceAndRemoved() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithText("1 sound").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditEffectName("sword"))
        .performTextReplacement("Clash")
    composeTestRule.onNodeWithTag(C.Tag.soundboardEditEffectRemove("sword")).performClick()

    assertEquals(
        listOf("renameSoundEffect(sword, Clash)", "removeSoundEffect(sword)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun blankNamesAreShownAsRequired() {
    setContent(
        ready.copy(
            draft =
                draft.copy(
                    playlists =
                        listOf(tavern.copy(name = "", tracks = listOf(byTheFire.copy(name = "")))),
                    effects = listOf(sword.copy(name = "")),
                )
        )
    )

    listOf(
            C.Tag.soundboard_edit_playlist_name,
            C.Tag.soundboardEditTrackName("fire"),
            C.Tag.soundboardEditEffectName("sword"),
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertTextContains("Name required") }
  }

  @Test
  fun removeButtonsOfBlankRowsSayUnnamedSound() {
    setContent(
        ready.copy(
            draft =
                draft.copy(
                    playlists = listOf(tavern.copy(tracks = listOf(byTheFire.copy(name = "")))),
                    effects = listOf(sword.copy(name = "")),
                )
        )
    )

    listOf(C.Tag.soundboardEditTrackRemove("fire"), C.Tag.soundboardEditEffectRemove("sword"))
        .forEach {
          composeTestRule.onNodeWithTag(it).assertContentDescriptionEquals("Remove unnamed sound")
        }
  }

  @Test
  fun pickedFileIsImportedAsAnEffect() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_sound).performClick()
    answerPicker(picked)

    assertEquals(listOf("importSoundEffect($picked)"), vm.callsAfterLoad())
    assertEquals(listOf("audio/mpeg"), picker.inputs)
  }

  @Test
  fun effectImportShowsItsSpinnerAndBlocksOtherImportsAndSave() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(ready.copy(status = SoundboardEditStatus.IMPORTING_EFFECT))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_sound_progress).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track_progress).assertDoesNotExist()
    assertImportBlocksOtherImportsAndSave()
  }

  @Test
  fun effectImportErrorIsShownUnderAddSound() {
    setContent(ready.copy(error = SoundboardEditError.ImportEffect(SoundboardError.STORAGE_FULL)))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_effect_error)
        .assertTextContains("Not enough free space on the device.")
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_track_error).assertDoesNotExist()
  }

  @Test
  fun noEffectsSaysThereAreNoSounds() {
    setContent(ready.copy(draft = draft.copy(effects = emptyList())))

    composeTestRule.onNodeWithText("No sound effects yet").assertIsDisplayed()
  }

  @Test
  fun removingAFocusedRowLeavesTheNextRowUnfocused() {
    val sea = AmbienceTrack("Sea", AudioFile("sea", "/a/sea.mp3", 1_000))
    val skull = SoundEffect("Skull", AudioFile("skull", "/a/k.mp3", 1_000), SoundEffectIcon.SKULL)
    val vm =
        setContent(
            ready.copy(
                draft =
                    draft.copy(
                        playlists = listOf(tavern.copy(tracks = listOf(byTheFire, sea))),
                        effects = listOf(sword, skull),
                    )
            )
        )

    // The remove button doesn't take the focus, so the removed row's field still has it.
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditTrackName("fire"))
        .performClick()
        .assertIsFocused()
    vm.state.value =
        vm.state.value.copy(
            draft =
                vm.state.value.draft!!.copy(playlists = listOf(tavern.copy(tracks = listOf(sea))))
        )
    composeTestRule.onNodeWithTag(C.Tag.soundboardEditTrackName("sea")).assertIsNotFocused()

    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditEffectName("sword"))
        .performClick()
        .assertIsFocused()
    vm.state.value =
        vm.state.value.copy(draft = vm.state.value.draft!!.copy(effects = listOf(skull)))
    composeTestRule.onNodeWithTag(C.Tag.soundboardEditEffectName("skull")).assertIsNotFocused()
  }

  // ============ Reorder ============

  @Test
  fun dragHandlesNameTheirRow() {
    setContent(ready)

    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditTrackDrag("fire"))
        .assertContentDescriptionEquals("Reorder By the Fire")
    composeTestRule
        .onNodeWithTag(C.Tag.soundboardEditEffectDrag("sword"))
        .assertContentDescriptionEquals("Reorder Sword Clash")
  }

  @Test
  fun dragHandlesOfBlankRowsSayUnnamedSound() {
    setContent(
        ready.copy(
            draft =
                draft.copy(
                    playlists = listOf(tavern.copy(tracks = listOf(byTheFire.copy(name = "")))),
                    effects = listOf(sword.copy(name = "")),
                )
        )
    )

    listOf(C.Tag.soundboardEditTrackDrag("fire"), C.Tag.soundboardEditEffectDrag("sword")).forEach {
      composeTestRule.onNodeWithTag(it).assertContentDescriptionEquals("Reorder unnamed sound")
    }
  }

  @Test
  fun onlyItemsWithANeighbourOfferToMoveTowardsIt() {
    setContent(threeOfEach)

    assertMoveActions(offeredMoveActions)
  }

  @Test
  fun moveActionsStayOfferedDuringATrackImport() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(threeOfEach.copy(status = SoundboardEditStatus.IMPORTING_TRACK))
    composeTestRule.mainClock.advanceTimeBy(100)

    assertMoveActions(offeredMoveActions)
  }

  @Test
  fun moveActionsStayOfferedDuringAnEffectImport() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(threeOfEach.copy(status = SoundboardEditStatus.IMPORTING_EFFECT))
    composeTestRule.mainClock.advanceTimeBy(100)

    assertMoveActions(offeredMoveActions)
  }

  @Test
  fun savingOffersNoMoveAction() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(threeOfEach.copy(status = SoundboardEditStatus.SAVING))
    composeTestRule.mainClock.advanceTimeBy(100)

    assertMoveActions(offeredMoveActions.mapValues { emptyList() })
  }

  @Test
  fun discardingOffersNoMoveAction() {
    setContent(threeOfEach.copy(status = SoundboardEditStatus.DISCARDING))

    assertMoveActions(offeredMoveActions.mapValues { emptyList() })
  }

  @Test
  fun playlistMoveActionsMoveTheTabOneStep() {
    val vm = setContent(threeOfEach)

    performMoveAction(C.Tag.soundboardPlaylist("dungeon"), "Move left")
    performMoveAction(C.Tag.soundboardPlaylist("dungeon"), "Move right")

    assertEquals(
        listOf("movePlaylist(dungeon, 0)", "movePlaylist(dungeon, 2)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun trackMoveActionsMoveTheTrackOneStep() {
    val vm = setContent(threeOfEach)

    performMoveAction(C.Tag.soundboardEditTrackDrag("rain"), "Move up")
    performMoveAction(C.Tag.soundboardEditTrackDrag("rain"), "Move down")

    assertEquals(
        listOf("moveTrack(tavern, rain, 0)", "moveTrack(tavern, rain, 2)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun effectMoveActionsMoveTheEffectOneStep() {
    val vm = setContent(threeOfEach)

    performMoveAction(C.Tag.soundboardEditEffectDrag("door"), "Move up")
    performMoveAction(C.Tag.soundboardEditEffectDrag("door"), "Move down")

    assertEquals(
        listOf("moveSoundEffect(door, 0)", "moveSoundEffect(door, 2)"),
        vm.callsAfterLoad(),
    )
  }

  @Test
  fun draggingATrackHandleOneRowDownMovesTheTrack() {
    val vm = setContent(threeOfEach)

    dragDownOneRow(C.Tag.soundboardEditTrackDrag("fire"), C.Tag.soundboardEditTrackDrag("rain"))

    assertEquals(listOf("moveTrack(tavern, fire, 1)"), vm.callsAfterLoad())
  }

  @Test
  fun draggingAnEffectHandleOneRowDownMovesTheEffect() {
    val vm = setContent(threeOfEach)

    dragDownOneRow(C.Tag.soundboardEditEffectDrag("sword"), C.Tag.soundboardEditEffectDrag("door"))

    assertEquals(listOf("moveSoundEffect(sword, 1)"), vm.callsAfterLoad())
  }

  @Test
  fun draggingATrackDuringAnImportMovesTheTrack() {
    composeTestRule.mainClock.autoAdvance = false
    val vm = setContent(threeOfEach.copy(status = SoundboardEditStatus.IMPORTING_TRACK))
    composeTestRule.mainClock.advanceTimeBy(100)

    dragDownOneRow(C.Tag.soundboardEditTrackDrag("fire"), C.Tag.soundboardEditTrackDrag("rain"))
    composeTestRule.mainClock.advanceTimeBy(1_000)

    assertEquals(listOf("moveTrack(tavern, fire, 1)"), vm.callsAfterLoad())
  }

  @Test
  fun longPressDraggingATabOntoTheNextMovesThePlaylist() {
    val vm = setContent(threeOfEach)
    val from =
        composeTestRule.onNodeWithTag(C.Tag.soundboardPlaylist("tavern")).getUnclippedBoundsInRoot()
    val to =
        composeTestRule
            .onNodeWithTag(C.Tag.soundboardPlaylist("dungeon"))
            .getUnclippedBoundsInRoot()

    composeTestRule.onNodeWithTag(C.Tag.soundboardPlaylist("tavern")).performTouchInput {
      down(center)
      advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
      val distance = (to.right - from.right).toPx()
      repeat(10) { moveBy(Offset(distance / 10, 0f)) }
      up()
    }
    composeTestRule.waitForIdle()

    assertEquals(listOf("movePlaylist(tavern, 1)"), vm.callsAfterLoad())
  }

  @Test
  fun draggingWhileDiscardingMovesNothing() {
    val vm = setContent(threeOfEach.copy(status = SoundboardEditStatus.DISCARDING))

    dragDownOneRow(C.Tag.soundboardEditTrackDrag("fire"), C.Tag.soundboardEditTrackDrag("rain"))
    dragDownOneRow(C.Tag.soundboardEditEffectDrag("sword"), C.Tag.soundboardEditEffectDrag("door"))
    composeTestRule.onNodeWithTag(C.Tag.soundboardPlaylist("tavern")).performTouchInput {
      down(center)
      advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
      moveBy(Offset(width * 2f, 0f))
      up()
    }
    composeTestRule.waitForIdle()

    assertEquals(emptyList<String>(), vm.callsAfterLoad())
  }

  // ============ Save ============

  @Test
  fun saveIsDisabledUntilTheDraftCanBeSaved() {
    setContent(ready.copy(canSave = false))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save).assertIsNotEnabled()
  }

  @Test
  fun saveSavesTheDraft() {
    val vm = setContent(ready)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save).performClick()

    assertEquals(listOf("save"), vm.callsAfterLoad())
  }

  @Test
  fun savingShowsASpinnerAndLocksTheDraft() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(ready.copy(status = SoundboardEditStatus.SAVING))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save_progress).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_sound).assertIsNotEnabled()
    assertDraftControls(enabled = false)
  }

  @Test
  fun discardingLocksTheDraft() {
    setContent(ready.copy(status = SoundboardEditStatus.DISCARDING))

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_add_sound).assertIsNotEnabled()
    assertDraftControls(enabled = false)
  }

  @Test
  fun saveErrorIsShownAboveSave() {
    setContent(ready.copy(error = SoundboardEditError.Save(SoundboardError.INVALID_NAME)))

    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_save_error)
        .assertTextContains("Every name must be filled in.")
  }

  // ============ Keyboard ============

  @Test
  fun nameFieldsAskTheKeyboardToCapitalizeSentences() {
    setContent(ready)

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(
            C.Tag.soundboard_edit_name,
            C.Tag.soundboard_edit_playlist_name,
            C.Tag.soundboardEditTrackName("fire"),
            C.Tag.soundboardEditEffectName("sword"),
        ),
    )
  }

  // ============ Helpers ============

  private fun setContent(
      uiState: SoundboardEditUiState,
      soundboardId: String? = "board",
      lifecycleOwner: TestScreenLifecycleOwner? = null,
  ): FakeSoundboardEditViewModel {
    val vm = FakeSoundboardEditViewModel(uiState)
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides picker,
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
      ) {
        SampleAppTheme(darkTheme = false) {
          SoundboardEditScreen(
              viewModel = vm,
              soundboardId = soundboardId,
              onDone = { dones++ },
              onTabSelected = { tabs += it },
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    return vm
  }

  /**
   * Checks that every control editing the draft (the soundboard, playlist, track and effect names,
   * tabs, Add playlist, remove buttons) is [enabled], or that all of them are disabled.
   */
  private fun assertDraftControls(enabled: Boolean) {
    listOf(
            C.Tag.soundboard_edit_name,
            C.Tag.soundboard_edit_add_playlist,
            C.Tag.soundboard_edit_playlist_name,
            C.Tag.soundboard_edit_remove_playlist,
            C.Tag.soundboardPlaylist("tavern"),
            C.Tag.soundboardPlaylist("dungeon"),
            C.Tag.soundboardEditTrackName("fire"),
            C.Tag.soundboardEditTrackRemove("fire"),
            C.Tag.soundboardEditEffectName("sword"),
            C.Tag.soundboardEditEffectRemove("sword"),
        )
        .forEach { tag ->
          val node = composeTestRule.onNodeWithTag(tag)
          if (enabled) node.assertIsEnabled() else node.assertIsNotEnabled()
        }
  }

  /**
   * Checks that while an import runs, no other import or save can start but the draft stays
   * editable.
   */
  private fun assertImportBlocksOtherImportsAndSave() {
    listOf(
            C.Tag.soundboard_edit_add_track,
            C.Tag.soundboard_edit_add_sound,
            C.Tag.soundboard_edit_save,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    assertDraftControls(enabled = true)
  }

  /** Checks the labels of the move actions offered by the node of each tag of [expected]. */
  private fun assertMoveActions(expected: Map<String, List<String>>) {
    val actual =
        expected.keys.associateWith { tag ->
          composeTestRule
              .onNodeWithTag(tag)
              .fetchSemanticsNode()
              .config
              .getOrElse(SemanticsActions.CustomActions) { emptyList() }
              .map { it.label }
        }
    assertEquals(expected, actual)
  }

  /** Runs the move action labelled [label] of the node tagged [tag], as TalkBack would. */
  private fun performMoveAction(tag: String, label: String) {
    val node = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
    val actions = node.config[SemanticsActions.CustomActions]
    composeTestRule.runOnIdle { actions.single { it.label == label }.action() }
  }

  /** Drags the handle tagged [from] down by the distance to the handle tagged [onto], and drops. */
  private fun dragDownOneRow(from: String, onto: String) {
    val start = composeTestRule.onNodeWithTag(from).getUnclippedBoundsInRoot()
    val end = composeTestRule.onNodeWithTag(onto).getUnclippedBoundsInRoot()

    composeTestRule.onNodeWithTag(from).performTouchInput {
      val distance = (end.top - start.top).toPx()
      down(center)
      repeat(10) { moveBy(Offset(0f, distance / 10)) }
      up()
    }
    composeTestRule.waitForIdle()
  }

  /** Focuses the selected playlist's name field and puts its cursor at [index]. */
  private fun moveSelectedPlaylistCursorTo(index: Int) {
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_playlist_name)
        .performClick()
        .performTextInputSelection(TextRange(index))
  }

  /** Answers the last picker launch with [uri], or as cancelled when it is null. */
  private fun answerPicker(uri: Uri?) {
    composeTestRule.runOnIdle {
      val data = uri?.let { Intent().setData(it) }
      val resultCode = if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
      picker.activityResultRegistry.dispatchResult(picker.requestCodes.last(), resultCode, data)
    }
    composeTestRule.waitForIdle()
  }
}

/**
 * A [SoundboardEditViewModelInterface] whose state the test sets through [state], and which records
 * every call in [calls] as `name(arguments)`.
 */
private class FakeSoundboardEditViewModel(initial: SoundboardEditUiState) :
    SoundboardEditViewModelInterface {
  val state = MutableStateFlow(initial)
  override val uiState = state
  val calls = mutableListOf<String>()

  /** The calls after the screen's initial [loadSoundboard]. */
  fun callsAfterLoad() = calls.drop(1)

  override fun renameSoundboard(name: String) {
    calls += "renameSoundboard($name)"
  }

  override fun addPlaylist(name: String) {
    calls += "addPlaylist($name)"
  }

  override fun selectPlaylist(playlistId: String) {
    calls += "selectPlaylist($playlistId)"
  }

  override fun renamePlaylist(playlistId: String, name: String) {
    calls += "renamePlaylist($playlistId, $name)"
  }

  override fun removePlaylist(playlistId: String) {
    calls += "removePlaylist($playlistId)"
  }

  override fun movePlaylist(playlistId: String, toIndex: Int) {
    calls += "movePlaylist($playlistId, $toIndex)"
  }

  override fun selectTrack(audioId: String) {
    calls += "selectTrack($audioId)"
  }

  override fun importTrack(playlistId: String, source: Uri) {
    calls += "importTrack($playlistId, $source)"
  }

  override fun renameTrack(playlistId: String, audioId: String, name: String) {
    calls += "renameTrack($playlistId, $audioId, $name)"
  }

  override fun removeTrack(playlistId: String, audioId: String) {
    calls += "removeTrack($playlistId, $audioId)"
  }

  override fun moveTrack(playlistId: String, audioId: String, toIndex: Int) {
    calls += "moveTrack($playlistId, $audioId, $toIndex)"
  }

  override fun importSoundEffect(source: Uri) {
    calls += "importSoundEffect($source)"
  }

  override fun renameSoundEffect(audioId: String, name: String) {
    calls += "renameSoundEffect($audioId, $name)"
  }

  override fun setSoundEffectIcon(audioId: String, icon: SoundEffectIcon) {
    calls += "setSoundEffectIcon($audioId, $icon)"
  }

  override fun removeSoundEffect(audioId: String) {
    calls += "removeSoundEffect($audioId)"
  }

  override fun moveSoundEffect(audioId: String, toIndex: Int) {
    calls += "moveSoundEffect($audioId, $toIndex)"
  }

  override fun save() {
    calls += "save"
  }

  override fun requestLeave(tab: String?) {
    calls += "requestLeave($tab)"
  }

  override fun dismissDiscardDialog() {
    calls += "dismissDiscardDialog"
  }

  override fun discard() {
    calls += "discard"
  }

  override fun loadSoundboard(soundboardId: String?) {
    calls += "loadSoundboard($soundboardId)"
  }
}
