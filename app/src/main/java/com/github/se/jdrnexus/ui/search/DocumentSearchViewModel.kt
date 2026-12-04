// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.model.personalSpace.GroupRepository
import com.github.se.jdrnexus.model.personalSpace.JDRFile
import com.github.se.jdrnexus.model.personalSpace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.personalSpace.WorkspaceRepository
import com.github.se.jdrnexus.model.personalSpace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.model.personalSpace.isContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Searches the names of every file type (folders, lore and characters) across the configured
 * workspace. Personal search recursively reads the signed-in user's folder tree; group search also
 * applies the workspace's membership and visibility rules before exposing results.
 *
 * A [groupRepository] is required when [scope] is [DocumentSearchScope.Group]. It is optional for
 * Personal Space search.
 */
class DocumentSearchViewModel(
    private val scope: DocumentSearchScope = DocumentSearchScope.Personal,
    private val repository: WorkspaceRepository = WorkspaceRepositoryProvider.repository,
    private val authRepository: AuthRepository = AuthRepositoryProvider.repository,
    private val groupRepository: GroupRepository? = null,
) : ViewModel(), DocumentSearchInterfaceVM {
  private val _uiState = MutableStateFlow(DocumentSearchUiState())
  override val uiState: StateFlow<DocumentSearchUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var requestId = 0L

  init {
    require((scope !is DocumentSearchScope.Group) || !scope.groupId.isBlank()) {
      "Group ID cannot be empty."
    }
  }

  override fun onQueryChanged(query: String) {
    searchJob?.cancel()
    val currentRequest = ++requestId
    val debounceMillis = 250L
    if (query.isBlank()) {
      _uiState.value = DocumentSearchUiState(query = query)
      return
    }

    _uiState.value = DocumentSearchUiState(query = query, status = DocumentSearchStatus.Loading)
    searchJob = viewModelScope.launch {
      try {
        delay(debounceMillis)
        val results = search(query.trim())
        if (currentRequest == requestId) {
          _uiState.update {
            it.copy(
                results = results,
                status =
                    if (results.isEmpty()) {
                      DocumentSearchStatus.NoResults
                    } else {
                      DocumentSearchStatus.Results
                    },
            )
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: SearchException) {
        if (currentRequest == requestId) {
          _uiState.update {
            it.copy(results = emptyList(), status = DocumentSearchStatus.Error(e.reason))
          }
        }
      } catch (e: Exception) {
        if (currentRequest == requestId) {
          _uiState.update {
            it.copy(
                results = emptyList(),
                status = DocumentSearchStatus.Error(SearchError.SEARCH_FAILED),
            )
          }
        }
      }
    }
  }

  override fun clearQuery() = onQueryChanged("")

  override fun retry() {
    val query = _uiState.value.query
    if (query.isNotBlank()) onQueryChanged(query)
  }

  private suspend fun search(query: String): List<DocumentSearchResult> {
    val uid =
        authRepository.authState.first()?.uid ?: throw SearchException(SearchError.NOT_SIGNED_IN)

    val documents =
        when (val searchScope = scope) {
          DocumentSearchScope.Personal -> collectPersonalDocuments(uid)
          is DocumentSearchScope.Group -> collectGroupDocuments(searchScope.groupId, uid)
        }

    return documents
        .asSequence()
        .filter { it.file.type in SEARCHABLE_TYPES }
        .filter { it.file.name.contains(query, ignoreCase = true) }
        .sortedWith(
            compareBy<DocumentSearchResult> { matchRank(it.file.name, query) }
                .thenBy { it.file.name.lowercase() }
                .thenBy { it.file.id }
        )
        .toList()
  }

  private fun matchRank(name: String, query: String): Int =
      when {
        name.equals(query, ignoreCase = true) -> 0
        name.startsWith(query, ignoreCase = true) -> 1
        name.split(Regex("\\s+")).any { it.startsWith(query, ignoreCase = true) } -> 2
        else -> 3
      }

  private suspend fun collectPersonalDocuments(ownerId: String): List<DocumentSearchResult> {
    // One read for the whole space, then the folders are walked in memory.
    val childrenByFolder = repository.fetchAllPersonalFiles(ownerId).groupBy { it.personalParentId }
    val documents = mutableListOf<DocumentSearchResult>()
    // Each pending folder carries the location of its children: the folders down to it.
    val pendingFolders = ArrayDeque<Pair<String, List<JDRFile>>>()
    val visitedFolderIds = mutableSetOf<String>()
    pendingFolders.addLast(PERSONAL_ROOT_ID to emptyList())

    while (pendingFolders.isNotEmpty()) {
      val (folderId, folders) = pendingFolders.removeFirst()
      childrenByFolder[folderId].orEmpty().forEach { item ->
        documents.add(DocumentSearchResult(item, folders))
        if (item.isContainer() && visitedFolderIds.add(item.id)) {
          pendingFolders.addLast(item.id to folders + item)
        }
      }
    }
    return documents
  }

  private suspend fun collectGroupDocuments(
      groupId: String,
      userId: String,
  ): List<DocumentSearchResult> {
    val groups = groupRepository ?: throw SearchException(SearchError.SEARCH_FAILED)
    val group = groups.getGroupFlow(groupId).first()
    val isGameMaster = group?.gameMasterId == userId
    val isPlayer = group?.participantIds?.contains(userId) == true
    if (group == null || (!isGameMaster && !isPlayer)) {
      throw SearchException(SearchError.GROUP_ACCESS_DENIED)
    }

    // One read for the whole group, then the folders are walked in memory from the group root.
    val childrenByFolder =
        repository
            .fetchAllGroupFiles(groupId)
            .filter { groupId in it.sharedGroupsIds }
            .groupBy { it.placements[groupId]?.folderId }
    val documentsById = linkedMapOf<String, JDRFile>()
    val pendingFolderIds = ArrayDeque<String>()
    val visitedFolderIds = mutableSetOf(groupId)
    pendingFolderIds.addLast(groupId)

    while (pendingFolderIds.isNotEmpty()) {
      childrenByFolder[pendingFolderIds.removeFirst()].orEmpty().forEach { item ->
        documentsById[item.id] = item
        if (item.isContainer() && visitedFolderIds.add(item.id)) {
          pendingFolderIds.addLast(item.id)
        }
      }
    }

    val files = documentsById.values.toList()
    val childrenByParent = files.groupBy { it.placements[groupId]?.folderId }
    val ownedDescendantMemo = mutableMapOf<String, Boolean>()

    fun hasOwnedDescendant(
        folderId: String,
        visiting: MutableSet<String> = mutableSetOf(),
    ): Boolean {
      ownedDescendantMemo[folderId]?.let {
        return it
      }
      if (!visiting.add(folderId)) return false

      val found =
          childrenByParent[folderId].orEmpty().any { child ->
            child.ownerId == userId ||
                (child.isContainer() && hasOwnedDescendant(child.id, visiting))
          }
      visiting.remove(folderId)
      ownedDescendantMemo[folderId] = found
      return found
    }

    val visibleFiles =
        if (isGameMaster) files
        else
            files.filter { item ->
              canPlayerSee(
                  item = item,
                  userId = userId,
                  groupId = groupId,
                  documentsById = documentsById,
                  hasOwnedDescendant = ::hasOwnedDescendant,
              )
            }

    return visibleFiles.map { item ->
      val parents = mutableListOf<JDRFile>()
      var parentId = item.placements[groupId]?.folderId
      val visited = mutableSetOf<String>()
      while (parentId != null && parentId != groupId && visited.add(parentId)) {
        val parent = documentsById[parentId] ?: break
        parents.add(parent)
        parentId = parent.placements[groupId]?.folderId
      }
      parents.reverse()
      DocumentSearchResult(item, parents)
    }
  }

  private fun canPlayerSee(
      item: JDRFile,
      userId: String,
      groupId: String,
      documentsById: Map<String, JDRFile>,
      hasOwnedDescendant: (String) -> Boolean,
  ): Boolean {
    if (groupId !in item.sharedGroupsIds) return false
    val placement = item.placements[groupId] ?: return false

    if (item.ownerId == userId) return true
    if (item.isContainer() && hasOwnedDescendant(item.id)) return true
    if (placement.isHidden) return false

    var parentId = placement.folderId
    val visited = mutableSetOf<String>()
    while (parentId != groupId) {
      if (parentId.isBlank() || !visited.add(parentId)) return false
      val parent = documentsById[parentId] ?: return false
      if (groupId !in parent.sharedGroupsIds) return false
      val parentPlacement = parent.placements[groupId] ?: return false
      if (!parent.isContainer() || parentPlacement.isHidden) return false
      parentId = parentPlacement.folderId
    }
    return true
  }

  private class SearchException(val reason: SearchError) : Exception()

  private companion object {
    /**
     * The types a result can have: each one opens from the search. A group root is the workspace
     * itself, and an image cannot be opened yet.
     */
    val SEARCHABLE_TYPES = setOf(DocumentType.FOLDER, DocumentType.TEXT, DocumentType.CHARACTER)
  }
}
