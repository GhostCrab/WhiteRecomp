// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.GameCombinations;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.KeptLog;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.Prepare;
import io.whiterecomp.android.core.ShaderCount;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderNeeds;
import io.whiterecomp.android.core.ShaderPack;
import io.whiterecomp.android.core.ShaderTurn;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.zip.CRC32;

/**
 * Where the Shader packs and the preparing of shaders have their files (the core's ShaderPack), what they go by, and whether the game library can
 * prepare.
 */
final class ShaderFiles {
    /** The request's name in the App's private folder (game-hooks/prepare.c). */
    static final String REQUEST = "shader-prepare.txt";

    private static String looked = ""; // (the library last looked at: path, size and time)
    private static boolean lookedCan;
    private static String turnipFile = ""; // (the Turnip driver last read: path, size and time)
    private static String turnipIs;
    private static boolean takenOver; // (on the looks' thread)
    private static volatile boolean logged; // (a look of this process has been logged)
    private static volatile boolean due = true; // (some are to be prepared or skipped first, for all that this process knows)
    private static final ExecutorService LOOKS = Executors.newSingleThreadExecutor(work -> new Thread(work, "shader-look"));
    private static volatile ShaderTurn.Verdict known = ShaderTurn.Verdict.NOTHING; // (what the last look found)
    private static String starter; // (the starter list's length, said once in a process: an update of the App starts a new one)

    private ShaderFiles() {}

    static File folder(Context c) {
        return new File(c.getFilesDir(), ShaderPack.FOLDER);
    }

    static File request(Context c) {
        return new File(c.getFilesDir(), REQUEST);
    }

    /** The App's folder on shared storage, or null while it can't be reached. */
    static File shared(Context c) {
        return c.getExternalFilesDir(null);
    }

    /** What the options say of shaders, read from ff13.cfg; the defaults while it can't be read. */
    static OptionsTable.ShaderSettings settings(Context c) throws IOException {
        return new OptionsTable(1, 1).shaderSettings(new RuntimeConfigFile(shared(c), () -> false));
    }

    /** The pack of a driver ("turnip" or "system") in its present version. */
    static ShaderPack pack(Context c, String driver) {
        return ShaderPack.open(folder(c).toPath(), driver, version(c, driver));
    }

    /**
     * A driver's version as far as the App can know it without loading it, under the release that the game was Built from
     * (ShaderPack.Version.under). Turnip is the file that came with the release's Bundle; the device's own changes with Android.
     */
    static ShaderPack.Version version(Context c, String driver) {
        String release = release(c);
        if (!driver.equals(ShaderPack.TURNIP)) {
            return new ShaderPack.Version(android.os.Build.FINGERPRINT, "Android " + android.os.Build.VERSION.RELEASE + " (" + android.os.Build.DISPLAY + ")").under(release);
        }
        String file = turnip(c);
        return new ShaderPack.Version(file != null ? file : release, "Turnip from release " + release).under(release);
    }

    private static String release(Context c) {
        return new AppFolder(c.getFilesDir()).lastBuild().map(b -> b.upstreamTag()).orElse("?");
    }

    /** The Turnip driver by its size and sum, where the library takes it from (game-hooks/turnip_assets.c); null when it can't be read. */
    private static synchronized String turnip(Context c) {
        File driver = new File(c.getFilesDir(), Prepare.FOLDER + "/bundle/cross/android_arm64/turnip/libvulkan_freedreno.so");
        if (!driver.isFile()) return null;
        String now = driver.getPath() + " " + driver.length() + " " + driver.lastModified();
        if (!now.equals(turnipFile)) {
            CRC32 sum = new CRC32();
            try (InputStream in = new FileInputStream(driver)) {
                byte[] part = new byte[1 << 16];
                for (int n; (n = in.read(part)) > 0;) sum.update(part, 0, n);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the Turnip driver can't be read", e);
                return null;
            }
            turnipFile = now;
            turnipIs = "turnip-" + driver.length() + "-" + Long.toHexString(sum.getValue());
        }
        return turnipIs;
    }

    /**
     * Before the game's library starts in this process: the settings that make it compile into the pack of the driver it is set to. They are
     * in the environment, which wins over ff13.cfg, and not written there: an App from before the packs finds everything as it was, and a
     * change of driver, also from the Dock, needs no line set right.
     * A failure is logged, and the game starts with the cache beside its own files.
     */
    static void givePack(Context c) {
        if (shared(c) == null) return;
        try {
            Map<String, String> settings = pack(c, settings(c).driver()).gameSettings();
            for (Map.Entry<String, String> setting : settings.entrySet()) {
                Os.setenv(setting.getKey(), setting.getValue(), true);
            }
            Log.i(LauncherActivity.TAG, "shaders: the game's pack: " + settings);
        } catch (IOException | ErrnoException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: the game can't be given its pack", e);
        }
    }

    /**
     * What an App before the packs left goes into them (ShaderPack.takeOver); nothing to do after that. Not under a running game, which writes
     * its cache. A failure is logged, and the next time tries again.
     */
    static synchronized void takeOver(Context c) {
        File shared = shared(c);
        if (shared == null || GameProcess.running(c) || ShaderProcess.running(c)) return;
        try {
            File cache = new File(shared, ShaderPack.CACHE);
            String lastGame = DeviceMetrics.driver(new LogFile(KeptLog.gameLog(shared.toPath()).toFile()), 0);
            String playedWith = lastGame == null ? settings(c).driver() : lastGame.equals("Turnip") ? ShaderPack.TURNIP : ShaderPack.SYSTEM;
            ShaderPack.takeOver(folder(c).toPath(), cache.toPath(), playedWith, driver -> version(c, driver),
                    driver -> driver + "@" + (driver.equals(ShaderPack.TURNIP) ? release(c) : android.os.Build.FINGERPRINT));
            // (what the Runtime, or a preparing before the packs, was writing when it ended)
            new File(shared, ShaderPack.CACHE + ".tmp").delete();
            new File(shared, ShaderPack.CACHE + ".prepare.tmp").delete();
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: what was compiled before can't be taken over", e);
        }
    }

    /**
     * Takes a driver's packs out of the way (ShaderPack.purge), at once, but not beside a game or a preparing, which write them; a thread then
     * deletes them, tens of thousands of files with Turnip. One that is cut off is gone on with at the next start.
     *
     * @return whether it did; false while something is in the way
     */
    static boolean purge(Context c, String driver) throws IOException {
        if (GameProcess.runsOrStarts(c) || ShaderService.running() || ShaderProcess.running(c)) return false;
        takeOver(c); // (or what is left from before would come back into it)
        ShaderPack.purge(folder(c).toPath(), driver);
        sweep(c);
        return true;
    }

    /** Deletes what a purge took out of the way, on a thread of its own. */
    static void sweep(Context c) {
        File shaders = folder(c);
        new Thread(() -> {
            try {
                ShaderPack.sweep(shaders.toPath());
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "shaders: a purged pack can't be deleted yet", e);
            }
        }, "shader-sweep").start();
    }

    /**
     * What the options need of what is known so far: the starter list, what the device has learned, and the list from the game's files once
     * that is made. Reads the lists alone, no archive of the game's.
     */
    static List<ShaderList.Combination> needed(Context c, String antiAliasing) throws IOException {
        Shaders.placeStarter(c);
        return ShaderNeeds.of(antiAliasing, settings(c).interlaced(), Shaders.list(c, ShaderList.STARTER), Shaders.list(c, ShaderList.OWN),
                fromFiles(c, antiAliasing));
    }

    /** The list from the game's files and the Mods' models; empty while the game isn't there. */
    static Optional<GameCombinations> combinations(Context c) {
        GameFiles game = GameFiles.look(new DeviceStorage(c));
        if (game.state() != GameFiles.State.THERE) return Optional.empty();
        return Optional.of(new GameCombinations(folder(c).toPath(), Paths.get(game.folder()), DeviceMods.models(c)));
    }

    /**
     * Whether the game's files have yet to be read for their list, or read again, as they have changed: a preparing does that first, so there
     * is something to prepare even when all that is known is ready. Asks the files' lists and sizes alone; a few milliseconds.
     */
    static boolean listWanted(Context c) throws IOException {
        Optional<GameCombinations> game = combinations(c);
        return game.isPresent() && !game.get().current();
    }

    // ---- whether shaders are to be prepared first (the core's ShaderTurn)

    /** What the shaders are for now; null while there is no game library or no game to make them from. */
    private static ShaderTurn turn(Context c, OptionsTable.ShaderSettings settings) throws IOException {
        String path = GameLibrary.find(new AppFolder(c.getFilesDir())).orElse(null);
        if (path == null || shared(c) == null) return null;
        File library = new File(path);
        return new ShaderTurn(folder(c).toPath(), new ShaderTurn.State(settings.driver(), version(c, settings.driver()), settings.antiAliasing(),
                settings.interlaced(), lists(c), path + " " + library.length() + " " + library.lastModified()));
    }

    /**
     * What changes with the lists that the App brings or makes: the starter list gets longer with an update of the App, the list from the
     * game's files is made again with the files.
     */
    private static synchronized String lists(Context c) throws IOException {
        if (starter == null) {
            Shaders.placeStarter(c);
            // (by its size: reading the list took 50 ms on the Nova, on the screen's thread)
            starter = "starter=" + new File(shared(c), ShaderList.STARTER).length();
        }
        Optional<GameCombinations> game = combinations(c);
        // (in one line, as ShaderTurn keeps it)
        return starter + (game.isPresent() ? " " + game.get().stamp() : "");
    }

    /** The list from the game's files with the variants that the options need; empty while it isn't made. */
    private static ShaderList fromFiles(Context c, String antiAliasing) throws IOException {
        Optional<GameCombinations> game = combinations(c);
        return game.isPresent() ? game.get().list(ShaderNeeds.samples(antiAliasing), settings(c).interlaced()) : new ShaderList();
    }

    /**
     * For the notification of a Build that is done, asked in the Build's process: whether shaders are to be prepared as its next step. The
     * Launcher's look says nothing while a Build runs, and this is that Build. A failure is logged and says no.
     */
    static boolean follows(Context c) {
        try {
            return ShaderTurn.awaitsBuild(folder(c).toPath()) && shared(c) != null && verdict(c).orElse(null) == ShaderTurn.Verdict.PREPARE;
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: whether they follow the Build can't be told", e);
            return false;
        }
    }

    /** The core's look, with nothing asked of what is in the way; empty without a game library or the game. */
    private static Optional<ShaderTurn.Verdict> verdict(Context c) throws IOException {
        if (GameFiles.look(new DeviceStorage(c)).state() != GameFiles.State.THERE) return Optional.empty();
        OptionsTable.ShaderSettings settings = settings(c);
        ShaderTurn turn = turn(c, settings);
        if (turn == null) return Optional.empty();
        return Optional.of(turn.look(new ShaderTurn.Facts() {
            @Override
            public boolean prepares() {
                return libraryPrepares(c);
            }

            @Override
            public boolean listWanted() throws IOException {
                return ShaderFiles.listWanted(c);
            }

            @Override
            public String files() throws IOException {
                Optional<GameCombinations> game = combinations(c);
                return game.isPresent() ? game.get().files() : "";
            }

            @Override
            public List<ShaderList.Combination> brought() throws IOException {
                List<ShaderList.Combination> brought = ShaderNeeds.of(settings.antiAliasing(), settings.interlaced(), Shaders.list(c, ShaderList.STARTER),
                        fromFiles(c, settings.antiAliasing()));
                return ShaderNeeds.forDriver(settings.driver(), brought);
            }

            @Override
            public List<ShaderList.Combination> all() throws IOException {
                return ShaderNeeds.forDriver(settings.driver(), needed(c, settings.antiAliasing()));
            }
        }));
    }

    /**
     * Whether something is to be prepared before Play, or as the step after a Build. Nothing while it couldn't be: beside a Build or a move,
     * with an older game library, without the game. A failure is logged and holds nothing up.
     */
    static ShaderTurn.Verdict look(Context c) {
        long began = SystemClock.elapsedRealtime();
        ShaderTurn.Verdict verdict = ShaderTurn.Verdict.NOTHING;
        boolean looked = false;
        try {
            if (shared(c) != null && ShaderService.busy(c) == null) {
                Optional<ShaderTurn.Verdict> found = verdict(c);
                looked = found.isPresent();
                verdict = found.orElse(verdict);
                if (looked) due = verdict == ShaderTurn.Verdict.PREPARE;
            }
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: whether some are missing can't be told", e);
            due = false; // (as setup goes on then)
        }
        long took = SystemClock.elapsedRealtime() - began;
        // (the first of a process, one that finds something new and a slow one are logged: what Play waits for)
        if (looked && (!logged || verdict != known) || took >= 200) Log.i(LauncherActivity.TAG, "shaders: looked: " + verdict + " in " + took + " ms");
        if (looked) { // (with a game or a Build in the way, nothing is known anew)
            known = verdict;
            logged = true;
        }
        return verdict;
    }

    /**
     * The same on a thread of its own, where the lists and packs that a change has it read hold nothing up, with what an earlier App left taken
     * over first. One look after another.
     *
     * @param then told on that thread
     */
    static void lookAside(Context context, Consumer<ShaderTurn.Verdict> then) {
        Context app = context.getApplicationContext();
        LOOKS.execute(() -> {
            if (!takenOver) { // (once in a process: it reads the last game's log)
                takeOver(app);
                takenOver = true;
            }
            then.accept(look(app));
        });
    }

    /** What the last look found: whether something waits to be prepared, skipped or not, for Home's line. */
    static boolean waiting() {
        return known != ShaderTurn.Verdict.NOTHING;
    }

    /**
     * Whether shaders are still to be prepared or skipped, by the last look: for the cutscenes that come after them, which ask often. True until
     * this process has looked once, so that nothing begins before them by mistake; a look with something in the way tells nothing, and isn't one.
     */
    static boolean due() {
        return due;
    }

    /** Stops a preparing and doesn't offer this state again, also while something else is in the way of preparing. What is made stays. */
    static void skip(Context c) {
        ShaderService.stopAndWait(c);
        try {
            ShaderTurn turn = turn(c, settings(c));
            if (turn == null) return;
            turn.skip();
            known = ShaderTurn.Verdict.SKIPPED;
            due = false;
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: the skip can't be noted", e);
        }
    }

    /** What the shared log says of each driver's pack: of the one in use, and of another that has made something. */
    static String packs(Context c) {
        StringBuilder all = new StringBuilder();
        try {
            if (shared(c) == null) return "";
            OptionsTable.ShaderSettings settings = settings(c);
            List<ShaderList.Combination> needed = needed(c, settings.antiAliasing());
            for (String driver : ShaderPack.DRIVERS) {
                ShaderPack pack = pack(c, driver);
                pack.look();
                if (pack.madeAt() == 0 && !driver.equals(settings.driver())) continue;
                all.append('\n').append(ShaderCount.pack(driver, version(c, driver).label(), pack.standing(ShaderNeeds.forDriver(driver, needed)), pack.madeAt(),
                        ZoneId.systemDefault()));
            }
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "shaders: the packs can't be counted for the log", e);
            all.append("\nShader packs: can't be counted (").append(e.getMessage()).append(").");
        }
        return all.toString();
    }

    /** A preparing ran to its end: with the driver in use, no skip is left, and the next Play needn't look through the lists. */
    static void prepared(Context c, String driver) {
        try {
            if (!driver.equals(settings(c).driver())) return;
            ShaderTurn.prepared(folder(c).toPath());
            look(c);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "shaders: that they are prepared can't be noted", e);
        }
    }

    /** Whether the Built game library can compile without playing; false with none. Looked at once for each library. */
    static synchronized boolean libraryPrepares(Context c) {
        String path = GameLibrary.find(new AppFolder(c.getFilesDir())).orElse(null);
        if (path == null) return false;
        File library = new File(path);
        String now = path + " " + library.length() + " " + library.lastModified() + " " + release(c);
        if (!now.equals(looked)) {
            try {
                lookedCan = GameLibrary.prepares(library.toPath(), release(c));
                looked = now;
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the game library can't be read", e);
                return false;
            }
        }
        return lookedCan;
    }

    /** The game's log back in its place (KeptLog), once no process compiles any more. */
    static void restoreLog(Context c) {
        File shared = shared(c);
        if (shared == null || ShaderProcess.running(c)) return;
        try {
            KeptLog.restore(shared.toPath());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's log can't be put back", e);
        }
    }
}
