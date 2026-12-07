// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Covers the session planning screen with a fake ViewModel. */
@RunWith(AndroidJUnit4::class)
class PlanSessionScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val filled =
      PlanSessionUiState(
          isLoading = false,
          date = LocalDate.of(2026, 12, 5),
          time = LocalTime.of(20, 0),
          placeName = "Lausanne gare",
          gameSystem = "D&D 5e",
          freeSeats = 3,
          showOnMap = true,
      )
  private val viewModel = FakePlanSessionVM(filled)
  private var backs = 0
  private var dones = 0
  private val tabs = mutableListOf<String>()

  // ==========================================
  // FORM
  // ==========================================

  @Test
  fun showsTheFormFromTheState() {
    setContent()

    composeTestRule.onNodeWithText("Plan session").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_date)
        .assertTextContains(
            LocalDate.of(2026, 12, 5).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        )
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_time)
        .assertTextContains(
            LocalTime.of(20, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        )
    composeTestRule.onNodeWithTag(C.Tag.plan_session_place).assertTextContains("Lausanne gare")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_game_system).assertTextContains("D&D 5e")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_seats).assertTextContains("3")
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_cancel).assertCountEquals(0)
  }

  @Test
  fun theFormHasNoGameSystemField() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_place).assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Game system").assertCountEquals(0)
  }

  @Test
  fun anExistingSessionIsEditedAndCanBeCancelled() {
    viewModel.uiState.value = filled.copy(hasExistingSession = true)
    setContent()

    composeTestRule.onNodeWithText("Edit session").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_cancel).performClick()

    assertEquals(listOf("openDialog(CANCEL_CONFIRMATION)"), viewModel.calls)
  }

  @Test
  fun editsAreForwardedToTheViewModel() {
    viewModel.uiState.value = PlanSessionUiState(isLoading = false)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_place).performTextInput("Bern")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_game_system).performTextInput("Pathfinder")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_seats).performTextReplacement("4")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_show_on_map).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_date).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_time).performClick()

    assertEquals(
        listOf(
            "place(Bern)",
            "gameSystem(Pathfinder)",
            "seats(4)",
            "showOnMap(true)",
            "openDialog(DATE)",
            "openDialog(TIME)",
        ),
        viewModel.calls,
    )
  }

  @Test
  fun theMapSwitchIsOneControlWithItsLabel() {
    setContent()

    // TalkBack reads the label with the switch, and the label reacts to a tap.
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_show_on_map)
        .assertTextContains("Show on the map")
    composeTestRule.onNodeWithText("Show on the map").performClick()

    assertEquals(listOf("showOnMap(false)"), viewModel.calls)
  }

  @Test
  fun aTalkBackClickOpensThePickers() {
    setContent()

    // TalkBack runs the click action instead of sending a touch.
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_date)
        .performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_time)
        .performSemanticsAction(SemanticsActions.OnClick)

    assertEquals(listOf("openDialog(DATE)", "openDialog(TIME)"), viewModel.calls)
  }

  @Test
  fun fieldErrorsAreShownUnderTheirFields() {
    viewModel.uiState.value =
        PlanSessionUiState(
            isLoading = false,
            fieldErrors =
                setOf(
                    PlanSessionFieldError.DATE_MISSING,
                    PlanSessionFieldError.TIME_MISSING,
                    PlanSessionFieldError.PLACE_BLANK,
                    PlanSessionFieldError.GAME_SYSTEM_BLANK,
                    PlanSessionFieldError.SEATS_MISSING,
                ),
        )
    setContent()

    composeTestRule.onNodeWithText("Choose a date.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose a time.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter a place.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter a game system.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter the number of free seats.").assertIsDisplayed()
  }

  @Test
  fun placeNotFoundAndPastDateAreShownUnderTheirFields() {
    viewModel.uiState.value =
        filled.copy(
            fieldErrors =
                setOf(PlanSessionFieldError.PLACE_NOT_FOUND, PlanSessionFieldError.DATE_IN_PAST)
        )
    setContent()

    composeTestRule.onNodeWithText("This place could not be found.").assertIsDisplayed()
    composeTestRule.onNodeWithText("The session must start in the future.").assertIsDisplayed()
  }

  @Test
  fun aRequestErrorIsShownAboveSave() {
    viewModel.uiState.value = filled.copy(requestError = PlanSessionRequestError.SAVE_FAILED)
    setContent()

    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_error)
        .assertTextContains("Couldn't save the session. Try again.")
  }

  // ==========================================
  // SAVING
  // ==========================================

  @Test
  fun saveCallsTheViewModel() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_save).assertIsEnabled().performClick()

    assertEquals(listOf("save"), viewModel.calls)
  }

  @Test
  fun everythingIsDisabledWhileSaving() {
    viewModel.uiState.value = filled.copy(hasExistingSession = true, isSaving = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_cancel).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_place).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_date).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_show_on_map).assertIsNotEnabled()
    // Home and Campaigns pop this screen, which would drop the request.
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsNotEnabled()
  }

  @Test
  fun offlineDisablesSaveAndCancelAndSaysWhy() {
    viewModel.uiState.value = filled.copy(hasExistingSession = true)
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_cancel).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_needs_connection).assertIsDisplayed()
  }

  @Test
  fun aLostConnectionIsSaidOnceWhileOffline() {
    viewModel.uiState.value = filled.copy(requestError = PlanSessionRequestError.NEEDS_CONNECTION)
    viewModel.isOnline.value = false
    setContent()

    // The offline hint already says it.
    composeTestRule.onNodeWithTag(C.Tag.plan_session_needs_connection).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_error).assertCountEquals(0)

    // Back online, the hint is gone: only the error says the request failed.
    viewModel.isOnline.value = true
    composeTestRule.onNodeWithTag(C.Tag.plan_session_error).assertIsDisplayed()
  }

  @Test
  fun backIsIgnoredWhileSaving() {
    viewModel.uiState.value = filled.copy(isSaving = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    assertEquals(0, backs)
    assertTrue(composeTestRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())

    viewModel.uiState.value = filled
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    assertEquals(1, backs)
    assertFalse(composeTestRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
  }

  @Test
  fun doneClosesTheScreen() {
    setContent()
    assertEquals(0, dones)

    viewModel.uiState.value = filled.copy(isDone = true)
    composeTestRule.waitForIdle()

    assertEquals(1, dones)
  }

  @Test
  fun theBottomBarSelectsCampaignsAndForwardsTabs() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    composeTestRule.onNodeWithText("Map").performClick()

    assertEquals(listOf("Map"), tabs)
  }

  // ==========================================
  // LOADING
  // ==========================================

  @Test
  fun aSpinnerIsShownWhileLoading() {
    viewModel.uiState.value = PlanSessionUiState()
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_save).assertCountEquals(0)
  }

  @Test
  fun aLoadFailureOffersRetry() {
    viewModel.uiState.value =
        PlanSessionUiState(isLoading = false, requestError = PlanSessionRequestError.LOAD_FAILED)
    setContent()

    composeTestRule.onNodeWithText("Couldn't load the session.").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_save).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.plan_session_retry).performClick()

    assertEquals(listOf("retryLoad"), viewModel.calls)
  }

  // ==========================================
  // DIALOGS
  // ==========================================

  @Test
  fun confirmingTheCancelDialogCancelsTheSession() {
    viewModel.uiState.value =
        filled.copy(
            hasExistingSession = true,
            openDialog = PlanSessionDialog.CANCEL_CONFIRMATION,
        )
    setContent()

    composeTestRule.onNodeWithText("Cancel this session?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_confirm_cancel).performClick()

    assertEquals(listOf("cancelSession"), viewModel.calls)
  }

  @Test
  fun keepingTheSessionClosesTheCancelDialog() {
    viewModel.uiState.value =
        filled.copy(
            hasExistingSession = true,
            openDialog = PlanSessionDialog.CANCEL_CONFIRMATION,
        )
    setContent()

    composeTestRule.onNodeWithText("Keep it").performClick()

    assertEquals(listOf("closeDialog"), viewModel.calls)
  }

  @Test
  fun theDatePickerConfirmsTheShownDay() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.DATE)
    setContent()

    composeTestRule.onNodeWithText("OK").performClick()

    assertEquals(listOf("date(2026-12-05)"), viewModel.calls)
  }

  @Test
  fun theTimePickerConfirmsTheShownTime() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.TIME)
    setContent()

    composeTestRule.onNodeWithText("OK").performClick()

    assertEquals(listOf("time(20:00)"), viewModel.calls)
  }

  @Test
  fun dismissingAPickerClosesIt() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.DATE)
    setContent()

    composeTestRule.onNodeWithText("Cancel").performClick()

    assertEquals(listOf("closeDialog"), viewModel.calls)
  }

  // ==========================================
  // ROTATION
  // ==========================================

  @Test
  fun recreationShowsTheViewModelStateAgain() {
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent { Screen() }

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_place).assertTextContains("Lausanne gare")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_seats).assertTextContains("3")
  }

  private fun setContent() = composeTestRule.setContent { Screen() }

  @Composable
  private fun Screen() {
    SampleAppTheme(darkTheme = false) {
      PlanSessionScreen(
          viewModel = viewModel,
          onBack = { backs++ },
          onDone = { dones++ },
          onTabSelected = { tabs += it },
      )
    }
  }

  /**
   * Records each action as text, so a test asserts what the screen forwarded and in which order.
   * Like the real ViewModel, it applies text edits to [uiState], so a text field keeps what was
   * typed.
   */
  private class FakePlanSessionVM(state: PlanSessionUiState) : PlanSessionVM {
    override val uiState = MutableStateFlow(state)
    override val isOnline = MutableStateFlow(true)
    val calls = mutableListOf<String>()

    override fun retryLoad() {
      calls += "retryLoad"
    }

    override fun onDateChange(date: LocalDate) {
      calls += "date($date)"
    }

    override fun onTimeChange(time: LocalTime) {
      calls += "time($time)"
    }

    override fun onPlaceNameChange(text: String) {
      calls += "place($text)"
      uiState.value = uiState.value.copy(placeName = text)
    }

    override fun onGameSystemChange(text: String) {
      calls += "gameSystem($text)"
      uiState.value = uiState.value.copy(gameSystem = text)
    }

    override fun onFreeSeatsChange(text: String) {
      calls += "seats($text)"
      uiState.value = uiState.value.copy(freeSeats = text.toIntOrNull())
    }

    override fun onShowOnMapChange(show: Boolean) {
      calls += "showOnMap($show)"
    }

    override fun openDialog(dialog: PlanSessionDialog) {
      calls += "openDialog($dialog)"
    }

    override fun closeDialog() {
      calls += "closeDialog"
    }

    override fun save() {
      calls += "save"
    }

    override fun cancelSession() {
      calls += "cancelSession"
    }
  }
}
