# JM Player changelog

JM Player is my personal, offline-first fork of BitChord 1.10.1. Releases up to 1.1.0 came out on 12 December 2026; 1.1.1 and 1.1.2 followed on 13 December. The missing numbers (1.0.1 to 1.0.5, 1.0.7 and 1.0.8) were builds that failed or were never published, so there was nothing to install for them.

## Next release

When the music goes to Bluetooth headphones or a speaker, the audio output picker (the button under the volume bar in the player) now says which codec the phone is using, after "Playing": SBC, AAC, aptX, aptX HD, LDAC and so on, with the sample rate and bit depth, and LDAC's quality mode. LE Audio devices show LC3. Android tells apps the codec when the headphones connect or the codec changes, so if they were already connected before JM Player started, the line may say the codec isn't shared yet until you reconnect them. Apps can't switch the codec themselves (Android keeps that for system apps), so tapping the line opens Developer options, where the phone's own Bluetooth audio codec setting is. Which codecs are on offer depends on your headphones.

## 1.1.2 (13 December 2026)

Playlists can now come in and go out as M3U files. In Library > Playlists, Import playlist (M3U) reads a `.m3u` or `.m3u8` from Musicolet, a PC or another player and finds each song on your phone: by its path first, then its file name, then title, artist and length. Before anything is saved you get a report of what it found, what it wasn't sure about (tick the ones it got right) and what isn't on the phone. Export playlists (M3U) asks which playlists you want, all ticked to start with, then writes each one as a `.m3u8` into a folder you pick.

Long-press a folder, artist or album in Library and Make a playlist from this turns it into a playlist.

Four kinds of playlist now look after themselves: Recently added (the newest 100), Most played (the top 100), Never played, and one per genre with at least three songs. They're rebuilt when the app starts and when you refresh the Library. Delete one and it stays deleted. Play counts start from this version, since Musicolet's can't be read.

Rule playlists, also under Library > Playlists, are built from a folder, a genre, an artist or a range of years, or any mix of them. Everything in `Music/Phonk` and its subfolders is one rule; Malayalam songs from before 2000 is another. New songs that fit join when you refresh.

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
