// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.MeteredQuestion;
import io.whiterecomp.android.core.MeteredYes;
import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.update.UpdateCheck;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Downloads a newer App into {@code files/update} of the App's private folder, with the App out of sight too (WorkService). The
 * core's Download does it: it goes on where it stopped, and gives the file its name only when size and SHA-256 are the release's.
 */
public final class UpdateService extends WorkService {
    static void run(Context context) {
        Updates.Status now = Updates.status();
        if (now.stage() != Updates.Stage.IDLE || now.found() == null) return;
        Updates.now(now.downloaded(0));
        context.startForegroundService(new Intent(context, UpdateService.class));
    }

    static boolean isHere(Context context, ReleaseAsset apk) {
        return Files.isRegularFile(Updates.folder(context).resolve(apk.assetName()));
    }

    /** The file, whole and checked. One that is here already is checked again, and fetched anew if it isn't right any more. */
    static Path fetch(Context context, ReleaseAsset apk, Download.Progress progress) throws IOException {
        DeviceStorage storage = new DeviceStorage(context);
        MeteredQuestion metered = Metered.begin(context, Metered.What.UPDATE, new MeteredYes(new File(context.getFilesDir(), "update-metered.txt").toPath(), apk.sha256()));
        Download.Progress unlessDeclined = (done, total) -> {
            if (metered.declined()) throw new StoppedException();
            progress.at(done, total);
        };
        Download download = new Download(Updates.source(context), new Download.Device() {
            @Override
            public long freeBytes(Path folder) {
                return storage.freeBytes(folder.toString());
            }

            @Override
            public void pause(long millis) {
                SystemClock.sleep(millis);
            }

            @Override
            public boolean mayDownload(long left) {
                return metered.mayDownload(left);
            }
        });
        try {
            return download.get(apk, Updates.folder(context), unlessDeclined);
        } finally {
            Metered.end(Metered.What.UPDATE, metered);
        }
    }

    @Override
    boolean asksAboutConnection() {
        return Metered.asks(Metered.What.UPDATE);
    }

    public UpdateService() {
        super("update", "Updating WhiteRecomp", 7, "Downloading a new WhiteRecomp");
    }

    @Override
    boolean endedByAnUpdate() {
        return false; // (it is what fetches one)
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        perform(startId, this::download);
        return START_NOT_STICKY;
    }

    private void download() {
        Updates.Status began = Updates.status();
        if (began.stage() != Updates.Stage.DOWNLOADING) return;
        ReleaseAsset apk = began.found().apk();
        try {
            if (!isHere(this, apk) && !Files.exists(Updates.folder(this).resolve(apk.assetName() + ".part"))) Folders.delete(Updates.folder(this)); // (an older update's)
            fetch(this, apk, (done, total) -> {
                if (stop) throw new StoppedException();
                Updates.now(began.downloaded(done));
                keepAwake(!asksAboutConnection()); // (a question can be left lying for hours)
                update(percent(done, total));
            });
            Log.i(LauncherActivity.TAG, "updates: " + apk.assetName() + " is here");
            Updates.now(began.at(Updates.Stage.DOWNLOADED));
        } catch (StoppedException e) {
            Updates.now(began.at(Updates.Stage.IDLE));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "updates: the download ended", e);
            Updates.now(began.failed(Updates.Stage.IDLE, UpdateCheck.problem(e)));
        } catch (RuntimeException e) { // (a defect must not leave the page saying that it runs)
            Log.e(LauncherActivity.TAG, "updates: the download failed", e);
            Updates.now(began.failed(Updates.Stage.IDLE, "Something went wrong in the download. Try again."));
        }
    }
}
