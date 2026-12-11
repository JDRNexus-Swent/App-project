// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

/** Why a group roll could not be synced. Resolved to text by the dice screen. */
enum class DiceSyncError {
  SYNC_FAILED,
  OFFLINE,
  SIGNED_OUT,
}
