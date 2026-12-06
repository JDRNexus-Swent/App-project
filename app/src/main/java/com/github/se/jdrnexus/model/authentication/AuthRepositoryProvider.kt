// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.authentication

import androidx.annotation.VisibleForTesting
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Gives the app its [AuthRepository]. The Firebase one is built only when it is first used, so a
 * test that sets [repository] to a fake never builds it.
 */
object AuthRepositoryProvider {
  private val firebaseRepository: AuthRepository by lazy { AuthRepositoryFirebase(Firebase.auth) }
  private var replacement: AuthRepository? = null

  /** The repository set by a test, or the Firebase one when none is set. */
  var repository: AuthRepository
    get() = replacement ?: firebaseRepository
    set(value) {
      replacement = value
    }

  /** Goes back to the Firebase repository after a test replaced it. */
  @VisibleForTesting
  fun resetToFirebase() {
    replacement = null
  }
}
