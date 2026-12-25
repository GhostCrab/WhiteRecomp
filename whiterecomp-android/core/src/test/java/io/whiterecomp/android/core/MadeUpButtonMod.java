// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A made-up "Console Button Prompts": the two files it is told by, each as large as the game's own, with a made-up texture where the
 * icons lie (mostly see-through, some of it solid), in the folder of the mod's ZIP. Nothing of the mod or the game is in it.
 */
final class MadeUpButtonMod {
    static final int IMGB_BYTES = 9247264;
    static final int ICONS_AT = 0x4cbc20;
    static final int ICON_BYTES = 256 * 128 * 4;
    static final String TOP = "Console Buttons (v2.0)/";

    private MadeUpButtonMod() {}

    /** The texture: the left quarter solid in {@code shade}, the rest see-through. */
    static byte[] pixels(int shade) {
        byte[] px = new byte[ICON_BYTES];
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 64; x++) {
                int at = (y * 256 + x) * 4;
                px[at] = (byte) shade;
                px[at + 3] = (byte) 0xff;
            }
        }
        return px;
    }

    static byte[] imgb(int shade) {
        byte[] file = new byte[IMGB_BYTES];
        System.arraycopy(pixels(shade), 0, file, ICONS_AT, ICON_BYTES);
        return file;
    }

    static Map<String, byte[]> files() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put(TOP + "Readme.txt", "made up".getBytes());
        files.put(TOP + "mod/prog/misc/system.win32.360", imgb(1));
        files.put(TOP + "mod/prog/misc/system.win32.ps3", imgb(2));
        return files;
    }

    static byte[] zip(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    static Path write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.write(file, bytes);
    }
}
