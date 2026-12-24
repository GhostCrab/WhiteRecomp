// Save backups (2026-12-21): when the game saves over a save, the save it replaces is kept first (the runtime:
// src/runtime/hle_kernel32_io.c xrc_save_backup -- and LIGHTNING RETURNS' hle_steam_api.c FileWrite) in the save
// folder's xrc_backups/, as <save name>.<UTC yyyymmdd-hhmmss>[-n], its modified time the replaced save's. The game never
// sees them (a subfolder, no ".dat" at the end); a save written for the first time keeps nothing. The newest 20 of each
// slot are kept (XRC_SAVE_BACKUPS_MAX). Options > Saves > View Save Backups lists them in a dialog: Restore puts the
// one picked back -- to its own slot (the default) or as a new save, in the first free slot from 01 to 49 (00 and 50 up
// left alone: an autosave or the game's own data in some of the games) -- and the save it replaces is kept here first,
// so a restore loses nothing; Delete removes it for good (asked twice). Not while the game runs (it uses the folder).
// The same file in all three launchers.
package launcher

import "core:fmt"
import "core:os"
import "core:slice"
import "core:strings"
import "core:sync"
import "core:time"
import "shared:iv_system/ren"
import ui "shared:iv_ui"

Save_Backup :: struct {
	path, file: string, // (the backup's path; the save it was: <prefix>NN.dat)
	slot:       int,
	replaced:   string, // (when it was replaced: "yyyy-mm-dd hh:mm UTC")
	stamp:      string, // (the name's: yyyymmdd-hhmmss[-n] -- sorts by time)
	saved:      time.Time, // (when that save was made)
	size:       i64,
}
sb_open: bool
sb_list: [dynamic]Save_Backup // (on the heap; sb_scan again after every change)
sb_sel := -1
sb_to := 0 // Restore to: 0 its own slot, 1 a new save
sb_confirm := -1 // (Delete clicked once for this one: the next click deletes)
sb_scroll: int
sb_status: string
sb_status_bad: bool

saves_backup_dir :: proc() -> string {return pjoin({saves_local_dir(), "xrc_backups"})}

@(private = "file")
sb_free :: proc() {
	for b in sb_list {delete(b.path); delete(b.file); delete(b.replaced); delete(b.stamp)}
	clear(&sb_list)
}

// the backups there, newest first
saves_backup_scan :: proc() {
	sb_free()
	list, err := os.read_all_directory_by_path(saves_backup_dir(), context.temp_allocator)
	if err != nil {return}
	for e in list {
		if e.type != .Regular {continue}
		dot := strings.index(e.name, ".dat.")
		if dot < 0 {continue}
		file := e.name[:dot + 4]
		if !save_name_ok(file) {continue}
		st := e.name[dot + 5:] // (yyyymmdd-hhmmss, maybe -n)
		if len(st) < 15 || st[8] != '-' {continue}
		p := len(SAVE_PREFIX)
		slot := int(file[p] - '0') * 10 + int(file[p + 1] - '0')
		rep := fmt.tprintf("%s-%s-%s %s:%s UTC", st[0:4], st[4:6], st[6:8], st[9:11], st[11:13])
		append(&sb_list, Save_Backup{path = strings.clone(e.fullpath), file = strings.clone(file), slot = slot, replaced = strings.clone(rep), stamp = strings.clone(st), saved = e.modification_time, size = e.size})
	}
	// (newest replaced first: the stamp is in the name)
	slice.sort_by(sb_list[:], proc(a, b: Save_Backup) -> bool {return a.stamp != b.stamp ? a.stamp > b.stamp : a.file < b.file})
}
saves_backup_count_cached :: proc() -> int {
	@(static) n: int
	@(static) at: time.Tick
	if at == {} || time.tick_since(at) > 2 * time.Second {
		n = 0
		if list, err := os.read_all_directory_by_path(saves_backup_dir(), context.temp_allocator); err == nil {
			for e in list {if e.type == .Regular && strings.contains(e.name, ".dat.") {n += 1}}
		}
		at = time.tick_now()
	}
	return n
}

@(private = "file")
sb_stamp :: proc() -> string {
	now := time.now()
	y, mo, d := time.date(now)
	h, mi, s := time.clock(now)
	return fmt.tprintf("%04d%02d%02d-%02d%02d%02d", y, int(mo), d, h, mi, s)
}
@(private = "file")
sb_same :: proc(a, b: string) -> bool {
	da, ea := os.read_entire_file(a, context.temp_allocator)
	db, eb := os.read_entire_file(b, context.temp_allocator)
	return ea == nil && eb == nil && len(da) == len(db) && string(da) == string(db)
}
// the first free slot for a new save, 01..49 (-1: none)
saves_backup_free_slot :: proc() -> int {
	have: [100]bool
	if list, err := os.read_all_directory_by_path(saves_local_dir(), context.temp_allocator); err == nil {
		for e in list {
			if e.type == .Regular && save_name_ok(e.name) {
				p := len(SAVE_PREFIX)
				have[int(e.name[p] - '0') * 10 + int(e.name[p + 1] - '0')] = true
			}
		}
	}
	for k in 1 ..= 49 {if !have[k] {return k}}
	return -1
}
@(private = "file")
sb_slot_file :: proc(slot: int) -> string {return fmt.tprintf("%s%02d.dat", SAVE_PREFIX, slot)}

@(private = "file")
sb_set_status :: proc(s: string, bad := false) {
	if sb_status != "" {delete(sb_status)}
	sb_status = strings.clone(s)
	sb_status_bad = bad
}

// backup b back into the save folder: its own slot (as_new false) or the first free one. A save there with other bytes is
// kept in the backups first
saves_backup_restore :: proc(b: Save_Backup, as_new: bool) -> bool {
	dir := saves_local_dir()
	if !make_dirs(dir) {sb_set_status(trf("Cannot restore it (%s).", dir), true); return false}
	name := b.file
	if as_new {
		k := saves_backup_free_slot()
		if k < 0 {sb_set_status(tr("No free slot for a new save"), true); return false}
		name = sb_slot_file(k)
	}
	dst := pjoin({dir, name})
	// (the save folder's own spelling of that name)
	if l, err := os.read_all_directory_by_path(dir, context.temp_allocator); err == nil {
		for e in l {if strings.equal_fold(e.name, name) {dst = e.fullpath}}
	}
	kept := false
	if file_exists(dst) {
		if sb_same(dst, b.path) {sb_set_status(trf("%s already holds this save.", name)); return true}
		bk := pjoin({saves_backup_dir(), fmt.tprintf("%s.%s", name, sb_stamp())})
		for n := 2; file_exists(bk) && n < 100; n += 1 {bk = pjoin({saves_backup_dir(), fmt.tprintf("%s.%s-%d", name, sb_stamp(), n)})}
		if os.copy_file(bk, dst) != nil || !sb_same(bk, dst) {sb_set_status(trf("Cannot restore it (%s).", tr("the save there could not be kept first")), true); _ = os.remove(bk); return false}
		if mt, err := os.modification_time_by_path(dst); err == nil {_ = os.change_times(bk, mt, mt)}
		kept = true
	}
	tmp := strings.concatenate({dst, ".restore_tmp"}, context.temp_allocator)
	if err := os.copy_file(tmp, b.path); err != nil || !sb_same(tmp, b.path) {_ = os.remove(tmp); sb_set_status(trf("Cannot restore it (%s).", os.error_string(err)), true); return false}
	if file_exists(dst) {_ = os.remove(dst)}
	if err := os.rename(tmp, dst); err != nil {_ = os.remove(tmp); sb_set_status(trf("Cannot restore it (%s).", os.error_string(err)), true); return false}
	sb_set_status(kept ? trf("Restored to %s; the save that was there is kept here too.", name) : trf("Restored to %s.", name))
	return true
}

// (Options > Saves) the dialog
draw_save_backups :: proc(g: ^Gui) {
	g.in_modal = true
	defer g.in_modal = false
	playing := sync.atomic_load(&game_running)
	box := dialog_box(g, px(g, 780), px(g, 600))
	in_ := ui.inset_xy(box, px(g, 24), px(g, 22))
	ren.draw_text(g.dl, g.big, tr("Save Backups"), {in_.x, in_.y}, TEXT)
	y := in_.y + g.big.line_height + px(g, 10)
	y += paragraph(g, g.small, "Each time the game saves over a save, the one it replaces is kept here (the newest 20 of each slot). Restore puts one back; the save it replaces is kept here too, so nothing is lost.", {in_.x, y, in_.w, 0}, DIM, px(g, 2))
	y += px(g, 10)
	strip_y := box.y + box.h - px(g, 80)
	ctrl_h := px(g, 32)
	list_r := ui.Rect{in_.x, y, in_.w, max(px(g, 60), strip_y - y - ctrl_h - g.small.line_height - px(g, 34))}
	// the list
	fill_round(g, list_r, px(g, 6), ren.Color{255, 255, 255, 200})
	row_h := px(g, 30)
	if len(sb_list) == 0 {
		label(g, g.font, "No backups yet: one is kept each time the game saves over a save.", ui.inset_xy(list_r, px(g, 12), 0), DIM, center = true)
	} else {
		view := ui.inset_xy(list_r, px(g, 6), px(g, 4))
		total := len(sb_list) * row_h
		max_scroll := max(0, total - view.h)
		if inside(list_r, g.mouse) {sb_scroll -= frame_wheel * px(g, 16)}
		sb_scroll = clamp(sb_scroll, 0, max_scroll)
		ren.push_clip(g.dl, view)
		for b, i in sb_list {
			r := ui.Rect{view.x, view.y + i * row_h - sb_scroll, view.w - (max_scroll > 0 ? px(g, 12) : 0), row_h}
			if r.y + r.h < view.y || r.y > view.y + view.h {continue}
			hot := inside(r, g.mouse) && inside(view, g.mouse)
			if i == sb_sel {fill_round(g, r, px(g, 4), ren.Color{0, 95, 184, 40})} else if hot {fill_round(g, r, px(g, 4), ren.Color{0, 0, 0, 12})}
			if hot && g.clicked {sb_sel = i; sb_confirm = -1; g.clicked = false}
			y0, m0, d0 := time.date(b.saved)
			h0, mi0, _ := time.clock(b.saved)
			c1 := ui.Rect{r.x + px(g, 8), r.y, px(g, 170), r.h}
			label(g, g.font, b.file, c1, TEXT, raw = true)
			c2 := ui.Rect{c1.x + c1.w, r.y, (r.w - c1.w) / 2, r.h}
			label(g, g.small, trf("Saved %s", fmt.tprintf("%04d-%02d-%02d %02d:%02d UTC", y0, int(m0), d0, h0, mi0)), c2, DIM, raw = true)
			c3 := ui.Rect{c2.x + c2.w, r.y, r.x + r.w - c2.x - c2.w - px(g, 8), r.h}
			label(g, g.small, trf("Replaced %s", b.replaced), c3, DIM, raw = true)
		}
		ren.pop_clip(g.dl)
		if max_scroll > 0 {
			sb_w := px(g, 6)
			track := ui.Rect{view.x + view.w - sb_w, view.y, sb_w, view.h}
			th := ui.thumb(track, total, view.h, sb_scroll, true, px(g, 28))
			fill_round(g, track, sb_w / 2, ren.Color{0, 0, 0, 12})
			fill_round(g, th, sb_w / 2, ren.Color{0, 0, 0, 80})
		}
	}
	// the picked one: where to, Restore, Delete
	if sb_sel >= len(sb_list) {sb_sel = -1}
	cy := list_r.y + list_r.h + px(g, 12)
	have := sb_sel >= 0
	free := saves_backup_free_slot()
	{
		lw := px(g, 110)
		label(g, g.font, "Restore to:", {in_.x, cy, lw, ctrl_h}, have ? TEXT : FAINT)
		own := have ? trf("Its own slot (%s)", sb_list[sb_sel].file) : tr("Its own slot")
		nw := free >= 0 ? trf("A new save (%s)", sb_slot_file(free)) : tr("No free slot for a new save")
		dd := ui.Rect{in_.x + lw, cy, px(g, 300), ctrl_h}
		if n, ch := dropdown(g, "sb_to", dd, []string{own, nw}, sb_to, enabled = []bool{true, free >= 0}, active = have, raw = true); ch {sb_to = n}
		if free < 0 && sb_to == 1 {sb_to = 0}
		bx := dd.x + dd.w + px(g, 12)
		rr := ui.Rect{bx, cy, px(g, 130), ctrl_h}
		if button(g, rr, "Restore", have && !playing, primary = true) {
			if saves_backup_restore(sb_list[sb_sel], sb_to == 1) {
				saves_backup_scan()
				sb_to = 0
			}
			sb_confirm = -1
		}
		dr := ui.Rect{rr.x + rr.w + px(g, 8), cy, in_.x + in_.w - rr.x - rr.w - px(g, 8), ctrl_h}
		if button(g, dr, sb_confirm == sb_sel && have ? "Delete for Good?" : "Delete", have && !playing) {
			if sb_confirm != sb_sel {sb_confirm = sb_sel} else {
				if os.remove(sb_list[sb_sel].path) == nil {sb_set_status(trf("%s's backup deleted.", sb_list[sb_sel].file))} else {sb_set_status(tr("Cannot delete it."), true)}
				sb_confirm = -1
				saves_backup_scan()
				if sb_sel >= len(sb_list) {sb_sel = len(sb_list) - 1}
			}
		}
	}
	sy := cy + ctrl_h + px(g, 8)
	st := playing ? tr("Close the game first: it uses its save folder.") : sb_status
	if st != "" {label(g, g.small, st, {in_.x, sy, in_.w, g.small.line_height}, playing || sb_status_bad ? BAD : GOOD, raw = true)}
	dialog_mark(sy + g.small.line_height)
	btns := dialog_buttons(g, box)
	ob, cb := ui.columns(btns, 0, 2, px(g, 8)), ui.columns(btns, 1, 2, px(g, 8))
	if button(g, ob, "Open Backup Folder") {_ = make_dirs(saves_backup_dir()); open_url(saves_backup_dir())}
	if button(g, cb, "Close", primary = true) {sb_open = false; sb_confirm = -1}
}
