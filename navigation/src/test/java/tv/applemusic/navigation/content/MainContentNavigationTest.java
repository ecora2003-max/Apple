package tv.applemusic.navigation.content;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Destination;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Anchor;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.content.MainContentNavigation.Assembly;
import tv.applemusic.navigation.toolbar.ToolbarRegistration;
import tv.applemusic.navigation.toolbar.TopToolbar;
import tv.applemusic.navigation.toolbar.TopToolbar.Action;
import tv.applemusic.navigation.toolbar.TopToolbar.ActionRole;
import tv.applemusic.navigation.toolbar.TopToolbar.Control;
import tv.applemusic.navigation.toolbar.TopToolbar.Surface;
import tv.applemusic.navigation.toolbar.TopToolbar.Tab;

public final class MainContentNavigationTest {
    private static final String MAIN = "main";
    private static final Function<String, Key> NO_HISTORY = group -> null;
    private static final Node TOP = node("top", "library", "tab");
    private static final Node OVERFLOW = node("top", "overflow", "overflow");
    private static final Node PLAYER = node("player", "toggle-playback", "media-control");
    private static final Node FILTER = node("library-filter", "query", "field");
    private static final Node CATEGORY_A = node("categories", "kind:4", "category");
    private static final Node CATEGORY_B = node("categories", "kind:1", "category");
    private static final Node CATEGORY_C = new Node(new Key("categories", "kind:3"), "category", false);
    private static final Node TILE_A = cell("recent", "album:8", 0, 0);
    private static final Node TILE_B = cell("recent", "album:3", 0, 1);
    private static final Node TILE_C = cell("recent", "album:6", 1, 0);

    public static void main(String[] args) {
        crossesTheLibraryGridBoundaryOnce();
        selectsRealHeaderOrActiveTabAndRestoresMain();
        handlesEmptyLibraryGroups();
        navigatesFeedHeadingsShelvesAndOptionalGroups();
        followsNativeRadioScheduleAndDateGroups();
        System.out.println("P4 main content fixtures passed (5 scenarios, no native UI).");
    }

    private static void crossesTheLibraryGridBoundaryOnce() {
        GraphModel library = library(FILTER, Arrays.asList(CATEGORY_A, CATEGORY_B, CATEGORY_C),
                Arrays.asList(TILE_A, TILE_B, TILE_C), true);
        NavigationGraph graph = library.graph;
        move(CATEGORY_A, graph, FILTER, DOWN, false, NO_HISTORY);
        move(CATEGORY_B, graph, CATEGORY_A, DOWN, false, NO_HISTORY);
        move(TILE_A, graph, CATEGORY_B, DOWN, false, NO_HISTORY);
        move(TILE_C, graph, CATEGORY_B, DOWN, false, group -> TILE_C.key);
        move(TILE_B, graph, TILE_A, RIGHT, false, NO_HISTORY);
        move(null, graph, TILE_B, RIGHT, false, NO_HISTORY);
        move(TILE_C, graph, TILE_B, DOWN, false, NO_HISTORY);
        move(TILE_A, graph, TILE_C, UP, false, NO_HISTORY);
        move(null, graph, TILE_C, DOWN, false, NO_HISTORY);

        Destination category = graph.move(TILE_B.key, UP, false, NO_HISTORY);
        target(CATEGORY_B, category.node);
        check(category.alignToStart);
        check(!graph.move(TILE_C.key, UP, false, NO_HISTORY).alignToStart);
        check(library.assembly.positions.get(TILE_B.key).vertical == Anchor.ARTWORK_CENTER);
    }

    private static void selectsRealHeaderOrActiveTabAndRestoresMain() {
        List<Node> categories = Arrays.asList(CATEGORY_A, CATEGORY_B);
        List<Node> tiles = Arrays.asList(TILE_A, TILE_B, TILE_C);
        GraphModel library = library(FILTER, categories, tiles, true);
        Function<String, Key> mainMemory = group -> MAIN.equals(group) ? TILE_C.key : null;
        move(TOP, library.graph, FILTER, UP, false, NO_HISTORY);
        move(FILTER, library.graph, CATEGORY_A, UP, false, NO_HISTORY);
        move(FILTER, library.graph, TILE_C, UP, true, NO_HISTORY);
        move(PLAYER, library.graph, TILE_C, DOWN, true, NO_HISTORY);
        move(TILE_C, library.graph, PLAYER, UP, false, mainMemory);
        move(TILE_C, library.graph, OVERFLOW, DOWN, false, mainMemory);

        GraphModel noHeader = library(null, categories, tiles, false);
        move(TOP, noHeader.graph, CATEGORY_A, UP, false, NO_HISTORY);
        move(TOP, noHeader.graph, TILE_C, UP, true, NO_HISTORY);
        move(null, noHeader.graph, TILE_C, DOWN, true, NO_HISTORY);
        check(!noHeader.graph.hasHold(TILE_C.key, DOWN, NO_HISTORY));
    }

    private static void handlesEmptyLibraryGroups() {
        GraphModel withoutCategories = library(FILTER, Collections.singletonList(CATEGORY_C),
                Collections.singletonList(TILE_A), false);
        move(TILE_A, withoutCategories.graph, FILTER, DOWN, false, NO_HISTORY);
        move(FILTER, withoutCategories.graph, TILE_A, UP, false, NO_HISTORY);
        check(!withoutCategories.graph.move(TILE_A.key, UP, false, NO_HISTORY).alignToStart);

        GraphModel empty = library(null, Collections.emptyList(), Collections.emptyList(), false);
        target(TOP, empty.graph.entry(NO_HISTORY));
        move(null, empty.graph, TOP, DOWN, false, NO_HISTORY);
    }

    private static void navigatesFeedHeadingsShelvesAndOptionalGroups() {
        Node feature = node("feature-actions", "play", "primary-play");
        Node title = node("shelf-heading", "heading:2", "shelf-link");
        Node first = node("tiles", "album:1", "media-card");
        Node last = node("tiles", "album:2", "media-card");
        Node unavailable = new Node(new Key("empty", "loading"), "placeholder", false);
        Node latest = node("latest", "song:52", "track");
        List<Block> blocks = Arrays.asList(
                Block.content(Layout.HORIZONTAL, Collections.singletonList(feature)),
                Block.content(Layout.EXPLICIT, Collections.singletonList(unavailable)),
                Block.shelf("editorial:15", title, Layout.HORIZONTAL, Arrays.asList(first, last)),
                Block.shelf("editorial:20", null, Layout.HORIZONTAL, Collections.singletonList(latest)));

        GraphModel feed = feed(Tab.HOME, null, blocks);
        Function<String, Key> storedShelf = group -> last.key.group.equals(group) ? last.key : null;
        target(feature, feed.graph.entry(NO_HISTORY));
        move(first, feed.graph, feature, DOWN, false, NO_HISTORY);
        move(last, feed.graph, feature, DOWN, false, storedShelf);
        move(title, feed.graph, last, UP, false, NO_HISTORY);
        move(feature, feed.graph, title, UP, false, NO_HISTORY);
        move(last, feed.graph, title, DOWN, false, storedShelf);
        move(first, feed.graph, last, LEFT, false, NO_HISTORY);
        move(latest, feed.graph, last, DOWN, false, NO_HISTORY);
        move(first, feed.graph, latest, UP, false, NO_HISTORY);
        move(last, feed.graph, latest, UP, false, storedShelf);
        move(node("top", "home", "tab"), feed.graph, latest, UP, true, NO_HISTORY);
        check(feed.assembly.positions.get(title.key).sharesShelf(feed.assembly.positions.get(last.key)));
        check(feed.assembly.positions.get(last.key).shelfLeading);
    }

    private static void followsNativeRadioScheduleAndDateGroups() {
        Node dayOne = node("date", "2026-11-28", "date");
        Node dayTwo = node("date", "2026-11-29", "date");
        Node firstShow = node("radio-schedule", "show:5", "program");
        Node disabled = new Node(new Key("radio-schedule", "show:10"), "program", false);
        Node secondShow = node("radio-schedule", "show:2", "program");
        List<Block> blocks = Arrays.asList(Block.content(Layout.HORIZONTAL, Arrays.asList(dayOne, dayTwo)),
                Block.content(Layout.VERTICAL, Arrays.asList(firstShow, disabled, secondShow)));
        GraphModel radio = feed(Tab.RADIO, FILTER, blocks);
        move(dayOne, radio.graph, FILTER, DOWN, false, NO_HISTORY);
        move(dayTwo, radio.graph, dayOne, RIGHT, false, NO_HISTORY);
        move(firstShow, radio.graph, dayTwo, DOWN, false, NO_HISTORY);
        move(secondShow, radio.graph, firstShow, DOWN, false, NO_HISTORY);
        move(FILTER, radio.graph, secondShow, UP, true, NO_HISTORY);
        move(node("top", "radio", "tab"), radio.graph, FILTER, UP, false, NO_HISTORY);
    }

    private static GraphModel library(Node header, List<Node> categories, List<Node> tiles,
            boolean withPlayer) {
        Builder graph = new Builder("library", "shared");
        Assembly model = MainContentNavigation.registerLibrary(graph, MAIN, header, categories, tiles,
                TOP.key, withPlayer ? Edge.to(PLAYER.key) : null);
        return compose(graph, model, Tab.LIBRARY, TOP.key.item, withPlayer);
    }

    private static GraphModel feed(Tab active, Node header, List<Block> blocks) {
        String id = active == Tab.HOME ? "home" : "radio";
        Builder graph = new Builder(id, "shared");
        Assembly model = MainContentNavigation.registerFeed(graph, MAIN, header, blocks,
                new Key(TOP.key.group, id), Edge.to(PLAYER.key));
        return compose(graph, model, active, id, true);
    }

    private static GraphModel compose(Builder graph, Assembly model, Tab active, String id,
            boolean withPlayer) {
        Map<Tab, Control> tabs = new EnumMap<>(Tab.class);
        tabs.put(active, control(id));
        Action overflow = new Action(control(OVERFLOW.key.item), ActionRole.OVERFLOW_TRIGGER,
                Surface.SHARED_TOOLBAR);
        TopToolbar toolbar = TopToolbar.shared(Surface.SHARED_TOOLBAR, active, null, tabs,
                Collections.singletonList(overflow)).get();
        ToolbarRegistration.registerShared(graph, TOP.key.group, toolbar, model.restoreContent, null);
        if (withPlayer) {
            graph.group(PLAYER.key.group, Layout.HORIZONTAL, Collections.singletonList(PLAYER), PLAYER.key);
            graph.boundary(PLAYER.key.group, UP, model.restoreContent);
        }
        return new GraphModel(graph.build(), model);
    }

    private static Control control(String id) {
        return new Control(id, true, true, true);
    }

    private static Node node(String group, String id, String role) {
        return new Node(new Key(group, id), role, true);
    }

    private static Node cell(String group, String id, int row, int column) {
        return new Node(new Key(group, id), "media-card", true, row, column);
    }

    private static void move(Node expected, NavigationGraph graph, Node from, Direction direction,
            boolean held, Function<String, Key> remembered) {
        Destination result = graph.move(from.key, direction, held, remembered);
        target(expected, result == null ? null : result.node);
    }

    private static void target(Node expected, Node actual) {
        if (expected == null ? actual != null : actual == null || !expected.key.equals(actual.key)) {
            throw new AssertionError("Expected " + (expected == null ? null : expected.key)
                    + ", got " + (actual == null ? null : actual.key));
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected placement or hold policy");
        }
    }

    private static final class GraphModel {
        final NavigationGraph graph;
        final Assembly assembly;

        GraphModel(NavigationGraph graph, Assembly assembly) {
            this.graph = graph;
            this.assembly = assembly;
        }
    }
}
