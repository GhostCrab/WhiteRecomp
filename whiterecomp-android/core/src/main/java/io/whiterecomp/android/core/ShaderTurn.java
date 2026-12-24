// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Whether shaders are to be prepared before something goes on: the game at Play, or setup and a Build, whose next step they are. It
 * remembers two things in {@code shaders/}, outside the drivers' folders: the state that the Player skipped, and the state in which nothing
 * was last found missing, so that Play with nothing missing reads no list and no pack.
 *
 * <p>A skip holds for one state alone ({@link State}): another driver or version of it, another option that needs other shaders, a longer
 * list, or a purge (ShaderPack.purge deletes the record) ends it for good. What Play itself has met since is no reason to hold it up: the
 * game compiled that into the pack as it played. So the device's own list counts only for anti-aliasing that nothing was ever prepared for.
 */
public final class ShaderTurn {
    /** The record's name in {@link ShaderPack#FOLDER}; ShaderPack.purge deletes it. */
    static final String FILE = "play.txt";
    private static final String AFTER_BUILD = "after-build";
    private static final String SKIPPED = "skipped=";
    private static final String READY = "ready=";

    /**
     * What the shaders are for, as cheap to say as it can be: nothing here reads a list or a large file.
     *
     * @param driver the one the game is set to, and {@code version} its present one
     * @param lists what changes when the lists that the App brings or makes get longer; never the device's own list, which grows in play
     * @param library what changes with another game library
     */
    public record State(String driver, ShaderPack.Version version, String antiAliasing, boolean interlaced, String lists, String library) {}

    /** What is asked only when the state is new. */
    public interface Facts {
        /** Whether the game library can compile without playing. */
        boolean prepares() throws IOException;

        /** Whether the list from the game's files has yet to be made: then there is something to prepare, whatever is ready. */
        default boolean listWanted() throws IOException {
            return false;
        }

        /** What the options need of the lists that the App brings or makes (from the game's files, GameCombinations). */
        List<ShaderList.Combination> brought() throws IOException;

        /** The same with what the device has learned: all that a preparing makes. */
        List<ShaderList.Combination> all() throws IOException;
    }

    public enum Verdict {
        /** Go on. */
        NOTHING,
        /** Something is missing: prepare first. */
        PREPARE,
        /** Something is missing, and the Player has skipped it: go on, and say that shaders wait. */
        SKIPPED
    }

    private final Path shaders;
    private final State state;

    /** @param shaders the folder {@link ShaderPack#FOLDER} */
    public ShaderTurn(Path shaders, State state) {
        this.shaders = shaders;
        this.state = state;
    }

    private String skipKey() {
        return state.driver() + "|" + state.version().id() + "|" + ShaderNeeds.samples(state.antiAliasing()) + "|" + state.interlaced() + "|" + state.lists();
    }

    private String readyKey() {
        return skipKey() + "|" + state.library() + "|" + ShaderPack.stamp(shaders, state.driver(), state.version());
    }

    public Verdict look(Facts facts) throws IOException {
        String ready = readyKey();
        if (ready.equals(word(READY))) return Verdict.NOTHING;
        String skipped = word(SKIPPED);
        if (skipped.equals(skipKey())) return Verdict.SKIPPED;
        if (facts.prepares() && missing(facts)) {
            if (!skipped.isEmpty()) keep("", word(READY)); // (another state: that skip is over)
            return Verdict.PREPARE;
        }
        keep("", ready);
        return Verdict.NOTHING;
    }

    private boolean missing(Facts facts) throws IOException {
        if (facts.listWanted()) return true;
        ShaderPack pack = ShaderPack.open(shaders, state.driver(), state.version());
        pack.look();
        int samples = ShaderNeeds.samples(state.antiAliasing());
        boolean preparedFor = pack.options().stream().anyMatch(option -> ShaderNeeds.samples(option) == samples);
        return pack.standing(preparedFor ? facts.brought() : facts.all()).missing().size() > 0;
    }

    /** The Player doesn't want to wait: what was made until now stays, and this state isn't offered again. */
    public void skip() throws IOException {
        keep(skipKey(), "");
    }

    /** Whether any state is noted as skipped: asked first, as saying the present state takes more. */
    public static boolean anySkip(Path shaders) throws IOException {
        return !new ShaderTurn(shaders, null).word(SKIPPED).isEmpty();
    }

    /** Whether this state was skipped and shaders still wait, for Home's line. Reads the record alone. */
    public boolean skipped() throws IOException {
        return skipKey().equals(word(SKIPPED));
    }

    /** A preparing for the state in use ran to its end: no skip is left of it. */
    public static void prepared(Path shaders) throws IOException {
        Files.deleteIfExists(shaders.resolve(FILE));
    }

    // ---- the shaders as the step after a Build

    /** A Build was asked for: once it is done, the shaders follow. */
    public static void buildBegan(Path shaders) throws IOException {
        Files.createDirectories(shaders);
        Files.write(shaders.resolve(AFTER_BUILD), new byte[0]);
    }

    public static boolean followsBuild(Path shaders) {
        return Files.exists(shaders.resolve(AFTER_BUILD));
    }

    public static void followed(Path shaders) throws IOException {
        Files.deleteIfExists(shaders.resolve(AFTER_BUILD));
    }

    // ---- the record

    private String word(String key) throws IOException {
        try {
            for (String line : Files.readAllLines(shaders.resolve(FILE), StandardCharsets.UTF_8)) {
                if (line.startsWith(key)) return line.substring(key.length());
            }
        } catch (NoSuchFileException e) {
            // (nothing is noted yet)
        }
        return "";
    }

    private void keep(String skipped, String ready) throws IOException {
        Files.createDirectories(shaders);
        Path whole = shaders.resolve(FILE + ".new");
        Files.write(whole, (SKIPPED + skipped + "\n" + READY + ready + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(whole, shaders.resolve(FILE), StandardCopyOption.ATOMIC_MOVE);
    }
}
