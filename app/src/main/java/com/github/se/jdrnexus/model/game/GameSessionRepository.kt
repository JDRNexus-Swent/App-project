// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

import com.github.se.jdrnexus.model.sheet.CharacterFile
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
    if (currentRound < 1) throw GameSessionException(GameSessionError.INVALID_ROUND)
    if (combatants.map { it.id }.toSet().size != combatants.size)
        throw GameSessionException(GameSessionError.DUPLICATE_COMBATANT_IDS)
    combatants.forEach { combatant ->
      when (combatant) {
        is GamePlayerCombatant -> validatePlayer(combatant)
        is GameCombatNPC -> validateEnemy(combatant)
      }
    }
    if (currentCombatantId != null && !isCombatActive)
        throw GameSessionException(GameSessionError.INACTIVE_TURN)
    if (currentCombatantId != null && combatants.none { it.id == currentCombatantId })
        throw GameSessionException(GameSessionError.CURRENT_COMBATANT_MISSING)
    if (npcs.map { it.id }.toSet().size != npcs.size)
        throw GameSessionException(GameSessionError.DUPLICATE_NPC_IDS)
    npcs.forEach { npc ->
      if (npc.id.isBlank() || npc.name.isBlank())
          throw GameSessionException(GameSessionError.INVALID_NPC)
    }
  }

  private fun validatePlayer(player: GamePlayerCombatant) {
    if (
        player.id.isBlank() ||
            player.sheetId.isBlank() ||
            player.ownerId.isBlank() ||
            player.name.isBlank()
    )
        throw GameSessionException(GameSessionError.INVALID_PLAYER)
  }

  private fun validateEnemy(enemy: GameCombatNPC) {
    if (enemy.id.isBlank() || enemy.character.name.isBlank())
        throw GameSessionException(GameSessionError.INVALID_ENEMY)
    if (enemy.sourceSheetId != null && enemy.sourceSheetId.isBlank())
        throw GameSessionException(GameSessionError.INVALID_ENEMY_SHEET)
    if (enemy.character.hp.max <= 0 || enemy.character.hp.current !in 0..enemy.character.hp.max)
        throw GameSessionException(GameSessionError.INVALID_ENEMY_HP)
    if (
        enemy.character.stats
            .filter { it.statID == "armorClass" }
            .any { !it.value.isFinite() || it.value < 0.0 }
    )
        throw GameSessionException(GameSessionError.INVALID_ENEMY_AC)
  }
}

/**
 * A player action or dice roll shown in the campaign's shared activity feed.
 *
 * @property playerName The name saved with the entry; blank when the player had no username, and
 *   the screen then shows its unknown-player text.
 * @property action The saved action text; empty for a dice roll, whose sentence the screen builds
 *   from [diceType] and [modifier].
 * @property diceType The dice rolled in dice notation ("D20", or "3D20" for three dice), or null
 *   when the entry is not a dice roll.
 * @property modifier The modifier added to the roll; 0 when the entry is not a dice roll.
 */
data class GameActivityEntry(
    val id: String,
    val userId: String,
    val playerName: String,
    val action: String,
    val diceResult: String?,
    val timestamp: Long,
    val diceType: String? = null,
    val modifier: Int = 0,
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
