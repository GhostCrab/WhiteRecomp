// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * One part of the Randomizer as the Player sees it: its name, what it does, and its strengths if it has any. {@code key} is
 * what the choices are kept under, and Upstream's launcher's word for it.
 */
public final class RandoPart {
    /** The headings the page puts over its parts. */
    static final String CRYSTARIUM = "Crystarium", ENEMIES = "Enemies", BATTLES = "Battles", SHOPS = "Treasures and shops",
            EQUIPMENT = "Equipment", MUSIC = "Music";

    private final String group, key, name, tip;
    private final List<String> strengths;

    RandoPart(String group, String key, String name, String tip, String... strengths) {
        this.group = group;
        this.key = key;
        this.name = name;
        this.tip = tip;
        this.strengths = Collections.unmodifiableList(Arrays.asList(strengths));
    }

    public String group() {
        return group;
    }

    public String key() {
        return key;
    }

    public String name() {
        return name;
    }

    public String tip() {
        return tip;
    }

    /** Empty for a part that is only on or off. */
    public List<String> strengths() {
        return strengths;
    }
}
