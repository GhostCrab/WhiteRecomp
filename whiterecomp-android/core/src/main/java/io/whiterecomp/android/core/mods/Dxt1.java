// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

/**
 * The game's DXT1 pictures (8 bytes for each block of 4 by 4 pixels), unpacked into pixels of four bytes (red, green, blue,
 * alpha) and back, as Upstream's launcher does it (ark.odin): each block's two colours are the darkest and the lightest of
 * its pixels, and a block with see-through pixels takes the form with three colours.
 */
final class Dxt1 {
    private Dxt1() {}

    /** @return the pixels as 0xAARRGGBB */
    static int[] decode(byte[] source, int width, int height) {
        int[] pixels = new int[width * height];
        int across = width / 4;
        for (int by = 0; by < height / 4; by++) {
            for (int bx = 0; bx < across; bx++) {
                int o = (by * across + bx) * 8;
                if (o + 8 > source.length) return pixels;
                int[] palette = palette(source[o] & 0xff | (source[o + 1] & 0xff) << 8, source[o + 2] & 0xff | (source[o + 3] & 0xff) << 8);
                int bits = source[o + 4] & 0xff | (source[o + 5] & 0xff) << 8 | (source[o + 6] & 0xff) << 16 | (source[o + 7] & 0xff) << 24;
                for (int i = 0; i < 16; i++) pixels[(by * 4 + i / 4) * width + bx * 4 + i % 4] = palette[bits >>> (2 * i) & 3];
            }
        }
        return pixels;
    }

    static byte[] encode(int[] pixels, int width, int height) {
        byte[] out = new byte[width * height / 2];
        int across = width / 4;
        int[] block = new int[16];
        for (int by = 0; by < height / 4; by++) {
            for (int bx = 0; bx < across; bx++) {
                for (int i = 0; i < 16; i++) block[i] = pixels[(by * 4 + i / 4) * width + bx * 4 + i % 4];
                int lo = -1, hi = -1;
                boolean holes = false;
                for (int i = 0; i < 16; i++) {
                    if ((block[i] >>> 24) < 128) {
                        holes = true;
                        continue;
                    }
                    if (lo < 0 || light(block[i]) < light(block[lo])) lo = i;
                    if (hi < 0 || light(block[i]) > light(block[hi])) hi = i;
                }
                int a = 0, b = 0;
                if (lo >= 0) {
                    a = pack(block[hi]);
                    b = pack(block[lo]);
                }
                // (three colours: a <= b; four colours: a > b)
                if (holes || a == b ? a > b : a < b) {
                    int t = a;
                    a = b;
                    b = t;
                }
                int[] palette = palette(a, b);
                int bits = 0;
                for (int i = 0; i < 16; i++) {
                    int index = 3;
                    if ((block[i] >>> 24) >= 128) {
                        int best = Integer.MAX_VALUE;
                        for (int k = 0; k < 4; k++) {
                            if ((palette[k] >>> 24) < 128) continue;
                            int distance = 0;
                            for (int shift = 0; shift <= 16; shift += 8) {
                                int e = (palette[k] >> shift & 0xff) - (block[i] >> shift & 0xff);
                                distance += e * e;
                            }
                            if (distance < best) {
                                best = distance;
                                index = k;
                            }
                        }
                    }
                    bits |= index << (2 * i);
                }
                int o = (by * across + bx) * 8;
                out[o] = (byte) a;
                out[o + 1] = (byte) (a >> 8);
                out[o + 2] = (byte) b;
                out[o + 3] = (byte) (b >> 8);
                for (int k = 0; k < 4; k++) out[o + 4 + k] = (byte) (bits >>> (8 * k));
            }
        }
        return out;
    }

    static int argb(int alpha, int red, int green, int blue) {
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int light(int c) {
        return 2 * (c >> 16 & 0xff) + 5 * (c >> 8 & 0xff) + (c & 0xff);
    }

    private static int pack(int c) {
        return (c >> 16 & 0xff) >> 3 << 11 | (c >> 8 & 0xff) >> 2 << 5 | (c & 0xff) >> 3;
    }

    private static int[] wide(int v) {
        int r = v >> 11 & 31, g = v >> 5 & 63, b = v & 31;
        return new int[] {r << 3 | r >> 2, g << 2 | g >> 4, b << 3 | b >> 2};
    }

    private static int[] palette(int a, int b) {
        int[] x = wide(a), y = wide(b);
        int[] palette = new int[4]; // (the fourth is see-through black where there are three colours)
        palette[0] = argb(255, x[0], x[1], x[2]);
        palette[1] = argb(255, y[0], y[1], y[2]);
        if (a > b) {
            palette[2] = argb(255, (2 * x[0] + y[0]) / 3, (2 * x[1] + y[1]) / 3, (2 * x[2] + y[2]) / 3);
            palette[3] = argb(255, (x[0] + 2 * y[0]) / 3, (x[1] + 2 * y[1]) / 3, (x[2] + 2 * y[2]) / 3);
        } else {
            palette[2] = argb(255, (x[0] + y[0]) / 2, (x[1] + y[1]) / 2, (x[2] + y[2]) / 2);
        }
        return palette;
    }
}
