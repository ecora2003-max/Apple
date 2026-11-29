package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;

/** Directions over mounted actions in the native video overlay. */
public final class VideoPanelNavigation {
    public static final String ROUTE = "full-screen-video";
    public static final String SCOPE = "video-overlay";
    private static final String TRANSPORT = "video-transport";
    private static final String AUXILIARY = "video-auxiliary";

    public enum Action {
        BACKWARD(TRANSPORT, "skip-backward"),
        PLAY_PAUSE(TRANSPORT, "play-pause"),
        FORWARD(TRANSPORT, "skip-forward"),
        EXIT(AUXILIARY, "exit"),
        MUTE(AUXILIARY, "mute");

        public final Key key;

        Action(String group, String item) {
            key = new Key(group, item);
        }
    }

    private static final List<Action> TRANSPORT_ROW =
            List.of(Action.BACKWARD, Action.PLAY_PAUSE, Action.FORWARD);
    private static final List<Action> AUXILIARY_ROW = List.of(Action.EXIT, Action.MUTE);

    public static NavigationGraph graph(Set<Action> mounted, Action preferred, boolean rtl) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(ROUTE, SCOPE);
        addRow(graph, TRANSPORT, TRANSPORT_ROW, Action.PLAY_PAUSE, mounted, rtl);
        addRow(graph, AUXILIARY, AUXILIARY_ROW, Action.EXIT, mounted, rtl);
        if (preferred != null && mounted.contains(preferred)) graph.entryItem(preferred.key);
        else if (mounted.contains(Action.PLAY_PAUSE)) graph.entryItem(Action.PLAY_PAUSE.key);
        else for (Action action : Action.values()) {
            if (mounted.contains(action)) {
                graph.entryItem(action.key);
                break;
            }
        }
        if (TRANSPORT_ROW.stream().anyMatch(mounted::contains)
                && AUXILIARY_ROW.stream().anyMatch(mounted::contains)) {
            graph.boundary(TRANSPORT, Direction.UP, Edge.enter(AUXILIARY));
            graph.boundary(AUXILIARY, Direction.DOWN, Edge.enter(TRANSPORT));
        }
        return graph.build();
    }

    private static void addRow(NavigationGraph.Builder graph, String group, List<Action> row,
            Action entry, Set<Action> mounted, boolean rtl) {
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (Action action : row) {
            nodes.add(new NavigationGraph.Node(action.key, "video-action", mounted.contains(action)));
        }
        if (rtl) Collections.reverse(nodes);
        graph.group(group, NavigationGraph.Layout.HORIZONTAL, nodes, entry.key);
    }

    private VideoPanelNavigation() {}
}
