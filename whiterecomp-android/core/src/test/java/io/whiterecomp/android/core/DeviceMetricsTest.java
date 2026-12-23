// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the lines the Dock shows, from what a device's sensors say, or don't.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.DeviceMetrics.Battery;
import io.whiterecomp.android.core.DeviceMetrics.Core;
import io.whiterecomp.android.core.DeviceMetrics.Frames;
import io.whiterecomp.android.core.DeviceMetrics.Line;
import io.whiterecomp.android.core.DeviceMetrics.Memory;
import io.whiterecomp.android.core.DeviceMetrics.Readings;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeviceMetricsTest {
    private static final long GIB = 1L << 30;

    private static List<Line> battery(Integer percent, Integer tenths, Integer milliVolts, Integer current, boolean plugged) {
        return DeviceMetrics.lines(new Readings(null, new Battery(percent, tenths, milliVolts, current, plugged), List.of(), List.of(), null));
    }

    private static List<Line> temperatures(Integer... raw) {
        return DeviceMetrics.lines(new Readings(null, null, List.of(raw), List.of(), null));
    }

    private static List<Line> clocks(Core... cores) {
        return DeviceMetrics.lines(new Readings(null, null, List.of(), List.of(cores), null));
    }

    private static List<Line> frames(int count, long total, long longest, long sinceLast) {
        return DeviceMetrics.lines(new Readings(new Frames(count, total, longest, sinceLast), null, List.of(), List.of(), null));
    }

    @Test
    void everythingADeviceGives() {
        // (the Nova's clocks and temperatures; its battery's current is made up: it was only seen plugged in)
        List<Line> lines = DeviceMetrics.lines(new Readings(new Frames(60, 1_002_000, 18_240, 9_000),
                new Battery(80, 312, 3950, -1_620_000, false), List.of(61_200, 64_800, 58_000),
                List.of(new Core(1_785_600, 2_016_000), new Core(1_785_600, 2_016_000), new Core(2_054_400, 2_803_200), new Core(3_187_200, 3_187_200)),
                new Memory(7 * GIB + GIB / 2, 3 * GIB)));
        assertEquals(List.of(new Line("FPS", "59.9"), new Line("Frame time", "16.7 ms · worst 18.2 ms"),
                new Line("Battery", "80% · 31 °C"), new Line("Power", "6.4 W"), new Line("Processor", "65 °C"),
                new Line("CPU clocks", "1.8 · 2.1 · 3.2 GHz"), new Line("Memory", "4.5 of 7.5 GB")), lines);
    }

    @Test
    void whatCantBeReadIsLeftOut() {
        assertEquals(List.of(), DeviceMetrics.lines(new Readings(null, null, List.of(), List.of(), null)));
        assertEquals(List.of(), battery(null, null, null, null, false));
        assertEquals(List.of(new Line("Battery", "80%")), battery(80, null, null, null, false));
        assertEquals(List.of(new Line("Battery", "25 °C")), battery(null, 250, 4184, null, false));
    }

    @Test
    void framesAreCountedOverTheTimeTheyTook() {
        assertEquals(List.of(new Line("FPS", "30.0"), new Line("Frame time", "33.3 ms · worst 50.0 ms")), frames(30, 1_000_000, 50_000, 20_000));
        // (more of them than the hook keeps: less than a second's)
        assertEquals(new Line("FPS", "1000.0"), frames(500, 500_000, 2_000, 0).get(0));
    }

    @Test
    void aFrameThatIsLongInComingCountsBeforeItIsThere() {
        assertEquals(List.of(new Line("FPS", "10.0"), new Line("Frame time", "100.0 ms · worst 500.0 ms")), frames(10, 500_000, 60_000, 500_000));
        assertEquals(List.of(new Line("FPS", "0.0"), new Line("Frame time", "2500.0 ms · worst 2500.0 ms")), frames(0, 0, 0, 2_500_000));
    }

    @Test
    void noFrameYetHasNoLines() {
        assertEquals(List.of(), frames(0, 0, 0, 0));
    }

    @Test
    void powerIsTheBatterysCurrentTimesItsVoltage() {
        Line power = new Line("Power", "8.0 W");
        assertEquals(power, battery(50, 300, 4000, -2_000_000, false).get(1));
        assertEquals(power, battery(50, 300, 4000, 2_000_000, false).get(1)); // (a maker's choice of sign)
        assertEquals(power, battery(50, 300, 4000, -2_000, false).get(1)); // (and of unit: some give mA)
    }

    @Test
    void aBatteryThatGivesNoCurrentHasNoPowerLine() {
        assertEquals(1, battery(50, 300, 4000, 0, false).size());
        assertEquals(1, battery(50, 300, null, -2_000_000, false).size());
        assertEquals(1, battery(50, 300, 4000, Integer.MIN_VALUE, false).size()); // (Android's "not known")
    }

    @Test
    void pluggedInTheBatteryDoesntTellWhatTheDeviceDraws() {
        assertEquals(new Line("Power", "Plugged in"), battery(80, 250, 4184, 0, true).get(1));
        assertEquals(new Line("Power", "Plugged in"), battery(50, 250, 4184, 1_500_000, true).get(1));
    }

    @Test
    void theHottestSensorCountsInWhateverUnitItIs() {
        assertEquals(List.of(new Line("Processor", "65 °C")), temperatures(61_200, 64_800));
        assertEquals(List.of(new Line("Processor", "61 °C")), temperatures(61));
        assertEquals(List.of(new Line("Processor", "61 °C")), temperatures(612));
        // (what a sensor that is off says)
        assertEquals(List.of(new Line("Processor", "61 °C")), temperatures(-40_960, 0, 61_000, 200_000));
        assertEquals(List.of(), temperatures(-40_960, 0));
    }

    @Test
    void coresOfOneKindShareAClockTheFastestOfThem() {
        assertEquals(List.of(new Line("CPU clocks", "1.2 · 2.8 GHz")),
                clocks(new Core(300_000, 2_016_000), new Core(1_200_000, 2_016_000), new Core(2_800_000, 2_803_200)));
        assertEquals(List.of(new Line("CPU clocks", "0.3 GHz")), clocks(new Core(300_000, 2_016_000)));
        // (a core that is switched off gives none)
        assertEquals(List.of(new Line("CPU clocks", "2.8 GHz")), clocks(new Core(0, 2_016_000), new Core(2_800_000, 2_803_200)));
    }

    @Test
    void theProcessorsSensorsAreKnownByTheirNames() {
        // (the Nova's and the Thor Max's, then other makers')
        for (String type : List.of("cpu-1-0", "cpuss-2", "gpuss-7", "mtktscpu", "soc_max", "soc_thermal", "BIG", "LITTLE", "G3D")) {
            assertTrue(DeviceMetrics.isProcessorSensor(type), type);
        }
        // (socd is the battery's state of charge)
        for (String type : List.of("socd", "battery", "xo-therm", "ddr", "pm8550b_lite_tz", "wls-therm", "camera-0", "")) {
            assertFalse(DeviceMetrics.isProcessorSensor(type), type);
        }
    }
}
