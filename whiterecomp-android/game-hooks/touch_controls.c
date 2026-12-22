// SPDX-License-Identifier: GPL-3.0-or-later
// On-screen buttons that stay (ticket 12): linked into the game by the Build (device-checks/game_build.sh, or the App's own
// Build later). The Runtime shows them from the start and hides them as soon as a controller is used, until the screen is
// touched again (xrc_touch.h). XRC_TOUCH=0 turns them off; it has nothing for keeping them.
//
// The App writes XRC_TOUCH=2 for that, which the Runtime by itself takes as on. xrc_android.c hides them through
// xrc_touch_show(0), and -Wl,--wrap sends that call here, where it is dropped. The calls inside xrc_touch.c, which only
// show them, never come here. A game Built without this hook does the usual thing with a 2. The Runtime's touchpoints:
// docs/upstream-touchpoints.md, "On-screen buttons".
#include <stdlib.h>

const char *xrc_getenv_str(const char *name); // (the Runtime's xrc_env.c: a value of ff13.cfg's)
void __real_xrc_touch_show(int on);
void __wrap_xrc_touch_show(int on);

void __wrap_xrc_touch_show(int on) {
	const char *touch = xrc_getenv_str("XRC_TOUCH");
	if (!on && touch && atoi(touch) == 2) return;
	__real_xrc_touch_show(on);
}
