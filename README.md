# MPx Player

[![Latest release](https://img.shields.io/github/v/release/mohammedbakri123/MPx-player)](https://github.com/mohammedbakri123/MPx-player/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Stars](https://img.shields.io/github/stars/mohammedbakri123/MPx-player)](https://github.com/mohammedbakri123/MPx-player/stargazers)

<p align="center">
  <a href="https://f-droid.org/en/packages/com.mpx.player/"
  ><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" width="25%" /></a>
</p>

A free, open-source media player for Android — built in native Kotlin with Jetpack Compose, powered by **mpv** for playback.

No ads. No tracking. Your files stay on your device.

## Download

**Latest: [v2.8.24](https://github.com/mohammedbakri123/MPx-player/releases/tag/v2.8.24)**

Get it on [F-Droid](https://f-droid.org/en/packages/com.mpx.player/) — the F-Droid build has no in-app update check.

Download the APK from [Releases](https://github.com/mohammedbakri123/MPx-player/releases/latest) — `arm64` for most modern phones, `armv7` for older 32-bit phones — then open it on your phone. Android will ask once to allow installs from your browser — that's normal for apps installed outside the Play Store.

- Requires Android 7.0+ (API 24)
- Current APK is ~22.3 MB (arm64), ~21.7 MB (armv7)

> This is an active project under development. Releases are verified by green builds. If something breaks on your device, please report it — see [Community](#community) below.

## What it does

**Playback (mpv)**
- Local video and music, folders, playlists, history and favourites
- Wide codec support via mpv, including files other players refuse
- External subtitles — pick a `.srt` / `.ass` / `.ssa` / `.vtt` file while a video plays, and it stays selected
- Subtitle customization — font size, colour and background, plus an ASS/SSA style override toggle; settings re-apply when the track changes
- Video Enhancements sheet — brightness, contrast, saturation, Color EQ and tone mapping, in the same layout as the subtitles sheet
- Media Information — codec, resolution, FPS, bitrate, audio and subtitle tracks, from the player sheet or by long-pressing a video in the list (Info icon)
- Picture-in-Picture, double-tap to skip, resume where you left off
- Player Layout Studio — rearrange the transport and header buttons, choose which playback-sheet sections and quick-action tiles show, and switch the floating pill transport on or off
- Customizable progress bar with a Constant Seeking preset, a minimal now-playing mode, and a Continue Watching toggle
- Dim watched videos and a NEW badge for videos added in the last 7 days (both toggleable in Settings); your last-played folder and video are highlighted
- The player runs in its own screen, so rotation no longer gets stuck when you leave a video — videos stay portrait until you rotate, MX-style
- Background video controls with a notification, and media preview artwork

**Network**
- Play a video straight from a pasted URL (mpv plays http(s) directly)

**Look and feel**
- Mono monochrome theme (the default), true-black dark theme + light theme
- Appearance Studio — icon sizing, a thicker seek bar, and tile polish
- Customizable app icons — pick your launcher icon from the icon studio, built around the new MPx emblem
- Frost-blur (Haze) pills, dock and sheets that actually blur over the video
- Translated into 9 languages (English, Arabic, German, Spanish, French, Hindi, Portuguese, Russian, Chinese)

## Screenshots

Real phone screenshots from v2.8.24. The same images are the F-Droid store listing screenshots (`fastlane/metadata/android/en-US/images/phoneScreenshots/`).

| | |
| --- | --- |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01-home.jpg" width="270" alt="Home"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02-player.jpg" width="270" alt="Video player"> |
| Home | Video player |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03-music-player.jpg" width="270" alt="Music player"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04-music.jpg" width="270" alt="Music library"> |
| Music player | Music library |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05-me.jpg" width="270" alt="Me tab"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06-appearance.jpg" width="270" alt="Appearance"> |
| Me tab | Appearance |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/07-appearance-settings.jpg" width="270" alt="Appearance settings"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/08-network.jpg" width="270" alt="Network stream"> |
| Appearance settings | Network stream |

## Community

This is where the project lives — please use these, not DMs:

- **Try it & give feedback:** [GitHub Discussions](https://github.com/mohammedbakri123/MPx-player/discussions) — tell us what works, what's slow, what's confusing. Device + Android version + what you were playing helps more than "it doesn't work".
- **Bugs & feature requests:** [Issues](https://github.com/mohammedbakri123/MPx-player/issues) — use the templates. Search first; a duplicate with a "+1" and your device info is still useful.
- **Chat with other users:** [Telegram group](https://t.me/+lFc18fX5Im40MGE0)
- **Contribute code:** see [CONTRIBUTING.md](CONTRIBUTING.md). Small fixes are welcome — check the [`good first issue`](https://github.com/mohammedbakri123/MPx-player/labels/good%20first%20issue) label.

Please be kind. See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## Build from source

Requires JDK 17 and the Android SDK (platform 36, build-tools).

```sh
git clone https://github.com/mohammedbakri123/MPx-player.git
cd MPx-player
./gradlew --no-daemon assembleDebug
```

Notes from building on this project:

- Gradle runs as root on some machines, so `mavenLocal()` resolves to `/root/.m2/repository`, not `~/.m2/repository`. Builds that need the mpv AAR must pass `-Dmaven.repo.local=$HOME/.m2/repository` (or set it in `gradle.properties`).
- A fresh Gradle home cannot always fetch the mpv AAR — reuse a Gradle home that already has it cached.
- Prefer `--no-daemon` builds; the Gradle daemon is blocked on some VMs.
- The debug build does **not** run R8. Before a release, always build the minified release variant too and check its output — a green debug build is no proof the release build works (v0.3.5 crashed at launch for exactly this reason: R8 stripped a library the downloader loads by reflection).

Full contributor guide: [CONTRIBUTING.md](CONTRIBUTING.md).

## Roadmap

- Smoother scrolling on Library / Music
- More theme / accent colours
- F-Droid listing — live on [F-Droid](https://f-droid.org/en/packages/com.mpx.player/) (submitted as [fdroid/fdroiddata!57521](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/57521), merged 2026-12-19)

Recently shipped, so no longer on this list: the rotation fix (the player now runs in its own PlayerActivity, v2.8.4, with the landscape fixes in v2.8.6–v2.8.9) and the landscape player controls (landscape-aware quick menu, compact quick strip).

See [open issues](https://github.com/mohammedbakri123/MPx-player/issues) for what's being worked on now. The current focus is fixing what's there before adding new features.

## Acknowledgements

- [mpv](https://mpv.io/) and [mpv-android](https://github.com/mpv-android/mpv-android) — the playback engine, under its licence
- [Seal](https://github.com/JunkFood02/Seal) — the in-app self-update checker and the shared-link URL matcher are adapted from Seal's `UpdateUtil` and `matchUrlFromSharedText`, with attribution in the code. The Seal-style downloader itself was removed in 2026-11.
- MX Player — UI inspiration only. MPx copies layout ideas in its own code; it does not use MX's source, binaries, assets, strings, or branding, and never will.

## License

MPx Player is free software under the **GNU General Public License v3.0** — see [LICENSE](LICENSE). That means anyone can use, study, share, and improve it, as long as derived work stays under the same licence.
