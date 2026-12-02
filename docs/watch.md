# Watch

> **Experimental.** The watch app is provided as is and is not supported. Installing it means sideloading an APK onto the watch over wireless debugging ([see below](#installing-the-watch-app)), which is fiddly and can break with watch or phone updates. If it doesn't work for you, I can't help you set it up or fix it. The phone app works the same with or without it.

Castlist has a companion app for Wear OS watches (Galaxy Watch, Pixel Watch and others). It is a **remote control**: the phone does the playing, the watch starts and controls it. Optionally, it can also [play playlists on the watch](#playing-playlists-on-the-watch), without the phone.

## What it does

- **Now playing** at the top: the episode playing on the phone. Tap it for play/pause and skip back and forward. Skip forward uses the podcast's own [skip forward time](player.md) when it has one.
- **Playlists**: your playlists, with the same icons as on the phone (✦ smart, ≡ manual), how many episodes each holds and the time left. Tap one to start it on the phone, from the top. **All playlists** starts your playlists from the top, like the ▶ button in the Playlists tab.
- **Queue**, **Downloads**, **Episodes** and **Subscriptions**: browse the phone's lists and start an episode from the watch.

The watch needs to be connected to the phone (Bluetooth or Wi-Fi, as for notifications). Episodes are not copied to the watch, unless you turn on playlists on the watch (below).

## Playing playlists on the watch

Off by default. Turn it on in **Settings → Castlist features → Watch → Play playlists on the watch**. Then, in a playlist's ⋮ menu on the phone, tick **Sync to watch** for each playlist you want on the watch.

- **What is copied:** the next episodes of each synced playlist (3 by default, **Episodes per playlist**), within the **Watch storage limit** (2 GB by default, up to 6 GB). Playlists higher in the Playlists tab come first; the watch says when episodes didn't fit.
- **How:** the watch downloads episodes over its own Wi-Fi, which is much faster, and copies from the phone when it can't (no Wi-Fi, or a podcast that needs a login). It never uses the watch's mobile data. Turn off **Download on the watch's Wi-Fi** to copy from the phone only.
- **When:** about every hour while the watch charges, or right away with **Sync now** (on the phone, or on the watch under **On this watch**).
- **Playing:** tap a synced playlist on the watch and choose **Phone** or **Watch**, or **Choose episode** to start from a particular one. **All synced** plays all your synced playlists on the watch. Playing on the watch needs Bluetooth headphones; if none are connected, the player shows a **Headphones** button. Turn the crown or bezel to change the volume. Skip forward uses the podcast's skip forward time, and each podcast plays at its speed.
- **Back on the phone:** where you stopped and the episodes you finished are sent to the phone when the watch reconnects. Finished episodes leave the watch and the playlists move on as usual.
- **Turning it off** deletes the episodes from the watch the next time it connects.

Some podcasts insert different ads into each download, so the watch's copy can be a few seconds longer or shorter than the phone's. Your place can then be a few seconds off when you switch between them.

## Which Castlist works with the watch

The watch app talks to the phone through Google Play Services, so it works with **Castlist from GitHub (or Obtainium)**, version 0.10.2 or later. A Castlist built without Google Play Services, such as an F-Droid build, doesn't answer the watch.

Even without the watch app, any Wear OS watch shows the phone's media controls (play, pause, skip) while Castlist plays.

## Installing the watch app

Each GitHub release has two files: `Castlist-<version>.apk` for the phone and `Castlist-Wear-<version>.apk` for the watch. Watches can't install an APK by tapping it, so the watch app is installed over Wi-Fi debugging, once per release:

1. **Turn on developer mode on the watch.** On a Galaxy Watch: Settings → About watch → Software → tap **Software version** about 5 times. (Pixel Watch: Settings → System → About → tap **Build number** 7 times.)
2. In **Settings → Developer options**, turn on **ADB debugging** and **Wireless debugging**. The watch and the phone (or computer) must be on the same Wi-Fi network.
3. Install `Castlist-Wear-<version>.apk` with one of these:
   - **From the phone:** a watch installer app, for example *Wear Installer* or *Bugjaeger*. Download the watch APK on the phone, open it in the installer, and follow its steps to pair with the watch (Wireless debugging → **Pair new device** shows a code).
   - **From a computer** with the Android platform tools: on the watch, Wireless debugging → **Pair new device**, then run `adb pair <ip>:<pairing port>` with the code shown, `adb connect <ip>:<port>` with the address shown on the Wireless debugging screen, and `adb install Castlist-Wear-<version>.apk`.
4. Turn **Wireless debugging** off again when done; it uses battery.

To update, install the new `Castlist-Wear-<version>.apk` the same way. Your settings on the watch are kept.

**Keep the phone and watch apps on the same version.** Both must come from the same place (the GitHub release), or the watch won't find the phone app.

## Tips

- If the watch says it can't reach the phone, open Castlist on the phone once, then try again.
- Watches turn Wi-Fi off when the screen sleeps or when they are close to the phone. While installing, stay on the Wireless debugging screen, or set Settings → Connections → Wi-Fi to **Always on**.
