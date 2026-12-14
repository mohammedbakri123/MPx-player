package com.mpx.player.ui.screens.me

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
import com.mpx.player.BuildConfig
import com.mpx.player.R
import com.mpx.player.domain.settings.CardStyle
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
import com.mpx.player.ui.screens.settings.PreferenceCard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.LocaleHelper
import com.mpx.player.util.PipUtils
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(
    @Suppress("UNUSED_PARAMETER") onOpenLocal: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAboutBeta: (() -> Unit)? = null,
    onOpenHistory: () -> Unit,
    onOpenPlaylists: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenNetwork: (() -> Unit)? = null,
    playbackCoordinator: PlaybackCoordinator,
    currentLanguage: String = "system",
    onLanguageChanged: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Issue #198: do NOT resolve the Activity from LocalContext (see #179)
    // — it is a detached localized configuration context, so
    // context.findActivity() returns null and PiP entry silently fails.
    val activity = LocalView.current.context as? Activity
    val viewModel: MeViewModel = koinViewModel()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val favourites by viewModel.favourites.collectAsState()
    val appSettings by viewModel.settings.collectAsState()
    val activeLanguage = viewModel.activeLanguage(currentLanguage)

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
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = LocalBottomOverlayPadding.current)) },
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
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.pref_settings),
                            tint = MpxTheme.colors.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
        ) {
            // 1. Personal Collection Strip (History, Favourites, Playlists)
            item {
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

            // 2. Preferences Section (live-state rows only)
            item {
                MeSectionLabel(text = stringResource(R.string.section_preferences))
                PreferenceCard {
                    PreferenceRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.pref_app_language),
                        trailingText = stringResource(LocaleHelper.languageTitleRes(activeLanguage)),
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
                }
            }

            // 3. About & Info Section (quiet single-line rows)
            item {
                MeSectionLabel(text = stringResource(R.string.section_about_legal))
                PreferenceCard {
                    PreferenceRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = stringResource(R.string.pref_help),
                        onClick = { showHelpDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Security,
                        title = stringResource(R.string.pref_privacy),
                        onClick = { showPrivacyDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Gavel,
                        title = stringResource(R.string.pref_legal),
                        onClick = { showLegalDialog = true },
                    )
                    MeGroupDivider()
                    PreferenceRow(
                        icon = Icons.Filled.Info,
                        title = stringResource(R.string.pref_about_mpx),
                        trailingText = "v${BuildConfig.VERSION_NAME}",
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

    // --- DIALOGS ---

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

    if (showPrivacyDialog) {
        PrivacySecurityDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showHelpDialog) {
        HelpFeedbackDialog(onDismiss = { showHelpDialog = false })
    }

    if (showLegalDialog) {
        LegalLicensesDialog(onDismiss = { showLegalDialog = false })
    }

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
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        ),
        color = MpxTheme.colors.textMuted,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun MeGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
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
    val appearance = MpxTheme.appearance
    val shape = RoundedCornerShape(18.dp)
    val containerColor = when (appearance.cardStyle) {
        CardStyle.FILLED -> MpxTheme.colors.surfaceVariant
        CardStyle.OUTLINED -> MpxTheme.colors.surfaceRaised
        CardStyle.MINIMAL -> Color.Transparent
    }
    val borderStroke = when (appearance.cardStyle) {
        CardStyle.FILLED -> null
        CardStyle.OUTLINED -> BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle)
        CardStyle.MINIMAL -> BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle.copy(alpha = 0.6f))
    }

    Surface(
        onClick = onClick,
        modifier = modifier.mpxFocusHighlight(shape),
        shape = shape,
        color = containerColor,
        border = borderStroke,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 16.dp),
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
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(8.dp))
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
