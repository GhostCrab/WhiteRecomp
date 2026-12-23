// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.steam.SteamPort;

/** The App's way to Steam. (The debug APK has another of this name, in app/src/debug/, which a test App can lead elsewhere.) */
final class SteamWay {
    private SteamWay() {}

    static SteamPort port(Context context) {
        return new JavaSteamPort();
    }
}
