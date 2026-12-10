package com.mpx.player.ui.screens.me

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.components.MpxCompactTopBar
import com.mpx.player.ui.components.me.AboutAppDialog
import com.mpx.player.ui.components.me.AppLanguageDialog
import com.mpx.player.ui.components.me.CustomPopupPlayDialog
import com.mpx.player.ui.components.me.HelpFeedbackDialog
import com.mpx.player.ui.components.me.LegalLicensesDialog
import com.mpx.player.ui.components.me.PreferenceRow
import com.mpx.player.ui.components.me.PrivacySecurityDialog
import com.mpx.player.ui.components.persistence.FavouritesDialog
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.LocaleHelper
import com.mpx.player.util.PipUtils
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(
    onOpenLocal: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAboutBeta: (() -> Unit)? = null,
    onOpenHistory: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenNetwork: (() -> Unit)? = null,
    playbackCoordinator: PlaybackCoordinator,
    currentLanguage: String = "system",
    onLanguageChanged: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Issue #198: do NOT resolve the Activity from LocalContext (see #179)
    // — it is a detached localized configuration context, so
    // context.findActivity() returns null and PiP entry silently fails.
    // The host view's context IS the real Activity. Resolved here, in the
    // screen body, so the dialog's onTestPip lambda captures the real one.
    val activity = LocalView.current.context as? Activity
    val viewModel: MeViewModel = koinViewModel()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Persistent Room data observation for live badge indicators
    val favourites by viewModel.favourites.collectAsState()

    // Settings state
    val appSettings by viewModel.settings.collectAsState()
    val activeLanguage = viewModel.activeLanguage(currentLanguage)

    // Issue #231: reload settings on resume (same pattern as LocalScreen) —
    // a PiP/language/last-SMB-host change made in Settings must show up
    // here without the tab being recreated.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Dialog navigation states
    var showFavouritesDialog by remember { mutableStateOf(false) }
    var showPopupPlayDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MpxCompactTopBar(
                title = {
                    Text(
                        text = stringResource(R.string.me_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                    )
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
        ) {
            // Unboxed profile header with 1-tap Settings access
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MpxTheme.colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.me_profile_user),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.me_profile_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = MpxTheme.colors.surfaceRaised,
                        border = BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
                        modifier = Modifier
                            .size(44.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.pref_settings),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Quick Collection Strip (3-column horizontal cards)
            item {
                MeSectionLabel(text = stringResource(R.string.section_collection))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeCollectionTile(
                        icon = Icons.Filled.History,
                        title = stringResource(R.string.tool_history_title),
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f),
                    )
                    MeCollectionTile(
                        icon = Icons.Filled.Favorite,
                        title = stringResource(R.string.tool_favourites_title),
                        countBadge = favourites.size.takeIf { it > 0 },
                        onClick = { showFavouritesDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                    MeCollectionTile(
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        title = stringResource(R.string.tool_playlists_title),
                        onClick = onOpenPlaylists,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Quick Library Jump Pills (Video Library & Music Player)
            item {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeQuickJumpPill(
                        icon = Icons.Filled.Movie,
                        title = stringResource(R.string.pref_video_library),
                        onClick = onOpenLocal,
                        modifier = Modifier.weight(1f),
                    )
                    MeQuickJumpPill(
                        icon = Icons.Filled.MusicNote,
                        title = stringResource(R.string.pref_music_player),
                        onClick = onOpenMusic,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Preferences Section
            item {
                MeSectionLabel(text = stringResource(R.string.section_preferences))
                MeGroupCard {
                    PreferenceRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.pref_app_language),
                        subtitle = stringResource(LocaleHelper.languageTitleRes(activeLanguage)),
                        onClick = { showLanguageDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.PictureInPictureAlt,
                        title = stringResource(R.string.pref_popup_play),
                        subtitle = if (PipUtils.isPipSupported(context)) {
                            if (appSettings.popupPlayEnabled) {
                                stringResource(
                                    R.string.pip_status_enabled,
                                    when (appSettings.popupPlayControls) {
                                        "Seek10" -> stringResource(R.string.pip_controls_seek10)
                                        "PlayPauseOnly" -> stringResource(R.string.pip_controls_play_pause_only)
                                        else -> stringResource(R.string.pip_controls_prev_next)
                                    },
                                )
                            } else {
                                stringResource(R.string.pip_status_disabled)
                            }
                        } else {
                            stringResource(R.string.pip_status_unsupported)
                        },
                        onClick = { showPopupPlayDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Settings,
                        title = stringResource(R.string.pref_settings),
                        subtitle = stringResource(R.string.pref_settings_desc),
                        onClick = onOpenSettings,
                    )
                }
            }

            // About & Legal Section
            item {
                MeSectionLabel(text = stringResource(R.string.section_about_legal))
                MeGroupCard {
                    PreferenceRow(
                        icon = Icons.Filled.Security,
                        title = stringResource(R.string.pref_privacy),
                        subtitle = stringResource(R.string.pref_privacy_desc),
                        onClick = { showPrivacyDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = stringResource(R.string.pref_help),
                        subtitle = stringResource(R.string.pref_help_desc),
                        onClick = { showHelpDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Gavel,
                        title = stringResource(R.string.pref_legal),
                        subtitle = stringResource(R.string.pref_legal_desc),
                        onClick = { showLegalDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Info,
                        title = stringResource(R.string.pref_about_mpx),
                        subtitle = stringResource(R.string.pref_about_mpx_desc),
                        onClick = {
                            if (onOpenAboutBeta != null) {
                                onOpenAboutBeta()
                            } else {
                                showAboutDialog = true
                            }
                        },
                    )
                }
            }
        }
    }

    // --- REAL FUNCTIONALITY DIALOGS ---

    // 1. Favourites Dialog (Room SQLite backed)
    if (showFavouritesDialog) {
        FavouritesDialog(
            favourites = favourites,
            onDismiss = { showFavouritesDialog = false },
            onItemClick = { item ->
                showFavouritesDialog = false
                playbackCoordinator.playQueue(
                    listOf(
                        PlayableMedia(
                            id = item.mediaId,
                            title = item.title,
                            subtitle = item.subtitle,
                            uri = item.mediaUri,
                            isVideo = item.isVideo,
                            durationMs = item.durationMs,
                        ),
                    ),
                )
                onOpenPlayer()
            },
            onRemoveFavourite = { uri ->
                scope.launch {
                    viewModel.removeFavourite(uri)
                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_removed_favourites))
                }
            },
            onClearAll = {
                scope.launch {
                    viewModel.clearFavourites()
                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_cleared_favourites))
                }
            },
        )
    }

    // 2. App Language Dialog (Real Immediate Language Switching)
    if (showLanguageDialog) {
        AppLanguageDialog(
            currentLanguage = activeLanguage,
            onDismiss = { showLanguageDialog = false },
            onSelectLanguage = { selectedLang ->
                viewModel.updateLanguage(selectedLang)
                onLanguageChanged?.invoke(selectedLang)
                showLanguageDialog = false
                scope.launch {
                    val langName = context.getString(LocaleHelper.languageTitleRes(selectedLang))
                    snackbarHostState.showSnackbar(context.getString(R.string.lang_applied_msg, langName))
                }
            },
        )
    }

    // 3. Custom Pop-up Play Dialog (Real PiP & Honest Capability Detection)
    if (showPopupPlayDialog) {
        CustomPopupPlayDialog(
            enabled = appSettings.popupPlayEnabled,
            controls = appSettings.popupPlayControls,
            onDismiss = { showPopupPlayDialog = false },
            onUpdateSettings = { enabled, controls ->
                viewModel.updatePopupPlay(enabled, controls)
                showPopupPlayDialog = false
            },
            onTestPip = {
                val pipState = playbackCoordinator.playbackState.value
                val entered = PipUtils.enterPip(
                    activity,
                    appSettings,
                    pipState.isPlaying,
                    playbackCoordinator.videoWidth,
                    playbackCoordinator.videoHeight,
                    pipState.currentItem?.isVideo == true,
                )
                if (!entered) {
                    val msg = if (!PipUtils.isPipSupported(context)) {
                        context.getString(R.string.pip_not_supported)
                    } else {
                        context.getString(R.string.pip_test_fail_playing)
                    }
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
        )
    }

    // 4. Privacy & Security In-App Info Page
    if (showPrivacyDialog) {
        PrivacySecurityDialog(onDismiss = { showPrivacyDialog = false })
    }

    // 5. Help & Feedback In-App Info Page (Gesture guide & diagnostics)
    if (showHelpDialog) {
        HelpFeedbackDialog(onDismiss = { showHelpDialog = false })
    }

    // 6. Legal & Open Source In-App Info Page
    if (showLegalDialog) {
        LegalLicensesDialog(onDismiss = { showLegalDialog = false })
    }

    // 7. About In-App Info Page
    if (showAboutDialog) {
        AboutAppDialog(
            onDismiss = { showAboutDialog = false },
            onOpenAboutBeta = onOpenAboutBeta,
        )
    }
}

@Composable
private fun MeSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
        ),
        color = MpxTheme.colors.textMuted,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun MeGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MpxTheme.colors.surfaceRaised,
        border = BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
    ) {
        Column { content() }
    }
}

@Composable
private fun MeGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        color = MpxTheme.colors.borderSubtle,
        thickness = MpxHairline,
    )
}

@Composable
private fun MeCollectionTile(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    countBadge: Int? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.mpxFocusHighlight(shape),
        shape = shape,
        color = MpxTheme.colors.surfaceRaised,
        border = BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
        ) {
            if (countBadge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(MpxTheme.colors.primary)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (countBadge > 99) "99+" else countBadge.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MpxTheme.colors.onPrimary,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MpxTheme.colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MpxTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun MeQuickJumpPill(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MpxTheme.colors.surfaceRaised,
        border = BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                ),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
