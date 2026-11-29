package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Layout order of the native connected-device Cast controller dialog. */
final class CastDialogNavigation {
    static final String ROUTE = "player-cast-controller";
    static final String SCOPE = "cast-dialog";
    static final String TRANSPORT = "cast-transport";
    static final String VOLUME = "cast-volume";
    static final String CONNECTION = "cast-connection";

    enum Action {
        PREVIOUS(TRANSPORT, "skip-back"),
        PLAY(TRANSPORT, "play-pause"),
        NEXT(TRANSPORT, "skip-forward"),
        RANGE(VOLUME, "volume"),
        DISCONNECT(CONNECTION, "disconnect");

        final Key key;

        Action(String group, String item) {
            key = new Key(group, item);
        }
    }

    static NavigationGraph graph(Set<Action> available, boolean rtl) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        String previous = null;
        for (List<Action> row : List.of(List.of(Action.PREVIOUS, Action.PLAY, Action.NEXT),
                List.of(Action.RANGE), List.of(Action.DISCONNECT))) {
            String group = row.get(0).key.group;
            List<Node> nodes = new ArrayList<>();
            for (Action action : row) nodes.add(new Node(action.key, "native-cast-action", available.contains(action)));
            if (rtl && TRANSPORT.equals(group)) Collections.reverse(nodes);
            builder.group(group, NavigationGraph.Layout.HORIZONTAL, nodes,
                    TRANSPORT.equals(group) ? Action.PLAY.key : row.get(0).key);
            if (row.stream().noneMatch(available::contains)) continue;
            if (previous != null) {
                builder.boundary(previous, Direction.DOWN, Edge.enter(group));
                builder.boundary(group, Direction.UP, Edge.enter(previous));
            } else {
                builder.entryGroup(group);
            }
            previous = group;
        }
        return builder.build();
    }

    private CastDialogNavigation() {}
}
