// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import io.whiterecomp.android.core.ShaderCount;
import io.whiterecomp.android.core.ShaderList;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * The starter list, from the App's assets into its folder on shared storage, where the Runtime reads it beside the list of its own (the core's
 * ShaderList; ff13.cfg names it: OptionsTable). And the count of both at Play, for the shared log (ShaderCount).
 */
final class Shaders {
    private Shaders() {}

    /** Before each game: this App's starter list, and the count. A failure is logged and the game starts anyway, with what is there. */
    static void prepareForPlay(Context c) {
        try {
            DeviceStorage.write(count(c), ""); // (none is better than an earlier game's, should the rest fail)
            placeStarter(c);
            DeviceStorage.write(count(c), ShaderCount.atPlay(list(c, ShaderList.OWN), list(c, ShaderList.STARTER)));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the starter list can't be put in place", e);
        }
    }

    /** This App's starter list, into the folder where the Runtime reads it. */
    static void placeStarter(Context c) throws IOException {
        File starter = file(c, ShaderList.STARTER);
        byte[] brought = brought(c);
        if (!Arrays.equals(brought, bytes(starter))) DeviceStorage.write(starter, brought);
    }

    /** What the shared log says about them. A list that can't be read doesn't keep the logs from being shared. */
    static String sentence(Context c) {
        try {
            return ShaderCount.sentence(DeviceStorage.text(count(c)), list(c, ShaderList.OWN), list(c, ShaderList.STARTER));
        } catch (IOException e) {
            return "Shader combinations: the lists can't be read (" + e.getMessage() + ").";
        }
    }

    /** An empty one when there is none, or one of another version. */
    static ShaderList list(Context c, String name) throws IOException {
        return ShaderList.read(bytes(file(c, name))).orElseGet(ShaderList::new);
    }

    private static File count(Context c) {
        return new File(c.getFilesDir(), ShaderCount.PATH);
    }

    private static File file(Context c, String name) {
        return new File(c.getExternalFilesDir(null), name); // (with shared storage away, a file that isn't there)
    }

    private static byte[] bytes(File file) throws IOException {
        return file.isFile() ? Files.readAllBytes(file.toPath()) : new byte[0];
    }

    private static byte[] brought(Context c) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try (InputStream in = c.getAssets().open(ShaderList.STARTER)) {
            byte[] part = new byte[65536];
            for (int n; (n = in.read(part)) > 0;) all.write(part, 0, n);
        }
        return all.toByteArray();
    }
}
