// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;

/**
 * Whether this is the test App that {@code -PtestApp} builds (app/build.gradle; README.md, "A test App beside the real one"). Asked by
 * whatever must not reach what is the real App's: its Backups (BackupsFolder) and, in the debug APK, Steam (SteamWay).
 */
final class TestApp {
    private TestApp() {}

    static boolean is(Context context) {
        return context.getPackageName().endsWith(".test");
    }
}
