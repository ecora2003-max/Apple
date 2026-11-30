package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.content.ContentSections;
import tv.applemusic.navigation.content.MainContentNavigation;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Phase;
import tv.applemusic.navigation.mode.LyricsScrollMode;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.PositionController;

/** Physical TV press sequences through the lyrics panel's window, graph and registered controls. */
public final class LyricsTvWorkflowTest {
    private static final Key ARTWORK = new Key(LyricsPanelNavigation.TITLE, "artwork");
    private static final Key ARTIST = LyricsPanelNavigation.ARTIST;
    private static final Key FAVORITE = new Key(LyricsPanelNavigation.TITLE, "favorite");
    private static final Key MORE = new Key(LyricsPanelNavigation.TITLE, "more");
    private static final Key SEEK = LyricsPanelNavigation.SEEK;
    private static final Key PLAY = LyricsPanelNavigation.PLAY;
    private static final Key NEXT = new Key(LyricsPanelNavigation.TRANSPORT, "next");
    private static final Key OUTPUT = new Key(LyricsPanelNavigation.AUXILIARY, "output");
    private static final Key FIRST = LyricsPanelNavigation.line(29, 12);
    private static final Key CURRENT = LyricsPanelNavigation.line(29, 18);
    private static final Key LAST = LyricsPanelNavigation.line(29, 41);

    public static void main(String[] args) {
        heldUpAndHeaderActionsShareOnePhysicalSequence();
        missingFavoritePreservesTheOriginalHeaderOrder();
        manualVersesResumeOnlyAtTheActualPlayingLine();
        supersededHoldCannotLeakIntoTheHeader();
        nativeModalAndNewHomeRouteRejectOldLyricsInput();
        lowerControlsAndExplicitSeekEditOwnTheirInput();
        lowerControlsReturnToManualOrPlayingVerse();
        System.out.println("Lyrics TV workflow passed.");
    }

    private static void heldUpAndHeaderActionsShareOnePhysicalSequence() {
        Fixture panel = new Fixture(true);
        panel.press(InputRouter.Key.DOWN);
        panel.at(LAST);
        panel.press(InputRouter.Key.UP);
        panel.at(CURRENT);
        panel.hold(InputRouter.Key.UP);
        panel.at(ARTIST);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(FAVORITE);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(MORE);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(MORE);
        assert panel.activations.isEmpty() : "Moving focus invoked a native action";
        panel.press(InputRouter.Key.DOWN);
        panel.at(CURRENT);
        panel.hold(InputRouter.Key.UP);
        panel.at(ARTIST);
        assert panel.activations.isEmpty();
        panel.press(InputRouter.Key.RIGHT);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(MORE);
        panel.press(InputRouter.Key.OK);
        assert panel.activations.equals(List.of(MORE)) : "Native More must run exactly once on OK";
    }

    private static void missingFavoritePreservesTheOriginalHeaderOrder() {
        Fixture panel = new Fixture(false);
        panel.hold(InputRouter.Key.UP);
        panel.at(ARTIST);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(MORE);
        panel.press(InputRouter.Key.LEFT);
        panel.at(ARTIST);
        panel.press(InputRouter.Key.DOWN);
        panel.at(CURRENT);
        assert panel.activations.isEmpty();
    }

    private static void manualVersesResumeOnlyAtTheActualPlayingLine() {
        Fixture panel = new Fixture(true);
        panel.press(InputRouter.Key.UP);
        panel.at(FIRST);
        assert panel.paused && panel.pauses == 1;
        panel.playingLine = LAST; // Original player advanced while the reader stayed on FIRST.
        panel.press(InputRouter.Key.UP);
        panel.at(FIRST);
        panel.press(InputRouter.Key.DOWN);
        panel.at(CURRENT);
        assert panel.paused && panel.pauses == 1 && panel.resumes == 0;
        panel.press(InputRouter.Key.DOWN);
        panel.at(LAST);
        assert !panel.paused && panel.resumes == 1 && panel.playingLine.equals(LAST);
        panel.press(InputRouter.Key.DOWN);
        panel.at(LAST);
        assert panel.shows == 0 && !panel.lower.holds();
        assert panel.activations.isEmpty() : "Browsing timed verses must not seek or select a line";
        panel.press(InputRouter.Key.OK);
        assert panel.activations.equals(List.of(LAST)) : "Explicit OK reaches the real line action exactly once";
    }

    private static void supersededHoldCannotLeakIntoTheHeader() {
        Fixture panel = new Fixture(true);
        InputRouter router = panel.session.router();
        assert router.handle(InputRouter.Key.UP, Phase.DOWN, 0);
        InputRouter.HoldDeadline stale = router.pendingHold();
        assert stale != null;
        assert router.handle(InputRouter.Key.RIGHT, Phase.DOWN, 70);
        assert router.handle(InputRouter.Key.RIGHT, Phase.UP, 90);
        assert !router.onHoldDeadline(stale, 650);
        assert router.handle(InputRouter.Key.UP, Phase.UP, 670);
        panel.at(CURRENT);
        assert panel.activations.isEmpty();
    }

    private static void nativeModalAndNewHomeRouteRejectOldLyricsInput() {
        Fixture panel = new Fixture(true);
        InputRouter router = panel.session.router();
        assert !router.handle(InputRouter.Key.OTHER, Phase.DOWN, 0);
        assert router.handle(InputRouter.Key.UP, Phase.DOWN, 100);
        InputRouter.HoldDeadline deadline = router.pendingHold();
        panel.session.suspend(); // Native modal window owns the physical input.
        assert !router.handle(InputRouter.Key.BACK, Phase.DOWN, 150);
        assert !router.handle(InputRouter.Key.BACK, Phase.UP, 200);
        assert !router.onHoldDeadline(deadline, 650);
        assert router.handle(InputRouter.Key.UP, Phase.UP, 700);
        panel.session.resume();
        panel.at(CURRENT);
        assert panel.pauses == 0 && panel.activations.isEmpty();

        assert router.handle(InputRouter.Key.UP, Phase.DOWN, 800);
        InputRouter.HoldDeadline oldPanel = router.pendingHold();
        panel.session.regions().remove(panel.handle);
        Key first = new Key("home-shelf", "first"), second = new Key("home-shelf", "second");
        NavigationGraph.Builder graph = new NavigationGraph.Builder("home", "content");
        MainContentNavigation.registerFeed(graph, "home-content", null, List.of(ContentSections.Block.shelf(
                "home-shelf", null, NavigationGraph.Layout.HORIZONTAL, List.of(node(first, true), node(second, true)))),
                null, null);
        RegisteredComponentAdapter home = new RegisteredComponentAdapter(panel.session.focus(), new PositionController());
        home.registerContainer("home", panel);
        home.setModel(Map.of(first, new RegisteredComponentAdapter.Slot("home", 0),
                second, new RegisteredComponentAdapter.Slot("home", 1)));
        home.bind(first, panel.new Cell(first));
        home.bind(second, panel.new Cell(second));
        WindowRouteCoordinator.Handle homeHandle = panel.session.regions().registerContent(graph.build(), home,
                first, WindowRouteCoordinator.Exits.none());
        assert panel.session.regions().requestEntry(homeHandle);
        panel.at(first);
        assert !router.onHoldDeadline(oldPanel, 1400);
        assert router.handle(InputRouter.Key.UP, Phase.UP, 1410);
        panel.clock = 1450;
        panel.press(InputRouter.Key.RIGHT);
        panel.at(second);
        assert !router.handle(InputRouter.Key.OTHER, Phase.DOWN, 1600);
        assert !router.handle(InputRouter.Key.OTHER, Phase.UP, 1620);
        assert panel.activations.isEmpty() && panel.pauses == 0;
    }

    private static void lowerControlsAndExplicitSeekEditOwnTheirInput() {
        Fixture panel = new Fixture(true);
        panel.openControls();
        panel.press(InputRouter.Key.DOWN);
        panel.at(PLAY);
        panel.press(InputRouter.Key.RIGHT);
        panel.at(NEXT);
        panel.press(InputRouter.Key.DOWN);
        panel.at(OUTPUT);
        panel.press(InputRouter.Key.UP);
        panel.at(NEXT);
        panel.press(InputRouter.Key.UP);
        panel.at(SEEK);
        assert panel.hides == 0 && panel.lower.holds() && panel.activations.isEmpty();
        panel.press(InputRouter.Key.OK);
        assert panel.edit.isActive() && panel.seek.writes == 0;
        panel.press(InputRouter.Key.BACK);
        assert !panel.edit.isActive() && panel.hides == 0 && panel.seek.writes == 0;
        panel.at(SEEK);
        panel.press(InputRouter.Key.UP);
        assert panel.hides == 1 && !panel.lower.holds();
        panel.at(CURRENT);

        panel.openControls();
        panel.press(InputRouter.Key.DOWN);
        panel.at(NEXT);
        panel.session.suspend();
        assert !panel.session.router().handle(InputRouter.Key.BACK, Phase.DOWN, panel.clock);
        assert !panel.session.router().handle(InputRouter.Key.BACK, Phase.UP, panel.clock + 30);
        panel.session.resume();
        panel.clock += 100;
        assert panel.hides == 1 && panel.lower.holds();
        panel.at(NEXT);
        panel.press(InputRouter.Key.BACK);
        assert panel.hides == 2 && !panel.lower.holds() && panel.seek.writes == 0;
        assert panel.activations.isEmpty() && panel.pauses == 0;
        panel.at(CURRENT);
    }

    private static void lowerControlsReturnToManualOrPlayingVerse() {
        Fixture manual = new Fixture(true);
        manual.press(InputRouter.Key.UP);
        manual.at(FIRST);
        manual.openControls();
        manual.playingLine = LAST;
        manual.press(InputRouter.Key.BACK);
        manual.at(FIRST);
        assert manual.paused && manual.pauses == 1 && manual.resumes == 0;
        assert manual.seek.writes == 0 && manual.activations.isEmpty();

        Fixture following = new Fixture(true);
        following.openControls();
        following.playingLine = LAST;
        following.press(InputRouter.Key.UP);
        following.at(LAST);
        assert !following.paused && following.pauses == 0;
        assert following.seek.writes == 0 && following.activations.isEmpty();
    }

    /** Only the native media timeline and native layout availability are test doubles. */
    private static final class Seek implements NativeEditMode.Binding {
        long value = 25;
        int writes;
        @Override public NativeEditMode.Semantics semantics() { return NativeEditMode.Semantics.IMMEDIATE; }
        @Override public NativeEditMode.Snapshot snapshot() {
            return new NativeEditMode.Snapshot("lyrics-native-player", "track-29", 1, value, 0, 180);
        }
        @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) { return snapshot(); }
        @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
            writes++;
            value = destination;
            return snapshot();
        }
        @Override public void end(NativeEditMode.Exit reason) {}
    }

    private static final class Fixture implements RegisteredComponentAdapter.Container, LyricsControlsMode.Host {
        final BoundNavigationSession session = new BoundNavigationSession();
        final RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        final List<Key> activations = new ArrayList<>(), focusRequests = new ArrayList<>();
        final WindowRouteCoordinator.Handle handle;
        final NavigationGraph readingGraph, controlsGraph;
        final LyricsControlsMode lower = new LyricsControlsMode(this);
        final NativeEditMode edit = new NativeEditMode();
        final Seek seek = new Seek();
        int shows, hides;
        final Map<Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        Key nativeFocus, playingLine = CURRENT;
        Frame manualOrigin;
        int pauses, resumes;
        boolean paused;
        long clock;
        final LyricsScrollMode following = new LyricsScrollMode(() -> {
            assert !paused;
            paused = true;
            pauses++;
            return () -> { paused = false; resumes++; };
        });

        Fixture(boolean favorite) {
            List<Node> header = List.of(node(ARTWORK, true), node(ARTIST, true), node(FAVORITE, favorite), node(MORE, true));
            List<Node> lines = List.of(node(FIRST, true), node(CURRENT, true), node(LAST, true));
            List<Node> transport = List.of(node(PLAY, true), node(NEXT, true));
            List<Node> auxiliary = List.of(node(OUTPUT, true));
            readingGraph = LyricsPanelNavigation.graph(header, lines, List.of(), List.of(), CURRENT, false);
            controlsGraph = LyricsPanelNavigation.controlsGraph(node(SEEK, true), transport, auxiliary, false);
            adapter.registerContainer("original-controls", this);
            for (List<Node> group : List.of(header, lines, List.of(node(SEEK, true)), transport, auxiliary)) {
                for (Node node : group) {
                    if (node.available) {
                        slots.put(node.key, new RegisteredComponentAdapter.Slot("original-controls", slots.size()));
                    }
                }
            }
            adapter.setModel(slots);
            for (Key key : slots.keySet()) adapter.bind(key, new Cell(key));
            handle = session.regions().registerPanel(readingGraph, adapter, CURRENT,
                    new LyricsPanelInput(session.focus(), new PlayerEditInput(lower, edit)));
            assert session.regions().requestEntry(handle);
            at(CURRENT);
        }

        @Override public boolean canOpenFromLine() {
            return nativeFocus != null && LyricsPanelNavigation.LINES.equals(nativeFocus.group)
                    && nativeFocus.equals(session.focus().confirmedFocus());
        }
        @Override public boolean onSeek() { return SEEK.equals(nativeFocus); }
        @Override public boolean show() {
            shows++;
            manualOrigin = paused ? session.regions().captureFocusedOrigin() : null;
            return !paused || manualOrigin != null;
        }
        @Override public void hide() {
            hides++;
            Frame saved = LyricsControlsMode.returnOrigin(manualOrigin, 29, 29, slots.keySet());
            Key entry = saved == null ? playingLine : saved.focus.key;
            session.regions().updatePanel(handle, readingGraph, entry);
            assert session.regions().requestEntry(handle, saved);
        }
        @Override public void nextLine() { session.focus().move(NavigationGraph.Direction.DOWN, false); }

        void openControls() {
            InputRouter router = session.router();
            Key verse = nativeFocus;
            int focusCount = focusRequests.size(), previousShows = shows;
            assert router.handle(InputRouter.Key.DOWN, Phase.DOWN, clock);
            InputRouter.HoldDeadline deadline = router.pendingHold();
            assert deadline != null;
            long due = deadline.uptimeMillis();
            assert router.handle(InputRouter.Key.DOWN, Phase.REPEAT, due - 1);
            at(verse);
            assert shows == previousShows;
            assert router.onHoldDeadline(deadline, due);
            assert lower.opening() && shows == previousShows + 1 && focusRequests.size() == focusCount;
            assert router.handle(InputRouter.Key.RIGHT, Phase.DOWN, due + 2);
            assert router.handle(InputRouter.Key.RIGHT, Phase.UP, due + 4);
            at(verse); // Before the real controls mount, no input can pass through to a verse.
            session.regions().updatePanel(handle, controlsGraph, SEEK);
            if (!SEEK.equals(session.focus().confirmedFocus())) assert session.regions().requestEntry(handle);
            at(SEEK);
            lower.confirmed();
            assert router.handle(InputRouter.Key.DOWN, Phase.REPEAT, due + 45);
            assert router.handle(InputRouter.Key.DOWN, Phase.UP, due + 60);
            at(SEEK);
            assert focusRequests.subList(focusCount, focusRequests.size()).equals(List.of(SEEK));
            assert lower.holds() && !lower.opening();
            clock = due + 90;
        }

        void press(InputRouter.Key key) {
            assert session.router().handle(key, Phase.DOWN, clock);
            assert session.router().handle(key, Phase.UP, clock + 60);
            clock += 80;
        }

        void hold(InputRouter.Key key) {
            Key before = nativeFocus;
            int beforeCount = focusRequests.size();
            InputRouter router = session.router();
            assert router.handle(key, Phase.DOWN, clock);
            InputRouter.HoldDeadline deadline = router.pendingHold();
            assert deadline != null : "Physical key was not reserved for a hold";
            long due = deadline.uptimeMillis();
            assert router.handle(key, Phase.REPEAT, due - 1);
            assert !router.onHoldDeadline(deadline, due - 1);
            at(before);
            assert router.onHoldDeadline(deadline, due);
            Key held = nativeFocus;
            assert router.handle(key, Phase.REPEAT, due + 35);
            assert !router.onHoldDeadline(deadline, due + 40);
            assert router.handle(key, Phase.UP, due + 50);
            at(held);
            assert focusRequests.subList(beforeCount, focusRequests.size()).equals(List.of(held))
                    : "A held key transiently focused another control or repeated";
            clock = due + 80;
        }

        void at(Key key) {
            assert key.equals(nativeFocus) : "native " + nativeFocus + ", expected " + key;
            assert key.equals(session.focus().confirmedFocus()) : "request lacks native confirmation";
        }

        @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
            throw new AssertionError("Unexpected materialization of a mounted control");
        }
        @Override public void cancel(FocusController.Request request) {}
        @Override public int offset() { return 0; }
        @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            LyricsVerseFollow.confirmed(following, request.source, request.target.key, request.direction, playingLine);
            if (request.restoreFrame != null) LyricsVerseFollow.returned(following, request.target.key, playingLine);
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, true));
        }

        private final class Cell implements RegisteredComponentAdapter.Control {
            final Key key;
            Cell(Key key) { this.key = key; }
            @Override public boolean usable() { return true; }
            @Override public boolean focused() { return key.equals(nativeFocus); }
            @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
                nativeFocus = key;
                focusRequests.add(key);
                return FocusController.FocusResult.CONFIRMED;
            }
            @Override public boolean invokeOriginalAction() {
                if (SEEK.equals(key)) {
                    return edit.begin(seek, NativeEditMode.Rules.range(NativeEditMode.Axis.HORIZONTAL, 5, 180, 900, 3));
                }
                activations.add(key);
                return true;
            }
        }
    }

    private static Node node(Key key, boolean available) { return new Node(key, "original-control", available); }
}
