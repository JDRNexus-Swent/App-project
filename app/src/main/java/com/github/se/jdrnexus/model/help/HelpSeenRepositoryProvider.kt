// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.model.help

import android.content.Context
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider

/**
 * Provides the help-seen repository used by the app. [init] gives it the application context at
 * startup; the repository is built from it when first used, and a test can set [repository] to a
 * fake.
 */
object HelpSeenRepositoryProvider {
  private lateinit var appContext: Context
  private var instance: HelpSeenRepository? = null

  /**
   * Called once by the Application at startup. It also drops the previous instance, so each
   * Robolectric test, which gets a new Application, starts from fresh preferences.
   */
  fun init(context: Context) {
    appContext = context.applicationContext
    instance = null
  }

  /** Builds a help repository scoped to an explicitly injected authentication repository. */
  internal fun forAuthRepository(authRepository: AuthRepository): HelpSeenRepository =
      HelpSeenRepositorySharedPreferences(appContext, authRepository)

  var repository: HelpSeenRepository
    get() = instance ?: forAuthRepository(AuthRepositoryProvider.repository).also { instance = it }
    set(value) {
      instance = value
    }
}
