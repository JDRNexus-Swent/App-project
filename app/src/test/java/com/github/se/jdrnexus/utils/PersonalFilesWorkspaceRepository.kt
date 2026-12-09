// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Serves a Personal Space from memory, live: changing [files] re-emits every folder listing, as
 * Firestore does. Only the personal folder reads are supported; every other call fails the test.
 */
class PersonalFilesWorkspaceRepository(files: List<JDRFile> = emptyList()) : WorkspaceRepository {
  val files = MutableStateFlow(files)

  override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
      files.map { all ->
        all.filter { it.ownerId == ownerId && it.personalParentId == folderId }
      }

  override fun getNewUid(): String = error("Not used")

  override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
      error("Not used")

  override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> =
      error("Not used")

  override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> = error("Not used")

  override suspend fun getFile(fileId: String): Result<JDRFile?> = error("Not used")

  override suspend fun removeItemFromGroup(itemId: String, groupId: String): Result<Unit> =
      error("Not used")

  override suspend fun addItemToGroup(
      itemId: String,
      groupId: String,
      folderId: String,
      isHidden: Boolean,
      includeContent: Boolean,
  ): Result<Unit> = error("Not used")

  override suspend fun setItemHidden(
      itemId: String,
      groupId: String,
      isHidden: Boolean,
  ): Result<Unit> = error("Not used")

  override suspend fun hasPendingWrites(): Boolean = false

  override fun getFileFlow(fileId: String): Flow<JDRFile?> = error("Not used")

  override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
      error("Not used")
}
