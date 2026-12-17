// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.ui.soundboard.SoundboardListViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Rule

/**
 * Builds a [SoundboardListViewModel] on [FakeSoundboardListRepository] for [USER_ID], on first use
 * of [vm], so a test arranges the fakes first. The ViewModel is cleared after each test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class SoundboardListViewModelTestFixture {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  protected val crown = Soundboard(id = "crown", name = "The Sunken Crown")
  protected val forest = Soundboard(id = "forest", name = "Whispering Forest")
  protected val ember = Soundboard(id = "ember", name = "Ember Keep")

  protected val repository = FakeSoundboardListRepository()
  protected val auth = FakeAuthRepository(AuthUser(USER_ID, null, null))
  protected var authRepository: AuthRepository = auth
  protected val store = ViewModelStore()
  protected val vm by lazy {
    ViewModelProvider.create(
            store,
            viewModelFactory {
              initializer { SoundboardListViewModel(repository, authRepository) }
            },
        )[SoundboardListViewModel::class]
  }

  protected val state
    get() = vm.uiState.value

  @After fun clearViewModel() = store.clear()

  /** Creates the ViewModel and lets it receive the first list. */
  protected fun TestScope.openList() {
    vm.uiState
    runCurrent()
  }

  /** Opens the list showing [boards] for [USER_ID], with the dialog open for [board]. */
  protected fun TestScope.openDialog(
      board: Soundboard,
      boards: List<Soundboard> = listOf(crown, forest),
  ) {
    repository.boards().value = boards
    openList()
    vm.requestDelete(board.id)
  }

  /** Confirms the deletion of the open dialog and lets the repository fail with [failure]. */
  protected fun TestScope.failDeletion(failure: Exception) {
    repository.deleteFailure = failure
    vm.confirmDelete()
    runCurrent()
  }

  /**
   * Opens the dialog for [board] and starts its deletion, held until the returned gate completes.
   */
  protected fun TestScope.startHeldDeletion(board: Soundboard = crown): CompletableDeferred<Unit> {
    val gate = CompletableDeferred<Unit>()
    repository.deleteGate = gate
    openDialog(board)
    vm.confirmDelete()
    runCurrent()
    return gate
  }
}
