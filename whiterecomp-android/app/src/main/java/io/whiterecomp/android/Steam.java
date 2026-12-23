// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamPort;
import io.whiterecomp.android.core.steam.SteamSignIn;
import java.io.File;
import java.io.IOException;

/** The App's one Steam account and the sign-in under way, in the Launcher's process: they outlive a page and a rotation. */
final class Steam {
    static final SteamPort PORT = new JavaSteamPort();
    private static SteamAccount account;
    private static SteamSignIn signIn;

    private Steam() {}

    static synchronized SteamAccount account(Context context) {
        if (account == null) account = new SteamAccount(new AccountFile(new File(context.getFilesDir(), "steam-account.txt")));
        return account;
    }

    static synchronized SteamSignIn signIn(Context context) {
        if (signIn == null) {
            signIn = new SteamSignIn(PORT, account(context), work -> new Thread(work, "steam-sign-in").start(),
                    e -> Log.w(LauncherActivity.TAG, "Steam sign-in", e));
        }
        return signIn;
    }

    /** In the App's private folder, which no other app can read, and which Android doesn't back up (allowBackup is off). */
    private record AccountFile(File file) implements SteamAccount.Store {
        @Override
        public String read() {
            return DeviceStorage.text(file);
        }

        @Override
        public void write(String text) throws IOException {
            DeviceStorage.write(file, text);
        }
    }
}
