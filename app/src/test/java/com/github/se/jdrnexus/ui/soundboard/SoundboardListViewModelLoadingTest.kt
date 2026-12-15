// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.OTHER_USER_ID
import com.github.se.jdrnexus.utils.SoundboardListViewModelTestFixture
import com.github.se.jdrnexus.utils.USER_ID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests of how [SoundboardListViewModel] loads the signed-in user's list: the load states, updates
 * of the saved boards, retry after a failure, and account changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SoundboardListViewModelLoadingTest : SoundboardListViewModelTestFixture() {

  // Loading the list

  @Test
  fun listIsLoadingBeforeTheRepositoryAnswers() = runTest {
    repository.boards().value = listOf(crown)

    val initial = state

    assertEquals(SoundboardListUiState(loadState = SoundboardLoadState.Loading), initial)
    assertEquals(emptyList<String>(), repository.observedUsers)
  }

  @Test
  fun listShowsSignedInUsersBoardsInEmittedOrder() = runTest {
    repository.boards().value = listOf(forest, crown)

    openList()

    assertEquals(SoundboardListUiState(listOf(forest, crown), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID), repository.observedUsers)
  }

  @Test
  fun listIsEmptyWhenUserHasNoBoard() = runTest {
    repository.boards().value = emptyList()

    openList()

    assertEquals(SoundboardListUiState(emptyList(), SoundboardLoadState.Empty), state)
  }

  @Test
  fun savedBoardAppearsInList() = runTest {
    repository.boards().value = listOf(crown)
    openList()

    repository.boards().value = listOf(crown, forest)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(crown, forest), SoundboardLoadState.Ready), state)
  }

  @Test
  fun lastBoardRemovedShowsEmpty() = runTest {
    repository.boards().value = listOf(crown)
    openList()

    repository.boards().value = emptyList()
    runCurrent()

    assertEquals(SoundboardListUiState(emptyList(), SoundboardLoadState.Empty), state)
  }

  @Test
  fun signedOutUserGetsNotSignedInWithoutReadingRepository() = runTest {
    auth.currentUser.value = null

    openList()

    assertEquals(
        SoundboardListUiState(
            loadState = SoundboardLoadState.Failed(SoundboardError.NOT_SIGNED_IN)
        ),
        state,
    )
    assertEquals(emptyList<String>(), repository.observedUsers)
  }

  @Test
  fun typedObservationFailureIsShown() = runTest {
    repository.observation = flow { throw SoundboardException(SoundboardError.STORAGE_FULL) }

    openList()

    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.STORAGE_FULL)),
        state,
    )
  }

  @Test
  fun unexpectedObservationFailureIsShownAsUnknown() = runTest {
    repository.observation = flow { throw IllegalStateException("database closed") }

    openList()

    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN)),
        state,
    )
  }

  @Test
  fun observationFailureAfterListClearsListAndClosesDialog() = runTest {
    val failure = CompletableDeferred<Unit>()
    repository.observation = flow {
      emit(listOf(crown, forest))
      failure.await()
      throw SoundboardException(SoundboardError.UNKNOWN)
    }
    openList()
    vm.requestDelete(crown.id)

    failure.complete(Unit)
    runCurrent()

    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN)),
        state,
    )
  }

  @Test
  fun authenticationFailureIsShownAsUnknown() = runTest {
    authRepository =
        object : AuthRepository by FakeAuthRepository() {
          override val authState: Flow<AuthUser?> = flow {
            throw IllegalStateException("auth down")
          }
        }

    openList()

    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN)),
        state,
    )
    assertEquals(emptyList<String>(), repository.observedUsers)
  }

  // Retry

  @Test
  fun retryAfterFailureReloadsList() = runTest {
    repository.observation = flow { throw SoundboardException(SoundboardError.UNKNOWN) }
    repository.boards().value = listOf(crown)
    openList()
    repository.observation = null

    vm.retry()

    assertEquals(SoundboardListUiState(), state)
    runCurrent()
    assertEquals(SoundboardListUiState(listOf(crown), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID, USER_ID), repository.observedUsers)
  }

  @Test
  fun retryWhileListIsShownDoesNothing() = runTest {
    repository.boards().value = listOf(crown)
    openList()

    vm.retry()
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(crown), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID), repository.observedUsers)
  }

  @Test
  fun retryWhileListLoadsDoesNothing() = runTest {
    repository.observation = flow { awaitCancellation() }
    openList()

    vm.retry()
    runCurrent()

    assertEquals(SoundboardListUiState(), state)
    assertEquals(listOf(USER_ID), repository.observedUsers)
  }

  @Test
  fun retryIsIgnoredWhileDeleting() = runTest {
    val listFailure = CompletableDeferred<Unit>()
    val deletion = CompletableDeferred<Unit>()
    repository.observation = flow {
      emit(listOf(crown, forest))
      listFailure.await()
      throw SoundboardException(SoundboardError.UNKNOWN)
    }
    repository.deleteGate = deletion
    openList()
    vm.requestDelete(crown.id)
    vm.confirmDelete()
    runCurrent()
    listFailure.complete(Unit)
    runCurrent()
    val deleting =
        SoundboardListUiState(
            loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN),
            pendingDeletion = crown,
            isDeleting = true,
        )
    assertEquals(deleting, state)

    vm.retry()
    runCurrent()

    assertEquals(deleting, state)
    assertEquals(listOf(USER_ID), repository.observedUsers)
    deletion.complete(Unit)
    runCurrent()
    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN)),
        state,
    )
    assertEquals(listOf(USER_ID to crown.id), repository.deletions)
  }

  // Account changes

  @Test
  fun signingInLoadsNewUsersList() = runTest {
    auth.currentUser.value = null
    repository.boards().value = listOf(crown)
    openList()

    auth.currentUser.value = AuthUser(USER_ID, null, null)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(crown), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID), repository.observedUsers)
  }

  @Test
  fun switchingAccountShowsOtherListAndClosesFailedDialog() = runTest {
    repository.boards(OTHER_USER_ID).value = listOf(ember)
    openDialog(crown)
    failDeletion(SoundboardException(SoundboardError.UNKNOWN))

    auth.currentUser.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(ember), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID, OTHER_USER_ID), repository.observedUsers)
  }

  @Test
  fun signingOutShowsNotSignedInAndClosesDialog() = runTest {
    openDialog(crown)

    auth.currentUser.value = null
    runCurrent()

    assertEquals(
        SoundboardListUiState(
            loadState = SoundboardLoadState.Failed(SoundboardError.NOT_SIGNED_IN)
        ),
        state,
    )
  }

  @Test
  fun switchingAccountDuringDeletionStopsDeleting() = runTest {
    repository.boards(OTHER_USER_ID).value = listOf(ember)
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()

    auth.currentUser.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(ember), SoundboardLoadState.Ready), state)
  }
}
