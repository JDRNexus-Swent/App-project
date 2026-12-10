// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.dice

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
class DiceRepositoryProviderTest {

  @Test
  fun providerBuildsOneFirestoreRepositoryAndCanBeReplaced() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val original = DiceRepositoryProvider.repository
    val fake = mockk<DiceRepository>()

    try {
      assertEquals(DiceRepositoryFirestore::class, original::class)
      assertSame(original, DiceRepositoryProvider.repository)
      DiceRepositoryProvider.repository = fake
      assertSame(fake, DiceRepositoryProvider.repository)
    } finally {
      DiceRepositoryProvider.repository = original
    }
  }
}
