# JM Player changes

Every change JM Player makes to BitChord, and every hook into BitChord's files.
When a BitChord merge conflicts, keep everything listed here. Hooks in code are
marked with `// JM:` (or `<!-- JM: -->` in XML), so `grep -rn "JM:"` finds them all.

## 2.2.3 (29 December 2026)

- **Remove from queue on YouTube songs**: `MainActivity` swaps the menu's song for a copy once its album and artist links load, so `JmQueue.menuActions` no longer matched the Queues tab row. It now takes the row's own song (`held`).
- **Sharp YouTube covers**: new `sharedUi jmplayer/JmLiveCover.kt`. Saved and restored queues don't keep `isVideo`, so their songs are drawn square from a video still. `JmLiveCovers` (one call in `NowPlayingScreen`) finds the audio version's cover for the playing and next song through `YtMusicRepository.resolveAudio`, and decodes the next cover ahead. `JmLiveCover.of` is read in `RemoteArtwork.kt`, `JmQueuesScreen` and `PlaybackService` (Automix cover). `PlayerState.kt` stands the cover's own small copy in while the large one loads.
- `YouTubeThumbnailFallback` steps down one size at a time (`youTubeThumbnailStepDown` in shared `Models.kt`), retries a dropped connection once, and never writes large covers to disk (`READ_ONLY`); offline it uses the list's saved copy.

## 2.2.2 (28 December 2026)

- **Fades end with the sound**: `JmAutomix.fadeEnd` (last moment within 30 dB of the loudest, never more than 12 s before the last within 45 dB) is now `outgoing`'s `contentEndTime`, replacing the 45 dB end of 2.2.0; songs without a beat get it too. Plain crossfade: new `jmplayer/JmSoundEdges.kt` decodes the first 15 s and last 30 s of a local song once, in the last 90 s before it is needed (`CrossfadeController`: `soundEdges` parameter, `soundEnd`, `nextSoundStart` in `planAutoTransition`; Automix uses it while a song has no analysis). `init` in `BitChordApplication`.
- **Fade on skip**: `CrossfadeController.skip` with `Phase.SKIP_FADE` and `driveSkipFade`; numbers, switch and gains in new `jmplayer/JmSkipFade.kt`. The old song stays on its player; the session moves to the other one with the same queue and position (`onSkipHandoff`, `PlaybackService.moveSessionTo`, split out of `adoptPlayer`) and the skip runs there, so its own item change does the bookkeeping. `SessionPlayer`'s `seekTo(index)`, `seekToNext*`, `seekToPrevious*` and `replayFromHistory` go through it. Not when paused, bit-perfect, in a party, on a speaker, on videos, or while the sleep timer turns the volume down. Row: `JmSkipFadeRow` in `SettingsSheet.kt`.
- **Lock screen player closes when the music stops**: `LockScreenController` (`sounds`, `onPlayback`, `resting`, `onServiceGone`; 15 s grace with the screen on, 2 s off, at once when the screen turns off or on), hooks in `PlaybackService.kt` (`playbackListener.onEvents`, `screenStateReceiver`, `onDestroy`), `LockScreenActivity` (`close`, keep-awake only while playing), `LockScreenPlayer` (no clip while resting). `JmIdleStop` no longer counts `LockScreenActivity` as the app being used. Test: `LockScreenSoundsTest`.
- **ReplayGain from the first sample**: Media3 sizes the AudioTrack buffer for 8x speed when AudioTrack does the speed change (`enableFloatOutput`), 4 s instead of 0.5 s, and the DSP chain runs ahead of it; the tags were read only after the song had become current. New `JmAudioBuffer` (speed room 2x, about 1 s; hook on `DefaultAudioSink.Builder` in `PlaybackService.kt`), `JmReplayGain.readFirst` around the player's data source (reads the tags on the loader thread before the file opens; hook where `mediaSourceFactory` is built), and `activeLoudness().track` at the top of `onMediaItemTransition`. `forgetAll` now marks tags for rereading instead of dropping them; `gainMb` starts the reread. Tests: `JmAudioBufferTest`, `JmReplayGainTest`.
- **One pair of queue rows in the song menu**: `SongActionsMenu.kt` hides Play next and Add to queue when the JM moves are there; `JmQueue.menuActions` gives the moves to the playing queue's rows only.

## 2.2.1 (26 December 2026)

- **Backdrop shade fades** (`ArtworkMeshBackdrop.kt`): `JmBackdropShade.extra` was read from the newest mesh, so it jumped whole at each new clip frame (up to 29 of 255 levels in one screen frame on a clip going from yellow to black). `ArtworkMesh.shade` now travels with the mesh, is blended in the draw (`paint`) and in `blendedMesh`; `MESH_LIVE_FADE_MS` 280 (was 200). The full-cover blur eases its shade over its 320 ms crossfade. Test: `JmBackdropFadeTest`.

## 2.2.0 (25 December 2026)

Parts of BitChord 1.12 (TeamBitChord/BitChord, v1.12 = 115cde8e), taken by hand rather than merged. Its Automix rewrite (`MixPlanner`), smart buffering, Karaoke, Connect, tablet and landscape full-screen covers and Library changes were left out.

- **Lock screen player** (upstream 4651b7b4, b6d4a367, cff95bc9): `ui/lockscreen/*`, `LockScreenNowPlaying.kt` as upstream, except: lyrics from new `jmplayer/JmLockLyrics.kt` (file, kept lyrics, then online behind `JmOnline`), device likes by `localUri`, backdrop read every 200 ms (upstream 100). Hooks: `PlaybackService.kt` (`screenStateReceiver`), `AppSettings.kt` (`lockScreen*`), `SettingsSheet.kt` (`LOCK_SCREEN` page), `AndroidManifest.xml` (`SYSTEM_ALERT_WINDOW`, activity), `strings.xml` (no BitChord name), and a few `private` to `internal` in `PlayerChrome.kt`, `PlayerControls.kt`, `PlayerState.kt`, `NowPlayingScreen.kt`; `focusTop` in `PlayerLyrics.kt`.
- **Automix rules** (ideas from edca27c4 and 77e650da): new `shared/.../jmplayer/JmAutomix.kt` (`outgoing`, `incoming`, `lastPart`, `earliestMix`, `sameAlbum`) in front of the existing planner. Hooks: `TransitionPlanner.kt` (`clampToMixWindow` uses `earliestMix`), `CrossfadeController.kt` (`considerSmartTransition`: same album returns before planning, adjusted analyses; `loopPlanFor`: `lastPart`; `describeAutomix`), `AppSettings.automixSameAlbum`, a Settings sub-row. Tests: `JmAutomixTest`.
- **Live backdrop** (from 0451bbdb): `ArtworkMeshBackdrop.kt` as upstream with `MESH_LIVE_FADE_MS` 200; `NowPlayingScreen.kt` (`MESH_LIVE_REFRESH_MS` 200, `MESH_LIVE_CAPTURE_PX` 64, slow refresh for the legacy theme and Reduce animation); `CanvasArtworkPlayer.kt` (frames read while the clip runs, music paused or not).
- **Update download**: `JmUpdateDialog` (in `JmUpdateService.kt`) holds the window's open state (`MainActivity.kt`: `showUpdateDialog` reads it, the once-per-launch effect is gone, `consume(intent)` for the notification; `UpdateAvailableDialog.kt`: own `BackHandler`). `sweep` ran on every new screen and deleted the APK being written; it now skips a running download and offers a kept APK again. `AppUpdateChecker.kt`: `begin`, `ready`, `apkFile`, `.part` file renamed after the checks, `JmNet.Pass` on the download, Cancel cancels the call, one progress step per percent. The service holds wake and Wi-Fi locks, and always ends on Idle (a Cancel could leave it running and `JmIdleStop` busy for good). Test: `JmUpdateDownloadTest`.
- **Close when idle**: `JmIdleStop` counts on `elapsedRealtime` from the moment the app goes idle and sets an alarm (`JmIdleAlarm`, manifest receiver), since a frozen app's coroutine timer doesn't run; `finishAndRemoveTask`; last close time kept for the Settings row.
- **Upstream moved**: `AutomixModels.RELEASE_URL` and `upstream-sync.yml` point to TeamBitChord/BitChord; the sync fails with a plain message when it can open neither a pull request nor an issue.

## 2.1.1 (20 December 2026)

- **Fix tools opened from Now Playing (`JmPages.kt`, `MainActivity.kt`, `JmLook.kt`, `JmTools.kt`)**: added `JmPages.playerRaised` (set alongside `VolumeHud.suppressed = showNowPlaying` in `MainActivity.kt`) and `openDialogs` counter. When a `JmPage` or `JmToolScreen` opens while Now Playing is raised (or nested inside an already-open dialog), `JmPages.Host` renders it in a full-screen `Dialog` above Now Playing and uses nav-bar/IME-only bottom clearance (`bottomInset(inDialog = true)`). Pages opened from Library or Settings still render inline in `JmPages.Slot()` under the mini-player and bottom tabs.
- **Faster cover search (`JmCoverFetch.kt`, `JmCoverPicker.kt`)**: queries Apple Music (album & song requests in parallel) and YouTube Music first; skips Deezer and MusicBrainz / Cover Art Archive unless both return empty. Tightened Cover Art Archive `HEAD` timeout to 4 s.
- **Community support tab in Motion art picker (`CommunityCanvas.kt`, `JmMotionScreens.kt`, `JmMotionArt.kt`, `jm_strings.xml`)**: added `CommunityCanvas.findAll()` + `lastOk` reachability tracking, switched the motion art album/song source bar to `JmTabStrip` with `Apple Music`, `Tidal`, and `Community support`, added live preview + `Use this clip` cards, and recognized `vivimusicanvas` mirror URLs as `Source.COMMUNITY`.

## 2.1.0 (20 December 2026)

- **Instrumental & word-by-word lyrics auto-fetch gate**: `JmNoLyrics.kt` (`isInstrumentalUri`, `isInstrumentalText`), `MainViewModel.kt` (skip auto-fetch when instrumental; word-by-word already skipped; manual `jmRefreshLyrics()` still works), `PlaybackService.kt` (gate `loopMixLyrics` and `serviceLyricsJob` with `JmOnline.blocked()` and instrumental checks).
- **Third Now Playing button = repeat this queue / stop**: `JmQueueEnd.kt` (updated label & `jm_queue_repeat` icon), `JmQueueCycle.kt` (`repeat_queue` pref, default `false`; restarts current queue from first window index on end).
- **Persistent mini-player & bottom tabs on JM tool pages**: new `JmPages.kt` (`Host`, `Slot`, `bottomInset`, `dismissAll`), wired into `JmLook.kt` (`JmPage`), `JmTools.kt` (`JmToolScreen`), `JmTabs.kt` (`register` dismisses open inline pages on tab tap), and a single `JmPages.Slot()` line in `MainActivity.kt` below `BottomFadeScrim`, mini-player, and bottom tabs.
- **Queue drag-to-reorder fix**: `JmQueuesScreen.kt` (exact visible-row midpoint tracking with live white insertion line, removes `?: 1f` fallback), `PlayerQueue.kt` (allows swapping into `firstVisibleItemIndex` when it is the section's first "next in line" row and anchors scroll with `requestScrollToItem`).
- **`jmplayer/` optimizations**: `JmLoudness.kt` (item-based stamps, incremental `readyCount`, synchronized `load()`, batched writes/saves, batched `JmTagWriter.rescan`), `JmLoudnessMath.kt` (energy LUT, allocation-free `unpack()`, scalar `KFilter`), `JmQuality.kt` (`_results.update` race fix, `loading?.join()`, hoisted format set, buffer reuse, direct `FloatArray` spectrum, delete+rename fallback), `JmFlacTags.kt` (64 KB buffered reads, offset/length `imageSize`, header-only temp verify on `headOnly` edits, inline SHA-256 on audio shift), `JmSafeFile.kt` (inline SHA-256), `JmTagWriter.kt` (`rescanNow` parameter), `JmId3Tags.kt` (buffered reads, hoisted regex, header-only `pictureType`/`pictureSize`), `JmReplayGain.kt` (capped `MAX_ID3_TAG`, `SequenceInputStream`), `JmBackup.kt` (streaming zip write and staged temp extraction), `JmLoopDriver.kt` (250 ms idle poll when paused), `JmSleep.kt` (adaptive sleep), `JmPerf.kt` (`ioScope` instead of `GlobalScope`, lock-free `samplePss`, `repeatOnLifecycle(STARTED)`), `JmArtworkService.kt` & `JmLoudnessService.kt` (500 ms notification throttling), `JmMotionArt.kt` (negative `MISSING` cache), `JmHealthScreen.kt` (`JmCoverReview` IO decode + proper `inSampleSize`, remembered `open?.let` filter/tabs), `JmSpectrogramScreen.kt` (remembered `ImageBitmap`/marks/brush, `graphicsLayer` alpha), `JmMotionRemux.kt` (byte scan for `mvex`, 2 MB default buffer), `JmLibraryScan.kt` (hoisted `LOSSLESS_FORMATS`).
- **Core BitChord hooks (`// JM:`)**: `MainActivity.kt` (gate `hazeSource(hazeState)` on `!reduceDynamicBlur`, switch to `TopFadeOverlay`, gate `livePlayerBackdrop` & `playerMenuHaze`, mount `JmPages.Slot()`), `TopFadeBlur.kt` (`0.20f` scale + `TopFadeOverlay`), `FloatingTabBar.kt` (gate `LocalGlassExport` & `tabRow` on `glassPill && !pill.isFlat`), `CanvasArtworkPlayer.kt` (540/320 px still caps, reusable `layerPaint`, lean `DefaultLoadControl`), `NowPlayingScreen.kt` (`dockMoving` frame-0 fix, gate `recordBackdrop` on `lyricPicker.picking`, gate `playerHaze` on `!frostOff`), `ArtworkPalette.kt` (single-pass `Palette` quantization), `BeatTracker.kt` & `VocalTracker.kt` (`WeakHashMap` registry + `releaseAll()`), `BitChordApplication.kt` (skip disabled `ListenTogether`/`PartyPersonalQueueStash`/`LastFM`/`ScrobbleRetry`/`AndroidPresence`, async upgrade cache clear, `onTrimMemory`, shared `Http.transportClient`, `allowRgb565(true)`, dynamic `memoryCache`, `noBackupFilesDir` disk cache).
- **Build, repo & assets**: removed stray root `.whl` files, losslessly converted 135 mipmap PNGs to WebP (-2.8 MB, 51.6%), enabled `org.gradle.parallel` & `org.gradle.caching` in `gradle.properties`, added release `composeCompiler` flag stripping and fixed `verifyDevInstall` package ID in `app/build.gradle.kts`, removed stale rules in `app/proguard-rules.pro`, scoped `app/src/main/baseline-prof.txt` to hot paths.

## New files (JM Player's own)

| File | What it is |
| --- | --- |
| `SCOPE.md`, `CLAUDE.md` | Scope and working rules |
| `JM_CHANGES.md` | This log |
| `app/.../jmplayer/JmPlaylistRemove.kt` | Remove from a playlist row in song menus and its picker (2.0) |
| `app/.../jmplayer/JmPlaylistOrder.kt` | Arrange playlists page, up and down per playlist (2.0) |
| `app/.../jmplayer/JmShuffle.kt` | Musicolet shuffle: playing song first, whole queue shuffled (2.0) |
| `app/.../jmplayer/JmSpectrogramScreen.kt` | Spectrogram page from the song menu, axes and colour key (2.0) |
| `sharedUi/.../jmplayer/JmAutomixButton.kt` | Automix on/off disc beside the star and the three dots (2.0) |
| `app/.../jmplayer/JmArtistInfo.kt` | Artist About, subscribers and monthly audience from YouTube Music, fetched only by Download extras (2.0) |
| `app/.../jmplayer/JmChangelog.kt` | Parses the bundled CHANGELOG.md, cleans release notes, What's new after an update (2.0) |
| `app/.../jmplayer/JmChangelogScreen.kt` | Version history page (Settings > About) and What's new (2.0) |
| `app/.../jmplayer/JmUpdateService.kt` | Update download in the background with a notification; sweeps installed APKs (2.0) |
| `app/.../jmplayer/JmTidalSearch.kt` | Tidal tab of the motion art tools: album and track search with video covers (2.0); on `JmTidalApi` since 2.0.1 |
| `app/.../jmplayer/JmTidalApi.kt` | Tidal's official API (openapi.tidal.com v2) with the owner's own app keys (client credentials): search, album with coverArt (VIDEO artwork = motion art); keys in `tidal_keys` prefs, excluded from backups |
| `app/.../jmplayer/JmTidalKeys.kt` | Settings > Online and artwork > Tidal keys row and dialog (checks the keys on Save) |
| `TEST_CHECKLIST.md` | Phone checks every build must pass |
| `jmplayer.properties` | Version base, app ID and update repo |
| `app/src/main/java/com/music/bitchord/jmplayer/JmCrashLog.kt` | Saves crashes and logged errors on the phone; builds the Export crash logs file |
| `app/src/main/java/com/music/bitchord/jmplayer/JmUpdateCheck.kt` | Manual Check for updates against this repo's releases |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSettingsRows.kt` | The two Settings rows above, built from BitChord's `SettingsRow` |
| `app/src/main/res/values/jm_strings.xml` | Strings for the above |
| `app/src/main/res/drawable/jm_ic_launcher_background.xml`, `drawable-*dpi/jm_ic_launcher_foreground.png`, `jm_ic_launcher_monochrome.png` | JM launcher icon: the owner's black music note on white (from 1.1.1; the original logo is `docs/images/logo.png`), and a white note for themed icons |
| `.github/workflows/upstream-sync.yml` | Weekly BitChord release merge |
| `app/src/main/java/com/music/bitchord/jmplayer/JmOffline.kt` | `JmOffline.ENABLED`: the one switch the Phase 2 offline hooks read |
| `app/src/main/java/com/music/bitchord/jmplayer/JmHome.kt` | The Music tab's root page (`local:all`) and the check for it |
| `app/src/main/java/com/music/bitchord/jmplayer/JmOfflineSettings.kt` | Settings categories hidden in the offline build |
| `app/src/main/java/com/music/bitchord/jmplayer/JmMusicFolders.kt`, `JmMusicFoldersRows.kt` | Music folders: the chosen folders (own preferences file), the path check the library scan uses, and the Settings rows. Tests in `app/src/test/.../jmplayer/JmMusicFoldersTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmReplayGain.kt` | ReplayGain: reads FLAC `REPLAYGAIN_*` tags (own small parser), Off/Track/Album mode, peak-limited gain for BitChord's loudness stage. Tests: `JmReplayGainTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmEqProfiles.kt` | EQ per output device: saves BitChord's EQ settings per output and loads them when the output changes (phone speaker is one profile; wired, Bluetooth, USB and others per device name; a new device starts with EQ off). Tests: `JmEqProfilesTest.kt` |
| `jm-sync-keep-ours.txt` | Paths where JM Player's side always wins in the upstream sync: deleted features stay deleted, stubs stay stubs |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueue.kt` | Builds the JM rows of BitChord's song menu (`JmMenuActions`) and holds the switcher's open state. Full-length queues: saves long queues off the main thread (latest edit wins), queue menu moves (play next, end of queue) through BitChord's own move command |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSavedQueues.kt` | Saved queues: up to 20, one per folder, album or playlist, each kept with its order and position in `files/jm_queues/` (written via a temp file and rename). Switching keeps the playing queue and restores the other where it left off; the player gets the new queue before the queue is marked as playing, so the Queues tab doesn't show the old list under the new title. Tests: `JmSavedQueuesTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueueSwitcherSheet.kt` | Queues sheet (player menu > Queues): the saved queues, the playing one first; tap to switch, bin to remove |
| `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/jmplayer/JmLoop.kt` | A-B repeat and lyric line loop: what is looped, in player time, and the rules for menu presses and line taps. In the shared UI module so the lyrics panel can reach it. Tests: `JmLoopTest.kt` |
| `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/jmplayer/JmLyricTap.kt` | Wraps BitChord's tap-to-seek on a synced line: tap the sung line to loop it, again to stop |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLoopDriver.kt` | Runs the loop in the playback service (works with the screen off): seeks back to A at B; another song ends the loop |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSleep.kt` | Sleep after N songs: counts finished songs and hands the last one to BitChord's "after this song". Fades the last 8 s out when crossfade and Automix are off (BitChord fades only through the crossfade). Tests: `JmSleepHeadsetTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSleepRows.kt` | Sleep timer menu's "After a number of songs" row and page (BitChord's header and step buttons) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmHeadset.kt` | Headset button press counts: 1 play/pause, 2 next, 3 previous, 4+ fast-forward (each press), hold to fast-forward; each count's action set in Settings. Only the play/pause button is counted |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueueMenuRows.kt` | Player menu's A-B repeat row (set A, set B, stop; shows the range or the looping lyric line). Queue menu rows (Move to play next, Move to end of queue) and the player menu's Save queue as playlist, in BitChord's `ActionRow` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmTabs.kt` | The two main tabs (Queues, Library; BitChord's Library page is `OLD_LIBRARY` and not a tab). From 1.1.1 there is no Playing tab: the player is BitChord's sheet over the mini player, and the app opens on Queues when there is a queue (until 1.4.0 with the player raised over it via `PlayerDeepLink.request`; no longer, it jumped up while the app opened). `PLAYING` is -5 and never selected, so `JmPlayingTab` is unreachable. Swipe between tabs; Search keeps its tab lit |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFullArt.kt` | Full-resolution covers: large requests (600px and up) for a device file get the picture embedded in the file, or a cover image in its folder, instead of Android's downscaled, re-compressed thumbnail; extracted once and kept in `cache/jm_full_art` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFolderScope.kt` | Artists and Albums inside one folder: ids carry the folder's path before the name, and `split` turns them back into BitChord's plain id plus a folder test |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLocalLinks.kt` | Which phone songs belong to an artist (`byArtist`): their own and joint credits ("A & B", "A feat. B") |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLocalMatch.kt` | YouTube songs swapped for the phone's copy when a queue is built (title key, shared artist, length within 4 s); `JmLocalLibrary` keeps the phone's song list: after the first read an old copy is answered at once and re-read in the background (older than two minutes), and Refresh drops it. When the tapped song stays a YouTube one, its stream is asked for (`StreamResolver.resolve`) while the queue is built |
| `app/src/main/java/com/music/bitchord/jmplayer/JmArtistOnPhone.kt` | "On this phone" at the foot of a YouTube artist page, with Play and Shuffle |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRescan.kt` | Library refresh: asks Android's media scanner to re-read files edited since their library row, new files in the music folders, and rows whose file is gone; clears Coil's memory cache so changed covers show |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRefreshButton.kt` | The refresh button (spinner while it runs, a short note when done) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSearchPlay.kt` | Tapping a search hit puts that song right after the one playing and plays it; the rest of the queue stays and carries on after it (search no longer replaces the queue) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueueTarget.kt` | Add to a queue: picks the playing queue or a saved one |
| `sharedUi/.../jmplayer/JmPlayerInset.kt` | Room the player leaves for the tab bar when drawn as the Playing tab |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueuesScreen.kt` | Queues tab: every queue (playing first), delete one or all but the playing one, queue settings (how many kept, history, swipe target); review a queue with search, drag to reorder, move and remove |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFolderView.kt` | The Library's sort orders Folders, Artists and Albums too (by name, or by newest song for the date sorts); the Library opens on Songs when the app starts and returns to the tab last shown while it runs (1.1.1 kept it across restarts; that saved value is cleared) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQueueEdits.kt` | Where the current song ends up after a move or removal in a saved queue |
| `sharedUi/.../jmplayer/JmQueueFind.kt` | Queue search (`JmQueueSearch`, also used by the Queues tab) and the player queue's search: a pick scrolls to the song and tints it, it does not play |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSafeFile.kt` | Safe file moves: verified copy to a temp file, swap into place, leftovers deleted; atomic rename; never overwrites |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFiles.kt` | File actions (rename, move, copy, delete, details) with All files access; queues, saved queues and playlists follow a moved file and drop a deleted one |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFileUi.kt` | File rows in the song menu (Delete only in the player's menu), their dialogs, the first-launch All files access prompt, and `JmHosts`, the one call BitChordApp makes for JM sheets and dialogs |
| `app/src/main/java/com/music/bitchord/jmplayer/JmM3u.kt` | Phase 4. M3U/M3U8 reading (`#EXTINF`, Windows paths, `file://`), writing (paths relative to the playlist's folder where they can be), and matching each entry to a phone song: path tail (last two folders and file name), then file name (folder breaks a tie), then title + artist + length; else unsure or missing. Tests: `JmM3uTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmPlaylistIo.kt` | Phase 4. Import: read a picked file (UTF-8, else Windows-1252), match, save as a phone playlist with the confirmed unsure picks. Export all: every playlist with songs as `<title>.m3u8` into a picked folder, replacing same-named files |
| `app/src/main/java/com/music/bitchord/jmplayer/JmPlaylistRows.kt` | Phase 4. Playlists tab rows Import playlist (M3U) and Export playlists (M3U), drawn like New playlist, and the import report (found, unsure with a tick box each, not found) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFolderPlaylist.kt` | Phase 4. "Make a playlist from this" on a Library folder's, artist's or album's long-press menu |
| `app/src/main/java/com/music/bitchord/jmplayer/JmPlayCounts.kt` | Phase 4. Lasting per-song play counts and last-played time (`files/jm_play_counts.json`), fed by BitChord's "counts as a play" |
| `app/src/main/java/com/music/bitchord/jmplayer/JmAutoPlaylists.kt` | Phase 4. Auto playlists Recently added (newest 100), Most played (top 100), Never played (Genre: X playlists were removed in 1.2.1; since 1.2.2 old ones are no longer auto-deleted, the owner deletes them by hand), rebuilt at start and on Refresh; one the listener deletes isn't made again. Tests: `JmAutoPlaylistsTest.kt` |
| `sharedUi/.../jmplayer/JmBackdropShade.kt` | Extra black over the player's and the Queues tab's artwork backdrop for light covers: brings the blurred backdrop's average brightness down to 0.40 (at most 62% black); covers already darker get none. Tests: `JmBackdropShadeTest.kt` |
| `sharedUi/.../jmplayer/JmBtCodec.kt` | Phase 5. The output picker's "Playing" line for a Bluetooth output adds the codec; tap opens the codec setting |
| `app/src/main/java/com/music/bitchord/jmplayer/JmBtCodecWatch.kt` | Phase 5. Builds that codec text from `AudioOutputStatus.current` (BitChord's Bluetooth tracker: codec, sample rate, bit depth, LDAC mode; LE Audio shows LC3) and opens Developer options (or says how to turn them on). Android 13+ lets only system apps read the codec on demand or change it, so the text comes from the codec-change broadcast. Tests: `JmBtCodecWatchTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFlacTags.kt` | Phase 5. FLAC tag and cover editor that keeps every other tag and block. Safe write: temp copy, verify (tags, audio length, SHA-256 of the audio), then the copy goes into the song's own file (not renamed over it, so MediaStore keeps the song's entry and every queue and playlist link), with a backup until a second check passes. New tags that fit the old tag area (padding filled to match) rewrite only that area. `info()` reads tags and cover size without loading images. Tests: `JmFlacTagsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmTagWriter.kt` | Phase 5. Every lyrics and tag write. An edit that would move the audio of the song playing waits (kept in `files/jm_pending_tags/`) and is written when the player moves on; MediaStore rescan afterwards |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLrc.kt` | Phase 5. Sidecar `.lrc` beside a song (any case), and the song's own lyrics order: timed lyrics in the file, then the sidecar, then untimed lyrics in the file |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLyricsStore.kt` | Phase 5. Lyrics fetched for songs on the phone, kept in `files/jm_lyrics/` (word-by-word for offline use; Embed and the review list). `JmLyricsOrder`: SCOPE's lookup order |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLyricsReview.kt` | After 1.2.3: the list shows covers and what each file holds, and opens Compare lyrics. Before: Phase 5. Embed one fetched lyrics (with preview and a replace warning), the Fetched lyrics review list (Embed, Discard, Embed all), and Embed .lrc files (preview counts, then embed) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLyricsEditor.kt` | Phase 5. Lyrics editor: words, then tap-to-time while the song plays; saves LRC into LYRICS and clears the word-timed field. Tests: `JmLibraryToolsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmTagEditor.kt` | Phase 5. Tag editor for one song or many (only typed fields change), cover from the phone or online, summary before a many-song save |
| `app/src/main/java/com/music/bitchord/jmplayer/JmCoverFetch.kt` | Phase 5. Covers from Apple's catalogue search (1200 px), only when asked |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLibraryScan.kt` | Phase 5. One read of every song file for the health check and duplicate finder; `JmDupes` (title + lead artist + length within 3 s, file-name hint, best copy) and `JmHealth` (checks and filters). Tests: `JmLibraryToolsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmHealthScreen.kt` | Redesigned after 1.2.3: score ring, checks grouped by Sound quality, Lyrics, Artwork, Tags; a check opens its songs with search and multi-select. Before: Phase 5. Library health check screen: check chips (any or all), narrow by folder, artist, album or genre, multi-select Edit tags, Fetch lyrics, Fetch covers (with a review) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmDuplicatesScreen.kt` | Redesigned after 1.2.3: space to free, a card per song, sound quality per copy, keep the best and delete the rest. Before: Phase 5. Duplicate finder: groups side by side, best copy marked, delete after confirmation via `JmFiles.delete` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSelect.kt` | 1.2.1. Multi-select actions in BitChord's folder selection bar: Edit tags, Delete (asks first), and under ⋯ Play next, Add to a queue (`JmQueueTarget.pickAll`), Add to playlist (tick playlists or name a new one) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmTools.kt` | Phase 5. Which tool screens are open (stacked), their shared full-screen frame, the host (in `JmHosts`) that also tells `JmTagWriter` which song plays, the song menu rows (FLAC only) and the Settings rows |
| `app/src/main/java/com/music/bitchord/jmplayer/JmBackup.kt` | Phase 4. One-tap backup `.zip`: README.txt, BitChord's own `bitchord.json`, `playlists/*.m3u8`, `playlists.json`, `queues/`, `lyrics/` (Phase 5: the lyrics store), `play_counts.json`, `jm_settings.json` (every `jm_*` preferences file, typed). Restore (and Import data for a BitChord `.json`) opens the file first and lists its parts with counts: listening history, playlists, saved queues, play counts, playlist pins and Library order, settings, kept lyrics. Only ticked parts are applied; playlists are re-mapped with `JmM3u.match` (sure matches only). Weekly backup: a WorkManager job writes `JMPlayer-backup.zip` into a chosen folder, replacing it |
| `app/src/main/java/com/music/bitchord/jmplayer/JmBackupRows.kt` | Phase 4. Settings rows Back up everything, Restore a backup (asks first) and Weekly backup (folder, Back up now, Change folder, Turn off) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRulePlaylists.kt` | Phase 4. Rule playlists: folder (path part, subfolders too), genre (any of a comma list), artist (part of the credit), year range; every filled rule must hold. Stored in `jm_rule_playlists`, rebuilt at start and on Refresh; deleting the playlist deletes the rule. Tests: `JmRulePlaylistsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRuleDialog.kt` | Phase 4. The Rule playlists dialog (list, edit, delete) and the rule editor |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRelink.kt` | Phase 4. Re-link songs moved outside the app: playlist songs whose file is gone are matched to the Library like an import (sure matches only) and every playlist and play count follows. Runs on Refresh and from the Playlists tab. Tests: `JmRulePlaylistsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmOnline.kt` | Phase 6. Use the internet (off on fresh installs, on for upgrades) and Wi-Fi only; `allowed()` / `blocked()` gate lyrics and artwork fetches |
| `app/src/main/java/com/music/bitchord/jmplayer/JmHls.kt` | Phase 6. Minimal HLS reader: picks an H.264 rendition up to 1080p and lists init map and segments so a clip is saved as one file. Tests: `JmHlsTest.kt` |
| `app/src/main/java/com/music/bitchord/jmplayer/JmMotionArt.kt` | Phase 6. Permanent motion art store in `JM Player/Cache/Motion art` (app folder without All files access), index `files/jm_motion_art.json`, one file per album, per-song files only when different, SHA-256 dedupe, 7-day re-check on play, daily background check (Wi-Fi + charging, WorkManager), replace only after full download. Apple, Tidal, community; no Spotify |
| `app/src/main/java/com/music/bitchord/jmplayer/JmAutoBrowse.kt` | Phase 7. Android Auto's local-only menu: Folders, Playlists, Albums, Artists (`LocalGroups` over `JmLocalLibrary.songs`, root `local:all` like the Library), Saved queues (all but the playing one, played under their own key). Local search; keeps the playing queue before the car replaces it |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQualityMath.kt` | Sound quality maths (no Android): FFT, averaged spectrum in 100 Hz bands, cut-off (deepest drop of 20 dB or more over half a kHz from 10 kHz up, with nothing coming back above), verdicts and the MP3 bitrate a cut-off points to |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQuality.kt` | Sound quality check: `JmPcmReader` decodes short stretches with its own `MediaCodec` (float output where the decoder offers it, so 24-bit padding can be told; never touches playback), 12 windows plus an end-of-file read per song, two songs at a time in the background; results in `files/jm_quality.json` keyed by size and date; spectrogram for the detail page |
| `app/src/main/java/com/music/bitchord/jmplayer/JmQualityDetail.kt` | One song's verdict, facts, averaged spectrum chart, and a spectrogram drawn only when Show spectrogram is tapped |
| `app/src/main/java/com/music/bitchord/jmplayer/JmMotionFinder.kt` | Every release a song is on in Apple Music (by ISRC, by artist and title, by album name; phone's storefront then US), which have `editorialVideo`, ranking, the release "Look in other releases" may use by itself (never live, remix or compilation), and that bulk run |
| `app/src/main/java/com/music/bitchord/jmplayer/JmMotionAlbums.kt` | The library grouped by the motion art store's album keys, with each album's state (has, from another release, picked, none, none anywhere, not checked), from the index only |
| `app/src/main/java/com/music/bitchord/jmplayer/JmMotionScreens.kt` | Library health's Motion art card, the album list, and the finder page (why, releases, preview, Use for this album, Go back to automatic) |
| `app/src/main/java/com/music/bitchord/jmplayer/JmSongInfo.kt` | Song info for a song on the phone: the file's own tags (as the tag editor shows them), format, bitrate, length, size, sound quality result, lyrics and cover in the file, folder. Drawn as BitChord's alert card |
| `app/src/main/java/com/music/bitchord/jmplayer/JmPerf.kt` | Settings > About > Performance: memory (PSS, peak, Java and native heap), processor time and battery drop for this run, split on screen and in the background. Read at app switches (activity callbacks) and every 2 s while the page is open; no timer or service |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLook.kt` | Shared look for the library tools: `JmPage` (large title that hands over to the bar, slide in/out), `JmCard` (BitChord's Settings card), headers, icon tiles, counting numbers, ring, artwork, pills, segmented control, search field |
| `app/src/main/java/com/music/bitchord/jmplayer/JmLyricsCompare.kt` | Lines in the file against fetched lines (by time, or line by line), word match %, and the Compare lyrics page (Keep current / Use fetched, or Add to file / Discard). Replaces the Embed one dialog |
| `app/src/main/java/com/music/bitchord/jmplayer/JmArtwork.kt` | Phase 6. Download for offline (motion art, folder `cover.jpg`, lyrics into the store; Wi-Fi only, skips what's saved), `JmOnlineRows`, `JmArtworkRows` |

## Hooks into BitChord files

| File | Change | Phase |
| --- | --- | --- |
| `app/.../data/OfflinePlaylists.kt` | `jmMove(id, by)` moves a playlist in the tab order, Liked kept first | 2.0 |
| `app/.../playback/QueueShuffle.kt` | `shuffle()` calls `JmShuffle.playingFirst` first, so songs before the playing one join the shuffle | 2.0 |
| `sharedUi/.../player/PlayerLyrics.kt` | `rememberPlayerControlsOnScroll(jmScrolledOnly)`: counts only scroll the list consumed (`onPostScroll`) | 2.0 |
| `sharedUi/.../player/PlayerQueue.kt` | Queue passes `jmScrolledOnly = true` (no jump when pulling at the end) | 2.0 |
| `sharedUi/.../player/PlayerControls.kt` | `PillSegment(jmMode)`: brighter fill, dimmer off icon and an on dot for shuffle and repeat; repeat one keeps its icon with a 1 | 2.0 |
| `sharedUi/.../player/NowPlayingScreen.kt` | `JmAutomixGlyph()` first in the star / three-dots pair | 2.0 |
| `app/.../playback/CrossfadeController.kt` | `planTransition(mixWindow = JmOffline.ENABLED)`: Automix mixes only in the last and first 30 s | 2.0 |
| `app/.../ui/icons/SfIcons.kt` | `LibraryHealth` icon (heart on a clipboard) for the Library health row | 2.0 |
| `app/.../ui/MainViewModel.kt` | `openLocalGroup` passes the page through `JmArtistInfo.decorate` | 2.0 |
| `app/.../ui/MainViewModel.kt` | Start-up `AppUpdateChecker.clearCache` replaced by `JmUpdateService.sweep` | 2.0 |
| `app/.../MainActivity.kt` | Update sheet's Download calls `JmUpdateService.start` | 2.0 |
| `app/.../ui/components/UpdateAvailableDialog.kt` | Wider card (90%, up to 460 dp), notes up to 380 dp, notes cleaned by `JmChangelog.clean` | 2.0 |
| `app/.../ui/screens/SettingsSheet.kt` | About: Version history row (`JmChangelogRow`) | 2.0 |
| `app/build.gradle.kts` | `jmChangelogAsset` copies CHANGELOG.md to generated assets (`jm/CHANGELOG.md`) | 2.0 |
| `app/src/main/AndroidManifest.xml` | `JmUpdateService` (dataSync) | 2.0 |
| `app/src/main/AndroidManifest.xml` | `MediaWidgetLarge` receiver (`xml/widget_media_large.xml`, 4×4, resizable both ways) | 2.0 |
| `app/.../playback/CrossfadeController.kt` | Ticker waits `PAUSED_MARKER_STEP_MS` instead of `IDLE_STEP_MS` while idle, paused and the mix view is shut | 2.0 |
| `app/.../widget/MediaWidget.kt` | `MediaWidgetLarge` provider (same widget as 4×2, at 4 cells high), added to `PROVIDERS` | 2.0 |
| `app/.../ui/screens/DetailScreen.kt` | `jmArtist`: a Library artist page shows the About section and counts like a YouTube artist page | 2.0 |
| `app/.../data/canvas/TidalCanvas.kt` | `search`/`searchAlbum` try the phone's country then US (Tidal isn't sold everywhere); `jmCountries`, `JM_TOKEN` exposed for `JmTidalSearch` | 2.0 |
| `app/.../data/canvas/TidalCanvas.kt` | `search`/`searchAlbum` call `JmTidalApi.motionForTrack`/`motionForAlbum` (the embed token is refused since December 2026); the old v1 lookups stay in the file unused | 2.0.1 |
| `app/build.gradle.kts` | `betaSuffix` forced to `""` (JM has no betas) | 1 |
| `app/build.gradle.kts` | Reads `jmplayer.properties`; `applicationId`, `versionCode`, `versionName` are JM Player's own (build number = GitHub Actions run number) | 1 |
| `app/build.gradle.kts` | `UPDATE_APK_PREFIX` = `JMPlayer-`; new BuildConfig fields `JM_UPDATE_REPO`, `JM_UPSTREAM_VERSION` | 1 |
| `app/build.gradle.kts` | Dev flavor: app ID `com.jmplayer.app.dev`, name "JM Player Dev" | 1 |
| `app/src/main/res/values*/strings.xml` (20 files) | `app_name` = "JM Player" | 1 |
| `app/src/main/res/mipmap-anydpi/ic_launcher.xml`, `ic_launcher_round.xml` | Point at the `jm_ic_launcher_*` drawables. BitChord's own icon files and the alternative icons in Settings are untouched | 1 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmCrashLog.install(this)` at the start of `onCreate`; `JmCrashLog.captureErrors()` after the log setup | 1 |
| `app/src/main/java/com/music/bitchord/data/AppUpdateChecker.kt` | New `offer(info)` so `JmUpdateCheck` can reuse the update dialog | 1 |
| `app/src/main/java/com/music/bitchord/ui/MainViewModel.kt` | Automatic update check on launch switched off (`AppUpdateChecker.check()` commented out) | 1 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Two rows at the end of Miscellaneous: Check for updates, Export crash logs | 1 |
| `.github/workflows/android.yml` | Rewritten: phone app only (`:app:assembleProdRelease -Pbitchord.bundleWear=false`), APKs named `JMPlayer-v<version>[_abi].apk`, published as a GitHub release; callable by the sync workflow | 1 |
| `.github/workflows/check.yml` | Phone app only; dropped Listen Together and addon server secrets | 1 |
| `README.md`, `SECURITY.md` | Rewritten for JM Player. `MAINTAINERS.md`, `CONTRIBUTING.md`, `ADDITIONAL.md`, `CODE_OF_CONDUCT.md`, `Banner.png`, `Logo.png`, `upi_support.jpg`, `.github/FUNDING.yml`, `.github/scripts/contributors_svg.py`, `docs/web-app-build-prompt.md` deleted. The sync keeps JM Player's side of all of these | 1 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Tabs are Music, Library, Search (`TAB_*` renumbered; `TAB_EXPLORE`/`TAB_RADIO` kept as never-selected values so their code still compiles). The Music tab opens the Local Music page (`local:all`) and keeps it as the tab's root: `jmMusicRoot` turns off back (back leaves the app) and the bar's back button there. A playing-from link to Explore goes to Music | 2 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | The audio permission is asked for on launch (after onboarding) | 2 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Local Music opens on its Folders tab | 2 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Search tab: source switcher removed (`sourceSwitcher = null`); selecting the tab sets the Library source and reloads it | 2 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | `LibraryScreen(offlineOnly = true)` | 2 |
| `app/src/main/java/com/music/bitchord/ui/MainViewModel.kt` | Search source defaults to `LIBRARY`; `loadHome()` returns at once (no YouTube home feed) | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt` | `LocalFolderTab.DEVICE` order: Folders, Songs, Artists, Albums, Playlists | 2 |
| `app/src/main/java/com/music/bitchord/playback/Autoplay.kt` | `autoplayEnabledFor` always returns `false` (AutoPlay is YouTube suggestions) | 2 |
| `app/src/test/java/com/music/bitchord/playback/PartyAutoplayTest.kt` | BitChord's two "AutoPlay follows the setting" tests replaced by one "AutoPlay is always off" | 2 |
| `app/src/main/java/com/music/bitchord/ui/components/SongActionsMenu.kt` | Start radio row hidden | 2 |
| `app/src/main/java/com/music/bitchord/data/settings/AppSettings.kt` | `onboardingComplete` starts `true` (skips the Listen Together name and YouTube sign-in pages) | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Hidden: account and Listen Together group, Audio quality group (streaming sources and qualities), Wear OS row, Downloads and Content preferences pages, Drive backup row, Listen Together button row, App icon row (BitChord-branded icons) | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/LibraryPhoneParts.kt` | Downloads folder link hidden | 2 |
| `sharedUi/.../ui/screens/LibraryScreen.kt` | New `offlineOnly` parameter: signed out, it shows no sign-in prompt and no account playlists shelf | 2 |
| `.github/workflows/android.yml`, `check.yml` | `gradle/actions/setup-gradle` replaced by `setup-java`'s `cache: 'gradle'`: the repo's Actions settings allow GitHub-made actions only | 2 |
| `tv/`, `wearos/`, `web/`, `backend/` | Deleted (Android TV app, Wear OS app, web app, Go backend). `settings.gradle.kts` no longer includes `:tv`/`:wearos`; `app/build.gradle.kts` no longer bundles the watch APK (`BundleWearApk`); `check.yml` dropped the Go job | 2 |
| Wear OS in the phone app | Deleted: `wear/WatchInstaller.kt`, `wear/WatchInstallTypes.kt`, `ui/screens/WearOsSettings.kt`, the `WearCommandService` manifest entry, and the libraries play-services-wearable, wear-remote-interactions, libadb-android, conscrypt-android, bcpkix. `wear/WearBridge.kt` is a no-op stub with BitChord's API (PlaybackService calls it). The Wear OS route/rows are gone from `MainActivity.kt` and `SettingsSheet.kt` | 2 |
| Google Drive backup | Deleted: `data/backup/` (Drive API, auth, Replay sync), `DriveBackupScreen.kt`, `DriveDevicesScreen.kt`, `DriveBackupAlerts.kt`, `SyncPlannerTest.kt`, play-services-auth. Hooks removed from `MainActivity.kt`, `SettingsSheet.kt`, `BitChordApplication.kt` (`DriveBackup.init`). Export/Import data (local) is untouched | 2 |
| Chromecast | Deleted: `playback/cast/CastOptionsProvider.kt`, the Cast manifest meta-data, play-services-cast-framework, mediarouter. `CastController.kt` and `CastPlayback.kt` are no-op stubs with BitChord's API (Cast is never supported) | 2 |
| SMB shares | Deleted: `data/smb/SmbClient.kt`, `SmbConnection.kt`, `SmbCoverFetcher.kt`, `SmbTest.kt`, smbj. `SmbRepository.kt` and `playback/SmbDataSource.kt` are stubs (never configured; the routing factory passes straight through). `SmbConfig.kt`: `SmbConnection.invalidate()` call removed. `data/remote/RemoteArtReader.kt`: `smb()` throws. `BitChordApplication.kt`: `SmbCoverFetcher` no longer added to Coil | 2 |
| `app/src/main/AndroidManifest.xml` | Removed the intent filters for YouTube Music and youtu.be links, Listen Together invite links (`https` and `bitchord://party`) and Share of text. Opening audio files is kept | 2 |
| `app/src/main/java/com/music/bitchord/data/LocalMediaRepository.kt` | `getLocalMusic` skips files outside JM's music folders (`JmMusicFolders.allows`) | 2 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmMusicFolders.init(this)` | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Local Music: Music folders rows added; BitChord's single Local music folder and Use all audio folders rows hidden | 2 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Local Music reloads when the music folders change | 2 |
| `app/src/main/java/com/music/bitchord/data/settings/AppSettings.kt` | Output precision defaults to 32-bit float (`OutputPcmMode.FLOAT_32`). BitChord's `AudioOutputPolicy` still keeps the phone speaker at 16-bit and uses float only where the route supports it | 2 |
| `app/src/main/java/com/music/bitchord/playback/PlaybackService.kt` | `loudnessGainMb` returns the ReplayGain figure first when there is one; `setupLoudness` prefetches the tags of the current and next track | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Playback: ReplayGain row (Off / Track / Album) under Loudness normalization | 2 |
| `app/src/main/java/com/music/bitchord/ui/screens/EqualizerScreen.kt` | The Equalizer switch's subtitle names the output being edited | 2 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmReplayGain.init(this)`; `JmEqProfiles.start(this)` right after `AppSettings.init` | 2 |
| `.github/workflows/*` | Upstream workflows for backend deploy, web, desktop, TV, contributor bots and issue closer deleted | 1 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Playing a list never uses BitChord's bounded 25-song window: the whole folder, album or playlist goes into the player. Queue menu gets Move to play next / Move to end of queue; player menu gets Save queue as playlist | 3 |
| `app/src/main/java/com/music/bitchord/playback/PlaybackService.kt` | Played songs are not trimmed from the queue after 25; a cold-start queue (headset play with nothing queued) holds the whole library; the move-to-queue command takes `jm.queueMove.next` to pick play next or end | 3 |
| `app/src/main/java/com/music/bitchord/playback/LastPlayed.kt` | The saved queue is the whole queue, not 25 behind and 50 ahead; long queues are encoded in the background | 3 |
| `app/src/main/java/com/music/bitchord/data/settings/AppSettings.kt` | Show queue history defaults to on, so the full queue shows the songs already played | 3 |
| `app/src/main/java/com/music/bitchord/ui/components/SongActionsMenu.kt` | `onMoveToNext`, `onMoveToEnd` and `onSaveQueue` parameters and their rows | 3 |
| `app/src/test/.../QueueHistoryTest.kt`, `playback/AutoResumeWindowTest.kt` | Persisted-window tests now expect the whole queue | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Before a new list plays, `JmSavedQueues.beforeNewQueue` keeps the playing queue; `JmQueueSwitcherHost` draws the Queues sheet; the song menu gets its JM rows from `JmQueue.menuActions`. **`BitChordApp` is at the JVM 64 KB method limit**: hooks inside it must stay one call each, with any logic in `jmplayer` | 3 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmSavedQueues.init(this)` | 3 |
| `sharedUi/.../ui/player/PlayerLyrics.kt` | `LyricPlayhead.jmOffsetMs` exposes the lyrics offset; `LyricsPanel` wraps `onSeekToLine` with `jmLyricTap` | 3 |
| `app/src/main/java/com/music/bitchord/playback/PlaybackService.kt` | `onCreate` attaches `JmLoopDriver` to the session's player; `onDestroy` detaches it | 3 |
| `app/src/main/java/com/music/bitchord/playback/SleepTimer.kt` | `start`, `startAfterTrack` and `cancel` end a JM song count | 3 |
| `app/src/main/java/com/music/bitchord/playback/PlaybackService.kt` | A song ending moves the song count on (after BitChord's own after-this-song check); `JmSleep` fade attached in `onCreate`; `MediaLibraryCallback.onMediaButtonEvent` hands play/pause presses to `JmHeadset` | 3 |
| `app/src/main/java/com/music/bitchord/ui/components/SongActionsMenu.kt` | Sleep timer picker: "After a number of songs" row, its page, its value on the menu row, and Turn off timer for a count; `SleepTimerHeader` and `StepButton` made `internal` for the JM page | 3 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Playback: Headset buttons rows (`JmHeadsetRows`) | 3 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmHeadset.init(this)` | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Tabs: the tab constants map to `JmTabs`, the bottom bar uses `JmTabs.bottomTabs`, a tap goes through `JmTabs.route`, the tab content gains `TAB_QUEUES`, the top bar gets a Search button on Library, `onCreate` calls `JmTabs.openPlayerOnLaunch`. `JmHosts` replaces the `JmQueueSwitcherHost` call | 3 |
| `app/src/main/java/com/music/bitchord/playback/PlayerDeepLink.kt` | `request()` opens the player sheet; from 1.1.1 `JmTabs.initialTab` uses it to open with the player raised | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Playing tab: `TAB_PLAYING` content is `JmPlayingTab`; the top bar and its fade are taken out on it (`JmTabs.gone`/`topBar`), the mini player too (`JmTabs.mini`); the tab handler goes through `JmTabs.register` for swipes; the content and top bar take `JmTabs.swipe`; the bars report their height; the bar title and lit tab come from `JmTabs.title` and `JmTabs.lit` (Search has no tab); the Queues tab gets `openSongMenu` | 3 |
| `sharedUi/.../ui/player/NowPlayingScreen.kt` | The controls column pads for `LocalJmPlayerBottomInset` | 3 |
| `app/src/main/res/drawable/ic_notification_logo.xml` | A music note instead of the BitChord mark (kept ours in upstream sync) | 3 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Miscellaneous: Saved queues row (`JmKeepQueuesRow`) | 3 |
| `sharedUi/.../ui/player/PlayerQueue.kt` | Queue header gets a search button; the search panel is drawn over the list; rows take the search pick tint | 3 |
| `app/src/main/java/com/music/bitchord/ui/components/SongActionsMenu.kt` | `JmFileRows` after Song info | 3 |
| `app/src/main/java/com/music/bitchord/data/OfflinePlaylists.kt` | `jmRelink` points playlist rows at a moved or renamed file | 3 |
| `app/src/main/AndroidManifest.xml` | `MANAGE_EXTERNAL_STORAGE` (All files access) for file actions | 3 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | Coil gets the `JmFullArt` interceptor | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Library tab: `TAB_HOME` is `JmTabs.LIBRARY` and `TAB_LIBRARY` is `JmTabs.OLD_LIBRARY`; the root page is titled Library; Replay's state, Search and History buttons follow `jmMusicRoot`; `DetailScreen` gets `jmTop` (Replay's cards) on the root page; `isDeviceFolder` also takes a folder page, so it gets folder tabs and the folder sort menu | 3 |
| `app/src/main/java/com/music/bitchord/ui/screens/DetailScreen.kt` | `jmTop` parameter: drawn in place of the cover, title and credit in `ReleaseHeader`; `jmBottom` drawn as the page's last item | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Top bar: `JmRefreshButton` on the Library and folder pages; `playFrom` passes its songs through `JmLocalMatch.preferLocal`; a YouTube artist page gets `jmBottom` (`JmArtistOnPhone`) | 3 |
| `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt` | Artists and Albums tabs go through `JmFolderScope` on a folder page | 3 |
| `app/src/main/java/com/music/bitchord/data/LocalGroups.kt` | `songsOf` and `groupOf` read folder-scoped ids through `JmFolderScope.split`; an artist page's songs come from `JmLocalLinks.byArtist` (joint credits too) | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Search's `onLibrarySongClick` calls `JmSearchPlay.play` instead of `playFrom` | 3 |
| `shared/.../data/model/Models.kt` | `PLAYER_ART_PX` 1200 → 1600, so the player decodes covers wider than any phone screen | 3 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | History button switched off (`!JmOffline.ENABLED`): it needs a YouTube sign-in. `playFrom` passes the tapped index to `JmLocalMatch.preferLocal`. The Library root's `LocalFolderState` opens on `JmFolderView.rootTab()` | 1.1.1 |
| `sharedUi/.../ui/player/NowPlayingScreen.kt` | The controls deck is hidden while the queue search is open (`JmQueueFind.open`), so the keyboard doesn't push them up | 1.1.1 |
| `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt` | `rememberLocalFolderGroups` orders its groups with `JmFolderView.sorted` (not Playlists) and reports the tab shown | 1.1.1 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmFolderView.init(this)` | 1.1.1 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | `BitChordTheme` and `BitChordApp` get `darkTheme || JmTabs.queuesOnTop`; `BitChordApp` calls `JmTabs.queuesShown(...)` before `SystemBarIcons`, so the Queues tab uses the dark colours in light mode | 4 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | The two top fades use `JmTabs.fadeGone(jmPlayingTab)` (was `gone`), so there is none on the Queues tab, whose header now sits in the bar's row beside the account button | 4 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Song menu's Upgrade quality row switched off (`!JmOffline.ENABLED`): it swaps a YouTube stream for one from the streaming sources JM Player removed, so it did nothing | 4 |
| `sharedUi/.../ui/player/AudioOutputSheet.kt` | The active row's "Playing" text is `JmBtCodecLine(...)` | 5 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmBtCodecWatch.start(this)` | 5 |
| `sharedUi/.../ui/player/ArtworkMeshBackdrop.kt` | Both backdrops (mesh and full-cover blur) draw `JmBackdropShade.extra(...)` after BitChord's own shade | 4 |
| `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt` | Playlists tab: `JmPlaylistRows` under New playlist | 4 |
| `app/src/main/java/com/music/bitchord/ui/components/BrowseActionsMenu.kt` | `jmMakePlaylist` parameter and its row after Shuffle | 4 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | The browse menu passes `jmMakePlaylist` for Library groupings (`JmFolderPlaylist`) | 4 |
| `app/src/main/java/com/music/bitchord/data/stats/ListeningStats.kt` | `record` passes a whole play to `JmPlayCounts.record` | 4 |
| `app/src/main/java/com/music/bitchord/data/OfflinePlaylists.kt` | `jmPut` (write a playlist under a fixed id) and `jmDrop` for auto playlists | 4 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmPlayCounts.init`, `JmBackup.init`, `JmRulePlaylists.init`, `JmAutoPlaylists.refresh`, `JmRulePlaylists.refresh` | 4 |
| `app/src/main/java/com/music/bitchord/jmplayer/JmRescan.kt` | Refresh also rebuilds the auto and rule playlists and re-links moved songs | 4 |
| `app/src/main/java/com/music/bitchord/data/OfflinePlaylists.kt` | `jmRelinkAll` points every playlist row of a moved file at its new place, in one write | 4 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Backup group: `JmBackupRows` under BitChord's Export and Import rows | 4 |
| `app/src/main/java/com/music/bitchord/data/lyrics/EmbeddedLyrics.kt` | `read()` falls back to `JmLrc.preferred` (sidecar `.lrc`, after timed lyrics in the file) | 5 |
| `app/src/main/java/com/music/bitchord/ui/MainViewModel.kt` | Lyrics lookup: kept word-by-word lyrics first, file's line-timed lyrics still ask online for word-by-word ones, `JmLyricsOrder.beats` picks, `JmLyricsStore.fetched` keeps what was found; `jmShowLyrics` shows lyrics the editor saved | 5 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmBtCodecWatch.start`, `JmLyricsStore.init`, `JmTagWriter.init` | 5 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Local music group: `JmLibraryToolsRows` (health check, duplicates, fetched lyrics, Embed .lrc files) | 5 |
| `app/src/main/java/com/music/bitchord/jmplayer/JmFileUi.kt` | `JmFileRows` adds `JmToolRows`; `JmHosts` adds `JmToolsHost` | 5 |
| `app/src/main/java/com/music/bitchord/MainActivity.kt` | Library page: no "search this list" button (`&& !jmMusicRoot`), the top bar's search covers it; every folder page is `selectable` | 1.2.1 |
| `app/src/main/java/com/music/bitchord/ui/screens/LocalFolder.kt` | Selection bar adds `JmSelectActions`; holding an album, artist or playlist keeps its menu instead of selecting it | 1.2.1 |
| `app/src/main/java/com/music/bitchord/data/stats/Backup.kt` | `readFrom` split into `jmParse` (read and check) and `jmApply` (listening and/or chosen settings keys; the rest keep this phone's values) | 1.2.1 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | BitChord's Import data row hidden; `JmBackupRows` has Import data (JSON) with a choice of parts | 1.2.1 |
| `app/src/main/java/com/music/bitchord/data/canvas/CanvasRepository.kt` | `canvasFor`, `cached`: phone songs go to `JmMotionArt`; other songs only when `JmOnline.allowed()`. `canvasForAlbum` goes to `JmMotionArt` | 6 |
| `app/src/main/java/com/music/bitchord/ui/player/CanvasArtworkPlayer.kt` | `newCanvasDecoder` wraps its source in `DefaultDataSource` so `file://` clips play | 6 |
| `app/src/main/java/com/music/bitchord/ui/MainViewModel.kt` | Online lyrics lookup skipped when `JmOnline.blocked()` (file and kept lyrics still show) | 6 |
| `app/src/main/java/com/music/bitchord/BitChordApplication.kt` | `JmArtwork.init` (online switch, motion art store; sets BitChord's canvas-over-cellular on, since fetching is what Wi-Fi only governs) | 6 |
| `app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt` | Settings regrouped: `SettingsCategory` is Sound, Playback, Now Playing, Appearance, Library, Online and artwork, Backup and data, About (Downloads and Content preferences stay, hidden). Each page is several `SearchableSettingsGroup`s with `subheader = true` (new parameter: the card's header shows on its page). Rows are BitChord's blocks moved unchanged; hidden in JM: song cache rows, Show cache folder, Spotify Canvas, Don't repeat songs, Smart version alignment. Footer: JM Player version, repo link, "Built on BitChord" | 1.2.2 |
| `app/src/main/res/values*/strings.xml`, `sharedUi/.../composeResources/values*/strings.xml` | "BitChord" replaced by "JM Player" in user-visible strings (not the Music/BitChord download folder, the official Listen Together server or tester text) | 1.2.2 |
| `ReplayStories.kt`, `ReplayYearStories.kt`, `ReplayPoster.kt`, `LyricsShareCard.kt`, `ReplayShareSheet.kt`, `LyricsShareVideo.kt`, `data/stats/Backup.kt` | Brand text and share folders say JM Player | 1.2.2 |
| `app/src/main/res/drawable/ic_logo.xml`, `sharedUi/.../drawable/ic_logo.xml` | The music note instead of the BitChord mark (share cards, Replay, onboarding) | 1.2.2 |
| `app/src/main/java/com/music/bitchord/playback/PlaybackService.kt` | Android Auto: `onGetChildren` asks `JmAutoBrowse.children` first (local-only menu, rows built by the new `jmAutoItems` helper); `onGetItem` answers `jm:` ids through `JmAutoBrowse.title`; `searchAll` and the search-query branch of `resolveMediaItems` use `JmAutoBrowse.search`; `onSetMediaItems` calls `JmAutoBrowse.beforePlay` so the playing queue is saved first; `onGetLibraryRoot` skips the YouTube home fetch. All fall back to BitChord's code when `JmOffline.ENABLED` is off | 7 |

### 1.3 hooks

| File | Hook |
|---|---|
| `playback/PlaybackService.kt` | Top of the player listener's `onMediaItemTransition`: `JmTagWriter.onTrack(this, mediaItem)`, so tag edits waiting for a song to stop playing are written from the service, with or without the app open. `onDestroy`: `JmTagWriter.onTrack(this, null)` |
| `ui/components/SongInfoDialog.kt` | First line of `SongInfoDialog`: a song on the phone goes to `JmSongInfoDialog` |
| `ui/screens/SettingsSheet.kt` | About card: `JmPerformanceRow()` row |
| `BitChordApplication.kt` | `JmPerf.start(this)` (registers activity callbacks only) |

Fix: both `ic_logo.xml` files had `pathData` without the `android:` prefix (since 1.2.2), so Android loaded a vector with no path and the Replay story crashed ("No path data available"). Test `JmDrawablesTest` checks every vector drawable in `app` and `sharedUi`.

Motion art tools: `data/canvas/AppleMusicCanvas.kt` gets four `internal` one-liners marked `// JM:` (`jmCatalog`, `jmGet`, `jmMotion`, `jmTall`) so `JmMotionFinder` can read the catalogue with the same token; `JmHealthScreen` shows `JmMotionSection`; `JmMotionArt.Clip` gains `release`, `pinned`, `picked`, `lookedOthers` (older index files still load), `use` / `markLooked` / `unpin`, and its automatic check skips pinned clips.

Other 1.3 changes inside `jmplayer`: `JmFlacTags.lyricsFields` writes LYRICS, UNSYNCEDLYRICS and the word field together; `PAD_BYTES` 16384; `JmFlacTags.Info.lyrics()` / `richestLyrics()` replace four copies of the same lookup; `JmLyricsStore` loads once on IO and updates memory on save instead of re-reading the folder; `JmLibraryScan.scan` reuses unchanged files' tags and reads four files at once; `JmToolsHost` uses `JmTagWriter.onTrack` instead of its own path lookup; `jmplayer.properties` versionName 1.3.

### 1.3.1

Find genres: new `JmGenreFetch` (Apple Music catalogue by ISRC, then artist and title, then the public iTunes search; keeps only the genre; album-mates share a genre) and `JmGenreReview` (review page and change-genre dialog), shown from `JmHealthScreen`'s No genre list. Writes go through `JmTagWriter.write` with only `GENRE` set. `JmMotionFinder.artistOk` is now `internal` so both share the artist gate. No hooks in BitChord files. Test `JmGenreFetchTest`.

Performance history: new `JmPerfLog` (by-day and by-hour log in `files/jm_perf_days.json`, 400 days, stretches split by hour and midnight) and `JmPerfHistory` (Day / Week / Month charts and calendar) on `JmPerformanceScreen`. `JmPerf.closeStretch` hands each stretch to the log on IO; new `JmPerf.checkpoint()` is called from `JmTagWriter.onTrack` (song changes and player close, through the existing PlaybackService hook) and every 30 s while the page is open. No new hooks in BitChord files. Test `JmPerfLogTest`.

Motion art tools search only: `JmMotionFinder.lookAll` / `best` / progress removed; `JmMotionArt.use`, `unpin` and `markLooked` removed, and the automatic check no longer skips pinned clips. `JmMotionArt.Clip` keeps `release`, `pinned`, `picked`, `lookedOthers` only so old index files load; `JmMotionArt.dropBorrowed` (run in `init`) deletes clips from other releases or picked by hand, with their files, and clears the old marks. `JmMotionAlbums.State` is now HAS / NONE / NOT_CHECKED. The `AppleMusicCanvas` hook is unchanged (the finder still reads the catalogue).

ReplayGain scanner: new `JmLoudnessMath` (BS.1770 / EBU R128 integrated loudness, 0.1 LU block histogram so album loudness comes from the songs' histograms) and `JmLoudness` (cache `files/jm_loudness.json`, album-by-album run, writes `REPLAYGAIN_*` through `JmTagWriter.write`), with `JmPcmReader.stream` decoding a whole file. The card is in `JmHealthScreen` (No ReplayGain moved there from Tags). `JmTagWriter.write` now calls `JmQuality.restamp` and `JmLoudness.restamp` after a successful write (only tags changed, so results stay), and `JmReplayGain.forgetAll` when ReplayGain tags were written. Test `JmLoudnessMathTest` (EBU reference tone).

Lyrics not needed: new `JmNoLyrics` (`files/jm_no_lyrics.json`, in the backup as `no_lyrics.json` with the Lyrics part); `JmHealth.Issue.LYRICS_NOT_NEEDED` replaces the lyrics issues for marked songs and doesn't count against the score; bar actions Not needed / Needs lyrics in `JmHealthScreen`.

Motion art speed: `JmMotionArt.canvasFor` with nothing saved looks up song and album at once, returns the online clip to stream and downloads in the background (was: waited for the whole download); lookups are remembered for 30 minutes so the download doesn't search again (`force` bypasses); `JmMotionArt.cached` adds the streaming clip to the paint-at-once path; resolved clip files are remembered per run.

| File | Hook |
|---|---|
| `data/canvas/CanvasRepository.kt` | `cached`: calls `JmMotionArt.cached` (was `local`) |
| `ui/player/CanvasArtworkPlayer.kt` | `mimeTypeOf`: `.ts` is `VIDEO_MP2T`, so saved Apple clips open without sniffing |

## Versioning and releases

- Version is `<versionName from jmplayer.properties>.<patch>`, for example `1.1.0`. The workflow sets the patch to one more than the highest `v<versionName>.N` release, or 0 for the first, so releases go 1.1.0, 1.1.1, ... Raising `versionName` starts a new series at .0. Releases up to v1.0.15 used the build number as the last part instead.
- `versionCode` is the run number of the Android Release APK workflow, so each release has a higher one and installs over the last.
- Every push to `main` builds a signed APK and publishes release `v<version>` with the universal APK and per-ABI APKs. The release description is the install line, the commit, and that version's section of `CHANGELOG.md` (the commit subject when there is none).
- A push that only changes `.md` files or `docs/` builds nothing and publishes no release.
- Signing uses the repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The build fails with a clear message if one is missing.

## Upstream sync

`upstream-sync.yml` runs Mondays 04:23 UTC (or by hand, optionally with a tag):

1. Finds BitChord's latest release. Stops if it is already merged, or if a sync branch for it is already waiting.
2. Merges it on branch `upstream-sync/<tag>`. JM Player's workflow files and repo pages (README and the others listed above) always win.
3. Conflict: commits the conflict markers to that branch and opens a pull request listing the files. `main` is untouched.
4. Clean: builds the branch with `android.yml` (no release). If it builds, merges into `main` and starts the release build. If not, opens a pull request. `main` is untouched.

Pull requests from Actions need **Settings > Actions > General > Allow GitHub Actions to create and approve pull requests**. Without it, the workflow opens an issue instead. If a BitChord release changes workflow files, the default token may be refused; add a `SYNC_TOKEN` secret as described at the top of the workflow.

## Known leftovers (later phases)

- Other BitChord text in the app (about 30 strings mention "BitChord") is unchanged; Phase 2 removes most of the features they belong to.
- The notification icon is still BitChord's. The alternative launcher icons are BitChord's too; their Settings row is hidden.
- Switched off rather than deleted, because their code runs through MainActivity, MainViewModel and PlaybackService: YouTube, WebDAV, Spotify (including Spotify Canvas, which Phase 6 replaces), JioSaavn, Discord, Listen Together, accounts and scrobbling. None can be reached: their settings, links and buttons are hidden, and the links that opened them are gone from the manifest.
- Voice search on the phone itself ("Play … on JM Player" through the Assistant, `MEDIA_PLAY_FROM_SEARCH` into MainActivity) still goes through BitChord's YouTube search. In the car it is local since Phase 7.

### 1.4.0

`jmplayer.properties` `versionName=1.4`.


Network gate: `Http.kt` (shared) gains `jmGate`, `jmLog`, `jmGateInterceptor` (first interceptor on `baseClient`, so `Http.client` and `Http.transportClient` and everything built from them) and `jmOffInterceptor(feature)` (`// JM:`). The gate interceptor is added to Coil's client (`BitChordApplication`), `QuickJsExecutor.syncHttpClient` and the JioSaavn Ktor engine; the off interceptor to Listen Together, Last.fm and Kizzy (Discord: `KizzyRPC` both clients, `DiscordWebSocket`, now `HttpClient(OkHttp)`). `SpotifyToken.harvestViaWebView` asks `JmNet.check` before its web page. New `JmNet` (installed in `BitChordApplication.onCreate` right after `JmCrashLog`): decides (always-off hosts, `JmNet.Pass` tag, else `JmOnline.enabled`), logs to `files/jm_network_log.json` (2,000, path without query), `featureOf` by host; `JmOnline.read` reads the switch without touching settings (for the early install). `JmUpdateCheck` tags its request with `Pass`; `JmCoverFetch` and `JmGenreFetch` (HttpURLConnection) call `JmNet.check` / `done`. `JmNetScreen` (Network activity, `JmTools.Tool.Network`, row in `JmOnlineRows`). Dead integrations kept as code (woven through `PlaybackService` and `MainActivity`), refused by the gate.

Library tab search: `MainActivity` shows the "search this list" button on the Library page again (`&& !jmMusicRoot` dropped; icon from `JmTabSearch.icon`, `// JM:`); `DetailScreen.DetailSearchField` takes `jmHint` (`JmTabSearch.hint(folderState?.tab)`, "Search artists" and so on). The filtering itself is BitChord's (`rememberLocalFolderGroups` and `matching`).

Lyrics store: `JmLyricsOrder.tier` (words 3, lines 2, untimed 1) for lines and for kept entries; `JmLyricsStore.fetched` keeps a result only when its tier beats the song's own (`EmbeddedLyrics.forUri`, file or sidecar) and any kept one, and deletes a kept one the song has caught up with; `prune()` runs when `JmLyricsReview` opens.

Artist photos: new `JmArtistPhotos` (`files/jm_artists/`, `index.json` key to file, source and check time; Apple `AppleArtistPhotos.photoFor` with the artist's song and album titles, else a YouTube Music artist search with an exact name match; 800 px; downloads through `Http.client`, so the network gate applies; misses retried after 30 days). `JmArtistPhotos.init` in `BitChordApplication` (`// JM:`); `LocalGroups.artist` sets `thumbnailUrl` from `JmArtistPhotos.photo` (`// JM:`); `LocalFolder.rememberLocalFolderGroups` wrapped in `JmArtistPhotosHook(tab, songs)` (fetches on the Artists tab, its version re-keys the groups) and `ArtistAvatar` draws `group.thumbnailUrl` only, not the first song's cover (`// JM:`). The artist page header gets the photo through `openLocalGroup`'s `thumbnailUrl`.

Artist split: new `JmArtistSplit` (strong separators always, soft ones only when a part is a known single name; `groups`, `known`, `names`, `credits`). `LocalGroups.artistsOf` groups through `JmArtistSplit.groups` (`// JM:`), so the Artists tab and Android Auto list each artist of a joint credit. `JmLocalLinks.byArtist` also matches the whole credit ignoring case and by `JmArtistSplit.credits`.

Lyrics from the file first: `MainViewModel` lyrics load reads `EmbeddedLyrics.forUri` before `JmLyricsStore.wordsFor` and uses the kept words only when the file has none word-by-word (`// JM:`). `EmbeddedLyrics.vorbisComment` takes LYRICS or UNSYNCEDLYRICS / SYNCEDLYRICS, the richer by tier (`JmLyricFields.better`, `// JM:`).

Delete several playlists: new `JmDeletePlaylists` (dialog via `JmTools.Tool.DeletePlaylists`; deletes through `OfflinePlaylists.delete`, and `JmRulePlaylists.delete` for rule ones). `BrowseActionsMenu` calls `JmDeletePlaylistsRow(target.browseId)` after its Delete row (`// JM:`), shown for the phone's playlists but Liked.

Clear image cache: `SettingsSheet` row body replaced by `JmClearImageCacheRow` (same row, plus a confirmation dialog; `// JM:`).

Library health covers: `JmHealthScreen` scores with `HEALTH_COVER_MIN` (500) only; `coverView` (500 or 1000) picks the small covers list's songs and resets on close, with a note under the size tabs.

Most played stuck: `JmPlayCounts.loaded` (completed once the saved counts are read) is awaited by `JmAutoPlaylists.rebuild` (at most 10 s); `JmPlayCounts.record` calls `JmAutoPlaylists.playsChanged` (rebuild 10 s after the last play).

Lyrics sources list: new `JmLyricsHooks` (sharedUi, `jmplayer`) and `JmLyricsSaved` (app). `LyricsProviderSheet.LyricsProviderRow` takes a label and an optional status (`// JM:`) so the sheet draws a Saved lyrics row (from `JmLyricsHooks.saved`) and a Search all again row (`JmLyricsHooks.onRefresh`). `MainViewModel`: `jmLocalUri` and `JmLyricsSaved.track` in `loadLyrics`, `JmLyricsSaved.attach` in `init`, new `jmRefreshLyrics` (all sources, syllable sync first, best tier of every result, kept only above the saved tier, else the saved lyrics). `JmLyricsStore.load` is internal.

Motion art speed: new `JmMotionRemux` (fragmented MP4 / MPEG-TS to plain MP4 with MediaExtractor and MediaMuxer, video only, no re-encode). `JmMotionArt.store` remuxes new downloads (hash kept from the download); `JmMotionArt.init` runs `remuxSaved` once over saved clips (failures remembered in `jm_motion_remux` prefs). `PlayerState.rememberCanvasArtwork` (sharedUi) lets `file:` clips through when mobile data holds canvases back (`// JM:`).

AutoPlay button hidden: new `JmAutoplay.SHOWN = false` (sharedUi); `PlayerControls` skips the infinity segment and its divider, `PlayerQueue` shows the Autoplay heading and section only when there are autoplay tracks (`// JM:`).

Lyrics source kinds: `JmLyricsHooks.tiers` (source to label), filled by `JmLyricsSaved.found` from `MainViewModel.providerFinished` and cleared with the provider results (`// JM:`); `LyricsProviderSheet.LyricsProviderRow` takes `detail` and appends it to Current or Found.

ReplayGain in stats for nerds: new `JmNerdHooks` and `JmNerdReplayGain` (sharedUi); `PlayerControls.NerdStatsLines` calls `JmNerdReplayGain` after the stats line (`// JM:`). `JmReplayGain.describe` fills the hook (set in `init`) and `prefetch` bumps `JmNerdHooks.version`. The source rows' kind strings are `jm_lyrics_found_*` (the `jm_lyrics_kind_*` names were taken).

Reject all: `JmLyricsReview` Reject all button and dialog (discards the shown entries). `JmLyricsStore.discard` writes `<sha1>.rejected` with the rejected tier; `fetched` keeps nothing at or below it.

Lyrics match: `JmLyricsCompare.match` (reference = file lyrics; longest common run of words; `Match.percent` = matched / (reference + extra / 2)), `similarity` uses it; the compare screen shows the word counts; `JmLyricsReview` shows a match pill per entry with file lyrics.

Timing check: `JmLyricsCompare.timing` pairs lines through the same word LCS (each of your lines votes for the fetched line sharing most words) and compares start times; `Timing` holds lines, inSync % (within `TOLERANCE_MS` 500), median offset and shifted % (within 500 of the median); verdict IN_SYNC / OFFSET / OUT_OF_SYNC. `timingLabel` and `seconds` are shared by the compare screen (a timing row under the word match) and `JmLyricsReview` (a pill per entry). Strings `jm_timing_*`.

Auto playlists: Most played dropped (`JmAutoPlaylists.MOST` kept only for the one-off delete). On first run of 1.4.0 (`v140` pref) it is removed with `OfflinePlaylists.jmDrop` and MOST/NEVER are taken out of the `made` set, so Never played is built again even if it was deleted before. String `jm_auto_most` removed.

Review pass: `JmLyricsSaved.own` reuses the last read of a song's own lyrics for 15 s (cleared by `JmTagWriter` writes and waiting-write saves); `MainViewModel`, `JmLyricsSaved.best` and `JmLyricsStore.ownTier` use it. `JmArtistPhotos.fetchMissing` groups through `JmArtistSplit.groups`. `JmLocalLinks.byArtist` matches only through `JmArtistSplit` (the loose `credits` split stays for `JmM3u`). `JmLyricsCompare.timing` cap 1M cells.

Start: `JmTabs.initialTab` no longer calls `PlayerDeepLink.request()`; the app opens on the Queues tab with the mini player.

Top bar: `FrostedTopBar.TopBarAccountButton` draws `SfIcons.Settings` (label "Settings") instead of the person icon when no account photo, with `JmOffline.ENABLED`. Hook marked `// JM:`.

Opening logo: `JmSplash` (new). `MainActivity.onCreate` calls `JmSplash.onCreate(savedInstanceState)` (shows only for the first window of a new process with no saved state); `setContent` ends with `JmSplash.Overlay()` over the app (logo drawn like the Android 12 launch screen: 160 dp circle, foreground at 240 dp; dip to 0.94 over 110 ms on cubic-bezier(0.77,0,0.175,1), spring back (damping 0.55, stiffness 380), then scale 1.1 and fade over 200 ms on cubic-bezier(0.23,1,0.32,1); fade only when the animator duration scale is 0; choreography from the owner's emil-design-eng skill, previewed with GSAP). Both hooks marked `// JM:`, outside `BitChordApp`.

### 1.3.7

Settings: `SettingsCategory.ONLINE` hidden (`JmOfflineSettings.hiddenCategories`); its two cards show on `LOCAL_MUSIC` (`// JM:` on both `shows(...)` lines in `SettingsSheet.kt`); `jm_cat_library` renamed. `strings.xml` `show_queue_history_subtitle` (English) says no limit (`<!-- JM: -->`). `JmQueuesScreen.QueueSearchField`: capsule, `Color.White` 12% fill, `liquidGlassRim`, `GLASS_EDGE_*` hairline; white text and icons. `JmMotionFinder.unlinked` (`files/jm_motion_unlinked.json`, album key to release name|kind): `unlink` / `relink`, `releaseKey`, `isUnlinked`; `remember` leaves unlinked releases out of `found`. `JmMotionScreens` finder page: Not this album in a release's preview, unlinked releases hidden from the list and the why lines, listed at the bottom with Link again. `JmPcmReader`: no flush before the first read or stream (a flush straight after start can drop the codec's setup data), `askFloat` switch, `stream` gives `failure` and ends on 8 s without output (counts as done if 98% of the song decoded). `JmLoudness.measure` returns the measurement or a reason, retrying once without float output; `run(context, items, batch)` stops after `batch` songs, counts failures (`problem`, `failedPaths` skipped for the session, first five to `JmCrashLog.recordError`), `toMeasureCount`, `lastBatch` (prefs `jm_loudness`). New `JmLoudnessService` (dataSync foreground service, declared in the manifest with a `JM:` comment) keeps the process up during a run, with progress and Pause. `JmReplayGainBatchDialog` asks the batch size; the health screen's start rows open it. `JmReplayGainList` (Library health > ReplayGain > Songs): `JmLoudness.rows` (State TAGGED / MEASURED / UNTAGGED / FAILED with gain or reason), `measuring` and `failures` flows, `run(..., only = paths)` for picked songs (clears their failure; already-tagged ones go in `redo` and into `proposals`, dropped on write).

### 1.3.6

`JmLoudness`: the review is built from the kept measurements (`proposals`), so it can open any time (`stopAndReview` for the Stop button: cancel, join, open; `openReview`, Review button while running, `readyCount` row after); `run` only measures and saves each pair as it finishes. `JmLyricsReview`: `JmFetchedKind` filter (word-synced, line-timed by `JmLrc.timed`, untimed) as a `JmSegmented` row; Embed all works on the shown list.

### 1.3.5

`JmLoudness.run` only measures; the gains go to `review` (`Proposal` per song: track gain/peak, album gain/peak when the album is whole or already has one), finished or stopped. `JmLoudness.write` saves the chosen ones through `JmTagWriter`. `JmReplayGainReview` (new) is the review page, shown by `JmHealthScreen`. `last` / `clearLast` removed.

### 1.3.4

`JmScanCache` (new): the health scan kept in `files/jm_library_scan.json` (path, size, date, FLAC tags, cover size, rate, bits); `JmLibraryScan.scan` uses it when nothing is in memory, and saves after each scan (`reread` saves 2 s later). `JmLibraryScan.Sidecars`: `.lrc` files listed once per folder per scan (`JmLrc.sidecarFor` listed the folder for every song without one). `JmFlacTags.info`: a picture block that says 0 × 0 gets its size from the image header (`imageSize`, PNG and JPEG); scan cache version 2. `JmLoudness`: on stop, the measured songs of the album in progress get track gain (`pending`, written in the `NonCancellable` block); `needsAlbumGain` brings them back into the next run for album gain only; `albumGainPending` drives Library health's "Finish album gain" row. `JmFlacTags.sweepLeftovers(dir)`: removes `.jm-*.tmp` and settles `.jm-*.bak` (song whole: backup deleted; else restored from it first) older than 10 minutes; run by `JmLibraryScan.Sidecars` once per folder per scan. `JmMotionTiming` (new) with the Performance page's Motion art start card.

| File | Hook |
|---|---|
| `MainActivity.kt` | `onToggleAudioVersion = null, // JM:` (Convert to video / audio off) |
| `ui/player/CanvasArtworkPlayer.kt` | `JmMotionTiming.opening(url)` before `setMediaItem`, `JmMotionTiming.firstFrame(url)` where `rendered = true` |

### 1.3.3

`JmMotionFinder`: search-only `lookAll` again (progress, stop), plus `refreshAll` (re-reads `JmMotionArt` index and `JmLibraryScan`, then `JmMotionArt.refresh(force)` on the tagged release of albums without a clip). Releases with motion art per album are kept as names only in `files/jm_motion_elsewhere.json` (`found`); never `JmMotionArt.use`, no tags or embeds. `JmMotionScreens`: Could have motion art row, Look in other releases, Refresh (row and list top bar), Elsewhere tab, elsewhere-first sort, release list split into with/without headings. No hooks in BitChord files.

### 1.3.2

`JmTabs.topBar` no longer puts the swipe handler on the top bar while the Queues tab is on top: the Queues header (`QueuePicker`) is drawn in the bar's row and the bar's `pointerInput` was taking its taps. `JmTagEditor`: cover size read from the image when the FLAC picture block says 0 × 0 (`sizeOf`); cover fixed at the top at 300 dp, fields in their own scrolling column.

Find year and track number: `JmGenreFetch.Field` (GENRE, YEAR saved as DATE, TRACK saved as TRACKNUMBER); `Found.genre` renamed `value`; catalogue and iTunes answers now read `releaseDate` and `trackNumber`; TRACK needs a match on the tagged album and isn't shared across album-mates. `JmGenreReview` takes the field (texts from `Field.texts()`, shows the matched Apple Music album for year and track). `JmHealthScreen` shows the find row and bar action on No genre, No year and No track number (FLACs only). No hooks in BitChord files.

Search source switch: new `JmSearchSource.switcher` (Library, then YouTube; no Addons). Hooks:

| File | Hook |
|---|---|
| `MainActivity.kt` | `sourceSwitcher = JmSearchSource.switcher(searchSource, onSearchSourceChange)` (was `null`) |
| `sharedUi/.../SearchScreen.kt` | switcher `visible = true` (was only while the field is empty) |

Search still opens on Library each time (the existing `onSearchSourceChange(SearchSource.LIBRARY)` hooks).

### 1.4.1 (next release)

Tab jitter: `JmTabs.register` wraps the tab handler and sets `queuesOnTop` with the tab (the `queuesShown` SideEffect set it a frame late, so the theme flipped after the page swap). No new hook.

Hand-picked lyrics: `JmLyricsStore.chosen` saves a source picked by hand (any tier) and marks the song settled (`<sha1>.chosen`); `settled()` stops `fetched()` replacing it. `JmFlacTags.lyricsFields` also clears SYNCEDLYRICS. `JmLyricsReview`: match and timing pills on a second row. Hooks:

| File | Hook |
|---|---|
| `ui/MainViewModel.kt` | `showLyricsResult`: a source picked by hand goes to `JmLyricsStore.chosen` |
| `ui/MainViewModel.kt` | embedded-lyrics early return also when `JmLyricsStore.settled` |

ReplayGain readout: `JmReplayGain.prefetch` takes `onRead`. Hooks:

| File | Hook |
|---|---|
| `playback/PlaybackService.kt` | `setupLoudness`: prefetch `onRead` re-publishes the readout for the current song |
| `playback/PlaybackService.kt` | `publishLoudnessFor`: publishes the ReplayGain tag gain (no LUFS) first |
| `ui/components/AudioPipelineDialog.kt` | loudness row shows the gain when normalisation is off; bit-exact verdict counts any non-zero gain |

Tests: `JmReplayGainTest.trackGainTagScalesTheAudio`, `boostIsHeldToThePeak`.

Motion art after a tag fix: `JmTagWriter.write` calls `JmMotionFinder.afterTagWrite(path)` on success; after 1.5 s (edits gathered) it runs `JmLibraryScan.reread` (which now takes title, artist and album from the file's tags via `withTags`, ahead of MediaStore) and `JmMotionArt.refresh(force = true)` for each edited album still without a clip, when online and motion art is on. `JmMotionFinderPage` lists the album's songs (by disc and track). No hooks in BitChord files.

Library health: `JmHealthScreen` adds a Cover under 1000 px row (count `under1000`) below Small cover; it opens the Small cover list at 1000 px. String `jm_health_cover_optional`.

MP3 tags: new `JmId3Tags` (ID3v2.3/2.4 read and write; frames shown as Vorbis-style fields: TIT2 TITLE, TPE1 ARTIST, TALB ALBUM, TPE2 ALBUMARTIST, TCON GENRE, TRCK TRACKNUMBER, TPOS DISCNUMBER, TDRC/TYER DATE, USLT LYRICS (UNSYNCEDLYRICS folds into it), COMM COMMENT, APIC cover, anything else TXXX named after the field, ReplayGain included). `JmFlacTags.info`, `read`, `write` and `fitsInPlace` hand MP3s to it; `write` and the MP3 write share `swap` (the safe write flow; MP3 checked by tag bytes and audio digest). New `JmFlacTags.canWrite(file)` and `taggable(path)` replace the FLAC-only checks in `JmTagWriter`, `JmTagEditor`, `JmLibraryScan.read`, `JmTools.JmToolRows` and `JmLyricsReview` (Embed .lrc). `JmReplayGain.readFlacTags` reads an MP3's ID3 tag (`tagsOf`). `JmScanCache` VERSION 3 so MP3s are read once. Strings say FLAC and MP3. Tests: `JmId3TagsTest`. No hooks in BitChord files.

Cover picker: `JmCoverFetch.candidates` (iTunes album and song search, one per artwork, artist matches first) and `download` (3000 px, else 1200); new `JmCoverPicker` (grid, editable search, full-size preview dialog). `JmTagEditor` Find online opens it instead of `JmCoverFetch.find` (still used by Library health's Fetch covers). No hooks in BitChord files.

Cover sources: `JmCoverFetch.candidates` now asks Apple Music (iTunes search), Deezer (`api.deezer.com/search/album`, covers from `e-cdns-images.dzcdn.net`), MusicBrainz (`musicbrainz.org/ws/2/release-group`, art from `coverartarchive.org`, groups without art dropped by a HEAD check) and YouTube Music (`YtMusicRepository.search(ALBUMS)`) in parallel; results interleaved, artist matches first; `Candidate.source` and `fallback`. Downloads up to 20 MB, else the source's smaller copy. Requests go through `JmNet` (logged as Covers; refused when Online is off). Library health's Fetch covers still uses Apple only (`find`).

Instrumental switch: `JmHealthScreen` No lyrics list also holds songs marked in `JmNoLyrics` that have no lyrics; each row has a Switch (`JmNoLyrics.mark`); order is unmarked first (marks as at opening), newest `modified` first. Strings: Lyrics not needed renamed Instrumental; `jm_health_instrumental`.

Tag editor lyrics: `JmTagEditor` loads LYRICS (else UNSYNCEDLYRICS, else the word field) for a single song into a multi-line field; when edited, `edit()` adds `JmFlacTags.lyricsFields(text, null)` (word field and SYNCEDLYRICS cleared). Strings `jm_tag_lyrics*`.

Motion art card: `JmMotionSection` has one Albums row (counts in its subtitle) plus the run progress; `JmMotionList` tabs show counts, Look in other releases is a bar button beside Refresh, and a status line under the tabs replaces the card's Look and Refresh rows. Strings `jm_motion_albums`, `jm_motion_albums_sub`.

ReplayGain one tap: `JmLoudness.run` saves its proposals at the end (`saveAll`, `Progress.saving`, `lastSaved`) instead of opening `JmReplayGainReview`; `stopAndReview` only stops (the run's end saves); new `saveMeasured` for measurements kept unsaved. `JmHealthScreen`: no batch-size dialog, one No ReplayGain row opening `JmReplayGainList`, Save measured row, Pause only. `JmReplayGainList`: Save measured button, Pause only. Strings `jm_rg_saving`, `jm_rg_save_measured`, `jm_rg_saved_last`; footer rewritten.

Grouped Library health sections: `JmHealthScreen` shows Artwork and Tags (`groupedSections`) as one row each; tapping opens `JmIssueList` with `tabs`/`tab`/`onTab` (`IssueTab`, `tabLabel`, `tabCount`); new `JmTabStrip` in `JmLook` (scrolling pills). The 500/1000 switch inside the cover list shows only when the list isn't grouped. Strings `jm_health_group_*`, `jm_health_under_px`.

Instrumental in the file: `JmNoLyrics.set` marks in the app and writes INSTRUMENTAL=1 and LANGUAGE=zxx through `JmTagWriter` (removes them when switched off; LANGUAGE only if zxx); `tagged`/`isMarked` read the file's mark, used by `JmHealth.issues` and the No lyrics list. `JmHealthScreen` switches and bar actions call `set`.

### 1.4.2

Tab fade: new `JmThemeFade`. `scheme()` animates every `ColorScheme` colour (340 ms); hook in `ui/theme/Theme.kt` `BitChordTheme` (`// JM:`). `tabSwap(instant)` is the tab-to-tab page transition in `BitChordApp`'s `AnimatedContent` (fade in 340 ms with a 0.985 scale settle, fade out 200 ms); Library to its Show all grid stays an outright swap. Hook replaces `EnterTransition.None togetherWith ExitTransition.None` in `MainActivity.kt` (`// JM:`).

Motion art own release: `JmMotionFinder.Elsewhere` gains `own` and `saveFailed`; `remember` leaves the tagged release out of `releases`; `others()` and `ownWaiting()` (also filter older notes that named the album itself) used by `JmMotionScreens`. `saveOwn` (exact-name tagged release only) calls new `JmMotionArt.saveAlbum` from `lookupFor`, `lookAll` and `refreshAll`. Album page Why line: saved, saving, or failed. Strings `jm_motion_state_own`, `jm_motion_why_tagged_saved`, `jm_motion_why_tagged_failed`. No hooks in BitChord files. `hasMotion()` puts own-release albums in the With tab and counts.

Artwork All tab: `JmHealthScreen` `IssueTab(SMALL_COVER, ALL_COVERS)` lists every song; label `jm_health_all_covers`, count is the library size.

### 1.4.3

Tab slide: `JmThemeFade` removed and its `Theme.kt` hook taken out (BitChord's line restored). New `JmTabSlide.transition(instant, from, to)`: Queues and Library slide horizontally (320 ms) in the tab's direction; Library and Show all still swap outright. Hook in `MainActivity.kt`'s tab `transitionSpec` (`// JM:`).

Download for offline in the background: new `JmArtworkService` (foreground, dataSync, partial wake lock and Wi-Fi lock while running, notification with Stop), declared in `AndroidManifest.xml` (`<!-- JM: -->`); started from `JmArtwork.start`. `JmArtwork.Progress.waiting`; `ok()` waits up to 3 minutes for Wi-Fi. Strings `jm_offline_notif_*`, `jm_offline_waiting`.

Album-wide cover: new `JmAlbumCover` (`pixels`, `siblings`: same ALBUM, same ALBUMARTIST else same folder, cover missing or smaller, writable). `JmTagEditor.save` writes a cover-only `Edit` to them after a single-song save with a new cover; a line under the cover shows the count first. Plurals `jm_tag_cover_album_too`, `jm_tag_cover_album_also`.

Genre check: new `JmGenreCheck` (albums by ALBUM + ALBUMARTIST/ARTIST; `JmGenreFetch.find` per album, `Found.primary` = best match's genres; Deezer album genres and MusicBrainz release-group tags only when Apple has none; results in `jm_genre_check.json`) and `JmGenreCheckPage` (Differ / Not on Apple Music / Match, chips, Keep mine, Use Apple Music's, bulk, Save). Entry row in `JmHealthScreen`'s Tags card. Multi-value tags: `JmFlacTags.MULTI` and `multi()`, `applied` writes each value as its own comment, `Info.all`; `JmId3Tags.build` keeps v2.4 lists, joins with "; " in v2.3. Tag editor: GENRE is `multi`, new fields DISCNUMBER, COMPOSER, LABEL, ISRC (`JmTagFields.read`/`write`). Tests: `JmGenreCheckTest`, multi in `JmFlacTagsTest` and `JmId3TagsTest`.

### 1.4.4

Tag fetcher: `JmGenreFetch.details(title, artist, album, isrc, withLabel)` returns `Details(fields, matched)` (Apple catalogue by ISRC or search; label from the album; iTunes fallback); `pickDetails`, `labelOf`, `pickItunesDetails`. `JmGenreCheck` v2 (`VERSION = 2`, older results re-checked): every song looked up, `Result.songs`, album genres the top 3 by vote, `FILL_KEYS` and `fills(album, r)` (only fields empty in the file). `JmGenreCheckPage`: per-album fill switch (`noFill`), fills line per field, Save writes GENRE and fills in one `Edit` per song. Strings renamed to Tag fetcher, `jm_tf_fills`. Tag editor: Fill from Apple Music button (`fill()`), one song fills empty form fields, several songs apply per-file fills on Save; strings `jm_tag_fill*`. No hooks in BitChord files.

### 1.4.5

No repeats in the queue: new `JmQueueDedupe` (`plan` takes out the other copies of the added songs, never the playing row, and shifts the insert point; `insert` adds them, skipping the playing song). Used by `jmPlayNext` (`JmSelect`), `JmQueueTarget.addToPlaying`, `JmSearchPlay.play` and `JmSavedQueues.append` (skips a song already in that saved queue). Hooks in `MainActivity.kt`'s Add to queue and Play next (`// JM:`, one call each, replacing `addMediaItem`). Test `JmQueueDedupeTest`.

Rule playlists: `Rule` gains `artists`, `bpmFrom`, `bpmTo` (folder, typed artist and years kept for old rules, no longer set). `Tags.bpm` from the BPM tag (`bpmOf`; `JmScanCache` when the file is unchanged, else `JmFlacTags.info`), read only when a rule uses BPM. `options()` lists the library's genres (multi-genre tags split) and artists (`JmArtistSplit.groups`). `JmRuleDialog`: `Pick` (ExposedDropdownMenuBox with chips) for Genre and Artist, BPM Any / Below / Between / Above. Tests in `JmRulePlaylistsTest`.

Playlists tab: `LocalFolder.kt`'s New playlist row and `JmPlaylistRows` now come after the playlist list (`// JM:` item `folder-new-playlist-end`); the top item shows only while there are no playlists.

Export library for AI: new `JmLibraryExport` (`text()` writes instructions, a header and one tab-separated row per song; tags from `JmScanCache` when unchanged, else `JmFlacTags.info`; file in `cache/shared`, shared through the existing FileProvider). Row in `JmPlaylistRows`; strings `jm_ai_export*`. Test `JmLibraryExportTest`. No hooks in BitChord files.

### 1.4.6

Motion art tools ask Tidal: `JmMotionFinder.saveTidal` (`TidalCanvas.searchAlbum`, saved with `JmMotionArt.saveAlbum`) when Apple Music has no clip on the album's own release, from `lookupFor` and `lookAll`; `Elsewhere.tidal`; `remember` takes `tidal`. `JmMotionScreens` why-line `jm_motion_why_tidal` / `jm_motion_why_other_source`; footer mentions Tidal.

### 1.4.7

Symbol album names: `normalizeForMatch` in `shared/.../canvas/CanvasArtwork.kt` (BitChord file, `// JM:`) keeps symbols and dashes when a name has no letter or digit outside brackets (`symbolName`, `SYMBOL_KEEP`), so "+", "÷", "×", "=", "-" stay distinct. Other names fold as before. Test `JmSymbolNamesTest`.

### 2.0

Motion art: Tidal lookups fall back to the US catalogue (`TidalCanvas`, `// JM:`), so Tidal works where it isn't sold. `JmTidalSearch` (albums or tracks, 25 hits, video cover per hit). `JmMotionArt.Clip.chosen` (a hand pick; `refresh` skips it), `useClip` (fresh download, replaces the album clip and blanks its songs' own clips, deletes unused files; or sets one song's clip), `Source`/`sourceOf`. `JmMotionScreens`: Albums / Songs mode (`songEntries`, keys `track:`), search by album, artist or song title across tabs, source pill, Apple Music / Tidal tabs on the album page (`tidalItems`), Use this clip on both (`UseButton`), Picked pill.

Playlists and queue: `JmMenuActions.removeFromPlaylist` (set when `JmPlaylistRemove.holding(song)` is not empty; auto, genre and rule playlists left out), row in `JmQueueMenuRows`, `JmPlaylistRemoveHost` in `JmHosts`. Arrange playlists row in `JmPlaylistRows` opens `JmPlaylistOrderPage` (`OfflinePlaylists.jmMove`). Shuffle and queue-end hooks as listed above.

Player: `JmAutomixHooks.toggle` set in `JmReplayGain.init` (calls `AppSettings.setSmartFadeEnabled`). Nerd stats ReplayGain strings in plain words (`jm_nerd_rg*`). Spectrogram: `JmQuality.gram` (with length), `spectrogramBitmap(columns, h)` and `GRAM_STOPS` now internal; `JmTools.Tool.Spectrogram`, row in `JmToolRows` for any file with a path.

Library health: row icon `SfIcons.LibraryHealth`. Tags page All tab (`IssueTab.all`, `allView`). `JmLrc.instrumentalOnly` (lyrics that only say Instrumental), `Item.instrumentalText` set in `JmLibraryScan.read`, counted by `JmNoLyrics.tagged`; `JmNoLyrics.convertPlaceholders` runs once (pref `placeholders_converted_v1`) from `JmHealthScreen` and writes the Instrumental switch's tags. Test `JmInstrumentalTextTest`. Fetched lyrics review: `JmLyricsCompareScreen(onNext)`; the review keeps the list order it was opened with and moves to the next waiting song after Keep or Embed.

Artist info: `JmArtistInfo` (`files/jm_artist_info.json`, refreshed after 7 days, `due`, `fetch`, `decorate`); stage at the end of `JmArtwork.run`; `JmArtistInfo.init` in `JmArtwork.init`. Download for offline renamed Download extras (strings only).

Updates: `JmChangelog` (parse, clean, compare, between, whatsNew; pref `jm_whats_new`/`seen`; a fresh install only records the version) with `JmChangelogTest`. `JmTools.Tool.Changelog(releases)`; `JmToolsHost` shows What's new once per new version. `JmUpdateService` runs `AppUpdateChecker.downloadApk` in an app scope, notification with Cancel, then Tap to install (opens the installer, or the unknown apps switch first). The release section must be named after the full version (`## 2.0.0 (...)`) for What's new and the release notes to find it.

Upstream (BitChord 1.11.1), taken selectively: shared lyrics files `BackgroundVocals`, `EnhancedLrc`, `LrcLib`, `LyricLine`, `Megalobiz`, `SyllableRuns` replaced with upstream's (JM never edited them) plus tests `BackgroundTagTest`, `LrcVoiceTagTest`, `LrcLibTest`; `LyricsRepository` left as is (its change is BitChord Connect). Cherry-picked: a9656c0a (shared OkHttp dispatcher survives Ktor close; JM gate kept beside it in `Http.kt`), f2c41e34, 4a9a16be, cc236509 (lyric strip marquee), 04cbf286, cb3a7a9b, d78559a9 (lyric slot collapse and easing), 2b96a602 (LDAC hint). Left out: the rest of 1.11 (YouTube, Spotify, Discord, TV, Wear, Karaoke and its Automix holds and onnxruntime update, Resonance scrobbling, Speed dial, queue redesign with its own Automix toggle), 3ea9b348 (proxy, deleted in JM), 6b898b22 (haptics, JM's service has none). Automix's mixing is unchanged upstream.

Library health look: `JmLook` rebuilt on Settings' parts (`JmPage` title = `SettingsPageTitle` style, `JmFooter` bodyMedium, `JmHeader` 26 dp top, `JmIconTile` a plain 22 dp glyph in onBackground, `JmSegmented` = `SegmentedControl`); `JmRowShell` laid out as `SettingsRow`; tile-row dividers at 52 dp; the health hero ring replaced by a row.

Smoothness and battery: `JmQueuesScreen.PulsingPlayButton` creates its infinite transition only while pulsing (it used to request a frame every refresh on the Queues tab). Reviewed for idle drain: the only wake locks are ExoPlayer's (`WAKE_MODE_LOCAL`, held only while playing) and the download services' (released in `onDestroy`); Handler/coroutine timers don't wake a sleeping phone.

Other: splash logo is `drawable/jm_logo_note.xml`, a vector traced from `docs/images/logo.png` (shaded fill), drawn 81 x 108 dp in `JmSplash`. `versionName=2.0` in `jmplayer.properties`. Indian-language examples replaced in KDoc (`JmFolderScope`, `JmMusicFolders`, `JmRulePlaylists`), CHANGELOG and TEST_CHECKLIST; SCOPE.md left as the owner wrote it.

## 2.0.1

Tidal: the embed token (`vNVdglQOjFJJGG2U`) answers 401 "Invalid token" on every v1 endpoint (checked 19 December 2026; search had already gone to "A user is required" in November). `JmTidalApi` uses openapi.tidal.com v2 with a client-credentials token from auth.tidal.com and the owner's keys: `searchResults?filter[query]=…&include=albums,albums.coverArt,albums.artists` (or `tracks,tracks.artists,tracks.albums,tracks.albums.coverArt,tracks.albums.artists`): one call, `data` is a list; an album whose artwork the answer left out is asked for alone (`albums/{id}?include=coverArt,artists`). The VIDEO artwork's largest file up to 1280 px is the clip. Checked live with the owner's keys on 19 December 2026 (SZA, SOS: 1280 px mp4 found and downloaded; also with countryCode=IN). `TidalCanvas.search`/`searchAlbum` hook into it; `JmTidalSearch.Result` has `fail`/`code`, shown on the Tidal tab. Keys row `JmTidalKeysRow` in `JmArtworkRows`; `JmOnline.init` calls `JmTidalApi.init`. `tidal_keys.xml` excluded in `backup_rules.xml` and `data_extraction_rules.xml` (and skipped by JmBackup, which copies `jm_*` only). Test `JmTidalApiTest`.

Spectrogram: `JmQuality.gram` decodes once with `JmPcmReader.stream` and keeps an FFT frame at each column's point (was 320 seeks, each a decoder flush), retries with plain 16-bit output, reports progress; `JmSpectrogramScreen` shows the percentage.

## 2.0.2

Queue end (Musicolet's next queue): `JmQueueEnd` in sharedUi `jvmSharedMain/jmplayer` (the choice and its glyph); `PlayerControls.PlayerActionRow` draws a third `PillSegment` after repeat (`// JM:`, inside the pill's two-to-three width budget). `JmQueueCycle` (app) keeps the choice in `jm_queue_end`, and `onEnded` runs from `PlaybackService`'s STATE_ENDED handler (`// JM: next queue`; `init` in `onCreate`): with repeat off it builds a `MediaController` to the service's own session and calls `JmSavedQueues.switchTo(next, …, play = true, leaveAt = 0 to 0L)`; next = the saved queue updated longest ago (`nextKey`, round robin). `switchTo` takes `leaveAt`. Test `JmQueueCycleTest`.

Motion art list Songs mode tabs (`JmMotionScreens.JmMotionList`): Without / Own clip / Album's clip (`SONG_WITHOUT`, `SONG_OWN`, `SONG_ALBUM`; own = a file in `index.songs` for the song key), counts on the tabs, search ignores the tab. Strings `jm_motion_tab_own`, `jm_motion_tab_album_clip`.

## 2.1.2

Repeat song only: BitChord's repeat cycle in `MainActivity` (`onCycleRepeat`) now toggles ONE and OFF (`// JM:`); `PlayerControls` lights the repeat button on ONE only, with on/off haptics. `JmQueueCycle.init` turns a stored REPEAT_MODE_ALL into the queue button's repeat (`repeat_queue` on, mode OFF) before the service applies settings.

## 2.1.3

Close when idle: `JmIdleStop` (new). `install` from `BitChordApplication.onCreate` (`// JM:`) keeps the setting (`jm_idle_stop`, minutes, default 30; 0 = off) and counts started activities. `attach` from `PlaybackService.onCreate` (`// JM:`, beside JmSleep) checks once a minute: idle = no activity started, no JM background service busy (`JmLoudnessService`, `JmArtworkService`, `JmUpdateService` call `JmIdleStop.busy` in onCreate/onDestroy), and the player not playing. After the limit it finishes the app's activities (their MediaController holds the service bound) and runs the swipe-away stop (`eachPlayer { stop() }`, `stopSelf()`); `onDestroy` saves the queue and position as before. `detach` in `onDestroy`. Settings row `JmIdleStopRow` (JmSettingsRows) next to Performance in `SettingsSheet` (`// JM:`). Test `JmIdleStopTest`.

Motion art miss (2.1.0 regression): `JmMotionArt.fileOf` kept MISSING for the whole process; now misses expire after 30 s (`missed`, `MISS_MS`) and `put` clears them.

Save motion art switch: `JmMotionArt.saveClips` (`jm_motion_save`/`on`), decided once in `initSaveClips` when the key is absent: on if the index names any file or a store folder holds one, else off. Off: `store(save = false)` keeps only the clip's url and `remote(song)` streams it (online allowed only); `refresh`/`refreshAlbum` default `save = force || saveClips.value`, so Library health tools (force) and `useClip`/`saveAlbum` still save. Download for offline skips clips when off. Row in `JmArtworkRows`; turning it on starts `JmArtwork.start` on Wi-Fi.

## 2.1.4

Motion art shown and labelled from one lookup: `JmMotionArt.playing(song, index)` (hand pick by file, own clip, album's clip) feeds the player, the Motion art page's cover, its badges and the Songs list. `Index.picks` maps a file path to "a:<album key>" or "s:<song key>" (written by `useClip`, dropped by `afterTagWrite` when the file moves to another album). `canvasFor` reads the file's tags (`readTags`, `byTags`) when nothing is saved under the queue's names. `keyOf` treats an unknown album as none, as saving does.

`JmClips` (sharedUi) signals store changes. Hook in `PlayerState.kt` `rememberCanvasArtwork` (`// JM:`): shows a clip saved or picked during its song; a streaming clip is only swapped for a pick.

`JmMotionFinder.lookupFor` passes a track entry's album tag. `SavedPill` marks the saved clip's release. `JmMotionAlbums.group` prefers a clip that has its file. Test: `JmClipsTest`.
