// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The combinations that the present options need: one set, put together from every source there is, in this order: the starter list, what the
 * device has learned (a fresh install has none of it), and the list from the game's files (GameCombinations: the models', then the effects').
 */
public final class ShaderNeeds {
    private ShaderNeeds() {}

    /**
     * @param antiAliasing the option's value ("off", "fxaa4", "msaa2", ...): a combination that multisamples is needed only with that MSAA
     * @param interlaced the option "Interlaced 3D": the Runtime passes over an interlaced combination while it is off
     * @param sources in the order in which their combinations are to be compiled
     */
    public static List<ShaderList.Combination> of(String antiAliasing, boolean interlaced, ShaderList... sources) {
        int samples = samples(antiAliasing);
        ShaderList all = new ShaderList();
        for (ShaderList source : sources) all.add(source);
        return all.combinations().stream().filter(c -> (c.samples() <= 1 || c.samples() == samples) && (interlaced || !c.interlaced()))
                .collect(Collectors.toList());
    }

    /** The samples of MSAA that the option's value draws with; 1 for none. */
    public static int samples(String antiAliasing) {
        return antiAliasing.startsWith("msaa") ? Integer.parseInt(antiAliasing.substring(4)) : 1;
    }

    /**
     * Those of {@code needed} that a driver is prepared with: the first of them, so that the known ones and the models come before the effects.
     * No driver has a limit yet. The device's own keeps one cache file, which the game reads whole: it may need one.
     */
    public static List<ShaderList.Combination> forDriver(String driver, List<ShaderList.Combination> needed) {
        int most = Integer.MAX_VALUE;
        return needed.size() <= most ? needed : needed.subList(0, most);
    }
}
