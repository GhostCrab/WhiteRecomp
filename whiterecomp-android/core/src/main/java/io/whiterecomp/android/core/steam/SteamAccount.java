// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import java.io.IOException;
import java.security.SecureRandom;

/**
 * The Steam account the App is signed in to. All it keeps is a sign-in token and the account's name, in a small text file in
 * the App's private folder: {@code account=} and {@code token=} lines, or no token once Steam has ended the sign-in.
 */
public final class SteamAccount {
    /** The file. */
    public interface Store {
        /** Empty when there is none. */
        String read();

        /** All of it anew; an empty text deletes it. */
        void write(String text) throws IOException;
    }

    /** FINAL FANTASY XIII on Steam, and the depot with its North America / Europe edition, the one Upstream's code is from. */
    public static final int APP = 292120;
    public static final int DEPOT = 292122;

    private static final SecureRandom SESSIONS = new SecureRandom();

    private final Store store;

    public SteamAccount(Store store) {
        this.store = store;
    }

    public synchronized boolean signedIn() {
        return !field("token").isEmpty();
    }

    /** The account's name; empty when none is known. */
    public synchronized String name() {
        return field("account");
    }

    /** The sign-in token, for taking it out of what is shared (LogReport.java); empty when signed out. */
    public synchronized String token() {
        return field("token");
    }

    /** Steam ended the last sign-in, and nobody has signed in or out since. */
    public synchronized boolean endedBySteam() {
        return !signedIn() && !name().isEmpty();
    }

    synchronized void keep(SteamToken token) throws IOException {
        store.write("account=" + token.account() + "\ntoken=" + token.secret() + "\n");
    }

    public synchronized void signOut() throws IOException {
        store.write("");
    }

    /**
     * A connection signed in to this account, which the caller closes. When Steam no longer takes the token it is forgotten, so
     * that setup asks for a new sign-in. Any other failure leaves the App signed in.
     */
    public SteamPort.Connection open(SteamPort port) throws IOException {
        SteamToken token;
        synchronized (this) {
            if (!signedIn()) throw new SteamException(SteamException.Kind.SIGNED_OUT, "no token");
            token = new SteamToken(name(), field("token"));
        }
        SteamPort.Connection connection = port.connect();
        try {
            connection.logOn(token, newSession());
            return connection;
        } catch (SteamException e) {
            connection.close();
            if (e.kind() == SteamException.Kind.SIGNED_OUT) forget(token);
            throw e;
        }
    }

    /**
     * A number for one connection alone. A download and a sync of the saves run side by side, and so may another handheld of the
     * Player's behind the same router: with one number for all, each would end the other.
     */
    static int newSession() {
        return 1 + SESSIONS.nextInt(Integer.MAX_VALUE); // (0 is none to Steam)
    }

    private synchronized void forget(SteamToken token) throws IOException {
        if (field("token").equals(token.secret())) store.write("account=" + token.account() + "\n"); // (not a newer sign-in's)
    }

    private String field(String key) {
        for (String line : store.read().split("\n")) {
            if (line.startsWith(key + "=")) return line.substring(key.length() + 1);
        }
        return "";
    }
}
