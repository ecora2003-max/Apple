package tv.applemusic.navigation.player;

import java.util.Arrays;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class QueuePanelNavigationTest {
    public static void main(String[] args) {
        followsQueueSectionsAndSkipsStaticHeadings();
        preservesIndependentInstancesOfTheSameMedia();
        handlesMissingPlayAndOptionalControls();
        System.out.println("QueuePanelNavigationTest passed (3 scenarios)");
    }

    private static void followsQueueSectionsAndSkipsStaticHeadings() {
        Key history = row(1, "history:A");
        Key next = row(4, "instance:14");
        Key autoplay = row(9, "instance:16");
        Key toggle = row(8, "toggle");
        Key play = QueuePanelNavigation.PLAY;
        NavigationGraph graph = QueuePanelNavigation.graph(Arrays.asList(
                node(history, true), node(next, true), node(toggle, false),
                node(autoplay, true), node(play, true)), false);
        assert graph.entry(ignored -> null).key.equals(play);
        assert step(graph, history, Direction.DOWN).equals(next);
        assert step(graph, next, Direction.DOWN).equals(autoplay);
        assert step(graph, autoplay, Direction.DOWN).equals(play);
        assert step(graph, play, Direction.UP).equals(autoplay);
        assert QueuePanelNavigation.section(11) == null;
        assert QueuePanelNavigation.section(12) == null;
    }

    private static void preservesIndependentInstancesOfTheSameMedia() {
        Key first = row(4, "instance:25");
        Key second = row(4, "instance:27");
        List<QueuePanelNavigation.Target> nativeOrder = List.of(node(first, true), node(second, true));
        NavigationGraph graph = QueuePanelNavigation.graph(nativeOrder, false);
        assert step(graph, first, Direction.DOWN).equals(second);
        NavigationGraph updated = QueuePanelNavigation.graph(List.of(node(second, true), node(first, true)), false);
        assert step(updated, first, Direction.UP).equals(second);
    }

    private static void handlesMissingPlayAndOptionalControls() {
        Key clear = row(0, "clear");
        Key previous = new Key(QueuePanelNavigation.TRANSPORT, "previous");
        Key next = new Key(QueuePanelNavigation.TRANSPORT, "next");
        List<QueuePanelNavigation.Target> nativeNodes = List.of(node(clear, false), node(previous, true), node(next, true));
        NavigationGraph graph = QueuePanelNavigation.graph(nativeNodes, true);
        assert graph.entry(ignored -> null).key.equals(previous);
        assert graph.available(clear) == null;
        assert step(graph, previous, Direction.LEFT).equals(next);
    }

    private static Key row(int type, String item) {
        return new Key(QueuePanelNavigation.section(type), item);
    }

    private static QueuePanelNavigation.Target node(Key key, boolean available) {
        return new QueuePanelNavigation.Target(key, available);
    }

    private static Key step(NavigationGraph graph, Key current, Direction direction) {
        return graph.move(current, direction, false, ignored -> null).node.key;
    }
}
