# JM Player test checklist

Check every build on the phone before accepting it. Copy the list into the
release notes or an issue and tick it off.

## Every build

- [ ] Installs over the previous JM Player build without uninstalling (same signing key)
- [ ] Installs alongside BitChord; both apps open
- [ ] FLAC plays, including a 24-bit file, with no gaps between songs
- [ ] Automix and crossfade work on local songs
- [ ] Queue: a 900-song queue scrolls and drags smoothly; saved queues resume
- [ ] Lyrics show and the Android Auto lyric line updates
- [ ] Android Auto browses folders and playlists
- [ ] Motion art shows offline from the cache folder
- [ ] A tag edit and a lyrics embed save correctly and leave no extra files
- [ ] Backup and restore round-trip

Items for features that do not exist yet (saved queues, tag edit, lyrics embed,
backup, motion art cache) are skipped until their phase lands.

## Phase 1 additions

- [ ] App name shows as "JM Player" on the home screen and in Settings > Apps
- [ ] Launcher icon is the JM logo (also as a themed icon on Android 13+)
- [ ] Settings > Miscellaneous > Check for updates: says "latest version" on the newest build, and offers the update (download, install) on an older one
- [ ] The app never checks for updates by itself on launch
- [ ] Settings > Miscellaneous > Export crash logs: with no crashes says so; otherwise opens the share sheet with one `.txt` file containing app version, device and the crash
- [ ] Release on GitHub has `JMPlayer-v<version>.apk` and per-ABI APKs

## Phase 2 additions

- [ ] Bottom bar shows Music, Library and Search only
- [ ] First launch: no welcome pages; the app asks for music access; the Music tab shows Local Music on its Folders tab
- [ ] Back on the Music tab's Local Music page leaves the app; no back button in its top bar
- [ ] Opening a folder or album from Music and pressing back returns to Local Music
- [ ] Search finds local songs only (no YouTube/Library/Addons switch)
- [ ] Library tab: Replay, Local Music link and on-device playlists; no sign-in prompt, no Downloads folder
- [ ] Song menu has no Start radio; the queue never grows with suggested songs at the end
- [ ] Settings has no Account, Listen Together, Audio quality (streaming), Downloads, Content preferences, Drive backup, Wear OS or App icon rows
- [ ] Playback, crossfade and Automix settings are all still there
- [ ] The APK is smaller than v1.0.9's (TV, Wear OS, Cast, Drive and SMB libraries removed)
- [ ] Output picker shows phone, Bluetooth and USB outputs only (no Cast devices, no watch)
- [ ] Tapping a YouTube link or sharing text does not offer JM Player; opening an audio file from a file manager does
- [ ] Settings > Local Music > Music folders: with none added, every song shows; add a folder and only its songs (and subfolders') show in Music, Search and Library; WhatsApp audio and recordings disappear
- [ ] Removing the last folder brings every song back; the folder list survives an app restart
- [ ] Settings > Playback > Output precision shows 32-bit float; with a USB DAC or wired headphones the audio pipeline shows Float32 for a 24-bit FLAC; the phone speaker still shows 16-bit
- [ ] ReplayGain (Track): a loud and a quiet tagged song play at a similar volume; Album keeps an album's quiet intro quieter; Off plays them as they are
- [ ] Equalizer: set an EQ on the speaker, plug in headphones: the page says "For <headphones>" with EQ off; set one; unplug: the speaker's EQ is back; plug in again: the headphones' EQ is back
- [ ] Automix and crossfade still sound right with ReplayGain and per-device EQ on

## Phase 3 additions

- [ ] Play a folder of 900 songs from the middle: the queue holds all of them, played songs above and the rest below
- [ ] A 900-song queue scrolls and drags smoothly; dragging a row by its handle reorders it
- [ ] Swipe a row to remove it; Undo brings it back
- [ ] Tap a song further down: it plays and nothing else leaves the queue
- [ ] Long-press a queue row: Move to play next and Move to end of queue do that
- [ ] Select several rows: remove them, or add them to a playlist, together
- [ ] Player menu > Save queue as playlist saves the whole queue to a device playlist
- [ ] Close the app from recents and reopen: the whole queue and the position come back
- [ ] Automix and crossfade still work through a long queue; repeat all loops the whole queue
- [ ] Play folder A, move to song 5 halfway through, then play folder B: player menu > Queues lists B (playing) and A
- [ ] Tap A in Queues: A comes back at song 5, at the same point in the song; B is kept the same way
- [ ] Reorder a queue, switch away and back: the order is kept
- [ ] Remove a saved queue with its bin; the playing queue has no bin
- [ ] After 20 queues, the oldest one drops off; saved queues survive an app restart
- [ ] Player menu > A-B repeat: set A, then set B a few seconds later: that part repeats, also with the screen off; Stop repeating ends it
- [ ] A-B repeat ends when another song starts
- [ ] Lyrics: tap the line being sung: it repeats; tap it again: it stops; tap another line: it jumps there as before
- [ ] A line loop still lines up with a lyrics offset set
- [ ] Sleep timer > After a number of songs > 3: the menu row counts down (3, 2 songs left, then After this song) and playback pauses after the third song
- [ ] Sleep timer by time (presets or Custom, set in hours and minutes) fades out and pauses
- [ ] With crossfade and Automix off, "after this song" and "after N songs" fade the last seconds out instead of stopping dead
- [ ] Headset (wired and Bluetooth): 1 press play/pause, 2 next, 3 previous, 4+ fast-forward; holding fast-forwards
- [ ] Settings > Playback > Headset buttons: change 2 presses to Rewind 10 s and check it; car play button follows the same counts
- [ ] Tabs read Queues and Library. A fresh open with something played before starts with the player up; swipe it down and Queues is under it. With nothing played before, it opens on Library
- [ ] The player looks the same opened at launch as opened from the mini player
- [ ] Swipe left or right on a tab's page, and on its top bar, to move between tabs; sideways rows and the player's artwork swipe still work
- [ ] Notification shows a music note, not the BitChord logo
- [ ] Queues tab opens on the playing queue, over the player's artwork background, with album art on each row
- [ ] Queues tab: the dropdown on the queue's name lists every queue; pick another and tap Play: it resumes where it was
- [ ] Queues tab: the pulsing play button scrolls to the playing song
- [ ] Queues tab: search a queue, tap a result: the list jumps to that song and highlights it, nothing starts playing
- [ ] Queues tab: drag a song by its handle, move to play next, move to end, remove; open the queue again: the changes are kept
- [ ] Settings > Miscellaneous: Saved queues (keep up to N), Show queue history and Play next on swipe all take effect
- [ ] Player queue: the search icon opens search; tapping a result scrolls the queue to it and tints it; Back closes search, not the player
- [ ] Search button at the top of Library opens search
- [ ] First launch asks for All files access once; Not now leaves playback working
- [ ] Library: song menu > Rename file, Move to folder, Copy to folder, Delete file, File details all work; the folder page updates
- [ ] Rename or move a song that's in a playlist and a saved queue: it still plays from both
- [ ] Moving the song that is playing is refused with a note; copying it works
- [ ] Player menu > Delete file: confirm; the file is gone, the next song plays, it's gone from queues and playlists
- [ ] Every song menu (Playing, player queue, Queues, Library, a folder, search) has Stop after this song (songs in the playing queue), Add to a playlist, Add to a queue, Share file and Delete file
- [ ] Stop after this song on a song further down the queue pauses when that song ends
- [ ] Add to a queue adds the song to the end of the chosen queue; Share file opens Android's share sheet
- [ ] No `.jm-*.tmp` files are left in music folders after moves and copies
- [ ] Library: Replay's cards at the top, then Play and Shuffle, then Folders / Songs / Artists / Albums / Playlists tabs; no big folder picture; the bar says Library, with search and refresh buttons and no history button
- [ ] Tap a song's artist in the player: YouTube's artist page opens as before; tapping a top song you have on the phone plays your file (the player shows it as a local file, full quality), and one you don't have plays from YouTube
- [ ] At the bottom of that artist page, On this phone lists your songs by the artist (joint credits too); Play queues them all, Shuffle plays them shuffled
- [ ] Edit a song's tags in another app, then tap Refresh at the top of Library or its folder: a spinner, then the new title and cover show without closing the app; a newly copied song appears and a deleted one goes
- [ ] Open a folder: it has Songs / Artists / Albums tabs; an artist or album there lists only that folder's songs
- [ ] Swipe left from Library does nothing (it is the last tab); swipe right goes to Queues
- [ ] Library sort set to Date added: Songs, Folders, Artists and Albums all follow it; switch tabs, close and reopen the app: the sort and the tab you were on are kept
- [ ] Playing a song from a saved queue in the Queues tab switches over in one step, with no flash of the old list
- [ ] Player queue search: with the keyboard up the play and pause controls are hidden, not pushed up; they come back when search closes
- [ ] A YouTube artist page song you don't have on the phone starts about as fast as in BitChord
- [ ] The launcher icon is the black music note on white; with themed icons on it is a single-colour note
- [ ] Search a song and tap it: it plays now, the queue keeps its other songs, and the next song after it is the one that was next before
- [ ] Player artwork of a song with a large embedded cover (for example 3000px) is sharp, not soft; list rows still scroll smoothly

## Phase 4 additions

- [ ] Close the app from recents and reopen: Library opens on Songs. Switch to Albums, go to Queues and back: still Albums
- [ ] Play a YouTube-only song and open the player's song menu: no Upgrade quality row
- [ ] Queues tab: the queue name and song count sit level with the account button, with no empty band above; the search box has the find-playing button (and Play this, on a saved queue) beside it; nothing is blurred at the top
- [ ] Play a song with a white or very light cover (Coldplay, A Rush of Blood to the Head): the title, artist, the FLAC line, lyrics and the Queues tab's songs are readable; a dark cover looks the same as before
- [ ] Light mode: the Queues tab's title, songs, queue menu, search box and status bar are all readable; Library and Settings stay light

- [ ] Library > Playlists > Import playlist (M3U): pick a Musicolet or PC `.m3u`/`.m3u8`; the report shows found, unsure (tick to keep) and not found; Save makes the playlist
- [ ] Export playlists (M3U) into a folder: every playlist is there as `.m3u8` and opens in another player
- [ ] Long-press a folder, artist or album in Library: Make a playlist from this makes one with its songs
- [ ] Recently added, Most played and Never played appear (no Genre playlists since 1.2.1); play a song to the end and Most played picks it up after Refresh
- [ ] Delete an auto playlist: it doesn't come back after Refresh or a restart
- [ ] Rule playlists > New rule playlist: Folder `Music/Phonk` holds every song in that folder and its subfolders
- [ ] A rule with genre Malayalam and To year 1999 holds only older Malayalam songs; add a matching song, Refresh, and it joins
- [ ] Edit a rule and save: the playlist changes; delete the rule: the playlist goes
- [ ] Move a song to another folder with a file manager, then Refresh (or Re-link moved songs): its playlists play it from the new place and its play count stays
- [ ] Settings > Back up everything: the `.zip` opens on a PC and holds playlists as `.m3u8` plus readable `.json` files
- [ ] Restore a backup on a fresh install: playlists, saved queues, play counts and JM settings come back after reopening the app
- [ ] Weekly backup: choose a folder; `JMPlayer-backup.zip` appears there; Back up now replaces it rather than adding a second file

## Phase 5 additions

- [ ] Connect Bluetooth headphones with the app open, play a song, open the output picker: the playing row reads "Playing · AAC · 44.1 kHz · 16-bit" (or whatever codec is in use)
- [ ] Change the codec in Developer options: the line follows
- [ ] Headphones connected before the app started: the line says the codec isn't shared yet; reconnecting fills it in
- [ ] Tap the codec line: Developer options open (or a message says how to turn them on)
- [ ] A FLAC with timed lyrics inside shows them; one with no lyrics but a `Song.lrc` beside it shows the `.lrc`
- [ ] With online lyrics on, a song with word-by-word lyrics online shows them over line-timed lyrics in the file; with the phone offline afterwards, the same song still shows word-by-word lyrics
- [ ] A song with no lyrics of its own gets line-timed lyrics from online, and its menu shows Embed fetched lyrics; nothing is written until Embed is tapped
- [ ] Embed fetched lyrics on a song that has lyrics: the dialog warns they'll be replaced; after Embed, another player shows the new lyrics
- [ ] Settings > Local music > Fetched lyrics lists the songs above; Discard removes one; Embed all asks first and reports what was saved
- [ ] Embed .lrc files: the counts match the folder; timed lyrics already in files are left alone unless the box is ticked
- [ ] Edit lyrics: paste words, Timing, play, tap each line, Save; the player shows the new timing at once and another app reads them from the file
- [ ] Edit lyrics on the song that is playing: playback carries on without a skip or glitch
- [ ] Edit tags of one song: change genre and year, Save; Refresh the Library and the song shows them; the song stays in its playlists and queues
- [ ] Edit tags, Choose image and Find online both show a new cover; Save puts it in the file
- [ ] Health check: switch on No lyrics and narrow by Folder "Malayalam": only Malayalam songs without lyrics show
- [ ] Health check: select several, Edit tags: the summary lists only the fields typed in; fields that differ between songs stay as they were
- [ ] Health check: Fetch covers shows the covers found with ticks; only ticked ones are saved
- [ ] Duplicate finder: two copies of a song show side by side with format, bit depth, size and folder; Delete asks first and removes only that file
- [ ] After any of the edits above, no `.jm-*.tmp` or `.jm-*.bak` file is left beside the song
- [ ] Back up everything includes `lyrics/`; restoring it brings the kept lyrics back

## Phase 6 and next release additions

- [ ] Fresh install: Settings > Online and artwork > Use the internet is off and no lyrics are fetched; after updating from 1.2.0 it's on
- [ ] Wi-Fi only on, mobile data only: nothing is fetched, saved lyrics and motion art still show
- [ ] Play a song from an album Apple Music has motion art for: the clip plays, and a file named after the album appears in `JM Player/Cache/Motion art`
- [ ] Airplane mode: the same song still shows its motion art (Motion art shows offline from the cache folder)
- [ ] Another song from the same album uses the same clip; no second file appears
- [ ] Download for offline on Wi-Fi: progress counts up, Stop stops it; turning Wi-Fi off stops it with a note; a second run skips what was saved
- [ ] An album folder with no cover anywhere gets a `cover.jpg` and its songs show it
- [ ] Back up everything, restore with "Kept lyrics and motion art list" ticked: saved clips still play
- [ ] Settings pages: Sound, Playback, Now Playing, Appearance, Library, Online and artwork, Backup and data, About; every group has at least two settings; searching Settings still finds rows
- [ ] Replay card says "JM Player listener"; no "BitChord" text left in Settings, Replay or share cards (the footer's "Built on BitChord" credit stays)
- [ ] Embed lyrics for the playing song: it's marked embedded only after the song changes and the words are in the file (check in another player)
- [ ] Old Genre: playlists are left alone at start and can be deleted by hand

## 1.3.0 additions (sound quality, redesigned tools, motion art tools)

- [ ] About shows 1.3.0
- [ ] Library health > Motion art: with and without counts; nothing is looked up until a row is tapped (no data use while the page just sits open)
- [ ] Open an album without motion art: Why says whether the tagged release was found and whether others have a clip; releases listed with covers and labels; tap one with Motion art: it expands and plays; Use for this album: the state turns to You picked and the player shows the clip for every song of the album
- [ ] Go back to automatic removes it
- [ ] Look in other releases: progress counts up, Stop works; albums it fixed show From another release; a live-only match isn't used
- [ ] Offline (online features off): the card says to turn them on, and the album page explains instead of spinning
- [ ] Replay: tap each card (minutes, song, artist, album): the story opens with the music note in its corner, no crash; Share a card: the picture has the note
- [ ] Embed lyrics into the song that's playing (Compare lyrics > Use fetched, or the lyrics editor): the toast says it goes in when the next song starts; press Home, skip to the next song from the notification, then check the file in a tag editor (Mp3tag or another app): LYRICS and UNSYNCEDLYRICS are there
- [ ] Same, but close the app from recents and stop playback from the notification: the lyrics are in the file
- [ ] Song menu > Song info on a FLAC: album, album artist, genre, year, track match the Tags screen; format line like FLAC · 24-bit · 96 kHz; Lyrics in file and Cover in file are right; on an MP3 the tags still show
- [ ] Settings > Local music > Embed .lrc files: ring and "Embedding N of M" while it runs, each row changes from Queued to Saved; at the end the summary stays and Done closes it
- [ ] A song's sound quality page: no spectrogram until Show spectrogram is tapped
- [ ] Settings > About > Performance: memory, processor and battery figures; they change while the page is open; play music in the background for 10 minutes and come back: the background figures have grown; the battery button opens Android's app page
- [ ] Library health: Rescan is quicker the second time

- [ ] Library health opens with the ring and song count animating up; sections Sound quality, Lyrics, Artwork, Tags, Duplicates; checks that find nothing say None in green
- [ ] Sound quality > Check sound quality: progress counts up, Stop works, leaving the page and coming back shows it still running
- [ ] A FLAC made from a 128 kbps MP3 is listed under Made from an MP3 or AAC with a 16 kHz pill; open it: verdict, spectrum with the dashed cut-off, spectrogram with a flat ceiling
- [ ] A real CD rip isn't flagged; a real 24-bit/96 kHz file isn't flagged; a 96 kHz file made from a CD rip is under Hi-res made from CD quality
- [ ] Run it again: only new or changed songs are checked
- [ ] A check's page: search narrows the list; Select, tick three, Edit tags / Fetch lyrics / Fetch covers work; Done hides the bar
- [ ] Cover smaller than: the 300/500/1000 px control changes the list
- [ ] Duplicates: count and space to free; best copy starred; a FLAC made from an MP3 isn't the best copy; delete one copy (asks, row folds away); Keep the best, delete N (one question for the group)
- [ ] Fetched lyrics: cover, kind and "File has ..." pills; tap opens Compare lyrics
- [ ] Compare lyrics on a song with lyrics in the file: both columns line up by time, different lines highlighted, match % and timing note; switch between Side by side, In the file and Fetched; Keep current removes it from the list and leaves the file alone; Use fetched writes it (check in another player)
- [ ] Compare lyrics on a song with nothing in the file: only the fetched lyrics, Add to file and Discard
- [ ] Song menu > Embed fetched lyrics opens Compare lyrics
- [ ] Every page slides in from the right and back out; the large title shrinks into the bar when scrolling

## Phase 7 additions (Android Auto)

- [ ] Android Auto (Unknown sources on): the menu shows Folders, Playlists, Albums, Artists and Saved queues, nothing from YouTube
- [ ] Folders, Albums and Artists list the same entries as the Library's tabs; a folder outside the chosen music folders is not there
- [ ] Open an album and pick the third song: it plays from there with the album as the queue
- [ ] Playlists: Liked and an auto playlist open; a song whose file was deleted isn't listed
- [ ] Saved queues: the playing queue isn't listed; pick a song in another one, then check the phone's Queues tab: the old playing queue is still there with its place, and no duplicate of the one picked
- [ ] Search in the car (typed and "play <song> on JM Player") finds phone songs only
- [ ] The lyric line still shows under the song title while it plays

## 1.2.1 additions

- [ ] Library page: one search button in the top bar; album and folder pages still have their own "search this list"
- [ ] Settings > Import data (JSON): pick a BitChord `.json`; the dialog lists listening history, playlist pins and Library order, and settings with counts; tick only listening history and Import: Replay shows the old listen time and top artists, settings and pins stay as they were
- [ ] Restore a backup: untick Playlists; playlists on the phone stay exactly as they were
- [ ] After updating, the old Genre: playlists are gone and don't come back after Refresh
- [ ] Library Songs tab: hold a song, tap two more; the bar says 3 selected; Select all selects the tab's songs
- [ ] Selection > Edit tags opens the editor for all of them; Delete asks first and deletes only those files
- [ ] Selection > ⋯ > Play next puts them after the playing song in order; Add to a queue and Add to playlist work for all of them
- [ ] Holding an album or artist still opens its menu; the ⋮ on a song row still opens the song menu

## 1.3.1 additions (find genres)

- [ ] Library health > No genre: Find genres online (N songs) runs with a progress bar; Stop ends it and still shows what was found
- [ ] Genres found: each song shows a genre and Exact recording / Same artist and title / From the same album
- [ ] Tap a genre: pick another or type one; Same for all N songs on this album changes the album's other songs too
- [ ] Untick one, Save: only the ticked songs get GENRE (check in the tag editor or another player); the rest of the tags are unchanged; saved songs leave the No genre list
- [ ] Not found songs open the tag editor
- [ ] Select three songs in No genre > Find genre looks up only those three
- [ ] Offline: Find genres says nothing was found and writes nothing

## 1.3.1 additions (performance history)

- [ ] Settings > About > Performance: History card shows Week by default with today's bar highlighted
- [ ] Use the app and play music for a while, reopen the page: today's bar grows; on screen (blue) and background (teal) both show
- [ ] Day: 24 hourly bars; Month: calendar shaded by use, today in bold; tapping a day opens its Day view
- [ ] Arrows move back and forward; forward is greyed on the current period; back is greyed before the first recorded day
- [ ] Battery switch shows battery points instead of time; totals below match the shown period
- [ ] Force-stop the app, reopen: earlier days are still there

## 1.3.1 additions (motion art search only)

- [ ] Library health > Motion art: only the With and Without rows; no Look in other releases
- [ ] An album's page lists releases with Motion art / Still cover and plays a preview; there is no Use for this album or Go back to automatic
- [ ] An album that had a clip from another release in 1.3.0 has none after updating (and the clip file is gone from the motion art folder)
- [ ] Opening an album's page doesn't change its state in the list

## 1.3.1 additions (ReplayGain scanner, lyrics not needed, motion art speed)

- [ ] Library health > ReplayGain: No ReplayGain count; Measure and tag N songs runs with progress and Stop
- [ ] After it finishes, the count drops to 0 (or only songs that failed); check a few files in the tag editor or another player: REPLAYGAIN_TRACK_GAIN / _PEAK and REPLAYGAIN_ALBUM_GAIN / _PEAK
- [ ] With ReplayGain on (Track), a loud and a quiet song now play at a similar volume
- [ ] Stop half way, run again: it carries on and doesn't measure the finished songs again
- [ ] Add one new FLAC to an album that was tagged, run again: only that song is measured; its album gain matches the album's other songs
- [ ] Sound quality results stay after tagging (the songs aren't checked again)
- [ ] No lyrics: select two songs, Not needed: they move to Lyrics not needed and the score goes up; Needs lyrics brings them back
- [ ] A song with motion art that was never played: the clip shows within a second or two of the player opening; the next time it plays from the phone (works in flight mode)

## 1.3.2 additions

- [ ] Queues tab: tap the queue name at the top; the drop-down opens. Swiping between tabs still works on the Library tab
- [ ] Tag editor on a song with a cover: size shows real pixels (not 0 × 0); the cover is big; the fields scroll under it; the cover stays the same size while typing
- [ ] Search opens on Library; type a song that isn't on the phone, tap YouTube: YouTube results show for the same text; a YouTube song plays
- [ ] Close and open search again: it is back on Library
- [ ] Library health > No year: Find years online; review shows years and the Apple Music album; save; the songs leave the list
- [ ] Library health > No track number: Find track numbers online; only songs whose album tag matches get a number; save; check the order in the album

## 1.3.3 additions

- [ ] Library health > Motion art: Look in other releases runs with a count and Stop; afterwards Could have motion art shows a number
- [ ] Open Could have motion art: Elsewhere tab, each album names the release with the clip; Without tab lists those albums first
- [ ] Open one: releases with motion art are at the top under their own heading; preview plays; nothing is saved (album stays Without, file tags unchanged)
- [ ] Change an album tag on the phone, then tap Refresh: the list shows the change; an album whose own release has a clip moves to With

## 1.3.4 additions

- [ ] Open Library health, close the app fully, open Library health again: it is ready in a second or two, not a full scan
- [ ] Edit a tag, then reopen Library health: the change shows
- [ ] Song menu (three dots) on the playing song: no Convert to video
- [ ] Play 5 songs with saved motion art, then Settings > Performance: Motion art start lists them with the time of each step
- [ ] Song info on the song whose cover showed 0 × 0: Cover shows the real size; Library health no longer lists it under small covers
- [ ] ReplayGain: start Tag, Stop after a minute: the songs measured so far have REPLAYGAIN_TRACK_GAIN in Song info; start again: it carries on (does not measure them again) and later albums get album gain; when only album gain is left, Finish album gain shows

## 1.3.5 additions

- [ ] ReplayGain: start, Stop after a few songs: the review page lists them with Track gain (and Album or Album gain later); Song info shows no ReplayGain yet
- [ ] Untick one, Save: the others get the tags; the unticked one stays without
- [ ] Close the review without saving, start again: the same songs come back without measuring again

## 1.3.6 additions

- [ ] Fetched lyrics: tabs All / Words / Lines / Untimed with counts that add up; each tab lists only its kind; Embed all on Words embeds only those
- [ ] ReplayGain: while running, tap Review: measured songs listed, run keeps going; Stop: the review opens; close it: "Review N measured songs" row stays until saved

## 1.4.0 additions

- [ ] Online off: YouTube search, lyrics fetch, covers and motion art fetch fail quietly; Network activity > Refused lists them with "Online is off"; local songs play as before
- [ ] Online off: Settings > Check for updates still works and shows as sent
- [ ] Online on: YouTube and lyrics work; Network activity > Servers lists the servers with what they are for
- [ ] Network activity: Clear empties it; it survives closing the app
- [ ] Library: the list-search button beside the main search opens a box under the tabs; on Artists it says Search artists and narrows the artists; same on Albums, Songs, Playlists, Folders; X closes it
- [ ] Play a song with line-by-line lyrics in the file: a line-by-line fetch doesn't appear in Fetched lyrics; a word-by-word one does
- [ ] A song with untimed lyrics: a line-by-line fetch appears; a song with word-by-word lyrics never gets an entry
- [ ] Online on, Library > Artists: photos fill in over a minute or so; they are the artists, not album covers; tapping an artist shows the photo at the top of the page
- [ ] Online off, reopen the app: the saved photos still show; artists with none show the person icon
- [ ] Library > Artists: a song tagged "A & B" (with A or B having songs of their own) shows under A and under B, not as "A & B"; both pages list it; a band like "Mumford & Sons" stays one artist
- [ ] Online on, play a FLAC with word-by-word lyrics embedded: lyrics show at once, and Network activity shows no lyrics servers for it
- [ ] A FLAC whose lyrics are only in UNSYNCEDLYRICS (Mp3tag): lyrics show from the file
- [ ] Hold a playlist > Delete several playlists: tick 5 (or Select all), Delete…, Delete: they go, the toast says how many, songs still on the phone; restart the app: they stay gone
- [ ] Settings > Clear image cache: a dialog asks first; Cancel does nothing; Clear shows the toast; motion art still plays
- [ ] Library health > Cover under 500 px > 1000 px: the list grows and the note says it's for looking only; back on the main page the score and count are unchanged
- [ ] Play a song to the end, wait 10 s: it shows in Most played (or moves up) without restarting; restart the app: Most played isn't empty
- [ ] Lyrics sources: Saved lyrics shows the tier on the phone and tapping it shows them; Search all again spins, then shows word-by-word lyrics if found, or keeps the saved line-by-line ones when only line-by-line was found
- [ ] Motion art: after the first start of 1.4.0 the saved clips folder holds .mp4 files only; playing a song with a saved clip shows it within a second, loops smoothly, and shows on mobile data too
- [ ] Player: only shuffle and repeat beside each other, no infinity button; the queue has no Autoplay heading
- [ ] Lyrics sources: the current source reads "Current · Word by word" (or Line by line / Untimed); other found sources say their kind too
- [ ] Stats for nerds on: a tagged FLAC shows "ReplayGain -x.xx dB · track" (album in Album mode); an untagged one "No ReplayGain tags"; ReplayGain off says so
- [ ] Fetched lyrics > Reject all: confirm, the shown entries go, toast says how many; play one of those songs again: it doesn't come back unless a better kind is found
- [ ] Fetched lyrics: songs with lyrics in the file show "NN% match" in the list; opening one shows the same % and matched / missing / extra words
- [ ] Fetched lyrics: timed songs also show "Timing in sync", "Off by X s" or "Timing out of sync"; opening one shows the % of lines within 0.5 s, the lines compared and the typical gap
- [ ] Playlists: Most played is gone after updating; Never played is there (also if it had been deleted before)
- [ ] Start: with a queue to resume, the app opens on Queues with no jump; tapping the mini player opens the player
- [ ] Top corner button shows a gear and opens Settings
- [ ] Opening logo: after swiping the app away, opening it shows the logo pulse and fade (well under a second); coming back from recents or the background shows no logo

## 1.3.7 additions

- [ ] Motion art > Elsewhere > an album > open a release with motion art > Not this album: it leaves the list and shows at the bottom; back on Elsewhere the album no longer names it (and leaves the tab if it was its only one)
- [ ] Look in other releases again / reopen the album: the unlinked release stays out; Link again brings it back
- [ ] Queues tab: the search box is a see-through glass capsule matching the bar and the round play button, not black
- [ ] Settings: no Online and artwork page; "Library, online and artwork" holds music folders, tools, online switches and artwork; search still finds Motion art and Online features
- [ ] Settings > Playback: Show queue history says no limit
- [ ] Library health > ReplayGain: tapping the row asks how many songs (presets, All, Another number); Start measures that many, then the review opens with them
- [ ] During a run the measured count goes up (not stuck at 0); if any fail, the red line says why
- [ ] Leave Library health and the app during a run: a notification shows progress and the run keeps going; Pause in the notification ends it and the review is waiting in Library health
- [ ] Pause and review keeps what was measured; the next run starts with the rest
- [ ] ReplayGain > Songs: tabs All / Measured / Tagged / Untagged filter right; the song being measured shows Measuring now; a failed song shows the reason in red
- [ ] Tick one song (and then several, including a tagged one) > Measure: only those run; review lists them; after Save they show Tagged

## 1.4.1

- [ ] Switch Queues to Library and back (tap and swipe) several times: no flash or double redraw
- [ ] Fetched lyrics: a card with match and timing shows both pills in full on the second row
- [ ] Now playing: delete a song's lyrics in Edit tags, fetch from all providers, pick a line-by-line source; Embed fetched lyrics writes that one, not word by word; it stays after replaying the song
- [ ] Play a FLAC with ReplayGain tags (a loud one): audio pipeline shows a negative loudness gain and the bit-exact row says it is altered; with ReplayGain off it shows Off
- [ ] Library health > Motion art > Without: fix an album's tag in the tag editor; within a few seconds it shows under its new name and, if Apple Music has a clip, moves to With motion art
- [ ] Tap an album in any motion art tab: its songs show (track, title, file) and the search still runs
- [ ] Library health > Artwork: Cover under 1000 px row shows with its count (marked optional) and opens the list at 1000 px; the score is unchanged
- [ ] MP3: Edit tags (title, track, cover) saves; another player (or Song info) shows the change; the song still plays from the same point, nothing left beside it (.jm- files)
- [ ] MP3: Embed fetched lyrics and Embed .lrc files work; lyrics show after a replay
- [ ] MP3: ReplayGain scanner measures and Saves; the pipeline readout shows the gain when it plays
- [ ] Library health counts MP3s (covers, lyrics, tags) after the first scan
- [ ] Tag editor > Find online: a grid of covers shows, from Apple Music, Deezer, MusicBrainz and YouTube Music (label under each); editing the search changes it; tapping one shows it full size with its size; Cancel leaves the editor's cover as it was; Use this cover shows it in the editor marked new, and only Save writes it
- [ ] Library health > No lyrics: each song has an Instrumental switch; switching on keeps the song in the list (switch on) and lowers the No lyrics count; switching off brings it back; reopening shows unmarked songs first, newest on top; a marked FLAC or MP3 shows INSTRUMENTAL=1 and LANGUAGE=zxx in another tagger, and switching off removes them
- [ ] Edit tags (one song): Lyrics box shows the file's lyrics; edit a line and Save: the player shows the change; empty box and Save removes them; a word-by-word song shows the note
- [ ] Library health > Motion art: one Albums row with the three counts; it opens the page with counted tabs; the cloud button looks in other releases, the refresh button refreshes; progress shows on the card and in the page
- [ ] ReplayGain: Tag songs starts straight away (no question), shows Measuring then Saving, ends with no review and the card says how many were saved; the songs show Tagged in the list
- [ ] ReplayGain: Pause during a run saves what was measured; the next tap carries on
- [ ] ReplayGain card: one No ReplayGain row with the count, opening the Songs list
- [ ] Library health: Artwork and Tags are one row each with a summary; tapping opens a page with a tab strip (counts, zero ones too); each tab lists its songs; Find online works on No genre, No year, No track number
