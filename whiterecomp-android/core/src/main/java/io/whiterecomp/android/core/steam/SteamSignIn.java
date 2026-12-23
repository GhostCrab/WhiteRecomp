// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import io.whiterecomp.android.core.steam.SteamException.Kind;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Signing in to Steam, by QR code or by password with Steam Guard, one attempt at a time. An attempt runs on a thread of its
 * own; the page draws {@link #status} and passes on what the Player does. Only an account that may download the game is
 * kept (SteamAccount). A QR code that runs out is followed by another, a limited number of times, so that a page left open
 * doesn't go on asking Steam for ever.
 */
public final class SteamSignIn {
    public enum Stage {
        /** Nothing is under way: signed in, or not. */
        IDLE,
        CONNECTING,
        /** The code is to be scanned. */
        QR,
        /** The Player is to approve in the Steam app. */
        APPROVE,
        /** The Player is to type a code. */
        CODE,
        /** Steam has let the Player in, and is asked whether the account has the game. */
        CHECKING
    }

    /**
     * @param qr what the QR code says; empty but at that stage
     * @param email where Steam sent the code to type; empty for one that the Steam app shows
     * @param codeTaken a code can be typed now
     * @param problem why the last attempt ended, or why the last code wasn't taken; empty when nothing is wrong
     */
    public record Status(Stage stage, String qr, String email, boolean codeTaken, String problem) {
        static Status at(Stage stage) {
            return new Status(stage, "", "", false, "");
        }

        static Status ended(String problem) {
            return new Status(Stage.IDLE, "", "", false, problem);
        }
    }

    /** How often a QR sign-in begins again by itself. Steam lets one run out after a few minutes. */
    static final int QR_ROUNDS = 6;

    private final SteamPort port;
    private final SteamAccount account;
    private final Executor threads;
    private final Consumer<Exception> log;
    private Attempt current;
    private Status status = Status.at(Stage.IDLE);

    /** @param log told of each failure; its text has no password, code or token in it */
    public SteamSignIn(SteamPort port, SteamAccount account, Executor threads, Consumer<Exception> log) {
        this.port = port;
        this.account = account;
        this.threads = threads;
        this.log = log;
    }

    public synchronized Status status() {
        return status;
    }

    public void byQr() {
        begin(Attempt::qr);
    }

    public void byPassword(String name, String password) {
        begin(attempt -> attempt.password(name, password));
    }

    /** What the Player typed as Steam Guard's code. */
    public void code(String code) {
        Attempt attempt;
        synchronized (this) {
            attempt = current;
            if (attempt == null || !status.codeTaken()) return;
            status = new Status(status.stage(), "", status.email(), false, "");
        }
        attempt.typed(code.trim());
    }

    /** Ends the attempt under way; nothing is kept of it. */
    public synchronized void cancel() {
        if (current == null) return;
        Attempt ended = current;
        current = null;
        status = Status.at(Stage.IDLE);
        ended.close();
    }

    private interface Way {
        SteamToken go(Attempt attempt) throws SteamException;
    }

    private synchronized void begin(Way way) {
        cancel();
        Attempt attempt = new Attempt();
        current = attempt;
        status = Status.at(Stage.CONNECTING);
        threads.execute(() -> attempt.run(way));
    }

    private final class Attempt implements SteamPort.Guard {
        private SteamPort.Connection connection;
        private boolean closed;
        private CompletableFuture<String> code;
        private SteamPort.CodeTaker taker;

        void run(Way way) {
            String problem;
            try {
                SteamToken token = way.go(this);
                show(Status.at(Stage.CHECKING));
                connection.logOn(token, SteamAccount.newSession());
                SteamPort.Ownership ownership = connection.ownership(SteamAccount.APP, SteamAccount.DEPOT);
                problem = problem(ownership, token.account());
                if (problem.isEmpty()) keep(token);
            } catch (SteamException e) {
                log.accept(e);
                problem = e.text();
            } catch (IOException e) {
                log.accept(e);
                problem = "The sign-in can't be kept on this device: its storage may be full.";
            } catch (RuntimeException e) { // (a defect in what lies under the port: the page must not wait for good)
                log.accept(e);
                problem = Kind.OTHER.text;
            }
            show(Status.ended(problem));
            close();
        }

        private void keep(SteamToken token) throws IOException {
            synchronized (SteamSignIn.this) {
                if (current == this) account.keep(token); // (cancelled at the last moment: nothing is kept)
            }
        }

        private void show(Status now) {
            synchronized (SteamSignIn.this) {
                if (current != this) return;
                status = now;
                if (now.stage() == Stage.IDLE) current = null;
            }
        }

        private SteamPort.Connection connect() throws SteamException {
            SteamPort.Connection fresh = port.connect();
            SteamPort.Connection old;
            synchronized (this) {
                old = connection;
                connection = fresh;
                if (closed) old = fresh;
            }
            if (old != null) old.close();
            if (old == fresh) throw new SteamException(Kind.OTHER, "cancelled");
            return fresh;
        }

        synchronized void close() {
            closed = true;
            if (connection != null) connection.close();
            if (code != null) code.cancel(false);
        }

        SteamToken qr() throws SteamException {
            for (int round = 1; ; round++) {
                boolean[] shown = {false};
                try {
                    return connect().signInByQr(text -> {
                        shown[0] = true;
                        show(new Status(Stage.QR, text, "", false, ""));
                    });
                } catch (SteamException e) {
                    // (a connection lost while the code was up is made anew too, as after a while with the App out of sight)
                    boolean again = e.kind() == Kind.EXPIRED || e.kind() == Kind.NO_CONNECTION && shown[0];
                    synchronized (this) {
                        if (!again || closed || round == QR_ROUNDS) throw e;
                    }
                    show(Status.at(Stage.CONNECTING));
                }
            }
        }

        SteamToken password(String name, String password) throws SteamException {
            return connect().signInByPassword(name.trim(), password, this);
        }

        // ---- Steam Guard

        @Override
        public void approveInApp(SteamPort.CodeTaker instead) {
            synchronized (this) {
                taker = instead;
            }
            show(new Status(Stage.APPROVE, "", "", instead != null, ""));
        }

        @Override
        public String code(String email, boolean again) throws SteamException {
            CompletableFuture<String> typed = new CompletableFuture<>();
            synchronized (this) {
                taker = null;
                code = typed;
                if (closed) throw new SteamException(Kind.OTHER, "cancelled");
            }
            show(new Status(Stage.CODE, "", email, true, again ? Kind.WRONG_CODE.text : ""));
            try {
                return typed.get();
            } catch (InterruptedException | ExecutionException | CancellationException e) {
                throw new SteamException(Kind.OTHER, "cancelled");
            }
        }

        void typed(String text) {
            SteamPort.CodeTaker instead;
            CompletableFuture<String> waiting;
            synchronized (this) {
                instead = taker;
                waiting = code;
            }
            if (instead == null) {
                if (waiting != null) waiting.complete(text);
                return;
            }
            threads.execute(() -> {
                try {
                    instead.take(text); // (Steam then answers the wait for the approval, too)
                } catch (SteamException e) {
                    log.accept(e);
                    synchronized (SteamSignIn.this) {
                        if (status.stage() == Stage.APPROVE) show(new Status(Stage.APPROVE, "", "", true, e.text()));
                    }
                }
            });
        }
    }

    private static String problem(SteamPort.Ownership ownership, String name) {
        switch (ownership) {
            case OWNED: return "";
            case OTHER_EDITION: return "The Steam account " + name + " has another regional edition of FINAL FANTASY XIII. WhiteRecomp needs the one sold in North America and Europe: the others aren't supported.";
            default: return "The Steam account " + name + " doesn't own FINAL FANTASY XIII. Sign in with the account that bought it.";
        }
    }
}
