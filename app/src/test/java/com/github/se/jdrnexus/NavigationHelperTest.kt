// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptions
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationHelperTest {
  @Test
  fun ignoresNavigationWhileCurrentEntryIsTransitioning() {
    var state = Lifecycle.State.RESUMED
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } answers { state }
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    every {
      navController.navigate(
          any<String>(),
          any<NavOptions>(),
          isNull(),
      )
    } answers { state = Lifecycle.State.STARTED }
    val navigation = NavigationHelper(navController)

    val opened = mutableListOf<String>()
    navigation.navigate("campaigns", onNavigated = { opened += "campaigns" })
    navigation.navigate("files", onNavigated = { opened += "files" })

    assertEquals(listOf("campaigns"), opened)
    verify(exactly = 1) { navController.navigate("campaigns", any<NavOptions>(), isNull()) }
    verify(exactly = 0) { navController.navigate("files", any<NavOptions>(), isNull()) }
  }

  @Test
  fun navigateForwardsNavOptions() {
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } returns Lifecycle.State.RESUMED
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    every { navController.navigate(any<String>(), any<NavOptions>(), isNull()) } returns Unit
    val navigation = NavigationHelper(navController)
    val options = slot<NavOptions>()

    navigation.navigate("campaigns") { launchSingleTop = true }

    verify { navController.navigate("campaigns", capture(options), isNull()) }
    assertTrue(options.captured.shouldLaunchSingleTop())
  }

  @Test
  fun popBackStackReturnsWhetherAnEntryWasPopped() {
    var state = Lifecycle.State.RESUMED
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } answers { state }
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    every { navController.previousBackStackEntry } returns entry
    every { navController.popBackStack() } returns true
    val navigation = NavigationHelper(navController)

    assertTrue(navigation.popBackStack())

    state = Lifecycle.State.STARTED
    assertFalse(navigation.popBackStack())
  }

  @Test
  fun popBackStackWithoutPreviousEntryDoesNotPop() {
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } returns Lifecycle.State.RESUMED
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    every { navController.previousBackStackEntry } returns null
    val navigation = NavigationHelper(navController)

    assertFalse(navigation.popBackStack())

    verify(exactly = 0) { navController.popBackStack() }
  }

  @Test
  fun popBackStackToRouteUsesRequestedDestination() {
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } returns Lifecycle.State.RESUMED
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    every { navController.popBackStack("campaigns", false) } returns true
    val navigation = NavigationHelper(navController)

    assertTrue(navigation.popBackStack("campaigns"))

    verify(exactly = 1) { navController.popBackStack("campaigns", false) }
  }

  @Test
  fun inclusivePopOfHomeAndSignInIsRefused() {
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } returns Lifecycle.State.RESUMED
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    val navigation = NavigationHelper(navController)

    assertFalse(navigation.popBackStack(AllRoutes.Home.name, inclusive = true))
    assertFalse(navigation.popBackStack(AllRoutes.SignIn.name, inclusive = true))

    verify(exactly = 0) { navController.popBackStack(AllRoutes.Home.name, true) }
    verify(exactly = 0) { navController.popBackStack(AllRoutes.SignIn.name, true) }
  }

  @Test
  fun navigateToTabReopensTheTabOnTopOfHome() {
    val tabs =
        mapOf(
            "Campaigns" to AllRoutes.GroupManagement,
            "Files" to AllRoutes.PersoSpace,
            "Map" to AllRoutes.Map,
        )
    for ((tab, route) in tabs) {
      val navController = resumedNavController()
      every { navController.navigate(any<String>(), any<NavOptions>(), isNull()) } returns Unit
      val options = slot<NavOptions>()

      NavigationHelper(navController).navigateToTab(tab)

      verify(exactly = 1) { navController.navigate(route.name, capture(options), isNull()) }
      assertEquals(AllRoutes.Home.name, options.captured.popUpToRoute)
      assertFalse(options.captured.isPopUpToInclusive())
    }
  }

  @Test
  fun homeTabPopsBackToHome() {
    val navController = resumedNavController()
    every { navController.popBackStack(AllRoutes.Home.name, false) } returns true

    NavigationHelper(navController).navigateToTab("Home")

    verify(exactly = 1) { navController.popBackStack(AllRoutes.Home.name, false) }
  }

  @Test
  fun unknownTabDoesNothing() {
    val navController = resumedNavController()

    NavigationHelper(navController).navigateToTab("Settings")

    verify(exactly = 0) { navController.navigate(any<String>(), any<NavOptions>(), any()) }
    verify(exactly = 0) { navController.popBackStack(any<String>(), any()) }
  }

  /** A controller whose current entry is resumed, so [NavigationHelper] lets requests through. */
  private fun resumedNavController(): NavHostController {
    val fakeLifecycle = mockk<Lifecycle>()
    every { fakeLifecycle.currentState } returns Lifecycle.State.RESUMED
    val entry = mockk<NavBackStackEntry>()
    every { entry.lifecycle } returns fakeLifecycle
    val navController = mockk<NavHostController>()
    every { navController.currentBackStackEntry } returns entry
    return navController
  }
}
