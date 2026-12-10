// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceException
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The delete flow of the Personal Space: its dialog state and the delete it triggers. */
@OptIn(ExperimentalCoroutinesApi::class)
class PersonalSpaceViewModelDeletionTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val unsharedFile = JDRFile(id = "notes", name = "Notes", ownerId = OWNER_ID)
  private val sharedFile =
      JDRFile(
          id = "hero",
          name = "Hero",
          ownerId = OWNER_ID,
          type = DocumentType.CHARACTER,
          sharedGroupsIds = listOf(CROWN_ID, ASHES_ID),
      )
  private val folder =
      JDRFile(id = "maps", name = "Maps", ownerId = OWNER_ID, type = DocumentType.FOLDER)

  private val groups =
      FakeUserGroupsRepository(
          mapOf(
              OWNER_ID to
                  listOf(
                      CampaignGroup(id = ASHES_ID, name = "Ashes of Ys"),
                      CampaignGroup(id = CROWN_ID, name = "The Sunken Crown"),
                  )
          )
      )
  private val images = FakeImageRepository()
  private val auth = FakeAuthRepository(AuthUser(OWNER_ID, null, null))
  private val connectivity = FakeConnectivityRepository()

  /** A view model signed in as the owner, at the root holding [items], after its first load. */
  private fun TestScope.viewModel(
      vararg items: JDRFile = arrayOf(unsharedFile, sharedFile, folder)
  ): PersonalSpaceViewModel {
    val viewModel =
        PersonalSpaceViewModel(
            repository = NavigationWorkspaceRepository(items.toList()),
            authRepository = auth,
            connectivityRepository = connectivity,
            groupRepository = groups,
            imageRepository = images,
        )
    runCurrent()
    return viewModel
  }

  /** Opens the delete dialog of [item] and lets it read what it shows. */
  private fun TestScope.openDialog(viewModel: PersonalSpaceViewModel, item: JDRFile) {
    viewModel.onDeleteSelected(item)
    runCurrent()
  }

  @Test
  fun deleteDialogOfAnUnsharedItemOpensWithNoGroups() = runTest {
    val viewModel = viewModel()

    openDialog(viewModel, unsharedFile)

    assertEquals(DeleteRequest(unsharedFile, emptyList()), viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun deleteDialogOfASharedItemListsItsGroupNamesInSharingOrder() = runTest {
    val viewModel = viewModel()

    viewModel.onDeleteSelected(sharedFile)
    val whileReading = viewModel.uiState.value.deleteRequest
    runCurrent()

    assertEquals(DeleteRequest(sharedFile, null), whileReading)
    assertEquals(
        DeleteRequest(sharedFile, listOf("The Sunken Crown", "Ashes of Ys")),
        viewModel.uiState.value.deleteRequest,
    )
  }

  @Test
  fun aGroupMissingFromTheUserGroupsHasNoName() = runTest {
    val viewModel = viewModel()
    val inLostGroup = sharedFile.copy(sharedGroupsIds = listOf(CROWN_ID, "lost-group"))

    viewModel.onDeleteSelected(inLostGroup)
    runCurrent()

    assertEquals(
        listOf("The Sunken Crown", null),
        viewModel.uiState.value.deleteRequest?.groupNames,
    )
  }

  @Test
  fun aGroupWithABlankNameHasNoName() = runTest {
    groups.groupsOf.value = mapOf(OWNER_ID to listOf(CampaignGroup(id = CROWN_ID, name = " ")))
    val viewModel = viewModel()

    openDialog(viewModel, sharedFile.copy(sharedGroupsIds = listOf(CROWN_ID)))

    assertEquals(listOf(null), viewModel.uiState.value.deleteRequest?.groupNames)
  }

  @Test
  fun deleteDialogStillSaysTheItemIsSharedWhenTheGroupsCannotBeRead() = runTest {
    val viewModel = viewModel()
    groups.failure = IllegalStateException("offline")

    viewModel.onDeleteSelected(sharedFile)
    runCurrent()

    assertEquals(
        listOf(null, null),
        viewModel.uiState.value.deleteRequest?.groupNames,
    )
  }

  @Test
  fun aGroupRootCannotBeDeleted() = runTest {
    val viewModel = viewModel()

    viewModel.onDeleteSelected(JDRFile(id = CROWN_ID, type = DocumentType.GROUP_ROOT))

    assertNull(viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun confirmingDeletesAFileAndClosesTheDialog() = runTest {
    val viewModel = viewModel()
    val gate = CompletableDeferred<Unit>()
    images.deleteGate = gate
    openDialog(viewModel, unsharedFile)

    viewModel.confirmDelete()
    runCurrent()
    val whileDeleting = viewModel.uiState.value
    gate.complete(Unit)
    runCurrent()

    assertTrue(whileDeleting.isDeleting)
    assertEquals(listOf("notes"), images.deletedItems)
    assertNull(viewModel.uiState.value.deleteRequest)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertEquals(null, viewModel.uiState.value.deleteError)
  }

  @Test
  fun confirmingDeletesAFolderAndClosesTheDialog() = runTest {
    val viewModel = viewModel()
    openDialog(viewModel, folder)

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(listOf("maps"), images.deletedItems)
    assertNull(viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun confirmingASharedItemDeletesItOnceItsGroupsAreKnown() = runTest {
    val viewModel = viewModel()
    viewModel.onDeleteSelected(sharedFile)

    viewModel.confirmDelete()
    runCurrent()
    val beforeGroupsKnown = images.deletedItems.toList()
    viewModel.confirmDelete()
    runCurrent()

    assertEquals(emptyList<String>(), beforeGroupsKnown)
    assertEquals(listOf("hero"), images.deletedItems)
  }

  @Test
  fun cancellingClosesTheDialogWithoutDeleting() = runTest {
    val viewModel = viewModel()
    openDialog(viewModel, folder)

    viewModel.onDeleteDialogDismissed()
    runCurrent()

    assertNull(viewModel.uiState.value.deleteRequest)
    assertEquals(emptyList<String>(), images.deletedItems)
  }

  @Test
  fun closingTheDialogWhileItsGroupsLoadStopsTheRead() = runTest {
    val gate = CompletableDeferred<Unit>()
    groups.gate = gate
    val viewModel = viewModel()
    openDialog(viewModel, sharedFile)

    viewModel.onDeleteDialogDismissed()
    gate.complete(Unit)
    runCurrent()

    assertNull(viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun withoutAnOpenDialogClosingAndConfirmingDoNothing() = runTest {
    val viewModel = viewModel()

    viewModel.onDeleteDialogDismissed()
    viewModel.confirmDelete()
    runCurrent()

    assertNull(viewModel.uiState.value.deleteRequest)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertEquals(emptyList<String>(), images.deletedItems)
  }

  @Test
  fun cancellingIsIgnoredWhileTheDeleteRuns() = runTest {
    val viewModel = viewModel()
    images.deleteGate = CompletableDeferred()
    openDialog(viewModel, folder)
    viewModel.confirmDelete()
    runCurrent()

    viewModel.onDeleteDialogDismissed()

    assertEquals(DeleteRequest(folder, emptyList()), viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun selectingAnotherItemWhileTheDeleteRunsKeepsTheRunningRequest() = runTest {
    val viewModel = viewModel()
    images.deleteGate = CompletableDeferred()
    openDialog(viewModel, folder)
    viewModel.confirmDelete()
    runCurrent()

    openDialog(viewModel, unsharedFile)

    assertEquals(DeleteRequest(folder, emptyList()), viewModel.uiState.value.deleteRequest)
    assertTrue(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun aSecondConfirmWhileTheDeleteRunsDeletesOnce() = runTest {
    val viewModel = viewModel()
    images.deleteGate = CompletableDeferred()
    openDialog(viewModel, unsharedFile)

    viewModel.confirmDelete()
    runCurrent()
    viewModel.confirmDelete()
    runCurrent()

    assertEquals(listOf("notes"), images.deletedItems)
  }

  @Test
  fun aFailedDeleteKeepsTheDialogOpenWithTheError() = runTest {
    val viewModel = viewModel()
    images.deleteResult = Result.failure(WorkspaceException(WorkspaceError.DELETE_TOO_LARGE))
    openDialog(viewModel, folder)

    viewModel.confirmDelete()
    runCurrent()

    val state = viewModel.uiState.value
    assertEquals(DeleteRequest(folder, emptyList()), state.deleteRequest)
    assertEquals(WorkspaceError.DELETE_TOO_LARGE, state.deleteError)
    assertFalse(state.isDeleting)
  }

  @Test
  fun aFailureWithoutMessageShowsTheDefaultError() = runTest {
    val viewModel = viewModel()
    images.deleteResult = Result.failure(IllegalStateException())
    openDialog(viewModel, unsharedFile)

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(WorkspaceError.DELETE_ERROR, viewModel.uiState.value.deleteError)
  }

  @Test
  fun aFailureWithABlankMessageShowsTheDefaultError() = runTest {
    val viewModel = viewModel()
    images.deleteResult = Result.failure(IllegalStateException(" "))
    openDialog(viewModel, unsharedFile)

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(WorkspaceError.DELETE_ERROR, viewModel.uiState.value.deleteError)
  }

  @Test
  fun signingOutWhileTheDeleteRunsStopsItWithoutAnError() = runTest {
    val viewModel = viewModel()
    images.deleteGate = CompletableDeferred()
    openDialog(viewModel, unsharedFile)
    viewModel.confirmDelete()
    runCurrent()

    auth.currentUser.value = null
    runCurrent()

    val state = viewModel.uiState.value
    assertNull(state.deleteRequest)
    assertFalse(state.isDeleting)
    assertEquals(null, state.deleteError)
  }

  @Test
  fun anItemOfAnotherOwnerIsNeverDeleted() = runTest {
    val viewModel = viewModel()
    val theirs = unsharedFile.copy(ownerId = "player-b")
    openDialog(viewModel, theirs)

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(emptyList<String>(), images.deletedItems)
    assertEquals(
        WorkspaceError.DELETE_NOT_OWNER_ERROR,
        viewModel.uiState.value.deleteError,
    )
  }

  @Test
  fun reopeningTheDialogClearsThePreviousError() = runTest {
    val viewModel = viewModel()
    images.deleteResult = Result.failure(IllegalStateException("Refused."))
    openDialog(viewModel, unsharedFile)
    viewModel.confirmDelete()
    runCurrent()
    viewModel.onDeleteDialogDismissed()

    viewModel.onDeleteSelected(unsharedFile)

    assertEquals(null, viewModel.uiState.value.deleteError)
  }

  // ---- Offline: deleting needs the server

  @Test
  fun offlineTheDialogOpensButReadsNothingUntilOnline() = runTest {
    connectivity.online.value = false
    val viewModel = viewModel()
    groups.failure = IllegalStateException("must not be read offline")

    openDialog(viewModel, sharedFile)
    val offline = viewModel.uiState.value.deleteRequest
    groups.failure = null
    connectivity.online.value = true
    runCurrent()

    assertEquals(DeleteRequest(sharedFile, null), offline)
    assertEquals(
        DeleteRequest(sharedFile, listOf("The Sunken Crown", "Ashes of Ys")),
        viewModel.uiState.value.deleteRequest,
    )
  }

  @Test
  fun offlineAnUnsharedItemWaitsForTheConnectionToo() = runTest {
    connectivity.online.value = false
    val viewModel = viewModel()

    openDialog(viewModel, folder)
    val offline = viewModel.uiState.value.deleteRequest
    connectivity.online.value = true
    runCurrent()

    assertEquals(DeleteRequest(folder, null), offline)
    assertEquals(DeleteRequest(folder, emptyList()), viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun confirmingOfflineDeletesNothing() = runTest {
    connectivity.online.value = false
    val viewModel = viewModel()
    openDialog(viewModel, unsharedFile)

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(emptyList<String>(), images.deletedItems)
    assertEquals(DeleteRequest(unsharedFile, null), viewModel.uiState.value.deleteRequest)
  }

  @Test
  fun confirmingAfterTheConnectionDroppedFailsWithNeedsAConnection() = runTest {
    val viewModel = viewModel()
    openDialog(viewModel, unsharedFile)
    connectivity.online.value = false

    viewModel.confirmDelete()
    runCurrent()

    assertEquals(emptyList<String>(), images.deletedItems)
    assertEquals(WorkspaceError.OFFLINE, viewModel.uiState.value.deleteError)
    assertEquals(
        DeleteRequest(unsharedFile, emptyList()),
        viewModel.uiState.value.deleteRequest,
    )
  }

  @Test
  fun closingTheDialogOfflineStopsWaitingForTheConnection() = runTest {
    connectivity.online.value = false
    val viewModel = viewModel()
    openDialog(viewModel, sharedFile)

    viewModel.onDeleteDialogDismissed()
    connectivity.online.value = true
    runCurrent()

    assertNull(viewModel.uiState.value.deleteRequest)
  }

  private companion object {
    const val OWNER_ID = "player-a"
    const val CROWN_ID = "crown"
    const val ASHES_ID = "ashes"
  }
}
