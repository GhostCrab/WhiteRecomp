// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.mods.ChangeSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The Randomizer's changes to the game's tables, as Upstream's launcher makes them from the same seed and choices
 * (rando.odin): each table from the game's own each time, in the region's main archive. The same seed and choices always give
 * the same game.
 */
public final class Randomizer implements ChangeSource {
    public static final String NAME = "Randomizer";
    /** Upstream's RANDO_VERSION: what a seed gives. A change of a step changes it, and the sets are made again. */
    static final int RULES = 2;

    /** The parts, in the page's order. A new one adds its line here, and its step below. */
    public static final List<RandoPart> PARTS = Collections.unmodifiableList(Arrays.asList(
            CrystariumStats.PART, CrystariumAbilities.PART, CrystariumNodes.PART, CrystariumCosts.PART,
            EnemyStats.HP, EnemyStats.STRENGTH, EnemyStats.MAGIC, StaggerChain.PART,
            ElementalResistances.PART, PhysicalMagicResistances.PART, DebuffResistances.PART));

    /** The steps, in the order they are done in: where two change one table, it matters. */
    private static final List<RandoStep> STEPS = Arrays.asList(
            new CrystariumNodes(), new CrystariumStats(), new CrystariumAbilities(), new CrystariumCosts(),
            new EnemyStats(), new StaggerChain(), new ElementalResistances(), new PhysicalMagicResistances(), new DebuffResistances());

    /** What the Player chose, asked anew each time. */
    public interface Choices {
        RandoChoices get() throws IOException;
    }

    private final Choices choices;

    public Randomizer(Choices choices) {
        this.choices = choices;
    }

    public static RandoPart part(String key) {
        return PARTS.stream().filter(p -> p.key().equals(key)).findFirst().orElse(null);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean wanted() throws IOException {
        return choices.get().any(PARTS);
    }

    @Override
    public String madeFrom() throws IOException {
        return "rules=" + RULES + " " + choices.get().text();
    }

    @Override
    public long bytes() {
        return 8L << 20;
    }

    @Override
    public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
        if (archive.kind() != Archive.Kind.MAIN) return;
        RandoChoices now = choices.get();
        for (GameArchive.Entry entry : read.entries()) {
            String path = entry.path();
            List<RandoStep> steps = new ArrayList<>();
            for (RandoStep step : STEPS) if (step.changes(path, now)) steps.add(step);
            if (steps.isEmpty()) continue;
            changes.change(path, original -> {
                byte[] table = original.read();
                Wpd w = Wpd.open(table);
                if (w == null) return null; // (not a table this reads: left as it is)
                for (RandoStep step : steps) step.apply(w, path, now);
                return table;
            });
        }
    }

    @Override
    public String withoutIt() {
        return "The present saves may belong to the randomized game.";
    }
}
