// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlannedSessionRepositoryProviderTest {

  @Test
  fun providerDefaultsToFirestoreAndCanBeReplaced() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val original = PlannedSessionRepositoryProvider.repository
    val fake = FakePlannedSessionRepository()

    try {
      assertEquals(PlannedSessionRepositoryFirestore::class, original::class)
      PlannedSessionRepositoryProvider.repository = fake
      assertSame(fake, PlannedSessionRepositoryProvider.repository)
    } finally {
      PlannedSessionRepositoryProvider.repository = original
    }
  }
}
