// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.notifier

import android.content.Context
import android.os.SystemClock
import com.tailscale.ipn.BuildConfig
import com.tailscale.ipn.R
import com.tailscale.ipn.ui.model.Health
import com.tailscale.ipn.util.TSLog
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class AndTailUpdateChecker(private val context: Context, private val scope: CoroutineScope) {
  private companion object {
    const val TAG = "AndTailUpdateChecker"
    const val LATEST_RELEASE_URL = "https://api.github.com/repos/YG1ee/AndTail/releases/latest"
    const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    const val TIMEOUT_MS = 5000
    val json = Json { ignoreUnknownKeys = true }
  }

  @Serializable private data class Release(@SerialName("tag_name") val tagName: String)

  private val installedVersion = BuildConfig.VERSION_NAME.substringBefore('+')
  private val checkMutex = Mutex()
  private var lastCheckMillis: Long? = null
  private val _warning = MutableStateFlow<Health.UnhealthyState?>(null)
  val warning = _warning.asStateFlow()

  fun refresh() {
    scope.launch(Dispatchers.IO) {
      if (!checkMutex.tryLock()) return@launch
      try {
        val now = SystemClock.elapsedRealtime()
        val lastCheck = lastCheckMillis
        if (lastCheck != null && now - lastCheck < CHECK_INTERVAL_MS) return@launch
        lastCheckMillis = now
        _warning.value = checkForUpdate()
      } finally {
        checkMutex.unlock()
      }
    }
  }

  private fun checkForUpdate(): Health.UnhealthyState? {
    val releaseTag =
        try {
          val connection = URL(LATEST_RELEASE_URL).openConnection() as HttpsURLConnection
          try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.inputStream.bufferedReader().use {
              json.decodeFromString<Release>(it.readText()).tagName
            }
          } finally {
            connection.disconnect()
          }
        } catch (e: IOException) {
          TSLog.d(TAG, "Could not check for an AndTail update: $e")
          return null
        } catch (e: SerializationException) {
          TSLog.d(TAG, "Could not read the latest AndTail release: $e")
          return null
        }

    val latestVersion = newerAndTailVersion(installedVersion, releaseTag) ?: return null
    return Health.UnhealthyState(
        WarnableCode = "andtail-update-available",
        Severity = Health.Severity.low,
        Title = context.getString(R.string.andtail_update_available),
        Text =
            context.getString(R.string.andtail_update_description, installedVersion, latestVersion),
    )
  }
}

private val releaseVersionPattern = Regex("""v?(\d+)\.(\d+)\.(\d+)""")

internal fun newerAndTailVersion(installedVersion: String, releaseTag: String): String? {
  val installed = releaseVersionPattern.matchEntire(installedVersion) ?: return null
  val latest = releaseVersionPattern.matchEntire(releaseTag) ?: return null
  val installedParts = installed.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
  val latestParts = latest.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
  for ((current, available) in installedParts.zip(latestParts)) {
    if (current != available) {
      return releaseTag.removePrefix("v").takeIf { available > current }
    }
  }
  return null
}
