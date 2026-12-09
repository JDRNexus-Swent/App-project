// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions

/** Remembers a [NavigationHelper] bound to [navController]. */
@Composable
fun rememberNavigationHelper(navController: NavHostController): NavigationHelper =
    remember(navController) { NavigationHelper(navController) }

/**
 * Wraps a [NavHostController] and ignores navigation requests made while a transition is running,
 * which prevents duplicate or conflicting navigation from rapid taps. Assumes the app's root screen
 * is Home or SignIn. Holds no state.
 */
class NavigationHelper(private val navController: NavHostController) {

  /** Whether there is a previous entry to go back to. */
  val canGoBack: Boolean
    get() = navController.previousBackStackEntry != null

  /** Navigates to [route], then invokes [onNavigated]. Both are skipped during a transition. */
  fun navigate(
      route: String,
      onNavigated: (() -> Unit)? = null,
      options: NavOptionsBuilder.() -> Unit = {},
  ) {
    if (!canNavigate()) return
    navController.navigate(route, navOptions(options), null)
    onNavigated?.invoke()
  }

  /**
   * Pops the back stack, or does nothing if a transition is in progress.
   *
   * Refuses an inclusive pop of Home or SignIn. Returns true if something was popped; false means
   * the request was ignored or there was nothing to pop, so use [canGoBack] to decide on fallbacks.
   */
  fun popBackStack(route: String? = null, inclusive: Boolean = false): Boolean {
    if (!canNavigate()) return false

    if (route == null) {
      if (!canGoBack) return false
      return navController.popBackStack()
    }

    if (inclusive && route in setOf(AllRoutes.Home.name, AllRoutes.SignIn.name)) return false
    return navController.popBackStack(route, inclusive)
  }

  /**
   * Opens the bottom bar tab named [tab] (a label of `ScreenBottomBar`: "Home", "Campaigns",
   * "Files" or "Map"), or does nothing if a transition is in progress or the label is unknown.
   *
   * "Home" pops back to Home. The other tabs pop every screen above Home and open a new entry of
   * the tab, even when it is the current screen. The back stack is therefore always Home or Home →
   * tab, and the tab starts afresh: its entry gets new ViewModels, so the personal space shows its
   * root folder again.
   */
  fun navigateToTab(tab: String) {
    val route =
        when (tab) {
          "Home" -> {
            popBackStack(AllRoutes.Home.name)
            return
          }
          "Campaigns" -> AllRoutes.GroupManagement
          "Files" -> AllRoutes.PersoSpace
          "Map" -> AllRoutes.Map
          else -> return
        }
    navigate(route.name) { popUpTo(AllRoutes.Home.name) }
  }

  private fun canNavigate() =
      navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
}
