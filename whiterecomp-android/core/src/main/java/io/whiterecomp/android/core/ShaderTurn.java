// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.build.BuildHistory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

/**
 * Whether shaders are to be prepared before something goes on: the game at Play, or setup and a Build, whose next step they are. It
 * remembers three things in {@code shaders/}, outside the drivers' folders: the state that the Player skipped, the state in which nothing
 * was last found missing, and the one in which what was skipped was last found missing, so that a look at a state seen before reads no list
 * and no pack.
 *
 * <p>A skip holds for one state alone ({@link State}): another driver or version of it, another option that needs other shaders, a longer
 * list, or a purge (ShaderPack.purge deletes the record) ends it for good. What Play itself has met since is no reason to hold it up: the
 * game compiled that into the pack as it played. So the device's own list counts only for anti-aliasing that nothing was ever prepared for.
 *
 * <p>A skip is kept only while something is missing: one noted as a preparing ends, or whose rest the game has compiled since, is dropped by
 * the next look, which reads the lists for that. Looks run off the screen's thread.
 */
public final class ShaderTurn {
    /** The record's name in {@link ShaderPack#FOLDER}; ShaderPack.purge deletes it. */
    static final String FILE = "play.txt";
    private static final String AFTER_BUILD = "after-build";
    private static final String SKIPPED = "skipped=";
    private static final String READY = "ready=";
    private static final String MISSING = "missing=";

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

        /** What changes with the game's files, which the shaders not found in them belong to; empty when it isn't known. */
        default String files() throws IOException {
            return "";
        }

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
        boolean held = skipped.equals(skipKey());
        if (held && ready.equals(word(MISSING))) return Verdict.SKIPPED;
        if (facts.prepares() && missing(facts)) {
            if (held) {
                keep(skipped, "", ready);
                return Verdict.SKIPPED;
            }
            if (!skipped.isEmpty()) keep("", word(READY), ""); // (another state: that skip is over)
            return Verdict.PREPARE;
        }
        keep("", ready, "");
        return Verdict.NOTHING;
    }

    private boolean missing(Facts facts) throws IOException {
        if (facts.listWanted()) return true;
        ShaderPack pack = ShaderPack.open(shaders, state.driver(), state.version());
        pack.look();
        pack.files(facts.files());
        int samples = ShaderNeeds.samples(state.antiAliasing());
        boolean preparedFor = pack.options().stream().anyMatch(option -> ShaderNeeds.samples(option) == samples);
        return pack.standing(preparedFor ? facts.brought() : facts.all()).missing().size() > 0;
    }

    /** The Player doesn't want to wait: what was made until now stays, and this state isn't offered again. */
    public void skip() throws IOException {
        keep(skipKey(), "", "");
    }

    /** A preparing for the state in use ran to its end: no skip is left of it. */
    public static void prepared(Path shaders) throws IOException {
        Files.deleteIfExists(shaders.resolve(FILE));
    }

    // ---- the shaders as the step after a Build

    /**
     * A Build was asked for: once it is done, the shaders follow.
     *
     * @param now in milliseconds since 1970, which tells this Build's record from an earlier one's
     */
    public static void buildBegan(Path shaders, long now) throws IOException {
        Files.createDirectories(shaders);
        Files.write(shaders.resolve(AFTER_BUILD), Long.toString(now).getBytes(StandardCharsets.UTF_8));
    }

    /** Whether a Build's end is waited for. */
    public static boolean awaitsBuild(Path shaders) {
        return Files.exists(shaders.resolve(AFTER_BUILD));
    }

    public enum AfterBuild {
        /** No Build's end is waited for, or it isn't over: nothing has changed. */
        NONE,
        /** It is done: the shaders are next. */
        SHADERS,
        /** It is over in another way, and forgotten. */
        NOTHING
    }

    /**
     * Whether the Build that was asked for is over, and how. Once it says that it is, it is forgotten.
     *
     * @param atWork it is wanted, or it or the step before it runs
     * @param last the newest record of a Build
     */
    public static AfterBuild afterBuild(Path shaders, boolean atWork, Optional<BuildHistory.Entry> last) throws IOException {
        Path mark = shaders.resolve(AFTER_BUILD);
        if (atWork || !Files.exists(mark)) return AfterBuild.NONE;
        long asked;
        try {
            asked = Long.parseLong(new String(Files.readAllBytes(mark), StandardCharsets.UTF_8).trim());
        } catch (NumberFormatException e) {
            asked = Long.MAX_VALUE; // (no record is this one's)
        }
        Files.delete(mark);
        boolean done = last.isPresent() && last.get().result() == BuildHistory.Result.DONE && last.get().began() >= asked;
        return done ? AfterBuild.SHADERS : AfterBuild.NOTHING;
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

    private void keep(String skipped, String ready, String missing) throws IOException {
        synchronized (ShaderTurn.class) { // (a press of Skip can come while a look is at work on another thread)
            write(skipped, ready, missing);
        }
    }

    private void write(String skipped, String ready, String missing) throws IOException {
        Files.createDirectories(shaders);
        Path whole = shaders.resolve(FILE + ".new");
        Files.write(whole, (SKIPPED + skipped + "\n" + READY + ready + "\n" + MISSING + missing + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(whole, shaders.resolve(FILE), StandardCopyOption.ATOMIC_MOVE);
    }
}
