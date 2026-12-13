# JM Player — scope

Dec 12, 2026 · @Joel Michael

## Overview

JM Player is a personal fork of BitChord, the open-source Android music app, rebuilt around a local FLAC library of about 900 songs. It keeps BitChord's look and audio engine, removes the streaming side, and adds the library and queue features of Musicolet.

Guiding principles:

1. **Offline first.** Everything core works with no internet. Online features are opt-in extras, and whatever they fetch is saved so it keeps working offline.
2. **Keep the look.** BitChord's Apple-style design, glass effects and animations stay as they are.
3. **Delete where safe, switch off where tangled.** Features that sit in their own files and libraries are deleted to cut app size. Features woven through shared files are switched off instead, so nothing breaks and BitChord updates still merge.
4. **New features in new files.** JM Player's additions live in their own files, with small hooks into BitChord's code.
5. **Personal use.** Installed by APK, not the Play Store. BitChord is GPLv3, so JM Player stays GPLv3 and open source if it is ever shared.

## UI and design

The interface stays exactly as BitChord ships it. No redesign is in scope, with one exception: the main tabs below.

- Apple Music–style layout, glass and blur effects, fluid animations and haptics
- Now Playing screen with motion artwork, mesh-gradient background and synced lyrics view
- Existing themes and settings for player style
- New JM Player screens (queues, M3U import, auto playlists) are built from BitChord's own components so they match
- New app name **JM Player**, a new JM logo as the app icon, and a new app ID so it installs alongside BitChord
- **Battery saver for long drives:** motion art and the gradient animation pause while the screen is off or Android Auto is in use, and resume when the phone screen is back on

### Main tabs

The bottom bar is rebuilt around listening, Musicolet-style. Each tab reuses BitChord's own screens and components. Tapping a tab, or swiping left or right on a tab's page or its top bar, moves between tabs.

There are two tabs. The player is not a tab: it is BitChord's player sheet, raised from the mini player as BitChord does it, so it looks the same wherever it is opened. When something was played before, the app opens with the player already up; a swipe down shows the Queues tab under it. With nothing ever played, the app opens on Library. (From 1.1.0 to 1.1.1 the player was also drawn as a Playing tab; it was dropped because it repeated the player sheet with slightly different spacing.)

1. **Queues.** Opens on the playing queue, over the same artwork background as the player, with each song's small album art on the left. From here you can:
   - Switch between queues from a dropdown on the queue's name at the top; queues are named for where they came from (folder, album, artist or playlist) and show the song count and current song
   - Find the playing song: a pulsing play button at the right of the title row scrolls to it
   - Review any queue: scroll, reorder, remove songs and add songs, without switching playback to it
   - Search within a queue, as in Musicolet: tapping a result scrolls to that song and highlights it in the queue, without playing it. The same search is in the player's own queue view
   - Switch playback to a queue, resuming where it left off
   - Delete queues, or clear all but the one playing
   - The player's own queue view stays as it is, for the queue playing now
   Queue options (how many queues to keep, whether played songs stay visible, what a swipe on a queue row does) are in Settings. Searching in the player's queue hides the play controls while the keyboard is up.
2. **Library.** Everything on the phone on one page. Replay's cards sit at the top with Play and Shuffle under them (no big folder picture), then the Folders, Songs, Artists, Albums and Playlists tabs and the list. Opening a folder shows the same Songs, Artists and Albums tabs for that folder's songs alone. Besides browsing and playing, you can work with the files: rename, move or copy them to another music folder, delete them (deleted straight away after a confirmation; there is no recycle bin), and see file details. Any change to a song file uses the safe write flow. The sort picked from the top bar orders every tab (folders, artists and albums by name or by their newest song), and the Library keeps its sort. It opens on Songs when the app starts, and while the app runs it returns to the tab last shown. There is no listening history button (it needs a YouTube sign-in). A refresh button in the top bar of the Library and any folder makes Android re-read files whose tags changed, picks up new files and drops deleted ones, then lists the page again, so a tag edit shows without closing the app. BitChord's separate Library page is no longer a tab.

Artist and album pages from YouTube stay as BitChord shows them, but a song tapped there plays the copy on the phone when there is one (same title once brackets and punctuation are set aside, a shared artist, and a length within a few seconds), and YouTube's stream only when there is none. A YouTube artist page ends with an **On this phone** section: every song by that artist on the phone (songs they share a credit on too), with Play and Shuffle to queue them all.

There is no Search tab: search is a button at the top of Library, and still searches only the local library. Tapping a search result plays that song now, slotted in right after the song that was playing; the rest of the queue stays as it was and carries on after it.

The mini player stays on both tabs; tapping it or pulling it up raises the player sheet.

**One song menu everywhere.** Every song's three-dot menu, wherever it is opened (the player, the player's queue, Queues, Library, search), offers BitChord's rows plus: Stop after this song (for a song in the playing queue), Add to a playlist, Add to a queue (the playing queue or a saved one), Share file, Delete file (after a confirmation, the file is deleted, removed from every queue and playlist, and playback moves on if it was playing), and the other file actions.

**Notification.** The media notification shows a plain music note, not BitChord's logo.

Settings tabs kept in full: **Appearance** and **Performance**, along with every playback, crossfade and Automix setting. Only settings for removed features (accounts, YouTube, Spotify, Discord, Listen Together, Drive) are hidden.

## Library and browsing

The local library becomes the home screen, with folders as the main way in.

| Area | Status | Change |
| --- | --- | --- |
| Folders | Exists in BitChord | Merged into the Library tab (the last, after Queues), Musicolet-style, with file actions; folders get their own Songs / Artists / Albums tabs |
| Songs, Albums, Artists | Exists | Kept as is |
| Playlists | Exists | Kept, plus the additions under Playlists |
| Home screen | YouTube feed today | Replaced by the local library |
| Search | Searches YouTube | Searches only the local library, from a button at the top of Library rather than its own tab |
| Genre view | Not in BitChord | Not added; genre stays available in rule playlists and the health check's filters |
| Library scan | Exists | Kept; reads tags from Android's media index |

**Music folders.** You choose which folders JM Player uses. Only songs inside those folders are scanned, shown and played; everything else on the phone (WhatsApp audio, call recordings, voice notes) is ignored. Folders can be added or removed in Settings at any time.

### Library tools

**Library health check.** One screen that scans the library and shows a health score and how many songs each check finds, grouped into Sound quality, Lyrics, Artwork and Tags. A check opens its songs, which a search box narrows by title, artist, album, folder or genre (for example no lyrics + Malayalam).

- Sound quality, as Fakin' The Funk checks it (that app is closed source, so this is JM Player's own version): files made from an MP3 or AAC (spectrum cut-off), maybe from a 320 kbps file, hi-res made from CD quality, 24-bit files with only 16 bits used, lossy files cut lower than their bitrate, files that don't play to the end. Each song shows its spectrum and a spectrogram.
- No lyrics, or lyrics without timing
- No cover, or cover below a chosen size (for example under 500 px)
- Missing tags: artist, album, genre, year, track number
- No ReplayGain tags
- Possible duplicates
- Narrow by title, artist, album, folder or genre

From the results you can open the tag editor, fetch lyrics or covers, or select many songs and fix them together.

**Tag editor.** Edits title, artist, album artist, album, genre, year, track number and cover, for one song or many at once. Every change is written into the FLAC file, never into an app-only database.

**Duplicate finder.** Finds the same song saved more than once, matched by title + artist + duration, with file-name matches as a hint. Shows each group side by side with format, bit depth, sample rate, size, folder and sound quality verdict, so you keep the best copy (a FLAC made from an MP3 doesn't count as the best). Shows how much space the extra copies take; a copy, or every copy but the best, is deleted only after confirmation.

## Playback and queues

The biggest change is the queue. BitChord only keeps a short window loaded: 25 songs behind and 25 ahead of the current one. That suits streaming but limits a local library. JM Player replaces it with full Musicolet-style queues.

- **Full queue.** Playing a folder, album or playlist loads every song in it, whether 50 or 900, with no window limit.
- **Multiple queues.** Saved queues that work as in Musicolet, up to 20 at once, one per folder, album or playlist. Each remembers its own position, so switching back resumes where it left off.
- **Queue switcher.** A strip or sheet in the player to jump between saved queues, plus the full Queues tab (see Main tabs) to review and manage them all.
- **A-B repeat.** Loop any section of a song between two set points.
- **Lyric line loop.** Tap a synced lyric line to repeat it.
- **Kept from BitChord:** shuffle, repeat, gapless playback, crossfade, Automix and its transitions, sleep timer, playback speed, undo in the queue.
- **Removed:** autoplay and radio, which pull songs from YouTube.
- **Two sleep timer types, Musicolet-style:** stop after a set time (hh:mm), or stop after a set number of songs. Both fade out the last few seconds instead of cutting off.
- **Headset button controls**, for wired and Bluetooth headsets and car buttons:
  - 1 press: play or pause
  - 2 presses: next song
  - 3 presses: previous song
  - 4 or more presses: fast-forward while pressing continues
  - Press counts and actions can be changed in Settings
- **Queue design: BitChord's look, Musicolet's handling.** The queue keeps BitChord's styling, with Musicolet's controls:
  - Drag any song to reorder, with a handle on every row
  - Swipe to remove, with undo
  - Play next, add to end of queue, move to top or bottom
  - Select many songs to move, remove or add to a playlist together
  - Tap any song to jump there without clearing the queue
  - Save the current queue as a playlist
  - Smooth scrolling and dragging even with the whole 900-song library queued
  - Search the queue: tapping a result jumps to that song's place in the queue and highlights it, without playing it

Automix already works on local files: it analyses each FLAC on the phone to plan the transition, with no internet. Its analyser also has YouTube code paths, so switching YouTube off must be done in a way that leaves Automix working, and it is tested on local songs after Phase 2.

## Audio quality

BitChord's audio engine stays untouched. It already decodes FLAC losslessly, has a fix for Samsung's FLAC decoder bug, and offers bit-perfect output.

- Kept: FLAC and DSD playback, bit-perfect USB output, EQ, spatial audio, loudness normalisation
- Change: default output precision set to **32-bit float** on wired and USB routes, so 24-bit FLACs are not cut to 16-bit. The phone speaker stays at 16-bit, as BitChord sets it for stability.
- Added, unless BitChord already has one: a small quality badge on Now Playing showing format, bit depth and sample rate (for example FLAC 24/96)
- Added: **ReplayGain support.** Reads track and album gain tags from FLACs, so songs play at an even volume without changing the files. Album mode keeps the volume steps inside an album as the artist intended.
- Added: **EQ per output device.** Separate EQ settings for the phone speaker, each pair of earphones or headphones, the car (Bluetooth or Android Auto) and USB DACs. Switches automatically when the output changes.

Every FLAC playback feature in BitChord is kept as it is:

- Lossless FLAC decoding through Android's decoder, with BitChord's built-in FFmpeg decoder as backup
- The fix that switches Samsung phones to a safe FLAC decoder
- Bit-perfect modes: BitChord's own USB driver, Android 14 USB bit-perfect, and exclusive output on music players
- 16-bit and 32-bit float output precision, with higher precision switched on automatically for LDAC and aptX HD
- Gapless playback and embedded tag and cover reading for FLAC files

## Lyrics

Lyrics follow a fixed order. The internet is only used first for word-by-word lyrics; otherwise the song's own lyrics win, and line-timed lyrics from online come last.

1. **Word-by-word synced lyrics, online.** Each word lights up as it is sung. Fetched from BitChord's lyrics sources when online lyrics are switched on.
2. **The song's own lyrics, offline.** Lyrics embedded in the FLAC, or a sidecar `.lrc` file next to it.
3. **Line-timed lyrics, online.** Only when the song has no lyrics of its own, fetched from LRCLIB and BitChord's other sources.

Word-by-word lyrics, once fetched, are saved in JM Player's own lyrics store so they work offline next time. Fetched lyrics go into the song file only when you choose Embed.

- **Kept:** synced lyrics embedded in the FLAC, the lyrics view, and the current lyric line on Android Auto and the lock screen
- **Added: sidecar `.lrc` files.** Read `Song.lrc` sitting next to `Song.flac`, which BitChord ignores today
- **Added: bulk embed.** One action that writes every sidecar `.lrc` into its matching FLAC
- **Added: Embed if it fits.** Any fetched lyrics, word-by-word or line-timed, show an **Embed** button. After checking they are right, one tap writes them into the FLAC, replacing what was there after a confirmation. Nothing fetched is written into a file automatically. A review list shows all fetched-but-not-embedded lyrics so many can be checked and embedded in one sitting.
- **Added: lyrics editor.** Paste lyrics and tap along to time each line, then save into the file. Writes to the file, never to an app-only database.

## Playlists

Playlists stay on the phone, and they can be built in bulk instead of one song at a time.

- **Kept:** BitChord's on-device playlists, and adding a whole queue to a playlist in one go
- **Added: M3U import and export.** Import `.m3u`/`.m3u8` files made on a PC or in another app, and export any playlist the same way
- **Added: folder to playlist.** Turn a folder into a playlist in one tap
- **Added: auto playlists**, updated on their own:
  - Recently added
  - Most played
  - Never played
  - (By genre was dropped in 1.2.1 at the owner's request; rule playlists cover genres)
- **Removed:** YouTube Music playlists, liked songs and Spotify import

### Auto-mapping playlists

A built-in mapper builds and repairs playlists without matching 900 songs by hand.

- **Rule playlists:** create playlists from rules over folders and tags, for example every song in `Music/Phonk`, or genre = Malayalam and year before 2000. One run maps the whole library; new songs that fit a rule join automatically.
- **Smart matching on import:** each entry in an imported playlist is matched to a local file by path first, then file name, then title + artist + duration. Works even when the playlist came from another phone or app with different folder paths.
- **Match report:** after each run, a list of songs it matched, songs it was unsure about (to confirm), and songs it could not find.
- **Re-map after moving files:** if songs are moved or renamed, one action re-links every playlist instead of leaving broken entries.

### Backup and export

Everything JM Player knows can be exported to files you own, readable outside the app.

- **One-tap backup** to a single `.zip`: playlists, saved queues, auto-playlist rules, play counts, Replay and listening history, saved word-by-word lyrics, motion-art index and all settings
- **Readable inside:** playlists as `.m3u8`, everything else as JSON. Not encrypted, unlike Musicolet's backup.
- **Automatic backups:** once a week to a chosen folder, overwriting the same single backup file each time instead of making new copies
- **Restore:** from any backup, with playlists re-mapped to local files using the smart matching above
- **Export playlists only:** all playlists as `.m3u8` files into a folder, for use in other players or on a PC

### Moving over from Musicolet

Data comes from Musicolet, not BitChord. Musicolet's own backup is encrypted, so it can't be read directly.

- **Playlists:** exported from Musicolet as M3U files if Musicolet offers playlist export, then imported with the auto-mapper, which matches each song to its file. To confirm in Musicolet before Phase 4.
- **Lyrics already embedded** in FLACs through Musicolet carry over automatically, since they live in the files.
- **Lyrics saved only inside Musicolet:** on hold for now.
- **Play counts and history** can't be read from Musicolet's encrypted backup, so JM Player's stats and Replay start fresh.
- BitChord's data is not imported.

## Online features: lyrics and artwork only

JM Player uses the internet for two things only: lyrics and artwork. Both are off until switched on, can be set to Wi-Fi only, and everything fetched is saved on the phone so it works offline afterwards.

| Feature | What it fetches | Where it is saved |
| --- | --- | --- |
| Synced lyrics | Word-by-word lyrics first; line-timed lyrics only for songs with none of their own | JM Player's lyrics store; into the FLAC only when you tap Embed |
| Motion artwork | Apple Music first, then Tidal, then community clips. Spotify Canvas is removed. | Permanent folder JM Player/Cache/Motion art on phone storage, with a saved index of which clip belongs to which album or song |
| Album covers | Higher-resolution covers for albums with missing or low-quality art | Embedded into the FLAC, or saved as `cover.jpg` in the folder |

- **Download for offline:** one action that fetches lyrics, motion art and covers for the whole library over Wi-Fi, skipping anything already present
- **Match safety:** BitChord's strict matching is kept, so the wrong clip or cover is skipped instead of shown
- **Mesh-gradient background** stays as the offline fallback when no motion art exists
- Motion artwork relies on unofficial routes into Apple, Spotify and Tidal, so a source can stop working until a BitChord update fixes it
- Everything else online in BitChord is switched off (see Removed from BitChord)
- **Motion art saved once per album:** each clip is stored as one file, named by album, in `JM Player/Cache/Motion art`. The index links every song to its album's clip, so all songs on an album share the same file instead of each downloading or saving its own copy. A song gets its own file only when its source has a clip for that specific song. Identical clips are also detected by file fingerprint and kept once.
- **Motion art kept up to date:** whenever internet is available (Wi-Fi only if that setting is on), JM Player re-checks the sources for newer or better clips.
- **Motion art tools (Library health, added in 1.3):** albums with and without motion art; for each one, why it has none (the tagged release isn't in Apple Music, or has no clip) and every release the song is on (found by ISRC when the file has one, else by title and artist, in the phone's country catalogue and then the US one) with which have motion art, a preview and Use for this album. Look in other releases does the same for every album without a clip and uses a clip from the same song's album, deluxe, single or EP, never a live album, remix or compilation. A clip chosen this way is pinned: the automatic check leaves it alone. Nothing here runs unless it is tapped.
  - When a song plays, its album is re-checked if the last check was over 7 days ago
  - A background check runs over the whole library on Wi-Fi while charging
  - Albums with no clip yet are re-checked too, so newly released motion art gets picked up
  - A newer album-wide clip **replaces** the album's file, and every song on the album uses it
  - A new clip for one specific song is saved as **its own file** for that song; the rest of the album keeps the album clip
  - The old file is deleted only after the new one has fully downloaded, so art never goes missing mid-update

## Stats, Android Auto and widgets

- **Listening stats and** Replay: kept in full, including every Replay screen and item (yearly Replay, top songs, artists and albums, listening time). Recorded on the phone only and included in the backup.
- **Android Auto:** kept. The browse menu shows only Folders, Playlists, Albums, Artists and saved queues, with no YouTube sections. The current synced lyric line keeps showing in place of the artist name. Motion art and full lyrics can't appear there, because Android Auto only allows a still cover and one text line. Needs Android Auto's Unknown sources setting turned on once, since the app isn't from the Play Store.
- **Home-screen widgets:** kept as they are
- **Wear OS watch app:** removed

## Removed from BitChord

Self-contained features and their libraries are deleted outright, which also shrinks the app. YouTube code that runs through shared files (the player service, main screen, Automix analyser) is switched off instead and removed later only where tests show nothing depends on it.

| Feature | Why it goes |
| --- | --- |
| YouTube Music: home, explore, search, mixes, streaming, downloads | Streaming, not needed for a local library |
| Autoplay, radio and quality upgrade | Pull in online songs |
| Account sign-in | Only used for YouTube and Spotify |
| Spotify and JioSaavn | Streaming services |
| Discord status and scrobbling | Online sharing |
| Listen Together | Online group listening |
| Google Drive backup | Replaced by the plain local backup |
| Update checker | Points to BitChord's releases; replaced by JM Player's own manual check |
| Chromecast and NAS (SMB/WebDAV) | Not needed |
| Android TV, Wear OS, web and backend | Not needed |

## Technical approach and update workflow

The fork is set up so BitChord updates merge in with little effort, even without a Claude subscription.

- **Repo:** a GitHub fork of `kushagrasinghx/BitChord`, with BitChord kept as the upstream source
- **Build variant:** a `jmplayer` build that deletes self-contained features and their libraries (TV, Wear OS, web, backend, Cast, SMB, Spotify, JioSaavn, Discord, Listen Together, watch installer and its ADB libraries) and switches off YouTube code inside shared files
- **New code:** in its own package (`jmplayer`), with small marked hooks into BitChord files
- **App identity:** new app ID, name and icon, so it installs next to BitChord
- **Changes log:** a `JM_CHANGES.md` in the repo listing every change and every hook, so any person or tool fixing a merge knows what to keep
- **Auto-update:** a GitHub Action checks BitChord weekly for new releases, merges them, and builds the APK
  - No conflict: the new APK is ready to download from GitHub
  - Conflict: a pull request lists the clashing files, and the current version stays untouched
- **Fixing conflicts later:** Claude Code on pay-as-you-go API credits, a one-month subscription, a free AI coding tool, or skipping that update
- **Builds:** made in GitHub Actions, so no Android Studio is needed on a PC
- **In-app update check:** a Check for updates button in Settings looks at JM Player's own GitHub releases and offers the new APK. It runs only when pressed, never automatically or in the background.
- **Public repo:** the fork is public on GitHub, as GPLv3 expects. Build minutes for public repos are free.
- **App signing:** Android only installs an update over the old app if both are signed with the same key. Phase 1 creates one JM Player signing key and stores it in GitHub's encrypted secrets, which stay hidden even in a public repo. Every build is signed with it automatically. A backup copy of the key and its password goes to a safe place outside GitHub (for example Google Drive). The key is never committed to the repo. Losing it means uninstalling and losing app data, so the backup is part of Phase 1.
- **Safe file writing:** every change to a song file (tags, lyrics, covers) is written to a temporary copy first, checked that it still plays and reads correctly, then swapped in for the original. The temporary and leftover copies are deleted once the swap succeeds, so no duplicate files are left behind. If anything fails, the original stays untouched. Bulk actions show a preview of what will change before applying.
- **Storage permission:** writing to song files needs Android's All files access. JM Player asks for it on first launch with a plain explanation, and features that write to files stay disabled until it is granted.
- **Crash logs:** crashes and errors are saved on the phone. Settings has an Export crash logs button that produces one file to share when reporting a bug. Nothing is sent anywhere automatically.
- **Test checklist:** every build is checked on the phone against a short list before it is accepted:
  - FLAC plays, including a 24-bit file, with no gaps between songs
  - Automix and crossfade work on local songs
  - Queue: a 900-song queue scrolls and drags smoothly; saved queues resume
  - Lyrics show and the Android Auto lyric line updates
  - Android Auto browses folders and playlists
  - Motion art shows offline from the cache folder
  - A tag edit and a lyrics embed save correctly and leave no extra files
  - Backup and restore round-trip
  - Plus checks for whatever the phase added

## Build phases

Phases 1 and 2 come first, while a Claude subscription is still active. Each phase ends with a working APK.

1. **Foundation:** fork, new app ID and name, auto-update and build Action, signing key with backup, crash logs, test checklist, `JM_CHANGES.md`
2. **Offline build:** switch off everything under Removed, make the local library the home screen, folders first, 32-bit float default, ReplayGain, EQ per output device
3. **Queues:** full-length queue, multiple saved queues, queue switcher, A-B repeat and lyric line loop, both sleep timer types, headset button controls, then the main tabs: Queues and Library (Playing was a tab until 1.1.1) (folders with file actions, and search)
4. **Playlists:** M3U import and export, folder to playlist, auto playlists, auto-mapping with match report, backup export, automatic backups and restore
5. **Lyrics:** sidecar `.lrc` support, bulk embed, word-by-word then line-timed lookup, lyrics editor that writes to the file, tag editor, library health check, duplicate finder
6. **Artwork:** permanent motion art store, cover fetching, Download for offline
7. **Android Auto cleanup:** local-only browse menu

## Open questions


- [ ] Lyrics stuck in Musicolet: try LRCLIB for the pending 400–500 songs, and redo what it can't find?
