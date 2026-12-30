// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.ButtonIcons;
import io.whiterecomp.android.core.HardMode;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModelsMod;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.Translations;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Settings' Mods tab, over the core's Mods: a row for each Mod, in groups by what it asks of the Player, and behind it that Mod's own
 * page (ModSection), from which B comes back to the list. What is going on or went wrong stands above the rows. Each time the list is
 * shown it is read anew.
 */
final class ModsPane implements TabbedPage.Content {
    /** When a change counts: every page of a Mod says it in these words, as the Options do. */
    static final String NEXT_START = "A change applies the next time the game starts.";
    static final String UNREADABLE = "It can't be read now: this device's storage can't be reached.";

    private static final String ADD = "Add a mod", CANCEL = "Cancel";
    private static final String FROM_A_PC = "For the mods made on your PC: HD Textures, HD Models+ and Body Sculpting.";

    private final Activity activity;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private PaneScroll scroll;
    private ModSection open; // (the Mod whose page is shown; null: the list)
    private List<View> controls = new ArrayList<>(); // (the list's, from top to bottom, each tagged with its name)
    private Mod receivesFor; // (the Mod whose page "Receive from a PC" was opened from; null: the list)
    private int listScroll; // (how far down the list was when a Mod was opened from it)

    ModsPane(Activity activity, RuntimeConfigFile file, ModAdding adding) {
        this.activity = activity;
        this.file = file;
        this.adding = adding;
    }

    /** An import began: the list is drawn anew, if this page is shown. */
    void changed() {
        if (pane == null || !pane.isAttachedToWindow()) return;
        open = null; // (the list shows how far it is)
        receivesFor = null;
        showList(pane.findFocus() == null ? null : ""); // (the first row: how far it is stands above that)
        scroll.to(0);
    }

    /** The App's part for one of the core's Mods: a new Mod adds its line here (and in the core's Mods.of). */
    private ModSection section(Mod mod) {
        if (mod instanceof HardMode) return new HardModeSection(activity, (HardMode) mod);
        if (mod instanceof RandomizerMod) return new RandomizerSection(activity, (RandomizerMod) mod);
        if (mod instanceof ButtonIcons) return new ButtonIconsSection(activity, (ButtonIcons) mod, file, adding);
        if (mod instanceof Translations) return new TranslationSection(activity, (Translations) mod, file, adding);
        if (mod instanceof HdTextures) return new HdTexturesSection(activity, (HdTextures) mod, file, adding, () -> receiveFrom(mod));
        if (mod instanceof ModelsMod) return new ModelsSection(activity, (ModelsMod) mod, file, adding, () -> receiveFrom(mod));
        if (mod instanceof ImportedMod) return new ImportedModSection(activity, (ImportedMod) mod, file, adding);
        throw new IllegalStateException("no page for " + mod.name());
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        open = null;
        receivesFor = null;
        ImportService.forgetSeen();
        DeviceMods.sweep(activity);
        showList(null);
    }

    @Override
    public boolean back() {
        if (open == null) return false;
        if (open.back()) return true;
        Mod from = open.mod();
        if (from == null && receivesFor != null) { // (back from "Receive from a PC" to the page it was opened from)
            open = section(receivesFor);
            receivesFor = null;
            pane.removeAllViews();
            pane.setTag(open);
            open.show(pane);
            if (open instanceof ImportedModSection) ((ImportedModSection) open).page(ReceiveSection.NAME);
            return true;
        }
        open = null;
        showList(from == null ? ReceiveSection.NAME : from.name()); // (null: the page "Receive from a PC")
        scroll.to(listScroll);
        return true;
    }

    /** @param focus the control that gets the controller's focus, by its name ({@link #named}); null: the one that has it, if any */
    private void showList(String focus) {
        View had = pane.findFocus();
        String wanted = focus != null || had == null ? focus : String.valueOf(had.getTag());
        pane.removeAllViews();
        pane.setTag(null);
        controls = new ArrayList<>();
        ImportService.Status adding = ImportService.status();
        ModService.Status making = ModService.status();
        head(adding.running());
        TextView line = Ui.below(pane, Ui.body(activity, making.running() ? making(making) : NEXT_START), 4);
        if (making.running()) {
            // (it takes this line's place: most often it is over in a second, and nothing should jump for that)
            Ui.keepUpToDate(line, () -> {
                ModService.Status now = ModService.status();
                return now.running() ? making(now) : null;
            }, () -> {
                if (open == null) showList(null);
            });
        }
        if (adding.running()) progress(adding);
        else if (!adding.said().isEmpty()) notice(adding.said(), adding.wrong());
        ImportService.seen();
        if (!making.running() && !making.problem().isEmpty()) {
            notice((making.mod() == null ? "Your mods" : "The " + making.mod()) + " couldn't be made ready. " + making.problem(), true);
        } else if (notTaken()) notice("When the game last started, it left your mods out. If that happens again, share the logs on the Help page.", true);
        Mods mods = DeviceMods.mods(activity, file);
        for (String missed : missedStillOn(mods)) notice(missedWords(missed), true);
        for (Mod.Group group : Mod.Group.values()) {
            if (mods.in(group).isEmpty()) continue;
            Ui.below(pane, Ui.section(activity, group.label), 16);
            for (Mod mod : mods.in(group)) row(mod);
            if (group == Mod.Group.PC) {
                Ui.below(pane, named(ReceiveSection.NAME, Ui.leads(Ui.row(activity, ReceiveSection.NAME, "Brings these over your network.", "",
                        () -> open(new ReceiveSection(activity, FROM_A_PC))), R.drawable.ic_chevron)), 8);
            }
        }
        Ui.chain(controls);
        focus(wanted);
    }

    /** "Receive from a PC", opened from that Mod's page, to which B goes back then. */
    private void receiveFrom(Mod mod) {
        int list = listScroll;
        open(new ReceiveSection(activity, FROM_A_PC));
        listScroll = list;
        receivesFor = mod;
    }

    /** The page's name, and beside it the way to add a mod, whichever it is. */
    private void head(boolean busy) {
        LinearLayout line = new LinearLayout(activity);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(Ui.dp(activity, 48)); // (the button's, which goes while a mod is added)
        line.addView(Ui.heading(activity, "Mods"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (!busy) line.addView(named(ADD, Ui.control(activity, R.drawable.ic_add, ADD, Ui.Kind.TONAL, adding::ask)));
        Ui.below(pane, line, 0);
    }

    /** A Mod's row: lit where the next game has it, quiet where it doesn't. */
    private void row(Mod mod) {
        ModSection section = section(mod);
        String state;
        boolean on = false;
        try {
            state = ImportService.adding().equals(mod.name()) ? "Being added" : section.state();
            on = mod.on();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be read: " + mod.name(), e);
            state = "Can't be read now";
        }
        LinearLayout row = Ui.leads(Ui.row(activity, mod.name(), mod.summary(), state, () -> open(section)), R.drawable.ic_chevron);
        Ui.below(pane, named(mod.name(), on ? row : Ui.quiet(row)), 8);
    }

    private View named(String name, View control) {
        control.setTag(name);
        controls.add(control);
        return control;
    }

    /** That control, else the first one but for Cancel: a second press of what began the adding must not end it. */
    private void focus(String name) {
        if (name == null) return;
        View to = null;
        for (View control : controls) if (control.getTag().equals(name)) to = control;
        for (View control : controls) if (to == null && !control.getTag().equals(CANCEL)) to = control;
        if (to != null) to.requestFocus();
    }

    /** Something that was done, or didn't work, in a box of its own above the list. */
    private void notice(String text, boolean wrong) {
        LinearLayout box = Ui.below(pane, Ui.inset(activity), 12);
        Ui.below(box, wrong ? Ui.warning(activity, text) : Ui.text(activity, text, 15, R.color.text, 400), 0);
    }

    /** Whether the game that ran last didn't take the changed set of its data, which belongs to no one Mod. The log says why. */
    private boolean notTaken() {
        try {
            return ModWork.taken(activity).problem() != null;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "what the game's log said can't be read", e);
            return false;
        }
    }

    /** Why no Mod's switch or choice can be changed now, as a Mod's page says it; null when it can. */
    static String inTheWay(RuntimeConfigFile file) {
        if (file.gameRuns()) return "Not changed: the game is running. Close it first.";
        if (ModService.status().running()) return "Not changed: your mods are being made ready. Wait for that to end.";
        if (ImportService.changesMods()) return "Not changed: a mod is being added. Wait for it to finish.";
        return null;
    }

    /** The Mods of a folder of their own that the game that ran last didn't take (the core's FolderTaken). */
    static Set<String> missed(Context c) {
        try {
            return ModWork.folderTaken(c).missed();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "what the game's log said can't be read", e);
            return Collections.emptySet();
        }
    }

    /** {@link #missed} without those switched off or removed since. */
    private Set<String> missedStillOn(Mods mods) {
        try {
            List<String> on = new ArrayList<>();
            for (Mod mod : mods.all()) if (mod.on()) on.add(mod.name());
            return ModWork.folderTaken(activity).missed(on);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "what the game's log said can't be read", e);
            return Collections.emptySet();
        }
    }

    static String missedWords(String mod) {
        return "When the game last started, it didn't take " + mod + ". If that happens again, share the logs on the Help page.";
    }

    private static String making(ModService.Status status) {
        return status.paused() ? "Getting your mods ready is paused: the battery is low." : "Getting your mods ready: " + status.percent() + " %";
    }

    /** How far the mod being added is, or that one is being removed. */
    private void progress(ImportService.Status now) {
        LinearLayout box = Ui.below(pane, Ui.inset(activity), 12);
        ProgressMeter meter = new ProgressMeter(box, 0);
        show(meter, now);
        if (!ImportService.removing()) Ui.below(box, named(CANCEL, Ui.control(activity, 0, CANCEL, Ui.Kind.TONAL, ImportService::cancel)), 12);
        follow(meter);
    }

    private static void show(ProgressMeter meter, ImportService.Status now) {
        String mod = ImportService.adding();
        meter.show(ImportService.removing() ? "Removing a mod" : (ImportService.takesCutscenes() ? "Receiving " : "Adding ") + mod, now.total() > 0 ? now.percent() + " %" : "", now.done(), now.total());
        String line = ImportService.waitsForBattery() ? "Paused: the battery is low. It goes on once a charger is plugged in."
                : ImportService.removing() || now.total() == 0 ? "" : ModImport.size(now.done()) + " of " + ModImport.size(now.total()) + ". It goes on with the screen off, too.";
        if (!line.contentEquals(meter.line.getText())) meter.line.setText(line);
    }

    private void follow(ProgressMeter meter) {
        meter.line.postDelayed(() -> {
            if (!meter.line.isAttachedToWindow()) return;
            ImportService.Status now = ImportService.status();
            if (!now.running()) {
                showList(null);
                scroll.to(0); // (how it ended stands there)
                return;
            }
            show(meter, now);
            follow(meter);
        }, 500);
    }

    private void open(ModSection section) {
        listScroll = scroll.now();
        ImportService.forgetSeen(); // (how an import ended is said once)
        open = section;
        pane.removeAllViews();
        pane.setTag(section);
        section.show(pane);
        scroll.to(0);
    }
}
