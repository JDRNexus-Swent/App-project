// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests of the [SortOrderButton] and the [SortAndSearchActions] shared by the Group Workspace and
 * the Personal Space.
 */
@RunWith(AndroidJUnit4::class)
class SortOrderButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val selected = mutableListOf<FileSortOrder>()

  @Test
  fun menuIsClosedUntilTheButtonIsClicked() {
    setButton(FileSortOrder.TYPE)

    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption("TYPE")).assertDoesNotExist()

    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()

    composeTestRule.onNodeWithText("Name").assertIsDisplayed()
    composeTestRule.onNodeWithText("Name, folders first").assertIsDisplayed()
    composeTestRule.onNodeWithText("Type").assertIsDisplayed()
  }

  @Test
  fun onlyTheCurrentOrderIsChecked() {
    setButton(FileSortOrder.NAME_FOLDERS_FIRST)
    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()

    FileSortOrder.entries.forEach { order ->
      val check =
          composeTestRule.onNode(
              hasContentDescription("Selected") and
                  hasAnyAncestor(hasTestTag(C.Tag.sortOrderOption(order.name))),
              useUnmergedTree = true,
          )
      if (order == FileSortOrder.NAME_FOLDERS_FIRST) check.assertExists()
      else check.assertDoesNotExist()
    }
  }

  @Test
  fun choosingAnOrderPassesItOnAndClosesTheMenu() {
    setButton(FileSortOrder.TYPE)
    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()

    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption("NAME")).performClick()

    assertEquals(listOf(FileSortOrder.NAME), selected)
    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption("NAME")).assertDoesNotExist()
  }

  @Test
  fun openMenuStaysOpenAfterRecreation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      SampleAppTheme { SortOrderButton(FileSortOrder.TYPE, onSortOrderSelected = {}) }
    }
    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption("TYPE")).assertIsDisplayed()
  }

  @Test
  fun sortAndSearchActionsPassOnTheChosenOrderAndTheSearchClick() {
    var searches = 0
    composeTestRule.setContent {
      // A Row, like the actions slot of AppTopBar: alone, the two buttons would overlap.
      SampleAppTheme {
        Row {
          SortAndSearchActions(
              sortOrder = FileSortOrder.TYPE,
              onSortOrderSelected = { selected += it },
              onSearchClicked = { searches++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.search_open).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption("NAME")).performClick()

    assertEquals(1, searches)
    assertEquals(listOf(FileSortOrder.NAME), selected)
  }

  private fun setButton(sortOrder: FileSortOrder) {
    composeTestRule.setContent {
      SampleAppTheme { SortOrderButton(sortOrder, onSortOrderSelected = { selected += it }) }
    }
  }
}
