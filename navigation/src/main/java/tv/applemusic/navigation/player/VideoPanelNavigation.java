package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.mode.NativeEditMode;

/** Directions over mounted actions in the native video overlay. */
public final class VideoPanelNavigation {
    public static final String ROUTE = "full-screen-video";
    public static final String SCOPE = "video-overlay";
    public static final NativeEditMode.Rules SEEK_RULES =
            NativeEditMode.Rules.range(NativeEditMode.Axis.HORIZONTAL, 5000, 160, 650, 3);
    private static final String TRANSPORT = "video-transport";
    private static final String AUXILIARY = "video-auxiliary";
    private static final String OPTIONS = "video-track-options";
    private static final String SEEK = "video-seek";

    public enum Action {
        BACKWARD(TRANSPORT, "skip-backward"),
        PLAY_PAUSE(TRANSPORT, "play-pause"),
        FORWARD(TRANSPORT, "skip-forward"),
        EXIT(AUXILIARY, "exit"),
        MUTE(AUXILIARY, "mute"),
        PROGRESS(SEEK, "progress"),
        LANGUAGES(OPTIONS, "audio-languages"),
        SUBTITLES(OPTIONS, "subtitles"),
        OVERFLOW(OPTIONS, "track-options");

        public final Key key;

        Action(String group, String item) {
            key = new Key(group, item);
        }
    }

    private static final List<Action> TRANSPORT_ROW =
            List.of(Action.BACKWARD, Action.PLAY_PAUSE, Action.FORWARD);
    private static final List<Action> AUXILIARY_ROW = List.of(Action.EXIT, Action.MUTE);
    private static final List<Action> OPTIONS_ROW = List.of(Action.LANGUAGES, Action.SUBTITLES, Action.OVERFLOW);

    public static NavigationGraph graph(Set<Action> mounted, Action preferred, boolean rtl) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(ROUTE, SCOPE);
        addRow(graph, TRANSPORT, TRANSPORT_ROW, Action.PLAY_PAUSE, mounted, rtl);
        addRow(graph, AUXILIARY, AUXILIARY_ROW, Action.EXIT, mounted, rtl);
        addRow(graph, SEEK, List.of(Action.PROGRESS), Action.PROGRESS, mounted, rtl);
        addRow(graph, OPTIONS, OPTIONS_ROW, Action.LANGUAGES, mounted, rtl);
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
        if (mounted.contains(Action.PROGRESS)) {
            if (TRANSPORT_ROW.stream().anyMatch(mounted::contains)) {
                graph.boundary(TRANSPORT, Direction.DOWN, Edge.enter(SEEK));
                graph.boundary(SEEK, Direction.UP, Edge.enter(TRANSPORT));
            } else if (AUXILIARY_ROW.stream().anyMatch(mounted::contains)) {
                graph.boundary(AUXILIARY, Direction.DOWN, Edge.enter(SEEK));
                graph.boundary(SEEK, Direction.UP, Edge.enter(AUXILIARY));
            }
        }
        if (hasTrackOptions(mounted)) {
            String above = mounted.contains(Action.PROGRESS) ? SEEK
                    : TRANSPORT_ROW.stream().anyMatch(mounted::contains) ? TRANSPORT
                    : AUXILIARY_ROW.stream().anyMatch(mounted::contains) ? AUXILIARY : null;
            if (above != null) {
                graph.boundary(above, Direction.DOWN, Edge.enter(OPTIONS));
                graph.boundary(OPTIONS, Direction.UP, Edge.enter(above));
            }
        }
        return graph.build();
    }

    public static boolean hasTrackOptions(Set<Action> mounted) {
        return OPTIONS_ROW.stream().anyMatch(mounted::contains);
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
