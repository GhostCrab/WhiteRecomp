// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.CutsceneIndex.Scene;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The smaller cutscenes that a PC sends, of each language for which the Player wants smaller ones (PcReceiver has the connection, PcWire what goes over it): what this game still needs, what of an
 * offer is taken, and each one checked, noted and put in its place like one that was made here (SmallerCutscenes).
 *
 * <p>What the PC says is only ever looked up: a name counts when it is, letter for letter, one of those that the App has for the game's own
 * cutscenes in such a language and that is still missing, and every path here is built from the App's own table. The index that comes along is compared with the App's
 * (CutsceneIndex) and thrown away: it says whether the PC has the same edition of the game. The one beside the stand-in is the App's.
 *
 * <p>What is on its way lies in {@code received/cutscenes} in the movie folder (PcInbox), where the Runtime doesn't look, and on the storage of its
 * place, so that taking it is a rename. An original goes as soon as all of its cutscenes are there, checked and noted, and only while the
 * Player's choice is to have them smaller.
 */
public final class PcCutscenes {
    /** The device round the game's files. */
    public interface Device {
        /** The game's folder; null while the game isn't there or can't be reached. */
        Path game();

        /** What the Player wants (CutscenesPage.wantedBy). */
        CutsceneChoice choice();

        /** Also true from the moment Play starts one. */
        boolean gameRuns();

        /** Makes the change and gives true, or false while a game runs. None starts before the change is made. */
        boolean unlessGameRuns(GameDownload.Change change) throws IOException;

        /** -1 when it isn't known. */
        long freeBytes(Path folder);

        /** Whatever was written so far is on the storage itself. */
        void flush() throws IOException;

        /** Smaller cutscenes are there: the game is told to play them (OptionsTable.playCutscenes). */
        void smallerAreThere() throws IOException;
    }

    /** Returns once nothing is in the way: no game, and no low battery. Throws when the transfer has to end. */
    interface Turn {
        void come() throws IOException;
    }

    /** No index is longer: that of the file with the most cutscenes has 15 lines. */
    private static final int MOST_INDEX = 4096, MOST_NAME = 100;

    private final Device device;
    private final Turn turn;
    private final Path game;
    private final PcInbox inbox;
    private final Set<String> stay = new HashSet<>(); // (originals that couldn't be replaced: said once, and not tried again)
    private List<Coming> offered = Collections.emptyList();
    private String quality = "";
    private int taken;
    private final List<String> refused = new ArrayList<>();
    private long done;
    private long total;
    private String here; // (null: to be counted)

    private record Coming(Cutscene cutscene, long size) {}

    /** @throws PcReceiver.Refused when none can come now */
    PcCutscenes(Device device, Turn turn) throws PcReceiver.Refused {
        this.device = device;
        this.turn = turn;
        this.game = device.game();
        if (game == null) throw new PcReceiver.Refused("The game isn\u2019t on the handheld yet, or can\u2019t be reached now. Its cutscenes come after it.");
        if (!device.choice().wantsSmaller()) {
            throw new PcReceiver.Refused("On the handheld, open Settings, Cutscenes and choose \u201c" + CutscenesPage.FROM_PC + "\u201d first. Nothing was taken.");
        }
        this.inbox = PcInbox.cutscenes(game);
    }

    /**
     * The Player has those of a language sent from a PC. Nothing else is needed for it over a game that is there.
     *
     * @param thenAsk as in GameDownload.change
     * @return false, with nothing changed, while a download isn't over, which then has to be given the choice (GameDownload.change)
     */
    public static boolean await(GameDownload.Records downloads, CutsceneChoice choice, Language thenAsk) throws IOException {
        return GameDownload.choose(downloads, choice, thenAsk);
    }

    // ---- what is needed

    /** The game's files of the languages whose cutscenes are to be smaller: the only ones that anything is asked for or taken of. */
    private static List<Original> files(CutsceneChoice choice) {
        return Cutscenes.ALL.stream().filter(file -> choice.wantsSmaller(file.language())).collect(Collectors.toList());
    }

    /** Those that aren't there, by their MP4s' names, in the story's order. */
    private Map<String, Cutscene> needed() {
        SmallerCutscenes there = SmallerCutscenes.look(game);
        Map<String, Cutscene> needed = new LinkedHashMap<>();
        for (Original file : files(device.choice())) {
            for (Cutscene cutscene : SmallerCutscenes.of(file)) if (!there.has(cutscene)) needed.put(cutscene.name(), cutscene);
        }
        return needed;
    }

    /** What the PC is told: the quality that is wanted, the voices, and a line for each cutscene that is needed. */
    String needs() {
        CutsceneChoice choice = device.choice();
        Map<String, Cutscene> needed = needed();
        // (it makes all in one quality: that of the first language with one of which something is missing)
        List<SmallerLevel> levels = needed.values().stream().map(cutscene -> choice.smaller(cutscene.file().language())).filter(level -> level != null).collect(Collectors.toList());
        levels.addAll(choice.made().values());
        StringBuilder text = new StringBuilder("quality " + (levels.isEmpty() ? "any" : levels.get(0).word()) + "\n");
        for (Language language : Language.values()) if (choice.wantsSmaller(language)) text.append("voices ").append(language.label).append('\n');
        needed.forEach((name, cutscene) -> text.append("need ").append(name).append(' ').append(cutscene.scene().place()).append(' ').append(cutscene.scene().frames()).append('\n'));
        return text.toString();
    }

    // ---- the offer

    /**
     * What the PC wants to send now, in the order in which it does. Nothing is written before all of it was looked at, and the space.
     *
     * @throws PcReceiver.Refused in words for the Player; then nothing of it is taken
     */
    void offer(ByteBuffer said) throws IOException {
        offered = Collections.emptyList();
        done = total = 0;
        String offeredIn = text(said, said.get() & 0xff);
        Map<String, Cutscene> needed = needed();
        Map<String, Original> indexes = new HashMap<>();
        for (Original file : files(device.choice())) indexes.put(CutsceneIndex.path(file.in(game)).getFileName().toString(), file);
        List<Coming> coming = new ArrayList<>();
        int files = said.get() & 0xff;
        if (files == 0 || files > indexes.size()) throw new IOException("an offer of " + files);
        for (int f = 0; f < files; f++) {
            Original file = indexes.remove(name(said)); // (so that none comes twice)
            int length = said.getShort() & 0xffff;
            if (length > MOST_INDEX) throw new IOException("an index of " + length);
            String index = text(said, length);
            if (file == null) throw notOurs();
            if (!index.equals(CutsceneIndex.text(file))) {
                throw new PcReceiver.Refused(label(file) + " on the PC isn\u2019t the one that the game on the handheld has, or its index is missing. Nothing was taken.");
            }
            int count = said.get() & 0xff;
            if (count == 0) throw new IOException("a file without cutscenes");
            for (int i = 0; i < count; i++) {
                Cutscene cutscene = needed.remove(name(said));
                long size = said.getLong();
                if (cutscene == null || !cutscene.file().equals(file)) throw notOurs();
                if (size <= 0 || size > most(cutscene)) throw new PcReceiver.Refused(cutscene.label() + " is larger than it can be. Nothing was taken.");
                coming.add(new Coming(cutscene, size));
            }
        }
        if (said.hasRemaining()) throw new IOException("more than an offer");
        room(coming);
        offered = coming;
        quality = offeredIn;
        total = coming.stream().mapToLong(Coming::size).sum();
    }

    /** What is noted as the quality of a cutscene that the PC has offered. */
    private String level(Cutscene cutscene) {
        boolean known = SmallerLevel.of(quality).word().equals(quality);
        // (in another quality than the one chosen here the Player wanted it so on the PC: with that quality's name it would be made anew from Steam)
        SmallerLevel chosen = device.choice().smaller(cutscene.file().language());
        return known && (chosen == null || chosen.word().equals(quality)) ? quality : SmallerCutscenes.FOUND;
    }

    private static PcReceiver.Refused notOurs() {
        return new PcReceiver.Refused("The PC offers a file that the handheld didn\u2019t ask for. Nothing was taken.");
    }

    private static String name(ByteBuffer said) throws IOException {
        int length = said.getShort() & 0xffff;
        if (length == 0 || length > MOST_NAME) throw new IOException("a name of " + length);
        return text(said, length);
    }

    private static String text(ByteBuffer said, int length) {
        byte[] text = new byte[length];
        said.get(text);
        return new String(text, StandardCharsets.UTF_8);
    }

    private static String label(Original file) {
        return file.fileName().substring(0, file.fileName().indexOf('.'));
    }

    /** Twice what the cutscene takes in its original: one that is meant to be smaller never comes near it. */
    private static long most(Cutscene cutscene) {
        List<Scene> scenes = CutsceneIndex.scenes(cutscene.file());
        long end = cutscene.number() == cutscene.of() ? cutscene.file().bytes() : scenes.get(cutscene.number()).place();
        return 2 * (end - cutscene.scene().place());
    }

    /** Whether they can come one after the other, with each original that goes meanwhile giving its room back. */
    private void room(List<Coming> coming) throws IOException {
        long free = device.freeBytes(game);
        if (free < 0) return;
        free += inbox.here(); // (a part that is there needs no room again)
        Cutscenes there = Cutscenes.look(game);
        Map<Original, Integer> left = new HashMap<>();
        for (Coming one : coming) {
            long needed = one.size() + StorageChoice.MARGIN_BYTES;
            if (free < needed) throw noRoom(needed, free);
            free -= one.size();
            Original file = one.cutscene().file();
            int missing = left.computeIfAbsent(file, f -> (int) SmallerCutscenes.of(f).stream().filter(c -> !there.smaller().has(c)).count()) - 1;
            left.put(file, missing);
            if (missing == 0 && there.there().get(file) == State.ORIGINAL) free += file.bytes();
        }
    }

    private static PcReceiver.Refused noRoom(long needed, long free) {
        return new PcReceiver.Refused("Not enough room on the handheld: " + StorageChoice.sizeRoundedUp(needed) + " needed for the next cutscene, " + StorageChoice.size(free)
                + " free. What arrived is kept.");
    }

    // ---- one that comes

    /** One of the offered cutscenes, on its way. */
    final class One {
        private final Coming coming;
        private final PcInbox.Offered file;
        /** How much of it is here. */
        final long have;

        private One(Coming coming, PcInbox.Offered file, long have) {
            this.coming = coming;
            this.file = file;
            this.have = have;
        }

        boolean whole() {
            return have == file.size();
        }

        PcInbox.Arriving arriving() throws IOException {
            done += have;
            return inbox.arriving(file, have);
        }

        /** What came of it doesn't count: its sum was another. */
        void again() {
            done -= file.size();
        }

        /** It is whole: checked, and in its place. @return why it isn't taken; null when it is */
        String take() throws IOException {
            if (whole()) done += have;
            return PcCutscenes.this.take(coming.cutscene(), inbox.files().resolve(file.name()), file.sum(), level(coming.cutscene()));
        }
    }

    /** The PC begins with that one of its offer, whose content has this sum. */
    One begin(int index, byte[] sum) throws IOException {
        if (index < 0 || index >= offered.size()) throw new IOException("a cutscene that wasn't offered");
        Coming coming = offered.get(index);
        if (SmallerCutscenes.look(game).has(coming.cutscene())) throw new IOException("a cutscene that is here");
        PcInbox.Offered file = new PcInbox.Offered(coming.cutscene().name(), coming.size(), PcInbox.hex(sum));
        long have = inbox.reconcile(Collections.singletonList(file))[0];
        long free = device.freeBytes(game), needed = coming.size() - have + StorageChoice.MARGIN_BYTES;
        if (free >= 0 && free < needed) throw noRoom(needed, free); // (somebody else may have taken it since)
        return new One(coming, file, have);
    }

    void came(int bytes) {
        done += bytes;
    }

    /** Nothing is coming just now. */
    void waits() {
        done = total = 0;
    }

    /** "12 of 106 are here"; asked between every two pieces, so it is counted only when one has come. */
    String here() {
        if (here == null) {
            Cutscenes.Count n = Cutscenes.look(game).count(device.choice()::wantsSmaller);
            here = n.smaller() + " of " + n.all() + " are here";
        }
        return here;
    }

    long done() {
        return done;
    }

    long total() {
        return total;
    }

    private String take(Cutscene cutscene, Path mp4, String sha256, String quality) throws IOException {
        SmallerCutscenes.Checked checked;
        try {
            checked = SmallerCutscenes.check(cutscene, mp4, quality, sha256);
        } catch (Mp4.Bad e) {
            Folders.deleteFile(mp4);
            String why = cutscene.label() + ": " + e.getMessage();
            refused.add(why);
            return why;
        }
        change(() -> {
            SmallerCutscenes.put(game, cutscene, mp4, checked);
            device.smallerAreThere();
        });
        taken++;
        here = null;
        replace(cutscene.file());
        return null;
    }

    /** Not under a running game: it is waited for. */
    private void change(GameDownload.Change change) throws IOException {
        while (true) {
            turn.come();
            try {
                if (device.unlessGameRuns(change)) return;
            } catch (IOException e) { // (else it would pass for the connection's fault)
                throw new PcReceiver.Refused("The handheld can\u2019t write it. Is its storage full? What arrived is kept.");
            }
        }
    }

    private void replace(Original file) throws IOException {
        if (stay.contains(file.name()) || !replaceable(game, file)) return;
        device.flush(); // (a power cut mustn't take back one of them once the original is gone)
        change(() -> {
            if (!standIn(device, game, file)) stay.add(file.name());
        });
        if (stay.contains(file.name())) refused.add(label(file) + ": its original on the handheld doesn\u2019t begin as one does, and stays");
    }

    /** Whether all of its cutscenes are there and something of it takes room still: the original, or a part that a download from Steam left. */
    private static boolean replaceable(Path game, Original file) {
        Cutscenes there = Cutscenes.look(game);
        State state = there.there().get(file);
        return there.smaller().hasAll(file) && (state == State.ORIGINAL || state == State.SMALLER && Files.exists(DepotPlan.part(file.in(game))));
    }

    /** @return false when the original can't be replaced */
    private static boolean standIn(Device device, Path game, Original file) throws IOException {
        if (!device.choice().wantsSmaller(file.language()) || !replaceable(game, file)) return true;
        SmallerLevel made = device.choice().smaller(file.language());
        if (made != null && !SmallerCutscenes.look(game).hasAll(file, made)) return true; // (it is there to be made in the other quality: CutsceneConversion)
        device.smallerAreThere();
        return Cutscenes.putStandIn(game, file);
    }

    /**
     * What an end in the middle left: one that is whole and wasn't put in its place is, once it was read again, and an original whose cutscenes
     * are all there goes.
     */
    void settle() throws IOException {
        Map<String, Cutscene> needed = needed();
        for (String name : inbox.whole()) {
            Cutscene cutscene = needed.get(name);
            Path mp4 = inbox.files().resolve(name);
            if (cutscene == null) Folders.deleteFile(mp4);
            else take(cutscene, mp4, PcInbox.sum(mp4), SmallerCutscenes.FOUND);
        }
        for (Original file : files(device.choice())) replace(file);
        taken = 0; // (they came the last time)
    }

    /**
     * The second half of that alone, without a PC: a game that was started, or the end of the App, can have come between the last cutscene and its
     * original. For whenever the App comes forward, while nothing is received.
     *
     * @return how many originals went
     */
    public static int giveBack(Device device) throws IOException {
        Path game = device.game();
        if (game == null || !device.choice().fromPc()) return 0;
        int[] gone = {0};
        for (Original file : Cutscenes.ALL) {
            if (!device.choice().fromPc(file.language()) || !replaceable(game, file)) continue;
            device.flush();
            device.unlessGameRuns(() -> {
                if (standIn(device, game, file) && !replaceable(game, file)) gone[0]++;
            });
        }
        return gone[0];
    }

    /** The PC has nothing more to send: what isn't a cutscene by now is of no use. */
    void over() throws IOException {
        inbox.clear();
    }

    boolean wrong() {
        return !refused.isEmpty();
    }

    int taken() {
        return taken;
    }

    /** What came of it, for the Player. @param before how many came before the connection broke off */
    String said(int before) {
        int taken = before + this.taken;
        Cutscenes.Count n = Cutscenes.look(game).count(device.choice()::wantsSmaller);
        List<String> said = new ArrayList<>();
        if (taken > 0) said.add(taken == 1 ? "1 cutscene has come and is checked." : taken + " cutscenes have come and are checked.");
        said.add(n.smaller() == n.all() ? "All " + n.all() + " are here." : n.smaller() + " of " + n.all() + " are here.");
        if (wrong()) {
            said.add("Not taken: " + String.join("; ", refused.subList(0, Math.min(refused.size(), 5))) + (refused.size() > 5 ? "; and " + (refused.size() - 5) + " more" : "") + ".");
        }
        return String.join(" ", said);
    }

    /** What has come of one that isn't whole, for the button that throws it away. */
    public static long bytes(Path game) throws IOException {
        return game == null ? 0 : PcInbox.cutscenes(game).here();
    }

    public static void discard(Path game) throws IOException {
        if (game != null) PcInbox.cutscenes(game).clear();
    }
}
