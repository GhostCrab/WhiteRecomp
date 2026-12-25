// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.GameCombinations;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.Option;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderNeeds;
import io.whiterecomp.android.core.ShaderPack;
import io.whiterecomp.android.core.StorageChoice;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Settings' Shaders tab: a card for the driver in use and for the other one once it has a Shader pack: how many combinations are ready of those known so far, its
 * size, when and for what it was made, "Prepare now", "Rebuild" and "Purge", and what was left out; below them the option "Something that isn't
 * ready". While shaders are being prepared, how far that is (the core's ShaderPack and ShaderPreparation, run by ShaderService).
 */
final class ShadersPane implements TabbedPage.Content {
    private static final int NAMED = 3; // (left-out shaders that are named)

    private final Activity activity;
    private final Runnable changed;
    private final Consumer<LauncherPage> open;
    private String said = ""; // (what a purge or a refusal had to say, until the page is made anew)
    private String focus = ""; // (the control to focus when the page is drawn again)

    /** @param changed called when a preparing began or ended, for the page to be drawn anew */
    ShadersPane(Activity activity, Runnable changed, Consumer<LauncherPage> open) {
        this.activity = activity;
        this.changed = changed;
        this.open = open;
    }

    @Override
    public void show(LinearLayout pane) {
        if (ShaderService.running()) ShaderProgressPart.show(pane, changed);
        else showStanding(pane);
    }

    private void showStanding(LinearLayout pane) {
        Ui.below(pane, Ui.heading(activity, "Shaders"), 0);
        String problem = ShaderService.status().problem();
        // (what went wrong stands in place of what they are for: one thing to read)
        Ui.below(pane, problem.isEmpty() ? Ui.body(activity, "They draw every surface and effect in the game. Those prepared before you play don't pop in late.")
                : Ui.warning(activity, problem), 6);
        File shared = ShaderFiles.shared(activity);
        DeviceStorage storage = new DeviceStorage(activity);
        if (shared == null || GameFiles.look(storage).state() != GameFiles.State.THERE || !GameLibrary.find(new AppFolder(activity.getFilesDir())).isPresent()) {
            Ui.below(pane, Ui.text(activity, "They can be prepared once the game is downloaded and Built.", 15, R.color.text, 600), 14);
            return;
        }
        if (!ShaderFiles.libraryPrepares(activity)) {
            Ui.below(pane, Ui.warning(activity, "This Build is from an older WhiteRecomp. Build again to prepare shaders."), 14);
            Ui.below(pane, Ui.control(activity, R.drawable.ic_build, "Go to Builds", Ui.Kind.PRIMARY, () -> open.accept(LauncherPage.BUILD_NOW)), 16);
            return;
        }
        try {
            showPacks(pane, shared);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "shaders: the lists can't be read", e);
            Ui.below(pane, Ui.warning(activity, "The shader lists can't be read."), 14);
        }
    }

    /** What a driver's card says, gathered on a thread: a disk cache is tens of thousands of files, and the note of a whole game's large. */
    private record Block(String driver, boolean inUse, ShaderPack.Standing standing, boolean listWanted, long size, String about, String earlier, String leftOut) {}

    private void showPacks(LinearLayout pane, File shared) throws IOException {
        if (!said.isEmpty()) Ui.below(pane, Ui.warning(activity, said), 12);
        OptionsTable.ShaderSettings settings = ShaderFiles.settings(activity);
        LinearLayout blocks = Ui.below(pane, Ui.column(activity), 16);
        TextView looking = Ui.below(blocks, Ui.body(activity, "Looking at the packs\u2026"), 0);
        showWait(pane, shared);
        String focused = focus;
        new Thread(() -> {
            try {
                ShaderFiles.takeOver(activity.getApplicationContext());
                List<ShaderList.Combination> needed = ShaderFiles.needed(activity, settings.antiAliasing());
                boolean listWanted = ShaderFiles.listWanted(activity);
                List<Block> found = new ArrayList<>();
                found.add(look(settings.driver(), needed, listWanted, true));
                String other = settings.driver().equals(ShaderPack.TURNIP) ? ShaderPack.SYSTEM : ShaderPack.TURNIP;
                Block second = look(other, needed, listWanted, false);
                if (second.size() > 0) found.add(second);
                activity.runOnUiThread(() -> {
                    blocks.removeView(looking);
                    focus = focused;
                    for (Block block : found) showBlock(pane, blocks, block);
                    focus = "";
                });
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "shaders: the packs can't be looked at", e);
                activity.runOnUiThread(() -> looking.setText("The shader packs can't be read."));
            }
        }, "shader-page").start();
    }

    private Block look(String driver, List<ShaderList.Combination> needed, boolean listWanted, boolean inUse) throws IOException {
        ShaderPack pack = ShaderFiles.pack(activity, driver);
        pack.look();
        Optional<GameCombinations> game = ShaderFiles.combinations(activity);
        if (game.isPresent()) pack.files(game.get().files());
        ShaderPack.Standing now = pack.standing(ShaderNeeds.forDriver(driver, needed));
        long size = pack.size();
        StringBuilder about = new StringBuilder();
        if (size > 0) about.append(size(size));
        if (pack.madeAt() > 0) {
            about.append(", made ").append(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).format(Instant.ofEpochMilli(pack.madeAt()).atZone(ZoneId.systemDefault())));
        }
        if (!pack.options().isEmpty()) about.append(", anti-aliasing ").append(pack.options().stream().map(ShadersPane::antiAliasing).collect(Collectors.joining(" and ")));
        about.append(size > 0 ? "\n" : "").append(ShaderFiles.version(activity, driver).label());
        if (listWanted) about.append("\nPreparing reads your game's files first and finds more.");
        if (pack.usesOldCache()) about.append("\nWhat was compiled before stays in use until this pack is made.");
        Optional<ShaderPack> earlier = pack.earlier();
        return new Block(driver, inUse, now, listWanted, size, about.toString(), earlier.map(ShaderPack::label).orElse(""), names(pack));
    }

    /** A driver's card, under a heading that says whether the game uses it. */
    private void showBlock(LinearLayout pane, LinearLayout blocks, Block block) {
        String driver = block.driver();
        ShaderPack.Standing now = block.standing();
        boolean toDo = now.missing().size() > 0 || block.listWanted();
        Ui.below(blocks, Ui.section(activity, block.inUse() ? "The driver in use" : "The other driver"), 18);
        LinearLayout card = Ui.below(blocks, Ui.column(activity), 6);
        GradientDrawable ground = Ui.round(activity.getColor(R.color.background), Ui.dp(activity, 14));
        ground.setStroke(Ui.dp(activity, 1), activity.getColor(R.color.card_edge));
        card.setBackground(ground);
        int pad = Ui.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        ProgressMeter meter = new ProgressMeter(card, 0);
        // (a share of the few known before the game's files were read would promise too much)
        String standing = block.listWanted() && now.ready() > 0 ? "Not complete yet" : standing(now);
        meter.show(driver.equals(ShaderPack.TURNIP) ? "Turnip" : "The device's own", standing, now.ready(), now.known());
        meter.line.setText(String.format(Locale.US, "%,d of the %,d combinations known so far", now.ready(), now.known()));
        // (beforehand, by the Nova's figures of ticket 74)
        if (toDo) Ui.below(card, Ui.text(activity, "The whole set takes about 10 minutes and 500 MB on a Snapdragon 8 Gen 2.", 13, R.color.text_quiet, 400), 4);
        Ui.below(card, Ui.text(activity, block.about(), 13, R.color.text_quiet, 400), 4);
        if (!block.earlier().isEmpty()) {
            Ui.below(card, Ui.text(activity, "The pack of an earlier version (" + block.earlier() + ") stays until this one is done.", 13, R.color.text_quiet, 400), 4);
        }
        int notTaken = now.leftOut() + now.refused();
        if (notTaken > 0) {
            String rest = toDo ? "" : " The rest is ready.";
            Ui.below(card, Ui.fact(activity, String.format(Locale.US, "%,d left out", notTaken), "This driver can't take them." + rest + block.leftOut()), 14);
        }
        if (toDo) {
            focusIf("prepare " + driver, Ui.below(card, Ui.control(activity, R.drawable.ic_build, "Prepare now", block.inUse() ? Ui.Kind.PRIMARY : Ui.Kind.TONAL, () -> {
                if (ImportService.toldToWait(activity, ModTurn.Work.SHADERS)) return;
                Notifications.ask(activity);
                ShaderService.run(activity, driver);
                changed.run();
            }), 16));
        }
        if (block.size() == 0) return;
        LinearLayout both = new LinearLayout(activity);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        View rebuild = Ui.control(activity, 0, "Rebuild", Ui.Kind.TONAL, () -> askRebuild(pane, driver));
        View purge = Ui.control(activity, 0, "Purge", Ui.Kind.TONAL, () -> askPurge(pane, block));
        both.addView(rebuild, half);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(half);
        second.leftMargin = Ui.dp(activity, 10);
        both.addView(purge, second);
        Ui.below(card, both, toDo ? 10 : 14);
        focusIf("rebuild " + driver, rebuild);
    }

    private void focusIf(String key, View control) {
        if (focus.equals(key)) control.requestFocus();
    }

    private void askRebuild(LinearLayout pane, String driver) {
        // (the focus is on leaving it: a second press of A must not delete a pack)
        ConfirmDialog.showUnasked(activity, "Rebuild the shaders for " + name(driver) + "?",
                "The pack is deleted and made again from your game's files. That can take some minutes, with the progress shown. What this device has learned stays.", "Rebuild", "Cancel", () -> {
                    Notifications.ask(activity);
                    try {
                        said = ShaderService.rebuild(activity, driver);
                    } catch (IOException e) {
                        Log.w(LauncherActivity.TAG, "shaders: the pack can't be deleted", e);
                        said = "The pack can't be deleted: " + e.getMessage();
                    }
                    if (said.isEmpty()) changed.run();
                    else redraw(pane, "rebuild " + driver);
                });
    }

    private void askPurge(LinearLayout pane, Block block) {
        String driver = block.driver();
        String again = block.inUse() ? "Play offers to make it again." : "Play offers to make it again once you pick that driver.";
        ConfirmDialog.showUnasked(activity, "Purge the shaders for " + name(driver) + "?",
                "The pack is deleted, which frees " + size(block.size()) + ". " + again + " What this device has learned stays.", "Purge", "Cancel", () -> {
                    try {
                        said = !ShaderFiles.purge(activity, driver) ? ShaderService.NOT_NOW
                                : "Purged: " + size(block.size()) + " is free again. " + again;
                    } catch (IOException e) {
                        Log.w(LauncherActivity.TAG, "shaders: the pack can't be deleted", e);
                        said = "The pack can't be deleted: " + e.getMessage();
                    }
                    redraw(pane, "prepare " + driver);
                });
    }

    private void redraw(LinearLayout pane, String focusOn) {
        focus = focusOn;
        pane.removeAllViews();
        show(pane);
        focus = "";
    }

    /** The option "Something that isn't ready", which is one of the Options tab's too. */
    private void showWait(LinearLayout pane, File shared) throws IOException {
        RuntimeConfigFile file = new RuntimeConfigFile(shared, () -> GameProcess.running(activity));
        OptionsTable table = OptionsPane.table(activity);
        Option option = table.shaderWaitOption();
        Option.Value now = table.read(file).get(option);
        Ui.below(pane, Ui.section(activity, "While you play"), 18);
        focusIf("wait", Ui.below(pane, Ui.row(activity, option.label(), option.note(), now.label(), () -> {
            try {
                table.choose(file, option, option.values().get(option.values().indexOf(now) == 0 ? 1 : 0));
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "shaders: the option can't be written", e);
                said = "The choice can't be written: " + e.getMessage();
            }
            redraw(pane, "wait");
        }), 6));
    }

    private static String name(String driver) {
        return driver.equals(ShaderPack.TURNIP) ? "Turnip" : "the device's own driver";
    }

    /** "fxaa4" as the Player reads it, "FXAA 4x". */
    private static String antiAliasing(String value) {
        return value.equals("off") ? "off" : value.replaceAll("[0-9]", "").toUpperCase(Locale.US) + " " + value.replaceAll("[^0-9]", "") + "x";
    }

    private static String size(long bytes) {
        return bytes >= 1_000_000_000L ? StorageChoice.size(bytes) : Math.max(1, bytes / 1_000_000) + " MB";
    }

    private static String standing(ShaderPack.Standing now) {
        if (now.ready() == 0) return "Not prepared yet";
        if (now.ready() == now.known()) return "Ready";
        return now.ready() * 100L / now.known() + " % ready";
    }

    /** The shaders that ended the process, by the hashes a log has them by: a few, since a Player needs none of them. */
    private static String names(ShaderPack pack) {
        List<Long> out = new ArrayList<>(pack.leftOut());
        out.addAll(pack.leftOutVertex());
        int all = out.size();
        if (all == 0) return "";
        return (all == 1 ? " Shader " : " Shaders ") + out.stream().limit(NAMED).map(ShaderPack::hex).collect(Collectors.joining(", "))
                + (all > NAMED ? " and " + (all - NAMED) + " more" : "");
    }
}
