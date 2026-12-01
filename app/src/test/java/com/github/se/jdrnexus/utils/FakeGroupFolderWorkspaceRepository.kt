// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <noreply@openai.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.personalSpace.FileEdit
import com.github.se.jdrnexus.model.personalSpace.JDRFile
import com.github.se.jdrnexus.model.personalSpace.WorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/**
 * [WorkspaceRepository] serving group folders from memory, for the code that walks a group's
 * folders. Any call other than [getGroupFolderFiles] and [updateFile] fails the test.
 *
 * @param folderContents The children of each group folder, by folder id; change them through
 *   [folders] to emit an update. A folder not listed has no children.
 * @property failure When set, every folder read fails with it.
 * @param updateResult What [updateFile] returns.
 * @param updateGate When set, [updateFile] waits for it before returning.
 */
class FakeGroupFolderWorkspaceRepository(
    vararg folderContents: Pair<String, List<JDRFile>>,
    var failure: Exception? = null,
    private val updateResult: Result<Unit> = Result.success(Unit),
    private val updateGate: CompletableDeferred<Unit>? = null,
) : WorkspaceRepository by UnusedWorkspaceRepository {
  val folders = folderContents.associate { (id, files) -> id to MutableStateFlow(files) }
  val updatedFiles = mutableListOf<JDRFile>()

  override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> {
    failure?.let {
      return flow { throw it }
    }
    return folders[folderId] ?: MutableStateFlow(emptyList())
  }

  override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
    updatedFiles +=
        JDRFile(
            id = edit.id,
            name = edit.name,
            content = edit.content,
        )
    updateGate?.await()
    return updateResult
  }
}

/** [WorkspaceRepository] whose every call fails the test; delegate to it to override a few. */
object UnusedWorkspaceRepository : WorkspaceRepository {
  override fun getNewUid() = error("Not used")

  override suspend fun createFile(file: JDRFile, waitForServer: Boolean) = error("Not used")

  override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean) = error("Not used")

  override suspend fun deleteFile(fileId: String) = error("Not used")

  override suspend fun getFile(fileId: String) = error("Not used")

  override suspend fun removeItemFromGroup(itemId: String, groupId: String) = error("Not used")

  override suspend fun addItemToGroup(
      itemId: String,
      groupId: String,
      folderId: String,
      isHidden: Boolean,
      includeContent: Boolean,
  ) = error("Not used")

  override suspend fun hasPendingWrites(): Boolean = false

  override suspend fun setItemHidden(itemId: String, groupId: String, isHidden: Boolean) =
      error("Not used")

  override fun getFileFlow(fileId: String) = error("Not used")

  override fun getPersonalFolderFiles(folderId: String, ownerId: String) = error("Not used")

  override fun getGroupFolderFiles(folderId: String, groupId: String) = error("Not used")
}
