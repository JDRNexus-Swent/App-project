// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import com.github.se.jdrnexus.utils.textLayout
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Covers the group management screen with a fake ViewModel. */
@RunWith(AndroidJUnit4::class)
class GroupManagementScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val managed =
      GroupManagementUiState(
          groupName = "The Sunken Crown",
          members =
              listOf(
                  GroupMember("gm", "Alice", "https://example.com/gm.png", isGameMaster = true),
                  GroupMember("p1", "Bob", "", isGameMaster = false),
              ),
          isLoading = false,
          canManage = true,
      )
  private val viewModel = FakeGroupManagementVM(managed)
  private var backs = 0
  private var groupDeletedCalls = 0
  private val tabs = mutableListOf<String>()

  @Test
  fun showsTheMembersWithARemoveButtonOnPlayersOnly() {
    setContent()

    composeTestRule.onNodeWithText("The Sunken Crown").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 members").assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onNodeWithText("GameMaster").assertIsDisplayed()
    composeTestRule.onNodeWithText("Player").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupManagementMember("p1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.groupManagementRemove("gm")).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w800dp-h360dp-land")
  fun inLandscapeEveryMemberCanBeReached() {
    val players = (1..5).map { GroupMember("p$it", "Player $it", "", isGameMaster = false) }
    viewModel.uiState.value = managed.copy(members = managed.members.take(1) + players)
    setContent()

    composeTestRule
        .onNode(hasScrollToNodeAction())
        .performScrollToNode(hasTestTag(C.Tag.groupManagementMember("p5")))
    composeTestRule.onNodeWithTag(C.Tag.groupManagementMember("p5")).assertIsDisplayed()
  }

  @Test
  fun aMemberWithoutANameIsShownAsMemberAndTheStartOfTheirId() {
    viewModel.uiState.value =
        managed.copy(
            members = managed.members + GroupMember("x7Kq92Lm", null, "", isGameMaster = false)
        )
    setContent()

    composeTestRule.onNodeWithText("Member x7Kq").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("x7Kq92Lm")).performClick()
    composeTestRule
        .onNodeWithText("Member x7Kq will lose access to the group and its workspace.")
        .assertIsDisplayed()
  }

  @Test
  // Native graphics: the default Robolectric text layout does not cut lines with an ellipsis.
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aLongMemberNameStaysOnOneLineAndALongGroupNameOnTwo() {
    // Sign-up names had no limit, and a member without a profile is shown by that name.
    val memberName = "Aragorn".repeat(40)
    val groupName = "The Sunken Crown of the Drowned Kings ".repeat(10)
    viewModel.uiState.value =
        managed.copy(
            groupName = groupName,
            members = managed.members + GroupMember("long", memberName, "", isGameMaster = false),
        )
    setContent()

    val member = composeTestRule.onNodeWithText(memberName).textLayout()
    val group = composeTestRule.onNodeWithText(groupName).textLayout()

    assertEquals(1, member.lineCount)
    assertTrue(member.isLineEllipsized(0))
    assertEquals(2, group.lineCount)
    assertTrue(group.isLineEllipsized(1))
    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("long")).assertIsDisplayed()
  }

  @Test
  fun theListIsHiddenWhileTheNamesLoad() {
    // The members are known before their names: the list waits for the names.
    viewModel.uiState.value = managed.copy(isLoading = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.groupManagementMember("p1")).assertCountEquals(0)
  }

  @Test
  fun aPlayerWhoLeftWhileTheDialogIsOpenIsNamedWithTheNeutralLabel() {
    viewModel.uiState.value =
        managed.copy(
            members = managed.members + GroupMember("x7Kq92Lm", "Cleo", "", isGameMaster = false)
        )
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("x7Kq92Lm")).performClick()

    viewModel.uiState.value = managed

    composeTestRule
        .onNodeWithText("Member x7Kq will lose access to the group and its workspace.")
        .assertIsDisplayed()
  }

  @Test
  fun everyMemberHasAnAvatarWithOrWithoutAPicture() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.groupManagementAvatar("gm")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupManagementAvatar("p1")).assertIsDisplayed()
    // Only gm has a picture; p1 keeps the default icon alone.
    composeTestRule.onNodeWithTag(C.Tag.groupManagementPicture("gm")).assertExists()
    composeTestRule.onAllNodesWithTag(C.Tag.groupManagementPicture("p1")).assertCountEquals(0)
  }

  @Test
  fun removingAPlayerAsksForConfirmationFirst() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).performClick()
    composeTestRule
        .onNodeWithText("Bob will lose access to the group and its workspace.")
        .assertIsDisplayed()
    assertEquals(emptyList<String>(), viewModel.removed)
    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).performClick()

    assertEquals(listOf("p1"), viewModel.removed)
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_confirm).assertCountEquals(0)
  }

  @Test
  fun cancellingKeepsThePlayer() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_management_cancel).performClick()

    assertEquals(emptyList<String>(), viewModel.removed)
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_confirm).assertCountEquals(0)
  }

  @Test
  fun deletingTheGroupNamesItAndAsksForConfirmation() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).performClick()
    composeTestRule.onNodeWithText("Delete \"The Sunken Crown\"?").assertIsDisplayed()
    assertEquals(0, viewModel.deleteCalls)
    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).performClick()

    assertEquals(1, viewModel.deleteCalls)
  }

  @Test
  fun aPlayerLeavesAfterAConfirmationThatTellsWhatHappensToTheirDocuments() {
    viewModel.uiState.value = managed.copy(canManage = false, canLeave = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_leave).performClick()
    composeTestRule.onNodeWithText("Leave \"The Sunken Crown\"?").assertIsDisplayed()
    composeTestRule.onNodeWithText("personal files", substring = true).assertIsDisplayed()
    assertEquals(0, viewModel.leaveCalls)
    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).performClick()

    assertEquals(1, viewModel.leaveCalls)
  }

  @Test
  fun theGameMasterCannotLeave() {
    setContent()

    composeTestRule.onAllNodesWithTag(C.Tag.group_management_leave).assertCountEquals(0)
  }

  @Test
  fun offlineAPlayerCannotLeaveAndIsToldWhy() {
    viewModel.uiState.value = managed.copy(canManage = false, canLeave = true)
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_leave).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_needs_connection).assertIsDisplayed()
  }

  @Test
  fun leavesOnceThePlayerHasLeftTheGroup() {
    viewModel.uiState.value = managed.copy(canManage = false, canLeave = true)
    setContent()
    assertEquals(0, groupDeletedCalls)

    viewModel.uiState.value = managed.copy(canManage = false, hasLeft = true)
    composeTestRule.waitForIdle()

    assertEquals(1, groupDeletedCalls)
  }

  @Test
  fun anOpenDialogSurvivesARotation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { Screen() }

    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).performClick()
    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).assertIsDisplayed()
  }

  @Test
  fun theGameMasterSeesAManagementTitle() {
    setContent()

    composeTestRule.onNodeWithText("Manage group").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Group members").assertCountEquals(0)
  }

  @Test
  fun aPlayerSeesTheMembersTitleAndNoManagementButtons() {
    viewModel.uiState.value = managed.copy(canManage = false, canLeave = true)
    setContent()

    composeTestRule.onNodeWithText("Group members").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.groupManagementRemove("p1")).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_delete).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_edit_description).assertCountEquals(0)
  }

  @Test
  fun buttonsAreDisabledWhileAnActionRuns() {
    viewModel.uiState.value = managed.copy(isWorking = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).assertIsNotEnabled()
  }

  @Test
  fun theScreenCannotBeLeftWhileAnActionRuns() {
    viewModel.uiState.value = managed.copy(isWorking = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_working).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    Espresso.pressBack()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    assertEquals(0, backs)
    assertEquals(emptyList<String>(), tabs)

    viewModel.uiState.value = managed
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.group_management_working).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    Espresso.pressBack()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    assertEquals(2, backs)
    assertEquals(listOf("Home"), tabs)
  }

  @Test
  fun offlineTheGameMasterCannotRemoveOrDeleteAndIsToldWhy() {
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.groupManagementRemove("p1")).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_needs_connection).assertIsDisplayed()
    composeTestRule.onNodeWithText("Needs a connection").assertIsDisplayed()
  }

  @Test
  fun onlineTheConnectionHintIsHidden() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).assertIsEnabled()
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_needs_connection).assertCountEquals(0)
  }

  @Test
  fun offlineAPlayerWithNothingToManageSeesNoConnectionHint() {
    viewModel.uiState.value = managed.copy(canManage = false)
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onAllNodesWithTag(C.Tag.group_management_needs_connection).assertCountEquals(0)
  }

  @Test
  fun losingTheConnectionWithTheDialogOpenDisablesItsConfirmButton() {
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).assertIsEnabled()

    viewModel.isOnline.value = false

    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_cancel).assertIsEnabled()
  }

  @Test
  fun theLostConnectionErrorShowsOnlyOnceBackOnline() {
    viewModel.uiState.value = managed.copy(error = GroupManagementError.NEEDS_CONNECTION)
    viewModel.isOnline.value = false
    setContent()
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_error).assertCountEquals(0)

    viewModel.isOnline.value = true

    composeTestRule
        .onNodeWithTag(C.Tag.group_management_error)
        .assertTextEquals("The connection was lost. Try again.")
  }

  @Test
  fun aChangeThatFinishesOnceBackOnlineIsShownWhileOffline() {
    viewModel.uiState.value = managed.copy(error = GroupManagementError.FINISHES_ONLINE)
    viewModel.isOnline.value = false

    setContent()

    composeTestRule
        .onNodeWithTag(C.Tag.group_management_error)
        .assertTextEquals(
            "The connection was lost. The change is saved on this device and will finish once " +
                "you are back online."
        )
  }

  @Test
  fun showsTheLoadingStateAndEachError() {
    viewModel.uiState.value = GroupManagementUiState()
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.group_management_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithText("0 members").assertCountEquals(0)

    mapOf(
            GroupManagementError.LOAD_FAILED to "Couldn't load the group.",
            GroupManagementError.REMOVE_FAILED to "Couldn't remove the player. Try again.",
            GroupManagementError.DELETE_FAILED to "Couldn't delete the group. Try again.",
            GroupManagementError.LEAVE_FAILED to "Couldn't leave the group. Try again.",
            GroupManagementError.TOO_MANY_DOCUMENTS to
                "Too many shared documents to update at once. Remove some of them from the group, " +
                    "then try again. Nothing was changed.",
            GroupManagementError.NEEDS_CONNECTION to "The connection was lost. Try again.",
            GroupManagementError.FINISHES_ONLINE to
                "The connection was lost. The change is saved on this device and will finish " +
                    "once you are back online.",
        )
        .forEach { (error, text) ->
          viewModel.uiState.value = managed.copy(error = error)
          composeTestRule.onNodeWithText(text).assertIsDisplayed()
        }
  }

  @Test
  fun aFailedFirstLoadShowsNoMemberCountAndOffersRetry() {
    viewModel.uiState.value =
        GroupManagementUiState(isLoading = false, error = GroupManagementError.LOAD_FAILED)
    setContent()

    composeTestRule.onAllNodesWithText("0 members").assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.group_management_retry).performClick()

    assertEquals(1, viewModel.retries)
  }

  @Test
  fun onlyALoadErrorOffersRetry() {
    viewModel.uiState.value = managed.copy(error = GroupManagementError.REMOVE_FAILED)
    setContent()

    composeTestRule.onAllNodesWithTag(C.Tag.group_management_retry).assertCountEquals(0)
  }

  @Test
  fun leavesWhenTheGroupIsDeletedAndForwardsNavigation() {
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    assertEquals(0, groupDeletedCalls)

    viewModel.uiState.value = managed.copy(isGroupDeleted = true)
    composeTestRule.waitForIdle()

    assertEquals(1, backs)
    assertEquals(listOf("Home"), tabs)
    assertEquals(1, groupDeletedCalls)
  }

  // ========================================== description

  @Test
  fun onlyTheGameMasterSeesEditDescription() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_edit_description).performClick()
    assertEquals(1, viewModel.editorOpenings)

    viewModel.uiState.value = managed.copy(canManage = false)
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_edit_description).assertCountEquals(0)
  }

  @Test
  fun aPlayerNeverSeesTheEditDialog() {
    viewModel.uiState.value = managed.copy(canManage = false, descriptionDraft = "Old")
    setContent()

    composeTestRule
        .onAllNodesWithTag(C.Tag.group_management_description_dialog)
        .assertCountEquals(0)
  }

  @Test
  fun theEditDialogShowsTheDraftAndItsCounter() {
    viewModel.uiState.value = managed.copy(descriptionDraft = "Old")
    setContent()

    composeTestRule
        .onNodeWithTag(C.Tag.group_management_description_field)
        .assertTextContains("Old")
    composeTestRule.onNodeWithText("3/500").assertIsDisplayed()
  }

  @Test
  fun theDescriptionFieldAsksTheKeyboardToCapitalizeSentences() {
    viewModel.uiState.value = managed.copy(descriptionDraft = "")
    setContent()

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(C.Tag.group_management_description_field),
    )
  }

  @Test
  fun theEditDialogForwardsTypingSaveAndCancel() {
    viewModel.uiState.value = managed.copy(descriptionDraft = "Old")
    setContent()

    composeTestRule
        .onNodeWithTag(C.Tag.group_management_description_field)
        .performTextReplacement("New")
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_save).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_cancel).performClick()

    assertEquals(listOf("New"), viewModel.descriptionChanges)
    assertEquals(1, viewModel.saves)
    assertEquals(1, viewModel.editorClosings)
  }

  @Test
  fun whileSavingNothingInTheDialogCanBeUsed() {
    viewModel.uiState.value = managed.copy(descriptionDraft = "New", isWorking = true)
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_description_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_cancel).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_close).assertIsNotEnabled()
  }

  @Test
  fun aFailedSaveIsShownInTheDialogWhichCanBeSavedAgain() {
    viewModel.uiState.value =
        managed.copy(descriptionDraft = "New", error = GroupManagementError.EDIT_FAILED)
    setContent()

    composeTestRule.onNodeWithText("Couldn't save the description. Try again.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_save).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_close).assertIsEnabled()
  }

  @Test
  fun offlineTheDescriptionCannotBeEdited() {
    viewModel.isOnline.value = false
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_edit_description).assertIsNotEnabled()
  }

  @Test
  fun losingTheConnectionWithTheEditDialogOpenDisablesSaveAndSaysWhy() {
    viewModel.uiState.value = managed.copy(descriptionDraft = "New")
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_save).assertIsEnabled()
    composeTestRule
        .onAllNodesWithTag(C.Tag.group_management_description_needs_connection)
        .assertCountEquals(0)

    viewModel.isOnline.value = false

    composeTestRule.onNodeWithTag(C.Tag.group_management_description_save).assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.group_management_description_needs_connection)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.group_management_description_cancel).assertIsEnabled()
  }

  // ------------------------------------------------------------------ cover

  private val alphaCover = CoverImage("alpha", "Alpha", null)
  private val betaCover = CoverImage("beta", "Beta", null)

  @Test
  fun theGameMasterSeesTheCoverLineWhichOpensThePicker() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_management_cover).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("No cover yet: the default picture is shown.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.group_management_choose_cover).performClick()

    assertEquals(1, viewModel.coverPickerOpenings)
  }

  @Test
  fun theCoverLineNamesTheCurrentCover() {
    viewModel.uiState.value = managed.copy(currentCover = betaCover)
    setContent()

    composeTestRule.onNodeWithText("Beta").assertIsDisplayed()
  }

  @Test
  fun aPlayerHasNoCoverLineAndNeverSeesThePicker() {
    viewModel.uiState.value =
        managed.copy(canManage = false, canLeave = true, isCoverPickerOpen = true)
    setContent()

    composeTestRule.onAllNodesWithTag(C.Tag.group_management_cover).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.group_cover_dialog).assertCountEquals(0)
  }

  @Test
  fun offlineTheCoverCannotBeChosen() {
    val offline = FakeGroupManagementVM(managed, isOnline = false)
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GroupManagementScreen(offline, {}, {}, {}, renderDialogsAsWindow = false)
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.group_management_choose_cover).assertIsNotEnabled()
  }

  @Test
  fun theOpenPickerSendsEachChoiceToTheViewModel() {
    viewModel.uiState.value =
        managed.copy(
            isCoverPickerOpen = true,
            coverImages = listOf(alphaCover, betaCover),
            currentCover = betaCover,
        )
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.group_cover_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.groupCoverImage("alpha")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_remove).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_close).performClick()

    assertEquals(listOf("alpha"), viewModel.chosenCovers)
    assertEquals(1, viewModel.coverRemovals)
    assertEquals(1, viewModel.coverPickerClosings)
  }

  @Test
  fun theOpenPickerShowsTheImagesOnceTheyArrive() {
    viewModel.uiState.value = managed.copy(isCoverPickerOpen = true)
    setContent()
    composeTestRule.onNodeWithTag(C.Tag.group_cover_loading).assertIsDisplayed()

    viewModel.uiState.value =
        managed.copy(isCoverPickerOpen = true, coverImages = listOf(alphaCover, betaCover))

    composeTestRule.onAllNodesWithTag(C.Tag.group_cover_loading).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.groupCoverImage("alpha")).performClick()
    assertEquals(listOf("alpha"), viewModel.chosenCovers)
  }

  @Test
  fun aFailedCoverSaveIsShownOnTheScreen() {
    viewModel.uiState.value = managed.copy(error = GroupManagementError.COVER_FAILED)
    setContent()

    composeTestRule.onNodeWithText("Couldn't save the cover. Try again.").assertIsDisplayed()
  }

  private fun setContent() = composeTestRule.setContent { Screen() }

  @Composable
  private fun Screen() {
    // Stands for the navigation, which gets the system back that the screen does not consume.
    BackHandler { backs++ }
    SampleAppTheme(darkTheme = false) {
      GroupManagementScreen(
          viewModel = viewModel,
          onBack = { backs++ },
          onGroupDeleted = { groupDeletedCalls++ },
          onTabSelected = { tabs += it },
          renderDialogsAsWindow = false,
      )
    }
  }

  private class FakeGroupManagementVM(state: GroupManagementUiState, isOnline: Boolean = true) :
      GroupManagementInterfaceVM {
    override val uiState = MutableStateFlow(state)
    override val isOnline = MutableStateFlow(isOnline)
    val removed = mutableListOf<String>()
    var deleteCalls = 0

    override fun removeMember(uid: String) {
      removed += uid
    }

    override fun deleteGroup() {
      deleteCalls++
    }

    var leaveCalls = 0

    override fun leaveGroup() {
      leaveCalls++
    }

    var retries = 0

    override fun retry() {
      retries++
    }

    var editorOpenings = 0
    val descriptionChanges = mutableListOf<String>()
    var editorClosings = 0
    var saves = 0

    override fun openDescriptionEditor() {
      editorOpenings++
    }

    override fun onDescriptionChange(text: String) {
      descriptionChanges += text
    }

    override fun closeDescriptionEditor() {
      editorClosings++
    }

    override fun saveDescription() {
      saves++
    }

    var coverPickerOpenings = 0
    var coverPickerClosings = 0
    val chosenCovers = mutableListOf<String>()
    var coverRemovals = 0

    override fun openCoverPicker() {
      coverPickerOpenings++
    }

    override fun closeCoverPicker() {
      coverPickerClosings++
    }

    override fun chooseCover(fileId: String) {
      chosenCovers += fileId
    }

    override fun removeCover() {
      coverRemovals++
    }
  }
}
