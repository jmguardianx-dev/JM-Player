# JM Player

JM Player is a personal, offline-first fork of BitChord (upstream: https://github.com/kushagrasinghx/BitChord), owned by Joel Michael.

**`SCOPE.md` is the source of truth.** Read it in full before any work. Everything to keep, remove and add, the build phases, and the test checklist are there.

## Rules for every change

- Follow the build phases in `SCOPE.md` in order. Each phase ends with a working, signed APK built by GitHub Actions.
- Delete self-contained features and their libraries. Switch off (do not delete) YouTube code woven through shared files such as `PlaybackService`, `MainActivity` and the Automix `TrackAnalyzer`, so the build and Automix keep working and upstream merges stay easy.
- Put new JM Player code in its own package (`jmplayer`). Keep hooks into BitChord files small and mark them with `// JM:` comments.
- Log every change and every hook in `JM_CHANGES.md` (create it in Phase 1).
- Keep the UI exactly as BitChord ships it. New screens reuse BitChord's components.
- Never change audio decoding, bit-perfect output or Automix behaviour unless `SCOPE.md` says so.
- Any change that writes to a song file must use the safe write flow in `SCOPE.md` (temp copy, verify, swap, delete leftovers).

## Build and signing

- APKs are built by `.github/workflows/android.yml` on every push to `main`.
- Signing uses the repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`jmplayer`) and `KEY_PASSWORD`. Never commit a keystore or passwords.
- The owner has no PC build setup; rely on GitHub Actions for builds and check the run results.

## Phase 1 starting point (already done)

- Repo forked as `jmguardianx-dev/JM-Player`, `SCOPE.md` and this file added.
- Unneeded upstream workflows removed (backend deploy, web, desktop, TV, contributor bots, issue closer). `android.yml` and `check.yml` remain.
- Signing key created and stored as repo secrets; the owner holds the backup.

## Status

- Phase 1 done: new app ID (`com.jmplayer.app`), name and JM icon; phone-only signed build published as a GitHub release; weekly upstream-sync workflow; crash log capture with Export crash logs; manual Check for updates; `JM_CHANGES.md` and `TEST_CHECKLIST.md`.
- Phase 2 done: offline layout, removals, music folders, 32-bit float default, ReplayGain, EQ per output device.
- Phase 3 done: full-length queues, saved queues and switcher, A-B repeat and lyric line loop, sleep after N songs, headset button counts, and the main tabs (Playing, Queues with search, Folders with file actions, Library).
- Release 1.1.0 (the owner wants one release per batch, not one per fix; versions go 1.1.0, 1.1.1, ... from there, see `jmplayer.properties`): Playing tab drawn inline, swipe between tabs, Queues tab redesign, one song menu everywhere, music-note notification icon, full-resolution covers, search taps play next, Folders merged into Library (three tabs), Library refresh button, YouTube pages play the phone's copy of a song when there is one, On this phone section on artist pages. Phase 4 starts after 1.1.0 is out.
- Release 1.1.1: Playing tab dropped (tabs are Queues and Library; the app opens with the player sheet up), History button off, controls hidden during queue search, smoother queue switching, Library sort on every tab and its tab remembered, YouTube-only songs ask for their stream at tap time, new music-note icon.
- Release 1.1.2 = Phase 4 done: M3U import and export (choose playlists), folder to playlist, auto playlists, rule playlists, re-link moved songs, backup `.zip` with restore and weekly backup; plus Queues tab dark in light mode with its header in the bar's row, extra backdrop shade for light covers, Upgrade quality off, Library opens on Songs.
- Release 1.2.0 = Phase 5 done: Bluetooth codec in the output picker, sidecar `.lrc`, lyrics order and offline lyrics store, Embed and Fetched lyrics review, Embed .lrc files, lyrics editor, tag editor, library health check, duplicate finder (Settings > Local music, and the song menu for FLACs). Song-file writes now go into the file itself (MediaStore keeps its entry) via `JmTagWriter`.
- Release 1.2.1: one search button on the Library page, Import data (JSON) and Restore a backup ask which parts to bring back, genre auto playlists removed (old ones deleted), multi-select on Library and folder pages (Edit tags, Delete, Play next, Add to a queue, Add to playlist).
- Release 1.2.2: Phase 6 artwork (JmOnline, JmMotionArt, JmArtwork, JmHls), Settings regrouped into named cards, BitChord name removed from user-visible text, embed-write fix, crash logs copied to Download, genre playlists no longer auto-deleted. The 1.2.1 launch crash is gone in 1.2.2 (owner confirmed); the genre playlist delete was the suspect, never proven. 
- Release 1.2.3 = Phase 7 done: `JmAutoBrowse` gives Android Auto a local-only menu (Folders, Playlists, Albums, Artists, Saved queues) and search, and keeps the playing queue when the car starts a new one.
- Release 1.3.0 (`versionName=1.3`): sound quality check (`JmQuality`, Fakin' The Funk's method, our own code), Library health / Duplicates / Fetched lyrics / Embed .lrc redesigned with `JmLook` (Apple Music style), Compare lyrics side by side (`JmLyricsCompare`), embed fix (waiting tag writes flushed from `PlaybackService` via `JmTagWriter.onTrack`; LYRICS + UNSYNCEDLYRICS), Song info from the file (`JmSongInfo`), spectrogram on request, Performance page (`JmPerf`), scan and lyrics-store speedups, Replay story crash fix (logo vector), motion art tools in Library health (`JmMotionFinder`, `JmMotionAlbums`, `JmMotionScreens`; on demand only).
- Release 1.3.1: Find genres online (`JmGenreFetch`), Performance history by day/week/month (`JmPerfLog`), motion art tools search only (borrowed clips removed), ReplayGain scanner (`JmLoudness`, cached), Lyrics not needed mark (`JmNoLyrics`), motion art streams first time then saves.
- Release 1.3.2: Queues drop-down tap fix (`JmTabs.topBar`), tag editor cover real size and big fixed cover, Search tabs Library then YouTube (`JmSearchSource`), Find year and track number online (`JmGenreFetch.Field`).
- Release 1.3.3: motion art Look in other releases back as search only (names of releases kept in `jm_motion_elsewhere.json`, nothing downloaded, tagged or embedded), Refresh (rereads library and store, rechecks tagged releases), Elsewhere tab, motion-first release lists.
- Release 1.3.4: Library health scan kept on disk (`JmScanCache`) and .lrc lookup once per folder, cover size from the image when the tag says 0 x 0, Convert to video off, motion art timing on the Performance page (`JmMotionTiming`; owner to send a screenshot to find the slow step), ReplayGain stop writes track gain for what was measured, tag-write leftovers swept (`JmFlacTags.sweepLeftovers`).
- Release 1.3.5 (hotfix): ReplayGain scanner measures only; finished or stopped runs open a review page (`JmReplayGainReview`) and nothing is written until Save.
- Release 1.3.6: ReplayGain Stop and review (review built from kept measurements, `JmLoudness.proposals`; Review button while running; Review row after), Fetched lyrics filter tabs (All, Words, Lines, Untimed).
- Release 1.3.7: ReplayGain measuring fix (no codec flush before first read, float then plain retry, failure reasons), batch size asked per run, `JmLoudnessService` keeps runs going in the background with Pause, Pause and review, ReplayGain > Songs list (`JmReplayGainList`: tabs, per-song state, measure picked songs); motion art Not this album; glass queue search box; Library and Online settings merged.
- Release 1.4.0 (`versionName=1.4`): one network gate (`JmNet`, Network activity page, switched-off integrations refused), fetched lyrics kept only a tier above the song's own, Library search of the tab on show (`JmTabSearch`), artist photos from Apple Music or YouTube Music saved on the phone (`JmArtistPhotos`), joint credits split on the Artists tab (`JmArtistSplit`), app opens on Queues without raising the player, settings gear top corner, logo beat on a fresh start (`JmSplash`).
- Release 1.4.1: tab switch jitter fix (`JmTabs.register` sets `queuesOnTop`), hand-picked lyrics are what Embed writes (`JmLyricsStore.chosen`/`settled`), fetched lyrics pills on a second row, ReplayGain gain in the audio pipeline readout, motion art rechecked right after a tag write (`JmMotionFinder.afterTagWrite`), album page lists its songs, Cover under 1000 px row, MP3 tag editing (`JmId3Tags`, behind `JmFlacTags`), tag editor cover picker (`JmCoverPicker`; Apple, Deezer, MusicBrainz, YouTube Music), Instrumental switch on No lyrics, tag editor Lyrics box, one Albums row for motion art, ReplayGain one tap (measures then saves, no review) and one songs row.
- Release 1.4.2: smoother Queues/Library switch (`JmThemeFade`: page fade and theme colour fade), motion art own release never counted as elsewhere and its clip saved when found (`JmMotionArt.saveAlbum`; such albums listed under With), Artwork All tab in Library health.
- Release 1.4.3: tabs slide like a pager (`JmTabSlide`; `JmThemeFade` removed), Download for offline in the background (`JmArtworkService`, wake and Wi-Fi locks, waits for Wi-Fi), album-wide cover from the tag editor (`JmAlbumCover`), Genre check against Apple Music with Deezer/MusicBrainz only when absent (`JmGenreCheck`, `JmGenreCheckPage`), multi-value genre tags (`JmFlacTags.MULTI`), tag editor Disc number, Composer, Label, ISRC. Owner's phone: Galaxy S24 Ultra (720p motion art was tried and dropped).
- Release 1.4.4: Genre check became the Tag fetcher (`JmGenreCheck` v2: per-song Apple details via `JmGenreFetch.details`, fills empty DATE/TRACKNUMBER/DISCNUMBER/COMPOSER/LABEL/ISRC, per-album fill switch), tag editor Fill from Apple Music.
- Release 1.4.5: no repeats in the queue (`JmQueueDedupe`), rule playlists with genre/artist pickers and a BPM rule (folder and year dropped), playlists listed above the making tools, Export library for AI (`JmLibraryExport`). Lyrics: word-by-word lyrics in the file already stop every automatic online lookup (checked, no change).
- Release 1.4.6: Library health motion art tools ask Tidal when Apple Music has no clip on the album's own release (`JmMotionFinder.saveTidal`). The player already used Apple, then Tidal, then the community source.
- Release 1.4.7: symbol album names ("+", "÷", "×", "=", "-") kept apart by `normalizeForMatch` (JM hook in shared `CanvasArtwork.kt`).
- Release 2.0.0 (`versionName=2.0`): motion art Tidal fallback and picker (`JmTidalSearch`, `JmMotionArt.useClip`), Remove from a playlist, Arrange playlists, Musicolet shuffle (`JmShuffle`), Automix button and gentler mixing (30 s window), Spectrogram page, artist About via Download extras (`JmArtistInfo`), Version history and What's new (`JmChangelog`, CHANGELOG.md bundled as an asset), background update download (`JmUpdateService`), 4×4 widget (`MediaWidgetLarge`), Library health on Settings' parts (`JmLook`), Queues pulse fix, vector splash logo, selected BitChord 1.11.1 fixes (lyrics, lyric strip, LDAC hint). CHANGELOG sections must be named after the full version (`## 2.0.0 (...)`) for the release notes and What's new.
- Release 2.0.1: Tidal motion art on the official API (`JmTidalApi`, openapi.tidal.com v2, client-credentials token from the owner's own app keys entered in Settings > Online and artwork > Tidal keys, `JmTidalKeys`; never committed, left out of backups) since Tidal refuses the old embed token; spectrogram decodes once (`JmQuality.gram` via `JmPcmReader.stream`) with progress.
- Release 2.0.2: queue end button on Now Playing (`JmQueueEnd` in sharedUi, `JmQueueCycle` from `PlaybackService` STATE_ENDED: next saved queue, round robin by oldest), motion art Songs mode tabs (Without, Own clip, Album's clip).
- Release 2.1.0 and 2.1.1 (pushed by another AI model; reviewed): third Now Playing button repeats this queue or stops (`JmQueueCycle` restarts the queue at STATE_ENDED, pref `repeat_queue`), tool pages drawn inline under the mini player and tabs (`JmPages`), queue drag drop line, instrumental lyrics gate, many speedups; 2.1.1 tool pages over Now Playing, faster cover search, Community motion art tab.
- Release 2.1.2: repeat button repeats the song only (ONE/OFF); a stored repeat all becomes the queue button's repeat (`JmQueueCycle.init`).
- Release 2.1.3: Close when idle (`JmIdleStop`: 30 min default, Off/15/30/60, background services call `busy`), motion art file misses expire after 30 s (`JmMotionArt.fileOf`; 2.1.0 kept them all run; suspected cause of clips not playing, owner to confirm), Save motion art on the phone switch (`JmMotionArt.saveClips`, decided once from saved clips; off streams via `remote`).
- Release 2.1.4: hand-picked motion art kept by song file (`JmMotionArt.Index.picks`), the file's tags tried when a queue's names find no clip (`readTags`), clips saved mid-song show at once (`JmClips` in sharedUi), Motion art page badges from the clip that plays (`JmMotionArt.playing`). Owner to confirm on Pretty Baby.
- Next: whatever the owner asks for; SCOPE.md has no phase after 7. Write each batch's CHANGELOG section under "## Next release" and rename it to the version when releasing (release notes are read from `## <version> `). See `JM_CHANGES.md` for every hook.

## Code notes

- `MainActivity.kt`'s `BitChordApp` composable is at the JVM 64 KB method size limit (64075 of 65535 bytes measured at 1.2.0; it was 65087 after Phase 4). Any hook inside it must be a single call into `jmplayer`, with no new state or lambdas there.
- Local builds here need `ANDROID_HOME=/opt/android-sdk` and `-x checkDevDebugAarMetadata`; CI is the build that counts.
