package com.mpx.player.ui.screens.settings.categories

import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.player.components.playbacksheet.SubtitleSettingsSubPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleSettingsRowsTest {

    @Test
    fun `every SubtitleChoiceField has non-empty options and valid string resources`() {
        assertEquals(11, SubtitleChoiceField.entries.size)
        SubtitleChoiceField.entries.forEach { field ->
            assertTrue("${field.name} titleRes should be non-zero", field.titleRes != 0)
            assertTrue("${field.name} options should not be empty", field.options.isNotEmpty())
            assertTrue(
                "${field.name} option labelRes should be non-zero",
                field.options.all { it.labelRes != 0 },
            )
            assertTrue(
                "${field.name} defaultValue should exist in options",
                field.options.any { it.value.equals(field.defaultValue, ignoreCase = true) },
            )
        }
    }

    @Test
    fun `SubtitleSettingsSubPage maps 1-to-1 to SubtitleChoiceField`() {
        assertEquals(
            SubtitleChoiceField.entries,
            SubtitleSettingsSubPage.entries.map { it.choiceField },
        )
    }

    @Test
    fun `applyStylePreset resets textColor to Preset and applies smart ASS override`() {
        val start = AppSettings(subtitleTextColor = "Green", subtitleAssOverride = "Default")
        val updated = SubtitleSettingsSpec.applyStylePreset(start, "Yellow")

        assertEquals("Yellow", updated.subtitleStyle)
        assertEquals("Preset", updated.subtitleTextColor)
        assertEquals("Force", updated.subtitleAssOverride)
    }

    @Test
    fun `visual mutations upgrade Default ASS override to Force while preserving explicit modes`() {
        val defaultAss = AppSettings(subtitleAssOverride = "Default")
        assertEquals("Force", SubtitleSettingsSpec.applySize(defaultAss, "Large").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyScale(defaultAss, "125").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyTypeface(defaultAss, "Mono").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyBold(defaultAss, false).subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyShadow(defaultAss, true).subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyTextColor(defaultAss, "Cyan").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyBackgroundColor(defaultAss, "SemiBlack").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyBorderColor(defaultAss, "White").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyBorderThickness(defaultAss, "Thin").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyAlignment(defaultAss, "Top").subtitleAssOverride)
        assertEquals("Force", SubtitleSettingsSpec.applyBottomPadding(defaultAss, "Large").subtitleAssOverride)

        val explicitStrip = AppSettings(subtitleAssOverride = "Strip")
        assertEquals("Strip", SubtitleSettingsSpec.applySize(explicitStrip, "Small").subtitleAssOverride)
    }

    @Test
    fun `ASS override toggle and mode updates do not force unrelated fields`() {
        val start = AppSettings(subtitleAssOverride = "Default")
        assertFalse(SubtitleSettingsSpec.isAssOverrideEnabled(start))

        val enabled = SubtitleSettingsSpec.applyAssOverrideToggle(start, true)
        assertEquals("Force", enabled.subtitleAssOverride)
        assertTrue(SubtitleSettingsSpec.isAssOverrideEnabled(enabled))

        val scaled = SubtitleSettingsSpec.applyAssOverride(enabled, "Scale")
        assertEquals("Scale", scaled.subtitleAssOverride)

        val disabled = SubtitleSettingsSpec.applyAssOverrideToggle(scaled, false)
        assertEquals("Default", disabled.subtitleAssOverride)
        assertFalse(SubtitleSettingsSpec.isAssOverrideEnabled(disabled))
    }

    @Test
    fun `delay stepping clamps to range, resets cleanly, and formats seconds`() {
        val start = AppSettings(subtitleDelayMs = 0)
        val plus = SubtitleSettingsSpec.stepDelayMs(start, SubtitleSettingsSpec.DELAY_STEP_MS)
        assertEquals(100, plus.subtitleDelayMs)
        assertEquals("Default", plus.subtitleAssOverride)

        val clampedMax = SubtitleSettingsSpec.stepDelayMs(
            AppSettings(subtitleDelayMs = SubtitleSettingsSpec.DELAY_MAX_MS),
            SubtitleSettingsSpec.DELAY_STEP_MS,
        )
        assertEquals(SubtitleSettingsSpec.DELAY_MAX_MS, clampedMax.subtitleDelayMs)

        val clampedMin = SubtitleSettingsSpec.stepDelayMs(
            AppSettings(subtitleDelayMs = SubtitleSettingsSpec.DELAY_MIN_MS),
            -SubtitleSettingsSpec.DELAY_STEP_MS,
        )
        assertEquals(SubtitleSettingsSpec.DELAY_MIN_MS, clampedMin.subtitleDelayMs)

        assertEquals(0, SubtitleSettingsSpec.resetDelayMs(plus).subtitleDelayMs)
        assertEquals("0.00s", SubtitleSettingsSpec.formatDelaySeconds(0))
        assertEquals("+0.50s", SubtitleSettingsSpec.formatDelaySeconds(500))
        assertEquals("-1.20s", SubtitleSettingsSpec.formatDelaySeconds(-1200))
    }

    @Test
    fun `speed stepping uses 0_05 increments, clamps to range, resets, and formats`() {
        val start = AppSettings(subtitleSpeed = 1.0f)
        assertFalse(SubtitleSettingsSpec.hasCustomSpeed(start))

        val up = SubtitleSettingsSpec.stepSpeed(start, 1)
        assertEquals(1.05f, up.subtitleSpeed, 0.0001f)
        assertTrue(SubtitleSettingsSpec.hasCustomSpeed(up))
        assertEquals("Default", up.subtitleAssOverride)

        val down = SubtitleSettingsSpec.stepSpeed(up, -1)
        assertEquals(1.0f, down.subtitleSpeed, 0.0001f)
        assertFalse(SubtitleSettingsSpec.hasCustomSpeed(down))

        val clampedMax = SubtitleSettingsSpec.stepSpeed(
            AppSettings(subtitleSpeed = SubtitleSettingsSpec.SPEED_MAX),
            1,
        )
        assertEquals(SubtitleSettingsSpec.SPEED_MAX, clampedMax.subtitleSpeed, 0.0001f)

        val clampedMin = SubtitleSettingsSpec.stepSpeed(
            AppSettings(subtitleSpeed = SubtitleSettingsSpec.SPEED_MIN),
            -1,
        )
        assertEquals(SubtitleSettingsSpec.SPEED_MIN, clampedMin.subtitleSpeed, 0.0001f)

        assertEquals(1.0f, SubtitleSettingsSpec.resetSpeed(up).subtitleSpeed, 0.0001f)
        assertEquals("1.00×", SubtitleSettingsSpec.formatSpeed(1.0f))
        assertEquals("1.25×", SubtitleSettingsSpec.formatSpeed(1.25f))
    }
}
