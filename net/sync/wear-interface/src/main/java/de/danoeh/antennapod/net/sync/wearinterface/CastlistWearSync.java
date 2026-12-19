package de.danoeh.antennapod.net.sync.wearinterface;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Castlist: playlists copied to the watch and played there.
 *
 * <p>The phone publishes a {@link Manifest} as the data item {@link #MANIFEST} (asked for with the message
 * {@link #REQUEST}, or pushed after "Sync now" and when the feature is switched off). The watch publishes its
 * {@link State} as the data item {@link #STATE}: the episodes it holds and the positions played there. Files go
 * from phone to watch over a channel {@link #FILE_PREFIX}{@code <itemId>}, after the watch asks with the message
 * {@link #WANT_PREFIX}{@code <itemId>}; when the phone has no file it answers {@link #UNAVAILABLE_PREFIX}.
 */
public final class CastlistWearSync {
    private static final String TAG = "CastlistWearSync";
    public static final String PREFIX = "/castlist/sync";
    public static final String MANIFEST = PREFIX + "/manifest";
    public static final String STATE = PREFIX + "/state";
    public static final String REQUEST = PREFIX + "/request";
    public static final String UNCHANGED = PREFIX + "/unchanged";
    public static final long NOT_A_REQUEST = -1;
    public static final long WATCH_DID_NOT_SAY = -2;
    public static final String WANT_PREFIX = PREFIX + "/want/";
    public static final String FILE_PREFIX = PREFIX + "/file/";
    public static final String UNAVAILABLE_PREFIX = PREFIX + "/unavailable/";
    /** Data map key holding the JSON text of a manifest or state. */
    public static final String KEY_JSON = "json";

    private CastlistWearSync() {
    }

    @Nullable
    public static Long parseId(@NonNull String path, @NonNull String prefix) {
        if (!path.startsWith(prefix)) {
            return null;
        }
        try {
            return Long.parseLong(path.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @NonNull
    public static String requestPath(long manifestCreatedAt) {
        return REQUEST + "/" + manifestCreatedAt;
    }

    @Nullable
    public static Long parseRequest(@NonNull String path) {
        if (REQUEST.equals(path)) {
            return WATCH_DID_NOT_SAY;
        }
        return parseId(path, REQUEST + "/");
    }

    public static boolean needsPublish(@NonNull String key, @Nullable String publishedKey, long publishedCreatedAt,
                                       long watchCreatedAt) {
        if (!key.equals(publishedKey)) {
            return true;
        }
        if (watchCreatedAt == NOT_A_REQUEST) {
            return false;
        }
        return watchCreatedAt != publishedCreatedAt;
    }

    public static final class Episode {
        public long id;
        public String podcast = "";
        public String title = "";
        public long durationMillis;
        /** Position on the phone, with the time it was last played there (0 = never). */
        public long positionMillis;
        public long positionTime;
        public long sizeBytes;
        public String url = "";
        public String mimeType = "";
        public boolean onPhone;
        /** The feed needs a login the watch does not have: copy from the phone only. */
        public boolean needsLogin;
        public int skipForwardSeconds;
        public float speed = 1.0f;
    }

    public static final class PlaylistEntry {
        public long id;
        public String name = "";
        public int kind;
        public List<Long> episodeIds = new ArrayList<>();
        public int didNotFit;
    }

    public static final class Manifest {
        public boolean enabled;
        /** Changes when the user asks for a sync on the phone, so the watch syncs even when not charging. */
        public long syncNowToken;
        public boolean wifiDownload = true;
        public long limitBytes;
        public int rewindSeconds = 10;
        public long createdAt;
        public List<PlaylistEntry> playlists = new ArrayList<>();
        public List<Episode> episodes = new ArrayList<>();

        @Nullable
        public Episode findEpisode(long id) {
            for (Episode episode : episodes) {
                if (episode.id == id) {
                    return episode;
                }
            }
            return null;
        }

        @NonNull
        public String contentKey() {
            return toJson(false);
        }

        @NonNull
        public String toJson() {
            return toJson(true);
        }

        @NonNull
        private String toJson(boolean withCreatedAt) {
            JSONObject root = new JSONObject();
            try {
                root.put("enabled", enabled);
                root.put("syncNow", syncNowToken);
                root.put("wifi", wifiDownload);
                root.put("limit", limitBytes);
                root.put("rewind", rewindSeconds);
                if (withCreatedAt) {
                    root.put("created", createdAt);
                }
                JSONArray lists = new JSONArray();
                for (PlaylistEntry playlist : playlists) {
                    JSONObject object = new JSONObject();
                    object.put("id", playlist.id);
                    object.put("name", playlist.name);
                    object.put("kind", playlist.kind);
                    object.put("didNotFit", playlist.didNotFit);
                    JSONArray ids = new JSONArray();
                    for (long id : playlist.episodeIds) {
                        ids.put(id);
                    }
                    object.put("episodes", ids);
                    lists.put(object);
                }
                root.put("playlists", lists);
                JSONArray items = new JSONArray();
                for (Episode episode : episodes) {
                    JSONObject object = new JSONObject();
                    object.put("id", episode.id);
                    object.put("podcast", episode.podcast);
                    object.put("title", episode.title);
                    object.put("duration", episode.durationMillis);
                    object.put("position", episode.positionMillis);
                    object.put("positionTime", episode.positionTime);
                    object.put("size", episode.sizeBytes);
                    object.put("url", episode.url);
                    object.put("mime", episode.mimeType);
                    object.put("onPhone", episode.onPhone);
                    object.put("needsLogin", episode.needsLogin);
                    object.put("skipForward", episode.skipForwardSeconds);
                    object.put("speed", (double) episode.speed);
                    items.put(object);
                }
                root.put("episodes", items);
            } catch (JSONException e) {
                Log.e(TAG, "Failed to encode manifest", e);
            }
            return root.toString();
        }

        @NonNull
        public static Manifest fromJson(@Nullable String json) {
            Manifest manifest = new Manifest();
            if (json == null || json.isEmpty()) {
                return manifest;
            }
            try {
                JSONObject root = new JSONObject(json);
                manifest.enabled = root.optBoolean("enabled");
                manifest.syncNowToken = root.optLong("syncNow");
                manifest.wifiDownload = root.optBoolean("wifi", true);
                manifest.limitBytes = root.optLong("limit");
                manifest.rewindSeconds = root.optInt("rewind", 10);
                manifest.createdAt = root.optLong("created");
                JSONArray lists = root.optJSONArray("playlists");
                for (int i = 0; lists != null && i < lists.length(); i++) {
                    JSONObject object = lists.getJSONObject(i);
                    PlaylistEntry playlist = new PlaylistEntry();
                    playlist.id = object.getLong("id");
                    playlist.name = object.optString("name");
                    playlist.kind = object.optInt("kind");
                    playlist.didNotFit = object.optInt("didNotFit");
                    JSONArray ids = object.optJSONArray("episodes");
                    for (int j = 0; ids != null && j < ids.length(); j++) {
                        playlist.episodeIds.add(ids.getLong(j));
                    }
                    manifest.playlists.add(playlist);
                }
                JSONArray items = root.optJSONArray("episodes");
                for (int i = 0; items != null && i < items.length(); i++) {
                    JSONObject object = items.getJSONObject(i);
                    Episode episode = new Episode();
                    episode.id = object.getLong("id");
                    episode.podcast = object.optString("podcast");
                    episode.title = object.optString("title");
                    episode.durationMillis = object.optLong("duration");
                    episode.positionMillis = object.optLong("position");
                    episode.positionTime = object.optLong("positionTime");
                    episode.sizeBytes = object.optLong("size");
                    episode.url = object.optString("url");
                    episode.mimeType = object.optString("mime");
                    episode.onPhone = object.optBoolean("onPhone");
                    episode.needsLogin = object.optBoolean("needsLogin");
                    episode.skipForwardSeconds = object.optInt("skipForward");
                    episode.speed = (float) object.optDouble("speed", 1.0);
                    manifest.episodes.add(episode);
                }
            } catch (JSONException e) {
                Log.e(TAG, "Failed to decode manifest", e);
            }
            return manifest;
        }
    }

    /** Playback on the watch, reported to the phone. */
    public static final class Progress {
        public long id;
        public long positionMillis;
        public boolean played;
        /** When it was played on the watch (ms since epoch). */
        public long time;
    }

    public static final class State {
        public List<Long> held = new ArrayList<>();
        public List<Progress> progress = new ArrayList<>();
        public long usedBytes;
        public long lastSync;
        /** Makes each publish a change, so the phone always hears about it. */
        public long updatedAt;

        @NonNull
        public String toJson() {
            JSONObject root = new JSONObject();
            try {
                JSONArray ids = new JSONArray();
                for (long id : held) {
                    ids.put(id);
                }
                root.put("held", ids);
                JSONArray entries = new JSONArray();
                for (Progress entry : progress) {
                    JSONObject object = new JSONObject();
                    object.put("id", entry.id);
                    object.put("position", entry.positionMillis);
                    object.put("played", entry.played);
                    object.put("time", entry.time);
                    entries.put(object);
                }
                root.put("progress", entries);
                root.put("used", usedBytes);
                root.put("lastSync", lastSync);
                root.put("updated", updatedAt);
            } catch (JSONException e) {
                Log.e(TAG, "Failed to encode state", e);
            }
            return root.toString();
        }

        @NonNull
        public static State fromJson(@Nullable String json) {
            State state = new State();
            if (json == null || json.isEmpty()) {
                return state;
            }
            try {
                JSONObject root = new JSONObject(json);
                JSONArray ids = root.optJSONArray("held");
                for (int i = 0; ids != null && i < ids.length(); i++) {
                    state.held.add(ids.getLong(i));
                }
                JSONArray entries = root.optJSONArray("progress");
                for (int i = 0; entries != null && i < entries.length(); i++) {
                    JSONObject object = entries.getJSONObject(i);
                    Progress entry = new Progress();
                    entry.id = object.getLong("id");
                    entry.positionMillis = object.optLong("position");
                    entry.played = object.optBoolean("played");
                    entry.time = object.optLong("time");
                    state.progress.add(entry);
                }
                state.usedBytes = root.optLong("used");
                state.lastSync = root.optLong("lastSync");
                state.updatedAt = root.optLong("updated");
            } catch (JSONException e) {
                Log.e(TAG, "Failed to decode state", e);
            }
            return state;
        }
    }
}
