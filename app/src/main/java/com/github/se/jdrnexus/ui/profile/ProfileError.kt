// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.profile

/** Errors reported by Profile operations and validation. */
enum class ProfileError {
  USERNAME_REQUIRED,
  USERNAME_TOO_SHORT,
  USERNAME_TOO_LONG,
  BIO_TOO_LONG,
  ACCOUNT_CHANGED,
  SIGNED_OUT,
  LOAD_FAILED,
  SAVE_FAILED,
  PICTURE_FAILED,
  PROFILE_REQUIRED,
  OFFLINE,
}
