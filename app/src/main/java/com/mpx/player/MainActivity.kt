package com.mpx.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.network.SharedLink
import com.mpx.player.playback.ExternalMediaIntent
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackService
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.app.MpxActivityLaunchers
import com.mpx.player.ui.app.MpxApp
import com.mpx.player.ui.app.MpxAppearanceCallbacks
import com.mpx.player.ui.app.MpxLocalizedCompositionHost
import com.mpx.player.ui.screens.player.PlayerActivity
import com.mpx.player.ui.screens.settings.appicon.LauncherIconManager
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.isSystemAnimatorDisabled
import com.mpx.player.util.LocaleHelper
import java.util.Locale
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    // Migration Phase 1c: dependencies come from Koin, not from
    // construction here. Both are `single` instances declared in
    // di/AppModule and di/PlaybackModule.
    private val settingsRepository: AppSettingsRepository by inject()
    private val playbackCoordinator: PlaybackCoordinator by inject()

    private var currentSettings by mutableStateOf(AppSettings())
    private var openPlayerOnStart by mutableStateOf(false)
    // Issue #416: a link shared to the app — the URL pre-fills the
    // Network tab's field. Same pattern as the player-open flag
    // above: set from the intent (onCreate and onNewIntent), read
    // by MpxApp, cleared once the Network screen consumes it.
    private var sharedNetworkUrlOnStart by mutableStateOf<String?>(null)
    // Issue #248: bumps on every handled configuration change (see
    // onConfigurationChanged below). The setContent remembers for the
    // localized context/config are keyed on it, so a dark-mode toggle,
    // font-scale or density change rebuilds them from the live
    // resources.configuration instead of leaving the stale snapshot
    // that isSystemInDarkTheme() reads through LocalConfiguration.
    private var configEpoch by mutableIntStateOf(0)
    // Live system uiMode captured before attachBaseContext() freezes
    // resources.configuration via createConfigurationContext(), and
    // updated on every onConfigurationChanged(newConfig). This lets
    // "System" theme and system bars flip immediately when the device's
    // Dark/Light mode changes without restarting the app.
    private var liveSystemUiMode by mutableIntStateOf(Configuration.UI_MODE_NIGHT_UNDEFINED)
    private var isAudioSheetExpanded by mutableStateOf(false)
    private var isLaunchingPlayerActivity = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    // Activity-result launchers MUST be Activity properties (registerForActivityResult).
    // rememberLauncherForActivityResult crashes in this app even above the NavHost:
    // LocalActivityResultRegistryOwner is not provided in this composition.
    val localPermissionHandler = ActivityResultHandler<Boolean>()
    val musicPermissionHandler = ActivityResultHandler<Boolean>()
    val subtitleHandler = ActivityResultHandler<android.net.Uri?>()
    val localPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> localPermissionHandler.invoke(granted) }
    val musicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> musicPermissionHandler.invoke(granted) }
    val subtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> subtitleHandler.invoke(uri) }
    // Issue #432: the mpv config folder picker — same pattern as the
    // SD-card picker above (launcher on the Activity, the Advanced
    // screen only supplies the callback). NEVER
    // rememberLauncherForActivityResult inside a NavHost destination.
    val mpvConfigFolderHandler = ActivityResultHandler<android.net.Uri?>()
    val mpvConfigFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> mpvConfigFolderHandler.invoke(uri) }
    // USB OTG storage: the drive-root picker — same pattern as the mpv
    // config folder picker above (launcher on the Activity, the List
    // settings section only supplies the callback).
    val usbFolderHandler = ActivityResultHandler<android.net.Uri?>()
    val usbFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> usbFolderHandler.invoke(uri) }
    // Issue #433: the full-settings XML export/import pickers — same
    // pattern as the subtitle picker above (launcher on the Activity,
    // the destination only supplies the callback).
    val settingsExportHandler = ActivityResultHandler<android.net.Uri?>()
    val settingsImportHandler = ActivityResultHandler<android.net.Uri?>()
    val settingsExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/xml"),
    ) { uri -> settingsExportHandler.invoke(uri) }
    val settingsImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> settingsImportHandler.invoke(uri) }

    override fun attachBaseContext(newBase: Context) {
        liveSystemUiMode = newBase.resources.configuration.uiMode
        // #437: apply the stored app theme's night mode first, so the
        // launch (splash) theme and all night-qualified resources
        // follow MPx's theme setting, not the phone's system theme.
        val themed = applyAppThemeNightMode(newBase)
        val lang = LocaleHelper.getPersistedLanguage(themed)
        val locale = LocaleHelper.getLocale(lang)
        Locale.setDefault(locale)
        val localized = LocaleHelper.createLocalizedContext(themed, locale)
        super.attachBaseContext(localized)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // #171: the manifest launch theme is Theme.MPx.Splash so cold start
        // shows the branded splash; switch back to the normal theme before
        // the window is created so the running UI is unaffected.
        setTheme(R.style.Theme_MPx)
        super.onCreate(savedInstanceState)
        currentSettings = settingsRepository.load()
        runCatching { LauncherIconManager.reconcile(applicationContext) }
        LauncherIconManager.refreshTaskIcon(this)

        checkOpenPlayerIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val launchers = MpxActivityLaunchers(
            localPermissionLauncher = localPermissionLauncher,
            localPermissionHandler = localPermissionHandler,
            musicPermissionLauncher = musicPermissionLauncher,
            musicPermissionHandler = musicPermissionHandler,
            subtitleLauncher = subtitleLauncher,
            subtitleHandler = subtitleHandler,
            mpvConfigFolderLauncher = mpvConfigFolderLauncher,
            mpvConfigFolderHandler = mpvConfigFolderHandler,
            usbFolderLauncher = usbFolderLauncher,
            usbFolderHandler = usbFolderHandler,
            settingsExportLauncher = settingsExportLauncher,
            settingsExportHandler = settingsExportHandler,
            settingsImportLauncher = settingsImportLauncher,
            settingsImportHandler = settingsImportHandler,
        )
        val appearanceCallbacks = MpxAppearanceCallbacks(
            onLanguageChanged = { newLang ->
                currentSettings = currentSettings.copy(appLanguage = newLang)
                val persisted = settingsRepository.load()
                settingsRepository.save(persisted.copy(appLanguage = newLang), commit = false)
                LocaleHelper.applyAppLocale(this@MainActivity, newLang)
            },
            onThemeChanged = { newTheme ->
                currentSettings = currentSettings.copy(appTheme = newTheme)
            },
            onPaletteChanged = { newPalette ->
                currentSettings = currentSettings.copy(colorPalette = newPalette)
            },
            onThemeColorChanged = { newThemeColor ->
                currentSettings = currentSettings.copy(themeColor = newThemeColor)
            },
            onAppearanceChanged = { updated ->
                currentSettings = updated
            },
        )

        setContent {
            // Issue #365: the status/navigation bars follow the app
            // theme — the same resolution MpxTheme uses below (System
            // follows the device, legacy Midnight/Classic read as Dark).
            // Transparent scrims, so the app background shows through
            // edge to edge; the Scaffold owns the insets, so the layout
            // does not move.
            val systemIsDark = when (liveSystemUiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> true
                Configuration.UI_MODE_NIGHT_NO -> false
                else -> isSystemInDarkTheme()
            }
            val isDarkTheme = when (currentSettings.appTheme) {
                "Light" -> false
                "Dark", "Midnight", "Classic" -> true
                else -> systemIsDark
            }
            val useDarkBars = isAudioSheetExpanded || isDarkTheme
            LaunchedEffect(useDarkBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkBars) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (useDarkBars) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
            }

            MpxLocalizedCompositionHost(
                activity = this@MainActivity,
                language = currentSettings.appLanguage,
                configEpoch = configEpoch,
                liveSystemUiMode = liveSystemUiMode,
            ) {
                MpxTheme(settings = currentSettings) {
                    MpxApp(
                        launchers = launchers,
                        playbackCoordinator = playbackCoordinator,
                        settingsRepository = settingsRepository,
                        appearanceSettings = currentSettings,
                        appearanceCallbacks = appearanceCallbacks,
                        openPlayerRequested = openPlayerOnStart,
                        onResetOpenPlayer = { openPlayerOnStart = false },
                        onLaunchPlayerActivity = { fromMiniPlayer ->
                            launchPlayerActivity(fromMiniPlayer)
                        },
                        sharedNetworkUrl = sharedNetworkUrlOnStart,
                        onSharedNetworkUrlConsumed = { sharedNetworkUrlOnStart = null },
                        onAudioSheetExpandedChanged = { expanded ->
                            isAudioSheetExpanded = expanded
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        checkOpenPlayerIntent(intent)
    }

    private fun checkOpenPlayerIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true ||
            intent?.action == PlaybackService.ACTION_OPEN_PLAYER
        ) {
            openPlayerOnStart = true
        }
        // Issue #416: a link shared to the app (ACTION_SEND text or
        // ACTION_VIEW http/https) lands in the Network tab (#435).
        // Local file / playlist intents (ACTION_VIEW content/file) open
        // directly in the player.
        if (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_VIEW) {
            when (val resolved = ExternalMediaIntent.resolve(this, intent)) {
                is ExternalMediaIntent.Resolution.Queue -> {
                    playbackCoordinator.playQueue(resolved.items, startIndex = 0, autoPlay = true)
                    openPlayerOnStart = true
                }
                is ExternalMediaIntent.Resolution.Error -> {
                    playbackCoordinator.reportLoadError(resolved.message)
                    val notification = playbackCoordinator.state.userNotification ?: resolved.message
                    Toast.makeText(this, notification, Toast.LENGTH_LONG).show()
                }
                null -> {
                    val sharedUrl = SharedLink.urlFromIntent(intent)
                    if (sharedUrl != null) {
                        sharedNetworkUrlOnStart = sharedUrl
                    } else {
                        Toast.makeText(this, getString(R.string.share_no_link), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun launchPlayerActivity(fromMiniPlayer: Boolean) {
        val liveItem = playbackCoordinator.playbackState.value.currentItem
        val intent = PlayerActivity.createIntent(
            context = this,
            item = liveItem,
            fromMiniPlayer = fromMiniPlayer,
        )
        isLaunchingPlayerActivity = true
        startActivity(intent)
        if (!isSystemAnimatorDisabled(this) && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val enterAnim = if (fromMiniPlayer) {
                R.anim.mpx_player_slide_in_up
            } else {
                R.anim.mpx_player_fade_in
            }
            @Suppress("DEPRECATION")
            overridePendingTransition(enterAnim, 0)
        }
    }

    override fun onStart() {
        super.onStart()
        isLaunchingPlayerActivity = false
    }

    override fun onResume() {
        super.onResume()
        isLaunchingPlayerActivity = false
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) {
            if (!playbackCoordinator.isPlayerActivityVisible &&
                !playbackCoordinator.isPipActive.value &&
                !playbackCoordinator.isBackgroundPlayEnabled()
            ) {
                stopPlaybackAndClearBackground()
            }
            return
        }
        if (!isLaunchingPlayerActivity &&
            !playbackCoordinator.isPlayerActivityVisible &&
            !playbackCoordinator.isPipActive.value
        ) {
            val state = playbackCoordinator.playbackState.value
            val allowBackground = state.currentItem?.isAudioPlayback == true || settingsRepository.load().backgroundPlay
            if (allowBackground && state.isPlaying) {
                // Start the foreground service while the Activity is still in the foreground
                // so Android 12+ does not reject it with ForegroundServiceStartNotAllowedException in onStop().
                PlaybackService.start(this, allowBackground = true)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (playbackCoordinator.isPlayerActivityVisible || playbackCoordinator.isPipActive.value) {
            return
        }
        val state = playbackCoordinator.playbackState.value
        val allowBackground = state.currentItem?.isAudioPlayback == true || settingsRepository.load().backgroundPlay

        if (!allowBackground) {
            stopPlaybackAndClearBackground()
        } else {
            if (state.isPlaying) {
                PlaybackService.startForActivePlayback(
                    context = this,
                    coordinator = playbackCoordinator,
                    isVideo = state.currentItem?.isVideoPlayback == true,
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Note (D-11): playbackCoordinator.release() is intentionally NOT called here.
        // The coordinator and engine are process-lifetime singles; background playback
        // can continue via PlaybackService after the Activity is destroyed.
        if (!playbackCoordinator.isPlayerActivityVisible &&
            !playbackCoordinator.isPipActive.value &&
            !playbackCoordinator.isBackgroundPlayEnabled()
        ) {
            stopPlaybackAndClearBackground()
        }
    }

    private fun stopPlaybackAndClearBackground() {
        if (playbackCoordinator.playbackState.value.isPlaying) {
            playbackCoordinator.pause()
        }
        playbackCoordinator.setVideoBackgroundActive(false)
        playbackCoordinator.setBackgroundPlaying(false)
        PlaybackService.stop(this)
    }

    // Issue #248: uiMode/fontScale/density are in configChanges, so a
    // system dark-mode toggle (or font-size / display-size change) no
    // longer recreates the activity. Bumping configEpoch re-runs
    // setContent and rebuilds the snapshots from the live configuration.
    // No playback state is touched here.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        liveSystemUiMode = newConfig.uiMode
        configEpoch++
    }
}
