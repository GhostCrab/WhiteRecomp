// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.update;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A version of the App, as its release's tag names it: {@code vX.Y.Z}, or {@code vX.Y.Z-beta.N} for one that only the beta
 * channel gets. The tag gives everything else: Android's version code (.github/workflows/app-release.yml builds with it, by the
 * PC command AppReleaseCommand) and which of two releases is the newer (UpdateCheck.java).
 *
 * @param beta N; 0 for a version that isn't a beta one
 */
public record AppVersion(int major, int minor, int patch, int beta) implements Comparable<AppVersion> {
    private static final String NUMBER = "(0|[1-9][0-9]{0,2})";
    private static final Pattern NAME = Pattern.compile(NUMBER + "\\." + NUMBER + "\\." + NUMBER + "(?:-beta\\.([1-9][0-9]?))?");

    // (a version code holds X, YYY, ZZZ and two digits for the beta: 99 is the release that ends its betas. Android takes
    // codes up to 2,100,000,000, so X ends at 20)
    private static final int LAST_MAJOR = 20;
    private static final int RELEASED = 99;

    /** The version of a release's tag; empty for any other tag, a **Toolchain kit**'s for one. */
    public static Optional<AppVersion> ofTag(String tag) {
        return tag.startsWith("v") ? ofName(tag.substring(1)) : Optional.empty();
    }

    /** The version an installed App says it is; empty for one that no tag was made for. */
    public static Optional<AppVersion> ofName(String name) {
        Matcher m = NAME.matcher(name);
        if (!m.matches()) return Optional.empty();
        AppVersion v = new AppVersion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                m.group(4) == null ? 0 : Integer.parseInt(m.group(4)));
        return v.major > LAST_MAJOR || v.beta >= RELEASED ? Optional.empty() : Optional.of(v);
    }

    public boolean isBeta() {
        return beta > 0;
    }

    public String name() {
        return major + "." + minor + "." + patch + (isBeta() ? "-beta." + beta : "");
    }

    public String tag() {
        return "v" + name();
    }

    /** Android's version code: it installs an update only over a lower one, or the same. */
    public int code() {
        return ((major * 1000 + minor) * 1000 + patch) * 100 + (isBeta() ? beta : RELEASED);
    }

    @Override
    public int compareTo(AppVersion other) {
        return Integer.compare(code(), other.code());
    }
}
