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
 */
public final class LauncherActivity extends Activity {
    static final String TAG = "WhiteRecomp";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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
