// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.sheet.LoreSection
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditFileViewModelTest {
  // An image file's content is the Storage path of its picture.
  private val imagePath = "images/owner/image"
  // Default file name the screen would read from strings.xml, unlike the English ones, so a test
  // fails if the ViewModel names the file itself.
  private val defaultName = "Sans titre"

  private val characterJson =
      """{"version":1,"type":"character","character":{"name":"Jean-claude","stats":[{"statID":"strength","name":"Strength","value":16},{"statID":"dexterity","name":"Dexterity","value":12}],"actions":[{"actionID":"sword_attack","name":"Sword Attack","description":"Attack"},{"actionID":"heavy_strike","name":"Heavy Strike","description":"Strike"}],"hp":{"current":18,"max":24}}}"""
  private val loreJson =
      """{"version":1,"type":"lore","title":"The Kingdom","sections":[{"sectionID":"history","title":"History","content":"Founded long ago."},{"sectionID":"king","title":"The King","content":"Rules today."}]}"""
  private val loreFile = JDRFile(id = "lore", type = DocumentType.TEXT, content = loreJson)

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  @Test
  fun loadsCharacterUsingRepositoryFileTypeAndExposesItsModel() = runTest {
    val file =
        JDRFile(
            id = "character-1",
            name = "Hero",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val repository = FakeRepository(file)
    val viewModel = EditFileViewModel(repository, FakeUserGroupsRepository(), FakeAuthRepository())

    viewModel.loadFile(file.id)
    runCurrent()

    assertEquals(listOf(file.id), repository.requestedFileIds)
    assertEquals(file, viewModel.uiState.value.file)
    assertEquals(
        CharacterFile(
            "Jean-claude",
            listOf(
                CharacterStat("strength", "Strength", 16.0),
                CharacterStat("dexterity", "Dexterity", 12.0),
            ),
            listOf(
                CharacterAction("sword_attack", "Sword Attack", "Attack"),
                CharacterAction("heavy_strike", "Heavy Strike", "Strike"),
            ),
            CharacterHealthPoints(18, 24),
        ),
        viewModel.uiState.value.character,
    )
    assertNull(viewModel.uiState.value.lore)
    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun playerCanReadAnotherMembersFileButCannotChangeOrSaveIt() = runTest {
    val file =
        JDRFile(
            id = "shared",
            ownerId = "other",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val repository = FakeRepository(file)
    val viewModel =
        loadedViewModel(
            file,
            repository,
            groupRepository =
                NavigationGroupRepository(
                    CampaignGroup(
                        "group",
                        gameMasterId = "gm",
                        participantIds = listOf("player", "other"),
                    )
                ),
            authRepository = FakeAuthRepository("player"),
            groupId = "group",
        )
    val original = viewModel.uiState.value.character

    viewModel.updateCharacterName("Changed")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertTrue(viewModel.uiState.value.isReadOnly)
    assertEquals(original, viewModel.uiState.value.character)
    assertEquals(EditFileError.READ_ONLY_ERROR, viewModel.uiState.value.error)
    assertTrue(repository.updatedFiles.isEmpty())
  }

  @Test
  fun groupOwnerCanEditOwnFile() = runTest {
    val file =
        JDRFile(
            id = "shared",
            ownerId = "owner",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )

    val group =
        CampaignGroup(
            "group",
            gameMasterId = "gm",
            participantIds = listOf("owner"),
        )

    val owner =
        loadedViewModel(
            file,
            groupRepository = NavigationGroupRepository(group),
            authRepository = FakeAuthRepository("owner"),
            groupId = "group",
        )

    owner.updateCharacterName("Owner edit")

    assertEquals("Owner edit", owner.uiState.value.character?.name)
    assertFalse(owner.uiState.value.isReadOnly)
  }

  @Test
  fun aTypedCharacterNameIsCutToTheFileNameLimit() = runTest {
    val file =
        JDRFile(
            id = "own",
            ownerId = "owner",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val viewModel = loadedViewModel(file, authRepository = FakeAuthRepository("owner"))

    viewModel.updateCharacterName("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))

    assertEquals("a".repeat(JDRFile.MAX_NAME_LENGTH), viewModel.uiState.value.character?.name)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInACharacterName() = runTest {
    val file =
        JDRFile(
            id = "own",
            ownerId = "owner",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val viewModel = loadedViewModel(file, authRepository = FakeAuthRepository("owner"))
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)

    viewModel.updateCharacterName(start + "😀")

    assertEquals(start, viewModel.uiState.value.character?.name)
  }

  @Test
  fun groupGameMasterCannotEditAnotherMembersFile() = runTest {
    val file =
        JDRFile(
            id = "shared",
            ownerId = "owner",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )

    val group =
        CampaignGroup(
            "group",
            gameMasterId = "gm",
            participantIds = listOf("owner"),
        )

    val gameMaster =
        loadedViewModel(
            file,
            groupRepository = NavigationGroupRepository(group),
            authRepository = FakeAuthRepository("gm"),
            groupId = "group",
        )

    gameMaster.updateCharacterName("GM edit")

    assertEquals(
        "Jean-claude",
        gameMaster.uiState.value.character?.name,
    )
    assertTrue(gameMaster.uiState.value.isReadOnly)
  }

  @Test
  fun loadingAndSavingFlagsReflectPendingRepositoryOperations() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val loadGate = CompletableDeferred<Unit>()
    val loadRepository = FakeRepository(file, getFileGate = loadGate)
    val loadingViewModel =
        EditFileViewModel(loadRepository, FakeUserGroupsRepository(), FakeAuthRepository())

    loadingViewModel.loadFile(file.id)
    runCurrent()
    assertTrue(loadingViewModel.uiState.value.isLoading)

    loadGate.complete(Unit)
    runCurrent()
    assertFalse(loadingViewModel.uiState.value.isLoading)
    assertEquals(file, loadingViewModel.uiState.value.file)

    val saveGate = CompletableDeferred<Unit>()
    val saveRepository = FakeRepository(file, updateFileGate = saveGate)
    val savingViewModel = loadedViewModel(file, saveRepository)
    savingViewModel.updateCharacterName("Updated")

    savingViewModel.saveJDRfile(defaultName)
    runCurrent()
    assertTrue(savingViewModel.uiState.value.isSaving)
    assertFalse(savingViewModel.uiState.value.isSaved)

    saveGate.complete(Unit)
    runCurrent()
    assertFalse(savingViewModel.uiState.value.isSaving)
    assertTrue(savingViewModel.uiState.value.isSaved)
  }

  @Test
  fun everyCharacterEditIsIgnoredWhenReadOnly() = runTest {
    val file =
        JDRFile(
            id = "shared",
            ownerId = "other",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val edits: Map<String, (EditFileViewModel) -> Unit> =
        mapOf(
            "updateCharacterName" to { it.updateCharacterName("Changed") },
            "updateCharacterCurrentHp" to { it.updateCharacterCurrentHp(5) },
            "updateCharacterMaxHp" to { it.updateCharacterMaxHp(30) },
            "addCharacterStat" to { it.addCharacterStat() },
            "updateCharacterStatName" to { it.updateCharacterStatName("strength", "Might") },
            "updateCharacterStatValue" to { it.updateCharacterStatValue("strength", 20.0) },
            "removeCharacterStat" to { it.removeCharacterStat("strength") },
            "addCharacterAction" to { it.addCharacterAction() },
            "updateCharacterActionName" to
                {
                  it.updateCharacterActionName("sword_attack", "Slash")
                },
            "updateCharacterActionDescription" to
                {
                  it.updateCharacterActionDescription("sword_attack", "A precise cut")
                },
            "removeCharacterAction" to { it.removeCharacterAction("sword_attack") },
            "saveJDRfile" to { it.saveJDRfile(defaultName) },
        )

    edits.forEach { (name, edit) -> assertEditIgnoredWhenReadOnly(name, file, edit) }
  }

  @Test
  fun everyLoreEditIsIgnoredWhenReadOnly() = runTest {
    val file =
        JDRFile(
            id = "shared",
            ownerId = "other",
            type = DocumentType.TEXT,
            content = loreJson,
        )
    val edits: Map<String, (EditFileViewModel) -> Unit> =
        mapOf(
            "updateLoreTitle" to { it.updateLoreTitle("Changed") },
            "onAddLoreSectionTitleChange" to { it.onAddLoreSectionTitleChange("Geography") },
            "onAddLoreSectionDescriptionChange" to
                {
                  it.onAddLoreSectionDescriptionChange("Mountainous")
                },
            "addLoreSection" to { it.addLoreSection() },
            "updateLoreSectionTitle" to { it.updateLoreSectionTitle("history", "Origins") },
            "updateLoreSectionDescription" to
                {
                  it.updateLoreSectionDescription("history", "A distant past.")
                },
            "removeLoreSection" to { it.removeLoreSection("history") },
            "saveJDRfile" to { it.saveJDRfile(defaultName) },
        )

    edits.forEach { (name, edit) -> assertEditIgnoredWhenReadOnly(name, file, edit) }
  }

  @Test
  fun loadsLoreAndAcceptsEmptyCollections() = runTest {
    val loreFile = JDRFile(id = "lore-1", type = DocumentType.TEXT, content = loreJson)
    val loreViewModel = loadedViewModel(loreFile)
    assertEquals(
        LoreFile(
            "The Kingdom",
            listOf(
                LoreSection("history", "History", "Founded long ago."),
                LoreSection("king", "The King", "Rules today."),
            ),
        ),
        loreViewModel.uiState.value.lore,
    )
    assertNull(loreViewModel.uiState.value.character)

    val emptyCharacter =
        loadedViewModel(
            JDRFile(
                id = "new-character",
                type = DocumentType.CHARACTER,
                content = """{"version":1,"type":"character"}""",
            )
        )
    assertEquals(
        CharacterFile("", emptyList(), emptyList(), CharacterHealthPoints(0, 0)),
        emptyCharacter.uiState.value.character,
    )

    val emptyLore =
        loadedViewModel(
            JDRFile(
                id = "new-lore",
                type = DocumentType.TEXT,
                content = """{"version":1,"type":"lore"}""",
            )
        )
    assertEquals(LoreFile("", emptyList()), emptyLore.uiState.value.lore)
  }

  @Test
  fun loadErrorsAreExposedForMissingFilesRepositoryFailuresAndInvalidContent() = runTest {
    val missing =
        EditFileViewModel(FakeRepository(), FakeUserGroupsRepository(), FakeAuthRepository())
    missing.loadFile("missing")
    runCurrent()
    assertEquals(EditFileError.FILE_NOT_FOUND, missing.uiState.value.error)

    val repositoryFailure =
        EditFileViewModel(
            FakeRepository(getFailure = IllegalStateException("Offline")),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )
    repositoryFailure.loadFile("file")
    runCurrent()
    assertEquals(EditFileError.LOAD_ERROR, repositoryFailure.uiState.value.error)

    val mismatched =
        loadedViewModel(JDRFile(id = "mismatch", type = DocumentType.TEXT, content = characterJson))
    assertEquals(EditFileError.INVALID_JSON_ERROR, mismatched.uiState.value.error)

    val folder = loadedViewModel(JDRFile(id = "folder", type = DocumentType.FOLDER, content = ""))
    assertEquals(EditFileError.FOLDER_ERROR, folder.uiState.value.error)

    val image =
        loadedViewModel(JDRFile(id = "image", type = DocumentType.IMAGE, content = imagePath))
    assertEquals(EditFileError.FOLDER_ERROR, image.uiState.value.error)

    val malformed = loadedViewModel(JDRFile(id = "broken", type = DocumentType.TEXT, content = "{"))
    assertEquals(EditFileError.INVALID_JSON_ERROR, malformed.uiState.value.error)
    assertFalse(malformed.uiState.value.isLoading)
  }

  @Test
  fun characterFieldsStatsAndActionsAreEditedByStableIds() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.updateCharacterName("New Hero")
    fillNewStat(viewModel, "Willpower", 17.5)
    viewModel.updateCharacterStatName("strength", "Might")
    viewModel.updateCharacterStatValue("strength", 18.0)
    viewModel.removeCharacterStat("dexterity")
    fillNewAction(viewModel, "Healing", "Restore health")
    viewModel.updateCharacterActionName("sword_attack", "Slash")
    viewModel.updateCharacterActionDescription("sword_attack", "A precise cut")
    viewModel.removeCharacterAction("heavy_strike")

    val character = viewModel.uiState.value.character!!
    val addedStat = character.stats.single { it.name == "Willpower" }
    val addedAction = character.actions.single { it.name == "Healing" }
    assertTrue(addedStat.statID.isNotBlank())
    assertTrue(addedAction.actionID.isNotBlank())
    assertEquals(
        CharacterFile(
            "New Hero",
            listOf(
                CharacterStat("strength", "Might", 18.0),
                addedStat,
            ),
            listOf(
                CharacterAction("sword_attack", "Slash", "A precise cut"),
                addedAction,
            ),
            CharacterHealthPoints(18, 24),
        ),
        character,
    )
  }

  @Test
  fun invalidCharacterEditsDoNotApplyAndExposeValidation() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.updateCharacterStatName("strength", "")
    assertEquals(
        EditFileError.STAT_NAME_ERROR,
        viewModel.uiState.value.fieldErrors[EditFileField.CharacterStatName("strength")],
    )
    viewModel.updateCharacterStatValue("strength", Double.POSITIVE_INFINITY)
    assertEquals(
        EditFileError.STAT_VALUE_ERROR,
        viewModel.uiState.value.fieldErrors[EditFileField.CharacterStatValue("strength")],
    )

    viewModel.updateCharacterStatValue("missing", 1.0)
    assertEquals(EditFileError.STAT_NOT_FOUND_ERROR, viewModel.uiState.value.error)
    assertEquals(
        EditFileError.STAT_VALUE_ERROR,
        viewModel.uiState.value.fieldErrors[EditFileField.CharacterStatValue("strength")],
    )

    viewModel.updateCharacterActionName("sword_attack", "")
    assertEquals(
        EditFileError.ACTION_NAME_ERROR,
        viewModel.uiState.value.fieldErrors[EditFileField.CharacterActionName("sword_attack")],
    )
    viewModel.removeCharacterAction("missing")
    assertEquals(EditFileError.ACTION_NOT_FOUND_ERROR, viewModel.uiState.value.error)
  }

  @Test
  fun fixingOneFieldErrorKeepsOtherFieldErrorsUntilTheyAreFixed() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )
    val nameField = EditFileField.CharacterStatName("strength")
    val valueField = EditFileField.CharacterStatValue("strength")

    viewModel.updateCharacterStatName("strength", "")
    viewModel.updateCharacterStatValue("strength", Double.NaN)

    assertEquals(
        mapOf(
            nameField to EditFileError.STAT_NAME_ERROR,
            valueField to EditFileError.STAT_VALUE_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterStatName("strength", "Might")

    assertEquals(
        mapOf(valueField to EditFileError.STAT_VALUE_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterStatValue("strength", 17.0)

    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun addingAStatOrAnActionAppendsAnEmptyRowWithoutAnError() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.addCharacterStat()
    viewModel.addCharacterAction()

    val state = viewModel.uiState.value
    val stat = state.character!!.stats.last()
    val action = state.character.actions.last()
    assertEquals(3, state.character.stats.size)
    assertEquals(3, state.character.actions.size)
    assertTrue(stat.statID.isNotBlank())
    assertEquals(CharacterStat(stat.statID, "", 0.0), stat)
    assertTrue(action.actionID.isNotBlank())
    assertEquals(CharacterAction(action.actionID, "", ""), action)
    assertTrue(state.fieldErrors.isEmpty())
    assertNull(state.error)
  }

  @Test
  fun addingAgainWhileTheLastRowIsEmptyAddsNoSecondRow() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.addCharacterStat()
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    viewModel.addCharacterAction()
    assertEquals(3, viewModel.uiState.value.character!!.stats.size)
    assertEquals(3, viewModel.uiState.value.character!!.actions.size)

    fillNewStat(viewModel, "Luck", 2.0)
    fillNewAction(viewModel, "Dodge", "")
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    assertEquals(4, viewModel.uiState.value.character!!.stats.size)
    assertEquals(4, viewModel.uiState.value.character!!.actions.size)
  }

  @Test
  fun erasingTheNameOfANewRowMakesItEmptyAgainSoItHasNoErrorAndIsNotSaved() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    val loaded = viewModel.uiState.value.character!!
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID

    viewModel.updateCharacterStatName(statID, "L")
    viewModel.updateCharacterStatName(statID, "")
    viewModel.updateCharacterActionName(actionID, "D")
    viewModel.updateCharacterActionName(actionID, "")

    val state = viewModel.uiState.value
    assertEquals(CharacterStat(statID, "", 0.0), state.character!!.stats.last())
    assertEquals(CharacterAction(actionID, "", ""), state.character.actions.last())
    assertTrue(state.fieldErrors.isEmpty())
    assertFalse(state.hasUnsavedChanges)

    val reopened = saveAndReopen(viewModel, repository)

    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals(loaded, reopened.uiState.value.character)
  }

  @Test
  fun erasingTheNameOfALoadedStatWithValueZeroKeepsItsErrorAndBlocksSave() = runTest {
    val file =
        JDRFile(
            id = "character",
            type = DocumentType.CHARACTER,
            content = characterJson.replace("\"value\":16", "\"value\":0"),
        )
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterStatName("strength", "")

    val state = viewModel.uiState.value
    assertEquals(CharacterStat("strength", "", 0.0), state.character!!.stats.first())
    assertEquals(
        mapOf(EditFileField.CharacterStatName("strength") to EditFileError.STAT_NAME_ERROR),
        state.fieldErrors,
    )
    assertTrue(state.hasUnsavedChanges)
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
    viewModel.requestLeave()
    assertTrue(viewModel.uiState.value.isDiscardDialogVisible)
  }

  @Test
  fun erasingTheNameOfALoadedActionWithoutDescriptionKeepsItsErrorAndBlocksSave() = runTest {
    val file =
        JDRFile(
            id = "character",
            type = DocumentType.CHARACTER,
            content = characterJson.replace("\"description\":\"Attack\"", "\"description\":\"\""),
        )
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterActionName("sword_attack", "")

    val state = viewModel.uiState.value
    assertEquals(CharacterAction("sword_attack", "", ""), state.character!!.actions.first())
    assertEquals(
        mapOf(EditFileField.CharacterActionName("sword_attack") to EditFileError.ACTION_NAME_ERROR),
        state.fieldErrors,
    )
    assertTrue(state.hasUnsavedChanges)
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
  }

  @Test
  fun aNewRowOnceSavedKeepsItsErrorWhenItsNameIsErased() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    fillNewStat(viewModel, "Luck", 0.0)
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(1, repository.updatedFiles.size)

    viewModel.updateCharacterStatName(statID, "")

    assertEquals(
        mapOf(EditFileField.CharacterStatName(statID) to EditFileError.STAT_NAME_ERROR),
        viewModel.uiState.value.fieldErrors,
    )
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(1, repository.updatedFiles.size)
  }

  @Test
  fun aNameErasedWhileTheSaveWritingItsRowRunsShowsItsErrorOnceTheSaveSucceeds() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val saveGate = CompletableDeferred<Unit>()
    val viewModel = loadedViewModel(file, FakeRepository(file, updateFileGate = saveGate))
    fillNewStat(viewModel, "Luck", 0.0)
    fillNewAction(viewModel, "Dodge", "")
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID

    editDuringSave(viewModel, saveGate) {
      it.updateCharacterStatName(statID, "")
      it.updateCharacterActionName(actionID, "")
    }

    assertEquals(
        mapOf(
            EditFileField.CharacterStatName(statID) to EditFileError.STAT_NAME_ERROR,
            EditFileField.CharacterActionName(actionID) to EditFileError.ACTION_NAME_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )
  }

  @Test
  fun addingAfterALoadedRowWhoseNameWasErasedAddsANewRow() = runTest {
    val file =
        JDRFile(
            id = "character",
            type = DocumentType.CHARACTER,
            content =
                characterJson
                    .replace("\"value\":12", "\"value\":0")
                    .replace("\"description\":\"Strike\"", "\"description\":\"\""),
        )
    val viewModel = loadedViewModel(file)
    viewModel.updateCharacterStatName("dexterity", "")
    viewModel.updateCharacterActionName("heavy_strike", "")

    viewModel.addCharacterStat()
    viewModel.addCharacterAction()

    val character = viewModel.uiState.value.character!!
    assertEquals(3, character.stats.size)
    assertEquals(3, character.actions.size)
  }

  @Test
  fun aNewStatWithAValueButNoNameShowsANameErrorAndBlocksSave() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID

    viewModel.updateCharacterStatValue(statID, 4.0)
    viewModel.updateCharacterActionDescription(actionID, "Leaps aside")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
    assertEquals(
        mapOf(
            EditFileField.CharacterStatName(statID) to EditFileError.STAT_NAME_ERROR,
            EditFileField.CharacterActionName(actionID) to EditFileError.ACTION_NAME_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )
  }

  @Test
  fun anInvalidValueInANewStatShowsItsErrorAtOnceAndBlocksSaveUntilFixed() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    fillNewStat(viewModel, "Luck", 3.0)
    val statID = viewModel.uiState.value.character!!.stats.last().statID

    viewModel.updateCharacterStatValue(statID, Double.NaN)
    assertEquals(
        mapOf(EditFileField.CharacterStatValue(statID) to EditFileError.STAT_VALUE_ERROR),
        viewModel.uiState.value.fieldErrors,
    )
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)

    viewModel.updateCharacterStatValue(statID, 3.0)
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
    assertEquals(1, repository.updatedFiles.size)
  }

  @Test
  fun emptyRowsAreNotUnsavedChangesAndAreDroppedOnSave() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    val loaded = viewModel.uiState.value.character

    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    viewModel.requestLeave()
    assertTrue(viewModel.uiState.value.isDiscarded)

    val reopened = loadedViewModel(file, repository)
    reopened.addCharacterStat()
    reopened.addCharacterAction()
    reopened.updateCharacterName("Renamed")
    val saved = saveAndReopen(reopened, repository)

    assertEquals(loaded!!.copy(name = "Renamed"), saved.uiState.value.character)
    assertEquals(loaded.copy(name = "Renamed"), reopened.uiState.value.character)
    assertTrue(reopened.uiState.value.isSaved)
  }

  @Test
  fun aRowEmptiedAgainLosesItsErrorAndDoesNotBlockSave() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID
    viewModel.updateCharacterStatValue(statID, 4.0)
    viewModel.updateCharacterActionDescription(actionID, "Leaps aside")

    viewModel.updateCharacterStatValue(statID, 0.0)
    viewModel.updateCharacterActionDescription(actionID, "")
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(1, repository.updatedFiles.size)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  @Test
  fun anEmptyRowsValueErrorIsDroppedWithTheRowOnSave() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.addCharacterStat()
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    viewModel.updateCharacterStatValue(statID, Double.NaN)

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(1, repository.updatedFiles.size)
    assertTrue(viewModel.uiState.value.isSaved)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun fillingAnEmptyRowMakesItAnUnsavedChange() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )
    viewModel.addCharacterAction()
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID

    viewModel.updateCharacterActionDescription(actionID, "Leaps aside")

    assertTrue(viewModel.uiState.value.hasUnsavedChanges)
  }

  @Test
  fun healthPointUpdatesKeepTheTypedValueAndFlagItWhenOutOfBounds() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.updateCharacterCurrentHp(-1)
    assertEquals(CharacterHealthPoints(-1, 24), viewModel.uiState.value.character?.hp)
    assertEquals(
        mapOf(EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterCurrentHp(25)
    assertEquals(CharacterHealthPoints(25, 24), viewModel.uiState.value.character?.hp)
    assertEquals(
        mapOf(EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterCurrentHp(20)
    assertEquals(CharacterHealthPoints(20, 24), viewModel.uiState.value.character?.hp)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())

    viewModel.updateCharacterMaxHp(-1)
    assertEquals(CharacterHealthPoints(20, -1), viewModel.uiState.value.character?.hp)
    assertEquals(
        mapOf(
            EditFileField.CharacterMaxHp to EditFileError.MAX_HP_ERROR,
            EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterMaxHp(24)
    assertEquals(CharacterHealthPoints(20, 24), viewModel.uiState.value.character?.hp)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun negativeCurrentHealthPointsKeepTheirOwnErrorWhenTheMaximumIsAlsoNegative() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    viewModel.updateCharacterCurrentHp(-1)
    viewModel.updateCharacterMaxHp(-2)
    assertEquals(
        mapOf(
            EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_ERROR,
            EditFileField.CharacterMaxHp to EditFileError.MAX_HP_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterMaxHp(10)
    assertEquals(
        mapOf(EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_ERROR),
        viewModel.uiState.value.fieldErrors,
    )
  }

  @Test
  fun typingANewMaximumDigitByDigitKeepsTheCurrentHealthPoints() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )

    // Typing "30" over "24" sends the intermediate maximum 3 first.
    viewModel.updateCharacterMaxHp(3)
    viewModel.updateCharacterMaxHp(30)

    assertEquals(CharacterHealthPoints(18, 30), viewModel.uiState.value.character?.hp)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun currentHealthPointsAboveTheMaximumBlockSavingUntilFixed() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterCurrentHp(30)
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertTrue(repository.updatedFiles.isEmpty())

    viewModel.updateCharacterMaxHp(30)
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    val savedHp =
        JSONObject(repository.updatedFiles.single().content)
            .getJSONObject("character")
            .getJSONObject("hp")
    assertEquals(30, savedHp.getInt("current"))
    assertEquals(30, savedHp.getInt("max"))
  }

  @Test
  fun loadingInvalidHealthPointsExposesFieldErrorsAndPreventsSaving() = runTest {
    val invalidFile =
        JDRFile(
            id = "character",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"hp":{"current":12,"max":10}}}""",
        )
    val repository = FakeRepository(invalidFile)
    val viewModel = loadedViewModel(invalidFile, repository)

    assertEquals(
        EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR,
        viewModel.uiState.value.fieldErrors[EditFileField.CharacterCurrentHp],
    )
    viewModel.saveJDRfile(defaultName)
    assertTrue(repository.updatedFiles.isEmpty())
  }

  @Test
  fun aTypedLoreTitleIsCutToTheFileNameLimit() = runTest {
    val viewModel = loadedViewModel(loreFile)

    viewModel.updateLoreTitle("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))

    assertEquals("a".repeat(JDRFile.MAX_NAME_LENGTH), viewModel.uiState.value.lore?.title)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInALoreTitle() = runTest {
    val viewModel = loadedViewModel(loreFile)
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)

    viewModel.updateLoreTitle(start + "😀")

    assertEquals(start, viewModel.uiState.value.lore?.title)
  }

  @Test
  fun loreTitleAndSectionsAreUpdatedIndividuallyBySectionId() = runTest {
    val viewModel = loadedViewModel(loreFile)

    viewModel.updateLoreTitle("A New Realm")
    viewModel.onAddLoreSectionTitleChange("Geography")
    viewModel.onAddLoreSectionDescriptionChange("Mountainous")
    viewModel.addLoreSection()
    viewModel.updateLoreSectionTitle("history", "Origins")
    viewModel.updateLoreSectionDescription("history", "A distant past.")
    viewModel.removeLoreSection("king")

    val addedSection = viewModel.uiState.value.lore!!.sections.single { it.title == "Geography" }
    assertTrue(addedSection.sectionID.isNotBlank())
    assertEquals(
        LoreFile(
            "A New Realm",
            listOf(
                LoreSection("history", "Origins", "A distant past."),
                addedSection,
            ),
        ),
        viewModel.uiState.value.lore,
    )
  }

  @Test
  fun addingLoreSectionWithoutATitleKeepsTheDraftAndShowsAFieldError() = runTest {
    val viewModel = loadedViewModel(loreFile)
    val lore = viewModel.uiState.value.lore
    viewModel.onAddLoreSectionDescriptionChange("Draft description")

    viewModel.addLoreSection()

    val state = viewModel.uiState.value
    assertEquals(lore, state.lore)
    assertEquals("", state.newSectionTitle)
    assertEquals("Draft description", state.newSectionDescription)
    assertEquals(
        mapOf(EditFileField.NewLoreSectionTitle to EditFileError.LORE_SECTION_TITLE_ERROR),
        state.fieldErrors,
    )

    viewModel.onAddLoreSectionTitleChange("  ")
    viewModel.addLoreSection()

    assertEquals(state.copy(newSectionTitle = "  "), viewModel.uiState.value)
  }

  @Test
  fun correctingLoreDraftTitleClearsOnlyItsOwnError() = runTest {
    val viewModel = loadedViewModel(loreFile)
    viewModel.updateLoreSectionTitle("history", "")
    viewModel.onAddLoreSectionTitleChange("  ")
    val existingField = EditFileField.LoreSectionTitle("history")
    assertEquals(
        mapOf(
            existingField to EditFileError.LORE_SECTION_TITLE_ERROR,
            EditFileField.NewLoreSectionTitle to EditFileError.LORE_SECTION_TITLE_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.onAddLoreSectionTitleChange("  Geography  ")

    assertEquals("  Geography  ", viewModel.uiState.value.newSectionTitle)
    assertEquals(
        mapOf(existingField to EditFileError.LORE_SECTION_TITLE_ERROR),
        viewModel.uiState.value.fieldErrors,
    )
  }

  @Test
  fun blankLoreDraftTitleClearsTheGeneralError() = runTest {
    val viewModel = loadedViewModel(loreFile)
    viewModel.removeLoreSection("missing")
    assertEquals(EditFileError.SECTION_NOT_FOUND_ERROR, viewModel.uiState.value.error)

    viewModel.onAddLoreSectionTitleChange(" ")

    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun blankLoreDraftTitleResetsSavedState() = runTest {
    val viewModel = loadedViewModel(loreFile)
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaved)

    viewModel.onAddLoreSectionTitleChange(" ")

    assertFalse(viewModel.uiState.value.isSaved)
  }

  @Test
  fun confirmingLoreDraftClearsInputsAndTheNewSectionSurvivesReopening() = runTest {
    val repository = FakeRepository(loreFile)
    val viewModel = loadedViewModel(loreFile, repository)
    viewModel.onAddLoreSectionTitleChange("  Geography  ")
    viewModel.onAddLoreSectionDescriptionChange("First line\nSecond line  ")

    viewModel.addLoreSection()
    val added = viewModel.uiState.value
    val reopened = saveAndReopen(viewModel, repository)

    assertEquals("", added.newSectionTitle)
    assertEquals("", added.newSectionDescription)
    assertEquals(emptyMap<EditFileField, EditFileError>(), added.fieldErrors)
    val sections = reopened.uiState.value.lore!!.sections
    assertEquals(listOf("History", "The King", "Geography"), sections.map { it.title })
    assertEquals("First line\nSecond line  ", sections.last().description)
    assertEquals(added.lore!!.sections.last().sectionID, sections.last().sectionID)
  }

  @Test
  fun savingLoreIgnoresInvalidDraftButRequiresValidExistingSections() = runTest {
    val repository = FakeRepository(loreFile)
    val viewModel = loadedViewModel(loreFile, repository)
    viewModel.updateLoreTitle("The Atlas")
    viewModel.updateLoreSectionTitle("history", "")
    viewModel.onAddLoreSectionDescriptionChange("Unconfirmed description")
    viewModel.addLoreSection()

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
    assertEquals(
        mapOf(
            EditFileField.LoreSectionTitle("history") to EditFileError.LORE_SECTION_TITLE_ERROR,
            EditFileField.NewLoreSectionTitle to EditFileError.LORE_SECTION_TITLE_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateLoreSectionTitle("history", "Origins")
    val reopened = saveAndReopen(viewModel, repository)

    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals("Unconfirmed description", viewModel.uiState.value.newSectionDescription)
    assertEquals("The Atlas", reopened.uiState.value.lore!!.title)
    assertEquals(
        listOf("Origins", "The King"),
        reopened.uiState.value.lore!!.sections.map { it.title },
    )
  }

  @Test
  fun editingOrRemovingAnUnknownLoreSectionReportsAnError() = runTest {
    val viewModel = loadedViewModel(loreFile)

    viewModel.updateLoreSectionTitle("missing", "Title")
    assertEquals(EditFileError.SECTION_NOT_FOUND_ERROR, viewModel.uiState.value.error)
    viewModel.updateLoreSectionDescription("missing", "Description")
    assertEquals(EditFileError.SECTION_NOT_FOUND_ERROR, viewModel.uiState.value.error)
    viewModel.removeLoreSection("missing")
    assertEquals(EditFileError.SECTION_NOT_FOUND_ERROR, viewModel.uiState.value.error)
  }

  @Test
  fun saveAndReopenPreservesStatsActionsAndRepositoryMetadata() = runTest {
    val file =
        JDRFile(
            id = "character",
            name = "Hero",
            ownerId = "owner",
            placements = mapOf("parent" to Placement(folderId = "parent")),
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val repository = FakeRepository(file)
    val viewModel = EditFileViewModel(repository, FakeUserGroupsRepository(), FakeAuthRepository())
    viewModel.loadFile(file.id)
    runCurrent()
    viewModel.updateCharacterName("Saved Hero")
    fillNewStat(viewModel, "Willpower", 17.0)
    fillNewAction(viewModel, "Healing", "Restore health")

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    val savedFile = repository.updatedFiles.single()
    assertEquals(file.id, savedFile.id)
    assertEquals(file.ownerId, savedFile.ownerId)
    assertEquals(file.placements, savedFile.placements)
    val savedContent = JSONObject(savedFile.content).getJSONObject("character")
    assertEquals("Saved Hero", savedContent.getString("name"))
    val savedStat = savedContent.getJSONArray("stats").getJSONObject(2)
    assertEquals("Willpower", savedStat.getString("name"))
    assertEquals(17, savedStat.getInt("value"))
    val savedAction =
        JSONObject(savedFile.content)
            .getJSONObject("character")
            .getJSONArray("actions")
            .getJSONObject(2)
    assertEquals("Healing", savedAction.getString("name"))
    assertEquals("Restore health", savedAction.getString("description"))
    assertEquals(18, savedContent.getJSONObject("hp").getInt("current"))
    assertEquals(24, savedContent.getJSONObject("hp").getInt("max"))
    assertTrue(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.error)

    val reopened = loadedViewModel(savedFile, FakeRepository(savedFile))
    assertEquals(
        listOf("Strength", "Dexterity", "Willpower"),
        reopened.uiState.value.character!!.stats.map { it.name },
    )
    assertEquals(
        listOf("Sword Attack", "Heavy Strike", "Healing"),
        reopened.uiState.value.character!!.actions.map { it.name },
    )
    assertEquals(
        listOf("Attack", "Strike", "Restore health"),
        reopened.uiState.value.character!!.actions.map { it.description },
    )
  }

  @Test
  fun emptyRowsShowNoErrorWhenAnotherInvalidFieldBlocksSave() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.addCharacterStat()
    viewModel.addCharacterAction()
    viewModel.updateCharacterCurrentHp(25)

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
    assertEquals(
        mapOf(EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.updateCharacterCurrentHp(18)
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(1, repository.updatedFiles.size)
    assertTrue(viewModel.uiState.value.isSaved)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun saveReportsValidationAndRepositoryErrors() = runTest {
    val validationRepo = FakeRepository(loreFile)
    val invalid = loadedViewModel(loreFile, validationRepo)
    invalid.updateLoreSectionTitle("history", " ")
    invalid.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(
        EditFileError.LORE_SECTION_TITLE_ERROR,
        invalid.uiState.value.fieldErrors[EditFileField.LoreSectionTitle("history")],
    )
    assertTrue(validationRepo.updatedFiles.isEmpty())

    val failingRepo =
        FakeRepository(
            loreFile,
            updateFailure = IllegalStateException("Write denied"),
        )
    val failing = loadedViewModel(loreFile, failingRepo)
    failing.updateLoreTitle("Valid title")
    failing.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(EditFileError.SAVE_ERROR, failing.uiState.value.error)
    assertFalse(failing.uiState.value.isSaved)
    assertFalse(failing.uiState.value.isSaving)
  }

  @Test
  fun loadReportsOfflineWhenTheRepositoryNeedsAConnection() = runTest {
    val viewModel =
        EditFileViewModel(
            FakeRepository(loreFile, getFailure = OfflineException()),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )

    viewModel.loadFile(loreFile.id)
    runCurrent()

    assertEquals(EditFileError.OFFLINE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun saveReportsOfflineWhenTheRepositoryNeedsAConnection() = runTest {
    val repo = FakeRepository(loreFile, updateFailure = OfflineException())
    val viewModel = loadedViewModel(loreFile, repo)
    viewModel.updateLoreTitle("Valid title")

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(EditFileError.OFFLINE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun cancelledSaveResetsSavingFlagWithoutReportingAnError() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file, updateFailure = CancellationException("Save cancelled"))
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterName("Updated")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun emptyCharacterNameAndLoreTitleCanBeSaved() = runTest {
    val characterFile =
        JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val characterRepository = FakeRepository(characterFile)
    val character = loadedViewModel(characterFile, characterRepository)
    character.updateCharacterName("")
    character.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(
        "",
        JSONObject(characterRepository.updatedFiles.single().content)
            .getJSONObject("character")
            .getString("name"),
    )
    assertTrue(character.uiState.value.fieldErrors.isEmpty())

    val loreRepository = FakeRepository(loreFile)
    val lore = loadedViewModel(loreFile, loreRepository)
    lore.updateLoreTitle("")
    lore.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(
        "",
        JSONObject(loreRepository.updatedFiles.single().content).getString("title"),
    )
    assertTrue(lore.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun saveBeforeLoadingExposesAnError() = runTest {
    val viewModel =
        EditFileViewModel(FakeRepository(), FakeUserGroupsRepository(), FakeAuthRepository())

    viewModel.saveJDRfile(defaultName)

    assertEquals(EditFileError.LOAD_BEFORE_SAVE_ERROR, viewModel.uiState.value.error)
  }

  @Test
  fun removingStatWithErrorsClearsErrorsAndAllowsSaving() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterStatName("dexterity", "")
    viewModel.updateCharacterStatValue("dexterity", Double.NaN)
    assertEquals(
        mapOf(
            EditFileField.CharacterStatName("dexterity") to EditFileError.STAT_NAME_ERROR,
            EditFileField.CharacterStatValue("dexterity") to EditFileError.STAT_VALUE_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.removeCharacterStat("dexterity")

    assertEquals(emptyMap<EditFileField, EditFileError>(), viewModel.uiState.value.fieldErrors)
    val reopened = saveAndReopen(viewModel, repository)
    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals(
        listOf(CharacterStat("strength", "Strength", 16.0)),
        reopened.uiState.value.character?.stats,
    )
  }

  @Test
  fun removingActionWithErrorClearsErrorsAndAllowsSaving() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterActionName("sword_attack", "")
    assertEquals(
        mapOf(EditFileField.CharacterActionName("sword_attack") to EditFileError.ACTION_NAME_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.removeCharacterAction("sword_attack")

    assertEquals(emptyMap<EditFileField, EditFileError>(), viewModel.uiState.value.fieldErrors)
    val reopened = saveAndReopen(viewModel, repository)
    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals(
        listOf(CharacterAction("heavy_strike", "Heavy Strike", "Strike")),
        reopened.uiState.value.character?.actions,
    )
  }

  @Test
  fun removingLoreSectionWithErrorClearsErrorsAndAllowsSaving() = runTest {
    val repository = FakeRepository(loreFile)
    val viewModel = loadedViewModel(loreFile, repository)
    viewModel.updateLoreSectionTitle("history", "")
    assertEquals(
        mapOf(EditFileField.LoreSectionTitle("history") to EditFileError.LORE_SECTION_TITLE_ERROR),
        viewModel.uiState.value.fieldErrors,
    )

    viewModel.removeLoreSection("history")

    assertEquals(emptyMap<EditFileField, EditFileError>(), viewModel.uiState.value.fieldErrors)
    val reopened = saveAndReopen(viewModel, repository)
    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals(
        listOf(LoreSection("king", "The King", "Rules today.")),
        reopened.uiState.value.lore?.sections,
    )
  }

  @Test
  fun loadingAnotherFileClearsFieldErrors() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val viewModel = loadedViewModel(file)
    viewModel.updateCharacterStatName("strength", "")
    viewModel.updateCharacterActionName("sword_attack", " ")

    viewModel.loadFile("missing")
    runCurrent()

    val state = viewModel.uiState.value
    assertEquals(emptyMap<EditFileField, EditFileError>(), state.fieldErrors)
    assertEquals(EditFileError.FILE_NOT_FOUND, state.error)
  }

  @Test
  fun reloadingCancelsThePendingLoad() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val staleGate = CompletableDeferred<Unit>()
    val repository = FakeRepository(file, getFileGate = staleGate, gatedFileId = "missing")
    val viewModel = EditFileViewModel(repository, FakeUserGroupsRepository(), FakeAuthRepository())
    viewModel.loadFile("missing")
    runCurrent()

    viewModel.loadFile(file.id)
    runCurrent()
    staleGate.complete(Unit)
    runCurrent()

    assertEquals(listOf("missing", file.id), repository.requestedFileIds)
    assertEquals(file, viewModel.uiState.value.file)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun loadErrorWithoutMessageFallsBackToGenericText() = runTest {
    val loadFailureViewModel =
        EditFileViewModel(
            FakeRepository(getFailure = IllegalStateException()),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )

    loadFailureViewModel.loadFile("lore")
    runCurrent()

    assertEquals(EditFileError.LOAD_ERROR, loadFailureViewModel.uiState.value.error)
  }

  @Test
  fun saveErrorWithoutMessageFallsBackToGenericText() = runTest {
    val saveFailureViewModel =
        loadedViewModel(loreFile, FakeRepository(loreFile, updateFailure = IllegalStateException()))
    saveFailureViewModel.updateLoreTitle("A New Realm")

    saveFailureViewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(EditFileError.SAVE_ERROR, saveFailureViewModel.uiState.value.error)
  }

  @Test
  fun loadingInvalidFieldsExposesEveryFieldError() = runTest {
    val file =
        JDRFile(
            id = "character",
            type = DocumentType.CHARACTER,
            content =
                """{"version":1,"type":"character","character":{"stats":[{"statID":"luck","name":" ","value":3}],"actions":[{"actionID":"dodge","name":"","description":"Evade"}],"hp":{"current":-2,"max":-1}}}""",
        )

    val viewModel = loadedViewModel(file)

    assertEquals(
        mapOf(
            EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_ERROR,
            EditFileField.CharacterMaxHp to EditFileError.MAX_HP_ERROR,
            EditFileField.CharacterStatName("luck") to EditFileError.STAT_NAME_ERROR,
            EditFileField.CharacterActionName("dodge") to EditFileError.ACTION_NAME_ERROR,
        ),
        viewModel.uiState.value.fieldErrors,
    )
  }

  @Test
  fun fileThatFailedToLoadIsNeverSaved() = runTest {
    val files =
        listOf(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = loreJson),
            JDRFile(id = "lore", type = DocumentType.TEXT, content = characterJson),
            JDRFile(id = "folder", type = DocumentType.FOLDER, content = ""),
            JDRFile(id = "image", type = DocumentType.IMAGE, content = imagePath),
        )
    val repositories = files.map { FakeRepository(it) }
    val viewModels = files.zip(repositories).map { (file, repo) -> loadedViewModel(file, repo) }

    viewModels.forEach { it.saveJDRfile(defaultName) }
    runCurrent()

    assertEquals(
        listOf(
            EditFileError.CHARACTER_REQUIRED_ERROR,
            EditFileError.LORE_REQUIRED_ERROR,
            EditFileError.FOLDER_ERROR,
            EditFileError.FOLDER_ERROR,
        ),
        viewModels.map { it.uiState.value.error },
    )
    assertEquals(emptyList<JDRFile>(), repositories.flatMap { it.updatedFiles })
  }

  @Test
  fun saveIgnoresSecondTapWhileSaving() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val saveGate = CompletableDeferred<Unit>()
    val repository = FakeRepository(file, updateFileGate = saveGate)
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterName("Updated")

    viewModel.saveJDRfile(defaultName)
    runCurrent()
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertEquals(1, repository.updatedFiles.size)
    assertTrue(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.error)

    saveGate.complete(Unit)
    runCurrent()

    assertEquals(1, repository.updatedFiles.size)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  @Test
  fun editDuringSaveLeavesFileUnsaved() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val saveGate = CompletableDeferred<Unit>()
    val repository = FakeRepository(file, updateFileGate = saveGate)
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterName("Saved Hero")

    viewModel.saveJDRfile(defaultName)
    runCurrent()
    viewModel.updateCharacterName("Edited Hero")
    assertTrue(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isSaved)

    saveGate.complete(Unit)
    runCurrent()

    val savedName =
        JSONObject(repository.updatedFiles.single().content)
            .getJSONObject("character")
            .getString("name")
    assertEquals("Saved Hero", savedName)
    assertEquals("Edited Hero", viewModel.uiState.value.character?.name)
    assertFalse(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun editingTheSheetMakesItUnsavedUntilTheLoadedValueIsTypedBack() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val viewModel = loadedViewModel(file)
    assertFalse(viewModel.uiState.value.hasUnsavedChanges)

    viewModel.updateCharacterName("Updated")
    assertTrue(viewModel.uiState.value.hasUnsavedChanges)

    viewModel.updateCharacterName("Jean-claude")
    assertFalse(viewModel.uiState.value.hasUnsavedChanges)
  }

  @Test
  fun editingTheLoreMakesItUnsaved() = runTest {
    val viewModel = loadedViewModel(loreFile)
    assertFalse(viewModel.uiState.value.hasUnsavedChanges)

    viewModel.updateLoreTitle("The Empire")

    assertTrue(viewModel.uiState.value.hasUnsavedChanges)
  }

  @Test
  fun textInANewLoreSectionInputIsUnsavedButBlankTextIsNot() = runTest {
    val drafts =
        mapOf<String, Pair<JDRFile, (EditFileViewModel, String) -> Unit>>(
            "section title" to (loreFile to EditFileViewModel::onAddLoreSectionTitleChange),
            "section description" to
                (loreFile to EditFileViewModel::onAddLoreSectionDescriptionChange),
        )

    drafts.forEach { (input, draft) ->
      val (file, type) = draft
      val viewModel = loadedViewModel(file)

      type(viewModel, "  ")
      assertFalse("Blank new $input", viewModel.uiState.value.hasUnsavedChanges)
      type(viewModel, "7")
      assertTrue("New $input", viewModel.uiState.value.hasUnsavedChanges)
    }
  }

  @Test
  fun aSuccessfulSaveLeavesNothingUnsaved() = runTest {
    val character =
        JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val edits =
        mapOf<JDRFile, (EditFileViewModel) -> Unit>(
            character to { it.updateCharacterName("Saved Hero") },
            loreFile to { it.updateLoreTitle("The Empire") },
        )

    edits.forEach { (file, edit) ->
      val viewModel = loadedViewModel(file)
      edit(viewModel)

      viewModel.saveJDRfile(defaultName)
      runCurrent()

      assertTrue(viewModel.uiState.value.isSaved)
      assertFalse("Saved ${file.type}", viewModel.uiState.value.hasUnsavedChanges)
    }
  }

  @Test
  fun anEditDuringASaveStaysUnsavedAgainstTheWrittenVersion() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val saveGate = CompletableDeferred<Unit>()
    val viewModel = loadedViewModel(file, FakeRepository(file, updateFileGate = saveGate))
    viewModel.updateCharacterName("Saved Hero")
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    viewModel.updateCharacterName("Edited Hero")

    saveGate.complete(Unit)
    runCurrent()

    assertTrue(viewModel.uiState.value.hasUnsavedChanges)
    // The written name is the new reference, not the edited one nor the loaded one.
    viewModel.updateCharacterName("Saved Hero")
    assertFalse(viewModel.uiState.value.hasUnsavedChanges)
  }

  @Test
  fun aFailedSaveKeepsTheChangesUnsaved() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file, updateFailure = IllegalStateException("Network down"))
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterName("Updated")

    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isSaved)
    assertTrue(viewModel.uiState.value.hasUnsavedChanges)
  }

  @Test
  fun leavingWithoutChangesLeavesAtOnce() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val viewModel = loadedViewModel(file)

    viewModel.requestLeave()

    assertTrue(viewModel.uiState.value.isDiscarded)
    assertFalse(viewModel.uiState.value.isDiscardDialogVisible)
  }

  @Test
  fun leavingWithChangesAsksFirstAndKeepEditingKeepsThem() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val viewModel = loadedViewModel(file)
    viewModel.updateCharacterName("Updated")

    viewModel.requestLeave()
    assertTrue(viewModel.uiState.value.isDiscardDialogVisible)
    assertFalse(viewModel.uiState.value.isDiscarded)

    viewModel.dismissDiscardDialog()
    assertFalse(viewModel.uiState.value.isDiscardDialogVisible)
    assertFalse(viewModel.uiState.value.isDiscarded)
    assertEquals("Updated", viewModel.uiState.value.character?.name)
  }

  @Test
  fun discardingLeavesWithoutWritingTheChanges() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)
    viewModel.updateCharacterName("Updated")
    viewModel.requestLeave()

    viewModel.discard()
    runCurrent()

    assertTrue(viewModel.uiState.value.isDiscarded)
    assertFalse(viewModel.uiState.value.isDiscardDialogVisible)
    assertEquals(emptyList<JDRFile>(), repository.updatedFiles)
  }

  @Test
  fun leavingDuringASaveIsIgnoredSoTheSaveClosesTheEditor() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val saveGate = CompletableDeferred<Unit>()
    val viewModel = loadedViewModel(file, FakeRepository(file, updateFileGate = saveGate))
    viewModel.updateCharacterName("Updated")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    viewModel.requestLeave()
    assertFalse(viewModel.uiState.value.isDiscardDialogVisible)
    assertFalse(viewModel.uiState.value.isDiscarded)

    saveGate.complete(Unit)
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isDiscarded)
  }

  @Test
  fun leavingWhileTheFileLoadsStopsTheLoad() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val loadGate = CompletableDeferred<Unit>()
    val viewModel =
        EditFileViewModel(
            FakeRepository(file, getFileGate = loadGate),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )
    viewModel.loadFile(file.id)
    runCurrent()

    viewModel.requestLeave()
    loadGate.complete(Unit)
    runCurrent()

    assertTrue(viewModel.uiState.value.isDiscarded)
    assertNull(viewModel.uiState.value.character)
  }

  /**
   * Like [leavingWithoutChangesLeavesAtOnce], but before any load, so there is no load to stop. The
   * editor routes carry no file id: when Android restores the editor after killing the app, the new
   * ViewModel never receives [EditFileViewModel.loadFile].
   */
  @Test
  fun leavingAnEditorThatNeverLoadedAFileLeavesAtOnce() {
    val viewModel =
        EditFileViewModel(FakeRepository(), FakeUserGroupsRepository(), FakeAuthRepository())

    viewModel.requestLeave()

    assertFalse(viewModel.uiState.value.isDiscardDialogVisible)
    assertTrue(viewModel.uiState.value.isDiscarded)
  }

  @Test
  fun reopeningAfterDiscardingStartsAfresh() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val viewModel = loadedViewModel(file)
    viewModel.updateCharacterName("Updated")
    viewModel.requestLeave()
    viewModel.discard()

    // The editor opens while the file loads, so the reset must not wait for the load.
    viewModel.loadFile(file.id)
    assertFalse("While loading", viewModel.uiState.value.isDiscarded)
    runCurrent()

    assertFalse("Once loaded", viewModel.uiState.value.isDiscarded)
    assertEquals("Jean-claude", viewModel.uiState.value.character?.name)
  }

  @Test
  fun changingEitherLoreDraftFieldDuringSaveKeepsTheEditorUnsaved() = runTest {
    val edits = listOf("New title" to "Draft content", "Draft title" to "New content")

    edits.forEach { (title, description) ->
      val saveGate = CompletableDeferred<Unit>()
      val repository = FakeRepository(loreFile, updateFileGate = saveGate)
      val viewModel = loadedViewModel(loreFile, repository)
      viewModel.updateLoreTitle("The Atlas")
      viewModel.onAddLoreSectionTitleChange("Draft title")
      viewModel.onAddLoreSectionDescriptionChange("Draft content")

      editDuringSave(viewModel, saveGate) {
        it.onAddLoreSectionTitleChange(title)
        it.onAddLoreSectionDescriptionChange(description)
      }

      val state = viewModel.uiState.value
      assertFalse(state.isSaving)
      assertFalse("Should keep the editor open for '$title' and '$description'", state.isSaved)
      assertEquals(title, state.newSectionTitle)
      assertEquals(description, state.newSectionDescription)
      assertEquals("The Atlas", repository.updatedFiles.single().name)
      assertEquals(repository.updatedFiles.single(), state.file)
    }
  }

  @Test
  fun editingTheWrongFileTypeReportsAnError() = runTest {
    val characterFile =
        JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val characterEdits: List<(EditFileViewModel) -> Unit> =
        listOf(
            { it.updateCharacterCurrentHp(5) },
            { it.updateCharacterMaxHp(30) },
            { it.updateCharacterName("Hero") },
        )

    val loreViewModels = characterEdits.map { edit -> loadedViewModel(loreFile).also(edit) }
    val characterViewModel = loadedViewModel(characterFile).also { it.updateLoreTitle("Realm") }

    assertEquals(
        listOf(
            EditFileError.CHARACTER_REQUIRED_ERROR,
            EditFileError.CHARACTER_REQUIRED_ERROR,
            EditFileError.CHARACTER_REQUIRED_ERROR,
        ),
        loreViewModels.map { it.uiState.value.error },
    )
    assertEquals(listOf(null, null, null), loreViewModels.map { it.uiState.value.character })
    assertEquals(EditFileError.LORE_REQUIRED_ERROR, characterViewModel.uiState.value.error)
    assertNull(characterViewModel.uiState.value.lore)
  }

  @Test
  fun unknownCharacterIdsAreRejected() = runTest {
    val file = JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
    val original = loadedViewModel(file).uiState.value.character
    val edits: List<(EditFileViewModel) -> Unit> =
        listOf(
            { it.updateCharacterStatName("missing", "Might") },
            { it.removeCharacterStat("missing") },
            { it.updateCharacterActionName("missing", "Slash") },
            { it.updateCharacterActionDescription("missing", "A precise cut") },
        )

    val viewModels = edits.map { edit -> loadedViewModel(file).also(edit) }

    assertEquals(
        listOf(
            EditFileError.STAT_NOT_FOUND_ERROR,
            EditFileError.STAT_NOT_FOUND_ERROR,
            EditFileError.ACTION_NOT_FOUND_ERROR,
            EditFileError.ACTION_NOT_FOUND_ERROR,
        ),
        viewModels.map { it.uiState.value.error },
    )
    assertEquals(List(4) { original }, viewModels.map { it.uiState.value.character })
  }

  @Test
  fun savingCharacterRenamesTheFileToTheTrimmedSheetName() = runTest {
    val file =
        JDRFile(
            id = "character",
            name = "New character",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterName("  Aria  ")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(listOf("Aria"), repository.updatedFiles.map { it.name })
    assertEquals("Aria", viewModel.uiState.value.file?.name)
  }

  @Test
  fun savingCharacterWithWhitespaceOnlySheetNameNamesTheFileTheGivenDefaultName() = runTest {
    val file =
        JDRFile(
            id = "character",
            name = "Aria",
            type = DocumentType.CHARACTER,
            content = characterJson,
        )
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateCharacterName("   ")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(listOf(defaultName), repository.updatedFiles.map { it.name })
    assertEquals(defaultName, viewModel.uiState.value.file?.name)
  }

  @Test
  fun savingLoreRenamesTheFileToTheTrimmedTitle() = runTest {
    val file =
        JDRFile(id = "lore", name = "Kingdom notes", type = DocumentType.TEXT, content = loreJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateLoreTitle("  A New Realm  ")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(listOf("A New Realm"), repository.updatedFiles.map { it.name })
    assertEquals("A New Realm", viewModel.uiState.value.file?.name)
  }

  @Test
  fun savingLoreWithWhitespaceOnlyTitleNamesTheFileTheGivenDefaultName() = runTest {
    val file =
        JDRFile(id = "lore", name = "Kingdom notes", type = DocumentType.TEXT, content = loreJson)
    val repository = FakeRepository(file)
    val viewModel = loadedViewModel(file, repository)

    viewModel.updateLoreTitle("   ")
    viewModel.saveJDRfile(defaultName)
    runCurrent()

    assertEquals(listOf(defaultName), repository.updatedFiles.map { it.name })
    assertEquals(defaultName, viewModel.uiState.value.file?.name)
  }

  @Test
  fun addingAStatOrAnActionToALoreFileReportsCharacterRequired() = runTest {
    val adds =
        mapOf<String, (EditFileViewModel) -> Unit>(
            "stat" to { it.addCharacterStat() },
            "action" to { it.addCharacterAction() },
        )

    adds.forEach { (entry, add) ->
      val viewModel = loadedViewModel(loreFile)

      add(viewModel)

      assertEquals(entry, EditFileError.CHARACTER_REQUIRED_ERROR, viewModel.uiState.value.error)
      assertNull(entry, viewModel.uiState.value.character)
    }
  }

  @Test
  fun addingALoreSectionToACharacterFileReportsLoreRequiredAndKeepsTheDraft() = runTest {
    val viewModel =
        loadedViewModel(
            JDRFile(id = "character", type = DocumentType.CHARACTER, content = characterJson)
        )
    viewModel.onAddLoreSectionTitleChange("Chapter")
    viewModel.onAddLoreSectionDescriptionChange("Once upon a time")

    viewModel.addLoreSection()

    assertEquals(EditFileError.LORE_REQUIRED_ERROR, viewModel.uiState.value.error)
    assertNull(viewModel.uiState.value.lore)
    assertEquals("Chapter", viewModel.uiState.value.newSectionTitle)
    assertEquals("Once upon a time", viewModel.uiState.value.newSectionDescription)
  }

  /** Adds a stat row to [viewModel]'s character and fills it with [name] and [value]. */
  private fun fillNewStat(viewModel: EditFileViewModel, name: String, value: Double) {
    viewModel.addCharacterStat()
    val statID = viewModel.uiState.value.character!!.stats.last().statID
    viewModel.updateCharacterStatName(statID, name)
    viewModel.updateCharacterStatValue(statID, value)
  }

  /** Adds an action row to [viewModel]'s character and fills it with [name] and [description]. */
  private fun fillNewAction(viewModel: EditFileViewModel, name: String, description: String) {
    viewModel.addCharacterAction()
    val actionID = viewModel.uiState.value.character!!.actions.last().actionID
    viewModel.updateCharacterActionName(actionID, name)
    viewModel.updateCharacterActionDescription(actionID, description)
  }

  /** Applies [edit] to [viewModel] while its repository write is held by [saveGate]. */
  private fun TestScope.editDuringSave(
      viewModel: EditFileViewModel,
      saveGate: CompletableDeferred<Unit>,
      edit: (EditFileViewModel) -> Unit,
  ) {
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaving)
    edit(viewModel)
    saveGate.complete(Unit)
    runCurrent()
  }

  /** Saves [viewModel] and reopens the file recorded by [repository] in a new editor. */
  private fun TestScope.saveAndReopen(
      viewModel: EditFileViewModel,
      repository: FakeRepository,
  ): EditFileViewModel {
    viewModel.saveJDRfile(defaultName)
    runCurrent()
    return loadedViewModel(repository.updatedFiles.single())
  }

  private fun TestScope.loadedViewModel(
      file: JDRFile,
      repository: FakeRepository = FakeRepository(file),
      groupRepository: GroupRepository = FakeUserGroupsRepository(),
      authRepository: AuthRepository = FakeAuthRepository(),
      groupId: String? = null,
  ): EditFileViewModel {
    val viewModel = EditFileViewModel(repository, groupRepository, authRepository)
    viewModel.loadFile(file.id, groupId)
    runCurrent()
    return viewModel
  }

  /**
   * Loads [file] as a player who does not own it, applies [edit], and checks that the only state
   * change is the read-only error. Each edit gets a fresh view model so they cannot mask each
   * other.
   */
  private fun TestScope.assertEditIgnoredWhenReadOnly(
      name: String,
      file: JDRFile,
      edit: (EditFileViewModel) -> Unit,
  ) {
    val viewModel =
        loadedViewModel(
            file,
            groupRepository =
                NavigationGroupRepository(
                    CampaignGroup(
                        "group",
                        gameMasterId = "gm",
                        participantIds = listOf("player", "other"),
                    )
                ),
            authRepository = FakeAuthRepository("player"),
            groupId = "group",
        )
    val before = viewModel.uiState.value
    assertTrue("$name: precondition isReadOnly", before.isReadOnly)
    assertNull("$name: precondition error", before.error)

    edit(viewModel)

    assertEquals(
        "$name should not change state when read-only",
        before.copy(error = EditFileError.READ_ONLY_ERROR, isSaved = false),
        viewModel.uiState.value,
    )
  }

  private class FakeAuthRepository(uid: String) : AuthRepository {
    override val authState = MutableStateFlow<AuthUser?>(AuthUser(uid, null, null))

    override suspend fun signUpWithEmail(email: String, password: String, username: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signInWithEmail(email: String, password: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signOut() = AuthResult.Success(Unit)
  }

  private class FakeRepository(
      private val file: JDRFile? = null,
      private val getFailure: Exception? = null,
      private val updateFailure: Exception? = null,
      private val getFileGate: CompletableDeferred<Unit>? = null,
      private val updateFileGate: CompletableDeferred<Unit>? = null,
      /** When set, [getFileGate] only holds the load of this id. */
      private val gatedFileId: String? = null,
  ) : WorkspaceRepository {
    val requestedFileIds = mutableListOf<String>()
    val updatedFiles = mutableListOf<JDRFile>()

    override fun getNewUid(): String = "new-id"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      val existing = file?.takeIf { it.id == edit.id } ?: JDRFile(id = edit.id)
      updatedFiles.add(existing.copy(name = edit.name, content = edit.content))
      updateFileGate?.await()
      return updateFailure?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun getFile(fileId: String): Result<JDRFile?> {
      requestedFileIds.add(fileId)
      if (gatedFileId == null || fileId == gatedFileId) getFileGate?.await()
      return getFailure?.let { Result.failure(it) }
          ?: Result.success(file?.takeIf { it.id == fileId })
    }

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> {
      TODO("Not yet implemented")
    }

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
