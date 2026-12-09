// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

// Robolectric clears the shared preferences before each test: every test starts from an empty
// recent_groups file.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class RecentGroupsRepositorySharedPreferencesTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()

  private suspend fun RecentGroupsRepository.recent(userId: String = USER) = observe(userId).first()

  private suspend fun RecentGroupsRepository.openAll(vararg groupIds: String) = groupIds.forEach {
    open(USER, it)
  }

  @Test
  fun nothingIsRememberedAtFirst() = runTest {
    assertEquals(emptyList<String>(), repository().recent())
  }

  @Test
  fun openPutsTheGroupFirst() = runTest {
    val repository = repository()

    repository.openAll("a", "b")

    assertEquals(listOf("b", "a"), repository.recent())
  }

  @Test
  fun reopeningAGroupMovesItFirstWithoutDuplicate() = runTest {
    val repository = repository()

    repository.openAll("a", "b", "c", "a")

    assertEquals(listOf("a", "c", "b"), repository.recent())
  }

  @Test
  fun onlyTheMostRecentGroupsAreKept() = runTest {
    val repository = repository()
    val ids = (1..MAX_STORED_RECENT_GROUPS + 2).map { "g$it" }

    repository.openAll(*ids.toTypedArray())

    assertEquals(ids.reversed().take(MAX_STORED_RECENT_GROUPS), repository.recent())
  }

  @Test
  fun eachAccountHasItsOwnList() = runTest {
    val repository = repository()

    repository.open("user1", "a")
    repository.open("user2", "b")

    assertEquals(listOf("a"), repository.recent("user1"))
    assertEquals(listOf("b"), repository.recent("user2"))
  }

  @Test
  fun listIsKeptForANewInstance() = runTest {
    repository().openAll("a", "b")

    assertEquals(listOf("b", "a"), repository().recent())
  }

  @Test
  fun openOnAFreshInstanceKeepsWhatWasStored() = runTest {
    repository().openAll("a", "b")
    val fresh = repository()

    fresh.open(USER, "c")

    assertEquals(listOf("c", "b", "a"), fresh.recent())
  }

  @Test
  fun activeObserverReceivesAnOpeningFromAnotherInstance() = runTest {
    val observer = repository()
    val writer = repository()
    writer.open(USER, "a")
    val seen = mutableListOf<List<String>>()
    backgroundScope.launch { observer.observe(USER).collect { seen += it } }
    runCurrent()
    assertEquals(listOf(listOf("a")), seen)

    writer.open("another-user", "x")
    shadowOf(Looper.getMainLooper()).idle()
    runCurrent()
    assertEquals(listOf(listOf("a")), seen)

    writer.open(USER, "b")
    shadowOf(Looper.getMainLooper()).idle()
    runCurrent()
    assertEquals(listOf(listOf("a"), listOf("b", "a")), seen)
  }

  private fun TestScope.repository() =
      RecentGroupsRepositorySharedPreferences(context, StandardTestDispatcher(testScheduler))

  private companion object {
    const val USER = "user1"
  }
}
