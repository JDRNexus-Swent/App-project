// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.profile.ProfileRepositoryProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Provides the planned session repository used by the app, built the first time this object is used
 * with the app's Firestore and the repositories of [AuthRepositoryProvider] and
 * [ProfileRepositoryProvider]. [repository] is mutable for testing purposes.
 */
object PlannedSessionRepositoryProvider {
  var repository: PlannedSessionRepository =
      PlannedSessionRepositoryFirestore(
          Firebase.firestore,
          AuthRepositoryProvider.repository,
          ProfileRepositoryProvider.repository,
      )
}
