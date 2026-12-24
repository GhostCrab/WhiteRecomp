// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The combinations that the game's models draw with, from the game files. The files say which pair draws which vertex shape
 * ({@code GameShaders}), and each material has a word of flags (the first two bytes of its {@code PRAM} block) from which the game's code sets the
 * drawing state: culling, the alpha test, blending and writing depth. How the code reads that word was traced in the translated game
 * (docs/upstream-touchpoints.md, "A material's drawing state"); what it sets besides (the targets, the stencil, the depth test) is the same for
 * every model in a pass.
 *
 * <p>Two passes come out: the scene's, with the material's own pair, and the depth passes (before the scene, and into the shadow maps), with the
 * material's vertex shader and three pixel shaders of the game's program: those that its depth passes' code makes and draws with.
 *
 * <p>Effects ({@link #effects}) are another matter: their pairs and the shapes of their vertices are in the files, their drawing state is set
 * as they are drawn and wasn't traced, so the states there are a choice. The program's own passes aren't made at all.
 */
public final class ModelCombinations {
    /**
     * Counts up with every change of what comes out of the game's files (here, in GameShaders, GameModels or VertexLayout), so that the list a
     * device has kept (GameCombinations) is made again.
     */
    static final int RULE = 1;

    /**
     * Which variants to add: multisampling (anti-aliasing) and interlaced 3D each need their own combinations, and {@code fading} those of a
     * model that fades by its opacity, which the code allows and no list has yet.
     */
    public record Options(boolean antiAliased, boolean interlaced, boolean fading) {}

    /** Why a recorded combination isn't among these. */
    public enum Gap {
        /** Neither the files nor the program hold one of its shaders: the Runtime's own. */
        RUNTIME,
        /** A pair of shaders of the game's program, which its code draws with. */
        PROGRAM,
        /** A pair of an effect's data, whose vertex shape isn't read. */
        EFFECT,
        /** A material's pair or vertex shader in a vertex shape that no mesh of it has. */
        SHAPE,
        /** Its pair and vertex shape are known, its drawing state isn't one the rule gives. */
        STATE,
        /** A material pair that no mesh draws, or anything else. */
        OTHER
    }

    // the material's flag word, as the game's code reads it
    private static final int BLEND = 0x1;
    private static final int ALPHA_TEST = 0x2;
    private static final int COVERAGE = 0x4; // the alpha test, and coverage where there are several samples; never blended
    private static final int SINGLE_SIDED = 0x8;
    private static final int WRITES_DEPTH = 0x10;
    private static final int ADDITIVE = 0x100;
    private static final int SUBTRACTIVE = 0x200;
    private static final int NEVER_FADES_BY_TEST = 0x800; // (seen in the lists: such a material's alpha test never comes on by itself)

    // the program's pixel shaders of the depth passes, by their hashes in the pinned game: the code makes four and draws with these three
    private static final long BEFORE_SCENE = 0xa0f0783dd35abc07L;
    private static final long[] SHADOW_MAPS = {0x70ecbad5e60d362fL, 0xb64c87b33e2d1a32L};
    // blend: to the inverse of the source's alpha or to one, added or reverse-subtracted: the four that the lists show effects drawn with
    private static final int[][] EFFECT_BLENDS = {{6, 1}, {2, 1}, {6, 3}, {2, 3}};

    private static final int STATE = 64; // the key's part before the vertex shape, from its offset 0
    private static final int SCENE_TARGET = 44; // VK_FORMAT_B8G8R8A8_UNORM, with D24S8
    private static final int SCENE_DEPTH = 129;
    private static final int DEPTH_TARGET = 100; // VK_FORMAT_R32_SFLOAT, with X8D24
    private static final int DEPTH_DEPTH = 125;

    private final GameShaders.Found found;
    private final Map<Shape, Set<Integer>> shapes = new LinkedHashMap<>();
    private final Map<Long, Boolean> depthPixels = new LinkedHashMap<>(); // (true: the pass before the scene, false: a shadow map's)

    /** A vertex shader with a vertex shape that some mesh draws it with. */
    private record Shape(long vertex, VertexLayout layout) {}

    /** From the game's files alone. */
    public ModelCombinations(GameShaders.Found found) {
        this(found, new ShaderList());
    }

    /** {@code recorded} can name more of the program's pixel shaders that draw the depth passes, should another copy of the game have others. */
    public ModelCombinations(GameShaders.Found found, ShaderList recorded) {
        this.found = found;
        if (found.program().contains(BEFORE_SCENE)) depthPixels.put(BEFORE_SCENE, true);
        for (long pixel : SHADOW_MAPS) {
            if (found.program().contains(pixel)) depthPixels.put(pixel, false);
        }
        found.draws().forEach((draw, flags) -> shapes.computeIfAbsent(new Shape(draw.vertex(), draw.layout()), s -> new LinkedHashSet<>()).addAll(flags));
        for (ByteBuffer record : recorded.records()) {
            long pixel = record.getLong(8);
            if (record.getInt(16 + 44) == DEPTH_TARGET && record.getInt(16 + 60) == DEPTH_DEPTH && found.program().contains(pixel)
                    && shapes.containsKey(new Shape(record.getLong(0), layoutOf(record)))) {
                // (the pass before the scene draws with a depth bias, the shadow maps' don't)
                depthPixels.putIfAbsent(pixel, record.get(16 + 15) != 0);
            }
        }
    }

    public ShaderList list(Options options) {
        ShaderList list = new ShaderList();
        found.draws().forEach((draw, materials) -> {
            boolean depthWritten = found.depthWriting().contains(draw.pixel());
            for (int flags : materials) {
                for (byte[] state : sceneStates(flags, options.fading())) {
                    add(list, draw.vertex(), draw.pixel(), draw.layout(), state, options, true);
                    if (depthWritten) { // (the Runtime leaves such a shader's depth write out where nothing reads the depth)
                        state[19] = 1;
                        add(list, draw.vertex(), draw.pixel(), draw.layout(), state, options, true);
                    }
                }
            }
        });
        shapes.forEach((shape, materials) -> {
            for (int flags : materials) {
                depthPixels.forEach((pixel, beforeScene) -> {
                    for (byte[] state : depthStates(flags, beforeScene)) add(list, shape.vertex(), pixel, shape.layout(), state, options, true);
                });
            }
        });
        return list;
    }

    /**
     * The effects' combinations, as far as they go: every effect pair with each vertex shape its data holds, drawn without depth writing and
     * with the depth test "less or equal", with or without culling and the alpha test, in the four ways of blending. Neither all that effects
     * draw with nor only that: a choice by what the lists show (ticket 70).
     */
    public ShaderList effects(Options options) {
        ShaderList list = new ShaderList();
        for (GameShaders.Draw draw : found.effectDraws()) {
            for (int[] blend : EFFECT_BLENDS) {
                for (int cull = 1; cull <= 3; cull++) {
                    for (int test = 0; test <= 1; test++) {
                        byte[] state = state(cull, test, 0, SCENE_TARGET, SCENE_DEPTH, new byte[4]);
                        state[23] = 0; // no stencil
                        blend(state, blend[0], blend[1]);
                        add(list, draw.vertex(), draw.pixel(), draw.layout(), state, options, false);
                    }
                }
            }
        }
        return list;
    }

    /** Why the recorded combination isn't in {@code listed}, or nothing when it is. */
    public Gap gap(ByteBuffer record, ShaderList listed) {
        if (listed.records().contains(record)) return null;
        long vertex = record.getLong(0);
        long pixel = record.getLong(8);
        if (!found.vertex().contains(vertex) || !found.pixel().contains(pixel)) return Gap.RUNTIME;
        GameShaders.Pair pair = new GameShaders.Pair(vertex, pixel);
        VertexLayout layout = layoutOf(record);
        if (found.program().contains(vertex) && found.program().contains(pixel)) return Gap.PROGRAM;
        if (found.effects().contains(pair)) return Gap.EFFECT;
        if (found.materials().contains(pair)) {
            if (found.draws().containsKey(new GameShaders.Draw(vertex, pixel, layout))) return Gap.STATE;
            return found.draws().keySet().stream().anyMatch(d -> d.vertex() == vertex && d.pixel() == pixel) ? Gap.SHAPE : Gap.OTHER;
        }
        if (depthPixels.containsKey(pixel)) return shapes.containsKey(new Shape(vertex, layout)) ? Gap.STATE : Gap.SHAPE;
        return Gap.OTHER;
    }

    /** The scene pass. */
    private static List<byte[]> sceneStates(int flags, boolean fading) {
        int cull = (flags & SINGLE_SIDED) != 0 ? 2 : 1;
        int test = (flags & (ALPHA_TEST | COVERAGE)) != 0 ? 1 : 0;
        int blend = (flags & BLEND) != 0 && (flags & COVERAGE) == 0 ? 1 : 0;
        List<byte[]> states = new ArrayList<>();
        states.add(sceneState(flags, cull, test, blend));
        // (the game's code turns the test on, without blending, for some objects that fade)
        if ((flags & (COVERAGE | NEVER_FADES_BY_TEST)) == 0 && (test == 0 || blend != 0)) states.add(sceneState(flags, cull, 1, 0));
        // (and blending on for others whose opacity is below 1)
        if (fading && (flags & (BLEND | COVERAGE)) == 0) states.add(sceneState(flags, cull, test, 1));
        return states;
    }

    private static byte[] sceneState(int flags, int cull, int test, int blend) {
        byte[] state = state(cull, test, (flags & WRITES_DEPTH) != 0 ? 1 : 0, SCENE_TARGET, SCENE_DEPTH, new byte[] {1, 1, 3, 8});
        if (blend != 0) blend(state, (flags & (ADDITIVE | SUBTRACTIVE)) != 0 ? 2 : 6, (flags & SUBTRACTIVE) != 0 ? 3 : 1);
        return state;
    }

    /** Blending of the source by its alpha onto the target by {@code to}, {@code how} (Direct3D's numbers), for color and alpha alike. */
    private static void blend(byte[] state, int to, int how) {
        state[33] = 1;
        for (int i = 34; i < 40; i += 3) {
            state[i] = 5;
            state[i + 1] = (byte) to;
            state[i + 2] = (byte) how;
        }
    }

    /** The depth passes: no blending; the shadow maps draw a single-sided material's back faces, or its front faces. */
    private static List<byte[]> depthStates(int flags, boolean beforeScene) {
        boolean single = (flags & SINGLE_SIDED) != 0;
        int[] culls = beforeScene ? new int[] {single ? 2 : 1} : single ? new int[] {3, 2} : new int[] {1};
        int[] tests = (flags & (ALPHA_TEST | COVERAGE)) != 0 ? new int[] {0, 1} : new int[] {0};
        List<byte[]> states = new ArrayList<>();
        for (int cull : culls) {
            for (int test : tests) {
                for (int depthLeftOut = 0; depthLeftOut <= 1; depthLeftOut++) {
                    byte[] state = state(cull, test, 1, DEPTH_TARGET, DEPTH_DEPTH, new byte[] {1, 3, 3, 7});
                    state[15] = (byte) (beforeScene ? 1 : 0);
                    state[19] = (byte) depthLeftOut;
                    states.add(state);
                }
            }
        }
        return states;
    }

    /** What every model's draw has: a triangle list, filled, one target with all its colors, the depth test "less or equal", and the stencil. */
    private static byte[] state(int cull, int test, int depthWrite, int target, int depthFormat, byte[] stencil) {
        ByteBuffer s = ByteBuffer.allocate(STATE).order(ByteOrder.LITTLE_ENDIAN);
        s.put(8, (byte) 3).put(9, (byte) cull).put(10, (byte) 3).put(13, (byte) 1).put(16, (byte) test).put(17, (byte) 1)
                .put(20, (byte) 1).put(21, (byte) depthWrite).put(22, (byte) 4).put(23, (byte) 1).put(40, (byte) 0xf);
        for (int i = 0; i < 4; i++) s.put(25 + i, stencil[i]).put(29 + i, stencil[i]);
        s.putInt(44, target).putInt(60, depthFormat);
        return s.array();
    }

    /** @param coverage whether, with several samples, a tested draw may come with coverage in place of the test: a model's may */
    private static void add(ShaderList list, long vertex, long pixel, VertexLayout layout, byte[] state, Options options, boolean coverage) {
        ByteBuffer record = ByteBuffer.allocate(16 + STATE + VertexLayout.BLOCK).order(ByteOrder.LITTLE_ENDIAN);
        record.putLong(vertex).putLong(pixel).put(state).put(layout.block().duplicate());
        record.put(16 + 11, (byte) layout.attributes()).put(16 + 12, (byte) layout.buffers());
        variants(record, options.antiAliased() ? 4 : 1, options.interlaced(), coverage, list::add);
    }

    /**
     * A combination as it is drawn with no option that needs others, and the variants of it that the options need, each given to {@code each}.
     * They follow from the record alone, so that a kept list serves every choice of the options (GameCombinations).
     *
     * @param samples of MSAA; 1 for none
     */
    static void variants(ByteBuffer record, int samples, boolean interlaced, boolean coverage, Consumer<ByteBuffer> each) {
        each.accept(record);
        if (interlaced) {
            ByteBuffer lines = copy(record);
            lines.put(16 + 19, (byte) (lines.get(16 + 19) | 2));
            each.accept(lines);
        }
        if (samples > 1 && record.getInt(16 + 44) == SCENE_TARGET) {
            ByteBuffer several = copy(record);
            several.put(16 + 17, (byte) samples);
            each.accept(several);
            if (coverage && several.get(16 + 16) == 1) { // (with several samples, the game's hair draws with coverage in place of the test)
                ByteBuffer covered = copy(several);
                covered.put(16 + 16, (byte) 0).put(16 + 18, (byte) 1);
                each.accept(covered);
            }
        }
    }

    private static ByteBuffer copy(ByteBuffer record) {
        return ByteBuffer.wrap(Arrays.copyOf(record.array(), record.array().length)).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static VertexLayout layoutOf(ByteBuffer record) {
        byte[] block = new byte[VertexLayout.BLOCK];
        System.arraycopy(record.array(), 16 + STATE, block, 0, block.length);
        return new VertexLayout(record.get(16 + 11) & 0xff, record.get(16 + 12) & 0xff, ByteBuffer.wrap(block).asReadOnlyBuffer());
    }
}
