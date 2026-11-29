package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Original timed lines and fixed native controls in the expanded lyrics pane. */
final class LyricsPanelNavigation {
    static final String ROUTE = "full-player";
    static final String SCOPE = "player-lyrics-panel";
    static final String TITLE = "lyrics-title";
    static final String LINES = "lyrics-lines";
    static final String TRANSPORT = "lyrics-transport";
    static final String AUXILIARY = "lyrics-auxiliary";
    static final Key PLAY = new Key(TRANSPORT, "play-pause");

    static Key line(long song, long nativeLineId) {
        return new Key(LINES, song + ":" + nativeLineId);
    }

    static NavigationGraph graph(List<Node> title, List<Node> lines, List<Node> transport,
            List<Node> auxiliary, Key entry, boolean rtl) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        if (entry != null) builder.entryItem(entry);
        String prior = null;
        for (List<Node> row : List.of(title, lines, transport, auxiliary)) {
            if (row.isEmpty()) continue;
            String group = row.get(0).key.group;
            boolean vertical = LINES.equals(group);
            List<Node> ordered = new ArrayList<>(row);
            if (rtl && !vertical) Collections.reverse(ordered);
            Key preferred = ordered.stream().anyMatch(node -> node.key.equals(PLAY)) ? PLAY : null;
            builder.group(group, vertical ? NavigationGraph.Layout.VERTICAL : NavigationGraph.Layout.HORIZONTAL,
                    ordered, preferred);
            if (row.stream().noneMatch(node -> node.available)) continue;
            if (prior != null) {
                builder.boundary(prior, Direction.DOWN, Edge.enter(group));
                builder.boundary(group, Direction.UP, Edge.enter(prior));
            }
            prior = group;
        }
        return builder.build();
    }

    private LyricsPanelNavigation() {}
}
