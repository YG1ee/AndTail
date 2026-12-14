// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.util

import android.content.Intent
import com.tailscale.ipn.ui.model.Ipn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
class ShareIntentLoaderTest {
  @Test
  fun replacementImmediatelyClearsPreviousSelection() = runTest {
    val first = mock<Intent>()
    val second = mock<Intent>()
    val oldFiles = listOf(Ipn.OutgoingFile(Name = "old.txt", DeclaredSize = 1))
    val newFiles = listOf(Ipn.OutgoingFile(Name = "new.txt", DeclaredSize = 2))
    val result = CompletableDeferred<List<Ipn.OutgoingFile>>()
    val loader =
        ShareIntentLoader(this, StandardTestDispatcher(testScheduler)) { intent ->
          if (intent === first) oldFiles else result.await()
        }

    loader.load(first)
    runCurrent()
    assertEquals(oldFiles, loader.requestedTransfers.value)

    loader.load(second)
    assertTrue(loader.requestedTransfers.value.isEmpty())
    runCurrent()
    assertTrue(loader.requestedTransfers.value.isEmpty())

    result.complete(newFiles)
    runCurrent()
    assertEquals(newFiles, loader.requestedTransfers.value)
  }

  @Test
  fun latePreviousQueryCannotOverwriteLatestShare() = runTest {
    val first = mock<Intent>()
    val second = mock<Intent>()
    val oldFiles = listOf(Ipn.OutgoingFile(Name = "old.txt", DeclaredSize = 1))
    val newFiles = listOf(Ipn.OutgoingFile(Name = "new.txt", DeclaredSize = 2))
    val oldResult = CompletableDeferred<List<Ipn.OutgoingFile>>()
    val loader =
        ShareIntentLoader(this, StandardTestDispatcher(testScheduler)) { intent ->
          if (intent === first) {
            // Content-provider queries need not cooperate with cancellation.
            withContext(NonCancellable) { oldResult.await() }
          } else {
            newFiles
          }
        }

    loader.load(first)
    runCurrent()
    loader.load(second)
    runCurrent()
    assertEquals(newFiles, loader.requestedTransfers.value)

    oldResult.complete(oldFiles)
    runCurrent()
    assertEquals(newFiles, loader.requestedTransfers.value)
  }

  @Test
  fun emptyReplacementDoesNotKeepPreviousFiles() = runTest {
    val first = mock<Intent>()
    val oldFiles = listOf(Ipn.OutgoingFile(Name = "old.txt", DeclaredSize = 1))
    val loader =
        ShareIntentLoader(this, StandardTestDispatcher(testScheduler)) { intent ->
          if (intent === first) oldFiles else emptyList()
        }

    loader.load(first)
    runCurrent()
    assertEquals(oldFiles, loader.requestedTransfers.value)

    loader.load(mock<Intent>())
    runCurrent()
    assertTrue(loader.requestedTransfers.value.isEmpty())
  }
}
