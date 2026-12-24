// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.archive.GameArchive;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The shaders in the Player's game files, and which belong together. They lie there as the game gives them to the Runtime, and are told apart
 * by the Runtime's own hash, the one its lists use (ShaderList.java). The files are read one entry at a time (GameArchive.java), so the memory
 * needed is that of the largest entry, some 25 MB, plus the hashes.
 *
 * <p>Which belong together (docs/upstream-touchpoints.md, "Shaders in the game's files"):
 * <ul>
 * <li>A material's block ("SEDBshd") holds one vertex shader and the pixel shaders that draw with it.
 * <li>An effect's data has no such block: a pixel shader goes with the vertex shader before it in the same entry.
 * <li>The game's program holds shaders of its own, which its code pairs; nothing in the files says how ({@link Found#program}).
 * </ul>
 */
public final class GameShaders {
    /** A shader: its hash, and its code as the game has it, from the version word to the end word. */
    public record Shader(long hash, boolean pixel, byte[] code) {}

    /** A vertex and a pixel shader that draw together. */
    public record Pair(long vertex, long pixel) {}

    /**
     * @param vertex the hashes of all vertex shaders found, {@code pixel} of all pixel shaders
     * @param program those among them that are in the game's program
     * @param materials the pairs that the materials name
     * @param effects the pairs of the effects' data
     * @param unreadable how many entries, or whole archives, couldn't be read: the game's files aren't complete
     */
    public record Found(Set<Long> vertex, Set<Long> pixel, Set<Long> program, Set<Pair> materials, Set<Pair> effects, int unreadable) {}

    /** Gets each shader once. */
    public interface Sink {
        void shader(Shader shader) throws IOException;
    }

    /** How many of the files have been looked at, of how many. */
    public interface Progress {
        void entries(int done, int of);
    }

    private static final String PROGRAM = "white_data/prog/win/bin/ffxiiiimg.exe";
    private static final Pattern ZONE_LIST = Pattern.compile("(?:.*/)?filelist_(z\\d+[a-z]?)\\.win32\\.bin(2?)");
    private static final byte[] MATERIAL = {'S', 'E', 'D', 'B', 's', 'h', 'd'};

    private final Sink sink;
    private final Set<Long> vertex = new HashSet<>();
    private final Set<Long> pixel = new HashSet<>();
    private final Set<Long> program = new HashSet<>();
    private final Set<Pair> materials = new HashSet<>();
    private final Set<Pair> effects = new HashSet<>();
    private int unreadable;

    private GameShaders(Sink sink) {
        this.sink = sink;
    }

    public static Found read(Path game, Sink sink) throws IOException {
        return read(game, sink, (done, of) -> {});
    }

    /**
     * Reads every shader of the game at {@code game} (the folder "FINAL FANTASY XIII"). What the sink or the progress throws ends the reading
     * and goes up to the caller.
     */
    public static Found read(Path game, Sink sink, Progress progress) throws IOException {
        GameShaders reading = new GameShaders(sink);
        reading.all(game, progress);
        return new Found(reading.vertex, reading.pixel, reading.program, reading.materials, reading.effects, reading.unreadable);
    }

    /** The Runtime's hash of the shader code at {@code code[from, to)} (vk_d3d9.c, shader_build): never 0. */
    static long hash(byte[] code, int from, int to) {
        long h = 0x84222325cbf29ce4L ^ ((to - from) / 4);
        for (int i = from; i + 4 <= to; i += 4) {
            h = (h ^ (word(code, i) & 0xffffffffL)) * 0x9e3779b97f4a7c15L;
            h ^= h >>> 31;
        }
        return h == 0 ? 1 : h;
    }

    private void all(Path game, Progress progress) throws IOException {
        Path file = game.resolve(PROGRAM);
        if (!Files.isRegularFile(file)) throw new FileNotFoundException("no game here: " + file);
        for (Whole s : shaders(Files.readAllBytes(file))) {
            program.add(give(s));
        }
        Path sys = game.resolve("white_data/sys");
        // (the English lists, or the Japanese ones where a copy has only those: the same shaders)
        String voice = Files.isRegularFile(sys.resolve("filelistu.win32.bin")) ? "u" : "c";
        List<GameArchive> archives = new ArrayList<>();
        try {
            GameArchive first = GameArchive.open(sys.resolve("filelist" + voice + ".win32.bin"), sys.resolve("white_img" + voice + ".win32.bin"));
            archives.add(first);
            archives.add(GameArchive.open(sys.resolve("filelist_scr" + voice + ".win32.bin"), sys.resolve("white_scr" + voice + ".win32.bin")));
            zones(game, first, archives);
            int of = 0;
            for (GameArchive archive : archives) of += archive.entries().size();
            int done = 0;
            for (GameArchive archive : archives) {
                for (GameArchive.Entry entry : archive.entries()) {
                    if (mayHold(entry.path())) look(archive, entry);
                    progress.entries(++done, of);
                }
            }
        } finally {
            for (GameArchive archive : archives) archive.close();
        }
    }

    /** The areas' archives, whose lists are files of the first. */
    private void zones(Path game, GameArchive first, List<GameArchive> archives) throws IOException {
        for (GameArchive.Entry entry : first.entries()) {
            Matcher zone = ZONE_LIST.matcher(entry.path());
            if (!zone.matches()) continue;
            Path data = game.resolve("white_data/zone/white_" + zone.group(1) + "_img" + zone.group(2) + ".win32.bin");
            try {
                archives.add(GameArchive.open(first.read(entry), data));
            } catch (IOException e) {
                unreadable++;
            }
        }
    }

    /** Movies, sounds and pictures, most of the game's size, hold none. */
    private static boolean mayHold(String path) {
        return !(path.endsWith(".scd") || path.endsWith(".imgb") || path.endsWith(".wmp") || path.startsWith("sound/"));
    }

    private void look(GameArchive archive, GameArchive.Entry entry) throws IOException {
        byte[] bytes;
        try {
            bytes = archive.read(entry);
        } catch (IOException e) {
            unreadable++;
            return;
        }
        List<Whole> found = shaders(bytes);
        if (found.isEmpty()) return;
        List<int[]> blocks = materialBlocks(bytes);
        List<List<Whole>> inBlock = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) inBlock.add(new ArrayList<>());
        Long last = null; // (the vertex shader before, outside any material)
        int block = 0;
        for (Whole s : found) {
            long hash = give(s);
            while (block < blocks.size() && s.at() >= blocks.get(block)[1]) block++;
            if (block < blocks.size() && s.at() >= blocks.get(block)[0]) inBlock.get(block).add(s);
            else if (!s.pixel()) last = hash;
            else if (last != null) effects.add(new Pair(last, hash));
        }
        for (List<Whole> material : inBlock) {
            for (Whole v : material) {
                if (v.pixel()) continue;
                for (Whole p : material) {
                    if (p.pixel()) materials.add(new Pair(v.hash(), p.hash()));
                }
            }
        }
    }

    /** Counts the shader, and gives it to the sink the first time. */
    private long give(Whole s) throws IOException {
        if ((s.pixel() ? pixel : vertex).add(s.hash())) sink.shader(new Shader(s.hash(), s.pixel(), s.code()));
        return s.hash();
    }

    /** A shader where it was found. */
    private record Whole(int at, boolean pixel, long hash, byte[] code) {}

    /**
     * Every whole shader in {@code b}, in order: a version word of model 3.0 (vertex FFFE0300, pixel FFFF0300), a comment right behind it, as
     * the compiler's table of constants makes, then instructions up to the end word.
     */
    private static List<Whole> shaders(byte[] b) {
        List<Whole> found = new ArrayList<>();
        for (int i = 0; i + 12 <= b.length; i++) {
            if (b[i + 1] != 3 || b[i] != 0 || b[i + 3] != -1 || (b[i + 2] != -2 && b[i + 2] != -1) || b[i + 4] != -2 || b[i + 5] != -1) continue;
            int end = end(b, i);
            if (end < 0) continue;
            byte[] code = new byte[end - i];
            System.arraycopy(b, i, code, 0, code.length);
            found.add(new Whole(i, b[i + 2] == -1, hash(code, 0, code.length), code));
            i = end - 1;
        }
        return found;
    }

    /** Behind the end word of the shader that begins at {@code from}, or -1 when there is none. */
    private static int end(byte[] b, int from) {
        long at = from + 4L;
        while (at + 4 <= b.length) {
            int w = word(b, (int) at);
            if (w == 0x0000ffff) return (int) at + 4;
            if ((w & 0xffff) == 0xfffe) at += 4 + 4L * ((w >>> 16) & 0x7fff); // a comment: its length in words
            else if (w >= 0) at += 4 + 4L * ((w >>> 24) & 15); // an instruction: its number of parameters
            else return -1; // a parameter where an instruction belongs
        }
        return -1;
    }

    /** Where the material blocks lie, in order: from the name to the size that stands at 0x10. */
    private static List<int[]> materialBlocks(byte[] b) {
        List<int[]> blocks = new ArrayList<>();
        for (int i = 0; i + 0x14 <= b.length; i++) {
            if (b[i] != 'S' || !at(b, i, MATERIAL)) continue;
            int size = word(b, i + 0x10);
            if (size < 0x14 || size > b.length - i) continue;
            blocks.add(new int[] {i, i + size});
            i += size - 1;
        }
        return blocks;
    }

    private static boolean at(byte[] b, int i, byte[] name) {
        for (int k = 0; k < name.length; k++) {
            if (b[i + k] != name[k]) return false;
        }
        return true;
    }

    private static int word(byte[] b, int i) {
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8 | (b[i + 2] & 0xff) << 16 | (b[i + 3] & 0xff) << 24;
    }
}
