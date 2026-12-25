// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.RandoPresets;
import io.whiterecomp.android.core.mods.rando.RandoVersions;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.util.function.IntPredicate;

/**
 * The Randomizer as a Mod on the page "Mods": its switch, its seed and its parts, kept in the Mods' own record. What it does
 * to the game is the core's {@code mods/rando/Randomizer}.
 *
 * <p>A game played with it writes Saves of that run alone. So every change of the switch, the seed or a part goes through
 * the {@link Guard}, which first backs up every Save and makes no change if that fails, and while the switch is on the
 * automatic Sync pauses ({@code CloudSync}). A change that changes nothing asks for no Backup.
 *
 * <p>A run begins when it is switched on or gets another seed, and ends when it is switched off or gets another seed. It keeps
 * the rules it began with ({@link RandoVersions}); changing its parts doesn't begin another.
 */
public final class RandomizerMod implements Mod {
    /** In the Mods' own record. */
    static final String KEY = "randomizer", RULES_KEY = "randomizer.rules";

    /** A change that is made once every Save is backed up. */
    public interface Change {
        void make() throws IOException;
    }

    public interface Guard {
        /**
         * Backs up every Save, then makes the change, with no Sync in between. Waits for a Sync under way: not for a thread
         * that draws.
         *
         * @return why the change wasn't made, for the Player; empty when it was
         */
        String backUpThen(Change change) throws IOException;
    }

    private final Mods.Store store;
    private final Guard guard;
    private final int newest;
    private final IntPredicate has;

    public RandomizerMod(Mods.Store store, Guard guard) {
        this(store, guard, RandoVersions.APP.newest(), RandoVersions.APP::has);
    }

    /** @param newest the rules a run begins with, and {@code has} whether the App can still play by a version */
    RandomizerMod(Mods.Store store, Guard guard, int newest, IntPredicate has) {
        this.store = store;
        this.guard = guard;
        this.newest = newest;
        this.has = has;
    }

    /** What is chosen in that record now. */
    public static RandoChoices choices(Mods.Store store) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        String rules = record.get(RULES_KEY);
        return RandoChoices.parse(record.get(KEY)).withRules(rules == null ? 0 : OptionLines.number(rules));
    }

    /** Whether it is on; also when the record can't be read, since nothing is then to be synced by itself. */
    public static boolean isOn(Mods.Store store) {
        try {
            return choices(store).on();
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    public RandoChoices choices() throws IOException {
        return choices(store);
    }

    /** The same as the page shows it: before anything was chosen, the parts that the first switching on brings. */
    public RandoChoices shown() throws IOException {
        return standardAtFirst(choices());
    }

    private static RandoChoices standardAtFirst(RandoChoices now) {
        return now.untouched() ? RandoPresets.apply(now, RandoPresets.STANDARD) : now;
    }

    @Override
    public String name() {
        return Randomizer.NAME;
    }

    @Override
    public String summary() {
        return "Shuffles enemies, loot and more.";
    }

    @Override
    public boolean on() throws IOException {
        return choices().on();
    }

    /** Whether a run goes on that this App can't make, because it hasn't got its rules. */
    public boolean runsByUnknownRules() throws IOException {
        RandoChoices now = choices();
        return now.on() && !has.test(now.rules());
    }

    /** @return why it wasn't changed; empty when it was, or was so already */
    public String setOn(boolean on) throws IOException {
        if (choices().on() == on) return "";
        return guard.backUpThen(() -> {
            RandoChoices now = choices();
            if (on && now.seed() == 0) now = now.withSeed(RandoChoices.newSeed());
            if (on) now = standardAtFirst(now);
            write(now.withSwitch(on).withRules(on ? newest : 0));
        });
    }

    /**
     * Switched off once {@code first} is done, both behind the same Backup: the automatic Sync's switch, so that no moment has the
     * Randomizer off and the Sync still on, in which the randomized Saves would go to Steam.
     *
     * @return why neither was done; empty when both were
     */
    public String switchOffAfter(Change first) throws IOException {
        return guard.backUpThen(() -> {
            first.make();
            write(choices().withSwitch(false).withRules(0));
        });
    }

    /** Another seed is another run. */
    public String setSeed(int seed) throws IOException {
        if (seed == 0 || choices().seed() == seed) return "";
        return guard.backUpThen(() -> {
            RandoChoices now = choices().withSeed(seed);
            write(now.withRules(now.on() ? newest : 0));
        });
    }

    /** @param strength counted from 0; -1 for off */
    public String setPart(RandoPart part, int strength) throws IOException {
        if (shown().strength(part) == strength) return "";
        return guard.backUpThen(() -> write(shown().withPart(part, strength)));
    }

    /** One of {@link RandoPresets#NAMES}. */
    public String setPreset(String name) throws IOException {
        if (!RandoPresets.NAMES.contains(name) || RandoPresets.of(choices()).equals(name)) return "";
        return guard.backUpThen(() -> write(RandoPresets.apply(choices(), name)));
    }

    /** The run begins anew by the newest rules, with the same seed and parts: what the Player chooses for one that can't be made. */
    public String startOver() throws IOException {
        if (!runsByUnknownRules()) return "";
        return guard.backUpThen(() -> write(choices().withRules(newest)));
    }

    private void write(RandoChoices choices) throws IOException {
        Mods.change(store, record -> {
            record.set(KEY, choices.text());
            if (choices.notedRules() == 0) record.remove(RULES_KEY);
            else record.set(RULES_KEY, Integer.toString(choices.notedRules()));
        });
    }
}
