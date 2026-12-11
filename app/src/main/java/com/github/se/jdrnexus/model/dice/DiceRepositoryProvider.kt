// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.dice

import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Provides the dice repository used by the app. The Firestore one is built only when it is first
 * used, so a test that sets [repository] to a fake never builds it.
 */
object DiceRepositoryProvider {
  private var instance: DiceRepository? = null

  var repository: DiceRepository
    get() =
        instance
            ?: DiceRepositoryFirestore(Firebase.firestore, AuthRepositoryProvider.repository).also {
              instance = it
            }
    set(value) {
      instance = value
    }
}
