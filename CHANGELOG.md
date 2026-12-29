# JM Player changelog

JM Player is my personal, offline-first fork of BitChord 1.10.1. Releases up to 1.1.0 came out on 12 December 2026; 1.1.1 to 1.4.0 followed on 13 December, and 1.4.1 to 1.4.7 on 14 December. 2.0.0 to 2.0.2 came out on 19 December, 2.1.0 to 2.1.1 on 20 December, 2.1.2 on 23 December, 2.1.3, 2.1.4 and 2.2.0 on 25 December, 2.2.1 on 26 December, 2.2.2 on 28 December, and 2.2.3 on 29 December. The missing numbers (1.0.1 to 1.0.5, 1.0.7 and 1.0.8) were builds that failed or were never published, so there was nothing to install for them.

## 2.2.3 (29 December 2026)

- Queues tab: Remove from queue works for YouTube songs. The row vanished from the song menu a moment after it opened (Move to next and Move to end went with it).
- YouTube songs: sharp covers. A song that only came with a still from its video now shows its album cover when YouTube Music has one, and otherwise the largest still there is. Large covers are loaded live and not kept on the phone, and the next song's cover is loaded ahead so it doesn't change on screen.

## 2.2.2 (28 December 2026)

- Crossfade and Automix finish the fade while the old song can still be heard. They used to count back from the end of the file, so when a song ends in silence, that silence was what got faded and you heard one song stop and the next one start.
- Crossfade also skips the silence at the start of the next song. This and the change above need the song to be on your phone; songs from YouTube fade as before with Crossfade.
- Changing songs yourself fades too. Next, Previous and tapping a song in the queue fade over 2 seconds, or faster if you skip through several quickly. It works when Crossfade or Automix is on, and Fade when I skip (Settings, under Automix) turns it off. Bit-perfect output still can't fade, because it sends one song at a time to the DAC.
- The lock screen player goes away when the music stops. It used to stay over your lock screen, motion art and all, until the next unlock. Pause it from the lock screen and it waits 15 seconds, in case you press play again; if the screen goes off first, it closes then.
- A queue that has finished no longer brings the lock screen player up.
- Close when idle isn't held up by the lock screen player any more. Each time the phone lit up, the player started the 30 minutes over.
- With Show while paused on, a paused song shows its still cover instead of the moving one, and Keep screen awake only works while music plays.
- ReplayGain is right from the first moment of a song. On the high quality output the player kept about 4 seconds of sound ready in advance, and it could get that ready before the song's ReplayGain had been read, so the volume changed a few seconds in. The tag is now read before the song starts, and about 1 second is kept ready.
- Equaliser and ReplayGain settings are heard sooner on that output too, about 1 second after you change them.
- Saving ReplayGain no longer takes the volume correction off the song that's playing.
- The song menu in the Queues tab no longer says the same thing twice. In the queue that's playing you get Move to play next and Move to end of queue; in a saved queue, Play next and Add to queue.

## 2.2.1 (26 December 2026)

- The background behind Now Playing no longer flickers with motion art that changes quickly between bright and dark (Five Past Three, for example). The extra shade that keeps white text readable over bright colours used to jump; now it fades together with the colours.

## 2.2.0 (25 December 2026)

- Lock screen player, from BitChord 1.12 (Settings > Lock Screen, off until you turn it on). When the screen goes off while music plays, the song takes over the lock screen: cover or motion art, a large glass clock or a small one, lyrics, the star, and play, next and previous. Swipe sideways to change song and up to unlock. Two round buttons below turn on the flashlight and unlock straight into JM Player. Your PIN and fingerprint still guard the phone. Android asks you to allow "Display over other apps" the first time. It uses the motion art saved on your phone, and finds lyrics in the same order as Now Playing.
- Automix no longer mixes songs that follow each other from the same album: they play straight through, the way the album was made. If you'd rather have them mixed, turn on Mix album songs under Automix.
- Automix never starts a mix before the last quarter of a song. A quiet passage in the middle is no longer mistaken for the ending, so the mix waits for the real end.
- Automix keeps soft intros and fade-outs. It used to treat very quiet parts as silence and skip them.
- The background behind Now Playing moves with the motion art. Its colours used to change every 3 seconds; now they follow the clip smoothly, without flicker. It uses a little more battery while a clip is on screen. Reduce animation brings back the old, slower change.
- Downloading an update no longer gets lost. You can close its window, minimise the app or come back later: Check for updates shows how far the download is, and tapping it (or the download's notification) opens the window again. Coming back to the app could delete the half-finished download before, and the window opened only once.
- An update you've already downloaded isn't downloaded twice, even after the app was closed. Cancel works at once, and the download also works with Online switched off and while the phone is locked.
- Close when idle works while the phone sleeps. Android freezes apps in the background, which stopped the timer too; it now uses Android's own alarm. It also takes JM Player off the recent apps list, and its row in Settings shows when it last closed itself.
- The weekly check for BitChord updates looks at BitChord's new address, and says clearly when a new version is out that it can't add by itself.

## 2.1.4 (25 December 2026)

- Motion art you picked with Use this clip now shows on Now Playing. The clip was already on the phone, but it was filed under the names in the song's tags, while a queue can still know the song by an older name (from before you edited its tags), so Now Playing found nothing, even after a restart. A picked clip is now tied to the song file itself, and for other clips the player also checks the names in the file. Clips you picked before this update are looked up the same way, so you shouldn't need to pick them again.
- A clip you pick or that finishes saving while its song is playing shows straight away. Before, Now Playing only looked when a song started.
- Library health, motion art: a song that plays its album's clip now says Album's motion art. It used to say None on this release while the clip was playing beside it. The release your saved clip came from is marked Saved, on the Apple Music, Tidal and Community support tabs.
- Opening a song from the Songs list now looks for its album on Apple Music. It used to look for a release named after the song, and said Apple Music had none.

## 2.1.3 (25 December 2026)

- Fixed motion art that wouldn't play even though the song had a clip. Since 2.1.0 the app remembered for the whole session that a clip's file wasn't there yet, so a clip that arrived later (just downloaded, picked with Use this clip, brought back from a backup, or saved before the app could read the storage) stayed blank until you restarted the app. Now it checks again within 30 seconds, and straight away when a clip is saved. The speed-up from 2.1.0 is kept.
- New switch in Settings > Online and artwork: Save motion art on the phone. On, clips are kept on the phone and play offline. Off, they play from the internet and take no storage. The first time you open this version, it checks whether you already have saved clips: if you do, it's on; if you don't, it's off. After that it stays however you set it, and updates won't change it. Turning it on starts Download for offline by itself (on Wi-Fi). Clips you pick yourself in Library health are saved either way.
- Close when idle (Settings, beside Performance): JM Player now closes itself after it has sat in the background for 30 minutes with nothing playing, so it stops holding on to memory and battery. It waits while a ReplayGain run, Download for offline or an update download is still going. Your queue and your place in it are kept, so the next time you open the app it carries on where you were. Tap the row to change the time (15, 30 or 60 minutes) or turn it off.

## 2.1.2 (23 December 2026)

- The repeat button on Now Playing now repeats only the song that's playing: tap once to repeat it (a 1 shows beside the icon), tap again to stop. Repeating the whole queue is the job of the button next to it. If you had repeat all on, the app moves it over to that queue button the first time it starts, so your queue keeps looping as before.

## 2.1.1 (20 December 2026)

- Fixed Edit tags, Edit lyrics, Spectrogram, Embed fetched lyrics and other tool pages not showing when opened from Now Playing. In 2.1.0 they opened underneath the full-screen Now Playing sheet. They now open on top of Now Playing (along with nested pickers like Find online), while tools opened from Library or Settings still keep the mini-player and bottom tabs visible.
- Much faster album art search in Tag Editor: *Find online* now checks Apple Music (album and song queries in parallel) and YouTube Music first. Deezer and MusicBrainz / Cover Art Archive are only queried when neither returns any covers, so you no longer wait on slow MusicBrainz HEAD checks when Apple Music or YouTube Music already has matches.
- Added a **Community support** tab alongside Apple Music and Tidal in the Library health motion art picker, backed by the ViviMusic community index. It shows matching looping clips with live preview and *Use this clip*.

## 2.1.0 (20 December 2026)

- No automatic lyrics searches for instrumental songs or songs that already have word-by-word lyrics. If a song is marked instrumental (or its tags/lyrics say so), or already has word-by-word timing, the app leaves it alone in the background. You can still look it up yourself anytime with Search all again.
- The third button in Now Playing (next to shuffle and repeat) now has one simple job: repeat this queue or stop when it ends. Off stops at the end of the current queue; on loops back to the start of this same queue. It no longer jumps to another saved queue.
- The mini-player and bottom tabs (Queues and Library) now stay visible and usable inside Library health and the other JM tool pages (Duplicates, Motion art, Tag editor, Lyrics editor, and the rest), instead of disappearing behind a full-screen dialog. Tapping Queues or Library from any tool page takes you straight back to that tab.
- Fixed dragging songs in the Queue menu: moving a song to "next in line" no longer skips a row above or below. The Queues tab now tracks actual row positions with a clear white drop line showing exactly where the song will land, and the Now Playing queue lets you drop straight into the top visible next-in-line slot.
- Faster, safer scanning, tag editing and backups: ReplayGain scanning no longer re-checks your whole library every two songs or rewrites its database after every album, and its math runs faster. The sound quality check fixes a tiny race bug that could drop a result and reuses its audio buffer. Tag edits that fit in place no longer copy the entire audio file first (full copies hash the audio as they go), MP3 cover size checks skip copying full images, corrupt MP3 headers are capped so they can't crash the app, and backups stream piece by piece instead of loading the whole zip into memory. Batch ReplayGain saves also trigger one library rescan at the end instead of one per song.
- Smoother scrolling, menus and player animations: brought over the upstream BitChord blur and backdrop fixes so hidden blur layers stop doing wasted work, top fade blur drops its render cost, tab bar glass capture turns off when flat, animated-cover still captures are capped and reuse their paint object, looping motion art uses a leaner video buffer, and the first-frame mini-player expand flicker is gone.
- Faster startup, lower RAM and better battery life: stopped starting up disabled online extras (Listen Together, Last.fm, Presence), moved upgrade image-cache clearing off the main thread, shared one network pool with Coil, switched opaque album covers to RGB_565 with device-scaled memory caching and `noBackupFilesDir` disk caching, built cover colour palettes in one pass, added low-memory cleanup (`onTrimMemory`) to release idle caches and Automix models, slowed idle polling in A-B repeat, the sleep timer and Performance, and throttled background service notifications.
- Smaller app and cleaner project: removed two stray Python wheel files (15 MB) from the repo, losslessly converted 135 launcher and mipmap PNGs to WebP (saving about 2.8 MB), stripped extra Compose debug info from release builds, tightened the baseline profile to hot paths, cleared out stale ProGuard rules, turned on parallel/cached Gradle builds, and fixed the dev install verification package name.

## 2.0.2 (19 December 2026)

- Now Playing has a third button beside shuffle and repeat, like Musicolet's: what happens when the queue runs out. Off (dim), it stops at the end of this queue, as before. On (lit, with the dot), it goes on to your next saved queue and keeps playing. The next queue is the one you played longest ago, and it starts where you left it, so the turn passes round all your saved queues. The queue that finished is kept from its start, ready for its next turn. It works with the app closed. With repeat on, a queue never runs out, so this button has nothing to do then. With only one saved queue, it stops.

- Motion art list, Songs mode: tabs like Albums mode has, each with its count. Without lists songs with no clip, Own clip lists songs with a clip picked for that song alone, and Album's clip lists songs playing their album's clip. Searching still looks through every song.

## 2.0.1 (19 December 2026)

- Motion art from Tidal works again, with keys of your own. In December Tidal stopped answering the shared key that apps like this one used, so every Tidal lookup failed (the Tidal tab said "Tidal couldn't be reached" every time, and the player quietly got nothing from Tidal). Settings > Online and artwork now has Tidal keys: make a free app at developer.tidal.com, paste its Client ID and Client Secret, and Save checks them with Tidal. The keys stay on the phone and are left out of backups. The player and the motion art tools both use them.
- The Tidal tab now says why it has nothing: no keys yet, keys refused, offline, or Tidal down (with Tidal's error code).
- Spectrogram from the song menu reads the song once from start to end instead of jumping to 320 places in it, so it finishes on hi-res files, and it shows how far it has got.

## 2.0.0 (19 December 2026)

- Motion art (Library health): Tidal now works. Tidal isn't sold in every country, so when it has nothing for your region the app asks Tidal's US catalogue instead. This applies to the player too.
- An album's motion art page has two tabs, Apple Music and Tidal, each listing the matching releases with a preview of every clip. Tap Use this clip on the one you like: it's downloaded, replaces the clip you had for the whole album (the album keeps one file, the old one is deleted), and the weekly check leaves your pick alone.
- Saved clips show where they came from (Apple Music, Tidal or Community) on the list and on the album page; a clip you picked by hand is marked Picked.
- The motion art list has Albums and Songs modes. In Songs mode each song has its own page, and a clip picked there is for that song only.
- Search on the motion art list finds albums by album name, artist or any song title, and searches every tab at once, including albums that already have motion art.
- Every song menu (the Now Playing queue, the Queues tab, Library) has Remove from a playlist when the song is in one of your playlists. It lists those playlists; tap one to take the song out of it. Auto and rule playlists aren't listed, since they rebuild themselves from your library.
- Library > Playlists has Arrange playlists: move each playlist up or down to set the tab's order. Liked songs stays at the top.
- Shuffle works like Musicolet: the song playing moves to the top of the queue and every other song, including the ones that played before it, is shuffled after it. The Now Playing queue and the Queues tab show the same order. Turning shuffle off puts the queue back in its own order.
- The Now Playing queue no longer jumps when you keep pulling at its end. The controls now hide or come back only when the list really scrolls.
- Shuffle and repeat are easier to read: when on, the button is filled brighter and has a dot under it; when off, the icon is dimmer. Repeat one shows the repeat icon with a 1.
- Now Playing has an Automix button next to the star and the three dots. It turns Automix on or off, the same switch as in Settings.
- Automix is gentler. It now mixes only in the last 30 seconds of a song and the first 30 seconds of the next, so it no longer cuts large parts of either song.
- Stats for nerds says ReplayGain in plain words, for example "ReplayGain: volume -12.29 dB, from this song's gain" (or "the album's gain").
- Song menus have Spectrogram for files on the phone. It draws the whole song with the kHz scale beside it, the time under it and a colour key, all in readable type.
- Library health has a new icon (a heart on a clipboard) instead of the warning sign.
- Library health > Tags has an All tab listing every song, beside the tabs for each missing tag.
- Songs whose lyrics only say "(Instrumental)" (or "[Instrumental]", timed or not) count as instrumental, as if the Instrumental switch were on. The first time Library health opens after the update, those files also get the switch's tags (INSTRUMENTAL=1 and language zxx), once.
- Fetched lyrics review: after you embed or keep a song's lyrics, the next song in the list opens straight away. Back takes you to the list.
- Download for offline is now Download extras, and also fetches each artist's About text, YouTube subscribers and monthly listeners from YouTube Music. A Library artist page shows them in an About section at the foot. They're fetched only when you tap Download extras (refreshed after a week), never in the background, and they show offline after that. Monthly plays per artist aren't published anywhere the app can read, so they aren't shown.
- Settings > About has Version history: every release's changes, newest first, each with its version and date. The newest is open; tap more on any other to read it all.
- The first time you open the app after an update, What's new shows what changed since the version you had, however you installed it (in the app or from GitHub).
- The update sheet is wider, its notes have more room, and they no longer list the build line, which APK to install or the commit.
- An update keeps downloading when you leave the app or lock the phone. A notification shows its progress with Cancel, then says Tap to install when it's done. Downloaded update files are deleted once that version is installed.
- From BitChord 1.11.1: background vocals written as [bg:] lines in .lrc files show as backing vocals under their line, duet singer tags (v1:, v2:) are no longer shown as words, escaped punctuation in synced lyrics shows correctly, and joined scripts such as Malayalam and Hindi keep their letters together in word-by-word lyrics.
- From BitChord 1.11.1: the lyric line under the cover on Now Playing scrolls sideways in time with the song when it's too long to fit, and the space for it closes when there's no line to show.
- From BitChord 1.11.1: the audio pipeline readout suggests LDAC when your Bluetooth headphones offer it but the phone picked AAC.
- Library health and its pages (Duplicates, Fetched lyrics, Embed .lrc, Motion art, ReplayGain, Performance and the rest) now use Settings' own design: the same large title, plain icons in the text colour instead of coloured tiles, the same row size, dividers, footers and section headers, and Settings' sliding switcher for tabs. The score ring at the top of Library health is now a plain row with the song count, what needs a look and the share that's healthy.
- Smoother on 120 Hz screens: the play button on the Queues tab ran an endless animation that redrew the page 120 times a second, even when it wasn't pulsing. It now runs only while it pulses (when music plays), so the page the app opens on sits still otherwise. That also saves battery while the app is open.
- Less work while paused: Automix checks the player once a second instead of four times when nothing is playing and its view is closed. Mixing itself is unchanged.
- A 4×4 home-screen widget, Now playing 4×4: a large cover with the song, artist and controls at its foot, in the same style as the 2×2, 4×2 and 4×1 widgets. It can be resized either way. Widgets show the cover still; home-screen widgets can't play video, so motion art isn't possible there.
- The play/pause Quick Settings tile was already there: edit your Quick Settings panel and drag JM Player in. It plays or pauses your last queue and shows the song under its name.
- The logo on the opening screen is sharp now. It was a small picture stretched to fit; it's now drawn at full detail for the screen.
- Examples in the app's text and this changelog use general names (Rock, Pop, Kygo) instead of Indian-language ones.

## 1.4.7 (14 December 2026)

- Albums named with symbols, like Ed Sheeran's "+", "÷", "×", "=" and "-", are no longer read as one album. When the app compared album names it dropped everything but letters and digits, so these names came out empty (and "÷ (Deluxe)" became just "deluxe"). That mixed them up in the Tag fetcher, motion art and online matching (Apple Music, Tidal). A name made only of symbols now keeps them. Albums the Tag fetcher or motion art had already checked under the mixed-up name are looked up again.

## 1.4.6 (14 December 2026)

- Library health > Motion art now uses Tidal as well as Apple Music. When Look in other releases (or opening an album) finds no motion art on the album's own release in Apple Music, it asks Tidal for the same album (same name, same artist). If Tidal has a clip, it's saved on the phone and the album moves to With, as the player would have done. The album's page then says the clip came from Tidal. Refresh already asked Tidal through the player's own check. Tidal's clips are square, 1280 x 1280; Apple's are saved at up to 1080 high.

## 1.4.5 (14 December 2026)

- No repeats in the queue. Adding a song that's already queued (Play next, Add to queue, a search tap, Add to a queue from a song menu or a selection) moves it to the new place instead of adding a second copy. The song playing now isn't added again. Adding to a saved queue that already has the song leaves it as it is.
- Rule playlists: Genre and Artist now drop down the genres and artists in your library as you type; pick one or several (a song joins if it has any of them), and tap a pick to remove it. Artists include joint credits, so Kygo catches "Kygo & Imagine Dragons" too. Folder and the year boxes are gone. Every rule is optional; a song joins when it matches all the ones you fill. New BPM rule: Below, Between or Above a number, read from each file's BPM tag (songs without one are left out). An older playlist with a folder or year rule keeps working, and the edit page says saving will take those out.
- Library > Playlists: your playlists now come first, and New playlist, Import, Export, Rule playlists and Re-link moved songs sit under the list. With no playlists yet, they stay at the top.
- Library > Playlists: Export library for AI. It lists every song on the phone in one text file (path, title, artist, album, album artist, year, genre, length, BPM and language, as far as the tags have them) with instructions for an AI app at the top, and opens the share sheet so you can send it straight to the app. Describe the playlist you want; the AI picks only from your songs, looks things up online where your tags fall short, and answers with an .m3u8 file. Save that file and bring it in with Import, which matches each song by its path (or by title and artist if a path was copied wrong) and lists anything it can't find.

## 1.4.4 (14 December 2026)

- Library health > Tags: Genre check is now the Tag fetcher. It looks up every song on Apple Music (by ISRC when the file has one) and, besides genres, finds the release date, track and disc number, composer, label and ISRC. Album genres are the three most common among its songs; Deezer and MusicBrainz are asked only when Apple Music has no genre. Found values only fill fields that are empty in the file, nothing you've set is overwritten. Each album shows what it will fill and has a switch to turn its fills off, and Save writes the genres and fills together. Albums checked by 1.4.3 are looked up again once.
- Tag editor: a Fill from Apple Music button fills the empty fields (genre, year, track and disc number, composer, label, ISRC) for the song you're editing, or for each selected song when you edit several. Nothing is written until Save.

## 1.4.3 (14 December 2026)

- Switching between Queues and Library: the 1.4.2 fade is gone. The pages now slide side by side, the way a swipe moves them (Library comes in from the right, Queues from the left), and each page stays fully drawn while it moves. The colours change with the tab at once, as in 1.4.1, instead of drifting across.
- Download for offline now keeps running when you leave the app or lock the phone, like the ReplayGain scanner: a notification shows its progress and has a Stop button, and the phone's CPU and Wi-Fi are kept awake until it finishes. If Wi-Fi drops for a moment, it waits up to three minutes for it to come back instead of stopping.
- Tag editor: a new cover given to one song now goes to the rest of its album too, wherever you opened it from (Library health's No cover, Under 500 px, Under 1000 px or All tab, or a song menu). Only the album's songs with no cover or a smaller one get it; songs with an equal or bigger cover are left alone. "The same album" means the same album name and album artist (or the same folder when there's no album artist). Before you save, a line under the cover says how many other songs will get it, and afterwards a message confirms it.
- Library health > Tags has a Genre check. It compares every album's genres with Apple Music's (one look-up per album) and sorts the albums into Differ, Not on Apple Music and Match. Each album shows Apple Music's genres, the ones in your files and, only for albums Apple Music doesn't have, Deezer's and MusicBrainz's suggestions. Tap genres to choose (you can pick and merge several), or use Keep mine or Use Apple Music's, also for all of Differ at once. Albums stay as they are until you choose, and nothing is written until Save. What it found is kept on the phone, so a stopped check carries on where it left off.
- Several genres on one song are saved as separate genre tags (FLAC and ID3v2.4; ID3v2.3, which can't hold a list, gets "Pop; Dance"). The tag editor shows several genres with "; " between them and saves each on its own.
- The tag editor has four more fields: Disc number, Composer, Label and ISRC (Album artist was already there).

## 1.4.2 (14 December 2026)

- Switching between Queues and Library is smoother. The new page fades in over about a third of a second instead of appearing in one frame, and the app's colours (dark on Queues, your theme on Library) fade across with it instead of flipping at once. Changing the theme in Settings fades the same way.
- Library health > Motion art: an album no longer shows as having motion art "elsewhere" on its own release ("Blue" on "Blue"). When the look finds motion art on the album's own release and the phone hasn't saved it (the player's own search can miss it), the clip is now saved straight away, when the album's page opens, during Look in other releases or on Refresh. Such an album is listed under With (marked "On this release, not saved" until the clip is on the phone), and if saving fails its page says so. Albums with a genuine other release keep the Elsewhere tab.
- Library health > Artwork: an All tab after No cover, Under 500 px and Under 1000 px lists every song, whatever its cover.

## 1.4.1 (14 December 2026)

- MP3s can now be edited like FLACs: the tag editor (fields and cover), Embed lyrics and Embed .lrc files, the lyrics editor, covers found online, Find genre, year and track number, and the ReplayGain scanner's Save all write into MP3s. It uses the ID3 tag the file already has (version 2.3 or 2.4, kept as it is; files with no tag get a 2.3 one), changes only the fields you touched and keeps the rest. Writes go through the same safe flow as FLAC: a copy is written and checked (tag as built, audio byte for byte the same) before it replaces the song.
- MP3s now show in Library health (covers, lyrics, tags, ReplayGain), Song info shows their tags from the file, and ReplayGain tags in MP3s are used during playback. The first Library health scan after updating reads every MP3 once.
- Tag editor: Find online now opens a Covers online page instead of applying the first match. It searches Apple Music, Deezer, MusicBrainz (the Cover Art Archive, open community scans, often at original size) and YouTube Music at once and shows every cover as one grid (release, artist, year and source; the song's own artist first), and the search can be edited. Tapping a cover fetches it at the largest size that source has (Apple up to 3000 px, Deezer 1800 px, Cover Art Archive original, YouTube Music about 2000 px) and shows it with its real size, format and file size; Use this cover puts it in the editor, which still writes nothing until Save.
- Library health > No lyrics: every song has an Instrumental switch. Switched on, the song counts as instrumental (no lyrics needed) and stops counting against the score, but it stays in the list with its switch on, so a mistake is one tap to undo. Songs not yet marked come first, newest files on top, so new songs without lyrics are dealt with first. "Lyrics not needed" is now called Instrumental. The mark is also written into the file (FLAC and MP3): INSTRUMENTAL=1 and LANGUAGE zxx, the code taggers like MusicBrainz Picard use for no lyrics, so other players see it and it survives a reinstall; switching off takes them out again. Songs already tagged that way by another tagger show as instrumental too.
- Tag editor: a Lyrics box at the end of the fields (one song at a time) shows the lyrics in the file and lets you edit them as text, timed or plain. Saving writes them into the file; an empty box removes them. If the song has word-by-word timing, a note says editing removes it (it would no longer match); leaving the box untouched keeps everything.
- Library health > Motion art: the five rows are now one, Albums, with a line saying how many have motion art, how many don't and how many could. It opens the page, whose tabs now carry their counts (Without 12, Elsewhere 3, With 40). Look in other releases and Refresh moved into that page's top bar (cloud and refresh buttons), with a line under the tabs saying what is left to look through and how the last run went. A running look or refresh still shows its progress and Stop on the card.
- ReplayGain is one tap now: Tag songs measures every song without ReplayGain and saves the gains straight into the files when the run ends, with no review page and no batch-size question. Pause (on the card, in the Songs list or in the notification) ends early and saves what was measured. Songs measured by an earlier version and never saved get a one-tap Save row. After a run, the card says how many songs were saved.
- ReplayGain card: No ReplayGain and Songs were the same thing, so they are one row now (No ReplayGain, with its count), opening the Songs list with its All, Measured, Tagged and Untagged tabs.
- Library health: Artwork and Tags are one row each now (with a line like "3 no cover · 12 under 500 px"), and always open, even with nothing missing. Inside, a strip of tabs along the top switches between the checks, each with its count, empty ones included: Artwork has No cover, Under 500 px and Under 1000 px (the 1000 px one still doesn't count in the score); Tags has No artist, No album, No genre, No year and No track number. Search, select, Edit tags and Find online work in every tab as before.
- Very old ID3v2.2 tags can't be edited (rare); M4A, OGG and other formats still can't.

- Tabs: switching between Queues and Library no longer jitters. The Queues tab's dark colours now change in the same frame as the page, instead of one frame later (which redrew the whole app a second time).
- Lyrics: when you pick a source by hand in Now playing (from all the providers), that pick is what Embed fetched lyrics writes, even if it is line by line and another source had word by word. The pick sticks: later fetches no longer replace it.
- Lyrics: embedding also removes an old SYNCEDLYRICS tag another app may have left in the file.
- Fetched lyrics: the match and timing pills sit on their own second row, so the timing pill is no longer cut off.
- Motion art (Library health): fixing a song's tags now shows straight away. The song moves to its new album in the lists within a couple of seconds, and that album is checked for motion art at once (with Online on), so it lands under With motion art without waiting for a Refresh or a play.
- Library health: Artwork now has its own Cover under 1000 px row (optional, not counted in the score) under Cover under 500 px, with its count. Before, the 1000 px view was only a switch inside the 500 px list, so it couldn't be reached when no cover was under 500 px.
- Motion art: an album's page now lists the songs from your library that it covers (track number, title, file), above the search results.
- ReplayGain: the audio pipeline readout now shows the ReplayGain gain being applied (it showed Off before, because it only looked at the YouTube loudness setting). The gain was already being applied, speaker included. Two things limit it: a boost is never more than the song's peak allows (so a loud master gets no boost, only quiet ones with headroom do), and bit-perfect mode skips it.

## 1.4.0 (13 December 2026)

- Privacy: one gate for every network request the app makes. With Online off, nothing leaves the phone: no YouTube, lyrics, motion art, covers or tag lookups. The one exception is Check for updates, when you tap it. Before this, only motion art and a few other places checked the switch.
- Privacy: Discord, scrobbling (Last.fm, Libre.fm, ListenBrainz), Listen Together, and Spotify and Google sign-in are now refused always, even with Online on. Their code stays in the app, switched off, because it runs through the player service and the main screen, but it can no longer reach the internet.
- New Settings > Library, online and artwork > Network activity: every server JM Player contacted or was stopped from contacting. Tabs Servers (per server: what it is for, how many sent and refused, when), Recent and Refused. Only the server and path are kept (no search words), on the phone only, the newest 2,000. Clear empties it.
- Settings: the Online switch now says what Off means: nothing goes online except Check for updates.
- Library: a second search button (a magnifier with lines, beside the main one) searches the tab on show, in place: on Artists it finds artists, on Albums albums, and likewise Songs, Playlists and Folders. The box says what it searches ("Search artists"). The main search button still opens the Search page.
- Fetched lyrics: only kept when they are a tier above what the song already has (word by word over line by line over untimed) and above what was kept before. Anything else is dropped, with no record. Opening Fetched lyrics also clears out kept lyrics the song has since caught up with.
- Library > Artists: each artist shows their own photo instead of a blank circle, and the artist's page opens with it. The photo comes from Apple Music (the same photo Apple shows on the artist's page, only used when a song or album title matches, so a namesake isn't picked), or from YouTube Music when Apple has none. It is saved on the phone, so it stays with Online off. Photos are looked up while Online is on and the Artists tab is open, two at a time; an artist with no photo found is asked again after 30 days. Album covers are never used as an artist's photo. Beatport isn't used: it has no lookup an app can use without a partner key.
- Library > Artists: a joint credit no longer shows as an artist of its own. "Kygo & Imagine Dragons" now counts once under Kygo and once under Imagine Dragons, and both artist pages list the song. "feat.", "ft.", "featuring", "x", "vs", ";" and "/" always separate. ",", "&", "and" and "with" separate only when one of the names is an artist you have on their own, so band names like Mumford & Sons, Simon and Garfunkel or Earth, Wind & Fire stay whole. Your files' tags are not changed.
- Lyrics: a song with word-by-word lyrics in the file plays them from the file and never asks online. The file's own word-by-word lyrics now also come before word-by-word ones fetched earlier and kept on the phone. FLACs tagged by other apps (Mp3tag and others) that keep lyrics in UNSYNCEDLYRICS or SYNCEDLYRICS instead of LYRICS are now read too; before, those songs looked like they had no lyrics and went online.
- Playlists: hold any of your playlists and tap Delete several playlists to tick as many as you like (or Select all) and delete them together, after one confirmation. Only the playlists go; the songs stay. Liked can't be deleted. Nothing in the app makes genre playlists any more, so old ones deleted this way don't come back; Recently added, Never played and rule playlists deleted here aren't made again either.
- Settings: Clear image cache now asks first (Clear or Cancel) instead of clearing on the first tap. It only ever cleared cover thumbnails, which are made again as you scroll; saved motion art, artist photos and the covers inside your songs are not touched.
- Library health: the health score always counts covers under 500 px. Inside the small covers list, a 1000 px tab shows covers under 1000 px for looking only; it doesn't change the score or the count on the main page, and the list goes back to 500 px when you leave it. (The 300 px choice is gone, and picking a size no longer changes the score as it did before.)
- Never played no longer gets stuck. It was rebuilt only when the app started, and at that moment the play counts were often still loading, so the list could come out wrong or old and stay that way. Now it waits for the counts, and it also updates about 10 seconds after a song counts as played.
- Now Playing > lyrics sources: a Saved lyrics row at the top shows what the phone already has for the song (the file, its .lrc, or lyrics fetched earlier and kept) and whether it is word by word, line by line or untimed; tap it to show them. A Search all again row at the bottom asks every source afresh, for when lookups timed out. A result is used only when it is a tier above the saved lyrics: word by word replaces line by line or untimed, line by line replaces untimed only. If nothing better turns up, the saved lyrics stay on screen.
- Motion art: saved clips start much faster and no longer fail to start. They were kept as the stream's pieces joined into one file, which a player has to read from the top and can't seek in (and it seeks to loop the clip). Each saved clip is now rewritten once as an ordinary MP4, with the video copied as it is (no quality lost); clips saved before this are converted in the background the first time the app starts. Saved clips also play on mobile data now, since they use none.
- Player: the infinity (AutoPlay) button beside shuffle and repeat is hidden. AutoPlay adds songs YouTube suggests and has been off for good since Phase 2, so the button did nothing. The queue no longer shows an empty Autoplay heading either.
- Now Playing > lyrics sources: each source that found lyrics says which kind, after Current or Found: word by word, line by line or untimed (for example "Current · Word by word").
- Stats for nerds (under the cover): a ReplayGain line for songs on the phone, with the gain applied and which tag it came from, for example "ReplayGain -6.42 dB · track". When the gain is held back so the song doesn't clip, it shows the tag's figure too. Otherwise it says "ReplayGain off" or "No ReplayGain tags".
- Fetched lyrics: Reject all beside Embed all throws away every fetched lyric shown on the tab (after one confirmation); the songs' files don't change. A rejected song (one by one or all at once) no longer gets the same kind of lyrics kept again on its next play; only a better kind is kept (line by line after untimed was rejected, word by word after line by line).
- Fetched lyrics: the match is now measured against your lyrics (the ones already in the file), which are the reference. It counts how many of your words the fetched copy has in the same order; words the fetched copy adds count half against it. Each song in the list shows its match (for example "92% match", green from 80%); opening one shows the detail: matched, missing and extra words.
- Fetched lyrics: timing is checked too, not just the words. Each of your timed lines is paired with the fetched line holding the same words, and their start times are compared. The list shows "Timing in sync" (green, 80% or more of lines start within 0.5 s of yours), "Off by +2.0 s" (orange, the whole song is shifted by the same amount) or "Timing out of sync" (red). Opening a song shows the % of lines in sync, how many lines were compared and the typical gap.
- Auto playlists: Most played is gone (Replay already covers it) and is deleted on first start. Never played comes back, even if it was deleted before, and stays off once you delete it again.
- Start: the app opens on the Queues tab and stays there, instead of the player jumping up while the app opens. Tap the mini player to open the player.
- Top corner: the round button that opens Settings shows a gear instead of a person (there is no sign-in in JM Player).
- Opening: when the app starts fresh, the music-note logo takes a small breath in, springs back with a slight bounce, then grows as it fades into the app, about 0.6 s in all, while the app loads underneath (and takes taps straight away). With animations turned off in Android's settings it only fades. It doesn't show when you come back to the app from the background or recents.
- Speed and tidying: a song change reads the file's lyrics once instead of three times. Artist photos are looked up per artist on the Artists tab, so a joint credit no longer costs a lookup of its own. A YouTube artist's On this phone section uses the same name split as the Artists tab (before, "Mumford & Sons" songs also showed under an artist called Mumford). The timing check uses at most a quarter of the memory it did on very long lyrics.

## 1.3.7 (13 December 2026)

- Settings: Library and Online and artwork are one page, "Library, online and artwork" (music folders, tools, online switches, artwork, in that order).
- Settings > Playback > Show queue history: the text no longer says "up to 25". JM Player keeps every played song in the queue; the 25 was BitChord's limit, which JM Player has never used.
- Queues tab: the Search this queue box is now a glass capsule like the app's bars and the jump button beside it (translucent, with the glass edge), instead of a solid dark box.
- Motion art: on an album's page, open a release with motion art and tap Not this album when it's a wrong match (the song isn't on it, or it isn't linked). That release stops counting for the album, here and in Could have motion art, and stays that way on later searches; any other release found later still counts. Unlinked releases are listed at the bottom of the page with Link again.
- ReplayGain scanner: fixed songs coming back unmeasured ("0 measured" after a whole run). The decoder is no longer reset before it has read the song's header, and if a song still fails it is tried again with the decoder's own output.
- ReplayGain scanner: a song that can't be measured is counted and the reason is shown ("N couldn't be measured: ...", and a row after the run); it is skipped by later runs until the app restarts, and the first few are written to Export crash logs.
- ReplayGain scanner: tapping it asks how many songs to do this time (25, 50, 100, 250, all, or a number of your own). The run stops after that many and opens the review; the next run carries on from there.
- ReplayGain scanner: keeps running when you leave Library health or the app, with a progress notification and a Pause button. Stop is now "Pause and review": measurements are kept and the next run picks up where it paused.
- ReplayGain > Songs: a list of every FLAC, like the motion art one, with tabs All, Measured, Tagged and Untagged. Each song shows its state (Tagged, Measured not saved, Untagged, Couldn't measure with the reason, or Measuring now) and its track gain. Tick songs (or Select all) and Measure to run just those; songs that already have ReplayGain are measured again and offered in the review. Review button at the bottom when measured songs wait.

## 1.3.6 (13 December 2026)

- ReplayGain scanner: the Stop button is now "Stop and review". It ends the run after the song being measured and opens the review straight away with every song measured so far; tick what you want and Save. Nothing measured is thrown away.
- ReplayGain scanner: a Review button on the progress card opens what has been measured so far while the run keeps going; after a run (finished or stopped) a "Review N measured songs" row stays in Library health until they are saved. The review is worked out from the kept measurements, so nothing measured is ever lost.
- Fetched lyrics: filter tabs All, Words (word by word), Lines (line by line) and Untimed, each with its count. Embed all embeds what the chosen tab shows.

## 1.3.5 (13 December 2026)

- ReplayGain scanner: when it finishes or you tap Stop, a review page lists every song measured with its track gain and album gain (or "Album gain later" when the rest of its album isn't measured yet). Untick any you don't want and tap Save; nothing is written before that. Close without saving and the measurements are kept for the next run.

## 1.3.4 (13 December 2026)

- Library health opens fast after the app was closed: what the last scan read is kept on the phone, and only new or changed files are read again. Lyrics files next to songs are found with one look per folder instead of one per song.
- Song info and Library health show the cover's real size when the file says 0 × 0 (read from the image itself), so those covers are no longer counted as too small.
- ReplayGain scanner: Stop no longer loses work. Every song measured so far gets its track gain written straight away; the next run carries on with the rest and adds album gain once each album is fully measured (a "Finish album gain" row appears when only that is left).
- Tag writes: if the app is killed in the middle of saving tags, the hidden copy it was working on (.jm-…tmp / .bak beside the song) is now cleared the next time Library health scans that folder. A song left half-written is put back from its backup first.
- Song menu: Convert to video is gone (it swapped a YouTube song for its music video, which does nothing for your own files).
- Performance page: Motion art start shows, for the last 10 songs, how long each step took before the clip appeared (found, opened, first frame).

## 1.3.3 (13 December 2026)

- Motion art (Library health): Look in other releases is back. It searches Apple Music for every album without motion art and lists the ones where another release (deluxe, remaster, single) has a clip, under Could have motion art. It only searches: nothing is downloaded, tagged or embedded.
- Motion art: a Refresh button (in the section and at the top of the list) reads your library again so changes you made to the files show, and checks each album's own release once more.
- Motion art list: a third tab, Elsewhere; albums with motion art on another release come first and name that release.
- An album's motion art page lists releases with motion art first, under their own heading.

## 1.3.2 (13 December 2026)

- Queues tab: the queue name drop-down at the top opens again (the tab swipe on the bar was catching the tap).
- Tag editor: the cover shows its real size instead of 0 × 0, the picture is much bigger and stays fixed at the top, and the tag fields scroll on their own under it.
- Library health: No year and No track number now have Find online, like No genre. Years are shared across an album like genres. A track number is only taken from the same album as the song's album tag, since it changes between releases; the review page shows which Apple Music album each one came from.
- Search has two tabs: Library (first, and where search always opens) and YouTube. The switch stays up while you type, so a search that finds nothing in your library can move to YouTube with one tap.

## 1.3.1 (13 December 2026)

### ReplayGain scanner

Library health has a new ReplayGain card. Measure and tag works out each FLAC's loudness on the phone, the way ReplayGain 2.0 does (EBU R128, aiming at -18 LUFS), and writes the track and album gain and peak into the file. Only those tags are written; the music itself is untouched, and the safe write flow is used as for every tag edit.

- **Once only.** Every measurement is remembered, so the first run does the whole library and later runs only do songs added since.
- **Albums stay even.** A new song on an album that already has album gain takes that album gain, so the rest of the album isn't changed.
- **Stop any time.** It shows progress and how many songs are tagged, and the next run carries on from where it stopped.
- Writing tags no longer throws away a song's sound quality result: the check only looks at the audio, which hasn't changed.

### Lyrics not needed

Songs that need no lyrics (instrumentals and the like) can be marked in Library health. In No lyrics or Lyrics without timing, select songs and tap Not needed. They move to a new Lyrics not needed row and stop counting against the health score. Needs lyrics in that row undoes it. The marks are kept in the backup.

### Motion art shows sooner

- The first time a song with motion art plays, the clip now streams straight away and is saved to the phone in the background. Before, nothing showed until the whole clip had downloaded.
- The song's own clip and its album's clip are looked up at the same time instead of one after the other, and the lookup is reused for the download instead of being asked again.
- A clip that is downloading in the background no longer holds up the player.
- Saved clips are found on the phone once per run instead of every time they're painted, and saved Apple clips are opened as what they are rather than the video player trying each format in turn.

### Find genres for songs without one

Library health > Tags > No genre has a new Find genres online row (and a Find genre button when songs are selected). It looks each song up in Apple Music, by its ISRC when the file has one and otherwise by artist and title, and takes only the genre; no other tag is touched. A song Apple Music doesn't have takes the genre found for another song on the same album. The run shows its progress and Stop keeps what it found so far.

Nothing is written until you check the results. The Genres found page lists each song with its genre and how it was matched (exact recording, same artist and title, or same album). Tap a genre to change it, from Apple's other genres for that song, the genres already in your library, or by typing; it can apply to the whole album. Untick any you don't want, then Save. Songs with no match are listed separately and open the tag editor.

### Performance history

The Performance page (Settings > About) now keeps a history by day, like the phone's screen time page. Choose Day, Week or Month and move back with the arrows.

- **Day:** a bar for each hour.
- **Week:** a bar for each day, with a dashed line for the average.
- **Month:** a calendar where each day is shaded by how much it was used.
- **Tap a day** in the week or month to open it.
- **Time and Battery switch** the chart between time JM Player was running (on screen in blue, in the background in teal) and how far the battery fell meanwhile.
- **Totals for the shown period:** time on screen and in the background, the battery each took, processor time and the most memory used. Week and month show the daily average at the top.

The history is kept on the phone for 400 days. It is updated when you switch to or away from the app, at each song change, when the player closes, and every half minute while the page is open; there's no timer otherwise. The figures for the current run are still there, now headed "this run".

### Motion art tools: search only

The Motion art pages in Library health now only search and show. An album's page still lists every release of it in Apple Music, says which have motion art and plays a preview, but nothing is saved or used for your library.

- Use for this album and Go back to automatic are gone.
- Look in other releases (the run over every album) is gone.
- Clips that 1.3.0 took from another release, or that were picked by hand, are deleted from the phone the first time 1.3.1 starts. Those albums go back to the player's own check, which only ever saves the clip of the release your album tag names.

The daily motion art check and the check on play are unchanged.

## 1.3.0 (13 December 2026)

The first release of the 1.3 series.

### What runs in the background

- While music plays: the player, which writes waiting tag edits at each song change and checks an album's motion art at most once a week.
- Once a day, only on Wi-Fi while charging: the motion art check for albums that are due.
- Once a week, only if weekly backup is on: the backup.
- While the app is open: the Bluetooth codec and output device watchers (for the output picker and EQ per device).
- Everything else (sound quality check, library scan, lyrics fetching, motion art tools, Performance page, update check) runs only when you open or tap it.

### Motion art tools in Library health

Some songs have motion art in Apple Music, just not on the release your album tag names: it is often on the deluxe, the remaster or the single. Library health has a new Motion art card for this.

- **Albums with and without motion art**, each with its state: Motion art, From another release, You picked, None on this release, None anywhere, or Not checked yet. Search by album or artist.
- **Why it has none.** Open an album and the page says in plain words what happened: Apple Music has no release by that name, or it has one but without motion art, and how many other releases of the song do have a clip. If the file has an ISRC tag (the code for one exact recording), releases with that same recording are marked.
- **Pick it yourself.** The same page lists every release the song is on, with its cover, year, type (album, deluxe or remaster, single, EP, live, remixes, compilation) and a Motion art or Still cover label. Tap one with motion art to preview it, then Use for this album. A live album, remix or compilation warns that its clip may not match your recording. Go back to automatic undoes a pick.
- **Look in other releases** goes through every album without motion art and uses a clip from the same song's album, deluxe, single or EP where there is one. It never picks a live album, remix or compilation by itself. It shows its progress and can be stopped.

Your tags are never changed: the choice is kept in the app's motion art list, and the weekly check leaves a chosen clip alone. Lookups use the phone's country catalogue first and the US one when nothing is found there. Nothing runs unless you open these pages or tap Look in other releases.

### Replay no longer crashes

Tapping a Replay card ("Your listening experience") closed the app since 1.2.2. The music-note logo that replaced BitChord's mark in 1.2.2 had a typo that left Android with no shape to draw, and the Replay story crashes when it draws the logo in its corner. The logo is fixed, which also covers the other places it appears (the year Replay, share pictures, lyrics cards), and a new test checks every icon file so a mistake like this stops the build instead of reaching the phone.

### Lyrics really go into the file now

Embedding lyrics into the song that was playing often never happened. A change that needs the whole file rewritten (long lyrics, a bigger cover) waits until that song stops playing, and only the open app's screen was checking for that. With the app in the background the write waited for good, while the app still showed the lyrics from its own copy. Now the player writes waiting changes as soon as the next song starts or playback stops, even with the app closed, and a change left over from before goes in at the next song change.

Lyrics are also written to UNSYNCEDLYRICS as well as LYRICS, because some tag editors (Mp3tag among them) only look there. New FLAC writes leave 16 KB of room for later edits instead of 4 KB, so more edits fit without waiting.

### Song info shows the file's own details

Song info in the song menu used to ask YouTube, so a song on the phone showed "Not available" everywhere while Tags had the details. For a song on the phone it now reads the file: album, album artist, genre, year, track, disc and composer (the same tags the tag editor shows), then the format, bit depth and sample rate, bitrate, length, size, its sound quality result if it has been checked, what lyrics the file holds, the size of its cover, and its folder.

### Embed .lrc files shows its progress

The screen has the new look: a card with a ring that fills as songs are written, the song being written and "Embedding 12 of 80", an Options card for replacing synced lyrics already in the file, and every song with its cover and a state that changes as it goes (Queued, a spinner, Saved, Waiting, Failed). At the end it stays open with a summary instead of closing.

### Spectrogram only when asked

A song's sound quality page no longer draws the spectrogram by itself. Tap Show spectrogram when you want it; it reads the whole song, which takes a few seconds of processor time.

### Performance page

Settings > About > Performance shows what JM Player itself uses: memory now, the highest seen, and how it splits between app data and audio and images; processor time since the app started, on screen and in the background, with the share of one core; and how far the phone's battery fell while JM Player was running, on screen and in the background, with a button to Android's own battery page for the app.

It costs nothing worth measuring. There is no timer and no service: the figures are read when you switch to or away from the app, and every two seconds only while the page is open. When JM Player isn't running nothing is measured. Android keeps the battery use of each app to its own battery screen, so the page shows the phone's battery drop while JM Player ran, which includes the screen and other apps.

### Faster and leaner

- The library health check and the duplicate finder rescan much faster: a file whose size and date haven't changed keeps the tags read last time, and four files are read at once.
- Fetched lyrics are read from storage once, in the background, instead of on the main thread at every app start, and saving or embedding one no longer re-reads every other one (embedding all of them was slowing down as the list grew).
- The code that tracks which song is playing for tag writes, and the code that reads lyrics out of a file, were each in several places and are now one.

### Sound quality check

The library health check can now look at the sound inside each file, the way Fakin' The Funk does. Fakin' The Funk is closed source, so this is JM Player's own version of its method: it decodes a dozen short stretches across each song and looks for the hard edge an MP3 or AAC leaves when it throws the top frequencies away. It finds:

- FLACs made from an MP3 or AAC, with the bitrate they most likely came from (a cut at 16 kHz is about 128 kbps)
- FLACs maybe made from a 320 kbps file (cut at 19.5 to 20.5 kHz). Some masters are cut there on purpose, so these are a separate, softer list
- Hi-res files (88.2 kHz and up) made from CD quality: nothing above 22 kHz
- 24-bit files with only 16 bits used
- MP3s and other lossy files cut lower than their bitrate says
- Files that can't be read to the end

Start it from Library health > Sound quality > Check sound quality. It runs in the background, two songs at a time, and keeps its results, so next time only new or changed songs are checked. Opening a song shows the verdict in plain words, its format, rate and bit depth, where its sound stops, the averaged spectrum with the cut-off marked, and a spectrogram.

### Library health, duplicates and fetched lyrics redesigned

The three screens now look like the rest of the app's best parts and like Apple Music: a large title that shrinks into the bar as you scroll, grouped rounded cards, coloured icons, artwork on every song, and pages that slide in and out.

- **Library health** opens on a health score ring and the number of songs, then every check grouped into Sound quality, Lyrics, Artwork and Tags with how many songs it finds (a green None when it finds nothing). A check opens its songs, with a search box for title, artist, album, folder or genre. Tap Select (or hold a song) to pick several; Edit tags, Fetch lyrics and Fetch covers slide up from the bottom. The old way of combining two checks with Any or All is gone; open one check and search within it instead.
- **Duplicates** shows how many songs are saved more than once and how much space the extra copies take. Each song is a card with every copy's format, bit depth, rate, size, folder and sound quality, and the best copy has a star. Keep the best, delete the rest asks once for the whole group; deleted copies fold away.
- **Fetched lyrics** shows each song's cover, what kind of lyrics were fetched, and what the file holds now. Tapping one opens Compare lyrics.

### Compare lyrics before embedding

Compare lyrics puts the lyrics in the file and the fetched ones side by side, lined up by time (or line by line when there's no timing), with the lines that differ highlighted. Above them: what kind of timing each has, how many lines, how many of the words match, and whether the fetched ones have better timing. You can also view just one side. Then Keep current or Use fetched; when the file has no lyrics, Add to file or Discard. Embed fetched lyrics in the song menu opens the same page.

## 1.2.3 (13 December 2026)

### Android Auto, local only (Phase 7)

The car's browse menu now lists Folders, Playlists, Albums, Artists and Saved queues, all from the phone. The YouTube sections (Quick picks, Recents, Liked, the sign-in prompt and More) are gone, and JM Player no longer loads the YouTube home feed when the car connects.

- Folders, Albums and Artists match the Library's tabs, and only cover your chosen music folders.
- Playlists include Liked, auto and rule playlists. Songs whose file is gone are left out.
- Saved queues lists every queue except the one playing. Picking a song in one carries on that queue from that song, rather than making a copy.
- Starting a list from the car now keeps the queue that was playing as a saved queue, the same as a tap in the app does. Before this, a queue replaced from the car lost its latest position.
- Search in the car, typed or spoken ("play ... on JM Player"), looks through the phone's songs only.

The synced lyric line in place of the artist name works as before. Android Auto only shows apps from the Play Store until you turn on Unknown sources once in Android Auto's developer settings.

## 1.2.2 (13 December 2026)

### Motion art, covers and Download for offline (Phase 6)

Settings > Online and artwork > Use the internet is the one switch for everything JM Player fetches: lyrics, motion art and covers. It can be set to Wi-Fi only. When it's off nothing is fetched, but what was saved before still shows. If you already had JM Player installed it starts switched on, so your lyrics keep coming; a fresh install starts with it off.

Motion art now works for the songs on your phone, not just YouTube pages, and it's kept for good in `JM Player/Cache/Motion art`. Each album gets one clip file named after the album, and a song only gets its own file when there's a clip made for that song alone. Identical clips are kept once. Once a clip is saved it plays with no internet. Apple Music is asked first, then Tidal, then the community clips; Spotify isn't asked any more.

Saved clips are checked for newer versions: when a song plays and its album was last checked over a week ago, and once a day in the background while the phone is charging on Wi-Fi. Albums with no clip yet are checked again too. A new clip only replaces the old one after it has fully downloaded. Without motion art the player keeps its moving colour background, and like before the clip pauses whenever the app isn't on screen.

Download for offline (Settings > Online and artwork) goes through the whole library on Wi-Fi in one go. It saves motion art for albums that have none, a `cover.jpg` for album folders whose songs have no cover at all, and lyrics for songs without timed lyrics of their own. Anything already saved is skipped, and it stops by itself if Wi-Fi drops. Fetched lyrics go to Fetched lyrics for checking; nothing is written into a song file. Small covers that are already in the songs are still upgraded from the health check, where you see them before they're saved.

The backup now includes the list of which motion art clip goes with which album (under "Kept lyrics and motion art list"). The clips themselves stay in their folder.

### Settings, rearranged

Settings is reorganised into pages that each hold a few named groups, with nothing left on its own:

- Sound: Output, Volume (loudness, ReplayGain), Effects (EQ, spatial audio, skip silence)
- Playback: Song transitions (crossfade, Automix), Controls (headset buttons, swipe, sleep timer fade, stop on close), Queues
- Now Playing: Player screen, Lyrics
- Appearance: Theme and language, Motion and effects (glass, animation, blur, high refresh rate)
- Library: Music on this phone, Library tools
- Online and artwork: Internet use, Artwork
- Backup and data: Replay, Backup and restore
- About: Check for updates, Export crash logs, the version

The song cache settings are gone: they were only for songs streamed from YouTube. Clear image cache moved to Artwork. Rows for features JM Player removed (Spotify Canvas, AutoPlay's don't-repeat, YouTube version alignment) are hidden.

### JM Player everywhere

The app no longer calls itself BitChord. Replay says "JM Player listener", share cards and Replay posters carry the JM Player name and music note, shared images and videos go to `Pictures/JM Player` and `Movies/JM Player`, and every message that said BitChord now says JM Player. The Settings footer shows JM Player's version and links to BitChord, which JM Player is built on.

### Fixes

Genre playlists left over from before 1.2.1 are no longer deleted when the app starts. They're still not made any more; delete the old ones by hand from Library > Playlists. (1.2.1 closed itself on launch on the owner's phone, and the automatic delete was the one 1.2.1 change that ran at every start, so it's out while the crash is looked into.)

Lyrics you embed for the song that's playing are now marked as embedded only once they're really in the file. Before, if the delayed write failed, they showed as embedded but never reached the FLAC. A failed write is now kept, tried again at the next song, and you get a message saying why.

If the app crashes, a copy of the crash log is also saved in Download/JM Player crash logs (when All files access is on), so it can be found even if the app won't open.

## 1.2.1 (13 December 2026)

The Library page had two search buttons: the main search and the "search this list" button that album and folder pages have. On the Library both did the same job, so only the main one is left there. Album and folder pages keep theirs.

Import data (JSON) and Restore a backup now open the file first and list what's in it, each part with a tick box and a count: listening history (Replay's listen time and top songs, artists and albums), playlists, saved queues, play counts, playlist pins and Library order, settings and kept lyrics. Only the ticked parts are brought back. Everything else on the phone stays as it is, so you can take just the listening history from an old backup and keep your current playlists.

Genre playlists are gone. They're no longer made, and the ones already on the phone are deleted the first time this version starts. Rule playlists can still collect a genre if you want one.

You can now select several songs on the Library and folder pages. Hold a song to start, tap others to add them, or use Select all. The bar at the top then offers Edit tags, Delete (it asks first, listing the files), and under ⋯: Play next, Add to a queue and Add to playlist (tick existing playlists or name a new one). Holding an album, artist or playlist still opens its menu, and the ⋮ on a song row still opens the song menu.

## 1.2.0 (13 December 2026)

This is Phase 5: lyrics and library tools. It's a bigger release, so the version moves to 1.2.

Lyrics now follow a fixed order. If online lyrics are on, word-by-word lyrics are looked for first. If there are none, the song's own lyrics win: the ones inside the FLAC, or an `.lrc` file with the same name next to it (`Song.lrc` beside `Song.flac`). Line-timed lyrics from online come last, only for songs with none of their own. Word-by-word lyrics, once found, are kept on the phone, so they still play in sync with no internet next time.

Nothing fetched goes into a song file by itself. When lyrics have been found for a song, its menu shows Embed fetched lyrics: you see the lines first, and a warning if the file already has lyrics that would be replaced. Settings > Local music > Fetched lyrics lists everything fetched but not yet embedded, so you can check them in one sitting, embed or discard each, or Embed all.

Embed .lrc files, in the same place, finds every `.lrc` sitting next to a FLAC and shows what it would do before writing anything: how many songs get lyrics for the first time, how many have untimed lyrics that would be replaced, and how many already have timed lyrics (left alone unless you tick the box).

Edit lyrics, in the menu of any FLAC, is a lyrics editor. Paste or type the words, then open Timing, play the song and tap the big button as each line starts. Undo, -3 s and tapping a line to redo from there help when you miss one. Save writes the lyrics into the file.

Edit tags, also in the song menu, changes title, artist, album artist, album, genre, year, track number and the cover. The cover can come from an image on the phone or be found online. Selecting several songs in the health check edits them together: fields that differ between the songs are left alone unless you type in them, and you see a summary of the change before it's written.

The Library health check (Settings > Local music) reads every song and lists what needs fixing. Each check is a chip you switch on: no lyrics, lyrics without timing, no cover, a cover under 300, 500 or 1000 px, no artist, album, genre, year or track number, no ReplayGain, and possible duplicates. Several checks can match any or all, and the list can be narrowed to a folder, artist, album or genre (for example the Rock folder plus no lyrics). Tap a song to edit its tags, or select many and edit them together, fetch their lyrics (they go to Fetched lyrics for checking) or fetch their covers (you tick the right ones before they're saved).

The Duplicate finder lists songs saved more than once: the same title and artist with lengths within three seconds, with a note when the file names match too. Each group shows every copy's format, bit depth, sample rate, size, length and folder, marks the best copy (lossless first, then the highest bit depth), and deletes a copy only after you confirm.

Every change to a song file is written to a temporary copy first and checked: the tags read back as asked and the audio is byte-for-byte the same. Only then does it go into the song's own file, with a backup kept until a second check passes. FLAC files keep spare room for tags, and when the change fits there, only that part of the file is rewritten. If the song is playing and the change needs the whole file rewritten (a big new cover, for example), it waits and is written when the song stops playing. Songs keep their place in queues and playlists after an edit.

The full backup now includes the lyrics kept on the phone.

When the music goes to Bluetooth headphones or a speaker, the audio output picker (the button under the volume bar in the player) now says which codec the phone is using, after "Playing": SBC, AAC, aptX, aptX HD, LDAC and so on, with the sample rate and bit depth, and LDAC's quality mode. LE Audio devices show LC3. Android tells apps the codec when the headphones connect or the codec changes, so if they were already connected before JM Player started, the line may say the codec isn't shared yet until you reconnect them. Apps can't switch the codec themselves (Android keeps that for system apps), so tapping the line opens Developer options, where the phone's own Bluetooth audio codec setting is. Which codecs are on offer depends on your headphones.

## 1.1.2 (13 December 2026)

Playlists can now come in and go out as M3U files. In Library > Playlists, Import playlist (M3U) reads a `.m3u` or `.m3u8` from Musicolet, a PC or another player and finds each song on your phone: by its path first, then its file name, then title, artist and length. Before anything is saved you get a report of what it found, what it wasn't sure about (tick the ones it got right) and what isn't on the phone. Export playlists (M3U) asks which playlists you want, all ticked to start with, then writes each one as a `.m3u8` into a folder you pick.

Long-press a folder, artist or album in Library and Make a playlist from this turns it into a playlist.

Four kinds of playlist now look after themselves: Recently added (the newest 100), Most played (the top 100), Never played, and one per genre with at least three songs. They're rebuilt when the app starts and when you refresh the Library. Delete one and it stays deleted. Play counts start from this version, since Musicolet's can't be read.

Rule playlists, also under Library > Playlists, are built from a folder, a genre, an artist or a range of years, or any mix of them. Everything in `Music/Phonk` and its subfolders is one rule; Rock songs from before 2000 is another. New songs that fit join when you refresh.

If you move or rename songs with a file manager or from a PC, refreshing the Library now finds them in their new place and fixes every playlist they were in, keeping their play counts. Re-link moved songs in the Playlists tab does the same on its own and tells you how many it fixed. It only changes songs it's sure about.

Settings has a full backup now. Back up everything saves one `.zip` with your playlists (as `.m3u8` files other players can open), saved queues, play counts, rule playlists, listening history and settings, all readable on a computer and none of it encrypted. Restore a backup puts it all back and matches the playlists to the songs on whichever phone you restore on. Weekly backup writes `JMPlayer-backup.zip` into a folder you choose once a week, replacing last week's copy.

In light mode the Queues tab was hard to read: light text on pale menus and a dark title over the dark artwork. The Queues tab now always uses the dark colours, as the player does, and the rest of the app stays light.

Songs with a white or very light cover were hard to read in the player and the Queues tab, because the white text sat on an almost white background. The background now darkens more the lighter the cover is, enough to read the text. Dark covers look the same as before.

The Queues tab had an empty band at the top. The queue name now sits level with the account button, and the button that finds the playing song moved beside the search box, so the list starts higher.

Upgrade quality is gone from the song menu for YouTube songs. It looked for a better copy on the streaming services JM Player removed, so tapping it did nothing.

Library opens on Songs again when you start the app, where 1.1.1 reopened it on whichever tab you had last. While the app is open it still stays on the tab you were using.

None of this had been tried on a phone when 1.1.2 was published, so treat the playlist and backup tools as new.

## 1.1.1 (13 December 2026)

The Playing tab is gone. It was the same player as the pop-up one, drawn a little differently, so the app had two versions of one screen. Now there are two tabs, Queues and Library, and the player is the pop-up you get from the mini player at the bottom. When you open the app and something was playing before, it starts with the player already up; swipe it down and the Queues tab is underneath. With nothing played before, it opens on Library.

The listening history button is gone from the top of Library, because it only works with a YouTube sign-in.

Searching inside the player's queue no longer pushes the play and pause controls up above the keyboard. They hide while you search and come back when you close it.

Playing a song from a queue that isn't the playing one, in the Queues tab, switches over in one go. Before, the old queue showed for a moment under the new queue's name and then jumped.

The sort you pick in Library now sticks and covers every tab. Date added or date modified orders folders, artists and albums by their newest song, and the name sorts order them by name, where before only the Songs list followed the sort and the rest stayed A to Z. Library also reopens on whichever tab you had open last.

Songs on a YouTube artist page that aren't on your phone should start sooner. The app now asks YouTube for the song as soon as you tap it, while the queue is still being set up, and the check for a copy on your phone no longer waits for a fresh scan of your library. I couldn't time this against YouTube from where it was built, so it needs checking on the phone.

New app icon: a black music note on white.

## 1.1.0 (12 December 2026)

The first release of the 1.1 series, and the biggest one so far. It collects every fix and change made after 1.0.15 into one update.

There are now three tabs: Playing, Queues and Library. Playing is the full player drawn as an ordinary tab, so tapping it slides across like the others instead of rising from the bottom (the pop-up still happens when you tap the mini player on another tab). You can also swipe left or right, on the page or on the top bar, to move between tabs. The app opens on Playing if something was playing when you last closed it, and on Library otherwise.

Folders and Library are one tab now. It opens with your Replay cards, then Play and Shuffle for the whole library, then Folders, Songs, Artists, Albums and Playlists. The big folder picture that took up half the screen is gone. Every folder you open gets its own Songs, Artists and Albums tabs, and an artist or album inside a folder lists only that folder's songs. Search and listening history sit in the top bar. So does a new refresh button, which makes Android re-read any file whose tags you changed in another app, picks up new files and drops deleted ones, so you no longer have to close the app to see a tag edit.

The Queues tab opens on the queue that's playing, over the same colours as the player, with a small cover beside each song. Tap the queue's name to switch to another queue from a dropdown. A pulsing play button on the right of the title row jumps to the song that's playing. Queue settings have moved to Settings.

Every song's menu is the same wherever you open it (Playing, the player's queue, Queues, Library, a folder, search). On top of BitChord's own options it has Stop after this song, Add to a queue (the playing one or a saved one), Share file and Delete file, plus rename, move, copy and file details.

Tapping a search result plays that song straight away, slotted in after the song that was playing. The rest of your queue stays as it was and carries on afterwards.

On a YouTube artist or album page, a song you already have on the phone plays your file instead of YouTube's lower-quality stream. A song counts as yours when the title matches (ignoring brackets, punctuation and capitals), at least one artist is shared, and the lengths are within 4 seconds. Songs you don't have still play from YouTube. Artist pages also end with an On this phone section listing every song by that artist on your phone, with Play and Shuffle to queue them all.

Covers in the player and on page headers are read straight from the song file (or a cover.jpg in its folder) at full resolution, instead of Android's shrunk copy, and the player draws them at 1600px. Lists keep the small copy so scrolling stays smooth.

The notification shows a plain music note instead of the BitChord logo.

It also fixes a crash in 1.0.15 when you tapped the Search button on Library or Folders.

From here on, versions go 1.1.1, 1.1.2 and so on.

## 1.0.15 (12 December 2026)

A small fix to 1.0.14: closing the player's queue now closes its search panel too.

## 1.0.14 (12 December 2026)

The main tabs arrived: Now Playing, Queues, Folders and Library, with a Search button on Library and Folders instead of a Search tab.

The Queues tab lists all your queues. You can open one to look through it, search it, drag songs around, move them or remove them, without switching playback to it.

Queue search works like Musicolet's. Tap a result and the queue scrolls to that song and highlights it; nothing starts playing. The same search is in the player's own queue view.

Songs can now be renamed, moved, copied or deleted, and you can see a file's details. These need Android's All files access. A copy is checked before the original is touched, and leftovers are cleaned up. Delete file is also in the player's menu. Queues and playlists follow a file when it's moved or renamed, and drop it when it's deleted.

## 1.0.13 (12 December 2026)

Every folder, album or playlist you play now gets its own saved queue, up to 20 of them. Starting a new one keeps the old one with its order and where you were in it, and the Queues sheet in the player's menu switches between them.

The player's menu has A-B repeat. Set point A, then point B, and that stretch repeats until you stop it. Tapping the lyric line being sung repeats just that line; tap it again to stop. Both keep working with the screen off and end when another song starts.

The sleep timer can now stop after a set number of songs, as well as after this song or after a set time. The last few seconds fade out even with crossfade off.

Headset button presses are counted: one press plays or pauses, two skip to the next song, three go back, four or more fast-forward, and holding the button fast-forwards. Each one can be changed in Settings, Playback, Headset buttons.

## 1.0.12 (12 December 2026)

Playing a folder, album or playlist now puts every song in it in the queue, instead of BitChord's 25-song window. Songs you've already played stay in the queue, and the whole queue is saved for the next time you open the app. Queue rows have Move to play next and Move to end of queue, and the player's menu has Save queue as playlist.

## 1.0.11 (12 December 2026)

You can now choose which folders count as your library, in Settings, Local Music, Music folders. Only songs inside them are scanned and shown, so WhatsApp audio and call recordings stay out. With no folders chosen, every audio folder counts, as before.

Output now defaults to 32-bit float on wired headphones and USB DACs (the phone speaker stays at 16-bit). ReplayGain reads the track and album gain tags in FLAC files; turn it on in Settings, Playback, with Off, Track or Album.

Each output (phone speaker, each pair of headphones, the car, a USB DAC) now keeps its own equaliser settings, and switches to them when you change output. The Equaliser page names the output you're editing.

## 1.0.10 (12 December 2026)

Removed the parts of BitChord I don't use: the TV and Wear OS apps, the web and backend code, Google Drive backup, Chromecast and SMB network shares. The app no longer offers to open YouTube links, Listen Together invites or shared text. None of this comes back when BitChord updates are merged in.

## 1.0.9 (12 December 2026)

The app is offline first. It opens on your Local Music, shown as folders, and search only looks through songs on the phone. AutoPlay, Start radio, the YouTube home feed and the welcome pages are switched off, and settings for features that are gone are hidden.

## 1.0.6 (12 December 2026)

The first JM Player release. It's BitChord 1.10.1 under a new name and app ID (com.jmplayer.app), with my JM logo as the icon, so it installs alongside BitChord instead of replacing it.

Crashes and errors are saved on the phone, and Settings has Export crash logs to send them on. Check for updates is a button in Settings and only looks when you tap it. Each week a GitHub workflow checks for a new BitChord release and merges it in, but only if it builds; if it doesn't, it opens a pull request and leaves the app alone.
