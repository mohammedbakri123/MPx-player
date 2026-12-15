package com.mpx.player.ui.screens.settings.appicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconCatalogTest {

    @Test
    fun catalogHasUniquePairsAndAliases() {
        val entries = LauncherIcon.entries
        assertTrue(entries.isNotEmpty())
        assertEquals(entries.size, entries.map { it.background to it.mark }.toSet().size)
        assertEquals(entries.size, entries.map { it.aliasName }.toSet().size)
    }

    @Test
    fun everyBackgroundHasAtLeastOneReadableMark() {
        for (bg in IconBackground.entries) {
            val marks = LauncherIcon.marksFor(bg)
            assertTrue("Background ${bg.key} should have at least one mark", marks.isNotEmpty())
        }
    }

    @Test
    fun defaultIconIsBlackLight3d() {
        assertEquals(IconBackground.Black, LauncherIcon.Default.background)
        assertEquals(IconMark.Light3d, LauncherIcon.Default.mark)
        assertEquals("com.mpx.player.IconBlackLight3d", LauncherIcon.Default.aliasName)
        assertNotNull(LauncherIcon.of(IconBackground.Black, IconMark.Light3d))
    }

    @Test
    fun resolveKeepsReadableMarkOrFallsBackToLeadMark() {
        val preserved = LauncherIcon.resolve(IconBackground.Black, IconMark.Gradient)
        assertEquals(IconBackground.Black, preserved.background)
        assertEquals(IconMark.Gradient, preserved.mark)

        // MonoBlack is not curated on Black -> falls back to Black's lead mark (Light3d).
        val fallback = LauncherIcon.resolve(IconBackground.Black, IconMark.MonoBlack)
        assertEquals(IconBackground.Black, fallback.background)
        assertEquals(IconMark.Light3d, fallback.mark)
    }
}
