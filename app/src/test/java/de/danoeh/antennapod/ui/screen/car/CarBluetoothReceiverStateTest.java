package de.danoeh.antennapod.ui.screen.car;

import android.app.Application;
import android.bluetooth.BluetoothDevice;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.preference.PreferenceManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.Set;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class)
public class CarBluetoothReceiverStateTest {
    private static final String CAR = "00:11:22:33:44:55";
    private Context context;
    private ComponentName receiver;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        receiver = new ComponentName(context, CarBluetoothReceiver.class);
    }

    @Test
    public void listensWhileACarDeviceIsSelected() {
        CarBluetooth.setDevices(context, Set.of(CAR));
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, receiverState());
    }

    @Test
    public void stopsListeningWhenTheLastCarDeviceIsRemoved() {
        CarBluetooth.setDevices(context, Set.of(CAR));
        CarBluetooth.setDevices(context, Collections.emptySet());
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, receiverState());
    }

    @Test
    public void stopsListeningWhenTheCarPlayerIsTurnedOff() {
        CarBluetooth.setDevices(context, Set.of(CAR));
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(CarPlayerPreferences.PREF_ENABLED, false).commit();
        CarBluetooth.updateReceiver(context);
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, receiverState());
    }

    @Test
    public void receiverWokenWithNoCarDeviceTurnsItselfOff() {
        new CarBluetoothReceiver().onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_CONNECTED));
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, receiverState());
    }

    private int receiverState() {
        return context.getPackageManager().getComponentEnabledSetting(receiver);
    }
}
