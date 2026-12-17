// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.TestScreenLifecycleOwner
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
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
import org.robolectric.Shadows.shadowOf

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
    composeTestRule.onNodeWithTag(C.Tag.plan_session_seats).assertTextContains("3")
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_cancel).assertCountEquals(0)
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
    composeTestRule.onNodeWithTag(C.Tag.plan_session_seats).performTextReplacement("4")
    composeTestRule.onNodeWithTag(C.Tag.plan_session_show_on_map).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_date).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_time).performClick()

    assertEquals(
        listOf(
            "place(Bern)",
            "seats(4)",
            "showOnMap(true)",
            "openDialog(DATE)",
            "openDialog(TIME)",
        ),
        viewModel.calls,
    )
  }

  @Test
  fun thePlaceFieldAsksTheKeyboardToCapitalizeSentences() {
    setContent()

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(C.Tag.plan_session_place),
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
                    PlanSessionFieldError.SEATS_MISSING,
                ),
        )
    setContent()

    composeTestRule.onNodeWithText("Choose a date.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose a time.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter a place.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter the number of free seats.").assertIsDisplayed()
  }

  @Test
  fun anUnavailableAddressSearchPointsToTheMapPicker() {
    viewModel.uiState.value =
        filled.copy(fieldErrors = setOf(PlanSessionFieldError.PLACE_SEARCH_UNAVAILABLE))
    setContent()

    composeTestRule
        .onNodeWithText("Address search isn't available on this phone. Use Pick on map.")
        .assertIsDisplayed()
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
  fun offlineDisablesSaveCancelAndPickOnMapAndSaysWhy() {
    viewModel.uiState.value = filled.copy(hasExistingSession = true)
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_cancel).assertIsNotEnabled()
    // The map shows no tiles offline, so no point can be chosen on it.
    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).assertIsNotEnabled()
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
  fun backAndTheTopBarAskTheViewModelToLeave() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(listOf("requestLeave(null)", "requestLeave(null)"), viewModel.calls)
    assertEquals(0, backs)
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
  fun theBottomBarSelectsCampaignsAndAsksToLeaveForATab() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    composeTestRule.onNodeWithText("Map").performClick()

    assertEquals(listOf("requestLeave(Map)"), viewModel.calls)
    assertEquals(emptyList<String>(), tabs)
  }

  @Test
  fun leavingForATabOpensIt() {
    setContent()

    viewModel.uiState.value = filled.copy(isDiscarded = true, leaveTab = "Map")
    composeTestRule.waitForIdle()

    assertEquals(listOf("Map"), tabs)
    assertEquals(0, backs)
  }

  @Test
  fun leavingWaitsUntilTheScreenIsResumed() {
    // While the transition that opens the screen runs, it is started but not resumed yet.
    val owner = TestScreenLifecycleOwner().apply { moveTo(Lifecycle.State.STARTED) }
    composeTestRule.setContent { Screen(lifecycleOwner = owner) }

    viewModel.uiState.value = filled.copy(isDiscarded = true)
    composeTestRule.runOnIdle { assertEquals(0, backs) }
    composeTestRule.runOnIdle { owner.moveTo(Lifecycle.State.RESUMED) }

    composeTestRule.runOnIdle { assertEquals(1, backs) }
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
  fun theDiscardDialogDiscardsOrKeepsEditing() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.DISCARD_CHANGES)
    setContent()

    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.plan_session_discard_body))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_discard_confirm).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_discard_cancel).performClick()

    assertEquals(listOf("discard", "closeDialog"), viewModel.calls)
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
  // PLACE PICKED ON THE MAP
  // ==========================================

  @Test
  fun pickOnMapSaysWhetherTheLocationIsAllowed() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).assertTextContains("Pick on map")
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_place_picked).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).performClick()
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).performClick()

    assertEquals(
        listOf("openLocationPicker(false)", "openLocationPicker(true)"),
        viewModel.calls,
    )
  }

  @Test
  fun aPickedPlaceIsShownAndCanBeChanged() {
    viewModel.uiState.value = filled.copy(pickedLocation = PICKED)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_place_picked).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_pick_on_map)
        .assertTextContains("Change on map")
  }

  @Test
  fun pickOnMapNeedsAPlaceNameFirst() {
    viewModel.uiState.value = filled.copy(placeName = "")
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).assertIsNotEnabled()
    composeTestRule.onNodeWithText("Type the place's name first.").assertIsDisplayed()
  }

  @Test
  fun pickOnMapIsDisabledWhileSaving() {
    viewModel.uiState.value = filled.copy(isSaving = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_pick_on_map).assertIsNotEnabled()
  }

  @Test
  fun thePickerUsesThePlaceUnderItsPin() {
    viewModel.uiState.value =
        filled.copy(openDialog = PlanSessionDialog.LOCATION, pickedLocation = PICKED)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_pin).assertIsDisplayed()
    composeTestRule.onNodeWithText("Move the map to put the pin on the place.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_confirm).performClick()

    assertEquals(listOf("picked(46.53, 6.58)"), viewModel.calls)
  }

  @Test
  fun thePickerMovesToTheDeviceWhenItArrives() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.LOCATION)
    setContent()

    viewModel.uiState.value = viewModel.uiState.value.copy(deviceLocation = DEVICE)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_confirm).performClick()

    assertEquals(listOf("picked(46.2, 6.1)"), viewModel.calls)
  }

  @Test
  fun theDeviceLocationDoesNotMoveThePickerOffAPickedPlace() {
    viewModel.uiState.value =
        filled.copy(
            openDialog = PlanSessionDialog.LOCATION,
            pickedLocation = PICKED,
            deviceLocation = DEVICE,
        )
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_confirm).performClick()

    assertEquals(listOf("picked(46.53, 6.58)"), viewModel.calls)
  }

  @Test
  fun thePickerAlsoOpensInTheDarkTheme() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.LOCATION)
    composeTestRule.setContent { Screen(darkTheme = true) }

    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_pin).assertIsDisplayed()
  }

  @Test
  fun onlyAnUnmovedMapCountsAsTheDefaultView() {
    val start = CameraPosition.fromLatLngZoom(LatLng(46.8, 8.2), 7f)

    assertTrue(start.isOnTheDefaultView())
    // Google's own write-back can differ by a rounding error.
    assertTrue(CameraPosition.fromLatLngZoom(LatLng(46.800001, 8.200001), 7f).isOnTheDefaultView())
    assertFalse(CameraPosition.fromLatLngZoom(LatLng(46.8, 8.2), 9f).isOnTheDefaultView())
    assertFalse(CameraPosition.fromLatLngZoom(LatLng(46.5, 8.2), 7f).isOnTheDefaultView())
    assertFalse(CameraPosition.fromLatLngZoom(LatLng(46.8, 6.6), 7f).isOnTheDefaultView())
  }

  @Test
  fun cancelAndTheBackArrowCloseThePicker() {
    viewModel.uiState.value = filled.copy(openDialog = PlanSessionDialog.LOCATION)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.plan_session_picker_cancel).performClick()
    composeTestRule
        .onNode(
            hasTestTag(C.Tag.shared_back_button) and
                hasAnyAncestor(hasTestTag(C.Tag.plan_session_picker))
        )
        .performClick()

    assertEquals(listOf("closeDialog", "closeDialog"), viewModel.calls)
    assertEquals(0, backs)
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

  private companion object {
    val PICKED = MapLocation(46.53, 6.58)
    val DEVICE = MapLocation(46.2, 6.1)
  }

  private fun setContent() = composeTestRule.setContent { Screen() }

  @Composable
  private fun Screen(
      darkTheme: Boolean = false,
      lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current,
  ) {
    CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
      SampleAppTheme(darkTheme = darkTheme) {
        PlanSessionScreen(
            viewModel = viewModel,
            onBack = { backs++ },
            onDone = { dones++ },
            onTabSelected = { tabs += it },
        )
      }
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

    override fun onFreeSeatsChange(text: String) {
      calls += "seats($text)"
      uiState.value = uiState.value.copy(freeSeats = text.toIntOrNull())
    }

    override fun onShowOnMapChange(show: Boolean) {
      calls += "showOnMap($show)"
    }

    override fun openLocationPicker(canUseDeviceLocation: Boolean) {
      calls += "openLocationPicker($canUseDeviceLocation)"
    }

    override fun onLocationPicked(location: MapLocation) {
      calls += "picked(${location.latitude}, ${location.longitude})"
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

    override fun requestLeave(tab: String?) {
      calls += "requestLeave($tab)"
    }

    override fun discard() {
      calls += "discard"
    }
  }
}
