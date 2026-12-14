package com.mpx.player.ui.screens.settings

import com.mpx.player.domain.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Shared reorder / hide / show / reset state controller for customizable comma-separated
 * player layouts (menu, header, transport, playback sheet sections, and quick tiles).
 */
internal class SettingsLayoutController(
    private val allIds: List<String>,
    private val parse: (raw: String, hiddenRaw: String) -> List<String>,
    private val readRaw: (AppSettings) -> Pair<String, String>,
    private val writeRaw: (AppSettings, visibleRaw: String, hiddenRaw: String) -> AppSettings,
    private val canHide: (currentVisible: List<String>, id: String) -> Boolean = { _, _ -> true },
    private val guardShowMembership: Boolean = true,
    private val normalizeBeforeSave: Boolean = false,
    settingsFlow: StateFlow<AppSettings>,
    scope: CoroutineScope,
    private val currentSettings: () -> AppSettings,
    private val saveSettings: (AppSettings) -> Unit,
) {
    private fun parseFrom(settings: AppSettings): List<String> {
        val (raw, hiddenRaw) = readRaw(settings)
        return parse(raw, hiddenRaw)
    }

    val visibleItems: StateFlow<List<String>> =
        settingsFlow.map(::parseFrom).stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = parseFrom(settingsFlow.value),
        )

    val hiddenItems: StateFlow<List<String>> =
        settingsFlow.map { settings ->
            val visible = parseFrom(settings)
            allIds.filter { it !in visible }
        }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = allIds.filter { it !in parseFrom(settingsFlow.value) },
        )

    private fun applyVisible(next: List<String>) {
        val normalized = if (normalizeBeforeSave) {
            parse(
                next.joinToString(","),
                (allIds - next.toSet()).joinToString(","),
            )
        } else {
            next
        }
        val hiddenRaw = (allIds - normalized.toSet()).joinToString(",")
        saveSettings(writeRaw(currentSettings(), normalized.joinToString(","), hiddenRaw))
    }

    fun moveUp(id: String) = moveBy(id, delta = -1)

    fun moveDown(id: String) = moveBy(id, delta = 1)

    private fun moveBy(id: String, delta: Int) {
        val visible = visibleItems.value.toMutableList()
        val index = visible.indexOf(id)
        val target = index + delta
        if (index < 0 || target !in visible.indices) return
        val moved = visible.removeAt(index)
        visible.add(target, moved)
        applyVisible(visible)
    }

    fun hide(id: String) {
        val current = visibleItems.value
        if (!canHide(current, id)) return
        applyVisible(current - id)
    }

    fun show(id: String) {
        if (guardShowMembership && (id !in allIds || id in visibleItems.value)) return
        applyVisible(visibleItems.value + id)
    }

    fun reset() {
        applyVisible(allIds)
    }
}
