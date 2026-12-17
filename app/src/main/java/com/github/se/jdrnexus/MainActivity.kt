// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.work.WorkManager
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepositoryProvider
import com.github.se.jdrnexus.model.dice.DiceLogic
import com.github.se.jdrnexus.model.dice.DiceRepository
import com.github.se.jdrnexus.model.dice.DiceRepositoryProvider
import com.github.se.jdrnexus.model.game.GameSessionRepository
import com.github.se.jdrnexus.model.game.GameSessionRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.GroupRepositoryProvider
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.group.RecentGroupsRepositoryProvider
import com.github.se.jdrnexus.model.help.HelpSeenRepositoryProvider
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.image.ImageRepositoryProvider
import com.github.se.jdrnexus.model.map.MapRepositoryProvider
import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationRepositoryProvider
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepositoryProvider
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.profile.ProfileRepositoryProvider
import com.github.se.jdrnexus.model.sessionReminder.SessionReminderNotifications
import com.github.se.jdrnexus.model.sessionReminder.SessionReminderSyncProvider
import com.github.se.jdrnexus.model.sessionReminder.SessionReminderSyncWorker
import com.github.se.jdrnexus.model.soundboard.Media3SoundboardPlayer
import com.github.se.jdrnexus.model.soundboard.SoundboardRepositoryProvider
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.authentication.AuthViewModel
import com.github.se.jdrnexus.ui.authentication.SessionState
import com.github.se.jdrnexus.ui.authentication.SignInScreen
import com.github.se.jdrnexus.ui.authentication.SignUpScreen
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.dice.DiceOfflineScreen
import com.github.se.jdrnexus.ui.dice.DiceViewModel
import com.github.se.jdrnexus.ui.editor.EditFileCharacter
import com.github.se.jdrnexus.ui.editor.EditFileLore
import com.github.se.jdrnexus.ui.editor.EditFileViewModel
import com.github.se.jdrnexus.ui.game.gm.GameScreenGM
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel
import com.github.se.jdrnexus.ui.game.player.GamePlayerViewModel
import com.github.se.jdrnexus.ui.game.player.GameScreenPlayer
import com.github.se.jdrnexus.ui.gameManagement.campaigns.CAMPAIGNS_HELP_TOPIC
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementScreen
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementViewModel
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupRole
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupManagementScreen
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupManagementViewModel
import com.github.se.jdrnexus.ui.gameManagement.sessions.PlanSessionScreen
import com.github.se.jdrnexus.ui.gameManagement.sessions.PlanSessionViewModel
import com.github.se.jdrnexus.ui.groupWorkspace.GroupWorkspaceScreen
import com.github.se.jdrnexus.ui.groupWorkspace.GroupWorkspaceViewModel
import com.github.se.jdrnexus.ui.help.HelpViewModel
import com.github.se.jdrnexus.ui.home.HomeScreen
import com.github.se.jdrnexus.ui.home.NearYouSection
import com.github.se.jdrnexus.ui.home.NearYouViewModel
import com.github.se.jdrnexus.ui.home.RecentGroupsSection
import com.github.se.jdrnexus.ui.home.UpcomingSessionsSection
import com.github.se.jdrnexus.ui.home.toUpcomingSessionsState
import com.github.se.jdrnexus.ui.image.ImageViewerScreen
import com.github.se.jdrnexus.ui.image.ImageViewerViewModel
import com.github.se.jdrnexus.ui.map.MAP_HELP_TOPIC
import com.github.se.jdrnexus.ui.map.MapScreen
import com.github.se.jdrnexus.ui.map.MapViewModel
import com.github.se.jdrnexus.ui.notification.NotificationDestination
import com.github.se.jdrnexus.ui.notification.NotificationScreen
import com.github.se.jdrnexus.ui.notification.NotificationViewModel
import com.github.se.jdrnexus.ui.notification.NotificationViewModelInterface
import com.github.se.jdrnexus.ui.notification.destination
import com.github.se.jdrnexus.ui.personalSpace.PersonalSpaceScreen
import com.github.se.jdrnexus.ui.personalSpace.PersonalSpaceViewModel
import com.github.se.jdrnexus.ui.profile.ProfilePictureViewModel
import com.github.se.jdrnexus.ui.profile.ProfileScreen
import com.github.se.jdrnexus.ui.profile.ProfileViewModel
import com.github.se.jdrnexus.ui.profile.ProfileViewModelInterface
import com.github.se.jdrnexus.ui.search.DocumentSearchInterfaceVM
import com.github.se.jdrnexus.ui.search.DocumentSearchScope
import com.github.se.jdrnexus.ui.search.DocumentSearchScreen
import com.github.se.jdrnexus.ui.search.DocumentSearchViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardEditScreen
import com.github.se.jdrnexus.ui.soundboard.SoundboardEditViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardEditViewModelInterface
import com.github.se.jdrnexus.ui.soundboard.SoundboardListScreen
import com.github.se.jdrnexus.ui.soundboard.SoundboardListViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardListViewModelInterface
import com.github.se.jdrnexus.ui.soundboard.SoundboardScreen
import com.github.se.jdrnexus.ui.soundboard.SoundboardViewModel
import com.github.se.jdrnexus.ui.soundboard.SoundboardViewModelInterface
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  /** The group a tapped session reminder asked to open, until the app has opened it. */
  private var groupToOpen by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Not after a rotation: the group was already opened.
    if (savedInstanceState == null) groupToOpen = intent.groupToOpen()
    keepSessionRemindersInSync()
    enableEdgeToEdge()
    setContent {
      SampleAppTheme {
        Surface(
            modifier = Modifier.fillMaxSize().semantics { testTag = C.Tag.main_screen_container },
            color = MaterialTheme.colorScheme.background,
        ) {
          JDRNexusApp(groupToOpen = groupToOpen, onGroupOpened = { groupToOpen = null })
        }
      }
    }
  }

  /**
   * Keeps the session reminders in sync: live while the app is in the foreground, and every 6 hours
   * in the background, so a change made while the app was closed isn't missed.
   */
  private fun keepSessionRemindersInSync() {
    SessionReminderSyncWorker.schedule(WorkManager.getInstance(this))
    val sync = SessionReminderSyncProvider.create(applicationContext)
    lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { sync.run() } }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    groupToOpen = intent.groupToOpen()
  }
}

/**
 * The group a tapped session reminder asks to open, or null. After a cold start from a reminder,
 * its intent stays the task's base intent: reopening the app from Recents replays it with
 * FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY, which must open Home, not the group again.
 */
internal fun Intent.groupToOpen(): String? =
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) null
    else getStringExtra(SessionReminderNotifications.EXTRA_GROUP_ID)

enum class AllRoutes {
  SignIn,
  SignUp,
  Home,
  PersoSpace,
  Search,
  Dice,
  GroupManagement,
  EditChar,
  EditLore,
  Profile,
  Map,
  Notifications,
  Soundboard,
}

object GroupWorkspaceRoute {
  const val route = "group_workspace/{groupId}"

  const val groupIdArgument = "groupId"

  fun createRoute(groupId: String): String {
    return "group_workspace/${Uri.encode(groupId)}"
  }
}

object GroupDocumentSearchRoute {
  const val route = "group_document_search/{groupId}"
  const val groupIdArgument = "groupId"

  fun createRoute(groupId: String): String = "group_document_search/${Uri.encode(groupId)}"
}

/** Route of the Game Master's game screen for one group. */
object GameMasterRoute {
  const val route = "game_master/{groupId}"
  const val groupIdArgument = "groupId"

  /** Builds the route opening the Game Master's game screen of [groupId]. */
  fun createRoute(groupId: String): String = "game_master/${Uri.encode(groupId)}"
}

/** Route of the player's game screen for one group. */
object GamePlayerRoute {
  const val route = "game_player/{groupId}"
  const val groupIdArgument = "groupId"

  /** Builds the route opening the player's game screen of [groupId]. */
  fun createRoute(groupId: String): String = "game_player/${Uri.encode(groupId)}"
}

/**
 * Route of the dice of one group, opened from its game screens: every roll is saved in the group's
 * history. The dice opened from Home are [AllRoutes.Dice], whose rolls are not saved.
 */
object GroupDiceRoute {
  const val route = "group_dice/{groupId}?modifier={modifier}"
  const val groupIdArgument = "groupId"
  const val modifierArgument = "modifier"

  /** Modifier the dice start with when the route gives none. */
  const val NO_MODIFIER = 0

  /** Builds the route opening the dice of [groupId], starting with [modifier]. */
  fun createRoute(groupId: String, modifier: Int = NO_MODIFIER): String =
      "group_dice/${Uri.encode(groupId)}?modifier=$modifier"
}

/**
 * Route of the screen listing the members of one group, where its Game Master can also remove a
 * player or delete the group. The list of the user's groups (Campaigns) is
 * [AllRoutes.GroupManagement].
 */
object ManageGroupRoute {
  const val route = "manage_group/{groupId}"
  const val groupIdArgument = "groupId"

  /** Builds the route opening the management screen of [groupId]. */
  fun createRoute(groupId: String): String = "manage_group/${Uri.encode(groupId)}"
}

/** Route of the full-screen viewer of one image file, from the personal or a group space. */
object ImageViewerRoute {
  const val route = "image_viewer/{fileId}"
  const val fileIdArgument = "fileId"

  /** Builds the route opening the image file [fileId] in the viewer. */
  fun createRoute(fileId: String): String = "image_viewer/${Uri.encode(fileId)}"
}

/** Route of the screen where a group's Game Master plans, edits or cancels its next session. */
object PlanSessionRoute {
  const val route = "plan_session/{groupId}"
  const val groupIdArgument = "groupId"

  /** Builds the route opening the session planning screen of [groupId]. */
  fun createRoute(groupId: String): String = "plan_session/${Uri.encode(groupId)}"
}

/** The soundboard editor, with an optional ID for an existing board. */
private object SoundboardEditRoute {
  private const val baseRoute = "soundboard_edit"
  const val soundboardIdArgument = "soundboardId"
  const val route = "$baseRoute?$soundboardIdArgument={$soundboardIdArgument}"

  /** Opens the board with [soundboardId], or a new draft when it is null. */
  fun createRoute(soundboardId: String?): String =
      if (soundboardId == null) baseRoute
      else "$baseRoute?$soundboardIdArgument=${Uri.encode(soundboardId)}"
}

/**
 * Route of the playback screen of one soundboard, opened from the soundboard list, or from Home's
 * Soundboard button to resume the soundboard loaded this session.
 */
private object SoundboardPlaybackRoute {
  const val route = "soundboard_play/{soundboardId}"
  const val soundboardIdArgument = "soundboardId"

  /** Builds the route playing the soundboard [soundboardId]. */
  fun createRoute(soundboardId: String): String = "soundboard_play/${Uri.encode(soundboardId)}"
}

/**
 * Route of the Campaigns screen ([AllRoutes.GroupManagement]) with an optional group to open it on.
 * The plain [AllRoutes.GroupManagement] name still reaches it, with no group.
 */
private object CampaignsRoute {
  const val groupIdArgument = "groupId"
  val route = "${AllRoutes.GroupManagement.name}?$groupIdArgument={$groupIdArgument}"

  /** Opens Campaigns scrolled to the card of [groupId] and marking it. */
  fun createRoute(groupId: String): String =
      "${AllRoutes.GroupManagement.name}?$groupIdArgument=${Uri.encode(groupId)}"
}

/** The first screen for the session found at launch, or null while it is still being checked. */
internal fun launchRouteFor(session: SessionState): AllRoutes? =
    when (session) {
      SessionState.Checking -> null
      SessionState.SignedIn -> AllRoutes.Home
      SessionState.SignedOut -> AllRoutes.SignIn
    }

/**
 * Optional dependencies let navigation tests use production screens with deterministic fakes.
 *
 * Without a [startDestination], the app opens Home for a user still signed in from a previous
 * launch and SignIn otherwise, showing a loading indicator until the session is known.
 *
 * @param groupToOpen The group a tapped session reminder asked to open, or null.
 * @param onGroupOpened Called once [groupToOpen] was handled, opened or dropped.
 */
@Composable
fun JDRNexusApp(
    authViewModel: AuthViewModel? = null,
    startDestination: AllRoutes? = null,
    gameManagementViewModel: GameManagementViewModel? = null,
    personalSpaceViewModel: PersonalSpaceViewModel? = null,
    editFileViewModel: EditFileViewModel? = null,
    workspaceRepository: WorkspaceRepository? = null,
    authRepository: AuthRepository? = null,
    groupRepository: GroupRepository? = null,
    personalSearchViewModel: DocumentSearchInterfaceVM? = null,
    groupSearchViewModel: DocumentSearchInterfaceVM? = null,
    notificationViewModel: NotificationViewModelInterface? = null,
    gameSessionRepository: GameSessionRepository? = null,
    diceRepository: DiceRepository? = null,
    connectivityRepository: ConnectivityRepository? = null,
    profileViewModel: ProfileViewModelInterface? = null,
    soundboardViewModelFactory: ViewModelProvider.Factory? = null,
    soundboardListViewModelFactory: ViewModelProvider.Factory? = null,
    profileRepository: ProfileRepository? = null,
    soundboardEditViewModelFactory: ViewModelProvider.Factory? = null,
    plannedSessionRepository: PlannedSessionRepository? = null,
    imageRepository: ImageRepository? = null,
    recentGroupsRepository: RecentGroupsRepository? = null,
    groupToOpen: String? = null,
    onGroupOpened: () -> Unit = {},
) {
  val activeAuthRepository = authRepository ?: AuthRepositoryProvider.repository
  val activeWorkspaceRepository = workspaceRepository ?: WorkspaceRepositoryProvider.repository
  val activeAuthViewModel =
      authViewModel
          ?: viewModel(
              factory =
                  viewModelFactory {
                    initializer {
                      AuthViewModel(
                          repository = activeAuthRepository,
                          workspaceRepository = activeWorkspaceRepository,
                      )
                    }
                  }
          )
  val activeGroupRepository = groupRepository ?: GroupRepositoryProvider.repository
  val activePlannedSessionRepository =
      plannedSessionRepository ?: PlannedSessionRepositoryProvider.repository

  val context = LocalContext.current
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val navController = rememberNavController()
  val navigation = rememberNavigationHelper(navController)
  // Every screen reads the connection through LocalIsOnline to show the offline banner, and the
  // ViewModels of the screens with server-only actions read it to disable them.
  val activeConnectivityRepository =
      connectivityRepository
          ?: remember(context) { ConnectivityRepositoryProvider.repository(context) }
  val activeRecentGroupsRepository =
      recentGroupsRepository ?: RecentGroupsRepositoryProvider.repository
  // Factory of the GameManagementViewModel that Home and Campaigns each create when no
  // gameManagementViewModel is injected.
  val gameManagementViewModelFactory = viewModelFactory {
    initializer {
      GameManagementViewModel(
          groupRepository = activeGroupRepository,
          authRepository = activeAuthRepository,
          connectivityRepository = activeConnectivityRepository,
          plannedSessionRepository = activePlannedSessionRepository,
          notificationRepository = NotificationRepositoryProvider.repository,
          profileRepository = profileRepository ?: ProfileRepositoryProvider.repository,
          recentGroupsRepository = activeRecentGroupsRepository,
          workspaceRepository = activeWorkspaceRepository,
          imageRepository = imageRepository ?: ImageRepositoryProvider.repository,
      )
    }
  }

  // Create an editFileViewModel to be able to retrieve the file for the edition screens
  val activeEditFileViewModel =
      editFileViewModel
          ?: viewModel(
              factory =
                  viewModelFactory {
                    initializer {
                      EditFileViewModel(
                          workspaceRepository = activeWorkspaceRepository,
                          groupRepository = activeGroupRepository,
                          authRepository = activeAuthRepository,
                      )
                    }
                  }
          )
  val openProfile = { navigation.navigate(AllRoutes.Profile.name) { launchSingleTop = true } }
  // Opened by the bell in the top bar of Home and Campaigns.
  val openNotifications = {
    navigation.navigate(AllRoutes.Notifications.name) { launchSingleTop = true }
  }
  val activeNotificationViewModel =
      notificationViewModel
          ?: viewModel<NotificationViewModel>(
              factory =
                  viewModelFactory {
                    initializer {
                      NotificationViewModel(
                          repository = NotificationRepositoryProvider.repository,
                          authRepository = activeAuthRepository,
                      )
                    }
                  }
          )
  // Shared by Home and Campaigns, whose top bar profile button shows the signed-in user's picture.
  val activeProfilePictureViewModel =
      viewModel<ProfilePictureViewModel>(
          factory =
              viewModelFactory {
                initializer {
                  ProfilePictureViewModel(
                      profileRepository = profileRepository ?: ProfileRepositoryProvider.repository,
                      authRepository = activeAuthRepository,
                  )
                }
              }
      )
  val openDocument: (JDRFile, String?) -> Unit = { document, groupId ->
    when (document.type) {
      DocumentType.CHARACTER -> {
        activeEditFileViewModel.loadFile(document.id, groupId)
        navigation.navigate(AllRoutes.EditChar.name)
      }
      DocumentType.TEXT -> {
        activeEditFileViewModel.loadFile(document.id, groupId)
        navigation.navigate(AllRoutes.EditLore.name)
      }
      DocumentType.IMAGE -> navigation.navigate(ImageViewerRoute.createRoute(document.id))
      DocumentType.FOLDER,
      DocumentType.GROUP_ROOT -> Unit
    }
  }
  val openNotification: (Notification) -> Unit = { notification ->
    when (val destination = notification.destination()) {
      is NotificationDestination.GroupWorkspace ->
          navigation.navigate(GroupWorkspaceRoute.createRoute(destination.groupId)) {
            launchSingleTop = true
          }
      NotificationDestination.Campaigns ->
          navigation.navigate(AllRoutes.GroupManagement.name) { launchSingleTop = true }
      null -> Unit
    }
  }
  // Builds the Files screen's PersonalSpaceViewModel with the app's repositories. viewModel() in
  // the PersoSpace route scopes it to that entry, so a tab reopening Files starts at the root.
  val personalSpaceViewModelFactory = viewModelFactory {
    initializer {
      PersonalSpaceViewModel(
          repository = activeWorkspaceRepository,
          authRepository = activeAuthRepository,
          connectivityRepository = activeConnectivityRepository,
          groupRepository = activeGroupRepository,
          // Read only here, so that tests passing a personal space ViewModel never build it.
          imageRepository = imageRepository ?: ImageRepositoryProvider.repository,
      )
    }
  }
  // Shared by the group workspace and its search, which reuses the workspace's ViewModel.
  val groupWorkspaceViewModelFactory: (String) -> ViewModelProvider.Factory = { groupId ->
    viewModelFactory {
      initializer {
        GroupWorkspaceViewModel(
            groupId = groupId,
            groupRepository = activeGroupRepository,
            repository = activeWorkspaceRepository,
            authRepository = activeAuthRepository,
            connectivityRepository = activeConnectivityRepository,
            imageRepository = imageRepository ?: ImageRepositoryProvider.repository,
        )
      }
    }
  }
  // Builds the soundboard playback ViewModel that Home owns. Home's Soundboard button and the
  // playback screen both request it with this factory and the key AllRoutes.Soundboard.name, so
  // they get the same instance. Typed as ViewModel so tests can pass a fake.
  val activeSoundboardViewModelFactory =
      soundboardViewModelFactory
          ?: viewModelFactory {
            initializer<ViewModel> {
              SoundboardViewModel(
                  SoundboardRepositoryProvider.repository(context),
                  Media3SoundboardPlayer(context),
                  activeAuthRepository,
              )
            }
          }

  // Resumes the soundboard loaded this session, else opens the list. The playback ViewModel is
  // created here if none exists yet, which is cheap: its player builds nothing until a sound plays.
  // Home, the start destination, is always the root of the stack, so with the same key and factory
  // this finds the playback screen's instance. Without Home (tests with another start
  // destination), the current entry is the owner.
  fun openSoundboard() {
    val owner =
        runCatching { navController.getBackStackEntry(AllRoutes.Home.name) }.getOrNull()
            ?: navController.currentBackStackEntry
    val playback = owner?.let {
      ViewModelProvider.create(it, activeSoundboardViewModelFactory)
          .get(AllRoutes.Soundboard.name, ViewModel::class) as SoundboardViewModelInterface
    }
    val currentId = playback?.uiState?.value?.soundboard?.id
    navigation.navigate(
        currentId?.let(SoundboardPlaybackRoute::createRoute) ?: AllRoutes.Soundboard.name
    )
  }

  // Collected only while the app is started, so the network callback is released in the
  // background; starts as online, so no banner flashes before the first value.
  val isOnline by
      activeConnectivityRepository.isOnline.collectAsStateWithLifecycle(initialValue = true)

  val launchSession by activeAuthViewModel.launchSession.collectAsStateWithLifecycle()
  val launchRoute = startDestination ?: launchRouteFor(launchSession)

  // A session that ends while the user is in the app (sign-out, expired token, deleted account)
  // leads back to SignIn, with nothing left to return to. This is the only path back to SignIn,
  // the Log out button included. Keyed on the route too, so the end is
  // handled once the NavHost has a destination, however late this effect starts.
  val sessionEnded by activeAuthViewModel.sessionEnded.collectAsStateWithLifecycle()
  val currentEntry = navController.currentBackStackEntryAsState().value
  val currentRoute = currentEntry?.destination?.route
  LaunchedEffect(sessionEnded, currentRoute) {
    if (sessionEnded && currentRoute != null) {
      navController.showSignInAfterSessionEnded(currentRoute)
      activeAuthViewModel.onSessionEndHandled()
    }
  }

  // A tapped session reminder opens its group once the NavHost has a screen. Signed out (SignIn or
  // SignUp shown), the request is dropped: the group is only readable by a signed-in member.
  // NavigationHelper ignores a navigation until the current screen is RESUMED (done appearing, app
  // in front), so the request waits for that instead of being cleared unopened.
  LaunchedEffect(groupToOpen, currentEntry) {
    val groupId = groupToOpen ?: return@LaunchedEffect
    val entry = currentEntry ?: return@LaunchedEffect
    val route = entry.destination.route
    if (route != AllRoutes.SignIn.name && route != AllRoutes.SignUp.name) {
      entry.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
      navigation.navigate(GroupWorkspaceRoute.createRoute(groupId)) { launchSingleTop = true }
    }
    onGroupOpened()
  }

  CompositionLocalProvider(LocalIsOnline provides isOnline) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Let each destination handle its own system-bar insets.
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
      if (launchRoute == null) {
        // Shown instead of SignIn so a signed-in user never sees it flash before Home.
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding).testTag(C.Tag.session_loading),
            contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
        return@Scaffold
      }
      NavHost(
          navController = navController,
          // Fixed for the app's lifetime: later sign-ins and sign-outs navigate instead.
          startDestination = launchRoute.name,
          modifier = Modifier.fillMaxSize().padding(innerPadding),
      ) {
        composable(route = AllRoutes.SignIn.name) {
          val onSignUp = {
            navigation.navigate(AllRoutes.SignUp.name) {
              popUpTo(AllRoutes.SignIn.name)
              launchSingleTop = true
            }
          }
          val onSignInSuccess = {
            navigation.navigate(AllRoutes.Home.name) {
              // Authenticated users should not return to either auth screen with Back.
              popUpTo(AllRoutes.SignIn.name) { inclusive = true }
              launchSingleTop = true
            }
          }
          SignInScreen(
              signInViewModel = activeAuthViewModel,
              credentialManager = credentialManager,
              onSignUp = onSignUp,
              onSignInSuccess = onSignInSuccess,
          )
        }

        composable(route = AllRoutes.Home.name) {
          // No onLogout: a successful sign-out ends the session, and the session-end effect above
          // is the one place that leads back to SignIn.
          val onPersonalSpaceClicked = { navigation.navigate(AllRoutes.PersoSpace.name) }
          val onDiceClicked = { navigation.navigate(AllRoutes.Dice.name) }
          val onGroupManagementClicked = { navigation.navigate(AllRoutes.GroupManagement.name) }
          val onMapClicked = { navigation.navigate(AllRoutes.Map.name) }
          val notificationState by activeNotificationViewModel.notificationUiState.collectAsState()
          val homeGameManagementViewModel =
              gameManagementViewModel ?: viewModel(factory = gameManagementViewModelFactory)
          val gameManagementState by
              homeGameManagementViewModel.uiState.collectAsStateWithLifecycle()
          val nearYouViewModel =
              viewModel<NearYouViewModel>(
                  factory =
                      viewModelFactory {
                        initializer {
                          NearYouViewModel(
                              mapRepository = MapRepositoryProvider.mapRepository,
                              locationRepository =
                                  MapRepositoryProvider.locationRepository(context),
                              connectivityRepository = activeConnectivityRepository,
                          )
                        }
                      }
              )
          val nearYouState by nearYouViewModel.uiState.collectAsStateWithLifecycle()
          HomeScreen(
              viewModel = activeAuthViewModel,
              groupLoadState = gameManagementState.loadState,
              onRetryGroups = homeGameManagementViewModel::loadGroups,
              upcomingSessions = { landscape ->
                UpcomingSessionsSection(gameManagementState.toUpcomingSessionsState(), landscape)
              },
              nearYou = {
                NearYouSection(
                    state = nearYouState,
                    onLocationPermissionChecked = nearYouViewModel::onLocationPermissionChecked,
                    onOpenMap = onMapClicked,
                    onRetry = nearYouViewModel::retry,
                )
              },
              recentGroups = { enabled ->
                RecentGroupsSection(
                    groups = gameManagementState.recentGroups,
                    loadState = gameManagementState.recentGroupsLoadState,
                    enabled = enabled,
                    onManage = { groupId ->
                      navigation.navigate(
                          route = CampaignsRoute.createRoute(groupId),
                          onNavigated = { homeGameManagementViewModel.openGroup(groupId) },
                      )
                    },
                )
              },
              onPersonalSpaceClick = onPersonalSpaceClicked,
              onDiceClick = onDiceClicked,
              onSoundboardClick = ::openSoundboard,
              onGroupManagementClick = onGroupManagementClicked,
              onMapClick = onMapClicked,
              onProfileClick = openProfile,
              unreadNotificationCount = notificationState.unreadCount,
              profilePictureUrl = rememberProfilePictureUrl(activeProfilePictureViewModel),
              onNotificationsClick = openNotifications,
          )
        }

        composable(route = AllRoutes.Notifications.name) {
          NotificationScreen(
              viewModel = activeNotificationViewModel,
              onBack = { navigation.popBackStack() },
              onOpenNotification = openNotification,
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = AllRoutes.SignUp.name) {
          val onRegister = {
            navigation.navigate(AllRoutes.Home.name) {
              // The signed-in back stack starts at Home, not the registration flow.
              popUpTo(AllRoutes.SignIn.name) { inclusive = true }
              launchSingleTop = true
            }
          }
          // Return to the existing SignIn entry rather than pushing a duplicate.
          val onSignInScreen: () -> Unit = {
            navigation.popBackStack(AllRoutes.SignIn.name, inclusive = false)
          }
          SignUpScreen(
              signUpViewModel = activeAuthViewModel,
              onRegister = onRegister,
              onSignInScreen = onSignInScreen,
          )
        }

        composable(route = AllRoutes.PersoSpace.name) {
          PersonalSpaceScreen(
              onBackButton = { navigation.popBackStack() },
              personalSpaceViewModel =
                  personalSpaceViewModel ?: viewModel(factory = personalSpaceViewModelFactory),
              onDocumentClicked = { document -> openDocument(document, null) },
              onCreateFile = { file -> openDocument(file, null) },
              onTabSelected = navigation::navigateToTab,
              onSearchClicked = { navigation.navigate(AllRoutes.Search.name) },
          )
        }

        composable(route = AllRoutes.Search.name) { backStackEntry ->
          // The search is opened from the Personal Space, whose ViewModel opens folder results.
          val personalSpaceEntry =
              remember(backStackEntry) {
                navController.backStackEntryOrNull(AllRoutes.PersoSpace.name)
              }
          // Null when the search was not opened from the Personal Space.
          val workspaceViewModel = personalSpaceEntry?.let {
            personalSpaceViewModel
                ?: viewModel<PersonalSpaceViewModel>(it, factory = personalSpaceViewModelFactory)
          }
          DocumentSearchScreen(
              onBack = { navigation.popBackStack() },
              onDocumentClicked = { file -> openDocument(file, null) },
              onFolderClicked = { result ->
                if (workspaceViewModel != null) {
                  workspaceViewModel.openFolderAt(result.file, result.folders)
                  navigation.popBackStack()
                } else {
                  navController.replaceSearchWith(AllRoutes.PersoSpace.name, backStackEntry)
                }
              },
              rootPathLabel = stringResource(R.string.search_personal_space_path),
              searchViewModel =
                  personalSearchViewModel
                      ?: viewModel<DocumentSearchViewModel>(
                          factory =
                              viewModelFactory {
                                initializer {
                                  DocumentSearchViewModel(
                                      scope = DocumentSearchScope.Personal,
                                      repository = activeWorkspaceRepository,
                                      authRepository = activeAuthRepository,
                                      groupRepository = activeGroupRepository,
                                  )
                                }
                              }
                      ),
          )
        }

        composable(route = AllRoutes.Dice.name) {
          // No group: the rolls stay on the device and the dice repository is never called.
          val diceViewModel: DiceViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          DiceViewModel(
                              diceLogic = DiceLogic(),
                              diceRepository = diceRepository ?: DiceRepositoryProvider.repository,
                              connectivityRepository = activeConnectivityRepository,
                          )
                        }
                      }
              )
          DiceOfflineScreen(
              diceViewModel = diceViewModel,
              onClose = { navigation.popBackStack() },
          )
        }

        composable(
            route = GroupDiceRoute.route,
            arguments =
                listOf(
                    navArgument(GroupDiceRoute.groupIdArgument) { type = NavType.StringType },
                    navArgument(GroupDiceRoute.modifierArgument) {
                      type = NavType.IntType
                      defaultValue = GroupDiceRoute.NO_MODIFIER
                    },
                ),
        ) { backStackEntry ->
          val arguments = requireNotNull(backStackEntry.arguments)
          val groupId = requireNotNull(arguments.getString(GroupDiceRoute.groupIdArgument))
          val initialModifier = arguments.getInt(GroupDiceRoute.modifierArgument)
          val diceViewModel: DiceViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          DiceViewModel(
                              diceLogic = DiceLogic(),
                              diceRepository = diceRepository ?: DiceRepositoryProvider.repository,
                              connectivityRepository = activeConnectivityRepository,
                              groupId = groupId,
                              initialModifier = initialModifier,
                          )
                        }
                      }
              )
          DiceOfflineScreen(
              diceViewModel = diceViewModel,
              onClose = { navigation.popBackStack() },
          )
        }

        composable(
            route = CampaignsRoute.route,
            arguments =
                listOf(
                    navArgument(CampaignsRoute.groupIdArgument) {
                      type = NavType.StringType
                      nullable = true
                      defaultValue = null
                    }
                ),
        ) { backStackEntry ->
          val activeGameManagementViewModel =
              gameManagementViewModel ?: viewModel(factory = gameManagementViewModelFactory)
          val notificationState by activeNotificationViewModel.notificationUiState.collectAsState()
          fun openCampaignDestination(groupId: String, route: String) {
            if (navController.currentBackStackEntry != backStackEntry) return
            navigation.navigate(
                route = route,
                onNavigated = { activeGameManagementViewModel.openGroup(groupId) },
            ) {
              launchSingleTop = true
            }
          }

          GameManagementScreen(
              gameManagementViewModel = activeGameManagementViewModel,
              helpViewModel = helpViewModel(CAMPAIGNS_HELP_TOPIC, authRepository),
              focusGroupId = backStackEntry.arguments?.getString(CampaignsRoute.groupIdArgument),
              profilePictureUrl = rememberProfilePictureUrl(activeProfilePictureViewModel),
              onEnterWorkspace = { groupId ->
                openCampaignDestination(groupId, GroupWorkspaceRoute.createRoute(groupId))
              },
              onPlay = { groupId, role ->
                val route =
                    when (role) {
                      GroupRole.GAME_MASTER -> GameMasterRoute.createRoute(groupId)
                      GroupRole.PLAYER -> GamePlayerRoute.createRoute(groupId)
                    }
                openCampaignDestination(groupId, route)
              },
              onManageGroup = { groupId ->
                navigation.navigate(ManageGroupRoute.createRoute(groupId)) {
                  launchSingleTop = true
                }
              },
              onPlanSession = { groupId ->
                navigation.navigate(PlanSessionRoute.createRoute(groupId)) {
                  launchSingleTop = true
                }
              },
              onProfileClick = openProfile,
              unreadNotificationCount = notificationState.unreadCount,
              onNotificationsClick = openNotifications,
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = ManageGroupRoute.route) { backStackEntry ->
          val groupId =
              requireNotNull(backStackEntry.arguments?.getString(ManageGroupRoute.groupIdArgument))
          val groupManagementViewModel: GroupManagementViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          GroupManagementViewModel(
                              groupId,
                              activeGroupRepository,
                              activeAuthRepository,
                              profileRepository ?: ProfileRepositoryProvider.repository,
                              activeConnectivityRepository,
                              activeWorkspaceRepository,
                              imageRepository ?: ImageRepositoryProvider.repository,
                          )
                        }
                      }
              )
          GroupManagementScreen(
              viewModel = groupManagementViewModel,
              onBack = { navigation.popBackStack() },
              onGroupDeleted = { navigation.popBackStack(CampaignsRoute.route, inclusive = false) },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = PlanSessionRoute.route) { backStackEntry ->
          val groupId =
              requireNotNull(backStackEntry.arguments?.getString(PlanSessionRoute.groupIdArgument))
          val planSessionViewModel: PlanSessionViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          PlanSessionViewModel(
                              groupId = groupId,
                              plannedSessionRepository = activePlannedSessionRepository,
                              locationRepository =
                                  MapRepositoryProvider.locationRepository(context),
                              connectivityRepository = activeConnectivityRepository,
                          )
                        }
                      }
              )
          PlanSessionScreen(
              viewModel = planSessionViewModel,
              onBack = { navigation.popBackStack() },
              // Pops this route only, so a second call (after a rotation) cannot leave Campaigns.
              onDone = { navigation.popBackStack(PlanSessionRoute.route, inclusive = true) },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = GameMasterRoute.route) { backStackEntry ->
          val groupId =
              requireNotNull(backStackEntry.arguments?.getString(GameMasterRoute.groupIdArgument))
          val gameViewModel: GameViewModelGMViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          GameViewModelGMViewModel(
                              sessionRepository =
                                  gameSessionRepository ?: GameSessionRepositoryProvider.repository,
                              workspaceRepository = activeWorkspaceRepository,
                              groupRepository = activeGroupRepository,
                              groupId = groupId,
                              connectivityRepository = activeConnectivityRepository,
                          )
                        }
                      }
              )
          // The title stays blank if the group cannot be read; the session stays usable.
          val groupName by
              remember(groupId) {
                    activeGroupRepository
                        .getGroupFlow(groupId)
                        .map { group -> group?.name.orEmpty() }
                        .catch { emit("") }
                  }
                  .collectAsState(initial = "")
          GameScreenGM(
              viewModel = gameViewModel,
              groupName = groupName,
              onBack = { navigation.popBackStack() },
              onTabSelected = navigation::navigateToTab,
              onDiceClick = {
                navigation.navigate(GroupDiceRoute.createRoute(groupId)) { launchSingleTop = true }
              },
              onSoundboardClick = ::openSoundboard,
          )
        }

        composable(route = GamePlayerRoute.route) { backStackEntry ->
          val groupId =
              requireNotNull(backStackEntry.arguments?.getString(GamePlayerRoute.groupIdArgument))
          val gameViewModel: GamePlayerViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          GamePlayerViewModel(
                              workspaceRepository = activeWorkspaceRepository,
                              groupRepository = activeGroupRepository,
                              authRepository = activeAuthRepository,
                              sessionRepository =
                                  gameSessionRepository ?: GameSessionRepositoryProvider.repository,
                          )
                        }
                      }
              )
          GameScreenPlayer(
              groupId = groupId,
              viewModel = gameViewModel,
              onBack = { navigation.popBackStack() },
              onOpenDice = { modifier ->
                navigation.navigate(GroupDiceRoute.createRoute(groupId, modifier)) {
                  launchSingleTop = true
                }
              },
              onOpenGroupWorkspace = { id ->
                navigation.navigate(GroupWorkspaceRoute.createRoute(id)) { launchSingleTop = true }
              },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = GroupWorkspaceRoute.route) { backStackEntry ->
          val groupId =
              requireNotNull(
                  backStackEntry.arguments?.getString(GroupWorkspaceRoute.groupIdArgument)
              )
          val groupWorkspaceViewModel: GroupWorkspaceViewModel =
              viewModel(factory = groupWorkspaceViewModelFactory(groupId))
          val uiState by groupWorkspaceViewModel.uiState.collectAsState()
          GroupWorkspaceScreen(
              gwViewModel = groupWorkspaceViewModel,
              groupId = groupId,
              groupName = uiState.groupName,
              onBack = { navController.popBackStack() },
              onItemClicked = { file, _ -> openDocument(file, groupId) },
              onFileCreated = { file -> openDocument(file, groupId) },
              onTabSelected = navigation::navigateToTab,
              onSearchClicked = {
                navigation.navigate(GroupDocumentSearchRoute.createRoute(groupId))
              },
          )
        }

        composable(
            route = GroupDocumentSearchRoute.route,
            arguments =
                listOf(
                    navArgument(GroupDocumentSearchRoute.groupIdArgument) {
                      type = NavType.StringType
                    }
                ),
        ) { backStackEntry ->
          val groupId =
              requireNotNull(
                  backStackEntry.arguments?.getString(GroupDocumentSearchRoute.groupIdArgument)
              )
          val activeGroupSearchViewModel =
              groupSearchViewModel
                  ?: viewModel<DocumentSearchViewModel>(
                      factory =
                          viewModelFactory {
                            initializer {
                              DocumentSearchViewModel(
                                  scope = DocumentSearchScope.Group(groupId),
                                  repository = activeWorkspaceRepository,
                                  authRepository = activeAuthRepository,
                                  groupRepository = activeGroupRepository,
                              )
                            }
                          }
                  )
          // The search is opened from the group workspace, whose ViewModel opens folder results.
          val workspaceEntry =
              remember(backStackEntry) {
                navController.backStackEntryOrNull(GroupWorkspaceRoute.route)?.takeIf {
                  it.arguments?.getString(GroupWorkspaceRoute.groupIdArgument) == groupId
                }
              }
          // Without the workspace under the search, its own entry holds the ViewModel, which then
          // only names the group root.
          val groupWorkspaceViewModel: GroupWorkspaceViewModel =
              viewModel(
                  workspaceEntry ?: backStackEntry,
                  factory = groupWorkspaceViewModelFactory(groupId),
              )
          val workspaceState by groupWorkspaceViewModel.uiState.collectAsState()
          // A result at the group root is labelled with the group, never with the Personal Space.
          val groupRootLabel =
              workspaceState.groupName.ifBlank {
                stringResource(R.string.search_group_workspace_path)
              }
          DocumentSearchScreen(
              onBack = { navigation.popBackStack() },
              onDocumentClicked = { file -> openDocument(file, groupId) },
              onFolderClicked = { result ->
                if (workspaceEntry != null) {
                  groupWorkspaceViewModel.openFolderAt(result.file.id, result.folders.map { it.id })
                  navigation.popBackStack()
                } else {
                  navController.replaceSearchWith(
                      GroupWorkspaceRoute.createRoute(groupId),
                      backStackEntry,
                  )
                }
              },
              rootPathLabel = groupRootLabel,
              searchViewModel = activeGroupSearchViewModel,
          )
        }

        composable(route = AllRoutes.Map.name) {
          MapScreen(
              mapVM =
                  viewModel<MapViewModel>(
                      factory =
                          viewModelFactory {
                            initializer {
                              MapViewModel(
                                  mapRepository = MapRepositoryProvider.mapRepository,
                                  locationRepository =
                                      MapRepositoryProvider.locationRepository(context),
                                  plannedSessionRepository = activePlannedSessionRepository,
                                  groupRepository = activeGroupRepository,
                                  authRepository = activeAuthRepository,
                                  connectivityRepository = activeConnectivityRepository,
                              )
                            }
                          }
                  ),
              helpViewModel = helpViewModel(MAP_HELP_TOPIC, authRepository),
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = AllRoutes.Soundboard.name) { backStackEntry ->
          val listViewModel =
              viewModel<ViewModel>(
                  viewModelStoreOwner = backStackEntry,
                  factory =
                      soundboardListViewModelFactory
                          ?: viewModelFactory {
                            initializer<ViewModel> {
                              SoundboardListViewModel(
                                  SoundboardRepositoryProvider.repository(context),
                                  activeAuthRepository,
                              )
                            }
                          },
              )
                  as SoundboardListViewModelInterface
          SoundboardListScreen(
              viewModel = listViewModel,
              onBack = { navigation.popBackStack() },
              onOpen = { soundboardId ->
                navigation.navigate(SoundboardPlaybackRoute.createRoute(soundboardId))
              },
              onEdit = { soundboardId ->
                navigation.navigate(SoundboardEditRoute.createRoute(soundboardId))
              },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(
            route = SoundboardPlaybackRoute.route,
            arguments =
                listOf(
                    navArgument(SoundboardPlaybackRoute.soundboardIdArgument) {
                      type = NavType.StringType
                    }
                ),
        ) { backStackEntry ->
          // Home owns the soundboard, so there is one for the whole session: reopening it finds
          // the music still playing, and it stops at logout. The playback's own entry is the
          // owner only when Home is not on the stack (tests with another start destination).
          val owner: ViewModelStoreOwner =
              remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(AllRoutes.Home.name) }.getOrNull()
                    ?: backStackEntry
              }
          val soundboardViewModel =
              viewModel<ViewModel>(
                  viewModelStoreOwner = owner,
                  key = AllRoutes.Soundboard.name,
                  factory = activeSoundboardViewModelFactory,
              )
                  as SoundboardViewModelInterface
          SoundboardScreen(
              viewModel = soundboardViewModel,
              soundboardId =
                  requireNotNull(
                      backStackEntry.arguments?.getString(
                          SoundboardPlaybackRoute.soundboardIdArgument
                      )
                  ),
              onBack = { navigation.popBackStack() },
              onEdit = { soundboardId ->
                navigation.navigate(SoundboardEditRoute.createRoute(soundboardId))
              },
              onOpenList = {
                // Back to the list this board was opened from, else the list replaces the
                // playback, so Back from it returns Home. During a transition both calls are
                // ignored, so a false from the pop never leads to a second navigation.
                if (!navigation.popBackStack(AllRoutes.Soundboard.name)) {
                  navigation.navigate(AllRoutes.Soundboard.name) {
                    popUpTo(SoundboardPlaybackRoute.route) { inclusive = true }
                  }
                }
              },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(
            route = SoundboardEditRoute.route,
            arguments =
                listOf(
                    navArgument(SoundboardEditRoute.soundboardIdArgument) {
                      type = NavType.StringType
                      nullable = true
                      defaultValue = null
                    }
                ),
        ) { backStackEntry ->
          val editViewModel =
              viewModel<ViewModel>(
                  viewModelStoreOwner = backStackEntry,
                  factory =
                      soundboardEditViewModelFactory
                          ?: viewModelFactory {
                            initializer<ViewModel> {
                              SoundboardEditViewModel(
                                  SoundboardRepositoryProvider.repository(context),
                                  activeAuthRepository,
                              )
                            }
                          },
              )
                  as SoundboardEditViewModelInterface
          SoundboardEditScreen(
              viewModel = editViewModel,
              soundboardId =
                  backStackEntry.arguments?.getString(SoundboardEditRoute.soundboardIdArgument),
              onDone = { navigation.popBackStack() },
              onTabSelected = navigation::navigateToTab,
          )
        }

        composable(route = ImageViewerRoute.route) { backStackEntry ->
          val fileId =
              requireNotNull(backStackEntry.arguments?.getString(ImageViewerRoute.fileIdArgument))
          // Scoped to this entry: the loaded image survives rotation, and back returns to the
          // folder it was opened from, whose screen keeps its own ViewModel.
          val imageViewerViewModel: ImageViewerViewModel =
              viewModel(
                  factory =
                      viewModelFactory {
                        initializer {
                          ImageViewerViewModel(
                              fileId = fileId,
                              imageRepository =
                                  imageRepository ?: ImageRepositoryProvider.repository,
                          )
                        }
                      }
              )
          ImageViewerScreen(
              viewModel = imageViewerViewModel,
              onBack = { navigation.popBackStack() },
          )
        }

        composable(route = AllRoutes.EditChar.name) {
          EditFileCharacter(
              viewModel = activeEditFileViewModel,
              onBack = { navigation.popBackStack() },
              onSaved = { navigation.popBackStack() },
          )
        }

        composable(route = AllRoutes.EditLore.name) {
          EditFileLore(
              viewModel = activeEditFileViewModel,
              onBack = { navigation.popBackStack() },
              onSaved = { navigation.popBackStack() },
          )
        }

        composable(route = AllRoutes.Profile.name) {
          // Scoped to this entry: each visit reloads the profile and drops unsaved drafts.
          val activeProfileViewModel =
              profileViewModel
                  ?: viewModel<ProfileViewModel>(
                      factory =
                          viewModelFactory {
                            initializer {
                              ProfileViewModel(
                                  connectivityRepository = activeConnectivityRepository,
                                  profileRepository =
                                      profileRepository ?: ProfileRepositoryProvider.repository,
                                  authRepository = activeAuthRepository,
                              )
                            }
                          }
                  )
          ProfileScreen(
              viewModel = activeProfileViewModel,
              onBack = { navigation.popBackStack() },
              onTabSelected = navigation::navigateToTab,
          )
        }
      }
    }
  }
}

/**
 * Opens SignIn and clears the back stack, unless [route], the current one, is an auth screen.
 *
 * Uses the NavController directly: NavigationHelper may ignore navigation during a transition, and
 * this redirect must never be dropped, since the session end is marked as handled right after it.
 */
private fun NavHostController.showSignInAfterSessionEnded(route: String) {
  if (route == AllRoutes.SignIn.name || route == AllRoutes.SignUp.name) return
  navigate(AllRoutes.SignIn.name) {
    popUpTo(graph.id) { inclusive = true }
    launchSingleTop = true
  }
}

/**
 * Returns the ViewModel of the help [topic] for the calling screen, owned by that screen's back
 * stack entry. An injected [authRepository] also supplies the account for help preferences.
 */
@Composable
private fun helpViewModel(topic: String, authRepository: AuthRepository?): HelpViewModel {
  val repository =
      remember(authRepository) {
        authRepository?.let(HelpSeenRepositoryProvider::forAuthRepository)
            ?: HelpSeenRepositoryProvider.repository
      }
  return viewModel(factory = viewModelFactory { initializer { HelpViewModel(topic, repository) } })
}

@Preview(showBackground = true)
@Composable
fun AppPreview() {
  SampleAppTheme { JDRNexusApp() }
}

/** The topmost back stack entry of [route], or null when [route] is not on the back stack. */
private fun NavHostController.backStackEntryOrNull(route: String): NavBackStackEntry? =
    runCatching {
      getBackStackEntry(route)
    }
    .getOrNull()

/**
 * Opens the workspace at [workspaceRoute] in place of the search at [searchEntry], at its root.
 * Used when a folder result is tapped in a search that was not opened from its workspace, so there
 * is no workspace to open the folder in; the search is always opened from it in the app.
 */
private fun NavHostController.replaceSearchWith(
    workspaceRoute: String,
    searchEntry: NavBackStackEntry,
) {
  navigate(workspaceRoute) {
    popUpTo(searchEntry.destination.id) { inclusive = true }
    launchSingleTop = true
  }
}

/**
 * Returns the signed-in user's profile picture URL held by [viewModel], and asks it to read the
 * picture again each time the calling screen enters the composition. Home and Campaigns call it, so
 * a picture changed on the profile screen shows when the user comes back to them.
 */
@Composable
private fun rememberProfilePictureUrl(viewModel: ProfilePictureViewModel): String {
  LaunchedEffect(viewModel) { viewModel.refresh() }
  return viewModel.pictureUrl.collectAsState().value
}
