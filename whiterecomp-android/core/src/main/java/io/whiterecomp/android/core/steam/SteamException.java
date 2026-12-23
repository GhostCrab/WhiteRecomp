// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import java.io.IOException;

/** Steam didn't do what it was asked. */
public final class SteamException extends IOException {
    public enum Kind {
        /** Steam no longer takes the token: the Player has to sign in again. */
        SIGNED_OUT("Steam ended this sign-in. Sign in again."),
        WRONG_PASSWORD("Steam didn't accept that account name or password."),
        WRONG_CODE("That code wasn't right."),
        TOO_MANY_TRIES("Too many tries. Steam asks you to wait a while before the next one."),
        /** Nobody approved a sign-in in time. */
        EXPIRED("The sign-in wasn't approved in time. Try again."),
        NO_CONNECTION("Steam can't be reached. Check the internet connection and try again."),
        NO_GAME("This Steam account doesn't have the North America / Europe edition of FINAL FANTASY XIII."),
        OTHER("Steam answered with an error. Try again.");

        /** What the Player is told. */
        final String text;

        Kind(String text) {
            this.text = text;
        }
    }

    private final Kind kind;

    /** @param detail for the log, such as the name of Steam's result: never a password, a code or a token */
    public SteamException(Kind kind, String detail) {
        super(kind + ": " + detail);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    /** What the Player is told. */
    public String text() {
        return kind.text;
    }
}
