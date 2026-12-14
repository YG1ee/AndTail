// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.util

import android.content.Intent
import com.tailscale.ipn.ui.model.Ipn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Called on the main thread. Only the latest share may publish its files, even if an
// earlier content-provider query keeps running after cancellation.
internal class ShareIntentLoader(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val loadFiles: suspend (Intent) -> List<Ipn.OutgoingFile>,
) {
  private val files = MutableStateFlow<List<Ipn.OutgoingFile>>(emptyList())
  val requestedTransfers = files.asStateFlow()
  private var loadJob: Job? = null

  fun load(intent: Intent) {
    loadJob?.cancel()
    files.value = emptyList()
    loadJob = scope.launch {
      val pendingFiles = withContext(dispatcher) { loadFiles(intent) }
      files.value = pendingFiles
    }
  }
}
