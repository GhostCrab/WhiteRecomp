// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Process;
import android.os.SystemClock;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.DeviceMetrics.Reading;
import io.whiterecomp.android.core.LogReport;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What the device and the running game say about themselves, for the Dock (the core's DeviceMetrics makes its lines) and the
 * Metrics display (MetricsDisplay), which so agree. Only what is asked for is read. The battery comes from Android's
 * BatteryManager, since an app may not read the maker's files about it; the clocks, the processor's temperature and the graphics
 * chip from the kernel's files, the game's memory from the process's own status, and the graphics driver from the Runtime's log.
 * A file this device keeps from apps is a reading it doesn't give (docs/android-constraints.md).
 *
 * Reading them takes some milliseconds: on a thread of its own, never Android's main one (DockDrawer, MetricsOverlay), and one
 * instance for one thread.
 */
final class DeviceReadings {
    private static final String GPU = "/sys/class/kgsl/kgsl-3d0/"; // (Qualcomm's Adreno)

    private final Context context;
    private List<File> sensors; // (null: not looked for yet, as the cores')
    private List<File> clocks; // (each core's, now)
    private List<Integer> tops;
    private String driver; // (null: the Runtime hasn't said yet)

    DeviceReadings(Context context) {
        this.context = context;
    }

    /** The device's sensors, which don't change: looked for when first asked about. */
    private void findSensors() {
        sensors = new ArrayList<>();
        File[] zones = new File("/sys/class/thermal").listFiles((folder, name) -> name.startsWith("thermal_zone"));
        for (File zone : zones == null ? new File[0] : zones) {
            String type = line(new File(zone, "type"));
            if (type != null && DeviceMetrics.isProcessorSensor(type)) sensors.add(new File(zone, "temp"));
        }
    }

    private void findCores() {
        clocks = new ArrayList<>();
        tops = new ArrayList<>();
        for (int core = 0; ; core++) {
            File folder = new File("/sys/devices/system/cpu/cpu" + core);
            if (!folder.exists()) break;
            Integer top = number(new File(folder, "cpufreq/cpuinfo_max_freq"));
            clocks.add(new File(folder, "cpufreq/scaling_cur_freq"));
            tops.add(top == null ? 0 : top);
        }
    }

    /**
     * Those of the readings asked for, the others left as not known.
     *
     * @param frames the running game's, which go with them
     */
    DeviceMetrics.Readings now(DeviceMetrics.Frames frames, Set<Reading> wanted) {
        List<Integer> temperatures = new ArrayList<>();
        if (wanted.contains(Reading.TEMPERATURE)) {
            if (sensors == null) findSensors();
            for (File sensor : sensors) {
                Integer raw = number(sensor);
                if (raw != null) temperatures.add(raw);
            }
        }
        List<DeviceMetrics.Core> cores = new ArrayList<>();
        if (wanted.contains(Reading.CLOCKS)) {
            if (clocks == null) findCores();
            for (int i = 0; i < clocks.size(); i++) {
                Integer clock = number(clocks.get(i));
                cores.add(new DeviceMetrics.Core(clock == null ? 0 : clock, tops.get(i)));
            }
        }
        DeviceMetrics.Memory memory = null;
        if (wanted.contains(Reading.MEMORY)) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            context.getSystemService(ActivityManager.class).getMemoryInfo(info);
            memory = new DeviceMetrics.Memory(info.totalMem, info.availMem, info.lowMemory);
        }
        DeviceMetrics.Gpu gpu = wanted.contains(Reading.GPU)
                ? DeviceMetrics.Gpu.of(line(new File(GPU + "gpu_busy_percentage")), line(new File(GPU + "gpuclk"))) : null;
        Long game = wanted.contains(Reading.GAME_MEMORY) ? DeviceMetrics.residentBytes(lines(new File("/proc/self/status"))) : null;
        if (wanted.contains(Reading.DRIVER) && driver == null) driver = driver();
        boolean level = wanted.contains(Reading.BATTERY), power = wanted.contains(Reading.POWER);
        return new DeviceMetrics.Readings(frames, level || power ? battery(level, power) : null, temperatures, cores, memory, gpu, game,
                wanted.contains(Reading.DRIVER) ? driver : null);
    }

    private DeviceMetrics.Battery battery(boolean level, boolean power) {
        // (Android keeps the last one: with no receiver this returns it at once)
        Intent last = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager manager = context.getSystemService(BatteryManager.class);
        int percent = level ? manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : -1;
        return new DeviceMetrics.Battery(percent < 0 ? null : percent, level ? extra(last, BatteryManager.EXTRA_TEMPERATURE) : null,
                power ? extra(last, BatteryManager.EXTRA_VOLTAGE) : null,
                power ? manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) : null,
                power && last != null && last.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
    }

    /** This process's Runtime's word, in the log it started over for this game; null until it has said. */
    private String driver() {
        File folder = context.getExternalFilesDir(null);
        if (folder == null) return null;
        long since = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime());
        return DeviceMetrics.driver(new LogFile(new File(folder, LogReport.GAME_LOG)), since);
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

    /** Every line of a small file; none when it can't be read. */
    private static List<String> lines(File file) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new FileReader(file), 4096)) {
            for (String line = in.readLine(); line != null; line = in.readLine()) lines.add(line);
        } catch (IOException e) {
            lines.clear();
        }
        return lines;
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
