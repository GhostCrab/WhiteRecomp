// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The core's UpstreamFetch module (spec, "Core modules"): downloads the pinned **Upstream** release asset, refuses
 * it unless its SHA-256 is the pinned one, finds the **Bundle** in it (Bundle.java) and unpacks the parts the
 * **Build** needs. Nothing of the Bundle is ever shipped by the fork (ADR 0001): the App fetches it on the device.
 *
 * <p>The PC command (whiterecomp-android/pc/src/main/java/io/whiterecomp/android/pc/UpstreamBundleCommand.java) drives this module against Upstream's real releases.
 */
public final class UpstreamFetch {
    /** Downloads over HTTPS, as this module needs them; the shell adapts its HTTP client. */
    public interface HttpPort {
        /** The body of a GET of {@code url}, following redirects; fails on any status but success. */
        InputStream open(String url) throws IOException;
    }

    /**
     * The Bundle's parts an Android **Build** uses, as Upstream's launcher unpacks them for a cross-compile
     * (launcher_src/build_game.odin: its source folders, less ffmpeg/ and sdl2/, which an Android Build doesn't use,
     * launcher_src/cross.odin; then the target's cross/ folder). docs/upstream-touchpoints.md has this layout.
     */
    public static final List<String> BUILD_PARTS =
            Collections.unmodifiableList(
                    Arrays.asList("gen/", "runtime/", "include/", "vulkan/", "pgo/", "cross/android_arm64/"));

    private final UpstreamRelease release;
    private final HttpPort http;

    public UpstreamFetch(UpstreamRelease release, HttpPort http) {
        this.release = release;
        this.http = http;
    }

    /**
     * The pinned asset in {@code dir}, downloaded unless an intact copy is already there. The download goes to a
     * {@code .part} file first and takes the asset's name only once its SHA-256 matches, so a cut-off or tampered
     * download never stands in for the asset.
     */
    public Path download(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path asset = dir.resolve(release.assetName());
        if (Files.isRegularFile(asset) && sha256(asset).equals(release.sha256())) {
            return asset;
        }
        Path part = dir.resolve(release.assetName() + ".part");
        String got;
        try {
            try (InputStream in = http.open(release.url()); OutputStream out = Files.newOutputStream(part)) {
                Streams.copyAll(in, out);
            }
            got = sha256(part);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        if (!got.equals(release.sha256())) {
            Files.deleteIfExists(part);
            throw new UpstreamException(UpstreamException.Reason.CHECKSUM_MISMATCH, release.url()
                    + " has SHA-256 " + got + ", not the pinned " + release.sha256() + ": a broken or changed download");
        }
        Files.move(part, asset, StandardCopyOption.REPLACE_EXISTING);
        return asset;
    }

    /**
     * Unpacks the Build's parts ({@link #BUILD_PARTS}) of the asset's Bundle into {@code dir}. A Bundle lacking any
     * of them is refused before anything is written.
     *
     * @param workDir where an archive asset is unpacked to be searched (Bundle.open)
     * @return how many files were written
     */
    public static int unpackBuildParts(Path asset, Path workDir, Path dir) throws IOException {
        try (Bundle bundle = Bundle.open(asset, workDir)) {
            List<String> missing = missingBuildParts(bundle);
            if (!missing.isEmpty()) {
                throw new UpstreamException(UpstreamException.Reason.MISSING_BUILD_PARTS,
                        "The Bundle in " + asset + " has nothing under " + String.join(", ", missing));
            }
            return bundle.unpack(BUILD_PARTS, dir);
        }
    }

    /** The parts of {@link #BUILD_PARTS} the Bundle has no file under. */
    public static List<String> missingBuildParts(Bundle bundle) {
        List<String> missing = new ArrayList<>(BUILD_PARTS);
        for (Bundle.Entry e : bundle.entries()) {
            missing.removeIf(p -> e.isUnder(Collections.singletonList(p)));
        }
        return missing;
    }

    private static String sha256(Path file) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java and Android runtime has SHA-256", e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) >= 0; ) {
                md.update(buf, 0, n);
            }
        }
        return hex(md.digest());
    }

    /** Lower-case hex, two digits a byte (HexFormat is Android 14's). */
    private static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[2 * i] = digits[(bytes[i] >> 4) & 0xf];
            out[2 * i + 1] = digits[bytes[i] & 0xf];
        }
        return new String(out);
    }
}
