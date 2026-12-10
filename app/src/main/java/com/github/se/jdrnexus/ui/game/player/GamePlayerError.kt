// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.game.player

/** Errors reported by GamePlayer operations and validation. */
enum class GamePlayerError {
  CHARACTER_REQUIRED_ERROR,
  CURRENT_HP_ERROR,
  CURRENT_HP_EXCEEDS_MAX_ERROR,
  GROUP_NOT_FOUND_ERROR,
  LOAD_ERROR,
  SAVE_ERROR,
  SIGNED_OUT_ERROR,
  OFFLINE,
}
