// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.Buffer;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * What an MP4 file says of itself: read from its index (the "moov" box), whose every entry has to lie in the file. So one that was cut off, or
 * isn't an MP4, is refused, and nothing it says is believed further than the file goes: it may have come from a PC. The pictures
 * themselves aren't decoded.
 *
 * @param frames pictures in its first video track, {@code width} by {@code height}
 * @param seconds how long they are together
 * @param soundSeconds how long its first sound track is; 0 without one
 */
record Mp4(long frames, int width, int height, double seconds, double soundSeconds) {
    /** It is no whole MP4; the message is for a log. */
    static final class Bad extends IOException {
        private static final long serialVersionUID = 1L;

        Bad(String why) {
            super(why);
        }
    }

    /** The index of the game's longest cutscene, 16 minutes, is under 1 MB. */
    private static final long MOST_INDEX = 16 << 20;
    /** The boxes round it are a handful: a file made of nothing but tiny ones would be read for minutes. */
    private static final int MOST_BOXES = 1000;
    private static final int VIDEO = box("vide"), SOUND = box("soun");

    /** @throws Bad when it isn't a whole MP4 */
    static Mp4 read(Path file) throws IOException {
        try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = in.size();
            int boxes = 0;
            for (long at = 0; at < size; ) {
                if (++boxes > MOST_BOXES) throw new Bad("it has too many boxes");
                ByteBuffer head = part(in, at, (int) Math.min(16, size - at));
                if (head.remaining() < 8) break;
                long length = head.getInt() & 0xffffffffL;
                int type = head.getInt();
                int header = 8;
                if (length == 1) {
                    if (head.remaining() < 8) break;
                    length = head.getLong();
                    header = 16;
                } else if (length == 0) {
                    length = size - at;
                }
                if (length < header || length > size - at) throw new Bad("it ends early");
                if (type == box("moov")) {
                    if (length > MOST_INDEX) throw new Bad("its index is too large");
                    return ofIndex(part(in, at + header, (int) length - header), size);
                }
                at += length;
            }
            throw new Bad("it has no index");
        } catch (BufferUnderflowException | IndexOutOfBoundsException | IllegalArgumentException e) { // (a box that says more than it holds)
            throw new Bad("its index is damaged");
        }
    }

    private static ByteBuffer part(FileChannel in, long at, int length) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(length);
        while (bytes.hasRemaining()) {
            if (in.read(bytes, at + bytes.position()) < 0) throw new Bad("it ends early");
        }
        goTo(bytes, 0);
        return bytes;
    }

    /** (as a Buffer: ByteBuffer has its own of these only since Java 9, and Android 10 lacks them) */
    private static void goTo(Buffer in, int position) {
        in.position(position);
    }

    private static void endAt(Buffer in, int limit) {
        in.limit(limit);
    }

    private static int box(String type) {
        return type.charAt(0) << 24 | type.charAt(1) << 16 | type.charAt(2) << 8 | type.charAt(3);
    }

    private static Mp4 ofIndex(ByteBuffer moov, long size) throws Bad {
        Track video = null;
        Track sound = null;
        while (moov.remaining() >= 8) {
            int type = moov.getInt(moov.position() + 4);
            ByteBuffer inside = next(moov);
            if (type != box("trak")) continue;
            ByteBuffer media = find(inside, "mdia");
            if (media == null) continue;
            ByteBuffer handler = find(media, "hdlr");
            int kind = handler == null ? 0 : handler.getInt(handler.position() + 8);
            if (kind == VIDEO && video == null) video = Track.of(media, true, size);
            if (kind == SOUND && sound == null) sound = Track.of(media, false, size);
        }
        if (video == null) throw new Bad("it has no pictures");
        return new Mp4(video.samples, video.width, video.height, video.seconds, sound == null ? 0 : sound.seconds);
    }

    /** What the box at the buffer's position holds; the buffer goes on behind it. */
    private static ByteBuffer next(ByteBuffer in) throws Bad {
        int from = in.position();
        long length = in.getInt() & 0xffffffffL;
        in.getInt();
        if (length < 8 || length > in.limit() - from) throw new Bad("its index is damaged");
        ByteBuffer inside = in.duplicate();
        endAt(inside, from + (int) length);
        goTo(in, from + (int) length);
        return inside;
    }

    /** What the first box of that type in {@code in} holds; null when there is none. {@code in} stays where it is. */
    private static ByteBuffer find(ByteBuffer in, String type) throws Bad {
        ByteBuffer all = in.duplicate();
        while (all.remaining() >= 8) {
            int is = all.getInt(all.position() + 4);
            ByteBuffer inside = next(all);
            if (is == box(type)) return inside;
        }
        return null;
    }

    private static ByteBuffer need(ByteBuffer in, String type) throws Bad {
        ByteBuffer found = find(in, type);
        if (found == null) throw new Bad("its index lacks " + type);
        return found;
    }

    private record Track(long samples, int width, int height, double seconds) {
        static Track of(ByteBuffer media, boolean video, long size) throws Bad {
            ByteBuffer about = need(media, "mdhd");
            goTo(about, about.position() + (about.get(about.position()) == 1 ? 20 : 12)); // (version 1 has times of 64 bits)
            long scale = about.getInt() & 0xffffffffL;
            if (scale == 0) throw new Bad("its index is damaged");
            ByteBuffer table = need(need(media, "minf"), "stbl");

            int width = 0;
            int height = 0;
            if (video) {
                ByteBuffer kind = need(table, "stsd");
                goTo(kind, kind.position() + 8); // (version, how many)
                ByteBuffer entry = next(kind);
                width = entry.getShort(entry.position() + 24) & 0xffff;
                height = entry.getShort(entry.position() + 26) & 0xffff;
            }

            ByteBuffer times = need(table, "stts");
            times.getInt();
            long timed = 0;
            double length = 0;
            for (int n = times.getInt(); n > 0; n--) {
                long count = times.getInt() & 0xffffffffL;
                timed += count;
                length += (double) count * (times.getInt() & 0xffffffffL);
            }

            ByteBuffer sizes = need(table, "stsz");
            sizes.getInt();
            long same = sizes.getInt() & 0xffffffffL;
            long samples = sizes.getInt() & 0xffffffffL;
            if (same == 0 && samples > sizes.remaining() / 4) throw new Bad("its index is damaged");
            if (samples != timed) throw new Bad("its index doesn't agree with itself");
            if (inChunks(table, sizes, same, size) != samples) throw new Bad("its index doesn't agree with itself");
            return new Track(samples, width, height, length / scale);
        }

        /** Goes through where each part of the track lies in the file; how many samples those parts have. */
        private static long inChunks(ByteBuffer table, ByteBuffer sizes, long same, long size) throws Bad {
            ByteBuffer runs = need(table, "stsc");
            runs.getInt();
            int left = runs.getInt();
            ByteBuffer places = find(table, "stco");
            boolean wide = places == null;
            if (wide) places = need(table, "co64");
            places.getInt();
            long chunks = places.getInt() & 0xffffffffL;
            long samples = 0;
            long perChunk = 0;
            long nextRun = 1;
            long nextCount = 0;
            for (long chunk = 1; chunk <= chunks; chunk++) {
                while (chunk == nextRun) {
                    perChunk = nextCount;
                    if (left-- > 0) {
                        nextRun = runs.getInt() & 0xffffffffL;
                        nextCount = runs.getInt() & 0xffffffffL;
                        runs.getInt();
                    } else {
                        nextRun = Long.MAX_VALUE;
                    }
                }
                long at = wide ? places.getLong() : places.getInt() & 0xffffffffL;
                long bytes = 0;
                if (same != 0) {
                    bytes = perChunk * same; // (each is below 2^32: one that wraps is negative, and refused)
                } else {
                    for (long i = 0; i < perChunk; i++) bytes += sizes.getInt() & 0xffffffffL;
                }
                if (at < 0 || bytes < 0 || at > size || bytes > size - at) throw new Bad("it ends early");
                samples += perChunk;
            }
            return samples;
        }
    }
}
