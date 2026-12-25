package com.example.myreminder.runtime

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.example.myreminder.MainActivity
import com.example.myreminder.R
import com.example.myreminder.domain.*

class ReminderNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    fun channelId(item: ReminderItem) = "item_" + item.id
    fun ensureChannel(item: ReminderItem) {
        val id = channelId(item)
        val descriptionText = NotificationChannelPolicy.description(item.category.label)
        val existing = manager.getNotificationChannel(id)
        if (existing != null) {
            if (NotificationChannelPolicy.needsUpdate(existing.name, existing.description, item.title, item.category.label)) {
                val updated = NotificationChannel(id, item.title, existing.importance).apply {
                    description = descriptionText
                }
                manager.createNotificationChannel(updated)
            }
            return
        }
        val channel = NotificationChannel(id, item.title, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = descriptionText
            enableVibration(item.vibrate)
            setSound(if (item.sound) RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) else null,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }
    fun available(item: ReminderItem): Boolean {
        ensureChannel(item)
        return manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            manager.getNotificationChannel(channelId(item))?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun show(item: ReminderItem, occurrence: Occurrence) {
        if (!available(item)) return
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = ("myreminder://open/" + Uri.encode(occurrence.key)).toUri()
        }
        val openPi = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context, channelId(item))
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(item.title).setContentText(item.category.label + if (item.category.repeats) "：完了するまでお知らせします" else "")
            .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(openPi).setAutoCancel(!item.category.repeats).setOnlyAlertOnce(false)
        if (item.category.repeats) {
            val complete = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_COMPLETE
                data = ("myreminder://complete/" + Uri.encode(occurrence.key)).toUri()
                putExtra("key", occurrence.key)
            }
            val skip = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = ("myreminder://skip/" + Uri.encode(occurrence.key)).toUri()
                putExtra("skipKey", occurrence.key)
            }
            builder.addAction(Notification.Action.Builder(null, "完了", PendingIntent.getBroadcast(context, 0, complete,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
            builder.addAction(Notification.Action.Builder(null, "スキップ", PendingIntent.getActivity(context, 0, skip,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
        }
        try { manager.notify(occurrence.key, 1, builder.build()) } catch (_: SecurityException) { /* revoked while posting */ }
    }
    fun removeItem(itemId: String) {
        val channel = "item_" + itemId
        // Read OS notifications so deletion also covers commute notices and erased history.
        manager.activeNotifications.filter { it.notification.channelId == channel }.forEach {
            manager.cancel(it.tag, it.id)
        }
        manager.deleteNotificationChannel(channel)
    }
    fun cancel(key: String) { manager.cancel(key, 1) }
    fun cancelAllReminders() { manager.cancelAll() }
}
