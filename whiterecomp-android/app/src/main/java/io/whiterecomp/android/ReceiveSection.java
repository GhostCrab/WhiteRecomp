// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.PcInbox;
import io.whiterecomp.android.core.PcReceiver;
import java.io.IOException;
import java.util.List;

/**
 * "Receive from a PC", a page of the Mods tab: this device's address and a code to type into the Mod Sender on the PC, and how far what
 * it sends is. The App listens while this page is seen or a transfer runs (PcLink), and the screen stays on while it waits.
 */
final class ReceiveSection implements ModSection {
    static final String NAME = "Receive from a PC";
    private static final String NEW_CODE = "New code", DELETE = "Delete what arrived";

    private final Activity activity;
    private LinearLayout content;
    private String shown = ""; // (what the page was drawn for: it is drawn anew when that changes)
    private ProgressMeter meter;
    private volatile long arrived; // (bytes of Mods that came and aren't added; read on a thread of its own)

    ReceiveSection(Activity activity) {
        this.activity = activity;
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
                arrived = PcInbox.bytes(DeviceMods.folders(activity));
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
        Ui.below(content, Ui.body(activity, "Sends the mods that WhiteRecomp for Windows made on your PC: HD Textures, HD Models+ and Body "
                + "Sculpting."), 6);
        View control = null;
        if (transferring) {
            LinearLayout box = Ui.below(content, Ui.inset(activity), 12);
            meter = new ProgressMeter(box, 0);
            progress(status);
            // (without the focus: it comes up by itself, and a press that was meant for something else must not end the transfer)
            Ui.below(box, Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, ImportService::cancel), 12);
        } else {
            if (status.running()) {
                Ui.below(content, Ui.body(activity, "A mod is being added or removed. A PC can send after that."), 12);
            } else if (!status.said().isEmpty()) {
                LinearLayout box = Ui.below(content, Ui.inset(activity), 12);
                Ui.below(box, status.wrong() ? Ui.warning(activity, status.said()) : Ui.text(activity, status.said(), 15, R.color.text, 400), 0);
                ImportService.seen();
            }
            if (receiver == null) {
                Ui.below(content, Ui.warning(activity, "Waiting for a PC isn't possible now. Close other apps that use the network, then try again."), 12);
            } else if (receiver.locked()) {
                Ui.below(content, Ui.warning(activity, "A wrong code was typed too often, so WhiteRecomp stopped listening. Press New code."), 12);
            } else {
                Ui.below(content, Ui.section(activity, "On your PC"), 18);
                Ui.below(content, Ui.body(activity, "Start WhiteRecomp Mod Sender. The PC and this device have to be on the same network, "
                        + "or this device shares its connection to the PC by USB cable."), 6);
                Ui.below(content, Ui.body(activity, "Code"), 12);
                TextView code = Ui.below(content, Ui.text(activity, receiver.code(), 34, R.color.ice, 700), 0);
                code.setLetterSpacing(0.08f);
                Ui.below(content, Ui.body(activity, addresses.isEmpty()
                        ? "This device is on no network. Connect it, then come back."
                        : "Address, if the program doesn't find this device: " + String.join(" or ", addresses)), 8);
            }
            control = Ui.below(content, Ui.control(activity, 0, NEW_CODE, Ui.Kind.TONAL, () -> {
                PcLink.again(activity);
                redraw(true);
            }), 14);
            control.setTag(NEW_CODE);
            if (arrived > 0) {
                View delete = Ui.below(content, Ui.control(activity, 0, DELETE + " (frees " + ModImport.size(arrived) + ")", Ui.Kind.TONAL,
                        this::askDelete), 8);
                delete.setTag(DELETE);
                Ui.chain(java.util.Arrays.asList(control, delete));
                if (focus.equals(DELETE)) control = delete;
            }
        }
        if (control != null) control.requestFocus();
    }

    private void progress(ImportService.Status now) {
        meter.show("Receiving " + ImportService.adding(), now.total() > 0 ? now.percent() + " %" : "", now.done(), now.total());
        String line = ImportService.waitsForBattery() ? "Paused: the battery is low. It goes on once a charger is plugged in."
                : ModImport.size(now.done()) + " of " + ModImport.size(now.total()) + ". It goes on with the screen off, too.";
        if (!line.contentEquals(meter.line.getText())) meter.line.setText(line);
    }

    private void askDelete() {
        ConfirmDialog.showUnasked(activity, "Delete what arrived?", "What a PC sent of mods that aren't added yet goes. Sending again then "
                + "starts from the beginning.", "Delete", "Cancel", () -> {
                    if (ImportService.running()) return;
                    new Thread(() -> {
                        try {
                            PcInbox.discard(DeviceMods.folders(activity));
                            arrived = 0;
                        } catch (IOException e) {
                            Log.w(LauncherActivity.TAG, "what a PC sent can't be deleted", e);
                        }
                    }, "pc-discard").start();
                });
    }
}
