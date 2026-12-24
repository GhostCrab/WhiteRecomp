// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.MadeUpGame.PIXEL;
import static io.whiterecomp.android.core.MadeUpGame.VERTEX;
import static io.whiterecomp.android.core.MadeUpGame.join;
import static io.whiterecomp.android.core.MadeUpGame.materialNamed;
import static io.whiterecomp.android.core.MadeUpGame.mesh;
import static io.whiterecomp.android.core.MadeUpGame.model;
import static io.whiterecomp.android.core.MadeUpGame.reading;
import static io.whiterecomp.android.core.MadeUpGame.material;
import static io.whiterecomp.android.core.MadeUpGame.shader;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameShadersTest {
    @TempDir Path folder;

    private final Map<Long, GameShaders.Shader> got = new LinkedHashMap<>();
    private final List<Long> order = new ArrayList<>();

    private GameShaders.Found read(Path game) throws IOException {
        return GameShaders.read(game, s -> {
            order.add(s.hash());
            got.put(s.hash(), s);
        });
    }

    @Test
    void theHashIsTheRuntimes() {
        // (worked out by hand from the Runtime's shader_build, over the two words of the smallest shader)
        assertEquals(0x6a37beb068a75575L, GameShaders.hash(new byte[] {0, 3, -2, -1, -1, -1, 0, 0}, 0, 8));
    }

    @Test
    void findsEachShaderOnceWithItsCodeInEveryArchive() throws IOException {
        new MadeUpGame()
                .file("chr/a.trb", join(new byte[7], shader(VERTEX, 1), new byte[3], shader(PIXEL, 2)))
                .file("vfx/b.xfv", shader(PIXEL, 2))
                .scriptFile("s.bin", shader(PIXEL, 3))
                .zoneFile("z001u", "bg/c.trb", shader(PIXEL, 4))
                .zoneFile("z001u/2", "bg/d.trb", shader(PIXEL, 6))
                .program(join(new byte[5], shader(VERTEX, 5)))
                .write(folder);

        GameShaders.Found found = read(folder);

        assertEquals(2, found.vertex().size());
        assertEquals(4, found.pixel().size());
        assertEquals(6, order.size());
        GameShaders.Shader two = got.get(hash(PIXEL, 2));
        assertTrue(two.pixel());
        assertArrayEquals(shader(PIXEL, 2), two.code());
        assertEquals(Set.of(hash(VERTEX, 5)), found.program());
        assertEquals(0, found.unreadable());
    }

    @Test
    void aShaderCutShortIsNotOne() throws IOException {
        byte[] whole = shader(PIXEL, 1);
        new MadeUpGame().file("a.trb", Arrays.copyOf(whole, whole.length - 4)).write(folder);

        assertTrue(read(folder).pixel().isEmpty());
    }

    @Test
    void theShadersOfOneMaterialBelongTogetherAndNoOthers() throws IOException {
        new MadeUpGame()
                .file("a.trb", join(material(shader(VERTEX, 1), shader(PIXEL, 2), shader(PIXEL, 3)), new byte[9],
                        material(shader(VERTEX, 4), shader(PIXEL, 5)), shader(PIXEL, 6)))
                .write(folder);

        GameShaders.Found found = read(folder);

        assertEquals(Set.of(pair(1, 2), pair(1, 3), pair(4, 5)), found.materials());
        assertTrue(found.effects().isEmpty());
    }

    @Test
    void outsideAMaterialAPixelShaderGoesWithTheVertexShaderBeforeIt() throws IOException {
        new MadeUpGame()
                .file("a.xfv", join(shader(PIXEL, 1), shader(VERTEX, 2), shader(PIXEL, 3), new byte[4], shader(VERTEX, 4), shader(PIXEL, 5)))
                .file("b.xfv", shader(PIXEL, 6))
                .write(folder);

        GameShaders.Found found = read(folder);

        assertEquals(Set.of(pair(2, 3), pair(4, 5)), found.effects());
        assertTrue(found.materials().isEmpty());
    }

    @Test
    void movesAndSoundsAreNotRead() throws IOException {
        new MadeUpGame()
                .file("a.scd", shader(PIXEL, 1))
                .file("a.imgb", shader(PIXEL, 2))
                .file("sound/pack/a.wpd", shader(PIXEL, 3))
                .write(folder);

        assertTrue(read(folder).pixel().isEmpty());
    }

    @Test
    void anEntryThatCantBeReadIsCountedAndTheRestIsRead() throws IOException {
        new MadeUpGame().file("a.trb", shader(PIXEL, 1)).file("b.trb", shader(PIXEL, 2)).file("c.trb", shader(PIXEL, 3)).write(folder);
        Path data = folder.resolve("white_data/sys/white_imgu.win32.bin");
        byte[] bytes = Files.readAllBytes(data);
        bytes[2048] = 0; // (the second entry is packed: not zlib any more)
        Files.write(data, Arrays.copyOf(bytes, 4096)); // (and the third lies past the end, as a cut-off download leaves it)

        GameShaders.Found found = read(folder);

        assertEquals(Set.of(hash(PIXEL, 1)), found.pixel());
        assertEquals(2, found.unreadable());
    }

    @Test
    void theJapaneseListsAreReadWhereTheOthersArentThere() throws IOException {
        new MadeUpGame().file("a.trb", shader(PIXEL, 1)).scriptFile("b.bin", shader(PIXEL, 2)).write(folder);
        Path sys = folder.resolve("white_data/sys");
        Files.move(sys.resolve("filelistu.win32.bin"), sys.resolve("filelistc.win32.bin"));
        Files.move(sys.resolve("white_imgu.win32.bin"), sys.resolve("white_imgc.win32.bin"));
        Files.move(sys.resolve("filelist_scru.win32.bin"), sys.resolve("filelist_scrc.win32.bin"));
        Files.move(sys.resolve("white_scru.win32.bin"), sys.resolve("white_scrc.win32.bin"));

        assertEquals(2, read(folder).pixel().size());
    }

    @Test
    void aFolderWithoutTheArchivesIsRefused() {
        assertThrows(IOException.class, () -> read(folder));
    }

    @Test
    void theReadingSaysHowFarItIsAndEndsWhenToldTo() throws IOException {
        new MadeUpGame().file("a.trb", shader(PIXEL, 1)).file("b.trb", shader(PIXEL, 2)).zoneFile("z001u", "c.trb", shader(PIXEL, 3)).write(folder);
        List<String> said = new ArrayList<>();

        GameShaders.read(folder, s -> {}, (done, of) -> said.add(done + "/" + of));

        assertEquals("4/4", said.get(said.size() - 1)); // (the zone's list is a file too)
        assertThrows(IllegalStateException.class, () -> GameShaders.read(folder, s -> {
            throw new IllegalStateException("cancelled");
        }));
    }

    @Test
    void aMeshIsDrawnByItsMaterialsShadersWithItsOwnVertexShape() throws IOException {
        // (position as SHORT4 and coordinates as two half floats in 20 bytes; the shader wants a color too, which the mesh hasn't)
        byte[] vertex = reading(1, new int[] {0, 0}, new int[] {10, 0}, new int[] {5, 0});
        new MadeUpGame()
                .file("chr/a.trb", join(materialNamed("skin", vertex, shader(PIXEL, 2)), materialNamed("hair", vertex, shader(PIXEL, 3)),
                        model(mesh("skin", "", 3, 20, new int[] {0, 4, 4, 0}, new int[] {8, 2, 2, 8}))))
                .write(folder);

        GameShaders.Found found = read(folder);

        GameShaders.Draw draw = found.draws().keySet().iterator().next();
        assertEquals(1, found.draws().size());
        assertEquals(new GameShaders.Pair(GameShaders.hash(vertex, 0, vertex.length), hash(PIXEL, 2)), new GameShaders.Pair(draw.vertex(), draw.pixel()));
        assertEquals(Set.of(0x18), found.draws().get(draw)); // (the material's flag word)
        assertEquals(3, draw.layout().attributes());
        assertEquals(2, draw.layout().buffers());
        ByteBuffer block = draw.layout().block().duplicate().order(ByteOrder.LITTLE_ENDIAN);
        // register, buffer, format, 0, place, 0: position, color (zeros from buffer 15), coordinates
        assertEquals(0x0000_0000_0007_0000L, block.getLong(0));
        assertEquals(0x0000_0000_00ff_0f01L, block.getLong(8));
        assertEquals(0x0000_0008_000f_0002L, block.getLong(16));
        assertEquals(20, block.getShort(128));
        assertEquals(15, block.get(134));
    }

    @Test
    void aMeshThatNamesAMaterialOfAnotherFileIsDrawnWithIt() throws IOException {
        byte[] vertex = reading(1, new int[] {0, 0});
        new MadeUpGame()
                .file("bg/area.trb", model(mesh("rock", "stone", 0, 12, new int[] {0, 1, 3, 0})))
                .zoneFile("z001u", "bg/shared.trb", materialNamed("stone", vertex, shader(PIXEL, 2)))
                .write(folder);

        GameShaders.Found found = read(folder);

        assertEquals(1, found.draws().size());
        assertEquals(2, found.draws().keySet().iterator().next().layout().block().get(2)); // FLOAT3
    }

    private static long hash(boolean pixel, int number) {
        byte[] code = shader(pixel, number);
        return GameShaders.hash(code, 0, code.length);
    }

    private static GameShaders.Pair pair(int vertex, int pixel) {
        return new GameShaders.Pair(hash(VERTEX, vertex), hash(PIXEL, pixel));
    }
}
