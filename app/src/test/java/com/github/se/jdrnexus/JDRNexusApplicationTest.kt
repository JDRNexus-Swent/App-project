// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.group.RecentGroupsRepositoryProvider
import com.github.se.jdrnexus.model.group.RecentGroupsRepositorySharedPreferences
import com.github.se.jdrnexus.model.help.HelpSeenRepository
import com.github.se.jdrnexus.model.help.HelpSeenRepositoryProvider
import com.github.se.jdrnexus.model.help.HelpSeenRepositorySharedPreferences
import com.google.firebase.FirebaseApp
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JDRNexusApplicationTest {

  @Test
  fun startupReplacesExistingRepositoriesWithSharedPreferencesRepositories() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    assertEquals(JDRNexusApplication::class, application::class)
    if (FirebaseApp.getApps(application).isEmpty()) FirebaseApp.initializeApp(application)

    RecentGroupsRepositoryProvider.repository = mockk<RecentGroupsRepository>()
    HelpSeenRepositoryProvider.repository = mockk<HelpSeenRepository>()
    try {
      application.onCreate()

      assertEquals(
          RecentGroupsRepositorySharedPreferences::class,
          RecentGroupsRepositoryProvider.repository::class,
      )
      assertEquals(
          HelpSeenRepositorySharedPreferences::class,
          HelpSeenRepositoryProvider.repository::class,
      )
    } finally {
      RecentGroupsRepositoryProvider.init(application)
      HelpSeenRepositoryProvider.init(application)
    }
  }
}
