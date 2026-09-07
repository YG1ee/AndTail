// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.model

import kotlinx.serialization.Serializable

@Serializable
data class SettingPreset(
    val name: String,
    val tailnetDomain: String,
    val mode: String,
    val packages: List<String>,
    val exitNode: String? = null,
)

fun SettingPreset.validate(): Result<SettingPreset> {
    if (name.isBlank()) {
        return Result.failure(IllegalArgumentException("Preset name must not be blank"))
    }
    if (mode !in setOf("include", "exclude")) {
        return Result.failure(IllegalArgumentException("Invalid mode: $mode"))
    }
    val blankPackage = packages.firstOrNull { it.isBlank() }
    if (blankPackage != null) {
        return Result.failure(IllegalArgumentException("Package list contains blank entry"))
    }
    return Result.success(this)
}
