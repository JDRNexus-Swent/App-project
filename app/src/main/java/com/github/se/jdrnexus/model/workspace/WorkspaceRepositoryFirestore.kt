// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

import android.util.Log
import com.github.se.jdrnexus.model.firestore.safeFirestoreRequest
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class WorkspaceRepositoryFirestore(private val firestore: FirebaseFirestore) : WorkspaceRepository {
  companion object {
    internal const val COLLECTION_PATH = "documents"
    private const val MAX_LATE_PASSES = 3
    internal const val TAG = "WorkspaceRepository"

    /**
     * How long a personal-space write waits for the server's answer before it returns. Online the
     * answer comes well within this time, so errors such as NOT_FOUND are still returned. Offline
     * it never comes: the write is already in the local cache, and the call returns success.
     */
    internal const val SERVER_ACK_GRACE_MS = 500L

    /** How long a read waits for the server before it falls back to the local cache. */
    internal const val SERVER_READ_TIMEOUT_MS = 2_000L

    /** How long [hasPendingWrites] waits for the pending writes to sync before it answers. */
    internal const val PENDING_WRITES_CHECK_MS = 500L
  }

  private val collection = firestore.collection(COLLECTION_PATH)

  override fun getNewUid(): String {
    // Calling document() without arguments generates a new reference with a unique ID
    return collection.document().id
  }

  override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
      safeFirestoreRequest {
        awaitWrite(collection.document(file.id).set(file), waitForServer, "createFile(${file.id})")
      }

  override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> =
      safeFirestoreRequest {
        // Offline, an update of a document missing from the cache is only rejected (NOT_FOUND)
        // when it syncs; that rejection is logged by awaitLocalWrite.
        val write = collection.document(edit.id).update(edit.toMap())
        awaitWrite(write, waitForServer, "updateFile(${edit.id})")
      }

  override suspend fun deleteFile(
      fileId: String,
      waitForServer: Boolean,
  ): Result<List<JDRFile>> = safeFirestoreRequest {
    val file = getFile(fileId).getOrThrow() ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)
    if (!(file.type != DocumentType.GROUP_ROOT))
        throw WorkspaceException(WorkspaceError.CANNOT_DELETE_GROUP_ROOT)

    // A file has no content below it: nothing to unshare or reattach.
    if (!file.isContainer()) {
      awaitWrite(collection.document(fileId).delete(), waitForServer, "deleteFile($fileId)")
      return@safeFirestoreRequest listOf(file)
    }

    // The folder and its personal content are deleted, and leave every group they are in. Each
    // tree is read once from the server, not through the first values of listeners: those can
    // come from the local cache alone, which would miss items of other members and leave them
    // placed in a deleted folder.
    // TODO(offline): offline, the reads below come from the local cache only. Content that was
    //  never loaded on this device is missing from them, so it is neither deleted nor reattached.
    val personalContent = fetchAllPersonalFiles(file.ownerId).groupBy { it.personalParentId }
    val deleted = subtreeOf(file) { personalContent[it.id].orEmpty() }
    val deletedIds = deleted.map { it.id }.toSet()
    val groupContent = mutableMapOf<String, Map<String?, List<JDRFile>>>()
    val removals =
        planDeletion(
            deleted,
            isParentHidden = { folderId, groupId -> isHiddenIn(folderId, groupId) },
            childrenOf = { folder, groupId ->
              groupContent
                  .getOrPut(groupId) {
                    fetchAllGroupFiles(groupId).groupBy { it.placements[groupId]?.folderId }
                  }[folder.id]
                  .orEmpty()
            },
        )

    // Files that are deleted anyway do not need an update.
    val writes =
        deleted.size +
            removals.values.sumOf { removal ->
              removal.leaving.count { it.id !in deletedIds } + removal.reattached.size
            }
    if (!(writes <= MAX_BATCH_WRITES)) throw WorkspaceException(WorkspaceError.DELETE_TOO_LARGE)

    val batch = firestore.batch()
    deleted.forEach { batch.delete(collection.document(it.id)) }
    removals.forEach { (groupId, removal) ->
      removal.leaving
          .filter { it.id !in deletedIds }
          .forEach { batch.update(collection.document(it.id), removePlacementUpdate(groupId)) }
      removal.reattached.forEach {
        batch.update(
            collection.document(it.id),
            addPlacementUpdate(groupId, it.folderId, it.isHidden),
        )
      }
    }
    awaitWrite(batch.commit(), waitForServer, "deleteFile($fileId)")
    deleted
  }

  // toObject is null for a missing document.
  override suspend fun getFile(fileId: String): Result<JDRFile?> = safeFirestoreRequest {
    getWithCacheFallback(collection.document(fileId)).toObject(JDRFile::class.java)
  }

  override suspend fun removeItemFromGroup(
      itemId: String,
      groupId: String,
  ): Result<Unit> = safeFirestoreRequest {
    if (!(itemId.isNotBlank())) throw WorkspaceException(WorkspaceError.ITEM_ID_REQUIRED)
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }

    val root = getFile(itemId).getOrThrow() ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)
    if (!(root.type != DocumentType.GROUP_ROOT))
        throw WorkspaceException(WorkspaceError.CANNOT_REMOVE_GROUP_ROOT)
    val placement =
        (root.placements[groupId] ?: throw WorkspaceException(WorkspaceError.NO_GROUP_PLACEMENT))

    val parentHidden = isHiddenIn(placement.folderId, groupId)

    // A folder's subtree comes from one read of the whole group, not one read per folder.
    val childrenByFolder =
        if (root.isContainer()) {
          fetchAllGroupFiles(groupId).groupBy { it.placements[groupId]?.folderId }
        } else {
          emptyMap()
        }
    val removal = planRemoval(root, groupId, parentHidden) { childrenByFolder[it.id].orEmpty() }
    if (!(removal.leaving.size + removal.reattached.size <= MAX_BATCH_WRITES))
        throw WorkspaceException(WorkspaceError.UPDATE_TOO_LARGE)

    val batch = firestore.batch()
    removal.leaving.forEach {
      batch.update(collection.document(it.id), removePlacementUpdate(groupId))
    }
    removal.reattached.forEach {
      batch.update(
          collection.document(it.id),
          addPlacementUpdate(groupId, it.folderId, it.isHidden),
      )
    }
    batch.commit().await()
  }

  override suspend fun addItemToGroup(
      itemId: String,
      groupId: String,
      folderId: String,
      isHidden: Boolean,
      includeContent: Boolean,
  ): Result<Unit> = safeFirestoreRequest {
    if (!(itemId.isNotBlank())) throw WorkspaceException(WorkspaceError.ITEM_ID_REQUIRED)
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }
    require(folderId.isNotBlank()) { "Folder ID cannot be empty." }

    val item = getFile(itemId).getOrThrow() ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)
    if (!(item.type != DocumentType.GROUP_ROOT))
        throw WorkspaceException(WorkspaceError.CANNOT_ADD_GROUP_ROOT)

    // Pre-calculate the personal subtree. This doesn't depend on group visibility.
    val subtree =
        if (includeContent && item.isContainer()) collectPersonalSubtree(item) else emptyList()

    firestore
        .runTransaction { transaction ->
          val currentItem =
              transaction.get(collection.document(itemId)).toObject(JDRFile::class.java)
                  ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)
          if (!(groupId !in currentItem.sharedGroupsIds))
              throw WorkspaceException(WorkspaceError.ALREADY_SHARED)
          val destinationSnapshot = transaction.get(collection.document(folderId))
          val destination =
              destinationSnapshot.toObject(JDRFile::class.java)
                  ?: throw WorkspaceException(WorkspaceError.DESTINATION_MISSING)

          if (!(destination.isContainer()))
              throw WorkspaceException(WorkspaceError.DESTINATION_NOT_FOLDER)
          if (!(groupId in destination.sharedGroupsIds))
              throw WorkspaceException(WorkspaceError.DESTINATION_WRONG_GROUP)

          // Something added inside a hidden folder is hidden too. The group root has no placement.
          val destinationHidden = destination.placements[groupId]?.isHidden == true

          val additions =
              if (includeContent && item.isContainer()) {
                planAddition(
                    subtree = subtree,
                    groupId = groupId,
                    destinationFolderId = folderId,
                    hideNew = isHidden,
                    destinationHidden = destinationHidden,
                )
              } else {
                listOf(GroupPlacement(itemId, folderId, isHidden || destinationHidden))
              }
          if (!(additions.size <= MAX_BATCH_WRITES))
              throw WorkspaceException(WorkspaceError.ADD_TOO_LARGE)

          additions.forEach {
            transaction.update(
                collection.document(it.id),
                addPlacementUpdate(groupId, it.folderId, it.isHidden),
            )
          }
        }
        .await()
  }

  override suspend fun setItemHidden(
      itemId: String,
      groupId: String,
      isHidden: Boolean,
  ): Result<Unit> = safeFirestoreRequest {
    if (!(itemId.isNotBlank())) throw WorkspaceException(WorkspaceError.ITEM_ID_REQUIRED)
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }

    val item = getFile(itemId).getOrThrow() ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)
    if (!(item.type != DocumentType.GROUP_ROOT))
        throw WorkspaceException(WorkspaceError.CANNOT_HIDE_GROUP_ROOT)
    // Pre-calculate the group subtree if we're hiding, because it needs queries
    val subtree = if (isHidden) collectGroupSubtree(item, groupId) else emptyList()

    firestore
        .runTransaction { transaction ->
          val currentItemSnapshot = transaction.get(collection.document(itemId))
          val currentItem =
              currentItemSnapshot.toObject(JDRFile::class.java)
                  ?: throw WorkspaceException(WorkspaceError.ITEM_MISSING)

          val currentPlacement =
              currentItem.placements[groupId]
                  ?: throw WorkspaceException(WorkspaceError.NO_GROUP_PLACEMENT)

          if (currentPlacement.isHidden == isHidden) return@runTransaction

          val itemsToUpdate =
              if (isHidden) {
                // Hiding a folder hides everything inside it, otherwise a player could see files
                // whose folder is hidden.
                subtree.filter { it.placements[groupId]?.isHidden != true }
              } else {
                // Revealing only reveals this item, and only if the folder holding it is visible.
                if (currentPlacement.folderId != groupId) {
                  val parentSnapshot =
                      transaction.get(collection.document(currentPlacement.folderId))
                  val parent =
                      parentSnapshot.toObject(JDRFile::class.java)
                          ?: throw WorkspaceException(WorkspaceError.PLACEMENT_MISSING)
                  if (!(parent.placements[groupId]?.isHidden != true))
                      throw WorkspaceException(WorkspaceError.PARENT_HIDDEN)
                }
                listOf(currentItem)
              }

          if (!(itemsToUpdate.size <= MAX_BATCH_WRITES))
              throw WorkspaceException(WorkspaceError.UPDATE_TOO_LARGE)

          itemsToUpdate.forEach {
            transaction.update(collection.document(it.id), hiddenUpdate(groupId, isHidden))
          }
        }
        .await()
    if (isHidden) {
      try {
        hideLateAdditions(item, groupId)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        throw WorkspaceException(WorkspaceError.HIDE_INCOMPLETE, e)
      }
    }
  }

  /**
   * Waits for [write]: until the server answers when [waitForServer] is true, so its refusal is
   * always thrown, and otherwise as [awaitLocalWrite] does.
   */
  private suspend fun awaitWrite(write: Task<Void>, waitForServer: Boolean, operation: String) {
    if (waitForServer) write.await() else awaitLocalWrite(write, operation)
  }

  /**
   * Waits for [write] until the server answers or [SERVER_ACK_GRACE_MS] has passed, whichever comes
   * first. A Firestore write is applied to the local cache as soon as it is made, but its Task only
   * completes when the server acknowledges it, which never happens offline.
   * - The server answers in time (online): a rejection is thrown, as when the Task was awaited.
   * - It does not (offline, or a slow network): the call returns, and Firestore syncs the write
   *   when the device reconnects. A later rejection (e.g. by the security rules) is logged, since
   *   the caller already has its result.
   *
   * Trade-off: on a slow but working connection, an answer that takes longer than the limit is
   * treated like offline, so a refusal only reaches the log and the change disappears from the
   * cache. This is accepted for the personal space, where the user writes their own documents and
   * the rules rarely refuse. The Group Workspace, which only works online and where membership can
   * change, does not use this: it passes `waitForServer = true` and always gets the answer, as does
   * deleting an item (`ImageRepository.deleteItemAndPictures`), which only works online.
   */
  private suspend fun awaitLocalWrite(write: Task<Void>, operation: String) {
    val answered =
        withTimeoutOrNull(SERVER_ACK_GRACE_MS) {
          write.await()
          true
        }
    if (answered == null) {
      write.addOnFailureListener { e -> Log.e(TAG, "$operation was rejected when syncing", e) }
    }
  }

  /**
   * Reads [document] from the default source, which already serves the local cache once the server
   * is known to be unreachable. If the server has not answered within [SERVER_READ_TIMEOUT_MS] (a
   * slow connection, or one lost but not yet detected), the local cache answers when it has the
   * document; otherwise the read keeps waiting for the default source, so a slow network never
   * turns into a failure. Offline, a document that is not in the cache, or was deleted on this
   * device, fails with UNAVAILABLE: only the server can say it does not exist.
   */
  private suspend fun getWithCacheFallback(document: DocumentReference): DocumentSnapshot {
    val fromDefaultSource = document.get()
    withTimeoutOrNull(SERVER_READ_TIMEOUT_MS) { fromDefaultSource.await() }
        ?.let {
          return it
        }
    val cached =
        try {
          document.get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
          // Not in the cache: only the default source can answer.
          if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
          null
        }
    return cached ?: fromDefaultSource.await()
  }

  override suspend fun hasPendingWrites(): Boolean =
      try {
        withTimeoutOrNull(PENDING_WRITES_CHECK_MS) {
          firestore.waitForPendingWrites().await()
          false
        } ?: true
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        // The writes could not be confirmed as synced (e.g. the user changed): warn.
        Log.w(TAG, "Could not check the pending writes", e)
        true
      }

  /** Targeted write that changes only the visibility of a file in [groupId]. */
  private fun hiddenUpdate(groupId: String, isHidden: Boolean): Map<String, Any> =
      mapOf("$FIELD_PLACEMENTS.$groupId.isHidden" to isHidden)

  /** Whether [folderId] is hidden in [groupId]. The group root has no placement, so never. */
  private suspend fun isHiddenIn(folderId: String, groupId: String): Boolean =
      folderId != groupId &&
          getFile(folderId).getOrThrow()?.placements?.get(groupId)?.isHidden == true

  /** [root] and everything below it in its owner's personal space. */
  private suspend fun collectPersonalSubtree(root: JDRFile): List<JDRFile> =
      subtreeOf(root) { getPersonalFolderFiles(it.id, root.ownerId).first() }

  /** [root] and everything below it in the folder tree of [groupId], read with one query. */
  private suspend fun collectGroupSubtree(root: JDRFile, groupId: String): List<JDRFile> {
    val allGroupFiles = fetchAllGroupFiles(groupId)
    return subtreeOf(root) { folder ->
      allGroupFiles.filter { it.placements[groupId]?.folderId == folder.id }
    }
  }

  /**
   * Hides what was added to the subtree of [root] while it was being hidden. Once [root] is hidden,
   * new additions inherit the hidden state, so a few passes are enough to catch what was missed.
   */
  internal suspend fun hideLateAdditions(root: JDRFile, groupId: String) {
    repeat(MAX_LATE_PASSES) {
      val stillVisible =
          collectGroupSubtree(root, groupId).filter { it.placements[groupId]?.isHidden != true }
      if (stillVisible.isEmpty()) return
      if (!(stillVisible.size <= MAX_BATCH_WRITES))
          throw WorkspaceException(WorkspaceError.UPDATE_TOO_LARGE)
      val batch = firestore.batch()
      stillVisible.forEach { batch.update(collection.document(it.id), hiddenUpdate(groupId, true)) }
      batch.commit().await()
    }
  }

  override fun getFileFlow(fileId: String): Flow<JDRFile?> = callbackFlow {
    // callbackFlow bridges Firestore's callback API with Kotlin Coroutines Flow.
    // It allows us to emit values asynchronously whenever Firestore triggers an update.
    val listenerRegistration =
        // addSnapshotListener acts like a live connection (similar to a web socket).
        // It triggers immediately with the current state, and then again every time the document
        // changes in the DB.
        collection.document(fileId).addSnapshotListener { snapshot, error ->
          if (error != null) {
            // If an error occurs (e.g., permission denied), we close the Flow with the error.
            close(error)
            // Return from the listener callback so we don't process a null snapshot.
            return@addSnapshotListener
          }
          if (snapshot != null) {
            // trySend safely pushes the newly updated document into the Flow for observers to
            // collect.
            trySend(snapshot.toObject(JDRFile::class.java))
          } else {
            // If the document doesn't exist or was deleted, we emit null.
            trySend(null)
          }
        }

    // awaitClose suspends the coroutine until the Flow collector stops collecting (e.g., ViewModel
    // is cleared).
    // It is CRITICAL to remove the listener here to prevent memory leaks and unnecessary network
    // usage.
    awaitClose { listenerRegistration.remove() }
  }

  /**
   * Helper function to observe a Firestore query and emit a list of [JDRFile]s.
   *
   * @param query The Firestore query to observe.
   * @param filterCondition An optional condition to filter the parsed [JDRFile]s.
   * @param sortCondition An optional block to sort the parsed [JDRFile]s.
   * @param errorMessageContext A string describing the context of the query for error logging.
   */
  private fun observeFilesQuery(
      query: Query,
      errorMessageContext: String,
      filterCondition: (JDRFile) -> Boolean = { true },
      sortCondition: (MutableList<JDRFile>) -> Unit = {},
  ): Flow<List<JDRFile>> = callbackFlow {
    val listenerRegistration = query.addSnapshotListener { snapshot, error ->
      if (error != null) {
        close(error)
        return@addSnapshotListener
      }

      if (snapshot != null) {
        trySend(snapshot.toFiles(errorMessageContext, filterCondition, sortCondition))
      }
    }
    awaitClose { listenerRegistration.remove() }
  }

  /**
   * The [JDRFile]s of this snapshot that match [filterCondition], sorted by [sortCondition]. A
   * document that cannot be deserialized is logged and skipped.
   */
  private fun QuerySnapshot.toFiles(
      errorMessageContext: String,
      filterCondition: (JDRFile) -> Boolean = { true },
      sortCondition: (MutableList<JDRFile>) -> Unit = {},
  ): List<JDRFile> {
    val files = mutableListOf<JDRFile>()
    for (document in documents) {
      try {
        val file = document.toObject(JDRFile::class.java)
        if (file != null && filterCondition(file)) {
          files.add(file)
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error in the deserialization of $errorMessageContext doc ${document.id}", e)
      }
    }
    sortCondition(files)
    return files
  }

  /**
   * Runs [query] once from the default source: the server while it is reachable, the local cache
   * once Firestore knows it is not.
   *
   * Unlike [getWithCacheFallback], a slow server is never replaced by the cache after a timeout: a
   * cached document is complete, but a cached query result can lack the documents this device has
   * never read, so it would silently miss some. A connection lost but not yet detected therefore
   * waits until Firestore notices it (a few seconds) before the cache answers.
   */
  private suspend fun getQueryOnce(query: Query): QuerySnapshot = query.get().await()

  private fun personalFolderQuery(folderId: String, ownerId: String): Query =
      collection.whereEqualTo("ownerId", ownerId).whereEqualTo("personalParentId", folderId)

  private fun groupFolderQuery(folderId: String, groupId: String): Query =
      collection
          .whereArrayContains(FIELD_SHARED_GROUPS_IDS, groupId)
          .whereEqualTo("$FIELD_PLACEMENTS.$groupId.folderId", folderId)

  private val notGroupRoot: (JDRFile) -> Boolean = { it.type != DocumentType.GROUP_ROOT }

  private val byLowercaseName: (MutableList<JDRFile>) -> Unit = {
    it.sortBy { file -> file.name.lowercase() }
  }

  override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
      observeFilesQuery(
          query = personalFolderQuery(folderId, ownerId),
          errorMessageContext = "personal folder",
          filterCondition = notGroupRoot,
      )

  override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
      observeFilesQuery(
          query = groupFolderQuery(folderId, groupId),
          errorMessageContext = "group folder",
          sortCondition = byLowercaseName,
      )

  override suspend fun fetchAllPersonalFiles(ownerId: String): List<JDRFile> =
      getQueryOnce(collection.whereEqualTo("ownerId", ownerId))
          .toFiles("personal space", filterCondition = notGroupRoot)

  override suspend fun fetchAllGroupFiles(groupId: String): List<JDRFile> =
      getQueryOnce(collection.whereArrayContains(FIELD_SHARED_GROUPS_IDS, groupId))
          .toFiles("group", sortCondition = byLowercaseName)
}
