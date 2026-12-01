// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.gm

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.filerepresentation.CharacterAction
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.filerepresentation.CharacterStat
import com.github.se.jdrnexus.model.filerepresentation.LoreFile
import com.github.se.jdrnexus.model.filerepresentation.LoreSection
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The group documents section of the GM game screen and its full-screen reader. */
@RunWith(AndroidJUnit4::class)
class GameScreenGMDocumentsTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val lore =
      GroupDocument(
          id = "lore",
          name = "Kingdom",
          type = DocumentType.TEXT,
          isHidden = false,
          lore = LoreFile("Kingdom", listOf(LoreSection("s1", "Origins", "Founded by dragons"))),
      )
  private val character =
      GroupDocument(
          id = "character",
          name = "Villain",
          type = DocumentType.CHARACTER,
          isHidden = true,
          character =
              CharacterFile(
                  name = "Villain",
                  stats = listOf(CharacterStat("str", "Strength", 14.0)),
                  actions = listOf(CharacterAction("curse", "Curse", "Weakens a hero")),
                  hp = CharacterHealthPoints(current = 7, max = 12),
              ),
      )
  private val unreadable = GroupDocument("bad", "Notes", DocumentType.TEXT, isHidden = false)

  private val state = mutableStateOf(GameViewModelGMUiState(groupDocuments = listOf(lore)))

  @Test
  fun anEmptyGroupShowsTheEmptyMessage() {
    setContent(GameViewModelGMUiState())

    scrollTo(C.Tag.game_gm_empty_documents).assertIsDisplayed()
  }

  @Test
  fun aLoadFailureShowsTheErrorAndRetries() {
    var retries = 0
    setContent(GameViewModelGMUiState(groupDocumentsLoadFailed = true), onRetry = { retries++ })

    scrollTo(C.Tag.game_gm_documents_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_documents_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun rowsShowTheTypeAndMarkOnlyHiddenSheets() {
    setContent(GameViewModelGMUiState(groupDocuments = listOf(character, lore)))

    scrollTo(C.Tag.gameGmDocument("lore")).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.game_gm_document_lore)).assertIsDisplayed()
    // The rows are clickable and merge their children, so the marks are in the unmerged tree.
    composeTestRule
        .onNodeWithTag(C.Tag.gameGmDocumentHidden("lore"), useUnmergedTree = true)
        .assertDoesNotExist()
    scrollTo(C.Tag.gameGmDocument("character")).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.game_gm_document_character)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.gameGmDocumentHidden("character"), useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun aLoreOpensInTheReaderAndTheCloseButtonReturnsToTheSameSpot() {
    setContent(state.value)

    open("lore")
    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertIsDisplayed()
    composeTestRule.onNodeWithText("Origins").assertIsDisplayed()
    composeTestRule.onNodeWithText("Founded by dragons").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).assertDoesNotExist()

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_close).performClick()

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertDoesNotExist()
    // The list is back where it was, with the documents section on screen.
    composeTestRule.onNodeWithTag(C.Tag.gameGmDocument("lore")).assertIsDisplayed()
  }

  @Test
  fun aCharacterOpensInTheReaderAndSystemBackClosesIt() {
    state.value = GameViewModelGMUiState(groupDocuments = listOf(character))
    setContent(state.value)

    open("character")
    composeTestRule.onNodeWithText(string(R.string.game_gm_document_hp, 7, 12)).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.game_gm_document_stat, "Strength", "14.0"))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Curse").assertIsDisplayed()
    composeTestRule.onNodeWithText("Weakens a hero").assertIsDisplayed()

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).assertIsDisplayed()
  }

  @Test
  fun anUnreadableSheetShowsAMessageInTheReader() {
    setContent(GameViewModelGMUiState(groupDocuments = listOf(unreadable)))

    open("bad")

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_unreadable).assertIsDisplayed()
  }

  @Test
  fun theOpenReaderFollowsChangesAndSaysWhenTheSheetLeavesTheGroup() {
    setContent(state.value)
    open("lore")

    state.value =
        GameViewModelGMUiState(
            groupDocuments = listOf(lore.copy(lore = lore.lore!!.copy(title = "Empire")))
        )
    composeTestRule.onNodeWithText("Empire").assertIsDisplayed()

    state.value = GameViewModelGMUiState()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_gone).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertIsDisplayed()
  }

  @Test
  fun aReaderReopenedBeforeTheSheetsLoadWaitsInsteadOfSayingTheSheetIsGone() {
    setContent(state.value)
    open("lore")

    // As after the app is restored: the sheet is still open but the sheets are loading again.
    // The clock is paused because an endless spinner never lets the test idle.
    composeTestRule.mainClock.autoAdvance = false
    state.value = GameViewModelGMUiState(isLoading = true)
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_loading).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_gone).assertDoesNotExist()
  }

  @Test
  fun aReaderReopenedWhenTheSheetsFailToLoadShowsTheErrorAndRetries() {
    var retries = 0
    setContent(state.value, onRetry = { retries++ })
    open("lore")

    state.value = GameViewModelGMUiState(groupDocumentsLoadFailed = true)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_documents_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_gone).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_documents_retry).performClick()
    assertEquals(1, retries)
  }

  @Test
  fun theOpenSheetSurvivesRotation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      SampleAppTheme(darkTheme = false) { GameScreenGMContent(uiState = state.value) }
    }
    open("lore")

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertIsDisplayed()
    composeTestRule.onNodeWithText("Origins").assertIsDisplayed()
  }

  /** Renders the screen from [state], starting from [initial], so tests can change it later. */
  private fun setContent(initial: GameViewModelGMUiState, onRetry: () -> Unit = {}) {
    state.value = initial
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(uiState = state.value, onRetryGroupDocuments = onRetry)
      }
    }
  }

  private fun open(id: String) {
    scrollTo(C.Tag.gameGmDocument(id)).performClick()
  }

  private fun scrollTo(tag: String) =
      composeTestRule.onNodeWithTag(C.Tag.game_gm_list).performScrollToNode(hasTestTag(tag)).let {
        composeTestRule.onNodeWithTag(tag)
      }

  private fun string(id: Int, vararg args: Any) = composeTestRule.activity.getString(id, *args)
}
