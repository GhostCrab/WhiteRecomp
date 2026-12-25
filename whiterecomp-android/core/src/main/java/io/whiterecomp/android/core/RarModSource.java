// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.rar.RarArchive;
import io.whiterecomp.android.core.rar.RarEntry;
import io.whiterecomp.android.core.rar.RarException;
import io.whiterecomp.android.core.rar.RarSink;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * A RAR archive as the recognizers see it (the core's RarArchive reads it). Its files are unpacked in one pass of the archive, in its
 * order, each checked against its checksum, so a single file isn't opened by itself. Links are no files here, and are never made.
 */
final class RarModSource implements ModSource {
    private final SeekableByteChannel channel;
    private final RarArchive archive;
    private final List<Item> items = new ArrayList<>();
    private final Map<RarEntry, Item> itemOf = new IdentityHashMap<>();

    private RarModSource(SeekableByteChannel channel, RarArchive archive) {
        this.channel = channel;
        this.archive = archive;
        for (RarEntry e : archive.entries()) {
            if (e.kind() != RarEntry.Kind.FILE) continue;
            Item item = new Item(e.name(), e.size(), e.checksum());
            items.add(item);
            itemOf.put(e, item);
        }
    }

    static RarModSource read(SeekableByteChannel channel) throws IOException {
        try {
            return new RarModSource(channel, RarArchive.open(() -> new ChannelStream(channel)));
        } catch (RarException e) {
            throw refused(e);
        }
    }

    @Override
    public List<Item> items() {
        return items;
    }

    @Override
    public boolean opens() {
        return false;
    }

    @Override
    public InputStream open(Item item) {
        throw new UnsupportedOperationException("a RAR archive's files are unpacked together: copy");
    }

    @Override
    public void copy(List<Item> wanted, Target target, BooleanSupplier cancelled) throws IOException {
        Map<Item, Boolean> want = new HashMap<>();
        for (Item item : wanted) want.put(item, true);
        try {
            archive.extract(e -> want.containsKey(itemOf.get(e)), new RarSink() {
                @Override
                public OutputStream open(RarEntry e) throws IOException {
                    return target.open(itemOf.get(e));
                }

                @Override
                public void complete(RarEntry e) throws IOException {
                    target.complete(itemOf.get(e));
                }
            }, cancelled);
        } catch (RarException e) {
            throw refused(e);
        }
    }

    private static IOException refused(RarException e) {
        switch (e.reason()) {
            case CANCELLED:
                return new ModImport.Stopped();
            case ENCRYPTED:
                return new ModRefused("That archive needs a password, and can't be read here.");
            case VOLUMES:
                return new ModRefused("That is one part of an archive in several parts, which can't be read here. Unpack it on a PC and pick the folder.");
            case UNSAFE_NAME:
                return new ModRefused("That archive is not safe: a name in it leads out of its place. It was left alone.");
            case OLD_VERSION:
            case DICTIONARY_TOO_LARGE:
            case NEWER_COMPRESSION:
            case UNSUPPORTED:
                return new ModRefused("That is a kind of RAR archive that can't be read here. Unpack it on a PC and pick the folder.");
            default:
                return new ModRefused("That archive is incomplete or damaged. Download it again.");
        }
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }

    /** The channel from its first byte, as a stream of its own: what is passed over is not read. Closing it leaves the channel open. */
    private static final class ChannelStream extends InputStream {
        private final SeekableByteChannel channel;
        private long at;

        ChannelStream(SeekableByteChannel channel) {
            this.channel = channel;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            channel.position(at);
            int n = channel.read(ByteBuffer.wrap(b, off, len));
            if (n > 0) at += n;
            return n;
        }

        @Override
        public long skip(long n) throws IOException {
            long passed = Math.max(0, Math.min(n, channel.size() - at));
            at += passed;
            return passed;
        }
    }
}
