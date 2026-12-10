// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepositoryProvider
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditFileCharacterTests {
  @get:Rule val composeTestRule = createComposeRule()

  val timeOutConstant = 1000L

  @Test
  fun preservesDecimalPointWhileTypingStatValue() {
    val file =
        JDRFile(
            id = "decimal-character",
            name = "Decimal Test",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Decimal Test","stats":[{"statID":"decimal-stat","name":"Decimal stat","value":2}],"actions":[],"hp":{"current":10,"max":10}}}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    val valueField = composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("decimal-stat"))
    valueField.performTextClearance()
    valueField.performTextInput("1.")
    valueField.assertTextEquals("Value", "1.")
    assertEquals(1.0, viewModel.uiState.value.character!!.stats.single().value, 0.0)

    valueField.performTextInput("5")
    valueField.assertTextEquals("Value", "1.5")
    assertEquals(1.5, viewModel.uiState.value.character!!.stats.single().value, 0.0)
  }

  @Test
  fun displaysAndEditsCharacterHp() {
    val file =
        JDRFile(
            id = "hp-character",
            name = "HP Test",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"HP Test","stats":[],"actions":[],"hp":{"current":15,"max":20}}}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    val currentHpField = composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp)
    val maxHpField = composeTestRule.onNodeWithTag(C.Tag.edit_character_max_hp)

    currentHpField.assertIsDisplayed()
    maxHpField.assertIsDisplayed()
    currentHpField.assertTextEquals("Current HP", "15")
    maxHpField.assertTextEquals("Max HP", "20")

    currentHpField.performTextClearance()
    currentHpField.performTextInput("18")
    assertEquals(18, viewModel.uiState.value.character!!.hp.current)

    maxHpField.performTextClearance()
    maxHpField.performTextInput("25")
    assertEquals(25, viewModel.uiState.value.character!!.hp.max)
  }

  @Test
  fun editsAddsRemovesAndSavesCharacterStatsAndActions() {
    val file =
        JDRFile(
            id = "character-1",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[{"statID":"strength","name":"Strength","value":16},{"statID":"dexterity","name":"Dexterity","value":12}],"actions":[{"actionID":"longbow","name":"Longbow","description":"Ranged attack"}],"hp":{"current":18,"max":24}}}""",
        )
    val updateGate = CompletableDeferred<Unit>()
    val repository = FakeWorkspaceRepository(file, updateGate)
    val viewModel =
        EditFileViewModel(
            repository,
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    var backClicked = false
    var savedClicked = false
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(
          viewModel = viewModel,
          onBack = { backClicked = true },
          onSaved = { savedClicked = true },
      )
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_character_stats).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("actions-heading")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_actions).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("character-name")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).performTextInput("Elara Starwhisper")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performTextInput("20")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_max_hp).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_max_hp).performTextInput("30")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("stat-strength")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName("strength")).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatName("strength"))
        .performTextInput("Wisdom")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("strength")).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("strength")).performTextInput("18")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("action-longbow")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterActionName("longbow")).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterActionName("longbow"))
        .performTextInput("Arcane Longbow")
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterActionDescription("longbow"))
        .performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterActionDescription("longbow"))
        .performTextInput("A magic shot")

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_name).performTextInput("Perception")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextInput("14")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_list)
        .performScrollToKey("stat-${viewModel.uiState.value.character!!.stats.last().statID}")
    composeTestRule.onNodeWithText("Perception").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_stat_name)
        .performTextInput("Intelligence")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextInput("15")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_list)
        .performScrollToKey("stat-${viewModel.uiState.value.character!!.stats.last().statID}")
    composeTestRule.onNodeWithText("Intelligence").assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-action")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_name)
        .performTextInput("Hunter's Mark")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_description)
        .performTextInput("Mark a target")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_action)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_list)
        .performScrollToKey("action-${viewModel.uiState.value.character!!.actions.last().actionID}")
    composeTestRule.onNodeWithText("Hunter's Mark").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-action")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_name)
        .performTextInput("Healing Word")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_description)
        .performTextInput("Restore hit points")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_action)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_list)
        .performScrollToKey("action-${viewModel.uiState.value.character!!.actions.last().actionID}")
    composeTestRule.onNodeWithText("Healing Word").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("stat-dexterity")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterRemoveStat("dexterity")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("action-longbow")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterRemoveAction("longbow")).performClick()
    composeTestRule.onNodeWithText("Dexterity").assertIsNotDisplayed()
    composeTestRule.onNodeWithText("Arcane Longbow").assertIsNotDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_save).performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      repository.updatedFiles.isNotEmpty()
    }
    assertEquals(false, savedClicked)
    updateGate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.isSaved && savedClicked
    }

    val saved = viewModel.uiState.value.character!!
    assertEquals("Elara Starwhisper", saved.name)
    assertEquals(20, saved.hp.current)
    assertEquals(30, saved.hp.max)
    assertEquals(listOf("Wisdom", "Perception", "Intelligence"), saved.stats.map { it.name })
    assertEquals(listOf(18.0, 14.0, 15.0), saved.stats.map { it.value })
    assertEquals(listOf("Hunter's Mark", "Healing Word"), saved.actions.map { it.name })
    assertEquals(
        listOf("Mark a target", "Restore hit points"),
        saved.actions.map { it.description },
    )

    composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).performClick()
    assertEquals(true, backClicked)
  }

  @Test
  fun displaysErrorStateWhenCharacterIsNullAndAllowsBackNavigation() {
    val file =
        JDRFile(
            id = "character-1",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content = "{}",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    var backClicked = false
    viewModel.loadFile("non-existent-id")
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      !viewModel.uiState.value.isLoading
    }

    composeTestRule.setContent {
      EditFileCharacter(
          viewModel = viewModel,
          onBack = { backClicked = true },
          onSaved = {},
      )
    }

    composeTestRule.onNodeWithText("File not found.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).performClick()
    assertEquals(true, backClicked)
  }

  @Test
  fun displaysLoadingStateWhenFileIsLoading() {
    val file =
        JDRFile(
            id = "character-1",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content = "{}",
        )
    val loadGate = CompletableDeferred<Unit>()
    val repository = FakeWorkspaceRepository(file, loadGate = loadGate)
    val viewModel =
        EditFileViewModel(
            repository,
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile("character-1")

    composeTestRule.setContent {
      EditFileCharacter(
          viewModel = viewModel,
          onBack = {},
          onSaved = {},
      )
    }

    composeTestRule.onNodeWithText("Loading character…").assertIsDisplayed()
    loadGate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      !viewModel.uiState.value.isLoading
    }
  }

  @Test
  fun displaysSaveErrorMessage() {
    val file =
        JDRFile(
            id = "character-save-error",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[],"actions":[],"hp":{"current":18,"max":24}}}""",
        )
    val errorMessage = "Unable to save character."
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file, updateError = errorMessage),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_save).performClick()
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.error == errorMessage
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("error")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_error).assertTextEquals(errorMessage)
  }

  @Test
  fun keepsNewStatAndActionDraftsWhenEntriesAreInvalid() {
    val file =
        JDRFile(
            id = "character-invalid-new-entry",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[],"actions":[],"hp":{"current":18,"max":24}}}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextInput("14")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()
    assertEquals(0, viewModel.uiState.value.character!!.stats.size)
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_NAME_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_name).performTextInput("Stealth")
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_NAME_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextInput("invalid")
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_VALUE_ERROR).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()
    assertEquals(0, viewModel.uiState.value.character!!.stats.size)
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_stat_name)
        .assertTextEquals("New stat name", "Stealth")
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_VALUE_ERROR).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_stat_value).performTextInput("14")
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_VALUE_ERROR).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()
    assertEquals("Stealth", viewModel.uiState.value.character!!.stats.single().name)
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_NAME_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_VALUE_ERROR).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_stat_name)
        .assertTextEquals("New stat name", "")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_stat_value)
        .assertTextEquals("New stat value", "")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-action")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_name)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_action)
        .performScrollTo()
        .performClick()
    assertEquals(0, viewModel.uiState.value.character!!.actions.size)
    composeTestRule.onNodeWithText(EditFileViewModel.ACTION_NAME_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_new_action_name).performTextInput("Guard")
    composeTestRule.onNodeWithText(EditFileViewModel.ACTION_NAME_ERROR).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_new_action_description)
        .performTextInput("Protect an ally")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_action)
        .performScrollTo()
        .performClick()
    assertEquals("Guard", viewModel.uiState.value.character!!.actions.single().name)
    composeTestRule.onNodeWithText(EditFileViewModel.ACTION_NAME_ERROR).assertDoesNotExist()
  }

  @Test
  fun showsNameAndValueErrorsWhenAddingStatWithEmptyFields() {
    val file =
        JDRFile(
            id = "character-empty-stat",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[],"actions":[],"hp":{"current":18,"max":24}}}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .performScrollTo()
        .performClick()

    composeTestRule.onNodeWithText(EditFileViewModel.STAT_NAME_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithText(EditFileViewModel.STAT_VALUE_ERROR).assertIsDisplayed()
    assertEquals(
        mapOf(
            EditFileField.NewCharacterStatName to EditFileViewModel.STAT_NAME_ERROR,
            EditFileField.NewCharacterStatValue to EditFileViewModel.STAT_VALUE_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )
  }

  private fun setUpCharacterWithEditableFields(): EditFileViewModel {
    val file =
        JDRFile(
            id = "character-field-errors",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[{"statID":"strength","name":"Strength","value":16}],"actions":[{"actionID":"longbow","name":"Longbow","description":"Ranged attack"}],"hp":{"current":18,"max":24}}}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    return viewModel
  }

  @Test
  fun hpFieldsKeepTheirPositionWhenCurrentHpErrorAppears() {
    val viewModel = setUpCharacterWithEditableFields()
    val currentHpField = composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp)
    val maxHpField = composeTestRule.onNodeWithTag(C.Tag.edit_character_max_hp)
    val currentHpTop = currentHpField.fetchSemanticsNode().boundsInRoot.top
    val maxHpTop = maxHpField.fetchSemanticsNode().boundsInRoot.top
    viewModel.updateCharacterCurrentHp(-1)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.fieldErrors[EditFileField.CharacterCurrentHp] != null
    }
    composeTestRule.waitForIdle()
    assertEquals(currentHpTop, currentHpField.fetchSemanticsNode().boundsInRoot.top, 1f)
    assertEquals(maxHpTop, maxHpField.fetchSemanticsNode().boundsInRoot.top, 1f)
  }

  @Test
  fun statFieldsKeepTheirPositionWhenNameErrorAppears() {
    val viewModel = setUpCharacterWithEditableFields()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("stat-strength")
    val nameField = composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName("strength"))
    val valueField = composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("strength"))
    val nameTop = nameField.fetchSemanticsNode().boundsInRoot.top
    val valueTop = valueField.fetchSemanticsNode().boundsInRoot.top

    viewModel.updateCharacterStatName("strength", "")
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.fieldErrors[EditFileField.CharacterStatName("strength")] != null
    }
    composeTestRule.waitForIdle()
    assertEquals(nameTop, nameField.fetchSemanticsNode().boundsInRoot.top, 1f)
    assertEquals(valueTop, valueField.fetchSemanticsNode().boundsInRoot.top, 1f)
  }

  @Test
  fun statFieldsKeepTheirPositionWhenValueErrorAppears() {
    val viewModel = setUpCharacterWithEditableFields()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("stat-strength")
    val nameField = composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName("strength"))
    val valueField = composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("strength"))
    val nameTop = nameField.fetchSemanticsNode().boundsInRoot.top
    val valueTop = valueField.fetchSemanticsNode().boundsInRoot.top

    viewModel.updateCharacterStatValue("strength", Double.NaN)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.fieldErrors[EditFileField.CharacterStatValue("strength")] != null
    }
    composeTestRule.waitForIdle()
    assertEquals(nameTop, nameField.fetchSemanticsNode().boundsInRoot.top, 1f)
    assertEquals(valueTop, valueField.fetchSemanticsNode().boundsInRoot.top, 1f)
  }

  @Test
  fun actionFieldsKeepTheirPositionWhenNameErrorAppears() {
    val viewModel = setUpCharacterWithEditableFields()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("action-longbow")
    val actionNameField = composeTestRule.onNodeWithTag(C.Tag.editCharacterActionName("longbow"))
    val actionDescriptionField =
        composeTestRule.onNodeWithTag(C.Tag.editCharacterActionDescription("longbow"))
    val actionNameTop = actionNameField.fetchSemanticsNode().boundsInRoot.top
    val actionDescriptionTop = actionDescriptionField.fetchSemanticsNode().boundsInRoot.top

    viewModel.updateCharacterActionName("longbow", "")
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.fieldErrors[EditFileField.CharacterActionName("longbow")] != null
    }
    composeTestRule.waitForIdle()
    assertEquals(actionNameTop, actionNameField.fetchSemanticsNode().boundsInRoot.top, 1f)
    assertEquals(
        actionDescriptionTop,
        actionDescriptionField.fetchSemanticsNode().boundsInRoot.top,
        1f,
    )
  }

  @Test
  fun failingSaveWithInvalidFieldDoesNotAllowSubsequentSaveWithoutFixingField() {
    val file =
        JDRFile(
            id = "character-1",
            name = "Elara Moonwhisper",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper","stats":[{"statID":"strength","name":"Strength","value":16}],"actions":[],"hp":{"current":18,"max":24}}}""",
        )
    val repository = FakeWorkspaceRepository(file)
    val viewModel =
        EditFileViewModel(
            repository,
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = timeOutConstant) {
      viewModel.uiState.value.character != null
    }

    composeTestRule.setContent {
      EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
    }

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName("strength")).performTextClearance()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_save).performClick()
    assertEquals(0, repository.updatedFiles.size)
    assertEquals(false, viewModel.uiState.value.isSaved)

    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_save).performClick()
    assertEquals(0, repository.updatedFiles.size)
    assertEquals(false, viewModel.uiState.value.isSaved)
  }

  private class FakeWorkspaceRepository(
      private val file: JDRFile,
      private val updateGate: CompletableDeferred<Unit>? = null,
      private val loadGate: CompletableDeferred<Unit>? = null,
      private val updateError: String? = null,
  ) : WorkspaceRepository {
    val updatedFiles = mutableListOf<JDRFile>()

    override fun getNewUid(): String = "generated-id"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updatedFiles += file.copy(name = edit.name, content = edit.content)
      updateGate?.await()
      updateError?.let { throw IllegalStateException(it) }
      return Result.success(Unit)
    }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun getFile(fileId: String): Result<JDRFile?> {
      loadGate?.await()
      return Result.success(file.takeIf { it.id == fileId })
    }

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> = Result.success(Unit)

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = emptyFlow()

    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
        emptyFlow()

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        emptyFlow()

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = error("Not used")

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = error("Not used")
  }
}
