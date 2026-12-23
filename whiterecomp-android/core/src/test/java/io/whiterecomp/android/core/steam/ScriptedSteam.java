// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import io.whiterecomp.android.core.steam.SteamException.Kind;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** A Steam that answers as a test scripts it: one step for each QR sign-in, and one way for a password. */
final class ScriptedSteam implements SteamPort {
    interface Qr {
        SteamToken answer(Consumer<String> codes, Session session) throws SteamException;
    }

    interface Password {
        SteamToken answer(Guard guard, Session session) throws SteamException;
    }

    static final SteamToken TOKEN = new SteamToken("cid", "secret-token");

    final Deque<Qr> qr = new ArrayDeque<>();
    Password password;
    Kind connectFails;
    Kind logOnFails;
    Ownership ownership = Ownership.OWNED;
    int opened;
    int closed;
    SteamToken loggedOn;
    String asked = "";

    @Override
    public synchronized Connection connect() throws SteamException {
        if (connectFails != null) throw new SteamException(connectFails, "scripted");
        opened++;
        return new Session();
    }

    synchronized int stillOpen() {
        return opened - closed;
    }

    final class Session implements Connection {
        private final CompletableFuture<Object> gone = new CompletableFuture<>();

        /** As long as nobody approves: until the connection is closed. */
        SteamToken waitForGood() throws SteamException {
            gone.join();
            throw new SteamException(Kind.NO_CONNECTION, "closed");
        }

        @Override
        public SteamToken signInByQr(Consumer<String> codes) throws SteamException {
            return qr.remove().answer(codes, this);
        }

        @Override
        public SteamToken signInByPassword(String account, String typed, Guard guard) throws SteamException {
            if (!account.equals("cid") || !typed.equals(" pass word ")) throw new SteamException(Kind.WRONG_PASSWORD, "scripted");
            return password.answer(guard, this);
        }

        @Override
        public void logOn(SteamToken token) throws SteamException {
            if (logOnFails != null) throw new SteamException(logOnFails, "scripted");
            loggedOn = token;
        }

        @Override
        public Ownership ownership(int app, int depot) {
            asked = app + "/" + depot;
            return ownership;
        }

        @Override
        public void close() {
            synchronized (ScriptedSteam.this) {
                if (gone.complete(true)) closed++;
            }
        }
    }
}
