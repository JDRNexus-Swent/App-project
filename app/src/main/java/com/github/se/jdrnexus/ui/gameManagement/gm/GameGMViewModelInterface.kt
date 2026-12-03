// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.gm

import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.LoreFile
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import kotlinx.coroutines.flow.StateFlow

/**
 * A lore or character sheet placed in the group, as the Game Master reads it on the game screen.
 *
 * @property id The id of the sheet's file.
 * @property name The file's name.
 * @property type [DocumentType.TEXT] for a lore sheet, [DocumentType.CHARACTER] for a character
 *   sheet.
 * @property isHidden Whether players cannot see it: the sheet or a group folder above it is hidden.
 * @property lore The decoded lore of a readable lore sheet, otherwise null.
 * @property character The decoded character of a readable character sheet, otherwise null.
 */
data class GroupDocument(
    val id: String,
    val name: String,
    val type: DocumentType,
    val isHidden: Boolean,
    val lore: LoreFile? = null,
    val character: CharacterFile? = null,
)

/** A participant of the live combat, shown in turn order. */
sealed interface Combatant {
  val id: String
  val name: String
  val initiative: Int
}

/** A player's character in the combat; its sheet stays the player's and is never changed. */
data class PlayerCombatant(
    override val id: String,
    val sheetId: String,
    val ownerId: String,
    override val name: String,
    override val initiative: Int,
) : Combatant

/**
 * An enemy of the live combat: a copy of a character sheet, so its HP changes never reach the
 * sheet.
 *
 * @property sourceSheetId The sheet it was copied from; null for an enemy typed by hand.
 */
data class CombatNPC(
    override val id: String,
    val character: CharacterFile,
    override val initiative: Int = 0,
    val sourceSheetId: String? = null,
) : Combatant {
  override val name: String
    get() = character.name

  val hp: Int
    get() = character.hp.current

  val maxHp: Int
    get() = character.hp.max
}

/**
 * A character sheet placed in the group that can join a combat.
 *
 * @property sheetId The id of the sheet's file in the workspace.
 * @property ownerId The user who owns the sheet: a player for a player character, the Game Master
 *   for an enemy template.
 * @property name The name shown in the list: the trimmed character name, or the file name when the
 *   character has no name or the sheet cannot be read.
 * @property character The sheet's content, or null when it cannot be read.
 */
data class CombatSheet(
    val sheetId: String,
    val ownerId: String,
    val name: String,
    val character: CharacterFile?,
)

/** Represents a Non-Player Character (NPC) in the campaign. */
data class Npc(
    val id: String,
    val name: String,
    val portraitUrl: String?,
    val information: String,
)

/** Represents an activity entry in the session activity feed. */
data class ActivityItem(
    val id: String,
    val playerName: String,
    val action: String,
    val diceResult: String?,
    val timestamp: Long = System.currentTimeMillis(),
)

/** Represents a campaign lore document accessible to the GM and optionally shared with players. */
data class LoreDocument(
    val id: String,
    val lore: LoreFile,
    val isShared: Boolean = false,
) {
  val title: String
    get() = lore.title
}

/**
 * UI state holding the live game master session data for GameScreenGM.
 *
 * @property combatants The combatants in turn order: highest initiative first, ties in the order
 *   they were added.
 * @property currentCombatantId The combatant whose turn it is. Null outside a combat, and also
 *   during a combat where nobody has the turn yet: one started with nobody in it, or one saved
 *   before turns existed. In both cases, the next turn goes to the first combatant of the order.
 * @property isAdvancingTurn Whether a [GameViewModelGM.nextTurn] request is still being saved.
 * @property playerSheets The players' character sheets placed in the group, sorted by name: they
 *   join as player characters.
 * @property enemySheets The Game Master's own character sheets placed in the group, hidden ones
 *   included, sorted by name: each one can be copied as an enemy any number of times.
 * @property isGameStarted Whether the campaign's game session has been started.
 * @property isStartingGame Whether a [GameViewModelGM.startGame] request is still being saved.
 * @property groupDocuments The group's lore and character sheets, hidden ones included, sorted by
 *   name.
 * @property groupDocumentsLoadFailed Whether the last load of the group's sheets failed; cleared
 *   once a later [GameViewModelGM.loadGroupDocuments] call loads them.
 */
data class GameViewModelGMUiState(
    val combatants: List<Combatant> = emptyList(),
    val currentCombatantId: String? = null,
    val isAdvancingTurn: Boolean = false,
    val playerSheets: List<CombatSheet> = emptyList(),
    val enemySheets: List<CombatSheet> = emptyList(),
    val isCombatActive: Boolean = false,
    val currentRound: Int = 1,
    val activityFeed: List<ActivityItem> = emptyList(),
    val npcs: List<Npc> = emptyList(),
    val loreDocuments: List<LoreDocument> = emptyList(),
    val selectedLoreDocument: LoreDocument? = null,
    val hasUnsavedLoreChanges: Boolean = false,
    val isLoading: Boolean = false,
    val error: String = "",
    val isGameStarted: Boolean = false,
    val isStartingGame: Boolean = false,
    val groupDocuments: List<GroupDocument> = emptyList(),
    val groupDocumentsLoadFailed: Boolean = false,
)

/**
 * UI-facing contract for managing the Game Master's session, including live combat, player
 * activity, NPCs, and campaign lore control.
 */
interface GameViewModelGM {

  /** StateFlow exposing the current UI state of the GM session. */
  val uiState: StateFlow<GameViewModelGMUiState>

  /**
   * Starts the campaign's game session and saves it. Does nothing while a start is being saved or
   * once the game has started. A failed save is reported in [uiState] and can be tried again.
   */
  fun startGame()

  // ==================== 1. Live Combat Management ====================

  /**
   * Adds the player character of [sheetId], one of [GameViewModelGMUiState.playerSheets]. A sheet
   * already in the combat is rejected.
   *
   * @param initiative The whole number the player rolled, typed by the GM.
   */
  fun addPlayerCombatant(sheetId: String, initiative: Int)

  /**
   * Adds an enemy copied from [sheetId], one of [GameViewModelGMUiState.enemySheets]. The same
   * sheet can be added several times; each copy has its own HP. An unreadable sheet is reported in
   * [uiState].
   *
   * @param initiative The whole number rolled for this enemy, typed by the GM.
   */
  fun addEnemyFromSheet(sheetId: String, initiative: Int)

  /**
   * Adds an enemy typed by hand. Kept for the current add-enemy dialog until the combat interface
   * builds combats from sheets only.
   *
   * @param enemy The enemy to add.
   */
  fun addEnemy(enemy: CombatNPC)

  /**
   * Changes a combatant's initiative. The turn order is sorted again; the current turn stays on the
   * same combatant.
   */
  fun updateInitiative(combatantId: String, initiative: Int)

  /**
   * Removes a combatant. Removing the current one passes the turn to the next one.
   *
   * @param combatantId The unique identifier of the combatant to remove.
   */
  fun removeCombatant(combatantId: String)

  /**
   * Increases or decreases an enemy's HP by [change]. Only the enemy's copy in the session changes,
   * never the sheet it came from.
   *
   * @param enemyId The unique identifier of the enemy.
   * @param change The amount to change HP by (positive to heal, negative for damage).
   */
  fun updateEnemyHP(enemyId: String, change: Int)

  /**
   * Moves the turn to the next combatant; after the last one, back to the first and the round
   * increases by one. Does nothing while the previous request is being saved, so a double tap
   * advances only one turn.
   */
  fun nextTurn()

  /** Starts a new combat encounter, with the turn on the first combatant. */
  fun startCombat()

  /** Ends the current combat encounter and clears the turn marker. */
  fun endCombat()

  // ==================== 2. Activity Feed ====================

  /** Retrieves recent player actions and session activities. */
  fun loadActivityFeed()

  /** Observes real-time player actions and updates the activity feed. */
  fun observeActivityFeed()

  // ==================== 3. NPC Management ====================

  /** Retrieves the campaign's NPCs. */
  fun loadNPCs()

  /**
   * Adds a new campaign NPC.
   *
   * @param npc The NPC to add.
   */
  fun addNPC(npc: Npc)

  /**
   * Modifies information for an existing NPC.
   *
   * @param npcId The unique identifier of the NPC to update.
   * @param updatedNPC The updated NPC data.
   */
  fun updateNPC(npcId: String, updatedNPC: Npc)

  /**
   * Removes an NPC from the campaign.
   *
   * @param npcId The unique identifier of the NPC to remove.
   */
  fun removeNPC(npcId: String)

  // ==================== 4. Campaign Lore ====================

  /** Retrieves campaign lore documents. */
  fun loadLoreDocuments()

  /**
   * Selects a lore document to be displayed in detail.
   *
   * @param documentId The unique identifier of the lore document to select.
   */
  fun selectLoreDocument(documentId: String)

  /** Replaces the selected lore document's title in the local draft. */
  fun updateLoreTitle(title: String)

  /** Adds a section to the selected lore document using a generated stable ID. */
  fun addLoreSection(title: String, description: String)

  /** Updates the selected lore document section's title by its ID. */
  fun updateLoreSectionTitle(sectionID: String, title: String)

  /** Updates the selected lore document section's description by its ID. */
  fun updateLoreSectionDescription(sectionID: String, description: String)

  /** Removes the selected lore document section by its ID. */
  fun removeLoreSection(sectionID: String)

  /**
   * Persists modifications to a lore document.
   *
   * @param document The lore document containing modifications.
   */
  fun saveLoreDocument(document: LoreDocument)

  /**
   * Controls whether a lore document is shared and accessible to players.
   *
   * @param documentId The unique identifier of the lore document.
   * @param isShared True if accessible to players, false if restricted to GM.
   */
  fun setLoreVisibility(documentId: String, isShared: Boolean)

  // ==================== 5. Group Documents ====================

  /**
   * Observes the group's lore and character sheets into [GameViewModelGMUiState.groupDocuments],
   * again after a failure. Does nothing while they are already observed.
   */
  fun loadGroupDocuments()
}
