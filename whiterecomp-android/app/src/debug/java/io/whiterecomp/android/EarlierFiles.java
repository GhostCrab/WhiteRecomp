// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;
import java.io.File;
import java.nio.file.Path;
import java.util.function.Predicate;

/**
 * Which files in the Backups' folder the debug APK sees: those that Android shows it, unless {@code files/earlier-files-hidden.txt} is in the
 * App's private folder. Then those from before it was installed are left out, as Android's own rules have it, for a device that lets more
 * through (docs/android-constraints.md). The release APK has no such way (app/src/release/), which scripts/check-release-apk.sh checks.
 */
final class EarlierFiles {
    static final String HIDDEN = "earlier-files-hidden.txt";

    private EarlierFiles() {}

    static Predicate<Path> shown(Context context) {
        if (!new File(context.getFilesDir(), HIDDEN).exists()) return file -> true;
        try {
            long installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).firstInstallTime;
            Log.i(LauncherActivity.TAG, "files in the Backups' folder from before this installation are left out, for a try");
            return file -> file.toFile().lastModified() >= installed;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
