package de.kachelhome.launcher;

import android.hardware.input.InputManager;
import android.os.Build;
import android.view.InputDevice;

import java.util.Locale;

/**
 * Akkustand der Fernbedienung, soweit Android ihn herausgibt. Das geht ohne Berechtigung ueber
 * die Eingabegeraete; kennt Android den Stand nicht, liefert es -1 und Orbit zeigt nichts an.
 */
final class RemoteBattery {

    private RemoteBattery() {
    }

    /** Prozent von 0 bis 100 oder -1, wenn keine Fernbedienung einen Stand meldet. */
    static int read() {
        if (Build.VERSION.SDK_INT < 31) {
            return -1;
        }
        int best = -1;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null || device.isVirtual() || device.getName() == null
                    || !device.getName().toLowerCase(Locale.ROOT).contains("remote")) {
                continue; // nur Fernbedienungen, keine Gamepads oder Tastaturen
            }
            android.hardware.BatteryState state = device.getBatteryState();
            float capacity = state.getCapacity();
            if (state.isPresent() && capacity >= 0f && capacity <= 1f) {
                best = Math.max(best, Math.round(capacity * 100f));
            }
        }
        return best;
    }

    /** Meldet, wenn Eingabegeraete hinzukommen, verschwinden oder sich aendern. */
    static InputManager.InputDeviceListener listener(Runnable changed) {
        return new InputManager.InputDeviceListener() {
            @Override
            public void onInputDeviceAdded(int deviceId) {
                changed.run();
            }

            @Override
            public void onInputDeviceRemoved(int deviceId) {
                changed.run();
            }

            @Override
            public void onInputDeviceChanged(int deviceId) {
                changed.run();
            }
        };
    }
}
