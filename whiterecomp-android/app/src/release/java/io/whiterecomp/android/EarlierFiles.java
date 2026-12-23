// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import java.nio.file.Path;
import java.util.function.Predicate;

/**
 * Which files in the Backups' folder the App sees: those that Android shows it. (The debug APK has another class of this name, in
 * app/src/debug/, which can pretend that Android is stricter.)
 */
final class EarlierFiles {
    private EarlierFiles() {}

    static Predicate<Path> shown(Context context) {
        return file -> true;
    }
}
