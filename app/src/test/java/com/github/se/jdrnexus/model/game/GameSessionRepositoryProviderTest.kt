// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameSessionRepositoryProviderTest {

  @Test
  fun providerBuildsOneFirestoreRepositoryAndCanBeReplaced() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val original = GameSessionRepositoryProvider.repository
    val fake = mockk<GameSessionRepository>()

    try {
      assertEquals(GameSessionRepositoryFirestore::class, original::class)
      assertSame(original, GameSessionRepositoryProvider.repository)
      GameSessionRepositoryProvider.repository = fake
      assertSame(fake, GameSessionRepositoryProvider.repository)
    } finally {
      GameSessionRepositoryProvider.repository = original
    }
  }
}
