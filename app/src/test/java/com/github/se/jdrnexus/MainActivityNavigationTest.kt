// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.dice.DiceRollResult
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.help.HelpSeenRepositorySharedPreferences
import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapRepository
import com.github.se.jdrnexus.model.map.MapRepositoryProvider
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.soundboard.AudioFile
import com.github.se.jdrnexus.model.soundboard.ImportedAudio
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.model.soundboard.SoundboardPlayer
import com.github.se.jdrnexus.model.soundboard.SoundboardRepository
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.authentication.AuthStatus
import com.github.se.jdrnexus.ui.authentication.AuthViewModel
import com.github.se.jdrnexus.ui.dice.FlatDieView
import com.github.se.jdrnexus.ui.dice.LocalDieView
import com.github.se.jdrnexus.ui.dice.formatModifier
import com.github.se.jdrnexus.ui.editor.EditFileViewModel
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementViewModel
import com.github.se.jdrnexus.ui.gameManagement.campaigns.campaignHelpPages
import com.github.se.jdrnexus.ui.map.MAP_HELP_TOPIC
import com.github.se.jdrnexus.ui.map.mapHelpPages
import com.github.se.jdrnexus.ui.personalSpace.PersonalSpaceViewModel
import com.github.se.jdrnexus.ui.search.DocumentSearchInterfaceVM
import com.github.se.jdrnexus.ui.search.DocumentSearchResult
import com.github.se.jdrnexus.ui.search.DocumentSearchStatus
import com.github.se.jdrnexus.ui.search.DocumentSearchUiState
import com.github.se.jdrnexus.ui.search.DocumentSearchViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardEditViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardListViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardUiState
import com.github.se.jdrnexus.ui.soundboard.SoundboardViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardViewModelInterface
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeDiceRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeNotificationRepository
import com.github.se.jdrnexus.utils.FakeNotificationViewModel
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeProfileRepository
import com.github.se.jdrnexus.utils.FakeRecentGroupsRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.LOADED_PROFILE
import com.github.se.jdrnexus.utils.LOADED_PROFILE_STATE
import com.github.se.jdrnexus.utils.NavigationGameSessionRepository
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.PendingWritesWorkspaceRepository
import com.github.se.jdrnexus.utils.RecordingProfileViewModel
import com.github.se.jdrnexus.utils.TestScreenLifecycleOwner
import com.github.se.jdrnexus.utils.bounds
import com.github.se.jdrnexus.utils.downloadUrlOf
import com.github.se.jdrnexus.utils.effect
import com.github.se.jdrnexus.utils.plannedSession
import com.github.se.jdrnexus.utils.tapInOneFrame
import com.github.se.jdrnexus.utils.twelveCampGroups
import com.google.firebase.FirebaseApp
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityNavigationTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** The image repository of the last [showAuthenticatedApp]. */
  private lateinit var authenticatedImageRepository: FakeImageRepository

  // Every app built by showApp gets this factory; only Home's Soundboard button and the playback
  // route build its ViewModel.
  private val soundboardViewModels = mutableListOf<LifetimeSoundboardViewModel>()
  private val soundboardFactory = viewModelFactory {
    initializer<ViewModel> { LifetimeSoundboardViewModel().also { soundboardViewModels += it } }
  }

  /** Saved boards of the soundboard tests: the first id needs encoding in a route. */
  private val tavern =
      Soundboard("board/first?slot=1#track%2F", "Tavern", effects = listOf(effect("bell")))
  private val dungeon = Soundboard("board-second", "Dungeon", effects = listOf(effect("door")))

  @Test
  fun startsAtSignInAndReturnsFromSignUp() {
    showApp()

    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed().performClick()
    scrollToTag(C.Tag.sign_up_scroll_container, C.Tag.sign_up_sign_in)
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).performClick()
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsNotDisplayed()
  }

  @Test
  fun signedOutLaunchOpensSignIn() {
    showApp(FakeAuthRepository(initialUser = null), groupRepository = groupRepository())

    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.home_title).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.session_loading).assertCountEquals(0)
  }

  @Test
  fun signedInLaunchOpensHomeWithoutSignIn() {
    showApp(
        FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER),
        groupRepository = groupRepository(),
    )

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.sign_in_submit).assertCountEquals(0)
  }

  @Test
  fun aTappedReminderOpensItsGroupOnceSignedIn() {
    var openedCalls = 0
    showApp(
        FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER),
        groupRepository = groupRepository(),
        groupToOpen = GAME_GROUP_ID,
        onGroupOpened = { openedCalls++ },
    )

    waitForText("The Sunken Crown")
    composeTestRule.runOnIdle { assertEquals(1, openedCalls) }
  }

  @Test
  fun aTappedReminderWaitsUntilTheAppIsResumed() {
    var openedCalls = 0
    // As an app that received the reminder but is not in front yet.
    val host = TestScreenLifecycleOwner().apply { moveTo(Lifecycle.State.STARTED) }
    showApp(
        FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER),
        groupRepository = groupRepository(),
        groupToOpen = GAME_GROUP_ID,
        onGroupOpened = { openedCalls++ },
        lifecycleOwner = host,
    )
    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.runOnIdle { assertEquals(0, openedCalls) }

    composeTestRule.runOnIdle { host.moveTo(Lifecycle.State.RESUMED) }

    waitForText("The Sunken Crown")
    composeTestRule.runOnIdle { assertEquals(1, openedCalls) }
  }

  @Test
  fun aTappedReminderIsDroppedOnSignUp() {
    var openedCalls = 0
    showApp(
        FakeAuthRepository(initialUser = null),
        groupRepository = groupRepository(),
        groupToOpen = GAME_GROUP_ID,
        onGroupOpened = { openedCalls++ },
        startDestination = AllRoutes.SignUp,
    )

    waitForTag(C.Tag.sign_up_sign_in)
    composeTestRule.onAllNodesWithText("The Sunken Crown").assertCountEquals(0)
    composeTestRule.runOnIdle { assertEquals(1, openedCalls) }
  }

  @Test
  fun aTappedReminderIsDroppedWhenSignedOut() {
    var openedCalls = 0
    showApp(
        FakeAuthRepository(initialUser = null),
        groupRepository = groupRepository(),
        groupToOpen = GAME_GROUP_ID,
        onGroupOpened = { openedCalls++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).assertIsDisplayed()
    composeTestRule.onAllNodesWithText("The Sunken Crown").assertCountEquals(0)
    composeTestRule.runOnIdle { assertEquals(1, openedCalls) }
  }

  @Test
  fun launchShowsLoadingUntilTheSessionIsKnownAndNeverShowsSignIn() {
    val authState = MutableSharedFlow<AuthUser?>(replay = 1)
    showApp(FakeAuthRepository(authState), groupRepository = groupRepository())

    composeTestRule.onNodeWithTag(C.Tag.session_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.sign_in_submit).assertCountEquals(0)

    composeTestRule.runOnIdle { authState.tryEmit(FakeAuthRepository.TEST_USER) }
    waitForTag(C.Tag.home_title)

    composeTestRule.onAllNodesWithTag(C.Tag.session_loading).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.sign_in_submit).assertCountEquals(0)
  }

  @Test
  fun sessionEndingOnAnotherScreenReturnsToSignIn() {
    val repository = FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER)
    showApp(repository, groupRepository = groupRepository())
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    waitForTag(C.Tag.dice_offline_screen)

    composeTestRule.runOnIdle { repository.endSession() }
    waitForTag(C.Tag.sign_in_submit)
    // SignIn must be alone on the back stack: Back must not lead to Dice or Home.
    Espresso.pressBackUnconditionally()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.dice_offline_screen).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.home_title).assertCountEquals(0)
  }

  @Test
  fun sessionEndedBeforeTheAppIsShownStillLeadsToSignIn() {
    // A session restored at launch and ended before the app composes, as when a test signs out in
    // @Before after the activity started: the app must still leave Home.
    val repository = FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER)
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    composeTestRule.runOnIdle { repository.endSession() }

    showApp(repository, groupRepository = groupRepository(), authViewModel = viewModel)
    waitForTag(C.Tag.sign_in_submit)

    composeTestRule.onAllNodesWithTag(C.Tag.home_title).assertCountEquals(0)
    assertEquals(false, viewModel.sessionEnded.value)
  }

  @Test
  fun logoutLeavesNoCredentialsInTheSignInForm() {
    showApp(groupRepository = groupRepository())
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_logout)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    waitForTag(C.Tag.sign_in_email)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).assert(hasEditableText(""))
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).assert(hasEditableText(""))
  }

  @Test
  fun offlineBannerFollowsTheConnectionOnEveryScreenWithATopBar() {
    val connectivity = FakeConnectivityRepository(isOnline = false)
    showApp(groupRepository = groupRepository(), connectivityRepository = connectivity)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()

    composeTestRule.runOnIdle { connectivity.online.value = true }
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.runOnIdle { connectivity.online.value = false }
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun rapidSignUpTapsDoNotStackScreensOrLeaveNavigationBlank() {
    showApp()
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).performTouchInput {
      repeat(10) { click() }
    }
    waitForTag(C.Tag.sign_up_sign_in)
    scrollToTag(C.Tag.sign_up_scroll_container, C.Tag.sign_up_sign_in)

    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsNotDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).performTouchInput {
      repeat(10) { click() }
    }
    waitForTag(C.Tag.sign_up_sign_in)
    scrollToTag(C.Tag.sign_up_scroll_container, C.Tag.sign_up_sign_in)
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).performTouchInput {
      repeat(10) { click() }
    }
    waitForTag(C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsNotDisplayed()
  }

  @Test
  fun successfulSignInAndLogoutReturnToSignIn() {
    val repository = FakeAuthRepository()
    showApp(repository)

    assertEquals(null, repository.currentUser)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()

    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsNotDisplayed()
    assertEquals(1, repository.signInCalls)
    assertEquals(FakeAuthRepository.TEST_USER, repository.currentUser)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    waitForTag(C.Tag.sign_in_sign_up)
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsNotDisplayed()
    assertEquals(null, repository.currentUser)
  }

  @Test
  fun successfulRegistrationNavigatesToHome() {
    val repository = FakeAuthRepository()
    showApp(repository)

    assertEquals(null, repository.currentUser)
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_username).performTextInput("Ranger")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_submit).performClick()

    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_sign_in).assertIsNotDisplayed()
    assertEquals(1, repository.signUpCalls)
    assertEquals(FakeAuthRepository.TEST_USER, repository.currentUser)
  }

  @Test
  fun signUpLinkAndSignInTappedInOneFrameOpenSignUpWithoutSigningIn() {
    val repository = FakeAuthRepository()
    showApp(repository)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")

    composeTestRule.tapInOneFrame(C.Tag.sign_in_sign_up, C.Tag.sign_in_submit)
    waitForTag(C.Tag.sign_up_sign_in)

    assertEquals(0, repository.signInCalls)
    assertEquals(null, repository.currentUser)
    composeTestRule.onAllNodesWithTag(C.Tag.home_title).assertCountEquals(0)
  }

  @Test
  fun systemBackFromSignUpNeverShowsSignUpErrorsOnSignIn() {
    val repository = FakeAuthRepository().apply { signUpResult = CompletableDeferred() }
    showApp(repository)
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_username).performTextInput("Ranger")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_up_submit).performClick()

    Espresso.pressBack()
    composeTestRule.onNodeWithTag(C.Tag.sign_up_submit).assertExists()
    repository.signUpResult?.complete(AuthResult.Failure(AuthError.EMAIL_ALREADY_IN_USE))
    waitForText("An account with this email address already exists.")
    Espresso.pressBack()
    waitForTag(C.Tag.sign_in_submit)

    composeTestRule.onAllNodesWithTag(C.Tag.sign_up_submit).assertCountEquals(0)
    composeTestRule
        .onAllNodesWithText("An account with this email address already exists.")
        .assertCountEquals(0)
  }

  @Test
  fun homeNavigationOpensOfflineDiceAndReturnsHome() {
    val repository = FakeAuthRepository()
    val diceRepository = FakeDiceRepository()
    showApp(repository, diceRepository = diceRepository)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)

    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    waitForTag(C.Tag.dice_offline_screen)
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_screen).assertIsDisplayed()
    rollTheDice()
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_close).performClick()

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_screen).assertIsNotDisplayed()
    assertEquals(emptyList<Pair<String, DiceRollResult>>(), diceRepository.savedRolls)
  }

  @Test
  fun homeProfileButtonOpensProfileAndBackButtonReturnsHome() {
    val profileViewModel = RecordingProfileViewModel(LOADED_PROFILE_STATE)
    openProfileFromHome(profileViewModel)

    composeTestRule.onNodeWithTag(C.Tag.profile_username).assertTextContains("Rowan")
    assertEquals(1, profileViewModel.loadCalls)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun systemBackFromProfileReturnsHome() {
    openProfileFromHome(RecordingProfileViewModel(LOADED_PROFILE_STATE))

    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun homeTabFromProfileReturnsHome() {
    openProfileFromHome(RecordingProfileViewModel(LOADED_PROFILE_STATE))

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun campaignsTabFromProfileOpensCampaigns() {
    showApp(
        groupRepository = groupRepository(),
        profileViewModel = RecordingProfileViewModel(LOADED_PROFILE_STATE),
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()
    waitForTag(C.Tag.profile_username)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    waitForTag(C.Tag.play_button)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun filesTabFromProfileOpensPersonalSpace() {
    openProfileFromHome(RecordingProfileViewModel(LOADED_PROFILE_STATE))

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    waitForText(PERSONAL_SPACE_TITLE)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun mapTabFromProfileOpensTheMap() {
    val defaultMapRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    markMapHelpSeen()
    try {
      openProfileFromHome(RecordingProfileViewModel(LOADED_PROFILE_STATE))

      composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

      waitForTag(C.Tag.map_screen)
      composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
    } finally {
      MapRepositoryProvider.mapRepository = defaultMapRepository
    }
  }

  @Test
  fun eachProfileVisitLoadsTheProfileWithAFreshViewModel() {
    val profileRepository = FakeProfileRepository()
    // No injected ViewModel: JDRNexusApp creates the real one for the Profile entry.
    showApp(profileViewModel = null, profileRepository = profileRepository)
    signIn()

    repeat(2) {
      composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()
      waitForTag(C.Tag.profile_username)
      composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
      waitForTag(C.Tag.home_title)
      composeTestRule.waitForIdle()
    }

    // ProfileViewModel.loadProfile keeps an already loaded profile of the same user, so only a
    // new ViewModel on the second visit fetches it again. Stats, not profiles, are counted: Home's
    // profile picture also reads the profile each time Home shows, but only the Profile screen
    // reads the stats.
    assertEquals(
        listOf(FakeAuthRepository.TEST_USER.uid, FakeAuthRepository.TEST_USER.uid),
        profileRepository.statsRequests,
    )
  }

  @Test
  fun signOutWarnsAboutTheUnsyncedChangesOfTheWorkspaceRepositoryTheAppWasGiven() {
    val repository = FakeAuthRepository()
    // No injected ViewModel: JDRNexusApp creates the real AuthViewModel from its repositories.
    showApp(
        repository,
        groupRepository = groupRepository(),
        workspaceRepository = PendingWritesWorkspaceRepository(pendingWrites = true),
        authViewModel = null,
    )
    signIn()

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()

    waitForTag(C.Tag.sign_out_unsynced_dialog)
    assertEquals(FakeAuthRepository.TEST_USER, repository.currentUser)
  }

  @Test
  fun personalSearchFindsTheFilesOfTheWorkspaceRepositoryTheAppWasGiven() {
    val atlas =
        JDRFile(
            id = "atlas-1",
            name = "Dragon Atlas",
            ownerId = FakeAuthRepository.TEST_USER.uid,
            type = DocumentType.TEXT,
        )
    // No injected search ViewModel: JDRNexusApp creates the real one from its repositories.
    showApp(
        groupRepository = groupRepository(),
        workspaceRepository = NavigationWorkspaceRepository(listOf(atlas)),
        imageRepository = FakeImageRepository(),
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForTag(C.Tag.search_open)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()

    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Atlas")

    waitForTag(C.Tag.searchResult(atlas.id))
    composeTestRule.onNodeWithTag(C.Tag.searchResult(atlas.id)).assertTextContains("Dragon Atlas")
  }

  @Test
  fun doubleTapOnProfileButtonOpensASingleProfile() {
    showApp(profileViewModel = RecordingProfileViewModel(LOADED_PROFILE_STATE))
    signIn()

    composeTestRule.onNodeWithTag(C.Tag.open_profile).performTouchInput {
      click()
      click()
    }
    waitForTag(C.Tag.profile_username)
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    // One back leaves the profile: a second profile entry would still be on screen.
    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun campaignsProfileButtonOpensProfileAndBackReturnsToCampaigns() {
    showApp(
        groupRepository = groupRepository(),
        profileViewModel = RecordingProfileViewModel(LOADED_PROFILE_STATE),
    )
    signInAndOpenCampaigns()
    waitForTag(C.Tag.play_button)

    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()
    waitForTag(C.Tag.profile_username)
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    waitForTag(C.Tag.play_button)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_username).assertCountEquals(0)
  }

  @Test
  fun homeAndCampaignsReadTheProfilePictureAgainOnEachVisit() {
    val profiles = FakeProfileRepository()
    showApp(
        groupRepository = groupRepository(),
        profileViewModel = RecordingProfileViewModel(LOADED_PROFILE_STATE),
        profileRepository = profiles,
    )
    signIn()
    waitForTag(C.Tag.home_title)
    composeTestRule.waitForIdle()
    composeTestRule
        .onAllNodesWithTag(C.Tag.open_profile_picture, useUnmergedTree = true)
        .assertCountEquals(0)

    // A picture chosen on the profile screen shows once the user is back on Home.
    profiles.profileResult = Result.success(LOADED_PROFILE.copy(pictureUrl = PICTURE_URL))
    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()
    waitForTag(C.Tag.profile_username)
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForTag(C.Tag.home_title)
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.open_profile_picture, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    val readsBeforeCampaigns = profiles.profileRequests.size

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.play_button)
    composeTestRule.waitForIdle()

    assertTrue(profiles.profileRequests.size > readsBeforeCampaigns)
    composeTestRule
        .onNodeWithTag(C.Tag.open_profile_picture, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun rapidCloseClicksDoNotRemoveHomeFromTheBackStack() {
    val repository = FakeAuthRepository()
    showApp(repository)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    waitForTag(C.Tag.dice_offline_close)

    composeTestRule.onNodeWithTag(C.Tag.dice_offline_close).performTouchInput {
      click()
      click()
    }

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
  }

  @Test
  fun logoutDisablesNavigationUntilSignedOut() {
    val repository = FakeAuthRepository()
    repository.signOutResult = CompletableDeferred()
    showApp(repository)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).performClick()
    composeTestRule.onAllNodesWithTag(C.Tag.dice_offline_screen).assertCountEquals(0)
    repository.signOutResult?.complete(AuthResult.Success(Unit))

    waitForTag(C.Tag.sign_in_sign_up)
    scrollToTag(C.Tag.sign_in_scroll_container, C.Tag.sign_in_sign_up)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_sign_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsNotDisplayed()
    assertEquals(null, repository.currentUser)
  }

  @Test
  fun signOutExceptionKeepsAppAliveAndHomeUsable() {
    val repository = FakeAuthRepository()
    repository.signOutFailure = IllegalStateException("Sign-out failed")
    val viewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    composeTestRule.setContent {
      // This test opens the dice screen, and Robolectric cannot render the 3D die: draw the flat
      // one instead.
      CompositionLocalProvider(LocalDieView provides FlatDieView) {
        JDRNexusApp(
            authViewModel = viewModel,
            authRepository = repository,
            groupRepository = FakeGroupRepository(),
            workspaceRepository = NavigationWorkspaceRepository(),
            notificationViewModel = FakeNotificationViewModel(),
            connectivityRepository = FakeConnectivityRepository(),
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    composeTestRule.waitUntil(5_000) {
      viewModel.uiState.value.status is AuthStatus.Error &&
          composeTestRule.onAllNodesWithTag(C.Tag.home_logout).fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.home_dice_button).assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_screen).assertIsDisplayed()
  }

  @Test
  fun homeTabFromCampaignsOpenedViaFilesReturnsHome() {
    showAuthenticatedApp()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(PERSONAL_SPACE_TITLE)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.game_management_create_group)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_management_create_group).assertCountEquals(0)
  }

  // A tab reopens its screen on top of Home, so switching tabs never piles screens up.
  @Test
  fun switchingTabsNeverStacksScreensAndBackReturnsHome() {
    showAuthenticatedApp()

    repeat(2) {
      composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
      waitForTag(C.Tag.game_management_create_group)
      composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
      waitForText(PERSONAL_SPACE_TITLE)
    }
    // Ends on Files: on Campaigns, back would first close the help sheet it opens by itself.
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.game_management_create_group).assertCountEquals(0)
    composeTestRule.onAllNodesWithText(PERSONAL_SPACE_TITLE).assertCountEquals(0)
  }

  // #211: the Files tab inside a personal folder shows the personal space root again.
  @Test
  fun filesTabInsideAFolderShowsThePersonalSpaceRoot() {
    val folder =
        JDRFile(id = "atlas", name = "Atlas", ownerId = "user-1", type = DocumentType.FOLDER)
    // No injected ViewModel: JDRNexusApp creates one for each Files entry.
    showApp(workspaceRepository = NavigationWorkspaceRepository(listOf(folder)))
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(folder.name)
    composeTestRule.onNodeWithText(folder.name).performClick()
    // Inside the folder, its name is both the top bar title and the heading.
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(folder.name).fetchSemanticsNodes().size == 2
    }

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    waitForText(PERSONAL_SPACE_TITLE)
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(1)
  }

  @Test
  fun filesTopBarSortButtonPassesTheChosenOrderToTheViewModel() {
    val authRepository = FakeAuthRepository()
    val workspaceRepository = NavigationWorkspaceRepository()
    val personalSpaceViewModel =
        PersonalSpaceViewModel(
            workspaceRepository,
            authRepository,
            FakeConnectivityRepository(),
            FakeUserGroupsRepository(),
            FakeImageRepository(),
        )
    showApp(
        repository = authRepository,
        workspaceRepository = workspaceRepository,
        personalSpaceViewModel = personalSpaceViewModel,
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForTag(C.Tag.sort_order_button)

    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption(FileSortOrder.NAME.name)).performClick()

    composeTestRule.waitForIdle()
    assertEquals(FileSortOrder.NAME, personalSpaceViewModel.uiState.value.sortOrder)
  }

  @Test
  fun groupWorkspaceSearchOpensEditorAndReturnsToWorkspace() {
    val loreFile = loreFile()
    groupWorkspaceSearchStart(loreFile)

    composeTestRule.onNodeWithTag(C.Tag.searchResult(loreFile.id)).performClick()

    // The selected file must open in the existing lore editor.
    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).assertIsDisplayed()

    // Returning from the editor should restore Group Search.
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).assertIsDisplayed()

    // Returning from Group Search should restore Group Workspace.
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForText("The Sunken Crown")
    composeTestRule.onNodeWithTag(C.Tag.search_open).assertIsDisplayed()
  }

  @Test
  fun groupSearchLabelsRootResultsWithTheGroupNotThePersonalSpace() {
    val loreFile = loreFile()
    groupWorkspaceSearchStart(loreFile)

    composeTestRule
        .onNodeWithTag(C.Tag.searchResult(loreFile.id))
        .assertTextContains("The Sunken Crown")
    composeTestRule.onAllNodesWithText("Personal Space").assertCountEquals(0)
  }

  @Test
  fun groupSearchOpensAnotherMembersFileReadOnly() {
    val loreFile = loreFile().copy(ownerId = "another-player")
    groupWorkspaceSearchStart(loreFile)

    composeTestRule.onNodeWithTag(C.Tag.searchResult(loreFile.id)).performClick()

    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).assertTextContains("Dragon Lore")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).assertIsNotEnabled()
  }

  @Test
  fun groupSearchOpensOwnFileWithEditingEnabled() {
    // The signed-in user-1 owns this file and is a participant of group-1.
    val loreFile = loreFile().copy(ownerId = "user-1")
    groupWorkspaceSearchStart(loreFile)

    composeTestRule.onNodeWithTag(C.Tag.searchResult(loreFile.id)).performClick()

    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).assertTextContains("Dragon Lore")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).assertIsEnabled()
  }

  @Test
  fun playerCanNavigateToHomeFromGroupWorkspace() {
    openGroupWorkspaceAsPlayer()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()

    composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
  }

  @Test
  fun playerCanNavigateToGroupManagementFromGroupWorkspace() {
    openGroupWorkspaceAsPlayer()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    // The group management screen should display the available workspace.
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).assertIsDisplayed()
  }

  @Test
  fun playerCanNavigateToPersonalSpaceFromGroupWorkspace() {
    openGroupWorkspaceAsPlayer()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    waitForText("My Space")

    composeTestRule.onNodeWithText("My Space").assertIsDisplayed()
  }

  @Test
  fun playerCanNavigateToMapFromGroupWorkspace() {
    val previousRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    markMapHelpSeen()

    try {
      openGroupWorkspaceAsPlayer()

      composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

      composeTestRule.onNodeWithTag(C.Tag.map_screen).assertIsDisplayed()
    } finally {
      MapRepositoryProvider.mapRepository = previousRepository
    }
  }

  @Test
  fun groupWorkspaceFileClickOpensLoreEditor() {
    val loreFile = loreFile()

    showApp(
        groupRepository = groupRepository("user-1"),
        workspaceRepository = NavigationWorkspaceRepository(listOf(loreFile)),
    )
    signInAndOpenCampaigns()

    // Open Group Workspace.
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()

    waitForText("Dragon Lore")

    // Click the file in the workspace.
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(loreFile.id)).performClick()

    // Verify that the lore editor opens.
    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).assertIsDisplayed()
  }

  // An image of the group workspace opens the viewer; back returns to the workspace.
  @Test
  fun groupWorkspaceImageClickOpensTheViewerAndBackReturnsToWorkspace() {
    val image =
        kingdomMap.copy(
            personalParentId = "",
            sharedGroupsIds = listOf("group-1"),
            placements = mapOf("group-1" to Placement(folderId = "group-1", isHidden = false)),
        )
    val workspaceRepository = NavigationWorkspaceRepository(listOf(image))
    showApp(
        groupRepository = groupRepository("user-1"),
        workspaceRepository = workspaceRepository,
        imageRepository =
            FakeImageRepository(
                workspaceRepository = workspaceRepository,
                linkFor = ::missingPictureLink,
            ),
    )
    signInAndOpenCampaigns()
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForText(image.name)

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(image.id)).performClick()

    waitForTag(C.Tag.image_viewer_error)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).assertDoesNotExist()
    Espresso.pressBack()
    waitForTag(C.Tag.workspaceItem(image.id))
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_error).assertDoesNotExist()
  }

  // Creating a character opens its editor, and back returns to the workspace.
  @Test
  fun groupWorkspaceCreateCharacterOpensEditorAndBackReturnsToWorkspace() {
    val workspaceRepository = NavigationWorkspaceRepository()
    showApp(groupRepository = groupRepository(), workspaceRepository = workspaceRepository)
    signInAndOpenCampaigns()
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForTag(C.Tag.workspace_actions_fab)

    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_character).performClick()

    waitForTag(C.Tag.edit_character_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).assertIsDisplayed()
    val created = workspaceRepository.createdFiles.single()
    assertEquals(DocumentType.CHARACTER, created.type)
    assertEquals("New character", created.name)
    assertEquals(Placement("group-1", false), created.placements["group-1"])

    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).performClick()
    waitForTag(C.Tag.workspace_actions_fab)
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).assertIsDisplayed()
  }

  // Creating a lore sheet in the group opens the lore editor, and back returns to the workspace.
  @Test
  fun groupWorkspaceCreateLoreOpensLoreEditorAndBackReturnsToWorkspace() {
    val workspaceRepository = NavigationWorkspaceRepository()
    showApp(groupRepository = groupRepository(), workspaceRepository = workspaceRepository)
    signInAndOpenCampaigns()
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForTag(C.Tag.workspace_actions_fab)

    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_text).performClick()

    waitForTag(C.Tag.edit_lore_list)
    val created = workspaceRepository.createdFiles.single()
    assertEquals(DocumentType.TEXT, created.type)
    assertEquals("New lore", created.name)
    assertEquals(Placement("group-1", false), created.placements["group-1"])

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    waitForTag(C.Tag.workspace_actions_fab)
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).assertIsDisplayed()
  }

  // A lore sheet created in a personal folder opens the lore editor; back returns to that folder.
  @Test
  fun personalSpaceCreateLoreOpensLoreEditorAndBackReturnsToTheFolder() {
    val authRepository = FakeAuthRepository()
    val folder =
        JDRFile(id = "atlas", name = "Atlas", ownerId = "user-1", type = DocumentType.FOLDER)
    val workspaceRepository = NavigationWorkspaceRepository(listOf(folder))
    showApp(
        repository = authRepository,
        workspaceRepository = workspaceRepository,
        personalSpaceViewModel =
            PersonalSpaceViewModel(
                workspaceRepository,
                authRepository,
                FakeConnectivityRepository(),
                FakeUserGroupsRepository(),
                FakeImageRepository(),
            ),
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(folder.name)
    composeTestRule.onNodeWithText(folder.name).performClick()
    // Inside the folder, its name is both the top bar title and the heading.
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(folder.name).fetchSemanticsNodes().size == 2
    }

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_new_lore).performClick()

    waitForTag(C.Tag.edit_lore_list)
    val created = workspaceRepository.createdFiles.single()
    assertEquals(DocumentType.TEXT, created.type)
    assertEquals("New lore", created.name)
    assertEquals(folder.id, created.personalParentId)

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    waitForText(folder.name)
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(2)
  }

  // Saving a lore names its file after its title, so the personal search finds it by that title.
  @Test
  fun savedLoreIsFoundByItsTitleInThePersonalSearch() {
    val authRepository = FakeAuthRepository()
    val workspaceRepository = NavigationWorkspaceRepository()
    showApp(
        repository = authRepository,
        workspaceRepository = workspaceRepository,
        personalSpaceViewModel =
            PersonalSpaceViewModel(
                workspaceRepository,
                authRepository,
                FakeConnectivityRepository(),
                FakeUserGroupsRepository(),
                FakeImageRepository(),
            ),
        personalSearchViewModel =
            DocumentSearchViewModel(
                repository = workspaceRepository,
                authRepository = authRepository,
                groupRepository = FakeUserGroupsRepository(),
            ),
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(PERSONAL_SPACE_TITLE)
    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_new_lore).performClick()
    waitForTag(C.Tag.edit_lore_list)

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).performTextReplacement("Dragon Atlas")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).performClick()
    waitForTag(C.Tag.search_open)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Atlas")

    val createdId = workspaceRepository.createdFiles.single().id
    waitForTag(C.Tag.searchResult(createdId))
    composeTestRule.onNodeWithTag(C.Tag.searchResult(createdId)).assertTextContains("Dragon Atlas")
  }

  // A lore card in the personal space shows the lore's name, never its JSON content.
  @Test
  fun personalSpaceLoreCardNeverShowsItsJson() {
    val loreFile = showAuthenticatedApp()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(loreFile.name)

    composeTestRule.onAllNodesWithText("\"type\":\"lore\"", substring = true).assertCountEquals(0)
  }

  @Test
  fun backFromLoreReturnsToPersonalSpace() {
    val loreFile = showAuthenticatedApp()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(loreFile.name)
    // Tap the name itself, as a user does: the card's centre may be on its edit and delete
    // buttons.
    composeTestRule.onNodeWithText(loreFile.name, useUnmergedTree = true).performClick()
    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()

    composeTestRule.onAllNodesWithText(PERSONAL_SPACE_TITLE).assertCountEquals(1)
  }

  // An image opens the viewer, not an editor; back returns to the folder it was opened from.
  @Test
  fun tappingAnImageOpensTheViewerAndBackReturnsToItsFolder() {
    openImageFromItsFolder()

    composeTestRule.onNodeWithTag(C.Tag.image_viewer_error).assertIsDisplayed()
    composeTestRule.onNodeWithText(unknownImageError()).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).assertDoesNotExist()

    Espresso.pressBack()
    waitForText(atlasFolder.name)
    // Back inside the folder: its name is both the top bar title and the heading.
    composeTestRule.onAllNodesWithText(atlasFolder.name).assertCountEquals(2)
    composeTestRule.onNodeWithText(kingdomMap.name).assertIsDisplayed()
  }

  // The viewer's ViewModel belongs to its navigation entry: rotation keeps it instead of loading
  // the image again.
  @Test
  fun imageViewerKeepsItsStateAcrossRecreation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    openImageFromItsFolder(restorationTester)

    restorationTester.emulateSavedInstanceStateRestore()

    waitForTag(C.Tag.image_viewer_error)
    composeTestRule.onNodeWithText(unknownImageError()).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_loading).assertDoesNotExist()
    assertEquals(1, authenticatedImageRepository.downloadRequests.size)
  }

  private val atlasFolder =
      JDRFile(id = "atlas", name = "Atlas", ownerId = "user-1", type = DocumentType.FOLDER)
  private val kingdomMap =
      JDRFile(
          id = "image-1",
          name = "Kingdom Map",
          ownerId = "user-1",
          personalParentId = atlasFolder.id,
          type = DocumentType.IMAGE,
          content = "images/user-1/image-1",
      )

  /** A link to a missing local file: Coil fails at once, without network. */
  private fun missingPictureLink(file: JDRFile) = "file:///missing/${file.id}.png"

  private fun unknownImageError(): String =
      ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.image_viewer_error_unknown)

  /**
   * Opens [kingdomMap] from [atlasFolder] in the personal space, and waits for the viewer's error:
   * the file and its link are read, then the picture at [missingPictureLink] cannot be opened.
   */
  private fun openImageFromItsFolder(restorationTester: StateRestorationTester? = null) {
    showAuthenticatedApp(
        personalFolder = atlasFolder,
        extraFiles = listOf(kingdomMap),
        imageLinkFor = ::missingPictureLink,
        restorationTester = restorationTester,
    )
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(atlasFolder.name)
    composeTestRule.onNodeWithText(atlasFolder.name).performClick()
    waitForText(kingdomMap.name)
    // Tap the name itself, as a user does: the card's centre may be on its edit and delete
    // buttons.
    composeTestRule.onNodeWithText(kingdomMap.name, useUnmergedTree = true).performClick()
    waitForTag(C.Tag.image_viewer_error)
  }

  @Test
  fun nearYouWithoutLocationPermissionOpensTheMapFromHome() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) checkNotNull(FirebaseApp.initializeApp(context))
    val defaultMapRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    markMapHelpSeen()
    try {
      showApp()
      signIn()
      waitForTag(C.Tag.near_you_location_off)

      composeTestRule.onNodeWithTag(C.Tag.near_you_open_map).performClick()

      waitForTag(C.Tag.map_screen)
    } finally {
      MapRepositoryProvider.mapRepository = defaultMapRepository
    }
  }

  @Test
  fun mapTabOpensMapScreen() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) checkNotNull(FirebaseApp.initializeApp(context))
    // No real Firestore: the Map screen loads its games from a fake repository.
    val defaultMapRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    markMapHelpSeen()
    try {
      showApp()
      composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
      composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
      composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
      waitForTag(C.Tag.home_title)

      composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

      waitForTag(C.Tag.map_screen)
      composeTestRule.onNodeWithTag(C.Tag.map_screen).assertIsDisplayed()

      composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
      waitForTag(C.Tag.home_title)
      composeTestRule.onNodeWithTag(C.Tag.home_title).assertIsDisplayed()
    } finally {
      MapRepositoryProvider.mapRepository = defaultMapRepository
    }
  }

  @Test
  fun campaignsNavigateToWorkspaceAndBack() {
    val groupRepository = groupRepository("user-1")
    showApp(groupRepository = groupRepository)
    signInAndOpenCampaigns()

    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForText("The Sunken Crown")

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForTag(C.Tag.enter_workspace_button)
  }

  @Test
  fun groupSearchFolderResultOpensTheFolderInTheWorkspace() {
    val folder =
        JDRFile(
            id = "dragon-maps",
            name = "Dragon Maps",
            ownerId = "user-1",
            type = DocumentType.FOLDER,
            sharedGroupsIds = listOf("group-1"),
            placements = mapOf("group-1" to Placement(folderId = "group-1")),
        )
    val child =
        JDRFile(
            id = "atlas",
            name = "Atlas",
            ownerId = "user-1",
            sharedGroupsIds = listOf("group-1"),
            placements = mapOf("group-1" to Placement(folderId = folder.id)),
        )
    groupWorkspaceSearchStart(folder, child)

    composeTestRule.onNodeWithTag(C.Tag.searchResult(folder.id)).performClick()

    // The search closes on the workspace, opened at the folder: its name heads the screen.
    waitForText(child.name)
    composeTestRule.onAllNodesWithTag(C.Tag.search_query).assertCountEquals(0)
    composeTestRule.onNodeWithText(folder.name).assertIsDisplayed()

    // Back goes up to the group root, not back to the search.
    Espresso.pressBack()
    waitForText("The Sunken Crown")
    composeTestRule.onAllNodesWithText(child.name).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.search_query).assertCountEquals(0)
  }

  @Test
  fun groupWorkspaceSearchShowsGroupFilesAndBackReturnsToWorkspace() {
    groupWorkspaceSearchStart(loreFile())
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForText("The Sunken Crown")
  }

  @Test
  fun campaignsHelpButtonOpensTheHelpWhichCanBeClosedAndReopened() {
    showApp(groupRepository = groupRepository("user-1"))
    signInAndOpenCampaigns()

    // The help opens by itself on the first visit; close it so that "?" is tapped with it closed.
    waitForTag(C.Tag.help_sheet)
    closeHelpWithGotIt()

    composeTestRule.onNodeWithTag(C.Tag.help_button).performClick()
    waitForTag(C.Tag.help_sheet)
  }

  @Test
  fun campaignsHelpOpensByItselfOnTheFirstVisitOnly() {
    showApp(groupRepository = groupRepository("user-1"))
    signInAndOpenCampaigns()

    waitForTag(C.Tag.help_sheet)
    closeHelpWithGotIt()

    // Home removes Campaigns from the back stack, so coming back creates a new help ViewModel,
    // which reads the record again.
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.help_button)
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.help_sheet).assertCountEquals(0)
  }

  @Test
  fun campaignsHelpOpensForANewAccountOnADeviceWhereAnotherAccountClosedIt() {
    val repository = FakeAuthRepository()
    showApp(repository, groupRepository = groupRepository("user-1"))
    signInAndOpenCampaigns()
    waitForTag(C.Tag.help_sheet)
    closeHelpWithGotIt()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    waitForTag(C.Tag.home_logout)
    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()
    waitForTag(C.Tag.sign_in_email)

    repository.emailSignInUser =
        AuthUser(uid = "user-2", email = "new@example.com", username = "Newcomer")
    signInAndOpenCampaigns()

    waitForTag(C.Tag.help_sheet)
  }

  @Test
  fun mapHelpOpensByItselfOnTheFirstVisitOnly() {
    val defaultMapRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    try {
      showApp(groupRepository = groupRepository("user-1"))
      signIn()
      composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()

      waitForTag(C.Tag.help_sheet)
      closeHelpWithGotIt(pageCount = mapHelpPages().size)

      // Home removes the Map from the back stack, so coming back creates a new help ViewModel,
      // which reads the record again.
      composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
      waitForTag(C.Tag.home_title)
      composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()
      waitForTag(C.Tag.help_button)
      composeTestRule.waitForIdle()

      composeTestRule.onAllNodesWithTag(C.Tag.help_sheet).assertCountEquals(0)
    } finally {
      MapRepositoryProvider.mapRepository = defaultMapRepository
    }
  }

  @Test
  fun systemBackFromWorkspaceReturnsToCampaigns() {
    val groupRepository = groupRepository("user-1")
    showApp(groupRepository = groupRepository)
    signInAndOpenCampaigns()

    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForText("The Sunken Crown")

    Espresso.pressBack()

    waitForTag(C.Tag.enter_workspace_button)
  }

  @Test
  fun rapidWorkspaceTapsCreateOneDestinationAndOneViewModel() {
    val groupRepository = groupRepository("user-1")
    showApp(groupRepository = groupRepository)
    signInAndOpenCampaigns()

    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performTouchInput {
      repeat(10) { click() }
    }

    waitForText("The Sunken Crown")
    assertEquals(1, groupRepository.groupFlowLoads)
    assertEquals("group-1", groupRepository.lastGroupFlowId)
  }

  @Test
  fun workspaceGroupIdSurvivesSavedStateRestoration() {
    val groupRepository = groupRepository("user-1")
    val authRepository = FakeAuthRepository()
    val restorationTester = StateRestorationTester(composeTestRule)
    val authViewModel = AuthViewModel(authRepository, PendingWritesWorkspaceRepository())
    val workspaceRepository = NavigationWorkspaceRepository()

    restorationTester.setContent {
      JDRNexusApp(
          authViewModel = authViewModel,
          authRepository = authRepository,
          groupRepository = groupRepository,
          workspaceRepository = workspaceRepository,
          notificationViewModel = FakeNotificationViewModel(),
          connectivityRepository = FakeConnectivityRepository(),
      )
    }
    signInAndOpenCampaigns()
    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForText("The Sunken Crown")

    restorationTester.emulateSavedInstanceStateRestore()

    waitForText("The Sunken Crown")
    assertEquals("group-1", groupRepository.lastGroupFlowId)
  }

  @Test
  fun personalSpaceSearchOpensEditorAndReturnsToPersonalSpace() {
    val searchViewModel =
        FakeSearchViewModel(
            JDRFile(
                id = "lore-1",
                name = "The Kingdom",
                ownerId = "user-1",
                type = DocumentType.TEXT,
            )
        )
    val loreFile = showAuthenticatedApp(searchViewModel)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(loreFile.name)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Kingdom")
    composeTestRule
        .onNodeWithTag(C.Tag.searchResult(loreFile.id))
        .assertTextContains("Personal Space")
    composeTestRule.onNodeWithTag(C.Tag.searchResult(loreFile.id)).performClick()

    waitForTag(C.Tag.edit_lore_list)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForText(loreFile.name)
  }

  @Test
  fun personalSearchFolderResultOpensTheFolderInThePersonalSpace() {
    val folder =
        JDRFile(
            id = "campaign",
            name = "Campaign",
            ownerId = "user-1",
            type = DocumentType.FOLDER,
        )
    val searchViewModel = FakeSearchViewModel(folder)
    val loreFile = showAuthenticatedApp(searchViewModel, personalFolder = folder)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(folder.name)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Camp")
    composeTestRule.onNodeWithTag(C.Tag.searchResult(folder.id)).performClick()

    // The search closes on the Personal Space, inside the folder: its lore document is listed,
    // and the top bar title and the heading both show the folder name.
    waitForText(loreFile.name)
    composeTestRule.onAllNodesWithTag(C.Tag.search_query).assertCountEquals(0)
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(2)

    // Back goes up to the root, where the folder is a row again.
    Espresso.pressBack()
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(loreFile.name).fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(1)
  }

  @Test
  fun personalSearchFolderResultWithoutThePersonalSpaceUnderItOpensThePersonalSpace() {
    val folder =
        JDRFile(id = "campaign", name = "Campaign", ownerId = "user-1", type = DocumentType.FOLDER)
    val repository = FakeAuthRepository(FakeAuthRepository.TEST_USER)
    val workspaceRepository = FakeWorkspaceRepository(listOf(folder))
    val authViewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    val gameManagementViewModel =
        GameManagementViewModel(
            FakeGroupRepository(),
            repository,
            FakeConnectivityRepository(),
            FakePlannedSessionRepository(),
            FakeNotificationRepository(),
            FakeProfileRepository(),
            FakeRecentGroupsRepository(),
            GroupFilesWorkspaceRepository(),
            FakeImageRepository(),
        )
    val personalSpaceViewModel =
        PersonalSpaceViewModel(
            workspaceRepository,
            repository,
            FakeConnectivityRepository(),
            FakeUserGroupsRepository(),
            FakeImageRepository(),
        )
    val editFileViewModel =
        EditFileViewModel(workspaceRepository, FakeUserGroupsRepository(), FakeAuthRepository())
    val searchViewModel = FakeSearchViewModel(folder)
    // The search is the first screen: there is no Personal Space under it to open the folder in.
    composeTestRule.setContent {
      JDRNexusApp(
          authViewModel = authViewModel,
          gameManagementViewModel = gameManagementViewModel,
          personalSpaceViewModel = personalSpaceViewModel,
          editFileViewModel = editFileViewModel,
          authRepository = repository,
          groupRepository = FakeGroupRepository(),
          workspaceRepository = workspaceRepository,
          personalSearchViewModel = searchViewModel,
          notificationViewModel = FakeNotificationViewModel(),
          connectivityRepository = FakeConnectivityRepository(),
          startDestination = AllRoutes.Search,
      )
    }
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Camp")

    composeTestRule.onNodeWithTag(C.Tag.searchResult(folder.id)).performClick()

    // The Personal Space replaces the search, at its root, where the folder is a row.
    waitForTag(C.Tag.search_open)
    composeTestRule.onAllNodesWithTag(C.Tag.search_query).assertCountEquals(0)
    waitForText(folder.name)
  }

  @Test
  fun homeWithoutGroupsOpensCampaignsFromTheNoGroupButton() {
    val repository = FakeAuthRepository(initialUser = FakeAuthRepository.TEST_USER)
    val authViewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    composeTestRule.setContent {
      JDRNexusApp(
          authViewModel = authViewModel,
          authRepository = repository,
          groupRepository = FakeGroupRepository(),
          workspaceRepository = NavigationWorkspaceRepository(),
          notificationViewModel = FakeNotificationViewModel(),
          connectivityRepository = FakeConnectivityRepository(),
      )
    }

    waitForTag(C.Tag.home_no_group)
    composeTestRule.onNodeWithTag(C.Tag.home_no_group_button).performClick()

    waitForTag(C.Tag.game_management_create_group)
    composeTestRule.onAllNodesWithTag(C.Tag.home_title).assertCountEquals(0)
  }

  @Test
  fun searchBackRestoresThePersonalSpaceFolder() {
    // The folder is the root entry; its lore document appears only inside that folder.
    val folder =
        JDRFile(
            id = "campaign",
            name = "Campaign",
            ownerId = "user-1",
            type = DocumentType.FOLDER,
        )
    val loreFile =
        JDRFile(
            id = "nested-lore",
            name = "The Kingdom",
            ownerId = "user-1",
            personalParentId = folder.id,
            type = DocumentType.TEXT,
        )
    val searchViewModel = FakeSearchViewModel(loreFile)
    showAuthenticatedApp(searchViewModel, personalFolder = folder)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(folder.name)
    composeTestRule.onNodeWithText(folder.name).performClick()
    waitForText(loreFile.name)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Kingdom")
    waitForTag(C.Tag.searchResult(loreFile.id))

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    // The lore document only shows inside the folder, and the top bar title and the heading both
    // show the folder name. At the root, the folder name would appear once, as a row.
    composeTestRule.onNodeWithText(loreFile.name).assertIsDisplayed()
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(2)
  }

  @Test
  fun searchQuerySurvivesActivityRecreation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    val authRepository = FakeAuthRepository()
    val workspaceRepository = FakeWorkspaceRepository(emptyList())
    val groupRepository = FakeGroupRepository()
    val authViewModel = AuthViewModel(authRepository, PendingWritesWorkspaceRepository())
    val personalSpaceViewModel =
        PersonalSpaceViewModel(
            workspaceRepository,
            authRepository,
            FakeConnectivityRepository(),
            FakeUserGroupsRepository(),
            FakeImageRepository(),
        )
    val editFileViewModel =
        EditFileViewModel(workspaceRepository, FakeUserGroupsRepository(), FakeAuthRepository())
    val searchViewModel =
        DocumentSearchViewModel(
            repository = workspaceRepository,
            authRepository = authRepository,
            groupRepository = FakeUserGroupsRepository(),
        )

    // Rotation recreates the UI but retains its ViewModels; this emulates that save/restore cycle.
    restorationTester.setContent {
      JDRNexusApp(
          authViewModel = authViewModel,
          personalSpaceViewModel = personalSpaceViewModel,
          editFileViewModel = editFileViewModel,
          authRepository = authRepository,
          groupRepository = groupRepository,
          workspaceRepository = workspaceRepository,
          personalSearchViewModel = searchViewModel,
          groupSearchViewModel = searchViewModel,
          notificationViewModel = FakeNotificationViewModel(),
          connectivityRepository = FakeConnectivityRepository(),
      )
    }

    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Dragon")

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.search_query).assertTextContains("Dragon")
  }

  @Test
  fun systemBackFromSearchRestoresThePersonalSpaceFolder() {
    // The folder is the root entry; its lore document appears only inside that folder.
    val folder =
        JDRFile(
            id = "system-back-campaign",
            name = "System Back Campaign",
            ownerId = "user-1",
            type = DocumentType.FOLDER,
        )
    val searchResult =
        JDRFile(
            id = "system-back-lore",
            name = "System Back Lore",
            ownerId = "user-1",
            personalParentId = folder.id,
            type = DocumentType.TEXT,
        )
    val searchViewModel = FakeSearchViewModel(searchResult)
    val personalLore = showAuthenticatedApp(searchViewModel, personalFolder = folder)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(folder.name)
    composeTestRule.onNodeWithText(folder.name).performClick()
    waitForText(personalLore.name)
    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("System Back")
    waitForTag(C.Tag.searchResult(searchResult.id))

    Espresso.pressBack()

    // The nested file proves the folder was restored, and its name is now in the title and heading.
    composeTestRule.onNodeWithText(personalLore.name).assertIsDisplayed()
    composeTestRule.onAllNodesWithText(folder.name).assertCountEquals(2)
  }

  /** A soundboard VM that does nothing and records when its owner clears it. */
  private class LifetimeSoundboardViewModel : ViewModel(), SoundboardViewModelInterface {
    var cleared = false
    override val uiState = MutableStateFlow(SoundboardUiState())

    override fun onCleared() {
      cleared = true
    }

    override fun selectPlaylist(playlistId: String) = Unit

    override fun playAmbience(playlistId: String, audioId: String) = Unit

    override fun playPlaylist(playlistId: String) = Unit

    override fun pauseAmbience() = Unit

    override fun stopAmbience() = Unit

    override fun setAmbienceLooping(isLooping: Boolean) = Unit

    override fun toggleSoundEffect(audioId: String) = Unit

    override fun setAmbienceVolume(volume: Float) = Unit

    override fun setSoundEffectVolume(volume: Float) = Unit

    override fun saveVolumes() = Unit

    override fun toggleAmbienceMute() = Unit

    override fun toggleSoundEffectMute() = Unit

    override fun stopAll() = Unit

    override fun setTrackMenuExpanded(isExpanded: Boolean) = Unit

    override fun loadSoundboard(soundboardId: String?) = Unit
  }

  private class NoGamesMapRepository : MapRepository {
    override suspend fun loadGamesNear(location: MapLocation?): List<MapGame> = emptyList()
  }

  private fun loreFile(): JDRFile =
      JDRFile(
          id = "shared-lore",
          name = "Dragon Lore",
          ownerId = "user-1",
          type = DocumentType.TEXT,
          content =
              """{"version":1,"type":"lore","title":"Dragon Lore","sections":[{"sectionID":"history","title":"History","content":"A dragon."}]}""",
          sharedGroupsIds = listOf("group-1"),
          placements =
              mapOf(
                  "group-1" to
                      Placement(
                          folderId = "group-1",
                          isHidden = false,
                      )
              ),
      )

  /**
   * Opens the search of a group workspace holding [result] and [otherFiles], and waits for
   * [result].
   */
  private fun groupWorkspaceSearchStart(result: JDRFile, vararg otherFiles: JDRFile) {
    val groupRepository = groupRepository()

    showApp(
        groupRepository = groupRepository,
        workspaceRepository = NavigationWorkspaceRepository(listOf(result) + otherFiles),
    )
    signInAndOpenCampaigns()

    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()
    waitForText("The Sunken Crown")

    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Dragon")
    waitForTag(C.Tag.searchResult(result.id))
  }

  @Test
  fun gameMasterPlayOpensTheirGameScreenAndStartsTheGame() {
    val gameRepository = NavigationGameSessionRepository()
    openGameFromPlay(gameMasterId = "user-1", gameRepository = gameRepository)

    waitForTag(C.Tag.game_gm_start_game)
    waitForText("The Sunken Crown")
    composeTestRule.onAllNodesWithTag(C.Tag.game_player_back).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_start_game).performClick()
    waitForTag(C.Tag.game_gm_game_in_progress)

    assertEquals("group-1", gameRepository.lastSavedGroupId)
    assertTrue(gameRepository.session.value.isGameStarted)
  }

  @Test
  fun backFromGameMasterScreenReturnsToCampaigns() {
    openGameFromPlay(gameMasterId = "user-1")
    waitForTag(C.Tag.shared_back_button)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertBackOnCampaigns(C.Tag.game_gm_start_game)
  }

  @Test
  fun gameMasterDiceSaveRollsForTheGroupAndReturnToTheGameScreen() {
    val diceRepository = FakeDiceRepository()
    openGameFromPlay(gameMasterId = "user-1", diceRepository = diceRepository)
    waitForTag(C.Tag.game_gm_dice)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_dice).performClick()
    waitForTag(C.Tag.dice_offline_screen)
    rollTheDice()
    Espresso.pressBack()

    waitForTag(C.Tag.game_gm_start_game)
    assertEquals(listOf(GAME_GROUP_ID), diceRepository.savedRolls.map { (groupId, _) -> groupId })
  }

  @Test
  fun groupRollThatCannotBeSavedShowsTheError() {
    val diceRepository =
        FakeDiceRepository().apply {
          saveResult = Result.failure(IllegalStateException("Permission denied"))
        }
    openGameFromPlay(gameMasterId = "user-1", diceRepository = diceRepository)
    waitForTag(C.Tag.game_gm_dice)
    composeTestRule.onNodeWithTag(C.Tag.game_gm_dice).performClick()
    waitForTag(C.Tag.dice_offline_screen)

    rollTheDice()

    waitForTag(C.Tag.dice_offline_error)
    // The die keeps the face of the roll that could not be saved: before any roll it shows no
    // number, so this fails if the failed save cleared the result.
    val (_, unsavedRoll) = diceRepository.savedRolls.single()
    composeTestRule
        .onNodeWithTag(C.Tag.dice_offline_result)
        .assertTextEquals(unsavedRoll.rawValue.toString())
  }

  @Test
  fun gameMasterCampaignsTabReturnsToCampaigns() {
    openGameFromPlay(gameMasterId = "user-1")
    waitForTag(C.Tag.game_gm_start_game)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    assertBackOnCampaigns(C.Tag.game_gm_start_game)
  }

  @Test
  fun gameMasterSoundboardIconOpensTheListWhenNoBoardIsLoaded() {
    openGameFromPlay(gameMasterId = "user-1")
    waitForTag(C.Tag.game_gm_soundboard)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_soundboard).performClick()

    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_dice).assertCountEquals(0)
    Espresso.pressBack()
    waitForTag(C.Tag.game_gm_dice)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_empty).assertCountEquals(0)
  }

  @Test
  fun gameMasterSoundboardIconResumesTheLoadedBoard() {
    playTavernThenReturnHome(gameMasterId = "user-1")
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.play_button)
    composeTestRule.onNodeWithTag(C.Tag.play_button).performClick()
    waitForTag(C.Tag.game_gm_soundboard)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_soundboard).performClick()

    waitForTag(C.Tag.soundboard_content)
    scrollToTag(C.Tag.soundboard_content, C.Tag.soundboardEffect("bell"))
    composeTestRule.onNodeWithTag(C.Tag.soundboardEffect("bell")).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_content).assertCountEquals(0)
    Espresso.pressBack()
    waitForTag(C.Tag.game_gm_dice)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
  }

  @Test
  fun homeMicOpensTheSoundboardListAndBackReturnsHome() {
    showApp()
    signIn()

    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_open_list).assertCountEquals(0)
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_empty).assertCountEquals(0)
  }

  @Test
  fun homeClickResumesTheOpenedBoardAndBackReturnsHome() {
    playTavernThenReturnHome()

    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_content)
    scrollToTag(C.Tag.soundboard_content, C.Tag.soundboardEffect("bell"))
    composeTestRule.onNodeWithTag(C.Tag.soundboardEffect("bell")).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_content).assertCountEquals(0)
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
  }

  @Test
  fun homeClickOpensTheListWhenTheCurrentBoardWasDeleted() {
    val repository = playTavernThenReturnHome()
    // Home's playback ViewModel still observes the board: it forgets it once it is deleted.
    composeTestRule.runOnIdle { repository.boards.value = listOf(dungeon) }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()

    waitForTag(C.Tag.soundboardListItem(dungeon.id))
    composeTestRule.onAllNodesWithTag(C.Tag.soundboardListItem(tavern.id)).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_open_list).assertCountEquals(0)
  }

  @Test
  fun listIconFromListOpenedPlaybackReturnsToThatList() {
    openSoundboardList(tavern, dungeon)
    openBoardFromList(dungeon.id)
    waitForTag(C.Tag.soundboard_content)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_open_list).performClick()
    waitForTag(C.Tag.soundboard_list_content)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
    // Back leaves Home's only list entry: a second list pushed over the playback would return
    // to the playback instead.
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_content).assertCountEquals(0)
  }

  @Test
  fun listIconFromResumedPlaybackReplacesItAndBackReturnsHome() {
    playTavernThenReturnHome()
    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_content)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_open_list).performClick()
    waitForTag(C.Tag.soundboardListItem(tavern.id))
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
  }

  @Test
  fun soundboardPlaybackOpenedFromTheListLivesOnHome() {
    openSoundboardList(tavern, playbackFactory = soundboardFactory)

    repeat(2) {
      openBoardFromList(tavern.id)
      waitForTag(C.Tag.soundboard_loading)
      backFromPlaybackToHome()
      composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    }

    composeTestRule.runOnIdle {
      assertEquals(1, soundboardViewModels.size)
      assertFalse(soundboardViewModels.single().cleared)
    }
  }

  @Test
  fun soundboardStopsAtLogout() {
    openSoundboardList(tavern, playbackFactory = soundboardFactory)
    openBoardFromList(tavern.id)
    waitForTag(C.Tag.soundboard_loading)
    backFromPlaybackToHome()
    waitForTag(C.Tag.home_logout)

    composeTestRule.onNodeWithTag(C.Tag.home_logout).performClick()

    waitForTag(C.Tag.sign_in_email)
    composeTestRule.runOnIdle { assertTrue(soundboardViewModels.single().cleared) }
  }

  @Test
  fun emptySoundboardListNewOpensANewDraftAndBackReturnsToTheList() {
    // Exercise the default list and editor ViewModel factories against the empty local database.
    showApp(soundboardListViewModelFactory = null)
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_list_empty)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_new).assertIsDisplayed().performClick()
    waitForTag(C.Tag.soundboard_edit_name)

    assertSoundboardDraftName("")
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertDoesNotExist()
  }

  @Test
  fun systemBackWhileEditorIsOpeningReturnsToTheList() {
    openSoundboardList()
    waitForTag(C.Tag.soundboard_list_empty)

    with(composeTestRule.mainClock) {
      autoAdvance = false
      try {
        composeTestRule.onNodeWithTag(C.Tag.soundboard_list_new).performClick()
        advanceTimeBy(64)
        composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertExists()
        Espresso.pressBack()
      } finally {
        autoAdvance = true
      }
    }

    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_loading).assertDoesNotExist()
  }

  @Test
  fun openingABoardFromTheListShowsItsPlaybackAndBackReturnsToTheList() {
    openSoundboardList(tavern, dungeon)

    openBoardFromList(dungeon.id)

    waitForTag(C.Tag.soundboard_content)
    scrollToTag(C.Tag.soundboard_content, C.Tag.soundboardEffect("door"))
    composeTestRule.onNodeWithTag(C.Tag.soundboardEffect("door")).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.soundboardEffect("bell")).assertCountEquals(0)
    Espresso.pressBack()
    waitForTag(C.Tag.soundboardListItem(dungeon.id))
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_content).assertCountEquals(0)
  }

  @Test
  fun listEditOpensThatBoardsExactDraft() {
    openSoundboardList(tavern, dungeon)
    waitForTag(C.Tag.soundboardListEdit(tavern.id))

    composeTestRule.onNodeWithTag(C.Tag.soundboardListEdit(tavern.id)).performClick()
    waitForTag(C.Tag.soundboard_edit_name)

    assertSoundboardDraftName("Tavern")
  }

  @Test
  fun confirmingADeletionFromTheListRemovesItsCard() {
    val repository = openSoundboardList(tavern, dungeon)
    waitForTag(C.Tag.soundboardListDelete(dungeon.id))
    scrollToTag(C.Tag.soundboard_list_content, C.Tag.soundboardListDelete(dungeon.id))
    composeTestRule.onNodeWithTag(C.Tag.soundboardListDelete(dungeon.id)).performClick()
    waitForTag(C.Tag.soundboard_list_delete_confirm)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_delete_confirm).performClick()

    waitForTagToDisappear(C.Tag.soundboardListItem(dungeon.id))
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_delete_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.soundboardListItem(tavern.id)).assertIsDisplayed()
    assertEquals(listOf(tavern), repository.boards.value)
  }

  @Test
  fun editingFirstSavedSoundboardOpensItsExactDraft() {
    openPlaybackWithSoundboards(tavern, dungeon)
    waitForTag(C.Tag.soundboard_content)

    scrollToTag(C.Tag.soundboard_content, C.Tag.soundboard_edit)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit).assertIsDisplayed().performClick()
    waitForTag(C.Tag.soundboard_edit_name)

    assertSoundboardDraftName("Tavern")
  }

  @Test
  fun editingSavedSoundboardWithoutSoundsOpensItsExistingDraft() {
    openPlaybackWithSoundboards(Soundboard("saved-empty", "Quiet Camp"))
    waitForTag(C.Tag.soundboard_empty)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit).assertIsDisplayed().performClick()
    waitForTag(C.Tag.soundboard_edit_name)

    assertSoundboardDraftName("Quiet Camp")
  }

  @Test
  fun listAddOpensANewDraftAndSavingReturnsToTheListWithItsCard() {
    val repository = openSoundboardList(dungeon)
    waitForTag(C.Tag.soundboard_list_add)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_add).performClick()
    waitForTag(C.Tag.soundboard_edit_name)
    assertSoundboardDraftName("")
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).performTextReplacement("Campfire")
    scrollToTag(C.Tag.soundboard_edit_content, C.Tag.soundboard_edit_save)

    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_save).assertIsEnabled().performClick()

    waitForTag(C.Tag.soundboardListItem("new-board"))
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertDoesNotExist()
    assertEquals(listOf(dungeon, Soundboard("new-board", "Campfire")), repository.boards.value)
  }

  @Test
  fun editorHomeTabLeavesOnlyAfterDiscardConfirmation() {
    val repository = openNewSoundboardDraft("Unsaved Campfire")
    val homeTab = composeTestRule.onNodeWithTag(C.Tag.bottomTab("home"))

    homeTab.performClick()
    waitForTag(C.Tag.soundboard_edit_discard_cancel)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_cancel).performClick()
    assertSoundboardDraftName("Unsaved Campfire")

    homeTab.performClick()
    waitForTag(C.Tag.soundboard_edit_discard_confirm)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_discard_confirm).performClick()

    waitForTag(C.Tag.home_soundboard_button)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertDoesNotExist()
    assertEquals(emptyList<Soundboard>(), repository.boards.value)
  }

  @Test
  fun editorFilesTabClosesTheCleanEditorAndBackReturnsHome() {
    openSoundboardList()
    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_new).performClick()
    waitForTag(C.Tag.soundboard_edit_name)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    waitForText(PERSONAL_SPACE_TITLE)
    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).assertDoesNotExist()
  }

  @Test
  fun homeTabFromSoundboardListReturnsHome() {
    openSoundboardFromHome()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()

    waitForTag(C.Tag.home_title)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_empty).assertCountEquals(0)
  }

  @Test
  fun filesTabFromSoundboardListOpensFiles() {
    openSoundboardFromHome()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    waitForText(PERSONAL_SPACE_TITLE)
  }

  @Test
  fun campaignsTabFromSoundboardListOpensCampaigns() {
    showApp(groupRepository = groupRepository())
    signIn()

    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    waitForTag(C.Tag.play_button)
    composeTestRule.onAllNodesWithTag(C.Tag.soundboard_list_empty).assertCountEquals(0)
  }

  @Test
  fun rapidPlayTapsOpenOneGameScreen() {
    showGameApp(gameMasterId = "user-1")
    signInAndOpenCampaigns()
    waitForTag(C.Tag.play_button)

    composeTestRule.onNodeWithTag(C.Tag.play_button).performTouchInput { repeat(10) { click() } }
    waitForTag(C.Tag.game_gm_start_game)
    Espresso.pressBack()

    assertBackOnCampaigns(C.Tag.game_gm_start_game)
  }

  @Test
  fun playerPlayOpensTheirGameScreenAndBackReturnsToCampaigns() {
    openGameFromPlay(gameMasterId = "gm-1")

    waitForTag(C.Tag.game_player_back)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_start_game).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.game_player_back).performClick()

    assertBackOnCampaigns(C.Tag.game_player_back)
  }

  @Test
  fun playerWorkspaceButtonOpensTheGroupWorkspace() {
    openGameFromPlay(gameMasterId = "gm-1")
    waitForTag(C.Tag.game_player_workspace)

    composeTestRule.onNodeWithTag(C.Tag.game_player_workspace).performClick()

    waitForTagToDisappear(C.Tag.game_player_workspace)
    waitForText("The Sunken Crown")
  }

  @Test
  fun playerStatOpensTheGroupDiceWithItsModifierAndReturnsToTheGameScreen() {
    val strengthRoll = C.Tag.gamePlayerStatRoll("strength")
    val diceRepository = FakeDiceRepository()
    openGameFromPlay(
        gameMasterId = "gm-1",
        workspaceRepository = NavigationWorkspaceRepository(listOf(playerCharacterFile())),
        diceRepository = diceRepository,
    )
    waitForTag(C.Tag.game_player_character_name)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(strengthRoll))
    composeTestRule.onNodeWithTag(strengthRoll).performClick()
    waitForTag(C.Tag.dice_offline_screen)
    composeTestRule
        .onNodeWithTag(C.Tag.dice_offline_modifier_value)
        .assertTextEquals(formatModifier(HERO_STRENGTH))
    // The player can still change the modifier given by the stat before rolling.
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_modifier_increase).performClick()
    rollTheDice()
    Espresso.pressBack()

    waitForTag(C.Tag.game_player_back)
    assertEquals(
        listOf(GAME_GROUP_ID to HERO_STRENGTH + 1),
        diceRepository.savedRolls.map { (groupId, roll) -> groupId to roll.modifier },
    )
  }

  @Test
  fun playerCampaignsTabReturnsToCampaigns() {
    openGameFromPlay(gameMasterId = "gm-1")
    waitForTag(C.Tag.game_player_back)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    assertBackOnCampaigns(C.Tag.game_player_back)
  }

  @Test
  fun manageGroupOpensTheGroupManagementScreenAndBackReturnsToCampaigns() {
    openGroupManagement(groupRepository("user-1"))

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertBackOnCampaigns(C.Tag.group_management_delete)
  }

  @Test
  fun deletingTheGroupReturnsToCampaigns() {
    val groupRepository = groupRepository("user-1")
    openGroupManagement(groupRepository)

    composeTestRule.onNodeWithTag(C.Tag.group_management_delete).performClick()
    composeTestRule.onNodeWithTag(C.Tag.group_management_confirm).performClick()

    assertBackOnCampaigns(C.Tag.group_management_delete)
    assertEquals("group-1", groupRepository.deletedGroupId)
  }

  // ==========================================
  // RECENT GROUPS ON HOME
  // ==========================================

  /** Opens Home with [recent] as the groups "user-1" opened, over the [twelveCampGroups]. */
  private fun showHomeWithRecentGroups(
      recent: Map<String, List<String>> = mapOf("user-1" to listOf("g11", "g10", "g9"))
  ) {
    showApp(
        groupRepository = FakeUserGroupsRepository(mapOf("user-1" to twelveCampGroups)),
        recentGroupsRepository = FakeRecentGroupsRepository(recent),
        gameSessionRepository = NavigationGameSessionRepository(),
    )
    signIn()
    waitForTag(C.Tag.recentGroupRow("g11"))
  }

  private fun manageFromHome(groupId: String) {
    composeTestRule.onNodeWithTag(C.Tag.recentGroupManage(groupId)).performClick()
    waitForTag(C.Tag.play_button)
  }

  @Test
  fun manageOpensCampaignsOnThatGroupsHighlightedCard() {
    showHomeWithRecentGroups()

    manageFromHome("g10")

    // The border fades within two seconds, which waiting for it would let pass: the screen test
    // covers it.
    waitForText("Camp 10")
    composeTestRule.onNodeWithText("Camp 10").assertIsDisplayed()
    // Group 9 may be composed just above the screen, but it is not visible.
    composeTestRule.onNodeWithText("Camp 09").assertIsNotDisplayed()
    composeTestRule.onAllNodesWithText("Camp 01").assertCountEquals(0)
  }

  @Test
  fun homeListsTheRecentGroupsOfTheSignedInAccountOnly() {
    showHomeWithRecentGroups(mapOf("user-1" to listOf("g11"), "someone-else" to listOf("g12")))

    // The opened group first, then the others in the Campaigns order.
    composeTestRule.onNodeWithTag(C.Tag.recentGroupRow("g1")).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.recentGroupRow("g2")).assertExists()
    composeTestRule.onAllNodesWithTag(C.Tag.recentGroupRow("g12")).assertCountEquals(0)
  }

  @Test
  fun backFromManageReturnsToHomeWithTheGroupFirst() {
    showHomeWithRecentGroups()
    manageFromHome("g9")
    // The first visit opens the help, which would take the Back press.
    waitForTag(C.Tag.help_sheet)
    closeHelpWithGotIt()

    Espresso.pressBack()

    waitForTag(C.Tag.home_title)
    waitForTag(C.Tag.recentGroupRow("g9"))
    assertTrue(
        composeTestRule.bounds(C.Tag.recentGroupRow("g9")).top <
            composeTestRule.bounds(C.Tag.recentGroupRow("g11")).top
    )
  }

  @Test
  fun playingACampaignOutsideTheRecentListMovesItToTheTop() {
    openCampaignFromRecentGroupsTest(C.Tag.play_button)
    waitForTag(C.Tag.game_gm_start_game)
    returnFromCampaignAndCheckRecentOrder()
  }

  @Test
  fun enteringAWorkspaceOutsideTheRecentListMovesItToTheTop() {
    openCampaignFromRecentGroupsTest(C.Tag.enter_workspace_button)
    waitForTagToDisappear(C.Tag.enter_workspace_button)
    returnFromCampaignAndCheckRecentOrder()
  }

  private fun openCampaignFromRecentGroupsTest(actionTag: String) {
    showHomeWithRecentGroups()
    composeTestRule.onNodeWithTag(C.Tag.recentGroupRow("g1")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    waitForTag(C.Tag.help_sheet)
    closeHelpWithGotIt()
    composeTestRule.onAllNodesWithTag(actionTag)[0].performClick()
  }

  private fun returnFromCampaignAndCheckRecentOrder() {
    Espresso.pressBack()
    waitForTag(C.Tag.play_button)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    waitForTag(C.Tag.recentGroupRow("g1"))
    assertTrue(
        composeTestRule.bounds(C.Tag.recentGroupRow("g1")).top <
            composeTestRule.bounds(C.Tag.recentGroupRow("g11")).top
    )
  }

  @Test
  fun campaignsTabAfterManageOpensAtTheTop() {
    showHomeWithRecentGroups()
    manageFromHome("g10")
    waitForText("Camp 10")
    composeTestRule.onAllNodesWithText("Camp 01").assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    waitForText("Camp 01")
    composeTestRule.onNodeWithText("Camp 01").assertIsDisplayed()
  }

  @Test
  fun aPlayerOpensTheGroupMembersAndBackReturnsToCampaigns() {
    openGroupManagement(groupRepository("gm-1"))

    composeTestRule.onNodeWithText("Group members").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.group_management_delete).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertBackOnCampaigns(C.Tag.groupManagementMember("user-1"))
  }

  @Test
  fun campaignsTabOnTheGroupMembersScreenReturnsToCampaigns() {
    openGroupManagement(groupRepository("gm-1"))

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    assertBackOnCampaigns(C.Tag.groupManagementMember("user-1"))
  }

  @Test
  fun theGroupMembersScreenNamesTheMembersByTheirProfile() {
    val profiles = FakeProfileRepository()
    profiles.savedProfiles = mapOf("gm-1" to UserProfile(userId = "gm-1", username = "Morgane"))

    openGroupManagement(groupRepository("gm-1"), profiles)

    composeTestRule.onNodeWithText("Morgane").assertIsDisplayed()
  }

  @Test
  fun planSessionOpensThePlanningScreenOfTheGroupAndBackReturnsToCampaigns() {
    showApp(groupRepository = groupRepository("user-1"))
    signInAndOpenCampaigns()
    waitForTag(C.Tag.plan_session_button)

    composeTestRule.onNodeWithTag(C.Tag.plan_session_button).performScrollTo().performClick()
    waitForTag(C.Tag.plan_session_save)
    composeTestRule.onNodeWithText("Plan session").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertBackOnCampaigns(C.Tag.plan_session_save)
  }

  @Test
  fun cancellingThePlannedSessionReturnsToCampaignsWithoutIt() {
    val sessions = FakePlannedSessionRepository()
    runBlocking {
      sessions.saveNextSession(
          plannedSession("group-1", dateTime = LocalDateTime.now().plusDays(7))
      )
    }
    showApp(groupRepository = groupRepository("user-1"), plannedSessionRepository = sessions)
    signInAndOpenCampaigns()
    waitForTag(C.Tag.group_next_session)

    composeTestRule.onNodeWithTag(C.Tag.plan_session_button).performScrollTo().performClick()
    waitForTag(C.Tag.plan_session_cancel)
    composeTestRule.onNodeWithTag(C.Tag.plan_session_cancel).performClick()
    composeTestRule.onNodeWithTag(C.Tag.plan_session_confirm_cancel).performClick()

    assertBackOnCampaigns(C.Tag.plan_session_cancel)
    assertEquals(1, sessions.cancelCalls)
    waitForTagToDisappear(C.Tag.group_next_session)
  }

  /**
   * Signs in as `user-1`, opens Campaigns and taps the members button of the only group's card
   * ("Manage group" for its Game Master, "See group members" for a player).
   */
  private fun openGroupManagement(
      groupRepository: NavigationGroupRepository,
      profileRepository: FakeProfileRepository = FakeProfileRepository(),
  ) {
    showApp(groupRepository = groupRepository, profileRepository = profileRepository)
    signInAndOpenCampaigns()
    waitForTag(C.Tag.group_members_button)
    composeTestRule.onNodeWithTag(C.Tag.group_members_button).performClick()
    waitForTag(C.Tag.groupManagementMember("user-1"))
  }

  @Test
  fun campaignsTabInAWorkspaceOpenedFromThePlayerScreenReturnsToCampaigns() {
    openGameFromPlay(gameMasterId = "gm-1")
    waitForTag(C.Tag.game_player_workspace)
    composeTestRule.onNodeWithTag(C.Tag.game_player_workspace).performClick()
    waitForTagToDisappear(C.Tag.game_player_workspace)
    waitForText("The Sunken Crown")

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()

    assertBackOnCampaigns(C.Tag.game_player_back)
  }

  @Test
  fun gameMasterHomeTabReturnsHome() =
      assertGameTabOpens("user-1", C.Tag.game_gm_start_combat, C.Tag.bottomTab("home")) {
        waitForTag(C.Tag.home_title)
      }

  @Test
  fun gameMasterFilesTabOpensPersonalSpace() =
      assertGameTabOpens("user-1", C.Tag.game_gm_start_combat, C.Tag.bottomTab("files")) {
        waitForText(PERSONAL_SPACE_TITLE)
      }

  @Test
  fun gameMasterMapTabOpensTheMap() =
      assertGameTabOpens("user-1", C.Tag.game_gm_start_combat, C.Tag.bottomTab("map")) {
        waitForTag(C.Tag.map_screen)
      }

  @Test
  fun playerHomeTabReturnsHome() =
      assertGameTabOpens(
          "gm-1",
          C.Tag.game_player_back,
          C.Tag.bottomTab("home"),
      ) {
        waitForTag(C.Tag.home_title)
      }

  @Test
  fun playerFilesTabOpensPersonalSpace() =
      assertGameTabOpens(
          "gm-1",
          C.Tag.game_player_back,
          C.Tag.bottomTab("files"),
      ) {
        waitForText(PERSONAL_SPACE_TITLE)
      }

  @Test
  fun playerMapTabOpensTheMap() =
      assertGameTabOpens(
          "gm-1",
          C.Tag.game_player_back,
          C.Tag.bottomTab("map"),
      ) {
        waitForTag(C.Tag.map_screen)
      }

  /**
   * Opens the game screen of the group led by [gameMasterId] as `user-1`, taps [tabTag], runs
   * [waitForDestination] and checks the game screen (found by [gameScreenTag]) is no longer shown.
   * The Map screen reads its games from [NoGamesMapRepository] instead of Firestore.
   */
  private fun assertGameTabOpens(
      gameMasterId: String,
      gameScreenTag: String,
      tabTag: String,
      waitForDestination: () -> Unit,
  ) {
    val defaultMapRepository = MapRepositoryProvider.mapRepository
    MapRepositoryProvider.mapRepository = NoGamesMapRepository()
    markMapHelpSeen()
    try {
      openGameFromPlay(gameMasterId)
      waitForTag(gameScreenTag)

      composeTestRule.onNodeWithTag(tabTag).performClick()

      waitForDestination()
      composeTestRule.onAllNodesWithTag(gameScreenTag).assertCountEquals(0)
    } finally {
      MapRepositoryProvider.mapRepository = defaultMapRepository
    }
  }

  private fun showGameApp(
      gameMasterId: String,
      gameRepository: NavigationGameSessionRepository = NavigationGameSessionRepository(),
      workspaceRepository: NavigationWorkspaceRepository = NavigationWorkspaceRepository(),
      diceRepository: FakeDiceRepository = FakeDiceRepository(),
  ) {
    showApp(
        groupRepository = groupRepository(gameMasterId),
        workspaceRepository = workspaceRepository,
        gameSessionRepository = gameRepository,
        diceRepository = diceRepository,
    )
  }

  /** Signs in as `user-1` and taps Play on the only group, led by [gameMasterId]. */
  private fun openGameFromPlay(
      gameMasterId: String,
      gameRepository: NavigationGameSessionRepository = NavigationGameSessionRepository(),
      workspaceRepository: NavigationWorkspaceRepository = NavigationWorkspaceRepository(),
      diceRepository: FakeDiceRepository = FakeDiceRepository(),
  ) {
    showGameApp(gameMasterId, gameRepository, workspaceRepository, diceRepository)
    signInAndOpenCampaigns()
    waitForTag(C.Tag.play_button)
    composeTestRule.onNodeWithTag(C.Tag.play_button).performClick()
  }

  private fun assertBackOnCampaigns(gameScreenTag: String) {
    waitForTag(C.Tag.play_button)
    composeTestRule.onAllNodesWithTag(gameScreenTag).assertCountEquals(0)
  }

  /**
   * Goes through the [pageCount] pages of the open help sheet and closes it with "Got it". By
   * default, the pages of the Campaigns help.
   */
  private fun closeHelpWithGotIt(pageCount: Int = campaignHelpPages().size) {
    repeat(pageCount - 1) { composeTestRule.onNodeWithTag(C.Tag.help_next).performClick() }
    composeTestRule.onNodeWithTag(C.Tag.help_done).performClick()
    waitForTagToDisappear(C.Tag.help_sheet)
  }

  /**
   * Records the Map help as seen by [FakeAuthRepository.TEST_USER], so a test that opens the Map
   * does not get its first-visit sheet.
   */
  private fun markMapHelpSeen() = runBlocking {
    HelpSeenRepositorySharedPreferences(
            ApplicationProvider.getApplicationContext(),
            FakeAuthRepository(FakeAuthRepository.TEST_USER),
        )
        .markSeen(MAP_HELP_TOPIC)
  }

  /** Taps Roll on the open dice screen and waits for the roll, and its save, to finish. */
  private fun rollTheDice() {
    composeTestRule.onNodeWithTag(C.Tag.dice_offline_roll).performClick()
    composeTestRule.waitForIdle()
  }

  private fun waitForTagToDisappear(tag: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }

  private fun playerCharacterFile() =
      JDRFile(
          id = "hero-sheet",
          ownerId = "user-1",
          type = DocumentType.CHARACTER,
          content =
              JDRFileJsonCodec.serializeCharacter(
                  CharacterFile(
                      name = "Hero",
                      stats =
                          listOf(CharacterStat("strength", "Strength", HERO_STRENGTH.toDouble())),
                      actions = emptyList(),
                      hp = CharacterHealthPoints(current = 10, max = 20),
                  )
              ),
          sharedGroupsIds = listOf(GAME_GROUP_ID),
          placements = mapOf(GAME_GROUP_ID to Placement(GAME_GROUP_ID, false)),
      )

  private fun showApp(
      repository: AuthRepository = FakeAuthRepository(),
      groupRepository: GroupRepository? = null,
      workspaceRepository: WorkspaceRepository = NavigationWorkspaceRepository(),
      gameSessionRepository: NavigationGameSessionRepository? = null,
      diceRepository: FakeDiceRepository = FakeDiceRepository(),
      connectivityRepository: FakeConnectivityRepository = FakeConnectivityRepository(),
      profileViewModel: RecordingProfileViewModel? = RecordingProfileViewModel(),
      authViewModel: AuthViewModel? = AuthViewModel(repository, PendingWritesWorkspaceRepository()),
      soundboardViewModelFactory: ViewModelProvider.Factory? = soundboardFactory,
      // An empty list by default, so the tests never reach the local database unless they ask.
      soundboardListViewModelFactory: ViewModelProvider.Factory? =
          soundboardListFactory(NavigationSoundboardRepository(emptyList()), repository),
      personalSpaceViewModel: PersonalSpaceViewModel? = null,
      personalSearchViewModel: DocumentSearchInterfaceVM? = null,
      profileRepository: FakeProfileRepository = FakeProfileRepository(),
      soundboardEditViewModelFactory: ViewModelProvider.Factory? = null,
      plannedSessionRepository: FakePlannedSessionRepository = FakePlannedSessionRepository(),
      imageRepository: FakeImageRepository? = null,
      recentGroupsRepository: RecentGroupsRepository = FakeRecentGroupsRepository(),
      groupToOpen: String? = null,
      onGroupOpened: () -> Unit = {},
      lifecycleOwner: TestScreenLifecycleOwner? = null,
      startDestination: AllRoutes? = null,
  ) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) {
      checkNotNull(FirebaseApp.initializeApp(context))
    }
    val editFileViewModel =
        EditFileViewModel(
            workspaceRepository = workspaceRepository,
            // Without a group repository the editor never treats a group file as editable.
            groupRepository = groupRepository ?: FakeUserGroupsRepository(),
            authRepository = repository,
        )
    composeTestRule.setContent {
      // Cleared once handled, as MainActivity does.
      var pendingGroup by remember { mutableStateOf(groupToOpen) }
      // The 3D die cannot render under Robolectric: the dice screen draws the flat one instead.
      CompositionLocalProvider(
          LocalDieView provides FlatDieView,
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
      ) {
        JDRNexusApp(
            authViewModel = authViewModel,
            authRepository = repository,
            groupRepository = groupRepository,
            workspaceRepository = workspaceRepository,
            editFileViewModel = editFileViewModel,
            gameSessionRepository = gameSessionRepository,
            diceRepository = diceRepository,
            notificationViewModel = FakeNotificationViewModel(),
            connectivityRepository = connectivityRepository,
            profileViewModel = profileViewModel,
            soundboardViewModelFactory = soundboardViewModelFactory,
            soundboardListViewModelFactory = soundboardListViewModelFactory,
            personalSpaceViewModel = personalSpaceViewModel,
            personalSearchViewModel = personalSearchViewModel,
            profileRepository = profileRepository,
            soundboardEditViewModelFactory = soundboardEditViewModelFactory,
            plannedSessionRepository = plannedSessionRepository,
            imageRepository = imageRepository,
            recentGroupsRepository = recentGroupsRepository,
            startDestination = startDestination,
            groupToOpen = pendingGroup,
            onGroupOpened = {
              pendingGroup = null
              onGroupOpened()
            },
        )
      }
    }
  }

  /** Signs in with the fake account and waits for Home. */
  private fun signIn() {
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)
  }

  /** Shows the app, signs in and opens the empty soundboard list with Home's mic button. */
  private fun openSoundboardFromHome() {
    showApp()
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    waitForTag(C.Tag.soundboard_list_empty)
  }

  private fun soundboardListFactory(repository: SoundboardRepository, auth: AuthRepository) =
      viewModelFactory {
        initializer<ViewModel> { SoundboardListViewModel(repository, auth) }
      }

  /**
   * Opens the soundboard list over a test-owned copy of the account's saved boards. The playback
   * screen uses [playbackFactory], or a real ViewModel over the same boards when it is null. With a
   * [gameMasterId], the account also has the game group led by them, as in [showGameApp].
   */
  private fun openSoundboardList(
      vararg boards: Soundboard,
      playbackFactory: ViewModelProvider.Factory? = null,
      gameMasterId: String? = null,
  ): NavigationSoundboardRepository {
    val auth = FakeAuthRepository()
    val repository = NavigationSoundboardRepository(boards.toList())
    val player =
        object : SoundboardPlayer {
          override fun create(
              audio: AudioFile,
              onEvent: (SoundboardPlayer.Event) -> Unit,
          ): SoundboardPlayer.Playback = error("Navigation tests do not start audio")
        }
    showApp(
        repository = auth,
        groupRepository = gameMasterId?.let { groupRepository(it) },
        gameSessionRepository = gameMasterId?.let { NavigationGameSessionRepository() },
        soundboardViewModelFactory =
            playbackFactory
                ?: viewModelFactory {
                  initializer<ViewModel> { SoundboardViewModel(repository, player, auth) }
                },
        soundboardListViewModelFactory = soundboardListFactory(repository, auth),
        soundboardEditViewModelFactory =
            viewModelFactory {
              initializer<ViewModel> { SoundboardEditViewModel(repository, auth) }
            },
    )
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    return repository
  }

  /** Taps the open arrow of the listed board with [soundboardId]. */
  private fun openBoardFromList(soundboardId: String) {
    waitForTag(C.Tag.soundboardListOpen(soundboardId))
    scrollToTag(C.Tag.soundboard_list_content, C.Tag.soundboardListOpen(soundboardId))
    composeTestRule.onNodeWithTag(C.Tag.soundboardListOpen(soundboardId)).performClick()
  }

  /** Leaves the playback screen for the list, then the list for Home, with system back. */
  private fun backFromPlaybackToHome() {
    Espresso.pressBack()
    waitForTag(C.Tag.soundboard_list_content)
    Espresso.pressBack()
    waitForTag(C.Tag.home_title)
  }

  /**
   * Plays [tavern] from a list that also holds [dungeon], over a real playback ViewModel, then
   * returns Home, whose Soundboard button now resumes [tavern]. [gameMasterId] is passed to
   * [openSoundboardList].
   */
  private fun playTavernThenReturnHome(
      gameMasterId: String? = null
  ): NavigationSoundboardRepository {
    val repository = openSoundboardList(tavern, dungeon, gameMasterId = gameMasterId)
    openBoardFromList(tavern.id)
    waitForTag(C.Tag.soundboard_content)
    backFromPlaybackToHome()
    return repository
  }

  /** Opens the playback screen of the first of [boards] from the soundboard list. */
  private fun openPlaybackWithSoundboards(vararg boards: Soundboard) {
    openSoundboardList(*boards)
    openBoardFromList(boards.first().id)
  }

  private fun openNewSoundboardDraft(name: String): NavigationSoundboardRepository {
    val repository = openSoundboardList()
    waitForTag(C.Tag.soundboard_list_empty)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_list_new).performClick()
    waitForTag(C.Tag.soundboard_edit_name)
    composeTestRule.onNodeWithTag(C.Tag.soundboard_edit_name).performTextReplacement(name)
    return repository
  }

  private fun assertSoundboardDraftName(name: String) {
    composeTestRule
        .onNodeWithTag(C.Tag.soundboard_edit_name)
        .assertIsDisplayed()
        .assert(hasEditableText(name))
  }

  /** Keeps the account's saved boards in creation order and emits changes to both screens. */
  private class NavigationSoundboardRepository(initialBoards: List<Soundboard>) :
      SoundboardRepository {
    val boards = MutableStateFlow(initialBoards)

    override fun getNewSoundboardId(): String = "new-board"

    override fun observeSoundboards(userId: String): Flow<List<Soundboard>> = boards

    override fun observeSoundboard(userId: String, soundboardId: String): Flow<Soundboard?> =
        boards.map { saved ->
          saved.firstOrNull { it.id == soundboardId }
        }

    override suspend fun saveSoundboard(userId: String, soundboard: Soundboard): Result<Unit> {
      val saved = boards.value
      boards.value =
          if (saved.none { it.id == soundboard.id }) saved + soundboard
          else saved.map { if (it.id == soundboard.id) soundboard else it }
      return Result.success(Unit)
    }

    override suspend fun saveVolumes(
        userId: String,
        soundboardId: String,
        ambienceVolume: Float,
        effectsVolume: Float,
    ): Result<Unit> = Result.failure(SoundboardException(SoundboardError.UNKNOWN))

    override suspend fun importAudio(userId: String, source: Uri): Result<ImportedAudio> =
        error("Navigation tests do not import audio")

    override suspend fun deleteSoundboard(userId: String, soundboardId: String): Result<Unit> {
      boards.value = boards.value.filterNot { it.id == soundboardId }
      return Result.success(Unit)
    }

    override suspend fun discardUnsavedImports(userId: String): Result<Unit> = Result.success(Unit)
  }

  private fun signInAndOpenCampaigns() {
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
  }

  /** Shows the app with [profileViewModel], signs in and opens the profile from Home. */
  private fun openProfileFromHome(profileViewModel: RecordingProfileViewModel) {
    showApp(profileViewModel = profileViewModel)
    signIn()
    composeTestRule.onNodeWithTag(C.Tag.open_profile).performClick()
    waitForTag(C.Tag.profile_username)
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitForText(text: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun showAuthenticatedApp(
      documentSearchViewModel: DocumentSearchInterfaceVM? = null,
      personalFolder: JDRFile? = null,
      extraFiles: List<JDRFile> = emptyList(),
      imageLinkFor: (JDRFile) -> String = ::downloadUrlOf,
      restorationTester: StateRestorationTester? = null,
  ): JDRFile {
    val repository = FakeAuthRepository()
    val loreFile =
        JDRFile(
            id = "lore-1",
            name = "The Kingdom",
            ownerId = "user-1",
            personalParentId = personalFolder?.id.orEmpty(),
            type = DocumentType.TEXT,
            content =
                """{"version":1,"type":"lore","title":"The Kingdom","sections":[{"sectionID":"history","title":"History","content":"Founded long ago."}]}""",
        )
    val workspaceRepository =
        FakeWorkspaceRepository(listOfNotNull(personalFolder, loreFile) + extraFiles)
    val groupRepository = FakeGroupRepository()
    val authViewModel = AuthViewModel(repository, PendingWritesWorkspaceRepository())
    val personalSpaceViewModel =
        PersonalSpaceViewModel(
            workspaceRepository,
            repository,
            FakeConnectivityRepository(),
            FakeUserGroupsRepository(),
            FakeImageRepository(),
        )
    val gameManagementViewModel =
        GameManagementViewModel(
            groupRepository,
            repository,
            FakeConnectivityRepository(),
            FakePlannedSessionRepository(),
            FakeNotificationRepository(),
            FakeProfileRepository(),
            FakeRecentGroupsRepository(),
            GroupFilesWorkspaceRepository(),
            FakeImageRepository(),
        )
    val editFileViewModel =
        EditFileViewModel(workspaceRepository, FakeUserGroupsRepository(), FakeAuthRepository())
    authenticatedImageRepository =
        FakeImageRepository(workspaceRepository = workspaceRepository, linkFor = imageLinkFor)
    val content: @Composable () -> Unit = {
      JDRNexusApp(
          authViewModel = authViewModel,
          gameManagementViewModel = gameManagementViewModel,
          personalSpaceViewModel = personalSpaceViewModel,
          editFileViewModel = editFileViewModel,
          authRepository = repository,
          groupRepository = groupRepository,
          workspaceRepository = workspaceRepository,
          personalSearchViewModel = documentSearchViewModel,
          groupSearchViewModel = documentSearchViewModel,
          notificationViewModel = FakeNotificationViewModel(),
          connectivityRepository = FakeConnectivityRepository(),
          imageRepository = authenticatedImageRepository,
      )
    }
    if (restorationTester != null) restorationTester.setContent(content)
    else composeTestRule.setContent(content)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("hero@example.com")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_password).performTextInput("secret1")
    composeTestRule.onNodeWithTag(C.Tag.sign_in_submit).performClick()
    waitForTag(C.Tag.home_title)
    personalSpaceViewModel.fetchItems("")
    return loreFile
  }

  private fun scrollToTag(containerTag: String, targetTag: String) {
    composeTestRule.onNodeWithTag(containerTag).performScrollToNode(hasTestTag(targetTag))
  }

  private fun openGroupWorkspaceAsPlayer() {
    showApp(groupRepository = groupRepository())
    signInAndOpenCampaigns()

    waitForTag(C.Tag.enter_workspace_button)
    composeTestRule.onNodeWithTag(C.Tag.enter_workspace_button).performClick()

    waitForText("The Sunken Crown")
  }

  private fun groupRepository(gameMasterId: String = "gm-1") =
      NavigationGroupRepository(
          CampaignGroup(
              id = GAME_GROUP_ID,
              name = "The Sunken Crown",
              gameMasterId = gameMasterId,
              participantIds =
                  if (gameMasterId == "user-1") {
                    listOf("user-1")
                  } else {
                    listOf(gameMasterId, "user-1")
                  },
          )
      )

  private fun hasEditableText(text: String) =
      SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

  /**
   * Reports the session through [mutableAuthState]: a StateFlow by default, or a
   * `MutableSharedFlow(replay = 1)` that reports nothing until the test emits, like a slow start-up
   * check.
   */
  private class FakeAuthRepository(
      private val mutableAuthState: MutableSharedFlow<AuthUser?> = MutableStateFlow(null)
  ) : AuthRepository {
    constructor(initialUser: AuthUser?) : this(MutableStateFlow(initialUser))

    override val authState: Flow<AuthUser?> = mutableAuthState

    /** The last user reported by [authState], or null if none was reported. */
    val currentUser: AuthUser?
      get() = mutableAuthState.replayCache.lastOrNull()

    /** The account [signInWithEmail] signs in; change it to switch accounts. */
    var emailSignInUser = TEST_USER
    var signInCalls = 0
    var signUpCalls = 0
    var signOutResult: CompletableDeferred<AuthResult<Unit>>? = null
    var signOutFailure: Exception? = null
    var signUpResult: CompletableDeferred<AuthResult<AuthUser>>? = null

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> {
      signUpCalls++
      signUpResult?.let {
        val result = it.await()
        if (result is AuthResult.Success) mutableAuthState.tryEmit(result.value)
        return result
      }
      mutableAuthState.tryEmit(TEST_USER)
      return AuthResult.Success(TEST_USER)
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> {
      signInCalls++
      mutableAuthState.tryEmit(emailSignInUser)
      return AuthResult.Success(emailSignInUser)
    }

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> {
      mutableAuthState.tryEmit(TEST_USER)
      return AuthResult.Success(TEST_USER)
    }

    override suspend fun signOut(): AuthResult<Unit> {
      signOutFailure?.let { throw it }
      signOutResult?.let {
        val result = it.await()
        if (result is AuthResult.Success) mutableAuthState.tryEmit(null)
        return result
      }
      mutableAuthState.tryEmit(null)
      return AuthResult.Success(Unit)
    }

    /** Ends the session without a sign-out request, as an expired or revoked session does. */
    fun endSession() {
      mutableAuthState.tryEmit(null)
    }

    companion object {
      val TEST_USER = AuthUser(uid = "user-1", email = "hero@example.com", username = "Ranger")
    }
  }

  private class FakeSearchViewModel(private val file: JDRFile) : DocumentSearchInterfaceVM {
    private val mutableUiState = MutableStateFlow(DocumentSearchUiState())
    override val uiState: StateFlow<DocumentSearchUiState> = mutableUiState

    override fun onQueryChanged(query: String) {
      mutableUiState.value =
          DocumentSearchUiState(
              query = query,
              results = listOf(DocumentSearchResult(file, emptyList())),
              status = DocumentSearchStatus.Results,
          )
    }

    override fun clearQuery() {
      mutableUiState.value = DocumentSearchUiState()
    }

    override fun retry() = Unit
  }

  private class FakeGroupRepository : GroupRepository by UnusedGroupRepository {
    override fun getUserGroups(userId: String) = flowOf(emptyList<CampaignGroup>())
  }

  private class FakeWorkspaceRepository(private val files: List<JDRFile>) :
      WorkspaceRepository by UnusedWorkspaceRepository {
    override suspend fun getFile(fileId: String): Result<JDRFile?> =
        Result.success(files.firstOrNull { it.id == fileId })

    override fun getPersonalFolderFiles(folderId: String, ownerId: String) =
        flowOf(files.filter { it.ownerId == ownerId && it.personalParentId == folderId })
  }

  private companion object {
    const val PICTURE_URL = "https://example.com/alice.png"
    const val PERSONAL_SPACE_TITLE = "My Space"

    /**
     * Id of the only group of [groupRepository], whose game screens Play opens; the player's
     * character sheet is shared with it.
     */
    const val GAME_GROUP_ID = "group-1"

    /** Strength of the player's character sheet, which its roll button gives as the modifier. */
    const val HERO_STRENGTH = 16

    val UnusedGroupRepository =
        object : GroupRepository {
          override fun getNewGroupId() = error("Not used")

          override suspend fun createGroup(group: CampaignGroup) = error("Not used")

          override suspend fun updateGroup(group: CampaignGroup) = error("Not used")

          override suspend fun deleteGroup(groupId: String) = error("Not used")

          override suspend fun getGroup(groupId: String) = error("Not used")

          override suspend fun addUserToGroup(groupId: String, userId: String) = error("Not used")

          override suspend fun removeUserFromGroup(groupId: String, userId: String) =
              error("Not used")

          override fun getGroupFlow(groupId: String) = error("Not used")

          override fun getUserGroups(userId: String) = error("Not used")

          override suspend fun createInvitation(groupId: String, gameMasterId: String) =
              error("Not used")

          override suspend fun regenerateInvitation(groupId: String, gameMasterId: String) =
              error("Not used")

          override suspend fun setCoverImage(groupId: String, fileId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupWithCode(code: String, userId: String) = error("Not used")
        }

    val UnusedWorkspaceRepository =
        object : WorkspaceRepository {
          override fun getNewUid() = error("Not used")

          override suspend fun createFile(file: JDRFile, waitForServer: Boolean) = error("Not used")

          override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean) =
              error("Not used")

          override suspend fun deleteFile(fileId: String) = error("Not used")

          override suspend fun getFile(fileId: String) = error("Not used")

          override suspend fun removeItemFromGroup(itemId: String, groupId: String) =
              error("Not used")

          override suspend fun addItemToGroup(
              itemId: String,
              groupId: String,
              folderId: String,
              isHidden: Boolean,
              includeContent: Boolean,
          ) = error("Not used")

          override suspend fun hasPendingWrites(): Boolean = false

          override suspend fun setItemHidden(itemId: String, groupId: String, isHidden: Boolean) =
              error("Not used")

          override fun getFileFlow(fileId: String) = error("Not used")

          override fun getPersonalFolderFiles(folderId: String, ownerId: String) = error("Not used")

          override fun getGroupFolderFiles(folderId: String, groupId: String) = error("Not used")
        }
  }
}
