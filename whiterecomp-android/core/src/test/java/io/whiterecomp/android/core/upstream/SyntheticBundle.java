// SPDX-License-Identifier: GPL-3.0-or-later
// Test fixture: writes small Bundles in Upstream's FFBUNDL2 format (launcher_src/bundle.odin reads them), and the
// release assets that carry them (a launcher executable, a .tar.gz or a .zip holding one), for the seam 1 tests.
package io.whiterecomp.android.core.upstream;

import io.whiterecomp.android.core.fetch.ToolchainKitFetchTest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipOutputStream;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.LZMAOutputStream;

public final class SyntheticBundle {
    public record File(String path, byte[] data, boolean executable) {}

    /** A solid block: its files packed back to back, compressed as one .lzma stream, as Upstream's packer does. */
    private final List<List<File>> blocks = new ArrayList<>();

    /** Starts a new block holding these files. */
    public SyntheticBundle block(File... files) {
        blocks.add(List.of(files));
        return this;
    }

    public static File file(String path, String text) {
        return new File(path, text.getBytes(StandardCharsets.UTF_8), false);
    }

    static File program(String path, String text) {
        return new File(path, text.getBytes(StandardCharsets.UTF_8), true);
    }

    /** Every file of the Bundle by path, for comparing what was unpacked. */
    Map<String, byte[]> files() {
        Map<String, byte[]> all = new LinkedHashMap<>();
        for (List<File> b : blocks) {
            for (File f : b) {
                all.put(f.path(), f.data());
            }
        }
        return all;
    }

    /** The Bundle's bytes: header, block table, file index, then the packed blocks. */
    public byte[] bytes() throws IOException {
        List<byte[]> raw = new ArrayList<>();
        List<byte[]> packed = new ArrayList<>();
        for (List<File> b : blocks) {
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            for (File f : b) {
                r.write(f.data());
            }
            raw.add(r.toByteArray());
            packed.add(lzma(r.toByteArray()));
        }
        int indexSize = 16 + 24 * blocks.size();
        int nf = 0;
        for (List<File> b : blocks) {
            for (File f : b) {
                indexSize += 2 + f.path().getBytes(StandardCharsets.UTF_8).length + 24;
                nf++;
            }
        }
        long total = indexSize;
        for (byte[] p : packed) {
            total += p.length;
        }
        ByteBuffer out = ByteBuffer.allocate((int) total).order(ByteOrder.LITTLE_ENDIAN);
        out.put("FFBUNDL2".getBytes(StandardCharsets.US_ASCII)).putInt(blocks.size()).putInt(nf);
        long at = indexSize;
        for (int i = 0; i < blocks.size(); i++) {
            out.putLong(raw.get(i).length).putLong(packed.get(i).length).putLong(at);
            at += packed.get(i).length;
        }
        for (int i = 0; i < blocks.size(); i++) {
            long offset = 0;
            for (File f : blocks.get(i)) {
                byte[] path = f.path().getBytes(StandardCharsets.UTF_8);
                out.putShort((short) path.length).put(path);
                out.putInt(f.executable() ? 1 : 0).putInt(i).putLong(offset).putLong(f.data().length);
                offset += f.data().length;
            }
        }
        for (byte[] p : packed) {
            out.put(p);
        }
        return out.array();
    }

    /**
     * A .lzma stream as `xz --format=lzma` writes Upstream's blocks: a 13-byte header whose size field is -1
     * (unknown), and an end marker after the data. The header's dictionary is xz's preset default (8 MiB), bigger
     * than these blocks, as Upstream's 96 MiB one is bigger than its blocks.
     */
    static byte[] lzma(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (LZMAOutputStream z = new LZMAOutputStream(out, new LZMA2Options(), -1)) {
            z.write(data);
        }
        return out.toByteArray();
    }

    /** A launcher executable: some code before and after the embedded Bundle, as Odin's #load leaves it. */
    public static byte[] launcher(byte[] bundle) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(filler(5000, 1));
        out.write(bundle);
        out.write(filler(3000, 2));
        return out.toByteArray();
    }

    /** Deterministic bytes with no "FFBUNDL2" in them. */
    static byte[] filler(int n, int seed) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) {
            b[i] = (byte) ((i * 31 + seed * 17) % 251);
        }
        return b;
    }

    /** A .tar.gz holding the launcher (Upstream's linux tarballs: the launcher and recomplauncher.json). */
    static byte[] tarGz(String name, byte[] launcher) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            tarEntry(gz, "recomplauncher.json", "{}".getBytes(StandardCharsets.UTF_8));
            tarEntry(gz, name, launcher);
            gz.write(new byte[1024]); // (the end of the archive: two empty records)
        }
        return out.toByteArray();
    }

    private static void tarEntry(OutputStream out, String name, byte[] data) throws IOException {
        byte[] h = new byte[512];
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(n, 0, h, 0, n.length);
        octal(h, 100, 8, 0755);
        octal(h, 108, 8, 0);
        octal(h, 116, 8, 0);
        octal(h, 124, 12, data.length);
        octal(h, 136, 12, 0);
        h[156] = '0';
        System.arraycopy("ustar\0".getBytes(StandardCharsets.US_ASCII), 0, h, 257, 6);
        h[263] = '0';
        h[264] = '0';
        for (int i = 148; i < 156; i++) {
            h[i] = ' ';
        }
        int sum = 0;
        for (byte b : h) {
            sum += b & 0xff;
        }
        octal(h, 148, 8, sum);
        out.write(h);
        out.write(data);
        out.write(new byte[(512 - data.length % 512) % 512]);
    }

    private static void octal(byte[] h, int at, int len, long v) {
        String s = String.format("%0" + (len - 1) + "o", v);
        System.arraycopy(s.getBytes(StandardCharsets.US_ASCII), 0, h, at, len - 1);
    }

    /** A .zip holding the launcher (Upstream's Windows and macOS assets). */
    static byte[] zip(String name, byte[] launcher) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(ToolchainKitFetchTest.entry("recomplauncher.json"));
            z.write("{}".getBytes(StandardCharsets.UTF_8));
            z.putNextEntry(ToolchainKitFetchTest.entry(name));
            z.write(launcher);
        }
        return out.toByteArray();
    }
}
