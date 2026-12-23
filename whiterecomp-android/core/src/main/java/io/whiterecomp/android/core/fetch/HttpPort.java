// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.IOException;
import java.io.InputStream;

/** Downloads over HTTPS, as Download.java needs them. UrlHttp.java is the real one. */
public interface HttpPort {
    /**
     * The body of a GET of {@code url} from byte {@code from} on, following redirects.
     *
     * @throws FetchException REFUSED when the server won't give the file, and asking again wouldn't change that
     * @throws IOException when it can't be reached, or has a passing problem
     */
    Response get(String url, long from) throws IOException;

    /**
     * @param start the byte of the file that {@code body} begins with: the one asked for, or 0 from a server that can't resume
     * @param body closing it ends the connection
     */
    record Response(long start, InputStream body) {}
}
