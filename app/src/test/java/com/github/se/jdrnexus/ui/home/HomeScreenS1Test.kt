// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.authentication.AuthStatus
import com.github.se.jdrnexus.ui.authentication.AuthViewModel
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.LandscapeTestSizes
import com.github.se.jdrnexus.utils.PROFILE_BUTTON_LEFT_EDGE_DISTANCE
import com.github.se.jdrnexus.utils.PendingWritesWorkspaceRepository
import com.github.se.jdrnexus.utils.bounds
import com.github.se.jdrnexus.utils.textLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class HomeScreenS1Test {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun rendersWithCustomTheme() {
    val background = Color(0xFF123456)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = lightColorScheme(background = background)) {
        HomeScreen(createViewModel())
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
  }

  @Test
  fun bottomNavigationDispatchesSelectedTabAction() {
    var campaignsClicked = false
    var filesClicked = false
    var homeClicked = false
    var mapClicked = false
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel = createViewModel(),
            onGroupManagementClick = { campaignsClicked = true },
            onPersonalSpaceClick = { filesClicked = true },
            onHomeClick = { homeClicked = true },
            onMapClick = { mapClicked = true },
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    Assert.assertTrue(campaignsClicked)
    Assert.assertFalse(filesClicked)
    Assert.assertFalse(homeClicked)
    Assert.assertFalse(mapClicked)

    campaignsClicked = false
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    Assert.assertTrue(filesClicked)
    Assert.assertFalse(campaignsClicked)
    Assert.assertFalse(homeClicked)
    Assert.assertFalse(mapClicked)

    filesClicked = false
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    Assert.assertTrue(homeClicked)
    Assert.assertFalse(campaignsClicked)
    Assert.assertFalse(filesClicked)
    Assert.assertFalse(mapClicked)

    homeClicked = false
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()
    Assert.assertTrue(mapClicked)
    Assert.assertFalse(campaignsClicked)
    Assert.assertFalse(filesClicked)
    Assert.assertFalse(homeClicked)
  }

  @Test
  fun logoutButtonInvokesCallbackOnSuccessfulSignOut() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val viewModel =
        AuthViewModel(
            FakeAuthRepository { signOutResult.await() },
            PendingWritesWorkspaceRepository(),
        )
    var loggedOut = false

    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithText("Log out").performClick()
    composeTestRule.waitForIdle()

    signOutResult.complete(AuthResult.Success(Unit))
    composeTestRule.waitUntil(5_000) { loggedOut }
    Assert.assertTrue(loggedOut)
  }

  @Test
  fun logoutCallbackDoesNotRunWhenSignOutFails() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val viewModel =
        AuthViewModel(
            FakeAuthRepository { signOutResult.await() },
            PendingWritesWorkspaceRepository(),
        )
    var loggedOut = false

    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithText("Log out").performClick()
    composeTestRule.waitForIdle()
    Assert.assertFalse(loggedOut)

    signOutResult.complete(AuthResult.Failure(AuthError.UNKNOWN))
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.status is AuthStatus.Error }
    Assert.assertFalse(loggedOut)
  }

  @Test
  fun logoutCannotBeRequestedAgainWhileSignOutIsPending() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    composeTestRule.setContent { SampleAppTheme { HomeScreen(viewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(5_000) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(C.Tag.home_logout).assertIsNotEnabled()
    listOf("home", "campaigns", "files", "map").forEach { tab ->
      composeTestRule.onNodeWithTag(C.Tag.bottomTab(tab)).assertIsNotEnabled()
    }
    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    Assert.assertEquals(1, repository.signOutCalls)

    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  fun logoutWithUnsyncedChangesShowsTheWarningInsteadOfSigningOut() {
    val repository = FakeAuthRepository()
    // Held, so the screen sees the check running, then ending without a sign-out.
    val check = CompletableDeferred<Unit>()
    val workspace = PendingWritesWorkspaceRepository(true).apply { checkGate = check }
    val viewModel = AuthViewModel(repository, workspace)
    var loggedOut = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.home_logout).assertIsNotEnabled()
    check.complete(Unit)

    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog)
          .fetchSemanticsNodes()
          .size == 1
    }
    composeTestRule
        .onNodeWithText("Changes made offline will be lost", substring = true)
        .assertIsDisplayed()
    Assert.assertEquals(0, repository.signOutCalls)
    Assert.assertFalse(loggedOut)
  }

  @Test
  fun cancellingTheUnsyncedWarningStaysSignedInAndEnablesLogoutAgain() {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository(true))
    var loggedOut = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { viewModel.uiState.value.isSignOutWarningShown }

    composeTestRule.onNodeWithTag(C.Tag.sign_out_unsynced_cancel).performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.home_logout).assertIsEnabled()
    Assert.assertEquals(0, repository.signOutCalls)
    Assert.assertFalse(loggedOut)
  }

  @Test
  fun confirmingTheUnsyncedWarningSignsOutAnyway() {
    // Held, so the screen sees the sign-out running before it ends, as with a real server.
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository(true))
    var loggedOut = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { viewModel.uiState.value.isSignOutWarningShown }

    composeTestRule.onNodeWithTag(C.Tag.sign_out_unsynced_confirm).performClick()
    composeTestRule.waitForIdle()
    Assert.assertEquals(1, repository.signOutCalls)
    signOutResult.complete(AuthResult.Success(Unit))

    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { loggedOut }
    composeTestRule.onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog).assertCountEquals(0)
  }

  @Test
  fun confirmingTheUnsyncedWarningLeavesHomeWhenTheSignOutEndsAtOnce() {
    // Ends without suspending, like Firebase's sign-out: the screen never sees Loading.
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository(true))
    var logouts = 0
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { logouts++ }) }
    }
    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { viewModel.uiState.value.isSignOutWarningShown }

    composeTestRule.onNodeWithTag(C.Tag.sign_out_unsynced_confirm).performClick()

    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { logouts == 1 }
    composeTestRule.waitForIdle()
    Assert.assertEquals(1, logouts)
    Assert.assertFalse(viewModel.uiState.value.isSignedOut)
  }

  @Test
  fun logoutWithoutUnsyncedChangesSignsOutWithoutWarning() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository(false))
    var loggedOut = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onLogout = { loggedOut = true }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitForIdle()
    Assert.assertEquals(1, repository.signOutCalls)
    composeTestRule.onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog).assertCountEquals(0)
    signOutResult.complete(AuthResult.Success(Unit))

    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { loggedOut }
  }

  @Test
  fun mapTabInvokesCallback() {
    var clicked = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(createViewModel(), onMapClick = { clicked = true }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

    Assert.assertTrue(clicked)
  }

  @Test
  fun notificationBellIsHiddenWithoutNotificationCallback() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(createViewModel()) } }

    composeTestRule.onAllNodesWithTag(C.Tag.notification_bell).assertCountEquals(0)
  }

  @Test
  fun notificationBellShowsUnreadCountAndOpensNotifications() {
    var notificationClicks = 0
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            createViewModel(),
            unreadNotificationCount = UNREAD_NOTIFICATIONS,
            onNotificationsClick = { notificationClicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.notification_unread_badge, useUnmergedTree = true)
        .onChild()
        .assertTextEquals("2")
    composeTestRule.onNodeWithTag(C.Tag.notification_bell).performClick()

    Assert.assertEquals(1, notificationClicks)
  }

  @Test
  fun notificationBellCannotOpenNotificationsWhileSignOutIsPending() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    var notificationClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onNotificationsClick = { notificationClicks++ }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(C.Tag.notification_bell).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.notification_bell).performClick()

    Assert.assertEquals(0, notificationClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  fun profileButtonIsHiddenWithoutProfileCallback() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(createViewModel()) } }

    composeTestRule.onAllNodesWithTag(C.Tag.open_profile).assertCountEquals(0)
  }

  @Test
  fun profileButtonOpensProfile() {
    var profileClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(createViewModel(), onProfileClick = { profileClicks++ }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.open_profile).assertIsDisplayed().performClick()

    Assert.assertEquals(1, profileClicks)
  }

  @Test
  fun profileButtonShowsTheProfilePicture() {
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(createViewModel(), onProfileClick = {}, profilePictureUrl = PICTURE_URL)
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.open_profile_picture, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun profileButtonCannotOpenProfileWhileSignOutIsPending() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    var profileClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel, onProfileClick = { profileClicks++ }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(C.Tag.open_profile).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()

    Assert.assertEquals(0, profileClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeKeepsTheTopBarItemsAwayFromTheScreenEdges() {
    setHomeInWindow(LANDSCAPE_SIZES.first(), onProfileClick = {}, onNotificationsClick = {})

    LANDSCAPE_SIZES.forEach { size ->
      screenSize = size
      composeTestRule.waitForIdle()

      listOf(C.Tag.open_profile, C.Tag.notification_bell, C.Tag.home_logout).forEach {
        composeTestRule.onNodeWithTag(it).assertIsDisplayed()
      }
      // The profile button's inset on the left, the 16dp landscape inset on the right, each plus
      // the 4dp the top bar already keeps around its items.
      assertEquals(
          "profile is not $PROFILE_BUTTON_LEFT_EDGE_DISTANCE from the left edge at $size",
          PROFILE_BUTTON_LEFT_EDGE_DISTANCE.value,
          bounds(C.Tag.open_profile).left.value,
          0.5f,
      )
      assertEquals(
          "Log out is not 20dp from the right edge at $size",
          20f,
          (size.width - bounds(C.Tag.home_logout).right).value,
          0.5f,
      )
    }
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun portraitAndSplitScreenKeepTheProfileAsInLandscapeAndLogOutFourDpFromTheEdges() {
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        onProfileClick = {},
        onNotificationsClick = {},
    )

    listOf(LandscapeTestSizes.PORTRAIT_PHONE, LandscapeTestSizes.SPLIT_SCREEN).forEach { size ->
      screenSize = size
      composeTestRule.waitForIdle()

      // The profile button keeps its landscape distance; Log out gets no landscape inset.
      assertEquals(
          "profile is not $PROFILE_BUTTON_LEFT_EDGE_DISTANCE from the left edge at $size",
          PROFILE_BUTTON_LEFT_EDGE_DISTANCE.value,
          bounds(C.Tag.open_profile).left.value,
          0.5f,
      )
      assertEquals(
          "Log out is not 4dp from the right edge at $size",
          4f,
          (size.width - bounds(C.Tag.home_logout).right).value,
          0.5f,
      )
    }
  }

  /**
   * Signing out locks the navigation; resizing the window to landscape, with Home staying composed,
   * must not unlock it. A rotation, which rebuilds the screen, is covered by the next test.
   */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun quickToolsStayDisabledAfterTheWindowIsResizedToLandscapeWhileSignOutIsPending() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    var diceClicks = 0
    screenSize = LandscapeTestSizes.PORTRAIT_PHONE
    composeTestRule.setContent {
      SampleAppTheme {
        Box(Modifier.size(screenSize)) { HomeScreen(viewModel, onDiceClick = { diceClicks++ }) }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    TOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    screenSize = LandscapeTestSizes.PHONE
    composeTestRule.waitForIdle()

    TOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    assertEquals(0, diceClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  /**
   * A rotation rebuilds the screen and resets the sign-out flag Home remembers, but the ViewModel
   * survives and stays loading until the sign-out ends, so the buttons stay locked.
   */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun quickToolsStayDisabledWhenTheScreenIsRecreatedWhileSignOutIsPending() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    var diceClicks = 0
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      SampleAppTheme {
        Box(Modifier.size(LandscapeTestSizes.PHONE)) {
          HomeScreen(viewModel, onDiceClick = { diceClicks++ })
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    restorationTester.emulateSavedInstanceStateRestore()

    TOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    assertEquals(0, diceClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  fun displaysTitleToolBarAndSharedBottomBarWithoutThePlaceholder() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(createViewModel()) } }

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.home_tool_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_bottom_bar).assertIsDisplayed()
    composeTestRule.onAllNodesWithText("More features coming soon").assertCountEquals(0)
  }

  @Test
  fun diceAndSoundboardAreLabelledAndInvokeTheirCallbacks() {
    val clicks = mutableListOf<String>()
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel = createViewModel(),
            onDiceClick = { clicks += "dice" },
            onSoundboardClick = { clicks += "soundboard" },
        )
      }
    }

    composeTestRule.onNodeWithText("Dice").assertIsDisplayed()
    composeTestRule.onNodeWithText("Soundboard").assertIsDisplayed()
    TOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).performClick() }

    assertEquals(listOf("dice", "soundboard"), clicks)
  }

  @Test
  fun nullSectionsAreHiddenWithTheirHeaders() {
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(createViewModel(), nearYou = { Slot(NEAR_SLOT) }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.home_section_near_you).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NEAR_SLOT).assertIsDisplayed()
    assertAbsent(C.Tag.home_section_upcoming)
    assertAbsent(C.Tag.home_section_recent)
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun portraitOrdersSectionsAndKeepsToolBarFixedWhileScrolling() {
    setHomeInWindow(LandscapeTestSizes.PORTRAIT_PHONE)

    composeTestRule.onNodeWithTag(C.Tag.home_section_upcoming).assertTextEquals("Upcoming sessions")
    composeTestRule
        .onNodeWithTag(C.Tag.home_section_near_you)
        .assertTextEquals("Adventures near you")
    composeTestRule.onNodeWithTag(C.Tag.home_section_recent).assertTextEquals("Recent groups")
    val toolBar = bounds(C.Tag.home_tool_bar)
    val upcoming = bounds(UPCOMING_SLOT)
    assertTrue("Near you is not below Upcoming", upcoming.bottom <= bounds(NEAR_SLOT).top)
    assertTrue(
        "the header is not above its section",
        bounds(C.Tag.home_section_upcoming).bottom <= upcoming.top,
    )
    assertTrue(
        "the tool bar is not above the bottom bar",
        toolBar.bottom <= bounds(C.Tag.shared_bottom_bar).top,
    )

    composeTestRule.onNodeWithTag(RECENT_SLOT).performScrollTo().assertIsDisplayed()

    assertTrue(
        "Recent groups is not below Near you",
        bounds(NEAR_SLOT).bottom <= bounds(RECENT_SLOT).top,
    )
    assertTrue("the last section is under the tool bar", bounds(RECENT_SLOT).bottom <= toolBar.top)
    assertEquals("the tool bar moved with the scroll", toolBar, bounds(C.Tag.home_tool_bar))
    assertTrue("the first section did not scroll away", bounds(UPCOMING_SLOT).top < upcoming.top)
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeUsesThreeColumnsBetweenTheBars() {
    setHomeInWindow(LandscapeTestSizes.PHONE)

    val upcoming = bounds(UPCOMING_SLOT)
    val near = bounds(NEAR_SLOT)
    val dice = bounds(C.Tag.home_dice_button)
    val soundboard = bounds(C.Tag.home_soundboard_button)
    assertTrue("Upcoming is not left of Near you", upcoming.right <= near.left)
    assertTrue("Near you is not left of the tools", near.right <= dice.left)
    assertTrue("Recent groups is not below Near you", near.bottom <= bounds(RECENT_SLOT).top)
    assertTrue("Recent groups is not in the middle", upcoming.right <= bounds(RECENT_SLOT).left)
    assertTrue("Dice is not above Soundboard", dice.bottom <= soundboard.top)
    assertTrue("the tools are under the top bar", dice.top >= bounds(C.Tag.shared_top_bar).bottom)
    assertTrue(
        "the tools are under the bottom bar",
        soundboard.bottom <= bounds(C.Tag.shared_bottom_bar).top,
    )
  }

  /**
   * Offline, the top bar adds its banner and the content gets shorter; with the largest font on the
   * smallest two-pane phone both tools can still be scrolled to and shown whole, and the middle
   * column scrolls down to its last section.
   */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeToolsStayReachableOnTheSmallestPhoneOfflineAndWithLargeFont() {
    setHomeInWindow(LandscapeTestSizes.SMALL_PHONE, online = false, fontScale = LARGE_FONT_SCALE)

    composeTestRule.onNodeWithTag(C.Tag.offline_banner).assertIsDisplayed()
    val bannerBottom = bounds(C.Tag.offline_banner).bottom
    TOOL_BUTTONS.forEach { tag ->
      composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
      val button = bounds(tag)
      assertTrue("$tag is under the offline banner", button.top >= bannerBottom)
      assertTrue("$tag is cut at the bottom", button.bottom <= bounds(C.Tag.shared_bottom_bar).top)
    }
    composeTestRule.onNodeWithTag(RECENT_SLOT).performScrollTo().assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun splitScreenKeepsThePortraitLayout() {
    setHomeInWindow(LandscapeTestSizes.SPLIT_SCREEN)

    val dice = bounds(C.Tag.home_dice_button)
    val soundboard = bounds(C.Tag.home_soundboard_button)
    assertTrue(
        "Upcoming is not above Near you",
        bounds(UPCOMING_SLOT).bottom <= bounds(NEAR_SLOT).top,
    )
    assertTrue("Dice is not left of Soundboard", dice.right <= soundboard.left)
    assertEquals("the tools are not on one row", dice.top.value, soundboard.top.value, 0.5f)
    assertTrue(
        "the tools are not above the bottom bar",
        soundboard.bottom <= bounds(C.Tag.shared_bottom_bar).top,
    )
  }

  @Test
  fun noGroupReplacesUpcomingAndRecentButKeepsNearAndTools() {
    var campaignsOpened = 0
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        groupLoadState = GroupLoadState.Empty,
        onGroupManagementClick = { campaignsOpened++ },
    )

    composeTestRule.onNodeWithText("You're not in any group yet").assertIsDisplayed()
    assertAbsent(UPCOMING_SLOT)
    assertAbsent(RECENT_SLOT)
    assertAbsent(C.Tag.home_section_upcoming)
    assertAbsent(C.Tag.home_section_recent)
    composeTestRule.onNodeWithTag(NEAR_SLOT).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.home_tool_bar).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.home_no_group_button).performClick()

    assertEquals(1, campaignsOpened)
  }

  @Test
  fun loadingAndSignedOutShowNeitherCardAndKeepTheSections() {
    var loadState by mutableStateOf<GroupLoadState>(GroupLoadState.Loading)
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            createViewModel(),
            groupLoadState = loadState,
            upcomingSessions = { Slot(UPCOMING_SLOT) },
            recentGroups = { Slot(RECENT_SLOT) },
        )
      }
    }

    listOf(GroupLoadState.Loading, GroupLoadState.SignedOut).forEach { state ->
      loadState = state
      composeTestRule.waitForIdle()
      assertAbsent(C.Tag.home_no_group)
      assertAbsent(C.Tag.home_groups_error)
      composeTestRule.onNodeWithTag(UPCOMING_SLOT).assertExists()
      composeTestRule.onNodeWithTag(RECENT_SLOT).assertExists()
    }
    loadState = GroupLoadState.Empty
    composeTestRule.onNodeWithTag(C.Tag.home_no_group).assertExists()
    assertAbsent(UPCOMING_SLOT)
    loadState = GroupLoadState.Success
    composeTestRule.waitForIdle()
    assertAbsent(C.Tag.home_no_group)
    composeTestRule.onNodeWithTag(UPCOMING_SLOT).assertExists()
  }

  @Test
  fun errorShowsOneCardWithRetryInsteadOfUpcomingAndRecent() {
    var retries = 0
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        groupLoadState = GroupLoadState.Error,
        onRetryGroups = { retries++ },
    )

    composeTestRule.onAllNodesWithTag(C.Tag.home_groups_error).assertCountEquals(1)
    composeTestRule.onNodeWithText("Couldn't load your groups").assertIsDisplayed()
    assertAbsent(C.Tag.home_no_group)
    assertAbsent(UPCOMING_SLOT)
    assertAbsent(RECENT_SLOT)
    composeTestRule.onNodeWithTag(NEAR_SLOT).assertExists()

    composeTestRule.onNodeWithTag(C.Tag.home_groups_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun signOutLocksTheNoGroupButtonAndTheTools() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val repository = FakeAuthRepository { signOutResult.await() }
    var campaignsOpened = 0
    var diceClicks = 0
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        groupLoadState = GroupLoadState.Empty,
        onGroupManagementClick = { campaignsOpened++ },
        onDiceClick = { diceClicks++ },
        viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository()),
    )

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }

    composeTestRule.onNodeWithTag(C.Tag.home_no_group_button).assertIsNotEnabled().performClick()
    TOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    assertEquals(0, campaignsOpened)
    assertEquals(0, diceClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  private var screenSize by mutableStateOf(LANDSCAPE_SIZES.first())

  /**
   * Shows Home in a [size] box inside the large test window, so no device orientation is needed.
   * Set [screenSize] afterwards to resize the box while Home stays composed. [online] false shows
   * the offline banner, as the app does without a connection; [fontScale] scales the text like the
   * system font size. The three sections get stub contents of [SLOT_HEIGHT].
   */
  private fun setHomeInWindow(
      size: DpSize,
      onProfileClick: (() -> Unit)? = null,
      onNotificationsClick: (() -> Unit)? = null,
      onDiceClick: () -> Unit = {},
      onSoundboardClick: () -> Unit = {},
      onGroupManagementClick: () -> Unit = {},
      onRetryGroups: () -> Unit = {},
      groupLoadState: GroupLoadState = GroupLoadState.Success,
      viewModel: AuthViewModel = createViewModel(),
      online: Boolean = true,
      fontScale: Float = 1f,
      upcomingSessions: @Composable (Boolean) -> Unit = { Slot(UPCOMING_SLOT) },
  ) {
    screenSize = size
    composeTestRule.setContent {
      val density = LocalDensity.current
      SampleAppTheme {
        CompositionLocalProvider(
            LocalIsOnline provides online,
            LocalDensity provides Density(density.density, fontScale),
        ) {
          Box(Modifier.size(screenSize)) {
            HomeScreen(
                viewModel,
                onProfileClick = onProfileClick,
                onNotificationsClick = onNotificationsClick,
                onDiceClick = onDiceClick,
                onSoundboardClick = onSoundboardClick,
                onGroupManagementClick = onGroupManagementClick,
                groupLoadState = groupLoadState,
                onRetryGroups = onRetryGroups,
                upcomingSessions = upcomingSessions,
                nearYou = { Slot(NEAR_SLOT) },
                recentGroups = { Slot(RECENT_SLOT) },
            )
          }
        }
      }
    }
  }

  @Test
  fun recentGroupsSlotIsToldToDisableItsButtonsWhileSigningOut() {
    val signOutResult = CompletableDeferred<AuthResult<Unit>>()
    val viewModel =
        AuthViewModel(
            FakeAuthRepository { signOutResult.await() },
            PendingWritesWorkspaceRepository(false),
        )
    var slotEnabled: Boolean? = null
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel,
            recentGroups = { enabled ->
              slotEnabled = enabled
              Slot(RECENT_SLOT)
            },
        )
      }
    }
    composeTestRule.waitForIdle()
    assertEquals(true, slotEnabled)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitForIdle()

    assertEquals(false, slotEnabled)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun soundboardLabelFitsOnTheSmallestLandscapePhone() {
    setHomeInWindow(LandscapeTestSizes.SMALL_PHONE)

    val label = composeTestRule.onNodeWithText("Soundboard", useUnmergedTree = true)
    val layout = label.textLayout()
    Assert.assertFalse(
        "Soundboard must fit on one line at ${layout.size.width}px",
        layout.isLineEllipsized(0),
    )
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun upcomingSessionsReceivesTheCurrentLayoutOrientation() {
    var receivedLandscape: Boolean? = null
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        upcomingSessions = { landscape ->
          SideEffect { receivedLandscape = landscape }
          Slot(UPCOMING_SLOT)
        },
    )

    composeTestRule.runOnIdle { assertEquals(false, receivedLandscape) }
    screenSize = LandscapeTestSizes.PHONE
    composeTestRule.runOnIdle { assertEquals(true, receivedLandscape) }
  }

  /** A stand-in for a section's content: a fixed-height box that [tag] identifies. */
  @Composable
  private fun Slot(tag: String) {
    Box(Modifier.fillMaxWidth().height(SLOT_HEIGHT).testTag(tag)) { Text(tag) }
  }

  private fun bounds(tag: String): DpRect = composeTestRule.bounds(tag)

  private fun assertAbsent(tag: String) =
      composeTestRule.onAllNodesWithTag(tag).assertCountEquals(0)

  private fun createViewModel() =
      AuthViewModel(FakeAuthRepository(), PendingWritesWorkspaceRepository())

  private class FakeAuthRepository(
      private val signOutAction: suspend () -> AuthResult<Unit> = { AuthResult.Success(Unit) }
  ) : AuthRepository {
    var signOutCalls = 0

    override val authState: Flow<AuthUser?> = emptyFlow()

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signOut(): AuthResult<Unit> {
      signOutCalls++
      return signOutAction()
    }
  }

  private companion object {
    /** Unread notifications passed to Home, shown on the bell's badge. */
    const val UNREAD_NOTIFICATIONS = 2

    /** Longest wait for the sign-out request to reach the fake repository. */
    const val SIGN_OUT_TIMEOUT_MS = 5_000L

    /** The Dice and Soundboard buttons, in display order. */
    val TOOL_BUTTONS = listOf(C.Tag.home_dice_button, C.Tag.home_soundboard_button)

    /** Tags of the stub section contents the tests pass to Home. */
    const val UPCOMING_SLOT = "test_upcoming_slot"
    const val NEAR_SLOT = "test_near_slot"
    const val RECENT_SLOT = "test_recent_slot"

    /** Height of each stub section, so a portrait column of three is taller than the screen. */
    val SLOT_HEIGHT = 300.dp

    /** Font scale of the largest system text size, for the reachability test. */
    const val LARGE_FONT_SCALE = 2f

    /** Phones in landscape from the largest to the smallest, then a tablet. */
    val LANDSCAPE_SIZES =
        listOf(
            LandscapeTestSizes.PHONE,
            LandscapeTestSizes.SMALL_PHONE,
            LandscapeTestSizes.TABLET,
        )

    const val PICTURE_URL = "https://example.com/alice.png"
  }
}
