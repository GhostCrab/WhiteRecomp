// SPDX-License-Identifier: GPL-3.0-or-later
// A made-up translation pack in Upstream's layout: a manifest, a text file of made-up lines, and a file that replaces one of the game's.
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MadeUpPack {
    private MadeUpPack() {}

    public static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    public static String manifest(String name, String base) {
        return "# made up\nname = " + name + "\ngame = FF13\nbase = " + base + "\nauthor = Somebody\nversion = 2\n";
    }

    public static Map<String, byte[]> files(String name, String base) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("translation.txt", utf8(manifest(name, base)));
        files.put("text/resident/system.txt", utf8("# a comment\n$made_1\tMade up one\n$made_2\t\n"));
        files.put("files/scene/other/plain.bin", new byte[] {7, 7, 7});
        return files;
    }

    public static byte[] zip(Map<String, byte[]> files) throws IOException {
        return MadeUpButtonMod.zip(files);
    }
}
