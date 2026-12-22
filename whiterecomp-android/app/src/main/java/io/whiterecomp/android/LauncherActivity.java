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

/**
 * The App's icon opens this, in the main process. With a game library in the App's private folder it starts the game
 * (GameActivity, in the ":game" process) and closes; without one it shows "no game built yet". The check runs on
 * every resume, so a library copied in while this screen is open is picked up the next time the App comes forward.
 *
 * It also makes the App's folder on shared storage (Android/data/io.whiterecomp.android/files), where the Runtime
 * looks for the game files, its ff13.cfg, and writes its log and saves. Android makes it on the first ask, owned by
 * the App, so the game files can be put there before the game first starts.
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
            startActivity(new Intent(this, GameActivity.class));
            finish();
        } else {
            Log.i(TAG, "no game built yet: no game library in " + getFilesDir());
        }
    }
}
