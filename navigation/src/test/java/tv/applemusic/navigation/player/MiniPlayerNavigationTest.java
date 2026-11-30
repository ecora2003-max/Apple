package tv.applemusic.navigation.player;

import java.util.EnumSet;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;

import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;
import static tv.applemusic.navigation.player.MiniPlayerNavigation.Action;
import static tv.applemusic.navigation.player.MiniPlayerNavigation.Layout;

public final class MiniPlayerNavigationTest {
    public static void main(String[] args) {
        matchesNativeLayoutReadingOrder();
        entersCurrentItemAndSkipsUnavailable();
        mirrorsPhysicalLeftAndRightInRtl();
        System.out.println("MiniPlayerNavigationTest passed (3 scenarios)");
    }

    private static void matchesNativeLayoutReadingOrder() {
        verify(Layout.COMPACT, List.of(Action.CURRENT_ITEM, Action.PLAY_PAUSE, Action.NEXT));
        verify(Layout.WIDE, List.of(Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT, Action.CURRENT_ITEM, Action.MORE));
        verify(Layout.WIDER, List.of(Action.SHUFFLE, Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT,
                Action.REPEAT, Action.CURRENT_ITEM, Action.MORE));
        verify(Layout.WIDEST, List.of(Action.SHUFFLE, Action.PREVIOUS, Action.PLAY_PAUSE, Action.NEXT,
                Action.REPEAT, Action.CURRENT_ITEM, Action.MORE, Action.LYRICS, Action.QUEUE));
    }

    private static void verify(Layout layout, List<Action> order) {
        EnumSet<Action> visible = EnumSet.copyOf(order);
        assert Layout.fromNativeControls(visible) == layout;
        NavigationGraph graph = layout.graph(visible, false);
        assert layout.entry(visible).equals(Action.CURRENT_ITEM.key);
        assert graph.move(order.get(0).key, LEFT, false, ignored -> null) == null;
        for (int i = 0; i + 1 < order.size(); i++) {
            assert graph.move(order.get(i).key, RIGHT, false, ignored -> null).node.key.equals(order.get(i + 1).key);
        }
        assert graph.move(order.get(order.size() - 1).key, RIGHT, false, ignored -> null) == null;
    }

    private static void entersCurrentItemAndSkipsUnavailable() {
        EnumSet<Action> visible = EnumSet.of(Action.PREVIOUS, Action.CURRENT_ITEM, Action.QUEUE);
        NavigationGraph graph = Layout.WIDEST.graph(visible, false);
        assert Layout.WIDEST.entry(visible).equals(Action.CURRENT_ITEM.key);
        assert graph.move(Action.PREVIOUS.key, RIGHT, false, ignored -> null).node.key.equals(Action.CURRENT_ITEM.key);
        assert graph.move(Action.CURRENT_ITEM.key, RIGHT, false, ignored -> null).node.key.equals(Action.QUEUE.key);
        assert graph.move(Action.CURRENT_ITEM.key, UP, false, ignored -> null) == null;
        assert Layout.WIDEST.entry(EnumSet.noneOf(Action.class)) == null;
        assert Layout.WIDEST.entry(EnumSet.of(Action.PREVIOUS, Action.PLAY_PAUSE)).equals(Action.PLAY_PAUSE.key);
        assert Layout.WIDEST.entry(EnumSet.of(Action.PREVIOUS, Action.MORE)).equals(Action.PREVIOUS.key);
    }

    private static void mirrorsPhysicalLeftAndRightInRtl() {
        EnumSet<Action> visible = EnumSet.copyOf(Layout.WIDER.actions);
        NavigationGraph graph = Layout.WIDER.graph(visible, true);
        assert Layout.WIDER.entry(visible).equals(Action.CURRENT_ITEM.key);
        assert graph.move(Action.PLAY_PAUSE.key, LEFT, false, ignored -> null).node.key.equals(Action.NEXT.key);
        assert graph.move(Action.PLAY_PAUSE.key, RIGHT, false, ignored -> null).node.key.equals(Action.PREVIOUS.key);
    }
}
