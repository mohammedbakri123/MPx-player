package com.mpx.player.ui.app

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.util.LocaleHelper
import com.mpx.player.util.TvUtils

/**
 * Groups the Activity-owned permission and SAF file pickers passed into [MpxApp].
 */
data class MpxActivityLaunchers(
    val localPermissionLauncher: ActivityResultLauncher<String>,
    val localPermissionHandler: ActivityResultHandler<Boolean>,
    val musicPermissionLauncher: ActivityResultLauncher<String>,
    val musicPermissionHandler: ActivityResultHandler<Boolean>,
    val subtitleLauncher: ActivityResultLauncher<Array<String>>,
    val subtitleHandler: ActivityResultHandler<Uri?>,
    val mpvConfigFolderLauncher: ActivityResultLauncher<Uri?>,
    val mpvConfigFolderHandler: ActivityResultHandler<Uri?>,
    val usbFolderLauncher: ActivityResultLauncher<Uri?>,
    val usbFolderHandler: ActivityResultHandler<Uri?>,
    val settingsExportLauncher: ActivityResultLauncher<String>,
    val settingsExportHandler: ActivityResultHandler<Uri?>,
    val settingsImportLauncher: ActivityResultLauncher<Array<String>>,
    val settingsImportHandler: ActivityResultHandler<Uri?>,
)

/**
 * Callbacks updating live Activity appearance/locale state when Settings change.
 */
data class MpxAppearanceCallbacks(
    val onLanguageChanged: (String) -> Unit,
    val onThemeChanged: (String) -> Unit,
    val onPaletteChanged: (String) -> Unit,
    val onThemeColorChanged: (String) -> Unit,
    val onAppearanceChanged: (AppSettings) -> Unit,
)

/**
 * Provides localized [LocalContext], [LocalConfiguration], [LocalLayoutDirection],
 * [LocalIsTv], and [LocalActivityResultRegistryOwner] consistently for both
 * [com.mpx.player.MainActivity] and [com.mpx.player.ui.screens.player.PlayerActivity].
 */
@Composable
fun MpxLocalizedCompositionHost(
    activity: ComponentActivity,
    language: String,
    configEpoch: Int,
    liveSystemUiMode: Int,
    liveConfiguration: Configuration? = null,
    content: @Composable () -> Unit,
) {
    val targetLocale = remember(language) {
        LocaleHelper.getLocale(language)
    }
    val isRtl = remember(targetLocale) {
        LocaleHelper.isRtl(targetLocale)
    }
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val localizedConfig = remember(activity, targetLocale, configEpoch, liveSystemUiMode, liveConfiguration) {
        Configuration(liveConfiguration ?: activity.resources.configuration).apply {
            setLocale(targetLocale)
            setLayoutDirection(targetLocale)
            val nightBits = liveSystemUiMode and Configuration.UI_MODE_NIGHT_MASK
            if (nightBits != Configuration.UI_MODE_NIGHT_UNDEFINED) {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
            }
        }
    }
    val localizedContext = remember(activity, localizedConfig) {
        activity.createConfigurationContext(localizedConfig)
    }
    val isTv = remember(activity, configEpoch) {
        TvUtils.isTelevisionDevice(activity)
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalLayoutDirection provides layoutDirection,
        LocalIsTv provides isTv,
        LocalActivityResultRegistryOwner provides activity,
    ) {
        content()
    }
}
