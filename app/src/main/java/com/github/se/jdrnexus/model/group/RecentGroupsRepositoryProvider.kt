// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context

/**
 * Provides the recent groups repository used by the app. [init] gives it the application context at
 * startup; the repository is built from it when first used, and a test can set [repository] to a
 * fake.
 */
object RecentGroupsRepositoryProvider {
  private lateinit var appContext: Context
  private var instance: RecentGroupsRepository? = null

  /**
   * Called once by the Application at startup. It also drops the previous instance, so each
   * Robolectric test, which gets a new Application, starts from fresh preferences.
   */
  fun init(context: Context) {
    appContext = context.applicationContext
    instance = null
  }

  var repository: RecentGroupsRepository
    get() = instance ?: RecentGroupsRepositorySharedPreferences(appContext).also { instance = it }
    set(value) {
      instance = value
    }
}
