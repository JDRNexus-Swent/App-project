// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import android.Manifest
import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.group.MapJoinError
import com.github.se.jdrnexus.model.help.HelpSeenRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.help.HelpViewModel
import com.github.se.jdrnexus.ui.theme.LightColorScheme
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class MapScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Application>()

  /** The Map opens its help by itself on the first visit; the tests given this start past it. */
  private val seenHelpViewModel =
      HelpViewModel(MAP_HELP_TOPIC, RecordingHelpSeenRepository(MAP_HELP_TOPIC))

  // ============ Search and filters ============

  @Test
  fun citySearchAndFiltersAreForwardedToViewModel() {
    val mapVM = FakeMapVM()
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.map_city_search_field).performTextInput("Lausanne")
    composeTestRule.onNodeWithTag(C.Tag.map_city_search_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.map_filters_toggle).performClick()
    composeTestRule.onNodeWithTag(C.Tag.map_available_seats_filter).performClick()

    assertEquals("Lausanne", mapVM.searchedCity)
    assertEquals(true, mapVM.uiState.value.filters.onlyGamesWithAvailableSeats)
  }

  @Test
  fun offlineBannerShowsAboveTheMapOnlyWhileOffline() {
    var isOnline by mutableStateOf(false)
    val mapVM = FakeMapVM()
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) {
          MapScreen(mapVM, seenHelpViewModel)
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_city_search_field).assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline = true }
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun filterPanelFollowsViewModelState() {
    val mapVM = FakeMapVM(MapUiState(filtersExpanded = true))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    composeTestRule.onNodeWithTag(C.Tag.map_available_seats_filter).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.map_filters_toggle).performClick()

    assertEquals(false, mapVM.uiState.value.filtersExpanded)
    composeTestRule.onAllNodesWithTag(C.Tag.map_available_seats_filter).assertCountEquals(0)
  }

  @Test
  fun keyboardSearchKeySearchesTheTypedCity() {
    val mapVM = FakeMapVM()
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    val cityField = composeTestRule.onNodeWithTag(C.Tag.map_city_search_field)

    cityField.performTextInput("Lausanne")
    cityField.performImeAction()

    assertEquals("Lausanne", mapVM.searchedCity)
  }

  @Test
  fun citySearchAsksTheKeyboardToCapitalizeSentences() {
    composeTestRule.setContent { SampleAppTheme { MapScreen(FakeMapVM(), seenHelpViewModel) } }

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(C.Tag.map_city_search_field),
    )
  }

  @Test
  fun searchingHidesTheKeyboard() {
    var hideCalls = 0
    val keyboard =
        object : SoftwareKeyboardController {
          override fun show() {}

          override fun hide() {
            hideCalls++
          }
        }
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
          MapScreen(FakeMapVM(), seenHelpViewModel)
        }
      }
    }
    val cityField = composeTestRule.onNodeWithTag(C.Tag.map_city_search_field)

    cityField.performTextInput("Lausanne")
    cityField.performImeAction()
    assertEquals(1, hideCalls)

    composeTestRule.onNodeWithTag(C.Tag.map_city_search_button).performClick()
    assertEquals(2, hideCalls)
  }

  @Test
  fun blankSearchIsForwardedSoViewModelCanReportIt() {
    val mapVM = FakeMapVM()
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.map_city_search_button).performClick()
    assertEquals("", mapVM.searchedCity)

    mapVM.searchedCity = null
    composeTestRule.onNodeWithTag(C.Tag.map_city_search_field).performImeAction()
    assertEquals("", mapVM.searchedCity)
  }

  // ============ Status and retry ============

  @Test
  fun loadingShowsProgressIndicator() {
    val mapVM = FakeMapVM(MapUiState(loadingOperations = setOf(MapOperation.GAMES)))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule
        .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertIsDisplayed()
  }

  @Test
  fun loadErrorIsDisplayedAndRetryReloadsGames() {
    val mapVM =
        FakeMapVM(
            MapUiState(
                status =
                    MapStatus(
                        MapOperation.GAMES,
                        MapStatusType.ERROR,
                        MapMessage.GAMES_LOAD_FAILED,
                        canRetry = true,
                    ),
            )
        )
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    statusMessage().assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_retry).performClick()

    assertEquals(2, mapVM.loadRequests)
  }

  @Test
  fun everyStatusMessageShowsItsSentence() {
    val sentences =
        mapOf(
            MapMessage.CITY_NAME_REQUIRED to "Enter a city name.",
            MapMessage.CITY_NOT_FOUND to "City not found.",
            MapMessage.NO_GAMES to "No public games near here.",
            MapMessage.NO_GAMES_MATCH_FILTERS to "No games match your filters.",
            MapMessage.PERMISSION_DENIED to "Location permission was denied.",
            MapMessage.CITY_SEARCH_FAILED to
                "Unable to search for this city. Check your connection and try again.",
            MapMessage.CITY_SEARCH_UNAVAILABLE to
                "Address search isn't available on this phone. Move the map to the place instead.",
            MapMessage.GAMES_LOAD_FAILED to
                "Unable to load games. Check your connection and try again.",
            MapMessage.DEVICE_LOCATION_FAILED to "Unable to get your location. Try again.",
            MapMessage.LOCATION_PROVIDERS_DISABLED to
                "Enable device location to find nearby games.",
            MapMessage.LOCATION_UNAVAILABLE to "Device location is unavailable. Try again.",
        )
    // A new MapMessage value must get its sentence checked here too.
    assertEquals(MapMessage.entries.toSet(), sentences.keys)
    val mapVM = FakeMapVM()
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    sentences.forEach { (message, sentence) ->
      mapVM.state.value =
          MapUiState(status = MapStatus(MapOperation.GAMES, MapStatusType.ERROR, message))
      statusMessage().assertTextEquals(sentence)
    }
  }

  @Test
  fun retryAfterCitySearchErrorSearchesCityAgain() {
    val mapVM =
        FakeMapVM(
            MapUiState(cityQuery = "Geneva", status = retryableError(MapOperation.CITY_SEARCH))
        )
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.map_retry).performClick()

    assertEquals("Geneva", mapVM.searchedCity)
    assertEquals(1, mapVM.loadRequests)
  }

  @Test
  fun retryAfterLocationErrorRequestsLocationAgain() {
    // A granted permission makes the request return at once instead of showing a dialog.
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    val mapVM = FakeMapVM(MapUiState(status = retryableError(MapOperation.DEVICE_LOCATION)))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.map_retry).performClick()
    // The granted result is posted to the main thread rather than delivered during the click.
    composeTestRule.waitForIdle()

    assertEquals(listOf(true), mapVM.permissionResults)
    assertEquals(1, mapVM.loadRequests)
  }

  // ============ Selected game ============

  @Test
  fun selectedGameDetailsUseViewModelData() {
    val mapVM =
        FakeMapVM(MapUiState(games = listOf(SUNKEN_CROWN), selectedGameId = SUNKEN_CROWN.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.map_selected_game_title).assertIsDisplayed()
    composeTestRule.onNodeWithText("The Sunken Crown").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_game_master, "Alex"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.resources.getQuantityString(R.plurals.map_seats_open, 2, 2))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_distance_from_you, 3.5))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_view_game_details).performClick()
    assertEquals(listOf(true), mapVM.detailsOpenChanges)
  }

  @Test
  fun aSlowSwipePastAThirdClosesTheGameCard() {
    val mapVM = showSelectedGame()

    // Half the card, slowly: closes by distance, not speed.
    composeTestRule.onNodeWithTag(C.Tag.map_selected_game_card).performTouchInput {
      swipeDown(top, top + height / 2f, durationMillis = 1_000)
    }
    composeTestRule.waitForIdle() // the card slides out before it calls selectGame(null)

    assertEquals(listOf<String?>(null), mapVM.selections)
    composeTestRule.onAllNodesWithTag(C.Tag.map_selected_game_card).assertCountEquals(0)
  }

  @Test
  fun aQuickShortFlingClosesTheGameCard() {
    val mapVM = showSelectedGame()

    // A quarter of the card, fast: closes by speed, not distance.
    composeTestRule.onNodeWithTag(C.Tag.map_selected_game_card).performTouchInput {
      swipeDown(top, top + height / 4f, durationMillis = 40)
    }
    composeTestRule.waitForIdle()

    assertEquals(listOf<String?>(null), mapVM.selections)
  }

  @Test
  fun aShortOrUpwardSwipeKeepsTheGameCard() {
    val mapVM = showSelectedGame()
    val card = composeTestRule.onNodeWithTag(C.Tag.map_selected_game_card)
    val restingTop = card.getUnclippedBoundsInRoot().top

    // Slow and a tenth of the card: neither far enough nor a fling.
    card.performTouchInput { swipeDown(top, top + height / 10f, durationMillis = 1_000) }
    composeTestRule.waitForIdle()
    // Sprang back in place.
    assertEquals(restingTop, card.getUnclippedBoundsInRoot().top)
    card.performTouchInput { swipeUp() }

    assertEquals(emptyList<String?>(), mapVM.selections)
    card.assertIsDisplayed()
  }

  @Test
  fun theCloseAccessibilityActionClosesTheGameCard() {
    val mapVM = showSelectedGame()

    // Found by its description, which is what makes TalkBack focus the handle.
    composeTestRule
        .onNodeWithContentDescription(context.getString(R.string.map_close_game_card))
        .performSemanticsAction(SemanticsActions.Dismiss)

    assertEquals(listOf<String?>(null), mapVM.selections)
  }

  /** Shows the Map with [SUNKEN_CROWN] selected, so its card is on screen. */
  private fun showSelectedGame(): FakeMapVM {
    val mapVM =
        FakeMapVM(MapUiState(games = listOf(SUNKEN_CROWN), selectedGameId = SUNKEN_CROWN.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    return mapVM
  }

  @Test
  fun viewGameDetailsOpensThePopupOfTheSelectedGame() {
    val mapVM =
        openDetailsFor(SUNKEN_CROWN.copy(description = "A drowned city.", placeName = "EPFL"))

    composeTestRule.onNodeWithTag(C.Tag.game_details_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_details_place)
        .assertTextEquals("EPFL · " + context.getString(R.string.map_distance_from_you, 3.5))
    composeTestRule
        .onNodeWithTag(C.Tag.game_details_description)
        .assertTextEquals("A drowned city.")
    composeTestRule.onAllNodesWithTag(C.Tag.game_details_member).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.game_details_close).performClick()

    assertEquals(listOf(false), mapVM.detailsOpenChanges)
  }

  @Test
  fun theDetailsOfAnOwnSessionSayTheUserIsAMember() {
    openDetailsFor(SUNKEN_CROWN.copy(isOwnGroup = true))

    composeTestRule.onNodeWithTag(C.Tag.game_details_member).assertIsDisplayed()
  }

  // ============ Joining from the details ============

  // The details popup of [game] open, with [join] as the join state.
  private fun setDetailsContent(
      game: MapGameUiModel = SUNKEN_CROWN,
      join: MapJoinUiState = MapJoinUiState(),
      online: Boolean = true,
  ): FakeMapVM {
    val mapVM =
        FakeMapVM(
            MapUiState(
                games = listOf(game),
                selectedGameId = game.id,
                isDetailsOpen = true,
                join = join,
            )
        )
    mapVM.isOnline.value = online
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    return mapVM
  }

  @Test
  fun anotherGroupsDetailsShowTheJoinButtonWhichJoins() {
    val mapVM = setDetailsContent()

    composeTestRule.onNodeWithText("Is this your kind of adventure?").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.map_join_button)
        .assertTextEquals("Join group")
        .assertIsEnabled()
        .performClick()

    assertEquals(1, mapVM.joinRequests)
  }

  @Test
  fun anOwnGroupsDetailsHaveNoJoinButton() {
    setDetailsContent(game = SUNKEN_CROWN.copy(isOwnGroup = true))

    composeTestRule.onAllNodesWithTag(C.Tag.map_join_button).assertCountEquals(0)
    composeTestRule.onAllNodesWithText("Is this your kind of adventure?").assertCountEquals(0)
  }

  @Test
  fun aGameWithoutSeatsHasADisabledNoSeatsLeftButton() {
    setDetailsContent(game = SUNKEN_CROWN.copy(availableSeats = 0))

    composeTestRule
        .onNodeWithTag(C.Tag.map_join_button)
        .assertTextEquals("No seats left")
        .assertIsNotEnabled()
  }

  @Test
  fun anUnavailableGameHasADisabledJoinButton() {
    setDetailsContent(join = MapJoinUiState(unavailableGameIds = setOf(SUNKEN_CROWN.id)))

    composeTestRule.onNodeWithTag(C.Tag.map_join_button).assertIsNotEnabled()
  }

  @Test
  fun offlineTheJoinButtonIsDisabledWithTheConnectionHint() {
    setDetailsContent(online = false)

    composeTestRule.onNodeWithTag(C.Tag.map_join_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.map_join_needs_connection).assertIsDisplayed()
  }

  @Test
  fun whileJoiningTheJoinButtonIsDisabled() {
    setDetailsContent(join = MapJoinUiState(isJoining = true))

    composeTestRule.onNodeWithTag(C.Tag.map_join_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.map_join_progress).assertIsDisplayed()
  }

  @Test
  fun whileJoiningTheCloseButtonIsDisabled() {
    setDetailsContent(join = MapJoinUiState(isJoining = true))

    composeTestRule.onNodeWithTag(C.Tag.game_details_close).assertIsNotEnabled()
  }

  @Test
  fun eachJoinErrorShowsItsMessage() {
    val mapVM = setDetailsContent()

    val expected =
        mapOf(
            MapJoinError.FULL to "This game just filled up.",
            MapJoinError.UNAVAILABLE to "This session is no longer available.",
            MapJoinError.NETWORK to "Couldn't join. Try again.",
            MapJoinError.NOT_SIGNED_IN to "Couldn't join. Try again.",
        )
    expected.forEach { (error, text) ->
      mapVM.update { it.copy(join = MapJoinUiState(error = error)) }
      composeTestRule.onNodeWithTag(C.Tag.map_join_error).assertTextEquals(text)
    }
  }

  @Test
  fun theGroupJoinedPopupNamesTheGroupAndGameMaster() {
    showGroupJoinedPopup()

    composeTestRule.onNodeWithTag(C.Tag.group_joined_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText("Your next chapter awaits.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.group_joined_message)
        .assertTextEquals(
            "You've joined The Sunken Crown. Find the group in Campaigns and get ready for " +
                "your session with GM Alex."
        )
  }

  @Test
  fun aGameMasterWithoutANameIsCalledGameMasterOnTheCardAndInTheJoinedPopup() {
    val nameless = SUNKEN_CROWN.copy(gameMasterName = "")
    val mapVM = FakeMapVM(MapUiState(games = listOf(nameless), selectedGameId = nameless.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule
        .onNodeWithTag(C.Tag.map_selected_game_master)
        .assert(hasAnyDescendant(hasText("GM Game Master")))
    mapVM.update { it.copy(join = MapJoinUiState(joinedGame = nameless)) }
    composeTestRule
        .onNodeWithTag(C.Tag.group_joined_message)
        .assertTextEquals(
            "You've joined The Sunken Crown. Find the group in Campaigns and get ready for " +
                "your session with GM Game Master."
        )
  }

  @Test
  fun backToMapClosesTheGroupJoinedPopup() {
    val mapVM = showGroupJoinedPopup()

    composeTestRule.onNodeWithTag(C.Tag.group_joined_back).performClick()

    assertEquals(1, mapVM.joinedDismissals)
  }

  @Test
  fun theCloseButtonClosesTheGroupJoinedPopup() {
    val mapVM = showGroupJoinedPopup()

    composeTestRule.onNodeWithTag(C.Tag.group_joined_close).performClick()

    assertEquals(1, mapVM.joinedDismissals)
  }

  @Test
  fun withoutADistanceTheDetailsShowOnlyThePlace() {
    openDetailsFor(SUNKEN_CROWN.copy(placeName = "EPFL", distanceKm = null))

    composeTestRule.onNodeWithTag(C.Tag.game_details_place).assertTextEquals("EPFL")
  }

  @Test
  fun withoutAPlaceTheDetailsShowOnlyTheDistance() {
    openDetailsFor(SUNKEN_CROWN.copy(placeName = "  "))

    composeTestRule
        .onNodeWithTag(C.Tag.game_details_place)
        .assertTextEquals(context.getString(R.string.map_distance_from_you, 3.5))
  }

  @Test
  fun distanceIsMeasuredFromSearchedCity() {
    val mapVM =
        FakeMapVM(
            MapUiState(
                games = listOf(SUNKEN_CROWN),
                selectedGameId = SUNKEN_CROWN.id,
                searchedCity = MapCoordinates(46.2044, 6.1432, label = "Geneva"),
            )
        )
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule
        .onNodeWithText(context.getString(R.string.map_distance_from_place, 3.5, "Geneva"))
        .assertIsDisplayed()
    composeTestRule
        .onAllNodesWithText(context.getString(R.string.map_distance_from_you, 3.5))
        .assertCountEquals(0)
  }

  @Test
  fun distanceFromUnnamedSearchedCityNamesItGenerically() {
    val mapVM =
        FakeMapVM(
            MapUiState(
                games = listOf(SUNKEN_CROWN),
                selectedGameId = SUNKEN_CROWN.id,
                searchedCity = MapCoordinates(46.2044, 6.1432),
            )
        )
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    val searchedCity = context.getString(R.string.map_searched_city)
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_distance_from_place, 3.5, searchedCity))
        .assertIsDisplayed()
  }

  @Test
  fun singleOpenSeatIsWrittenInSingular() {
    val game = SUNKEN_CROWN.copy(availableSeats = 1)
    val mapVM = FakeMapVM(MapUiState(games = listOf(game), selectedGameId = game.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule.onNodeWithText("1 seat open").assertIsDisplayed()
  }

  @Test
  fun aSessionOfTheUsersGroupSaysSo() {
    val own = SUNKEN_CROWN.copy(isOwnGroup = true)
    val mapVM = FakeMapVM(MapUiState(games = listOf(own), selectedGameId = own.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule
        .onNodeWithTag(C.Tag.map_selected_game_own)
        .assertTextEquals(context.getString(R.string.map_your_group))
    composeTestRule
        .onAllNodesWithText(context.getString(R.string.map_nearby_adventure))
        .assertCountEquals(0)
  }

  @Test
  fun aPublicSessionIsANearbyAdventure() {
    val mapVM =
        FakeMapVM(MapUiState(games = listOf(SUNKEN_CROWN), selectedGameId = SUNKEN_CROWN.id))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }

    composeTestRule
        .onNodeWithText(context.getString(R.string.map_nearby_adventure))
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.map_selected_game_own).assertCountEquals(0)
  }

  // ============ Pins ============
  // Robolectric never draws inside the Google map, so the pins are rendered on their own.

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aPinOfTheUsersGroupIsFilledWithTheSecondaryColor() {
    assertEquals(themeColors().secondary.toArgb(), selectedPinFill(isOwnGroup = true))
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aPublicPinIsFilledWithThePrimaryColor() {
    assertEquals(themeColors().primary.toArgb(), selectedPinFill(isOwnGroup = false))
  }

  /** Help records kept in memory, starting with [seen]; [seenTopics] lists every topic marked. */
  private class RecordingHelpSeenRepository(vararg seen: String) : HelpSeenRepository {
    val seenTopics = seen.toMutableList()

    override suspend fun hasSeen(topic: String) = topic in seenTopics

    override suspend fun markSeen(topic: String) {
      seenTopics += topic
    }
  }

  /** Draws the Map with the "Group joined" popup open for The Sunken Crown. */
  private fun showGroupJoinedPopup(): FakeMapVM {
    val mapVM = FakeMapVM(MapUiState(join = MapJoinUiState(joinedGame = SUNKEN_CROWN)))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    return mapVM
  }

  /** Draws the Map with [game] selected and its details popup open. */
  private fun openDetailsFor(game: MapGameUiModel): FakeMapVM {
    val mapVM =
        FakeMapVM(MapUiState(games = listOf(game), selectedGameId = game.id, isDetailsOpen = true))
    composeTestRule.setContent { SampleAppTheme { MapScreen(mapVM, seenHelpViewModel) } }
    return mapVM
  }

  /** The light theme's colors, read outside a composition. */
  private fun themeColors() = LightColorScheme

  /**
   * The color of a selected pin's filled circle: a pixel 15 dp above its center, inside the 40 dp
   * circle and clear of the 22 dp icon.
   */
  private fun selectedPinFill(isOwnGroup: Boolean): Int {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) { GamePin(selected = true, isOwnGroup = isOwnGroup) }
    }
    val tag = if (isOwnGroup) C.Tag.map_own_game_pin else C.Tag.map_game_pin
    val pixels = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
    val offset = (15 * context.resources.displayMetrics.density).toInt()
    return pixels[pixels.width / 2, pixels.height / 2 - offset].toArgb()
  }

  @Test
  fun aPinOfTheUsersGroupIsMarkedAsOwn() {
    composeTestRule.setContent { SampleAppTheme { GamePin(selected = false, isOwnGroup = true) } }

    composeTestRule.onNodeWithTag(C.Tag.map_own_game_pin).assertWidthIsEqualTo(36.dp)
    composeTestRule.onAllNodesWithTag(C.Tag.map_game_pin).assertCountEquals(0)
  }

  @Test
  fun gamePinGrowsWhenSelected() {
    var selected by mutableStateOf(false)
    composeTestRule.setContent { SampleAppTheme { GamePin(selected = selected) } }
    composeTestRule.onNodeWithTag(C.Tag.map_game_pin).assertWidthIsEqualTo(36.dp)

    selected = true

    composeTestRule.onNodeWithTag(C.Tag.map_game_pin).assertWidthIsEqualTo(56.dp)
  }

  @Test
  fun userLocationPinIsLabelledYou() {
    composeTestRule.setContent { SampleAppTheme { UserLocationPin() } }

    composeTestRule.onNodeWithText(context.getString(R.string.map_you)).assertIsDisplayed()
  }

  // ============ Help ============

  @Test
  fun helpButtonOpensTheMapHelp() {
    // Already seen, in a storage read at once: the sheet is closed until "?" is tapped.
    val helpViewModel = HelpViewModel(MAP_HELP_TOPIC, RecordingHelpSeenRepository(MAP_HELP_TOPIC))
    composeTestRule.setContent {
      SampleAppTheme { MapScreen(FakeMapVM(), helpViewModel = helpViewModel) }
    }
    composeTestRule.onAllNodesWithTag(C.Tag.help_sheet).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.help_button).performClick()

    composeTestRule.onNodeWithTag(C.Tag.help_sheet).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_help_pins_body))
        .assertIsDisplayed()
  }

  @Test
  fun firstVisitOpensTheHelpAndGotItClosesIt() {
    val repository = RecordingHelpSeenRepository()
    val helpViewModel = HelpViewModel(MAP_HELP_TOPIC, repository)
    composeTestRule.setContent {
      SampleAppTheme { MapScreen(FakeMapVM(), helpViewModel = helpViewModel) }
    }

    composeTestRule.onNodeWithTag(C.Tag.help_sheet).assertIsDisplayed()
    repeat(mapHelpPages().size - 1) {
      composeTestRule.onNodeWithTag(C.Tag.help_next).performClick()
      composeTestRule.waitForIdle()
    }
    composeTestRule.onNodeWithTag(C.Tag.help_done).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.help_sheet).assertCountEquals(0)
    assertEquals(listOf(MAP_HELP_TOPIC), repository.seenTopics)
  }

  // ============ Navigation ============

  @Test
  fun bottomNavigationForwardsSelectedTab() {
    val mapVM = FakeMapVM()
    var selectedTab: String? = null
    composeTestRule.setContent {
      SampleAppTheme { MapScreen(mapVM, seenHelpViewModel, onTabSelected = { selectedTab = it }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    assertEquals("Files", selectedTab)
  }

  // ============ Test data and fakes ============

  private companion object {
    val SUNKEN_CROWN =
        MapGameUiModel(
            id = "session-1",
            coordinates = MapCoordinates(46.5197, 6.6323),
            title = "The Sunken Crown",
            gameMasterName = "Alex",
            dateTime = LocalDateTime.of(2026, 11, 5, 19, 0),
            availableSeats = 2,
            distanceKm = 3.5,
        )
  }

  private fun retryableError(operation: MapOperation) =
      MapStatus(operation, MapStatusType.ERROR, MapMessage.GAMES_LOAD_FAILED, canRetry = true)

  private fun statusMessage() = composeTestRule.onNodeWithTag(C.Tag.map_status_message)

  private class FakeMapVM(initialState: MapUiState = MapUiState()) : MapVM {
    val state = MutableStateFlow(initialState)
    override val uiState: StateFlow<MapUiState> = state

    var loadRequests = 0
    var searchedCity: String? = null
    val permissionResults = mutableListOf<Boolean>()

    override fun loadNearbyGames() {
      loadRequests++
    }

    override fun onCityQueryChange(query: String) {
      state.value = state.value.copy(cityQuery = query)
    }

    override fun searchCity() {
      searchedCity = state.value.cityQuery
    }

    val selections = mutableListOf<String?>()

    override fun selectGame(gameId: String?) {
      selections += gameId
      state.value = state.value.copy(selectedGameId = gameId)
    }

    override fun onLocationPermissionResult(granted: Boolean) {
      permissionResults += granted
    }

    override fun onFiltersExpandedChange(expanded: Boolean) {
      state.value = state.value.copy(filtersExpanded = expanded)
    }

    override fun onFiltersChange(filters: MapFilters) {
      state.value = state.value.copy(filters = filters)
    }

    val detailsOpenChanges = mutableListOf<Boolean>()

    override fun onDetailsOpenChange(open: Boolean) {
      detailsOpenChanges += open
    }

    override val isOnline = MutableStateFlow(true)

    /** Changes the state the screen shows, as the real ViewModel would. */
    fun update(transform: (MapUiState) -> MapUiState) {
      state.value = transform(state.value)
    }

    var joinRequests = 0
    var joinedDismissals = 0

    override fun joinSelectedGame() {
      joinRequests++
    }

    override fun dismissJoined() {
      joinedDismissals++
    }
  }
}
