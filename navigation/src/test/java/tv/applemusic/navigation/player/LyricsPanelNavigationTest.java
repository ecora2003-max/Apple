package tv.applemusic.navigation.player;

import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

public final class LyricsPanelNavigationTest {
    public static void main(String[] args) {
        scrollsNativeTimedLinesWithoutMovingTheirSelection();
        stableLinesSurviveChangesAroundTheCurrentLine();
        sameLineIdsInAnotherSongDoNotRestoreOldFocus();
        System.out.println("LyricsPanelNavigationTest passed (3 scenarios)");
    }

    private static void scrollsNativeTimedLinesWithoutMovingTheirSelection() {
        Key title = new Key(LyricsPanelNavigation.TITLE, "more");
        Key lineA = LyricsPanelNavigation.line(12, 20);
        Key lineB = LyricsPanelNavigation.line(12, 64);
        Key play = LyricsPanelNavigation.PLAY;
        NavigationGraph graph = LyricsPanelNavigation.graph(List.of(node(title)),
                List.of(node(lineA), node(lineB)), List.of(node(play)), List.of(), play, false);
        assert graph.entry(ignored -> null).key.equals(play);
        assert graph.move(title, Direction.DOWN, false, ignored -> null).node.key.equals(lineA);
        assert graph.move(lineA, Direction.DOWN, false, ignored -> null).node.key.equals(lineB);
        assert graph.move(lineB, Direction.LEFT, false, ignored -> null) == null;
        assert graph.move(lineB, Direction.DOWN, false, ignored -> null).node.key.equals(play);
    }

    private static void stableLinesSurviveChangesAroundTheCurrentLine() {
        Key first = LyricsPanelNavigation.line(12, 20);
        Key kept = LyricsPanelNavigation.line(12, 49);
        Key inserted = LyricsPanelNavigation.line(12, 31);
        Key play = LyricsPanelNavigation.PLAY;
        NavigationGraph initial = lyrics(List.of(node(first), node(kept)));
        NavigationGraph changed = lyrics(List.of(node(first), node(inserted), node(kept)));
        assert changed.restore(initial.cursor(kept), ignored -> null).key.equals(kept);
        assert changed.move(kept, Direction.UP, false, ignored -> null).node.key.equals(inserted);
        assert changed.entry(ignored -> null).key.equals(play);
    }

    private static void sameLineIdsInAnotherSongDoNotRestoreOldFocus() {
        Key old = LyricsPanelNavigation.line(12, 1);
        Key now = LyricsPanelNavigation.line(13, 1);
        assert !old.equals(now);
        assert lyrics(List.of(node(now))).available(old) == null;
    }

    private static NavigationGraph lyrics(List<Node> lines) {
        return LyricsPanelNavigation.graph(List.of(), lines, List.of(node(LyricsPanelNavigation.PLAY)),
                List.of(), LyricsPanelNavigation.PLAY, false);
    }

    private static Node node(Key key) { return new Node(key, "native-action", true); }
}
