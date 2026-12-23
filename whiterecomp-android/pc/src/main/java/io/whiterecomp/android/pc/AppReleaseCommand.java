// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import io.whiterecomp.android.core.fetch.ToolchainKitFetch;
import io.whiterecomp.android.core.fetch.UrlHttp;
import io.whiterecomp.android.core.update.AppRelease;
import io.whiterecomp.android.core.update.AppVersion;
import io.whiterecomp.android.core.update.UpdateCheck;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * What .github/workflows/app-release.yml asks the core about a release of the App, so that a tag means the same there as in the
 * App's own update check. Run from whiterecomp-android/ with {@code ./gradlew -q :pc:appRelease --args="<command> ..."}:
 *
 * <pre>
 *   version TAG TAGS          the version of a tag as NAME=, CODE=, BETA= and APK= lines. TAGS is a file with the tag of every release
 *                             there is, one a line: refused unless TAG is newer than each of the App's among them
 *   notes TAG APK MESSAGE     the release's notes: the text of the file MESSAGE (what's new), then the APK's size and SHA-256 and the
 *                             releases this App pins (UpstreamRelease.PINNED, ToolchainKitFetch.PINNED)
 *   offered TAG APK           asks GitHub as an installed App does, and fails unless it would be offered TAG with this very APK. GH_TOKEN, when
 *                             it is set, is the token of a private repository
 * </pre>
 */
public final class AppReleaseCommand {
    private AppReleaseCommand() {}

    public static void main(String[] args) throws IOException {
        try {
            // (UTF-8 and bare line ends on Windows too)
            new PrintStream(System.out, true, "UTF-8").print(answer(args));
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    static String answer(String[] args) throws IOException {
        if (args.length == 3 && args[0].equals("version")) return version(tag(args[1]), text(args[2]));
        if (args.length == 4 && args[0].equals("notes")) return notes(tag(args[1]), Paths.get(args[2]), text(args[3]).trim());
        if (args.length == 3 && args[0].equals("offered")) {
            String token = System.getenv("GH_TOKEN");
            return offered(tag(args[1]), Paths.get(args[2]), new ReleaseSource(new UrlHttp("whiterecomp-android-pc"), AppRelease.REPO, () -> token == null ? "" : token));
        }
        throw new IllegalArgumentException("usage: version TAG TAGS | notes TAG APK MESSAGE | offered TAG APK");
    }

    private static AppVersion tag(String tag) {
        return AppVersion.ofTag(tag).orElseThrow(() -> new IllegalArgumentException(
                tag + " is no version of the App: vX.Y.Z, or vX.Y.Z-beta.N with N from 1 to 98 (X up to 20, Y and Z up to 999)"));
    }

    private static String version(AppVersion version, String tags) {
        for (String line : tags.split("\\R")) {
            AppVersion.ofTag(line.trim()).filter(there -> there.compareTo(version) >= 0).ifPresent(there -> {
                throw new IllegalArgumentException(version.tag() + " isn't newer than " + there.tag() + ", which is released: Android wouldn't install it over that one");
            });
        }
        return "NAME=" + version.name() + "\nCODE=" + version.code() + "\nBETA=" + version.isBeta() + "\nAPK=" + AppRelease.apkName(version) + "\n";
    }

    private static String notes(AppVersion version, Path apk, String whatsNew) throws IOException {
        if (!apk.getFileName().toString().equals(AppRelease.apkName(version))) {
            throw new IllegalArgumentException("the App looks for " + AppRelease.apkName(version) + ", not " + apk.getFileName());
        }
        long size = Files.size(apk);
        return (whatsNew.isEmpty() ? "" : whatsNew + "\n\n") + AppRelease.FACTS + "\n\n"
                + "| | |\n|---|---|\n"
                + "| File | `" + apk.getFileName() + "` |\n"
                + "| Size | " + size + " bytes (" + String.format(Locale.ROOT, "%.1f", size / 1e6) + " MB) |\n"
                + "| SHA-256 | `" + sha256(apk) + "` |\n"
                + "| Version code | " + version.code() + " |\n"
                + "| Upstream release it was tested with | " + pinned(UpstreamRelease.PINNED) + " |\n"
                + "| Toolchain kit | " + pinned(ToolchainKitFetch.PINNED) + " |\n\n"
                + "The App downloads both by itself on your device. Nothing of Upstream's is in this file.\n";
    }

    static String offered(AppVersion version, Path apk, HttpPort github) throws IOException {
        AppVersion before = new AppVersion(0, 0, 0, 1); // (older than every release)
        UpdateCheck.Update update = new UpdateCheck(github, AppRelease.REPO).newest(before, version.isBeta())
                .orElseThrow(() -> new IllegalArgumentException("the App finds no release"));
        ReleaseAsset wanted = new ReleaseAsset(AppRelease.REPO, version.tag(), AppRelease.apkName(version), Files.size(apk), sha256(apk));
        if (!update.apk().equals(wanted)) throw new IllegalArgumentException("the App is offered " + update.apk() + ", not " + wanted);
        return "the App is offered " + version.tag() + "\n";
    }

    private static String pinned(ReleaseAsset asset) {
        return "`" + asset.repo() + "` " + asset.tag() + ", `" + asset.assetName() + "`, SHA-256 `" + asset.sha256() + "`";
    }

    private static String text(String file) throws IOException {
        return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
    }

    private static String sha256(Path file) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            return String.format(Locale.ROOT, "%064x", new BigInteger(1, digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
