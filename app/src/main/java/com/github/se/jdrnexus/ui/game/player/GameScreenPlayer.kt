// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.game.ActivityFeed
import com.github.se.jdrnexus.ui.theme.SampleAppTheme

/**
 * Displays the player's turn and character sheet, saving pending edits before navigating away.
 *
 * @param groupId Campaign whose player session is displayed.
 * @param viewModel Supplies session state and handles edits, saves, and navigation requests.
 * @param onBack Called when navigation back is ready.
 * @param onOpenDice Opens dice with the modifier of the selected stat.
 * @param onOpenGroupWorkspace Opens the current group's workspace.
 * @param onTabSelected Opens a destination from the shared bottom bar.
 */
@Composable
fun GameScreenPlayer(
    groupId: String,
    viewModel: GamePlayerInterfaceVM,
    onBack: () -> Unit,
    onOpenDice: (Int) -> Unit,
    onOpenGroupWorkspace: (String) -> Unit,
    onTabSelected: (String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()
  var selectedTab by rememberSaveable { mutableStateOf("Campaigns") }
  var wasSaving by remember { mutableStateOf(false) }
  var saveSucceeded by remember { mutableStateOf(false) }
  val hasUnsavedChanges = uiState.character?.hasUnsavedChanges == true

  LaunchedEffect(groupId) { viewModel.loadSession(groupId) }
  LaunchedEffect(uiState.isSaving, uiState.error, hasUnsavedChanges) {
    if (uiState.isSaving) {
      wasSaving = true
      saveSucceeded = false
    } else if (wasSaving) {
      saveSucceeded = uiState.error == null && !hasUnsavedChanges
      wasSaving = false
    } else if (hasUnsavedChanges) {
      saveSucceeded = false
    }
  }

  val character = uiState.character
  val saveCharacter = {
    if (character?.hasUnsavedChanges == true) {
      saveSucceeded = false
      viewModel.saveCharacter()
    }
  }
  fun navigate(destination: GamePlayerDestination) {
    when (destination) {
      GamePlayerDestination.Back -> onBack()
      is GamePlayerDestination.Workspace -> onOpenGroupWorkspace(destination.groupId)
      is GamePlayerDestination.Dice -> onOpenDice(destination.modifier)
      is GamePlayerDestination.Tab -> {
        onTabSelected(destination.name)
        selectedTab = destination.name
      }
    }
  }

  val ready = uiState.navigation as? GamePlayerNavigation.Ready
  LaunchedEffect(ready) { if (ready != null) viewModel.consumeNavigation()?.let(::navigate) }

  val leaveScreen = { viewModel.requestNavigation(GamePlayerDestination.Back) }
  BackHandler(onBack = leaveScreen)

  val failed = uiState.navigation as? GamePlayerNavigation.SaveFailed
  if (failed != null) {
    AlertDialog(
        onDismissRequest = viewModel::stayOnScreen,
        title = { Text(stringResource(R.string.game_player_leave_title)) },
        text = {
          Text(
              failed.saveBeforeLeavingError.text(),
              Modifier.testTag(C.Tag.game_player_leave_error),
          )
        },
        confirmButton = {
          TextButton(
              onClick = viewModel::leaveAnyway,
              modifier = Modifier.testTag(C.Tag.game_player_leave_anyway),
          ) {
            Text(stringResource(R.string.game_player_leave_anyway))
          }
        },
        dismissButton = {
          TextButton(
              onClick = viewModel::stayOnScreen,
              modifier = Modifier.testTag(C.Tag.game_player_stay),
          ) {
            Text(stringResource(R.string.game_player_stay))
          }
        },
    )
  }

  GameScreenPlayerContent(
      uiState = uiState,
      selectedTab = selectedTab,
      saveSucceeded = saveSucceeded,
      onBack = leaveScreen,
      onHpChanged = viewModel::updateCharacterHp,
      onSave = saveCharacter,
      onOpenDice = { viewModel.requestNavigation(GamePlayerDestination.Dice(it)) },
      onOpenGroupWorkspace = { viewModel.requestNavigation(GamePlayerDestination.Workspace(it)) },
      onTabSelected = { viewModel.requestNavigation(GamePlayerDestination.Tab(it)) },
  )
}

@Composable
private fun GameScreenPlayerContent(
    uiState: GamePlayerUiState,
    selectedTab: String,
    saveSucceeded: Boolean,
    onBack: () -> Unit,
    onHpChanged: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenDice: (Int) -> Unit,
    onOpenGroupWorkspace: (String) -> Unit,
    onTabSelected: (String) -> Unit,
) {
  val character = uiState.character
  val title =
      uiState.groupName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.game_player_title)

  Scaffold(
      contentColor = MaterialTheme.colorScheme.onSurface,
      topBar = {
        Column {
          AppTopBar(
              title = title,
              titleContent = {
                Text(
                    title,
                    modifier = Modifier.testTag(C.Tag.game_player_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
              },
              onBack = onBack,
              backTestTag = C.Tag.game_player_back,
              trailingContent = {
                OutlinedButton(
                    onClick = { uiState.groupId?.let(onOpenGroupWorkspace) },
                    enabled = uiState.groupId != null,
                    modifier = Modifier.testTag(C.Tag.game_player_workspace),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                  Icon(
                      Icons.Outlined.Folder,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                  )
                  Text(
                      stringResource(R.string.game_player_workspace),
                      modifier = Modifier.padding(start = 6.dp),
                  )
                }
              },
          )
          uiState.yourTurnRound?.let { PlayerTurnBanner(it) }
        }
      },
      bottomBar = { ScreenBottomBar(selectedTab, onTabSelected) },
  ) { contentPadding ->
    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding)
                .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
      val contentWidth = maxWidth.coerceAtMost(640.dp)
      val horizontalPadding = 16.dp
      val minStatWidth = 104.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
      val statColumns =
          ((contentWidth - horizontalPadding * 2 + 8.dp) / (minStatWidth + 8.dp))
              .toInt()
              .coerceIn(1, 3)
      LazyColumn(
          modifier =
              Modifier.widthIn(max = contentWidth).fillMaxSize().testTag(C.Tag.game_player_list),
          contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when {
          uiState.isLoading -> {
            item {
              Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.testTag(C.Tag.game_player_loading))
                Text(stringResource(R.string.game_player_loading))
              }
            }
          }
          character == null -> {
            val error = uiState.error
            item {
              Text(
                  text = error?.text() ?: stringResource(R.string.game_player_empty),
                  modifier =
                      Modifier.fillMaxWidth()
                          .padding(vertical = 32.dp)
                          .testTag(
                              if (error == null) C.Tag.game_player_empty
                              else C.Tag.game_player_error
                          ),
                  color =
                      if (error == null) MaterialTheme.colorScheme.onSurface
                      else MaterialTheme.colorScheme.error,
              )
            }
          }
          else -> {
            playerCharacterSection(
                sheet = character.character,
                statColumns = statColumns,
                uiState = uiState,
                saveSucceeded = saveSucceeded,
                onHpChanged = onHpChanged,
                onSave = onSave,
                onOpenDice = onOpenDice,
            )
          }
        }
        // Outside the `when`: the feed shows whatever state the character sheet is in.
        item {
          Text(
              stringResource(R.string.game_activity_title),
              style = MaterialTheme.typography.titleMedium,
          )
        }
        item { ActivityFeed(uiState.activityFeed, loadFailed = uiState.activityFeedFailed) }
      }
    }
  }
}

/** Keeps the turn and round visible above the scrollable character sheet. */
@Composable
private fun PlayerTurnBanner(round: Int) {
  Surface(
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag(C.Tag.game_player_turn_banner)
              .semantics { liveRegion = LiveRegionMode.Polite },
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
          text = stringResource(R.string.game_player_your_turn),
          style = MaterialTheme.typography.titleMedium,
      )
      Text(
          text = stringResource(R.string.game_player_round, round),
          style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun GameScreenPlayerPreview() {
  val character =
      SessionCharacter(
          file = JDRFile(id = "preview-character"),
          character =
              CharacterFile(
                  name = "Elara Moonwhisper",
                  stats =
                      listOf(
                          CharacterStat("dex", "Dexterity", 14.0),
                          CharacterStat("str", "Strenght", 16.0),
                      ),
                  actions = listOf(CharacterAction("aim", "Aim", "Take a careful shot.")),
                  hp = CharacterHealthPoints(current = 18, max = 24),
              ),
      )
  SampleAppTheme {
    GameScreenPlayerContent(
        selectedTab = "Campaigns",
        uiState =
            GamePlayerUiState(
                groupId = "preview-group",
                groupName = "Tides of the Black Depths",
                character = character,
            ),
        saveSucceeded = false,
        onBack = {},
        onHpChanged = {},
        onSave = {},
        onOpenDice = {},
        onOpenGroupWorkspace = {},
        onTabSelected = {},
    )
  }
}

@Composable
internal fun GamePlayerError.text(): String =
    stringResource(
        when (this) {
          GamePlayerError.CHARACTER_REQUIRED_ERROR ->
              R.string.game_player_error_character_required_error
          GamePlayerError.CURRENT_HP_ERROR -> R.string.game_player_error_current_hp_error
          GamePlayerError.CURRENT_HP_EXCEEDS_MAX_ERROR ->
              R.string.game_player_error_current_hp_exceeds_max_error
          GamePlayerError.GROUP_NOT_FOUND_ERROR -> R.string.invitation_error_group_not_found
          GamePlayerError.LOAD_ERROR -> R.string.game_player_error_load_error
          GamePlayerError.SAVE_ERROR -> R.string.game_player_error_save_error
          GamePlayerError.SIGNED_OUT_ERROR -> R.string.game_player_error_signed_out_error
          GamePlayerError.OFFLINE -> R.string.connection_lost
        }
    )
