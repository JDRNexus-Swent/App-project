// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerVisibilityTest {

  /** An item placed in [GROUP] under [parent], owned by someone else unless [ownerId] is given. */
  private fun item(
      id: String,
      parent: String = GROUP,
      hidden: Boolean = false,
      ownerId: String = "other",
      type: DocumentType = DocumentType.TEXT,
  ) =
      JDRFile(
          id = id,
          ownerId = ownerId,
          type = type,
          sharedGroupsIds = listOf(GROUP),
          placements = mapOf(GROUP to Placement(parent, hidden)),
      )

  private fun folder(id: String, parent: String = GROUP, hidden: Boolean = false) =
      item(id, parent, hidden, type = DocumentType.FOLDER)

  /** Whether [PLAYER] sees [target] in a group made of [target] and [others]. */
  private fun sees(target: JDRFile, vararg others: JDRFile): Boolean =
      PlayerVisibility(listOf(target, *others), GROUP, PLAYER).canSee(target)

  @Test
  fun aVisibleItemInVisibleFoldersIsSeen() {
    val top = folder("top")
    val inside = folder("inside", parent = top.id)

    assertTrue(sees(item("file", parent = inside.id), top, inside))
  }

  @Test
  fun aHiddenItemOfSomeoneElseIsNotSeen() {
    assertFalse(sees(item("file", hidden = true)))
  }

  @Test
  fun aHiddenItemOfThePlayerIsSeen() {
    assertTrue(sees(item("file", hidden = true, ownerId = PLAYER)))
  }

  @Test
  fun anItemUnderAHiddenFolderAtAnyDepthIsNotSeen() {
    val hiddenTop = folder("top", hidden = true)
    val inside = folder("inside", parent = hiddenTop.id)

    assertFalse(sees(item("file", parent = inside.id), hiddenTop, inside))
  }

  @Test
  fun aHiddenFolderHoldingAnItemOfThePlayerDeepInsideIsSeen() {
    val hiddenTop = folder("top", hidden = true)
    val inside = folder("inside", parent = hiddenTop.id, hidden = true)
    val owned = item("owned", parent = inside.id, hidden = true, ownerId = PLAYER)

    assertTrue(sees(hiddenTop, inside, owned))
  }

  @Test
  fun aHiddenFolderHoldingOnlyItemsOfOthersIsNotSeen() {
    val hiddenTop = folder("top", hidden = true)

    assertFalse(sees(hiddenTop, item("file", parent = hiddenTop.id)))
  }

  @Test
  fun anItemNotPlacedInTheGroupIsNotSeenEvenByItsOwner() {
    val sharedWithoutPlacement = item("file", ownerId = PLAYER).copy(placements = emptyMap())
    val placedWithoutSharing = item("file", ownerId = PLAYER).copy(sharedGroupsIds = emptyList())

    assertFalse(sees(sharedWithoutPlacement))
    assertFalse(sees(placedWithoutSharing))
  }

  @Test
  fun anItemWhoseParentFolderIsMissingIsNotSeen() {
    assertFalse(sees(item("file", parent = "missing")))
  }

  @Test
  fun anItemWhoseParentIsNotAFolderIsNotSeen() {
    val notAFolder = item("not-a-folder")

    assertFalse(sees(item("file", parent = notAFolder.id), notAFolder))
  }

  @Test
  fun anItemWithABlankParentIsNotSeen() {
    assertFalse(sees(item("file", parent = "")))
  }

  @Test
  fun anItemOnACyclicFolderPathIsNotSeen() {
    val first = folder("first", parent = "second")
    val second = folder("second", parent = "first")

    assertFalse(sees(item("file", parent = first.id), first, second))
  }

  @Test
  fun aFolderOnACyclicPathHoldingNothingOfThePlayerIsNotSeen() {
    val first = folder("first", parent = "second", hidden = true)
    val second = folder("second", parent = "first", hidden = true)

    assertFalse(sees(first, second))
  }

  private companion object {
    const val GROUP = "group"
    const val PLAYER = "player"
  }
}
