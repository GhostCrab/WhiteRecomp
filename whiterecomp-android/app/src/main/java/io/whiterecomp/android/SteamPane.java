// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamSignIn;
import io.whiterecomp.android.core.steam.SteamSignIn.Stage;
import java.io.IOException;

/**
 * Signing in to Steam: setup's Steam step and Settings' Steam tab, which has the game's repair too (DownloadPane). It draws the core's SteamSignIn and draws itself anew, in
 * place, as that goes on. The Launcher keeps one of these, so that what was typed stays while the Player looks something up in
 * another app; the password is forgotten as soon as it is handed on.
 */
final class SteamPane implements TabbedPage.Content {
    private final Activity activity;
    private final SteamAccount account;
    private final SteamSignIn signIn;
    private final Runnable changed;
    private final DeviceStorage storage;
    private final DownloadPane download;
    private LinearLayout pane;
    private View first;
    private boolean typing; // (the form for the password is shown)
    private String name = "";
    private String password = "";

    /** @param changed called when the App was signed in or out, for the page to be drawn anew */
    SteamPane(Activity activity, DeviceStorage storage, DownloadPane download, Runnable changed) {
        this.activity = activity;
        this.storage = storage;
        this.download = download;
        this.changed = changed;
        account = Steam.account(activity);
        signIn = Steam.signIn(activity);
    }

    /** The control for the controller's focus. */
    View first() {
        return first;
    }

    /** The page is left: nobody can go on with the sign-in, and nothing typed is kept. */
    void leave() {
        signIn.cancel();
        typing = false;
        name = "";
        password = "";
    }

    @Override
    public void show(LinearLayout into) {
        pane = into;
        first = null;
        SteamSignIn.Status now = signIn.status();
        boolean signedIn = account.signedIn();
        LinearLayout words = pane;
        if (now.stage() == Stage.QR) words = besideCode(now.qr());
        Ui.below(words, Ui.heading(activity, signedIn ? "Signed in to Steam" : "Sign in to Steam"), 0);
        // (Android's own line for a change that a page doesn't have to be drawn for: this pane follows the sign-in by it)
        Ui.keepUpToDate(Ui.below(words, Ui.body(activity, line(now, signedIn)), 6),
                () -> signIn.status().equals(now) && account.signedIn() == signedIn ? line(now, signedIn) : null, () -> {
                    if (account.signedIn() != signedIn) {
                        typing = false;
                        changed.run();
                    } else {
                        drawAnew();
                    }
                });
        if (!now.problem().isEmpty()) Ui.below(words, Ui.warning(activity, now.problem()), 10);
        switch (now.stage()) {
            case IDLE:
                if (signedIn) {
                    // (a download needs the sign-in as it is)
                    if (!DownloadService.status().running()) add(words, Ui.control(activity, 0, "Sign out", Ui.Kind.TONAL, this::signOut), 14);
                    if (GameFiles.look(storage).state().placed()) {
                        LinearLayout below = Ui.below(words, Ui.column(activity), 26);
                        View control = download.show(below);
                        if (first == null) first = control;
                    }
                }
                else if (typing) passwordForm(words);
                else ways(words);
                break;
            case APPROVE:
            case CODE:
                if (now.codeTaken()) codeForm(words, now.stage() == Stage.APPROVE);
                cancel(words);
                break;
            default: cancel(words);
        }
    }

    private String line(SteamSignIn.Status now, boolean signedIn) {
        switch (now.stage()) {
            case CONNECTING: return "Connecting to Steam\u2026";
            case QR: return "Open the Steam app on your phone, choose Steam Guard, and scan this code. Then approve the sign-in there.";
            case APPROVE: return "Approve this sign-in in the Steam app on your phone.";
            case CODE: return now.email().isEmpty() ? "Type the Steam Guard code that the Steam app shows." : "Type the code that Steam sent to " + now.email() + ".";
            case CHECKING: return "Checking that this account has the game\u2026";
            default:
                if (signedIn) return "The account is " + account.name() + ". WhiteRecomp downloads the game with it.";
                if (typing) return "The password goes to Steam alone, and WhiteRecomp doesn't keep it.";
                return (account.endedBySteam() && now.problem().isEmpty() ? "Steam ended the last sign-in, so it takes a new one. " : "")
                        + "WhiteRecomp downloads your own copy of the game from Steam. It keeps a sign-in token on this device, never your password. "
                        + "Steam on your other devices stays signed in.";
        }
    }

    // ---- what can be pressed

    private void ways(LinearLayout words) {
        add(words, Ui.control(activity, 0, "Show a QR code", Ui.Kind.PRIMARY, () -> {
            signIn.byQr();
            drawAnew();
        }), 18);
        add(words, Ui.control(activity, 0, "Use a password", Ui.Kind.TONAL, () -> {
            typing = true;
            drawAnew();
        }), 10);
    }

    private void passwordForm(LinearLayout words) {
        EditText nameField = field("Account name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, View.AUTOFILL_HINT_USERNAME);
        nameField.setText(name);
        nameField.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        nameField.addTextChangedListener(new Typed(text -> name = text));
        add(words, nameField, 14);
        EditText passwordField = field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, View.AUTOFILL_HINT_PASSWORD);
        passwordField.setText(password);
        passwordField.addTextChangedListener(new Typed(text -> password = text));
        add(words, passwordField, 10);
        Runnable go = () -> {
            if (name.isBlank() || password.isEmpty()) {
                (name.isBlank() ? nameField : passwordField).requestFocus();
                return;
            }
            hideKeyboard();
            signIn.byPassword(name, password);
            password = "";
            drawAnew();
        };
        whenDone(passwordField, go);
        add(words, Ui.control(activity, 0, "Sign in", Ui.Kind.PRIMARY, go), 14);
        add(words, Ui.control(activity, 0, "Use a QR code instead", Ui.Kind.TONAL, () -> {
            typing = false;
            password = "";
            hideKeyboard();
            signIn.byQr();
            drawAnew();
        }), 10);
    }

    private void codeForm(LinearLayout words, boolean instead) {
        if (instead) Ui.below(words, Ui.body(activity, "Or type the code that the Steam app shows:"), 14);
        EditText field = field("Steam Guard code", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, null);
        field.setFilters(new InputFilter[] {new InputFilter.AllCaps(), new InputFilter.LengthFilter(10)});
        add(words, field, 10);
        Runnable go = () -> {
            String code = field.getText().toString();
            if (code.isBlank()) {
                field.requestFocus();
                return;
            }
            hideKeyboard();
            signIn.code(code);
            drawAnew();
        };
        whenDone(field, go);
        add(words, Ui.control(activity, 0, "Send the code", Ui.Kind.TONAL, go), 10);
    }

    private void cancel(LinearLayout words) {
        add(words, Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, () -> {
            hideKeyboard();
            signIn.cancel();
            drawAnew();
        }), 14);
    }

    private void signOut() {
        ConfirmDialog.show(activity, "Sign out of Steam?", "The game and its saves stay on this device. Downloading or repairing the game needs a new sign-in.", "Sign out", () -> {
            try {
                account.signOut();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the sign-in can't be deleted", e);
            }
            changed.run();
        });
    }

    /** B: out of the keyboard, a sign-in under way or the form, before out of the page. */
    @Override
    public boolean back() {
        if (hideKeyboard()) return true;
        if (signIn.status().stage() != Stage.IDLE) signIn.cancel();
        else if (typing && !account.signedIn()) typing = false;
        else return false;
        password = "";
        drawAnew();
        return true;
    }

    // ---- drawing

    private void drawAnew() {
        if (pane == null) return;
        pane.removeAllViews();
        show(pane);
        if (first != null) first.requestFocus(); // (takes nothing in touch mode, except a field to type in, which is wanted)
    }

    private void add(LinearLayout words, View control, int gap) {
        Ui.below(words, control, gap);
        if (first == null) first = control;
    }

    /** The code, and a column for the rest: at its right where there is room, so that both are seen at once on a handheld. */
    private LinearLayout besideCode(String text) {
        ImageView code = new ImageView(activity);
        code.setImageDrawable(qr(text));
        code.setBackgroundColor(Color.WHITE);
        code.setContentDescription("QR code to sign in to Steam");
        int size = Ui.dp(activity, 212);
        LinearLayout words = Ui.column(activity);
        boolean wide = activity.getResources().getConfiguration().screenWidthDp >= TabbedPage.SIDEBAR_FROM_DP;
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        row.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
        row.addView(code, new LinearLayout.LayoutParams(size, size));
        LinearLayout.LayoutParams rest = wide ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1) : Ui.fill();
        if (wide) rest.leftMargin = Ui.dp(activity, 18);
        else rest.topMargin = Ui.dp(activity, 14);
        row.addView(words, rest);
        Ui.below(pane, row, 0);
        return words;
    }

    /** One pixel for each of its squares, with the white edge that a scanner needs, enlarged without smoothing. */
    private BitmapDrawable qr(String text) {
        try {
            BitMatrix squares = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0);
            Bitmap picture = Bitmap.createBitmap(squares.getWidth(), squares.getHeight(), Bitmap.Config.ARGB_8888);
            for (int y = 0; y < squares.getHeight(); y++) {
                for (int x = 0; x < squares.getWidth(); x++) picture.setPixel(x, y, squares.get(x, y) ? Color.BLACK : Color.WHITE);
            }
            BitmapDrawable drawable = new BitmapDrawable(activity.getResources(), picture);
            drawable.setFilterBitmap(false);
            return drawable;
        } catch (WriterException e) { // (only for a text too long for any code)
            throw new IllegalArgumentException(e);
        }
    }

    private EditText field(String label, int type, String autofill) {
        EditText field = new EditText(activity);
        field.setHint(label);
        field.setSingleLine(true);
        field.setInputType(type);
        field.setTextSize(16);
        field.setTextColor(activity.getColor(R.color.text));
        field.setHintTextColor(activity.getColor(R.color.text_quiet));
        field.setBackground(Ui.round(activity.getColor(R.color.background), Ui.dp(activity, 14)));
        field.setForeground(Ui.focusRing(activity, 14));
        field.setDefaultFocusHighlightEnabled(false);
        field.setPadding(Ui.dp(activity, 16), 0, Ui.dp(activity, 16), 0);
        field.setMinHeight(Ui.dp(activity, 52));
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (autofill != null) field.setAutofillHints(autofill);
        else field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return field;
    }

    private static void whenDone(EditText field, Runnable go) {
        field.setOnEditorActionListener((v, action, e) -> {
            boolean enter = e != null && e.getAction() == KeyEvent.ACTION_DOWN; // (a keyboard with keys)
            if (action != EditorInfo.IME_ACTION_DONE && !enter) return false;
            go.run();
            return true;
        });
    }

    /** Whether it was there; before Android 11 nobody can tell, and its own Back key closes it. */
    private boolean hideKeyboard() {
        View decor = activity.getWindow().getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        boolean shown = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && insets != null && insets.isVisible(WindowInsets.Type.ime());
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(decor.getWindowToken(), 0);
        return shown;
    }

    private record Typed(java.util.function.Consumer<String> taker) implements android.text.TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {}

        @Override
        public void afterTextChanged(android.text.Editable s) {
            taker.accept(s.toString());
        }
    }
}
