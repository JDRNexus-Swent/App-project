// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context

/** Provides the recent-groups repository used by the app. */
object RecentGroupsRepositoryProvider {
  @Volatile private var instance: RecentGroupsRepository? = null

  /**
   * The repository of the device behind [context], created on the first call. Every call returns
   * the same instance, so a group opened through one ViewModel reaches the lists observed by the
   * others, also after the activity was recreated. The application context is used so that the
   * repository never holds an Activity.
   */
  fun repository(context: Context): RecentGroupsRepository =
      instance
          ?: synchronized(this) {
            instance
                ?: RecentGroupsRepositorySharedPreferences(context.applicationContext).also {
                  instance = it
                }
          }
}
