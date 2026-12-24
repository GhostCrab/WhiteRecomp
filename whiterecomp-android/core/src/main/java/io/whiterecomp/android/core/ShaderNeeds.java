// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The combinations that the present options need: one set, put together from every source there is. So far those are the starter list and what
 * the device has learned, which a fresh install hasn't any of; the complete list from the game's files (ticket 74) is one source more.
 */
public final class ShaderNeeds {
    private ShaderNeeds() {}

    /**
     * @param antiAliasing the option's value ("off", "fxaa4", "msaa2", ...): a combination that multisamples is needed only with that MSAA
     * @param sources in the order in which their combinations are to be compiled
     */
    public static List<ShaderList.Combination> of(String antiAliasing, ShaderList... sources) {
        int samples = antiAliasing.startsWith("msaa") ? Integer.parseInt(antiAliasing.substring(4)) : 1;
        ShaderList all = new ShaderList();
        for (ShaderList source : sources) all.add(source);
        return all.combinations().stream().filter(c -> c.samples() <= 1 || c.samples() == samples).collect(Collectors.toList());
    }
}
