<div align="center">

<img src="docs/images/logo.png" alt="JM Player logo" width="140" />

# JM Player

**An offline-first FLAC and MP3 player for Android, built for people who keep their own music on the phone.**

[![Latest release](https://img.shields.io/github/v/release/jmguardianx-dev/JM-Player?style=for-the-badge&labelColor=0d1117&color=e8384f)](https://github.com/jmguardianx-dev/JM-Player/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/jmguardianx-dev/JM-Player/android.yml?branch=main&style=for-the-badge&labelColor=0d1117&label=build)](https://github.com/jmguardianx-dev/JM-Player/actions/workflows/android.yml)
[![Downloads](https://img.shields.io/github/downloads/jmguardianx-dev/JM-Player/total?style=for-the-badge&labelColor=0d1117&color=444)](https://github.com/jmguardianx-dev/JM-Player/releases)
<br>
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white&labelColor=0d1117)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7f52ff?style=flat-square&logo=kotlin&logoColor=white&labelColor=0d1117)
![Media3](https://img.shields.io/badge/engine-Media3-4285f4?style=flat-square&labelColor=0d1117)
![No analytics](https://img.shields.io/badge/analytics-none-2ea043?style=flat-square&labelColor=0d1117)
![Licence GPLv3](https://img.shields.io/badge/licence-GPLv3-blue?style=flat-square&labelColor=0d1117)

**[⬇ Download the latest APK](https://github.com/jmguardianx-dev/JM-Player/releases/latest)** &nbsp;·&nbsp; [Changelog](CHANGELOG.md) &nbsp;·&nbsp; [Privacy](#-privacy) &nbsp;·&nbsp; [Weaknesses](#-weaknesses-read-before-you-install) &nbsp;·&nbsp; [Contact](#-contact)

<br>

<img src="docs/images/screens/player.jpg" alt="The player" width="200">&nbsp;
<img src="docs/images/screens/queues.jpg" alt="The Queues tab" width="200">&nbsp;
<img src="docs/images/screens/library.jpg" alt="The Library tab" width="200">&nbsp;
<img src="docs/images/screens/artist.jpg" alt="An artist page" width="200">

<sub>The player, Queues, Library and an artist page.</sub>

</div>

---

## What it is

JM Player is a personal fork of [BitChord](https://github.com/kushagrasinghx/BitChord). It keeps BitChord's Apple Music-style look and its audio engine, drops the streaming side, and adds the library and queue tools you'd expect from Musicolet, plus a set of tools for keeping a big FLAC library in good shape: tag editing, lyrics, covers, ReplayGain and a quality check that spots fake lossless files.

It's sideloaded from an APK. It's not on the Play Store.

## At a glance

<table>
<tr>
<td width="50%" valign="top">

### 🎧 Sound
- 32-bit float output by default on wired headphones and USB DACs
- Bit-perfect path kept as BitChord ships it
- ReplayGain from FLAC and MP3 tags, shown in the audio pipeline readout
- One-tap ReplayGain scanner that measures and saves
- Separate EQ for each output (speaker, each headset, the car)
- Bluetooth codec shown in the output picker
- Crossfade and Automix (BitChord's)

</td>
<td width="50%" valign="top">

### 📚 Library
- Queues and Library tabs; Folders, Songs, Artists, Albums, Playlists
- Up to 20 saved queues, each keeps its place
- Full-length queues (a folder queues every song in it)
- Multi-select: edit tags, delete, play next, add to queue or playlist
- Search scoped to the tab on show
- Joint artist credits split on the Artists tab

</td>
</tr>
<tr>
<td valign="top">

### 🏷️ Tags and covers
- Tag editor for **FLAC and MP3** (ID3v2.3 / 2.4), one song or many
- Cover picker with a review grid: Apple Music, Deezer, MusicBrainz / Cover Art Archive, YouTube Music
- Lyrics box in the tag editor
- Find genre, year and track number online
- Every file write is copy, check, swap: a file is never half written

</td>
<td valign="top">

### 🎤 Lyrics
- Word-by-word, line-timed and plain lyrics
- Reads embedded lyrics and sidecar `.lrc` files
- Fetched lyrics stay on the phone until you tap Embed
- Side-by-side compare, review list, tap-to-time editor
- A-B repeat and loop the line being sung
- Instrumental mark written into the file

</td>
</tr>
<tr>
<td valign="top">

### 🩺 Library health
- Sound quality check that flags upsampled or lossy-sourced "FLACs" (spectrum cut-off method), spectrogram on request
- Missing lyrics, covers, small covers, missing tags, missing ReplayGain
- Duplicate finder with copies side by side
- Motion art finder per album
- Results cached on disk, so a rescan is quick

</td>
<td valign="top">

### 🗂️ Playlists, backup, car
- M3U / M3U8 import with a match report, and export
- Auto playlists (Recently added, Most played, Never played) and rule playlists
- Songs moved in a file manager are found again
- Plain `.zip` backup, optional weekly copy, pick parts on restore
- Android Auto: local-only menu (Folders, Playlists, Albums, Artists, Saved queues) and search

</td>
</tr>
</table>

---

## 📊 Benchmarks

These are numbers measured for the 1.4.1 release, either from the build itself or from the test run before it shipped. Nothing here is estimated.

| What was measured | Result |
| --- | --- |
| Unit tests in the suite | **1,691** |
| Failures and errors in the 1.4.1 run | **0 / 0** |
| Time for the whole suite (JVM, summed per class) | **8.4 s** |
| CI checks on the release commit | Check ✅ · Android Release APK ✅ |
| APK size, arm64-v8a (most phones) | **42.2 MB** |
| APK size, armeabi-v7a (older 32-bit phones) | 36.3 MB |
| APK size, x86_64 | 44.3 MB |
| APK size, universal | 76.6 MB |
| JM Player's own code (`jmplayer` package) | 100 Kotlin files, 18,897 lines |
| Test files for that code | 36 |

What the tests cover, among other things: FLAC and ID3 tag reading and writing (round trips, padding, odd frames), the safe write flow, ReplayGain gain maths (track gain scales the audio by the right amount; a boost is held back so it never clips past the peak), loudness measurement, the lyrics parsers and timing, M3U matching, backup and restore, rule playlists, the network gate's host rules and the quality check.

**Not measured yet:** on-phone speed (app start, scan time, battery). The app has a **Performance** page (Settings) that times these on your own phone, by day, week and month, but no figures from it are published here. When there are real ones, they'll go in this table.

---

## ⚖️ How it compares

The other columns come from Musicolet's own feature list and BitChord's source code, checked in December 2026. "Not listed" means the feature isn't in Musicolet's published list, not that it's proven missing. Apps change, so treat this as a snapshot.

| | **JM Player** | Musicolet | BitChord (upstream) |
| --- | :---: | :---: | :---: |
| Price and ads | Free, no ads | Free, no ads | Free, no ads |
| Open source | ✅ GPLv3 | ❌ | ✅ GPLv3 |
| Works fully offline | ✅ | ✅ | Partly (built around streaming) |
| Internet permission | Has it, off by default (see [Privacy](#-privacy)) | **Doesn't ask for it** | Has it, on |
| Multiple saved queues | ✅ up to 20 | ✅ up to 20 | ❌ |
| EQ per output device | ✅ | ✅ | ❌ |
| ReplayGain from tags | ✅ | ✅ | ❌ |
| ReplayGain scanner (measures your files) | ✅ | Not listed | ❌ |
| Tag editor, many songs at once | ✅ FLAC + MP3 | ✅ | ❌ |
| Cover search with a review grid | ✅ 4 sources | ❌ (offline only) | ❌ |
| Synced lyrics from files and `.lrc` | ✅ | ✅ | ✅ |
| Lyrics fetched online, kept for review | ✅ | ❌ (offline only) | Fetched, no review |
| Word-by-word lyrics | ✅ | Not listed | ✅ |
| Fake-lossless check | ✅ | Not listed | ❌ |
| Duplicate finder | ✅ | Not listed | ❌ |
| Motion (animated) album art | ✅ | ❌ | ✅ |
| 32-bit float / bit-perfect output | ✅ | Not listed | ✅ |
| Automix and crossfade | ✅ | Crossfade | ✅ |
| Android Auto | ✅ local library | Not listed | ✅ streaming-led |
| APK size (arm64) | ~42 MB | a few MB | similar to JM Player |

**Where JM Player is ahead:** library upkeep. Tag editing with an online cover review, ReplayGain scanning, a fake-FLAC check, duplicates and a health page are all built in, so you don't need a PC or a second app.

**Where Musicolet is ahead:** it never goes online at all, it's far smaller, it's on the Play Store, and it's been used by millions of people for years.

---

## ⚠️ Weaknesses (read before you install)

Be clear on these before you download.

1. **One person's app.** It's built for one owner's phone and library. It's checked by hand on that phone against [TEST_CHECKLIST.md](TEST_CHECKLIST.md), not on a range of devices. Bugs on other phones, Android versions or DACs are likely.
2. **Sideload only.** No Play Store, so no automatic updates and no Play Protect review. You update by tapping *Check for updates* or downloading the APK yourself.
3. **Big APK.** At about 42 MB it's many times the size of a lean offline player. The size comes from BitChord's engine, Compose and the YouTube artist pages that are still inside.
4. **All-files access.** Editing tags, renaming, moving and deleting songs need Android's *All files access* permission. That's a lot of trust to hand an app. The code is open, so you can check what it does with it.
5. **It has the internet permission.** Unlike Musicolet, it *can* go online. It's off on a fresh install and every request goes through one gate you can watch (see below), but the permission is there.
6. **Unofficial sources.** Lyrics, motion art and some covers come from services that don't offer a public API for this. They can change or block access without warning, and a feature can stop working until a fix ships.
7. **Some cover sources aren't fully tested.** Deezer and MusicBrainz / Cover Art Archive cover search couldn't be tested from the build machine, only on the phone.
8. **Writes change your files.** Tag edits, embedded lyrics, ReplayGain and the Instrumental mark are written into the songs themselves. The copy-check-swap flow means a failed write leaves the old file intact, but keep a backup of your music anyway.
9. **Upstream merges.** BitChord's releases are merged in weekly. A merge can bring a new bug before it's caught.
10. **Phone only.** No tablet layout, Android TV, Wear OS, desktop or iOS.
11. **English only** for JM Player's own screens.

---

## 🔒 Privacy

Short version: no account, no analytics, no ads, no crash reporting to anyone, and nothing goes online unless you switch it on.

### What leaves the phone

- **Online is off on a fresh install**, and set to Wi-Fi only. With it off, nothing goes out except things you tap yourself, such as *Check for updates*.
- **One gate for everything.** Every network client in the app goes through a single check (`JmNet`). It decides each request, and it can't be skipped by a feature.
- **Some services are blocked for good**, whatever the switch says: Discord, Last.fm / Libre.fm / ListenBrainz scrobbling, Spotify accounts and Google sign-in.
- **Network activity page.** Settings shows every request the app made or refused: host, path (without the query), which feature, and the result. The log stays on the phone.

### When Online is on, what goes where

| Feature | Who it talks to | What they see |
| --- | --- | --- |
| Lyrics | LRCLIB and the other lyrics providers BitChord supports | Song title, artist, album, length |
| Covers and motion art | Apple Music, Deezer, MusicBrainz / Cover Art Archive, YouTube Music, Spotify / Tidal (motion art) | Album and artist name |
| Genre, year, track number | Apple Music, MusicBrainz | Album, artist, title |
| Artist photos | Apple Music or YouTube Music | Artist name |
| YouTube artist pages | YouTube | What you open, as with any YouTube client |
| Check for updates | GitHub | That a copy of the app checked (only when you tap it) |

Like any web request, each of these also sees your IP address. No sign-in is sent, because the app has no account.

### What stays on the phone

Your library, play counts, queues, playlists, settings, fetched lyrics, covers, motion art, the performance log and crash logs. Crash logs only leave the phone if you export them yourself. Backups are a plain `.zip` written to a folder you choose. There's no cloud sync.

### Permissions and why

| Permission | Why |
| --- | --- |
| Music and audio / storage | Read your songs |
| All files access | Write tags, lyrics and ReplayGain into files; rename, move, copy and delete songs |
| Internet, network state | Only used while Online is on, or for something you tap |
| Notifications, foreground service | Playback controls; keep a ReplayGain or tag run going in the background |
| Bluetooth connect | Show the Bluetooth codec and device name |
| Modify audio settings | EQ and output routing |
| Install packages | Hand a downloaded update to Android's installer. You still approve it |
| Quick settings tile, vibrate, wake lock | Tile control, haptics, keep playing with the screen off |

The phone-state permission that some upstream libraries ask for is removed from the build.

---

## 📥 Install

1. Open the [latest release](https://github.com/jmguardianx-dev/JM-Player/releases/latest).
2. Download `JMPlayer-v…_arm64-v8a.apk` (most phones), or the universal `JMPlayer-v….apk` if you're not sure.
3. Allow *Install unknown apps* for your browser or file manager, and open the APK.

The app ID is `com.jmplayer.app`, so it installs next to BitChord without touching it. Every release is signed with the same key, so a new version installs over the old one and keeps your queues, playlists and settings.

---

## 🛠️ How it's built

| | |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose |
| Playback | AndroidX Media3, BitChord's audio pipeline |
| Min / target Android | 8.0 (API 26) / API 36 |
| New code | All in its own `jmplayer` package; hooks into BitChord's files are small and marked `// JM:` |
| Change log for merges | [JM_CHANGES.md](JM_CHANGES.md) lists every hook, so upstream merges know what to keep |
| Builds | Every push to `main` builds a signed APK in GitHub Actions and publishes a release, with notes from [CHANGELOG.md](CHANGELOG.md) |
| Upstream sync | Weekly merge of BitChord's latest release; if it doesn't build, a pull request lists the clashes and nothing ships |

### Release history

| Version | Highlights |
| --- | --- |
| 2.0.2 | Queue end button beside shuffle and repeat (stop, or go on to the next saved queue), Songs tabs in the motion art list |
| 2.0.1 | Tidal motion art works again with your own Tidal keys (Settings > Online and artwork), spectrogram finishes on hi-res files |
| 2.0.0 | Motion art from Tidal with a picker, Musicolet shuffle, gentler Automix, Version history and What's new, background updates, 4×4 widget, Library health in Settings' design, smoother 120 Hz |
| 1.4.7 | Symbol album names (+, ÷, ×, =, -) no longer mixed up |
| 1.4.6 | Tidal in the Library health motion art tools |
| 1.4.5 | No repeats in the queue, rule playlists with genre/artist pickers and BPM, Export library for AI |
| 1.4.4 | Tag fetcher: genres, dates, track and disc numbers, composer, label and ISRC from Apple Music; Fill button in the tag editor |
| 1.4.3 | Genre check against Apple Music, multi-genre tags, album-wide covers, background Download for offline |
| 1.4.2 | Smoother tab switch, motion art own-release fix, Artwork All tab |
| 1.4.1 | MP3 tag editing, cover picker with 4 sources, Instrumental switch, lyrics in the tag editor, one-tap ReplayGain |
| 1.4.0 | Single network gate and Network activity page, artist photos, tab search |
| 1.3.x | Sound quality check, ReplayGain scanner, Performance page, motion art tools |
| 1.2.x | Lyrics and tag tools, library health, duplicates, artwork, Android Auto |
| 1.1.x | Queues, playlists, M3U, backup, Library tabs |

Full notes for every release are in [CHANGELOG.md](CHANGELOG.md).

### What's removed from BitChord

YouTube Music browsing (artist pages stay), Spotify, JioSaavn, account sign-in, listening history, Discord, Listen Together, Google Drive backup, Chromecast, network shares, Android TV and Wear OS.

---

## ✉️ Contact

Bug reports, feature requests or anything else: **[jmguardianx@gmail.com](mailto:jmguardianx@gmail.com)**

When reporting a crash, tap *Export crash logs* in Settings, attach the file and say which phone and Android version you're on.

---

## Credits and licence

JM Player is based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and its contributors, who made the original app, its design and its audio engine. Lyrics come from the providers BitChord supports, including [LRCLIB](https://lrclib.net). The sound quality check follows the method popularised by Fakin' The Funk, written from scratch.

JM Player isn't affiliated with BitChord, Musicolet, Google, YouTube, Apple, Spotify, Deezer, MusicBrainz or Fakin' The Funk.

Like BitChord, it's free software under the [GNU General Public License v3.0](LICENSE).
