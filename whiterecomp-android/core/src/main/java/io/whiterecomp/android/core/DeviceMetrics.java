// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The lines of numbers the Dock shows: the game's frames first, by the Build's own hook (game-hooks/frames.c), then the device,
 * from what it reads (app/.../DeviceReadings.java). What a game or a device doesn't give has no line. Makers disagree on units
 * and signs, so those are settled here.
 */
public final class DeviceMetrics {
    private DeviceMetrics() {}

    /**
     * The frames the game drew in the last second, by the game's clock, which stands still while the Dock holds it. In microseconds.
     *
     * @param total how long they took together
     * @param longest the one that took longest
     * @param sinceLast how long ago the last one came
     */
    public record Frames(int count, long total, long longest, long sinceLast) {}

    /**
     * The battery, as Android's BatteryManager has it; null for what it doesn't say.
     *
     * @param tenthsOfDegree its temperature
     * @param current now, in microamperes by Android's rule, in milliamperes on some devices, above or below 0
     */
    public record Battery(Integer percent, Integer tenthsOfDegree, Integer milliVolts, Integer current, boolean pluggedIn) {}

    /** A CPU core's clock now (0: it is switched off) and the highest it goes to, in kHz. */
    public record Core(int now, int top) {}

    /** In bytes. */
    public record Memory(long total, long available) {}

    /**
     * @param frames null: none yet, or this game doesn't count them
     * @param battery null: none known
     * @param processorSensors what the sensors that {@link #isProcessorSensor} knows say, as they say it
     * @param cores in the device's order
     * @param memory null: not known
     */
    public record Readings(Frames frames, Battery battery, List<Integer> processorSensors, List<Core> cores, Memory memory) {}

    /** A line of the Dock. */
    public record Line(String label, String value) {}

    /** A frame this long in coming (microseconds) counts at once: a game that stands still isn't at 60 FPS. */
    private static final long LATE = 100_000;
    /** Below this many microamperes no game runs: the number is in milliamperes. */
    private static final int LEAST_MICROAMPERES = 10_000;
    private static final int COLDEST = 1;
    private static final int HOTTEST = 130; // (degrees: past what a processor survives, a sensor is off or something else)
    private static final double GB = 1L << 30;

    // The CPU's and the GPU's sensors by their names in /sys/class/thermal: Qualcomm's (seen on the Nova and the Thor Max), then
    // MediaTek's, Google's and Samsung's (from their published kernels, not seen). Plain "soc..." would take in the battery's state of charge
    private static final Pattern PROCESSOR_SENSOR = Pattern.compile("(cpu|gpu|mtktscpu|soc[-_](max|thermal)).*|big|mid|little|g3d");

    /** Whether a sensor of that name in /sys/class/thermal is the CPU's or the GPU's. */
    public static boolean isProcessorSensor(String type) {
        return PROCESSOR_SENSOR.matcher(type.toLowerCase(Locale.ROOT)).matches();
    }

    public static List<Line> lines(Readings readings) {
        List<Line> lines = new ArrayList<>();
        if (readings.frames() != null) addFrames(lines, readings.frames());
        if (readings.battery() != null) {
            add(lines, "Battery", battery(readings.battery()));
            add(lines, "Power", power(readings.battery()));
        }
        add(lines, "Processor", hottest(readings.processorSensors()));
        add(lines, "CPU clocks", clocks(readings.cores()));
        Memory memory = readings.memory();
        if (memory != null && memory.total() > 0) {
            add(lines, "Memory", number((memory.total() - memory.available()) / GB) + " of " + number(memory.total() / GB) + " GB");
        }
        return Collections.unmodifiableList(lines);
    }

    private static void add(List<Line> lines, String label, String value) {
        if (!value.isEmpty()) lines.add(new Line(label, value));
    }

    /** The last second's frame rate, frame time and longest frame time, both in milliseconds. */
    record Rate(double fps, double frame, double longest) {}

    /** What the Dock and the Metrics display say of the frames; null when none has come yet. */
    static Rate rate(Frames frames) {
        boolean late = frames.sinceLast() > LATE;
        long total = frames.total() + (late ? frames.sinceLast() : 0);
        long longest = late ? Math.max(frames.longest(), frames.sinceLast()) : frames.longest();
        if (total <= 0) return null;
        return new Rate(frames.count() * 1e6 / total, total / 1e3 / Math.max(1, frames.count()), longest / 1e3);
    }

    private static void addFrames(List<Line> lines, Frames frames) {
        Rate rate = rate(frames);
        if (rate == null) return;
        add(lines, "FPS", number(rate.fps()));
        add(lines, "Frame time", number(rate.frame()) + " ms · worst " + number(rate.longest()) + " ms");
    }

    private static String battery(Battery battery) {
        List<String> parts = new ArrayList<>();
        if (battery.percent() != null) parts.add(battery.percent() + "%");
        if (battery.tenthsOfDegree() != null) parts.add(degrees(battery.tenthsOfDegree() / 10.0));
        return String.join(" · ", parts);
    }

    /** What the device draws: known only while it runs on the battery. */
    private static String power(Battery battery) {
        if (battery.pluggedIn()) return "Plugged in";
        Integer current = battery.current();
        if (battery.milliVolts() == null || current == null || current == 0 || current == Integer.MIN_VALUE) return "";
        double microAmperes = Math.abs(current);
        if (microAmperes < LEAST_MICROAMPERES) microAmperes *= 1000;
        return number(microAmperes / 1e6 * battery.milliVolts() / 1e3) + " W";
    }

    private static String hottest(List<Integer> sensors) {
        double hottest = 0;
        for (int raw : sensors) {
            // (thousandths of a degree by the kernel's rule, whole ones or tenths on some devices)
            double degrees = raw >= 1000 ? raw / 1000.0 : raw > HOTTEST ? raw / 10.0 : raw;
            if (degrees >= COLDEST && degrees <= HOTTEST) hottest = Math.max(hottest, degrees);
        }
        return hottest == 0 ? "" : degrees(hottest);
    }

    /** One clock for each kind of core, told apart by the highest it goes to: the fastest of them now. */
    private static String clocks(List<Core> cores) {
        List<String> clocks = new ArrayList<>();
        int fastest = 0;
        for (int i = 0; i < cores.size(); i++) {
            fastest = Math.max(fastest, cores.get(i).now());
            if (i + 1 < cores.size() && cores.get(i + 1).top() == cores.get(i).top()) continue;
            if (fastest > 0) clocks.add(number(fastest / 1e6));
            fastest = 0;
        }
        return clocks.isEmpty() ? "" : String.join(" · ", clocks) + " GHz";
    }

    private static String degrees(double degrees) {
        return Math.round(degrees) + " °C";
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
