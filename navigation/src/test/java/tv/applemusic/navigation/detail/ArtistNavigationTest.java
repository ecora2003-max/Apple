package tv.applemusic.navigation.detail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.FocusStyle;

public final class ArtistNavigationTest {
    private static final Node INFO = node("actions", "info", "INFO");
    private static final Node PLAY = node("actions", "play", "PLAY");
    private static final Node FAVORITE = node("actions", "favorite", "FAVORITE");
    private static final Node TITLE = node("title", "open", "LINK");
    private static final Node ONE = node("songs", "section#one", "MEDIA");
    private static final Node TWO = node("songs", "section#two", "MEDIA");

    public static void main(String[] args) {
        respectsNativeTitleAndTrackOrder();
        usesMediaFocusForEveryOriginalShelfEntity();
        skipsMissingOriginalTitleAndActions();
        movesWithinNativePagerColumnsAndRestoresTheChosenCard();
        reachesEveryExistingHorizontalNeighborAtTheScrollLimit();
        movesWithinNativeGridRowsAndTheirIncompleteEnd();
        restoresTheSameSectionCardWhenNativeRowsBecomeSingleColumn();
        followsPhysicalHeaderDirectionsInRtl();
        handsTheUnregisteredPreludeToNativeInputInBothDirections();
        keepsTheBannerAboveTheOriginalActionRow();
        bannerHoldDoesNotSkipATrailingNativeSection();
        System.out.println("11 Artist header / tracks / shelf / grid model scenarios passed");
    }

    private static void usesMediaFocusForEveryOriginalShelfEntity() {
        assert ArtistNavigation.shelfRole(-1) == FocusStyle.Role.LINK;
        for (int index = 0; index < 5; index++) {
            Key key = new Key("artist-section", "entity-" + index);
            assert ArtistNavigation.shelfRole(index) == FocusStyle.Role.MEDIA;
            assert ArtistNavigation.gridCard(key, index, 1).role.equals(FocusStyle.Role.MEDIA.name());
            assert ArtistNavigation.gridCard(key, index, 3).role.equals(FocusStyle.Role.MEDIA.name());
            assert ArtistNavigation.pagerCard(key, index, 2).role.equals(FocusStyle.Role.MEDIA.name());
        }
    }

    private static void respectsNativeTitleAndTrackOrder() {
        Map<Key, Integer> items = new LinkedHashMap<>();
        for (Node action : Arrays.asList(INFO, PLAY, FAVORITE)) items.put(action.key, 0);
        items.put(TITLE.key, 3);
        items.put(ONE.key, 4);
        items.put(TWO.key, 5);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Arrays.asList(INFO, PLAY, FAVORITE),
                TITLE, Arrays.asList(ONE, TWO), items, 7);
        assert layout.entry.equals(PLAY.key);
        assert layout.graph.move(INFO.key, Direction.RIGHT, false, group -> null).node.key.equals(PLAY.key);
        assert layout.graph.move(FAVORITE.key, Direction.DOWN, false, group -> null).node.key.equals(TITLE.key);
        assert layout.graph.move(TITLE.key, Direction.DOWN, false, group -> null).node.key.equals(ONE.key);
        assert layout.graph.move(ONE.key, Direction.DOWN, false, group -> null).node.key.equals(TWO.key);
        assert layout.graph.move(ONE.key, Direction.UP, false, group -> null).node.key.equals(TITLE.key);
        assert layout.graph.move(TWO.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void skipsMissingOriginalTitleAndActions() {
        Map<Key, Integer> items = new LinkedHashMap<>();
        items.put(ONE.key, 2);
        items.put(TWO.key, 3);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Collections.emptyList(), null,
                Arrays.asList(ONE, TWO), items, 4);
        assert layout.entry.equals(ONE.key);
        assert layout.graph.move(ONE.key, Direction.UP, false, group -> null) == null;
        assert layout.graph.move(TWO.key, Direction.UP, false, group -> null).node.key.equals(ONE.key);
    }

    private static void movesWithinNativePagerColumnsAndRestoresTheChosenCard() {
        Map<Key, Integer> indices = new LinkedHashMap<>();
        indices.put(PLAY.key, 0);
        indices.put(ONE.key, 4);
        Node heading = node("swiping-title", "open", "LINK");
        indices.put(heading.key, 6);
        List<Node> cards = new ArrayList<>();
        List<Key> nativeOk = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            Key key = new Key("swiping-cards", "id-" + index);
            cards.add(ArtistNavigation.pagerCard(key, index, 2));
            nativeOk.add(key);
            indices.put(key, 6);
        }
        Node first = cards.get(0), second = cards.get(1), fourth = cards.get(3), last = cards.get(4);
        Node next = node("next-shelf", "id-5", "MEDIA");
        indices.put(next.key, 7);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Collections.singletonList(PLAY), null,
                Collections.singletonList(ONE), Arrays.asList(Block.shelf("swiping", heading, Layout.COLUMN_SHELF, cards),
                Block.shelf("next", null, Layout.HORIZONTAL, Collections.singletonList(next))), nativeOk, indices, 9);
        assert last.row == 0 && last.column == 2;
        assert layout.graph.move(ONE.key, Direction.DOWN, false, group -> null).node.key.equals(first.key);
        assert layout.graph.move(ONE.key, Direction.DOWN, false, group -> fourth.key).node.key.equals(fourth.key);
        assert layout.graph.move(heading.key, Direction.DOWN, false, group -> fourth.key).node.key.equals(fourth.key);
        assert layout.graph.move(first.key, Direction.DOWN, false, group -> null).node.key.equals(second.key);
        assert layout.graph.move(second.key, Direction.RIGHT, false, group -> null).node.key.equals(fourth.key);
        assert layout.graph.move(fourth.key, Direction.RIGHT, false, group -> null) == null;
        assert layout.graph.move(last.key, Direction.DOWN, false, group -> null).node.key.equals(next.key);
        assert layout.graph.move(last.key, Direction.UP, false, group -> null).node.key.equals(heading.key);
        assert layout.graph.restore(layout.graph.cursor(fourth.key), group -> null).key.equals(fourth.key);
    }

    private static void reachesEveryExistingHorizontalNeighborAtTheScrollLimit() {
        assertFinalColumnReachable(1, 1);
        assertFinalColumnReachable(3, 1);
        assertFinalColumnReachable(11, 1);
        assertFinalColumnReachable(11, 3);
    }

    private static void assertFinalColumnReachable(int count, int rows) {
        List<Node> cards = new ArrayList<>();
        List<Key> keys = new ArrayList<>();
        Map<Key, Integer> indices = new LinkedHashMap<>();
        indices.put(PLAY.key, 0);
        for (int index = 0; index < count; index++) {
            Key key = new Key("paged-cards", "entity-" + index);
            keys.add(key);
            cards.add(ArtistNavigation.pagerCard(key, index, rows));
            indices.put(key, 1); // The entire shelf is one real outer item.
        }
        Block shelf = Block.shelf("shelf", null, rows == 1 ? Layout.HORIZONTAL : Layout.COLUMN_SHELF, cards);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Collections.singletonList(PLAY),
                null, Collections.emptyList(), Collections.singletonList(shelf), keys, indices, 2);
        BoundNavigationSession session = new BoundNavigationSession();
        Key[] nativeFocus = {null};
        List<Node> controls = new ArrayList<>(cards);
        controls.add(PLAY);
        WindowRouteCoordinator.Handle content = session.regions().registerContent(layout.graph,
                controls(session, nativeFocus, controls.toArray(new Node[0])), layout.entry, layout.exits);
        assert session.regions().requestEntry(content);
        for (int row = 0; row < Math.min(rows, count); row++) {
            nativeFocus[0] = keys.get(row);
            session.regions().focused(content, nativeFocus[0]);
            int end = row;
            long now = 100;
            for (int index = row + rows; index < count; index += rows) {
                assert session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.DOWN, now);
                assert keys.get(index).equals(nativeFocus[0]);
                assert session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.UP, now + 30);
                now += 100;
                end = index;
            }
            assert session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.DOWN, now);
            assert session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.REPEAT, now + 600);
            assert session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.UP, now + 650);
            assert keys.get(end).equals(nativeFocus[0]);
            if (end > row) {
                assert session.router().handle(InputRouter.Key.LEFT, InputRouter.Phase.DOWN, now + 700);
                assert keys.get(end - rows).equals(nativeFocus[0]);
                assert session.router().handle(InputRouter.Key.LEFT, InputRouter.Phase.UP, now + 730);
            }
        }
    }

    private static void movesWithinNativeGridRowsAndTheirIncompleteEnd() {
        Map<Key, Integer> indices = new LinkedHashMap<>();
        indices.put(PLAY.key, 0);
        Node heading = node("grid-title", "open", "LINK");
        indices.put(heading.key, 4);
        List<Node> cards = new ArrayList<>();
        List<Key> nativeOk = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            Key key = new Key("grid-cards", "id-" + index);
            cards.add(ArtistNavigation.gridCard(key, index, 3));
            nativeOk.add(key);
            indices.put(key, 5 + index / 3);
        }
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Collections.singletonList(PLAY), null,
                Collections.emptyList(), Arrays.asList(Block.content(Layout.EXPLICIT, Collections.singletonList(heading)),
                Block.content(Layout.GRID, cards)), nativeOk, indices, 7);
        Node first = cards.get(0), second = cards.get(1), third = cards.get(2), fourth = cards.get(3), last = cards.get(4);
        assert last.row == 1 && last.column == 1;
        assert layout.graph.move(PLAY.key, Direction.DOWN, false, group -> null).node.key.equals(heading.key);
        assert layout.graph.move(heading.key, Direction.DOWN, false, group -> null).node.key.equals(first.key);
        assert layout.graph.move(first.key, Direction.RIGHT, false, group -> null).node.key.equals(second.key);
        assert layout.graph.move(first.key, Direction.DOWN, false, group -> null).node.key.equals(fourth.key);
        assert layout.graph.move(third.key, Direction.DOWN, false, group -> null).node.key.equals(last.key);
        assert layout.graph.move(last.key, Direction.RIGHT, false, group -> null) == null;
        assert layout.graph.move(last.key, Direction.DOWN, false, group -> null) == null;
        assert layout.graph.move(first.key, Direction.UP, false, group -> null).node.key.equals(heading.key);
    }

    private static void restoresTheSameSectionCardWhenNativeRowsBecomeSingleColumn() {
        ArtistNavigation.Layout grouped = stackedSection(2);
        ArtistNavigation.Layout single = stackedSection(1);
        Key heading = new Key("release-title", "open");
        Key first = new Key("releases", "first"), second = new Key("releases", "second");
        Key third = new Key("releases", "third");
        assert grouped.graph.move(first, Direction.RIGHT, false, group -> null).node.key.equals(second);
        assert single.graph.restore(grouped.graph.cursor(second), group -> null).key.equals(second);
        assert single.graph.move(heading, Direction.DOWN, false, group -> null).node.key.equals(first);
        assert single.graph.move(second, Direction.UP, false, group -> null).node.key.equals(first);
        assert single.graph.move(second, Direction.DOWN, false, group -> null).node.key.equals(third);
        assert single.graph.move(second, Direction.RIGHT, false, group -> null) == null;
        assert single.graph.move(third, Direction.DOWN, false, group -> null) == null;
    }

    private static ArtistNavigation.Layout stackedSection(int columns) {
        Node title = node("release-title", "open", "LINK");
        List<Node> cards = new ArrayList<>();
        List<Key> nativeOk = new ArrayList<>();
        Map<Key, Integer> indices = new LinkedHashMap<>();
        indices.put(PLAY.key, 0);
        indices.put(title.key, 2);
        int offset = 0;
        for (String id : Arrays.asList("first", "second", "third")) {
            Key key = new Key("releases", id);
            cards.add(ArtistNavigation.gridCard(key, offset, columns));
            indices.put(key, 3 + offset / columns);
            nativeOk.add(key);
            offset++;
        }
        Layout layout = columns == 1 ? Layout.VERTICAL : Layout.GRID;
        return ArtistNavigation.register("artist", "main", Collections.singletonList(PLAY), null,
                Collections.emptyList(), Arrays.asList(Block.content(Layout.EXPLICIT, Collections.singletonList(title)),
                Block.content(layout, cards)), nativeOk, indices, 4 + (offset - 1) / columns);
    }

    private static void followsPhysicalHeaderDirectionsInRtl() {
        List<Node> actions = Arrays.asList(INFO, PLAY, FAVORITE);
        Map<Key, Integer> indices = new LinkedHashMap<>();
        for (Node action : actions) indices.put(action.key, 0);
        indices.put(ONE.key, 2);
        ArtistNavigation.Layout ltr = ArtistNavigation.register("artist", "main", actions, null,
                Collections.singletonList(ONE), Collections.emptyList(), Collections.emptyList(), indices, 3, false);
        ArtistNavigation.Layout rtl = ArtistNavigation.register("artist", "main", actions, null,
                Collections.singletonList(ONE), Collections.emptyList(), Collections.emptyList(), indices, 3, true);
        assert ltr.entry.equals(PLAY.key) && rtl.entry.equals(PLAY.key);
        assert ltr.graph.move(PLAY.key, Direction.LEFT, false, group -> null).node.key.equals(INFO.key);
        assert rtl.graph.move(INFO.key, Direction.LEFT, false, group -> null).node.key.equals(PLAY.key);
        assert rtl.graph.move(PLAY.key, Direction.LEFT, false, group -> null).node.key.equals(FAVORITE.key);
        assert rtl.graph.move(PLAY.key, Direction.RIGHT, false, group -> null).node.key.equals(INFO.key);
        assert rtl.graph.move(INFO.key, Direction.RIGHT, false, group -> null) == null;
        assert rtl.graph.move(PLAY.key, Direction.DOWN, false, group -> null).node.key.equals(ONE.key);
        assert rtl.graph.restore(ltr.graph.cursor(FAVORITE.key), group -> null).key.equals(FAVORITE.key);
    }

    private static void handsTheUnregisteredPreludeToNativeInputInBothDirections() {
        Map<Key, Integer> indices = new LinkedHashMap<>();
        indices.put(INFO.key, 0);
        indices.put(PLAY.key, 0);
        indices.put(TITLE.key, 4);
        indices.put(ONE.key, 5);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Arrays.asList(INFO, PLAY),
                TITLE, Collections.singletonList(ONE), Collections.emptyList(), Collections.emptyList(), indices,
                6, false, true);
        assert layout.graph.move(PLAY.key, Direction.DOWN, false, group -> null) == null;
        assert layout.graph.move(TITLE.key, Direction.UP, false, group -> null) == null;
        assert layout.graph.move(TITLE.key, Direction.DOWN, false, group -> null).node.key.equals(ONE.key);

        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Key[] nativeFocus = {null};
        Node tab = node("tabs", "new", "TAB"), player = node("player", "play", "MEDIA");
        regions.registerTop(single(tab), controls(session, nativeFocus, tab), tab.key);
        regions.registerBottom(single(player), controls(session, nativeFocus, player), player.key);
        WindowRouteCoordinator.Handle content = regions.registerContent(layout.graph,
                controls(session, nativeFocus, INFO, PLAY, TITLE, ONE), layout.entry, layout.exits);
        assert regions.requestEntry(content) && PLAY.key.equals(nativeFocus[0]);
        assert !session.focus().move(Direction.DOWN, true);
        assertNativeSequence(session.router(), InputRouter.Key.DOWN, 100);
        assert PLAY.key.equals(nativeFocus[0]);

        nativeFocus[0] = null;
        regions.reconcile();
        nativeFocus[0] = TITLE.key;
        regions.focused(content, TITLE.key);
        assert TITLE.key.equals(session.focus().confirmedFocus());
        assert !session.focus().move(Direction.UP, true);
        assertNativeSequence(session.router(), InputRouter.Key.UP, 1200);
        assert TITLE.key.equals(nativeFocus[0]);
        assert session.focus().move(Direction.DOWN, false) && ONE.key.equals(nativeFocus[0]);
    }

    private static void keepsTheBannerAboveTheOriginalActionRow() {
        Node banner = node("banner", "offer", "BANNER");
        Map<Key, Integer> indices = new LinkedHashMap<>();
        for (Node action : Arrays.asList(INFO, PLAY, FAVORITE, banner)) indices.put(action.key, 0);
        indices.put(TITLE.key, 4);
        indices.put(ONE.key, 5);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", banner,
                Arrays.asList(INFO, PLAY, FAVORITE), TITLE, Collections.singletonList(ONE),
                Collections.emptyList(), Collections.emptyList(), indices, 6, true, true);

        assert layout.entry.equals(PLAY.key);
        assert layout.graph.move(PLAY.key, Direction.LEFT, false, group -> null).node.key.equals(FAVORITE.key);
        assert layout.graph.move(PLAY.key, Direction.UP, false, group -> null).node.key.equals(banner.key);
        assert layout.graph.move(banner.key, Direction.DOWN, false,
                group -> group.equals("actions") ? FAVORITE.key : null).node.key.equals(FAVORITE.key);
        assert layout.graph.move(banner.key, Direction.RIGHT, false, group -> null) == null;

        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Key[] nativeFocus = {null};
        Node player = node("player", "play", "MEDIA");
        regions.registerBottom(single(player), controls(session, nativeFocus, player), player.key);
        WindowRouteCoordinator.Handle content = regions.registerContent(layout.graph,
                controls(session, nativeFocus, INFO, PLAY, FAVORITE, banner, TITLE, ONE), layout.entry, layout.exits);
        assert regions.requestEntry(content) && PLAY.key.equals(nativeFocus[0]);
        assert session.focus().move(Direction.UP, false) && banner.key.equals(nativeFocus[0]);
        assert !session.focus().move(Direction.DOWN, true);
        assert session.focus().move(Direction.DOWN, false) && PLAY.key.equals(nativeFocus[0]);
        assertNativeSequence(session.router(), InputRouter.Key.DOWN, 100);

        indices.keySet().removeAll(Arrays.asList(INFO.key, PLAY.key, FAVORITE.key));
        ArtistNavigation.Layout withoutButtons = ArtistNavigation.register("artist", "main", banner,
                Collections.emptyList(), TITLE, Collections.singletonList(ONE), Collections.emptyList(),
                Collections.emptyList(), indices, 6, true, true);
        assert withoutButtons.entry.equals(banner.key);
        assert withoutButtons.graph.move(banner.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void bannerHoldDoesNotSkipATrailingNativeSection() {
        Node banner = node("banner", "offer", "BANNER");
        Map<Key, Integer> indices = new LinkedHashMap<>();
        for (Node action : Arrays.asList(banner, INFO, PLAY)) indices.put(action.key, 0);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", banner,
                Arrays.asList(INFO, PLAY), null, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), indices, 2, false, false);

        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Key[] nativeFocus = {null};
        Node player = node("player", "play", "MEDIA");
        regions.registerBottom(single(player), controls(session, nativeFocus, player), player.key);
        WindowRouteCoordinator.Handle content = regions.registerContent(layout.graph,
                controls(session, nativeFocus, banner, INFO, PLAY), layout.entry, layout.exits);
        assert regions.requestEntry(content) && PLAY.key.equals(nativeFocus[0]);
        assert session.focus().move(Direction.UP, false) && banner.key.equals(nativeFocus[0]);

        InputRouter router = session.router();
        assert router.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 100);
        assert router.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 900);
        assert router.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 950);
        assert PLAY.key.equals(nativeFocus[0]);
        assertNativeSequence(router, InputRouter.Key.DOWN, 1100);
    }

    private static void assertNativeSequence(InputRouter router, InputRouter.Key key, long start) {
        assert !router.handle(key, InputRouter.Phase.DOWN, start);
        assert !router.handle(key, InputRouter.Phase.REPEAT, start + 700);
        assert !router.handle(key, InputRouter.Phase.UP, start + 750);
    }

    private static NavigationGraph single(Node node) {
        return new NavigationGraph.Builder(node.key.group, "fixture")
                .group(node.key.group, Layout.HORIZONTAL, Collections.singletonList(node), node.key)
                .entryItem(node.key).build();
    }

    private static RegisteredComponentAdapter controls(BoundNavigationSession session, Key[] nativeFocus, Node... nodes) {
        RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        String container = nodes[0].key.group;
        adapter.registerContainer(container, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {}
            @Override public int offset() { return 0; }
        });
        Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        for (Node node : nodes) slots.put(node.key, new RegisteredComponentAdapter.Slot(container, slots.size()));
        adapter.setModel(slots);
        for (Node node : nodes) adapter.bind(node.key, new RegisteredComponentAdapter.Control() {
            @Override public boolean usable() { return true; }
            @Override public boolean focused() { return node.key.equals(nativeFocus[0]); }
            @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
                nativeFocus[0] = node.key;
                return FocusController.FocusResult.CONFIRMED;
            }
            @Override public boolean invokeOriginalAction() { return true; }
        });
        return adapter;
    }

    private static Node node(String group, String id, String role) { return new Node(new Key(group, id), role, true); }
}
