// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import io.whiterecomp.android.core.DeviceMetrics;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * What the device says about itself, for the Dock (the core's DeviceMetrics makes its lines). The battery comes from Android's
 * BatteryManager, since an app may not read the maker's files about it; the clocks and the processor's temperature from
 * the kernel's files. A file this device keeps from apps is a reading it doesn't give (docs/android-constraints.md).
 *
 * Reading them takes some milliseconds: on a thread of its own, never Android's main one (DockDrawer).
 */
final class DeviceReadings {
    private final Context context;
    private final List<File> sensors = new ArrayList<>();
    private final List<File> clocks = new ArrayList<>(); // (each core's, now)
    private final List<Integer> tops = new ArrayList<>();

    /** Looks for the device's sensors and cores, which don't change. */
    DeviceReadings(Context context) {
        this.context = context;
        File[] zones = new File("/sys/class/thermal").listFiles((folder, name) -> name.startsWith("thermal_zone"));
        for (File zone : zones == null ? new File[0] : zones) {
            String type = line(new File(zone, "type"));
            if (type != null && DeviceMetrics.isProcessorSensor(type)) sensors.add(new File(zone, "temp"));
        }
        for (int core = 0; ; core++) {
            File folder = new File("/sys/devices/system/cpu/cpu" + core);
            if (!folder.exists()) break;
            Integer top = number(new File(folder, "cpufreq/cpuinfo_max_freq"));
            clocks.add(new File(folder, "cpufreq/scaling_cur_freq"));
            tops.add(top == null ? 0 : top);
        }
    }

    /** @param frames the running game's, which go with them */
    DeviceMetrics.Readings now(DeviceMetrics.Frames frames) {
        List<Integer> temperatures = new ArrayList<>();
        for (File sensor : sensors) {
            Integer raw = number(sensor);
            if (raw != null) temperatures.add(raw);
        }
        List<DeviceMetrics.Core> cores = new ArrayList<>();
        for (int i = 0; i < clocks.size(); i++) {
            Integer clock = number(clocks.get(i));
            cores.add(new DeviceMetrics.Core(clock == null ? 0 : clock, tops.get(i)));
        }
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(memory);
        return new DeviceMetrics.Readings(frames, battery(), temperatures, cores, new DeviceMetrics.Memory(memory.totalMem, memory.availMem));
    }

    private DeviceMetrics.Battery battery() {
        // (Android keeps the last one: with no receiver this returns it at once)
        Intent last = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager manager = context.getSystemService(BatteryManager.class);
        int percent = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return new DeviceMetrics.Battery(percent < 0 ? null : percent, extra(last, BatteryManager.EXTRA_TEMPERATURE),
                extra(last, BatteryManager.EXTRA_VOLTAGE), manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
                last != null && last.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
    }

    private static Integer extra(Intent battery, String name) {
        return battery == null || !battery.hasExtra(name) ? null : (Integer) battery.getIntExtra(name, 0);
    }

    private static Integer number(File file) {
        String line = line(file);
        try {
            return line == null ? null : Integer.valueOf(line.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The file's first line; null when it can't be read. */
    private static String line(File file) {
        try (BufferedReader in = new BufferedReader(new FileReader(file), 64)) {
            return in.readLine();
        } catch (IOException e) { // (not this device's, not for apps, or a sensor that is off)
            return null;
        }
    }
}
