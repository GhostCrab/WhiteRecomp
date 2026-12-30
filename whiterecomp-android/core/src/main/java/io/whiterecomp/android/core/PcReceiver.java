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
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * "Receive from a PC": the App waits and the PC calls (PcWire.java says what they say). It listens from its {@link #open} until the
 * page is left and no transfer runs, and stops for good after a few wrong codes. A few callers may be in the handshake side by side, so
 * that silent strangers don't keep the Player's PC out; one that has proved the code is served at a time, and the next waits its turn.
 * Without the code nothing is taken and nothing told. What has arrived is kept (PcInbox.java), and a Mod that is whole is added by the same ModImport as a folder
 * that the Player picked. The smaller cutscenes come over the same connection, and each is taken as soon as it is whole (PcCutscenes.java).
 *
 * <p>A PC that makes the cutscenes itself sends them over hours. When its connection breaks off with the page out of sight (the screen is
 * off), the transfer isn't over: it is held for {@link #returnMs}, listening with the same code, and goes on when a PC that knows the code
 * comes back.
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

        /** The game's folder and what is asked about it, for the smaller cutscenes. */
        PcCutscenes.Device cutscenes();

        /** The same as {@link #begin} for the smaller cutscenes, beside which a game can be started at once: the transfer stands then. */
        String beginCutscenes();

        /** How much of all that is to come is here, and which Mod is coming; for the smaller cutscenes, how much of what was offered. */
        void receiving(String mod, long done, long total);

        /** A Mod was added: it is switched on and the game's file written. What more there is to say of it; empty for nothing. */
        String added(ModImport.Found found) throws IOException;

        /** The transfer is over, after a {@link #begin} or {@link #beginCutscenes} that said null. */
        void ended(String said, boolean wrong);
    }

    /** The limits of a connection, in milliseconds; the tests take less. */
    static int handshakeMs = 15_000, silentMs = 30_000;
    /** How long it may take until a game that was started is seen between two pieces. */
    static int playsMs = 500;
    /** How often a transfer tells the PC that the App is there; the tests take other times. */
    static int beatMs = 5_000;
    /** What a cancelled transfer has to say its last words in: a PC that reads nothing any more must not hold it. */
    static int lastWordsMs = 3_000;
    /** How long a transfer of cutscenes that broke off out of sight is held for the PC to come back; the tests take less. */
    static int returnMs = 15 * 60_000;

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
    private Held held; // (a transfer that broke off and may go on; null: none. Guarded by this)
    private int begun; // (how many times a PC began; guarded by this)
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
        if (!transferring) shut();
    }

    /** The page is back while a transfer still runs. */
    public synchronized void pageBack() {
        pageOpen = true;
    }

    /** Whether the transfer that runs has lost its PC, and waits for it to come back. */
    public synchronized boolean waitsForReturn() {
        return held != null;
    }

    /** A transfer without its connection. The Host hears of its end once, however often it broke off. */
    private final class Held extends TimerTask {
        private final String said;
        private final int came; // (cutscenes so far, over all of its connections)

        Held(String said, int came) {
            this.said = said;
            this.came = came;
        }

        @Override
        public void run() {
            giveUp(said, false);
        }

        /**
         * No PC takes it up any more. Nothing when one just did.
         *
         * @param forGood nor does one begin another with this code: the PC, which can't be told, goes on calling
         */
        void giveUp(String why, boolean forGood) {
            int before;
            synchronized (PcReceiver.this) {
                if (held != this) return;
                held = null;
                cancel();
                before = begun;
                if (forGood || !pageOpen) shut();
            }
            host.ended(why, true);
            synchronized (PcReceiver.this) {
                if (begun != before) return; // (with the page open a PC may have begun anew by now: that one runs)
                transferring = false;
                if (!pageOpen) shut();
            }
        }
    }

    private synchronized Held held() {
        return held;
    }

    /** The Player cancelled the transfer. What has arrived stays. */
    public void cancel() {
        cancelled = true;
        Held waiting = held();
        if (waiting != null) waiting.giveUp("Cancelled on the handheld. What arrived is kept: send again, and it goes on from there.", true);
        Socket connection = open;
        if (connection != null && !connection.isInputShutdown()) { // (asked more than once, it still has its last words)
            try {
                connection.shutdownInput(); // (a read that waits comes back)
                // (a write that waits doesn't: only the end of the connection ends that one)
                deadline.schedule(ending(connection), lastWordsMs);
            } catch (IOException | IllegalStateException e) { // (it is closed already; or the listening has ended, and its deadlines with it)
                end(connection);
            }
        }
    }

    @Override
    public void close() {
        Held waiting = held();
        if (waiting != null) waiting.giveUp(waiting.said, true);
        shut();
    }

    private synchronized void shut() {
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

    private static TimerTask ending(Closeable connection) {
        return new TimerTask() {
            @Override
            public void run() {
                end(connection);
            }
        };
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
        TimerTask cut = ending(connection);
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
        if (version != PcWire.VERSION || kind != PcWire.MODS && kind != PcWire.CUTSCENES) {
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
            Held waiting = verdict == 2 ? held() : null;
            if (waiting != null) waiting.giveUp("The connection to the PC broke off, and then a wrong code was typed five times, so WhiteRecomp stopped listening. What arrived is kept.", true);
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
                PcWire.In from = new PcWire.In(in, PcWire.hmac(key, PcWire.ascii("wr keys c"), hello, answer));
                PcWire.Out to = new PcWire.Out(out, PcWire.hmac(key, PcWire.ascii("wr keys s"), hello, answer));
                (kind == PcWire.MODS ? new ModSession(connection, in, from, to) : new CutsceneSession(connection, in, from, to)).run();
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
    static final class Refused extends IOException {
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

    /** What a PC that has proved itself asks for, from its first frame to its goodbye. */
    private abstract class Session {
        private final Socket connection;
        private final InputStream raw;
        final PcWire.In in;
        final PcWire.Out out;
        final List<String> said = new ArrayList<>(); // (what the Player is told at its end)
        boolean wrongly;
        volatile String waits = ""; // (what it stands for)
        private Timer beating; // (null: no transfer runs)
        private boolean begun;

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
                        out.write(PcWire.WORKING, waits.getBytes(StandardCharsets.UTF_8));
                    } catch (IOException e) {
                        this.cancel(); // (this task alone, and not the transfer: the connection is gone, and its session finds that out by itself)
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

        /** All of it. Whatever it throws is told to both sides. */
        abstract void work() throws IOException;

        /** What there is to say of what came, whatever ended it. */
        void ending() {}

        /** Whether a transfer of this kind may be held when its connection broke off, and taken up again. */
        boolean canBeHeld() {
            return false;
        }

        /** What came over this one and those that it goes on from. */
        int came() {
            return 0;
        }

        /** It goes on from connections over which so many came. */
        void goesOnFrom(int came) {}

        /** From here on a transfer runs, unless the App says why not; or the one that broke off goes on, of which the App knows. */
        final void begin(Supplier<String> asked) throws IOException {
            Held goesOn;
            // (the page can't end the listening under it from here on; and the App is asked outside the lock, since it asks the
            // screen's thread, which may be waiting for the lock)
            synchronized (PcReceiver.this) {
                if (closed) throw new Refused("The handheld stopped listening.");
                goesOn = held;
                if (goesOn != null && !canBeHeld()) throw new Refused("The handheld waits for cutscenes from a PC. Cancel that there first.");
                if (goesOn != null) goesOn.cancel();
                held = null;
                transferring = true;
                PcReceiver.this.begun++;
            }
            String why = goesOn != null ? null : asked.get();
            if (why != null) throw new Refused(why);
            if (goesOn != null) goesOnFrom(goesOn.came);
            begun = true;
            beat();
        }

        final void run() throws IOException {
            String ending = null;
            boolean broke = false;
            try {
                work();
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
                    broke = true;
                }
            } catch (RuntimeException e) {
                ending = "What the PC sent can't be read. Update the program on the PC.";
                throw e;
            } finally {
                if (beating != null) beating.cancel();
                if (begun) {
                    ending();
                    if (ending != null) said.add(ending);
                    if (!broke || !hold(String.join(" ", said))) host.ended(String.join(" ", said), ending != null || wrongly);
                }
                synchronized (PcReceiver.this) {
                    if (held == null) { // (else that transfer goes on, whether this was its connection or a stranger's to it)
                        transferring = false;
                        if (!pageOpen) shut();
                    }
                }
            }
        }

        /** With the page open the Player sees that it broke off, and the code; so it is held only out of sight. */
        private boolean hold(String said) {
            synchronized (PcReceiver.this) {
                if (!canBeHeld() || pageOpen || closed || cancelled) return false;
                held = new Held(said, came());
                deadline.schedule(held, returnMs);
                return true;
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

        /** Whether something is in the way of going on, in words that go on "The handheld waits: "; empty when nothing is. */
        String inTheWay() {
            return host.device().batteryLow() ? "its battery is low, and no charger is plugged in" : "";
        }

        final void stopIfAsked() throws IOException {
            ModImport.Device device = host.device();
            while (true) {
                if (cancelled || device.stopped()) throw new ModImport.Stopped();
                waits = inTheWay();
                if (waits.isEmpty()) return;
                device.pause();
            }
        }

        /** The pieces of a file that is coming, to its end. */
        final void pieces(PcInbox.Arriving arriving, IntConsumer came) throws IOException {
            while (arriving.left() > 0) {
                stopIfAsked();
                PcWire.Frame frame = in.read((int) Math.min(PcWire.MOST_DATA, arriving.left()));
                if (frame.type() == PcWire.BYE) throw new Refused("Stopped on the PC. What arrived is kept: send again, and it goes on from there.");
                if (frame.type() != PcWire.DATA || frame.payload().length == 0) throw new IOException("no data");
                stopIfAsked(); // (it may have waited long for that one: nothing is written under a game that was started meanwhile)
                try {
                    arriving.write(frame.payload());
                } catch (IOException e) {
                    throw new Refused("The handheld can't write it. Is its storage full? What arrived is kept.");
                }
                came.accept(frame.payload().length);
            }
        }
    }

    /** Mods: offered all at once, each added once all of it is here. */
    private final class ModSession extends Session {
        private long done, total;
        private String mod = "";

        ModSession(Socket connection, InputStream raw, PcWire.In in, PcWire.Out out) {
            super(connection, raw, in, out);
        }

        @Override
        void work() throws IOException {
            List<Coming> mods = offered(in.read(PcWire.MOST_OFFER));
            long[] plan = prepare(mods);
            List<String> names = new ArrayList<>();
            for (Coming coming : mods) names.add(coming.mod.label);
            begin(() -> host.begin(names));
            send(mods, plan);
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
                pieces(arriving, bytes -> {
                    done += bytes;
                    host.receiving(mod, done, total);
                });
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
    }

    /** The smaller cutscenes: the App says what it needs, and takes each as soon as it is whole. While a game runs, all of it stands. */
    private final class CutsceneSession extends Session {
        static final String NAME = "cutscenes";
        private final PcCutscenes.Device device = host.cutscenes();
        private PcCutscenes cutscenes;
        private int before; // (that came before a break)
        private long asked = -1;
        private boolean plays;

        CutsceneSession(Socket connection, InputStream raw, PcWire.In in, PcWire.Out out) {
            super(connection, raw, in, out);
        }

        @Override
        String inTheWay() {
            // (asked between every two pieces, and Android's answer costs more than that)
            long now = System.nanoTime() / 1_000_000;
            if (asked < 0 || now - asked >= playsMs || plays) {
                asked = now;
                plays = device.gameRuns();
            }
            return plays ? "the game is running. It goes on by itself after it" : super.inTheWay();
        }

        @Override
        boolean canBeHeld() {
            return true;
        }

        @Override
        int came() {
            return before + cutscenes.taken();
        }

        @Override
        void goesOnFrom(int came) {
            before = came;
        }

        /** With how many are here: what a PC makes meanwhile comes one by one, so that their bytes say little about the whole. */
        private void tellHow() {
            host.receiving(NAME + ", " + cutscenes.here(), cutscenes.done(), cutscenes.total());
        }

        @Override
        void work() throws IOException {
            cutscenes = new PcCutscenes(device, this::stopIfAsked);
            begin(host::beginCutscenes);
            cutscenes = new PcCutscenes(device, this::stopIfAsked); // (a move of the game may have ended before the turn was this one's: its folder now)
            cutscenes.settle();
            tellHow();
            out.write(PcWire.NEEDS, cutscenes.needs().getBytes(StandardCharsets.UTF_8));
            while (true) {
                stopIfAsked();
                PcWire.Frame frame = in.read(PcWire.MOST_CUTSCENES);
                stopIfAsked();
                ByteBuffer said = ByteBuffer.wrap(frame.payload());
                if (frame.type() == PcWire.BYE) break;
                if (frame.type() == PcWire.OFFER) {
                    cutscenes.offer(said);
                    tellHow();
                } else if (frame.type() == PcWire.FILE) {
                    int index = said.getInt();
                    byte[] sum = new byte[PcWire.PROOF];
                    said.get(sum);
                    one(cutscenes.begin(index, sum));
                } else if (frame.type() == PcWire.WORKING) {
                    cutscenes.waits(); // (the PC makes the next one)
                    tellHow();
                } else {
                    throw new IOException("a frame of type " + frame.type());
                }
            }
            cutscenes.over();
        }

        private void one(PcCutscenes.One one) throws IOException {
            out.write(PcWire.HERE, ByteBuffer.allocate(8).putLong(one.have).array());
            if (!one.whole()) {
                try (PcInbox.Arriving arriving = one.arriving()) {
                    pieces(arriving, bytes -> {
                        cutscenes.came(bytes);
                        tellHow();
                    });
                    if (!arriving.finish()) {
                        one.again();
                        out.write(PcWire.FILEOK, new byte[] {0});
                        return;
                    }
                }
            }
            String why = one.take();
            tellHow();
            byte[] words = why == null ? new byte[0] : why.getBytes(StandardCharsets.UTF_8);
            out.write(PcWire.FILEOK, ByteBuffer.allocate(1 + words.length).put((byte) (why == null ? 1 : 2)).put(words).array());
        }

        @Override
        void ending() {
            said.add(cutscenes.said(before));
            wrongly = cutscenes.wrong();
        }
    }
}
