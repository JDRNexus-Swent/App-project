// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.endToEnd

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.dice.DiceRepositoryFirestore
import com.github.se.jdrnexus.model.game.GameSessionRepositoryFirestore
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.map.MapRepositoryProvider
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepositoryProvider
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.E2E_FIRESTORE_TIMEOUT_MS
import com.github.se.jdrnexus.utils.E2E_TIMEOUT_MS
import com.github.se.jdrnexus.utils.createGroupThroughUi
import com.github.se.jdrnexus.utils.deleteSignedInUserData
import com.github.se.jdrnexus.utils.findLedGroupId
import com.github.se.jdrnexus.utils.markCampaignsHelpSeen
import com.github.se.jdrnexus.utils.signUpNewUser
import com.github.se.jdrnexus.utils.signedInUser
import com.github.se.jdrnexus.utils.waitForTag
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end test of the game-session epic on the Firebase emulators: a Game Master plans their
 * group's next session from its card, opens the game, adds two of the group's character sheets as
 * combatants and runs a combat turn.
 */
@RunWith(AndroidJUnit4::class)
class GameSessionE2ETest {

  companion object {
    private const val PLACE = "Lausanne"
    private val PLACE_LOCATION = MapLocation(46.5197, 6.6323, PLACE)
    private const val STRONG_INITIATIVE = "15"
    private const val WEAK_INITIATIVE = "5"
    // How the English date picker describes a day.
    private val PICKER_DAY_FORMAT =
        DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)

    @BeforeClass @JvmStatic fun configureFirebaseEmulators() = TestFirebaseEmulators.configure()
  }

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val firestore = FirebaseFirestore.getInstance()
  private val plannedSessions = PlannedSessionRepositoryProvider.repository
  private val gameSessions =
      GameSessionRepositoryFirestore(
          firestore,
          DiceRepositoryFirestore(firestore, AuthRepositoryProvider.repository),
      )

  @Before
  fun setUp() {
    FirebaseAuth.getInstance().signOut()
    // Once a session is planned, Campaigns asks for the notification permission (Android 13+).
    // Granted up front, Android answers at once: its dialog never covers the app mid-test.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      InstrumentationRegistry.getInstrumentation()
          .uiAutomation
          .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }
    // Saving a planned session turns its place into coordinates. The app does it with the
    // platform Geocoder, an online Google service with no timeout: on the CI emulator it can be
    // slow, fail or be missing, for reasons outside the app. The test answers with fixed
    // coordinates instead, so it checks the app's flow and never waits on the network.
    MapRepositoryProvider.locationRepositoryOverride = FixedPlace
  }

  @After
  fun cleanUp() {
    MapRepositoryProvider.locationRepositoryOverride = null
    deleteSignedInUserData { groupId ->
      // Both deletions are tried, even if the first fails; its failure is reported after.
      val sessionCancelled = plannedSessions.cancelNextSession(groupId)
      // The game screen's combat state; no repository call deletes it.
      firestore
          .collection("campaign_groups")
          .document(groupId)
          .collection("gm_data")
          .document("session")
          .delete()
          .await()
      sessionCancelled.getOrThrow()
    }
  }

  @Test
  fun gameMasterPlansASessionOpensTheGameAndRunsACombatTurn() {
    val suffix = UUID.randomUUID().toString()
    val groupName = "E2E game $suffix"
    val strong = "Ogre $suffix"
    val weak = "Goblin $suffix"

    // Sign-up accepts at most UserProfile.USERNAME_MAX_LENGTH characters.
    composeRule.signUpNewUser("game_e2e_${suffix.take(8)}", "game_e2e_$suffix@example.com")
    composeRule.waitForTag(C.Tag.home_title)
    markCampaignsHelpSeen()
    composeRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    composeRule.createGroupThroughUi(groupName)
    val groupId = findLedGroupId(groupName)
    val strongSheetId = seedGroupCharacterSheet(groupId, strong)
    val weakSheetId = seedGroupCharacterSheet(groupId, weak)

    // Plan the next session from the group card.
    val date = planSession()
    composeRule.waitForTag(C.Tag.group_next_session)
    composeRule.onNodeWithTag(C.Tag.group_next_session).assertTextContains(PLACE, substring = true)
    val planned = firestoreCall {
      plannedSessions.observeNextSession(groupId).filterNotNull().first()
    }
    assertEquals(date, planned.dateTime.toLocalDate())
    assertEquals(PLACE, planned.placeName)
    assertEquals(PLACE_LOCATION.latitude, planned.latitude, 0.0)
    assertEquals(PLACE_LOCATION.longitude, planned.longitude, 0.0)

    // Open the game and add both sheets as combatants.
    composeRule.onNodeWithTag(C.Tag.play_button).performScrollTo().performClick()
    // The button exists while the game loads, but stays disabled until it has loaded.
    composeRule.waitUntil(E2E_TIMEOUT_MS) {
      composeRule
          .onAllNodes(hasTestTag(C.Tag.game_gm_start_game) and isEnabled())
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeRule.onNodeWithTag(C.Tag.game_gm_start_game).performClick()
    composeRule.waitForTag(C.Tag.game_gm_game_in_progress)
    // The weaker one is added first, so the turn order can only come from the initiatives.
    val weakCombatantId = addEnemy(groupId, weakSheetId, WEAK_INITIATIVE, weak)
    val strongCombatantId = addEnemy(groupId, strongSheetId, STRONG_INITIATIVE, strong)

    // Run one turn: the higher initiative plays first, then the other.
    clickCombatControl(C.Tag.game_gm_start_combat)
    waitForCurrentTurn(strongCombatantId)
    clickCombatControl(C.Tag.game_gm_next_turn)
    waitForCurrentTurn(weakCombatantId)
    val session = firestoreCall {
      gameSessions.observeSession(groupId).first { it.currentCombatantId == weakCombatantId }
    }
    assertEquals(
        setOf(weakCombatantId, strongCombatantId),
        session.combatants.map { it.id }.toSet(),
    )
    assertEquals(1, session.currentRound)
  }

  /**
   * Fills the planning form for next month's 15th at the default time, in [PLACE], saves it and
   * returns that date.
   */
  private fun planSession(): LocalDate {
    composeRule.onNodeWithTag(C.Tag.plan_session_button).performScrollTo().performClick()
    composeRule.waitForTag(C.Tag.plan_session_date)

    // Read just before the picker opens on the current month, so both agree on "today".
    val date = LocalDate.now().plusMonths(1).withDayOfMonth(15)
    composeRule.onNodeWithTag(C.Tag.plan_session_date).performClick()
    // The picker opens on the current month; next month's 15th is always in the future. Its
    // descriptions come from Material in the device's language, English on the CI emulator.
    composeRule.onNode(hasContentDescription("Change to next month")).performClick()
    // A day is found by its full date ("Friday, January 15, 2027"): the picker also lays out the
    // following month off screen, so the day number alone matches twice.
    composeRule
        .onNode(hasText(date.format(PICKER_DAY_FORMAT), substring = true) and hasClickAction())
        .performClick()
    confirmPicker()
    composeRule.onNodeWithTag(C.Tag.plan_session_time).performClick()
    confirmPicker()

    composeRule.onNodeWithTag(C.Tag.plan_session_place).performTextInput(PLACE)
    composeRule.onNodeWithTag(C.Tag.plan_session_seats).performTextInput("3")
    composeRule.onNodeWithTag(C.Tag.plan_session_save).performScrollTo().performClick()
    return date
  }

  private fun confirmPicker() =
      composeRule.onNodeWithText(context.getString(R.string.plan_session_dialog_ok)).performClick()

  /**
   * Adds the group sheet [sheetId] as an enemy with [initiative], then returns the id the session
   * gave the combatant [name] once its row is on screen. The row is found by that id, since the
   * sheet's name is already shown in the group documents section.
   */
  private fun addEnemy(groupId: String, sheetId: String, initiative: String, name: String): String {
    clickCombatControl(C.Tag.game_gm_add_combatant)
    composeRule.waitForTag(C.Tag.game_gm_add_combatant_dialog)
    composeRule.onNodeWithTag(C.Tag.gameGmEnemySheet(sheetId)).performScrollTo().performClick()
    composeRule.onNodeWithTag(C.Tag.game_gm_initiative_field).performTextInput(initiative)
    composeRule.onNodeWithTag(C.Tag.game_gm_add_combatant_confirm).performClick()
    val combatantId = firestoreCall {
      gameSessions.observeSession(groupId).first { session ->
        session.combatants.any { it.name == name }
      }
    }
        .combatants
        .single { it.name == name }
        .id
    composeRule.waitForTag(C.Tag.gameGmCombatant(combatantId))
    return combatantId
  }

  private fun clickCombatControl(tag: String) {
    composeRule.onNodeWithTag(C.Tag.game_gm_list).performScrollToNode(hasTestTag(tag))
    composeRule.onNodeWithTag(tag).performClick()
  }

  /** Waits until the row of [combatantId] is the selected one: it is that combatant's turn. */
  private fun waitForCurrentTurn(combatantId: String) =
      composeRule.waitUntil(E2E_TIMEOUT_MS) {
        composeRule
            .onAllNodes(hasTestTag(C.Tag.gameGmCombatant(combatantId)) and isSelected())
            .fetchSemanticsNodes()
            .isNotEmpty()
      }

  /** Writes a character sheet named [name], owned by the signed-in user, at the group's root. */
  private fun seedGroupCharacterSheet(groupId: String, name: String): String {
    val repository = WorkspaceRepositoryProvider.repository
    val sheetId = repository.getNewUid()
    val character = CharacterFile(name, emptyList(), emptyList(), CharacterHealthPoints(12, 12))
    firestoreCall {
      repository
          .createFile(
              JDRFile(
                  id = sheetId,
                  name = name,
                  ownerId = signedInUser().uid,
                  type = DocumentType.CHARACTER,
                  content = JDRFileJsonCodec.serializeCharacter(character),
                  sharedGroupsIds = listOf(groupId),
                  placements = mapOf(groupId to Placement(groupId, false)),
              ),
              waitForServer = true,
          )
          .getOrThrow()
    }
    return sheetId
  }

  private fun <T> firestoreCall(call: suspend () -> T): T = runBlocking {
    withTimeout(E2E_FIRESTORE_TIMEOUT_MS) { call() }
  }

  /** Always answers with [PLACE_LOCATION]; see [setUp]. */
  private object FixedPlace : MapLocationRepository {
    override suspend fun searchCity(query: String) = PLACE_LOCATION

    override suspend fun getDeviceLocation() = PLACE_LOCATION
  }
}
