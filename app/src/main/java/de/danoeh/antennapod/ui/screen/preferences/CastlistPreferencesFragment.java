package de.danoeh.antennapod.ui.screen.preferences;

import android.os.Bundle;

import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.storage.database.PlaylistWriter;
import de.danoeh.antennapod.storage.preferences.EpisodeFilterPreferences;
import de.danoeh.antennapod.ui.preferences.screen.AnimatedPreferenceFragment;
import de.danoeh.antennapod.ui.screen.car.CarPlayerSettings;
import de.danoeh.antennapod.ui.screen.watch.WatchSyncSettings;

public class CastlistPreferencesFragment extends AnimatedPreferenceFragment {
    private static final String PREF_PLAYER_STYLE = "prefPlayerStyle";
    private static final String STYLE_CLASSIC = "classic";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.preferences_castlist);
        ListPreference playerStyle = findPreference(PREF_PLAYER_STYLE);
        if (playerStyle != null) {
            updatePlayerOptions(playerStyle.getValue());
            playerStyle.setOnPreferenceChangeListener((preference, newValue) -> {
                updatePlayerOptions((String) newValue);
                return true;
            });
        }
        CarPlayerSettings.setup(this);
        WatchSyncSettings.setup(this);
        Preference filterStyle = findPreference(EpisodeFilterPreferences.PREF_EPISODE_FILTER_STYLE);
        if (filterStyle != null) {
            filterStyle.setOnPreferenceChangeListener((preference, newValue) -> {
                if (!newValue.equals(((ListPreference) preference).getValue())) {
                    boolean advanced = EpisodeFilterPreferences.STYLE_ADVANCED.equals(newValue);
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.pref_episode_filter_style_title)
                            .setMessage(advanced ? R.string.episode_filter_style_switched_advanced
                                    : R.string.episode_filter_style_switched_basic)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    getListView().post(() -> EventBus.getDefault()
                            .post(new PlaylistEvent(PlaylistWriter.ALL_PLAYLISTS)));
                }
                return true;
            });
        }
    }

    /** Background and tint only exist in the Castlist player style. */
    private void updatePlayerOptions(String style) {
        boolean castlistStyle = !STYLE_CLASSIC.equals(style);
        for (String key : new String[] {"prefPlayerBackground", "prefPlayerTint"}) {
            Preference preference = findPreference(key);
            if (preference != null) {
                preference.setVisible(castlistStyle);
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        ((PreferenceActivity) getActivity()).getSupportActionBar().setTitle(R.string.castlist_settings_title);
        CarPlayerSettings.updateSummary(this);
        WatchSyncSettings.updateSummaries(this);
    }
}
