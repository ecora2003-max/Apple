package tv.applemusic.navigation.player;

import java.util.EnumSet;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;

import static tv.applemusic.navigation.player.CastDialogNavigation.Action;

public final class CastDialogNavigationTest {
    public static void main(String[] args) {
        nativeLayout();
        noSessionRange();
        System.out.println("CastDialogNavigationTest passed (2 scenarios)");
    }

    private static void nativeLayout() {
        NavigationGraph graph = CastDialogNavigation.graph(EnumSet.allOf(Action.class), false);
        assert graph.entry(group -> null).key.equals(Action.PLAY.key);
        assert graph.move(Action.PLAY.key, Direction.LEFT, false, group -> null).node.key.equals(Action.PREVIOUS.key);
        assert graph.move(Action.PLAY.key, Direction.DOWN, false, group -> null).node.key.equals(Action.RANGE.key);
        assert graph.move(Action.RANGE.key, Direction.LEFT, false, group -> null) == null;
        assert graph.move(Action.RANGE.key, Direction.DOWN, false, group -> null).node.key.equals(Action.DISCONNECT.key);
    }

    private static void noSessionRange() {
        NavigationGraph graph = CastDialogNavigation.graph(EnumSet.of(Action.PLAY, Action.DISCONNECT), false);
        assert graph.entry(group -> null).key.equals(Action.PLAY.key);
        assert graph.move(Action.PLAY.key, Direction.DOWN, false, group -> null).node.key.equals(Action.DISCONNECT.key);
        assert graph.available(Action.RANGE.key) == null;
    }
}
