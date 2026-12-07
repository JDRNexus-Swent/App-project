// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.authentication.AuthStatus
import com.github.se.jdrnexus.ui.authentication.AuthViewModel
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.useLandscapeLayout
import com.github.se.jdrnexus.ui.notification.NotificationBell
import com.github.se.jdrnexus.ui.profile.PROFILE_BUTTON_EDGE_INSET
import com.github.se.jdrnexus.ui.profile.ProfileButton

/**
 * Home's test tags. The ones the end-to-end tests use come from `C.Tag`, so both name the same
 * node.
 */
object TestTags {
  const val TITLE = C.Tag.home_title
  const val QUICKTOOLS = "home_quicktools"
  const val PSPACEBUTTON = C.Tag.home_personal_space_button
  const val DICEBUTTON = "home_to_dice"
  const val DICE_ICON = "home_dice_icon"
  const val SOUNDBOARDBUTTON = C.Tag.home_soundboard_button
  const val SOUNDBOARD_ICON = "home_soundboard_icon"
  const val PSPACE_ICON = "home_personal_space_icon"
  const val LOGOUT = C.Tag.home_logout
  val BUTTONS = listOf(DICEBUTTON, SOUNDBOARDBUTTON)
}

@Composable
fun HomeScreen(
    viewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory),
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
              titleModifier = Modifier.testTag(TestTags.TITLE),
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
                    modifier = Modifier.testTag(TestTags.LOGOUT),
                ) {
                  Text("Log out")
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
      val quickTools: @Composable (Modifier) -> Unit = { buttonModifier ->
        QuickToolButton(
            icon = Icons.Filled.Casino,
            tag = TestTags.DICEBUTTON,
            iconTag = TestTags.DICE_ICON,
            enabled = canNavigate(),
            onClick = { if (canNavigate()) onDiceClick() },
            modifier = buttonModifier,
        )
        QuickToolButton(
            icon = Icons.Filled.Mic,
            tag = TestTags.SOUNDBOARDBUTTON,
            iconTag = TestTags.SOUNDBOARD_ICON,
            enabled = canNavigate(),
            onClick = { if (canNavigate()) onSoundboardClick() },
            modifier = buttonModifier,
        )
        QuickToolButton(
            icon = Icons.Filled.Edit,
            tag = TestTags.PSPACEBUTTON,
            iconTag = TestTags.PSPACE_ICON,
            enabled = canNavigate(),
            onClick = { if (canNavigate()) onPersonalSpaceClick() },
            modifier = buttonModifier,
        )
      }
      val placeholder: @Composable () -> Unit = {
        // Placeholder until more Home screen features are available.
        Text(
            text = "More features coming soon",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
        )
      }
      val quickToolsLabel: @Composable () -> Unit = {
        Text(
            text = "Quicktools",
            modifier = Modifier.testTag(TestTags.QUICKTOOLS),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface,
        )
      }
      BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        val contentHeight = maxHeight
        if (isLandscape) {
          // Square buttons sized from the content height. The block (3 buttons + 2 gaps) takes at
          // most half of the width left after the padding on both sides and the column gap.
          val side =
              minOf(
                  (contentHeight * QUICKTOOL_HEIGHT_FRACTION).coerceIn(
                      MIN_QUICKTOOL_SIDE,
                      MAX_QUICKTOOL_SIDE,
                  ),
                  ((maxWidth - LANDSCAPE_EDGE_INSET * 3) / 2 - QUICKTOOL_GAP * 2) / 3,
              )
          // The Quicktools block is always in the bottom-right corner, on tablets too; the
          // placeholder is centered in the space to its left.
          Row(
              modifier = Modifier.fillMaxSize().padding(LANDSCAPE_EDGE_INSET),
              horizontalArrangement = Arrangement.spacedBy(LANDSCAPE_EDGE_INSET),
          ) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
              placeholder()
            }
            BoxWithConstraints(
                modifier = Modifier.width(side * 3 + QUICKTOOL_GAP * 2).fillMaxHeight()
            ) {
              // The column scrolls when the label grows (large font) or the window is very short;
              // the minimum height keeps the block at the bottom otherwise.
              Column(
                  modifier =
                      Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                  verticalArrangement = Arrangement.Bottom,
              ) {
                quickToolsLabel()
                Row(
                    modifier = Modifier.padding(top = QUICKTOOL_GAP),
                    horizontalArrangement = Arrangement.spacedBy(QUICKTOOL_GAP),
                ) {
                  quickTools(Modifier.size(side))
                }
              }
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
              placeholder()
            }
            quickToolsLabel()
            Row(
                modifier = Modifier.fillMaxWidth(2f / 3f).padding(top = QUICKTOOL_GAP),
                horizontalArrangement = Arrangement.spacedBy(QUICKTOOL_GAP),
            ) {
              quickTools(Modifier.weight(1f).aspectRatio(1f))
            }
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
 * Share of the content height (the space between the top and bottom bars) that a landscape quick
 * tool button's side starts from, before the 48-120dp clamp and the half-width limit.
 */
private const val QUICKTOOL_HEIGHT_FRACTION = 0.30f

/**
 * Space kept between the landscape top bar's first and last items and the screen edge; the
 * landscape content uses it for its padding and the gap between its two columns.
 */
private val LANDSCAPE_EDGE_INSET = 16.dp

/** Gap between the Quicktools label and buttons, and between the buttons (both orientations). */
private val QUICKTOOL_GAP = 12.dp

/** Largest side of a landscape quick tool button, so tablets do not get huge buttons. */
private val MAX_QUICKTOOL_SIDE = 120.dp

/** Smallest side of a landscape quick tool button, the minimum touch target. */
private val MIN_QUICKTOOL_SIDE = 48.dp

/**
 * A quick tool button showing [icon]. It is not square by itself: the caller's [modifier] sets its
 * size, so a square modifier makes a square button. [tag] and [iconTag] identify the button and its
 * icon in tests. [onClick] runs when the button is tapped while [enabled].
 */
@Composable
private fun QuickToolButton(
    icon: ImageVector,
    tag: String,
    iconTag: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.testTag(tag),
      shape = RoundedCornerShape(8.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.primary,
          ),
  ) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(32.dp).testTag(iconTag),
    )
  }
}
