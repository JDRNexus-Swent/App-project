// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.help

/**
 * Remembers which screens' help the signed-in user has already seen, so a screen opens its help by
 * itself only on that user's first visit. Each help is identified by a topic, such as "campaigns".
 */
interface HelpSeenRepository {
  /**
   * Whether the signed-in user has closed the help of [topic] at least once. True while nobody is
   * signed in, so no help opens by itself then.
   */
  suspend fun hasSeen(topic: String): Boolean

  /**
   * Records that the signed-in user has seen the help of [topic]; recording it again changes
   * nothing. Does nothing while nobody is signed in.
   */
  suspend fun markSeen(topic: String)
}
