# One repo, one app: Spotify remote + Wear OS

## Intent
One repository holding both of Maaren's forks of spicylyrics/mobile, with a GitHub Action
that builds the phone APK and the watch APK together.

## Goals
- Phone app with everything from spicy-lyrics-wearos plus "Spotify on other devices".
- Watch app from spicy-lyrics-wearos, paired with that phone app.
- One workflow run produces both APKs, signed with the same key.

## Non-goals
- Changing or deleting spicy-remote or spicy-lyrics-wearos.
- Anything upstream (PR #126 stays as it is).
- New features beyond "Later step".

## Approaches
- **A. One merged app (picked by Maaren).** Real git merge, conflicts resolved once. One
  phone app does everything. Cost: the two keep diverging from each other's repos.
- **B. Two apps in folders, three APKs.** No conflicts, but two phone apps, and the watch
  only works with one. Rejected.

## How
- New public repo `SSoggyTacoMan/spicy-lyrics-android` (`spicy-lyrics` is taken).
- Start from spicy-lyrics-wearos `main` (the larger side), merge spicy-remote `main`.
  Both histories stay. About 9 files conflict.
- Both fork repos added a "playing on" line: keep one.

## Builder's calls (correct any)
- Application ID `com.tx24.spicyplayer.next.remote` for phone and watch: the phone app
  installs over the current Spicy Remote and should keep its Spotify sign-in. The watch
  needs the current watch app uninstalled.
- Redirect link stays `spicyremote://callback`.
- Name on both: "Spicy Remote". versionCode above 32.
- Signing: the key in `~/.spicy-remote/`, added to the new repo's Actions secrets with
  `gh secret set`. `SPOTIFY_CLIENT_ID` copied as a repo variable.
- APKs uploaded encrypted, as spicy-remote does now (public artifacts).
- Sentry and usage stats stay as in the watch fork. Check no Spotify token reaches Sentry.
- One workflow: tests and lint for all modules, then both APKs. No watch emulator job at first.

## Later step (after the merge is green)
The watch follows the phone, and the phone only asks Spotify while its lyrics are on screen.
So the watch does not follow a Mac with the phone in a pocket. Second change: an open watch
app counts as "lyrics on screen". Needs a check on real devices: Android may limit it.

## Done when
CI green, both APKs install, watch shows the phone's song, and Spotify on other devices
works on the phone.
