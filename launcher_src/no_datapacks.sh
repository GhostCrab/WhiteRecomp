# launcher/no_datapacks.sh -- sourced by build.sh and publish.sh. no_datapacks DIR: the launcher sources in DIR without the
# Data Packs tab: its files and the compilers it carries (the folders with a ztr.odin) out, launcher/release/datapack_none.odin
# in their place. Releases are built, and their sources published, that way until the tab is released
# (LAUNCHER_DATAPACKS=1 keeps it) -- 2026-12-24.
no_datapacks() {
	[ -f "$1/main.odin" ] && [ -f launcher/release/datapack_none.odin ] || { echo "no_datapacks: $1 has no launcher sources"; return 1; }
	for nd in "$1"/*/ztr.odin; do [ ! -f "$nd" ] || rm -rf "${nd%/ztr.odin}"; done
	rm -f "$1"/datapack.odin "$1"/datapack_*.odin "$1"/textedit.odin
	cp launcher/release/datapack_none.odin "$1/datapack_none.odin"
}
# datapacks_in FILE: a launcher that has the tab's compilers in it (their command line's name)
datapacks_in() { grep -a -q -F -e '--dp-tool' "$1"; }
