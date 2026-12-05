// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.LandscapeTestSizes
import com.github.se.jdrnexus.utils.PendingWritesWorkspaceRepository
import com.github.se.jdrnexus.utils.anythingScrollsVertically
import com.github.se.jdrnexus.utils.bounds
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

@RunWith(AndroidJUnit4::class)
class HomeScreenS1Test {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun rendersWithCustomTheme() {
    val background = Color(0xFF123456)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = lightColorScheme(background = background)) {
        HomeScreen(viewModel = createViewModel())
      }
    }

    composeTestRule.onNodeWithTag(TestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun displaysTitleQuicktoolsAndSharedBottomBar() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(viewModel = createViewModel()) } }

    composeTestRule.onNodeWithTag(TestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TestTags.QUICKTOOLS).assertIsDisplayed()
    composeTestRule.onNodeWithText("More features coming soon").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(com.github.se.jdrnexus.resources.C.Tag.shared_bottom_bar)
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Local Adventures").assertIsNotDisplayed()
    composeTestRule.onNodeWithText("Adventure 1").assertIsNotDisplayed()
  }

  @Test
  fun quickToolButtonsAreSquareAndClickable() {
    var diceClicked = false
    var soundboardClicked = false
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel = createViewModel(),
            onDiceClick = { diceClicked = true },
            onSoundboardClick = { soundboardClicked = true },
        )
      }
    }

    TestTags.BUTTONS.forEachIndexed { index, tag ->
      val button = composeTestRule.onNodeWithTag(tag)
      button.assertIsDisplayed()
      composeTestRule
          .onNodeWithTag(
              listOf(TestTags.DICE_ICON, TestTags.SOUNDBOARD_ICON)[index],
              useUnmergedTree = true,
          )
          .assertIsDisplayed()
      composeTestRule.onNodeWithText("Dice").assertIsNotDisplayed()
      composeTestRule.onNodeWithText("Group Management").assertIsNotDisplayed()
      val bounds = button.fetchSemanticsNode().boundsInRoot
      Assert.assertEquals(bounds.width, bounds.height, 1f)
      button.performClick()
    }
    Assert.assertTrue(diceClicked)
    Assert.assertTrue(soundboardClicked)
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
    val viewModel = AuthViewModel(FakeAuthRepository { signOutResult.await() })
    var loggedOut = false

    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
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
    val viewModel = AuthViewModel(FakeAuthRepository { signOutResult.await() })
    var loggedOut = false

    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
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
    val viewModel = AuthViewModel(repository)
    composeTestRule.setContent { SampleAppTheme { HomeScreen(viewModel = viewModel) } }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(5_000) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).assertIsNotEnabled()
    listOf("home", "campaigns", "files", "map").forEach { tab ->
      composeTestRule.onNodeWithTag(C.Tag.bottomTab(tab)).assertIsNotEnabled()
    }
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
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
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).assertIsNotEnabled()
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
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { viewModel.uiState.value.isSignOutWarningShown }

    composeTestRule.onNodeWithTag(C.Tag.sign_out_unsynced_cancel).performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).assertIsEnabled()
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
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
    }
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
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
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { logouts++ }) }
    }
    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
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
      SampleAppTheme { HomeScreen(viewModel = viewModel, onLogout = { loggedOut = true }) }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitForIdle()
    Assert.assertEquals(1, repository.signOutCalls)
    composeTestRule.onAllNodesWithTag(C.Tag.sign_out_unsynced_dialog).assertCountEquals(0)
    signOutResult.complete(AuthResult.Success(Unit))

    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { loggedOut }
  }

  @Test
  fun personalSpaceButtonInvokesCallback() {
    var clicked = false
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(viewModel = createViewModel(), onPersonalSpaceClick = { clicked = true })
      }
    }

    composeTestRule.onNodeWithTag(TestTags.PSPACEBUTTON).performClick()
    composeTestRule.onNodeWithTag(TestTags.PSPACE_ICON, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Personal Space").assertIsNotDisplayed()

    Assert.assertTrue(clicked)
  }

  @Test
  fun mapTabInvokesCallback() {
    var clicked = false
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel = createViewModel(), onMapClick = { clicked = true }) }
    }

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

    Assert.assertTrue(clicked)
  }

  @Test
  fun notificationBellIsHiddenWithoutNotificationCallback() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(viewModel = createViewModel()) } }

    composeTestRule.onAllNodesWithTag(C.Tag.notification_bell).assertCountEquals(0)
  }

  @Test
  fun notificationBellShowsUnreadCountAndOpensNotifications() {
    var notificationClicks = 0
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel = createViewModel(),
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
    val viewModel = AuthViewModel(repository)
    var notificationClicks = 0
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(viewModel = viewModel, onNotificationsClick = { notificationClicks++ })
      }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(C.Tag.notification_bell).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.notification_bell).performClick()

    Assert.assertEquals(0, notificationClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  fun profileButtonIsHiddenWithoutProfileCallback() {
    composeTestRule.setContent { SampleAppTheme { HomeScreen(viewModel = createViewModel()) } }

    composeTestRule.onAllNodesWithTag(C.Tag.open_profile).assertCountEquals(0)
  }

  @Test
  fun profileButtonOpensProfile() {
    var profileClicks = 0
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(viewModel = createViewModel(), onProfileClick = { profileClicks++ })
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.open_profile).assertIsDisplayed().performClick()

    Assert.assertEquals(1, profileClicks)
  }

  @Test
  fun profileButtonShowsTheProfilePicture() {
    composeTestRule.setContent {
      SampleAppTheme {
        HomeScreen(
            viewModel = createViewModel(),
            onProfileClick = {},
            profilePictureUrl = PICTURE_URL,
        )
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
    val viewModel = AuthViewModel(repository)
    var profileClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { HomeScreen(viewModel = viewModel, onProfileClick = { profileClicks++ }) }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    composeTestRule.onNodeWithTag(C.Tag.open_profile).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()

    Assert.assertEquals(0, profileClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeQuickToolsSitInTheBottomRightCornerAboveTheBottomBar() {
    setHomeInWindow(LANDSCAPE_SIZES.first())

    LANDSCAPE_SIZES.forEach { size ->
      screenSize = size
      composeTestRule.waitForIdle()

      val bottomBar = bounds(C.Tag.shared_bottom_bar)
      val placeholder = placeholderBounds()
      QUICKTOOL_BUTTONS.forEach { tag ->
        val button = bounds(tag)
        assertEquals("$tag is not square at $size", button.width.value, button.height.value, 0.5f)
        assertTrue("$tag is not above the bottom bar at $size", button.bottom <= bottomBar.top)
        assertTrue("$tag is right of the placeholder at $size", button.left >= placeholder.right)
      }
      val last = bounds(QUICKTOOL_BUTTONS.last())
      assertEquals(
          "buttons not at the right edge at $size",
          size.width.value - 16f,
          last.right.value,
          1f,
      )
      assertEquals(
          "buttons not above the bottom bar at $size",
          bottomBar.top.value - 16f,
          last.bottom.value,
          1f,
      )
      assertTrue(
          "the label is not above the buttons at $size",
          bounds(TestTags.QUICKTOOLS).bottom <= last.top,
      )
    }
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeButtonsAreAtMostOneHundredTwentyDpOnATablet() {
    setHomeInWindow(LandscapeTestSizes.TABLET)

    QUICKTOOL_BUTTONS.forEach { assertEquals(120f, bounds(it).width.value, 0.5f) }
  }

  /**
   * In a window this short (30% of the content height is below 48dp) the buttons keep their 48dp
   * minimum, so the Quicktools block no longer fits and scrolls.
   */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeButtonsAreNeverSmallerThanFortyEightDpOnAVeryShortScreenAndTheBlockScrolls() {
    setHomeInWindow(VERY_SHORT_SIZE)

    QUICKTOOL_BUTTONS.forEach { assertEquals(48f, bounds(it).width.value, 0.5f) }
    assertTrue(
        "the Quicktools block does not scroll in a ${VERY_SHORT_SIZE.height} high window",
        composeTestRule.anythingScrollsVertically(),
    )
    composeTestRule.onNodeWithTag(TestTags.QUICKTOOLS).performScrollTo().assertIsDisplayed()
  }

  /** The Quicktools block takes at most half of the width left after the padding and the gap. */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeQuickToolsTakeAtMostHalfOfTheWidthAndLeaveThePlaceholderOnTheLeft() {
    setHomeInWindow(NARROW_LANDSCAPE_SIZE)

    val first = bounds(QUICKTOOL_BUTTONS.first())
    val last = bounds(QUICKTOOL_BUTTONS.last())
    // (700 - 3 * 16) / 2 = 326
    assertTrue(
        "the buttons take ${last.right - first.left} of the 326dp available",
        last.right - first.left <= 326.5.dp,
    )
    assertTrue(
        "the placeholder is not left of the buttons",
        placeholderBounds().right <= first.left,
    )
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeKeepsTheTopBarItemsAwayFromTheScreenEdges() {
    setHomeInWindow(LANDSCAPE_SIZES.first(), onProfileClick = {}, onNotificationsClick = {})

    LANDSCAPE_SIZES.forEach { size ->
      screenSize = size
      composeTestRule.waitForIdle()

      listOf(C.Tag.open_profile, C.Tag.notification_bell, TestTags.LOGOUT).forEach {
        composeTestRule.onNodeWithTag(it).assertIsDisplayed()
      }
      // 16dp inset plus the 4dp the top bar already keeps around its items.
      assertEquals(
          "profile is not 20dp from the left edge at $size",
          20f,
          bounds(C.Tag.open_profile).left.value,
          0.5f,
      )
      assertEquals(
          "Log out is not 20dp from the right edge at $size",
          20f,
          (size.width - bounds(TestTags.LOGOUT).right).value,
          0.5f,
      )
    }
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun portraitAndSplitScreenKeepTheProfileTwelveDpAndLogOutFourDpFromTheEdges() {
    setHomeInWindow(
        LandscapeTestSizes.PORTRAIT_PHONE,
        onProfileClick = {},
        onNotificationsClick = {},
    )

    listOf(LandscapeTestSizes.PORTRAIT_PHONE, LandscapeTestSizes.SPLIT_SCREEN).forEach { size ->
      screenSize = size
      composeTestRule.waitForIdle()

      // The 4dp the top bar keeps around its items, plus PROFILE_BUTTON_EDGE_INSET before the
      // profile button only; no landscape inset.
      assertEquals(
          "profile is not 12dp from the left edge at $size",
          12f,
          bounds(C.Tag.open_profile).left.value,
          0.5f,
      )
      assertEquals(
          "Log out is not 4dp from the right edge at $size",
          4f,
          (size.width - bounds(TestTags.LOGOUT).right).value,
          0.5f,
      )
    }
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeQuickToolSideIsThirtyPercentOfTheContentHeightOnAPhone() {
    setHomeInWindow(LandscapeTestSizes.PHONE)

    val contentHeight = bounds(C.Tag.shared_bottom_bar).top - bounds(C.Tag.shared_top_bar).bottom
    QUICKTOOL_BUTTONS.forEach {
      assertEquals(0.3f * contentHeight.value, bounds(it).width.value, 0.5f)
    }
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapePlaceholderIsCenteredBetweenTheLeftPaddingAndTheButtons() {
    setHomeInWindow(LandscapeTestSizes.PHONE)

    val placeholder = placeholderBounds()
    val contentTop = bounds(C.Tag.shared_top_bar).bottom
    val contentBottom = bounds(C.Tag.shared_bottom_bar).top
    // The placeholder's column runs from the 16dp left padding to 16dp before the first button.
    val columnCenter = (16.dp + (bounds(QUICKTOOL_BUTTONS.first()).left - 16.dp)) / 2
    assertEquals(columnCenter.value, ((placeholder.left + placeholder.right) / 2).value, 1f)
    assertEquals(
        ((contentTop + contentBottom) / 2).value,
        ((placeholder.top + placeholder.bottom) / 2).value,
        1f,
    )
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun landscapeQuickToolButtonsInvokeTheirCallbacks() {
    val clicks = mutableListOf<String>()
    setHomeInWindow(
        LANDSCAPE_SIZES.first(),
        onDiceClick = { clicks += "dice" },
        onSoundboardClick = { clicks += "soundboard" },
        onPersonalSpaceClick = { clicks += "pspace" },
    )

    QUICKTOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).performClick() }

    assertEquals(listOf("dice", "soundboard", "pspace"), clicks)
  }

  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun splitScreenKeepsThePortraitLayout() {
    setHomeInWindow(LandscapeTestSizes.SPLIT_SCREEN)

    val placeholder = placeholderBounds()
    val label = bounds(TestTags.QUICKTOOLS)
    val first = bounds(QUICKTOOL_BUTTONS.first())
    val last = bounds(QUICKTOOL_BUTTONS.last())
    assertTrue("the placeholder is not above the label", placeholder.bottom <= label.top)
    assertEquals(16f, first.left.value, 1f)
    assertTrue(
        "the buttons are not in the left two thirds: $last",
        last.right <= LandscapeTestSizes.SPLIT_SCREEN.width * 2 / 3 + 16.dp,
    )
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
    val viewModel = AuthViewModel(repository)
    var diceClicks = 0
    screenSize = LandscapeTestSizes.PORTRAIT_PHONE
    composeTestRule.setContent {
      SampleAppTheme {
        Box(Modifier.size(screenSize)) {
          HomeScreen(viewModel = viewModel, onDiceClick = { diceClicks++ })
        }
      }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    QUICKTOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    screenSize = LandscapeTestSizes.PHONE
    composeTestRule.waitForIdle()

    QUICKTOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(TestTags.DICEBUTTON).performClick()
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
    val viewModel = AuthViewModel(repository)
    var diceClicks = 0
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      SampleAppTheme {
        Box(Modifier.size(LandscapeTestSizes.PHONE)) {
          HomeScreen(viewModel = viewModel, onDiceClick = { diceClicks++ })
        }
      }
    }

    composeTestRule.onNodeWithTag(TestTags.LOGOUT).performClick()
    composeTestRule.waitUntil(SIGN_OUT_TIMEOUT_MS) { repository.signOutCalls == 1 }
    restorationTester.emulateSavedInstanceStateRestore()

    QUICKTOOL_BUTTONS.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(TestTags.DICEBUTTON).performClick()
    assertEquals(0, diceClicks)
    signOutResult.complete(AuthResult.Success(Unit))
  }

  /**
   * Offline, the top bar adds its banner and the content gets shorter: on the smallest two-pane
   * phone every Quicktools button can still be scrolled to and shown whole.
   */
  @Test
  @Config(qualifiers = LandscapeTestSizes.TABLET_WINDOW)
  fun everyQuickToolStaysReachableOnTheSmallestPhoneWithTheOfflineBanner() {
    setHomeInWindow(LandscapeTestSizes.SMALL_PHONE, online = false)

    composeTestRule.onNodeWithTag(C.Tag.offline_banner).assertIsDisplayed()
    val bannerBottom = bounds(C.Tag.offline_banner).bottom
    QUICKTOOL_BUTTONS.forEach { tag ->
      composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
      val button = bounds(tag)
      assertTrue("$tag is under the offline banner", button.top >= bannerBottom)
      assertTrue(
          "$tag is cut at the bottom",
          button.bottom <= LandscapeTestSizes.SMALL_PHONE.height,
      )
    }
  }

  private var screenSize by mutableStateOf(LANDSCAPE_SIZES.first())

  /**
   * Shows Home in a [size] box inside the large test window, so no device orientation is needed.
   * Set [screenSize] afterwards to resize the box while Home stays composed. [online] false shows
   * the offline banner, as the app does without a connection.
   */
  private fun setHomeInWindow(
      size: DpSize,
      onProfileClick: (() -> Unit)? = null,
      onNotificationsClick: (() -> Unit)? = null,
      onDiceClick: () -> Unit = {},
      onSoundboardClick: () -> Unit = {},
      onPersonalSpaceClick: () -> Unit = {},
      online: Boolean = true,
  ) {
    screenSize = size
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides online) {
          Box(Modifier.size(screenSize)) {
            HomeScreen(
                viewModel = createViewModel(),
                onProfileClick = onProfileClick,
                onNotificationsClick = onNotificationsClick,
                onDiceClick = onDiceClick,
                onSoundboardClick = onSoundboardClick,
                onPersonalSpaceClick = onPersonalSpaceClick,
            )
          }
        }
      }
    }
  }

  private fun bounds(tag: String): DpRect = composeTestRule.bounds(tag)

  private fun placeholderBounds(): DpRect =
      composeTestRule
          .onNodeWithText("More features coming soon", useUnmergedTree = true)
          .getUnclippedBoundsInRoot()

  private fun createViewModel() = AuthViewModel(FakeAuthRepository())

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

    /** The three Quicktools buttons, in display order. */
    val QUICKTOOL_BUTTONS =
        listOf(TestTags.DICEBUTTON, TestTags.SOUNDBOARDBUTTON, TestTags.PSPACEBUTTON)

    /** Phones in landscape from the largest to the smallest, then a tablet. */
    val LANDSCAPE_SIZES =
        listOf(
            LandscapeTestSizes.PHONE,
            LandscapeTestSizes.SMALL_PHONE,
            LandscapeTestSizes.TABLET,
        )

    /** Landscape and tall enough for 120dp buttons, but narrow enough for the half-width cap. */
    val NARROW_LANDSCAPE_SIZE = DpSize(700.dp, 600.dp)

    /** A landscape window so short that 30% of the content height is below 48dp. */
    val VERY_SHORT_SIZE = DpSize(700.dp, 200.dp)
    const val PICTURE_URL = "https://example.com/alice.png"
  }
}
