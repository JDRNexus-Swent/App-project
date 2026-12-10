// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

/**
 * What the player [playerId] may see in the workspace of the group [groupId], decided in memory
 * from [groupFiles], one read of the whole group workspace.
 *
 * A player sees an item placed in the group when they own it, when it is a folder holding one of
 * their items at any depth, or when neither it nor any folder above it is hidden. A broken or
 * cyclic folder path never grants access. The Game Master sees everything and does not need this.
 *
 * "Hidden" is a display preference, not a security boundary: hidden items are still downloaded by
 * every member.
 */
class PlayerVisibility(
    groupFiles: Collection<JDRFile>,
    private val groupId: String,
    private val playerId: String,
) {
  private val filesById = groupFiles.associateBy { it.id }
  private val childrenByFolder =
      groupFiles.filter { isPlacedInGroup(it) }.groupBy { it.placements.getValue(groupId).folderId }
  private val ownsSomethingInsideMemo = mutableMapOf<String, Boolean>()

  /** Whether the player may see [item]. */
  fun canSee(item: JDRFile): Boolean {
    if (!isPlacedInGroup(item)) return false
    if (item.ownerId == playerId) return true
    if (item.isContainer() && ownsSomethingInside(item.id)) return true
    return isOnVisiblePath(item)
  }

  /** Whether [item] is shared with the group and has a place in its workspace. */
  private fun isPlacedInGroup(item: JDRFile): Boolean =
      groupId in item.sharedGroupsIds && groupId in item.placements

  /** Whether the folder [folderId] holds an item of the player, at any depth. */
  private fun ownsSomethingInside(
      folderId: String,
      visiting: MutableSet<String> = mutableSetOf(),
  ): Boolean {
    ownsSomethingInsideMemo[folderId]?.let {
      return it
    }
    if (!visiting.add(folderId)) return false
    val found =
        childrenByFolder[folderId].orEmpty().any { child ->
          child.ownerId == playerId ||
              (child.isContainer() && ownsSomethingInside(child.id, visiting))
        }
    visiting.remove(folderId)
    ownsSomethingInsideMemo[folderId] = found
    return found
  }

  /** Whether neither [item] nor any folder between it and the group root is hidden. */
  private fun isOnVisiblePath(item: JDRFile): Boolean {
    val placement = item.placements.getValue(groupId)
    if (placement.isHidden) return false
    var parentId = placement.folderId
    val visited = mutableSetOf<String>()
    while (parentId != groupId) {
      if (parentId.isBlank() || !visited.add(parentId)) return false
      val parent = filesById[parentId] ?: return false
      if (!isPlacedInGroup(parent) || !parent.isContainer()) return false
      val parentPlacement = parent.placements.getValue(groupId)
      if (parentPlacement.isHidden) return false
      parentId = parentPlacement.folderId
    }
    return true
  }
}
