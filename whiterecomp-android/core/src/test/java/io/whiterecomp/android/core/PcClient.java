// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's side of the transfer, for tests: written from PcWire's comment and not from its code, so that a mistake in one of the two
// shows. It can also say what no Mod Sender would.
package io.whiterecomp.android.core;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class PcClient implements AutoCloseable {
    /** What the App answered instead of going on. */
    static final class Said extends IOException {
        private static final long serialVersionUID = 1L;

        Said(String words) {
            super(words);
        }
    }

    final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final byte[] c = new byte[32];
    private byte[] keyC, keyS;
    private long sent, received;
    /** What went over the wire from here, for the tests that look for the code in it. */
    final ByteArrayOutputStream wire = new ByteArrayOutputStream();

    PcClient(int port) throws IOException {
        this(port, 0);
    }

    /** @param room how much the App may send before this side reads it, about; 0 for the usual */
    PcClient(int port, int room) throws IOException {
        socket = new Socket();
        if (room > 0) socket.setReceiveBufferSize(room);
        socket.connect(new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), port));
        socket.setSoTimeout(20_000);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());
    }

    private void write(byte[] bytes) throws IOException {
        wire.write(bytes);
        out.write(bytes);
        out.flush();
    }

    PcClient connect(String code) throws Exception {
        return connect(code, 1, 1);
    }

    PcClient connect(String code, int version, int kind) throws Exception {
        byte[] hello = ByteBuffer.allocate(38).put("WRPC".getBytes(StandardCharsets.US_ASCII)).put((byte) version).put((byte) kind).put(c).array();
        new java.security.SecureRandom().nextBytes(c);
        System.arraycopy(c, 0, hello, 6, 32);
        write(hello);
        byte[] head = new byte[6];
        in.readFully(head);
        if (head[5] != 0) throw new Said(head[5] == 1 ? "another version" : "another kind");
        byte[] s = new byte[32];
        in.readFully(s);
        byte[] answer = ByteBuffer.allocate(38).put(head).put(s).array();
        PBEKeySpec spec = new PBEKeySpec(code.replace("-", "").toCharArray(), ByteBuffer.allocate(64).put(c).put(s).array(), 200_000, 256);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        write(hmac(key, "wr client", hello, answer));
        int verdict = in.readByte();
        if (verdict != 0) throw new Said(verdict == 2 ? "too many" : "wrong code");
        byte[] proof = new byte[32];
        in.readFully(proof);
        if (!Arrays.equals(proof, hmac(key, "wr server", hello, answer))) throw new IOException("the App didn't prove itself");
        keyC = hmac(key, "wr keys c", hello, answer);
        keyS = hmac(key, "wr keys s", hello, answer);
        return this;
    }

    private static byte[] hmac(byte[] key, String label, byte[]... parts) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        mac.update(label.getBytes(StandardCharsets.US_ASCII));
        for (byte[] part : parts) mac.update(part);
        return mac.doFinal();
    }

    byte[] frame(int type, byte[] payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(keyC, "HmacSHA256"));
        mac.update(ByteBuffer.allocate(13).putLong(sent++).put((byte) type).putInt(payload.length).array());
        mac.update(payload);
        return ByteBuffer.allocate(5 + payload.length + 32).putInt(payload.length).put((byte) type).put(payload).put(mac.doFinal()).array();
    }

    void send(int type, byte[] payload) throws Exception {
        write(frame(type, payload));
    }

    void raw(byte[] bytes) throws IOException {
        write(bytes);
    }

    /** The next frame: its payload, the type first. */
    byte[] read() throws Exception {
        int length = in.readInt();
        int type = in.readByte();
        byte[] payload = new byte[length];
        in.readFully(payload);
        byte[] says = new byte[32];
        in.readFully(says);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(keyS, "HmacSHA256"));
        mac.update(ByteBuffer.allocate(13).putLong(received++).put((byte) type).putInt(length).array());
        mac.update(payload);
        if (!Arrays.equals(mac.doFinal(), says)) throw new IOException("a changed frame from the App");
        return ByteBuffer.allocate(1 + length).put((byte) type).put(payload).array();
    }

    private byte[] expect(int type) throws Exception {
        byte[] frame = read();
        while (frame[0] == 9) frame = read();
        if (frame[0] == 3) throw new Said(new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8));
        if (frame[0] != type) throw new IOException("type " + frame[0] + " for " + type);
        return Arrays.copyOfRange(frame, 1, frame.length);
    }

    /** One Mod's files by their names: what the offer says of each, and what is sent, which a test may tell apart. */
    static final class Mod {
        final int id;
        final Map<String, byte[]> files = new LinkedHashMap<>();
        /** The size and sum that the offer says, where they aren't the content's. */
        final Map<String, Long> size = new LinkedHashMap<>();
        final Map<String, byte[]> sum = new LinkedHashMap<>();

        Mod(int id) {
            this.id = id;
        }

        Mod add(String name, byte[] content) {
            files.put(name, content);
            return this;
        }

        static Mod of(int id, Path folder) throws IOException {
            Mod mod = new Mod(id);
            try (Stream<Path> walk = Files.walk(folder)) {
                for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile).sorted()::iterator) {
                    String name = folder.relativize(file).toString().replace('\\', '/');
                    if (!name.endsWith(".z")) mod.add(name, Files.readAllBytes(file));
                }
            }
            return mod;
        }
    }

    static byte[] sha(byte[] content) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(content);
    }

    static byte[] offer(Mod... mods) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(mods.length);
        for (Mod mod : mods) {
            out.writeByte(mod.id);
            out.writeInt(mod.files.size());
            for (Map.Entry<String, byte[]> file : mod.files.entrySet()) {
                byte[] name = file.getKey().getBytes(StandardCharsets.UTF_8);
                out.writeShort(name.length);
                out.write(name);
                out.writeLong(mod.size.getOrDefault(file.getKey(), (long) file.getValue().length));
                out.write(mod.sum.getOrDefault(file.getKey(), sha(file.getValue())));
            }
        }
        return bytes.toByteArray();
    }

    /** How much of each file the App says it has, in the offer's order. */
    long[] offerAndPlan(Mod... mods) throws Exception {
        send(1, offer(mods));
        byte[] plan = expect(2);
        ByteBuffer b = ByteBuffer.wrap(plan);
        long[] have = new long[plan.length / 8];
        for (int i = 0; i < have.length; i++) have[i] = b.getLong();
        return have;
    }

    /** How large a piece is; and after how many bytes of data in all the connection is cut (0: never). */
    int piece = 1 << 16;
    long cutAfter;
    long dataSent;

    static final class Cut extends IOException {
        private static final long serialVersionUID = 1L;
    }

    /** Offers, sends what is missing, and gives the words for each Mod. */
    List<String> transfer(Mod... mods) throws Exception {
        return transferRest(offerAndPlan(mods), mods);
    }

    List<String> transferRest(Mod mod, long[] have) throws Exception {
        return transferRest(have, mod);
    }

    private List<String> transferRest(long[] have, Mod... mods) throws Exception {
        List<String> words = new ArrayList<>();
        int at = 0;
        for (Mod mod : mods) {
            int index = 0;
            for (byte[] content : mod.files.values()) {
                if (have[at] < content.length) sendFile(mod.id, index, have[at], content);
                at++;
                index++;
            }
            send(7, new byte[] {(byte) mod.id});
            byte[] result = expect(8);
            words.add(new String(result, 1, result.length - 1, StandardCharsets.UTF_8));
        }
        send(10, new byte[0]);
        return words;
    }

    void sendFile(int id, int index, long from, byte[] content) throws Exception {
        send(4, ByteBuffer.allocate(13).put((byte) id).putInt(index).putLong(from).array());
        for (int at = (int) from; at < content.length; ) {
            int n = Math.min(piece, content.length - at);
            if (cutAfter > 0 && dataSent + n > cutAfter) {
                n = (int) (cutAfter - dataSent);
                if (n > 0) send(5, Arrays.copyOfRange(content, at, at + n));
                socket.close();
                throw new Cut();
            }
            send(5, Arrays.copyOfRange(content, at, at + n));
            dataSent += n;
            at += n;
        }
        if (expect(6)[0] != 1) throw new Said("the sum didn't fit");
    }

    // ---- the smaller cutscenes (kind 2)

    /** What the App says it needs: its lines. */
    List<String> needs() throws Exception {
        return Arrays.asList(new String(expect(11), StandardCharsets.UTF_8).split("\n"));
    }

    /** One of the game's files in an offer: its index's name, the index, and the cutscenes. */
    static final class Sent {
        final String index, text;
        final Map<String, byte[]> cutscenes = new LinkedHashMap<>();
        final Map<String, Long> size = new LinkedHashMap<>();

        Sent(String index, String text) {
            this.index = index;
            this.text = text;
        }

        Sent add(String name, byte[] content) {
            cutscenes.put(name, content);
            return this;
        }
    }

    static byte[] offerOf(String quality, Sent... files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(quality.length());
        out.writeBytes(quality);
        out.writeByte(files.length);
        for (Sent file : files) {
            text(out, file.index);
            text(out, file.text);
            out.writeByte(file.cutscenes.size());
            for (Map.Entry<String, byte[]> cutscene : file.cutscenes.entrySet()) {
                text(out, cutscene.getKey());
                out.writeLong(file.size.getOrDefault(cutscene.getKey(), (long) cutscene.getValue().length));
            }
        }
        return bytes.toByteArray();
    }

    private static void text(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.writeShort(bytes.length);
        out.write(bytes);
    }

    void offerCutscenes(Sent... files) throws Exception {
        send(1, offerOf("found", files));
    }

    /** Begins with one: how much of it the App has. */
    long file(int index, byte[] sum) throws Exception {
        send(4, ByteBuffer.allocate(36).putInt(index).put(sum).array());
        return ByteBuffer.wrap(expect(12)).getLong();
    }

    /** Sends one, as far as {@link #cutAfter} lets it. @return the App's answer: "" for taken */
    String cutscene(int index, byte[] content) throws Exception {
        long have = file(index, sha(content));
        for (int at = (int) have; at < content.length; ) {
            int n = Math.min(piece, content.length - at);
            if (cutAfter > 0 && dataSent + n > cutAfter) {
                n = (int) (cutAfter - dataSent);
                if (n > 0) send(5, Arrays.copyOfRange(content, at, at + n));
                socket.close();
                throw new Cut();
            }
            send(5, Arrays.copyOfRange(content, at, at + n));
            dataSent += n;
            at += n;
        }
        return verdict();
    }

    String verdict() throws Exception {
        byte[] said = expect(6);
        return said[0] == 1 ? "" : said[0] == 0 ? "the sum didn't fit" : new String(said, 1, said.length - 1, StandardCharsets.UTF_8);
    }

    /** All of it, to the goodbye. */
    List<String> cutscenes(Sent... files) throws Exception {
        offerCutscenes(files);
        List<String> said = new ArrayList<>();
        int index = 0;
        for (Sent file : files) for (byte[] content : file.cutscenes.values()) said.add(cutscene(index++, content));
        send(10, new byte[0]);
        return said;
    }

    /** What the App says while it stands; the next frame's type has to be 9. */
    String waits() throws Exception {
        byte[] frame = read();
        if (frame[0] != 9) throw new IOException("type " + frame[0]);
        return new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8);
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
