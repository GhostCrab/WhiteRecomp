// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.nio.file.Path;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.BindException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;

/**
 * "Receive from a PC": the App waits and the PC calls (PcWire.java says what they say). It listens from its {@link #open} until the
 * page is left and no transfer runs, and stops for good after a few wrong codes. A few callers may be in the handshake side by side, so
 * that silent strangers don't keep the Player's PC out; one that has proved the code is served at a time, and the next waits its turn.
 * Without the code nothing is taken and nothing told. What has arrived is kept (PcInbox.java), and a Mod that is whole is added by the same ModImport as a folder
 * that the Player picked.
 *
 * <p>What the App does around it is its {@link Host}: whether anything is in the way, the service that keeps a transfer going with the
 * screen off, the switch of the Mod afterwards.
 */
public final class PcReceiver implements Closeable {
    /** The first of the ports it listens on; the PC looks at these {@link #PORTS}. */
    public static final int PORT = 47813;
    public static final int PORTS = 5;
    /** A code that is wrong this often ends the listening. */
    static final int MOST_WRONG = 5;
    private static final int MOST_FILES = 20_000, MOST_NAME = 300;
    /** The callers that may be in the handshake at once; one more ends the oldest of them. */
    static final int MOST_CALLING = 8;
    private static final long MOST_BYTES = 64L << 30;

    /** The App, as a transfer needs it. */
    public interface Host {
        /** What is asked of an import (ModImport.java); a Mod is moved in where it can be. */
        ModImport.Device device();

        ModFolders folders();

        /**
         * A PC with the code wants to send these Mods. Why it can't now, in a sentence for the Player; or null, and from then on a
         * transfer runs, until {@link #ended}: the App starts nothing else beside it.
         */
        String begin(List<String> mods);

        /** How much of all that is to come is here, and which Mod is coming. */
        void receiving(String mod, long done, long total);

        /** A Mod was added: it is switched on and the game's file written. What more there is to say of it; empty for nothing. */
        String added(ModImport.Found found) throws IOException;

        /** The transfer is over, after a {@link #begin} that said null. */
        void ended(String said, boolean wrong);
    }

    /** The limits of a connection, in milliseconds; the tests take less. */
    static int handshakeMs = 15_000, silentMs = 30_000;
    /** How often a transfer tells the PC that the App is there; the tests take other times. */
    static int beatMs = 5_000;

    private final Host host;
    private final ServerSocket server;
    private final String code;
    private final SecureRandom random;
    private final Timer deadline = new Timer("pc-deadline", true);
    private volatile Socket open; // (the connection that is being served)
    private final List<Caller> calling = new ArrayList<>(); // (in the handshake, the oldest first; guarded by itself)
    private final Object turn = new Object(); // (held by the one session that runs)
    private final Object tries = new Object(); // (guards the count of wrong codes, and what is answered to a proof)
    private volatile boolean closed, locked, transferring, cancelled;
    private boolean pageOpen = true;
    private int wrong;

    private PcReceiver(Host host, ServerSocket server, SecureRandom random) {
        this.host = host;
        this.server = server;
        this.random = random;
        this.code = PcWire.newCode(random);
        Thread accepting = new Thread(this::accept, "pc-receive");
        accepting.setDaemon(true);
        accepting.start();
    }

    /**
     * Listens from now on, with a new code.
     *
     * @param address where: every interface of the handheld's, or on a PC's test the loopback alone
     * @param firstPort the first of {@link #PORTS} ports that is free is taken
     */
    public static PcReceiver open(Host host, InetAddress address, int firstPort) throws IOException {
        for (int port = firstPort; ; port++) {
            ServerSocket server = new ServerSocket();
            try {
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress(address, port));
                return new PcReceiver(host, server, new SecureRandom());
            } catch (BindException e) {
                server.close();
                if (firstPort == 0 || port >= firstPort + PORTS - 1) throw e;
            }
        }
    }

    public int port() {
        return server.getLocalPort();
    }

    public String code() {
        return code;
    }

    public boolean listening() {
        return !closed;
    }

    /** Whether it stopped listening for wrong codes. */
    public boolean locked() {
        return locked;
    }

    public boolean transferring() {
        return transferring;
    }

    /** The page was left, or is out of sight: it listens no longer, unless a transfer runs, which it then ends with. */
    public synchronized void pageLeft() {
        pageOpen = false;
        if (!transferring) close();
    }

    /** The page is back while a transfer still runs. */
    public synchronized void pageBack() {
        pageOpen = true;
    }

    /** The Player cancelled the transfer. What has arrived stays. */
    public void cancel() {
        cancelled = true;
        Socket connection = open;
        if (connection != null) {
            try {
                connection.shutdownInput(); // (a read that waits comes back)
            } catch (IOException e) {
                // (it is closed already)
            }
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        deadline.cancel();
        end(server);
        end(open);
        synchronized (calling) {
            for (Caller caller : calling) end(caller.connection);
        }
    }

    private static void end(Closeable what) {
        try {
            if (what != null) what.close();
        } catch (IOException e) {
            // (there is nothing left to do with it)
        }
    }

    /** A connection that hasn't proved the code yet. */
    private static final class Caller {
        final Socket connection;
        volatile boolean saidHello;

        Caller(Socket connection) {
            this.connection = connection;
        }
    }

    private void accept() {
        while (!closed && !server.isClosed()) {
            Socket connection;
            try {
                connection = server.accept();
            } catch (IOException e) {
                continue; // (the listening ended)
            }
            if (!homely(connection.getInetAddress())) {
                end(connection);
                continue;
            }
            Caller caller = new Caller(connection);
            synchronized (calling) {
                if (calling.size() >= MOST_CALLING) {
                    // (one that hasn't said a word goes first: the Player's PC speaks at once)
                    Caller oldest = calling.stream().filter(c -> !c.saidHello).findFirst().orElse(calling.get(0));
                    calling.remove(oldest);
                    end(oldest.connection);
                }
                calling.add(caller);
            }
            Thread serving = new Thread(() -> {
                try (Socket mine = caller.connection) {
                    if (!closed) serve(caller);
                } catch (IOException e) {
                    // (the connection broke, or the listening ended: what has to be said of it was said in serve)
                } catch (RuntimeException e) {
                    // (what a peer sends must never end the App)
                } finally {
                    synchronized (calling) {
                        calling.remove(caller);
                    }
                }
            }, "pc-caller");
            serving.setDaemon(true);
            serving.start();
        }
    }

    /** A home network's address, or this device's own: nothing from the open internet, such as through a mobile connection. */
    static boolean homely(InetAddress from) {
        if (from.isLoopbackAddress() || from.isSiteLocalAddress() || from.isLinkLocalAddress()) return true;
        return from instanceof Inet6Address && (from.getAddress()[0] & 0xfe) == 0xfc; // (IPv6's local addresses, fc00::/7)
    }

    private void serve(Caller caller) throws IOException {
        Socket connection = caller.connection;
        TimerTask cut = new TimerTask() {
            @Override
            public void run() {
                try {
                    connection.close();
                } catch (IOException e) {
                    // (closed already)
                }
            }
        };
        deadline.schedule(cut, handshakeMs); // (all of the handshake, however slowly its bytes come)
        connection.setSoTimeout(handshakeMs);
        connection.setTcpNoDelay(true);
        DataInputStream in = new DataInputStream(new BufferedInputStream(connection.getInputStream(), 1 << 16));
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(connection.getOutputStream(), 1 << 16));

        byte[] hello = new byte[PcWire.MAGIC.length + 2 + PcWire.NONCE];
        in.readFully(hello);
        caller.saidHello = true;
        for (int i = 0; i < PcWire.MAGIC.length; i++) if (hello[i] != PcWire.MAGIC[i]) return;
        int version = hello[4] & 0xff, kind = hello[5] & 0xff;
        if (version != PcWire.VERSION || kind != PcWire.MODS) {
            out.write(PcWire.MAGIC);
            out.writeByte(PcWire.VERSION);
            out.writeByte(version != PcWire.VERSION ? 1 : 2);
            out.flush();
            drain(connection, in);
            return;
        }
        byte[] nonce = new byte[PcWire.NONCE];
        random.nextBytes(nonce);
        byte[] answer = ByteBuffer.allocate(6 + PcWire.NONCE).put(PcWire.MAGIC).put((byte) PcWire.VERSION).put((byte) 0).put(nonce).array();
        out.write(answer);
        out.flush();

        byte[] proof = new byte[PcWire.PROOF];
        in.readFully(proof);
        byte[] key = PcWire.key(code, java.util.Arrays.copyOfRange(hello, 6, hello.length), nonce);
        boolean right = PcWire.same(proof, PcWire.hmac(key, PcWire.ascii("wr client"), hello, answer));
        int verdict;
        synchronized (tries) {
            // (after the lock no proof is answered, the right one neither: several may be on their way at once)
            if (locked) return;
            if (!right && ++wrong >= MOST_WRONG) {
                locked = true;
                closed = true;
                end(server);
            }
            verdict = right ? 0 : locked ? 2 : 1;
        }
        if (!right) {
            out.writeByte(verdict);
            out.flush();
            drain(connection, in);
            return;
        }
        synchronized (calling) {
            calling.remove(caller); // (proved: no newer caller ends it)
        }
        out.writeByte(0);
        out.write(PcWire.hmac(key, PcWire.ascii("wr server"), hello, answer));
        out.flush();
        cut.cancel();
        synchronized (turn) { // (one session at a time; what this PC offers waits in the connection meanwhile)
            if (closed) return; // (the page was left while it waited)
            open = connection;
            try {
                connection.setSoTimeout(silentMs);
                cancelled = false;
                new Session(connection, in,
                        new PcWire.In(in, PcWire.hmac(key, PcWire.ascii("wr keys c"), hello, answer)),
                        new PcWire.Out(out, PcWire.hmac(key, PcWire.ascii("wr keys s"), hello, answer))).run();
            } finally {
                open = null;
            }
        }
    }

    /** What was written reaches the other side before the connection is closed: closing with bytes unread would throw it away. */
    private static void drain(Socket connection, InputStream in) {
        try {
            connection.shutdownOutput();
            connection.setSoTimeout(1000);
            byte[] piece = new byte[1 << 16];
            long until = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < until && in.read(piece) >= 0) {}
        } catch (IOException e) {
            // (it is gone)
        }
    }

    /** Why the transfer ends, to be told to both sides. */
    private static final class Refused extends IOException {
        private static final long serialVersionUID = 1L;

        Refused(String why) {
            super(why);
        }
    }

    private static final class Coming {
        final PcMod mod;
        final List<PcInbox.Offered> files = new ArrayList<>();
        PcInbox inbox;
        long[] have;
        boolean added;

        Coming(PcMod mod) {
            this.mod = mod;
        }
    }

    /** What a PC that has proved itself asks for, from its offer to its goodbye. */
    private final class Session {
        private final Socket connection;
        private final InputStream raw;
        private final PcWire.In in;
        private final PcWire.Out out;
        private final List<String> said = new ArrayList<>(); // (what each Mod that was added has to say)
        private boolean wrongly;
        private long done, total;
        private String mod = "";
        private Timer beating; // (null: no transfer runs)

        /**
         * Tells the PC every few seconds that the App is there, whatever the transfer's thread is at: it may stand for a long while, such
         * as in a pause for the battery, and a PC that hears nothing gives a connection up that is gone without a word.
         */
        private void beat() {
            beating = new Timer("pc-beat", true);
            beating.schedule(new TimerTask() {
                @Override
                public void run() {
                    try {
                        out.write(PcWire.WORKING, new byte[0]);
                    } catch (IOException e) {
                        cancel(); // (the connection is gone: the session finds that out by itself)
                    }
                }
            }, beatMs, beatMs);
        }

        Session(Socket connection, InputStream raw, PcWire.In in, PcWire.Out out) {
            this.connection = connection;
            this.raw = raw;
            this.in = in;
            this.out = out;
        }

        void run() throws IOException {
            boolean begun = false;
            String ending = null;
            try {
                List<Coming> mods = offered(in.read(PcWire.MOST_OFFER));
                long[] plan = prepare(mods);
                List<String> names = new ArrayList<>();
                for (Coming coming : mods) names.add(coming.mod.label);
                // (the page can't end the listening under it from here on; and the App is asked outside the lock, since it asks the
                // screen's thread, which may be waiting for the lock)
                synchronized (PcReceiver.this) {
                    if (closed) throw new Refused("The handheld stopped listening.");
                    transferring = true;
                }
                String why = host.begin(names);
                if (why != null) throw new Refused(why);
                begun = true;
                beat();
                send(mods, plan);
            } catch (Refused e) {
                ending = e.getMessage();
                tell(ending);
            } catch (ModImport.Stopped e) {
                ending = "Cancelled on the handheld. What arrived is kept: send again, and it goes on from there.";
                tell(ending);
            } catch (IOException e) {
                if (cancelled) {
                    ending = "Cancelled on the handheld. What arrived is kept: send again, and it goes on from there.";
                    tell(ending);
                } else {
                    ending = "The connection to the PC broke off. What arrived is kept: send again, and it goes on from there.";
                }
            } catch (RuntimeException e) {
                ending = "What the PC sent can't be read. Update the program on the PC.";
                throw e;
            } finally {
                if (beating != null) beating.cancel();
                if (begun) {
                    if (ending != null) said.add(ending);
                    host.ended(String.join(" ", said), ending != null || wrongly);
                }
                synchronized (PcReceiver.this) {
                    transferring = false;
                    if (!pageOpen) PcReceiver.this.close();
                }
            }
        }

        private void tell(String why) {
            try {
                out.write(PcWire.REFUSE, why.getBytes(StandardCharsets.UTF_8));
                drain(connection, raw);
            } catch (IOException e) {
                // (the connection is gone: the Player reads it on the handheld)
            }
        }

        private List<Coming> offered(PcWire.Frame frame) throws IOException {
            if (frame.type() != PcWire.OFFER) throw new IOException("no offer");
            ByteBuffer b = ByteBuffer.wrap(frame.payload());
            List<Coming> mods = new ArrayList<>();
            Set<PcMod> seen = new HashSet<>();
            long bytes = 0;
            int count = b.get() & 0xff;
            if (count == 0 || count > PcMod.values().length) throw new IOException("an offer of " + count);
            for (int m = 0; m < count; m++) {
                PcMod mod = PcMod.of(b.get() & 0xff);
                if (mod == null || !seen.add(mod)) throw new Refused("The PC offers a mod that WhiteRecomp doesn't know. Update WhiteRecomp.");
                Coming coming = new Coming(mod);
                int files = b.getInt();
                if (files <= 0 || files > MOST_FILES) throw new Refused("The PC offers more files than a mod has.");
                Set<String> names = new HashSet<>();
                for (int f = 0; f < files; f++) {
                    int length = b.getShort() & 0xffff;
                    if (length == 0 || length > MOST_NAME) throw new IOException("a name of " + length);
                    byte[] name = new byte[length];
                    b.get(name);
                    long size = b.getLong();
                    byte[] sum = new byte[32];
                    b.get(sum);
                    String ours = mod.name(new String(name, StandardCharsets.UTF_8));
                    if (ours == null || !names.add(ours.toLowerCase(Locale.ROOT))) {
                        throw new Refused("The PC offers a file that is not part of " + mod.label + ". Nothing of it was taken.");
                    }
                    if (size < 0 || size > mod.most(ours)) throw new Refused("A file of " + mod.label + " is larger than one can be.");
                    bytes += size;
                    if (bytes > MOST_BYTES) throw new Refused("That is more than the mods can be. Nothing of it was taken.");
                    coming.files.add(new PcInbox.Offered(ours, size, PcInbox.hex(sum)));
                }
                mods.add(coming);
            }
            if (b.hasRemaining()) throw new IOException("more than an offer");
            return mods;
        }

        /** Whether it may come at all, and what is here already. Nothing is written before the space was looked at. */
        private long[] prepare(List<Coming> mods) throws IOException {
            ModImport.Device device = host.device();
            String busy = device.busy();
            if (busy != null) throw new Refused(busy);
            // (by storage: HD Textures may not fit on the game's, and are then received on the other one, to be moved in there)
            Map<Path, Long> needs = new LinkedHashMap<>();
            String beside = null;
            for (Coming coming : mods) {
                if (coming.mod == PcMod.HD_TEXTURES && device.game() == null) {
                    throw new Refused("Add the game first: HD Textures are checked against its files.");
                }
                Path storage = host.folders().into("");
                coming.inbox = PcInbox.of(host.folders(), coming.mod);
                if (coming.mod == PcMod.HD_TEXTURES) {
                    ModImport.Room room = new ModImport(host.folders(), device).roomForReceived(
                            coming.files.stream().mapToLong(PcInbox.Offered::size).sum(),
                            coming.files.stream().anyMatch(f -> f.name().startsWith(HdFonts.NAME + "/")),
                            on -> PcInbox.on(on, coming.mod).here());
                    storage = room.storage();
                    coming.inbox = PcInbox.on(storage, coming.mod);
                    beside = room.beside();
                }
                long needed = 0;
                coming.have = coming.inbox.reconcile(coming.files);
                for (int i = 0; i < coming.files.size(); i++) {
                    long size = coming.files.get(i).size();
                    total += size;
                    done += coming.have[i];
                    needed += size - coming.have[i];
                    // (the models are copied into their place, and so lie there a second time for a while; HD Textures are moved)
                    if (coming.mod != PcMod.HD_TEXTURES) needed += size;
                }
                needs.merge(storage, needed, Long::sum);
            }
            for (Map.Entry<Path, Long> storage : needs.entrySet()) {
                long needed = storage.getValue() + ModImport.MARGIN_BYTES, free = device.freeBytes(storage.getKey().resolve(PcInbox.NAME));
                if (free >= 0 && free < needed) {
                    throw new Refused("Not enough room on the handheld: " + ModImport.size(needed) + " needed, " + StorageChoice.size(free) + " free."
                            + (beside == null ? "" : " HD Textures have to lie beside " + beside + ": remove " + beside
                                    + " on the handheld first, send them, then add " + beside + " again."));
                }
            }
            int files = 0;
            for (Coming coming : mods) files += coming.files.size();
            long[] plan = new long[files];
            int at = 0;
            for (Coming coming : mods) for (long have : coming.have) plan[at++] = have;
            return plan;
        }

        private void send(List<Coming> mods, long[] plan) throws IOException {
            ByteBuffer b = ByteBuffer.allocate(plan.length * 8);
            for (long have : plan) b.putLong(have);
            out.write(PcWire.PLAN, b.array());
            while (true) {
                stopIfAsked();
                PcWire.Frame frame = in.read(PcWire.MOST_SMALL);
                ByteBuffer said = ByteBuffer.wrap(frame.payload());
                if (frame.type() == PcWire.BYE) break;
                if (frame.type() == PcWire.FILE) {
                    file(mods, said.get() & 0xff, said.getInt(), said.getLong());
                } else if (frame.type() == PcWire.MODDONE) {
                    add(mods, said.get() & 0xff);
                } else {
                    throw new IOException("a frame of type " + frame.type());
                }
            }
            for (Coming coming : mods) {
                if (!coming.added) {
                    wrongly = true;
                    this.said.add(coming.mod.label + " was not added.");
                }
            }
        }

        private Coming coming(List<Coming> mods, int id) throws IOException {
            for (Coming coming : mods) if (coming.mod.id == id) return coming;
            throw new IOException("a mod that wasn't offered");
        }

        private void file(List<Coming> mods, int id, int index, long at) throws IOException {
            Coming coming = coming(mods, id);
            if (coming.added || index < 0 || index >= coming.files.size() || at != coming.have[index] || at == coming.files.get(index).size()) {
                throw new IOException("a file that wasn't asked for");
            }
            PcInbox.Offered file = coming.files.get(index);
            mod = coming.mod.label;
            try (PcInbox.Arriving arriving = coming.inbox.arriving(file, at)) {
                host.receiving(mod, done, total);
                while (arriving.left() > 0) {
                    stopIfAsked();
                    PcWire.Frame frame = in.read((int) Math.min(PcWire.MOST_DATA, arriving.left()));
                    if (frame.type() != PcWire.DATA || frame.payload().length == 0) throw new IOException("no data");
                    try {
                        arriving.write(frame.payload());
                    } catch (IOException e) {
                        throw new Refused("The handheld can't write it. Is its storage full? What arrived is kept.");
                    }
                    done += frame.payload().length;
                    host.receiving(mod, done, total);
                }
                boolean right = arriving.finish();
                if (right) {
                    coming.have[index] = file.size();
                } else {
                    coming.have[index] = 0;
                    done -= file.size();
                }
                out.write(PcWire.FILEOK, new byte[] {(byte) (right ? 1 : 0)});
            }
        }

        /** The Mod is all there: it is added as a folder that the Player picked would be. */
        private void add(List<Coming> mods, int id) throws IOException {
            Coming coming = coming(mods, id);
            for (int i = 0; i < coming.files.size(); i++) {
                if (coming.added || coming.have[i] != coming.files.get(i).size()) throw new IOException("not all of it is here");
            }
            mod = coming.mod.label;
            stopIfAsked();
            ModImport imports = new ModImport(host.folders(), host.device());
            String words;
            boolean right = false;
            try (ModSource source = ModSource.folder(coming.inbox.files())) {
                ModImport.Found found = imports.look(source);
                if (!found.folder().equals(coming.mod.folder)) throw new ModRefused("What arrived isn't " + coming.mod.label + ".");
                found = imports.add(source, found, (copied, of) -> {});
                String more = host.added(found);
                words = found.mod() + " is added and on." + (more.isEmpty() ? "" : " " + more);
                right = true;
                coming.added = true;
            } catch (ModRefused e) {
                words = coming.mod.label + " wasn't added. " + e.getMessage();
                wrongly = true;
            } catch (ModImport.Stopped e) {
                throw e;
            } catch (IOException e) {
                words = coming.mod.label + " wasn't added: its files can't be read or written. Is the handheld's storage full?";
                wrongly = true;
            }
            if (right) {
                coming.inbox.clear();
                // (what an earlier try left on another storage)
                for (Path other : host.folders().all()) PcInbox.on(other, coming.mod).clear();
            }
            said.add(words);
            byte[] text = words.getBytes(StandardCharsets.UTF_8);
            out.write(PcWire.RESULT, ByteBuffer.allocate(1 + text.length).put((byte) (right ? 1 : 0)).put(text).array());
        }

        private void stopIfAsked() throws IOException {
            ModImport.Device device = host.device();
            if (cancelled || device.stopped()) throw new ModImport.Stopped();
            while (device.batteryLow()) {
                device.pause();
                if (cancelled || device.stopped()) throw new ModImport.Stopped();
            }
        }
    }
}
