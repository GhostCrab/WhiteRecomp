// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * "Console Button Prompts" (Nexus, FINAL FANTASY XIII, mod 60), told by its two copies of the game's {@code system.win32.imgb},
 * {@code system.win32.ps3} and {@code .360}. They differ from the game's in one texture, the controller's prompts, 256 x 128 pixels of four
 * bytes, which is cut from each and written as a .dds for the Runtime, as Upstream's launcher does it (launcher_src/buttons.odin; the
 * figures below are its own: docs/upstream-touchpoints.md).
 */
final class ButtonIconsKind implements ModKind {
    static final long IMGB_BYTES = 9247264;
    private static final int ICONS_AT = 0x4cbc20;
    private static final int WIDTH = 256, HEIGHT = 128, BYTES = WIDTH * HEIGHT * 4;
    private static final int HEADER = 128;
    static final long DDS_BYTES = HEADER + BYTES;
    static final String PLAYSTATION = "button_ps.dds", XBOX = "button_xb.dds";

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        List<ModSource.Item> items = source.items();
        Optional<ModSource.Item> ps = find(items, "system.win32.ps3"), xbox = find(items, "system.win32.360");
        if (!ps.isPresent() || !xbox.isPresent()) return null;
        if (ps.get().bytes() != IMGB_BYTES || xbox.get().bytes() != IMGB_BYTES) {
            throw new ModRefused("That is Console Button Prompts in another version than 2.0, which is the one that works here.");
        }
        return new ModImport.Found("Better Button Icons", ButtonIcons.FOLDER, 2 * DDS_BYTES, this);
    }

    private static Optional<ModSource.Item> find(List<ModSource.Item> items, String end) {
        return items.stream().filter(item -> item.lower().endsWith(end)).findFirst();
    }

    @Override
    public void unpack(ModSource source, ModStaging into) throws IOException {
        List<ModSource.Item> items = source.items();
        for (String[] kind : new String[][] {{"system.win32.ps3", PLAYSTATION}, {"system.win32.360", XBOX}}) {
            byte[] pixels = icons(source, find(items, kind[0]).get());
            into.write(kind[1], dds(pixels));
        }
    }

    private static byte[] icons(ModSource source, ModSource.Item item) throws IOException {
        byte[] pixels = new byte[BYTES];
        try (InputStream in = source.open(item)) {
            byte[] piece = new byte[1 << 16];
            long at = 0;
            for (int n; (n = in.read(piece)) >= 0; at += n) { // (to the end: a ZIP's checksum is looked at there)
                if (at + n > IMGB_BYTES) break;
                int from = (int) Math.max(0, ICONS_AT - at), to = (int) Math.min(n, ICONS_AT + BYTES - at);
                if (from < to) System.arraycopy(piece, from, pixels, (int) (at + from - ICONS_AT), to - from);
            }
            if (at != IMGB_BYTES) throw new ModRefused("That mod is incomplete or damaged. Download it again.");
        }
        // (the prompts are mostly see-through, but not all: a slice of something else would not be)
        int clear = 0, solid = 0;
        for (int i = 3; i < BYTES; i += 4) {
            if (pixels[i] == 0) clear++;
            else if (pixels[i] == (byte) 0xff) solid++;
        }
        if (clear < WIDTH * HEIGHT / 4 || solid < 500) throw new ModRefused("Its files hold no button pictures where Console Button Prompts 2.0 has them.");
        return pixels;
    }

    /** A .dds of one level of A8R8G8B8, as the Runtime's hdt_load_file reads it. */
    private static byte[] dds(byte[] pixels) {
        byte[] out = Arrays.copyOf(new byte[0], HEADER + pixels.length);
        int[][] fields = {{0, 0x20534444}, {4, 124}, {8, 0x100F}, {12, HEIGHT}, {16, WIDTH}, {20, WIDTH * 4}, {76, 32}, {80, 0x41}, {88, 32},
                {92, 0x00ff0000}, {96, 0x0000ff00}, {100, 0x000000ff}, {104, 0xff000000}, {108, 0x1000}};
        for (int[] field : fields) {
            for (int i = 0; i < 4; i++) out[field[0] + i] = (byte) (field[1] >>> 8 * i);
        }
        System.arraycopy(pixels, 0, out, HEADER, pixels.length);
        return out;
    }
}
