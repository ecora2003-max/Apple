package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;

/** Stable instance order of one actual native audio- or subtitle-language list. */
public final class VideoTrackSheetNavigation {
    private static final String GROUP = "video-language-options";

    private VideoTrackSheetNavigation() {}

    public static Key track(int id) { return new Key(GROUP, Integer.toString(id)); }

    public static String scope(int menu) { return GROUP + menu; }

    public static Map<Key, Integer> slots(List<Key> instanceKeys) {
        Map<Key, Integer> slots = new LinkedHashMap<>();
        Set<Key> ambiguous = new HashSet<>();
        for (int index = 0; index < instanceKeys.size(); index++) {
            Key key = instanceKeys.get(index);
            if (key != null && slots.putIfAbsent(key, index) != null) ambiguous.add(key);
        }
        slots.keySet().removeAll(ambiguous);
        return slots;
    }

    public static NavigationGraph graph(int menu, Set<Key> tracks) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(VideoPanelNavigation.ROUTE, scope(menu));
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (Key key : tracks) nodes.add(new NavigationGraph.Node(key, "native-track-option", true));
        if (!nodes.isEmpty()) {
            graph.group(GROUP, NavigationGraph.Layout.VERTICAL, nodes, nodes.get(0).key);
        }
        return graph.build();
    }
}
