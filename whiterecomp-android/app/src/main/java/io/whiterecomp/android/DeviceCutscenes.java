// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.CutsceneIndex;
import io.whiterecomp.android.core.Cutscenes;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesLine;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.PcCutscenes;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The core's CutscenesPage over this device: the game's folder, the download's record and the voices in ff13.cfg. And the questions
 * before a change of the cutscenes, which every page that offers one asks. Also in the game's own process, for the Dock, which only reads.
 */
final class DeviceCutscenes {
    private DeviceCutscenes() {}

    /** @param game the game's folder; null while the game isn't there */
    static Language spoken(Context context, Path game) throws IOException {
        return Language.spoken(new RuntimeConfigFile(context.getExternalFilesDir(null), () -> false), game);
    }

    /** What the Player wants of a game that is there. Looks at the files: not on the screen's thread. */
    static CutsceneChoice wanted(Context context, DeviceStorage storage) {
        return wanted(context, Cutscenes.look(Paths.get(GameFiles.look(storage).folder())));
    }

    static CutsceneChoice wanted(Context context, Cutscenes there) {
        return CutscenesPage.wantedBy(GameDownload.last(DownloadService.records(context)), there);
    }

    private record Look(String folder, Cutscenes there) {}

    private static volatile Look kept;

    /** What is there of the cutscenes in that folder, as the last look had it; empty before the first. */
    static Optional<Cutscenes> known(String folder) {
        Look last = kept;
        return last != null && last.folder.equals(folder) ? Optional.of(last.there) : Optional.empty();
    }

    /**
     * The same, and another look begins, on a thread of
     * its own, for the 142 files took the screen's some 60 ms.
     *
     * @param on a view of the page that is drawn from this
     * @param changed called on the screen's thread when that look found something else, and the page is still there: to draw it anew
     */
    static Optional<Cutscenes> there(View on, String folder, Runnable changed) {
        Optional<Cutscenes> drawn = known(folder);
        LOOKS.execute(() -> {
            Cutscenes now = look(folder);
            if (!drawn.equals(Optional.of(now))) on.post(() -> {
                if (on.isAttachedToWindow()) changed.run();
            });
        });
        return drawn;
    }

    private static Cutscenes look(String folder) {
        Cutscenes now = Cutscenes.look(Paths.get(folder));
        kept = new Look(folder, now);
        return now;
    }

    private static volatile String looked = ""; // (the game library that was last looked at, and whether it can)
    private static volatile boolean lookedCan;

    /** Whether the Built game library can make cutscenes smaller; false with none. Reads all of it, once for each library: not on the screen's thread. */
    static synchronized boolean libraryMakesSmaller(Context c) {
        String library = library(c);
        if (library.isEmpty() || library.equals(looked)) return !library.isEmpty() && lookedCan;
        try {
            AppFolder folder = new AppFolder(c.getFilesDir());
            lookedCan = GameLibrary.makesSmaller(Paths.get(GameLibrary.find(folder).get()), folder.lastBuild().map(b -> b.upstreamTag()).orElse(""));
            looked = library;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game library can't be read", e);
            return false;
        }
        return lookedCan;
    }

    /** That it can't, by the last look at it; false too when it wasn't looked at yet. */
    static boolean needsBuild(Context c) {
        String library = library(c);
        if (library.isEmpty()) return true;
        String known = looked;
        return library.equals(known) && !lookedCan;
    }

    /** What changes with another game library; empty without one. */
    private static String library(Context c) {
        AppFolder folder = new AppFolder(c.getFilesDir());
        return GameLibrary.find(folder).map(File::new).map(file -> file + " " + file.length() + " " + file.lastModified() + " "
                + folder.lastBuild().map(b -> b.upstreamTag()).orElse("")).orElse("");
    }

    private static final ExecutorService LOOKS = Executors.newSingleThreadExecutor();
    private static volatile Optional<CutscenesLine> line = Optional.empty();

    /** Home's line about the cutscenes, as the last look had it; empty for none. */
    static Optional<CutscenesLine> line() {
        return line;
    }

    /**
     * Looks again, on a thread of its own: beside the work on them, the 142 files took the screen's thread some 60 ms on the Nova (ticket 85),
     * and Home asks every 2 s. One look after another.
     *
     * @param changed told on that thread when the line is another one now
     */
    static void lookAside(Context context, Runnable changed) {
        Context app = context.getApplicationContext();
        LOOKS.execute(() -> {
            Optional<CutscenesLine> now = look(app);
            if (now.equals(line)) return;
            line = now;
            changed.run();
        });
    }

    /** The files are only looked at while something that the Player began isn't over. */
    private static Optional<CutscenesLine> look(Context c) {
        GameDownload.Records downloads = DownloadService.records(c);
        Optional<GameDownload> last = GameDownload.last(downloads);
        if (!last.isPresent() || last.get().cutscenes().none() || !last.get().cutscenes().wantsSmaller() && last.get().state() == GameDownload.State.DONE) return Optional.empty();
        GameFiles game = GameFiles.look(new DeviceStorage(c));
        if (game.state() != GameFiles.State.THERE) return Optional.empty();
        Path folder = Paths.get(game.folder());
        ConversionService.Status making = ConversionService.status();
        DownloadService.Status download = DownloadService.status();
        try {
            return CutscenesLine.of(Cutscenes.look(folder), downloads, ConversionService.records(c), new CutscenesLine.Work(making.running(), making.progress(), making.problem()),
                    new CutscenesLine.Work(download.running(), null, download.problem()), spoken(c, folder));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the voices' language can't be read", e);
            return Optional.empty();
        }
    }

    /** The page as it is now, for a press or a row: given on the screen's thread once the files were looked at on another, unless the page is gone. */
    static void pageNow(View on, Consumer<Optional<CutscenesPage>> then) {
        Context app = on.getContext().getApplicationContext();
        LOOKS.execute(() -> {
            GameFiles game = GameFiles.look(new DeviceStorage(app));
            Optional<CutscenesPage> page = game.state() == GameFiles.State.THERE ? page(app, game.folder(), look(game.folder())) : Optional.empty();
            on.post(() -> {
                if (on.isAttachedToWindow()) then.accept(page);
            });
        });
    }

    /** @param there what is there in that folder, which has the game; empty when the options can't be read */
    static Optional<CutscenesPage> page(Context context, String game, Cutscenes there) {
        Path folder = Paths.get(game);
        try {
            return Optional.of(CutscenesPage.of(there, wanted(context, there), spoken(context, folder), Language.of(folder)));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the voices' language can't be read", e);
            return Optional.empty();
        }
    }

    /** For the shared log, which a fault here mustn't keep from being shared. */
    static String sentence(Context c) {
        try {
            GameFiles game = GameFiles.look(new DeviceStorage(c));
            return game.state() == GameFiles.State.THERE ? Cutscenes.look(Paths.get(game.folder())).sentence() : "The game isn't there.";
        } catch (RuntimeException e) {
            Log.w(LauncherActivity.TAG, "cutscenes: they can't be counted", e);
            return "They can't be counted.";
        }
    }

    /**
     * On a thread of its own, whenever the Launcher comes forward: stand-ins that an App before this made get their index, without which the
     * game stands on black in place of most cutscenes that aren't there. The Player's cutscenes stay as they are. A game that is started
     * meanwhile waits for it (GameProcess); one that runs already, or a move of the files, leaves it to the next time.
     */
    static void completeIndexes(Context context) {
        new Thread(() -> {
            libraryMakesSmaller(context); // (for the page, which can't wait for it)
            GameFiles game = GameFiles.look(new DeviceStorage(context));
            try {
                if (game.state() == GameFiles.State.THERE) look(game.folder()); // (so that the pages have it when they are opened)
                if (game.state() != GameFiles.State.THERE || GameMove.unfinished(new MoveRecord(context)).isPresent()) return;
                GameProcess.unlessRuns(context, () -> {
                    int missing = CutsceneIndex.completeAll(Paths.get(game.folder()));
                    if (missing > 0) Log.i(LauncherActivity.TAG, "cutscenes: " + missing + " stand-ins had no index, and have one now");
                });
                // (a game or the end of the App can have come between the last cutscene from a PC and its original)
                int gone = ImportService.running() || DownloadService.status().running() ? 0 : PcCutscenes.giveBack(new PcLink.CutscenesOf(context));
                if (gone > 0) Log.i(LauncherActivity.TAG, "cutscenes: " + gone + " originals whose smaller ones had all come from a PC are gone now");
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "cutscenes: the stand-ins' indexes can't be written", e);
            }
        }, "cutscene-indexes").start();
    }

    /**
     * Before a change over a game that is there: whether there is room, a sign-in where something has to be downloaded, and the Player's yes.
     *
     * @param signIn leads to where that is done, and {@code toBuilds} to where the game is Built
     */
    static void ask(Activity activity, CutscenesPage page, CutscenesPage.Change change, Runnable signIn, Runnable toBuilds, Runnable go) {
        DeviceStorage storage = new DeviceStorage(activity);
        // (one that isn't over has parts of files there, which only the download itself counts, before it goes on)
        Optional<String> tooLittle = GameDownload.unfinished(DownloadService.records(activity)).isPresent() ? Optional.empty()
                : page.tooLittle(change, storage.freeBytes(GameFiles.look(storage).folder()));
        if (tooLittle.isPresent()) {
            ConfirmDialog.tell(activity, "Not enough space", tooLittle.get());
        } else if (page.makesSmaller(change) && needsBuild(activity)) {
            ConfirmDialog.show(activity, "A new Build is needed", CutscenesPage.NEEDS_BUILD, "Go to Builds", toBuilds);
        } else if (page.toDownload(change) > 0 && !Steam.account(activity).signedIn()) {
            ConfirmDialog.show(activity, "Sign in to Steam first", "The cutscenes come from your own copy of the game on Steam.", "Go to Steam", signIn);
        } else {
            askQuestion(activity, page, change, go);
        }
    }

    /** The question alone, where there is one. */
    static void askQuestion(Activity activity, CutscenesPage page, CutscenesPage.Change change, Runnable go) {
        Optional<CutscenesPage.Question> question = page.question(change);
        if (!question.isPresent()) {
            go.run();
            return;
        }
        CutscenesPage.Question q = question.get();
        // (one that deletes has its focus on leaving everything: a second press of A must not say yes)
        if (!page.takesAway(change)) ConfirmDialog.show(activity, q.title(), q.text(), q.yes(), go);
        else ConfirmDialog.showUnasked(activity, q.title(), q.text(), q.yes(), "Cancel", go);
    }
}
