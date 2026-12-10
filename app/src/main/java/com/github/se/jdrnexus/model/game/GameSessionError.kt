// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

/** Errors reported by GameSession operations and validation. */
enum class GameSessionError {
  SESSION_LOAD,
  SESSION_SAVE,
  ACTIVITY_LOAD,
  ACTIVITY_SYNC,
  SHEETS_LOAD,
  GROUP_NOT_FOUND,
  PLAYER_SHEET_NOT_FOUND,
  ENEMY_SHEET_NOT_FOUND,
  PLAYER_ALREADY_IN_COMBAT,
  UNREADABLE_SHEET,
  OFFLINE,
  SESSION_NOT_LOADED,
  ENEMY_ID_REQUIRED,
  ENEMY_NAME_REQUIRED,
  NPC_ID_REQUIRED,
  NPC_NAME_REQUIRED,
  NPC_EXISTS,
  NPC_ID_CHANGED,
  NPC_NOT_FOUND,
  COMBAT_ACTIVE,
  ROUND_LIMIT,
  COMBATANT_EXISTS,
  COMBATANT_NOT_FOUND,
  INVALID_ROUND,
  DUPLICATE_COMBATANT_IDS,
  INACTIVE_TURN,
  CURRENT_COMBATANT_MISSING,
  DUPLICATE_NPC_IDS,
  INVALID_NPC,
  INVALID_PLAYER,
  INVALID_ENEMY,
  INVALID_ENEMY_SHEET,
  INVALID_ENEMY_HP,
  INVALID_ENEMY_AC,
}

/** An expected failure that can be shown on the Game Master screen. */
class GameSessionException(val error: GameSessionError) : IllegalArgumentException(error.name)
