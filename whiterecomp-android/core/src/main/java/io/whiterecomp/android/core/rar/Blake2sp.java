// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

/**
 * BLAKE2sp with 32 bytes of digest and no key, after RFC 7693 and the BLAKE2 paper's tree mode: the input's blocks of 64 bytes go
 * round eight leaves of BLAKE2s, and a ninth hashes their digests. RAR 5 can use it in place of CRC32.
 */
final class Blake2sp {
    private static final int[] IV = {0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19};
    private static final byte[][] SIGMA = {
        {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}, {14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3},
        {11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4}, {7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8},
        {9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13}, {2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9},
        {12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11}, {13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10},
        {6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5}, {10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0}};

    /** One BLAKE2s node. Its last block stays in {@code block} until the end, since it is hashed with a mark. */
    private static final class Node {
        final int[] h = IV.clone(), m = new int[16], v = new int[16];
        final byte[] block = new byte[64];
        int filled;
        long counted;
        final boolean lastOfItsRow;

        Node(int offset, int depth, boolean lastOfItsRow) {
            h[0] ^= 32 | 8 << 16 | 2 << 24; // digest length, fanout, depth
            h[2] ^= offset;
            h[3] ^= depth << 16 | 32 << 24; // node depth, the leaves' digest length
            this.lastOfItsRow = lastOfItsRow;
        }

        void update(byte[] b, int offset, int length) {
            while (length > 0) {
                if (filled == 64) {
                    counted += 64;
                    compress(false);
                    filled = 0;
                }
                int n = Math.min(64 - filled, length);
                System.arraycopy(b, offset, block, filled, n);
                filled += n;
                offset += n;
                length -= n;
            }
        }

        byte[] digest() {
            counted += filled;
            java.util.Arrays.fill(block, filled, 64, (byte) 0);
            compress(true);
            byte[] out = new byte[32];
            for (int i = 0; i < 32; i++) out[i] = (byte) (h[i / 4] >>> (8 * (i % 4)));
            return out;
        }

        private void compress(boolean last) {
            for (int i = 0; i < 16; i++) {
                m[i] = block[4 * i] & 0xff | (block[4 * i + 1] & 0xff) << 8 | (block[4 * i + 2] & 0xff) << 16
                    | (block[4 * i + 3] & 0xff) << 24;
            }
            System.arraycopy(h, 0, v, 0, 8);
            System.arraycopy(IV, 0, v, 8, 8);
            v[12] ^= (int) counted;
            v[13] ^= (int) (counted >>> 32);
            if (last) {
                v[14] = ~v[14];
                if (lastOfItsRow) v[15] = ~v[15];
            }
            for (byte[] s : SIGMA) {
                mix(0, 4, 8, 12, m[s[0]], m[s[1]]);
                mix(1, 5, 9, 13, m[s[2]], m[s[3]]);
                mix(2, 6, 10, 14, m[s[4]], m[s[5]]);
                mix(3, 7, 11, 15, m[s[6]], m[s[7]]);
                mix(0, 5, 10, 15, m[s[8]], m[s[9]]);
                mix(1, 6, 11, 12, m[s[10]], m[s[11]]);
                mix(2, 7, 8, 13, m[s[12]], m[s[13]]);
                mix(3, 4, 9, 14, m[s[14]], m[s[15]]);
            }
            for (int i = 0; i < 8; i++) h[i] ^= v[i] ^ v[i + 8];
        }

        private void mix(int a, int b, int c, int d, int x, int y) {
            v[a] += v[b] + x;
            v[d] = Integer.rotateRight(v[d] ^ v[a], 16);
            v[c] += v[d];
            v[b] = Integer.rotateRight(v[b] ^ v[c], 12);
            v[a] += v[b] + y;
            v[d] = Integer.rotateRight(v[d] ^ v[a], 8);
            v[c] += v[d];
            v[b] = Integer.rotateRight(v[b] ^ v[c], 7);
        }
    }

    private final Node[] leaves = new Node[8];
    private long total;

    Blake2sp() {
        for (int i = 0; i < 8; i++) leaves[i] = new Node(i, 0, i == 7);
    }

    void update(byte[] b, int offset, int length) {
        while (length > 0) {
            int n = Math.min(64 - (int) (total % 64), length);
            leaves[(int) (total / 64 % 8)].update(b, offset, n);
            total += n;
            offset += n;
            length -= n;
        }
    }

    byte[] digest() {
        Node root = new Node(0, 1, true);
        for (Node leaf : leaves) root.update(leaf.digest(), 0, 32);
        return root.digest();
    }
}
