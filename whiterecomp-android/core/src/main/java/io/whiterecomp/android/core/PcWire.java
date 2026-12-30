// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * What the Mod Sender on a PC (mod-sender/Send.cs) and PcReceiver.java say to each other, the handshake and the frames. Both sides are
 * written from this comment; the two have to change together.
 *
 * <p>The hello, from the PC: "WRPC", a byte of version (1), a byte of kind (1: Mods), 32 random bytes. The App's answer: "WRPC", its
 * version, a status (0: go on; 1: another version; 2: a kind it doesn't take), then 32 random bytes, or for a refusal nothing more: who
 * hasn't proved the code yet gets to show no words of its own, so the program says these in its own. The second kind is 2: the smaller
 * cutscenes. An App from before it refuses that one here.
 *
 * <p>The code that the App shows is the only secret. Both sides make K = PBKDF2-HMAC-SHA256(code, the two random values, 200,000 rounds,
 * 32 bytes), and T = the hello and the answer. The PC sends HMAC(K, "wr client" T); the App answers 0 and HMAC(K, "wr server" T), or 1
 * (a wrong code), or 2 (a wrong code, and it listens no longer). So the code never goes over the wire, each side proves it knows it, and the random values of both make a
 * recorded proof worth nothing again. What an eavesdropper can do with a recording is try codes against it: each try costs the 200,000
 * rounds, and there are 2^50 codes, and the code is dead once the page is closed.
 *
 * <p>After that, frames, each way with a key of its own, HMAC(K, "wr keys c" T) from the PC and HMAC(K, "wr keys s" T) from the App:
 * a u32 length of the payload, a byte of type, the payload, and HMAC(key, u64 number of the frame, type, length, payload). A frame that
 * was changed, repeated, left out or turned round ends the connection. The contents aren't encrypted: they are the Player's own
 * textures and models, and names, sizes and sums; no code and no key goes over the wire.
 *
 * <p>While a transfer runs the App also sends an empty frame "working" every 5 seconds. A connection can be gone without a word reaching
 * the PC (a Wi-Fi switched off): the program gives it up after 60 seconds in which it could write nothing and heard nothing. While it
 * stands, the frame says what it waits for, in words that go on "The handheld waits: ".
 *
 * <p><b>Mods.</b> The PC offers all of them at once (OFFER), the App says how much of each file is here (PLAN), and the PC sends the rest of each:
 * FILE (a byte of Mod, u32 which file, u64 from where), DATA, and the App's FILEOK (1: its sum is right). MODDONE has the App add it (RESULT).
 *
 * <p><b>Cutscenes.</b> The App begins, with what is needed (NEEDS), lines of text: "quality WORD" (one of SmallerLevel's, or "any"), "voices LANGUAGE" for each whose cutscenes are wanted, then
 * "need NAME PLACE FRAMES" for each cutscene, by its MP4's name. The PC offers some of them (OFFER): a byte of length and the word of
 * their quality ("found" for what the App knows nothing about); a byte, how many of the game's files; for each a u16 of length and its
 * index's name, a u16 of length and the index, a byte, how many cutscenes, and for each a u16 of length and its MP4's name and a u64 of size. For
 * each in this order the PC then sends FILE (u32 which one in the offer, the 32 bytes of its SHA-256), the App says how much of
 * that content is here (HERE, a u64), the PC sends the rest (DATA), and the App answers FILEOK: 1, it is in its place and may go
 * on the PC; 0, its sum was another; 2 and words, it isn't what it should be. After the last one the PC may make another offer, of cutscenes that it has made meanwhile. As long
 * as it has nothing to send it sends WORKING every few seconds, or the App takes it for gone. BYE ends it, in the middle of a file too: then it was
 * stopped on the PC, for Mods as well. A PC that makes them (mod-sender/Making.cs) offers one at a time, and after a break it calls again with the
 * same code: with its page out of sight the App holds the transfer for that (PcReceiver).
 */
final class PcWire {
    static final byte[] MAGIC = "WRPC".getBytes(StandardCharsets.US_ASCII);
    static final int VERSION = 1, MODS = 1, CUTSCENES = 2;
    static final int ROUNDS = 200_000;
    static final int PROOF = 32, NONCE = 32;

    // the types of frames; the PC's first
    static final int OFFER = 1, FILE = 4, DATA = 5, MODDONE = 7, BYE = 10;
    static final int PLAN = 2, REFUSE = 3, FILEOK = 6, RESULT = 8, WORKING = 9, NEEDS = 11, HERE = 12;

    static final int MOST_DATA = 1 << 20, MOST_OFFER = 4 << 20, MOST_CUTSCENES = 64 << 10, MOST_SMALL = 4096;

    /** Crockford's letters: no I, L, O or U, so that what is read off a screen can't be taken for something else. */
    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final int CODE_LETTERS = 10; // (50 bits)

    private PcWire() {}

    /** Ten letters in two groups of five, new each time. */
    static String newCode(SecureRandom random) {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LETTERS; i++) {
            if (i == CODE_LETTERS / 2) code.append('-');
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** A code as typed: case, spaces and dashes don't count, and O, I and L are read as 0, 1 and 1. */
    static String normal(String typed) {
        StringBuilder code = new StringBuilder();
        for (char c : typed.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            if (c == 'O') c = '0';
            if (c == 'I' || c == 'L') c = '1';
            if (c != '-' && c != ' ') code.append(c);
        }
        return code.toString();
    }

    static byte[] key(String code, byte[] clientNonce, byte[] serverNonce) {
        try {
            byte[] salt = ByteBuffer.allocate(clientNonce.length + serverNonce.length).put(clientNonce).put(serverNonce).array();
            PBEKeySpec spec = new PBEKeySpec(normal(code).toCharArray(), salt, ROUNDS, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // (every Java and Android 10 have it)
        }
    }

    static byte[] hmac(byte[] key, byte[]... parts) {
        Mac mac = mac(key);
        for (byte[] part : parts) mac.update(part);
        return mac.doFinal();
    }

    private static Mac mac(byte[] key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean same(byte[] a, byte[] b) {
        return MessageDigest.isEqual(a, b); // (in constant time)
    }

    static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** One frame read and checked. */
    record Frame(int type, byte[] payload) {}

    /** The frames that come from the other side. */
    static final class In {
        private final DataInputStream in;
        private final Mac mac;
        private long number;

        In(DataInputStream in, byte[] key) {
            this.in = in;
            this.mac = mac(key);
        }

        /** @param most the largest payload that may come now: nothing longer is read or kept */
        Frame read(int most) throws IOException {
            int length = in.readInt();
            int type = in.readUnsignedByte();
            if (length < 0 || length > most) throw new IOException("a frame of " + length + " bytes");
            byte[] payload = new byte[length];
            in.readFully(payload);
            byte[] says = new byte[PROOF];
            in.readFully(says);
            mac.update(head(number++, type, length));
            mac.update(payload);
            if (!same(mac.doFinal(), says)) throw new IOException("a frame that was changed on the way");
            return new Frame(type, payload);
        }
    }

    /** The frames that go to the other side. */
    static final class Out {
        private final OutputStream out;
        private final Mac mac;
        private long number;

        Out(OutputStream out, byte[] key) {
            this.out = out;
            this.mac = mac(key);
        }

        synchronized void write(int type, byte[] payload) throws IOException {
            byte[] head = head(number++, type, payload.length);
            mac.update(head);
            mac.update(payload);
            byte[] sum = mac.doFinal();
            out.write(ByteBuffer.allocate(5).putInt(payload.length).put((byte) type).array());
            out.write(payload);
            out.write(sum);
            out.flush();
        }
    }

    private static byte[] head(long number, int type, int length) {
        return ByteBuffer.allocate(13).putLong(number).put((byte) type).putInt(length).array();
    }
}
