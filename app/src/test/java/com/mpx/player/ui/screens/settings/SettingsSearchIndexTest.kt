package com.mpx.player.ui.screens.settings

import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class SettingsSearchIndexTest {

    /**
     * `AppSettings` fields that intentionally do NOT live in Settings screens:
     * internal persistence state or playback-sheet-only per-video/EQ controls.
     * Any other `AppSettings` field MUST be covered by [buildSettingsSearchIndex].
     */
    private val nonSettingsFields: Set<String> = setOf(
        // Internal state persisted in AppSettings
        "playerTutorialSeen",
        "lastTabRoute",
        "skippedUpdateTag",
        "savedBrightness",
        "lastPopupPlayPosition",
        // Playback-sheet-only video/audio/EQ controls (not exposed in Settings)
        "audioDelayMs",
        "videoZoom",
        "videoBrightness",
        "videoContrast",
        "videoSaturation",
        "videoGamma",
        "videoDeband",
        "hdrToneMapping",
        "videoMirror",
        "videoFlipVertical",
        "musicEqEnabled",
        "musicEqPreset",
        "musicEqBands",
        // Music overflow-menu toggle (issue #681, not exposed in Settings screens)
        "musicPlaySingleFile",
    )

    private fun appSettingsFieldNames(): Set<String> =
        AppSettings::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()

    @Test
    fun `every Settings-reachable AppSettings field is covered by the search index`() {
        val allFields = appSettingsFieldNames()
        val indexedFields = buildSettingsSearchIndex()
            .flatMap { it.settingFields }
            .toSet()

        val missing = (allFields - nonSettingsFields - indexedFields).sorted()
        assertTrue(
            "Settings-reachable AppSettings fields missing from buildSettingsSearchIndex(): $missing",
            missing.isEmpty(),
        )

        val unknownIndexed = (indexedFields - allFields).sorted()
        assertTrue(
            "buildSettingsSearchIndex() references unknown AppSettings fields: $unknownIndexed",
            unknownIndexed.isEmpty(),
        )

        val unknownExcluded = (nonSettingsFields - allFields).sorted()
        assertTrue(
            "nonSettingsFields allowlist references unknown AppSettings fields: $unknownExcluded",
            unknownExcluded.isEmpty(),
        )

        val overlap = (indexedFields intersect nonSettingsFields).sorted()
        assertTrue(
            "Fields listed in both buildSettingsSearchIndex() and nonSettingsFields: $overlap",
            overlap.isEmpty(),
        )
    }

    @Test
    fun `every search entry targets a valid destination and has unique LazyColumn key`() {
        val entries = buildSettingsSearchIndex()
        assertTrue("Search index should not be empty", entries.isNotEmpty())

        val invalidTargets = entries
            .map { it.targetCategory }
            .filter { it !in SettingsDestination.allTargets }
            .distinct()
        assertTrue("Invalid search targets: $invalidTargets", invalidTargets.isEmpty())

        val coveredRoots = entries.map { it.targetCategory }.toSet()
        val missingRoots = (SettingsDestination.rootCategories - coveredRoots).sorted()
        assertTrue("Root categories missing from search index: $missingRoots", missingRoots.isEmpty())

        val seenKeys = mutableSetOf<String>()
        val duplicates = mutableListOf<String>()
        entries.forEach { entry ->
            assertTrue("titleRes must be non-zero for ${entry.targetCategory}", entry.titleRes != 0)
            if (entry.subtitleRes != null) {
                assertTrue("subtitleRes must be non-zero for ${entry.targetCategory}", entry.subtitleRes != 0)
            }
            assertTrue("keywords must not be blank for ${entry.targetCategory}", entry.keywords.isNotBlank())
            val key = "${entry.targetCategory}:${entry.titleRes}"
            if (!seenKeys.add(key)) {
                duplicates.add(key)
            }
        }
        assertTrue("Duplicate (targetCategory, titleRes) keys in search index: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `restructured settings resolve to their new destinations`() {
        val fieldToTargets = buildSettingsSearchIndex()
            .flatMap { entry -> entry.settingFields.map { field -> field to entry.targetCategory } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, targets) -> targets.toSet() }

        val expectedDestinations = mapOf(
            "decoderMode" to SettingsDestination.PLAYER,
            "appLanguage" to SettingsDestination.APPEARANCE,
            "blacklistedFolders" to SettingsDestination.LIST,
            "showContinueWatching" to SettingsDestination.LIST,
            "dimWatchedVideos" to SettingsDestination.LIST,
            "markNewVideos" to SettingsDestination.LIST,
            "volumeBoostEnabled" to SettingsDestination.PLAYER,
            "replayGainMode" to SettingsDestination.PLAYER,
            "preferredAudioLanguage" to SettingsDestination.SUBTITLE,
            "preferredSubtitleLanguage" to SettingsDestination.SUBTITLE,
            "appUpdateAutoCheck" to SettingsDestination.ADVANCED,
            "appUpdateIncludeBeta" to SettingsDestination.ADVANCED,
            "popupPlayEnabled" to SettingsDestination.OVERLAY_SETTINGS,
            "popupPlayControls" to SettingsDestination.OVERLAY_SETTINGS,
            "popupPlaySize" to SettingsDestination.OVERLAY_SETTINGS,
            "popupPlayPosition" to SettingsDestination.OVERLAY_SETTINGS,
            "primarySortField" to SettingsDestination.LIST,
            "localViewMode" to SettingsDestination.LIST,
            "thumbnailSize" to SettingsDestination.LIST,
            "videoGridColumns" to SettingsDestination.LIST,
            "folderGridColumns" to SettingsDestination.LIST,
            "showAudioWithVideo" to SettingsDestination.LIST,
            "gestureSliderSize" to SettingsDestination.GESTURES,
        )

        expectedDestinations.forEach { (field, expectedTarget) ->
            assertEquals(
                "Field $field should target $expectedTarget",
                setOf(expectedTarget),
                fieldToTargets[field],
            )
        }
    }
}
