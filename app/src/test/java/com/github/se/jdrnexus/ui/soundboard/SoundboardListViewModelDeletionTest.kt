// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.utils.OTHER_USER_ID
import com.github.se.jdrnexus.utils.SoundboardListViewModelTestFixture
import com.github.se.jdrnexus.utils.USER_ID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests of the deletion dialog of [SoundboardListViewModel]: opening and closing it, confirming the
 * deletion, boards changed elsewhere meanwhile, and results that arrive after an account change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SoundboardListViewModelDeletionTest : SoundboardListViewModelTestFixture() {

  // Opening and closing the dialog

  @Test
  fun requestDeleteOpensDialogForThatBoard() = runTest {
    repository.boards().value = listOf(crown, forest)
    openList()

    vm.requestDelete(forest.id)

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = forest,
        ),
        state,
    )
  }

  @Test
  fun requestDeleteOfUnlistedBoardIsIgnored() = runTest {
    repository.boards().value = listOf(crown)
    openList()

    vm.requestDelete("missing")

    assertEquals(SoundboardListUiState(listOf(crown), SoundboardLoadState.Ready), state)
  }

  @Test
  fun requestDeleteIsIgnoredWhileDeleting() = runTest {
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()

    vm.requestDelete(forest.id)

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
  }

  @Test
  fun requestDeleteClearsPreviousError() = runTest {
    openDialog(crown)
    failDeletion(SoundboardException(SoundboardError.UNKNOWN))

    vm.requestDelete(forest.id)

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = forest,
        ),
        state,
    )
  }

  @Test
  fun dismissDeleteClosesDialogAndClearsError() = runTest {
    openDialog(crown)
    failDeletion(SoundboardException(SoundboardError.UNKNOWN))

    vm.dismissDelete()

    assertEquals(SoundboardListUiState(listOf(crown, forest), SoundboardLoadState.Ready), state)
  }

  @Test
  fun dismissDeleteIsIgnoredWhileDeleting() = runTest {
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()

    vm.dismissDelete()

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
  }

  // Confirming the deletion

  @Test
  fun confirmDeleteRunsWithSignedInUserAndBoard() = runTest {
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)

    vm.confirmDelete()

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
    runCurrent()
    assertEquals(listOf(USER_ID to crown.id), repository.deletions)
  }

  @Test
  fun successfulDeletionClosesDialogAndRemovesBoard() = runTest {
    openDialog(crown)

    vm.confirmDelete()
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(forest), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID to crown.id), repository.deletions)
  }

  @Test
  fun typedDeletionFailureKeepsDialogWithError() = runTest {
    openDialog(crown)

    failDeletion(SoundboardException(SoundboardError.SOUNDBOARD_NOT_FOUND))

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            deleteError = SoundboardError.SOUNDBOARD_NOT_FOUND,
        ),
        state,
    )
  }

  @Test
  fun unexpectedDeletionFailureKeepsDialogWithUnknownError() = runTest {
    openDialog(crown)

    failDeletion(IllegalStateException("disk unplugged"))

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            deleteError = SoundboardError.UNKNOWN,
        ),
        state,
    )
  }

  @Test
  fun retryingFailedDeletionClearsErrorThenSucceeds() = runTest {
    openDialog(crown)
    failDeletion(SoundboardException(SoundboardError.UNKNOWN))
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    repository.deleteFailure = null

    vm.confirmDelete()

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
    gate.complete(Unit)
    runCurrent()
    assertEquals(SoundboardListUiState(listOf(forest), SoundboardLoadState.Ready), state)
    assertEquals(listOf(USER_ID to crown.id, USER_ID to crown.id), repository.deletions)
  }

  @Test
  fun confirmDeleteWithoutDialogIsIgnored() = runTest {
    repository.boards().value = listOf(crown)
    openList()

    vm.confirmDelete()
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(crown), SoundboardLoadState.Ready), state)
    assertEquals(emptyList<Pair<String, String>>(), repository.deletions)
  }

  @Test
  fun secondConfirmWhileDeletingIsIgnored() = runTest {
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)

    vm.confirmDelete()
    vm.confirmDelete()
    runCurrent()

    assertEquals(listOf(USER_ID to crown.id), repository.deletions)
  }

  @Test
  fun clearingViewModelDuringDeletionDoesNotReportFailure() = runTest {
    repository.deleteGate = CompletableDeferred()
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()

    store.clear()
    runCurrent()

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
  }

  // Board changed elsewhere while the dialog is open

  @Test
  fun boardRemovedElsewhereClosesDialogAndClearsError() = runTest {
    openDialog(crown)
    failDeletion(SoundboardException(SoundboardError.UNKNOWN))

    repository.boards().value = listOf(forest)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(forest), SoundboardLoadState.Ready), state)
  }

  @Test
  fun otherBoardSavedKeepsDialogOpen() = runTest {
    openDialog(crown, boards = listOf(crown))

    repository.boards().value = listOf(crown, forest)
    runCurrent()

    assertEquals(
        SoundboardListUiState(
            listOf(crown, forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
        ),
        state,
    )
  }

  @Test
  fun boardRemovedWhileDeletingKeepsDialogUntilResult() = runTest {
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()

    repository.boards().value = listOf(forest)
    runCurrent()

    assertEquals(
        SoundboardListUiState(
            listOf(forest),
            SoundboardLoadState.Ready,
            pendingDeletion = crown,
            isDeleting = true,
        ),
        state,
    )
    gate.complete(Unit)
    runCurrent()
    assertEquals(SoundboardListUiState(listOf(forest), SoundboardLoadState.Ready), state)
  }

  @Test
  fun failedDeletionOfBoardAlreadyGoneClosesDialogWithoutError() = runTest {
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    repository.deleteFailure = SoundboardException(SoundboardError.SOUNDBOARD_NOT_FOUND)
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()
    repository.boards().value = listOf(forest)
    runCurrent()

    gate.complete(Unit)
    runCurrent()

    assertEquals(SoundboardListUiState(listOf(forest), SoundboardLoadState.Ready), state)
  }

  @Test
  fun failedDeletionAfterListFailureClosesDialogWithoutError() = runTest {
    val listFailure = CompletableDeferred<Unit>()
    val gate = CompletableDeferred<Unit>()
    repository.observation = flow {
      emit(listOf(crown, forest))
      listFailure.await()
      throw SoundboardException(SoundboardError.UNKNOWN)
    }
    repository.deleteGate = gate
    repository.deleteFailure = SoundboardException(SoundboardError.STORAGE_FULL)
    openList()
    vm.requestDelete(crown.id)
    vm.confirmDelete()
    runCurrent()
    listFailure.complete(Unit)
    runCurrent()

    gate.complete(Unit)
    runCurrent()

    assertEquals(
        SoundboardListUiState(loadState = SoundboardLoadState.Failed(SoundboardError.UNKNOWN)),
        state,
    )
  }

  // Results that arrive after an account change

  @Test
  fun lateDeletionSuccessKeepsNewAccountsDialogOpen() = runTest {
    repository.boards(OTHER_USER_ID).value = listOf(ember)
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()
    auth.currentUser.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()
    vm.requestDelete(ember.id)

    gate.complete(Unit)
    runCurrent()

    assertEquals(
        SoundboardListUiState(listOf(ember), SoundboardLoadState.Ready, pendingDeletion = ember),
        state,
    )
    assertEquals(listOf(USER_ID to crown.id), repository.deletions)
  }

  @Test
  fun lateDeletionFailureKeepsNewAccountsDialogWithoutError() = runTest {
    repository.boards(OTHER_USER_ID).value = listOf(ember)
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    repository.deleteFailure = SoundboardException(SoundboardError.STORAGE_FULL)
    openDialog(crown)
    vm.confirmDelete()
    runCurrent()
    auth.currentUser.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()
    vm.requestDelete(ember.id)

    gate.complete(Unit)
    runCurrent()

    assertEquals(
        SoundboardListUiState(listOf(ember), SoundboardLoadState.Ready, pendingDeletion = ember),
        state,
    )
  }
}
