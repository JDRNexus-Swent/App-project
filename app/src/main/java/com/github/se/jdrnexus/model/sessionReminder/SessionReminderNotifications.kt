// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.github.se.jdrnexus.MainActivity
import com.github.se.jdrnexus.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Posts the Android notification of a session reminder, in its own channel. */
class SessionReminderNotifications(private val context: Context) {

  private val manager = NotificationManagerCompat.from(context)

  /** Title of the reminder, in the phone notification and the bell. */
  fun title(): String = context.getString(R.string.session_reminder_title)

  /** Text of the reminder: the group, the start time and the place. */
  fun text(reminder: SessionReminder): String {
    val groupName =
        reminder.groupName.ifBlank { context.getString(R.string.session_reminder_unnamed_group) }
    return context.getString(
        R.string.session_reminder_text,
        groupName,
        reminder.sessionTime.format(TIME_FORMAT),
        reminder.placeName,
    )
  }

  /**
   * Posts [reminder]'s notification; tapping it opens [MainActivity] on the group. Posts nothing
   * when the user refused notifications: nothing else depends on it.
   */
  fun show(reminder: SessionReminder) {
    // Refused: every notification of the app, or the POST_NOTIFICATIONS permission (Android 13+).
    if (!manager.areNotificationsEnabled()) return
    if (
        // Below Android 13, ContextCompat reports the permission granted while notifications are
        // on.
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    createChannel()
    val notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title())
            .setContentText(text(reminder))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openGroupIntent(reminder.groupId))
            .setAutoCancel(true)
            .build()
    manager.notify(reminder.groupId, NOTIFICATION_ID, notification)
  }

  /** Creating an existing channel does nothing, so it is created before every post. */
  private fun createChannel() {
    manager.createNotificationChannel(
        NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.session_reminder_channel_name))
            .setDescription(context.getString(R.string.session_reminder_channel_description))
            .build()
    )
  }

  private fun openGroupIntent(groupId: String): PendingIntent =
      PendingIntent.getActivity(
          context,
          // One PendingIntent per group: with a shared request code, the last one would replace
          // the others and every reminder would open the same group.
          groupId.hashCode(),
          Intent(context, MainActivity::class.java).putExtra(EXTRA_GROUP_ID, groupId),
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

  companion object {
    const val CHANNEL_ID = "session_reminders"

    /** Extra of [MainActivity]'s intent: the group a tapped reminder opens. */
    const val EXTRA_GROUP_ID = "com.github.se.jdrnexus.GROUP_ID"

    /** With the group id as the tag, each group has its own notification. */
    private const val NOTIFICATION_ID = 1

    private val TIME_FORMAT = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
  }
}
