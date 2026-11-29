package tv.applemusic.navigation.search;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.search.SearchResultBodyModel.Row;

public final class SearchResultBodyModelTest {
    public static void main(String[] args) {
        resultOrderAndScopeEdges();
        contextActionUsesNativeRowPosition();
        missingTabsKeepHeaderAndFirstResultReachable();
        nativeQueryVersionNeverReusesAnEarlierQuery();
        System.out.println("Native result body model fixtures passed (4 scenarios, no native UI).");
    }

    private static void resultOrderAndScopeEdges() {
        Row a = new Row("track:a", 1, false);
        Row b = new Row("track:b", 3, false);
        Key top = SearchResultBodyModel.category("TOP");
        Key tracks = SearchResultBodyModel.category("TRACKS");
        SearchResultBodyModel model = new SearchResultBodyModel("results", true, true,
                Arrays.asList("TOP", "TRACKS"), "TRACKS", Arrays.asList(a, b), false);
        check(model.entry.equals(tracks));
        move(model, SearchResultBodyModel.FIELD, DOWN, tracks);
        move(model, tracks, UP, SearchResultBodyModel.FIELD);
        move(model, tracks, LEFT, top);
        move(model, tracks, RIGHT, null);
        move(model, tracks, DOWN, a.key);
        move(model, a.key, UP, tracks);
        move(model, a.key, DOWN, b.key);
        move(model, b.key, UP, a.key);
    }

    private static void contextActionUsesNativeRowPosition() {
        Row a = new Row("track:a", 8, false);
        Row b = new Row("track:b", 11, true);
        Row c = new Row("track:c", 14, true);
        SearchResultBodyModel model = new SearchResultBodyModel("results", false, false,
                Arrays.asList("TOP", "TRACKS"), "TRACKS", Arrays.asList(a, b, c), true);
        check(model.slots.get(b.action()).index == 11);
        move(model, a.key, RIGHT, null);
        move(model, b.key, RIGHT, b.action());
        move(model, b.action(), LEFT, b.key);
        move(model, b.action(), UP, a.key);
        move(model, b.action(), DOWN, c.key);
        move(model, SearchResultBodyModel.category("TOP"), LEFT, SearchResultBodyModel.category("TRACKS"));
    }

    private static void missingTabsKeepHeaderAndFirstResultReachable() {
        Row a = new Row("track:a", 0, false);
        SearchResultBodyModel model = new SearchResultBodyModel("results", false, true,
                Collections.emptyList(), null, Collections.singletonList(a), false);
        move(model, SearchResultBodyModel.BACK, DOWN, a.key);
        move(model, a.key, UP, SearchResultBodyModel.BACK);
    }

    private static void nativeQueryVersionNeverReusesAnEarlierQuery() {
        NativeResultQuery original = new NativeResultQuery("a");
        check(original.matches("a", original.commit("a")));
        NativeResultQuery later = original.commit("b").commit("a");
        check(!original.matches("a", later));
        check(!later.matches("b", later));
        check(later.matches("a", later));
    }

    private static void move(SearchResultBodyModel model, Key from, NavigationGraph.Direction direction, Key to) {
        NavigationGraph.Destination found = model.graph.move(from, direction, false, group -> null);
        check(to == null ? found == null : found != null && to.equals(found.node.key));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Native result body graph");
    }
}
