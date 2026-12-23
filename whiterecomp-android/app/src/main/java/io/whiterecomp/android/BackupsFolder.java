// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.StorageChoice;
import java.io.File;

/**
 * Where the Backups outlive an uninstall: a folder in the device's own Documents, which an App may write to by path from Android 11 on
 * without a permission (docs/android-constraints.md). What the core makes of it is in SaveBackups.
 */
final class BackupsFolder {
    private BackupsFolder() {}

    static boolean possible() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    /** Null where it isn't possible. */
    static SaveBackups.Lasting of(Context context) {
        return possible() ? new SaveBackups.Lasting(folder(context).toPath(), EarlierFiles.shown(context)) : null;
    }

    private static File folder(Context context) {
        return new File(Environment.getExternalStorageDirectory(), name(context));
    }

    /** From the top of the storage, as Android's folder picker takes it and as the Player finds it there. */
    static String name(Context context) {
        // (the test App, app/build.gradle, is there to be uninstalled, and must not get at the real one's)
        return Environment.DIRECTORY_DOCUMENTS + (context.getPackageName().endsWith(".test") ? "/WhiteRecomp test Backups" : "/WhiteRecomp Backups");
    }

    /** Whether it is the one that the Player has picked. */
    static boolean is(Context context, PickedTree picked) {
        return StorageChoice.pickedPath(new DeviceStorage(context), picked.provider(), picked.document())
                .filter(folder(context).getPath()::equalsIgnoreCase).isPresent();
    }
}
