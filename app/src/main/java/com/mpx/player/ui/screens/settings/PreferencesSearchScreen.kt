package com.mpx.player.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.components.MpxListRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxTheme

/**
 * Single source of truth for Settings navigation targets shared between
 * [SettingsScreen] and [buildSettingsSearchIndex].
 */
object SettingsDestination {
    const val APPEARANCE = "appearance"
    const val LAYOUT = "layout"
    const val TABS = "tabs"
    const val PLAYER = "player"
    const val MUSIC_PLAYER = "music_player"
    const val GESTURES = "gestures"
    const val PIP = "pip"
    const val OVERLAY_SETTINGS = "overlay_settings"
    const val LIST = "list"
    const val SUBTITLE = "subtitle"
    const val ADVANCED = "advanced"
    const val ADVANCED_SETTINGS = "advanced_settings"
    const val APP_ICON_SETTINGS = "app_icon_settings"
    const val ABOUT = "about"

    /** Root category IDs shown on the Settings home list. */
    val rootCategories: Set<String> = setOf(
        APPEARANCE,
        LAYOUT,
        TABS,
        PLAYER,
        MUSIC_PLAYER,
        GESTURES,
        PIP,
        LIST,
        SUBTITLE,
        ADVANCED,
        ABOUT,
    )

    /** Every valid target accepted by [SettingsScreen]'s search result handler. */
    val allTargets: Set<String> = rootCategories + setOf(
        ADVANCED_SETTINGS,
        APP_ICON_SETTINGS,
        OVERLAY_SETTINGS,
    )
}

/**
 * One searchable settings entry: a category, an individual setting, or a
 * Settings action. Titles/subtitles are resolved in the current locale for
 * matching; [keywords] cover English synonyms and option names; [settingFields]
 * lists the exact `AppSettings` property names owned by this entry so unit tests
 * can verify no Settings-reachable field drifts out of the search index.
 */
data class SettingsSearchEntry(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int?,
    val keywords: String,
    val targetCategory: String,
    val settingFields: Set<String> = emptySet(),
)

/**
 * Single search index over MPx's Settings categories, individual settings, and
 * actions. Every Settings-reachable `AppSettings` field is declared in
 * [SettingsSearchEntry.settingFields] and verified by `SettingsSearchIndexTest`.
 */
fun buildSettingsSearchIndex(): List<SettingsSearchEntry> = listOf(
    // Appearance
    SettingsSearchEntry(
        titleRes = R.string.pref_appearance_title,
        subtitleRes = R.string.pref_appearance_summary,
        keywords = "theme,dark,light,system,accent,color,palette,amoled,appearance,font,density,language",
        targetCategory = SettingsDestination.APPEARANCE,
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_category_theme,
        subtitleRes = R.string.theme_mode_section_title,
        keywords = "theme,dark,light,system,night,black,white,amoled,mode",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("appTheme"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.palette_section_title,
        subtitleRes = R.string.appearance_custom_accent_desc,
        keywords = "accent,color,palette,custom,hex,swatch,blue,emerald,violet,amber,rose,teal",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("colorPalette", "customAccentHex"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_surface_depth_header,
        subtitleRes = null,
        keywords = "surface,depth,pure black,amoled,charcoal,tinted,dark,theme,background",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("themeColor"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_corner_style_label,
        subtitleRes = null,
        keywords = "corner,shape,radius,sharp,balanced,expressive,rounded",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("cornerStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_card_style_label,
        subtitleRes = null,
        keywords = "card,style,filled,outlined,minimal,border",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("cardStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_dock_style_label,
        subtitleRes = null,
        keywords = "bottom,dock,navigation,bar,floating,docked,compact",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("bottomDockStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_dock_surface_label,
        subtitleRes = null,
        keywords = "dock,mini player,surface,frosted,blur,solid,glass",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("dockSurfaceStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_player_pill_style_label,
        subtitleRes = null,
        keywords = "player,pill,control,frosted,solid,minimal,buttons",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("playerPillStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_font_family_label,
        subtitleRes = null,
        keywords = "font,typography,typeface,system,rounded,serif,mono",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("fontFamily"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_density_label,
        subtitleRes = null,
        keywords = "density,compact,default,spacious,spacing,size,ui",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("uiDensity"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_category_language,
        subtitleRes = R.string.settings_category_language_sub,
        keywords = "language,locale,arabic,english,spanish,french,german,italian,portuguese,russian,turkish,chinese,rtl",
        targetCategory = SettingsDestination.APPEARANCE,
        settingFields = setOf("appLanguage"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_app_icon_title,
        subtitleRes = R.string.pref_app_icon_summary,
        keywords = "icon,app icon,launcher,logo,badge,shortcut,custom",
        targetCategory = SettingsDestination.APP_ICON_SETTINGS,
    ),

    // Player Layout Studio
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_title,
        subtitleRes = R.string.pref_layout_summary,
        keywords = "layout,buttons,menu,customize,studio,controls,presets",
        targetCategory = SettingsDestination.LAYOUT,
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_tab_menu,
        subtitleRes = R.string.pref_layout_editor_desc,
        keywords = "layout,quick,strip,menu,actions,buttons,order,hide",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerMenuLayout", "hiddenPlayerMenuIds"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_tab_header,
        subtitleRes = R.string.pref_layout_header_desc,
        keywords = "layout,header,top,bar,clock,battery,decoder,title,back",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerHeaderLayout", "hiddenPlayerHeaderIds"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_tab_transport,
        subtitleRes = R.string.pref_layout_transport_desc,
        keywords = "layout,transport,bottom,bar,play,pause,previous,next,lock,rotation",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerTransportLayout", "hiddenPlayerTransportIds"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_tab_dropdown,
        subtitleRes = R.string.pref_layout_dropdown_desc,
        keywords = "layout,dropdown,more,menu,items,overflow,options",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerDropdownMainItems", "playerDropdownShowMore"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_studio_menu_pos_header,
        subtitleRes = R.string.pref_layout_studio_menu_pos_note,
        keywords = "layout,menu,button,position,corner,top,bottom,left,right",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerMenuPosition"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_studio_transport_header,
        subtitleRes = null,
        keywords = "layout,transport,cluster,style,alignment,classic,floating,pill,left,center,right",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("transportClusterStyle", "transportClusterAlignment"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_studio_bottom_left_header,
        subtitleRes = null,
        keywords = "layout,bottom,left,slots,buttons,quick,controls",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerBottomLeftSlots"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_studio_bottom_right_header,
        subtitleRes = null,
        keywords = "layout,bottom,right,slots,buttons,quick,controls",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerBottomRightSlots"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_layout_studio_chrome_header,
        subtitleRes = null,
        keywords = "layout,chrome,seekbar,position,above,below,backdrop,gradient,minimal,pills,auto hide,timeout,controls",
        targetCategory = SettingsDestination.LAYOUT,
        settingFields = setOf("playerSeekBarPosition", "playerControlsBackdrop", "controlsAutoHideSeconds"),
    ),

    // Tabs
    SettingsSearchEntry(
        titleRes = R.string.settings_category_tabs,
        subtitleRes = R.string.settings_category_tabs_sub,
        keywords = "tabs,navigation,bottom,hide,home,local,music,network,me,tracks,albums,artists,playlists,folders",
        targetCategory = SettingsDestination.TABS,
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_nav_tabs_header,
        subtitleRes = R.string.settings_nav_tabs_desc,
        keywords = "tabs,navigation,bottom,dock,hide,local,home,music,network,me",
        targetCategory = SettingsDestination.TABS,
        settingFields = setOf("showLocalTab", "showMusicTab", "showNetworkTab", "showMeTab"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_tabs_header,
        subtitleRes = R.string.settings_tabs_desc,
        keywords = "music,tabs,tracks,playlists,albums,artists,folders,hide,show",
        targetCategory = SettingsDestination.TABS,
        settingFields = setOf(
            "showMusicTracksTab",
            "showMusicPlaylistsTab",
            "showMusicAlbumsTab",
            "showMusicArtistsTab",
            "showMusicFoldersTab",
        ),
    ),

    // Player
    SettingsSearchEntry(
        titleRes = R.string.settings_category_player,
        subtitleRes = R.string.pref_player_summary,
        keywords = "player,resume,background,speed,rotation,decoder,volume,boost,seekbar",
        targetCategory = SettingsDestination.PLAYER,
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_resume_playback,
        subtitleRes = null,
        keywords = "resume,continue,playback,position,remember",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("resumePlayback"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_background_play,
        subtitleRes = R.string.player_background_play_desc,
        keywords = "background,audio,screen off,play",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("backgroundPlay"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_default_speed_header,
        subtitleRes = null,
        keywords = "speed,playback,rate,fast,slow",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("defaultPlaybackSpeed"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_category_decoder,
        subtitleRes = R.string.settings_category_decoder_sub,
        keywords = "decoder,hw,hw+,hardware,software,sw,mpv,media3,engine,codec",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("decoderMode"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_auto_rotation,
        subtitleRes = R.string.player_auto_rotation_desc,
        keywords = "rotation,orientation,landscape,portrait,auto,adaptive,screen",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("autoScreenRotation", "screenOrientation"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_show_strip_menu,
        subtitleRes = R.string.player_show_strip_menu_desc,
        keywords = "action,strip,quick,menu,floating,header,player",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("showPlayerStripMenu"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_minimal_ui,
        subtitleRes = R.string.player_minimal_ui_desc,
        keywords = "minimal,clean,player,ui,screen,hide,controls",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("minimalPlayerUi"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_hide_controls_bg,
        subtitleRes = R.string.player_hide_controls_bg_desc,
        keywords = "hide,background,controls,seekbar,transparent,gradient",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("hidePlayerControlsBackground"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_volume_boost_title,
        subtitleRes = null,
        keywords = "volume,boost,loud,gain,200,audio,amplify",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("volumeBoostEnabled"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_audio_pitch_correction_title,
        subtitleRes = R.string.pref_audio_pitch_correction_desc,
        keywords = "audio,pitch,correction,voice,speed,scaletempo",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("audioPitchCorrection"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_replaygain_title,
        subtitleRes = R.string.pref_replaygain_desc,
        keywords = "replaygain,replay,gain,loudness,normalize,normalization,volume,album,track,audio,music",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("replayGainMode"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_match_refresh_rate_title,
        subtitleRes = R.string.pref_match_refresh_rate_desc,
        keywords = "refresh,rate,fps,hz,display,frame,smooth,judder",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("matchDisplayRefreshRate"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_ambient_mode_title,
        subtitleRes = R.string.pref_ambient_mode_desc,
        keywords = "ambient,glow,letterbox,cinematic,color,bars",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("ambientModeEnabled"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_seekbar_header,
        subtitleRes = null,
        keywords = "progress,bar,seekbar,style,thumb,thickness,wavy,capsule,slim,flat,pill,circle",
        targetCategory = SettingsDestination.PLAYER,
        settingFields = setOf("seekBarStyle", "seekBarThumbStyle", "seekBarThickness"),
    ),

    // Music player
    SettingsSearchEntry(
        titleRes = R.string.settings_category_music_player,
        subtitleRes = R.string.settings_category_music_player_sub,
        keywords = "music,audio,now playing,visualizer,lyrics,volume,wavy,seekbar",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_show_visualizer,
        subtitleRes = R.string.music_settings_show_visualizer_desc,
        keywords = "music,visualizer,blob,bars,wave,circular,pulse,cover",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicShowVisualizer"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_visualizer_style,
        subtitleRes = R.string.music_settings_show_visualizer_desc,
        keywords = "music,visualizer,style,blob,bars,wave,circular,pulse",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicVisualizerStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_visualizer_size,
        subtitleRes = null,
        keywords = "music,visualizer,size,small,medium,large,blob",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicVisualizerSize"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_live_lyric_strip,
        subtitleRes = R.string.music_settings_live_lyric_strip_desc,
        keywords = "music,lyrics,live,strip,synced",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicLiveLyricStrip"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_volume_slider,
        subtitleRes = R.string.music_settings_volume_slider_desc,
        keywords = "music,volume,slider,audio",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicVolumeSlider"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_wavy_seekbar,
        subtitleRes = R.string.music_settings_wavy_seekbar_desc,
        keywords = "music,wavy,flat,seekbar,progress,bar",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicWavySeekBar"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_seekbar_style,
        subtitleRes = null,
        keywords = "music,progress,bar,seekbar,style,thick,standard,slim,wavy,flat,capsule,minimal",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicSeekBarStyle"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.music_settings_seekbar_thickness,
        subtitleRes = null,
        keywords = "music,progress,bar,seekbar,thickness,thin,medium,thick",
        targetCategory = SettingsDestination.MUSIC_PLAYER,
        settingFields = setOf("musicSeekBarThickness"),
    ),

    // Gestures
    SettingsSearchEntry(
        titleRes = R.string.pref_gestures_title,
        subtitleRes = R.string.pref_gestures_summary,
        keywords = "gestures,double,tap,swipe,brightness,volume,seek,long press,unlock",
        targetCategory = SettingsDestination.GESTURES,
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_gestures,
        subtitleRes = null,
        keywords = "gestures,enable,disable,touch,drag,swipe,seek",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("gesturesEnabled"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_gesture_seek_title,
        subtitleRes = null,
        keywords = "double,tap,seek,skip,seconds,forward,rewind",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("doubleTapSeekSeconds"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_gesture_hold_speed_title,
        subtitleRes = null,
        keywords = "long,press,hold,speed,fast,2x,multiple",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("holdForMultipleSpeed"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_remember_brightness_title,
        subtitleRes = null,
        keywords = "brightness,remember,save,screen,level",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("rememberBrightness"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_swap_volume_brightness_title,
        subtitleRes = null,
        keywords = "swap,volume,brightness,left,right,sides,swipe",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("swapVolumeBrightness"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_gesture_slider_size_title,
        subtitleRes = null,
        keywords = "volume,brightness,slider,bar,hud,size,small,medium,large,bigger,gesture",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("gestureSliderSize"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_double_back_unlock_title,
        subtitleRes = null,
        keywords = "double,back,unlock,lock,controls,screen",
        targetCategory = SettingsDestination.GESTURES,
        settingFields = setOf("doubleBackToUnlock"),
    ),

    // Picture-in-Picture & Overlay settings
    SettingsSearchEntry(
        titleRes = R.string.settings_category_pip,
        subtitleRes = R.string.settings_category_pip_sub,
        keywords = "pip,picture,popup,overlay,floating,window",
        targetCategory = SettingsDestination.PIP,
    ),
    SettingsSearchEntry(
        titleRes = R.string.overlay_settings_title,
        subtitleRes = null,
        keywords = "overlay,pip,picture,popup,floating,window,controls",
        targetCategory = SettingsDestination.OVERLAY_SETTINGS,
    ),
    SettingsSearchEntry(
        titleRes = R.string.pip_auto_title,
        subtitleRes = R.string.pip_auto_desc,
        keywords = "pip,auto,popup,picture in picture,floating,window,leave",
        targetCategory = SettingsDestination.OVERLAY_SETTINGS,
        settingFields = setOf("popupPlayEnabled"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pip_window_controls_header,
        subtitleRes = R.string.pip_window_controls_desc,
        keywords = "pip,controls,buttons,play,pause,previous,next,seek,floating",
        targetCategory = SettingsDestination.OVERLAY_SETTINGS,
        settingFields = setOf("popupPlayControls"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pip_size_header,
        subtitleRes = R.string.pip_size_desc,
        keywords = "pip,window,size,small,medium,large,auto,popup",
        targetCategory = SettingsDestination.OVERLAY_SETTINGS,
        settingFields = setOf("popupPlaySize"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.pip_position_header,
        subtitleRes = R.string.pip_position_desc,
        keywords = "pip,window,position,corner,top,bottom,left,right,center,remember,popup",
        targetCategory = SettingsDestination.OVERLAY_SETTINGS,
        settingFields = setOf("popupPlayPosition"),
    ),

    // List, Folders & Sort/View
    SettingsSearchEntry(
        titleRes = R.string.settings_category_list,
        subtitleRes = R.string.settings_category_list_sub,
        keywords = "list,view,folders,hidden,thumbnails,grid,columns,size,sort,continue watching,watched,new",
        targetCategory = SettingsDestination.LIST,
    ),
    SettingsSearchEntry(
        titleRes = R.string.pref_folders_title,
        subtitleRes = R.string.pref_folders_summary,
        keywords = "folders,blacklist,hide,exclude,hidden",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("blacklistedFolders"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_show_hidden,
        subtitleRes = null,
        keywords = "hidden,files,dot,folders,show",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("showHiddenFiles"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_show_thumbnails,
        subtitleRes = null,
        keywords = "thumbnails,preview,images,covers,show",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("showThumbnails"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_show_all_folders,
        subtitleRes = null,
        keywords = "all,folders,empty,storage,show",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("showAllFolders"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_usb_title,
        subtitleRes = R.string.list_usb_desc,
        keywords = "usb,otg,flash,drive,external,storage,removable,usb drive",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("usbStorageUri"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_file_view,
        subtitleRes = R.string.list_file_view_desc,
        keywords = "file,view,flat,list,folders,group",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("fileView"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_show_audio_with_video,
        subtitleRes = R.string.list_show_audio_with_video_desc,
        keywords = "audio,video,together,combined,mixed,music,songs,files,list,mx",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("showAudioWithVideo"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_continue_watching_label,
        subtitleRes = R.string.appearance_continue_watching_desc,
        keywords = "continue,watching,panel,resume,recent,home,local",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("showContinueWatching"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_dim_watched_label,
        subtitleRes = R.string.appearance_dim_watched_desc,
        keywords = "dim,watched,fade,played,completed,videos",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("dimWatchedVideos"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.appearance_mark_new_label,
        subtitleRes = R.string.appearance_mark_new_desc,
        keywords = "mark,new,badge,unplayed,recent,videos",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("markNewVideos"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.settings_separate_view_title,
        subtitleRes = R.string.settings_separate_view_desc,
        keywords = "separate,view,layout,local,music,grid,list",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("separateViewLayout"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.list_thumbnail_size,
        subtitleRes = null,
        keywords = "thumbnail,size,bigger,large,small,medium,grid",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf("thumbnailSize"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.sort_popup_title,
        subtitleRes = null,
        keywords = "sort,view,grid,list,tree,columns,full name,fields,size,date,duration,location,count,order,reverse,ascending,descending,numeric,case,extension,music,folder",
        targetCategory = SettingsDestination.LIST,
        settingFields = setOf(
            "localViewMode",
            "localTreeMode",
            "folderGridColumns",
            "videoGridColumns",
            "showFullName",
            "musicViewMode",
            "musicPrimarySortField",
            "primarySortField",
            "secondarySortField",
            "folderPrimarySortField",
            "folderSecondarySortField",
            "sortReverse",
            "sortSecondaryReverse",
            "sortNumeric",
            "sortCaseSensitive",
            "sortIgnoreExtension",
            "showFieldSize",
            "showFieldDate",
            "showFieldDuration",
            "showFieldLocation",
            "showFieldCount",
        ),
    ),

    // Subtitle & Track languages
    SettingsSearchEntry(
        titleRes = R.string.settings_category_subtitle,
        subtitleRes = R.string.settings_category_subtitle_sub,
        keywords = "subtitles,captions,size,color,style,sync,delay,speed,language,audio,ass,border,font",
        targetCategory = SettingsDestination.SUBTITLE,
    ),
    SettingsSearchEntry(
        titleRes = R.string.player_preferred_audio_lang_header,
        subtitleRes = R.string.player_preferred_audio_lang_desc,
        keywords = "audio,language,track,default,preferred,dub",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf("preferredAudioLanguage"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_preferred_lang_header,
        subtitleRes = R.string.subtitle_preferred_lang_desc,
        keywords = "subtitle,captions,language,track,default,preferred",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf("preferredSubtitleLanguage"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_style_header,
        subtitleRes = null,
        keywords = "subtitle,style,preset,color,white,yellow,cyan,bold,shadow,font,typeface,size,scale,alignment,padding",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf(
            "subtitleStyle",
            "subtitleSize",
            "subtitleScale",
            "subtitleTypeface",
            "subtitleBold",
            "subtitleShadow",
            "subtitleAlignment",
            "subtitleBottomPadding",
        ),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_text_color_header,
        subtitleRes = null,
        keywords = "subtitle,text,background,border,color,colour,thickness,outline",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf(
            "subtitleTextColor",
            "subtitleBackgroundColor",
            "subtitleBorderColor",
            "subtitleBorderThickness",
        ),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_sync_header,
        subtitleRes = null,
        keywords = "subtitle,sync,delay,offset,timing,shift,ms",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf("subtitleDelayMs"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_speed_header,
        subtitleRes = null,
        keywords = "subtitle,speed,timing,rate,fps",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf("subtitleSpeed"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.subtitle_ass_override_toggle_title,
        subtitleRes = R.string.subtitle_ass_override_toggle_desc,
        keywords = "subtitle,ass,ssa,override,embedded,styles,strip,force,scale",
        targetCategory = SettingsDestination.SUBTITLE,
        settingFields = setOf("subtitleAssOverride"),
    ),

    // Advanced & Advanced Settings
    SettingsSearchEntry(
        titleRes = R.string.pref_advanced_title,
        subtitleRes = R.string.settings_category_development_sub,
        keywords = "advanced,development,diagnostics,database,reset,logs,updates",
        targetCategory = SettingsDestination.ADVANCED,
    ),
    SettingsSearchEntry(
        titleRes = R.string.app_update_auto_check,
        subtitleRes = null,
        keywords = "update,updates,auto,automatic,check,version",
        targetCategory = SettingsDestination.ADVANCED,
        settingFields = setOf("appUpdateAutoCheck"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.app_update_include_beta,
        subtitleRes = null,
        keywords = "update,updates,beta,prerelease,channel",
        targetCategory = SettingsDestination.ADVANCED,
        settingFields = setOf("appUpdateIncludeBeta"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.general_reset_button,
        subtitleRes = null,
        keywords = "reset,defaults,clear,factory",
        targetCategory = SettingsDestination.ADVANCED,
    ),
    // Issue #431: the Advanced settings screen is a separate
    // destination — these entries open it, not a drill-down category.
    SettingsSearchEntry(
        titleRes = R.string.adv_open_title,
        subtitleRes = R.string.adv_open_summary,
        keywords = "advanced,settings,mpv,conf,config,lua,scripts,backup,export,import",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
    ),
    SettingsSearchEntry(
        titleRes = R.string.adv_config_folder_title,
        subtitleRes = null,
        keywords = "mpv,config,configuration,folder,directory,storage,uri",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
        settingFields = setOf("mpvConfStorageUri"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.adv_edit_mpv_conf,
        subtitleRes = R.string.adv_editor_hint_mpv,
        keywords = "mpv,conf,config,options",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
        settingFields = setOf("mpvConf"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.adv_edit_input_conf,
        subtitleRes = R.string.adv_editor_hint_input,
        keywords = "input,conf,key,keys,bindings,shortcut",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
        settingFields = setOf("inputConf"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.adv_lua_title,
        subtitleRes = R.string.adv_lua_summary,
        keywords = "lua,scripts,script",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
        settingFields = setOf("enableLuaScripts"),
    ),
    SettingsSearchEntry(
        titleRes = R.string.adv_export_settings,
        subtitleRes = R.string.adv_export_settings_summary,
        keywords = "backup,export,import,restore,xml,settings",
        targetCategory = SettingsDestination.ADVANCED_SETTINGS,
    ),

    // About
    SettingsSearchEntry(
        titleRes = R.string.settings_category_about,
        subtitleRes = R.string.settings_category_about_sub,
        keywords = "about,version,beta,feedback,updates",
        targetCategory = SettingsDestination.ABOUT,
    ),
    SettingsSearchEntry(
        titleRes = R.string.app_update_check_title,
        subtitleRes = null,
        keywords = "update,updates,check,version,download,latest",
        targetCategory = SettingsDestination.ABOUT,
    ),
)

/**
 * Working settings search (#158, mpvEx parity): searches MPx's real
 * settings by title, summary and keywords, and opens the matching
 * category when a result is tapped. Back closes the search first.
 *
 * Issue #303: [query] is hoisted into SettingsScreen (rememberSaveable,
 * next to isSearching/selectedId) and passed down — it must NOT live
 * here. Opening a result sets isSearching = false, removing this screen
 * from the composition and discarding any state it owns, so even a
 * rememberSaveable query here would reset on every return from a
 * category. The other remember state here is intentionally local: the
 * search index is static and cheap to rebuild, the FocusRequester is
 * transient (focus is re-requested on each entry), and the results are
 * derived from the query.
 */
@Composable
fun PreferencesSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    val context = LocalContext.current
    val entries = remember { buildSettingsSearchIndex() }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val results = remember(query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) {
            emptyList()
        } else {
            entries.filter { entry ->
                context.getString(entry.titleRes).lowercase().contains(q) ||
                    (entry.subtitleRes != null && context.getString(entry.subtitleRes).lowercase().contains(q)) ||
                    entry.keywords.lowercase().contains(q)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focusRequester),
            placeholder = { Text(stringResource(R.string.pref_search_hint)) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MpxTheme.colors.textMuted)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel), tint = MpxTheme.colors.textMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MpxTheme.colors.surfaceRaised,
                unfocusedContainerColor = MpxTheme.colors.surfaceRaised,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = MpxTheme.colors.textPrimary,
                unfocusedTextColor = MpxTheme.colors.textPrimary,
                cursorColor = MpxTheme.colors.primary,
            ),
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (query.isBlank()) {
                item {
                    Text(
                        text = stringResource(R.string.pref_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpxTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = MpxSpaceL, vertical = 16.dp),
                    )
                }
            } else if (results.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.pref_search_no_results, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpxTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = MpxSpaceL, vertical = 16.dp),
                    )
                }
            } else {
                item { Spacer(modifier = Modifier.height(8.dp)) }
                items(results, key = { "${it.targetCategory}:${it.titleRes}" }) { entry ->
                    SettingsGroupCard(modifier = Modifier.padding(horizontal = MpxSpaceL)) {
                        MpxListRow(
                            title = stringResource(entry.titleRes),
                            subtitle = entry.subtitleRes?.let { stringResource(it) },
                            onClick = { onOpenCategory(entry.targetCategory) },
                            trailing = {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.textMuted,
                                    modifier = Modifier.size(24.dp),
                                )
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
