// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.gameManagement

import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.LoreFile
import kotlinx.coroutines.flow.Flow

/**
 * One participant of a combat. The session keeps combatants in the order they were added; the turn
 * order is computed from it with [inTurnOrder].
 */
sealed interface GameCombatant {
  /** Identifies this combatant in the session; two copies of one sheet have different IDs. */
  val id: String
  val name: String
  /** The whole number typed by the GM; the app never rolls it. */
  val initiative: Int
}

/** A player's character, referenced by its sheet: the sheet itself stays the player's. */
data class GamePlayerCombatant(
    override val id: String,
    val sheetId: String,
    val ownerId: String,
    override val name: String,
    override val initiative: Int,
) : GameCombatant

/**
 * An enemy whose combat state is synchronized with the campaign.
 *
 * [character] is a copy: changing its HP never changes the sheet it came from.
 *
 * @property sourceSheetId The sheet it was copied from, or null for an enemy typed by hand in a
 *   session saved before enemies came from sheets.
 */
data class GameCombatNPC(
    override val id: String,
    val character: CharacterFile,
    override val initiative: Int,
    val sourceSheetId: String? = null,
) : GameCombatant {
  override val name: String
    get() = character.name
}

/** A campaign NPC whose information is synchronized with the campaign. */
data class GameNpc(
    val id: String,
    val name: String,
    val portraitUrl: String?,
    val information: String,
)

/**
 * Persisted combat and NPC state for one campaign.
 *
 * @property combatants The combatants in the order they were added (see [inTurnOrder]).
 * @property currentCombatantId The combatant whose turn it is, null outside a combat or while the
 *   combat has nobody in it.
 * @property isGameStarted Whether the Game Master has started the campaign's game session.
 */
data class GameSessionSnapshot(
    val combatants: List<GameCombatant> = emptyList(),
    val isCombatActive: Boolean = false,
    val currentRound: Int = 1,
    val currentCombatantId: String? = null,
    val npcs: List<GameNpc> = emptyList(),
    val isGameStarted: Boolean = false,
) {
  /** Checks the invariants required before this session can be persisted or used by the UI. */
  fun validate() {
    require(currentRound >= 1) { "Combat round must be at least one." }
    require(combatants.map { it.id }.toSet().size == combatants.size) {
      "Combatant IDs must be unique."
    }
    combatants.forEach { combatant ->
      when (combatant) {
        is GamePlayerCombatant -> validatePlayer(combatant)
        is GameCombatNPC -> validateEnemy(combatant)
      }
    }
    require(currentCombatantId == null || isCombatActive) {
      "Only an active combat has a current turn."
    }
    require(currentCombatantId == null || combatants.any { it.id == currentCombatantId }) {
      "The current combatant is not in the combat."
    }
    require(npcs.map { it.id }.toSet().size == npcs.size) { "NPC IDs must be unique." }
    npcs.forEach { npc ->
      require(npc.id.isNotBlank() && npc.name.isNotBlank()) { "NPC ID and name are required." }
    }
  }

  private fun validatePlayer(player: GamePlayerCombatant) {
    require(
        player.id.isNotBlank() &&
            player.sheetId.isNotBlank() &&
            player.ownerId.isNotBlank() &&
            player.name.isNotBlank()
    ) {
      "Player character ID, sheet, owner and name are required."
    }
  }

  private fun validateEnemy(enemy: GameCombatNPC) {
    require(enemy.id.isNotBlank() && enemy.character.name.isNotBlank()) {
      "Enemy ID and name are required."
    }
    require(enemy.sourceSheetId == null || enemy.sourceSheetId.isNotBlank()) {
      "Enemy source sheet ID cannot be blank."
    }
    require(enemy.character.hp.max > 0 && enemy.character.hp.current in 0..enemy.character.hp.max) {
      "Enemy HP must be between zero and max HP."
    }
    require(
        enemy.character.stats
            .filter { it.statID == "armorClass" }
            .all { it.value.isFinite() && it.value >= 0.0 }
    ) {
      "Enemy AC must be finite and non-negative."
    }
  }
}

/** A lore document with visibility scoped to its campaign. */
data class GameLoreEntry(
    val id: String,
    val lore: LoreFile,
    val isShared: Boolean,
)

/** A player action or dice roll shown in the campaign's shared activity feed. */
data class GameActivityEntry(
    val id: String,
    val userId: String,
    val playerName: String,
    val action: String,
    val diceResult: String?,
    val timestamp: Long,
)

/**
 * Loads and persists the GM-managed part of a campaign.
 *
 * Implementations must expose participant-readable live data and enforce that only the campaign's
 * Game Master can perform writes. Write methods return failures rather than silently accepting
 * invalid or unauthorized updates.
 */
interface GameSessionRepository {
  /**
   * Observes the campaign's current combat and NPC state until collection is cancelled. A session
   * saved before combatants existed loads its enemies as enemies without a source sheet.
   */
  fun observeSession(groupId: String): Flow<GameSessionSnapshot>

  /**
   * Saves the complete combat and NPC snapshot.
   *
   * @return success after the write completes, or failure if validation, permissions, or storage
   *   rejects it.
   */
  suspend fun saveSession(groupId: String, session: GameSessionSnapshot): Result<Unit>

  /** Observes lore documents available in a campaign. */
  fun observeLore(groupId: String): Flow<List<GameLoreEntry>>

  /** Observes only lore documents shared with participants. */
  fun observeSharedLore(groupId: String): Flow<List<GameLoreEntry>>

  /** Saves a lore document; an existing document with the same ID is replaced. */
  suspend fun saveLore(groupId: String, lore: GameLoreEntry): Result<Unit>

  /** Changes whether a lore document is available to campaign participants. */
  suspend fun setLoreVisibility(
      groupId: String,
      documentId: String,
      isShared: Boolean,
  ): Result<Unit>

  /** Retrieves recent player actions and dice rolls for the activity feed. */
  suspend fun loadActivities(groupId: String): Result<List<GameActivityEntry>>

  /** Observes player actions and dice rolls as they are written. */
  fun observeActivities(groupId: String): Flow<List<GameActivityEntry>>

  /**
   * Records an action performed by a campaign participant.
   *
   * Implementations must verify that [userId] belongs to [groupId] and reject writes on behalf of
   * another user.
   */
  suspend fun recordActivity(
      groupId: String,
      userId: String,
      playerName: String,
      action: String,
      diceResult: String? = null,
  ): Result<Unit>
}
