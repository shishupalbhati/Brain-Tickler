package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ReminderWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val groupId = inputData.getString(KEY_GROUP_ID) ?: return Result.failure()
    if (!hasNotificationPermission(applicationContext)) {
      return Result.success()
    }

    val next = ReminderStore.popNextItemAndAdvance(applicationContext, groupId)
      ?: return Result.success()

    val (group, message) = next
    createNotificationChannel(applicationContext)
    showSingleNotification(
      context = applicationContext,
      title = if (group.isSingle) applicationContext.getString(R.string.app_name) else group.name,
      body = message,
    )
    return Result.success()
  }

  companion object {
    const val CHANNEL_ID = "nudge_reminders_channel"
    const val NOTIFICATION_ID = 1001 // Single fixed ID so every new notification replaces the previous one
    private const val KEY_GROUP_ID = "group_id"
    private const val WORK_TAG = "nudge_reminder"
    private const val ACCENT_COLOR_INT = 0xFFD97757.toInt()

    internal fun workName(id: String) = "reminder_$id"

    fun hasNotificationPermission(context: Context): Boolean {
      val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
      if (!systemEnabled) return false
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    }

    fun createNotificationChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.notification_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = context.getString(R.string.notification_channel_description)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
      }
    }

    fun schedule(
      context: Context,
      group: ReminderGroup,
      replaceExisting: Boolean = true,
    ) {
      val workManager = WorkManager.getInstance(context)
      if (!group.enabled || group.items.isEmpty()) {
        workManager.cancelUniqueWork(workName(group.id))
        return
      }

      val intervalMinutes = group.intervalMinutes
      val request = PeriodicWorkRequestBuilder<ReminderWorker>(intervalMinutes, TimeUnit.MINUTES)
        .setInitialDelay(intervalMinutes, TimeUnit.MINUTES)
        .setInputData(Data.Builder().putString(KEY_GROUP_ID, group.id).build())
        .addTag(WORK_TAG)
        .build()

      val policy = if (replaceExisting) {
        ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
      } else {
        ExistingPeriodicWorkPolicy.KEEP
      }

      workManager.enqueueUniquePeriodicWork(
        workName(group.id),
        policy,
        request,
      )
    }

    fun cancel(context: Context, id: String) {
      WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    private fun showSingleNotification(context: Context, title: String, body: String) {
      if (!hasNotificationPermission(context)) return

      val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pendingIntent = PendingIntent.getActivity(
        context,
        NOTIFICATION_ID,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_brain_tickler)
        .setColor(ACCENT_COLOR_INT)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setWhen(System.currentTimeMillis())
        .setShowWhen(true)
        .setAutoCancel(true)
        .setOnlyAlertOnce(false)
        .setContentIntent(pendingIntent)
        .build()

      try {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
      } catch (_: SecurityException) {
        // Permission was revoked right before posting.
      }
    }
  }
}
