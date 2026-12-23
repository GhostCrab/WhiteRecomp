// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Streams;
import io.whiterecomp.android.core.update.AppRelease;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * The core's ToolchainKitFetch module (spec, "Core modules"): downloads the pinned **Toolchain kit**, the fork's own Clang and
 * linker for Android (ADR 0003), and unpacks it for the **Build**. The kit is a zip with no folder round it: {@code bin/clang},
 * {@code bin/ld.lld} and Clang's headers (.github/workflows/toolchain-kit.yml makes it).
 */
public final class ToolchainKitFetch {
    /** The kit this App release Builds with: the release of ticket 02, LLVM 21.1.8. */
    public static final ReleaseAsset PINNED = new ReleaseAsset(AppRelease.REPO, "toolchain-kit-v0",
            "toolchain-kit-llvm21.1.8-android-arm64.zip", 54_824_512L,
            "567ee4a149106abd7c698398d3a8f0aec64ad9c5fc814fa8b8598a39dcd9292a");

    /** What the Build starts. */
    public static final List<String> PROGRAMS = Collections.unmodifiableList(Arrays.asList("bin/clang", "bin/ld.lld"));

    private final ReleaseAsset release;
    private final Download download;

    public ToolchainKitFetch(ReleaseAsset release, Download download) {
        this.release = release;
        this.download = download;
    }

    /** The kit's zip in {@code dir}, as Download.get has it. */
    public Path download(Path dir, Download.Progress progress) throws IOException {
        return download.get(release, dir, progress);
    }

    /**
     * Unpacks the kit's zip into {@code dir}, in place of whatever was there. A zip read with java.util.zip carries no file
     * modes, so the programs are marked runnable here.
     */
    public static void unpack(Path zip, Path dir) throws IOException {
        Folders.delete(dir);
        try (ZipFile files = new ZipFile(zip.toFile())) {
            for (ZipEntry e : Collections.list(files.entries())) {
                Path file = dir.resolve(e.getName()).normalize();
                if (!file.startsWith(dir.normalize())) throw bad("it names a file outside its folder: " + e.getName(), null);
                if (e.isDirectory()) continue;
                Files.createDirectories(file.getParent());
                try (InputStream in = files.getInputStream(e); OutputStream out = Files.newOutputStream(file)) {
                    Streams.copyAll(in, out);
                }
            }
        } catch (ZipException e) {
            throw bad(String.valueOf(e.getMessage()), e);
        }
        for (String name : PROGRAMS) {
            Path program = dir.resolve(name);
            if (!Files.isRegularFile(program)) throw bad("it has no " + name, null);
            if (!program.toFile().setExecutable(true)) throw new IOException("can't mark " + program + " as a program");
        }
    }

    private static FetchException bad(String why, ZipException cause) {
        return new FetchException(FetchException.Reason.BAD_KIT, "The Toolchain kit's zip can't be used: " + why, cause);
    }
}
