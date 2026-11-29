package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;

/** Stable order of the committed original queue adapter and the existing player footer controls. */
final class QueuePanelNavigation {
    static final String ROUTE = "full-player";
    static final String SCOPE = "player-queue-panel";
    static final String HEADER = "queue-current";
    static final String TRANSPORT = "queue-transport";
    static final String AUXILIARY = "queue-auxiliary";
    private static final String REORDER = "queue-reorder";
    static final Key PLAY = new Key(TRANSPORT, "play-pause");

    static final class Target {
        final Key key;
        final boolean available;

        Target(Key key, boolean available) {
            this.key = key;
            this.available = available;
        }
    }

    static String section(int nativeRowType) {
        switch (nativeRowType) {
            case 0:
            case 1:
                return "queue-history";
            case 3:
            case 4:
            case 5:
                return "queue-up-next";
            case 6:
            case 7:
                return "queue-continue";
            case 8:
            case 9:
                return "queue-autoplay";
            default:
                return null;
        }
    }

    static Key first(List<Target> targets, Key preferred) {
        Key first = null;
        for (Target target : targets) {
            if (!target.available) continue;
            if (target.key.equals(preferred)) return preferred;
            if (first == null) first = target.key;
        }
        return first;
    }

    static Key reorderKey(Key track) {
        return new Key(REORDER, track.item);
    }

    static boolean canReorder(int index, Map<Integer, Integer> types) {
        Integer type = types.get(index);
        return editableType(type) && (type.equals(types.get(index - 1)) || type.equals(types.get(index + 1)));
    }

    private static boolean editableType(Integer type) {
        return type != null && (type == 4 || type == 7);
    }

    static int adjacentLimit(int index, int direction, Map<Integer, Integer> types) {
        Integer type = types.get(index);
        if (!editableType(type)) return index;
        int limit = index;
        while (type.equals(types.get(limit + direction))) limit += direction;
        return limit;
    }

    static NavigationGraph graph(List<Target> targets, boolean rtl) {
        return graph(targets, Collections.emptySet(), rtl);
    }

    static NavigationGraph graph(List<Target> targets, Set<Key> reorderTracks, boolean rtl) {
        Map<String, List<NavigationGraph.Node>> groups = new LinkedHashMap<>();
        for (Target target : targets) {
            List<NavigationGraph.Node> group = groups.computeIfAbsent(target.key.group, ignored -> new ArrayList<>());
            NavigationGraph.Node node = new NavigationGraph.Node(target.key, "queue-action", target.available);
            if (rtl && horizontal(target.key.group)) group.add(0, node);
            else group.add(node);
        }
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        Key entry = first(targets, PLAY);
        if (entry != null) builder.entryItem(entry);
        String prior = null;
        for (Map.Entry<String, List<NavigationGraph.Node>> group : groups.entrySet()) {
            String id = group.getKey();
            Key defaultEntry = TRANSPORT.equals(id) && group.getValue().stream().anyMatch(item -> PLAY.equals(item.key))
                    ? PLAY : null;
            builder.group(id, horizontal(id) ? NavigationGraph.Layout.HORIZONTAL : NavigationGraph.Layout.VERTICAL,
                    group.getValue(), defaultEntry);
            if (group.getValue().stream().noneMatch(item -> item.available)) continue;
            if (prior != null) {
                builder.boundary(prior, Direction.DOWN, Edge.enter(id));
                builder.boundary(id, Direction.UP, Edge.enter(prior));
            }
            prior = id;
        }
        if (!reorderTracks.isEmpty()) {
            List<NavigationGraph.Node> handles = new ArrayList<>();
            Direction towardsHandle = rtl ? Direction.LEFT : Direction.RIGHT;
            Direction towardsTrack = rtl ? Direction.RIGHT : Direction.LEFT;
            for (Target target : targets) {
                if (!target.available || !reorderTracks.contains(target.key)) continue;
                Key handle = reorderKey(target.key);
                handles.add(new NavigationGraph.Node(handle, "queue-reorder", true));
                builder.edge(target.key, towardsHandle, Edge.to(handle));
                builder.edge(handle, towardsTrack, Edge.to(target.key));
                builder.edge(handle, Direction.UP, Edge.stop());
                builder.edge(handle, Direction.DOWN, Edge.stop());
            }
            if (!handles.isEmpty()) builder.group(REORDER, NavigationGraph.Layout.VERTICAL, handles, null);
        }
        return builder.build();
    }

    private static boolean horizontal(String group) {
        return HEADER.equals(group) || TRANSPORT.equals(group) || AUXILIARY.equals(group);
    }

    private QueuePanelNavigation() {}
}
