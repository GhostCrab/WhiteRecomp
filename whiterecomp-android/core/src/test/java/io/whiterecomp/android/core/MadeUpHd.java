// SPDX-License-Identifier: GPL-3.0-or-later
// A made-up game and a made-up folder of HD Textures for it, laid out as the game's and Upstream's launcher's are: lists of files with
// the areas' lists as entries of the main archive (mods/MadeUpArchives), the same names in both, other sizes.
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.mods.MadeUpArchives;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

public final class MadeUpHd {
    private MadeUpHd() {}

    private static byte[] noise(int seed, int size) {
        byte[] b = new byte[size];
        new Random(seed).nextBytes(b);
        return b;
    }

    /** The files of white_data for one region, by their paths: the game's with {@code size} 100, textures made sharper with more. */
    public static Map<String, byte[]> files(String r, int size, String... zones) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<String, byte[]> main = new LinkedHashMap<>();
        main.put("db/first.bin", noise(1, size));
        for (String zone : zones) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("bg/" + zone + "/block.imgb", noise(zone.hashCode(), size * 3));
            MadeUpArchives.Archive archive = MadeUpArchives.archive(entries, 2);
            files.put("zone/white_" + zone + r + "_img.win32.bin", archive.data());
            main.put("zone/filelist_" + zone + r + ".win32.bin", archive.list());
        }
        main.put("db/last.bin", noise(2, size));
        put(files, "filelist" + r, "white_img" + r, MadeUpArchives.archive(main, 2));
        put(files, "filelist_scr" + r, "white_scr" + r, MadeUpArchives.archive(Map.of("chr/a.trb", noise(3, size * 2)), 2));
        return files;
    }

    private static void put(Map<String, byte[]> files, String list, String data, MadeUpArchives.Archive archive) {
        files.put("sys/" + list + ".win32.bin", archive.list());
        files.put("sys/" + data + ".win32.bin", archive.data());
    }

    public static byte[] marker(String region, int zones) {
        return ("# made up\nzip=a.zip\nzip_path=C:/somewhere/a.zip\nregion=" + region + "\nzones=" + zones + "\nmodels=1\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    /** The launcher's folder for two areas of the English voices, its marker with it. */
    public static Map<String, byte[]> folder(int size) throws IOException {
        Map<String, byte[]> files = files("u", size, "z002", "z003");
        files.put("whiterecomp_hd.txt", marker("u", 2));
        return files;
    }

    public static Path write(Path at, Map<String, byte[]> files) throws IOException {
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            Path to = at.resolve(file.getKey());
            Files.createDirectories(to.getParent());
            Files.write(to, file.getValue());
        }
        return at;
    }

    /** A game folder with both of the made-up areas. */
    public static Path game(Path at) throws IOException {
        Path game = at.resolve("FINAL FANTASY XIII");
        write(game.resolve("white_data"), files("u", 100, "z002", "z003"));
        return game;
    }
}
