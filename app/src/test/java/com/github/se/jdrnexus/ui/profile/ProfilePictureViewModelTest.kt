// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.profile

import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeProfileRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ProfilePictureViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val alice = AuthUser(uid = "alice", email = null, username = "Alice")
  private val bob = AuthUser(uid = "bob", email = null, username = "Bob")
  private val profiles = FakeProfileRepository(savedProfile = profile("alice", ALICE_PICTURE))
  private val auth = FakeAuthRepository(alice)

  private fun profile(userId: String, pictureUrl: String) =
      UserProfile(userId = userId, username = userId, pictureUrl = pictureUrl)

  @Test
  fun showsThePictureOfTheSignedInUser() = runTest {
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    assertEquals(ALICE_PICTURE, viewModel.pictureUrl.value)
    assertEquals(listOf("alice"), profiles.profileRequests)
  }

  @Test
  fun aProfileWithoutPictureGivesAnEmptyUrl() = runTest {
    profiles.profileResult = Result.success(profile("alice", ""))
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    assertEquals("", viewModel.pictureUrl.value)
  }

  @Test
  fun signingOutClearsThePictureAndRefreshDoesNothing() = runTest {
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    auth.signOut()
    advanceUntilIdle()
    // Sign-out alone clears the picture, before any refresh.
    assertEquals("", viewModel.pictureUrl.value)

    viewModel.refresh()
    advanceUntilIdle()

    assertEquals("", viewModel.pictureUrl.value)
    assertEquals(listOf("alice"), profiles.profileRequests)
  }

  @Test
  fun switchingAccountsDuringASlowReadNeverShowsThePreviousAccountsPicture() = runTest {
    val aliceRead = CompletableDeferred<Unit>()
    profiles.gate = aliceRead
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    profiles.gate = null
    profiles.profileResult = Result.success(profile("bob", BOB_PICTURE))
    auth.currentUser.value = bob
    advanceUntilIdle()
    // The fake answers every user with profileResult: Alice's late read now carries her picture.
    profiles.profileResult = Result.success(profile("alice", ALICE_PICTURE))
    aliceRead.complete(Unit)
    advanceUntilIdle()

    assertEquals(BOB_PICTURE, viewModel.pictureUrl.value)
    assertEquals(listOf("alice", "bob"), profiles.profileRequests)
  }

  @Test
  fun refreshShowsAPictureChangedOnTheProfileScreen() = runTest {
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    profiles.profileResult = Result.success(profile("alice", NEW_PICTURE))
    viewModel.refresh()
    advanceUntilIdle()

    assertEquals(NEW_PICTURE, viewModel.pictureUrl.value)
  }

  @Test
  fun aFailedRefreshKeepsTheLastKnownPicture() = runTest {
    val viewModel = ProfilePictureViewModel(profiles, auth)
    advanceUntilIdle()

    profiles.profileResult = Result.failure(IllegalStateException("offline"))
    viewModel.refresh()
    advanceUntilIdle()

    assertEquals(ALICE_PICTURE, viewModel.pictureUrl.value)
  }

  private companion object {
    const val ALICE_PICTURE = "https://example.com/alice.png"
    const val BOB_PICTURE = "https://example.com/bob.png"
    const val NEW_PICTURE = "https://example.com/alice-new.png"
  }
}
