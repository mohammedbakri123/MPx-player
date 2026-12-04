# Changelog

All notable changes to MPx Player will be documented in this file.

## Unreleased

## v0.4.78-beta.9

- **Fixed App Icon sizing & adaptive theming:**
  - Removed outer white background via flood-fill so `ic_launcher_foreground.png` is genuinely transparent, scaled to proper Material Design adaptive safe-zone proportions (`~48%` of `432×432`), added adaptive light/dark `@color/ic_launcher_background`, and added an Android 13+ `<monochrome>` themed icon layer
- **Fixed `mpv.conf` & Preset engine execution (mpvEx parity):**
  - `MpvCoreEngine.seekTo()` now respects `hr-seek=no` (`absolute+keyframes` instead of hardcoding `absolute+exact`), making the **Constant Seeking** preset and fast-seek configs genuinely instant
  - `MpvSurfaceManager` now preserves `vo=` from `mpv.conf` (e.g. `vo=gpu-next`) instead of overwriting it back to `vo=gpu` on surface attach/restore
  - `MpvCoreEngine.load()` automatically re-applies any updated `mpv.conf` before `loadfile` (with `options/<key>` fallback for runtime option writes)

## v0.4.78-beta.8

- Updated the **MPx Player app icon** (adaptive foreground/white background + all legacy mipmap densities) with the new M-play emblem
- Upgraded the **Last Video Played FAB** to match mpvEx:
  - On the **Home** screen, the FAB expands into a quick-action menu (**Recently Played**, **Open File**, **Open Link** with YouTube support), and **Recently Played** now resolves the exact last played video globally across nested folders, Tree view, File view, and external/network items
  - Inside any **Folder**, the FAB plays the last played video in that folder (or the first video if none was played there yet)

## v0.4.78-beta.7

- Fixed **mpv.conf / Preset parity with mpvEx**:
  - Stopped forcing `profile=fast` and `hdr-compute-peak=no` during `libmpv` init when `mpv.conf` is non-empty, so High Quality / Anime / custom profiles aren't downgraded by `fast` defaults
  - Stopped `MpvCoreEngine.load()` from overwriting `mpv.conf`'s `hwdec=` (e.g. `mediacodec-copy`) on every video load
  - Stopped `MpvEngineConfig.applyPlaybackTweaks` from overwriting `mpv.conf`'s `deband`, `tone-mapping`, or `vf` when Video Enhancements are at their defaults
  - Dispatched runtime `applyMpvConf()` on the engine main thread so saving presets/configs updates the live player cleanly

## v0.4.78-beta.6

- Fixed crash when opening **Advanced Settings** (`No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner`) by explicitly providing `LocalActivityResultRegistryOwner` alongside `localizedContext` in `MainActivity`

## v0.4.78-beta.5

- Added **MPV Preset Profiles** + **Custom User Profiles (Create, Share, Export, Import)** in both **Advanced Settings** and the **`mpv.conf` Config Editor**:
  - 7 built-in Android-tuned presets: **Extreme Power Saver**, **Performance**, **Balanced**, **High Quality**, **Anime (10-bit)**, **Streaming**, and **Constant Seeking** (`hr-seek=no`, 200 MiB forward / 150 MiB back seekable cache)
  - Save your own `mpv.conf` as a named **Custom Profile** (from Advanced Settings or the Config Editor top bar)
  - **Share** any profile as JSON via Android Share sheet, **Export** custom profiles as a `.json` bundle, and **Import** `.json` profile bundles or plain `.conf` files

## v0.4.78-beta.4

- Fixed **mpv.conf Config Editor & Sync**:
  - User `mpv.conf` options now apply **after** MPx's built-in defaults during `libmpv` initialization so custom `demuxer-max-bytes`, `scale`/`cscale`/`dscale`, `sws-fast`, `cache`, `hwdec`, `vo`, and `profile` overrides always take precedence (matching mpvEx)
  - Saving `mpv.conf` in the Config Editor now immediately pushes runtime-changeable options (`apply-profile`, `scale`, `demuxer-max-bytes`, `cache`, `hwdec`, etc.) to the live `libmpv` instance without requiring an app restart
  - Fixed SAF `DocumentsContract.createDocument()` parent URI bug in `MpvConfigSync` and added `shaders/` (`.glsl`/`.hook`) folder sync

## v0.4.78-beta.3

- Moved **Video Enhancements** (Color EQ, HDR Tone Mapping, Deband, Mirror, Flip, Ambient) out of the opaque modal sheet into a compact translucent floating overlay at the bottom of the player with zero backdrop scrim so you see live visual feedback while adjusting sliders
- Upgraded **Seek Preview** reliability: pre-warms `MediaMetadataRetriever` on video load with a multi-stage frame-extraction fallback chain AND adds throttled live `libmpv` keyframe preview scrubbing (`absolute+keyframes`) so local MKV/HEVC/AV1 files and network/YouTube streams always show a live visual preview while seeking

## v0.4.78-beta.2

- Added direct **YouTube URL playback** in the Network tab using NewPipeExtractor (`v0.27.1`, pure JVM, F-Droid friendly) with a quality selector (`2160p`/`1440p`/`1080p`/`720p`/`480p`/`360p`, HLS live streams, and Audio Only) and seamless adaptive video + companion audio (`audio-add`) streaming in libmpv

## v0.4.78-beta.1

- **Tier 1 — Core Playback & Music Enhancements:**
  - Volume Boost up to `200%` via libmpv (`volume-max=200`) with warm amber boost indicator on the vertical HUD + Audio Pitch Correction toggle
  - Remember screen brightness across sessions, Swap Volume & Brightness gesture sides, Pan while zoomed (two-finger pinch+pan), and Double-Back to unlock when controls are locked
  - In-player **A-B Loop** (with live top pill badge), **Frame-by-Frame Stepping** (`Frame -1` / `Frame +1`), and **In-Player Screenshot** saved directly to `Pictures/MPx Player`
  - **Synced Lyrics** in `MusicPlayerView`: automatic local sibling `.lrc` loading + on-demand LRCLIB lookup with auto-scroll and tap-to-seek
- **Tier 2 — Enthusiast Video & Subtitles:**
  - **Dual Subtitles** (`secondary-sid`) primary + secondary subtitle track selection
  - **Video Enhancements Sheet**: live mpv EQ sliders (Brightness, Contrast, Saturation, Gamma), Deband, HDR-to-SDR Tone Mapping (`Auto`, `BT.2446a`, `Hable`, `Reinhard`, `Clip`), Horizontal Mirror, Vertical Flip, and Reset All
  - **Dynamic Display Refresh Rate Matching**: automatically switches high-refresh displays to match video FPS and restores default mode on exit
- **Tier 3 — Network & Cinema Extras:**
  - **WebDAV & HTTP Directory Browser**: save NAS/media servers with optional Basic Auth, browse folders interactively, and stream with one tap in the Network tab
  - **Ambient Mode**: subtle thumbnail-sampled cinema glow strictly behind letterbox/pillarbox bars
  - **Local LAN Streaming / Cast Server**: zero-dependency local HTTP byte-range server for streaming local videos to TVs, VLC, or browsers on the same Wi-Fi (keeps F-Droid builds 100% FOSS)

## v0.4.77

- Overhauled video playback gesture feedback with animated Material 3 Expressive frosted pill HUDs (vertical brightness/volume pills with animated accent fill, frosted swipe-to-seek card with signed delta pill, curved double-tap side-seek pills, and pinch-to-zoom pill)
- Added mpvEx-style long-press horizontal swipe speed control: hold for `2×` and slide left/right across 8 speed presets (`0.25×`–`4×`) with a live top-center speed pill positioned cleanly below the top bar
- Added live clock time (12h/24h system format) and battery percentage + charging/low-battery pill to the video playback top bar
- Kept Music Player playback alive in the background automatically until the user manually pauses or stops it, and fixed Music Player gesture conflicts by isolating `MusicPlayerView` from the video gesture detector with directional swipe-down-to-collapse
- Overhauled Appearance & Theming inspired by mpvEx: Expressive segmented `System` / `Light` / `Dark` mode bar, Android 12+ **Dynamic (Material You)** theming, 14 full coordinated dark/light themes (`Default`, `Dynamic`, `Catppuccin`, `Nord`, `Tokyo Night`, `Rose Pine`, `Gruvbox`, `Dracula`, `Kanagawa`, `Green Apple`, `Cloudflare`, `Cotton Candy`, `Doom`, `Lavender`) with live mini-UI preview cards, and a **Pure Black (AMOLED)** toggle switch
- Fixed Back navigation from nested folders opened directly from the Home screen (Folder or Tree view) so one Back press returns straight to Home while subfolder drill-in preserves the visited folder back stack
- Upgraded the in-app auto-updater (`github` flavor): auto-check on launch enabled by default, Stable/Beta channel toggle, fixed `github` flavor & device ABI (`arm64-v8a` / `armeabi-v7a`) APK matching, fixed `-beta.N` pre-release semver comparisons, scrollable What's New changelog, Skip version, and one-tap auto-install after download

## v0.4.75

- Added a Material 3 Expressive drill-down detail view (`MusicCollectionDetailView`) for Albums, Artists, and Folders with hero artwork/monogram header, total track count and duration, `Play All` / `Shuffle` pills, and an interactive track list with live Now Playing highlights
- Polished `MusicTopBar` by removing the duplicate Shuffle button and adding auto-focus + inline clear (`×`) to search, moved Tracks `Play All` / `Shuffle` + track count and one-tap Sort chip into the scrollable header, and unified `84dp` bottom clearance for the `MiniPlayer`
- Redesigned the Playlists tab with side-by-side Expressive quick-access cards for **Favourites** and **Recently Played** plus a full-width `+ New Playlist` tonal pill button
- Switched Music Track, Album, and Artist grid cards to true `1:1` square artwork (`aspectRatio(1f)`), removed the video duration badge from audio grid covers, added Now Playing highlights to track grid cards, and replaced generic Artist silhouettes with deterministic colorful tonal monogram avatars
- Hoisted list and grid scroll states across all 5 Music tabs (`Tracks`, `Playlists`, `Albums`, `Artists`, `Folders`) and added smooth `AnimatedContent` fade transitions between tabs
- Upgraded `MusicPlayerView` with dynamic album-art ambient gradient colors, swipe-left/right artwork track skipping, swipe-down to collapse, a responsive two-pane landscape/tablet layout, `basicMarquee` scrolling titles, one-tap Add to Playlist, tap-to-toggle remaining time, audio format badge (`FLAC`/`MP3`/`OPUS`), spring-pop Favourite heart, active Shuffle/Repeat dots, and an upgraded Up Next Queue sheet with track thumbnails and auto-scroll to the active song

## v0.4.74

- Fixed high battery consumption during playback: stopped 1 Hz `PlaybackService` notification and `MediaSession` rebuilds (Android extrapolates lockscreen seek progress automatically), enabled mobile-friendly mpv defaults (`profile=fast`, `hdr-compute-peak=no`, `hwdec-codecs=all`, `32MiB`/`16MiB` demuxer cache caps), disabled video decoding (`vid=no`) while backgrounded with surface detached, switched `time-pos` and `demuxer-cache-time` observers from 60 Hz `DOUBLE` to 1 Hz `INT64`, slowed `PositionTracker` to 1 s and periodic Room resume writes to 15 s, and scoped `MusicScreen` playback collection to only track URI changes
- Silently disabled unsupported decoder modes per video instead of popping up a fallback warning banner, and changed the top player `HW`/`HW+`/`SW` pill to open the Decoder selector sheet directly
- Refined `WavySeekBar` with a smoother Material 3 Expressive wave curve, crisp circular chapter dots that follow the wave and clear the thumb, and automatic animation pause when backgrounded or in Battery Saver mode

## v0.4.73

- Added a dedicated Material 3 Expressive Music Player (`MusicPlayerView`) for audio playback with an ambient gradient backdrop, large rounded album artwork card with spring play/pause scale physics, persistent music-first controls, `WavySeekBar`, Shuffle/Repeat + morphing Play/Pause hero button, and a bottom Expressive pill bar for Up Next Queue, Equalizer, Sleep Timer, and Speed
- Overhauled the Music Library with an Expressive pill tab strip, prominent Play All / Shuffle All action pills, hoisted Tracks scroll states, cleaner 52dp rounded album artwork rows (moving duration inline instead of stamping a video badge on the cover), and live Now Playing row highlights with an equalizer badge

## v0.4.72

- Added Material 3 Expressive animated wavy seek bar (`WavySeekBar`) with buffered progress, chapter ticks, vertical pill thumb, and spring-animated morphing Play/Pause hero button (circle ↔ squircle) over a clean bottom gradient scrim
- Decluttered `PlayerTopChrome` by replacing 4 separate drop-shadowed header bubbles with an airy top gradient scrim and unifying the quick-action strip into a single Expressive floating pill toolbar
- Redesigned `PlayerPlaybackSheet` with 4 Material 3 Expressive morphing quick-action tiles (`PiP`/`Favourite`, `Background`, `Repeat`, `Shuffle`), an inline segmented Speed pill bar (`0.75×`–`2×`), grouped rounded settings cards (`Audio & Subtitles`, `Video & Display`, `Tools`, `About`), and smooth `AnimatedContent` slide transitions between pages

## v0.4.71

- Fixed Tree vs. Folder view mode inconsistencies: selecting Tree now switches to List layout (and switching to Grid exits Tree mode) so the selected tile always matches the rendered view, replaced the Folder tile's grid icon with a Folder icon, sorted synthesized parent folders using the active comparator, fixed multi-select actions on synthesized `"tree:"` folders, and aligned Tree row dividers and 40dp expanders
- Hoisted root List/Grid/Tree scroll states to `LocalScreen` so returning from a folder preserves scroll position, fixed the `"0 videos • <size>"` header flash while a folder loads, and built full multi-level ancestor breadcrumbs in `LocalFolderContent`
- Fixed RTL expand chevrons and removed the misleading no-op Cancel button in `SortViewDialog`

## v0.4.70

- Fixed 3-button system navigation bar overlapping the bottom dock (`MpxBottomBar` now applies `navigationBars` + `displayCutout` bottom/horizontal insets) and `MpxNavigationRail` safe-drawing insets on TV
- Fixed double status-bar and 3-button nav-bar padding across `Local`, `Music`, and `Me` tabs by consuming outer `Scaffold` insets and zeroing inner tab `Scaffold` `contentWindowInsets`
- Fixed `MiniPlayer` horizontal cutout/nav-bar insets (plus bottom inset on TV) and smooth slide-out exit animation, RTL tab swipe/slide directions, `enableEdgeToEdge()` recomposition churn, `showDock` allowlist, `launchSingleTop` on Player/Settings, and `lastTabRoute` sync on Back navigation
- Fixed `NoSuchElementException` crash in `LocalActions.playSelection()`, duplicate `LazyColumn`/`LazyVerticalGrid` keys across folders and videos, stuck pull-to-refresh on permission denied, and `loadFolderVideos()` race flashing empty state
- Fixed in-folder search `BackHandler`, crushed `LocalFolderTopBar` search field with auto-focus, orphaned selection state when exiting search, Quick-Play FAB visibility on empty/no-permission states, and folder scroll retention across returns from the player
- Fixed File View sort popup controls, slider rounding, RTL expand chevron direction, misleading Cancel button, 48dp touch targets on favourite/selection/sort rows, and `VideoItemRow` metadata overflow

## v0.4.69

- Added audio focus volume ducking (`AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK`) instead of hard-pausing on short notification chimes, and prevented `attachSurface()` from silently retrying failed videos on rotation/PiP
- Guarded hardware media/D-pad seek and stop keys when locked or preparing, and normalized OEM brightness scales (> 255) to prevent 100% brightness jumps
- Improved player touch targets (48dp strip actions and stepper buttons), separated the sleep chip cancel button from the chip click target, precomputed frame-0 seek preview width, and derived active states for subtitles, speed, and aspect actions
- Hid audio-only center artwork under active center gesture HUDs, switched side-seek icons dynamically when step ≠ 10s, and surfaced error feedback when playlist creation fails
- Wrapped subtitle color chips in `FlowRow`, hid video/subtitle sheet rows during audio-only playback, added a `1×` Reset button on the Zoom page, and added TV D-pad focus highlights across Speed, Zoom, Sleep, and Subtitle Settings sheet pages

## v0.4.68

- Fixed playback state reset on load/stop (preventing dead preparing watchdog and wiped resume positions after EOF) and reset cached video dimensions across same-resolution queue transitions
- Fixed library playback (`playVideoFiles` / `playAudioQueue`) bypassing system audio focus and headphone-unplug (`AUDIO_BECOMING_NOISY`) detection, plus transient focus loss during video preparation
- Guarded `detachSurface` by `Surface` identity to prevent black screens on rotation/PiP, hardened `PlaybackService` Android 8+ foreground-service start/stop handling, and guarded `setAspectRatio` before init
- Prevented seek snap-back and lost rapid double-tap skips by observing mpv `seeking` and `paused-for-cache`, fixed track-transition index desync, serialized Room resume writes, and eliminated `MediaMetadataRetriever` leaks in `SeekThumbnailProvider`
- Fixed system-bar flashing on controls toggle, orientation toggle bounce and PiP orientation mutations, stale PiP params after Settings edits, landscape `sub-margin-y` clobbering, auto-hide during dialogs/lock, TV focus loss after load, `2×` speed stickiness, gesture tap dead zone, and volume drag IPC spam
- Fixed RTL seek-preview double-mirroring and physical HUD alignment, added display cutout padding to top chrome, fixed compact landscape dock clipping, tutorial landscape clipping & TV scrim focus trap, sheet `BackHandler` & scroll reset, label crushing in sheet/Media Info rows, Media Info refresh & `Hz` formatting, subtitle all-files permission refresh, sleep timer `< 5m` floor bug, and debounced zoom slider persistence

## v0.4.67

- Added Android TV support: Leanback launcher entry, `touchscreen` `required="false"`, and 320×180dp TV banner
- Added TV device detection (`TvUtils`, `LocalIsTv`), `MpxNavigationRail` start-edge navigation on TV, and crisp D-pad focus highlights (`mpxFocusHighlight`) across library, network, playback sheet, dialogs, and settings screens
- Fixed TV player orientation so playback stays landscape with TV transport chrome, and added full D-pad & hardware media-key player controls (`PlayerKeyHandler`)

## v0.4.66

- Fixed progress bar slider dragging to seek — `FloatingIsland` now only claims unconsumed `DOWN` pointers so `Slider` pre-slop `MOVE` events are never stolen before drag starts (#499)
- Added YouTube / MX Player style seek preview thumbnails when scrubbing the progress bar (floating card above the slider thumb) and during horizontal swipe-seek gestures (#500)

## v0.4.65

- Player seek gestures: fixed unpredictable position jumps when scrubbing mid-video — gesture detector was reading stale state captured at `currentDuration` change instead of live position, causing seeks to snap back to 00:00 or resume offset
- Accidental horizontal seeks from palm grips, system back-swipes, and vertical brightness/volume drags — now require a 24dp outer edge exclusion zone and 1.5× horizontal dominance before locking seek mode
- Double-tap seek misfires on wrong zones (tapping centre then right now correctly toggles play/pause then skips, not double-skip), and cross-zone taps no longer trigger seek
- Cancelled and system-interrupted drags now properly release pause state via `finally` cleanup
- Missed button/slider taps on floating chrome pills no longer fall through to the video gesture detector
- Rapid consecutive double-taps chain seek targets correctly (+10s, +20s, … rather than repeating from the same base position)

## v0.4.62

- Decoder pill is now a small island with only the mode letters (HW / HW+ / SW), and the video title is back
- Windows-1256 Arabic subtitles now render correctly (transcoded to UTF-8)
- Strip menu aligns to the left edge in landscape
- Media Information from the file list: long-press a video, tap the Info icon
- Me page: Tools section removed, new Collection section (History, Favourites, Playlists)
