// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.model

import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DuplicateNameException(message: String) : Exception(message)

class SettingPresetStore(private val prefs: SharedPreferences) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun getAllPresets(): List<SettingPreset> {
        val raw = prefs.getString(KEY_SAVED_PRESETS, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<SettingPreset>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveAllPresets(presets: List<SettingPreset>) {
        prefs.edit().putString(KEY_SAVED_PRESETS, json.encodeToString(presets)).apply()
    }

    fun listForTailnet(tailnetDomain: String): List<SettingPreset> {
        return getAllPresets().filter { it.tailnetDomain == tailnetDomain }
    }

    fun findByName(name: String, tailnetDomain: String): SettingPreset? {
        return getAllPresets().firstOrNull { it.name == name && it.tailnetDomain == tailnetDomain }
    }

    fun save(preset: SettingPreset): Result<Unit> {
        val validation = preset.validate()
        if (validation.isFailure) {
            return Result.failure(validation.exceptionOrNull()!!)
        }
        val allPresets = getAllPresets().toMutableList()
        if (allPresets.any { it.name == preset.name && it.tailnetDomain == preset.tailnetDomain }) {
            return Result.failure(
                DuplicateNameException(
                    "A preset named \"${preset.name}\" already exists for this tailnet."))
        }
        allPresets.add(preset)
        saveAllPresets(allPresets)
        return Result.success(Unit)
    }

    fun delete(name: String, tailnetDomain: String) {
        val allPresets = getAllPresets().toMutableList()
        allPresets.removeAll { it.name == name && it.tailnetDomain == tailnetDomain }
        saveAllPresets(allPresets)
    }

    fun rename(oldName: String, newName: String, tailnetDomain: String): Result<Unit> {
        val allPresets = getAllPresets().toMutableList()
        if (allPresets.any { it.name == newName && it.tailnetDomain == tailnetDomain }) {
            return Result.failure(
                DuplicateNameException(
                    "A preset named \"$newName\" already exists for this tailnet."))
        }
        val index =
            allPresets.indexOfFirst { it.name == oldName && it.tailnetDomain == tailnetDomain }
        if (index == -1) {
            return Result.failure(IllegalArgumentException("Preset \"$oldName\" not found."))
        }
        allPresets[index] = allPresets[index].copy(name = newName)
        saveAllPresets(allPresets)
        return Result.success(Unit)
    }

    companion object {
        private const val KEY_SAVED_PRESETS = "saved_presets"
    }
}
