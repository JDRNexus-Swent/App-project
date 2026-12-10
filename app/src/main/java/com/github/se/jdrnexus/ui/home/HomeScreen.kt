// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.authentication.AuthStatus
import com.github.se.jdrnexus.ui.authentication.AuthViewModel
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.useLandscapeLayout
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.notification.NotificationBell
import com.github.se.jdrnexus.ui.profile.PROFILE_BUTTON_EDGE_INSET
import com.github.se.jdrnexus.ui.profile.ProfileButton

/**
 * Home: the top and bottom bars around three sections (Upcoming sessions, Near you, Recent groups)
 * and the Dice and Soundboard buttons. Portrait shows the sections in one scrolling column above a
 * fixed tool bar; landscape shows Upcoming on the left, Near you and Recent groups in the middle
 * and the tools on the right.
 *
 * Each section's content is a slot that draws no header, no padding and no vertical scroll
 * container; a null slot hides the section with its header. [upcomingSessions] receives whether the
 * landscape layout is used; [recentGroups] receives whether its buttons are enabled, false while a
 * sign-out is pending. [groupLoadState] decides what replaces the group sections:
 * [GroupLoadState.Empty] shows a card offering Campaigns (through [onGroupManagementClick]) instead
 * of Upcoming sessions and Recent groups, [GroupLoadState.Error] shows a card whose button calls
 * [onRetryGroups]; every other state, [GroupLoadState.Success] by default, shows the slots. In the
 * two card states [upcomingSessions] and [recentGroups] are not shown. Near you and the tools are
 * never replaced. While a sign-out is pending the top bar buttons, the tabs, the tools and the
 * no-group button do nothing; the retry button stays enabled because it navigates nowhere.
 * [onPersonalSpaceClick] serves the Files tab of the bottom bar.
 */
@Composable
fun HomeScreen(
    viewModel: AuthViewModel,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit = {},
    onPersonalSpaceClick: () -> Unit = {},
    onDiceClick: () -> Unit = {},
    onSoundboardClick: () -> Unit = {},
    onGroupManagementClick: () -> Unit = {},
    onHomeClick: () -> Unit = {},
    onMapClick: () -> Unit = {},
    unreadNotificationCount: Int = 0,
    onNotificationsClick: (() -> Unit)? = null,
    // Opens the profile screen; the top bar shows the profile button only when it is given.
    onProfileClick: (() -> Unit)? = null,
    // URL of the signed-in user's profile picture, shown by the profile button; empty for none.
    profilePictureUrl: String = "",
    groupLoadState: GroupLoadState = GroupLoadState.Success,
    onRetryGroups: () -> Unit = {},
    upcomingSessions: (@Composable (landscape: Boolean) -> Unit)? = null,
    nearYou: (@Composable () -> Unit)? = null,
    recentGroups: (@Composable (enabled: Boolean) -> Unit)? = null,
) {

  val uiState by viewModel.uiState.collectAsState()
  val logoutRequested = remember { mutableStateOf(false) }
  val canNavigate = { !logoutRequested.value && uiState.status !is AuthStatus.Loading }
  val context = LocalContext.current
  val colors = MaterialTheme.colorScheme

  // Keyed on the flag, not the status: a sign-out that ends at once never shows Loading.
  LaunchedEffect(uiState.isSignedOut) {
    if (uiState.isSignedOut) {
      logoutRequested.value = false
      viewModel.onSignedOutHandled()
      onLogout()
    }
  }
  LaunchedEffect(uiState.status) {
    if (uiState.status is AuthStatus.Error) logoutRequested.value = false
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isLandscape = useLandscapeLayout(maxWidth, maxHeight)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
          AppTopBar(
              title = "JDRNexus",
              titleModifier = Modifier.testTag(C.Tag.home_title),
              leadingContent = {
                if (onProfileClick != null) {
                  ProfileButton(
                      onClick = { if (canNavigate()) onProfileClick() },
                      pictureUrl = profilePictureUrl,
                      enabled = canNavigate(),
                      // Keeps the circle off the screen edge, with the larger inset in landscape.
                      modifier =
                          Modifier.padding(
                              start =
                                  if (isLandscape) LANDSCAPE_EDGE_INSET
                                  else PROFILE_BUTTON_EDGE_INSET
                          ),
                  )
                }
              },
              trailingContent = {
                // Shown only when the caller can open the notifications, so the bell is never dead.
                if (onNotificationsClick != null) {
                  NotificationBell(
                      unreadCount = unreadNotificationCount,
                      onClick = { if (canNavigate()) onNotificationsClick() },
                      enabled = canNavigate(),
                  )
                }
                TextButton(
                    onClick = {
                      if (!logoutRequested.value) {
                        logoutRequested.value = true
                        viewModel.requestSignOut()
                      }
                    },
                    enabled = !logoutRequested.value && uiState.status !is AuthStatus.Loading,
                    modifier = Modifier.testTag(C.Tag.home_logout),
                ) {
                  Text(stringResource(R.string.home_log_out))
                }
                // Landscape only: keeps the group off the screen edge.
                if (isLandscape) Spacer(Modifier.width(LANDSCAPE_EDGE_INSET))
              },
          )
        },
        bottomBar = {
          ScreenBottomBar(
              selectedTab = "Home",
              enabled = canNavigate(),
              onTabSelected = { tab ->
                when (tab) {
                  "Home" -> onHomeClick()
                  "Campaigns" -> onGroupManagementClick()
                  "Files" -> onPersonalSpaceClick()
                  "Map" -> onMapClick()
                }
              },
          )
        },
    ) { contentPadding ->
      // An empty group list or a group-load error replaces the group sections with a message card.
      val showGroupSections =
          groupLoadState != GroupLoadState.Empty && groupLoadState !is GroupLoadState.Error
      // The no-group card, the load-error card or the Upcoming sessions section, by
      // [groupLoadState].
      val upcoming: @Composable (Boolean) -> Unit = { landscape ->
        when (groupLoadState) {
          GroupLoadState.Empty ->
              NoGroupCard(
                  enabled = canNavigate(),
                  onGoToCampaigns = { if (canNavigate()) onGroupManagementClick() },
              )
          is GroupLoadState.Error -> GroupsErrorCard(onRetry = onRetryGroups)
          else ->
              upcomingSessions?.let {
                HomeSection(R.string.home_section_upcoming, C.Tag.home_section_upcoming) {
                  it(landscape)
                }
              }
        }
      }
      val near: @Composable () -> Unit = {
        nearYou?.let {
          HomeSection(R.string.home_section_near_you, C.Tag.home_section_near_you, it)
        }
      }
      val recent: @Composable () -> Unit = {
        if (showGroupSections) {
          recentGroups?.let {
            HomeSection(R.string.home_section_recent, C.Tag.home_section_recent) {
              it(canNavigate())
            }
          }
        }
      }
      val toolBar: @Composable (Boolean, Modifier) -> Unit = { landscape, toolModifier ->
        HomeToolBar(
            landscape = landscape,
            enabled = canNavigate(),
            onDiceClick = { if (canNavigate()) onDiceClick() },
            onSoundboardClick = { if (canNavigate()) onSoundboardClick() },
            modifier = toolModifier,
        )
      }
      Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        if (isLandscape) {
          // Upcoming on the left, Near you and Recent groups in the middle, the tools on the right.
          Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier.width(LANDSCAPE_UPCOMING_WIDTH)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = LANDSCAPE_EDGE_INSET)
                        .padding(start = LANDSCAPE_EDGE_INSET)
            ) {
              upcoming(true)
            }
            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(LANDSCAPE_EDGE_INSET),
                verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
            ) {
              near()
              recent()
            }
            toolBar(true, Modifier.fillMaxHeight())
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(PORTRAIT_CONTENT_PADDING),
                verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
            ) {
              upcoming(false)
              near()
              recent()
            }
            toolBar(false, Modifier)
          }
        }
      }
    }
  }

  if (uiState.isSignOutWarningShown) {
    UnsyncedChangesSignOutDialog(
        onCancel = {
          logoutRequested.value = false
          viewModel.dismissSignOutWarning()
        },
        onConfirm = {
          // Set again: the dialog lives in the ViewModel, so it survives a rotation that resets it.
          logoutRequested.value = true
          viewModel.confirmSignOut()
        },
    )
  }
}

/**
 * Warns that changes made offline have not reached the server yet and would be lost by signing out.
 * [onConfirm] signs out anyway; [onCancel], or dismissing the dialog, stays signed in.
 */
@Composable
internal fun UnsyncedChangesSignOutDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
  AlertDialog(
      onDismissRequest = onCancel,
      modifier = Modifier.testTag(C.Tag.sign_out_unsynced_dialog),
      title = { Text(stringResource(R.string.sign_out_unsynced_title)) },
      text = { Text(stringResource(R.string.sign_out_unsynced_message)) },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.testTag(C.Tag.sign_out_unsynced_confirm),
            colors =
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(stringResource(R.string.sign_out_unsynced_confirm))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onCancel,
            modifier = Modifier.testTag(C.Tag.sign_out_unsynced_cancel),
        ) {
          Text(stringResource(R.string.sign_out_unsynced_cancel))
        }
      },
  )
}

/**
 * Space kept between the landscape top bar's first and last items and the screen edge; the
 * landscape content uses it for its padding.
 */
private val LANDSCAPE_EDGE_INSET = 16.dp

/** Width of the landscape column holding Upcoming sessions, including its left padding. */
private val LANDSCAPE_UPCOMING_WIDTH = 332.dp

/** Padding around the portrait column of sections. */
private val PORTRAIT_CONTENT_PADDING = 16.dp

/** Gap between two sections, and between a section's header and its content. */
private val SECTION_GAP = 16.dp

/**
 * A section of Home: a header with the text of [titleRes], identified by [headerTag] in tests,
 * above its [content]. The header belongs to the layout, so the content never draws one.
 */
@Composable
private fun HomeSection(
    @StringRes titleRes: Int,
    headerTag: String,
    content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(SECTION_GAP / 2)) {
    Text(
        text = stringResource(titleRes),
        modifier = Modifier.testTag(headerTag),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    content()
  }
}
