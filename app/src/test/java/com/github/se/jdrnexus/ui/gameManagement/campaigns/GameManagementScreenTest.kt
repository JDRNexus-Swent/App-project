// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.help.HelpUiState
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.PROFILE_BUTTON_LEFT_EDGE_DISTANCE
import com.github.se.jdrnexus.utils.RecordingInvitationVM
import com.github.se.jdrnexus.utils.bounds
import com.github.se.jdrnexus.utils.campGroup
import com.github.se.jdrnexus.utils.campName
import com.github.se.jdrnexus.utils.plannedSession
import com.github.se.jdrnexus.utils.textLayout
import com.github.se.jdrnexus.utils.twelveCampGroups
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class GameManagementScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun playReportsTheGroupAndGameMasterRole() {
    assertPlayReports(gameMasterId = "user-1", expectedRole = GroupRole.GAME_MASTER)
  }

  @Test
  fun playReportsTheGroupAndPlayerRole() {
    assertPlayReports(gameMasterId = "another-user", expectedRole = GroupRole.PLAYER)
  }

  @Test
  fun playSitsBesideEnterWorkspaceAtTwoThirdsOfItsWidth() {
    setContent(uiState = stateFor(CampaignGroup(id = "group", name = "Crown")))

    val play = composeTestRule.onNodeWithTag(C.Tag.play_button).getUnclippedBoundsInRoot()
    val workspace =
        composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).getUnclippedBoundsInRoot()

    assertEquals(play.top, workspace.top)
    assertTrue(play.right < workspace.left)
    assertEquals(2f / 3f, (play.right - play.left) / (workspace.right - workspace.left), 0.01f)
  }

  @Test
  fun gameMasterSeesManageAndInviteActions() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "gm-group",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1", "player-1"),
                )
            )
    )

    composeTestRule.onNodeWithText("Manage group").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.invite_button).assertIsDisplayed().assertIsEnabled()
    composeTestRule.onAllNodesWithText("See group members").assertCountEquals(0)
  }

  @Test
  fun playerSeesTheMembersActionButNoGameMasterActions() {
    var opened = ""
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "player-group",
                    name = "Clockwork Dominion",
                    gameMasterId = "another-user",
                    participantIds = listOf("user-1", "another-user"),
                )
            ),
        onManageGroup = { opened = it },
    )

    composeTestRule.onNodeWithText("Enter workspace").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onAllNodesWithText("Manage group").assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.invite_button).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(C.Tag.group_members_button)
        .performScrollTo()
        .assertTextEquals("See group members")
        .performClick()
    assertEquals("player-group", opened)
  }

  @Test
  fun gameMasterPlansTheNextSessionOfTheirGroup() {
    var opened = ""
    setContent(
        uiState = stateFor(CampaignGroup(id = "gm-group", gameMasterId = "user-1")),
        onPlanSession = { opened = it },
    )

    composeTestRule.onAllNodesWithTag(C.Tag.group_next_session).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_button)
        .performScrollTo()
        .assertTextEquals("Plan session")
        .performClick()
    assertEquals("gm-group", opened)
  }

  @Test
  fun gameMasterEditsThePlannedSessionAndSeesIt() {
    val group = CampaignGroup(id = "gm-group", gameMasterId = "user-1")
    setContent(
        uiState = stateFor(group).copy(nextSessions = mapOf("gm-group" to sessionOf("gm-group")))
    )

    composeTestRule
        .onNodeWithTag(C.Tag.plan_session_button)
        .performScrollTo()
        .assertTextEquals("Edit session")
    composeTestRule
        .onNodeWithTag(C.Tag.group_next_session)
        .assertTextEquals("Next session: $SESSION_WHEN · Le Barbare, Lausanne")
  }

  @Test
  fun playerSeesTheNextSessionButCannotPlanIt() {
    val group =
        CampaignGroup(
            id = "player-group",
            gameMasterId = "another-user",
            participantIds = listOf("user-1", "another-user"),
        )
    setContent(
        uiState =
            stateFor(group).copy(nextSessions = mapOf("player-group" to sessionOf("player-group")))
    )

    composeTestRule
        .onNodeWithTag(C.Tag.group_next_session)
        .performScrollTo()
        .assertTextEquals("Next session: $SESSION_WHEN · Le Barbare, Lausanne")
    composeTestRule.onAllNodesWithTag(C.Tag.plan_session_button).assertCountEquals(0)
  }

  @Test
  @Config(qualifiers = "w320dp-h700dp", fontScale = 1.3f)
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // real font metrics, so text widths are measured
  fun cardButtonsKeepTheirLabelOnOneLine() {
    val group = CampaignGroup(id = "gm-group", gameMasterId = "user-1")
    setContent(
        uiState = stateFor(group).copy(nextSessions = mapOf("gm-group" to sessionOf("gm-group")))
    )
    composeTestRule.onNodeWithTag(C.Tag.plan_session_button).performScrollTo()

    // A small phone with a large font: no button label may wrap or be cut.
    for (label in listOf("Manage group", "Invite", "Edit session")) {
      val layouts = mutableListOf<TextLayoutResult>()
      composeTestRule.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(
          SemanticsActions.GetTextLayoutResult
      ) {
        it(layouts)
      }
      // The first line holds the whole label, and nothing is cut after it.
      assertEquals(label, label.length, layouts.single().getLineEnd(0))
      assertEquals(label, 1, layouts.single().lineCount)
    }
  }

  @Test
  fun eachCardShowsTheSessionOfItsOwnGroup() {
    setContent(
        uiState =
            stateFor(
                    CampaignGroup(id = "with", name = "With", gameMasterId = "user-1"),
                    CampaignGroup(id = "without", name = "Without", gameMasterId = "user-1"),
                )
                .copy(nextSessions = mapOf("with" to sessionOf("with")))
    )

    composeTestRule.onAllNodesWithTag(C.Tag.group_next_session).assertCountEquals(1)
    composeTestRule.onAllNodesWithText("Plan session").assertCountEquals(1)
    composeTestRule.onAllNodesWithText("Edit session").assertCountEquals(1)
  }

  @Test
  fun enterWorkspacePassesSelectedGroupIdToNavigation() {
    var navigatedTo = ""
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "specific-group",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                )
            ),
        onEnterWorkspace = { navigatedTo = it },
    )

    composeTestRule.onNodeWithText("Enter workspace").performClick()

    assertEquals("specific-group", navigatedTo)
  }

  @Test
  fun emptyGroupsShowCreateFirstGroupCallToAction() {
    setContent(uiState = stateFor())

    composeTestRule.onNodeWithText("Your party awaits").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create your first group").assertIsDisplayed()
  }

  @Test
  fun loadingStateShowsProgressInsteadOfEmptyState() {
    setContent(uiState = GameManagementUiState(loadState = GroupLoadState.Loading))

    composeTestRule.onNodeWithText("Loading your groups…").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Your party awaits").assertCountEquals(0)
  }

  @Test
  fun signedOutStateHidesGroupCreation() {
    setContent(uiState = GameManagementUiState(loadState = GroupLoadState.SignedOut))

    composeTestRule.onNodeWithText("Sign in to manage campaigns.").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_management_create_group).assertCountEquals(0)
    composeTestRule.onAllNodesWithText("Create your first group").assertCountEquals(0)
  }

  @Test
  fun loadErrorShowsMessageAndRetryInvokesCallback() {
    var retries = 0
    setContent(
        uiState = GameManagementUiState(loadState = GroupLoadState.Error),
        onRetryLoad = { retries++ },
    )

    composeTestRule.onNodeWithText("Couldn't load groups").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Check your connection, then try again. Your memberships haven't changed.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry loading").performClick()

    assertEquals(1, retries)
  }

  @Test
  fun groupCardShowsOnlyItsMemberCount() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "first",
                    name = "First campaign",
                    description = "Pathfinder 2e",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1", "another-user"),
                )
            )
    )

    composeTestRule.onNodeWithText("2 members").performScrollTo().assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Pathfinder 2e", substring = true).assertCountEquals(0)
  }

  @Test
  fun successfulMultipleGroupsShowPluralMemberCounts() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "first",
                    name = "First campaign",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1"),
                ),
                CampaignGroup(
                    id = "second",
                    name = "Second campaign",
                    gameMasterId = "another-user",
                    participantIds = listOf("user-1", "another-user"),
                ),
            )
    )

    composeTestRule.onNodeWithText("2 groups · Your next chapter, together.").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 member").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Player").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun createDialogShowsValidationForTouchedBlankNameAndDismisses() {
    var dismissals = 0
    setContent(
        uiState = stateFor().copy(isCreateDialogOpen = true),
        onDismissCreateDialog = { dismissals++ },
    )

    val nameField = composeTestRule.onNodeWithTag(C.Tag.game_management_group_name)
    nameField.performTextInput("Campaign")
    composeTestRule.mainClock.advanceTimeBy(100)
    nameField.performTextClearance()
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithText("A group name is required.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithText("Cancel").performClick()

    assertEquals(1, dismissals)
  }

  @Test
  fun createDialogHasAnOptionalDescriptionWithACounter() {
    setContent(uiState = stateFor().copy(isCreateDialogOpen = true, groupName = "Campaign"))

    composeTestRule.onNodeWithText("0/500").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.create_group_description).performTextInput("A city")
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithText("6/500").assertIsDisplayed()
  }

  @Test
  fun createDialogCountsTheCharactersOfTheName() {
    setContent(uiState = stateFor().copy(isCreateDialogOpen = true, groupName = "Campaign"))

    composeTestRule
        .onNodeWithTag(C.Tag.create_group_name_counter, useUnmergedTree = true)
        .assertTextEquals("8/50")
  }

  @Test
  // Native graphics: the default Robolectric text layout does not cut lines with an ellipsis.
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aLongCreatedGroupNameIsCutToTwoLinesInTheMessage() {
    val name = "A very long campaign name ".repeat(20)
    setContent(uiState = stateFor().copy(createState = GroupActionState.Success("g1", name)))

    val layout = composeTestRule.onNodeWithText("$name was created.").textLayout()

    assertEquals(2, layout.lineCount)
    assertTrue(layout.isLineEllipsized(1))
  }

  @Test
  fun theInfoButtonOfACardOpensItsGroupDetails() {
    val shown = mutableListOf<String>()
    setContent(
        uiState = stateFor(CampaignGroup(id = "group", name = "Moonfall", gameMasterId = "gm")),
        onShowGroupDetails = { shown += it },
    )

    composeTestRule.onNodeWithTag(C.Tag.campaignGroupDetails("group")).performClick()

    assertEquals(listOf("group"), shown)
  }

  @Test
  fun theGroupDetailsPopupShowsTheGroupNameAndDescription() {
    setContent(uiState = stateFor(moonfall).copy(detailsGroupId = "group"))

    composeTestRule.onNodeWithTag(C.Tag.game_details_dialog).assertIsDisplayed()
    composeTestRule
        .onNode(hasText("Moonfall") and hasAnyAncestor(hasTestTag(C.Tag.game_details_dialog)))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_details_description)
        .assertTextEquals("A drowned city.")
    composeTestRule.onAllNodesWithTag(C.Tag.game_details_place).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.game_details_member).assertCountEquals(0)
  }

  @Test
  fun closingTheGroupDetailsPopupIsForwarded() {
    var dismissals = 0
    setContent(
        uiState = stateFor(moonfall).copy(detailsGroupId = "group"),
        onDismissGroupDetails = { dismissals++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.game_details_close).performClick()

    assertEquals(1, dismissals)
  }

  private val moonfall =
      CampaignGroup(
          id = "group",
          name = "Moonfall",
          description = "A drowned city.",
          gameMasterId = "gm",
      )

  @Test
  fun createDialogShowsFailureAndAllowsRetry() {
    assertCreateFailureIsShownAndRetryable(CreateGroupError.CREATE_FAILED)
  }

  @Test
  fun createDialogShowsTheSameFailureTextWhenOffline() {
    assertCreateFailureIsShownAndRetryable(CreateGroupError.OFFLINE)
  }

  private fun assertCreateFailureIsShownAndRetryable(error: CreateGroupError) {
    var attempts = 0
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "Keep this name",
                    createState = GroupActionState.Error(error),
                ),
        onCreateGroup = { attempts++ },
    )

    composeTestRule.onNodeWithText("Couldn't create your group.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry creation").performClick()

    assertEquals(1, attempts)
  }

  @Test
  fun createDialogShowsNoFailureTextWhileTheNameIsEmpty() {
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "",
                    createState = GroupActionState.Error(CreateGroupError.NOT_SIGNED_IN),
                )
    )

    composeTestRule
        .onAllNodesWithText("You must be signed in to create a group.")
        .assertCountEquals(0)
    composeTestRule.onAllNodesWithText("Couldn't create your group.").assertCountEquals(0)
  }

  @Test
  fun createDialogTellsSignedOutUserToSignInInsteadOfCheckingConnection() {
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "Keep this name",
                    createState = GroupActionState.Error(CreateGroupError.NOT_SIGNED_IN),
                )
    )

    composeTestRule.onNodeWithText("You must be signed in to create a group.").assertIsDisplayed()
    composeTestRule
        .onAllNodesWithText("Check your connection and try again. Your group name is still here.")
        .assertCountEquals(0)
  }

  @Test
  fun creatingGroupDisablesDialogActions() {
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "In progress",
                    createState = GroupActionState.Loading,
                )
    )

    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithText("Cancel").assertIsNotEnabled()
    composeTestRule.onNodeWithText("Creating your group. Please wait…").assertIsDisplayed()
  }

  @Test
  fun successfulCreationMessageCanBeDismissed() {
    var dismissals = 0
    setContent(
        uiState =
            stateFor()
                .copy(
                    createState =
                        GroupActionState.Success(
                            groupId = "new-campaign",
                            groupName = "New campaign",
                        )
                ),
        onDismissSuccess = { dismissals++ },
    )

    composeTestRule.onNodeWithText("New campaign was created.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()

    assertEquals(1, dismissals)
  }

  @Test
  fun helpButtonIsShownAndReportsTaps() {
    var helpClicks = 0
    setContent(uiState = stateFor(), onHelpClick = { helpClicks++ })

    composeTestRule.onNodeWithTag(C.Tag.help_button).assertIsDisplayed().performClick()

    assertEquals(1, helpClicks)
  }

  @Test
  fun profileButtonIsShownAndReportsTaps() {
    var profileClicks = 0
    setContent(uiState = stateFor(), onProfileClick = { profileClicks++ })

    composeTestRule.onNodeWithTag(C.Tag.open_profile).assertIsDisplayed().performClick()

    assertEquals(1, profileClicks)
  }

  @Test
  fun profileButtonKeepsAGapWithTheScreenEdge() {
    setContent(uiState = stateFor(), onProfileClick = {})

    // The same distance as on Home.
    composeTestRule
        .onNodeWithTag(C.Tag.open_profile)
        .assertLeftPositionInRootIsEqualTo(PROFILE_BUTTON_LEFT_EDGE_DISTANCE)
  }

  @Test
  fun profileButtonShowsTheProfilePicture() {
    setContent(
        uiState = stateFor(),
        onProfileClick = {},
        profilePictureUrl = "https://example.com/alice.png",
    )

    composeTestRule
        .onNodeWithTag(C.Tag.open_profile_picture, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun profileButtonIsHiddenWithoutProfileCallback() {
    setContent(uiState = stateFor())

    composeTestRule.onAllNodesWithTag(C.Tag.open_profile).assertCountEquals(0)
  }

  @Test
  fun notificationBellShowsUnreadCount() {
    setContent(
        uiState = stateFor(),
        unreadNotificationCount = UNREAD_NOTIFICATIONS,
        onNotificationsClick = {},
    )

    composeTestRule
        .onNodeWithTag(C.Tag.notification_unread_badge, useUnmergedTree = true)
        .onChild()
        .assertTextEquals(UNREAD_NOTIFICATIONS.toString())
  }

  @Test
  fun notificationBellIsHiddenWithoutNotificationCallback() {
    setContent(uiState = stateFor())

    composeTestRule.onAllNodesWithTag(C.Tag.notification_bell).assertCountEquals(0)
  }

  @Test
  fun helpSheetIsHiddenWhileShowHelpIsFalse() {
    setContent(uiState = stateFor(), showHelp = false)

    composeTestRule.onAllNodesWithTag(C.Tag.help_sheet).assertCountEquals(0)
  }

  @Test
  fun helpSheetShowsTheCampaignPagesWhileShowHelpIsTrue() {
    setContent(uiState = stateFor(), showHelp = true)

    composeTestRule.onNodeWithTag(C.Tag.help_sheet).assertIsDisplayed()
    // The page title "Campaigns" is also the bottom bar's tab, so the page is found by its text.
    composeTestRule
        .onNodeWithText("This screen gathers your role-playing groups", substring = true)
        .assertIsDisplayed()
    // Every page is composed, so the first page's picture is the one inside page 0.
    composeTestRule
        .onNode(
            hasTestTag(C.Tag.help_illustration) and hasAnyAncestor(hasTestTag(C.Tag.helpPage(0)))
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.help_next).assertIsDisplayed()
  }

  @Test
  fun offlineDisablesCreateJoinAndInviteWithNeedsConnectionUntilReconnect() {
    val isOnline = mutableStateOf(false)
    setContent(
        uiState = stateFor(CampaignGroup(id = "gm-group", name = "Crown", gameMasterId = "user-1")),
        isOnline = isOnline,
    )

    composeTestRule.onNodeWithTag(C.Tag.needs_connection).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.join_group_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.invite_button).assertIsNotEnabled()
    // Content already loaded stays usable offline.
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).assertIsEnabled()

    isOnline.value = true

    composeTestRule.onAllNodesWithTag(C.Tag.needs_connection).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.join_group_button).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.invite_button).assertIsEnabled()
  }

  @Test
  fun offlineDisablesTheFirstGroupButtonOfTheEmptyState() {
    setContent(uiState = stateFor(), isOnline = mutableStateOf(false))

    composeTestRule.onNodeWithText("Create your first group").assertIsNotEnabled()
  }

  @Test
  fun createDialogDisablesCreateWithNeedsConnectionWhileOffline() {
    var attempts = 0
    setContent(
        uiState = stateFor().copy(isCreateDialogOpen = true, groupName = "Keep this name"),
        onCreateGroup = { attempts++ },
        isOnline = mutableStateOf(false),
    )

    composeTestRule.onNodeWithTag(C.Tag.create_group_needs_connection).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_management_create_group_confirm)
        .assertIsNotEnabled()
        .performClick()

    assertEquals(0, attempts)
  }

  private fun assertPlayReports(gameMasterId: String, expectedRole: GroupRole) {
    var played: Pair<String, GroupRole>? = null
    setContent(
        uiState = stateFor(CampaignGroup(id = "group", gameMasterId = gameMasterId)),
        onPlay = { groupId, role -> played = groupId to role },
    )

    composeTestRule.onNodeWithText("Play").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.play_button).performClick()

    assertEquals("group" to expectedRole, played)
  }

  // ==========================================
  // FOCUS ON A GROUP (opened from Home)
  // ==========================================

  /** The name of the card of group number [number]. */
  private fun card(number: Int) = composeTestRule.onNodeWithText(campName(number))

  /** The card is neither shown nor merely composed off the screen. */
  private fun assertNotShown(number: Int) {
    val nodes = composeTestRule.onAllNodesWithText(campName(number))
    val shown = nodes.fetchSemanticsNodes().indices.filter { nodes[it].isDisplayed() }
    assertEquals(emptyList<Int>(), shown)
  }

  private fun focusBorder(number: Int) =
      composeTestRule.onNodeWithTag(C.Tag.groupFocusBorder("g$number"))

  /**
   * Shows the groups with the focus on "g9". The clock is paused, so that frames are counted,
   * unless the test changes the state afterwards: a state written while the clock is paused is not
   * shown.
   */
  private fun setFocusedContent(
      uiState: GameManagementUiState = stateFor(*twelveCampGroups.toTypedArray()),
      isOnline: Boolean = true,
      holder: MutableState<GameManagementUiState> = mutableStateOf(uiState),
      focusGroupId: String? = "g9",
      pauseClock: Boolean = true,
      showHelp: MutableState<Boolean> = mutableStateOf(false),
      initialCheckComplete: MutableState<Boolean> = mutableStateOf(true),
  ) {
    composeTestRule.mainClock.autoAdvance = !pauseClock
    setContent(
        uiState = uiState,
        isOnline = mutableStateOf(isOnline),
        uiStateHolder = holder,
        showHelpState = showHelp,
        initialCheckComplete = initialCheckComplete,
        focusGroupId = focusGroupId,
    )
    if (pauseClock) composeTestRule.mainClock.advanceTimeBy(FRAME_MILLIS)
    else composeTestRule.waitForIdle()
  }

  /** Shows [state] and waits until the screen has settled, on a clock that is not paused. */
  private fun emit(holder: MutableState<GameManagementUiState>, state: GameManagementUiState) {
    composeTestRule.runOnIdle { holder.value = state }
    composeTestRule.waitForIdle()
  }

  /** The card of group 9 is the first one shown and the one above it is not composed. */
  private fun assertJumpedToNine() {
    card(9).assertIsDisplayed()
    assertNotShown(8)
  }

  @Test
  fun focusedGroupIsJumpedIntoViewWithoutAnimation() {
    setFocusedContent()

    // One frame is enough: an animated scroll would still be moving.
    assertJumpedToNine()
  }

  @Test
  fun focusCountsTheOfflineHint() {
    setFocusedContent(isOnline = false)

    assertJumpedToNine()
  }

  @Test
  fun focusCountsTheSuccessBanner() {
    setFocusedContent(
        uiState =
            stateFor(*twelveCampGroups.toTypedArray())
                .copy(createState = GroupActionState.Success("g1", "Group created"))
    )

    assertJumpedToNine()
  }

  @Test
  fun focusWaitsWhileLoadingAndErrorThenJumpsOnSuccess() {
    val holder = mutableStateOf(GameManagementUiState(loadState = GroupLoadState.Loading))
    setFocusedContent(holder = holder, pauseClock = false)
    assertNotShown(9)

    emit(holder, GameManagementUiState(loadState = GroupLoadState.Error))
    assertNotShown(9)

    emit(holder, stateFor(*twelveCampGroups.toTypedArray()))

    assertJumpedToNine()
  }

  @Test
  fun unknownFocusedGroupLeavesTheListAtTheTop() {
    setFocusedContent(focusGroupId = "missing")

    card(1).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.groupFocusBorder("missing")).assertCountEquals(0)
  }

  @Test
  fun focusIsConsumedEvenWhenTheGroupWasNotThere() {
    val withoutNine = stateFor(*(twelveCampGroups - campGroup(9)).toTypedArray())
    val holder = mutableStateOf(withoutNine)
    setFocusedContent(holder = holder, pauseClock = false)
    card(1).assertIsDisplayed()

    emit(holder, stateFor(*twelveCampGroups.toTypedArray()))

    // Group 9 is in the list now, but the focus was already used up.
    card(1).assertIsDisplayed()
    assertNotShown(9)
  }

  @Test
  fun focusIsNotReplayedAfterRecreation() {
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent {
      SampleAppTheme(darkTheme = false) {
        GameManagementScreenContent(
            uiState = stateFor(*twelveCampGroups.toTypedArray()),
            onCreateGroupClick = {},
            onGroupNameChanged = {},
            onCreateGroup = {},
            onDismissCreateDialog = {},
            onRetryLoad = {},
            onDismissSuccess = {},
            onEnterWorkspace = {},
            onPlay = { _, _ -> },
            onManageGroup = {},
            onPlanSession = {},
            invitationVM = RecordingInvitationVM(),
            onTabSelected = {},
            renderDialogsAsWindow = false,
            focusGroupId = "g9",
        )
      }
    }
    composeTestRule.waitForIdle()
    assertJumpedToNine()
    composeTestRule.onNode(hasScrollAction()).performScrollToIndex(0)
    card(1).assertExists().assertIsDisplayed()

    restoration.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    card(1).assertIsDisplayed()
  }

  @Test
  fun highlightStaysTwoSecondsThenDisappears() {
    setFocusedContent()

    focusBorder(9).assertExists()
    composeTestRule.mainClock.advanceTimeBy(1_800)
    focusBorder(9).assertExists()
    composeTestRule.mainClock.advanceTimeBy(400)
    focusBorder(9).assertDoesNotExist()
  }

  @Test
  fun highlightWaitsForTheHelpWhenTheFirstVisitCheckAnswersAfterTheGroupsLoad() {
    val help = mutableStateOf(false)
    val checked = mutableStateOf(false)
    setFocusedContent(showHelp = help, initialCheckComplete = checked)
    assertJumpedToNine()
    focusBorder(9).assertDoesNotExist()

    composeTestRule.runOnIdle {
      checked.value = true
      help.value = true
    }
    composeTestRule.mainClock.advanceTimeBy(FRAME_MILLIS * 2)
    focusBorder(9).assertDoesNotExist()

    composeTestRule.runOnIdle { help.value = false }
    composeTestRule.mainClock.advanceTimeBy(FRAME_MILLIS * 2)
    focusBorder(9).assertExists()
  }

  @Test
  fun highlightsOnlyAfterHelpClosesEvenIfHelpStaysOpenLongerThanTheFade() {
    val help = mutableStateOf(true)
    setFocusedContent(showHelp = help)

    composeTestRule.mainClock.advanceTimeBy(2_500)
    focusBorder(9).assertDoesNotExist()

    composeTestRule.runOnIdle { help.value = false }
    composeTestRule.mainClock.advanceTimeBy(FRAME_MILLIS * 2)
    assertJumpedToNine()
    focusBorder(9).assertExists()
  }

  @Test
  fun onlyTheFocusedCardIsBordered() {
    setFocusedContent()

    focusBorder(9).assertExists()
    focusBorder(10).assertDoesNotExist()
  }

  @Test
  // Tall enough for both cards to be composed by the list.
  @Config(qualifiers = "w411dp-h1600dp")
  fun onlyTheCardOfAGroupWithACoverDrawsItOverItsBanner() {
    setCrownWithACoverAndAbyssWithout()

    composeTestRule
        .onNodeWithTag(C.Tag.campaignCover("crown"), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.campaignCover("abyss"), useUnmergedTree = true)
        .assertCountEquals(0)
    // Both default banners stay: under the cover while it loads or fails, alone without one.
    composeTestRule.onNodeWithText(CROWN_DEFAULT_BANNER).assertExists()
    composeTestRule.onNodeWithText(ABYSS_DEFAULT_BANNER).assertExists()
  }

  @Test
  // Tall enough for both cards to be composed by the list.
  @Config(qualifiers = "w411dp-h1600dp")
  fun aBannerWithACoverIsTallerAndFadesIntoTheCard() {
    setCrownWithACoverAndAbyssWithout()

    val covered = composeTestRule.bounds(C.Tag.campaignBanner("crown"))
    val plain = composeTestRule.bounds(C.Tag.campaignBanner("abyss"))
    assertEquals(150.dp, covered.bottom - covered.top)
    assertEquals(82.dp, plain.bottom - plain.top)
    // A thin band at the bottom of the cover fades into the card; a banner without one has none.
    val fade = composeTestRule.bounds(C.Tag.campaignCoverFade("crown"))
    assertEquals(covered.bottom, fade.bottom)
    assertEquals(25.dp, fade.bottom - fade.top)
    composeTestRule
        .onAllNodesWithTag(C.Tag.campaignCoverFade("abyss"), useUnmergedTree = true)
        .assertCountEquals(0)
  }

  /** Shows two cards: the group "crown" (Crown) with a cover, and "abyss" (Abyss) without one. */
  private fun setCrownWithACoverAndAbyssWithout() {
    val crown = CampaignGroup(id = "crown", name = "Crown", gameMasterId = "user-1")
    val abyss = CampaignGroup(id = "abyss", name = "Abyss", gameMasterId = "user-2")
    setContent(
        uiState =
            stateFor(crown, abyss).copy(coverUrls = mapOf("crown" to "https://storage.test/c"))
    )
  }

  private fun setContent(
      uiState: GameManagementUiState,
      onEnterWorkspace: (String) -> Unit = {},
      onPlay: (String, GroupRole) -> Unit = { _, _ -> },
      onManageGroup: (String) -> Unit = {},
      onPlanSession: (String) -> Unit = {},
      onCreateGroup: () -> Unit = {},
      onDismissCreateDialog: () -> Unit = {},
      onRetryLoad: () -> Unit = {},
      onDismissSuccess: () -> Unit = {},
      showHelp: Boolean = false,
      showHelpState: MutableState<Boolean> = mutableStateOf(showHelp),
      initialCheckComplete: MutableState<Boolean> = mutableStateOf(true),
      onHelpClick: () -> Unit = {},
      isOnline: MutableState<Boolean> = mutableStateOf(true),
      onProfileClick: (() -> Unit)? = null,
      profilePictureUrl: String = "",
      unreadNotificationCount: Int = 0,
      onNotificationsClick: (() -> Unit)? = null,
      onShowGroupDetails: (String) -> Unit = {},
      onDismissGroupDetails: () -> Unit = {},
      focusGroupId: String? = null,
      // The state the screen shows; a test changes its value to emit a new state.
      uiStateHolder: MutableState<GameManagementUiState> = mutableStateOf(uiState),
  ) {
    if (uiState.isCreateDialogOpen) {
      composeTestRule.mainClock.autoAdvance = false
    }
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        val currentUiState = uiStateHolder
        GameManagementScreenContent(
            uiState = currentUiState.value,
            onCreateGroupClick = {},
            onGroupNameChanged = { name ->
              currentUiState.value = currentUiState.value.copy(groupName = name)
            },
            onGroupDescriptionChanged = { text ->
              currentUiState.value = currentUiState.value.copy(groupDescription = text)
            },
            onShowGroupDetails = onShowGroupDetails,
            onDismissGroupDetails = onDismissGroupDetails,
            onCreateGroup = onCreateGroup,
            onDismissCreateDialog = onDismissCreateDialog,
            onRetryLoad = onRetryLoad,
            onDismissSuccess = onDismissSuccess,
            onEnterWorkspace = onEnterWorkspace,
            onPlay = onPlay,
            onManageGroup = onManageGroup,
            onPlanSession = onPlanSession,
            invitationVM = RecordingInvitationVM(),
            onTabSelected = {},
            isOnline = isOnline.value,
            showHelp = showHelpState.value,
            allowFocusHighlight =
                allowsFocusHighlight(
                    HelpUiState(
                        showHelp = showHelpState.value,
                        initialCheckComplete = initialCheckComplete.value,
                    )
                ),
            onHelpClick = onHelpClick,
            onProfileClick = onProfileClick,
            profilePictureUrl = profilePictureUrl,
            unreadNotificationCount = unreadNotificationCount,
            onNotificationsClick = onNotificationsClick,
            renderDialogsAsWindow = false,
            focusGroupId = focusGroupId,
        )
      }
    }
  }

  /** A session of [groupId] at [SESSION_DATE_TIME], which [SESSION_WHEN] writes. */
  private fun sessionOf(groupId: String) =
      plannedSession(groupId, SESSION_DATE_TIME, placeName = "Le Barbare, Lausanne")

  private fun stateFor(vararg groups: CampaignGroup) =
      GameManagementUiState(
          groups =
              groups.map { group ->
                UserGroup(
                    group = group,
                    role =
                        if (group.gameMasterId == "user-1") {
                          GroupRole.GAME_MASTER
                        } else {
                          GroupRole.PLAYER
                        },
                )
              },
          loadState = if (groups.isEmpty()) GroupLoadState.Empty else GroupLoadState.Success,
      )

  private companion object {
    /** Unread notifications passed to the screen, shown on the bell's badge. */
    const val UNREAD_NOTIFICATIONS = 2

    /** One frame of the paused test clock, in milliseconds. */
    const val FRAME_MILLIS = 100L

    /** Text of the default banner of the group Crown's card: its initial between two stars. */
    const val CROWN_DEFAULT_BANNER = "✦     C     ✦"

    /** Text of the default banner of the group Abyss's card. */
    const val ABYSS_DEFAULT_BANNER = "✦     A     ✦"

    val SESSION_DATE_TIME: LocalDateTime = LocalDateTime.of(2026, 12, 5, 20, 0)

    /** How the card writes [SESSION_DATE_TIME]: the localized date and time. */
    val SESSION_WHEN: String =
        SESSION_DATE_TIME.format(
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        )
  }
}
