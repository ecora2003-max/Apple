package tv.applemusic.navigation.detail;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationHistory;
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
import tv.applemusic.navigation.detail.DetailNavigation.Header;
import tv.applemusic.navigation.content.ContentSections.Positioning;
import tv.applemusic.navigation.detail.DetailNavigation.Track;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class DetailNavigationTest {
    private static final Function<String, Key> NO_HISTORY = group -> null;
    private static final Node TOP = node("top", "library", "tab");
    private static final Node BOTTOM = node("bottom", "playPause", "player");
    private static final Node ARTIST = node("source", "artist:702", "artist");
    private static final Node DESCRIPTION = node("description", "album-notes", "description");
    private static final Node SHUFFLE = node("actions", "action:2", "shuffle");
    private static final Node PLAY = node("actions", "action:8", "play");
    private static final Node DOWNLOAD = node("actions", "action:5", "collection-state");
    private static final Node UNAVAILABLE = new Node(key("tracks", "record:12"), "track", false);
    private static final Node FIRST = node("tracks", "record:2", "track");
    private static final Node SECOND = node("tracks", "record:9", "track");
    private static final Node LAST = node("tracks", "record:19", "track");
    private static final Node OPTIONS = node("track-actions", "record:2/overflow", "more");
    private static final Node FULL = node("overview", "view-full-collection", "collection");
    private static final Node HEADING = node("heading", "shelf-link:17", "shelf-title");
    private static final Node CARD_A = node("shelf-content", "album:204", "media-card");
    private static final Node CARD_B = node("shelf-content", "album:201", "media-card");
    private static final Node SINGLE = node("other-shelf", "single:192", "media-card");

    public static void main(String[] args) {
        selectsPlayAndKeepsAsymmetricHeaderEdges();
        entersTheFirstActualTrackAndReturnsToThePriorHeaderAction();
        waitsForPlayBeforePositioningTheFirstTrack();
        preservesLastTrackFooterTransition();
        routesOptionsInTheirTrackContext();
        skipsMissingActionsAndTracks();
        entersRememberedShelfCardsAndKeepsTheLinkedHeadingReachable();
        usesDeclaredMultirowNeighborsAndRestoresStableCards();
        System.out.println("P5 detail fixtures passed (8 scenarios, no native UI).");
    }

    private static void selectsPlayAndKeepsAsymmetricHeaderEdges() {
        NavigationGraph graph = standard().graph;
        Function<String, Key> previous = group -> group.equals("actions") ? DOWNLOAD.key : null;
        target(PLAY, graph.entry(previous));
        move(ARTIST, graph, PLAY, Direction.UP);
        move(DESCRIPTION, graph, ARTIST, Direction.DOWN);
        move(PLAY, graph, DESCRIPTION, Direction.DOWN);
        move(ARTIST, graph, DESCRIPTION, Direction.UP);
        move(SHUFFLE, graph, PLAY, Direction.LEFT);
        move(DOWNLOAD, graph, PLAY, Direction.RIGHT);
        move(TOP, graph, ARTIST, Direction.UP);
        target(TOP, graph.move(SECOND.key, Direction.UP, true, NO_HISTORY).node);
        target(BOTTOM, graph.move(SECOND.key, Direction.DOWN, true, NO_HISTORY).node);
    }

    private static void entersTheFirstActualTrackAndReturnsToThePriorHeaderAction() {
        NavigationGraph graph = standard().graph;
        Function<String, Key> previous = group -> group.equals("actions") ? DOWNLOAD.key : LAST.key;
        for (Node action : Arrays.asList(SHUFFLE, PLAY, DOWNLOAD)) {
            target(FIRST, graph.move(action.key, Direction.DOWN, false, previous).node);
        }
        target(DOWNLOAD, graph.move(FIRST.key, Direction.UP, false, previous).node);
        move(PLAY, graph, FIRST, Direction.UP);
        move(SECOND, graph, FIRST, Direction.DOWN);
        move(LAST, graph, SECOND, Direction.DOWN);
        move(FULL, graph, LAST, Direction.DOWN);
        move(LAST, graph, FULL, Direction.UP);
        check(standard().positions.get(FULL.key).vertical == Anchor.ENSURE_VISIBLE);
        check(DetailNavigation.keepTrackFooterPosition(LAST.key, FULL.key, LAST.key, FULL.key));
        check(DetailNavigation.keepTrackFooterPosition(FULL.key, LAST.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(SECOND.key, LAST.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(FULL.key, CARD_A.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(null, FULL.key, LAST.key, FULL.key));
        check(DetailNavigation.committedTrackEnd(true, 7, -1, 8, 10) == 8);
        check(DetailNavigation.committedTrackEnd(true, 7, -1, -1, -1) == 7);
        check(DetailNavigation.committedTrackEnd(false, 27, 12, -1, 30) == 27);
        check(DetailNavigation.committedTrackEnd(false, 27, 28, -1, 30) == -1);
        check(DetailNavigation.committedTrackEnd(false, 27, -1, -1, -1) == -1);
        check(DetailNavigation.committedTrackEnd(false, -1, -1, -1, 3) == -1);
    }

    private static void waitsForPlayBeforePositioningTheFirstTrack() {
        Header header = new Header(ARTIST, null, Arrays.asList(SHUFFLE, PLAY, DOWNLOAD), PLAY.key);
        Assembly album = assemble(header, Arrays.asList(new Track(UNAVAILABLE, null), new Track(FIRST, null)),
                null, Collections.emptyList());
        Span viewport = new Span(80, 640);
        Span play = new Span(520, 576);
        Span track = new Span(600, 674);

        class AlbumControls implements FocusController.Adapter {
            boolean playPlaced;
            int activations, trackPlacements;
            Consumer<Boolean> completion;

            @Override public FocusController.FocusResult tryFocus(FocusController.Request request) {
                return !playPlaced && PLAY.key.equals(request.target.key)
                        ? FocusController.FocusResult.NOT_REALIZED : FocusController.FocusResult.CONFIRMED;
            }
            @Override public void materialize(FocusController.Request request, Consumer<Boolean> callback) {
                target(PLAY, request.target);
                completion = callback;
            }
            @Override public void position(FocusController.Request request) {
                if (PLAY.key.equals(request.target.key)) {
                    check(request.direction == null ? request.source == null
                            : ARTIST.key.equals(request.source) || FIRST.key.equals(request.source));
                    check(Header.scrollDelta(viewport, play) == 0);
                } else if (FIRST.key.equals(request.target.key)) {
                    check(PLAY.key.equals(request.source));
                    check(album.positions.get(FIRST.key).vertical == Anchor.ROW_BOTTOM);
                    check(PositionPlanner.rowBottom(new PositionPlanner.AxisSnapshot(viewport, 0, 1000, 0),
                            track, track, 10) == 44);
                    trackPlacements++;
                }
            }
            @Override public boolean activate(Node node) {
                target(PLAY, node);
                activations++;
                return true;
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void targetUnavailable(FocusController.Request request) {
                throw new AssertionError("Lost declared album target");
            }
        }

        AlbumControls controls = new AlbumControls();
        FocusController focus = new FocusController(new NavigationHistory());
        controls.playPlaced = true;
        focus.bind(album.graph, controls, null);
        check(focus.move(Direction.UP, false) && ARTIST.key.equals(focus.confirmedFocus()));
        controls.playPlaced = false;
        check(focus.move(Direction.DOWN, false) && PLAY.key.equals(focus.logicalFocus()));
        check(focus.hasPendingFocus() && controls.trackPlacements == 0 && !focus.activate());
        controls.playPlaced = true;
        controls.completion.accept(true);
        check(PLAY.key.equals(focus.confirmedFocus()) && controls.trackPlacements == 0 && controls.activations == 0);
        check(focus.activate() && controls.activations == 1);
        check(focus.move(Direction.DOWN, false) && FIRST.key.equals(focus.confirmedFocus()));
        check(controls.trackPlacements == 1 && controls.activations == 1);
        check(focus.move(Direction.UP, false) && PLAY.key.equals(focus.confirmedFocus()));
        check(focus.move(Direction.UP, false) && ARTIST.key.equals(focus.confirmedFocus()));

        // Only a clipped child warrants correction. An oversized header artwork has no bearing on Play.
        check(Header.scrollDelta(viewport, new Span(610, 666)) == 26);
        check(Header.scrollDelta(viewport, new Span(65, 105)) == -15);
    }

    private static void preservesLastTrackFooterTransition() {
        Assembly album = standard();
        check(album.positions.get(FULL.key).vertical == Anchor.ENSURE_VISIBLE);
        check(DetailNavigation.keepTrackFooterPosition(LAST.key, FULL.key, LAST.key, FULL.key));
        check(DetailNavigation.keepTrackFooterPosition(FULL.key, LAST.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(null, LAST.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(SECOND.key, LAST.key, LAST.key, FULL.key));
        check(!DetailNavigation.keepTrackFooterPosition(FULL.key, CARD_A.key, LAST.key, FULL.key));
        Span viewport = new Span(80, 640);
        check(Header.scrollDelta(viewport, new Span(420, 485)) == 0);
        check(Header.scrollDelta(viewport, new Span(565, 640)) == 0);
        check(Header.scrollDelta(viewport, new Span(611, 659)) == 19);
        check(Header.scrollDelta(viewport, new Span(71, 115)) == -9);
    }

    private static void routesOptionsInTheirTrackContext() {
        Assembly assembly = standard();
        move(OPTIONS, assembly.graph, FIRST, Direction.RIGHT);
        move(FIRST, assembly.graph, OPTIONS, Direction.LEFT);
        move(SECOND, assembly.graph, OPTIONS, Direction.DOWN);
        move(PLAY, assembly.graph, OPTIONS, Direction.UP);
        move(null, assembly.graph, SECOND, Direction.RIGHT);
        Positioning position = assembly.positions.get(OPTIONS.key);
        check(position.vertical == Anchor.ROW_BOTTOM && FIRST.key.equals(position.enclosingRow));
    }

    private static void skipsMissingActionsAndTracks() {
        Node disabledPlay = new Node(PLAY.key, PLAY.role, false);
        Header missingPlay = new Header(null, null, Arrays.asList(disabledPlay, DOWNLOAD), PLAY.key);
        Assembly emptyTracks = assemble(missingPlay, Collections.singletonList(new Track(UNAVAILABLE, null)),
                null, Collections.singletonList(shelfWithTitle()));
        target(DOWNLOAD, emptyTracks.graph.entry(NO_HISTORY));
        move(TOP, emptyTracks.graph, DOWNLOAD, Direction.UP);
        move(CARD_A, emptyTracks.graph, DOWNLOAD, Direction.DOWN);

        Header emptyHeader = new Header(null, null, Collections.emptyList(), null);
        Assembly tracksOnly = assemble(emptyHeader, Arrays.asList(new Track(UNAVAILABLE, null), new Track(FIRST, null)),
                null, Collections.singletonList(shelfWithTitle()));
        target(FIRST, tracksOnly.graph.entry(NO_HISTORY));
        move(CARD_A, tracksOnly.graph, FIRST, Direction.DOWN);

        Assembly noActions = assemble(emptyHeader, Collections.emptyList(), null, Collections.emptyList());
        target(TOP, noActions.graph.entry(NO_HISTORY));
    }

    private static void entersRememberedShelfCardsAndKeepsTheLinkedHeadingReachable() {
        Assembly assembly = standard();
        NavigationGraph graph = assembly.graph;
        Function<String, Key> previous = group -> group.equals("shelf-content") ? CARD_B.key : null;
        move(CARD_A, graph, FULL, Direction.DOWN);
        target(CARD_B, graph.move(FULL.key, Direction.DOWN, false, previous).node);
        move(FULL, graph, HEADING, Direction.UP);
        target(CARD_B, graph.move(HEADING.key, Direction.DOWN, false, previous).node);
        move(HEADING, graph, CARD_B, Direction.UP);
        move(CARD_B, graph, CARD_A, Direction.RIGHT);
        move(SINGLE, graph, CARD_B, Direction.DOWN);
        move(CARD_A, graph, SINGLE, Direction.UP);
        target(CARD_B, graph.move(SINGLE.key, Direction.UP, false, previous).node);
        move(null, graph, SINGLE, Direction.DOWN);

        Positioning title = assembly.positions.get(HEADING.key);
        Positioning card = assembly.positions.get(CARD_B.key);
        check(title.vertical == Anchor.VISUAL_GROUP_BOTTOM && title.sharesShelf(card));
        check(!title.shelfLeading && card.shelfLeading);
        check(!title.sharesShelf(assembly.positions.get(SINGLE.key)));
        Header none = new Header(null, null, Collections.emptyList(), null);
        Assembly firstShelf = assemble(none, Collections.emptyList(), null, Collections.singletonList(shelfWithTitle()));
        target(CARD_A, firstShelf.graph.entry(NO_HISTORY));
        target(CARD_B, firstShelf.graph.entry(previous));
        Block loneHeading = Block.shelf("empty", HEADING, Layout.HORIZONTAL, Collections.emptyList());
        target(HEADING, assemble(none, Collections.emptyList(), null,
                Collections.singletonList(loneHeading)).graph.entry(NO_HISTORY));
    }

    private static void usesDeclaredMultirowNeighborsAndRestoresStableCards() {
        Node multiFirst = new Node(key("multi", "song:first"), "track", true, 0, 0);
        Node multiSecond = new Node(key("multi", "song:second"), "track", true, 1, 0);
        Node multiThird = new Node(key("multi", "song:third"), "track", true, 0, 1);
        Node multiFourth = new Node(key("multi", "song:fourth"), "track", true, 1, 1);
        Header header = new Header(ARTIST, DESCRIPTION, Arrays.asList(SHUFFLE, PLAY, DOWNLOAD), PLAY.key);
        Block multi = Block.shelf("most-played", null, Layout.COLUMN_SHELF,
                Arrays.asList(multiFirst, multiSecond, multiThird, multiFourth));
        Assembly details = assemble(header, Collections.emptyList(), null, Arrays.asList(multi, shelfWithTitle()));
        move(multiFirst, details.graph, PLAY, Direction.DOWN);
        move(multiSecond, details.graph, multiFirst, Direction.DOWN);
        move(multiFourth, details.graph, multiSecond, Direction.RIGHT);
        move(multiThird, details.graph, multiFourth, Direction.UP);
        move(CARD_A, details.graph, multiFourth, Direction.DOWN);

        NavigationGraph.Cursor origin = details.graph.cursor(CARD_B.key);
        Block updated = Block.shelf("associated", HEADING, Layout.HORIZONTAL, Arrays.asList(CARD_B, CARD_A));
        Assembly reordered = assemble(header, Collections.emptyList(), null, Arrays.asList(updated, multi));
        target(CARD_B, reordered.graph.restore(origin, NO_HISTORY));
    }

    private static Assembly standard() {
        Header header = new Header(ARTIST, DESCRIPTION, Arrays.asList(SHUFFLE, PLAY, DOWNLOAD), PLAY.key);
        List<Track> tracks = Arrays.asList(new Track(UNAVAILABLE, null),
                new Track(FIRST, OPTIONS), new Track(SECOND, null), new Track(LAST, null));
        return assemble(header, tracks, FULL, Arrays.asList(shelfWithTitle(),
                Block.shelf("similar", null, Layout.HORIZONTAL, Collections.singletonList(SINGLE))));
    }

    private static Block shelfWithTitle() {
        return Block.shelf("associated", HEADING, Layout.HORIZONTAL, Arrays.asList(CARD_A, CARD_B));
    }

    private static Assembly assemble(Header header, List<Track> tracks, Node full, List<Block> blocks) {
        Builder builder = new Builder("collection:456", "detail");
        builder.group(TOP.key.group, Layout.HORIZONTAL, Collections.singletonList(TOP), TOP.key);
        builder.group(BOTTOM.key.group, Layout.HORIZONTAL, Collections.singletonList(BOTTOM), BOTTOM.key);
        Map<Key, Positioning> positions = DetailNavigation.register(builder, header, tracks, full, blocks,
                Edge.to(TOP.key), Edge.to(TOP.key), Edge.to(BOTTOM.key));
        return new Assembly(builder.build(), positions);
    }

    private static Node node(String group, String item, String role) {
        return new Node(key(group, item), role, true);
    }

    private static Key key(String group, String item) {
        return new Key(group, item);
    }

    private static void move(Node expected, NavigationGraph graph, Node origin, Direction direction) {
        Destination move = graph.move(origin.key, direction, false, NO_HISTORY);
        target(expected, move == null ? null : move.node);
    }

    private static void target(Node expected, Node actual) {
        if (expected == null ? actual != null : actual == null || !expected.key.equals(actual.key)) {
            throw new AssertionError("Expected " + (expected == null ? null : expected.key)
                    + ", got " + (actual == null ? null : actual.key));
        }
    }

    private static void check(boolean value) {
        if (!value) {
            throw new AssertionError("Unexpected detail positioning policy");
        }
    }

    private static final class Assembly {
        final NavigationGraph graph;
        final Map<Key, Positioning> positions;

        Assembly(NavigationGraph graph, Map<Key, Positioning> positions) {
            this.graph = graph;
            this.positions = positions;
        }
    }
}
