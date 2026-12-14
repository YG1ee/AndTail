// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.notifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AndTailUpdateCheckerTest {
  @Test
  fun onlyNewerStableVersionsAreOffered() {
    assertEquals("1.10.10", newerAndTailVersion("1.10.9", "v1.10.10"))
    assertEquals("1.11.0", newerAndTailVersion("1.10.99", "v1.11.0"))
    assertEquals("2.0.0", newerAndTailVersion("1.10.99", "v2.0.0"))
    assertNull(newerAndTailVersion("1.10.5", "v1.10.5"))
    assertNull(newerAndTailVersion("1.10.5", "v1.10.4"))
    assertNull(newerAndTailVersion("1.10.5", "v1.10.6-rc.1"))
    assertNull(newerAndTailVersion("1.10.5", "nightly"))
  }
}
