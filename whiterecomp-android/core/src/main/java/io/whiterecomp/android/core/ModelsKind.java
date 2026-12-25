// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A folder with finished character models (CharacterModels.java), wherever in what was picked: the folder that holds a marker and
 * {@code chr/}. Only characters whose marker and files are all there are taken. A picked folder that holds both HD Models+'s and Body
 * Sculpting's is taken as both.
 */
final class ModelsKind implements ModKind {
    private static final int MOST_MARKER = 128;
    private static final String NO_SUM = new String(new char[64]).replace('\0', '0');

    private final CharacterModels.Kind kind;

    ModelsKind(CharacterModels.Kind kind) {
        this.kind = kind;
    }

    /** What one kind has in what was picked: each file with its path from the marker's folder, the markers among them. */
    private record Here(Map<ModSource.Item, String> files, List<String> characters, List<String> unfinished) {}

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        if (!source.opens()) return null;
        Here here = here(source, kind);
        if (here == null) {
            // (files of the right names without a marker: said once, by the second kind)
            if (kind == CharacterModels.Kind.SCULPT && source.items().stream().anyMatch(i -> modelAt(i.lower()))) {
                throw new ModRefused("Those models aren't finished: the launcher's marker beside \u201cchr\u201d is missing. Copy the whole "
                        + "\u201cout\u201d folder, after \u201cApply\u201d on the PC.");
            }
            return null;
        }
        Here also = kind == CharacterModels.Kind.HD_MODELS ? here(source, CharacterModels.Kind.SCULPT) : null;
        if (here.characters.isEmpty() && (also == null || also.characters.isEmpty())) {
            throw new ModRefused("No character there is finished: a file of each is missing or cut short. Press \u201cApply\u201d on the PC, "
                    + "or copy the folder again.");
        }
        Map<ModSource.Item, String> wanted = wanted(here, also);
        long bytes = info(here, null).length;
        if (also != null && !also.characters.isEmpty()) bytes += info(also, null).length + marker(also).length;
        for (ModSource.Item item : wanted.keySet()) bytes += item.bytes();
        return new ModImport.Found(kind.label, kind.folder, bytes, this, ModStaging.version(wanted), 0, about(here, also));
    }

    private static boolean modelAt(String path) {
        int chr = path.indexOf("chr/pc/");
        return chr >= 0 && (chr == 0 || path.charAt(chr - 1) == '/') && CharacterModels.isModel(path.substring(chr));
    }

    private String about(Here here, Here also) {
        String about = "For " + String.join(", ", here.characters) + ".";
        List<String> unfinished = new ArrayList<>(here.unfinished);
        if (also != null && !also.characters.isEmpty()) {
            about += " Body Sculpting for " + String.join(", ", also.characters) + " comes with it.";
            unfinished.addAll(also.unfinished);
        }
        if (!unfinished.isEmpty()) about += " Not taken, since not finished: " + String.join(", ", unfinished) + ".";
        return about;
    }

    /** Where the files go in the new folder: the second kind's in a folder of its own, which the Mod of that kind takes from there. */
    private static Map<ModSource.Item, String> wanted(Here here, Here also) {
        Map<ModSource.Item, String> wanted = new LinkedHashMap<>(here.files);
        if (also != null && !also.characters.isEmpty()) {
            also.files.forEach((item, name) -> wanted.put(item, ModelsMod.BROUGHT + "/" + name));
        }
        return wanted;
    }

    /** Null when no marker of that kind lies beside a folder "chr". */
    private static Here here(ModSource source, CharacterModels.Kind kind) throws IOException {
        Map<String, ModSource.Item> byPath = new TreeMap<>();
        for (ModSource.Item item : source.items()) byPath.put(item.lower(), item);
        List<String> tops = new ArrayList<>();
        for (Map.Entry<String, ModSource.Item> file : byPath.entrySet()) {
            String path = file.getKey(), name = path.substring(path.lastIndexOf('/') + 1);
            if (!CharacterModels.markers(kind).contains(name)) continue;
            String top = path.substring(0, path.length() - name.length());
            if (byPath.keySet().stream().anyMatch(p -> p.startsWith(top + "chr/pc/"))) tops.add(top);
        }
        if (tops.isEmpty()) return null;
        String top = tops.stream().min(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).get();
        Map<ModSource.Item, String> files = new LinkedHashMap<>();
        List<String> characters = new ArrayList<>(), unfinished = new ArrayList<>();
        for (String marker : CharacterModels.markers(kind)) {
            ModSource.Item said = byPath.get(top + marker);
            if (said == null || said.bytes() < 0 || said.bytes() > MOST_MARKER) continue;
            List<String> made = CharacterModels.files(kind, marker, new String(read(source, said, (int) said.bytes()), StandardCharsets.UTF_8));
            boolean whole = !made.isEmpty();
            for (String path : made) {
                ModSource.Item item = byPath.get(top + path);
                whole = whole && item != null && item.bytes() > 0
                        && (!path.endsWith(".trb") || item.bytes() >= 20 && CharacterModels.whole(read(source, item, 20), item.bytes()));
            }
            if (!whole) {
                unfinished.add(CharacterModels.name(kind, marker));
                continue;
            }
            characters.add(CharacterModels.name(kind, marker));
            for (String path : made) files.put(byPath.get(top + path), path);
        }
        return new Here(files, characters, unfinished);
    }

    private static byte[] read(ModSource source, ModSource.Item item, int bytes) throws IOException {
        byte[] read = new byte[bytes];
        try (InputStream in = source.open(item)) {
            for (int at = 0, n; at < bytes; at += n) {
                n = in.read(read, at, bytes - at);
                if (n < 0) throw new ModRefused("Those models can't be read whole. Copy the folder again.");
            }
        }
        return read;
    }

    /**
     * The App's record of what it took: the characters, the bytes, and each .trb's sum, which tells the shaders apart (GameCombinations).
     *
     * @param sums null before the files were read: lines of the same length stand in
     */
    private static byte[] info(Here here, Map<String, String> sums) {
        long bytes = here.files.keySet().stream().mapToLong(ModSource.Item::bytes).sum();
        StringBuilder text = new StringBuilder("characters=" + String.join(", ", here.characters) + "\nbytes=" + bytes + "\n");
        here.files.values().stream().filter(name -> name.endsWith(".trb")).sorted()
                .forEach(name -> text.append("trb ").append(sums == null ? NO_SUM : sums.get(name)).append(' ').append(name).append('\n'));
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String sum(ModSource source, ModSource.Item item) throws IOException {
        try (InputStream in = source.open(item)) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] piece = new byte[1 << 16];
            for (int n; (n = in.read(piece)) >= 0; ) sha.update(piece, 0, n);
            StringBuilder hex = new StringBuilder();
            for (byte b : sha.digest()) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // (every Java has it)
        }
    }

    private static Map<String, String> sums(ModSource source, Here here) throws IOException {
        Map<String, String> sums = new LinkedHashMap<>();
        for (Map.Entry<ModSource.Item, String> file : here.files.entrySet()) {
            if (file.getValue().endsWith(".trb")) sums.put(file.getValue(), sum(source, file.getKey()));
        }
        return sums;
    }

    /** The marker that ModImport writes for a folder, how large it is, for the one that is moved out of this one's. */
    private static byte[] marker(Here here) {
        return ("bytes=" + here.files.keySet().stream().mapToLong(ModSource.Item::bytes).sum() + "\n").getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void unpack(ModSource source, ModStaging into) throws IOException {
        Here here = here(source, kind);
        Here also = kind == CharacterModels.Kind.HD_MODELS ? here(source, CharacterModels.Kind.SCULPT) : null;
        into.copy(source, wanted(here, also));
        into.write(ModelsMod.INFO, info(here, sums(source, here)));
        if (also != null && !also.characters.isEmpty()) {
            into.write(ModelsMod.BROUGHT + "/" + ModelsMod.INFO, info(also, sums(source, also)));
            into.write(ModelsMod.BROUGHT + "/" + ModImport.MARKER, marker(also));
        }
    }
}
