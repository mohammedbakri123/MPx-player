# Changelog

All notable changes to MPx Player will be documented in this file.

## Unreleased

## v2.9.6

- **No-Audio Video Fix:** A video with no audio track no longer errors after playing another video — it now plays normally instead of failing with no streams selected
- **YouTube Playback Restored:** YouTube videos play again instead of loading forever — stream headers now match the extraction client and companion audio attaches without blocking playback
- **URL Playlists (.m3u):** Playlists of stream URLs now play — .m3u/.m3u8 files open through the file picker and their entries queue as real items with their HTTP headers
- **Music Subfolders:** Music > Folders > Folder now lists subfolders above the tracks, so deep collections can be browsed level by level
- **ReplayGain:** New ReplayGain setting (Off / Album / Track) in the Player settings — Album falls back to track gain when a file has no album gain tag, and Off keeps any manual replaygain override in mpv.conf
- **Older-Phone Optimizations:** Low-end devices get lighter memory use and smoother playback — hardware-tier detection trims thumbnail caches, disables live blur, paces visualizers, and caps the mpv cache, while modern phones stay unchanged
- **Sort by Filename:** Music > View & Sort now offers Filename alongside Title, Date, and Size, with natural numeric ordering
- **Play Single File:** New "Play single file" toggle in the Music overflow menu — tapping a track plays just that file with no whole-directory queue; Play All, Shuffle, and multi-select still queue everything
- **Audio and Video Together:** New optional setting (off by default) to show audio and video files together in one list, like MX Player — audio entries open in the music player, video entries in the video player
- **Rounded Subtitle Backgrounds:** Text subtitle backgrounds now have rounded corners instead of sharp rectangles, in the same color and opacity as before
- **Multifunction Speed & Audio Buttons:** Double-tap the speed button to cycle 1.25x → 1.5x → 1.75x and hold it to reset to 1.0x — the audio button does the same for tracks (double-tap cycles, hold restores the default track)
- **Bigger Volume & Brightness Sliders:** New slider size option (Small / Medium / Large) in Settings > Gestures for the on-screen volume and brightness indicators — Small keeps today's size

## v2.9.5

- **Visualizer Size Balance:** The Blob ball is calmer (about half the spin and ripple speed) and capped on Large, while the other visualizer styles are boosted on Small and Medium — one size setting now fits all styles
- **Sharp Cover Art:** The large Now Playing cover now loads at full resolution instead of upscaling the 160px list thumbnail
- **SD Card Support:** Fixed SD-card media colliding with internal media that shared the same numeric id — SD music and videos now appear and play correctly, with volume-scoped identity
- **USB OTG Support:** USB drives connected via OTG now appear in the library — pick the drive once in Settings > List > USB storage (OTG) and its music and videos show up like internal storage
- **Move, Delete & Rename Files:** Media files can now be moved, deleted (with confirmation) and renamed from the library, for internal, SD and USB storage
- **Playback Sheet Order & More Button:** The 3-dots sheet list now shows in a stable canonical order instead of a different order every time, and the More button can be hidden from Settings > Player Layout > Dropdown
- **Info Button Removed:** The redundant (i) button is gone from the music Now Playing top bar — Media info is still in the 3-dots menu

## v2.9.3

- **Dropdown Chips Control the 3-Dots Menu:** The chips in Settings > Player Layout > Dropdown now actually control what appears in the 3-dots menu — deselected items move to More instead of snapping back to selected (a one-time migration keeps the Music settings entry visible for existing users)
- **Open With Task Fix:** Opening a video from a file manager now opens in MPx's own task instead of showing two MPx entries (MainActivity is now singleTask, so Back from the player returns to MPx's library)
- **Music Settings In-Sheet:** Music settings now open as a page inside the 3-dots sheet, like Video enhancements, instead of closing the menu and opening a separate sheet
- **Visualizer Size:** New Visualizer size selector (Small / Medium / Large) in the Music settings, default Small — the Blob ball on the Now Playing screen is now much smaller

## v2.9.1

- **Player Chrome Alignment:** Fixed the lopsided landscape chrome — the top and bottom rows now sit on symmetric left/right rails with even margins on both sides, matching mpvEx and mpvRx (the punch-hole cutout no longer pads one side more than the other)
- **Music Progress Bar:** The Now Playing progress bar is now thick like the video player's, with its own independent style and thickness selectors in the music settings (Thick, Standard, Slim, Wavy, Flat, Capsule, Minimal) — changing the video player's bar no longer affects it
- **Real-Audio Visualizer:** The Now Playing visualizer now reacts to the real audio (8-band mpv spectrum feed) instead of wobbling on a timer, and settles to stillness when paused or silent — plus four new shapes: Mirror, Orbit, Spiral, and Particles

## v0.4.82

- **Compact Playback Notifications:** Moved playback notifications (`Resumed from…` and status alerts) to a clean bottom-center glass pill above the seekbar (`widthIn(max = 360.dp)` instead of full-width) with automatic 3–4 s fade-out
- **Accumulative Double-Tap Seeking:** Consecutive double-taps on the right or left side within the active 1.2 s window now accumulate (`+10s` → `+20s` → `+30s` / `-10s` → `-20s` → `-30s`) instead of resetting back to `±10s`

## v0.4.81

- **Unified Player Top Pill Styling:** Restyled the Player Strip Menu pill (`PlayerTopChrome`) to match the Battery/Time and HW/SW decoder pills (`14dp` rounded corners, translucent white glass fill, `1dp` hairline border, zero drop shadow)

## v0.4.80

- **Smooth 2× Speed Transitions:** Removed the inflated `audio-buffer=0.5` override in `MpvLifecycleManager` so `libmpv` uses its native `0.2s` default, eliminating the fraction-of-a-second playback stall when entering or leaving `2×` speed
- **Long-Press 2× HUD Redesign:** Moved the long-press speed pill cleanly near the top edge (`16dp` when controls are hidden, `72dp` when visible) and switched to an unobtrusive compact `>> 2×` pill that only expands into a sleek tick-marked slider track while sliding left/right and auto-collapses back after 1.5 s

## v0.4.79

- **Instant System Theme Switching:** Fixed System Dark/Light mode not updating until app restart by tracking the live system `uiMode` before `attachBaseContext()` freezes the activity configuration and updating `LocalConfiguration`, `LocalContext`, and system bars immediately on `onConfigurationChanged`

## v0.4.78

- **Core Playback, Gestures & Lock Upgrades:**
  - Volume Boost up to `200%` via `libmpv` (`volume-max=200`) with warm amber boost indicator on the vertical HUD + Audio Pitch Correction toggle
  - Remember screen brightness across sessions, Swap Volume & Brightness gesture sides, two-finger Pan while zoomed (`video-pan-x`/`video-pan-y`), and Double-Back to unlock when controls are locked
  - In-player **A-B Loop** (with live top pill badge), **Frame-by-Frame Stepping** (`Frame -1` / `Frame +1`), and **In-Player Screenshot** saved to `Pictures/MPx Player`
  - Upgraded **Seek Preview** with pre-warmed `MediaMetadataRetriever` fallback chain plus throttled live `libmpv` keyframe scrubbing (`absolute+keyframes`) so MKV, 10-bit HEVC, AV1, and streams always show a live preview while seeking
- **Music Player Synced Lyrics:**
  - Added a **Lyrics** action pill and auto-scrolling modal sheet with tap-to-seek in `MusicPlayerView`, automatically reading local sibling `.lrc` files with optional on-demand **LRCLIB** lookup
- **Enthusiast Video, Subtitles & Display:**
  - **Dual Subtitles** (`secondary-sid`) primary + secondary subtitle selection
  - **Floating Live Video Enhancements Overlay:** compact translucent panel with zero backdrop scrim for real-time Brightness, Contrast, Saturation, Gamma, Deband, HDR-to-SDR Tone Mapping (`Auto`, `BT.2446a`, `Hable`, `Reinhard`, `Clip`), Horizontal Mirror, Vertical Flip, and Ambient Mode
  - **Dynamic Display Refresh Rate Matching:** matches high-refresh displays to video FPS and restores default mode on exit
  - **Ambient Mode:** subtle thumbnail-sampled cinema glow strictly inside letterbox/pillarbox bars
- **Network, YouTube & LAN Streaming:**
  - **Direct YouTube URL Playback** via NewPipeExtractor (`v0.27.1`, pure JVM, F-Droid safe) with quality selector (`2160p`–`360p`, HLS live, Audio Only) and synced adaptive video + companion audio (`audio-add`)
  - **WebDAV & HTTP Directory Browser** with saved servers, optional Basic Auth, and interactive folder browsing
  - **Local LAN Streaming / Cast Server:** zero-dependency local HTTP byte-range server for streaming local files to TVs, VLC, or browsers on the same Wi-Fi
- **MPV Config Editor, Preset Profiles & Custom Profiles:**
  - 7 built-in Android-tuned presets (**Extreme Power Saver**, **Performance**, **Balanced**, **High Quality**, **Anime 10-bit**, **Streaming**, **Constant Seeking**) + **Custom User Profiles** with Create, Share, Export (`.json`), and Import (`.json`/`.conf`)
  - Fixed `mpv.conf` precedence, `hr-seek=no` instant seeking, `vo=` preservation across surface attach/restore, live apply on save, SAF `createDocument` parent URI, `shaders/` sync, and `LocalActivityResultRegistryOwner` in `MainActivity`
- **App Icon & Home FAB:**
  - Updated app icon to the new transparent M-play emblem with properly scaled adaptive safe zone, light/dark adaptive background color, and Android 13+ monochrome themed icon
  - Upgraded Home FAB to an mpvEx-style expandable quick-action menu (**Recently Played**, **Open File**, **Open Link**) with global last-played resolution across nested folders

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
