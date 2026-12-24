// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The combinations that the game's models are likely to draw with. The files say which pair draws which vertex shape ({@code GameShaders}); the
 * rest of a combination, the drawing state (culling, the alpha test, blending, stencil, the targets' formats), is not in them: the game's code
 * sets it. So it is taken from combinations that a handheld has recorded: for a mesh's flag byte, every state that at least a given share of the
 * recorded draws of such meshes used. This is the rule, not the truth: ticket 70 says how much of what was recorded it foresees.
 *
 * <p>Two passes come from the files. The scene's: the material's own pair. The depth pass's: the material's vertex shader with the few pixel
 * shaders of the game's program that were recorded with such vertex shaders. Effects' and the program's own pairs have no vertex shape in the files
 * and are left to the lists.
 */
public final class LikelyCombinations {
    /** Which variants of the options to add: multisampling (anti-aliasing) and interlaced 3D each need their own combinations. */
    public record Options(boolean antiAliased, boolean interlaced) {}

    /** Why a recorded combination isn't among the likely ones. */
    public enum Gap {
        /** Neither the files nor the program hold one of its shaders: the Runtime's own. */
        RUNTIME,
        /** A pair of shaders of the game's program, which its code draws with. */
        PROGRAM,
        /** A pair of an effect's data, whose vertex shape isn't read. */
        EFFECT,
        /** A pair or vertex shader of a material, in a vertex shape that no mesh of it has. */
        SHAPE,
        /** Its pair and vertex shape are known, its drawing state isn't one of the rule's. */
        STATE,
        /** A material pair that no mesh draws, or anything else. */
        OTHER
    }

    private static final int STATE = 64; // the key's part before the vertex shape, from its offset 0
    private static final int SCENE_TARGET = 44; // VK_FORMAT_B8G8R8A8_UNORM, with D24S8
    private static final int SCENE_DEPTH = 129;
    private static final int DEPTH_TARGET = 100; // VK_FORMAT_R32_SFLOAT, with X8D24
    private static final int DEPTH_DEPTH = 125;
    private static final int MINIMUM = 4; // fewer recorded draws of a flag byte than this say nothing: all draws' states are used

    private final GameShaders.Found found;
    private final Map<ShapeOfVertexShader, Set<Integer>> shapes = new LinkedHashMap<>();
    private final Set<Long> depthPixels = new HashSet<>();
    private final States scene = new States();
    private final States depth = new States();

    /** A vertex shader with a vertex shape that some mesh draws it with. */
    private record ShapeOfVertexShader(long vertex, VertexLayout layout) {}

    /** Learns the states from what {@code recorded} has of the draws the files know. */
    public LikelyCombinations(GameShaders.Found found, ShaderList recorded) {
        this.found = found;
        found.draws().forEach((draw, flags) -> shapes.computeIfAbsent(new ShapeOfVertexShader(draw.vertex(), draw.layout()), s -> new HashSet<>()).addAll(flags));
        for (ByteBuffer record : recorded.records()) {
            int ms = record.get(16 + 17) & 0xff;
            int nz = record.get(16 + 19) & 0xff;
            if (ms > 1 || (nz & 2) != 0) continue; // (an option's variant of a state that the others say)
            long vertex = record.getLong(0);
            long pixel = record.getLong(8);
            VertexLayout layout = layoutOf(record);
            if (pass(record, SCENE_TARGET, SCENE_DEPTH)) {
                Set<Integer> flags = found.draws().get(new GameShaders.Draw(vertex, pixel, layout));
                if (flags != null) scene.add(flags, stateOf(record));
            } else if (pass(record, DEPTH_TARGET, DEPTH_DEPTH) && found.program().contains(pixel)) {
                Set<Integer> flags = shapes.get(new ShapeOfVertexShader(vertex, layout));
                if (flags != null) {
                    depthPixels.add(pixel);
                    depth.add(flags, stateOf(record));
                }
            }
        }
    }

    /**
     * The likely combinations.
     *
     * @param sceneShare a state is taken for a flag byte when at least this share of its recorded scene draws used it, {@code depthShare}
     *        likewise for the depth pass; 0 takes every state ever seen
     */
    public ShaderList list(Options options, double sceneShare, double depthShare) {
        ShaderList list = new ShaderList();
        found.draws().forEach((draw, flags) -> {
            for (ByteBuffer state : scene.pick(flags, sceneShare)) add(list, draw.vertex(), draw.pixel(), draw.layout(), state, options, true);
        });
        shapes.forEach((shape, flags) -> {
            for (ByteBuffer state : depth.pick(flags, depthShare)) {
                for (long pixel : depthPixels) add(list, shape.vertex(), pixel, shape.layout(), state, options, false);
            }
        });
        return list;
    }

    /** Why the recorded combination isn't in {@code likely}, or nothing when it is. */
    public Gap gap(ByteBuffer record, ShaderList likely) {
        if (likely.records().contains(record)) return null;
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
        if (depthPixels.contains(pixel)) return shapes.containsKey(new ShapeOfVertexShader(vertex, layout)) ? Gap.STATE : Gap.SHAPE;
        return Gap.OTHER;
    }

    /** Recorded states by mesh flag byte. */
    private static final class States {
        private final Map<Integer, Map<ByteBuffer, Integer>> byFlags = new HashMap<>();
        private final Map<ByteBuffer, Integer> all = new LinkedHashMap<>();

        void add(Set<Integer> flags, ByteBuffer state) {
            all.merge(state, 1, Integer::sum);
            for (int f : flags) byFlags.computeIfAbsent(f, x -> new LinkedHashMap<>()).merge(state, 1, Integer::sum);
        }

        Set<ByteBuffer> pick(Collection<Integer> flags, double share) {
            Set<ByteBuffer> picked = new HashSet<>();
            for (int f : flags) {
                Map<ByteBuffer, Integer> counts = byFlags.get(f);
                if (counts == null || sum(counts) < MINIMUM) counts = all;
                int total = sum(counts);
                List<ByteBuffer> taken = new ArrayList<>();
                ByteBuffer most = null;
                for (Map.Entry<ByteBuffer, Integer> e : counts.entrySet()) {
                    if (most == null || e.getValue() > counts.get(most)) most = e.getKey();
                    if (e.getValue() >= share * total) taken.add(e.getKey());
                }
                if (taken.isEmpty() && most != null) taken.add(most);
                picked.addAll(taken);
            }
            return picked;
        }

        private static int sum(Map<ByteBuffer, Integer> counts) {
            int sum = 0;
            for (int n : counts.values()) sum += n;
            return sum;
        }
    }

    private static void add(ShaderList list, long vertex, long pixel, VertexLayout layout, ByteBuffer state, Options options, boolean scene) {
        list.add(record(vertex, pixel, layout, state, 1, 0, -1));
        if (options.interlaced()) list.add(record(vertex, pixel, layout, state, 1, 2, -1));
        if (options.antiAliased() && scene) {
            list.add(record(vertex, pixel, layout, state, 4, 0, -1));
            // (with more than one sample, the game's hair draws with coverage in place of the alpha test)
            if (state.get(16) == 1) list.add(record(vertex, pixel, layout, state, 4, 0, 1));
        }
    }

    /** @param coverage 1: alpha to coverage, without the alpha test; -1: as the state has it */
    private static ByteBuffer record(long vertex, long pixel, VertexLayout layout, ByteBuffer state, int samples, int interlace, int coverage) {
        ByteBuffer r = ByteBuffer.allocate(16 + STATE + VertexLayout.BLOCK).order(ByteOrder.LITTLE_ENDIAN);
        r.putLong(vertex).putLong(pixel).put(state.duplicate()).put(layout.block().duplicate());
        r.put(16 + 11, (byte) layout.attributes()).put(16 + 12, (byte) layout.buffers()).put(16 + 17, (byte) samples);
        r.put(16 + 19, (byte) (r.get(16 + 19) | interlace));
        if (coverage == 1) r.put(16 + 16, (byte) 0).put(16 + 18, (byte) 1);
        return r;
    }

    private static boolean pass(ByteBuffer record, int target, int depthFormat) {
        return record.getInt(16 + 44) == target && record.getInt(16 + 60) == depthFormat;
    }

    /** The key's first part with what the pair, the vertex shape and the options say left out. */
    private static ByteBuffer stateOf(ByteBuffer record) {
        byte[] state = new byte[STATE];
        System.arraycopy(record.array(), 16, state, 0, STATE);
        state[11] = 0;
        state[12] = 0;
        state[17] = 1;
        state[19] &= 1;
        return ByteBuffer.wrap(state);
    }

    private static VertexLayout layoutOf(ByteBuffer record) {
        byte[] block = new byte[VertexLayout.BLOCK];
        System.arraycopy(record.array(), 16 + STATE, block, 0, block.length);
        return new VertexLayout(record.get(16 + 11) & 0xff, record.get(16 + 12) & 0xff,
                ByteBuffer.wrap(block).asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN));
    }
}
