package tv.applemusic.navigation.player;

import java.util.EnumSet;

import tv.applemusic.navigation.NavigationGraph;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;
import static tv.applemusic.navigation.player.PlayerPanelNavigation.Action;

public final class PlayerPanelNavigationTest {
    public static void main(String[] args) {
        preservesPlayEntryWithIndependentGroups();
        routesThroughTheSeekBarWithoutEditing();
        skipsUnavailableCastAndVideoInBothDirections();
        System.out.println("PlayerPanelNavigationTest passed (3 scenarios)");
    }

    private static void preservesPlayEntryWithIndependentGroups() {
        NavigationGraph graph = PlayerPanelNavigation.graph(EnumSet.allOf(Action.class), false);
        assert graph.entry(group -> null).key.equals(Action.PLAY_PAUSE.key);
        assert graph.move(Action.PLAY_PAUSE.key, RIGHT, false, group -> null).node.key.equals(Action.NEXT.key);
        assert graph.move(Action.PLAY_PAUSE.key, LEFT, false, group -> null).node.key.equals(Action.PREVIOUS.key);
        assert graph.move(Action.PLAY_PAUSE.key, DOWN, false, group -> null).node.key.equals(Action.LYRICS.key);
        assert graph.move(Action.LYRICS.key, UP, false, group -> Action.NEXT.key).node.key.equals(Action.NEXT.key);
    }

    private static void routesThroughTheSeekBarWithoutEditing() {
        NavigationGraph graph = PlayerPanelNavigation.graph(EnumSet.allOf(Action.class), false);
        assert graph.move(Action.PLAY_PAUSE.key, UP, false, group -> null).node.key.equals(Action.PROGRESS.key);
        assert graph.move(Action.PROGRESS.key, LEFT, false, group -> null) == null;
        assert graph.move(Action.PROGRESS.key, UP, false, group -> null).node.key.equals(Action.TITLE.key);
    }

    private static void skipsUnavailableCastAndVideoInBothDirections() {
        EnumSet<Action> visible = EnumSet.of(Action.ARTIST, Action.PLAY_PAUSE, Action.LYRICS, Action.QUEUE);
        NavigationGraph graph = PlayerPanelNavigation.graph(visible, false);
        assert graph.move(Action.PLAY_PAUSE.key, UP, false, group -> null).node.key.equals(Action.ARTIST.key);
        assert graph.move(Action.ARTIST.key, UP, false, group -> null) == null;
        assert graph.move(Action.LYRICS.key, RIGHT, false, group -> null).node.key.equals(Action.QUEUE.key);
        NavigationGraph rtl = PlayerPanelNavigation.graph(visible, true);
        assert rtl.move(Action.LYRICS.key, LEFT, false, group -> null).node.key.equals(Action.QUEUE.key);
    }
}
