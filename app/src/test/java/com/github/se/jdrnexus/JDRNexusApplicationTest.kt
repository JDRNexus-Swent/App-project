// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.model.group.RecentGroupsRepositoryProvider
import com.github.se.jdrnexus.model.group.RecentGroupsRepositorySharedPreferences
import com.github.se.jdrnexus.model.help.HelpSeenRepositoryProvider
import com.github.se.jdrnexus.model.help.HelpSeenRepositorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JDRNexusApplicationTest {

  @Test
  fun startupGivesTheContextProvidersTheirContext() {
    val application = ApplicationProvider.getApplicationContext<Context>()

    assertEquals(JDRNexusApplication::class, application::class)
    assertEquals(
        RecentGroupsRepositorySharedPreferences::class,
        RecentGroupsRepositoryProvider.repository::class,
    )
    assertEquals(
        HelpSeenRepositorySharedPreferences::class,
        HelpSeenRepositoryProvider.repository::class,
    )
  }
}
