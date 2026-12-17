// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Serves the files placed in groups from memory, live: changing [files] re-emits every folder
 * listing and every followed file, as Firestore does when a file is shared or moved during a
 * session. While [files] is null, no listing has arrived yet. Only the group folder reads,
 * [getFileFlow] and [updateFile] are supported; [hasPendingWrites] returns false and every other
 * call fails the test.
 *
 * @property failure When set, every group folder read and every followed file fails with it.
 * @param updateResult What [updateFile] returns.
 * @param updateGate When set, [updateFile] waits for it before returning.
 */
class GroupFilesWorkspaceRepository(
    files: List<JDRFile> = emptyList(),
    var failure: Exception? = null,
    private val updateResult: Result<Unit> = Result.success(Unit),
    private val updateGate: CompletableDeferred<Unit>? = null,
) : WorkspaceRepository {
  val files = MutableStateFlow<List<JDRFile>?>(files)

  /** Every file [updateFile] received, in order, with the id, name and content of its edit. */
  val updatedFiles = mutableListOf<JDRFile>()

  override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> {
    failure?.let {
      return flow { throw it }
    }
    return files.filterNotNull().map { all ->
      all.filter { it.placements[groupId]?.folderId == folderId }
    }
  }

  override fun getNewUid(): String = error("Not used")

  override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
      error("Not used")

  override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
    updatedFiles += JDRFile(id = edit.id, name = edit.name, content = edit.content)
    updateGate?.await()
    return updateResult
  }

  override suspend fun deleteFile(fileId: String, waitForServer: Boolean): Result<List<JDRFile>> =
      error("Not used")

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

  /** Like Firestore: the file [fileId] as [files] holds it, or null once it is gone. */
  override fun getFileFlow(fileId: String): Flow<JDRFile?> {
    failure?.let {
      return flow { throw it }
    }
    return files.filterNotNull().map { all -> all.firstOrNull { it.id == fileId } }
  }

  override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
      error("Not used")
}

/** A file of [groupId] placed in [folderId] (the group root by default). */
fun groupFile(
    id: String,
    groupId: String,
    ownerId: String = "owner",
    folderId: String = groupId,
    isHidden: Boolean = false,
    type: DocumentType = DocumentType.TEXT,
    name: String = id,
    content: String = "",
) =
    JDRFile(
        id = id,
        name = name,
        ownerId = ownerId,
        sharedGroupsIds = listOf(groupId),
        placements = mapOf(groupId to Placement(folderId, isHidden)),
        type = type,
        content = content,
    )

/** A character sheet of [groupId] holding [character]. */
fun groupCharacterSheet(
    id: String,
    groupId: String,
    ownerId: String,
    character: CharacterFile,
    isHidden: Boolean = false,
) =
    groupFile(
        id = id,
        groupId = groupId,
        ownerId = ownerId,
        isHidden = isHidden,
        type = DocumentType.CHARACTER,
        name = "$id.sheet",
        content = JDRFileJsonCodec.serializeCharacter(character),
    )
