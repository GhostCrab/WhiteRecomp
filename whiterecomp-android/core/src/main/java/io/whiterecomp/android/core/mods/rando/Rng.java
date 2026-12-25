// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * The Randomizer's random numbers, as Upstream's launcher draws them (rando.odin, rng_*): splitmix64, one stream for each
 * seed and purpose, so that each part's result stands on its own. A change here changes every seed's game.
 */
final class Rng {
    private long state;

    private Rng(long state) {
        this.state = state;
    }

    /** @param what the stream's purpose, by name: it goes into the seed by FNV-1a */
    static Rng of(int seed, String what) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < what.length(); i++) hash = (hash ^ (what.charAt(i) & 0xff)) * 0x100000001b3L;
        Rng rng = new Rng(hash ^ (seed & 0xffffffffL) * 0xd1b54a32d192ed03L);
        rng.next();
        return rng;
    }

    long next() {
        state += 0x9e3779b97f4a7c15L;
        long z = state;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    /** From 0 to n - 1; 0 without a draw when there is nothing to choose. */
    int below(int n) {
        return n <= 1 ? 0 : (int) Long.remainderUnsigned(next(), n);
    }

    /** From 0, to under 1. */
    double unit() {
        return (next() >>> 11) / (double) (1L << 53);
    }

    /** From 1 - v to under 1 + v. */
    double factor(double v) {
        return factor(unit(), v);
    }

    static double factor(double unit, double v) {
        return 1 + (2 * unit - 1) * v;
    }

    void shuffle(int[] values) {
        for (int i = values.length - 1; i > 0; i--) {
            int j = below(i + 1);
            int held = values[i];
            values[i] = values[j];
            values[j] = held;
        }
    }

    <T> void shuffle(T[] values) {
        for (int i = values.length - 1; i > 0; i--) {
            int j = below(i + 1);
            T held = values[i];
            values[i] = values[j];
            values[j] = held;
        }
    }

    void shuffle(long[] values) {
        for (int i = values.length - 1; i > 0; i--) {
            int j = below(i + 1);
            long held = values[i];
            values[i] = values[j];
            values[j] = held;
        }
    }

    /** A place in the weights, each as likely as it is heavy. */
    int weighted(int[] weights) {
        int total = 0;
        for (int w : weights) total += w;
        int x = below(total);
        for (int i = 0; i < weights.length; i++) {
            if (x < weights[i]) return i;
            x -= weights[i];
        }
        return 0;
    }
}
