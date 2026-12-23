// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import io.whiterecomp.android.core.fetch.UrlHttp;
import java.io.File;

/**
 * The debug APK's connection to GitHub: the real one, unless {@code files/github-stand-in.txt} in the App's private folder names a
 * port of the device's own, e.g. {@code 8099}. Then what is meant for GitHub goes there, for looking at an update that isn't
 * released: {@code adb reverse tcp:8099 tcp:8099} leads on to a web server on the PC. The release APK has no such way
 * (app/src/release/), which scripts/check-release-apk.sh checks.
 */
final class GitHub {
    static final String STAND_IN = "github-stand-in.txt";

    private GitHub() {}

    static ReleaseSource.Transport connection(Context context) {
        String port = DeviceStorage.text(new File(context.getFilesDir(), STAND_IN)).trim();
        if (port.isEmpty()) return new UrlHttp("WhiteRecomp-Android");
        String standIn = "http://127.0.0.1:" + port;
        UrlHttp http = new UrlHttp("WhiteRecomp-Android", url -> url.getHost().equals("127.0.0.1"));
        return (url, from, headers) -> http.get(url.replace("https://api.github.com", standIn).replace("https://github.com", standIn), from, headers);
    }
}
