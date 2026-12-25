// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import static io.whiterecomp.android.core.rar.RarException.Reason.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class RarArchiveTest {
    /** What came out: every file opened with its bytes, and which were said to be whole. */
    static final class Sink implements RarSink {
        final Map<String, ByteArrayOutputStream> written = new LinkedHashMap<>();
        final List<String> complete = new ArrayList<>();

        @Override
        public OutputStream open(RarEntry e) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            written.put(e.name(), o);
            return o;
        }

        @Override
        public void complete(RarEntry e) {
            complete.add(e.name());
        }

        String text(String name) {
            return written.get(name).toString(UTF_8);
        }

        byte[] bytes(String name) {
            return written.get(name).toByteArray();
        }
    }

    static RarArchive open(byte[] archive) throws IOException {
        return RarArchive.open(() -> new ByteArrayInputStream(archive));
    }

    static Sink extract(byte[] archive) throws IOException {
        return extract(archive, e -> true);
    }

    static Sink extract(byte[] archive, Predicate<RarEntry> wanted) throws IOException {
        Sink s = new Sink();
        open(archive).extract(wanted, s, () -> false);
        return s;
    }

    static RarException.Reason refused(byte[] archive) {
        return assertThrows(RarException.class, () -> extract(archive)).reason();
    }

    static byte[] ascii(String s) {
        return s.getBytes(UTF_8);
    }

    /** One compressed file of the blocks given, expected to hold {@code content}. */
    static byte[] one(RarBlocks blocks, byte[] content) {
        return new RarWriter().add(RarWriter.compressed("f", blocks.take(), content)).end();
    }

    static byte[] one(RarBlocks blocks, String content) {
        return one(blocks, ascii(content));
    }

    // --- listing and stored files

    @Test
    void theListNamesEveryEntryWithoutUnpacking() throws IOException {
        byte[] archive = new RarWriter().stored("a.txt", "alpha").directory("dir").stored("dir/b.bin", "beta!!").end();
        RarArchive a = open(archive);
        assertEquals(List.of("a.txt", "dir", "dir/b.bin"), a.entries().stream().map(RarEntry::name).toList());
        assertEquals(List.of(RarEntry.Kind.FILE, RarEntry.Kind.DIRECTORY, RarEntry.Kind.FILE),
            a.entries().stream().map(RarEntry::kind).toList());
        assertEquals(5, a.entries().get(0).size());
        assertEquals(11, a.unpackedSize());
        assertEquals("crc32:" + String.format("%08x", RarWriter.crc32(ascii("alpha"))), a.entries().get(0).checksum());
    }

    @Test
    void storedFilesComeOutInOrderAndAreSaidToBeWhole() throws IOException {
        Sink s = extract(new RarWriter().stored("a", "alpha").directory("d").stored("d/b", "beta").stored("empty", "").end());
        assertEquals(List.of("a", "d/b", "empty"), s.complete);
        assertEquals("alpha", s.text("a"));
        assertEquals("beta", s.text("d/b"));
        assertEquals("", s.text("empty"));
    }

    @Test
    void onlyTheWantedAreOpened() throws IOException {
        Sink s = extract(new RarWriter().stored("a", "alpha").stored("b", "beta").end(), e -> e.name().equals("b"));
        assertEquals(List.of("b"), List.copyOf(s.written.keySet()));
    }

    @Test
    void anEntryTellsWhetherAFileIsItWhole() throws IOException {
        RarEntry e = open(new RarWriter().stored("a", "alpha").end()).entries().get(0);
        assertTrue(e.isContent(new ByteArrayInputStream(ascii("alpha"))));
        assertFalse(e.isContent(new ByteArrayInputStream(ascii("alphb"))));
        assertFalse(e.isContent(new ByteArrayInputStream(ascii("alph"))));
        assertFalse(e.isContent(new ByteArrayInputStream(ascii("alphaa"))));
    }

    @Test
    void aWrongChecksumIsRefusedAndTheFileNotSaidToBeWhole() throws IOException {
        byte[] archive = new RarWriter().add(RarWriter.file("a", ascii("alpha")).crc(1)).end();
        Sink s = new Sink();
        RarException e = assertThrows(RarException.class, () -> open(archive).extract(x -> true, s, () -> false));
        assertEquals(CHECKSUM, e.reason());
        assertEquals("a", e.entry());
        assertTrue(s.complete.isEmpty());
    }

    @Test
    void aBlake2spChecksumIsChecked() throws IOException {
        // (BLAKE2sp of "abc", as 7-Zip 24.09 computes it: 7z h -scrcBLAKE2sp)
        byte[] hash = java.util.HexFormat.of().parseHex("70f75b58f1fecab821db43c88ad84edde5a52600616cd22517b7bb14d440a7d5");
        RarWriter.File f = RarWriter.file("a", ascii("abc"));
        f.fileFlags = 0;
        byte[] data = new byte[33];
        System.arraycopy(hash, 0, data, 1, 32);
        f.extra = RarWriter.record(2, data);
        byte[] archive = new RarWriter().add(f).end();
        assertEquals("abc", extract(archive).text("a"));
        assertTrue(open(archive).entries().get(0).checksum().startsWith("blake2sp:70f75b58"));
        data[1] ^= 1;
        f.extra = RarWriter.record(2, data);
        assertEquals(CHECKSUM, refused(new RarWriter().add(f).end()));
    }

    @Test
    void blake2spOverManyOfItsBlocks() throws IOException {
        byte[] content = new byte[100_000];
        for (int i = 0; i < content.length; i++) content[i] = (byte) (i * 7 + i / 251);
        byte[] data = new byte[33];
        System.arraycopy(java.util.HexFormat.of().parseHex("566059c008dd96a7d73fd5a20618a5d1fab85a352bec235f92ae098e497f07c5"), 0, data, 1, 32);
        RarWriter.File f = RarWriter.file("a", content);
        f.fileFlags = 0;
        f.extra = RarWriter.record(2, data);
        assertArrayEquals(content, extract(new RarWriter().add(f).end()).bytes("a"));
    }

    @Test
    void aFileWithoutAChecksumIsRefused() {
        RarWriter.File f = RarWriter.file("a", ascii("alpha"));
        f.fileFlags = 0;
        assertEquals(UNSUPPORTED, refused(new RarWriter().add(f).end()));
    }

    // --- compressed blocks

    @Test
    void literals() throws IOException {
        RarBlocks b = new RarBlocks().tables().literals("hello").block(true);
        assertEquals("hello", extract(one(b, "hello")).text("f"));
    }

    @Test
    void matchesAlsoOverlappingAndRepeated() throws IOException {
        RarBlocks b = new RarBlocks().tables().literals("abc").match(6, 3) // abcabc more
            .again()                                                   // the same again: abcabc
            .literals("xy").match(2, 1)                                // yy
            .cached(1, 4)                                              // the distance before the last: 3
            .cached(0, 2)                                              // and that one again
            .block(true);
        String built = "abc" + "abcabc" + "abcabc" + "xy" + "yy";
        built = copy(built, 4, 3);
        built = copy(built, 2, 3);
        assertEquals(built, extract(one(b, built)).text("f"));
    }

    /** What a match adds: {@code length} bytes from {@code distance} back, one at a time. */
    static String copy(String s, int length, int distance) {
        StringBuilder b = new StringBuilder(s);
        for (int i = 0; i < length; i++) b.append(b.charAt(b.length() - distance));
        return b.toString();
    }

    @Test
    void longAndFarMatches() throws IOException {
        byte[] seed = new byte[300_000];
        new Random(1).nextBytes(seed);
        RarBlocks b = new RarBlocks().tables().literals(seed).block(false);
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.writeBytes(seed);
        // (distances of every class: below and above 0x100, 0x2000 and 0x40000, and lengths with extra bits)
        int[][] matches = {{2, 1}, {9, 4}, {10, 17}, {11, 40}, {37, 0x101}, {300, 0x2001}, {4096, 0x40001}, {5, 250_000}};
        for (int[] m : matches) {
            b.match(m[0], m[1]);
            byte[] so = expected.toByteArray();
            byte[] next = Arrays.copyOf(so, so.length + m[0]);
            for (int i = so.length; i < next.length; i++) next[i] = next[i - m[1]];
            expected.reset();
            expected.writeBytes(next);
        }
        b.block(true);
        assertArrayEquals(expected.toByteArray(), extract(one(b, expected.toByteArray())).bytes("f"));
    }

    @Test
    void theWindowGoesRoundWhenTheFileIsLongerThanTheDictionary() throws IOException {
        // (the smallest dictionary, 128 KiB, and the reader's window of at least 8 MiB: 20 MiB goes round twice)
        byte[] seed = new byte[4096];
        new Random(2).nextBytes(seed);
        byte[] content = new byte[20 << 20];
        for (int i = 0; i < content.length; i++) content[i] = seed[i % seed.length];
        RarBlocks b = new RarBlocks().tables().literals(seed);
        for (int at = seed.length; at < content.length; at += 4096) b.match(Math.min(4096, content.length - at), 4096);
        b.block(true);
        assertArrayEquals(content, extract(one(b, content)).bytes("f"));
    }

    @Test
    void aMatchReachesBackAWholeDictionary() throws IOException {
        byte[] seed = new byte[4096];
        new Random(6).nextBytes(seed);
        byte[] content = new byte[(8 << 20) + 10];
        for (int i = 0; i < content.length; i++) content[i] = i < 8 << 20 ? seed[i % seed.length] : content[i - (8 << 20)];
        RarBlocks b = new RarBlocks().tables().literals(seed);
        for (int at = seed.length; at < 8 << 20; at += 4096) b.match(4096, 4096);
        b.match(10, 8 << 20).block(true);
        byte[] archive = new RarWriter().add(RarWriter.compressed("f", b.take(), content).dictionary(6)).end();
        assertArrayEquals(content, extract(archive).bytes("f"));
    }

    @Test
    void namesThatWouldFillTheMemoryAreRefused() {
        RarWriter w = new RarWriter();
        String part = "n".repeat(4000);
        for (int i = 0; i < 1100; i++) w.stored(part + i, "");
        assertEquals(UNSUPPORTED, refused(w.end()));
    }

    @Test
    void aBlockWithoutTablesKeepsThoseBefore() throws IOException {
        RarBlocks b = new RarBlocks().tables().literals("one ").block(false).literals("two").block(true);
        assertEquals("one two", extract(one(b, "one two")).text("f"));
    }

    @Test
    void codesOfManyLengthsAndRunsOfZeros() throws IOException {
        RarBlocks b = new RarBlocks();
        Arrays.fill(b.literalLengths, 0);
        // (a comb: one code of each length from 1 to 14 and two of 15, so both the quick table and the long way are used)
        for (int i = 0; i < 14; i++) b.literalLengths['a' + i] = i + 1;
        b.literalLengths[0] = 15;
        b.literalLengths[305] = 15;
        b.tables().literals("abcdefghijklmn").literal(0).literals("na").block(true);
        String content = "abcdefghijklmn\0na";
        assertEquals(content, extract(one(b, content)).text("f"));
    }

    // --- solid

    /** Two compressed files, the second solid: it refers to the first's bytes and writes no tables of its own. */
    static byte[] solid() {
        RarBlocks b = new RarBlocks().tables().literals("the first file").block(true);
        byte[] first = b.take();
        b.match(9, 14).literals("!").block(true);
        return new RarWriter(4)
            .add(RarWriter.compressed("1", first, ascii("the first file")))
            .add(RarWriter.compressed("2", b.take(), ascii("the first!")).solid())
            .end();
    }

    @Test
    void aSolidFileGoesOnFromTheOneBefore() throws IOException {
        Sink s = extract(solid());
        assertEquals("the first!", s.text("2"));
        assertTrue(open(solid()).entries().get(1).solid());
    }

    @Test
    void goingOnInASolidArchiveUnpacksWhatComesBeforeWithoutWritingIt() throws IOException {
        Sink s = extract(solid(), e -> e.name().equals("2"));
        assertEquals(List.of("2"), List.copyOf(s.written.keySet()));
        assertEquals("the first!", s.text("2"));
    }

    @Test
    void aStoredFileBetweenSolidOnesDoesNotBreakThem() throws IOException {
        RarBlocks b = new RarBlocks().tables().literals("abc").block(true);
        byte[] first = b.take();
        b.match(3, 3).block(true);
        byte[] archive = new RarWriter(4)
            .add(RarWriter.compressed("1", first, ascii("abc")))
            .stored("s", "stored")
            .add(RarWriter.compressed("2", b.take(), ascii("abc")).solid())
            .end();
        assertEquals("abc", extract(archive, e -> e.name().equals("2")).text("2"));
    }

    @Test
    void aSolidFileWithNothingBeforeItIsBroken() {
        RarBlocks b = new RarBlocks().tables().literals("a").block(true);
        assertEquals(BROKEN, refused(new RarWriter(4).add(RarWriter.compressed("1", b.take(), ascii("a")).solid()).end()));
    }

    @Test
    void aFileThatIsNotSolidCannotReachBack() {
        RarBlocks b = new RarBlocks().tables().literals("abc").block(true);
        byte[] first = b.take();
        b.tables().match(3, 3).block(true);
        assertEquals(BROKEN, refused(new RarWriter()
            .add(RarWriter.compressed("1", first, ascii("abc")))
            .add(RarWriter.compressed("2", b.take(), ascii("abc")))
            .end()));
    }

    // --- filters

    static byte[] filtered(byte[] raw, byte[] expected, int before, int type, int channels) {
        RarBlocks b = new RarBlocks().tables();
        for (int i = 0; i < before; i++) b.literal(raw[i]);
        b.filter(0, raw.length - before - 3, type, channels);
        for (int i = before; i < raw.length; i++) b.literal(raw[i]);
        b.block(true);
        return one(b, expected);
    }

    @Test
    void theDeltaFilter() throws IOException {
        // (two channels: the first half of the block is channel 0's differences, the second channel 1's; a byte is the one
        // before it minus the difference)
        byte[] raw = {'<', (byte) -10, (byte) -1, (byte) -1, (byte) -20, (byte) -2, (byte) -2, '>', '>', '>'};
        byte[] out = {'<', 10, 20, 11, 22, 12, 24, '>', '>', '>'};
        assertArrayEquals(out, extract(filtered(raw, out, 1, 0, 2)).bytes("f"));
    }

    @Test
    void theE8Filter() throws IOException {
        // (a call's absolute address becomes relative again: at place 1 of the block, address 0x105 minus its place 1; E9 is
        // left alone by this filter)
        byte[] raw = {(byte) 0xE8, 0x05, 0x01, 0, 0, (byte) 0xE9, 0x05, 0x01, 0, 0, 1, 2, 3};
        byte[] out = {(byte) 0xE8, 0x04, 0x01, 0, 0, (byte) 0xE9, 0x05, 0x01, 0, 0, 1, 2, 3};
        assertArrayEquals(out, extract(filtered(raw, out, 0, 1, 0)).bytes("f"));
    }

    @Test
    void theE8E9FilterAlsoTakesBackANegativeAddress() throws IOException {
        // (the jump at 0 has 0x105 - 1; the call at 5 has -2, which was a relative -2 moved by 16 MiB: it comes back as
        // 0x00fffffe)
        byte[] raw = {(byte) 0xE9, 0x05, 0x01, 0, 0, (byte) 0xE8, -2, -1, -1, -1, 1, 2, 3};
        byte[] out = {(byte) 0xE9, 0x04, 0x01, 0, 0, (byte) 0xE8, -2, -1, -1, 0, 1, 2, 3};
        assertArrayEquals(out, extract(filtered(raw, out, 0, 2, 0)).bytes("f"));
    }

    @Test
    void theArmFilter() throws IOException {
        // (BL is EB in the fourth byte: its 24 bits lose the instruction's place in words, 1 for the second)
        byte[] raw = {1, 2, 3, 4, 0x10, 0, 0, (byte) 0xEB, 9, 9, 9};
        byte[] out = {1, 2, 3, 4, 0x0F, 0, 0, (byte) 0xEB, 9, 9, 9};
        assertArrayEquals(out, extract(filtered(raw, out, 0, 3, 0)).bytes("f"));
    }

    @Test
    void aFilterPastTheEndOfItsFileIsBroken() {
        RarBlocks b = new RarBlocks().tables().filter(0, 100, 1, 0).literals("short").block(true);
        assertEquals(BROKEN, refused(one(b, "short")));
    }

    @Test
    void anUnknownFilterIsRefused() {
        RarBlocks b = new RarBlocks().tables().filter(0, 4, 5, 0).literals("four").block(true);
        assertEquals(UNSUPPORTED, refused(one(b, "four")));
    }

    // --- what is refused

    @Test
    void notARarAndTheOldRar() {
        assertEquals(NOT_RAR, refused(ascii("PK and more of a ZIP")));
        assertEquals(NOT_RAR, refused(new byte[0]));
        assertEquals(OLD_VERSION, refused(new byte[] {0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x33, 0x33}));
    }

    @Test
    void encryptedArchivesAndFiles() {
        byte[] headers = new RarWriter().header(4, 0, new byte[0], -1, new byte[] {0, 0, 15}).end();
        assertEquals(ENCRYPTED, refused(headers));
        RarWriter.File f = RarWriter.file("a", ascii("x"));
        f.extra = RarWriter.record(1, new byte[] {0, 0, 15});
        assertEquals(ENCRYPTED, refused(new RarWriter().add(f).end()));
    }

    @Test
    void severalVolumes() {
        assertEquals(VOLUMES, refused(new RarWriter(1).stored("a", "x").end()));
        RarWriter.File f = RarWriter.file("a", ascii("x"));
        f.headerFlags = 0x10; // goes on in the next volume
        assertEquals(VOLUMES, refused(new RarWriter().add(f).end()));
    }

    @Test
    void aDictionaryAboveTheLimit() {
        assertEquals(DICTIONARY_TOO_LARGE, refused(new RarWriter().add(RarWriter.file("a", ascii("x")).method(3).dictionary(10)).end()));
    }

    @Test
    void theCompressionOfRar7AndUnknownMethods() {
        RarWriter.File f = RarWriter.file("a", ascii("x")).method(3);
        f.version = 1;
        assertEquals(NEWER_COMPRESSION, refused(new RarWriter().add(f).end()));
        assertEquals(UNSUPPORTED, refused(new RarWriter().add(RarWriter.file("a", ascii("x")).method(6)).end()));
        RarWriter.File unsized = RarWriter.file("a", ascii("x"));
        unsized.fileFlags = RarWriter.CRC | RarWriter.SIZE_UNKNOWN;
        assertEquals(UNSUPPORTED, refused(new RarWriter().add(unsized).end()));
    }

    @Test
    void namesThatLeadOutOfTheFolder() {
        for (String name : new String[] {"../a", "a/../../b", "/etc/x", "C:/x", "a\\..\\b", "a//b", "./a", "a/.", "", "a\0b"}) {
            assertEquals(UNSAFE_NAME, refused(new RarWriter().stored(name, "x").end()), name);
        }
        assertDoesNotThrow(() -> extract(new RarWriter().stored("..a/b..", "x").end()));
    }

    @Test
    void linksAreListedAndNeverGiveBytes() throws IOException {
        RarWriter.File f = RarWriter.file("link", new byte[0]);
        f.extra = RarWriter.record(5, new byte[] {1, 0, 3, '.', '.', '/'});
        byte[] archive = new RarWriter().add(f).stored("a", "x").end();
        assertEquals(RarEntry.Kind.LINK, open(archive).entries().get(0).kind());
        assertEquals(List.of("a"), List.copyOf(extract(archive).written.keySet()));
    }

    @Test
    void aFileSavedAsAReferenceToAnotherIsRefusedRatherThanLeftOut() {
        for (byte type : new byte[] {4, 5}) { // a hard link, "the same as that file"
            RarWriter.File f = RarWriter.file("copy", new byte[0]);
            f.extra = RarWriter.record(5, new byte[] {type, 0, 1, 'a'});
            assertEquals(UNSUPPORTED, refused(new RarWriter().stored("a", "x").add(f).end()));
        }
    }

    @Test
    void olderVersionsOfAFileAreRefused() {
        RarWriter.File f = RarWriter.file("a", ascii("old"));
        f.extra = RarWriter.record(4, new byte[] {0, 1});
        assertEquals(UNSUPPORTED, refused(new RarWriter().add(f).stored("a", "new").end()));
    }

    // --- hostile and broken

    @Test
    void anArchiveCutOffAnywhereIsRefused() {
        byte[] whole = new RarWriter().stored("a", "alpha").end();
        for (int cut = 8; cut < whole.length; cut++) {
            assertEquals(BROKEN, refused(Arrays.copyOf(whole, cut)), "cut at " + cut);
        }
    }

    @Test
    void neverMoreBytesThanTheHeaderSays() {
        RarBlocks b = new RarBlocks().tables().literals("abc").match(100, 3).block(true);
        byte[] packed = b.take();
        for (int size : new int[] {0, 2, 3, 50, 102}) {
            byte[] archive = new RarWriter().add(RarWriter.compressed("f", packed, ascii("abc")).size(size)).end();
            Sink s = new Sink();
            assertEquals(BROKEN, assertThrows(RarException.class, () -> open(archive).extract(e -> true, s, () -> false)).reason());
            assertTrue(s.written.get("f").size() <= size);
        }
    }

    @Test
    void neverAByteMoreThanTheHeaderSaysAlsoWhereNoMatchRunsOver() {
        RarBlocks b = new RarBlocks().tables().literals("abcdef").block(true);
        byte[] archive = new RarWriter().add(RarWriter.compressed("f", b.take(), ascii("abc"))).end();
        Sink s = new Sink();
        assertEquals(BROKEN, assertThrows(RarException.class, () -> open(archive).extract(e -> true, s, () -> false)).reason());
        assertTrue(s.written.get("f").size() <= 3);
    }

    @Test
    void aSizeThatPromisesMoreThanTheDataHoldsIsBroken() {
        RarBlocks b = new RarBlocks().tables().literals("abc").block(true);
        assertEquals(BROKEN, refused(new RarWriter().add(RarWriter.compressed("f", b.take(), ascii("abc")).size(1L << 40)).end()));
        assertEquals(BROKEN, refused(new RarWriter().add(RarWriter.file("f", ascii("abc")).size(4)).end()));
    }

    @Test
    void blocksThatNeverSayTheyAreTheLastEndWithTheData() {
        RarBlocks b = new RarBlocks().tables().literals("abc").block(false).block(false).block(false);
        assertEquals(BROKEN, refused(one(b, "abc")));
    }

    @Test
    void aDamagedHeaderIsBroken() {
        byte[] archive = new RarWriter().stored("name", "x").end();
        archive[new String(archive, java.nio.charset.StandardCharsets.ISO_8859_1).indexOf("name")] ^= 1;
        assertEquals(BROKEN, refused(archive));
    }

    @Test
    void anyDamageEndsInTheOneExceptionOrTheRightBytes() throws IOException {
        byte[] whole = solid();
        Random r = new Random(3);
        for (int n = 0; n < 4000; n++) {
            byte[] a = whole.clone();
            for (int i = 0; i <= n % 3; i++) a[8 + r.nextInt(a.length - 8)] ^= (byte) (1 << r.nextInt(8));
            try {
                extract(a);
            } catch (RarException expected) {
                assertNotNull(expected.reason());
            }
        }
    }

    @Test
    void damageBehindARightHeaderEndsInTheOneException() throws IOException {
        byte[] seed = new byte[2000];
        new Random(4).nextBytes(seed);
        byte[] packed = new RarBlocks().tables().literals(seed).match(500, 100).filter(0, 100, 0, 3).literals(seed).block(true).take();
        Random r = new Random(5);
        for (int n = 0; n < 4000; n++) {
            byte[] p = packed.clone();
            // (the block header is kept right in every second round, so the damage reaches the tables and symbols)
            for (int i = 0; i <= n % 4; i++) p[(n % 2 == 0 ? 4 : 0) + r.nextInt(p.length - 4)] ^= (byte) (1 << r.nextInt(8));
            byte[] archive = new RarWriter().add(RarWriter.compressed("f", p, seed).size(4500)).end();
            try {
                extract(archive);
            } catch (RarException expected) {
                assertNotNull(expected.reason());
            }
        }
    }

    // --- cancel

    @Test
    void cancellingStopsBetweenBlocks() throws IOException {
        RarBlocks b = new RarBlocks().tables().literals("one").block(false).literals("two").block(true);
        RarArchive a = open(one(b, "onetwo"));
        Sink s = new Sink();
        int[] asked = {0};
        RarException e = assertThrows(RarException.class, () -> a.extract(x -> true, s, () -> ++asked[0] > 2));
        assertEquals(CANCELLED, e.reason());
        assertTrue(s.complete.isEmpty());
    }

    @Test
    void aSinksOwnFailureComesThroughAsItIs() {
        byte[] archive = new RarWriter().stored("a", "alpha").end();
        IOException full = new IOException("No space left on device");
        IOException got = assertThrows(IOException.class, () -> open(archive).extract(e -> true, e -> new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw full;
            }
        }, () -> false));
        assertSame(full, got);
    }
}
