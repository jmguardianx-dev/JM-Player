<div align="center">

<img src="docs/jm-logo.png" alt="JM Player logo" width="180" />

# JM Player

### An offline-first FLAC player for Android

[![Latest release](https://img.shields.io/github/v/release/jmguardianx-dev/JM-Player?style=for-the-badge&labelColor=0d1117)](https://github.com/jmguardianx-dev/JM-Player/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/jmguardianx-dev/JM-Player/android.yml?branch=main&style=for-the-badge&labelColor=0d1117&label=build)](https://github.com/jmguardianx-dev/JM-Player/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-GPLv3-blue?style=for-the-badge&labelColor=0d1117)](LICENSE)

</div>

JM Player is a personal fork of [BitChord](https://github.com/kushagrasinghx/BitChord), rebuilt around a local library of FLAC files. It keeps BitChord's Apple Music-style design and its audio engine, removes the streaming side, and adds the library and queue tools of Musicolet.

It is built for one person's phone and installed by APK, not from the Play Store.

## Download

Get the latest APK from the [Releases](https://github.com/jmguardianx-dev/JM-Player/releases/latest) page:

- `JMPlayer-v…_arm64-v8a.apk` for most phones
- `JMPlayer-v….apk` (universal) if unsure

Allow "Install unknown apps" for the app you open it with. JM Player installs alongside BitChord (it has its own app ID, `com.jmplayer.app`). Every build is signed with the same key, so new versions install over old ones without losing data.

To update, use **Settings > Miscellaneous > Check for updates**. JM Player never checks on its own.

## What it does

**Kept from BitChord**
- Apple Music-style interface, glass effects, animations and haptics
- Lossless FLAC and DSD playback, bit-perfect USB output, EQ, gapless playback, crossfade and Automix
- Synced lyrics, motion artwork, listening stats and Replay, Android Auto, home-screen widgets

**Added or planned** (see [SCOPE.md](SCOPE.md) for the full plan)
- Folders-first local library; only the music folders you choose are scanned
- Full-length Musicolet-style queues: several saved queues, queue switcher, A-B repeat
- M3U import and export, auto playlists, rule playlists and smart re-mapping
- Sidecar `.lrc` lyrics, lyrics editor and embed, tag editor, library health check, duplicate finder
- ReplayGain, EQ per output device, 32-bit float output on wired and USB
- Plain `.zip` backups you can read outside the app
- Crash logs kept on the phone, with **Export crash logs** in Settings. Nothing is sent anywhere.

**Removed:** YouTube Music, Spotify, JioSaavn, account sign-in, Discord, Listen Together, Google Drive backup, Chromecast, network shares, Android TV and Wear OS. Online access is limited to lyrics and artwork, off until switched on.

## Progress

| Phase | | Status |
| --- | --- | --- |
| 1 | Foundation: app identity, signed builds, upstream sync, crash logs, update check | Done |
| 2 | Offline build: streaming removed, local library home, folders first | Next |
| 3 | Queues | Planned |
| 4 | Playlists and backup | Planned |
| 5 | Lyrics and library tools | Planned |
| 6 | Artwork | Planned |
| 7 | Android Auto cleanup | Planned |

## How it is built

- **Builds:** every push to `main` builds a signed APK in GitHub Actions and publishes it as a release. No PC setup is needed.
- **BitChord updates:** once a week a workflow merges BitChord's latest release. If it merges and builds, a new APK is released. If not, a pull request lists what clashes, and the current version stays as it is.
- **Changes log:** [JM_CHANGES.md](JM_CHANGES.md) lists every change to BitChord's code, so merges know what to keep.
- **Testing:** each build is checked on the phone against [TEST_CHECKLIST.md](TEST_CHECKLIST.md).

## Credits and licence

JM Player is based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and its contributors. All credit for the original app, design and audio engine goes to them. Lyrics come from the providers BitChord supports, including [LRCLIB](https://lrclib.net).

JM Player is not affiliated with BitChord, Google, YouTube, Apple, Spotify or Musicolet.

Like BitChord, it is free software under the [GNU General Public License v3.0](LICENSE).
