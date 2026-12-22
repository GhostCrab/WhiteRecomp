// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.OptionsTable;
import java.io.File;
import java.io.IOException;

/**
 * The App's icon opens this, in the main process. With a game library in the App's private folder it starts the game
 * (GameActivity, in the ":game" process) and closes; without one it shows "no game built yet". The check runs on
 * every resume, so a library copied in while this screen is open is picked up the next time the App comes forward.
 *
 * It also makes the App's folder on shared storage (Android/data/io.whiterecomp.android/files), where the Runtime
 * looks for the game files, its ff13.cfg, and writes its log and saves. Android makes it on the first ask, owned by
 * the App, so the game files can be put there before the game first starts. Before it starts the game it fills in the
 * options ff13.cfg lacks (the core's OptionsTable: Mesa's Turnip as the graphics driver).
 *
 * Opened while the game runs (the App's icon tapped again), it goes back to that game: GameActivity is singleTask in
 * the manifest, so startActivity brings the running one forward instead of making another. By then the first start has
 * filled ff13.cfg in, so nothing is written under the running game, whose own menu writes that file too.
 */
public final class LauncherActivity extends Activity {
    static final String TAG = "WhiteRecomp";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getExternalFilesDir(null) == null) Log.w(TAG, "the App's folder on shared storage can't be made now");
        TextView text = new TextView(this);
        text.setText("no game built yet");
        text.setGravity(Gravity.CENTER);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        setContentView(text);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (GameLibrary.find(new AppFolder(getFilesDir())).isPresent()) {
            writeMissingOptions();
            startActivity(new Intent(this, GameActivity.class));
            finish();
        } else {
            Log.i(TAG, "no game built yet: no game library in " + getFilesDir());
        }
    }

    /** A failure is logged and the game starts anyway, with the Runtime's own defaults (the phone's driver). */
    private void writeMissingOptions() {
        File folder = getExternalFilesDir(null);
        if (folder == null) {
            Log.w(TAG, "ff13.cfg not checked: the App's folder on shared storage isn't there now");
            return;
        }
        try {
            OptionsTable.writeMissingDefaults(new RuntimeConfigFile(folder));
        } catch (IOException e) {
            Log.w(TAG, "the options missing from ff13.cfg can't be written", e);
        }
    }
}
