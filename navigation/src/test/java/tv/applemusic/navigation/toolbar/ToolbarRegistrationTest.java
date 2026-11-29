package tv.applemusic.navigation.toolbar;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.BACK;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.LEADING;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.OVERFLOW_TRIGGER;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.TRAILING;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.SHARED_TOOLBAR;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.toolbar.TopToolbar.Action;
import tv.applemusic.navigation.toolbar.TopToolbar.Control;
import tv.applemusic.navigation.toolbar.TopToolbar.Tab;

/** Runs the same graph operations used by the navigation controller. */
public final class ToolbarRegistrationTest {
    private static final Key FIRST_CARD = new Key("main", "first-card");
    private static final Key SAVED_CARD = new Key("main", "saved-card");
    private static final Key SEARCH_FIELD = new Key("search-header", "search-field");
    private static final Function<String, Key> REMEMBERED = group -> {
        if (group.equals("top")) {
            return top("action_more");
        }
        return group.equals("main") ? SAVED_CARD : null;
    };

    public static void main(String[] args) {
        enterAtSelectedTabAndRestoreFromEachSide();
        connectOnlyTheActiveSearchTab();
        recoverFromAChangedToolbar();
        keepStandaloneControlsInTheirGraph();
        System.out.println("ToolbarRegistrationTest passed (4 graph scenarios)");
    }

    private static void enterAtSelectedTabAndRestoreFromEachSide() {
        NavigationGraph graph = sharedGraph(Tab.LIBRARY, false, true);
        equal(top("library"), move(graph, SAVED_CARD, UP, false));
        equal(top("library"), move(graph, SAVED_CARD, UP, true));
        equal(top("btn_back"), move(graph, top("menu"), LEFT, false));
        equal(top("menu"), move(graph, top("btn_back"), RIGHT, false));
        equal(top("new_playlist"), move(graph, top("search"), RIGHT, false));
        equal(top("favorite_artist_item"), move(graph, top("new_playlist"), RIGHT, false));
        equal(top("action_more"), move(graph, top("favorite_artist_item"), RIGHT, false));
        equal(null, move(graph, top("close"), LEFT, false));
        equal(null, move(graph, top("action_more"), RIGHT, false));
        equal("TAB", graph.available(top("library")).role);
        equal("TOP_ACTION", graph.available(top("btn_back")).role);
        equal(null, graph.available(top("share_artist_item")));
        for (String side : Arrays.asList("close", "btn_back", "new_playlist", "favorite_artist_item", "action_more")) {
            equal(SAVED_CARD, move(graph, top(side), DOWN, false));
        }
        equal(FIRST_CARD, graph.move(top("btn_back"), DOWN, false,
                group -> new Key("main", "removed-card")).node.key);
    }

    private static void connectOnlyTheActiveSearchTab() {
        NavigationGraph search = sharedGraph(Tab.SEARCH, true, true);
        equal(top("search"), search.entry(REMEMBERED).key);
        equal(SEARCH_FIELD, move(search, top("search"), DOWN, false));
        equal(top("search"), move(search, SEARCH_FIELD, UP, false));
        equal(SAVED_CARD, move(search, top("btn_back"), DOWN, false));
        equal(SAVED_CARD, move(search, top("action_more"), DOWN, false));
        equal(SAVED_CARD, move(search, top("home"), DOWN, false));

        NavigationGraph inactive = sharedGraph(Tab.HOME, true, true);
        equal(SAVED_CARD, move(inactive, top("search"), DOWN, false));
        equal(null, move(inactive, SEARCH_FIELD, UP, false));

        NavigationGraph alone = sharedGraph(Tab.SEARCH, false, true);
        equal(SAVED_CARD, move(alone, top("search"), DOWN, false));
    }

    private static void recoverFromAChangedToolbar() {
        NavigationGraph old = sharedGraph(Tab.LIBRARY, false, true);
        NavigationGraph current = sharedGraph(Tab.LIBRARY, false, false);
        Node restored = current.restore(old.cursor(top("favorite_artist_item")), REMEMBERED);
        equal(top("action_more"), restored.key);
        equal(SAVED_CARD, move(current, restored.key, DOWN, false));
    }

    private static void keepStandaloneControlsInTheirGraph() {
        Key close = new Key("controls", "close");
        Key disabled = new Key("controls", "report");
        Key toggle = new Key("controls", "eq_toggle");
        Key content = new Key("settings", "preset");
        Builder builder = new Builder("equalizer", "local-toolbar");
        ToolbarRegistration.registerLocal(builder, "controls", Arrays.asList(
                new Node(close, "ACTION", true), new Node(disabled, "ACTION", false),
                new Node(toggle, "OPTION", true)), close, Edge.to(content));
        NavigationGraph graph = builder.group("settings", Layout.VERTICAL,
                Collections.singletonList(new Node(content, "OPTION", true)), content)
                .entryGroup("controls")
                .build();

        equal(close, graph.entry(REMEMBERED).key);
        equal(toggle, move(graph, close, RIGHT, false));
        equal(content, move(graph, toggle, DOWN, false));
        equal(null, move(graph, close, LEFT, false));
        equal(null, graph.available(top("menu")));
        equal("OPTION", graph.available(toggle).role);
    }

    private static NavigationGraph sharedGraph(Tab selected, boolean searchOverview, boolean favorite) {
        Map<Tab, Control> tabs = new EnumMap<>(Tab.class);
        tabs.put(Tab.HOME, control("home"));
        tabs.put(Tab.NEW, control("new"));
        tabs.put(Tab.RADIO, control("radio"));
        tabs.put(Tab.LIBRARY, control("library"));
        tabs.put(Tab.SEARCH, control("search"));
        TopToolbar toolbar = TopToolbar.shared(SHARED_TOOLBAR, selected, control("menu"), tabs, Arrays.asList(
                new Action(control("btn_back"), BACK, SHARED_TOOLBAR),
                new Action(control("close"), LEADING, SHARED_TOOLBAR),
                new Action(control("new_playlist"), TRAILING, SHARED_TOOLBAR),
                new Action(new Control("share_artist_item", true, false, true), TRAILING, SHARED_TOOLBAR),
                new Action(new Control("favorite_artist_item", favorite, true, true), TRAILING, SHARED_TOOLBAR),
                new Action(control("action_more"), OVERFLOW_TRIGGER, SHARED_TOOLBAR))).get();

        Builder builder = new Builder(selected.name(), "page")
                .group("main", Layout.VERTICAL, Arrays.asList(new Node(FIRST_CARD, "MEDIA", true),
                        new Node(SAVED_CARD, "MEDIA", true)), FIRST_CARD)
                .entryGroup("main");
        if (searchOverview) {
            builder.group("search-header", Layout.HORIZONTAL,
                    Collections.singletonList(new Node(SEARCH_FIELD, "TEXT_FIELD", true)), SEARCH_FIELD);
        }
        Key active = ToolbarRegistration.registerShared(builder, "top", toolbar, Edge.enter("main"),
                searchOverview ? SEARCH_FIELD : null).get();
        builder.edge(SAVED_CARD, UP, Edge.to(active)).held("main", UP, Edge.to(active));
        if (searchOverview) {
            builder.entryItem(active);
        }
        return builder.build();
    }

    private static Key move(NavigationGraph graph, Key from, Direction direction, boolean held) {
        NavigationGraph.Destination result = graph.move(from, direction, held, REMEMBERED);
        return result == null ? null : result.node.key;
    }

    private static Control control(String id) {
        return new Control(id, true, true, true);
    }

    private static Key top(String item) {
        return new Key("top", item);
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }
}
