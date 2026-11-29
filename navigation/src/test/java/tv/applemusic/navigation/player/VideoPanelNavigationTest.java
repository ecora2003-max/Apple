package tv.applemusic.navigation.player;

import java.util.EnumSet;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.player.VideoPanelNavigation.Action;

public final class VideoPanelNavigationTest {
    public static void main(String[] args) {
        revealsOnlyMountedNativeTransport();
        restoresActualPreviousActionAcrossHide();
        usesOriginalVisibleOptionsAndRtlOrder();
        System.out.println("VideoPanelNavigationTest passed.");
    }

    private static void revealsOnlyMountedNativeTransport() {
        NavigationGraph hidden = VideoPanelNavigation.graph(Set.of(), Action.PLAY_PAUSE, false);
        assert hidden.entry(group -> null) == null;
        NavigationGraph visible = VideoPanelNavigation.graph(
                Set.of(Action.PLAY_PAUSE, Action.FORWARD, Action.EXIT), Action.BACKWARD, false);
        assert visible.entry(group -> null).key.equals(Action.PLAY_PAUSE.key);
        assert visible.available(Action.BACKWARD.key) == null;
        assert visible.move(Action.PLAY_PAUSE.key, Direction.LEFT, false, group -> null) == null;
        assert move(visible, Action.PLAY_PAUSE, Direction.RIGHT).equals(Action.FORWARD.key);
    }

    private static void restoresActualPreviousActionAcrossHide() {
        NavigationGraph visible = VideoPanelNavigation.graph(EnumSet.allOf(Action.class), Action.MUTE, false);
        assert visible.entry(group -> null).key.equals(Action.MUTE.key);
        assert move(visible, Action.MUTE, Direction.DOWN).equals(Action.PLAY_PAUSE.key);
        assert move(visible, Action.PLAY_PAUSE, Direction.UP).equals(Action.EXIT.key);
        NavigationGraph noPriorControl = VideoPanelNavigation.graph(Set.of(Action.EXIT), Action.MUTE, false);
        assert noPriorControl.entry(group -> null).key.equals(Action.EXIT.key);
        assert noPriorControl.move(Action.EXIT.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void usesOriginalVisibleOptionsAndRtlOrder() {
        NavigationGraph rtl = VideoPanelNavigation.graph(EnumSet.allOf(Action.class), null, true);
        assert move(rtl, Action.PLAY_PAUSE, Direction.LEFT).equals(Action.FORWARD.key);
        assert move(rtl, Action.PLAY_PAUSE, Direction.RIGHT).equals(Action.BACKWARD.key);
        assert move(rtl, Action.MUTE, Direction.RIGHT).equals(Action.EXIT.key);
    }

    private static Key move(NavigationGraph graph, Action action, Direction direction) {
        return graph.move(action.key, direction, false, group -> null).node.key;
    }
}
