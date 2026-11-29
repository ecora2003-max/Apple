package tv.applemusic.navigation.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Visible controls in the native download dialog; the item progress rows are passive. */
final class DownloadingActions {
    static final String ROUTE = "downloading";
    static final String SCOPE = "dialog";
    static final String HEADER = "downloading:header", CONTENT = "downloading:control";
    static final Key BACK = new Key(HEADER, "back");
    static final Key CANCEL_ALL = new Key(HEADER, "cancel-all");
    static final Key PAUSE_RESUME = new Key(CONTENT, "pause-resume");

    private DownloadingActions() {}

    static NavigationGraph graph(boolean back, boolean cancel, boolean pause, boolean rtl) {
        List<Node> header = new ArrayList<>();
        if (back) header.add(new Node(BACK, "action", true));
        if (cancel) header.add(new Node(CANCEL_ALL, "destructive", true));
        NavigationGraph.Builder graph = new NavigationGraph.Builder(ROUTE, SCOPE);
        Key entry = back ? BACK : cancel ? CANCEL_ALL : pause ? PAUSE_RESUME : null;
        if (!header.isEmpty()) {
            if (rtl) Collections.reverse(header);
            graph.group(HEADER, NavigationGraph.Layout.HORIZONTAL, header, entry);
        }
        if (pause) {
            graph.group(CONTENT, NavigationGraph.Layout.VERTICAL,
                    Collections.singletonList(new Node(PAUSE_RESUME, "action", true)), PAUSE_RESUME);
            if (!header.isEmpty()) {
                graph.boundary(HEADER, Direction.DOWN, Edge.to(PAUSE_RESUME));
                graph.boundary(CONTENT, Direction.UP, Edge.enter(HEADER));
            }
        }
        if (entry != null) graph.entryItem(entry);
        return graph.build();
    }
}
