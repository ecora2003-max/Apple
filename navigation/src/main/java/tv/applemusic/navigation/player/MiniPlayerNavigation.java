package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;

/** Logical reading order of the original 1614 mini-player layout variants. */
final class MiniPlayerNavigation {
    static final String ROUTE = "shared-player";
    static final String SCOPE = "mini-player";
    static final String GROUP = "mini-player-actions";

    enum Action {
        SHUFFLE("shuffle"), PREVIOUS("previous"), PLAY_PAUSE("play-pause"), NEXT("next"),
        REPEAT("repeat"), CURRENT_ITEM("current-item"), MORE("more"), LYRICS("lyrics"), QUEUE("queue");

        final NavigationGraph.Key key;

        Action(String id) {
            key = new NavigationGraph.Key(GROUP, id);
        }
    }

    enum Layout {
        COMPACT(List.of(Action.CURRENT_ITEM, Action.PLAY_PAUSE, Action.NEXT)),
        WIDE(List.of(Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT, Action.CURRENT_ITEM, Action.MORE)),
        WIDER(List.of(Action.SHUFFLE, Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT, Action.REPEAT,
                Action.CURRENT_ITEM, Action.MORE)),
        WIDEST(List.of(Action.SHUFFLE, Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT, Action.REPEAT,
                Action.CURRENT_ITEM, Action.MORE, Action.LYRICS, Action.QUEUE));

        final List<Action> actions;

        Layout(List<Action> actions) {
            this.actions = actions;
        }

        static Layout fromNativeControls(Set<Action> inflated) {
            if (inflated.contains(Action.QUEUE)) return WIDEST;
            if (inflated.contains(Action.SHUFFLE)) return WIDER;
            return inflated.contains(Action.PREVIOUS) ? WIDE : COMPACT;
        }

        NavigationGraph.Key entry(Set<Action> available) {
            if (available.contains(Action.CURRENT_ITEM)) return Action.CURRENT_ITEM.key;
            if (available.contains(Action.PLAY_PAUSE)) return Action.PLAY_PAUSE.key;
            for (Action action : actions) {
                if (available.contains(action)) return action.key;
            }
            return null;
        }

        NavigationGraph graph(Set<Action> available, boolean rtl) {
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            for (int i = 0; i < actions.size(); i++) {
                Action action = actions.get(rtl ? actions.size() - 1 - i : i);
                nodes.add(new NavigationGraph.Node(action.key, "player-action", available.contains(action)));
            }
            return new NavigationGraph.Builder(ROUTE, SCOPE)
                    .group(GROUP, NavigationGraph.Layout.HORIZONTAL, nodes, entry(available))
                    .build();
        }
    }

    private MiniPlayerNavigation() {}
}
