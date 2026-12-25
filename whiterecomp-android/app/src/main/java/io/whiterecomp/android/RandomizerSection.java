// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.rando.MovedList;
import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.RandoPresets;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * The Randomizer's pages, over the core's RandomizerMod. The first has what a Player needs to start: the switch, the seed and the
 * ready-made choice, and a row for each group of parts, behind which the parts are. The switch asks first, both ways, with the focus on
 * leaving it as it is: on, it says to begin a new game; off, what becomes of the saves made with it. Every change backs up the saves
 * first, on a thread of its own; a press meanwhile does nothing. Behind a question is the list of what moved where (the core's
 * MovedList), a file of the changed set, read away from the screen's thread: in its sections, or the lines with a word.
 */
final class RandomizerSection implements ModSection {
    private static final String USE = "Use this mod", SEED = "Seed", NEW = "New seed", TYPE = "Type one in", COPY = "Copy it",
            READY = "Ready-made choice", MOVED = "What moved where", OVER = "Start the run over", FIND = "Find a word", SHARE = "Share the list";
    private static final int DIGITS = 8;
    /** Under a group's name: what its parts are about. */
    private static final Map<String, String> GROUPS = Map.of("Crystarium", "Stats, abilities, nodes and CP costs.",
            "Enemies", "Their numbers, resistances and drops.", "Battles", "Who you meet, and shrouds.",
            "Treasures and shops", "What you find and buy, and prices.", "Equipment", "Stats, passives, effects and levels.");
    /** Under a strength that is no number, by the part's key and the strength's place. */
    private static final Map<String, List<String>> STRENGTHS = Map.of(
            "elements", List.of("An enemy's own ones move to other elements.", "Drawn anew. One element always hurts."),
            "physmag", List.of("An enemy's own two trade places.", "Drawn anew, but never immune to both."),
            "debuffs", List.of("An enemy's own ones trade places.", "Drawn anew."),
            "treasures", List.of("Other things in them.", "Other things, and how many."));
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "randomizer"));
    private static volatile boolean busy;

    /** A change was pressed and isn't over: set on the screen's thread, before the worker begins it. */
    static boolean busy() {
        return busy;
    }
    /** The pages shown last, which a change that ends draws anew: the Player may have left and come back meanwhile. */
    private static RandomizerSection shown;

    private final Activity activity;
    private final RandomizerMod mod;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout pane;
    private PageStack pages;
    private List<View> rows = new ArrayList<>(); // (of the page that is shown, from top to bottom)
    private String said = ""; // (why the last press changed nothing, or what it did; over its row)
    private String saidOf = "";
    private boolean saidSeen; // (it was on the screen: going back takes it away)
    private View top; // (the first view of a page with choices: attached while that is what the pane shows)
    private MovedList moved; // (the list as it was read last; null: it is to be read)
    private String movedText = "";
    private String word = ""; // (looked for last in the list)

    RandomizerSection(Activity activity, RandomizerMod mod) {
        this.activity = activity;
        this.mod = mod;
    }

    @Override
    public Mod mod() {
        return mod;
    }

    @Override
    public String state() throws IOException {
        RandoChoices now = mod.choices();
        return now.on() ? "On: " + now.seedText() : "Off";
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        shown = this;
        said = "";
        moved = null;
        pages = new PageStack(pane, this::first);
    }

    @Override
    public boolean back() {
        if (saidSeen) said = "";
        return pages.back();
    }

    // ---- the pages

    /** What is chosen now; null when it can't be read, which the page says then. */
    private RandoChoices begin(String title, String about) {
        pane.removeAllViews();
        rows = new ArrayList<>();
        top = Ui.below(pane, Ui.heading(activity, title), 0);
        if (!about.isEmpty()) Ui.below(pane, Ui.body(activity, about), 6);
        // (one line that says one or the other: a Backup is over in a moment, and nothing should jump for that)
        Ui.below(pane, Ui.body(activity, busy ? "Backing up your saves\u2026" : ModsPane.NEXT_START), 4);
        try {
            return mod.shown();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Randomizer can't be read", e);
            Ui.below(pane, Ui.warning(activity, ModsPane.UNREADABLE), 8);
            return null;
        }
    }

    private void end(String focus) {
        Ui.chain(rows);
        View to = rows.isEmpty() ? null : rows.get(0);
        for (View row : rows) if (focus.equals(row.getTag())) to = row;
        if (to != null) to.requestFocus();
    }

    /** @param lit its value is in the next game */
    private void row(String name, String note, String value, boolean lit, int icon, Runnable onPress) {
        sayOver(pane, name);
        LinearLayout row = Ui.row(activity, name, note, value, onPress);
        if (!lit) Ui.quiet(row);
        if (icon != 0) Ui.leads(row, icon);
        add(name, row, rows.isEmpty() ? 12 : 8);
    }

    private void sayOver(LinearLayout into, String name) {
        if (said.isEmpty() || !saidOf.equals(name)) return;
        Ui.below(into, Ui.warning(activity, said), 10);
        saidSeen = true;
    }

    private void add(String name, View control, int gap) {
        control.setTag(name);
        Ui.below(pane, control, gap);
        rows.add(control);
    }

    private void first(String focus) {
        RandoChoices now = begin(mod.name(), mod.summary());
        if (now == null) return;
        boolean unknown = false;
        try {
            unknown = mod.runsByUnknownRules();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Randomizer can't be read", e);
        }
        if (now.on() && SaveSync.of(activity).on()) Ui.below(pane, Ui.body(activity, "The automatic sync with Steam is paused while it is on."), 4);
        if (unknown) {
            LinearLayout box = Ui.below(pane, Ui.inset(activity), 12);
            Ui.below(box, Ui.warning(activity, "This run can't be made any more"), 0);
            Ui.below(box, Ui.body(activity, "It began with rules that this version of WhiteRecomp doesn't have. Start it over with the same seed and choices, which makes"
                    + " another game, or switch the Randomizer off."), 4);
            sayOver(box, OVER);
            View over = Ui.control(activity, 0, OVER, Ui.Kind.TONAL, this::askOver);
            over.setTag(OVER);
            Ui.below(box, over, 12);
            rows.add(over);
        }
        row(USE, now.on() ? "Begin a new game with it on the title." : "For a new game. Your saves are backed up first.", now.on() ? "On" : "Off", now.on(), 0,
                () -> askSwitch(now.on()));
        row(SEED, "Share it to play the same game.", now.seed() == 0 ? "None yet" : now.seedText(), now.on(), R.drawable.ic_chevron,
                () -> pages.open(SEED, this::seed));
        if (now.on() && !unknown) row(MOVED, "A list to look things up in. It spoils.", "", true, R.drawable.ic_chevron, this::askForList);
        Ui.below(pane, Ui.section(activity, "What it shuffles"), 18);
        row(READY, "Sets all the parts at once.", RandoPresets.of(now), now.on(), R.drawable.ic_chevron, () -> pages.open(READY, this::presets));
        for (String group : Randomizer.PARTS.stream().map(RandoPart::group).distinct().collect(Collectors.toList())) {
            List<RandoPart> parts = parts(group);
            if (parts.size() == 1) {
                part(parts.get(0), now);
                continue;
            }
            long chosen = parts.stream().filter(now::has).count();
            String value = chosen == 0 ? "Off" : chosen == parts.size() ? "All " + chosen : chosen + " of " + parts.size();
            row(group, GROUPS.getOrDefault(group, ""), value, now.on() && chosen > 0, R.drawable.ic_chevron, () -> pages.open(group, f -> group(group, f)));
        }
        end(focus);
    }

    private static List<RandoPart> parts(String group) {
        return Randomizer.PARTS.stream().filter(part -> part.group().equals(group)).collect(Collectors.toList());
    }

    private void group(String group, String focus) {
        RandoChoices now = begin(group, "");
        if (now == null) return;
        for (RandoPart part : parts(group)) part(part, now);
        end(focus);
    }

    private void part(RandoPart part, RandoChoices now) {
        int strength = now.strength(part);
        String value = strength < 0 ? "Off" : part.strengths().isEmpty() ? "On" : part.strengths().get(strength);
        boolean list = !part.strengths().isEmpty();
        row(part.name(), part.tip(), value, now.on() && strength >= 0, list ? R.drawable.ic_chevron : 0,
                () -> {
                    if (list) pages.open(part.name(), focus -> strengths(part));
                    else change(part.name(), () -> mod.setPart(part, strength < 0 ? 0 : -1));
                });
    }

    private void strengths(RandoPart part) {
        int now;
        try {
            now = mod.shown().strength(part);
        } catch (IOException e) {
            pages.back(); // (which says so)
            return;
        }
        boolean numbers = part.strengths().get(0).startsWith("\u00b1");
        List<PickList.Choice> choices = new ArrayList<>();
        choices.add(new PickList.Choice("Off", ""));
        for (int i = 0; i < part.strengths().size(); i++) {
            choices.add(new PickList.Choice(part.strengths().get(i), numbers ? "" : STRENGTHS.get(part.key()).get(i)));
        }
        PickList.show(activity, pane, part.name(), part.tip() + (numbers ? " Each one changes by up to this much." : ""), choices, now + 1, place -> {
            pages.back();
            change(part.name(), () -> mod.setPart(part, place - 1));
        });
    }

    private void presets(String focus) {
        String now;
        try {
            now = RandoPresets.of(mod.shown());
        } catch (IOException e) {
            pages.back(); // (which says so)
            return;
        }
        List<PickList.Choice> choices = new ArrayList<>();
        boolean custom = now.equals(RandoPresets.CUSTOM);
        if (custom) choices.add(new PickList.Choice(RandoPresets.CUSTOM, "The parts as you set them."));
        int picked = 0;
        for (String name : RandoPresets.NAMES) {
            if (name.equals(now)) picked = choices.size();
            choices.add(new PickList.Choice(name.equals(RandoPresets.STANDARD) ? name + " (default)" : name, RandoPresets.note(name)));
        }
        PickList.show(activity, pane, READY, "", choices, picked, place -> {
            pages.back();
            if (!custom || place > 0) change(READY, () -> mod.setPreset(RandoPresets.NAMES.get(custom ? place - 1 : place)));
        });
    }

    // ---- the seed

    private void seed(String focus) {
        RandoChoices now = begin(SEED, "");
        if (now == null) return;
        Ui.below(pane, digits(now.seed() == 0 ? "None yet" : now.seedText()), 14);
        Ui.below(pane, Ui.body(activity, now.seed() == 0 ? "You get one when you switch the Randomizer on."
                : "Give it to a friend who makes the same choices, and you both play the same game."), 4);
        row(NEW, "Another game with the same choices.", "", true, 0, () -> another(NEW, RandoChoices.newSeed()));
        row(TYPE, "A friend's, or one you wrote down.", "", true, R.drawable.ic_chevron, () -> pages.open(TYPE, f -> type()));
        if (now.seed() != 0) row(COPY, "To paste it into a message.", "", true, 0, () -> {
            activity.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Randomizer seed", now.seedText()));
            say(COPY, "Copied: " + now.seedText());
        });
        end(focus);
    }

    private TextView digits(String text) {
        TextView digits = Ui.text(activity, text, 28, R.color.text, 700);
        digits.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        return digits;
    }

    /** Sixteen keys of its own: Android's keyboard can't be worked by a controller everywhere. */
    private void type() {
        pane.removeAllViews();
        rows = new ArrayList<>();
        Ui.below(pane, Ui.heading(activity, "Type a seed"), 0);
        StringBuilder typed = new StringBuilder();
        TextView shown = Ui.below(pane, digits(""), 10);
        TextView about = Ui.below(pane, Ui.body(activity, ""), 2);
        Runnable show = () -> {
            StringBuilder text = new StringBuilder(typed);
            while (text.length() < DIGITS) text.append('\u00b7');
            shown.setText(text);
            shown.setContentDescription(typed.length() == 0 ? "Nothing typed yet" : typed);
            about.setText("Up to eight characters. A shorter one gets zeros in front.");
        };
        show.run();
        List<List<View>> lines = new ArrayList<>();
        for (int first = 0; first < 16; first += 8) {
            List<View> keys = new ArrayList<>();
            for (int i = first; i < first + 8; i++) {
                String key = Integer.toHexString(i).toUpperCase(Locale.ROOT);
                View control = Ui.control(activity, 0, key, Ui.Kind.TONAL, () -> {
                    if (typed.length() < DIGITS) typed.append(key);
                    show.run();
                });
                control.setPadding(0, 0, 0, 0);
                keys.add(control);
            }
            lines.add(keys);
        }
        lines.add(List.of(Ui.control(activity, 0, "Delete", Ui.Kind.TONAL, () -> {
            if (typed.length() > 0) typed.setLength(typed.length() - 1);
            show.run();
        }), Ui.control(activity, 0, "Paste", Ui.Kind.TONAL, () -> {
            int seed = RandoChoices.seed(clipboard());
            if (seed != 0) {
                typed.setLength(0);
                typed.append(RandoChoices.none().withSeed(seed).seedText());
            }
            show.run();
            if (seed == 0) about.setText("What was copied last is no seed.");
        }), Ui.control(activity, 0, "Use it", Ui.Kind.TONAL, () -> {
            int seed = RandoChoices.seed(typed.toString());
            if (seed == 0) {
                about.setText("Type at least one character that isn't 0.");
                return;
            }
            pages.back();
            another(TYPE, seed);
        })));
        for (List<View> line : lines) {
            LinearLayout across = new LinearLayout(activity);
            across.setGravity(Gravity.CENTER_VERTICAL);
            for (View key : line) {
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                at.leftMargin = across.getChildCount() == 0 ? 0 : Ui.dp(activity, 6);
                across.addView(key, at);
            }
            Ui.below(pane, across, lines.indexOf(line) == 0 ? 14 : 6);
        }
        lines.get(0).get(0).requestFocus();
    }

    private String clipboard() {
        ClipData copied = activity.getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence text = copied == null || copied.getItemCount() == 0 ? null : copied.getItemAt(0).coerceToText(activity);
        return text == null ? "" : text.toString();
    }

    // ---- what is asked before

    /** Another seed is another run: asked about while one goes on. */
    private void another(String row, int seed) {
        boolean on = false;
        try {
            on = mod.choices().on();
        } catch (IOException e) { // (the change says so)
            Log.w(LauncherActivity.TAG, "the Randomizer can't be read", e);
        }
        if (!on) change(row, () -> mod.setSeed(seed));
        else ConfirmDialog.showUnasked(activity, "Change to another seed?", "It makes another game, which the saves of your randomized game don't fit. Begin a new game with it."
                + " All your saves are backed up first.", "Change", "Cancel", () -> change(row, () -> mod.setSeed(seed)));
    }

    private void askOver() {
        ConfirmDialog.showUnasked(activity, OVER + "?", "It makes another game, which the saves of your randomized game don't fit. Begin a new game with it."
                + " All your saves are backed up first.", "Start over", "Cancel", () -> change(OVER, mod::startOver));
    }

    /** Asked both ways: a second press of A on the row that opened this page would switch it otherwise. */
    private void askSwitch(boolean on) {
        if (busy) return;
        CloudSync sync = SaveSync.of(activity);
        if (!on) {
            ConfirmDialog.showUnasked(activity, "Switch the Randomizer on?", "Begin a new game with it: the saves you have now don't fit it. They are all backed up first."
                    + (sync.on() ? "\n\nThe automatic sync with Steam pauses until you switch the Randomizer off." : ""), "Switch on", "Cancel", () -> change(USE, () -> mod.setOn(true)));
            return;
        }
        String normal = "For your normal game, load an older save. All your saves are backed up first";
        ConfirmDialog.Choice off = new ConfirmDialog.Choice("Switch off", () -> change(USE, () -> mod.setOn(false)));
        if (!sync.on()) {
            ConfirmDialog.showUnasked(activity, "Switch the Randomizer off?", normal + ".", "Cancel", List.of(off));
            return;
        }
        ConfirmDialog.showUnasked(activity, "Switch the Randomizer off?", "The automatic sync then starts again, and your randomized saves go to Steam and to your PC."
                + " \u201cSwitch both off\u201d keeps them here, until you switch the sync on again on the Saves page.\n\n" + normal + ", and so is what is replaced on Steam.",
                "Cancel", List.of(off, new ConfirmDialog.Choice("Switch both off", () -> change(USE, () -> mod.switchOffAfter(sync::switchOff)))));
    }

    // ---- the list of what moved where

    private void askForList() {
        ConfirmDialog.showUnasked(activity, "Look at what moved where?", "The list says where everything is in your game, and spoils it.", "Show the list", "Cancel", this::readList);
    }

    /** The list is a file of the set: read on the worker's thread, and only from a set that is as it would be made now. */
    private void readList() {
        said = "";
        moved = null;
        pages.open(MOVED, focus -> {
            if (moved != null) {
                sections(focus);
                return;
            }
            pane.removeAllViews();
            Ui.below(pane, Ui.heading(activity, MOVED), 0);
            TextView waiting = Ui.below(pane, Ui.body(activity, "Reading the list\u2026"), 6);
            WORKER.execute(() -> {
                String list = null;
                try {
                    ModFiles files = ModWork.files(activity);
                    if (files != null && files.state(Collections.emptySet()) == ModFiles.State.CURRENT) {
                        Path file = files.set().resolve(Randomizer.LIST);
                        if (Files.isRegularFile(file)) list = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                    }
                } catch (IOException | RuntimeException e) {
                    Log.w(LauncherActivity.TAG, "the Randomizer's list can't be read", e);
                }
                String text = list;
                MovedList read = list == null ? null : new MovedList(list);
                handler.post(() -> {
                    if (!waiting.isAttachedToWindow()) return;
                    moved = read;
                    movedText = text;
                    if (read == null) waiting.setText("There is no list yet. It is made with your changes, in a moment or when you press Play. Come back then.");
                    else sections(focus);
                });
            });
        });
    }

    private void sections(String focus) {
        pane.removeAllViews();
        rows = new ArrayList<>();
        Ui.below(pane, Ui.heading(activity, MOVED), 0);
        Ui.below(pane, Ui.body(activity, "Things and places have the game's own short names, such as it_potion."), 6);
        row(FIND, "In all of the list at once.", "", true, R.drawable.ic_chevron, this::ask);
        for (MovedList.Section section : moved.sections()) {
            row(section.name(), "", lines(section.lines().size()), false, R.drawable.ic_chevron,
                    () -> pages.open(section.name(), f -> lines(section.name(), section.legend().isEmpty() ? "" : "Each line: " + section.legend() + ".", section.text())));
        }
        sayOver(pane, SHARE);
        add(SHARE, Ui.control(activity, 0, SHARE, Ui.Kind.TONAL, () -> LogShare.shareList(activity, movedText, why -> say(SHARE, why))), 14);
        end(focus);
    }

    private static String lines(int count) {
        return String.format(Locale.US, count == 1 ? "%,d line" : "%,d lines", count);
    }

    private void ask() {
        ConfirmDialog.ask(activity, FIND, "Part of a name is enough, such as potion.", "Find", word, 40, typed -> {
            word = typed.trim();
            if (word.isEmpty()) return;
            List<MovedList.Section> found = moved.find(word);
            int count = found.stream().mapToInt(section -> section.lines().size()).sum();
            String all = found.stream().map(section -> section.name() + "\n" + section.text()).collect(Collectors.joining("\n\n"));
            pages.open(FIND, f -> lines("\u201c" + word + "\u201d", count == 0 ? "Nothing in the list has that in its name." : lines(count), all));
        });
    }

    /** A part of the list, in a box that the D-pad scrolls, as high as the handhelds' screens let it be whole. */
    private void lines(String heading, String about, String text) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, heading), 0);
        if (!about.isEmpty()) Ui.below(pane, Ui.body(activity, about), 6);
        if (text.isEmpty()) return;
        ScrollView box = Ui.log(activity, text, heading);
        box.post(() -> box.scrollTo(0, 0)); // (the box opens at its end by itself)
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 250));
        size.topMargin = Ui.dp(activity, 10);
        pane.addView(box, size);
        box.requestFocus();
    }

    // ---- a change

    private void say(String row, String what) {
        saying(row, what);
        pages.drawAnew();
    }

    private void saying(String row, String what) {
        said = what;
        saidOf = row;
        saidSeen = false;
    }

    /** A change ended: a page with choices is drawn anew if the pane still shows it, and not the list of Mods, a list of its own or a seed half typed. */
    private void changed(String row, String what) {
        saying(row, what);
        if (top != null && top.isAttachedToWindow()) pages.drawAnew();
    }

    private interface Change {
        String make() throws IOException;
    }

    /** Backs up and changes, away from the screen's thread. */
    private void change(String row, Change change) {
        if (busy) return;
        busy = true;
        say(row, "");
        WORKER.execute(() -> {
            String why;
            try {
                why = change.make();
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "the Randomizer can't be changed", e);
                why = "Not changed: the choice can't be saved now. Is the device's storage full?";
            }
            String ended = why;
            handler.post(() -> {
                busy = false;
                ModWork.look(activity);
                if (shown != null) shown.changed(row, ended);
            });
        });
    }
}
