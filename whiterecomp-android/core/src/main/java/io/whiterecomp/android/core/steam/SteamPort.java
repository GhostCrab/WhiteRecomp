// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import java.util.function.Consumer;

/**
 * The core's way to Steam. The App's adapter is over JavaSteam (JavaSteamPort); the tests script one. Every call but
 * {@link Connection#close} waits for Steam's answer, so none belongs on a thread that draws.
 */
public interface SteamPort {
    /** A connection that nobody is signed in on yet. */
    Connection connect() throws SteamException;

    interface Connection extends AutoCloseable {
        /**
         * Waits until the Player has scanned a code with the Steam app and approved there.
         *
         * @param codes given what the QR code says, and again each time Steam renews it
         * @throws SteamException of the kind EXPIRED when nobody did in time
         */
        SteamToken signInByQr(Consumer<String> codes) throws SteamException;

        /** Neither the adapter nor the core keeps the password or logs it. */
        SteamToken signInByPassword(String account, String password, Guard guard) throws SteamException;

        /** Signs in on this connection. Other Steam sessions of the account stay signed in. */
        void logOn(SteamToken token) throws SteamException;

        /** Whether the account signed in here may download that depot of that game. */
        Ownership ownership(int app, int depot) throws SteamException;

        /** From any thread, at any time: a call that is waiting ends with a SteamException. */
        @Override
        void close();
    }

    enum Ownership { OWNED, OTHER_EDITION, NOT_OWNED }

    /** What Steam Guard asks of the Player during a sign-in with a password. */
    interface Guard {
        /**
         * The Steam app asks the Player to approve, and Steam is waited for meanwhile.
         *
         * @param code takes a code of the Steam app in place of that; null when Steam wouldn't take one
         */
        void approveInApp(CodeTaker code);

        /**
         * Waits for a code that the Player types.
         *
         * @param email where Steam sent it; empty for one the Steam app shows
         * @param again the last one was wrong
         */
        String code(String email, boolean again) throws SteamException;
    }

    interface CodeTaker {
        /** @throws SteamException of the kind WRONG_CODE when it is, and another may be tried */
        void take(String code) throws SteamException;
    }
}
