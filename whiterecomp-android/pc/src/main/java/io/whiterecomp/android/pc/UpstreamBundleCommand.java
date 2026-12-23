// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.FetchException;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.UrlHttp;
import io.whiterecomp.android.core.upstream.Bundle;
import io.whiterecomp.android.core.upstream.UpstreamException;
import io.whiterecomp.android.core.upstream.UpstreamFetch;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Drives the core's UpstreamFetch and Bundle (whiterecomp-android/core/src/main/java/io/whiterecomp/android/core/upstream/)
 * against **Upstream**'s real release assets, on the PC: ticket 03's proof, and the check to run on each Upstream
 * upgrade (docs/upstream-touchpoints.md). Run from whiterecomp-android/ with {@code ./gradlew -q :pc:run --args="<command> ..."}:
 *
 * <pre>
 *   fetch DIR [TAG ASSET SIZE SHA256]   download the asset (default: the pinned one) into DIR, refused unless its SHA-256 matches;
 *                                       one cut short goes on where it stopped
 *   list ASSET                          every file of the asset's Bundle: size, x for a program, path
 *   report ASSET...                     per asset: its size, its Bundle's, and whether it carries every part the Build needs
 *   unpack ASSET DIR                    unpack the Build's parts of the asset's Bundle into DIR, and delete whatever else is in their folders there
 * </pre>
 *
 * An ASSET is a file on the PC: a launcher, or a .tar.gz or .zip holding one. Nothing it unpacks may be committed
 * (scripts/check-no-sources.sh, ADR 0001): use a folder outside the repo.
 *
 * <p>It also runs on a handheld: device-checks/on-device-build.sh converts it to Android bytecode and runs {@code unpack}
 * there with app_process, onto the device's case-sensitive storage. So it calls only what Android 10's Java library
 * has (Paths.get, not Path.of: pc/build.gradle's Animal Sniffer check).
 */
public final class UpstreamBundleCommand {
    private UpstreamBundleCommand() {}

    public static void main(String[] args) throws IOException {
        try {
            run(args);
        } catch (UpstreamException e) {
            System.err.println("refused (" + e.reason() + "): " + e.getMessage());
            System.exit(1);
        } catch (FetchException e) {
            System.err.println("refused (" + e.reason() + "): " + e.getMessage());
            System.exit(1);
        } catch (IllegalArgumentException e) { // (a TAG, ASSET, SIZE or SHA256 that ReleaseAsset refuses)
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }

    private static void run(String[] args) throws IOException {
        String cmd = args.length == 0 ? "" : args[0];
        switch (cmd) {
            case "fetch" -> {
                if (args.length != 2 && args.length != 6) {
                    usage();
                }
                ReleaseAsset r = args.length == 6 ? new ReleaseAsset(UpstreamRelease.REPO, args[2], args[3], Long.parseLong(args[4]), args[5])
                        : UpstreamRelease.PINNED;
                System.out.println("fetching " + r.url());
                Path got = new UpstreamFetch(r, new Download(new UrlHttp("whiterecomp-android-pc"), PC)).download(Paths.get(args[1]), (done, total) -> {});
                System.out.println("ok, SHA-256 " + r.sha256() + ": " + got.toAbsolutePath());
            }
            case "list" -> {
                if (args.length != 2) {
                    usage();
                }
                Path asset = Paths.get(args[1]);
                try (Bundle b = Bundle.open(asset, workDir())) {
                    for (Bundle.Entry e : b.entries()) {
                        System.out.printf(Locale.ROOT, "%12d %s %s%n", e.size(), e.executable() ? "x" : "-", e.path());
                    }
                    System.out.printf(Locale.ROOT, "%d files, %s unpacked, the Bundle takes %s%n", b.entries().size(),
                            mb(total(b.entries(), Collections.singletonList(""))), mb(b.size()));
                }
            }
            case "report" -> {
                if (args.length < 2) {
                    usage();
                }
                System.out.println("| Asset | Asset size | Bundle | Files | Build parts (unpacked) | Android cross files | Missing Build parts |");
                System.out.println("|---|---|---|---|---|---|---|");
                for (int i = 1; i < args.length; i++) {
                    report(Paths.get(args[i]));
                }
            }
            case "unpack" -> {
                if (args.length != 3) {
                    usage();
                }
                long t0 = System.nanoTime();
                int n = UpstreamFetch.unpackBuildParts(Paths.get(args[1]), workDir(), Paths.get(args[2]));
                System.out.printf(Locale.ROOT, "%d files written into %s in %.1f s%n", n, Paths.get(args[2]).toAbsolutePath(),
                        (System.nanoTime() - t0) / 1e9);
            }
            default -> usage();
        }
    }

    private static void report(Path asset) throws IOException {
        String name = asset.getFileName().toString();
        try (Bundle b = Bundle.open(asset, workDir())) {
            List<String> missing = UpstreamFetch.missingBuildParts(b);
            long cross = total(b.entries(), Collections.singletonList("cross/android_arm64/"));
            System.out.printf(Locale.ROOT, "| `%s` | %s | %s | %d | %s | %s | %s |%n", name, mb(Files.size(asset)),
                    mb(b.size()), b.entries().size(), mb(total(b.entries(), UpstreamFetch.BUILD_PARTS)),
                    cross > 0 ? "yes, " + mb(cross) : "no", missing.isEmpty() ? "none" : String.join(", ", missing));
        } catch (UpstreamException e) {
            System.out.printf(Locale.ROOT, "| `%s` | %s | refused: %s | | | | |%n", name, mb(Files.size(asset)), e.reason());
        }
    }

    private static long total(List<Bundle.Entry> entries, List<String> prefixes) {
        long sum = 0;
        for (Bundle.Entry e : entries) {
            if (e.isUnder(prefixes)) {
                sum += e.size();
            }
        }
        return sum;
    }

    private static String mb(long bytes) {
        return String.format(Locale.ROOT, "%,d B (%.1f MB)", bytes, bytes / 1048576.0);
    }

    /** Where an archive asset is unpacked to be searched: the system's temporary folder. */
    private static Path workDir() {
        return Paths.get(System.getProperty("java.io.tmpdir"), "whiterecomp-upstream-bundle");
    }

    private static final Download.Device PC = new Download.Device() {
        @Override
        public long freeBytes(Path folder) {
            return folder.toFile().getUsableSpace();
        }

        @Override
        public void pause(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        public boolean mayDownload(long left) {
            return true; // (whoever runs this on a PC knows its connection)
        }
    };

    private static void usage() {
        System.err.println("""
                usage (from whiterecomp-android/: ./gradlew -q :pc:run --args="..."):
                  fetch DIR [TAG ASSET SIZE SHA256]   download the asset (default: the pinned one), refused unless its SHA-256 matches
                  list ASSET                          every file of the asset's Bundle
                  report ASSET...                     per asset: its size, its Bundle's, and whether it has every part the Build needs
                  unpack ASSET DIR                    unpack the Build's parts of the asset's Bundle into DIR""");
        System.exit(2);
    }
}
