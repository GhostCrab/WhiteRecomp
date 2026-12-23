// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import java.util.List;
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

        /**
         * Signs in on this connection. Other Steam sessions of the account stay signed in.
         *
         * @param session the number Steam tells it from those by: of two with the same number it ends the older one
         */
        void logOn(SteamToken token, int session) throws SteamException;

        /** Whether the account signed in here may download that depot of that game. */
        Ownership ownership(int app, int depot) throws SteamException;

        /**
         * The newest public version of a depot, to download from. It goes on working when this connection is lost.
         *
         * @throws SteamException of the kind NO_GAME when the account signed in here doesn't have it
         */
        Depot depot(int app, int depot) throws SteamException;

        /**
         * The files that the account signed in here has of that game on Steam Cloud. Only CloudSync asks for them.
         *
         * @param device tells this device from the account's others, the same number each time
         */
        Cloud cloud(int app, long device);

        /** From any thread, at any time: a call that is waiting ends with a SteamException. */
        @Override
        void close();
    }

    interface Depot extends AutoCloseable {
        /** Every file; no folders. */
        List<DepotFile> files();

        /**
         * One try to get a part of a file, from the next of Steam's servers: so several tries ask several. Called by many threads
         * at a time.
         */
        byte[] chunk(DepotFile.Chunk chunk) throws SteamException;

        @Override
        void close();
    }

    /** These are the Player's own saves: nothing is written there but by {@link #upload}, and nothing is ever deleted. */
    interface Cloud {
        List<CloudFile> files() throws SteamException;

        /** What the file has in it now; whoever calls compares it with {@link CloudFile#sha1}. */
        byte[] download(CloudFile file) throws SteamException;

        /**
         * Puts a file there, in place of the one of that name. Cut short anywhere, Steam still has the old one.
         *
         * @param changedAt when the file was last written on this device, in milliseconds since 1970
         */
        void upload(String name, byte[] bytes, long changedAt) throws SteamException;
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
