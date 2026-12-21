package launcher

import "core:os"
import "core:sync"
import "core:thread"
import win "core:sys/windows"

// Starts the built game (as a double click would: its own console window), in its folder; game_running until it ends.
start_game :: proc(exe, dir: string) -> bool {
	info := win.SHELLEXECUTEINFOW {
		cbSize      = size_of(win.SHELLEXECUTEINFOW),
		fMask       = win.SEE_MASK_NOCLOSEPROCESS,
		lpVerb      = win.L("open"),
		lpFile      = win.utf8_to_wstring(exe, context.temp_allocator),
		lpDirectory = win.utf8_to_wstring(dir, context.temp_allocator),
		nShow       = win.SW_SHOWNORMAL,
	}
	if !win.ShellExecuteExW(&info) || info.hProcess == nil {return false}
	sync.atomic_store(&game_running, true)
	thread.create_and_start_with_poly_data(info.hProcess, proc(h: win.HANDLE) {
		win.WaitForSingleObject(h, win.INFINITE)
		win.CloseHandle(h)
		sync.atomic_store(&game_running, false)
	}, self_cleanup = true)
	return true
}
// the game started and waited for (RecompLauncher's Play: recomplauncher.odin): its exit code
run_game_wait :: proc(exe, dir: string) -> (code: int, ok: bool) {
	info := win.SHELLEXECUTEINFOW {
		cbSize      = size_of(win.SHELLEXECUTEINFOW),
		fMask       = win.SEE_MASK_NOCLOSEPROCESS,
		lpVerb      = win.L("open"),
		lpFile      = win.utf8_to_wstring(exe, context.temp_allocator),
		lpDirectory = win.utf8_to_wstring(dir, context.temp_allocator),
		nShow       = win.SW_SHOWNORMAL,
	}
	if !win.ShellExecuteExW(&info) || info.hProcess == nil {return 0, false}
	win.WaitForSingleObject(info.hProcess, win.INFINITE)
	ec: win.DWORD
	win.GetExitCodeProcess(info.hProcess, &ec)
	win.CloseHandle(info.hProcess)
	return int(i32(ec)), true
}

// Windows on ARM (2026-12-20, WhiteRecomp #71 / #83): the launcher is x64 (Odin makes no Windows ARM64 programs), run
// there by Windows' x64 emulation; the game it builds on the Home tab is then the native ARM64 one (Build_Spec.native:
// the Cross-Compile tab's Windows ARM64 target, linked into the Home folder with the Home .cfg -- this PC's paths, saves
// and options, so Run, the Game Options and the saves are as on any PC). XRC_LAUNCHER_ARCH=x64 keeps the x64 game
// (emulated); XRC_LAUNCHER_ARCH=arm64 forces the ARM64 one (a test on an x64 PC: it builds, it cannot run there).
home_arm64_known: int = -1
home_arm64 :: proc() -> bool {
	if home_arm64_known < 0 {
		home_arm64_known = 0
		pm, nm: win.USHORT
		if win.IsWow64Process2(win.GetCurrentProcess(), &pm, &nm) && nm == 0xAA64 {home_arm64_known = 1} // (IMAGE_FILE_MACHINE_ARM64)
		switch os.get_env("XRC_LAUNCHER_ARCH", context.temp_allocator) {
		case "x64":
			home_arm64_known = 0
		case "arm64":
			home_arm64_known = 1
		}
	}
	return home_arm64_known == 1
}

// Steam's folder, from the registry (HKCU\Software\Valve\Steam SteamPath)
registry_steam_path :: proc() -> string {
	buf: [1024]u16
	size := win.DWORD(size_of(buf))
	if win.RegGetValueW(win.HKEY_CURRENT_USER, win.L(`Software\Valve\Steam`), win.L("SteamPath"), win.RRF_RT_REG_SZ, nil, &buf, &size) != 0 {return ""}
	s, _ := win.wstring_to_utf8(win.wstring(&buf[0]), -1, context.temp_allocator)
	return s
}

// the Steam account signed in now (HKCU\Software\Valve\Steam\ActiveProcess ActiveUser; 0: none -- Steam not running)
registry_steam_active_user :: proc() -> u32 {
	v: win.DWORD
	size := win.DWORD(size_of(v))
	if win.RegGetValueW(win.HKEY_CURRENT_USER, win.L(`Software\Valve\Steam\ActiveProcess`), win.L("ActiveUser"), win.RRF_RT_REG_DWORD, nil, &v, &size) != 0 {return 0}
	return u32(v)
}

// a web page in the player's browser
open_url :: proc(url: string) {
	win.ShellExecuteW(nil, win.L("open"), win.utf8_to_wstring(url, context.temp_allocator), nil, nil, win.SW_SHOWNORMAL)
}
