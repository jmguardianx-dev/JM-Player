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

## Phase 1 remaining

1. New app ID, name "JM Player" and launcher icon (JM logo), so it installs alongside BitChord.
2. Update `android.yml` to build only the phone app (drop TV and Wear OS artifacts) and publish the APK as a release asset.
3. Add the weekly upstream-sync workflow described in `SCOPE.md` (merge BitChord releases, build, open a PR on conflict).
4. Crash log capture with an Export crash logs button.
5. Manual-only Check for updates button pointing at this repo's releases.
6. Create `JM_CHANGES.md` and the test checklist file.
