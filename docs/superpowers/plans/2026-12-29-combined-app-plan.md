# Combined Spicy Remote app Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One public repo whose GitHub Action builds a phone APK (watch support + Spotify on other devices) and its watch APK.

**Architecture:** Clone spicy-lyrics-wearos `main`, merge spicy-remote `main` (cfaac84) with a real merge commit, then add a `remote` build type to both modules and one workflow.

**Tech Stack:** Kotlin, Compose, Gradle, GitHub Actions.

**Spec:** `/Users/maaren/spicy-remote/2026-12-29-combined-app-design.md`

## Global Constraints

- Repo: `SSoggyTacoMan/spicy-lyrics-android`, public. Local clone: `/Users/maaren/spicy-lyrics-android`.
- spicy-remote and spicy-lyrics-wearos are never written to.
- Phone and watch `applicationId`: `com.tx24.spicyplayer.next.remote`, same signing key (`~/.spicy-remote/release.p12`, password in `~/.spicy-remote/password`).
- App name `Spicy Remote`; redirect `spicyremote://callback`; `versionCode = 33`, `versionName = "0.21.0"` in both modules.
- `remote` build type: `SELF_UPDATE` false, `USAGE_STATS` false, Sentry as in release.
- No password, key or token is printed or committed.

## Review Focus

1. Spotify playing on the Mac, lyrics on screen, watch opened: watch shows that song, not nothing.
2. Phone's own Spotify playing while also connected to the Web API: one song shown, no flicker between the two sessions.
3. Watch play/pause/next while the phone follows the Mac: the Mac responds.
4. Spotify never set up: watch and phone behave exactly as the watch fork did.
5. A Spotify access or refresh token never appears in a Sentry breadcrumb, log or event.

---

### Task 1: Merge the two histories

**Files:** new clone; conflicts in `app/build.gradle.kts`, `MainActivity.kt`, `playback/NowPlayingSession.kt`, `ui/nowplaying/CompactNowPlayingHeader.kt`, `ui/settings/SettingsScreen.kt`, `test/.../PlayingOnLineTest.kt`, `docs/settings.md`, `.github/workflows/android-{ci,release}.yml`.

**Interfaces:** Produces one app where `ExternalPlaybackState.playingOn: PlayingOn?` is the only device-line input.

- [ ] Clone `SSoggyTacoMan/spicy-lyrics-wearos` to the local path, fetch spicy-remote `main`, `git merge --no-ff`.
- [ ] Resolve. Rules:
  - Both features stay. Where both changed the same behaviour, the watch fork's structure wins and Spotify code plugs into it.
  - Device line: keep `PlayingOnLine.kt` and the `showPlayingOn` setting; feed it the Web API device name when the source is our bridge session. Delete spicy-remote's `PlayingOn.kt`, `PlayingOnPosition` and its test. **This drops the "by the timeline" placement.**
  - Workflows: delete both (Task 3 replaces them).
- [ ] Add test `theBridgeSessionsDeviceIsNamedOnTheDeviceLine`: connected link with device `"Living Room MacBook Air"` and our package as source gives `playingOn` with that name; another source package keeps the route's device.
- [ ] Add tests for Review Focus 2, 3 and 5: with the phone's Spotify and our bridge session both active, one stays chosen across repeated updates; a watch `PLAY_PAUSE`/next command on the bridge session reaches `SpotifyApi`; a logged API failure and a Sentry breadcrumb contain neither the test access token nor the refresh token. Expected: PASS.
- [ ] Run `./gradlew --continue testDebugUnitTest :core:test :wearproto:test lintDebug :wear:lintDebug assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] Commit the merge.

### Task 2: `remote` build type for phone and watch

**Files:** Modify `app/build.gradle.kts`, `wear/build.gradle.kts`, `tools/validate_release_version.py` only if it rejects the new version.

**Interfaces:** Produces `./gradlew assembleRemote` → `app/build/outputs/apk/remote/app-remote.apk`, `wear/build/outputs/apk/remote/wear-remote.apk`.

- [ ] Run `./gradlew :wear:assembleRemote`. Expected: FAIL, task not found.
- [ ] Add `remote` (initWith release, suffix `.remote`, versionNameSuffix `-remote`, release signing) to both; watch also `DEMO` false.
- [ ] Run `./gradlew assembleRemote`; `aapt2 dump badging` on both. Expected: same package name and versionCode 33; `apksigner verify --print-certs` shows the same digest.
- [ ] Run the two tests for Review Focus 1 and 4 added here: the watch feed publishes a song whose source package is our own; with no Client ID it publishes what it did before. Expected: PASS.
- [ ] Commit.

### Task 3: One workflow, new repo, green build

**Files:** Create `.github/workflows/build.yml`.

**Interfaces:** Consumes Task 2 outputs. Produces artifact `spicy-remote-apks` with `spicy-remote-phone.apk.enc` and `spicy-remote-watch.apk.enc`.

- [ ] Write the workflow from spicy-remote's `remote-apk.yml`: job `checks` (command from Task 1 minus `assembleDebug`), job `apk` (`assembleRemote`, check both package names and equal cert digest, keep the no-Spotify-SDK check, encrypt both with the store password as now).
- [ ] Create the public repo, set the four `ANDROID_RELEASE_*` secrets by piping from `~/.spicy-remote/` (no values on the command line), copy variable `SPOTIFY_CLIENT_ID`.
- [ ] Push `main` with both histories. Expected: workflow green, artifact holds two files.
- [ ] Download and decrypt the artifact; repeat the Task 2 badging and cert checks on it.

### Task 4: Say what this repo is

**Files:** Modify `README.md`; move spec and this plan to `docs/superpowers/`.

- [ ] README top: what the two APKs are, how to get and decrypt them, how to install on phone and watch (uninstall the old watch app first), and that the watch follows another device only while the phone's lyrics are on screen.
- [ ] Run `./gradlew testDebugUnitTest` (includes `PublicDocsTest`). Expected: PASS. Commit and push.

## Left for Maaren

Install both on the real phone and watch; check Review Focus 1–3.
