// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecentGroupsRepositoryProviderTest {
  @Test
  fun repositoryIsTheSameInstanceForEveryCall() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    assertSame(
        RecentGroupsRepositoryProvider.repository(context),
        RecentGroupsRepositoryProvider.repository(context),
    )
  }
}
