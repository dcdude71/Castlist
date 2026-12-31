# Castlist

Castlist is a fork of AntennaPod that plays podcasts from playlists, on the phone, the home screen, the car, Android Auto and the watch. These are the terms its fork code uses.

## Playlists

**Playlist**:
A named, ordered set of episodes that Castlist plays from. Either smart (episodes chosen by rules) or manual (episodes added by hand).
_Avoid_: List, smart list

**Rule**:
One podcast's contribution to a smart Playlist: how many episodes, picked from which end, in which play order, with which episode filter.
_Avoid_: Condition, source

**Episode order**:
How a smart Playlist arranges the episodes its Rules picked: podcast by podcast, or by day. Priority always comes first.
_Avoid_: Sort (that is a one-time action on a manual Playlist), play order (that belongs to a Rule)

**Playlist catalog**:
The single authority on what each Playlist contains right now, and its summary.
_Avoid_: Playlist reader, playlist cache

**Playlist summary**:
What a Playlist looks like at a glance: its name, icon, episode count and time left.
_Avoid_: Stats, info

**All playlists**:
The union of every Playlist, with each episode counted once even if it is in several.
_Avoid_: Everything, all episodes

## Playing

**Source**:
What Castlist plays from: a Playlist, a single podcast, or the AntennaPod queue.
_Avoid_: Mode, origin

**Playlist session**:
The span during which one Source drives what plays next. It begins when playback from that Source starts and ends when another Source starts or playback is stopped.
_Avoid_: Active playlist, playlist mode

**Skipped episode**:
An episode the listener skipped during the current Playlist session. It is not offered again until the session ends.
_Avoid_: Ignored episode

**Transition**:
The move from a finished episode to the next one in the Source.
_Avoid_: Auto-advance, next-episode switch

**Transition watchdog**:
The part of Castlist that makes sure a Transition actually results in playback, retrying a bounded number of times.
_Avoid_: Stall check, retry logic

## Downloads

**Playlist download policy**:
Castlist's say in AntennaPod's automatic downloads and cleanup: which extra episodes to fetch for Playlists, and which episodes cleanup must leave alone.
_Avoid_: Playlist auto-download hooks
