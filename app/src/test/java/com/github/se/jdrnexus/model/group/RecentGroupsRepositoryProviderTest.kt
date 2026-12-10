// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecentGroupsRepositoryProviderTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun initBuildsOneSharedPreferencesRepository() {
    RecentGroupsRepositoryProvider.init(context)

    val repository = RecentGroupsRepositoryProvider.repository

    assertEquals(RecentGroupsRepositorySharedPreferences::class, repository::class)
    assertSame(repository, RecentGroupsRepositoryProvider.repository)
  }

  @Test
  fun aFakeIsReturnedUntilInitRunsAgain() {
    val fake = mockk<RecentGroupsRepository>()

    RecentGroupsRepositoryProvider.repository = fake
    assertSame(fake, RecentGroupsRepositoryProvider.repository)
    RecentGroupsRepositoryProvider.init(context)

    assertEquals(
        RecentGroupsRepositorySharedPreferences::class,
        RecentGroupsRepositoryProvider.repository::class,
    )
  }
}
