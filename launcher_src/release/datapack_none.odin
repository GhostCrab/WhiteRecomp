// The launcher without its battle data editor, which is not in the releases yet: what the other files ask of it
// (launcher/no_datapacks.sh puts this file in the place of the editor's own).
package launcher

import "core:strings"
import "shared:iv_system/platform"
import ui "shared:iv_ui"

DATAPACKS :: false
DP_EXT :: ".white_datapack"
dp_quit := false

dp_tool_main :: proc() {}
dp_cli :: proc() {}
dp_poll :: proc() {}
dp_may_close :: proc() -> bool {return true}
dp_picked :: proc(path: string, folder: bool) {}
dp_cfg_lines :: proc(b: ^strings.Builder) {}
te_font_files :: proc() -> []string {return nil}
draw_data_packs :: proc(g: ^Gui, w: ^platform.Window, r: ui.Rect) {}
draw_data_pack_dialogs :: proc(g: ^Gui) {}
dp_active :: proc() -> bool {return false}
dp_modal :: proc() -> bool {return false}
