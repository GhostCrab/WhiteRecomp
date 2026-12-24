// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

class ShaderNeedsTest {
    /**
     * The Runtime passes over an interlaced combination while interlaced 3D is off (its own lists hold them from a time it was on): such a one
     * isn't needed, or it would count as one that the driver can't take.
     */
    @Test
    void theInterlacedOnesAreNeededOnlyWhileInterlacedIsOn() {
        byte[] file = MadeUpShaderList.combining(new long[] {1, 2, 1}, new long[] {1, 3, 1}, new long[] {1, 4, 1});
        file[MadeUpShaderList.HEADER + MadeUpShaderList.RECORD + 16 + 19] = 2; // (the second: the interlaced variant)
        file[MadeUpShaderList.HEADER + 2 * MadeUpShaderList.RECORD + 16 + 70] = 1; // (the third: a pixel shader reading a field)
        ShaderList list = ShaderList.read(file).orElseThrow();
        assertEquals(1, ShaderNeeds.of("off", false, list).size());
        assertEquals(3, ShaderNeeds.of("off", true, list).size());
    }

    private static ShaderList list(long[]... combinations) {
        return ShaderList.read(MadeUpShaderList.combining(combinations)).orElseThrow();
    }

    @Test
    void bothListsOnceEachAndOfMsaaOnlyWhatThePickedOneNeeds() {
        ShaderList starter = list(new long[] {1, 2, 1}, new long[] {1, 3, 4}, new long[] {1, 4, 2});
        ShaderList own = list(new long[] {1, 2, 1}, new long[] {1, 5, 0});
        assertEquals(2, ShaderNeeds.of("fxaa4", false, starter, own).size());
        assertEquals(3, ShaderNeeds.of("msaa4", false, starter, own).size());
        assertEquals(3, ShaderNeeds.of("msaa2", false, starter, own).size());
        assertEquals(2, ShaderNeeds.of("off", false, starter, own).size());
    }

    @Test
    void theOptionsThatSayWhatIsNeededAreThoseThatPlayWillSet() throws Exception {
        String[] file = {""};
        OptionsTable.ConfigFile config = new OptionsTable.ConfigFile() {
            @Override
            public String read() {
                return file[0];
            }

            @Override
            public void write(String text) {
                throw new AssertionError("nothing is written for this");
            }

            @Override
            public boolean gameRuns() {
                return false;
            }
        };
        assertEquals(new OptionsTable.ShaderSettings("turnip", "fxaa4", false), new OptionsTable(1, 1).shaderSettings(config));
        file[0] = "XRC_VK_DRIVER=system\nXRC_FXAA=0\nXRC_GAME_ARGS=-MSAA=2\n";
        assertEquals("system", new OptionsTable(1, 1).shaderSettings(config).driver());
        file[0] = "XRC_INTERLACE=1\n";
        assertEquals(true, new OptionsTable(1, 1).shaderSettings(config).interlaced());
    }

    @Test
    void theOptionsThatCanNeedOtherShaders() {
        assertEquals(java.util.List.of("Anti-aliasing", "Graphics driver", "Interlaced 3D"),
                new OptionsTable(1, 1).options().stream().filter(OptionsTable::preparesShaders).map(Option::label).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void theStreamAndTheStatusAsTheHookHasThem() {
        byte[] record = PrepareStream.shader(new GameShaders.Shader(1, true, new byte[] {1, 2, 3, 4}));
        ByteBuffer b = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(2, b.getInt());
        assertEquals(4, b.getInt());
        assertEquals(12, record.length);
        assertEquals(new PrepareStatus("compiling", "", 2, 30, 1, 1, 40, 1),
                PrepareStatus.parse("state=compiling\nwhy=\nvertex=2\npixel=30\nbatches=1\nmade=40\nfailed=1\nstart_ms=5\n"));
        assertEquals(0, PrepareStatus.parse("batches=3\nsaved=0\n").saved());
    }
}
