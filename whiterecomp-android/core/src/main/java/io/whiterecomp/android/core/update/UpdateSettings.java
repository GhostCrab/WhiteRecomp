// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.update;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * What the Player set on Settings' Updates tab: whether beta versions are wanted too, and the GitHub token for a private
 * repository. A small text file in the App's private folder keeps both, as {@code beta=on} and {@code token=} lines. Only
 * ReleaseSource.java is given the token; it is never shown again, nor logged.
 */
public final class UpdateSettings {
    /** The file. */
    public interface Store {
        /** Empty when there is none. */
        String read();

        /** All of it anew. */
        void write(String text) throws IOException;
    }

    /** (GitHub's tokens, old and new: letters, digits and underscores. Nothing else gets into a request's header) */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_]{30,255}");

    private final Store store;

    public UpdateSettings(Store store) {
        this.store = store;
    }

    public synchronized boolean beta() {
        return field("beta").equals("on");
    }

    public synchronized void beta(boolean wanted) throws IOException {
        write(wanted, token());
    }

    /** Empty when there is none. */
    public synchronized String token() {
        return field("token");
    }

    /** @return false when {@code typed} can't be a token of GitHub's: nothing is changed then */
    public synchronized boolean keepToken(String typed) throws IOException {
        String token = typed.trim();
        if (!TOKEN.matcher(token).matches()) return false;
        write(beta(), token);
        return true;
    }

    public synchronized void forgetToken() throws IOException {
        write(beta(), "");
    }

    private void write(boolean beta, String token) throws IOException {
        store.write((beta ? "beta=on\n" : "") + (token.isEmpty() ? "" : "token=" + token + "\n"));
    }

    private String field(String key) {
        for (String line : store.read().split("\n")) {
            if (line.startsWith(key + "=")) return line.substring(key.length() + 1);
        }
        return "";
    }
}
