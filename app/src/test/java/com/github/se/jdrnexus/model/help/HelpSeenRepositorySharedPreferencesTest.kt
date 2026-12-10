// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.help

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.utils.FakeAuthRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Robolectric clears the shared preferences before each test: every test starts from an empty
// help_seen file, so no test depends on another.
@RunWith(AndroidJUnit4::class)
class HelpSeenRepositorySharedPreferencesTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val authRepository = FakeAuthRepository(FIRST_USER)

  @Test fun helpIsNotSeenAtFirst() = runTest { assertFalse(repository().hasSeen(TOPIC)) }

  @Test
  fun markSeenRecordsTheTopic() = runTest {
    val repository = repository()

    repository.markSeen(TOPIC)

    assertTrue(repository.hasSeen(TOPIC))
  }

  @Test
  fun topicsAreRecordedSeparately() = runTest {
    val repository = repository()

    repository.markSeen("other")

    assertFalse(repository.hasSeen(TOPIC))
  }

  @Test
  fun recordIsKeptForANewInstance() = runTest {
    repository().markSeen(TOPIC)

    assertTrue(repository().hasSeen(TOPIC))
  }

  @Test
  fun markingTwiceKeepsTheTopicSeen() = runTest {
    val repository = repository()

    repository.markSeen(TOPIC)
    repository.markSeen(TOPIC)

    assertTrue(repository.hasSeen(TOPIC))
  }

  @Test
  fun eachAccountHasItsOwnRecord() = runTest {
    val repository = repository()
    repository.markSeen(TOPIC)

    authRepository.currentUser.value = SECOND_USER
    assertFalse(repository.hasSeen(TOPIC))

    authRepository.currentUser.value = FIRST_USER
    assertTrue(repository.hasSeen(TOPIC))
  }

  @Test
  fun everyHelpCountsAsSeenWhileSignedOut() = runTest {
    authRepository.currentUser.value = null

    assertTrue(repository().hasSeen(TOPIC))
  }

  @Test
  fun markingWhileSignedOutRecordsNothing() = runTest {
    authRepository.currentUser.value = null
    repository().markSeen(TOPIC)

    val preferences = context.getSharedPreferences(HELP_SEEN_PREFERENCES_NAME, Context.MODE_PRIVATE)
    assertEquals(emptyMap<String, Any?>(), preferences.all)
  }

  private fun TestScope.repository() =
      HelpSeenRepositorySharedPreferences(
          context,
          authRepository,
          StandardTestDispatcher(testScheduler),
      )

  private companion object {
    val FIRST_USER = AuthUser(uid = "user-1", email = "hero@example.com", username = "Ranger")
    val SECOND_USER = AuthUser(uid = "user-2", email = "new@example.com", username = "Newcomer")
    const val TOPIC = "campaigns"
  }
}
