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
        longUpTargetsActualArtistAndDownResumesTheExactVerse();
        absentArtistUsesFirstActualHeaderActionAndRtlMirrorsTheRow();
        System.out.println("LyricsPanelNavigationTest passed (5 scenarios)");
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

    private static void longUpTargetsActualArtistAndDownResumesTheExactVerse() {
        Key artwork = new Key(LyricsPanelNavigation.TITLE, "artwork");
        Key artist = LyricsPanelNavigation.ARTIST;
        Key favorite = new Key(LyricsPanelNavigation.TITLE, "favorite");
        Key more = new Key(LyricsPanelNavigation.TITLE, "more");
        Key first = LyricsPanelNavigation.line(34, 10), last = LyricsPanelNavigation.line(34, 24);
        NavigationGraph graph = LyricsPanelNavigation.graph(List.of(node(artwork), node(artist), node(favorite), node(more)),
                List.of(node(first), node(last)), List.of(), List.of(), first, false);
        assert graph.hasHold(last, Direction.UP, group -> more);
        assert graph.move(last, Direction.UP, true, group -> more).node.key.equals(artist);
        assert graph.move(last, Direction.UP, false, group -> null).node.key.equals(first);
        assert graph.move(first, Direction.UP, false, group -> null) == null;
        assert graph.move(artist, Direction.RIGHT, false, group -> null).node.key.equals(favorite);
        assert graph.move(favorite, Direction.RIGHT, false, group -> null).node.key.equals(more);
        assert graph.move(more, Direction.RIGHT, false, group -> null) == null;
        assert graph.move(more, Direction.LEFT, false, group -> null).node.key.equals(favorite);
        assert graph.move(favorite, Direction.LEFT, false, group -> null).node.key.equals(artist);
        assert graph.move(artist, Direction.LEFT, false, group -> null).node.key.equals(artwork);
        assert graph.move(more, Direction.DOWN, false, group -> last).node.key.equals(last);
    }

    private static void absentArtistUsesFirstActualHeaderActionAndRtlMirrorsTheRow() {
        Key artist = LyricsPanelNavigation.ARTIST, line = LyricsPanelNavigation.line(34, 19);
        Key favorite = new Key(LyricsPanelNavigation.TITLE, "favorite");
        List<Node> hidden = List.of(new Node(artist, "native-action", false));
        NavigationGraph missing = LyricsPanelNavigation.graph(hidden, List.of(node(line)), List.of(), List.of(), line, false);
        assert !missing.hasHold(line, Direction.UP, group -> null);
        NavigationGraph favoriteOnly = LyricsPanelNavigation.graph(List.of(hidden.get(0), node(favorite)),
                List.of(node(line)), List.of(), List.of(), line, false);
        assert favoriteOnly.move(line, Direction.UP, true, group -> null).node.key.equals(favorite);
        NavigationGraph rtl = LyricsPanelNavigation.graph(List.of(node(artist), node(favorite)),
                List.of(node(line)), List.of(), List.of(), line, true);
        assert rtl.move(line, Direction.UP, true, group -> favorite).node.key.equals(artist);
        assert rtl.move(artist, Direction.LEFT, false, group -> null).node.key.equals(favorite);
    }

    private static NavigationGraph lyrics(List<Node> lines) {
        return LyricsPanelNavigation.graph(List.of(), lines, List.of(node(LyricsPanelNavigation.PLAY)),
                List.of(), LyricsPanelNavigation.PLAY, false);
    }

    private static Node node(Key key) { return new Node(key, "native-action", true); }
}
