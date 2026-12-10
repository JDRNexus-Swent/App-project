// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.help

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HelpSeenRepositoryProviderTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun initBuildsOneSharedPreferencesRepository() {
    HelpSeenRepositoryProvider.init(context)

    val repository = HelpSeenRepositoryProvider.repository

    assertEquals(HelpSeenRepositorySharedPreferences::class, repository::class)
    assertSame(repository, HelpSeenRepositoryProvider.repository)
  }

  @Test
  fun aFakeIsReturnedUntilInitRunsAgain() {
    val fake = mockk<HelpSeenRepository>()

    HelpSeenRepositoryProvider.repository = fake
    assertSame(fake, HelpSeenRepositoryProvider.repository)
    HelpSeenRepositoryProvider.init(context)

    assertEquals(
        HelpSeenRepositorySharedPreferences::class,
        HelpSeenRepositoryProvider.repository::class,
    )
  }
}
