// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import java.time.Duration

/**
 * Schedules the phone notification that reminds the user of their groups' next sessions,
 * [REMINDER_LEAD_TIME] before each one starts. A group has at most one reminder, as it has at most
 * one planned session.
 */
interface SessionReminderScheduler {

  /**
   * Makes the scheduled reminders match [sessions], the next sessions of [userId]'s groups:
   * - a session without a reminder gets one; when its time already passed (the session starts in
   *   less than [REMINDER_LEAD_TIME]), the reminder is shown at once;
   * - a session whose time changed, or now seen by another user, gets its reminder moved;
   * - an unchanged session keeps its reminder, even one already shown, which is not shown again;
   * - a group missing from [sessions] (session cancelled, group left) loses its reminder.
   */
  suspend fun sync(userId: String, sessions: List<PlannedSession>)

  /** Cancels every reminder, for example when the user signs out. */
  fun cancelAll()

  companion object {
    /** How long before the session starts its reminder is shown. */
    val REMINDER_LEAD_TIME: Duration = Duration.ofHours(1)
  }
}
