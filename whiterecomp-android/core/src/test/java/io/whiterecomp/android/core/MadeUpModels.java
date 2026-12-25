// SPDX-License-Identifier: GPL-3.0-or-later
// Made-up finished folders of HD Models+ and Body Sculpting, laid out as Upstream's launcher's hdmodels/out and sculpt/out are: a marker
// for each character beside chr/pc/<model>/bin, a .trb that names its own size.
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MadeUpModels {
    private MadeUpModels() {}

    public static byte[] trb(String who, int size) {
        byte[] b = new byte[size];
        ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).put("SEDBRES ".getBytes(StandardCharsets.US_ASCII)).putInt(16, size);
        byte[] name = who.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, b, 24, name.length);
        return b;
    }

    public static byte[] imgb(String who) {
        return ("picture of " + who).getBytes(StandardCharsets.US_ASCII);
    }

    /** The files of one folder: {@code from} is told in every model's content. */
    public static final class Folder {
        public final Map<String, byte[]> files = new LinkedHashMap<>();
        private final String from;

        public Folder(String from) {
            this.from = from;
        }

        public Folder marker(String name, String says) {
            files.put(name, says.getBytes(StandardCharsets.UTF_8));
            return this;
        }

        public Folder models(String... models) {
            for (String model : models) {
                files.put(CharacterModels.path(model, "trb"), trb(from + " " + model, 200));
                files.put(CharacterModels.path(model, "imgb"), imgb(from + " " + model));
            }
            return this;
        }

        public Path write(Path at) throws IOException {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                Path to = at.resolve(file.getKey());
                Files.createDirectories(to.getParent());
                Files.write(to, file.getValue());
                if (file.getKey().endsWith(".trb")) Files.write(to.resolveSibling(to.getFileName() + ".z"), new byte[3]); // (the launcher's cache)
            }
            return at;
        }
    }
}
