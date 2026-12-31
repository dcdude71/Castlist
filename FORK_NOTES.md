# Fork notes

Handoff notes for working on this fork (on any machine, with or without Claude Code). Upstream `AGENTS.md` still applies.

## Repo setup
- Fork: `dcdude71/Castlist` (`origin`, renamed from `dcdude71/AntennaPod` in v0.9.3). Upstream: `AntennaPod/AntennaPod` (add it as `upstream`).
- All fork work is on `develop`, rebased on upstream `develop`. The old `fork-setup` and `playlists` branches are gone; their commits are on `develop`.
- App name: "Castlist" (debug: "Castlist Debug"), set in `app/build.gradle`. It was "AntennaPod Mix" up to v0.9.2. Release APKs are named `Castlist-<tag>.apk`.
- Application id: `io.github.dcdude71.castlist` (was `io.github.dcdude71.antennapodmix` up to v0.9.2), so it installs next to the official app. Icon sources: `art/castlist-icon/`.
- Version: `app/castlist-version.properties` holds `versionName` and `versionCode` (read at the end of `app/build.gradle`; upstream's values in `defaultConfig` are overridden). Bump both in a commit before tagging. Scheme: `versionCode = 4000000 + major*10000 + minor*100 + patch` (0.9.8 = 4000908, 1.0.0 = 4010000), always above upstream's 3130001 so installs keep updating. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters max) for each release.
- Store listing: `fastlane/metadata/android/en-US` (title, descriptions, icon, screenshots from `docs/images`). Upstream's `store-metadata` submodule was removed.
- F-Droid: draft recipe in `fdroid/io.github.dcdude71.castlist.yml` (free flavor, same Wear OS prebuild as AntennaPod's recipe, `UpdateCheckData` reads the version file). A local check of what F-Droid runs: apply the prebuild `sed`, `./gradlew :app:assembleFreeRelease`, then restore the two Wear OS build files.
- GitHub releases ship the **play** flavor since v0.10.2 (Wear OS link and Chromecast), plus the watch APK `Castlist-Wear-<tag>.apk`; F-Droid builds the free flavor itself. The two are signed with different keys, so users can't switch between them without reinstalling. Local release build: `:app:assemblePlayRelease :app-wearos:assemblePlayRelease` with the signing properties.
- Releases: push a `v*` tag and `.github/workflows/fork-release.yml` builds and signs the APK. The keystore and passwords are GitHub secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), so nothing needs to be copied between machines. A tag with a dash (`v0.7.0-beta.1`) is published as a GitHub pre-release; Obtainium users get it only with "Include prereleases" on.
- If a tag push doesn't start the release build (happened with v0.7.1, published from a local build), push the tag anyway, then start it by hand: GitHub → Actions → Fork Release → Run workflow, entering the tag. Or from the command line: `gh workflow run fork-release.yml -R dcdude71/Castlist -f tag=v0.7.2`. A local build needs `-PforkVersionName` and the signing properties, exactly as in the workflow.
- `local.properties` and `.idea/` are machine-specific and not committed.
- Upstream's `Checks` workflow runs on every push to `develop`; `BottomNavigationTest` is adapted to Castlist's bottom bar. Before a release, run `./gradlew checkstyle lint` plus the module tests locally, and upstream's XML formatter on layouts: `find . -wholename "*/res/layout/*.xml" | xargs java -jar android-xml-formatter.jar` (1.1.0, from github.com/ByteHamster/android-xml-formatter); it must leave no diff.
- Commit as `dcdude71 <dcdude71@users.noreply.github.com>` (set with `git config user.name/user.email` in this repo), never under a real name.

## Upstream sync 2026-12-31 (develop, after 3.13)
Rebased on upstream `develop` at 0c6697b26 (39 new commits, no new upstream release). Notes for next time:
- Upstream split `Media3PlaybackService` up: `AntennaPodForwardingPlayer`, `VolumeController`, `PlayableUtils.updateDatabaseAfterPlayback`. The fork's hooks stay in the service, except saving the speed picked in Android Auto, which is now in `AntennaPodForwardingPlayer.setNextPlaybackSpeed`.
- Upstream removed "Open podcast" (#9041). Castlist keeps it: one commit that reverts theirs.
- The watch app now has upstream's episode downloads (`wearos.download`, no playback yet) next to Castlist's playlists (`wearos.offline`). They are hidden (`SHOW_UPSTREAM_DOWNLOADS` in `WatchMenuItems.kt`) until upstream can play them on the watch.
- `strings.xml` is identical to upstream since this sync (#27). Renamed strings are overrides in `app/src/main/res/values/strings_castlist.xml`; the watch app does not use any of them.
- `:storage:database` needs `:ui:app-start-intent` for `PlaylistCatalog`; upstream dropped that dependency.

## Upstream sync 2026-12-01 (3.13)
Released in v0.11.5 (the sync branch replaced `develop` and was deleted). The fork rebased on upstream `develop` (31 new commits, incl. removal of the old `PlaybackService`, `Playable`, `RemoteMedia` and the unified audio/video player #8840), plus the 3.13.0 release-branch fixes cherry-picked with `-x` (#8884-#8892). Fork code adapted in one commit (`FeedMedia` instead of `Playable`, `PlaybackServiceStarter` without `callEvenIfRunning`, three-state `PlayerStatus`). Phone-tested 2026-12-01 (playDebug on the Pixel): playlist transitions incl. screen off and continuing into the next playlist, Next, car player (task, Next episode, ✕, Back), per-podcast skip forward (player, car, media keys), playlist widget; the release build was smoke-tested too. Not tested: watch, Android Auto. 3.13.0 obfuscates fields of app classes in release builds; fork code does not use reflection or Gson on its own classes.

## Keep the diff against upstream small
The fork is rebased on upstream regularly, so:
- Put new code in new, fork-only classes and files. Only add small hooks to upstream files.
- Never bump the database version. Fork tables are created with `CREATE TABLE IF NOT EXISTS` from `PodDBAdapter`'s helper `onOpen` (`PlaylistDbAdapter.createTables`, `FeedSkipForwardDbAdapter.createTables`).
- `git diff upstream/develop...HEAD --stat` lists everything the fork touches.

## Castlist settings screen
Settings → Castlist features (`preferences_castlist.xml`, `CastlistPreferencesFragment`) holds the app-wide fork settings: player style, player background, tint controls, playlist end action, episode filter style. The entry is added from `ForkProjectSettings`, just above the Project category; `PreferenceActivity` and the settings search have one-line hooks. Upstream's settings XML files are untouched. Per-podcast skip forward stays in podcast settings and the official-app export in Backup.

## Industrial player style
Since v0.14.0, third value of `prefPlayerStyle` (`industrial`). `isModern` is true for it, so it shares the Castlist player's layout ids, `PlayerLayout` (wide, tabletop) and buttons.
- Code: `IndustrialStyle` (setup), `IndustrialDrawables` (metal parts), `IndustrialText` (engraved font, title size), `IndustrialSeekBar`, layout `audioplayer_fragment_industrial.xml`. Colours come from the theme overlays `ThemeOverlay.Castlist.Industrial.*`, applied by `PlayerStyle.wrapInflater`. It has no `playerBackground` view, so `PlayerBackground` stays off.
- Font: `res/font/industrial_*.ttf`, built from our own strokes by `scripts/build_industrial_font.py` (command in the file). When adding letters there, also add them to `IndustrialText`.
- The silver body fades from the play button down into the bottom bar's colour (`colorSurfaceContainer`), so upstream's bar stays untouched; the small buttons on the fade are drawn as dishes (`FlushButton.onFade`).
- No camera brand names or logos in the app: it is public.

## Rule-based playlists
Approved design (open to adjustment once used in practice):
- Playlists exist alongside the untouched queue. No master playlist, no per-podcast default playlist. Two kinds since v0.10.0: smart (rules, below) and manual (see "Manual playlists").
- Playlist = name + rules + auto-download + show in Android Auto.
- Rule = podcast, count (0 = all), pick from most recent / oldest, play order oldest / newest first, priority 1-10. Same priority: rule order (drag to reorder).
- Episode order (since v0.14.0, #39): `Playlists.episode_order`, `Playlist.EpisodeOrder`. By podcast (default) or by day, oldest or newest first. In the day modes priorities still come first; within a day (local time) the rule order counts, and a rule's own play order is ignored.
- "Most recent N" = the N newest episodes, only the unplayed ones among them (does not walk into the back catalog). "Oldest N" = the next N unplayed.
- The playlist is recalculated live after each episode. Playing from a playlist never adds to the queue; starting any other episode goes back to the normal queue.
- Playlist mode starts only from a toolbar play button (30dp icon, `ic_play_30dp`): "Play playlist" on a playlist, or "Play playlists from the top" on the Playlists tab (first playlist with episodes). Episode rows in a playlist have no play button (hidden via the hook `EpisodesListFragment.onEpisodeBound`); to play one episode, go to its podcast. Playing from the episode details page does not start playlist mode.
- At the end of a playlist: setting `prefPlaylistEndAction` (Settings → Castlist), "Continue with the next playlist" (default, follows Playlists tab order, skips empty ones, stops after the last) or "Stop". Never falls back to the queue. Read via `PlaylistPreferences`.
- Playlist auto-downloads follow the normal download settings, never enqueue, and playlist episodes are protected from download cleanup.
- Playlist downloads do not count toward the global episode limit (`AutomaticDownloadAlgorithm`, `EpisodeCleanupAlgorithm.getNumEpisodesToCleanup`). To keep them bounded, rules in an auto-download playlist need a count of 1-10 (`PlaylistRule.MAX_AUTO_DOWNLOAD_EPISODES`); the rule dialog disables "All" and the auto-download toggle refuses while an "All" rule exists. `PlaylistReader.limitForAutoDownload` caps legacy rules anyway. The same cap applies to cleanup protection in every playlist: only the first 10 episodes per rule are protected and left out of the limit, so a playlist with an "All" rule cannot keep unlimited downloads.
- Fixed (also an upstream bug): when downloaded episodes exceeded the episode limit, `episodeSpaceLeft` went negative and `subList` threw inside an executor, silently skipping all auto-downloads. Now clamped to 0.
- Upstream clears an episode's auto-download flag after its first successful download (`MediaDownloadedHandler`) or a cancelled download, so a deleted episode is never auto-downloaded again. Playlist auto-download ignores that flag (it is false for every episode downloaded once, including in the official app before an import). Instead, episodes the user deletes or cancels by hand are recorded in the fork table `PlaylistDismissedEpisodes` (`PlaylistWriter.dismissEpisode`, one-line hooks in `DeleteActionButton`, `DeleteSwipeAction`, `FeedItemMenuHandler`, `EpisodeMultiSelectActionHandler`, `CancelDownloadActionButton`) and never auto-downloaded by playlists. Cleanup and delete-after-playing are not recorded.
- All three cleanup algorithms protect playlist episodes (`APCleanupAlgorithm` only deletes played ones, which playlists never hold). Leaving the rule editor (`PlaylistEditFragment.onStop`) starts auto-download.
- Code: `model/.../playlist/`, `storage/database/.../Playlist*` (DbAdapter, Engine, Reader, Writer, Playback), `app/.../ui/screen/playlist/`. Tests in `storage/database/src/test/.../Playlist*Test.java`.

Phases:
1. Data model and engine: done
2. Screens and rule editor: done
3. Playback: done
4. Auto-download and cleanup protection: done
5. Android Auto: done, tested in a car on 2026-11-19 (Playlists folder, playlist playback). Sideloaded installs (GitHub, Obtainium, F-Droid) need Android Auto's developer setting "Unknown sources" to show the app. A "Playlists" folder appears after "Continue listening" when at least one playlist has "Show in Android Auto" ticked (playlist screen ⋮ menu; on by default for new playlists, off for existing ones). Starting an episode from it starts playlist playback. Code: `PlaylistMediaLibrary` plus small hooks in `MediaLibrarySessionCallback`.

- Podcast picker (Edit rules → +), since v0.10.5 after a Reddit request: multi-select; podcasts already in the playlist are hidden until "Show added (N)" (they stay selectable, a podcast can have several rules). Several picks open one `PlaylistRuleDialog` and each podcast gets a copy of the rule (`PlaylistRulesFragment.showPodcastPicker`, layout `playlist_podcast_picker.xml`). From 10 subscriptions a search field filters by title (case/accent-insensitive via `EpisodeCondition.normalize`); the keyboard stays closed until the field is tapped.

## Manual playlists
Added in v0.10.0 (designed 2026-11-20, mockups: https://claude.ai/artifact/DjXtvtMi6k417dMAkU4HsU). The queue stays untouched; manual playlists only add to it.
- Data: `Playlists.manual` and `Playlists.keep_played` columns, fork table `PlaylistEpisodes (playlist, item, position)`. `PlaylistCatalog.getEpisodes` returns the hand-picked list for a manual playlist, so the widget, Android Auto and the player line work unchanged. Played episodes drop off unless "Keep played episodes" is on (they stay in the table, filtered on read).
- Visual cue everywhere: smart = sparkle on a filled tile, manual = list on an outlined tile (`PlaylistKindUi`, `ic_playlist_kind_*`, `bg_playlist_kind_*`). Toolbar and row subtitles start with the kind.
- "New playlist" asks for the kind and the name (`PlaylistKindDialog`). The kind never changes; "Copy into a manual playlist" freezes a smart playlist's current episodes into a new manual one (`PlaylistWriter.convertToManual`).
- Adding: "Add to playlist…" in the episode long-press menu, the episode screen menu and multi-select (hooks in `FeedItemMenuHandler` and `EpisodeMultiSelectActionHandler`, items in the upstream menu XML). `AddToPlaylistDialog` lists manual playlists only, with checkboxes (unchecking removes), plus "New manual playlist". New episodes go to the end; the queue's "Enqueue location" is ignored.
- Manual playlist screen (`PlaylistEpisodesFragment`, manual mode set up after the first load): drag handles, swipe either way removes with undo (`ManualPlaylistSwipeActions`, ignores the screen's swipe settings), Sort submenu, a play button on every row that starts playlist mode at that episode.
- Playback: the next episode is the one after the current in list order (`PlaylistSession.getNextManualEpisode`), skipping played ones unless kept.
- Auto-download: per-playlist toggle, downloads and protects the next 10 unplayed episodes (same cap as rules).
- Official-app export appends the unplayed manual-playlist episodes to the queue (playlists in tab order, no duplicates), then drops the fork tables.
- Not done: Android Auto and home screen shortcuts use the same icon for both kinds; no swipe action "Add to playlist" in other lists.

## Wear OS watch app
Upstream's `:app-wearos` (a remote control talking to the phone through the Wearable Data Layer, play flavor only) is shipped since v0.10.2.
- Identity: a block at the end of `app-wearos/build.gradle` sets `applicationId io.github.dcdude71.castlist`, the version from `app/castlist-version.properties` and the app name per build type (upstream sets "AntennaPod" in `common.gradle`). Castlist's launcher PNGs are copied into `app-wearos/src/main/res/mipmap-*`. Phone and watch must share package name and signing key.
- Playlists: `CastlistWearPlaylists` (wear-interface) defines `/castlist/playlists` (JSON list: id, name, kind, episodes, time left; "All playlists" first, id -1) and `/castlist/play_playlist/<id>`. Phone side: `CastlistWearHandler` (app/src/play), hooked at the top of upstream's `WearListenerService.handleMessage`. It must start playback with the application context: the listener service is short-lived, and a MediaController bound to it leaks and later crashes the app. Watch side: `PlaylistListActivity`/`PlaylistListViewModel` (+ `PlaylistRepository`), hooks in `MainListActivity` (one `item { PlaylistsMenuItem() }`) and `WearDataListenerService` (first line), activity declared in the watch manifest.
- Skip ad on the watch was removed in favour of per-podcast skip forward: the watch's fast-forward goes through `WearListenerService` → `seekForward()`, which uses the podcast's time.
- Testing: the user's Galaxy Watch Ultra (SM-L715U) is paired with the laptop's adb; its Wi-Fi debugging port changes, and Wi-Fi drops when the screen sleeps. Debug phone and debug watch apps pair with each other (same debug key). Samsung's `watchuniteplugin` crashes on its own (BLUETOOTH_PRIVILEGED); not ours.
- User guide: `docs/watch.md` (install over wireless debugging).

### Playlists on the watch (v0.12.0)
Designed 2026-12-02 (mockups: https://claude.ai/artifact/TTY1wDjqPx6ssCDzcxiVKY). Opt-in: off by default, and nothing changes until it is on.
- Phone settings: Castlist features › Watch (`WatchSyncPreferences`, `WatchSyncSettings`; the category is hidden unless `BuildConfig.FLAVOR` is play): master switch `prefWatchSync` (turning off asks to confirm; the watch then deletes everything and stops its player), episodes per playlist (default 3), storage limit 1–6 GB (decimal, default 2), Wi-Fi download (default on), Sync now. Per playlist: `Playlists.sync_watch`, menu item "Sync to watch" (`WatchSyncMenu`), visible only while the switch is on; copied by Duplicate.
- Main code reaches the play flavor through a package-scoped broadcast (`WatchSyncPreferences.push` → `CastlistWatchSyncReceiver`), so the free flavor has no watch code.
- Protocol (`CastlistWearSync`, wear-interface): the phone publishes the data item `/castlist/sync/manifest` (synced playlists in tab order, next N episodes each within the limit, stored once if in several playlists, `didNotFit` per playlist, per-episode position + time, size, URL, `onPhone`, `needsLogin`, skip forward and speed); the watch publishes `/castlist/sync/state` (held episodes, positions/played with time, used bytes, last sync). Messages: `/castlist/sync/request` (watch asks for a fresh manifest; the phone first applies the latest state), `/castlist/sync/want/<id>` → channel `/castlist/sync/file/<id>`, or `/castlist/sync/unavailable/<id>`. Sync now on the phone sets a new `syncNowToken`.
- Phone side (app/src/play): `CastlistWatchSync` (manifest, file send, state apply: positions only when newer than the phone's last play, played via `markItemsPlayed`; applied entries tracked with `watchSyncAppliedUntil`), `CastlistWatchSyncService` (DATA_CHANGED on the state path), message hook at the top of `CastlistWearHandler.handle`.
- Watch side (`app-wearos/.../offline/`): `WatchStore` (manifest, files under `files/castlist-sync/episodes/<id>`, local positions, `playing` flow), `WatchSyncWorker` (hourly while charging + one-off; **Wi-Fi first**: downloads the feed URL on a requested Wi-Fi network, ~4 s for 10 MB, then falls back to the phone channel, ~70 KB/s over Bluetooth; login feeds only from the phone), `WatchSyncListener` (hooks in `WearDataListenerService`), `WatchPlaybackService` (Media3 ExoPlayer + MediaSession, suppresses the watch speaker, per-podcast skip forward through a `ForwardingPlayer`, saves positions every 15 s and on pause, marks played at the end and deletes the file), screens `PlayOnActivity`, `WatchEpisodesActivity`, `WatchPlayerActivity` (crown/bezel = volume; "Headphones" button opens Bluetooth settings when Media3 suppresses playback, because Samsung shows no prompt), `WatchStorageActivity`; Playlists rows via `WatchPlaylistRows` ("All synced" id -2, watch-only; the phone's "All playlists" still plays on the phone), home entries `WatchMenuItems`.
- Dynamic ad insertion: a Wi-Fi download can differ from the phone's file (NPR: 10.35 vs 10.26 MB), so positions may be a few seconds off between them. MinusPod feeds are not affected.
- Later ideas: allow mobile data (5G) for watch downloads (only the network request changes), handoff between phone and watch, toggling sync from the watch.
- Device-tested 2026-12-02 (debug apps, Pixel + Galaxy Watch Ultra, Pixel Buds Pro 2): sync both ways, Wi-Fi and phone transfer, Play on, Choose episode, playback, skip forward, position and played back to the phone, turn off while playing (stops and wipes), turn on again.

Inspired by Downcast's playlist engine.

## Testing on a device
- Debug build: `./gradlew --console=plain :app:installPlayDebug`, then `adb shell monkey -p io.github.dcdude71.castlist.debug -c android.intent.category.LAUNCHER 1` (AGENTS.md's launch command uses the upstream package name and does not work here).
- The debug app is separate from the release app. Import a database export to test with real podcasts. Downloaded files from the release app are not readable by the debug app, so reset `FeedMedia.downloaded`/`file_url` in the imported copy (`adb exec-out run-as io.github.dcdude71.castlist.debug cat databases/Antennapod.db`, edit with sqlite3, push back with `run-as ... sh -c 'cat > databases/Antennapod.db'` while the app is force-stopped).

## Skip forward per podcast
Replaced "Skip ad" (2026-11-22). Per-podcast "Skip forward time" in podcast settings (`FeedSkipForwardDialog`); 0/empty = global fast-forward. Stored in the fork table `FeedAdSkip` (name kept so old ad skip values carry over) via `FeedSkipForward` / `FeedSkipForwardDbAdapter`, cached in memory so playback code can read it on the main thread. `FeedSkipForward.getEffectiveSeconds(feedId|playable)` is used by `Media3PlaybackService.seekForward` (notification, headset, Android Auto, watch), and `AudioPlayerFragment` (button label and seek; long-press edits the podcast's time when set; upstream unified the audio and video players in #8840, so this covers video too). No extra buttons anywhere.

## Player background (modern style)
`PlayerBackground` (audio package): Settings → Castlist features → "Player background" (`prefPlayerBackground`: theme / gradient (default) / solid / blur) and "Tint controls with cover colour" (`prefPlayerTint`, default on). Loads the episode artwork with Glide (256 px), Palette picks colours; background views `playerBackgroundImage` + `playerBackground` at the bottom of `audioplayer_fragment_modern.xml`. Blur uses `RenderEffect` (Android 12+, gradient otherwise). Text/icons are re-coloured only for Solid (originals kept in tag `playerOriginalColor`); accent is the cover's vibrant colour, lightened/darkened until 2.6:1 against the background. Lookups are scoped to `playerContent` because the mini player reuses ids (`butPlay`). Status bar icons follow the background while the sheet is expanded. Episode title and podcast name are centred.

## Episode filter (advanced)
- Model: `AdvancedEpisodeFilter` = keep conditions (any/all) + skip conditions (any/all); `EpisodeCondition` = field (POST = title or description, TITLE, DESCRIPTION, LENGTH), operator, value, whole word. Matching ignores case and accents (`EpisodeCondition.normalize`). Unknown length never fails a keep condition nor triggers a skip one.
- Storage: `FeedEpisodeFilters` (one row per feed; `format` 1 = conditions, `match_all` = keep, `skip_match_all`) plus `FeedEpisodeFilterConditions`. Rows with `format` 0 are the older word-list filters and are converted on read by `AdvancedEpisodeFilter.fromLegacy`; saving rewrites them as conditions.
- Per-episode author and categories are not stored by upstream, so they are not filter fields (yet).

## Player style
Settings → Castlist features → Player style: "Castlist" (value `modern`, default) or "AntennaPod" (value `classic`, upstream layout); values kept so existing settings carry over. Background and tint settings are hidden while AntennaPod is selected (`CastlistPreferencesFragment`). Modern aims for an Apple Podcasts-like look: small artwork, bold title, big controls. Fork-only files: `PlayerStyle.java`, `PlayerLayout.java`, `audioplayer_fragment_modern.xml`.
- Foldables (Modern only, `PlayerLayout`): window ≥ 600dp wide → shownotes in `descriptionPane` beside the controls (pager shows the cover only, Shownotes button hidden). Half-open with a horizontal fold (tabletop, via `androidx.window`) → cover above the fold, controls below; overrides the wide layout. MainActivity handles size changes itself (no recreate), so the layout is re-applied from `AudioPlayerFragment.onConfigurationChanged`.
- Upstream `NestedScrollableHost` was changed so it works outside a ViewPager2 and no longer cancels its first frame (cancelling froze the unfold animation: `BLASTSyncEngine` sync timeout).
- Testing needs the real phone: folded, unfolded, half-folded and flat again.

## Playlists on wide screens
- `PlaylistsFragment` (layout `playlist_panes.xml`): ≥ 600dp wide → list (360dp) + selected playlist (`PlaylistEpisodesFragment` as a child in `detailPane`). Selection is remembered in prefs (`PlaylistPanes`).
- Pencil opens `PlaylistEditFragment` (always, also when narrow): `PlaylistRulesFragment` on the left, `PlaylistEpisodesFragment.newPreviewInstance` on the right when wide. Preview tints newly added episodes for 2 s. Narrow: rules toolbar subtitle "Preview: N episodes".
- Fold with two panes → selected playlist full screen (Back = list). A full-screen playlist that becomes visible on a wide screen (unfold, or Back from the editor) pops itself so the two panes show it.
- All fork-only files; no upstream changes.

## Episode details pane (wide screens)
- `EpisodeDetailPane` (fork-only) wraps `main_content_view` at runtime in a horizontal LinearLayout with a right-hand `episodeDetailPane` container (ids in `values/ids_fork.xml`), so upstream layout files stay untouched. It mirrors the main view's bottom margin (mini player).
- Hooks in `MainActivity`: `install` after `setContentView`, `show` at the top of `loadChildFragment` (intercepts `ItemPagerFragment` when ≥ 600dp), `close` in `loadFragment` (tab switch), `onConfigurationChanged` (folding moves the episode to full screen).
- In the pane the toolbar's back arrow becomes ✕; Back closes the pane (its callback is re-registered on open so it wins over MainActivity's).
- Known edge: `ItemFragment` pops the activity back stack if the episode no longer exists; in the pane that also steps the list back once.

## Working preferences
- Ask design questions as a short numbered list with a recommendation per item, and let the answer come back as plain text (not a multiple-choice picker); answers often add nuance the options don't cover.

## Car player
Added in v0.11.0 (designed 2026-11-24, mockups: https://claude.ai/artifact/Co8rGq4LJWVQvQE1at4oc7) for cars without Android Auto. User guide: `docs/car-player.md`.
- Code: `app/.../ui/screen/car/` (all fork-only). `CarPlayerActivity` (in the app's task since v0.11.4, was its own task before; ✕ opens MainActivity on Home, Back just finishes; dark, keep screen on, player view + pinned view in one layout `car_player_activity.xml`, tiles `car_tile.xml`), `CarPinnedActivity` (Settings editor), `CarPins` (pins in SharedPreferences `CarPlayer`: CSV of ids, last tab, auto-fill on first use from the first 8 playlists and the 8 most recently played subscribed podcasts), `CarPlayerPreferences`, `CarPlayerSettings`.
- Entry points: car icon in the player toolbar (`mediaplayer.xml` + 2 hooks in `AudioPlayerFragment`), pinned shortcut from Settings, "Pin to car player" in `feedlist.xml` (hooks in `FeedItemlistFragment`) and `playlist_episodes.xml`.
- Settings: "Car player" category in `preferences_castlist.xml` (`prefCarPlayer`, `prefCarNextButton` episode/chapter/both, `prefCarPinned`, `prefCarScreenOn` always/charging/never (falls back to the v0.11.0 switch `prefCarKeepScreenOn`; charging is read from the sticky `ACTION_BATTERY_CHANGED` broadcast while the car player is visible), `prefCarShortcut`).
- Podcast tiles use a podcast playback mode in `PlaylistSession` (`startPodcast`, pref `activePodcast`, cleared by `start`/`stop`): the next episode is the oldest unplayed one of that podcast (`PlaylistCatalog.getPodcastEpisodes`, an "All, oldest, oldest first" rule, so episode filters apply); stops at the end, no toast. `Media3PlaybackService.startNextInQueue` checks `PlaylistSession.isActive`.
- Next chapter sends the session command `next_chapter` (upstream; it moves to the next episode after the last chapter). Next episode = `seekToNextMediaItem`; Undo restores the playlist/podcast mode and restarts the previous episode at its position.
- Bluetooth (v0.11.2): `CarBluetoothReceiver` (manifest, `ACL_CONNECTED`/`ACL_DISCONNECTED`, exempt implicit broadcasts) → `CarBluetooth.onDeviceEvent`: for a chosen device (`prefCarBluetoothDevices`, picked from bonded devices in Settings, needs `BLUETOOTH_CONNECT` on Android 12+) it stores `bluetoothConnected` in the `CarPlayer` prefs and posts a notification (channel `car_player`, `prefCarBluetoothNotification`). `MainActivity.onStart` hook `CarBluetooth.openIfConnected` opens the car player unless the user tapped ✕ during this connection (`bluetoothDismissed`). A car player opened with `EXTRA_FROM_BLUETOOTH` finishes when the connection key is removed (prefs listener). Tested with earbuds on the phone. Not done: auto-play on connect.

## Wake locks during playback (fix for #5, 2026-11-24)
With the screen off, the phone could fall asleep between two episodes: after an episode ends nothing held a wake lock while the next one was chosen (slow when switching playlists with a big library), and the player had no wake mode. Symptom: the player shows "playing" but stays silent until pause/play. Fix: `NextEpisodeWakeLock` (fork-only, partial wake lock, 60 s max) held around `Media3PlaybackService.startNextInQueue`, and `setWakeMode(C.WAKE_MODE_NETWORK)` in `ExoPlayerUtils.buildPlayer`. Verified with a temporary 20 s delay in `startNextPlaylist`: 40.6 s with the screen off before the fix, 20.0 s after. The missing wake mode looks like an upstream issue too.

## Next episode fails to start (2026-11-25)
Seen in v0.11.2 at a podcast switch inside a playlist, screen off, Wi-Fi, episode downloaded: the next episode loaded but the player went idle before producing audio (audio focus abandoned 80 ms after the switch, no new AudioTrack); pressing play then worked. The exact error was lost (logcat had rotated within 30 min), so two changes: `PlaybackDiagnostics` (fork-only) appends transitions and player errors with stack traces to `Android/data/<package>/files/playback-log.txt` (256 KB cap, readable with `adb shell cat`), and `Media3PlaybackService` retries a failed automatic transition up to twice, 2 s apart, holding `NextEpisodeWakeLock`. Tested by hiding the next episode's file (ERROR_CODE_IO_FILE_NOT_FOUND), restoring it after the first error: retry 1 played it.

Follow-up 2026-12-01 (v0.11.6): it happened 3 times in one day on 0.11.4 (Pixel Buds 2 connected, downloaded episodes), and no player error was logged, so the retry never ran. `dumpsys audio` showed the pattern: Castlist abandoned audio focus ~0.2 s after "Starting next episode" and requested it again only when the user pressed play. In Media3 1.11 the player abandons focus only when it goes idle (stop or error) and requests it again only on `prepare()`, `setPlayWhenReady()` or new audio attributes. Who idles the player is still unknown (suspect: a stop from the Bluetooth headset). Two changes: a stall check 5 s after starting the next episode (`checkStalledTransition`) that, if `playWhenReady` is true, nothing is playing and no other app holds focus, calls `prepare()` when idle and toggles `setPlayWhenReady` to request focus again (at most twice; a pause during the switch is respected); and more lines in the playback log during a switch: player states, suppression reason, `stop`/`pause` commands and media buttons with the sending app. Tested on the phone by sending `cmd media_session dispatch stop` while the next episode loads (reproduces the idle-without-focus state; nudge 1 played it), plus a normal switch (no nudge) and a pause during the switch (stays paused). Next time, the log should name what stops the player.

## Battery fixes (v0.12.1, 2026-12-19)
From the architecture review of 2026-12-19 (issues #11–#16, PR #29; plan in GitHub issues #11–#28, terms in `GLOSSARY.md`).
- #11 `CarBluetoothReceiver` stays enabled in the manifest, but `CarBluetooth.updateReceiver` disables the component while no car device is chosen or the car player is off (on first wake-up, and on every settings change), so other Bluetooth devices no longer start Castlist.
- #12 `PlaylistSession.getNextItem(..., ended)`: the playlist's own auto-download runs only on a skip; upstream already runs it when an episode ends. A skip still triggers 2 extra upstream runs after the next episode starts (seen on the device, not fixed).
- #13 `WatchPlayerActivity` updates from Player.Listener events; a 1 s position loop runs only while playing and while the screen is started (Android stops the activity when the screen goes off, always-on included).
- #14 Watch sync: the phone keeps a content key of the last published manifest (`watchSyncPublishedManifest`) and answers a watch request with `/castlist/sync/unchanged` instead of republishing; the watch sends its manifest's `createdAt` in the request path (`requestPath`), so a reset watch still gets the manifest. `WatchStore.save` writes `manifest.json` only when the manifest changed.
- #15 Stall check: while another app holds audio focus it waits for `onPlaybackSuppressionReasonChanged` (with a wake lock once focus is back) instead of reposting every 5 s. Not reproducible by hand (the window is ~0.2 s); test planned with the Transition watchdog (#23).
- #16 Playback log is opt-in: `prefPlaybackLog` (Settings › Castlist features › Bug reports), off by default. First fork strings in `ui/i18n/.../values/strings_castlist.xml` (ADR-0001).
- Device-tested on the Pixel and the Galaxy Watch Ultra (results on PR #29). Android Auto not checked.

## Playlist catalog and Transition watchdog (v0.13.0, 2026-12-19)

- `PlaylistCatalog` (storage/database) is the only reader of playlists: contents, summaries (episode count, podcast count, time left), podcast episodes, rules and the auto-download and cleanup lookups. It keeps results until a `PlaylistEvent`, `FeedItemEvent`, `FeedListUpdateEvent` or `FeedEvent`, and recomputes an entry when the playing episode changes. `PlaylistReader` is internal to it. Playlists it returns are copies, and lists are read-only: copy before editing.
- Switching the episode filter style posts `PlaylistEvent(ALL_PLAYLISTS)` so the catalog drops its results.
- `PlaylistChangeDispatcher` (app) compares the playlists (names, language) and their summaries (counts, time left, episode ids) with what was last shown, kept in prefs. Shortcuts are rebuilt only when the playlists changed; the widget and watch sync are told when anything changed. Changes are checked once per second at most, and summaries are not computed when there is no widget and watch sync is off.
- `TransitionWatchdog` (playback/service) holds the stuck next-episode check, retries and their playback-log lines that used to live in `Media3PlaybackService`; the service keeps small hooks (start, cancel, error, stop/pause command log).

## Playlist session (v0.13.1, 2026-12-20)

- `PlaylistSession` (storage/database, was `PlaylistPlayback`; its prefs file keeps the name `PlaylistPlayback`) owns the current Source. Skipped episodes are stored in its prefs (`skipped`), so they survive the process being killed; `start`, `startPodcast` and `stop` clear them, and `unskip` brings one back (car player undo).
- `onEpisodeStarted` (was `isPlayingFromPlaylist`) is called once by the service when an episode loads, and is the only place that ends a session for an episode outside the Source.
- `begin(playlistId or ALL_PLAYLISTS)` and `beginPodcast(feedId)` pick the first episode and start the session. A podcast starts with the episode already playing, else the most recently played one in progress, else its first episode. The playlists screen, shortcuts, widget and car tiles go through `PlaylistPlayActivity` (which calls `begin`); the watch calls `begin` directly; Android Auto starts the session in `onAddMediaItems`, so browsing changes nothing.
- #8: `Media3PlaybackService.setNextPlaybackSpeed` (speed button in Android Auto and the notification) also saves the global speed, like the app's speed dialog, so it carries to the next episode.
- #9: Playlists is a Default page choice (`default_page_values` in ui/preferences).
- #10: the issue forms point to Castlist; the GitHub About text no longer links antennapod.org.

## Open podcast from a playlist (v0.13.2, 2026-12-20)

- #4: the long-press menu on a playlist's episode list has "Open podcast" (`playlist_open_podcast` in `strings_castlist.xml`). It is added by `PlaylistEpisodesFragment.onEpisodeBound`, which wraps the list adapter's context menu listener, so upstream's `feeditemlist_context.xml` stays unchanged. Upstream #9041 (after 3.13) removes "Open podcast" from the player and episode screen menus; tapping the podcast name replaces it there.
