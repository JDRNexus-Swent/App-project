// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

import java.text.Collator
import java.util.Locale

/** How the Personal space and the Group workspace order the files of the folder they show. */
enum class FileSortOrder {
  /** By name only, folders mixed with the other files. */
  NAME,

  /** Folders first, then the other files, each part by name. */
  NAME_FOLDERS_FIRST,

  /** Folders, then lore sheets, then character sheets, then images, each type by name. */
  TYPE,
}

/** Order used until the user picks one. */
val DEFAULT_FILE_SORT_ORDER = FileSortOrder.TYPE

/**
 * These files ordered by [order].
 *
 * Names are compared with a [Collator], so case is ignored and an accented letter comes right after
 * its plain letter ("e", "é", "f"). Files with the same name are ordered by id, so the list keeps
 * the same order every time the same files arrive.
 */
fun List<JDRFile>.sortedFor(order: FileSortOrder): List<JDRFile> {
  // A Collator is not thread-safe, so each call uses its own.
  // SECONDARY compares letters and accents but not case, so "Notes" and "notes" fall back to the
  // id.
  val collator = Collator.getInstance(Locale.ROOT).apply { strength = Collator.SECONDARY }
  val byName = compareBy<JDRFile, String>(collator) { it.name }.thenBy { it.id }
  val comparator =
      when (order) {
        FileSortOrder.NAME -> byName
        FileSortOrder.NAME_FOLDERS_FIRST ->
            compareBy<JDRFile> { if (it.isContainer()) 0 else 1 }.then(byName)
        FileSortOrder.TYPE -> compareBy<JDRFile> { it.type.sortRank() }.then(byName)
      }
  return sortedWith(comparator)
}

/** Place of this type in [FileSortOrder.TYPE]: containers, lore, characters, images. */
private fun DocumentType.sortRank(): Int =
    when (this) {
      DocumentType.FOLDER,
      DocumentType.GROUP_ROOT -> 0
      DocumentType.TEXT -> 1
      DocumentType.CHARACTER -> 2
      DocumentType.IMAGE -> 3
    }
