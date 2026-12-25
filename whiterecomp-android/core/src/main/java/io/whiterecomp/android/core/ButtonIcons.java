// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Better Button Icons: the Runtime shows Xbox or PlayStation buttons instead of the game's own pictures, out of the folder that
 * XRC_BUTTON_ICONS names (its hle_d3d9.c, bbi_*). XRC_FORCE_BUTTONS says which; without it the Runtime goes by the controller's name,
 * and takes any "Wireless Controller" for a PlayStation one, the Nova's "Xbox Wireless Controller" too (its hle_dinput.c, kind_by_name).
 * So Xbox is what the App chooses until the Player says otherwise. The pictures come from the Player's file of the mod
 * (ButtonIconsKind.java).
 */
public final class ButtonIcons implements ImportedMod {
    static final String FOLDER = "button_icons";
    public static final String PAGE = "https://www.nexusmods.com/finalfantasy13/mods/60?tab=files";

    private static final String FOLDER_KEY = "XRC_BUTTON_ICONS";
    private static final String KIND_KEY = "XRC_FORCE_BUTTONS";
    // (in the Mods' own record: Mods.Store)
    private static final String OFF = "button_icons.off";
    private static final String CHOICE = "button_icons.buttons";

    /** Which buttons the game shows. */
    public enum Buttons {
        AUTOMATIC("Automatic", "Goes by the controller's name, and can take an Xbox controller for a PlayStation one.", null),
        XBOX("Xbox", "A, B, X and Y.", "xb"), PLAYSTATION("PlayStation", "Cross, circle, square and triangle.", "ps");

        private final String label;
        private final String note;
        private final String value; // (of XRC_FORCE_BUTTONS; null: no line)

        Buttons(String label, String note, String value) {
            this.label = label;
            this.note = note;
            this.value = value;
        }

        public String label() {
            return label;
        }

        /** What picking it means. */
        public String note() {
            return note;
        }
    }

    private final ModFolders folders;
    private final Mods.Store store;

    public ButtonIcons(ModFolders folders, Mods.Store store) {
        this.folders = folders;
        this.store = store;
    }

    @Override
    public String name() {
        return "Better Button Icons";
    }

    @Override
    public String summary() {
        return "Xbox or PlayStation button pictures.";
    }

    @Override
    public String folder() {
        return FOLDER;
    }

    @Override
    public String page() {
        return PAGE;
    }

    /** Where the pictures are, when both are there and whole. */
    private Optional<Path> pictures() {
        Optional<Path> folder = folders.find(FOLDER);
        if (!folder.isPresent()) return folder;
        for (String name : Arrays.asList(ButtonIconsKind.PLAYSTATION, ButtonIconsKind.XBOX)) {
            Path file = folder.get().resolve(name);
            if (!Files.isRegularFile(file) || file.toFile().length() != ButtonIconsKind.DDS_BYTES) return Optional.empty();
        }
        return folder;
    }

    @Override
    public boolean installed() {
        return pictures().isPresent();
    }

    @Override
    public long bytes() {
        return installed() ? 2 * ButtonIconsKind.DDS_BYTES : 0;
    }

    @Override
    public Optional<String> needs() {
        return installed() ? Optional.empty() : Optional.of("\u201cConsole Button Prompts\u201d, version 2.0, from Nexus.");
    }

    @Override
    public boolean on() throws IOException {
        return installed() && !new RuntimeConfig(store.read()).has(OFF);
    }

    @Override
    public void setOn(boolean on) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        if (on) record.remove(OFF);
        else record.set(OFF, "1");
        store.write(record.text());
    }

    public Buttons choice() throws IOException {
        String value = new RuntimeConfig(store.read()).get(CHOICE);
        return Arrays.stream(Buttons.values()).filter(b -> b.name().equals(value)).findFirst().orElse(Buttons.XBOX);
    }

    public void choose(Buttons buttons) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        record.set(CHOICE, buttons.name());
        store.write(record.text());
    }

    @Override
    public List<String> keys() {
        return Arrays.asList(FOLDER_KEY, KIND_KEY);
    }

    @Override
    public Map<String, String> lines() throws IOException {
        Map<String, String> lines = new LinkedHashMap<>();
        Optional<Path> folder = pictures();
        if (!folder.isPresent() || !on()) return lines;
        lines.put(FOLDER_KEY, folder.get().toString());
        String kind = choice().value;
        if (kind != null) lines.put(KIND_KEY, kind);
        return lines;
    }
}
