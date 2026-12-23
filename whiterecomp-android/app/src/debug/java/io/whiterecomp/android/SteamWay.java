// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.File;

/**
 * The debug APK's way to Steam: the real one, unless this is the test App ({@code -PtestApp}) and its private folder has a folder
 * {@code files/steam-stand-in}. Then that folder is Steam (SteamStandIn), and nothing goes to the real one: for looking at Conflicts with
 * made-up saves (README.md, "A test App beside the real one"). The release APK has no such way (app/src/release/).
 */
final class SteamWay {
    private SteamWay() {}

    static SteamPort port(Context context) {
        File standIn = new File(context.getFilesDir(), "steam-stand-in");
        return context.getPackageName().endsWith(".test") && standIn.isDirectory() ? new SteamStandIn(standIn.toPath()) : new JavaSteamPort();
    }
}
