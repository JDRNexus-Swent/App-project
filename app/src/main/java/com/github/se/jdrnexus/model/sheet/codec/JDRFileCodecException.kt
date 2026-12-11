// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.se.jdrnexus.model.sheet.codec

/** Failure to parse JDR JSON or encode a sheet. */
class JDRFileCodecException(val reason: Reason, cause: Throwable) : Exception(reason.name, cause) {
  enum class Reason {
    INVALID_FILE,
    SERIALIZATION_FAILED,
  }
}
