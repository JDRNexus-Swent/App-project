// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Provides a single instance of the group repository in the app, for the ViewModels built without a
 * factory. `repository` is mutable for testing purposes.
 */
object GroupRepositoryProvider {
  private val _repository: GroupRepository by lazy { GroupRepositoryFirestore(Firebase.firestore) }

  var repository: GroupRepository = _repository
}
