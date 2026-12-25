// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.archive.Ztr;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * The Seventh Ark (zone 105), the cut area that the option "Airship" reaches, finished where the game's data was left
 * unfinished, as Upstream's launcher does it (ark.odin). It is on with that option and has no switch of its own.
 *
 * <p>Two things, both in the zone's archive: the tiles of its minimap (512 by 512 pictures, flat light shapes, where every
 * finished zone's are a dark fill in a light outline) are redrawn that way, and its text, which is empty in every language's
 * file, gets English lines. The lines are Upstream's own writing, taken over as they are; docs/upstream-touchpoints.md has
 * the row.
 */
public final class SeventhArk implements ChangeSource {
    public static final String NAME = "Seventh Ark fixes";
    /** What the changes are; a change of them makes the set again. */
    private static final int RULES = 1;
    private static final int TILE = 512;
    private static final String TEXT = "txtres/zone/z105/txtres_";
    private static final String TILES = "scene/lay/scene00105/bin/scene00105_01_split_";

    /** Each line's ID and text: Upstream's (ark.odin, ARK_TEXT). */
    private static final String[][] LINES = {
            {"$m_z105_f083_1", "WARP"},
            {"$m_z105_f083_2", "WARP"},
            {"$m_z105_to_lasd", "WARP"},
            {"$m_z105fl_lift", "ACTIVATE"},
            {"$m_z105fl_a1", "Yes"},
            {"$m_z105fl_a2", "No"},
            {"$m_z105fl_a3", "Continue the trial"},
            {"$m_z105fl_a4", "Abandon the trial"},
            {"$m_z105fl_d1", "Battle rating: {F9 41}E{F9 40}@r1:00 added to the timer."},
            {"$m_z105fl_d2", "Battle rating: {F9 41}D{F9 40}@r0:30 added to the timer."},
            {"$m_z105fl_d3", "Battle rating: {F9 41}C{F9 40}@rNo change to the timer."},
            {"$m_z105fl_d4", "Battle rating: {F9 41}B{F9 40}@r0:30 taken off the timer."},
            {"$m_z105fl_d5", "Battle rating: {F9 41}A{F9 40} or higher@r1:00 taken off the timer."},
            {"$m_z105fl_e2", "{F9 41}Extermination Trial{F9 40} in progress.@rFoes remaining: {F7 40}"},
            {"$m_z105fl_t2", "{F9 41}Target Trial{F9 40} in progress.@rTargets remaining: {F7 40}"},
            {"$m_z105fl_w2", "{F9 41}Warp Trial{F9 40} in progress.@rWarp devices reached: {F7 40}"},
            {"$m_z105fl_i2", "{F9 41}Treasure Trial{F9 40} in progress.@rTreasures remaining: {F7 40}"},
            {"$m_z105fl_q1", "Warp to {F9 41}Orphan's Cradle{F9 40}?"},
            {"$m_z105fl_q2", "Begin the {F9 41}Extermination Trial{F9 40}?@rDefeat every foe before time runs out."},
            {"$m_z105fl_q3", "Begin the {F9 41}Target Trial{F9 40}?@rStrike every target before time runs out."},
            {"$m_z105fl_q4", "Begin the {F9 41}Warp Trial{F9 40}?@rUse the warp devices to reach your quarry before time runs out."},
            {"$m_z105fl_q5", "Begin the {F9 41}Treasure Trial{F9 40}?@rClaim every treasure before time runs out."},
            {"$m_z105fl_q6", "Begin the trial?"},
            {"$m_z105fl_q7", "Undertake the {F9 41}final trial{F9 40}?"},
            {"$m_z105fl_q8", "Abandon the trial and return to the entrance?"},
            {"$m_z105fl_r1", "A new record!"},
            {"$m_z105fl_w0", "Warp devices reached: {F7 40}"},
            {"$m_z105fl_w1", "Use the warp device?"},
    };

    /** The finished tiles' outline, and the range of their fill. */
    private static final int EDGE = Dxt1.argb(255, 0x84, 0xBE, 0xBD);
    private static final float[] DARK = {0, 18, 18};
    private static final float[] LIGHT = {8, 46, 46};

    private final OptionsTable.ConfigFile config;

    public SeventhArk(OptionsTable.ConfigFile config) {
        this.config = config;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean wanted() throws IOException {
        return OptionsTable.airshipOn(config);
    }

    /** They have no row on the page Mods, so nothing else says where they come from. */
    @Override
    public String withoutIt() {
        return "These fixes come with the option Airship.";
    }

    @Override
    public String madeFrom() {
        return "rules=" + RULES;
    }

    @Override
    public long bytes() {
        return 4L << 20;
    }

    @Override
    public boolean changesZone(String zone) {
        return zone.equals("z105u") || zone.equals("z105c");
    }

    @Override
    public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
        if (archive.kind() != Archive.Kind.ZONE || !changesZone(archive.zone())) return;
        for (GameArchive.Entry entry : read.entries()) {
            String path = entry.path();
            if (path.startsWith(TEXT) && path.endsWith(".ztr")) changes.change(path, SeventhArk::text);
            else if (path.startsWith(TILES) && path.endsWith(".win32.imgb")) changes.change(path, SeventhArk::tile);
        }
    }

    private static byte[] text(Original original) throws IOException {
        Map<String, byte[]> lines = new HashMap<>();
        for (String[] line : LINES) {
            byte[] text = Ztr.line(line[1]);
            byte[] ended = Arrays.copyOf(text, text.length + 2);
            ended[text.length + 1] = 1; // (the game's mark of a line's end)
            lines.put(line[0], ended);
        }
        Ztr changed = Ztr.decode(original.read()).with(lines);
        return changed == null ? null : changed.encode();
    }

    private static byte[] tile(Original original) throws IOException {
        byte[] data = original.read();
        if (data.length != TILE * TILE / 2) return null; // (512 by 512 DXT1, no header)
        return restyle(data);
    }

    /**
     * A tile drawn as the finished zones' are: a pixel of the shape next to its outside (the tile's own border not counted:
     * tiles meet there) is outline, a lighter one inside (the shape's own dots and marks) stays light, and the rest is dark
     * fill with a slow, faint variation that is the same every time.
     */
    static byte[] restyle(byte[] source) {
        int[] pixels = Dxt1.decode(source, TILE, TILE);
        boolean[] on = new boolean[TILE * TILE];
        Map<Integer, Integer> counts = new HashMap<>();
        for (int k = 0; k < pixels.length; k++) {
            if ((pixels[k] >>> 24) >= 128) {
                on[k] = true;
                counts.merge(pixels[k] & 0xffffff, 1, Integer::sum);
            }
        }
        int body = 0, most = 0; // (the shape's colour: its commonest)
        for (Map.Entry<Integer, Integer> colour : counts.entrySet()) {
            if (colour.getValue() > most || (colour.getValue() == most && colour.getKey() < body)) {
                most = colour.getValue();
                body = colour.getKey();
            }
        }
        int light = sum(body);
        int[] out = new int[TILE * TILE];
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                int k = y * TILE + x;
                if (!on[k]) continue;
                boolean edge = false;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        if (xx >= 0 && yy >= 0 && xx < TILE && yy < TILE && !on[yy * TILE + xx]) edge = true;
                    }
                }
                if (edge || sum(pixels[k]) >= light + 24) {
                    out[k] = EDGE;
                    continue;
                }
                float t = noise(x, y);
                out[k] = Dxt1.argb(255, (int) (DARK[0] + (LIGHT[0] - DARK[0]) * t), (int) (DARK[1] + (LIGHT[1] - DARK[1]) * t),
                        (int) (DARK[2] + (LIGHT[2] - DARK[2]) * t));
            }
        }
        return Dxt1.encode(out, TILE, TILE);
    }

    private static int sum(int colour) {
        return (colour >> 16 & 0xff) + (colour >> 8 & 0xff) + (colour & 0xff);
    }

    /** Smooth noise from 0 to 1 over cells of 24 pixels, in the same arithmetic as Upstream's (32-bit numbers). */
    private static float noise(float x, float y) {
        float fx = x / 24.0f, fy = y / 24.0f;
        int i = (int) fx, j = (int) fy;
        float tx = fx - i, ty = fy - j;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        float a = corner(i, j) + (corner(i + 1, j) - corner(i, j)) * tx;
        float b = corner(i, j + 1) + (corner(i + 1, j + 1) - corner(i, j + 1)) * tx;
        return a + (b - a) * ty;
    }

    private static float corner(int i, int j) {
        int v = i * 0x9E3779B1 ^ j * 0x85EBCA77;
        v ^= v >>> 15;
        v *= 0x2C1B3C6D;
        v ^= v >>> 12;
        return (v & 0xFFFF) / 65535f;
    }
}
