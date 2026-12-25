// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The Mods that a PC may send (mod-sender/Launcher.cs finds them), each with the files it may hold. The App takes only these names: what
 * it makes of a name is its own spelling, never a path that the PC chose.
 */
enum PcMod {
    HD_TEXTURES(1, "HD Textures", HdTextures.FOLDER, "textures"),
    HD_MODELS(2, "HD Models+", "hd_models", "hd_models"),
    SCULPT(3, "Body Sculpting", "sculpt", "sculpt");

    final int id;
    final String label;
    /** The folder among the Mods' that the import of it has to end in (ModKind.java). */
    final String folder;
    /** Its folder among what arrived (PcInbox.java). */
    final String inbox;

    PcMod(int id, String label, String folder, String inbox) {
        this.id = id;
        this.label = label;
        this.folder = folder;
        this.inbox = inbox;
    }

    static PcMod of(int id) {
        for (PcMod mod : values()) if (mod.id == id) return mod;
        return null;
    }

    private static final Pattern ARCHIVE = Pattern.compile("sys/(filelist|filelist_scr|white_img|white_scr)[uc]\\.win32\\.bin");
    private static final Pattern ZONE = Pattern.compile("zone/white_z\\d{3}[a-z]?[uc]_img\\.win32\\.bin");
    /** A part of a picture's name in HD Fonts and GUI: nothing that a filesystem reads as more than a name. */
    private static final Pattern PART = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_. ()\\-]{0,99}");
    private static final String FONTS = HdFonts.NAME + "/";

    /**
     * The name that the file has in this Mod's folder; null when the Mod has no such file. Android's storage takes no notice of case, so
     * two names that differ in it are one (PcReceiver.java refuses them).
     */
    String name(String said) {
        String low = said.toLowerCase(Locale.ROOT);
        switch (this) {
            case HD_TEXTURES:
                if (low.equals(HdTextures.MARKER) || low.equals("whiterecomp_hd_gui.txt") || ARCHIVE.matcher(low).matches()
                        || ZONE.matcher(low).matches()) return low;
                if (low.equals(FONTS + "hash_database.txt")) return low;
                return low.startsWith(FONTS) && picture(said.substring(FONTS.length())) ? FONTS + said.substring(FONTS.length()) : null;
            case HD_MODELS:
            case SCULPT:
                CharacterModels.Kind kind = this == HD_MODELS ? CharacterModels.Kind.HD_MODELS : CharacterModels.Kind.SCULPT;
                return CharacterModels.markers(kind).contains(low) || CharacterModels.isModel(low) ? low : null;
            default:
                return null;
        }
    }

    private static boolean picture(String path) {
        String[] parts = path.split("/", -1);
        if (parts.length > 4 || !path.toLowerCase(Locale.ROOT).endsWith(".dds")) return false;
        for (String part : parts) {
            if (!PART.matcher(part).matches() || part.endsWith(".") || part.endsWith(" ")) return false;
        }
        return true;
    }

    /** The most a file of this name may hold. */
    long most(String name) {
        return name.endsWith(".txt") ? 16L << 20 : 8L << 30;
    }
}
