<div align="center">

<img src="docs/images/logo.png" alt="JM Player logo" width="128" />

# JM Player

**Your local music library, treated like it matters.**  
An offline-first FLAC & MP3 player for Android with Apple Music-style polish, Musicolet-inspired queues, and built-in library maintenance tools.

<br>

[![Latest release](https://img.shields.io/github/v/release/jmguardianx-dev/JM-Player?style=for-the-badge&labelColor=0d1117&color=e8384f)](https://github.com/jmguardianx-dev/JM-Player/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/jmguardianx-dev/JM-Player/android.yml?branch=main&style=for-the-badge&labelColor=0d1117&label=build)](https://github.com/jmguardianx-dev/JM-Player/actions/workflows/android.yml)
[![Downloads](https://img.shields.io/github/downloads/jmguardianx-dev/JM-Player/total?style=for-the-badge&labelColor=0d1117&color=444)](https://github.com/jmguardianx-dev/JM-Player/releases)

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white&labelColor=0d1117)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7f52ff?style=flat-square&logo=kotlin&logoColor=white&labelColor=0d1117)
![Media3](https://img.shields.io/badge/engine-Media3-4285f4?style=flat-square&labelColor=0d1117)
![Offline first](https://img.shields.io/badge/online-off_by_default-2ea043?style=flat-square&labelColor=0d1117)
![No analytics](https://img.shields.io/badge/telemetry-none-2ea043?style=flat-square&labelColor=0d1117)
![License GPLv3](https://img.shields.io/badge/license-GPLv3-blue?style=flat-square&labelColor=0d1117)

<br>

**[⬇ Download Latest APK](https://github.com/jmguardianx-dev/JM-Player/releases/latest)** &nbsp;·&nbsp;
[Features](#-whats-inside) &nbsp;·&nbsp;
[Privacy](#-privacy--safety) &nbsp;·&nbsp;
[Compare](#-how-it-compares) &nbsp;·&nbsp;
[Numbers](#-by-the-numbers-v210) &nbsp;·&nbsp;
[Trade-offs](#-read-before-you-install) &nbsp;·&nbsp;
[Changelog](CHANGELOG.md)

<br>

<img src="docs/images/screens/player.jpg" alt="Now Playing" width="196">&nbsp;&nbsp;
<img src="docs/images/screens/queues.jpg" alt="Queues tab" width="196">&nbsp;&nbsp;
<img src="docs/images/screens/library.jpg" alt="Library tab" width="196">&nbsp;&nbsp;
<img src="docs/images/screens/artist.jpg" alt="Artist page" width="196">

<sub>Now Playing &nbsp;·&nbsp; Queues &nbsp;·&nbsp; Library &nbsp;·&nbsp; Artist page</sub>

</div>

---

## Why JM Player?

JM Player is a personal, sideloaded fork of [BitChord](https://github.com/kushagrasinghx/BitChord) built for people who own their music files. It keeps BitChord's fluid UI and audio pipeline, strips out streaming accounts and telemetry, and adds the queue controls and library tools you normally need three separate apps for:

- **Listen cleanly** — 32-bit float output, bit-perfect mode, ReplayGain, per-output EQ, and gentle Automix.
- **Stay organized** — up to 20 saved queues, Musicolet-style shuffle, M3U import/export, rule playlists, and zero-drama backups.
- **Keep your files healthy** — FLAC & MP3 tag editing, 4-source cover review, synced lyrics review, ReplayGain scanning, duplicate cleanup, and fake-lossless detection.
- **Stay private** — internet access is **off on fresh installs**, every request passes through one logged gate (`JmNet`), and accounts/tracking are permanently blocked.

---

## ✨ What's inside

<table>
<tr>
<td width="50%" valign="top">

### 🎧 Audio & Playback
- **32-bit float output** by default on wired headphones and USB DACs; **bit-perfect path** preserved from BitChord
- **ReplayGain** read from FLAC & MP3 tags, peak-limited and shown in plain words in *Stats for nerds*
- **One-tap ReplayGain scanner** that measures albums in the background and batches writes safely
- **Per-output EQ profiles** (speaker, each headset, Bluetooth device, car)
- **Bluetooth codec readout** in the output picker (suggests LDAC when available)
- **Gentler Automix** (blends last/first 30 seconds) with a dedicated Now Playing toggle
- **A–B repeat** and **loop the current lyric line**
- **Sleep timer** by time or song count, **headset button mapping**, **Quick Settings tile**, and **4×4 home-screen widget**

</td>
<td width="50%" valign="top">

### 📚 Queues & Library
- **Queues & Library tabs** with Folders, Songs, Artists, Albums, and Playlists — plus **persistent mini-player and bottom tabs** inside Library health and tool pages
- **Up to 20 saved queues**, each remembering its own order and playback position
- **Musicolet-style shuffle**: playing song moves to top, everything else shuffles after it; turning shuffle off restores the original order
- **Queue-end button** beside shuffle & repeat: **stop** at end of queue, or **repeat this same queue**
- **No duplicate entries** when adding songs already in the queue
- **Accurate drag-to-reorder** with a live insertion line
- **Joint artist splitting** (*"A & B"*), **Arrange playlists**, **Remove from a playlist** in every song menu, and **multi-select batch actions**

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 🏷️ Tags, Covers & Motion Art
- **Tag & cover editor for FLAC and MP3** (ID3v2.3 / 2.4), single track or batch editing
- **Album-wide cover updates** (only upgrades songs with missing or smaller artwork)
- **4-source cover picker** review grid: Apple Music, Deezer, MusicBrainz / Cover Art Archive, YouTube Music
- **Tag fetcher** pulls missing genre, release date, track/disc, composer, label, and ISRC without overwriting what you set
- **Motion (animated) album art** from Apple Music, Tidal *(with your own API keys)*, and community sources — preview & pick per album or per song
- **Multi-genre tag support** and inline lyrics editing inside the tag editor

</td>
<td width="50%" valign="top">

### 🎤 Lyrics
- **Word-by-word, line-timed, and plain lyrics** (including `[bg:]` backing vocals and duet tags)
- **Embedded tags + sidecar `.lrc` files**, with fetched lyrics saved for review before embedding
- **Smart auto-fetch gate**: skips background online lookups for **instrumental tracks** and songs that **already have word-by-word lyrics** (*Search all again* stays available manually)
- **Side-by-side compare**, bulk `.lrc` embed, and a **tap-to-time lyrics editor**
- **Instrumental mark** written straight to file tags (`INSTRUMENTAL=1`, `LANGUAGE=zxx`) so other players recognize it too

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 🩺 Library Health & Diagnostics
- **Fake-lossless detector** using spectrum cut-off analysis (spots upsampled/lossy-sourced FLACs)
- **Full-song spectrogram** viewer with kHz axis, time scale, and color key
- **One-glance checks** for missing/small covers, missing tags, missing lyrics, and missing ReplayGain
- **Side-by-side duplicate finder** with quality comparison and safe deletion
- **Incremental cached scans** and a built-in **Performance** monitor (RAM, CPU, battery split foreground/background)

</td>
<td width="50%" valign="top">

### 🗂️ Playlists, Backups & Auto
- **M3U / M3U8 import & export** with smart path/metadata matching and confirmation report
- **Auto playlists** (*Recently added*, *Most played*, *Never played*) and **Rule playlists** (genre/artist pickers + BPM rules)
- **Export library for AI** — generates a ready-to-share text inventory so an AI app can build `.m3u8` playlists solely from your songs
- **Auto re-link** finds songs moved outside the app
- **Streaming `.zip` backups** (optional weekly schedule) with selective restore
- **Android Auto** local-only browsing (Folders, Playlists, Albums, Artists, Saved queues) and search
- **Background in-app updates** with progress notification and built-in **Version history / What's new**

</td>
</tr>
</table>

---

## 🔒 Privacy & safety

No account. No ads. No analytics. No background telemetry. Every network request and every audio-file write is built to be inspectable and safe.

```mermaid
flowchart LR
    subgraph Net["Network Gate (off by default)"]
        direction LR
        F["Lyrics · Covers · Motion Art · Tags"] --> G{"JmNet Gate\nOnline switch + Wi-Fi only"}
        G -->|"Allowed"| L["On-device Network\nactivity log"]
        G -->|"Always blocked"| B["Discord · Scrobbling\nSpotify/Google sign-in\nListen Together"]
    end

    subgraph Write["Safe File Write (FLAC & MP3)"]
        direction LR
        E["Tag / Lyrics / RG edit"] --> T["Stage temp copy"] --> V["Verify tags +\naudio SHA-256"] --> S["Swap in place\n(keeps MediaStore ID)"]
    end
```

### When Online is turned on, what goes where?

| Feature | Service contacted | What it sees |
| --- | --- | --- |
| Lyrics | LRCLIB & BitChord's lyrics providers | Title, artist, album, length |
| Covers & motion art | Apple Music, Deezer, MusicBrainz / Cover Art Archive, YouTube Music, Tidal *(your own keys)* | Album & artist name |
| Metadata fill | Apple Music, Deezer, MusicBrainz | Album, artist, title / ISRC |
| Artist info & photos | Apple Music / YouTube Music *(Download extras only)* | Artist name |
| Update check | GitHub *(manual tap only)* | Request for latest release metadata |

- **Tidal API keys** (for Tidal motion art) stay strictly on your phone and are **excluded from backups**.
- **Crash logs** never leave the phone unless you tap *Export crash logs*.
- **Everything else stays local**: library, queues, playlists, play counts, fetched lyrics, covers, motion art, and performance metrics.

<details>
<summary><b>View Android permissions and why each is needed</b></summary>
<br>

| Permission | Reason |
| --- | --- |
| Music and audio / storage | Read your local music files |
| All files access | Edit tags, lyrics, and ReplayGain; rename, move, copy, and delete songs |
| Internet, network state | Used only when *Online* is switched on, or when you tap an online action |
| Notifications, foreground service | Media controls; background ReplayGain, download extras, and update runs |
| Bluetooth connect | Show device name and active Bluetooth codec |
| Modify audio settings | EQ profiles and output routing |
| Install packages | Hand downloaded APK updates to Android's installer (you still approve) |
| Quick Settings tile, vibrate, wake lock | Tile control, haptics, uninterrupted screen-off playback |

The phone-state permission requested by some upstream libraries is stripped from the build.

</details>

---

## 📥 Download & install

1. Open the **[latest release](https://github.com/jmguardianx-dev/JM-Player/releases/latest)**.
2. Pick the APK for your phone:

| APK | Best for | v2.1.0 size |
| --- | --- | :---: |
| **`JMPlayer-v…_arm64-v8a.apk`** | **Almost all modern phones** | **39.3 MB** |
| `JMPlayer-v…_armeabi-v7a.apk` | Older 32-bit Android phones | 33.6 MB |
| `JMPlayer-v…_x86_64.apk` | Emulators / x86 devices | 41.2 MB |
| `JMPlayer-v….apk` | Universal (if you're unsure) | 72.1 MB |

3. Allow *Install unknown apps* for your browser or file manager, then install.

> **Coexists cleanly with BitChord:** the package ID is `com.jmplayer.app`. Every release shares the same signing key so updates install right over the previous version and preserve your queues, playlists, and settings.

---

## 📊 By the numbers (v2.1.0)

Measured directly from the **v2.1.0** release build and test run — nothing estimated.

| Metric | v2.1.0 | Change vs 1.4.1 |
| --- | :---: | :---: |
| Unit tests passing (`app` + `shared` + `sharedUi`) | **2,017** (0 failed, 0 errors) | +326 tests |
| APK size — `arm64-v8a` | **39.3 MB** | −2.9 MB |
| APK size — `armeabi-v7a` | **33.6 MB** | −2.7 MB |
| APK size — `x86_64` | **41.2 MB** | −3.1 MB |
| APK size — universal | **72.1 MB** | −4.5 MB |
| JM Player code (`jmplayer` package) | **131 Kotlin files** · **23,188 lines** | +31 files |
| JM Player test files | **46** *(258 total across repo)* | +10 files |
| CI checks on release commit | Check ✅ · Release APK ✅ | — |

Tests cover FLAC/ID3 round trips, safe write checks, ReplayGain math & peak limiting, loudness measurement, lyrics parsing & timing, M3U matching, streaming backups, rule playlists, `JmNet` host rules, and spectrum cut-off quality analysis.

---

## ⚖️ How it compares

Snapshot of Musicolet's published feature list and upstream BitChord (December 2026). *"Not listed"* means absent from Musicolet's published list, not necessarily proven missing.

| Feature | **JM Player** | Musicolet | BitChord |
| --- | :---: | :---: | :---: |
| Price & ads | Free, no ads | Free, no ads | Free, no ads |
| Open source | ✅ GPLv3 | ❌ | ✅ GPLv3 |
| Offline-first | ✅ | ✅ | Partly (streaming-led) |
| Internet permission | Yes — **off by default** | **No internet permission** | Yes — on |
| Multiple saved queues | ✅ up to 20 | ✅ up to 20 | ❌ |
| Per-output EQ profiles | ✅ | ✅ | ❌ |
| ReplayGain playback & scanner | ✅ | Playback only | ❌ |
| Batch tag editor | ✅ FLAC + MP3 | ✅ | ❌ |
| Multi-source cover review grid | ✅ 4 sources | ❌ | ❌ |
| Synced + word-by-word lyrics | ✅ (with review & gate) | Synced (offline) | ✅ (no review) |
| Fake-lossless checker & spectrogram | ✅ | Not listed | ❌ |
| Duplicate finder | ✅ | Not listed | ❌ |
| Motion (animated) album art | ✅ | ❌ | ✅ |
| 32-bit float / bit-perfect audio | ✅ | Not listed | ✅ |
| Automix & crossfade | ✅ | Crossfade | ✅ |
| Android Auto | ✅ local-only | Not listed | ✅ streaming-led |
| arm64 APK size | ~39 MB | A few MB | ~40+ MB |

**Pick JM Player** if you want serious library upkeep (tag/cover editing, fake-FLAC detection, ReplayGain scanning, synced lyrics review) built into a modern player.  
**Pick Musicolet** if you want the smallest possible APK with zero internet permission and years of Play Store maturity.

---

## ⚠️ Read before you install

Being honest about the trade-offs:

1. **Built for one owner's phone & library.** Verified by hand against [TEST_CHECKLIST.md](TEST_CHECKLIST.md) — quirks on other devices, Android versions, or USB DACs are possible.
2. **Sideload only.** No Play Store listing or Play Protect review; updates happen via *Check for updates* or GitHub Releases.
3. **Larger than pure offline players.** At ~39 MB (`arm64`), most of the footprint comes from BitChord's audio/Compose stack and embedded YouTube artist pages.
4. **Requests *All files access*.** Needed to edit tags, lyrics, ReplayGain, and move/delete files. The entire codebase is open to inspect.
5. **Still declares the internet permission.** Even though it's off by default and gated by `JmNet`, the permission is present in the manifest.
6. **Unofficial online sources.** Lyrics, covers, and motion art rely on third-party services that can change or throttle without warning (Tidal motion art requires your own free developer keys).
7. **It modifies real audio files.** Tag edits, embedded lyrics, ReplayGain, and Instrumental marks write straight into songs via copy → verify → swap — still, always keep a backup of your music.
8. **Weekly upstream sync.** Merges BitChord releases automatically via pull request; a bad upstream change could occasionally sneak in.
9. **Phone-focused & English only** for JM Player's own screens (no tablet layout, TV, Wear OS, desktop, or iOS).

---

## 🛠️ Architecture & releases

| | |
| --- | --- |
| Stack | Kotlin, Jetpack Compose, AndroidX Media3 |
| SDK | Min Android 8.0 (`26`) · Target `36` · Compile `37` |
| Code layout | New features live in `jmplayer/`; BitChord hooks are minimal and marked `// JM:` |
| Merge safety | [JM_CHANGES.md](JM_CHANGES.md) documents every hook for weekly BitChord syncs |
| Automation | Pushes to `main` build & sign APKs via GitHub Actions with notes from [CHANGELOG.md](CHANGELOG.md) |

<details>
<summary><b>What's removed from BitChord</b></summary>
<br>

YouTube Music browsing *(artist pages kept)*, Spotify, JioSaavn, account sign-in, listening history, Discord rich presence, Listen Together, Google Drive backup, Chromecast, network shares, Android TV, and Wear OS.

</details>

<details>
<summary><b>Recent release highlights (full log in CHANGELOG.md)</b></summary>
<br>

| Version | Highlights |
| --- | --- |
| **2.1.0** | Major optimization sweep (faster scanning/tag edits, BitChord blur/backdrop fixes, RGB_565 + `onTrimMemory`, streaming backups, ~2.8 MB smaller APKs via WebP mipmaps), instrumental & word-by-word auto-fetch gate, queue-end button changed to repeat-this-queue / stop, persistent mini-player & bottom tabs on tool pages, queue drag-to-reorder fix |
| **2.0.2** | Queue-end button beside shuffle & repeat, Songs mode tabs in motion art list |
| **2.0.1** | Tidal motion art via your own developer keys, streaming hi-res spectrogram |
| **2.0.0** | Tidal motion art picker, Musicolet shuffle, gentler Automix, Version history & What's new, background updates, 4×4 widget, redesigned Library health, 120 Hz idle fix |
| **1.4.x** | MP3 tag editing, 4-source cover picker, Tag fetcher, Instrumental tags, no-repeat queues, rule playlists with BPM, Export library for AI, album-wide covers, symbol album fix |
| **1.3.x** | Fake-lossless quality check, ReplayGain scanner, Performance monitor, motion art tools |
| **1.2.x** | Lyrics & tag tools, Library health, duplicate finder, Android Auto |
| **1.1.x** | Saved queues, playlists, M3U import/export, backups |

</details>

---

## ✉️ Contact & credits

- **Contact / bug reports:** [jmguardianx@gmail.com](mailto:jmguardianx@gmail.com) *(attach **Export crash logs** from Settings along with your phone model & Android version)*
- **Built on** [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and contributors. Lyrics come from BitChord's supported providers including [LRCLIB](https://lrclib.net). The fake-lossless checker follows the spectrum cut-off approach popularized by Fakin' The Funk, implemented from scratch.
- JM Player is not affiliated with BitChord, Musicolet, Google, YouTube, Apple, Tidal, Deezer, MusicBrainz, or Fakin' The Funk.

Licensed under the **[GNU General Public License v3.0](LICENSE)**.
