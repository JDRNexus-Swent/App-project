// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.help.HelpSeenRepositorySharedPreferences
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.GameDetailsDialog
import com.github.se.jdrnexus.ui.components.JdrNexusLogo
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupInvitationVM
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupManagementScreen
import com.github.se.jdrnexus.ui.gameManagement.groups.InviteDialog
import com.github.se.jdrnexus.ui.gameManagement.groups.JoinGroupDialog
import com.github.se.jdrnexus.ui.gameManagement.groups.gameManagementFieldColors
import com.github.se.jdrnexus.ui.help.HelpSheet
import com.github.se.jdrnexus.ui.help.HelpViewModel
import com.github.se.jdrnexus.ui.notification.NotificationBell
import com.github.se.jdrnexus.ui.profile.PROFILE_BUTTON_EDGE_INSET
import com.github.se.jdrnexus.ui.profile.ProfileButton
import com.github.se.jdrnexus.ui.theme.LocalAppUiColors
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Space between Campaigns cards and between the controls at the top of the list. */
private val CAMPAIGN_LIST_ITEM_GAP = 14.dp

/** The theme colours used by the game-management screen and its dialogs. */
internal data class GameManagementColors(
    val background: Color,
    val card: Color,
    val raised: Color,
    val text: Color,
    val secondaryText: Color,
    val outline: Color,
    val accent: Color,
    val accentContent: Color,
    val bannerText: Color,
    val bannerColors: List<Color>,
)

/** Reads [GameManagementColors] from the current app theme. */
@Composable
internal fun gameManagementColors(): GameManagementColors {
  val colors = MaterialTheme.colorScheme
  val extras = LocalAppUiColors.current
  return GameManagementColors(
      background = colors.background,
      card = colors.surface,
      raised = colors.surfaceContainerLowest,
      text = colors.onSurface,
      secondaryText = colors.onSurfaceVariant,
      outline = colors.outline,
      accent = colors.primary,
      accentContent = colors.onPrimary,
      bannerText = extras.bannerText,
      bannerColors = extras.bannerColors,
  )
}

/**
 * Displays the signed-in user's campaign groups and their available actions.
 *
 * Selecting "Enter workspace" invokes [onEnterWorkspace] with that group's ID so the destination
 * can load its shared files. Selecting "Play" invokes [onPlay] with that group's ID and the user's
 * role in it, so the destination can open the matching game screen. [gameManagementViewModel]
 * provides the loading and creation state. [helpViewModel] decides when the help sheet is shown: by
 * itself on the first visit on this device, then when the top bar's help button is tapped. The top
 * bar's profile button, shown only when [onProfileClick] is given, invokes it and shows
 * [profilePictureUrl], the signed-in user's picture (empty for none). Its notification bell, shown
 * only when [onNotificationsClick] is given, invokes it and shows [unreadNotificationCount] on its
 * badge. A [focusGroupId] opens the list on that group's card. A border fades out after the
 * first-visit help check finishes and any open help sheet closes.
 */
@Composable
fun GameManagementScreen(
    onEnterWorkspace: (String) -> Unit,
    onPlay: (String, GroupRole) -> Unit,
    onManageGroup: (String) -> Unit,
    onPlanSession: (String) -> Unit,
    onTabSelected: (String) -> Unit,
    gameManagementViewModel: GameManagementViewModel,
    helpViewModel: HelpViewModel =
        viewModel(
            factory =
                HelpViewModel.factory(
                    topic = CAMPAIGNS_HELP_TOPIC,
                    repository = HelpSeenRepositorySharedPreferences(LocalContext.current),
                )
        ),
    onProfileClick: (() -> Unit)? = null,
    profilePictureUrl: String = "",
    unreadNotificationCount: Int = 0,
    onNotificationsClick: (() -> Unit)? = null,
    focusGroupId: String? = null,
) {
  val uiState by gameManagementViewModel.uiState.collectAsState()
  val isOnline by gameManagementViewModel.isOnline.collectAsState()
  val helpState by helpViewModel.uiState.collectAsState()
  LaunchedEffect(gameManagementViewModel) { gameManagementViewModel.loadGroups() }
  RequestNotificationPermissionForReminders(hasPlannedSession = uiState.nextSessions.isNotEmpty())

  GameManagementScreenContent(
      uiState = uiState,
      onCreateGroupClick = gameManagementViewModel::openCreateDialog,
      onGroupNameChanged = gameManagementViewModel::onGroupNameChanged,
      onGroupDescriptionChanged = gameManagementViewModel::onGroupDescriptionChanged,
      onShowGroupDetails = gameManagementViewModel::openGroupDetails,
      onDismissGroupDetails = gameManagementViewModel::closeGroupDetails,
      onCreateGroup = { gameManagementViewModel.createGroup(uiState.groupName) },
      onDismissCreateDialog = gameManagementViewModel::closeCreateDialog,
      onRetryLoad = gameManagementViewModel::loadGroups,
      onDismissSuccess = gameManagementViewModel::dismissSuccessMessage,
      onEnterWorkspace = onEnterWorkspace,
      onPlay = onPlay,
      onManageGroup = onManageGroup,
      onPlanSession = onPlanSession,
      invitationVM = gameManagementViewModel,
      onTabSelected = onTabSelected,
      isOnline = isOnline,
      showHelp = helpState.showHelp,
      allowFocusHighlight = allowsFocusHighlight(helpState),
      onHelpClick = helpViewModel::onHelpClicked,
      onHelpDismiss = helpViewModel::onHelpDismissed,
      onProfileClick = onProfileClick,
      profilePictureUrl = profilePictureUrl,
      unreadNotificationCount = unreadNotificationCount,
      onNotificationsClick = onNotificationsClick,
      focusGroupId = focusGroupId,
  )
}

/**
 * Renders the game-management screen from state and callbacks. It only keeps which invitation
 * dialog is open; codes and join results come from [uiState].
 *
 * @param onPlay receives the group ID and the user's role when a card's Play button is tapped.
 * @param invitationVM receives the invite and join actions of the dialogs.
 * @param isOnline whether the device is online. Offline, creating, joining and inviting need the
 *   server, so their buttons are disabled with a "Needs a connection" line; the groups stay
 *   visible.
 * @param allowFocusHighlight whether first-visit help has been checked and is closed.
 * @param showHelp whether the help sheet with [campaignHelpPages] is shown.
 * @param onHelpClick called by the top bar's help button.
 * @param onHelpDismiss called once the help sheet has been closed.
 * @param onProfileClick called by the top bar's profile button, which is hidden when null.
 * @param profilePictureUrl the signed-in user's picture shown by the profile button; empty for
 *   none.
 * @param unreadNotificationCount the signed-in user's unread notifications, shown on the bell's
 *   badge.
 * @param onNotificationsClick called by the top bar's notification bell, which is hidden when null.
 * @param renderDialogsAsWindow whether dialogs open in their own window; tests render them inline.
 * @param onGroupDescriptionChanged called when the description is edited in the create dialog.
 * @param onShowGroupDetails called with a group's id by the info button of its card.
 * @param onDismissGroupDetails called when the group details popup is closed.
 * @param focusGroupId the group whose card the list jumps to once the groups load. Its border
 *   starts when [allowFocusHighlight] is true. Null opens the list at the top.
 */
@Composable
internal fun GameManagementScreenContent(
    uiState: GameManagementUiState,
    onCreateGroupClick: () -> Unit,
    onGroupNameChanged: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onDismissCreateDialog: () -> Unit,
    onRetryLoad: () -> Unit,
    onDismissSuccess: () -> Unit,
    onEnterWorkspace: (String) -> Unit,
    onPlay: (String, GroupRole) -> Unit,
    onManageGroup: (String) -> Unit,
    onPlanSession: (String) -> Unit,
    invitationVM: GroupInvitationVM,
    onTabSelected: (String) -> Unit,
    isOnline: Boolean = true,
    showHelp: Boolean = false,
    allowFocusHighlight: Boolean = !showHelp,
    onHelpClick: () -> Unit = {},
    onHelpDismiss: () -> Unit = {},
    onProfileClick: (() -> Unit)? = null,
    profilePictureUrl: String = "",
    unreadNotificationCount: Int = 0,
    onNotificationsClick: (() -> Unit)? = null,
    renderDialogsAsWindow: Boolean = true,
    onGroupDescriptionChanged: (String) -> Unit = {},
    onShowGroupDetails: (String) -> Unit = {},
    onDismissGroupDetails: () -> Unit = {},
    focusGroupId: String? = null,
) {
  val colors = gameManagementColors()
  var inviteGroupId by rememberSaveable { mutableStateOf<String?>(null) }
  var isJoinDialogOpen by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(uiState.joinState) {
    if (uiState.joinState is JoinState.Joined) isJoinDialogOpen = false
  }

  Scaffold(
      containerColor = colors.background,
      topBar = {
        GameManagementHeader(
            colors = colors,
            onHelpClick = onHelpClick,
            onProfileClick = onProfileClick,
            profilePictureUrl = profilePictureUrl,
            unreadNotificationCount = unreadNotificationCount,
            onNotificationsClick = onNotificationsClick,
        )
      },
      bottomBar = {
        ScreenBottomBar(
            selectedTab = "Campaigns",
            onTabSelected = onTabSelected,
        )
      },
  ) { contentPadding ->
    val listState = rememberLazyListState()
    val focusBorderAlpha = remember { Animatable(0f) }
    CampaignCardFocusEffect(
        focusGroupId = focusGroupId,
        loadState = uiState.loadState,
        groups = uiState.groups,
        listState = listState,
        borderAlpha = focusBorderAlpha,
        allowHighlight = allowFocusHighlight,
    )
    val itemSpacing = Arrangement.spacedBy(CAMPAIGN_LIST_ITEM_GAP)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = itemSpacing,
    ) {
      // The heading and actions occupy one lazy item, even when a message appears.
      item {
        Column(verticalArrangement = itemSpacing) {
          GroupHeading(uiState = uiState, colors = colors)
          if (uiState.loadState != GroupLoadState.SignedOut) {
            CreateGroupButton(
                colors = colors,
                onClick = onCreateGroupClick,
                enabled = isOnline,
                modifier = Modifier.testTag(C.Tag.game_management_create_group),
            )
            JoinGroupButton(
                colors = colors,
                onClick = {
                  // Clears the result of an earlier join, so its error isn't shown again.
                  invitationVM.resetJoinState()
                  isJoinDialogOpen = true
                },
                enabled = isOnline,
                modifier = Modifier.testTag(C.Tag.join_group_button),
            )
            if (!isOnline) NeedsConnectionHint(isOnline = false)
          }
          uiState.createdGroupName?.let { groupName ->
            SuccessBanner(
                message = stringResource(R.string.groups_created, groupName),
                colors = colors,
                onDismiss = onDismissSuccess,
            )
          }
        }
      }
      when (uiState.loadState) {
        GroupLoadState.Loading -> item { GroupLoadingCard(colors) }
        GroupLoadState.SignedOut ->
            item {
              Text(
                  text = stringResource(R.string.groups_signed_out),
                  color = colors.secondaryText,
                  modifier = Modifier.padding(vertical = 16.dp),
              )
            }
        GroupLoadState.Error ->
            item {
              GroupLoadError(
                  colors = colors,
                  onRetry = onRetryLoad,
              )
            }
        GroupLoadState.Empty ->
            item {
              EmptyGroupsCard(
                  colors = colors,
                  onCreateGroup = onCreateGroupClick,
                  createEnabled = isOnline,
              )
            }
        GroupLoadState.Success ->
            if (uiState.groups.isEmpty()) {
              item {
                EmptyGroupsCard(
                    colors = colors,
                    onCreateGroup = onCreateGroupClick,
                    createEnabled = isOnline,
                )
              }
            } else {
              items(uiState.groups, key = { it.group.id }) { userGroup ->
                CampaignGroupCard(
                    group = userGroup.group,
                    isGameMaster = userGroup.role == GroupRole.GAME_MASTER,
                    nextSession = uiState.nextSessions[userGroup.group.id],
                    colors = colors,
                    onEnterWorkspace = { onEnterWorkspace(userGroup.group.id) },
                    onPlay = { onPlay(userGroup.group.id, userGroup.role) },
                    onManageGroup = { onManageGroup(userGroup.group.id) },
                    onPlanSession = { onPlanSession(userGroup.group.id) },
                    onInvite = {
                      invitationVM.loadInvitation(userGroup.group.id)
                      inviteGroupId = userGroup.group.id
                    },
                    // Another group's request would cancel the running one, so the invite
                    // buttons stay disabled while a code loads. Codes live on the server, so
                    // inviting also needs a connection.
                    inviteEnabled = isOnline && uiState.invitationState != InvitationState.Loading,
                    onShowDetails = { onShowGroupDetails(userGroup.group.id) },
                    focusBorderAlpha =
                        if (userGroup.group.id == focusGroupId) focusBorderAlpha.value else 0f,
                )
              }
            }
      }
      item {
        Text(
            text = stringResource(R.string.groups_creation_footnote),
            color = colors.secondaryText,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
      }
    }
  }

  val invitedGroup = uiState.groups.firstOrNull { it.group.id == inviteGroupId }?.group
  // Forgets a group that left the list, so the dialog doesn't reopen by itself if it comes back.
  LaunchedEffect(inviteGroupId, invitedGroup == null) {
    if (invitedGroup == null) inviteGroupId = null
  }
  if (invitedGroup != null) {
    // The invite code and state belong to the group in uiState.inviteCodeGroupId. While they belong
    // to another group, the dialog shows its loading state without a code.
    val isStateOfInvitedGroup = uiState.inviteCodeGroupId == invitedGroup.id
    InviteDialog(
        groupName = invitedGroup.name,
        code = uiState.inviteCode.takeIf { isStateOfInvitedGroup },
        state = if (isStateOfInvitedGroup) uiState.invitationState else InvitationState.Loading,
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onRetry = { invitationVM.loadInvitation(invitedGroup.id) },
        onRegenerate = { invitationVM.regenerateInvitation(invitedGroup.id) },
        onDismiss = { inviteGroupId = null },
    )
  }
  if (isJoinDialogOpen) {
    JoinGroupDialog(
        state = uiState.joinState,
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onClearError = invitationVM::resetJoinState,
        onJoin = invitationVM::joinGroup,
        onDismiss = { isJoinDialogOpen = false },
    )
  }

  uiState.groups
      .firstOrNull { it.group.id == uiState.detailsGroupId }
      ?.let { userGroup ->
        GameDetailsDialog(
            title = userGroup.group.name,
            description = userGroup.group.description,
            placeLine = null,
            isMember = false,
            onDismiss = onDismissGroupDetails,
            renderAsWindow = renderDialogsAsWindow,
        )
      }

  if (uiState.isCreateDialogOpen) {
    CreateGroupDialog(
        uiState = uiState,
        colors = colors,
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onNameChanged = onGroupNameChanged,
        onDescriptionChanged = onGroupDescriptionChanged,
        onCreate = onCreateGroup,
        onDismiss = onDismissCreateDialog,
    )
  }

  if (showHelp) {
    val helpPages = remember { campaignHelpPages() }
    HelpSheet(pages = helpPages, onDismiss = onHelpDismiss)
  }
}

/**
 * Shows the profile, app identity, help button and notification bell at the top of the screen. The
 * help button calls [onHelpClick] and the profile button, shown when [onProfileClick] is not null,
 * calls it and shows [profilePictureUrl]. The bell, shown when [onNotificationsClick] is not null,
 * calls it and shows [unreadNotificationCount] on its badge.
 */
@Composable
private fun GameManagementHeader(
    colors: GameManagementColors,
    onHelpClick: () -> Unit,
    onProfileClick: (() -> Unit)?,
    profilePictureUrl: String,
    unreadNotificationCount: Int,
    onNotificationsClick: (() -> Unit)?,
) {
  AppTopBar(
      title = "JDRNexus",
      titleContent = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          JdrNexusLogo(Modifier.size(28.dp))
          Text(
              text = "JDRNexus",
              color = colors.text,
              fontFamily = FontFamily.Serif,
              fontSize = 17.sp,
              lineHeight = 18.sp,
          )
        }
      },
      leadingContent = {
        if (onProfileClick != null) {
          ProfileButton(
              onClick = onProfileClick,
              pictureUrl = profilePictureUrl,
              modifier = Modifier.padding(start = PROFILE_BUTTON_EDGE_INSET),
          )
        }
      },
      trailingContent = {
        IconButton(
            onClick = onHelpClick,
            modifier = Modifier.size(38.dp).testTag(C.Tag.help_button),
        ) {
          Icon(
              Icons.AutoMirrored.Outlined.HelpOutline,
              contentDescription = stringResource(R.string.help_button_description),
              tint = colors.accent,
          )
        }
        // Shown only when the caller can open the notifications, so the bell is never dead.
        if (onNotificationsClick != null) {
          NotificationBell(
              unreadCount = unreadNotificationCount,
              onClick = onNotificationsClick,
          )
        }
      },
  )
}

/** Displays the group section title and the loaded group count, when available. */
@Composable
private fun GroupHeading(uiState: GameManagementUiState, colors: GameManagementColors) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
          text = stringResource(R.string.groups_heading),
          color = colors.text,
          fontFamily = FontFamily.Serif,
          fontSize = 27.sp,
          letterSpacing = 1.2.sp,
          modifier = Modifier.weight(1f),
      )
      Box(Modifier.width(26.dp).height(1.dp).background(colors.outline))
      Text("◆", color = colors.accent, fontSize = 8.sp, modifier = Modifier.padding(start = 8.dp))
    }
    val subtitle =
        if (uiState.loadState is GroupLoadState.Success) {
          val count = uiState.groups.size
          pluralStringResource(R.plurals.groups_subtitle_count, count, count)
        } else {
          stringResource(R.string.groups_subtitle)
        }
    Text(
        text = subtitle,
        color = colors.secondaryText,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 4.dp),
    )
  }
}

/** Presents a successful group-creation message with a dismiss action. */
@Composable
private fun SuccessBanner(
    message: String,
    colors: GameManagementColors,
    onDismiss: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(colors.card)
              .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.accent)
    Text(
        message,
        color = colors.text,
        fontSize = 12.sp,
        modifier = Modifier.weight(1f).padding(start = 8.dp),
    )
    TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 6.dp)) {
      Text(stringResource(R.string.common_dismiss), color = colors.secondaryText, fontSize = 10.sp)
    }
  }
}

/** Shows progress while the user's groups are being loaded. */
@Composable
private fun GroupLoadingCard(colors: GameManagementColors) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(colors.card)
              .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
              .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
        stringResource(R.string.groups_heading),
        color = colors.text,
        fontFamily = FontFamily.Serif,
        fontSize = 21.sp,
        modifier = Modifier.align(Alignment.Start),
    )
    CircularProgressIndicator(
        color = colors.accent,
        modifier = Modifier.size(30.dp),
        strokeWidth = 2.dp,
    )
    Text(stringResource(R.string.groups_loading_title), color = colors.text, fontSize = 12.sp)
    Text(
        stringResource(R.string.groups_loading_hint),
        color = colors.secondaryText,
        fontSize = 11.sp,
    )
  }
}

/** Displays a group-loading error and lets the user retry. */
@Composable
private fun GroupLoadError(
    colors: GameManagementColors,
    onRetry: () -> Unit,
) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(colors.card)
              .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
              .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        stringResource(R.string.groups_error_load),
        color = colors.text,
        fontFamily = FontFamily.Serif,
        fontSize = 21.sp,
    )
    Text(
        stringResource(R.string.groups_error_load_hint),
        color = colors.secondaryText,
        fontSize = 12.sp,
    )
    OutlinedActionButton(
        label = stringResource(R.string.groups_retry_loading),
        colors = colors,
        onClick = onRetry,
    )
  }
}

/**
 * Prompts users without groups to create their first campaign group. [createEnabled] is false
 * offline, since creating a group needs the server.
 */
@Composable
private fun EmptyGroupsCard(
    colors: GameManagementColors,
    onCreateGroup: () -> Unit,
    createEnabled: Boolean,
) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(colors.card)
              .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
              .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(Icons.Filled.Person, contentDescription = null, tint = colors.accent)
    Text(
        stringResource(R.string.groups_empty_title),
        color = colors.text,
        fontFamily = FontFamily.Serif,
        fontSize = 23.sp,
        letterSpacing = 1.sp,
    )
    Text(
        stringResource(R.string.groups_empty_hint),
        color = colors.secondaryText,
        fontSize = 12.sp,
    )
    PrimaryActionButton(
        label = stringResource(R.string.groups_create_first),
        colors = colors,
        onClick = onCreateGroup,
        enabled = createEnabled,
    )
  }
}

/**
 * The "Create a new group" button at the top of the Campaigns screen; calls [onClick]. Disabled
 * when [enabled] is false.
 */
@Composable
internal fun CreateGroupButton(
    colors: GameManagementColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.fillMaxWidth().height(48.dp),
      shape = RoundedCornerShape(50),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = colors.accent,
              contentColor = colors.accentContent,
          ),
  ) {
    Icon(
        Icons.Filled.Add,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(stringResource(R.string.groups_create_new), fontWeight = FontWeight.Medium)
  }
}

/**
 * The "Join a group" button at the top of the Campaigns screen; calls [onClick]. Disabled when
 * [enabled] is false.
 */
@Composable
internal fun JoinGroupButton(
    colors: GameManagementColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  OutlinedActionButton(
      label = stringResource(R.string.join_group_action),
      colors = colors,
      icon = { Icon(Icons.AutoMirrored.Filled.Login, null, Modifier.size(16.dp)) },
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
  )
}

/**
 * Shows a campaign's details and actions appropriate to the user's role.
 *
 * @param onManageGroup opens the group's members: "Manage group" for the Game Master, "See group
 *   members" for a player.
 * @param nextSession the group's next session, shown to every member under the details, or null.
 * @param onPlanSession opens the group's session planning screen; only the Game Master sees its
 *   button, "Plan session", or "Edit session" while [nextSession] is set.
 * @param highlighted the parts the Campaigns help points at: they are outlined and the rest of the
 *   card is faded. Empty on the Campaigns screen, where the card is drawn as is.
 * @param onShowDetails opens the group's details popup, from the info button next to the member
 *   count.
 * @param focusBorderAlpha opacity of the accent border around the whole card that marks the group
 *   Home opened; 0 draws no border.
 */
@Composable
internal fun CampaignGroupCard(
    group: CampaignGroup,
    isGameMaster: Boolean,
    nextSession: PlannedSession?,
    colors: GameManagementColors,
    onEnterWorkspace: () -> Unit,
    onPlay: () -> Unit,
    onManageGroup: () -> Unit,
    onPlanSession: () -> Unit,
    onInvite: () -> Unit,
    inviteEnabled: Boolean,
    onShowDetails: () -> Unit,
    highlighted: Set<CampaignCardElement> = emptySet(),
    focusBorderAlpha: Float = 0f,
) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clip(CAMPAIGN_CARD_SHAPE)
              .background(colors.card)
              .border(1.dp, colors.outline, CAMPAIGN_CARD_SHAPE)
              .campaignCardFocusBorder(group.id, focusBorderAlpha, colors.accent),
  ) {
    Box(Modifier.campaignCardHighlight(null, highlighted, colors)) {
      CampaignBanner(groupName = group.name, colors = colors)
    }
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        RoleBadge(
            isGameMaster = isGameMaster,
            colors = colors,
            modifier =
                Modifier.campaignCardHighlight(CampaignCardElement.ROLE, highlighted, colors),
        )
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.groups_card_label),
            color = colors.secondaryText,
            fontSize = 10.sp,
            modifier = Modifier.campaignCardHighlight(null, highlighted, colors),
        )
      }
      Text(
          text = group.name,
          color = colors.text,
          fontFamily = FontFamily.Serif,
          fontSize = 21.sp,
          letterSpacing = 0.8.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 7.dp).campaignCardHighlight(null, highlighted, colors),
      )
      val memberCount = group.participantIds.size
      val members =
          pluralStringResource(R.plurals.group_management_member_count, memberCount, memberCount)
      Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
              Modifier.padding(bottom = if (nextSession == null) 6.dp else 0.dp)
                  .campaignCardHighlight(null, highlighted, colors),
      ) {
        Text(
            text = members,
            color = colors.secondaryText,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(
            onClick = onShowDetails,
            modifier = Modifier.testTag(C.Tag.campaignGroupDetails(group.id)),
        ) {
          Icon(
              Icons.Outlined.Info,
              contentDescription = stringResource(R.string.campaign_group_details),
              tint = colors.secondaryText,
              modifier = Modifier.size(16.dp),
          )
        }
      }
      if (nextSession != null) {
        val startText = formatSessionStart(nextSession.dateTime)
        Text(
            text = stringResource(R.string.group_next_session, startText, nextSession.placeName),
            color = colors.text,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier.padding(bottom = 10.dp)
                    .campaignCardHighlight(null, highlighted, colors)
                    .testTag(C.Tag.group_next_session),
        )
      }
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PlayButton(
            colors = colors,
            onClick = onPlay,
            modifier =
                Modifier.weight(2f)
                    .campaignCardHighlight(CampaignCardElement.PLAY, highlighted, colors)
                    .testTag(C.Tag.play_button),
        )
        OutlinedActionButton(
            label = stringResource(R.string.enter_workspace_action),
            colors = colors,
            icon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp)) },
            onClick = onEnterWorkspace,
            modifier =
                Modifier.weight(3f)
                    .campaignCardHighlight(CampaignCardElement.ENTER_WORKSPACE, highlighted, colors)
                    .testTag(C.Tag.enter_workspace_button),
        )
      }
      // Wraps, so on a narrow screen or with a large font a button moves to a second line instead
      // of being squeezed.
      FlowRow(
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
            onClick = onManageGroup,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
            modifier =
                Modifier.campaignCardHighlight(null, highlighted, colors)
                    .testTag(C.Tag.group_members_button),
        ) {
          Icon(
              if (isGameMaster) Icons.Filled.Settings else Icons.Filled.People,
              null,
              tint = colors.accent,
              modifier = Modifier.size(13.dp),
          )
          Text(
              stringResource(
                  if (isGameMaster) R.string.manage_group_action
                  else R.string.see_group_members_action
              ),
              color = colors.text,
              fontSize = 10.sp,
              maxLines = 1,
              modifier = Modifier.padding(start = 4.dp),
          )
        }
        if (isGameMaster) {
          Text(
              "·",
              color = colors.outline,
              modifier = Modifier.campaignCardHighlight(null, highlighted, colors),
          )
          TextButton(
              onClick = onInvite,
              enabled = inviteEnabled,
              contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
              modifier =
                  Modifier.campaignCardHighlight(CampaignCardElement.INVITE, highlighted, colors)
                      .testTag(C.Tag.invite_button),
          ) {
            Icon(
                Icons.Filled.PersonAdd,
                null,
                tint = if (inviteEnabled) colors.accent else colors.secondaryText,
                modifier = Modifier.size(13.dp),
            )
            Text(
                stringResource(R.string.invite_action),
                color = if (inviteEnabled) colors.text else colors.secondaryText,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
          }
          Text(
              "·",
              color = colors.outline,
              modifier = Modifier.campaignCardHighlight(null, highlighted, colors),
          )
          TextButton(
              onClick = onPlanSession,
              contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
              modifier =
                  Modifier.campaignCardHighlight(null, highlighted, colors)
                      .testTag(C.Tag.plan_session_button),
          ) {
            Icon(
                Icons.Filled.Event,
                null,
                tint = colors.accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                stringResource(
                    if (nextSession == null) R.string.plan_session_action
                    else R.string.edit_session_action
                ),
                color = colors.text,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * The badge naming a member's role in a group: a gear and "GameMaster", or a person and "Player".
 * Shared by [CampaignGroupCard] and the member cards of [GroupManagementScreen], so both show the
 * same role badge.
 */
@Composable
internal fun RoleBadge(
    isGameMaster: Boolean,
    colors: GameManagementColors,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier =
          modifier
              .clip(RoundedCornerShape(5.dp))
              .background(colors.raised)
              .padding(horizontal = 7.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        if (isGameMaster) Icons.Filled.Settings else Icons.Filled.Person,
        contentDescription = null,
        modifier = Modifier.size(11.dp),
        tint = colors.accent,
    )
    Text(
        stringResource(if (isGameMaster) R.string.role_game_master else R.string.role_player),
        color = colors.accent,
        fontSize = 9.sp,
        modifier = Modifier.padding(start = 4.dp),
    )
  }
}

/**
 * Formats [dateTime] with a medium date and a short time in the default locale, so the phone's
 * language decides the order and the separator.
 */
internal fun formatSessionStart(dateTime: LocalDateTime): String =
    dateTime.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

/** Renders the decorative campaign banner using the selected theme colors. */
@Composable
private fun CampaignBanner(groupName: String, colors: GameManagementColors) {
  Box(
      modifier =
          Modifier.fillMaxWidth()
              .height(82.dp)
              .background(Brush.horizontalGradient(colors.bannerColors)),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = "✦     ${groupName.take(1).uppercase()}     ✦",
        color = colors.bannerText.copy(alpha = 0.75f),
        fontFamily = FontFamily.Serif,
        fontSize = 24.sp,
        letterSpacing = 8.sp,
    )
  }
}

/** Renders a filled action button used for primary calls to action. */
@Composable
private fun PrimaryActionButton(
    label: String,
    colors: GameManagementColors,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth().height(44.dp),
      shape = RoundedCornerShape(12.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = colors.accent,
              contentColor = colors.accentContent,
          ),
  ) {
    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(label, fontSize = 12.sp)
  }
}

/** Renders the filled button that opens a group's game screen. */
@Composable
private fun PlayButton(
    colors: GameManagementColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Button(
      onClick = onClick,
      modifier = modifier.height(42.dp),
      shape = RoundedCornerShape(10.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = colors.accent,
              contentColor = colors.accentContent,
          ),
      contentPadding = PaddingValues(horizontal = 12.dp),
  ) {
    Icon(Icons.Filled.PlayArrow, null, Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(
        stringResource(R.string.play_action),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Renders an outlined action button with optional leading icon content.
 *
 * @param icon Optional composable content placed before the button label.
 */
@Composable
private fun OutlinedActionButton(
    modifier: Modifier = Modifier,
    label: String,
    colors: GameManagementColors,
    onClick: () -> Unit,
    icon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.fillMaxWidth().height(42.dp),
      shape = RoundedCornerShape(10.dp),
      border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = colors.raised,
              contentColor = colors.accent,
          ),
      contentPadding = PaddingValues(horizontal = 12.dp),
  ) {
    icon?.invoke()
    if (icon != null) Spacer(Modifier.width(8.dp))
    Text(
        label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Collects the required group name and the optional description, and reports validation, progress,
 * and creation errors. While [isOnline] is false, "Create group" is disabled and a "Needs a
 * connection" line explains why.
 */
@Composable
private fun CreateGroupDialog(
    uiState: GameManagementUiState,
    colors: GameManagementColors,
    isOnline: Boolean,
    renderAsWindow: Boolean,
    onNameChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
  var nameTouched by rememberSaveable { mutableStateOf(false) }
  val nameIsEmpty = uiState.groupName.isBlank()
  val showRequiredError = nameTouched && nameIsEmpty
  val isFailure = uiState.createError != null && !nameIsEmpty
  val fieldColors = gameManagementFieldColors(colors)
  val dialogContent: @Composable () -> Unit = {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.card)
                .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
                // Scrolls when the screen is too short for both fields, e.g. in landscape.
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
                .testTag(C.Tag.game_management_create_group_dialog),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.groups_dialog_title),
            color = colors.text,
            fontFamily = FontFamily.Serif,
            fontSize = 23.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, enabled = !uiState.isCreatingGroup) {
          Icon(
              Icons.Filled.Close,
              contentDescription = stringResource(R.string.common_close),
              tint = colors.secondaryText,
          )
        }
      }
      Text(
          stringResource(R.string.groups_dialog_subtitle),
          color = colors.secondaryText,
          fontSize = 12.sp,
      )
      Text(stringResource(R.string.groups_dialog_name_label), color = colors.text, fontSize = 11.sp)
      if (showRequiredError) {
        Text(
            stringResource(R.string.groups_create_name_required),
            color = MaterialTheme.colorScheme.error,
            fontSize = 11.sp,
        )
      }
      OutlinedTextField(
          value = uiState.groupName,
          onValueChange = {
            nameTouched = true
            onNameChanged(it)
          },
          enabled = !uiState.isCreatingGroup,
          placeholder = { Text(stringResource(R.string.groups_dialog_name_placeholder)) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          isError = showRequiredError || isFailure,
          supportingText = {
            if (!showRequiredError) {
              Text(stringResource(R.string.groups_dialog_name_hint), color = colors.secondaryText)
            }
          },
          colors = fieldColors,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_management_group_name),
      )
      Text(
          stringResource(R.string.create_group_description_title),
          color = colors.text,
          fontSize = 11.sp,
      )
      OutlinedTextField(
          value = uiState.groupDescription,
          onValueChange = onDescriptionChanged,
          enabled = !uiState.isCreatingGroup,
          placeholder = { Text(stringResource(R.string.create_group_description_placeholder)) },
          minLines = 2,
          maxLines = 4,
          shape = RoundedCornerShape(10.dp),
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          supportingText = {
            Text(
                stringResource(
                    R.string.group_description_counter,
                    uiState.groupDescription.length,
                    CampaignGroup.MAX_DESCRIPTION_LENGTH,
                ),
                color = colors.secondaryText,
            )
          },
          colors = fieldColors,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.create_group_description),
      )
      if (uiState.isCreatingGroup) {
        Text(
            stringResource(R.string.groups_dialog_creating_wait),
            color = colors.secondaryText,
            fontSize = 11.sp,
        )
      }
      if (isFailure && uiState.createError == CreateGroupError.NOT_SIGNED_IN) {
        // Retrying can't fix a signed-out user, so don't suggest checking the connection.
        Text(
            stringResource(R.string.groups_create_not_signed_in),
            color = MaterialTheme.colorScheme.error,
            fontSize = 12.sp,
        )
      } else if (isFailure) {
        Text(
            stringResource(R.string.groups_create_failed),
            color = MaterialTheme.colorScheme.error,
            fontSize = 12.sp,
        )
        Text(
            stringResource(R.string.groups_create_failed_hint),
            color = colors.secondaryText,
            fontSize = 11.sp,
        )
      }
      NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.create_group_needs_connection)
      Button(
          onClick = onCreate,
          enabled = isOnline && !nameIsEmpty && !uiState.isCreatingGroup,
          modifier =
              Modifier.fillMaxWidth()
                  .height(44.dp)
                  .testTag(C.Tag.game_management_create_group_confirm),
          shape = RoundedCornerShape(10.dp),
          colors =
              ButtonDefaults.buttonColors(
                  containerColor = colors.accent,
                  contentColor = colors.accentContent,
              ),
      ) {
        if (uiState.isCreatingGroup) {
          CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              color = colors.accentContent,
              strokeWidth = 2.dp,
          )
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.groups_dialog_creating))
        } else {
          if (isFailure) {
            Icon(Icons.Filled.Settings, null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.groups_dialog_retry))
          } else {
            Icon(Icons.Filled.Add, null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.groups_dialog_create))
          }
        }
      }
      TextButton(
          onClick = onDismiss,
          enabled = !uiState.isCreatingGroup,
          modifier = Modifier.align(Alignment.CenterHorizontally),
      ) {
        Text(stringResource(R.string.common_cancel), color = colors.secondaryText, fontSize = 11.sp)
      }
    }
  }
  if (renderAsWindow) {
    Dialog(onDismissRequest = { if (!uiState.isCreatingGroup) onDismiss() }) { dialogContent() }
  } else {
    dialogContent()
  }
}

/** Previews the screen with sample GM and player groups in dark theme. */
@Preview(showBackground = true, name = "Game management · dark")
@Composable
private fun GameManagementScreenPreview() {
  SampleAppTheme(darkTheme = true) {
    GameManagementScreenContent(
        uiState =
            GameManagementUiState(
                groups =
                    listOf(
                        UserGroup(
                            group =
                                CampaignGroup(
                                    id = "tides",
                                    name = "Tides of the Black Depths",
                                    description = "Pathfinder 2e",
                                    gameMasterId = "current-user",
                                    participantIds =
                                        listOf(
                                            "current-user",
                                            "player-1",
                                            "player-2",
                                            "player-3",
                                            "player-4",
                                            "player-5",
                                        ),
                                ),
                            role = GroupRole.GAME_MASTER,
                        ),
                        UserGroup(
                            group =
                                CampaignGroup(
                                    id = "clockwork",
                                    name = "Clockwork Dominion",
                                    description = "D&D 5e · GM Aria",
                                    gameMasterId = "another-user",
                                    participantIds =
                                        listOf(
                                            "current-user",
                                            "player-2",
                                            "player-3",
                                            "player-4",
                                            "player-5",
                                        ),
                                ),
                            role = GroupRole.PLAYER,
                        ),
                    ),
                loadState = GroupLoadState.Success,
            ),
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
        invitationVM = NoOpInvitationVM,
        onTabSelected = {},
    )
  }
}

/**
 * A [GroupInvitationVM] whose actions do nothing, for previews and tests that only render the
 * screen.
 */
internal object NoOpInvitationVM : GroupInvitationVM {
  override fun loadInvitation(groupId: String) = Unit

  override fun regenerateInvitation(groupId: String) = Unit

  override fun joinGroup(code: String) = Unit

  override fun resetJoinState() = Unit
}
