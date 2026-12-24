// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.MadeUpGame.PIXEL;
import static io.whiterecomp.android.core.MadeUpGame.VERTEX;
import static io.whiterecomp.android.core.MadeUpGame.join;
import static io.whiterecomp.android.core.MadeUpGame.materialNamed;
import static io.whiterecomp.android.core.MadeUpGame.mesh;
import static io.whiterecomp.android.core.MadeUpGame.model;
import static io.whiterecomp.android.core.MadeUpGame.reading;
import static io.whiterecomp.android.core.MadeUpGame.shader;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Two materials with meshes of the same flag byte, "skin" and "rock", one with another, "hair", a pair of the program's and an effect's. */
class LikelyCombinationsTest {
    private static final byte[] VS = reading(1, new int[] {0, 0}, new int[] {5, 0});
    private static final byte[] DEPTH_PS = shader(PIXEL, 9);
    private static final LikelyCombinations.Options NONE = new LikelyCombinations.Options(false, false);

    @TempDir Path folder;
    private GameShaders.Found found;

    @BeforeEach
    void readAGame() throws IOException {
        int[][] shape = {{0, 4, 4, 0}, {8, 2, 2, 8}};
        new MadeUpGame()
                .file("a.trb", join(materialNamed("skin", VS, shader(PIXEL, 2)), materialNamed("rock", VS, shader(PIXEL, 3)),
                        materialNamed("hair", VS, shader(PIXEL, 4)),
                        model(mesh("skin", "", 3, 12, shape), mesh("rock", "", 3, 12, shape), mesh("hair", "", 1, 16, shape))))
                .file("vfx.xfv", join(shader(VERTEX, 7), shader(PIXEL, 8)))
                .program(join(shader(VERTEX, 5), DEPTH_PS))
                .write(folder);
        found = GameShaders.read(folder, s -> {});
    }

    @Test
    void aStateRecordedForOneMeshGoesToOtherMeshesOfItsFlags() {
        ShaderList recorded = list(scene(VS, shader(PIXEL, 2), 12, 2, 0));

        ShaderList likely = new LikelyCombinations(found, recorded).list(NONE, 0.07, 0);

        // each pair in its own mesh's shape, with the one state there is
        assertEquals(list(scene(VS, shader(PIXEL, 2), 12, 2, 0), scene(VS, shader(PIXEL, 3), 12, 2, 0), scene(VS, shader(PIXEL, 4), 16, 2, 0))
                .records(), likely.records());
        assertEquals(0, ShaderList.read(likely.bytes()).orElseThrow(AssertionError::new).broken());
    }

    @Test
    void theOptionsAddTheirVariants() {
        ShaderList recorded = list(scene(VS, shader(PIXEL, 2), 12, 2, 1)); // the alpha test on

        ShaderList likely = new LikelyCombinations(found, recorded).list(new LikelyCombinations.Options(true, true), 0, 0);

        // per draw: as recorded, interlaced, 4 samples, 4 samples with coverage in place of the test
        assertEquals(12, likely.size());
        ByteBuffer coverage = record(VS, shader(PIXEL, 2), 12, 2, 0);
        coverage.put(16 + 17, (byte) 4).put(16 + 18, (byte) 1);
        assertNull(new LikelyCombinations(found, recorded).gap(coverage, likely));
    }

    @Test
    void theDepthPassDrawsAModelsVertexShaderWithTheProgramsPixelShader() {
        ByteBuffer depth = record(VS, DEPTH_PS, 12, 1, 0);
        depth.putInt(16 + 44, 100).putInt(16 + 60, 125);

        ShaderList likely = new LikelyCombinations(found, list(depth)).list(NONE, 0, 0);

        assertEquals(2, likely.size()); // the two shapes the vertex shader is drawn with
    }

    @Test
    void whatIsntAmongThemIsNamedByKind() {
        ShaderList recorded = list(scene(VS, shader(PIXEL, 2), 12, 2, 0));
        LikelyCombinations rule = new LikelyCombinations(found, recorded);
        ShaderList likely = rule.list(NONE, 0, 0);

        assertEquals(LikelyCombinations.Gap.PROGRAM, rule.gap(record(shader(VERTEX, 5), DEPTH_PS, 12, 2, 0), likely));
        assertEquals(LikelyCombinations.Gap.EFFECT, rule.gap(record(shader(VERTEX, 7), shader(PIXEL, 8), 12, 2, 0), likely));
        assertEquals(LikelyCombinations.Gap.STATE, rule.gap(record(VS, shader(PIXEL, 2), 12, 1, 0), likely));
        assertEquals(LikelyCombinations.Gap.SHAPE, rule.gap(record(VS, shader(PIXEL, 2), 99, 2, 0), likely));
        assertEquals(LikelyCombinations.Gap.RUNTIME, rule.gap(record(VS, shader(PIXEL, 99), 12, 2, 0), likely));
    }

    private static ByteBuffer scene(byte[] vertex, byte[] pixel, int stride, int cull, int alphaTest) {
        return record(vertex, pixel, stride, cull, alphaTest);
    }

    /** A combination as the Runtime keeps it, drawing the made-up meshes' shape (a SHORT4 position and FLOAT16_2 coordinates). */
    private static ByteBuffer record(byte[] vertex, byte[] pixel, int stride, int cull, int alphaTest) {
        ByteBuffer r = ByteBuffer.allocate(272).order(ByteOrder.LITTLE_ENDIAN);
        r.putLong(0, GameShaders.hash(vertex, 0, vertex.length)).putLong(8, GameShaders.hash(pixel, 0, pixel.length));
        r.put(16 + 8, (byte) 3).put(16 + 9, (byte) cull).put(16 + 10, (byte) 3).put(16 + 11, (byte) 2).put(16 + 12, (byte) 1)
                .put(16 + 13, (byte) 1).put(16 + 16, (byte) alphaTest).put(16 + 17, (byte) 1).put(16 + 22, (byte) 4).put(16 + 40, (byte) 0xf);
        r.putInt(16 + 44, 44).putInt(16 + 60, 129);
        r.put(16 + 64, (byte) 0).put(16 + 66, (byte) 7); // register 0: SHORT4 at 0
        r.put(16 + 72, (byte) 1).put(16 + 74, (byte) 15).putShort(16 + 76, (short) 8); // register 1: FLOAT16_2 at 8
        r.putShort(16 + 192, (short) stride);
        return r;
    }

    private static ShaderList list(ByteBuffer... records) {
        List<ByteBuffer> all = new ArrayList<>();
        for (ByteBuffer r : records) all.add(r);
        ByteBuffer file = ByteBuffer.allocate(12 + 272 * all.size()).order(ByteOrder.LITTLE_ENDIAN);
        file.put("XRCPL001".getBytes(StandardCharsets.US_ASCII)).putInt(256);
        for (ByteBuffer r : all) file.put(r.array());
        return ShaderList.read(file.array()).orElseThrow(AssertionError::new);
    }
}
