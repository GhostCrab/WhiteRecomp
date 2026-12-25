// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;

/**
 * The Randomizer as a Mod on the page "Mods": its switch, its seed and its parts, kept in the Mods' own record. What it does
 * to the game is the core's {@code mods/rando/Randomizer}.
 *
 * <p>A game played with it writes Saves of that run alone. So every change of the switch, the seed or a part goes through
 * the {@link Guard}, which first backs up every Save and makes no change if that fails, and while the switch is on the
 * automatic Sync pauses ({@code CloudSync}). A change that changes nothing asks for no Backup.
 */
public final class RandomizerMod implements Mod {
    /** In the Mods' own record. */
    static final String KEY = "randomizer";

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

    /** The parts and strengths of a Randomizer switched on for the first time: Upstream's choice "Standard", as far as it goes. */
    private static final String[] FIRST = {"stats=1", "abilities=1", "cp=1", "enemyhp=2", "enemystr=2", "enemymag=2", "stagger=2",
            "elements=1", "physmag=1", "debuffs=1"};

    private final Mods.Store store;
    private final Guard guard;

    public RandomizerMod(Mods.Store store, Guard guard) {
        this.store = store;
        this.guard = guard;
    }

    /** What is chosen in that record now. */
    public static RandoChoices choices(Mods.Store store) throws IOException {
        return RandoChoices.parse(new RuntimeConfig(store.read()).get(KEY));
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

    @Override
    public String name() {
        return Randomizer.NAME;
    }

    @Override
    public String summary() {
        return "Shuffles the Crystarium and the enemies from a seed: the same seed gives the same game.";
    }

    @Override
    public boolean on() throws IOException {
        return choices().on();
    }

    /** @return why it wasn't changed; empty when it was, or was so already */
    public String setOn(boolean on) throws IOException {
        if (choices().on() == on) return "";
        return guard.backUpThen(() -> {
            RandoChoices now = choices();
            if (on && now.seed() == 0) now = now.withSeed(RandoChoices.newSeed());
            if (on && now.untouched()) now = first(now);
            write(now.withSwitch(on));
        });
    }

    public String setSeed(int seed) throws IOException {
        if (seed == 0 || choices().seed() == seed) return "";
        return guard.backUpThen(() -> write(choices().withSeed(seed)));
    }

    /** @param strength counted from 0; -1 for off */
    public String setPart(RandoPart part, int strength) throws IOException {
        if (choices().strength(part) == strength) return "";
        return guard.backUpThen(() -> write(choices().withPart(part, strength)));
    }

    private static RandoChoices first(RandoChoices none) {
        RandoChoices now = none;
        for (String chosen : FIRST) {
            String[] parts = chosen.split("=");
            now = now.withPart(Randomizer.part(parts[0]), Integer.parseInt(parts[1]) - 1);
        }
        return now;
    }

    private void write(RandoChoices choices) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        record.set(KEY, choices.text());
        store.write(record.text());
    }
}
