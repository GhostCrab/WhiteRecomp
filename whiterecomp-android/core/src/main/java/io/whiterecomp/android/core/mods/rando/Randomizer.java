// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.mods.ChangeSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Randomizer's changes to the game's tables, as Upstream's launcher makes them from the same seed and choices
 * (rando.odin): each table from the game's own each time, in the region's main archive, and with Music and Encounters entries
 * that point at other entries' data. The same seed and choices always give the same game. It also writes the list of what moved
 * where into the set, byte for byte as Upstream's spoiler log; the list is the first region's, the other has the same.
 *
 * <p>A run keeps the rules it began with ({@link RandoVersions}); one whose rules this App hasn't got isn't made at all.
 */
public final class Randomizer implements ChangeSource {
    public static final String NAME = "Randomizer";
    /** The list of what moved where, in the set. */
    public static final String LIST = "randomizer_spoiler.txt";

    /** The parts, in the page's order, which is Upstream's. A new one adds its line here, and its step below. */
    public static final List<RandoPart> PARTS = Collections.unmodifiableList(Arrays.asList(
            CrystariumStats.PART, CrystariumAbilities.PART, CrystariumNodes.PART, CrystariumCosts.PART,
            EnemyStats.HP, EnemyStats.STRENGTH, EnemyStats.MAGIC, StaggerChain.PART,
            ElementalResistances.PART, PhysicalMagicResistances.PART, DebuffResistances.PART,
            EnemyDrops.PART, BattleShrouds.PART, Encounters.PART, Treasures.PART, Shops.ITEMS, Shops.PASSES, Prices.PART,
            EquipmentStats.PART, UpgradeExp.PART, WeaponPassives.PART, AccessoryEffects.PART, SynthesisGroups.PART, Music.PART));

    /** The steps on tables, in the order they are done in: where two change one table, it matters. */
    static final List<RandoStep> STEPS = Collections.unmodifiableList(Arrays.asList(
            new CrystariumNodes(), new CrystariumStats(), new CrystariumAbilities(), new CrystariumCosts(),
            new EnemyStats(), new StaggerChain(), new ElementalResistances(), new PhysicalMagicResistances(), new DebuffResistances(),
            new EnemyDrops(), new ResistanceList(), new BattleShrouds(), new Treasures(), new Shops(),
            new Prices(), new SynthesisGroups(), new EquipmentStats(), new UpgradeExp(), new WeaponPassives(), new AccessoryEffects()));

    /** Those that point entries at others, in the order the list has them. */
    static final List<RandoRemap> REMAPS = Collections.unmodifiableList(Arrays.asList(new Music(), new Encounters()));

    /** What the Player chose, asked anew each time. */
    public interface Choices {
        RandoChoices get() throws IOException;
    }

    private final Choices choices;
    private final RandoVersions versions;
    private StringBuilder moved = new StringBuilder();

    public Randomizer(Choices choices) {
        this(choices, RandoVersions.APP);
    }

    Randomizer(Choices choices, RandoVersions versions) {
        this.choices = choices;
        this.versions = versions;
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
        RandoChoices now = choices.get();
        return "rules=" + now.rules() + " " + now.text();
    }

    @Override
    public long bytes() {
        return 8L << 20;
    }

    @Override
    public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
        if (archive.kind() != Archive.Kind.MAIN) return;
        RandoChoices now = choices.get();
        RandoVersions.Rules rules = versions.rules(now.rules());
        if (rules == null) {
            throw new IllegalStateException("this run was begun with rules that this version of WhiteRecomp doesn't have. Start it over on the Randomizer's page, or switch it off");
        }
        StringBuilder list = new StringBuilder();
        if (archive.region().equals("u")) moved = list;
        remaps(rules, now, read, list, changes);
        for (GameArchive.Entry entry : read.entries()) {
            String path = entry.path();
            List<RandoStep> steps = new ArrayList<>();
            for (RandoStep step : rules.steps) if (step.changes(path, now)) steps.add(step);
            if (steps.isEmpty()) continue;
            changes.change(path, original -> {
                byte[] table = original.read();
                Wpd w = Wpd.open(table);
                if (w == null) return null; // (not a table this reads: left as it is)
                for (RandoStep step : steps) step.apply(w, path, now, list);
                return table;
            });
        }
    }

    private static void remaps(RandoVersions.Rules rules, RandoChoices now, GameArchive read, StringBuilder list, Changes changes)
            throws IOException {
        if (rules.remaps.stream().noneMatch(r -> r.wanted(now))) return;
        Map<String, GameArchive.Entry> entries = new LinkedHashMap<>();
        for (GameArchive.Entry entry : read.entries()) entries.put(entry.path(), entry);
        RandoRemap.Entries of = new RandoRemap.Entries() {
            @Override
            public Set<String> paths() {
                return entries.keySet();
            }

            @Override
            public Wpd table(String path) throws IOException {
                GameArchive.Entry entry = entries.get(path);
                return entry == null ? null : Wpd.open(read.read(entry));
            }
        };
        Map<String, String> points = new LinkedHashMap<>();
        for (RandoRemap remap : rules.remaps) if (remap.wanted(now)) remap.remap(of, now, points, list);
        points.forEach(changes::point);
    }

    /** The list of what moved where, under a head that names the seed and the parts. */
    @Override
    public Map<String, byte[]> files() throws IOException {
        RandoChoices now = choices.get();
        StringBuilder head = new StringBuilder("WhiteRecomp randomizer ").append(now.rules()).append(": seed ").append(now.seedText()).append('\n');
        for (RandoPart part : PARTS) {
            if (!now.has(part)) continue;
            head.append(part.name()).append(": ").append(part.strengths().isEmpty() ? "On" : part.strengths().get(now.strength(part))).append('\n');
        }
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        byte[] top = head.toString().getBytes(StandardCharsets.UTF_8);
        byte[] rest = moved.toString().getBytes(StandardCharsets.ISO_8859_1); // (the tables' own bytes, as they are)
        file.write(top, 0, top.length);
        file.write(rest, 0, rest.length);
        return Collections.singletonMap(LIST, file.toByteArray());
    }

    @Override
    public String withoutIt() {
        return "If you have begun a randomized game, don't go on in its saves without the Randomizer.";
    }
}
