// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.endToEnd

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.model.soundboard.SoundboardRepositoryProvider
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.E2E_TIMEOUT_MS
import com.github.se.jdrnexus.utils.signUpNewUser
import com.github.se.jdrnexus.utils.waitForTag
import com.github.se.jdrnexus.utils.waitForText
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end flow of the soundboard, on the real app and the Firebase emulators: a new user opens
 * the empty soundboard list from Home, creates a board with one ambience track, saves it, opens it
 * from the list, plays it in a loop, goes back to Home and finds the music still playing when
 * opening the board again from the list.
 *
 * The system file picker is another app, which a Compose test cannot drive. Espresso-Intents
 * answers its `ACTION_GET_CONTENT` request instead, with a silent mp3 from the test assets, so the
 * import still goes through the app's real picker launcher and repository.
 */
@RunWith(AndroidJUnit4::class)
class SoundboardE2ETest {
  companion object {
    /** Media3 prepares the track before it plays; the emulator can be slow to open its audio. */
    private const val PLAYBACK_TIMEOUT_MS = 20_000L

    /**
     * Bound on each repository or Firebase call the test makes itself, so a stuck call fails
     * instead of hanging. Calls made by the app are bounded by the UI waits.
     */
    private const val CALL_TIMEOUT_MS = 15_000L

    /** 20 s of silence (32 kbit/s mono mp3): long enough to see the time advance twice. */
    private const val TRACK_ASSET = "e2e_ambience.mp3"

    /** The type the editor asks the file picker for: mp3 only. */
    private const val MP3_MIME_TYPE = "audio/mpeg"

    /** The track's name in the board: its file name without the extension. */
    private const val TRACK_NAME = "e2e_ambience"

    private const val BOARD_NAME = "E2E tavern"

    /** Length of the test mp3, in seconds; the position wraps back to 0 at this value. */
    private const val TRACK_LENGTH_S = 20

    /** How long the test keeps Home on screen while the music should go on playing. */
    private const val HOME_STAY_MS = 6_000L

    /**
     * Largest gap, in seconds, allowed between the position shown on return and the one expected
     * from the real time spent away. Each reading is rounded down to the second and refreshed every
     * 250 ms, so each can be off by up to about 1.25 s.
     */
    private const val POSITION_TOLERANCE_S = 2

    @BeforeClass @JvmStatic fun configureFirebaseEmulators() = TestFirebaseEmulators.configure()
  }

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
  private val soundboards = SoundboardRepositoryProvider.repository(targetContext)

  /** The test mp3 copied into the app's cache; deleted after the test. */
  private val trackCopy = File(targetContext.cacheDir, TRACK_ASSET)

  @Before
  fun setUp() {
    FirebaseAuth.getInstance().signOut()
    Intents.init()
    // Every "pick a file" request gets the test mp3 back without opening the system picker.
    intending(hasAction(Intent.ACTION_GET_CONTENT))
        .respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(copyTrackAsset()))
        )
  }

  @After
  fun cleanUp() {
    Intents.release()
    trackCopy.delete()
    runBlocking {
      val auth = FirebaseAuth.getInstance()
      val user = auth.currentUser ?: return@runBlocking
      try {
        withTimeout(CALL_TIMEOUT_MS) {
          // Soundboards live on the device (Room), not in Firestore: delete them here, then the
          // imported copies no board uses (left behind if the test failed before saving).
          soundboards.observeSoundboards(user.uid).first().forEach {
            soundboards.deleteSoundboard(user.uid, it.id).getOrThrow()
          }
          soundboards.discardUnsavedImports(user.uid).getOrThrow()
          user.delete().await()
        }
      } catch (e: Exception) {
        Log.w("E2E", "Cleanup failed for ${user.email}", e)
      } finally {
        auth.signOut()
      }
    }
  }

  @Test
  fun newUserCreatesSoundboardPlaysItAndMusicKeepsPlayingAfterGoingHome() {
    // Unique per run, so two runs never collide on the Auth emulator (TESTING.md §5).
    val suffix = UUID.randomUUID().toString().take(8)
    composeRule.signUpNewUser("e2e_sound_$suffix", "e2e_sound_$suffix@example.com")
    composeRule.waitForTag(C.Tag.home_title)

    // Home → empty soundboard list → editor.
    composeRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    composeRule.waitForTag(C.Tag.soundboard_list_empty)
    composeRule.onNodeWithTag(C.Tag.soundboard_list_new).performClick()
    composeRule.waitForTag(C.Tag.soundboard_edit_content)

    // Board name, one playlist, one track imported through the (answered) file picker.
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_name).performTextInput(BOARD_NAME)
    // Close the keyboard: on a small screen it covers the buttons below.
    Espresso.closeSoftKeyboard()
    scrollEditorTo(C.Tag.soundboard_edit_add_playlist)
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_add_playlist).performClick()
    scrollEditorTo(C.Tag.soundboard_edit_add_track)
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_add_track).performClick()
    intended(allOf(hasAction(Intent.ACTION_GET_CONTENT), hasType(MP3_MIME_TYPE)))
    composeRule.waitForText(TRACK_NAME)

    // Save: the editor only goes back to the list once the board is written.
    scrollEditorTo(C.Tag.soundboard_edit_save)
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_save).performClick()
    composeRule.waitForTag(C.Tag.soundboard_list_content)
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_content).assertDoesNotExist()
    val boardId = assertSavedBoard()
    openBoardFromList(boardId)

    // Looping is on by default: the track starts again instead of ending during the test.
    scrollSoundboardTo(C.Tag.soundboard_looping)
    composeRule.onNodeWithTag(C.Tag.soundboard_looping).assertIsOn()
    scrollSoundboardTo(C.Tag.soundboard_play_pause)
    composeRule.onNodeWithTag(C.Tag.soundboard_play_pause).performClick()
    waitUntilPlaying()
    composeRule.onNodeWithText(TRACK_NAME).assertIsDisplayed()

    // Back to Home through the list: the playback ViewModel belongs to Home's back stack entry, so
    // the music keeps playing while Home is shown. The position read on return proves it: it must
    // match the real time spent away. A player paused on leaving and resumed on return would show
    // about the position it had when leaving; one restarted on return would show the start of the
    // track.
    val positionBeforeLeavingS = elapsedSeconds()
    val leftAtMs = SystemClock.elapsedRealtime()
    composeRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeRule.waitForTag(C.Tag.soundboard_list_content)
    composeRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeRule.waitForTag(C.Tag.home_title)
    composeRule.onNodeWithTag(C.Tag.soundboard_content).assertDoesNotExist()
    stayOnHome()
    // A board is loaded, so Home's Soundboard button resumes it instead of opening the list.
    composeRule.onNodeWithTag(C.Tag.home_soundboard_button).performClick()
    composeRule.waitForTag(C.Tag.soundboard_content)
    composeRule.onNodeWithTag(C.Tag.soundboard_list_content).assertDoesNotExist()
    scrollSoundboardTo(C.Tag.soundboard_elapsed)
    val positionAfterReturnS = elapsedSeconds()
    val awayS = ((SystemClock.elapsedRealtime() - leftAtMs) / 1000.0).roundToInt()
    // The track loops, so the expected position wraps back to 0 at the end of the track, however
    // long the device took to navigate.
    val expectedPositionS = (positionBeforeLeavingS + awayS).mod(TRACK_LENGTH_S)
    assertTrue(
        "Position ${positionAfterReturnS}s on return, expected about ${expectedPositionS}s " +
            "(${positionBeforeLeavingS}s when leaving, ${awayS}s away)",
        loopDistanceS(positionAfterReturnS, expectedPositionS) <= POSITION_TOLERANCE_S,
    )
    scrollSoundboardTo(C.Tag.soundboard_play_pause)
    // A wait, not a one-shot check: if the track is looping back to the start, the button briefly
    // shows the preparing spinner. A new ViewModel or a stopped player never shows Pause.
    waitUntilPlaying()
  }

  /** Copies the test mp3 from the test APK's assets to the app's cache and returns its uri. */
  private fun copyTrackAsset(): Uri {
    val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    testAssets.open(TRACK_ASSET).use { input ->
      trackCopy.outputStream().use { output -> input.copyTo(output) }
    }
    return Uri.fromFile(trackCopy)
  }

  /**
   * The board is saved on the device with its name, one playlist and the imported track. Returns
   * its id.
   */
  private fun assertSavedBoard(): String {
    val uid = FirebaseAuth.getInstance().currentUser!!.uid
    val saved = runBlocking {
      withTimeout(CALL_TIMEOUT_MS) { soundboards.observeSoundboards(uid).first() }
    }
    assertEquals(listOf(BOARD_NAME), saved.map { it.name })
    assertEquals(
        listOf(listOf(TRACK_NAME)),
        saved.single().playlists.map { playlist -> playlist.tracks.map { it.name } },
    )
    return saved.single().id
  }

  /** Opens the listed board with [soundboardId] and waits for its playback screen. */
  private fun openBoardFromList(soundboardId: String) {
    composeRule.waitForTag(C.Tag.soundboardListOpen(soundboardId))
    composeRule.onNodeWithTag(C.Tag.soundboardListOpen(soundboardId)).performClick()
    composeRule.waitForTag(C.Tag.soundboard_content)
  }

  /** Waits until the play button shows Pause, i.e. Media3 has really started the track. */
  private fun waitUntilPlaying() {
    composeRule.waitUntil(PLAYBACK_TIMEOUT_MS) {
      composeRule.onAllNodes(isPauseButton()).fetchSemanticsNodes().isNotEmpty()
    }
    waitUntilElapsedTimeAdvances()
  }

  /**
   * Waits until the elapsed time shows a new value: the player is really advancing, not only
   * showing a stale Playing state. A new value also covers the track looping back to the start. The
   * time must still be shown: it disappears when playback stops, which must not count.
   */
  private fun waitUntilElapsedTimeAdvances() {
    composeRule.waitForTag(C.Tag.soundboard_elapsed, PLAYBACK_TIMEOUT_MS)
    val first = elapsedText()
    composeRule.waitUntil(PLAYBACK_TIMEOUT_MS) { elapsedText().let { it != null && it != first } }
  }

  /**
   * Keeps Home on screen for [HOME_STAY_MS], failing if anything else replaces it. Here the time
   * passing is what the test checks, so this waits on the clock rather than on a UI change.
   */
  private fun stayOnHome() {
    val end = SystemClock.elapsedRealtime() + HOME_STAY_MS
    composeRule.waitUntil(HOME_STAY_MS + E2E_TIMEOUT_MS) {
      assertTrue(
          "Home left the screen",
          composeRule.onAllNodesWithTag(C.Tag.home_title).fetchSemanticsNodes().isNotEmpty(),
      )
      SystemClock.elapsedRealtime() >= end
    }
  }

  /**
   * The playback position shown by the soundboard, in whole seconds. The text reads like "00:05 /
   * 00:20": the position, then the track's length.
   */
  private fun elapsedSeconds(): Int {
    val shown = requireNotNull(elapsedText()) { "The soundboard shows no playback time" }
    return shown.substringBefore(" / ").split(":").fold(0) { total, part ->
      total * 60 + part.trim().toInt()
    }
  }

  /**
   * Distance in seconds between two positions of the looping track, the short way round: 19 s and 0
   * s are 1 s apart.
   */
  private fun loopDistanceS(a: Int, b: Int): Int {
    val forward = (a - b).mod(TRACK_LENGTH_S)
    return minOf(forward, TRACK_LENGTH_S - forward)
  }

  private fun elapsedText(): String? =
      composeRule
          .onAllNodesWithTag(C.Tag.soundboard_elapsed)
          .fetchSemanticsNodes()
          .firstOrNull()
          ?.config
          ?.getOrNull(SemanticsProperties.Text)
          ?.joinToString { it.text }

  private fun isPauseButton(): SemanticsMatcher =
      hasTestTag(C.Tag.soundboard_play_pause) and
          hasContentDescription(
              targetContext.getString(com.github.se.jdrnexus.R.string.soundboard_pause_cd)
          )

  // The CI emulator's screen is small: scroll each target into view before touching it.
  private fun scrollEditorTo(tag: String) {
    composeRule.onNodeWithTag(C.Tag.soundboard_edit_content).performScrollToNode(hasTestTag(tag))
  }

  private fun scrollSoundboardTo(tag: String) {
    composeRule.onNodeWithTag(C.Tag.soundboard_content).performScrollToNode(hasTestTag(tag))
  }
}
