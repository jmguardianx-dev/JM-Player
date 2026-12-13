<div align="center">

<img src="docs/images/logo.png" alt="JM Player logo" width="160" />

# JM Player

### An offline-first FLAC player for Android

[![Latest release](https://img.shields.io/github/v/release/jmguardianx-dev/JM-Player?style=for-the-badge&labelColor=0d1117)](https://github.com/jmguardianx-dev/JM-Player/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/jmguardianx-dev/JM-Player/android.yml?branch=main&style=for-the-badge&labelColor=0d1117&label=build)](https://github.com/jmguardianx-dev/JM-Player/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-GPLv3-blue?style=for-the-badge&labelColor=0d1117)](LICENSE)

**[Download the latest APK](https://github.com/jmguardianx-dev/JM-Player/releases/latest)** · [Changelog](CHANGELOG.md) · [Plan](SCOPE.md)

</div>

JM Player is a personal fork of [BitChord](https://github.com/kushagrasinghx/BitChord), rebuilt around a library of FLAC files on the phone. It keeps BitChord's Apple Music-style design and its audio engine, drops the streaming side, and adds the library and queue tools I liked in Musicolet.

It's built for one phone and installed from an APK, not the Play Store.

## Install

From the [latest release](https://github.com/jmguardianx-dev/JM-Player/releases/latest), download:

- `JMPlayer-v…_arm64-v8a.apk` for most phones
- `JMPlayer-v….apk` (universal) if you're not sure

Allow "Install unknown apps" for whatever you open it with. JM Player has its own app ID (`com.jmplayer.app`), so it installs next to BitChord and leaves it alone. Every release is signed with the same key, so a new version installs over the old one and keeps your queues, playlists and settings.

To update, tap **Settings > Miscellaneous > Check for updates**. The app never checks by itself.

## The app

The bottom bar has two tabs, Queues and Library. The player is BitChord's full-screen player, pulled up from the mini player; when there's something to resume, the app opens with it already up.

### Player

Artwork read from the file at full resolution, synced lyrics, motion art, EQ, crossfade and Automix, all as BitChord does them. Added: A-B repeat, and tapping the lyric line being sung loops that line. The sleep timer can stop after a number of songs as well as after a set time.

### Queues

Playing a folder, album or playlist queues every song in it, not a 25-song window. Each one you play is kept as its own saved queue (up to 20) with its place, so you can go back to where you were. The Queues tab lets you look through any of them, search it, drag songs around and remove them without switching playback, then switch over when you want.

### Library

Everything on the phone on one page: Replay at the top, then Folders, Songs, Artists, Albums and Playlists. It opens on Songs. Folders get their own Songs, Artists and Albums tabs. Songs can be renamed, moved, copied and deleted from their menu, using a copy-check-swap so a file is never half written. The output picker shows which Bluetooth codec is in use. A refresh button re-reads tags you changed in another app. Hold a song to select several, then edit their tags, delete them, play them next or add them to a queue or playlist together.

### Playlists and backup

Import `.m3u`/`.m3u8` playlists from Musicolet or a PC, with a report of what was found, what needs a yes, and what isn't on the phone; export any or all of them back out. Recently added, Most played and Never played keep themselves up to date, and rule playlists collect songs by folder, genre, artist or year. Songs moved with a file manager are found again on the next refresh. One tap in Settings saves playlists, queues, play counts and settings to a plain `.zip`, and a weekly copy can go to a folder you choose.

### Lyrics and tags

Word-by-word lyrics from online first, then the song's own (inside the FLAC or a `.lrc` next to it), then line-timed lyrics from online. Fetched lyrics are kept on the phone and go into a file only when you tap Embed, with a review list for checking many at once. A lyrics editor lets you paste words and tap along to time each line. The tag editor changes title, artist, album, genre, year, track number and cover, for one song or many, in the FLAC itself. A health check finds songs missing lyrics, covers or tags, and a duplicate finder shows copies side by side.

### Search

Search looks only at your own songs, and tapping a result plays it next without throwing your queue away.

### YouTube artist pages

These still work when you tap an artist in the player. A song there that you already have plays your own file instead of YouTube's stream, and the page ends with the artist's songs from your phone.

### Sound

32-bit float output by default on wired headphones and USB DACs, ReplayGain from FLAC tags, and a separate EQ for each output (speaker, each pair of headphones, the car).

### Headset buttons

One press plays or pauses, two skip, three go back, four or more fast-forward. Each count can be changed in Settings.

<p align="center">
  <img src="docs/images/screens/player.jpg" alt="The player" width="200">
  <img src="docs/images/screens/queues.jpg" alt="The Queues tab" width="200">
  <img src="docs/images/screens/library.jpg" alt="The Library tab" width="200">
  <img src="docs/images/screens/artist.jpg" alt="A YouTube artist page" width="200">
</p>
<p align="center"><sub>The player, Queues, Library and an artist page.</sub></p>

## What's gone

YouTube Music browsing, Spotify, JioSaavn, account sign-in, listening history, Discord, Listen Together, Google Drive backup, Chromecast, network shares, Android TV and Wear OS. Crash logs stay on the phone until you export them from Settings.

## Progress

| Phase | | Status |
| --- | --- | --- |
| 1 | Foundation: app identity, signed builds, upstream sync, crash logs, update check | Done |
| 2 | Offline build, music folders, 32-bit float, ReplayGain, EQ per output | Done |
| 3 | Queues, saved queues, A-B repeat, sleep after N songs, headset buttons, main tabs, file actions | Done |
| 4 | Playlists and backup (M3U, auto and rule playlists, plain `.zip` backups) | Done (1.1.2) |
| 5 | Lyrics and library tools (`.lrc` files, lyrics editor, tag editor, health check, duplicates) | Done (1.2.0) |
| 6 | Artwork (motion art store, folder covers, Download for offline, online switch) | Done (1.2.2) |
| 7 | Android Auto cleanup (local-only browse menu and search) | Done (next release) |

What changed in each release is in [CHANGELOG.md](CHANGELOG.md).

## How it's built

Every push to `main` builds a signed APK in GitHub Actions and publishes it as a release, with that version's notes taken from the changelog. No PC setup is needed.

Once a week a workflow merges BitChord's latest release. If it builds, a new APK goes out; if not, a pull request lists what clashes and nothing changes. [JM_CHANGES.md](JM_CHANGES.md) lists every change made to BitChord's code, so a merge knows what to keep.

Each build is checked on the phone against [TEST_CHECKLIST.md](TEST_CHECKLIST.md).

## Credits and licence

JM Player is based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and its contributors, who made the original app, its design and its audio engine. Lyrics come from the providers BitChord supports, including [LRCLIB](https://lrclib.net).

JM Player isn't affiliated with BitChord, Google, YouTube, Apple, Spotify or Musicolet.

Like BitChord, it's free software under the [GNU General Public License v3.0](LICENSE).
