package tv.applemusic.navigation.search;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

/** Fixture uses actual model-adapter indices, including non-genre rows and filler tiles. */
public final class GenreLandingModelTest {
    public static void main(String[] args) {
        GenreLandingModel model = new GenreLandingModel(Arrays.asList(
                new GenreLandingModel.Row(2, Arrays.asList("a", "b", "c")),
                new GenreLandingModel.Row(5, Arrays.asList("d", null, "e")),
                new GenreLandingModel.Row(7, Arrays.asList("f", null, null))));
        Key a = genre("a");
        Key b = genre("b");
        Key c = genre("c");
        Key d = genre("d");
        Key e = genre("e");
        Key f = genre("f");
        check(model.slots().get(a).index == 2);
        check(model.slots().get(e).index == 5);
        check(model.slots().get(f).index == 7);
        check(model.slots().size() == 7 && model.tiles().size() == 6);
        check(model.tiles().get(4).column == 2);
        NavigationGraph graph = model.graph(c);
        check(graph.entry(g -> null).key.equals(c));
        expect(graph, GenreLandingModel.FIELD, Direction.DOWN, false, a);
        expect(graph, a, Direction.RIGHT, false, b);
        expect(graph, c, Direction.DOWN, false, e);
        expect(graph, e, Direction.LEFT, false, d);
        expect(graph, d, Direction.DOWN, false, f);
        expect(graph, f, Direction.UP, true, GenreLandingModel.FIELD);
        expect(graph, f, Direction.DOWN, false, null);
        expect(graph, a, Direction.UP, false, GenreLandingModel.FIELD);
        GenreLandingModel empty = new GenreLandingModel(Collections.emptyList());
        check(empty.graph(null).entry(g -> null).key.equals(GenreLandingModel.FIELD));
        expect(empty.graph(null), GenreLandingModel.FIELD, Direction.DOWN, false, null);
        reject(Arrays.asList(new GenreLandingModel.Row(0, Arrays.asList("a", "a"))));
        reject(Arrays.asList(new GenreLandingModel.Row(1, Arrays.asList(""))));
        reject(Arrays.asList(new GenreLandingModel.Row(5, Arrays.asList("a")),
                new GenreLandingModel.Row(3, Arrays.asList("b"))));
        System.out.println("Native genre model fixtures passed (slots, holes, keys, boundaries, invalid snapshots).");
    }

    private static Key genre(String id) { return new Key(GenreLandingModel.GRID, id); }

    private static void expect(NavigationGraph graph, Key from, Direction direction, boolean held, Key target) {
        NavigationGraph.Destination result = graph.move(from, direction, held, g -> null);
        check(target == null ? result == null : result != null && target.equals(result.node.key));
    }

    private static void reject(java.util.List<GenreLandingModel.Row> rows) {
        try { new GenreLandingModel(rows); }
        catch (IllegalArgumentException rejected) { return; }
        throw new AssertionError("Invalid model accepted");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Genre model contract");
    }
}
