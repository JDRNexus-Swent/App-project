// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * A file placed in a group, found by [observeGroupFiles].
 *
 * @property file The file itself.
 * @property isHidden Whether players cannot see it in the group: the file is hidden there, or one
 *   of the group folders above it is.
 */
data class GroupFile(val file: JDRFile, val isHidden: Boolean)

/**
 * Emits every file of the group [groupId] that is not a folder, walking the group folders from the
 * group root through [WorkspaceRepository.getGroupFolderFiles], and emits again whenever one of
 * those folders changes.
 *
 * Without [includeHidden], hidden files and the content of hidden folders are left out, as players
 * see the group. With it, they are kept and marked with [GroupFile.isHidden], as the Game Master
 * sees the group.
 */
fun WorkspaceRepository.observeGroupFiles(
    groupId: String,
    includeHidden: Boolean = false,
): Flow<List<GroupFile>> = observeGroupFolder(groupId, groupId, includeHidden, parentHidden = false)

@OptIn(ExperimentalCoroutinesApi::class)
private fun WorkspaceRepository.observeGroupFolder(
    folderId: String,
    groupId: String,
    includeHidden: Boolean,
    parentHidden: Boolean,
): Flow<List<GroupFile>> =
    getGroupFolderFiles(folderId, groupId).flatMapLatest { children ->
      val kept =
          children
              // The group root can be listed among its own children: skip it to avoid a loop.
              .filter { it.id != folderId }
              .map { GroupFile(it, parentHidden || it.placements[groupId]?.isHidden == true) }
              .filter { includeHidden || !it.isHidden }
      val (folders, files) = kept.partition { it.file.isContainer() }
      if (folders.isEmpty()) flowOf(files)
      else
          combine(
              folders.map { observeGroupFolder(it.file.id, groupId, includeHidden, it.isHidden) }
          ) { nested ->
            files + nested.flatMap { it }
          }
    }
