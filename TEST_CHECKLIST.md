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
