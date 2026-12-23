// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.update;

/**
 * What a release of the App looks like on GitHub: .github/workflows/app-release.yml publishes it so (the PC command
 * AppReleaseCommand writes the notes), and UpdateCheck.java reads it back.
 */
public final class AppRelease {
    /** The fork's repository, whose releases carry the App and the **Toolchain kit**. The one place to change when the fork moves to another. */
    public static final String REPO = "GhostCrab/WhiteRecomp";

    /** The heading in a release's notes under which the file and what it pins are named. What is above it is what's new. */
    public static final String FACTS = "## This release";

    private AppRelease() {}

    /** The release's one file for a **Player**. */
    public static String apkName(AppVersion version) {
        return "WhiteRecomp-" + version.tag() + ".apk";
    }
}
