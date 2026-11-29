package tv.applemusic.navigation.search;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.search.RecentSearchModel.Title;

public final class RecentSearchModelTest {
    public static void main(String[] args) {
        publishedAdapterOffsetsAndConditionalActions();
        emptyHistoryRestoresNativeEditor();
        changesInControlsAndAvailabilityReplaceGraph();
        rejectsContradictoryModelOrder();
        System.out.println("Native recent-search model fixtures passed (4 scenarios, no native UI).");
    }

    private static void publishedAdapterOffsetsAndConditionalActions() {
        Title first = new Title("first", 3, true, false);
        Title second = new Title("second", 5, true, true);
        Title third = new Title("third", 8, true, false);
        RecentSearchModel model = new RecentSearchModel(true, 1, Arrays.asList(first, second, third));
        check(model.slots.get(RecentSearchModel.CLEAR).index == 1);
        check(model.slots.get(second.action()).index == 5);
        check(model.slots.get(third.key).index == 8);
        move(model.graph, RecentSearchModel.FIELD, LEFT, RecentSearchModel.BACK);
        move(model.graph, RecentSearchModel.FIELD, DOWN, RecentSearchModel.CLEAR);
        move(model.graph, RecentSearchModel.CLEAR, DOWN, first.key);
        move(model.graph, third.key, UP, second.key);
        move(model.graph, second.key, UP, first.key);
        move(model.graph, first.key, UP, RecentSearchModel.CLEAR);
        move(model.graph, first.key, RIGHT, null);
        move(model.graph, second.key, RIGHT, second.action());
        move(model.graph, second.action(), DOWN, third.key);
        check(!model.graph.hasHold(third.key, UP, group -> null));
    }

    private static void emptyHistoryRestoresNativeEditor() {
        Title first = new Title("first", 2, true, true);
        RecentSearchModel previous = new RecentSearchModel(true, 0, Collections.singletonList(first));
        RecentSearchModel empty = new RecentSearchModel(true, -1, Collections.emptyList());
        check(empty.graph.restore(previous.graph.cursor(RecentSearchModel.CLEAR), group -> null)
                .key.equals(RecentSearchModel.FIELD));
        check(empty.graph.restore(previous.graph.cursor(first.action()), group -> null)
                .key.equals(RecentSearchModel.FIELD));
        check(!empty.slots.containsKey(RecentSearchModel.CLEAR));
        move(empty.graph, RecentSearchModel.FIELD, DOWN, null);
    }

    private static void changesInControlsAndAvailabilityReplaceGraph() {
        Title live = new Title("title", 4, true, true);
        Title moved = new Title("title", 2, true, true);
        Title disabled = new Title("title", 4, false, true);
        RecentSearchModel withMenu = new RecentSearchModel(true, -1, Collections.singletonList(live));
        check(withMenu.sameGraph(new RecentSearchModel(true, -1, Collections.singletonList(moved))));
        RecentSearchModel fallback = new RecentSearchModel(true, -1, Collections.singletonList(disabled));
        check(!withMenu.sameGraph(fallback));
        move(fallback.graph, RecentSearchModel.FIELD, DOWN, null);
    }

    private static void rejectsContradictoryModelOrder() {
        try {
            new RecentSearchModel(false, 1, Arrays.asList(
                    new Title("a", 3, true, false), new Title("b", 2, true, false)));
            throw new AssertionError("Content indices out of order");
        } catch (IllegalArgumentException expected) {
            // Published adapter positions must be strictly increasing.
        }
        try {
            new RecentSearchModel(false, 1, Arrays.asList(
                    new Title("a", 2, true, false), new Title("a", 3, true, false)));
            throw new AssertionError("Ambiguous content identity");
        } catch (IllegalArgumentException expected) {
            // The native owner must establish a distinct binding.
        }
    }

    private static void move(NavigationGraph graph, Key from, NavigationGraph.Direction direction, Key to) {
        NavigationGraph.Destination destination = graph.move(from, direction, false, group -> null);
        check(to == null ? destination == null : destination != null && to.equals(destination.node.key));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Recent-search model contract");
    }
}
