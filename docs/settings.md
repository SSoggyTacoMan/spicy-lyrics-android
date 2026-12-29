# Adding a setting

The settings screen lives in `ui/settings/`; its controls in `ui/components/SettingsControls.kt`.

1. **Pick its page.** The groups are This song, Lyrics (how the lyrics look and animate, text), Romanization & Translation, Scroll & Sync (delay and scrolling), Background, Now Playing (song header, cover, credits), Controls (hiding and floating buttons), Theme, Sources, Device (screen, performance, haptics) and Advanced (which holds Spotify on other devices). Keep each page to about ten rows. Only make a new group when none fits. A new group needs a `SettingsPage` entry, a row on the first page (`HomeGroups`) with a live one-line summary, a case in `PageContent`, and a placeholder in `PageSkeleton`.

   **Nested groups.** When one feature has a group of its own (about four rows or more, all about one thing, like Floating lyrics), give it a page inside its parent page instead of crowding the parent:
   - A `SettingsPage` entry with `parent = ...`.
   - A `SubPageCard { SubPageRow(page, icon, summary) }` on the parent page, with a live summary.
   - A case in `PageContent` and a placeholder in `PageSkeleton`.

   Nest at most two levels below the first page. Search lists a nested page's rows under its full path ("Device › Floating lyrics"), and hides the card itself.

   **Everyday rows first.** A page shows the rows people actually change, and folds the rest into one `MoreOptions("…")` at its end, whose summary names what's inside. Decide by the usage dashboard: a setting that around 5% or more of installs move off its default stays visible, and a new feature stays visible until there's data on it. Search shows folded rows unfolded, so a folded row needs nothing extra to be found. A page of about five rows or fewer needs no fold.
2. **Store it where it's used.**
   - How the lyrics screen looks and behaves (word motion, refresh rate, update channel): a property in `ui/settings/AppSettings.kt` (the `ui` SharedPreferences), which reads as Compose state.
   - Lookup, sources or playback: a field in `PlayerUiState` plus a view-model function that saves it.
   - Keep the logic free of Android code where possible, for the Kotlin Multiplatform move after v1.
3. **Build it from the shared controls**, never Material ones:
   - `ToggleRow` for on/off;
   - `SettingRow` with an `SpicySelect` for a choice between named options, or `SpicyMultiSelect` to pick several. From 12 options on, the menu gets a search field (`matchingOptions`), so a long list like the languages needs nothing extra;
   - `SettingRow` with an `SpicyButton` or `SpicyTextField` for actions and text;
   - `SettingRow(stacked = true)` with `SpicyBipolarSlider` for amounts.

   Wording follows Spicy Lyrics: a short label, and a one-sentence description that ends with a full stop. Keep descriptions to one line where possible. Give every row a fitting `Icons.Rounded` icon; the shared controls apply the neighbouring rows' secondary tint.
4. **Search matches rows by their label and description automatically.** When shortening an existing description, retain its old text in `searchDescription` so old searches still find the row. Anything else (a card, a note) needs wrapping in `Searchable(...)`, or search won't find it. A page's first rows go without a section title, because the page header already names them. Later groups on the same page go in `SettingsSection("Title")`.
5. **Keep the placeholder honest.** If a page gains or loses several rows, update its row count in `PageSkeleton`. If the first page's summary for that group should mention the new setting, update it too.
6. **Don't repeat what the lyrics screen already has.** For example, romanize is a button there.
7. **Check what a reset does to it.** "Reset all settings" (Advanced → Backup) puts back whatever `SettingsBackup.RESET` lists: whole stores, except the keys named there. A setting in a listed store is reset without doing anything. Something a person made or gave rather than set (a key, a font, an added source, a choice for one song, consent) belongs among the exceptions. The row asks for a second tap.

## Song changes and scrolling

- **Smooth Scrolling** (`ui.smoothScrolling`, on by default; the watch has its own, `smooth_scrolling`): the view moves on a critically damped spring that keeps its speed from line to line. Off, the phone glides on the older curve and the watch cuts to the line. It gives way to reduced motion and to animations set to None.
- **Playing On** (`ui.showPlayingOn`, on by default, on Now Playing): the line under the artists with the device the music plays on. It shows only when there is a device to name, never "this phone". A tap opens the system's output picker.

## Romanization & Translation

`RomanizationTranslationContent` in `ui/settings/TranslationSettings.kt` owns the combined page. Romanization comes first: Romanization (Replace the line / Under each line), Japanese as written (`lyrics_sources.writtenRomaji`, on by default: kyou and koohii, endings kept on their word; off spells it as said, kyō), Romanization Highlight (`ui.romanizationHighlight`: Sweep fills the row along the line, Word by word lights each word with the sung one), Animated Romanization and Translation (`ui.animatedUnderRows`, off by default: under-line rows light up like the lyrics: lifting, scaling and glowing with the sung word under Spring, moving as the line's words do under Bloom: one fill edge along the row, each piece lifting as it is sung, held ones swelling, all settling back after the line; a row with no words of its own fades up and down as a whole), Human romanizations. Translation follows: Target language, Translate automatically, Don't translate. More options holds the rest: Romanize button, Translate button, Display mode, Provider with its conditional rows (the DeepL key; the AI service address, model and key for OpenAI-compatible; the Gemini model and key; Gemini Nano's state and download), Use human translations from Genius. The per-song Lyrics language override stays in This song and quick settings. The translate button itself only shows where a translation would help (`translateButtonHelps`): not on songs known to be in the target language or a Don't translate one, judged by the per-song override, the provider's answer, or else the phone's own on-device guess (`SystemLanguageDetector`, Android 10+). That guess never becomes a translation's source language, which stays per line for mixed songs.

The languages come from `TranslationLanguages.common` in `translation/TranslationModels.kt`. Don't translate and Lyrics language offer every listed language. Target language offers only the ones the chosen provider can translate into (`TranslationLanguages.supports`). Every code, whether picked, stored or detected by a provider, goes through `languageCode`, which drops the region and maps old or alternative codes to the listed one (`fil` to `tl`, `iw` to `he`, `jw` to `jv`). New aliases go there.

Moving a row changes only where it appears. Keep its label, callback and storage key. Romanize and Romanize button remain `ui.romanize` and `ui.romanizeButton`, and Translate button is `ui.translateButton`; the display choices remain `ui.romanizationMode` and `ui.translationMode`. Human romanizations remains `lyrics_sources.humanRomanizations`; translation preferences stay in `translation`, and per-song language overrides in `song_languages`.

Settings backups include the `ui`, `lyrics_sources`, `translation` and `song_languages` stores through `SettingsBackup.STORES`. `SettingsBackupStore` validates types when restoring. DeepL and AI API keys stay in their separate device-only store (the AI address and models are backed up with `translation`); translation disclosure consent is also kept on the device. Do not migrate preferences or change backup schemas for a row move.

## Watch

Settings → Watch (`WatchPage.kt`) opens on a status card instead of a row until a watch is connected (from then on the preview below says so), wrapped in `Searchable` with the words people look for. It draws `WearBridge.state`; its wording is in `WatchStatusText.kt`, plain Kotlin with tests, and the row on the first page and the debug info take theirs from there too. A new state needs a `WatchStatus`, its words, what it offers (`WatchStatusText.actions`, the first one being what gets the watch further) and, if it's a step in setting the watch up, its `WatchStep` there, and its colour in the card. On or off lives in the `wear_bridge` store, which stays on the device and out of settings backups, as does the last watch seen.

Under it (`WatchLookRows.kt`) is a preview of the watch's screen and the watch's own settings, as the watch last told them. Rows here have a label and no description: the preview shows what they do. A setting both apps share is a `LookSetting` in `:wearproto` (`WatchLook.kt`), whose key is the watch's own preference key: add it to `LookSettings.all`, use it for the property in the watch's `WearSettings` (`by look(...)`), and give it a row here. Choices are kept with their times in the `wear_look` store, on the device. If one of the phone's own settings should suggest a value for the watch, read it in `PhoneLookDefaults` and add its key to `KEYS`, so a change to it is sent.

## Spotify on other devices

`SpotifyRemoteContent` in `ui/settings/SpotifyRemoteSettings.kt`, a page under Advanced. Its state comes from `SpotifyRemote` (`remote/`), not the view model. Every state that needs explaining is a status card: a tinted icon, a short title, one or two sentences, and buttons for what can be done. The four answers to what this is (`HowItWorks`) stand open until it's connected, then fold away. The lyrics screen's device line (`PlayingOnLine`, under the artists, the `showPlayingOn` setting) names the device, led by Spotify's mark. The words are in `RemoteLink.status` (`remote/LinkStatus.kt`), and `idleHint` beside it adds on the lyrics screen why the other devices aren't followed. A wrong Client ID says so the same way, joined to its field (`SpicyTextField`'s `notice`). `SpotifyRemotePage` draws the page for a given state, so `SpotifyRemotePageTest` goes through them all and draws each to `app/build/outputs/screens`. The Client ID and the sign-in live in the `spotify_remote` store, which backups leave out and nothing logs. Spotify's full white logo shows on this page, unaltered, at least 70 dp wide; its white icon mark leads the device line.
