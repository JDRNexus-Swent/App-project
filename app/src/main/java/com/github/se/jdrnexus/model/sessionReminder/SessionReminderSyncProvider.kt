// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.content.Context
import androidx.work.WorkManager
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepositoryFirestore
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepositoryProvider
import com.google.firebase.firestore.FirebaseFirestore

/** Builds the app's [SessionReminderSync], on its Firebase repositories and WorkManager. */
object SessionReminderSyncProvider {
  fun create(context: Context): SessionReminderSync =
      SessionReminderSync(
          AuthRepositoryProvider.repository,
          GroupRepositoryFirestore(FirebaseFirestore.getInstance()),
          PlannedSessionRepositoryProvider.repository,
          SessionReminderSchedulerWorkManager(WorkManager.getInstance(context)),
      )
}
