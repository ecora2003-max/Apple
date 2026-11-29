package tv.applemusic.navigation.search;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.search.SearchSuggestionModel.Row;

public final class SearchSuggestionModelTest {
    public static void main(String[] args) {
        keepsScopesAndNativeRowsSeparate();
        bindsActionsAtTheirRealIndexedRow();
        invalidatesAnEarlierQueryEvenWithTheSameHint();
        noSuggestionsLeavesTheNativeHeaderReachable();
        System.out.println("Native search suggestion model fixtures passed (4 scenarios, no native UI).");
    }

    private static void keepsScopesAndNativeRowsSeparate() {
        Row row = new Row(4, "hint-a", 2, false);
        SearchSuggestionModel model = new SearchSuggestionModel(true,
                Arrays.asList(SearchSuggestionModel.APPLE, SearchSuggestionModel.LIBRARY),
                SearchSuggestionModel.APPLE, Collections.singletonList(row));
        move(model, RecentSearchModel.FIELD, DOWN, SearchSuggestionModel.APPLE);
        move(model, SearchSuggestionModel.APPLE, RIGHT, SearchSuggestionModel.LIBRARY);
        move(model, SearchSuggestionModel.LIBRARY, LEFT, SearchSuggestionModel.APPLE);
        move(model, SearchSuggestionModel.LIBRARY, UP, RecentSearchModel.FIELD);
        move(model, SearchSuggestionModel.APPLE, DOWN, row.key);
        move(model, row.key, UP, SearchSuggestionModel.APPLE);
    }

    private static void bindsActionsAtTheirRealIndexedRow() {
        Row first = new Row(2, "hint-a", 3, false);
        Row second = new Row(2, "media-b", 6, true);
        SearchSuggestionModel model = new SearchSuggestionModel(true, Collections.emptyList(), null,
                Arrays.asList(first, second));
        check(model.slots.get(second.key).index == 6);
        check(model.slots.get(second.action()).index == 6);
        move(model, RecentSearchModel.BACK, DOWN, first.key);
        move(model, first.key, DOWN, second.key);
        move(model, first.key, RIGHT, null);
        move(model, second.key, RIGHT, second.action());
        move(model, second.action(), UP, first.key);
        move(model, second.action(), LEFT, second.key);
    }

    private static void invalidatesAnEarlierQueryEvenWithTheSameHint() {
        Row previous = new Row(1, "hint-a", 0, false);
        Row current = new Row(3, "hint-a", 0, false);
        SearchSuggestionModel old = new SearchSuggestionModel(true, Collections.emptyList(), null,
                Collections.singletonList(previous));
        SearchSuggestionModel next = new SearchSuggestionModel(true, Collections.emptyList(), null,
                Collections.singletonList(current));
        check(!next.sameGraph(old));
        check(next.graph.available(previous.key) == null);
        check(next.graph.available(current.key) != null);
        move(next, RecentSearchModel.FIELD, DOWN, current.key);
    }

    private static void noSuggestionsLeavesTheNativeHeaderReachable() {
        SearchSuggestionModel empty = new SearchSuggestionModel(true, Collections.emptyList(), null,
                Collections.emptyList());
        check(empty.graph.entry(group -> null).key.equals(RecentSearchModel.FIELD));
        move(empty, RecentSearchModel.FIELD, DOWN, null);
        move(empty, RecentSearchModel.FIELD, LEFT, RecentSearchModel.BACK);
    }

    private static void move(SearchSuggestionModel model, Key from, NavigationGraph.Direction direction, Key to) {
        NavigationGraph.Destination found = model.graph.move(from, direction, false, group -> null);
        check(to == null ? found == null : found != null && to.equals(found.node.key));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Native search suggestion graph");
    }
}
