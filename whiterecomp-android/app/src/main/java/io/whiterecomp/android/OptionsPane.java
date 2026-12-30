// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.Option;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.PlayingOptions;
import io.whiterecomp.android.core.Translations;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The options, in Settings' Options tab and in the Dock over the running game, over the core's OptionsTable: the first options,
 * the rest behind Advanced, and a list of values to pick from. One of these three is shown at a time, or the Buttons page (ButtonsPane), and B goes back through them. An
 * option with two values only changes over when it is pressed.
 *
 * Every time a list of options is shown it is read from ff13.cfg again, so what was changed over the game is there. A
 * choice is written at once: in Settings never while the game runs (OptionsTable.choose), in the Dock with the running game told
 * as well (the core's PlayingOptions), and marked where that can only take it at its next start. The Dock's has one group more, for
 * while the game runs, and narrower rows. Settings' has the two that a Build is made with (the core's BuildOptions), from a file
 * of their own. The Dock has two of these: one for the Metrics display alone, straight from its first page, and one for all the
 * others. Which rows there are can go by the values (OptionsTable.offered: Custom's switches), and the Metrics display's
 * group begins with a sample of it (MetricsSample) while it is on, which stays in sight as far down as the group goes.
 */
final class OptionsPane implements TabbedPage.Content {
    private static final String BUTTONS = "Buttons";
    private static final String NEXT_TIME = "Next time you start the game";

    private final Activity activity;
    private final OptionsTable table;
    private final OptionsTable.ConfigFile file;
    private final PlayingOptions playing; // (null in Settings)
    private final Runnable closeDock; // (null there too)
    private final Consumer<LauncherPage> open; // (null in the Dock)
    private final boolean ofMetrics; // (in the Dock: the Metrics display's options and no others, or all but those)
    private LinearLayout pane;
    private PaneScroll scroll;
    private ButtonsPane buttons; // (while the Buttons page is shown)
    private boolean advanced;
    private Option picking; // (the option whose values are shown; null: a list of options)
    private int listScroll; // (how far down the list of options was when something was opened from it)
    private String problem = ""; // (why the last choice wasn't written: shown over its option)

    /** Settings' tab, with every option. */
    OptionsPane(Activity activity, OptionsTable table, OptionsTable.ConfigFile file, Consumer<LauncherPage> open) {
        this(activity, table, file, null, null, open, false);
    }

    /** A page of the Dock's: the Metrics display's options, or all the others. */
    OptionsPane(Activity activity, PlayingOptions playing, Runnable closeDock, boolean ofMetrics) {
        this(activity, null, null, playing, closeDock, null, ofMetrics);
    }

    private OptionsPane(Activity activity, OptionsTable table, OptionsTable.ConfigFile file, PlayingOptions playing, Runnable closeDock,
            Consumer<LauncherPage> open, boolean ofMetrics) {
        this.activity = activity;
        this.table = table;
        this.file = file;
        this.playing = playing;
        this.closeDock = closeDock;
        this.open = open;
        this.ofMetrics = ofMetrics;
    }

    /** The options for this device's screen, the one the game runs on. */
    static OptionsTable table(Context context) {
        Display.Mode screen = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getMode();
        return new OptionsTable(screen.getPhysicalWidth(), screen.getPhysicalHeight(), CompanionScreen.find(context) != null);
    }

    private List<Option> options() {
        if (playing != null) {
            return playing.options().stream().filter(option -> (option.group() == Option.Group.METRICS) == ofMetrics).collect(Collectors.toList());
        }
        List<Option> all = new ArrayList<>(table.options());
        all.addAll(BuildOptions.rows());
        return all;
    }

    private Map<Option, Option.Value> read() throws IOException {
        if (playing != null) return playing.read();
        Map<Option, Option.Value> all = table.read(file);
        all.putAll(BuildOptions.read(DeviceStorage.text(buildOptions())));
        return all;
    }

    /** What the next Build is made with, apart from the Runtime's options. */
    private File buildOptions() {
        return new File(activity.getFilesDir(), BuildOptions.PATH);
    }

    private static String note(Option option) {
        if (option.needsRebuild()) return option.note() + " Takes a new Build.";
        return OptionsTable.preparesShaders(option) ? option.note() + " After a change, shaders are prepared before the game starts." : option.note();
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        buttons = null;
        advanced = false;
        picking = null;
        problem = "";
        if (playing == null) healLanguage();
        showOptions(null);
    }

    /** A translation that was switched off with the App cut off before the file said so leaves the text option its own again. */
    private void healLanguage() {
        try {
            new Translations(DeviceMods.folders(activity), DeviceMods.store(activity)).heal(file);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the text's language can't be looked at", e);
        }
    }

    /** Why that option can't be changed now; null when it can. */
    private String locked(Option option) {
        try {
            return playing != null ? playing.locked(option) : OptionsTable.locked(option, file);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the options can't be read", e);
            return null;
        }
    }

    @Override
    public boolean back() {
        if (buttons != null) {
            if (buttons.back()) return true;
            buttons = null;
            showOptions(BUTTONS);
            scroll.to(listScroll);
            return true;
        }
        if (picking != null) {
            Option from = picking;
            picking = null;
            showOptions(from.label());
            scroll.to(listScroll);
            return true;
        }
        if (advanced) {
            advanced = false;
            showOptions("Advanced");
            return true;
        }
        return false;
    }

    @Override
    public boolean takesKey(KeyEvent e) {
        return buttons != null && buttons.takesKey(e);
    }

    @Override
    public boolean takesMotion(MotionEvent e) {
        return buttons != null && buttons.takesMotion(e);
    }

    /** @param focus the name of the row that gets the controller's focus; null: none does */
    private void showOptions(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, ofMetrics ? Option.Group.METRICS.label : advanced ? "Advanced options" : "Options"), 0);
        Map<Option, Option.Value> values;
        try {
            values = read();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the options can't be read", e);
            Ui.below(pane, Ui.body(activity, "The options can't be read now: this device's storage can't be reached."), 6);
            return;
        }
        Ui.below(pane, Ui.body(activity, playing == null ? "A change applies the next time the game starts." : "A change counts at once and is kept, unless it says otherwise."), 6);
        Option.Group group = null;
        View sample = null, last = null; // (of the Metrics display, and the last row of its group)
        for (Option option : options()) {
            if (option.advanced() != advanced || !OptionsTable.offered(option, values)) continue;
            if (option.group() != group) {
                if (group == Option.Group.PLAYING) addReturn();
                group = option.group();
                if (!ofMetrics) Ui.below(pane, Ui.section(activity, group.label), 18); // (there it is the heading)
                if (group == Option.Group.PLAYING) Ui.below(pane, Ui.body(activity, "Not kept: off again at the next start."), 4);
                if (group == Option.Group.METRICS) sample = addSample(MetricsDisplay.choice(values));
            }
            if (!problem.isEmpty() && option.label().equals(focus)) Ui.below(pane, Ui.warning(activity, problem), 8);
            String locked = locked(option);
            String note = locked != null ? locked : note(option);
            String value = values.get(option).label();
            View row = Ui.below(pane, playing == null ? row(option, note, value, locked != null)
                    : Ui.narrowRow(activity, option.label(), note, waits(option, values.get(option)) ? NEXT_TIME : "", value, () -> press(option)), 8);
            if (group == Option.Group.METRICS) last = row;
            if (option.label().equals(focus)) row.requestFocus();
            if (OptionsTable.voices(option)) addCutscenes();
        }
        if (sample != null) scroll.pin(sample, last);
        if (!advanced && !ofMetrics) {
            Ui.below(pane, Ui.section(activity, Option.Group.CONTROLS.label), 18);
            View own = Ui.below(pane, Ui.control(activity, 0, BUTTONS, Ui.Kind.TONAL, this::openButtons), 8);
            if (BUTTONS.equals(focus)) own.requestFocus();
            View more = Ui.below(pane, Ui.control(activity, 0, "Advanced", Ui.Kind.TONAL, this::openAdvanced), 18);
            if ("Advanced".equals(focus)) more.requestFocus();
        }
    }

    /** Below the voices: that their cutscenes aren't there, where the Player wants some. In Settings a press leads to the page that gets them. */
    private void addCutscenes() {
        GameFiles game = GameFiles.look(new DeviceStorage(activity));
        if (game.state() != GameFiles.State.THERE) return;
        LinearLayout place = Ui.below(pane, Ui.column(activity), 0);
        DeviceCutscenes.there(place, game.folder(), () -> showCutscenes(place, game.folder()));
        showCutscenes(place, game.folder());
    }

    /** Again when another look found something else: the options round it stay as they are. */
    private void showCutscenes(LinearLayout place, String game) {
        place.removeAllViews();
        Optional<CutscenesPage> page = DeviceCutscenes.known(game).flatMap(there -> DeviceCutscenes.page(activity, game, there));
        Optional<String> note = page.flatMap(CutscenesPage::notInTheVoices);
        if (!note.isPresent()) return;
        // (the gap stands above it here: the first row of a column has none)
        place.setPadding(0, Ui.dp(activity, open == null ? 6 : 8), 0, 0);
        if (open == null) Ui.below(place, Ui.warning(activity, note.get()), 0);
        else Ui.below(place, Ui.leads(Ui.row(activity, page.get().getThem(), note.get(), "", () -> open.accept(LauncherPage.CUTSCENES)), R.drawable.ic_chevron), 0);
    }

    private LinearLayout row(Option option, String note, String value, boolean locked) {
        LinearLayout row = Ui.row(activity, option.label(), note, value, () -> press(option));
        return locked ? Ui.quiet(row) : row;
    }

    /** What the choice looks like; null while the display is off. */
    private View addSample(MetricsDisplay.Choice choice) {
        if (choice.level() == MetricsDisplay.Level.OFF) return null;
        return Ui.below(pane, new MetricsSample(activity, choice, activity.getColor(playing == null ? R.color.card : R.color.background)), 8);
    }

    /** Something to do and no option, there only where the game says that it can (Airship, after the ending). */
    private void addReturn() {
        if (!playing.canReturnToCradle()) return;
        Ui.below(pane, Ui.control(activity, 0, "Return to Orphan's Cradle", Ui.Kind.TONAL, () -> {
            playing.returnToCradle();
            closeDock.run();
        }), 8);
    }

    /** Over the running game: whether it only takes that value, or any of that option's, at its next start. */
    private boolean waits(Option option, Option.Value value) {
        return playing.alwaysWaits(option) || playing.waits(option, value);
    }

    private void openButtons() {
        problem = "";
        listScroll = scroll.now();
        buttons = new ButtonsPane(activity, playing == null ? file : playing.buttonsFile(), pane);
    }

    private void openAdvanced() {
        advanced = true;
        problem = "";
        showOptions(options().stream().filter(Option::advanced).findFirst().map(Option::label).orElse(null));
        scroll.to(0);
    }

    private void press(Option option) {
        problem = "";
        if (locked(option) != null) return; // (its row says why)
        if (option.values().size() > 2) {
            listScroll = scroll.now();
            picking = option;
            showValues(false);
            return;
        }
        try {
            Option.Value now = read().get(option);
            choose(option, option.values().get(option.values().indexOf(now) == 0 ? 1 : 0));
        } catch (IOException e) {
            notWritten(e);
        }
        int at = scroll.now();
        showOptions(option.label());
        scroll.to(at);
    }

    /** @param all with the values that are shown only when asked for */
    private void showValues(boolean all) {
        Option option = picking;
        Option.Value now;
        try {
            now = read().get(option);
        } catch (IOException e) {
            picking = null;
            showOptions(null); // (which says so)
            return;
        }
        List<Option.Value> values = new ArrayList<>(option.values());
        boolean extended = all || option.others().contains(now);
        if (extended) values.addAll(option.others());
        if (!values.contains(now)) values.add(0, now); // (set by hand in the file: it can be kept)
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, option.label()), 0);
        Ui.below(pane, Ui.body(activity, note(option)), 6);
        boolean allWait = playing != null && playing.alwaysWaits(option);
        if (allWait) Ui.below(pane, Ui.section(activity, NEXT_TIME), 6);
        View focus = null;
        for (Option.Value value : values) {
            boolean firstOfTheOthers = !option.others().isEmpty() && value.equals(option.others().get(0));
            if (firstOfTheOthers) Ui.below(pane, Ui.section(activity, "Other shapes, with black bars"), 18);
            String label = value.equals(option.standard()) ? value.label() + " (default)" : value.label();
            if (playing != null && !allWait && playing.waits(option, value)) label += " (next start)";
            View control = Ui.below(pane, Ui.control(activity, 0, label, Ui.Kind.TAB, () -> {
                choose(option, value);
                back();
            }), focus == null ? 12 : firstOfTheOthers ? 8 : 2);
            control.setSelected(value.equals(now));
            if (focus == null || (all && firstOfTheOthers) || (!all && value.equals(now))) focus = control;
        }
        if (!extended && !option.others().isEmpty()) {
            Ui.below(pane, Ui.control(activity, 0, "Show other shapes", Ui.Kind.TONAL, () -> showValues(true)), 12);
        }
        if (!all) scroll.to(0);
        if (focus != null) focus.requestFocus();
    }

    private void choose(Option option, Option.Value value) {
        try {
            if (option.needsRebuild()) DeviceStorage.write(buildOptions(), BuildOptions.choose(DeviceStorage.text(buildOptions()), option, value));
            else if (playing != null) playing.choose(option, value);
            else if (!table.choose(file, option, value)) problem = "Not changed: the game is running. Close it first.";
            else ModWork.look(activity); // (the Airship option brings the Seventh Ark's fixes)
        } catch (IOException e) {
            notWritten(e);
        }
    }

    private void notWritten(IOException e) {
        Log.w(LauncherActivity.TAG, "an option can't be written", e);
        problem = "Not changed: the options can't be saved now. Is the device's storage full?";
    }
}
