// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import android.app.Application
import com.github.se.jdrnexus.model.group.RecentGroupsRepositoryProvider
import com.github.se.jdrnexus.model.help.HelpSeenRepositoryProvider

/** Gives the repository providers that need a [android.content.Context] the application context. */
class JDRNexusApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    RecentGroupsRepositoryProvider.init(this)
    HelpSeenRepositoryProvider.init(this)
  }
}
