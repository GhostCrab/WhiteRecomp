// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where each cutscene begins in the game's files, and how long it is: the index that has to lie beside every stand-in. A stand-in shows the
 * Runtime its file's first cutscene alone. Without the index any other isn't skipped: the game stands on black for as long as it would have
 * played (docs/upstream-touchpoints.md, "Cutscenes from MP4s"; seen on the Nova, ticket 80).
 *
 * <p>The numbers are here since a stand-in is made without the original there, when none are wanted. They were read from the headers of the
 * originals that Steam has (2026-12-28, ticket 82). Beside a whole original an index means nothing: the Runtime takes one only when it has
 * more cutscenes than the file, so it is written before the stand-in and never taken away.
 */
public final class CutsceneIndex {
    /**
     * @param place its first byte in the file, which the game seeks to
     * @param otherRate at 5000000/166833 frames a second, where most have 10000000/333667: 29.97 both
     */
    public record Scene(long place, int frames, boolean otherRate) {
        private String line() {
            return place + " " + frames + " 1280 736 " + (otherRate ? "5000000 166833" : "10000000 333667") + "\n";
        }
    }

    private static final Map<Original, List<Scene>> SCENES = new HashMap<>();

    private CutsceneIndex() {}

    // "place:frames" for each, with a b for the other rate
    static {
        put(Language.ENGLISH, "000", "16:5160b");
        put(Language.JAPANESE, "000", "16:5160b");
        put(Language.ENGLISH, "002", "16:3503b 192218060:300b 206170072:3209 380544968:2487 515381728:4935 783495996:2614 926055480:3771b");
        put(Language.JAPANESE, "002", "16:3503b 192323228:300b 206275240:3209 380663144:2487 515412572:4935 783167732:2614 925678608:3771b");
        put(Language.ENGLISH, "003", "16:890b 48459248:1260b 117355932:1655b 187336488:3948b 403805692:3519 586686420:1277 655754428:1425 "
                + "732863232:4524 979373904:6129 1312563632:3864");
        put(Language.JAPANESE, "003", "16:890b 48493080:1260b 117416908:1655b 187398620:3948b 404353456:3519 587223308:1277 656323472:1425 "
                + "733658848:4524 980766044:6129 1314222968:3864");
        put(Language.ENGLISH, "004", "16:2226b 121399364:1832b 222033424:5319 506525476:3705 707701264:1983 815726584:4549 1061123128:3659 "
                + "1243716124:4544 1490772192:6364");
        put(Language.JAPANESE, "004", "16:2226b 121438208:1832b 222182092:5319 506052688:3705 707245156:1983 815228404:4549 1060549460:3659 "
                + "1243187620:4544 1490150156:6364");
        put(Language.ENGLISH, "006", "16:5575b 293834120:2100b 387084972:550 416998404:6079 743454316:2799 894567360:6280 1235777764:2669");
        put(Language.JAPANESE, "006", "16:5575b 294138360:2100b 387443168:550 417367668:6079 744096820:2799 895413276:6280 1236689664:2669");
        put(Language.ENGLISH, "008", "16:4745b 259311488:1636b 348757556:4017 561896404:5056 836029048:1792 932748940:1338 1004929368:1498 "
                + "1085833772:2224 1206194300:2234 1328116396:3768 1533012980:5446 1828393288:3014 1991109064:6379 "
                + "2336102408:7774 2757514936:2770");
        put(Language.JAPANESE, "008", "16:4745b 259476408:1636b 349111600:4017 562195340:5056 835955756:1792b 932769592:1338 1004994636:1498 "
                + "1086000548:2224 1206356916:2234 1328197244:3768 1533047976:5446 1828602960:3010 1991215996:6379 "
                + "2336244072:7774 2757981604:2770");
        put(Language.ENGLISH, "010", "16:2184 118867312:3194 290475520:5734");
        put(Language.JAPANESE, "010", "16:2184 118777884:3194 291556852:5734");
        put(Language.ENGLISH, "015", "16:4103b 220586552:4379 456968932:280 472130776:979 525418388:981");
        put(Language.JAPANESE, "015", "16:4103b 220779848:4379 457397108:280 472573760:979 525855744:981");
        put(Language.ENGLISH, "016", "16:3782b 183886044:6480b 535752572:1859 637377540:2834 792524584:5100 1069841780:5179 1352921468:4408 "
                + "1592998080:2744");
        put(Language.JAPANESE, "016", "16:3782b 183942692:6480b 536046016:1859 637640244:2834 792805300:5100 1070048604:5179 1352822996:4408 "
                + "1592786348:2744");
        put(Language.ENGLISH, "017", "16:1597b 87344904:5193b 363545928:4263b 573049548:2440 705570740:4033 924508440:6760 1291548892:4760");
        put(Language.JAPANESE, "017", "16:1597b 87387708:5193b 364977836:4263b 574539412:2440 707046552:4033 926052752:6760 1293581040:4764");
        put(Language.ENGLISH, "018", "16:1709 84767520:1499 165357228:4778 424118704:6974");
        put(Language.JAPANESE, "018", "16:1709 84759256:1499 165289048:4778 424222400:6974");
        put(Language.ENGLISH, "019", "16:28887b 1320322644:5995b 1638422156:1410 1714374168:1670b 1806044880:2425 1937609736:1574 "
                + "2023546760:1650 2113553256:1528 2197337816:4546 2445721012:2218 2566140476:7167");
        put(Language.JAPANESE, "019", "16:28887b 1324789684:5995b 1643025796:1410 1718968700:1670b 1810748428:2425 1942271996:1574 "
                + "2028251256:1650 2118285228:1528 2202034028:4546 2450338368:2218 2570790688:7167");
        put(Language.ENGLISH, "020", "16:848");
        put(Language.JAPANESE, "020", "16:848");
        put(Language.ENGLISH, "021", "16:3720b 203966320:3962b 418886756:6172");
        put(Language.JAPANESE, "021", "16:3720b 204098860:3962b 418869184:6172");
        put(Language.ENGLISH, "022", "16:2747");
        put(Language.JAPANESE, "022", "16:2747");
        put(Language.ENGLISH, "024", "16:3777b 203939416:6448");
        put(Language.JAPANESE, "024", "16:3777b 204078592:6448");
        put(Language.ENGLISH, "027", "16:814b 42085708:7481 447896256:1439 526298144:1160");
        put(Language.JAPANESE, "027", "16:814b 42085708:7480b 447888056:1439 526333892:1160");
        put(Language.ENGLISH, "029", "16:6648 362326952:3403 549208352:6980 930114820:3994 1148494148:1470 1225595976:6794 1596274408:1009 "
                + "1650800068:6009");
        put(Language.JAPANESE, "029", "16:6648 362771940:3403 550097900:6980 931311200:3994 1149721348:1470 1226833448:6794 1597688400:1009 "
                + "1652091912:6009");
    }

    private static void put(Language language, String number, String table) {
        List<Scene> scenes = new ArrayList<>();
        for (String scene : table.split(" ")) {
            int colon = scene.indexOf(':');
            boolean otherRate = scene.endsWith("b");
            scenes.add(new Scene(Long.parseLong(scene.substring(0, colon)), Integer.parseInt(scene.substring(colon + 1, scene.length() - (otherRate ? 1 : 0))), otherRate));
        }
        Original file = Cutscenes.ALL.stream().filter(o -> o.language() == language && o.number().equals(number)).findFirst().orElseThrow(IllegalStateException::new);
        SCENES.put(file, Collections.unmodifiableList(scenes));
    }

    /** The cutscenes of a file, in its order. */
    public static List<Scene> scenes(Original file) {
        return SCENES.get(file);
    }

    /** What the index says, as Upstream's launcher writes it (launcher_src/movies.odin, discard_task). */
    static String text(Original file) {
        StringBuilder s = new StringBuilder();
        for (Scene scene : scenes(file)) s.append(scene.line());
        return s.toString();
    }

    static Path path(Path original) {
        return original.resolveSibling(original.getFileName() + ".heads");
    }

    /**
     * Writes the index of a file in the game's folder, in one step, unless there is one with all of its cutscenes: another program's is as
     * good. For whatever is about to put a stand-in there, before it does.
     */
    static void put(Path game, Original file) throws IOException {
        Path index = path(file.in(game));
        if (complete(index, file)) return;
        Files.createDirectories(index.getParent());
        Path part = DepotPlan.part(index);
        Folders.before.run();
        try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (ByteBuffer bytes = ByteBuffer.wrap(text(file).getBytes(StandardCharsets.US_ASCII)); bytes.hasRemaining(); ) out.write(bytes);
            out.force(true); // (on the storage itself, before the stand-in that needs it: a power cut would leave an empty one)
        }
        Folders.move(part, index);
    }

    private static boolean complete(Path index, Original file) throws IOException {
        if (!Files.isRegularFile(index)) return false;
        String text = new String(Files.readAllBytes(index), StandardCharsets.ISO_8859_1);
        for (Scene scene : scenes(file)) {
            if (!("\n" + text).contains("\n" + scene.place() + " ")) return false;
        }
        return text.endsWith("\n");
    }

    /**
     * Gives every stand-in in the game's folder its index: those of an App before this have none. Nothing else changes. Not while a game runs
     * or its files are being moved; over in a moment.
     *
     * @return how many were missing
     */
    public static int completeAll(Path game) throws IOException {
        int missing = 0;
        for (Map.Entry<Original, Cutscenes.State> file : Cutscenes.look(game).there().entrySet()) {
            boolean standIn = file.getValue() == Cutscenes.State.STAND_IN || file.getValue() == Cutscenes.State.SMALLER;
            if (!standIn || complete(path(file.getKey().in(game)), file.getKey())) continue;
            put(game, file.getKey());
            missing++;
        }
        return missing;
    }
}
