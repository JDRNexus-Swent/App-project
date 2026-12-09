// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.notification.Notification as BellEntry
import com.github.se.jdrnexus.model.notification.NotificationRepository
import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.plannedSession
import com.google.firebase.FirebaseApp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager

/**
 * What [SessionReminderWorker] shows when its job is due, read back from Robolectric's notification
 * manager.
 */
@RunWith(RobolectricTestRunner::class)
class SessionReminderWorkerTest {

  private companion object {
    const val USER_ID = "player-1"
    const val OTHER_USER_ID = "player-2"
    const val GROUP_ID = "group-1"

    /** The bell entry id of the default reminder: user, group and session time. */
    const val BELL_ENTRY_ID = "player-1_group-1_2026-12-12T20:00"
    const val OTHER_GROUP_ID = "group-2"
    const val GROUP_NAME = "The Sunken Crown"
    const val PLACE_NAME = "Lausanne"
    val SESSION_TIME: LocalDateTime = LocalDateTime.of(2026, 12, 12, 20, 0)

    fun user(uid: String) = AuthUser(uid = uid, email = null, username = null)
  }

  private lateinit var context: Context
  private lateinit var notificationManager: ShadowNotificationManager
  private val auth = FakeAuthRepository(user(USER_ID))

  /**
   * Bell entries the worker writes. Set [failure] to make them fail, as when another phone already
   * wrote the entry, or [neverAnswers] to make them wait forever, as offline.
   */
  private class RecordingNotificationRepository : NotificationRepository {
    val created = mutableListOf<BellEntry>()
    var failure: Exception? = null
    var neverAnswers = false

    override suspend fun createNotification(notification: BellEntry): Result<Unit> {
      created += notification
      if (neverAnswers) awaitCancellation()
      return failure?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    override fun getNewNotificationId() = error("Not used")

    override fun getUserNotifications(userId: String) = error("Not used")

    override suspend fun markAsRead(notificationId: String, userId: String) = error("Not used")

    override suspend fun markAllAsRead(userId: String) = error("Not used")

    override suspend fun deleteNotification(notificationId: String, userId: String) =
        error("Not used")
  }

  private val bell = RecordingNotificationRepository()

  /** Builds the worker with [auth] and the real notifications, as the app's constructor would. */
  private val workerFactory =
      object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker =
            SessionReminderWorker(
                appContext,
                workerParameters,
                auth,
                SessionReminderNotifications(appContext),
                bell,
            )
      }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    notificationManager =
        shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
  }

  private fun reminderData(
      userId: String = USER_ID,
      groupId: String = GROUP_ID,
      groupName: String = GROUP_NAME,
  ): Data =
      SessionReminderWorker.inputData(
          userId,
          plannedSession(groupId = groupId, dateTime = SESSION_TIME, placeName = PLACE_NAME)
              .copy(groupName = groupName),
      )

  private suspend fun runWorker(data: Data = reminderData()): ListenableWorker.Result =
      TestListenableWorkerBuilder<SessionReminderWorker>(context)
          .setInputData(data)
          .setWorkerFactory(workerFactory)
          .build()
          .doWork()

  private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

  private fun expectedText(groupName: String) =
      context.getString(
          R.string.session_reminder_text,
          groupName,
          SESSION_TIME.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
          PLACE_NAME,
      )

  @Test
  fun postsTheReminderForTheUserItWasScheduledFor() = runTest {
    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
    val notification = notificationManager.allNotifications.single()
    assertEquals(SessionReminderNotifications.CHANNEL_ID, notification.channelId)
    assertEquals(
        context.getString(R.string.session_reminder_title),
        notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertEquals(expectedText(GROUP_NAME), notification.text())
  }

  @Test
  fun showsNothingWhenAnotherUserIsSignedIn() = runTest {
    auth.currentUser.value = user(OTHER_USER_ID)

    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
    assertTrue(notificationManager.allNotifications.isEmpty())
    assertTrue(bell.created.isEmpty())
  }

  @Test
  fun showsNothingWhenSignedOut() = runTest {
    auth.currentUser.value = null

    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
    assertTrue(notificationManager.allNotifications.isEmpty())
    assertTrue(bell.created.isEmpty())
  }

  @Test
  fun showsNothingAndSucceedsWhenNotificationsAreRefused() = runTest {
    shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
    assertTrue(notificationManager.allNotifications.isEmpty())
  }

  @Test
  fun showsNothingWhenEveryNotificationOfTheAppIsOff() = runTest {
    notificationManager.setNotificationsEnabled(false)

    runWorker()

    assertTrue(notificationManager.allNotifications.isEmpty())
  }

  @Test
  fun aGroupWithoutANameIsCalledYourGroup() = runTest {
    runWorker(reminderData(groupName = ""))

    val unnamed = context.getString(R.string.session_reminder_unnamed_group)
    assertEquals(expectedText(unnamed), notificationManager.allNotifications.single().text())
  }

  @Test
  fun tappingTheReminderOpensItsGroup() = runTest {
    runWorker()

    val tap = shadowOf(notificationManager.allNotifications.single().contentIntent).savedIntent
    assertEquals(ComponentName(context, MainActivity::class.java), tap.component)
    assertEquals(GROUP_ID, tap.getStringExtra(SessionReminderNotifications.EXTRA_GROUP_ID))
  }

  @Test
  fun twoGroupsGetTwoNotifications() = runTest {
    runWorker(reminderData(groupId = GROUP_ID))
    runWorker(reminderData(groupId = OTHER_GROUP_ID))

    assertEquals(2, notificationManager.allNotifications.size)
  }

  @Test
  fun aJobWithAnUnreadableSessionTimeFails() = runTest {
    val data =
        Data.Builder()
            .putAll(reminderData())
            .putString(SessionReminder.KEY_SESSION_TIME, "not a date")
            .build()

    val result = runWorker(data)

    assertEquals(ListenableWorker.Result.failure(), result)
  }

  @Test
  fun workManagerCanBuildTheWorkerWithoutAFactory() = runTest {
    // That constructor reads the app's repository providers, which may build Firebase ones.
    if (FirebaseApp.getApps(context).isEmpty()) checkNotNull(FirebaseApp.initializeApp(context))
    // Signed out: the job shows nothing and writes nothing, so it needs no network.
    AuthRepositoryProvider.repository = FakeAuthRepository(user = null)
    try {
      // No worker factory: WorkManager calls the (context, params) constructor, as in the app.
      val worker =
          TestListenableWorkerBuilder<SessionReminderWorker>(context)
              .setInputData(reminderData())
              .build()

      assertEquals(ListenableWorker.Result.success(), worker.doWork())
    } finally {
      AuthRepositoryProvider.resetToFirebase()
    }
  }

  @Test
  fun aJobMissingAnyFieldFails() = runTest {
    val fields =
        listOf(
            SessionReminder.KEY_USER_ID,
            SessionReminder.KEY_GROUP_ID,
            SessionReminder.KEY_GROUP_NAME,
            SessionReminder.KEY_PLACE_NAME,
            SessionReminder.KEY_SESSION_TIME,
        )
    for (field in fields) {
      val data = Data.Builder().putAll(reminderData().keyValueMap - field).build()

      assertEquals("without $field", ListenableWorker.Result.failure(), runWorker(data))
    }
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.S_V2])
  fun belowAndroid13TheReminderNeedsNoPermission() = runTest {
    shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    runWorker()

    assertEquals(1, notificationManager.allNotifications.size)
  }

  @Test
  fun addsTheReminderToTheBell() = runTest {
    runWorker()

    val entry = bell.created.single()
    assertEquals(BELL_ENTRY_ID, entry.id)
    assertEquals(USER_ID, entry.userId)
    assertEquals(USER_ID, entry.senderId)
    assertEquals(NotificationType.SESSION_REMINDER, entry.type)
    assertEquals(GROUP_ID, entry.groupId)
    assertEquals(context.getString(R.string.session_reminder_title), entry.title)
    assertEquals(expectedText(GROUP_NAME), entry.message)
  }

  @Test
  fun addsToTheBellEvenWhenNotificationsAreRefused() = runTest {
    shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    runWorker()

    assertTrue(notificationManager.allNotifications.isEmpty())
    assertEquals(BELL_ENTRY_ID, bell.created.single().id)
  }

  @Test
  fun aRefusedBellWriteStillSucceeds() = runTest {
    bell.failure = IllegalStateException("PERMISSION_DENIED: already written by another phone")

    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
  }

  @Test
  fun anUnansweredBellWriteDoesNotHoldTheJob() = runTest {
    bell.neverAnswers = true

    val result = runWorker()

    assertEquals(ListenableWorker.Result.success(), result)
  }
}
