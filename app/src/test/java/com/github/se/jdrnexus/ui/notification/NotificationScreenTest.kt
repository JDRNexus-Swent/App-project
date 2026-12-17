// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeNotificationViewModel
import com.github.se.jdrnexus.utils.loadedNotifications
import com.github.se.jdrnexus.utils.testNotification
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val opened = mutableListOf<Notification>()
  private val selectedTabs = mutableListOf<String>()
  private var backClicks = 0

  // ---------- Load states ----------

  @Test
  fun loadingStateShowsSpinnerAndNoList() {
    setScreen(FakeNotificationViewModel(NotificationUiState()))

    composeTestRule.onNodeWithTag(C.Tag.notification_loading).assertIsDisplayed()
    composeTestRule.onNodeWithText("Loading notifications…").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.notification_list).assertCountEquals(0)
  }

  @Test
  fun signedOutStateAsksToSignIn() {
    setScreen(
        FakeNotificationViewModel(NotificationUiState(loadState = NotificationLoadState.SignedOut))
    )

    composeTestRule.onNodeWithTag(C.Tag.notification_signed_out).assertIsDisplayed()
    composeTestRule.onNodeWithText("Sign in to see your notifications.").assertIsDisplayed()
  }

  @Test
  fun emptyStateExplainsWhatWillShowUp() {
    setScreen(
        FakeNotificationViewModel(NotificationUiState(loadState = NotificationLoadState.Empty))
    )

    composeTestRule.onNodeWithTag(C.Tag.notification_empty).assertIsDisplayed()
    composeTestRule.onNodeWithText("No notifications yet").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.notification_list).assertCountEquals(0)
  }

  @Test
  fun errorStateRetryCallsViewModel() {
    val viewModel =
        FakeNotificationViewModel(NotificationUiState(loadState = NotificationLoadState.Error))
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.notification_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Couldn't load your notifications.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.notification_retry).performClick()

    assertEquals(1, viewModel.retryCalls)
  }

  // ---------- List ----------

  @Test
  fun unreadAndReadNotificationsAreMarkedDifferently() {
    setScreen(FakeNotificationViewModel(loadedNotifications(unread, read)))

    composeTestRule.onNodeWithTag(C.Tag.notificationItem(UNREAD_ID)).assert(readState("Unread"))
    composeTestRule.onNodeWithTag(C.Tag.notificationItem(READ_ID)).assert(readState("Read"))
    composeTestRule
        .onNodeWithTag(C.Tag.notificationUnreadDot(UNREAD_ID), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.notificationMarkAsRead(UNREAD_ID), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.notificationUnreadDot(READ_ID), useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(C.Tag.notificationMarkAsRead(READ_ID), useUnmergedTree = true)
        .assertCountEquals(0)
  }

  @Test
  fun storedNotificationShowsItsStoredText() {
    val legacyJoin =
        testNotification(
            UNREAD_ID,
            type = NotificationType.MEMBERSHIP_CHANGE,
            title = "New player",
            message = "Bob joined $GROUP_NAME.",
        )
    setScreen(FakeNotificationViewModel(loadedNotifications(legacyJoin)))

    assertRowShows("New player", "Bob joined $GROUP_NAME.")
  }

  @Test
  fun joinNotificationNamesThePlayerAndTheGroup() {
    setScreen(FakeNotificationViewModel(loadedNotifications(playerJoined(playerName = "Bob"))))

    assertRowShows("New player", "Bob joined $GROUP_NAME.")
  }

  @Test
  fun joinNotificationWithoutAPlayerNameSaysANewPlayerJoined() {
    setScreen(FakeNotificationViewModel(loadedNotifications(playerJoined(playerName = ""))))

    assertRowShows("New player", "A new player joined $GROUP_NAME.")
  }

  @Test
  fun notificationWithoutConfirmedDateShowsJustNow() {
    setScreen(
        FakeNotificationViewModel(
            loadedNotifications(testNotification(UNREAD_ID, createdAt = null))
        )
    )

    composeTestRule.onNodeWithText("Just now", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun selectingUnreadNotificationMarksItReadAndOpensIt() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.notificationItem(UNREAD_ID)).performClick()

    assertEquals(listOf(UNREAD_ID), viewModel.markedAsRead)
    assertEquals(listOf(unread), opened)
  }

  @Test
  fun selectingReadNotificationOpensItWithoutMarkingIt() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.notificationItem(READ_ID)).performClick()

    assertEquals(emptyList<String>(), viewModel.markedAsRead)
    assertEquals(listOf(read), opened)
  }

  @Test
  fun markAsReadLinkMarksWithoutOpening() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    setScreen(viewModel)

    composeTestRule
        .onNodeWithTag(C.Tag.notificationMarkAsRead(UNREAD_ID), useUnmergedTree = true)
        .performClick()

    assertEquals(listOf(UNREAD_ID), viewModel.markedAsRead)
    assertEquals(emptyList<Notification>(), opened)
  }

  @Test
  fun markAsReadLinkHasAFullTouchTarget() {
    setScreen(FakeNotificationViewModel(loadedNotifications(unread)))

    composeTestRule
        .onNodeWithTag(C.Tag.notificationMarkAsRead(UNREAD_ID), useUnmergedTree = true)
        .assertHeightIsAtLeast(MIN_TOUCH_TARGET)
  }

  // ---------- Mark all as read ----------

  @Test
  fun markAllAsksConfirmationBeforeMarking() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all).performClick()

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText("Mark all notifications as read?").assertIsDisplayed()
    assertEquals(0, viewModel.markAllCalls)

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all_confirm).performClick()

    assertEquals(1, viewModel.markAllCalls)
    composeTestRule.onAllNodesWithTag(C.Tag.notification_mark_all_dialog).assertCountEquals(0)
  }

  @Test
  fun cancellingConfirmationDoesNotMarkAll() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all).performClick()
    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all_cancel).performClick()

    assertEquals(0, viewModel.markAllCalls)
    composeTestRule.onAllNodesWithTag(C.Tag.notification_mark_all_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all).assertIsEnabled()
  }

  @Test
  fun markAllConfirmationSurvivesRotation() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread, read))
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { SampleAppTheme { Screen(viewModel) } }

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all).performClick()
    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all_dialog).assertIsDisplayed()
  }

  @Test
  fun markAllIsDisabledWhenEverythingIsRead() {
    setScreen(FakeNotificationViewModel(loadedNotifications(read)))

    composeTestRule.onNodeWithTag(C.Tag.notification_mark_all).assertIsNotEnabled()
  }

  // ---------- Action errors ----------

  @Test
  fun actionFailureShowsReadableMessageThenClearsIt() {
    val viewModel = FakeNotificationViewModel(loadedNotifications(unread))
    setScreen(viewModel)

    viewModel.notificationUiState.update { it.copy(actionFailed = true) }
    waitForSnackbar()

    composeTestRule
        .onNodeWithText("Couldn't update your notifications. Try again.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.notification_snackbar_dismiss).performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { viewModel.clearActionErrorCalls == 1 }
  }

  // ---------- Bars ----------

  @Test
  fun backActionInvokesCallback() {
    setScreen(FakeNotificationViewModel(loadedNotifications(unread)))

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun bottomBarReportsSelectedTab() {
    setScreen(FakeNotificationViewModel(loadedNotifications(unread)))

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

    assertEquals(listOf("Map"), selectedTabs)
  }

  private fun setScreen(viewModel: FakeNotificationViewModel) {
    composeTestRule.setContent { SampleAppTheme { Screen(viewModel) } }
  }

  @Composable
  private fun Screen(viewModel: FakeNotificationViewModel) {
    NotificationScreen(
        viewModel = viewModel,
        onBack = { backClicks++ },
        onOpenNotification = { opened += it },
        onTabSelected = { selectedTabs += it },
    )
  }

  private fun waitForSnackbar() {
    composeTestRule.waitUntil(TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.notification_snackbar)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** A join notification for [GROUP_NAME], stored as names only (no title or message). */
  private fun playerJoined(playerName: String) =
      testNotification(
          UNREAD_ID,
          type = NotificationType.PLAYER_JOINED,
          title = "",
          message = "",
          groupName = GROUP_NAME,
          playerName = playerName,
      )

  /** Checks that the only row shows [title] and [message]. */
  private fun assertRowShows(title: String, message: String) {
    composeTestRule.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText(message, useUnmergedTree = true).assertIsDisplayed()
  }

  private fun readState(state: String) =
      SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)

  private companion object {
    const val UNREAD_ID = "unread"
    const val READ_ID = "read"

    const val GROUP_NAME = "Iron Wake"

    /** Longest wait for the snackbar, which appears and resumes asynchronously. */
    const val TIMEOUT_MS = 5_000L

    /** Smallest touch target Android recommends for anything tappable. */
    val MIN_TOUCH_TARGET = 48.dp

    val unread = testNotification(UNREAD_ID)
    val read = testNotification(READ_ID, isRead = true)
  }
}
