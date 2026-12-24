// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.MadeUpGame.PIXEL;
import static io.whiterecomp.android.core.MadeUpGame.VERTEX;
import static io.whiterecomp.android.core.MadeUpGame.flagged;
import static io.whiterecomp.android.core.MadeUpGame.join;
import static io.whiterecomp.android.core.MadeUpGame.mesh;
import static io.whiterecomp.android.core.MadeUpGame.model;
import static io.whiterecomp.android.core.MadeUpGame.reading;
import static io.whiterecomp.android.core.MadeUpGame.shader;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The records expected here have the shape of ones that the handhelds recorded for such materials (ticket 70, checked by the PC command). */
class ModelCombinationsTest {
    private static final byte[] VS = reading(1, new int[] {0, 0}, new int[] {5, 0});
    private static final byte[] PS = shader(PIXEL, 2);
    private static final byte[] DEPTH_PS = shader(PIXEL, 9);
    private static final ModelCombinations.Options PLAIN = new ModelCombinations.Options(false, false, false);

    @TempDir Path folder;

    /** A game with one material of these flags on a mesh, and a pair each of the program's and of an effect's. */
    private GameShaders.Found game(int flags) throws IOException {
        int[][] shape = {{0, 4, 4, 0}, {8, 2, 2, 8}};
        new MadeUpGame()
                .file("a.trb", join(flagged("m", flags, VS, PS), model(mesh("m", "", 0, 12, shape))))
                .file("vfx.xfv", join(shader(VERTEX, 7), shader(PIXEL, 8)))
                .program(join(shader(VERTEX, 5), DEPTH_PS))
                .write(folder);
        return GameShaders.read(folder, s -> {});
    }

    @Test
    void aMaterialsFlagsSayHowItIsDrawn() throws IOException {
        // two-sided, alpha tested, writes depth
        ShaderList listed = new ModelCombinations(game(0x812), new ShaderList()).list(PLAIN);

        assertEquals(1, listed.size());
        assertNull(new ModelCombinations(game(0x812), new ShaderList()).gap(record(VS, PS, 1, 1, 1, 0), listed));
        assertEquals(0, ShaderList.read(listed.bytes()).orElseThrow(AssertionError::new).broken());
    }

    @Test
    void aBlendedMaterialBlendsByItsBits() throws IOException {
        // single-sided, blended, additive, no depth write
        GameShaders.Found found = game(0x909);
        ModelCombinations rule = new ModelCombinations(found, new ShaderList());

        ShaderList listed = rule.list(PLAIN);

        ByteBuffer additive = record(VS, PS, 2, 0, 0, 1);
        additive.put(16 + 35, (byte) 2).put(16 + 38, (byte) 2);
        assertNull(rule.gap(additive, listed));
    }

    @Test
    void aMaterialThatCanFadeByTheTestHasThatVariantToo() throws IOException {
        ModelCombinations rule = new ModelCombinations(game(0x18), new ShaderList());

        assertEquals(2, rule.list(PLAIN).size()); // as it is, and with the alpha test on
        assertEquals(3, rule.list(new ModelCombinations.Options(false, false, true)).size()); // and blended
    }

    @Test
    void theOptionsAddTheirVariants() throws IOException {
        ModelCombinations rule = new ModelCombinations(game(0x812), new ShaderList());

        // interlaced; four samples, and with coverage in place of the test
        assertEquals(2, rule.list(new ModelCombinations.Options(false, true, false)).size());
        assertEquals(3, rule.list(new ModelCombinations.Options(true, false, false)).size());
    }

    @Test
    void theDepthPassesDrawWithTheProgramsShaderThatTheListsName() throws IOException {
        ByteBuffer shadow = record(VS, DEPTH_PS, 3, 0, 1, 0); // a single-sided material's back faces into a shadow map
        shadow.putInt(16 + 44, 100).putInt(16 + 60, 125).put(16 + 26, (byte) 3).put(16 + 28, (byte) 7).put(16 + 30, (byte) 3).put(16 + 32, (byte) 7);
        GameShaders.Found found = game(0x818);
        ModelCombinations rule = new ModelCombinations(found, list(shadow));

        ShaderList listed = rule.list(PLAIN);

        assertNull(rule.gap(shadow, listed));
        assertEquals(1 + 4, listed.size()); // the scene's; in the shadow map: either face, with and without its depth write
    }

    @Test
    void anEffectIsDrawnInItsDatasVertexShapeInEveryWayOfBlendingChosen() throws IOException {
        // (position and coordinates as half floats, a color of four bytes)
        byte[] vertex = reading(3, new int[] {0, 0}, new int[] {10, 0}, new int[] {5, 0});
        byte[] pixel = shader(PIXEL, 8);
        new MadeUpGame()
                .file("vfx.xfv", MadeUpGame.effect(join(vertex, pixel), 12, new int[] {0, 7, 2, 10}, new int[] {4, 8, 4, 25}, new int[] {8, 7, 2, 14}))
                .write(folder);
        ModelCombinations rule = new ModelCombinations(GameShaders.read(folder, s -> {}));

        ShaderList effects = rule.effects(PLAIN);

        assertEquals(24, effects.size()); // four ways of blending, three of culling, the alpha test on or off
        ByteBuffer additive = ByteBuffer.allocate(272).order(ByteOrder.LITTLE_ENDIAN);
        additive.putLong(0, GameShaders.hash(vertex, 0, vertex.length)).putLong(8, GameShaders.hash(pixel, 0, pixel.length));
        additive.put(16 + 8, (byte) 3).put(16 + 9, (byte) 1).put(16 + 10, (byte) 3).put(16 + 11, (byte) 3).put(16 + 12, (byte) 1)
                .put(16 + 13, (byte) 1).put(16 + 16, (byte) 1).put(16 + 17, (byte) 1).put(16 + 20, (byte) 1).put(16 + 22, (byte) 4)
                .put(16 + 33, (byte) 1).put(16 + 34, (byte) 5).put(16 + 35, (byte) 2).put(16 + 36, (byte) 1).put(16 + 37, (byte) 5)
                .put(16 + 38, (byte) 2).put(16 + 39, (byte) 1).put(16 + 40, (byte) 0xf);
        additive.putInt(16 + 44, 44).putInt(16 + 60, 129);
        // registers 0 to 2: FLOAT16_2 at 0, D3DCOLOR's place as UBYTE4N at 4, FLOAT16_2 at 8
        additive.put(16 + 66, (byte) 15).put(16 + 72, (byte) 1).put(16 + 74, (byte) 8).putShort(16 + 76, (short) 4)
                .put(16 + 80, (byte) 2).put(16 + 82, (byte) 15).putShort(16 + 84, (short) 8).putShort(16 + 192, (short) 12);
        assertNull(rule.gap(additive, effects));
        assertEquals(0, ShaderList.read(effects.bytes()).orElseThrow(AssertionError::new).broken());
    }

    @Test
    void whatIsntAmongThemIsNamedByKind() throws IOException {
        ModelCombinations rule = new ModelCombinations(game(0x818), new ShaderList());
        ShaderList listed = rule.list(PLAIN);

        assertEquals(ModelCombinations.Gap.PROGRAM, rule.gap(record(shader(VERTEX, 5), DEPTH_PS, 2, 0, 1, 0), listed));
        assertEquals(ModelCombinations.Gap.EFFECT, rule.gap(record(shader(VERTEX, 7), shader(PIXEL, 8), 2, 0, 1, 0), listed));
        assertEquals(ModelCombinations.Gap.STATE, rule.gap(record(VS, PS, 1, 0, 1, 0), listed));
        ByteBuffer otherShape = record(VS, PS, 2, 0, 1, 0);
        otherShape.putShort(16 + 192, (short) 99);
        assertEquals(ModelCombinations.Gap.SHAPE, rule.gap(otherShape, listed));
        assertNotNull(rule.gap(record(VS, shader(PIXEL, 99), 2, 0, 1, 0), listed));
    }

    /** A combination of the scene pass as the Runtime keeps it, drawing the made-up mesh (a SHORT4 position and FLOAT16_2 coordinates). */
    private static ByteBuffer record(byte[] vertex, byte[] pixel, int cull, int alphaTest, int depthWrite, int blend) {
        ByteBuffer r = ByteBuffer.allocate(272).order(ByteOrder.LITTLE_ENDIAN);
        r.putLong(0, GameShaders.hash(vertex, 0, vertex.length)).putLong(8, GameShaders.hash(pixel, 0, pixel.length));
        r.put(16 + 8, (byte) 3).put(16 + 9, (byte) cull).put(16 + 10, (byte) 3).put(16 + 11, (byte) 2).put(16 + 12, (byte) 1)
                .put(16 + 13, (byte) 1).put(16 + 16, (byte) alphaTest).put(16 + 17, (byte) 1).put(16 + 20, (byte) 1)
                .put(16 + 21, (byte) depthWrite).put(16 + 22, (byte) 4).put(16 + 23, (byte) 1).put(16 + 40, (byte) 0xf);
        for (int face : new int[] {25, 29}) r.put(16 + face, (byte) 1).put(16 + face + 1, (byte) 1).put(16 + face + 2, (byte) 3).put(16 + face + 3, (byte) 8);
        if (blend == 1) {
            r.put(16 + 33, (byte) 1).put(16 + 34, (byte) 5).put(16 + 35, (byte) 6).put(16 + 36, (byte) 1)
                    .put(16 + 37, (byte) 5).put(16 + 38, (byte) 6).put(16 + 39, (byte) 1);
        }
        r.putInt(16 + 44, 44).putInt(16 + 60, 129);
        r.put(16 + 66, (byte) 7); // register 0: SHORT4 at 0
        r.put(16 + 72, (byte) 1).put(16 + 74, (byte) 15).putShort(16 + 76, (short) 8); // register 1: FLOAT16_2 at 8
        r.putShort(16 + 192, (short) 12);
        return r;
    }

    private static ShaderList list(ByteBuffer record) {
        ByteBuffer file = ByteBuffer.allocate(12 + 272).order(ByteOrder.LITTLE_ENDIAN);
        file.put("XRCPL001".getBytes(StandardCharsets.US_ASCII)).putInt(256).put(record.array());
        return ShaderList.read(file.array()).orElseThrow(AssertionError::new);
    }
}
