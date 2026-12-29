// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.Typeface;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.PcCutscenes;
import io.whiterecomp.android.core.PcInbox;
import io.whiterecomp.android.core.PcReceiver;
import java.io.IOException;
import java.util.List;

/**
 * "Receive from a PC", a page of the Mods tab and of the Cutscenes tab: this device's address and a code to type into the Mod Sender on the PC, and how far what
 * it sends is. The App listens while this page is seen or a transfer runs (PcLink), and the screen stays on while it waits.
 */
final class ReceiveSection implements ModSection {
    static final String NAME = "Receive from a PC";
    private static final String NEW_CODE = "New code", DELETE = "Delete what arrived";

    private final Activity activity;
    private final boolean cutscenes; // (the tab it is opened from: it waits for both kinds)
    private LinearLayout content;
    private String shown = ""; // (what the page was drawn for: it is drawn anew when that changes)
    private ProgressMeter meter;
    private volatile long arrived; // (bytes that came and aren't in use; read on a thread of its own)

    ReceiveSection(Activity activity, boolean cutscenes) {
        this.activity = activity;
        this.cutscenes = cutscenes;
    }

    @Override
    public Mod mod() {
        return null;
    }

    @Override
    public String state() {
        return "";
    }

    @Override
    public boolean back() {
        return false;
    }

    @Override
    public void show(LinearLayout pane) {
        content = Ui.column(activity);
        shown = "";
        // (a view of no size that knows when this page is seen: it goes with the page, and Android says when the App is out of sight)
        View seen = new View(activity) {
            private final Runnable look = new Runnable() {
                @Override
                public void run() {
                    redraw(false);
                    postDelayed(this, 500);
                }
            };

            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                removeCallbacks(look);
                if (visibility == VISIBLE && isAttachedToWindow()) {
                    PcLink.listen(activity);
                    look();
                    post(look);
                } else {
                    PcLink.left();
                }
            }

            @Override
            protected void onDetachedFromWindow() {
                super.onDetachedFromWindow();
                removeCallbacks(look);
                PcLink.left();
            }
        };
        pane.addView(seen, 0, 0);
        Ui.below(pane, content, 0);
    }

    /** Looks what has arrived and isn't added, off the screen's thread. */
    private void look() {
        new Thread(() -> {
            try {
                arrived = PcInbox.bytes(DeviceMods.folders(activity)) + PcCutscenes.bytes(DeviceMods.game(activity));
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "what a PC sent can't be read", e);
            }
        }, "pc-arrived").start();
    }

    private void redraw(boolean anew) {
        PcReceiver receiver = PcLink.listen(activity);
        ImportService.Status status = ImportService.status();
        boolean transferring = receiver != null && receiver.transferring() && status.running();
        content.setKeepScreenOn(!transferring && receiver != null && receiver.listening());
        List<String> addresses = receiver == null ? java.util.Collections.emptyList() : PcLink.addresses(receiver.port());
        String state = (receiver == null) + " " + (receiver != null && receiver.locked()) + " " + (receiver == null ? "" : receiver.code())
                + " " + addresses + " " + transferring + " " + status.running() + " " + status.said() + " " + arrived;
        if (!anew && state.equals(shown)) {
            if (transferring && meter != null) progress(status);
            return;
        }
        if (!shown.isEmpty() && !transferring) look();
        shown = state;
        View had = content.findFocus();
        String focus = had == null ? "" : String.valueOf(had.getTag());
        content.removeAllViews();
        meter = null;
        Ui.below(content, Ui.heading(activity, NAME), 0);
        Ui.below(content, Ui.body(activity, cutscenes ? "For the English cutscenes that your PC makes smaller."
                : "For the mods made on your PC: HD Textures, HD Models+ and Body Sculpting."), 6);
        View control = null;
        if (transferring) {
            LinearLayout box = Ui.below(content, Ui.inset(activity), 12);
            meter = new ProgressMeter(box, 0);
            progress(status);
            // (the focus is on the box, which does nothing: it comes up by itself, and a press that was meant for something else must not
            // end the transfer. Left to Android, it went to a tab)
            box.setFocusable(true);
            box.setForeground(Ui.focusRing(activity, 14));
            box.setDefaultFocusHighlightEnabled(false);
            box.setContentDescription(NAME);
            box.setTag(NAME);
            View cancel = Ui.below(box, Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, ImportService::cancel), 12);
            cancel.setTag("Cancel");
            Ui.chain(java.util.Arrays.asList(box, cancel));
            control = focus.equals("Cancel") ? cancel : box;
        } else {
            if (status.running()) {
                Ui.below(content, Ui.body(activity, "A mod is being added or removed. A PC can send after that."), 12);
            } else if (!status.said().isEmpty() && (receiver == null || !receiver.locked())) { // (else what stopped the listening is what counts)
                notice(status.said(), status.wrong());
                ImportService.seen();
            }
            if (receiver == null) {
                notice("Waiting for a PC isn't possible now. Close other apps that use the network, then press New code.", true);
            } else if (receiver.locked()) {
                notice("A wrong code was typed five times, so WhiteRecomp stopped listening. Press New code to go on.", true);
            } else {
                waiting(receiver.code(), addresses);
            }
            control = Ui.control(activity, 0, NEW_CODE, Ui.Kind.TONAL, () -> {
                PcLink.again(activity);
                redraw(true);
            });
            Ui.below(content, control, 12);
            control.setTag(NEW_CODE);
            if (arrived > 0) {
                if (status.said().isEmpty()) Ui.below(content, Ui.body(activity, ModImport.size(arrived) + " have arrived and aren't whole or added yet. Send again from the PC, and it goes on from there."), 14); // (else that says it)
                View delete = Ui.below(content, Ui.control(activity, 0, DELETE + " (frees " + ModImport.size(arrived) + ")", Ui.Kind.TONAL,
                        this::askDelete), 8);
                delete.setTag(DELETE);
                Ui.chain(java.util.Arrays.asList(control, delete));
                if (focus.equals(DELETE)) control = delete;
            } else {
                Ui.chain(java.util.Collections.singletonList(control));
            }
        }
        if (control != null) control.requestFocus();
    }

    /** The code and the address, large enough to be read from the PC. */
    private void waiting(String code, List<String> addresses) {
        Ui.below(content, Ui.body(activity, "1. On the PC, start WhiteRecomp Mod Sender. It has to be on the same network as this device, or this device "
                + "shares its connection with it by USB cable."), 12);
        Ui.below(content, Ui.body(activity, "2. Type this code there:"), 8);
        LinearLayout box = Ui.below(content, Ui.inset(activity), 8);
        TextView large = Ui.below(box, Ui.text(activity, code, 40, R.color.ice, 700), 0);
        large.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        large.setSingleLine(true);
        if (addresses.isEmpty()) {
            Ui.below(box, Ui.warning(activity, "This device is on no network. Connect it, and an address comes here."), 4);
        } else {
            Ui.below(box, Ui.text(activity, "Address " + String.join(" or ", addresses), 20, R.color.text, 600), 2);
            Ui.below(box, Ui.text(activity, "Only if the program doesn't find this device by itself.", 13, R.color.text_quiet, 400), 0);
        }
        Ui.below(content, Ui.body(activity, "Waiting for your PC\u2026 Keep this page open until it sends. The code is a new one each time."), 10);
    }

    private void notice(String text, boolean wrong) {
        LinearLayout box = Ui.below(content, Ui.inset(activity), 12);
        Ui.below(box, wrong ? Ui.warning(activity, text) : Ui.text(activity, text, 15, R.color.text, 400), 0);
    }

    private void progress(ImportService.Status now) {
        meter.show("Receiving " + ImportService.adding(), now.total() > 0 ? now.percent() + " %" : "", now.done(), now.total());
        PcReceiver receiver = PcLink.listen(activity);
        String playing = " You can play meanwhile: it waits then. It goes on with the screen off, too.";
        String line = receiver != null && receiver.waitsForReturn() ? "The connection to the PC broke off. It goes on by itself once the PC is back. If the PC asks for the code: " + receiver.code()
                : ImportService.waitsForBattery() ? "Paused: the battery is low. It goes on once a charger is plugged in."
                : ImportService.takesCutscenes() && now.total() == 0 ? "Your PC is making the next one." + playing
                : ModImport.size(now.done()) + " of " + ModImport.size(now.total()) + (ImportService.takesCutscenes() ? "." + playing : ". It goes on with the screen off, too.");
        if (!line.contentEquals(meter.line.getText())) meter.line.setText(line);
    }

    private void askDelete() {
        ConfirmDialog.showUnasked(activity, "Delete what arrived?", "It is what a PC sent that isn't whole or added yet. Sending it again "
                + "then starts from the beginning.", "Delete", "Cancel", () -> {
                    if (ImportService.running()) return;
                    new Thread(() -> {
                        try {
                            PcInbox.discard(DeviceMods.folders(activity));
                            PcCutscenes.discard(DeviceMods.game(activity));
                            arrived = 0;
                        } catch (IOException e) {
                            Log.w(LauncherActivity.TAG, "what a PC sent can't be deleted", e);
                        }
                    }, "pc-discard").start();
                });
    }
}
