// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.sessionReminder.SessionReminderScheduler

/** [SessionReminderScheduler] that only records what it is asked to do. */
class RecordingSessionReminderScheduler : SessionReminderScheduler {
  /** Each [sync] call, as (user id, sessions), in call order. */
  val syncs = mutableListOf<Pair<String, List<PlannedSession>>>()
  var cancelAllCalls = 0

  override suspend fun sync(userId: String, sessions: List<PlannedSession>) {
    syncs += userId to sessions
  }

  override fun cancelAll() {
    cancelAllCalls++
  }
}
