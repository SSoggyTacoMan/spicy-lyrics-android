# Spicy Remote

This repository is a personal build of [Spicy Lyrics Mobile](https://github.com/spicylyrics/mobile) with one addition: its lyrics follow **Spotify playing on another device**, such as a computer, a TV or a speaker. Everything else is the original app, and problems with that belong [there](https://github.com/spicylyrics/mobile/issues). It isn't made or endorsed by Spotify or the Spicy Lyrics project.

It installs beside the original as **Spicy Remote** (`com.tx24.spicyplayer.next.remote`), with its own settings and its own notification access. It never updates itself and sends no usage stats.

## Why

Spicy reads the media session of the player on the phone. When Spotify plays on a computer, the Spotify app on the phone shows that too, but it can stop following after a while and stay on an old song. Spicy Remote asks Spotify's [Web API](https://developer.spotify.com/documentation/web-api) instead, so the Spotify app on the phone can stay closed.

## Set it up

You need Spotify Premium: Spotify asks for it from the owner of a developer app, and for its playback controls.

1. Install Spicy Remote and allow notification access. See the [install guide](install.md) if Android greys that out.
2. Open **Settings → Advanced → Spotify on other devices**.
3. If the page shows **Connect Spotify** straight away, the build brings its own Client ID: go to step 6. That only works for accounts its owner has added.
4. Tap **Open** to go to the [Spotify dashboard](https://developer.spotify.com/dashboard) and create an app. Any name works. Under **Redirect URIs**, paste the link **Copy** gives you: `spicyremote://callback`. Then save.
5. Copy the app's **Client ID** into the page. Never paste the client secret: Spicy Remote doesn't need it.
6. Tap **Connect**, sign in in the browser and tap **Agree**. You come back to the app.

Play something in Spotify on another device. The lyrics screen names that device under the artists; the **Playing On** setting can hide it.

**Other people:** an app of this kind is for personal, non-commercial use, by up to five accounts its owner adds under **User Management** in the dashboard. Everyone else makes their own app, with the same steps. Read Spotify's [developer policy](https://developer.spotify.com/policy) before you share a build: among other things it rules out combining Spotify with lyrics from another service, and visuals in time with its music.

## What to expect

- Songs, pauses, resumes and seeks on the other device show within about 3 seconds while music plays and during the first minute of a pause. After that, while it stays paused or nothing plays, it checks every 10 seconds.
- Play, pause, skip and seek in Spicy control the other device.
- Music playing on the phone itself comes first, unless the lyrics are already following another device: they stay with that one until it pauses.
- Podcasts and ads have no lyrics, so they count as nothing playing.
- Spotify ends every sign-in after 6 months. The page shows the date, and signing in again earlier starts a new 6 months.
- It only asks Spotify while the lyrics are on screen, floating window included.

## Privacy

The app talks to Spotify directly, and nothing about your account goes anywhere else.

- **It asks for two permissions:** reading what your account is playing and on which device (`user-read-playback-state`), and controlling it (`user-modify-playback-state`). It can't see your password, playlists or profile.
- **On the phone:** the Client ID and the sign-in are kept in the app's private storage. They stay out of settings backups, debug reports and logs.
- **To stop:** **Disconnect** forgets the sign-in on the phone. To take the permission back at Spotify too, remove the app at [spotify.com/account/apps](https://www.spotify.com/account/apps/).

The song itself is then looked up like any other: see [Privacy](../README.md#privacy) in the README.

## When something's wrong

The page says how the connection stands, and what to do about it.

| It says | What to do |
| --- | --- |
| **That isn't a Client ID** | Copy the 32 characters under **Client ID** on your app's page in the dashboard |
| **Waiting for Spotify**, and the browser says `INVALID_CLIENT` | The Client ID or the redirect link doesn't match the dashboard. The link must be exactly `spicyremote://callback` |
| **Not connected** | Permission was declined, or the sign-in didn't finish. Tap **Try again** |
| **Sign in again** | The 6 months are over, or the app was removed from your Spotify account |
| **Can't reach Spotify** | Check the internet. It keeps trying; the song on screen runs on until its end |
| **Paused until …** | Spotify's request limit was reached. It goes on by itself |
| **Spotify refused this account** | Add the account under **User Management**, and check that the app's owner has Premium |
| **Spotify doesn't know this Client ID** | The app was deleted from the dashboard. Disconnect, and connect with another Client ID |
| "Its controls need Spotify Premium" | Spotify refused a play, pause, skip or seek. Following the song still works |

If the lyrics follow the wrong player, look at **Player** under Settings → Advanced → More options: it should be this app's own ID while another device plays.

## How it works

`remote/` in the app module:

| File | What it does |
| --- | --- |
| `SpotifyAuth.kt` | Signing in with PKCE, without a client secret, and refreshing |
| `SpotifyApi.kt`, `SpotifyPlayback.kt` | The playback endpoints, and reading their answers |
| `RemotePoller.kt` | When to ask again |
| `RemoteCommand.kt` | What a command changes, and when an answer shows it |
| `BridgeSession.kt` | The app's own media session, filled with those answers |
| `SpotifyRemote.kt` | Ties them together while the lyrics show |
| `LinkStatus.kt` | How the connection stands, in words |

The rest of the app follows that session like any player's. [Architecture](architecture.md) has the detail. Only documented Web API endpoints are used.

## Build it

GitHub Actions checks every pull request and every push to `main`, in two jobs:

- **checks** runs the unit tests and lint, without secrets or a Client ID. Its `settings-screens` artifact has a picture of the Spotify page and of the lyrics screen's notices, in every state. When it fails, `reports` has the details.
- **apk**, once those pass, builds the signed phone and watch APKs, checks that their package name and signature match (or they would not pair) and that no Spotify SDK got in, and uploads them **encrypted** as `spicy-remote-apks`, because anyone can download a public repository's artifacts. It's skipped for pull requests from forks, which get no signing key.

It needs these in the repository's settings (Secrets and variables → Actions):

| Kind | Name | Value |
| --- | --- | --- |
| Secret | `ANDROID_RELEASE_KEYSTORE_BASE64`, `ANDROID_RELEASE_STORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS`, `ANDROID_RELEASE_KEY_PASSWORD` | The signing key, as in [Releases](releases.md#one-time-setup) |
| Variable, optional | `SPOTIFY_CLIENT_ID` | A Client ID to build in. It isn't secret, but it's readable in the APK. Without it, the page asks for one |
| Variable, optional | `SPICY_LYRICS_CLIENT_KEY` | A publishable `sl_pk_` key |

To build it yourself, set `SPOTIFY_CLIENT_ID` in `.env` or leave it out, and run `./gradlew assembleRemote`. Without the signing key those APKs are signed with your debug key.

### Install a build

```bash
R=SSoggyTacoMan/spicy-lyrics-android
gh run download -R $R -n spicy-remote-apks \
  "$(gh run list -R $R -w 'Spicy Remote APKs' -b main -s success -L 1 --json databaseId -q '.[0].databaseId')"
for app in phone watch; do
  openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -md sha256 \
    -pass file:<file with the keystore password> -in spicy-remote-$app.apk.enc -out spicy-remote-$app.apk
done
```

That's the newest build of `main`. For a pull request, put its branch after `-b`, and check that the run is of its newest commit.

Install the phone APK on the phone (`adb install -r spicy-remote-phone.apk`) and the watch APK on the watch (`adb -s <watch> install -r spicy-remote-watch.apk`). The phone app installs over an older Spicy Remote and keeps the settings and the sign-in. Uninstall an older watch app first.

### Before merging a change

1. Both jobs pass. For a pull request from a fork, push its branch to this repository under another name once you've read it, and start **Spicy Remote APKs** on that branch: only then is there an APK.
2. For a change to the Spotify page, look at the pictures in `settings-screens`.
3. Install the APK on a phone and try what changed. Release builds are shrunk, which can break what the tests can't see.

### Take in a new version of the original

```bash
git remote add upstream https://github.com/spicylyrics/mobile.git   # once
git fetch upstream && git merge upstream/main
```

If the merge brings back `android-ci.yml` or `android-release.yml`, delete them again: this repository has its own workflow (`build.yml`), and no release tags. Phone and watch share one version number, with `-remote` added.
