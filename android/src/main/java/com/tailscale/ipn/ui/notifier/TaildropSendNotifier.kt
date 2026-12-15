// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.notifier

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.text.format.Formatter
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tailscale.ipn.App
import com.tailscale.ipn.R
import com.tailscale.ipn.ui.model.Ipn
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// Shows progress, then the result, of one outgoing Taildrop send as a notification in its own
// channel (App.SEND_CHANNEL_ID) so users can turn it off without affecting received-file alerts.
class TaildropSendNotifier(
    context: Context,
    private val scope: CoroutineScope,
    private val peerName: String,
    private val files: List<Ipn.OutgoingFile>,
) {
  private val context = context.applicationContext
  private val ids = files.map { it.ID }.toSet()
  private val notificationId = NOTIFICATION_ID_BASE xor ids.hashCode()
  private val totalBytes = files.sumOf { it.DeclaredSize }
  private val sizeKnown = files.all { it.DeclaredSize > 0 }

  private var job: Job? = null
  private var finished = false
  private var lastSent = 0L
  private var lastTime = 0L
  private var speed = 0.0 // bytes/sec, exponentially smoothed

  fun start() {
    if (!canNotify()) return
    postProgress(sent = 0, completed = 0)
    job = scope.launch {
      Notifier.outgoingFiles.collect { all ->
        val mine = all.orEmpty().filter { it.ID in ids }
        if (mine.isEmpty()) return@collect
        postProgress(
            sent = mine.sumOf { it.Sent },
            completed = mine.count { it.Finished && it.Succeeded },
        )
      }
    }
  }

  // Called with the final result of the whole send; replaces the progress notification.
  fun finish(success: Boolean) {
    synchronized(this) { finished = true }
    job?.cancel()
    if (!canNotify()) return

    val title: String
    val text: String
    if (success) {
      title = context.getString(R.string.taildrop_send_done_title, peerName)
      text =
          if (files.size == 1) context.getString(R.string.taildrop_send_done_body_one)
          else context.getString(R.string.taildrop_send_done_body_many, files.size)
    } else {
      title = context.getString(R.string.taildrop_send_failed_title, peerName)
      text = context.getString(R.string.taildrop_send_failed_body)
    }
    val n =
        NotificationCompat.Builder(context, App.SEND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()
    NotificationManagerCompat.from(context).notify(notificationId, n)
  }

  @Synchronized
  private fun postProgress(sent: Long, completed: Int) {
    if (finished) return

    val now = SystemClock.elapsedRealtime()
    if (lastTime != 0L && now > lastTime && sent >= lastSent) {
      val instant = (sent - lastSent) * 1000.0 / (now - lastTime)
      speed = if (speed == 0.0) instant else speed * 0.7 + instant * 0.3
    }
    lastSent = sent
    lastTime = now

    val percent =
        if (sizeKnown && totalBytes > 0) (sent * 100.0 / totalBytes).roundToInt().coerceIn(0, 100)
        else null

    val parts = mutableListOf<String>()
    if (percent != null) {
      parts += "$percent%"
      if (speed > 0) {
        val rate = Formatter.formatFileSize(context, speed.toLong())
        parts += context.getString(R.string.taildrop_send_speed, rate)
      }
      if (files.size > 1) {
        parts += context.getString(R.string.taildrop_send_file_count, completed, files.size)
      }
    }
    val text =
        if (parts.isEmpty()) context.getString(R.string.taildrop_send_in_progress)
        else parts.joinToString(" · ")

    val b =
        NotificationCompat.Builder(context, App.SEND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.taildrop_send_progress_title, peerName))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent ?: 0, percent == null)
    NotificationManagerCompat.from(context).notify(notificationId, b.build())
  }

  private fun canNotify() =
      ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED

  companion object {
    // Well clear of the fixed notification IDs (1, 2, 3).
    private const val NOTIFICATION_ID_BASE = 0x7D000000
  }
}
