// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import io.whiterecomp.android.core.fetch.UrlHttp;

/** The App's connection to GitHub. (The debug APK has another of this name, in app/src/debug/, which a test can lead elsewhere.) */
final class GitHub {
    private GitHub() {}

    static ReleaseSource.Transport connection(Context context) {
        return new UrlHttp("WhiteRecomp-Android");
    }
}
