// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSortOrderTest {
  private val folderB = JDRFile("folder-b", "Bestiary", type = DocumentType.FOLDER)
  private val folderZ = JDRFile("folder-z", "Zones", type = DocumentType.FOLDER)
  private val loreA = JDRFile("lore-a", "Ancient gods", type = DocumentType.TEXT)
  private val loreY = JDRFile("lore-y", "Yggdrasil", type = DocumentType.TEXT)
  private val characterC = JDRFile("character-c", "Cassandra", type = DocumentType.CHARACTER)
  private val imageD = JDRFile("image-d", "Dungeon map", type = DocumentType.IMAGE)

  private val shuffled = listOf(imageD, folderZ, characterC, loreY, folderB, loreA)

  @Test
  fun defaultOrderIsByType() {
    assertEquals(FileSortOrder.TYPE, DEFAULT_FILE_SORT_ORDER)
  }

  @Test
  fun nameOrderMixesFoldersWithFiles() {
    assertEquals(
        listOf(loreA, folderB, characterC, imageD, loreY, folderZ),
        shuffled.sortedFor(FileSortOrder.NAME),
    )
  }

  @Test
  fun nameFoldersFirstPutsFoldersBeforeTheOtherFiles() {
    assertEquals(
        listOf(folderB, folderZ, loreA, characterC, imageD, loreY),
        shuffled.sortedFor(FileSortOrder.NAME_FOLDERS_FIRST),
    )
  }

  @Test
  fun typeOrderIsFoldersThenLoreThenCharactersThenImages() {
    assertEquals(
        listOf(folderB, folderZ, loreA, loreY, characterC, imageD),
        shuffled.sortedFor(FileSortOrder.TYPE),
    )
  }

  @Test
  fun groupRootsCountAsFolders() {
    val groupRoot = JDRFile("root", "Campaign", type = DocumentType.GROUP_ROOT)

    assertEquals(
        listOf(folderB, groupRoot, loreA),
        listOf(loreA, groupRoot, folderB).sortedFor(FileSortOrder.TYPE),
    )
    assertEquals(
        listOf(folderB, groupRoot, loreA),
        listOf(loreA, groupRoot, folderB).sortedFor(FileSortOrder.NAME_FOLDERS_FIRST),
    )
  }

  @Test
  fun caseIsIgnored() {
    val lower = JDRFile("1", "apple")
    val upper = JDRFile("2", "Banana")

    assertEquals(listOf(lower, upper), listOf(upper, lower).sortedFor(FileSortOrder.NAME))
  }

  @Test
  fun accentedLetterComesRightAfterItsPlainLetter() {
    val plain = JDRFile("1", "Ecole")
    val accented = JDRFile("2", "École")
    val next = JDRFile("3", "Fable")
    val before = JDRFile("4", "Dragon")

    assertEquals(
        listOf(before, plain, accented, next),
        listOf(next, accented, before, plain).sortedFor(FileSortOrder.NAME),
    )
  }

  @Test
  fun sameNamesAreOrderedById() {
    val first = JDRFile("a-id", "Notes")
    val second = JDRFile("b-id", "Notes")

    FileSortOrder.entries.forEach { order ->
      assertEquals(listOf(first, second), listOf(second, first).sortedFor(order))
    }
  }

  @Test
  fun namesDifferingOnlyInCaseAreOrderedById() {
    val lower = JDRFile("b-id", "notes")
    val upper = JDRFile("a-id", "Notes")

    FileSortOrder.entries.forEach { order ->
      assertEquals(listOf(upper, lower), listOf(lower, upper).sortedFor(order))
    }
  }

  @Test
  fun emptyListStaysEmpty() {
    FileSortOrder.entries.forEach { order ->
      assertEquals(emptyList<JDRFile>(), emptyList<JDRFile>().sortedFor(order))
    }
  }
}
