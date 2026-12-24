# SPDX-License-Identifier: GPL-3.0-or-later
# Code shrinking is off today (app/build.gradle); these rules keep what native code reaches by name if it is turned on.
# The stub game loader (src/main/jni/game_loader.c) calls the first two of GameActivity through JNI, and the Build's own hook
# (game-hooks/dock.c) the third and fourth; the hook gives the native ones their code.
-keep class io.whiterecomp.android.GameActivity {
    java.lang.String gameLibraryPath();
    void gameLibraryFailed(java.lang.String);
    void openDock(boolean, boolean);
    void stepMetrics();
    native <methods>;
}
