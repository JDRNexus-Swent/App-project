// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

import com.github.se.jdrnexus.model.dice.DiceRepositoryProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Provides the game session repository used by the app, reading dice rolls through
 * [DiceRepositoryProvider]. The Firestore one is built only when it is first used, so a test that
 * sets [repository] to a fake never builds it.
 */
object GameSessionRepositoryProvider {
  private var instance: GameSessionRepository? = null

  var repository: GameSessionRepository
    get() =
        instance
            ?: GameSessionRepositoryFirestore(Firebase.firestore, DiceRepositoryProvider.repository)
                .also { instance = it }
    set(value) {
      instance = value
    }
}
