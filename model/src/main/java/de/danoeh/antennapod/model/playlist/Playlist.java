package de.danoeh.antennapod.model.playlist;

public class Playlist {
    public enum EpisodeOrder {
        BY_PODCAST(0),
        OLDEST_FIRST(1),
        NEWEST_FIRST(2);

        public final int code;

        EpisodeOrder(int code) {
            this.code = code;
        }

        public static EpisodeOrder fromCode(int code) {
            for (EpisodeOrder order : values()) {
                if (code == order.code) {
                    return order;
                }
            }
            return BY_PODCAST;
        }
    }

    private long id;
    private String name;
    private boolean autoDownload;
    private boolean showInAndroidAuto;
    private int position;
    private boolean downloadedOnly;
    private boolean manual;
    private boolean keepPlayed;
    private boolean syncToWatch;
    private EpisodeOrder episodeOrder = EpisodeOrder.BY_PODCAST;

    public Playlist(long id, String name, boolean autoDownload, boolean showInAndroidAuto, int position) {
        this.id = id;
        this.name = name;
        this.autoDownload = autoDownload;
        this.showInAndroidAuto = showInAndroidAuto;
        this.position = position;
    }

    public Playlist(String name) {
        this(0, name, false, true, 0);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isAutoDownload() {
        return autoDownload;
    }

    public void setAutoDownload(boolean autoDownload) {
        this.autoDownload = autoDownload;
    }

    public boolean isShowInAndroidAuto() {
        return showInAndroidAuto;
    }

    public void setShowInAndroidAuto(boolean showInAndroidAuto) {
        this.showInAndroidAuto = showInAndroidAuto;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public boolean isDownloadedOnly() {
        return downloadedOnly;
    }

    public void setDownloadedOnly(boolean downloadedOnly) {
        this.downloadedOnly = downloadedOnly;
    }

    public boolean isManual() {
        return manual;
    }

    public void setManual(boolean manual) {
        this.manual = manual;
    }

    public boolean isKeepPlayed() {
        return keepPlayed;
    }

    public void setKeepPlayed(boolean keepPlayed) {
        this.keepPlayed = keepPlayed;
    }

    public boolean isSyncToWatch() {
        return syncToWatch;
    }

    public void setSyncToWatch(boolean syncToWatch) {
        this.syncToWatch = syncToWatch;
    }

    public EpisodeOrder getEpisodeOrder() {
        return episodeOrder;
    }

    public void setEpisodeOrder(EpisodeOrder episodeOrder) {
        this.episodeOrder = episodeOrder;
    }
}
