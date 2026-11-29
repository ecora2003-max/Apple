package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;

/** The song pane's native control rows, independent of playback value and focus. */
final class PlayerPanelNavigation {
    static final String ROUTE = "full-player";
    static final String SCOPE = "player-song-panel";
    static final String ARTWORK = "player-artwork";
    static final String IDENTITY = "player-title";
    static final String SEEK = "player-seek";
    static final String TRANSPORT = "player-transport";
    static final String AUXILIARY = "player-auxiliary";

    enum Action {
        VIDEO(ARTWORK, "video"),
        TITLE(IDENTITY, "title"),
        ARTIST(IDENTITY, "artist"),
        REACTION(IDENTITY, "reaction"),
        FAVORITE(IDENTITY, "favorite"),
        MORE(IDENTITY, "more"),
        PROGRESS(SEEK, "progress"),
        PREVIOUS(TRANSPORT, "previous"),
        PLAY_PAUSE(TRANSPORT, "play-pause"),
        NEXT(TRANSPORT, "next"),
        LYRICS(AUXILIARY, "lyrics"),
        OUTPUT(AUXILIARY, "output"),
        QUEUE(AUXILIARY, "queue");

        final Key key;

        Action(String group, String id) {
            key = new Key(group, id);
        }
    }

    private static final List<List<Action>> ROWS = List.of(
            List.of(Action.VIDEO), List.of(Action.TITLE, Action.ARTIST, Action.REACTION, Action.FAVORITE, Action.MORE),
            List.of(Action.PROGRESS),
            List.of(Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT),
            List.of(Action.LYRICS, Action.OUTPUT, Action.QUEUE));

    static Key entry(Set<Action> available) {
        if (available.contains(Action.PLAY_PAUSE)) return Action.PLAY_PAUSE.key;
        for (Action action : Action.values()) {
            if (available.contains(action)) return action.key;
        }
        return null;
    }

    static NavigationGraph graph(Set<Action> available, boolean rtl) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        Key entry = entry(available);
        if (entry != null) builder.entryItem(entry);
        String prior = null;
        for (List<Action> row : ROWS) {
            String group = row.get(0).key.group;
            List<NavigationGraph.Node> items = new ArrayList<>();
            for (Action action : row) {
                items.add(new NavigationGraph.Node(action.key, "player-action", available.contains(action)));
            }
            if (rtl) Collections.reverse(items);
            builder.group(group, NavigationGraph.Layout.HORIZONTAL, items,
                    group.equals(TRANSPORT) ? Action.PLAY_PAUSE.key : row.get(0).key);
            if (row.stream().noneMatch(available::contains)) continue;
            if (prior != null) {
                builder.boundary(prior, Direction.DOWN, Edge.enter(group));
                builder.boundary(group, Direction.UP, Edge.enter(prior));
            }
            prior = group;
        }
        return builder.build();
    }

    private PlayerPanelNavigation() {}
}
