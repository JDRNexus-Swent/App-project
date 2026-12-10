// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

/** Errors reported by GamePlayer operations and validation. */
enum class GamePlayerError {
  CHARACTER_REQUIRED,
  CURRENT_HP,
  CURRENT_HP_EXCEEDS_MAX,
  GROUP_NOT_FOUND,
  LOAD,
  SAVE,
  SIGNED_OUT,
  OFFLINE,
}
