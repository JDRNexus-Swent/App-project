// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.game.gm.sections.AddCombatantDialog
import com.github.se.jdrnexus.ui.game.gm.sections.GmActivitySection
import com.github.se.jdrnexus.ui.game.gm.sections.GmCombatSection
import com.github.se.jdrnexus.ui.game.gm.sections.GmDocumentsSection
import com.github.se.jdrnexus.ui.game.gm.sections.GmNpcDialog
import com.github.se.jdrnexus.ui.game.gm.sections.GmNpcSection
import com.github.se.jdrnexus.ui.game.gm.sections.GmSection
import com.github.se.jdrnexus.ui.game.gm.sections.HiddenSections
import com.github.se.jdrnexus.ui.game.gm.sections.InitiativeDialog

/**
 * Connects the GM view model to the stateless game-master session UI.
 *
 * @param viewModel Supplies session state and handles game actions.
 * @param modifier Applied to the root of the screen.
 * @param onTabSelected Receives selections from the shared bottom navigation.
 * @param onDiceClick Opens the dice roller.
 * @param groupName Name shown for the active campaign.
 * @param onBack Leaves the screen; the top bar shows no back button when it is null.
 */
@Composable
fun GameScreenGM(
    viewModel: GameViewModelGM,
    modifier: Modifier = Modifier,
    onTabSelected: (String) -> Unit = {},
    onDiceClick: () -> Unit = {},
    groupName: String = "",
    onBack: (() -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsState()
  val isOnline by viewModel.isOnline.collectAsState()
  GameScreenGMContent(
      uiState = uiState,
      modifier = modifier,
      groupName = groupName,
      isOnline = isOnline,
      onAddPlayerCombatant = viewModel::addPlayerCombatant,
      onAddEnemyFromSheet = viewModel::addEnemyFromSheet,
      onUpdateInitiative = viewModel::updateInitiative,
      onRemoveCombatant = viewModel::removeCombatant,
      onUpdateEnemyHp = viewModel::updateEnemyHP,
      onStartCombat = viewModel::startCombat,
      onNextTurn = viewModel::nextTurn,
      onEndCombat = viewModel::endCombat,
      onRetry = {
        viewModel.loadActivityFeed()
        viewModel.loadNPCs()
      },
      onRetryGroupDocuments = viewModel::loadGroupDocuments,
      onTabSelected = onTabSelected,
      onDiceClick = onDiceClick,
      onStartGame = viewModel::startGame,
      onBack = onBack,
  )
}

/**
 * Shows the Start game button, or a "Game in progress" label once the game has started.
 *
 * The button is disabled while the screen loads, while the start is being saved and while
 * [isOnline] is false; offline, a "Needs a connection" line under it explains why.
 */
@Composable
private fun GameStartControl(
    uiState: GameViewModelGMUiState,
    isOnline: Boolean,
    onStartGame: () -> Unit,
) {
  if (uiState.isGameStarted) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier.testTag(C.Tag.game_gm_game_in_progress)
                .clip(CircleShape)
                .background(colors.surfaceContainerLowest)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(Modifier.size(6.dp).clip(CircleShape).background(colors.primary))
      Text(
          stringResource(R.string.game_gm_game_in_progress),
          color = colors.onSurface,
          style = MaterialTheme.typography.labelMedium,
      )
    }
  } else {
    Button(
        onClick = onStartGame,
        enabled = isOnline && !uiState.isLoading && !uiState.isStartingGame,
        modifier = Modifier.fillMaxWidth().height(46.dp).testTag(C.Tag.game_gm_start_game),
        shape = RoundedCornerShape(10.dp),
    ) {
      if (uiState.isStartingGame) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp).testTag(C.Tag.game_gm_start_game_progress),
            color = LocalContentColor.current,
            strokeWidth = 2.dp,
        )
      } else {
        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
      }
      Spacer(Modifier.width(8.dp))
      Text(stringResource(R.string.game_gm_start_game))
    }
    NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.game_gm_needs_connection)
  }
}

/**
 * Renders the game-master session from supplied state and callbacks.
 *
 * Tapping a group document shows it in [GroupDocumentReader] in place of the session; the open
 * document is saved across rotation and closing the reader returns to the same list position.
 *
 * @param uiState Current combat, activity, NPC, and group document state.
 * @param modifier Applied to the root of the screen: the session, or the open document's reader.
 * @param groupName Name shown for the active campaign.
 * @param isOnline Whether the device is online. Offline, every action that changes the session is
 *   disabled and a "Needs a connection" line explains why; reading the session stays possible.
 * @param onAddPlayerCombatant Adds the player character of a sheet, with its initiative.
 * @param onAddEnemyFromSheet Adds an enemy copied from a sheet, with its initiative.
 * @param onUpdateInitiative Changes a combatant's initiative.
 * @param onRemoveCombatant Removes a combatant by ID.
 * @param onUpdateEnemyHp Changes an enemy's hit points.
 * @param onStartCombat Starts the encounter.
 * @param onNextTurn Passes the turn to the next combatant.
 * @param onEndCombat Ends the encounter.
 * @param onRetry Requests the unavailable session data again.
 * @param onRetryGroupDocuments Loads the group's documents again after a failure.
 * @param onTabSelected Receives shared bottom-navigation selections.
 * @param onDiceClick Opens the dice roller.
 * @param onStartGame Starts the campaign's game session.
 * @param onBack Leaves the screen; the top bar shows no back button when it is null.
 * @param renderDialogsAsWindow Whether the combat dialogs open in their own window; tests pass
 *   `false` to render them inline.
 */
@Composable
internal fun GameScreenGMContent(
    uiState: GameViewModelGMUiState,
    modifier: Modifier = Modifier,
    groupName: String = "",
    isOnline: Boolean = true,
    onAddPlayerCombatant: (String, Int) -> Unit = { _, _ -> },
    onAddEnemyFromSheet: (String, Int) -> Unit = { _, _ -> },
    onUpdateInitiative: (String, Int) -> Unit = { _, _ -> },
    onRemoveCombatant: (String) -> Unit = {},
    onUpdateEnemyHp: (String, Int) -> Unit = { _, _ -> },
    onStartCombat: () -> Unit = {},
    onNextTurn: () -> Unit = {},
    onEndCombat: () -> Unit = {},
    onRetry: () -> Unit = {},
    onRetryGroupDocuments: () -> Unit = {},
    onTabSelected: (String) -> Unit = {},
    onDiceClick: () -> Unit = {},
    onStartGame: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    renderDialogsAsWindow: Boolean = true,
) {
  // The dialogs live outside the dashboard list, so scrolling the combat card away keeps them open.
  var showAddCombatantDialog by rememberSaveable { mutableStateOf(false) }
  var initiativeCombatantId by rememberSaveable { mutableStateOf<String?>(null) }
  var selectedNpcId by rememberSaveable { mutableStateOf<String?>(null) }
  // A set of enum values is Serializable, so the hidden sections survive rotation.
  var hidden by rememberSaveable { mutableStateOf(emptySet<GmSection>()) }
  val selectedNpc = uiState.npcs.firstOrNull { it.id == selectedNpcId }
  var openDocumentId by rememberSaveable { mutableStateOf<String?>(null) }
  // Kept outside the list, so closing the reader shows the list where the GM left it.
  val listState = rememberLazyListState()
  // A combatant removed meanwhile closes its initiative dialog.
  val initiativeCombatant = uiState.combatants.firstOrNull { it.id == initiativeCombatantId }

  if (openDocumentId != null) {
    GroupDocumentReader(
        document = uiState.groupDocuments.firstOrNull { it.id == openDocumentId },
        isLoading = uiState.isLoading,
        loadFailed = uiState.groupDocumentsLoadFailed,
        onRetry = onRetryGroupDocuments,
        onClose = { openDocumentId = null },
        modifier = modifier,
    )
  } else {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(R.string.game_gm_header), onBack = onBack) },
        bottomBar = { ScreenBottomBar(selectedTab = "Campaigns", onTabSelected = onTabSelected) },
        contentColor = MaterialTheme.colorScheme.onSurface,
        floatingActionButton = {
          FloatingActionButton(
              onClick = onDiceClick,
              modifier = Modifier.testTag(C.Tag.game_gm_dice),
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
          ) {
            Icon(
                imageVector = Icons.Default.Casino,
                contentDescription = stringResource(R.string.game_gm_dice_cd),
            )
          }
        },
    ) { padding ->
      LazyColumn(
          modifier = Modifier.fillMaxSize().padding(padding).testTag(C.Tag.game_gm_list),
          state = listState,
          // 96dp = 24dp gap + 56dp FAB + 16dp FAB margin, so the last card can scroll above the
          // FAB.
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Column(
              modifier = Modifier.padding(horizontal = 2.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
                groupName,
                color = MaterialTheme.colorScheme.onSecondary,
                fontFamily = FontFamily.Serif,
                fontSize = 30.sp,
                lineHeight = 34.sp,
            )
            GameStartControl(uiState = uiState, isOnline = isOnline, onStartGame = onStartGame)
          }
        }
        if (hidden.isNotEmpty()) {
          item { HiddenSections(GmSection.entries.filter { it in hidden }) { hidden -= it } }
        }
        if (GmSection.COMBAT !in hidden) {
          item {
            GmCombatSection(
                currentRound = uiState.currentRound,
                isCombatActive = uiState.isCombatActive,
                combatants = uiState.combatants,
                currentCombatantId = uiState.currentCombatantId,
                isAdvancingTurn = uiState.isAdvancingTurn,
                isChangingCombat = uiState.isChangingCombat,
                isOnline = isOnline,
                // The sheets load with the rest of the screen: until then the group looks empty.
                canAddCombatant = !uiState.isLoading,
                onDismiss = { hidden += GmSection.COMBAT },
                onStartCombat = onStartCombat,
                onNextTurn = onNextTurn,
                onEndCombat = onEndCombat,
                onOpenAddCombatant = { showAddCombatantDialog = true },
                onEditInitiative = { initiativeCombatantId = it },
                onUpdateEnemyHp = onUpdateEnemyHp,
                onRemoveCombatant = onRemoveCombatant,
            )
          }
        }
        if (uiState.isLoading) {
          item {
            Column(
                modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_gm_loading),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              CircularProgressIndicator()
              Text(stringResource(R.string.game_gm_loading))
            }
          }
        }
        // Offline, the "Needs a connection" lines already say why a change was not saved. Back
        // online, the change stopped by the lost connection has to be made again: the error says
        // so.
        if (uiState.error.isNotBlank() && !(uiState.error == NEEDS_CONNECTION && !isOnline)) {
          item {
            Column(
                modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_gm_error),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                  if (uiState.error == NEEDS_CONNECTION) stringResource(R.string.connection_lost)
                  else uiState.error,
                  color = MaterialTheme.colorScheme.error,
              )
              TextButton(onClick = onRetry) { Text(stringResource(R.string.game_gm_retry)) }
            }
          }
        }
        if (GmSection.ACTIVITY !in hidden) {
          item {
            GmActivitySection(
                activityFeed = uiState.activityFeed,
                loadFailed = uiState.activityFeedFailed,
                onDismiss = { hidden += GmSection.ACTIVITY },
            )
          }
        }
        if (GmSection.NPCS !in hidden) {
          item {
            GmNpcSection(
                npcs = uiState.npcs,
                onDismiss = { hidden += GmSection.NPCS },
                onSelectNpc = { selectedNpcId = it },
            )
          }
        }
        if (GmSection.DOCUMENTS !in hidden) {
          item {
            GmDocumentsSection(
                documents = uiState.groupDocuments,
                loadFailed = uiState.groupDocumentsLoadFailed,
                onDismiss = { hidden += GmSection.DOCUMENTS },
                onOpen = { openDocumentId = it },
                onRetry = onRetryGroupDocuments,
            )
          }
        }
      }
    }
  }

  if (showAddCombatantDialog) {
    AddCombatantDialog(
        playerSheets = uiState.playerSheets,
        enemySheets = uiState.enemySheets,
        playerSheetIdsInCombat =
            uiState.combatants.filterIsInstance<PlayerCombatant>().map { it.sheetId }.toSet(),
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onDismiss = { showAddCombatantDialog = false },
        onAddPlayer = { sheetId, initiative ->
          onAddPlayerCombatant(sheetId, initiative)
          showAddCombatantDialog = false
        },
        onAddEnemy = { sheetId, initiative ->
          onAddEnemyFromSheet(sheetId, initiative)
          showAddCombatantDialog = false
        },
    )
  }
  initiativeCombatant?.let { combatant ->
    InitiativeDialog(
        combatant = combatant,
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onDismiss = { initiativeCombatantId = null },
        onSave = { initiative ->
          onUpdateInitiative(combatant.id, initiative)
          initiativeCombatantId = null
        },
    )
  }
  selectedNpc?.let { npc -> GmNpcDialog(npc, onDismiss = { selectedNpcId = null }) }
}
