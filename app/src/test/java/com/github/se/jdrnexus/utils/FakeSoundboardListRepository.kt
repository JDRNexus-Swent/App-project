// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.soundboard.ImportedAudio
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardRepository
import com.github.se.jdrnexus.ui.soundboard.SoundboardListViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Rule

/**
 * In-memory soundboard lists, one per user, for the list screen. Records the users observed and the
 * deletions asked. [observation] replaces every user's list flow to make loading fail or never
 * answer; [deleteGate] holds a deletion and [deleteFailure] fails it. A successful deletion removes
 * the board from the user's list. The other operations are not used by the list and fail.
 */
internal class FakeSoundboardListRepository : SoundboardRepository {
  private val lists = mutableMapOf<String, MutableStateFlow<List<Soundboard>>>()
  val observedUsers = mutableListOf<String>()
  val deletions = mutableListOf<Pair<String, String>>()
  var observation: Flow<List<Soundboard>>? = null
  var deleteGate: CompletableDeferred<Unit>? = null
  var deleteFailure: Exception? = null

  fun boards(userId: String = USER_ID): MutableStateFlow<List<Soundboard>> =
      lists.getOrPut(userId) { MutableStateFlow(emptyList()) }

  override fun observeSoundboards(userId: String): Flow<List<Soundboard>> {
    observedUsers.add(userId)
    return observation ?: boards(userId)
  }

  override suspend fun deleteSoundboard(userId: String, soundboardId: String): Result<Unit> {
    deletions.add(userId to soundboardId)
    deleteGate?.await()
    deleteFailure?.let {
      return Result.failure(it)
    }
    boards(userId).update { list -> list.filterNot { it.id == soundboardId } }
    return Result.success(Unit)
  }

  override fun getNewSoundboardId(): String = error("The list cannot create boards")

  override fun observeSoundboard(userId: String, soundboardId: String): Flow<Soundboard?> =
      error("The list does not open one board")

  override suspend fun importAudio(userId: String, source: Uri): Result<ImportedAudio> =
      error("The list cannot import sounds")

  override suspend fun saveSoundboard(userId: String, soundboard: Soundboard): Result<Unit> =
      error("The list cannot save boards")

  override suspend fun saveVolumes(
      userId: String,
      soundboardId: String,
      ambienceVolume: Float,
      effectsVolume: Float,
  ): Result<Unit> = error("The list cannot save volumes")

  override suspend fun discardUnsavedImports(userId: String): Result<Unit> =
      error("The list cannot discard imports")
}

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
}
