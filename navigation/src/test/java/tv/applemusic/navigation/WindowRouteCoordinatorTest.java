package tv.applemusic.navigation;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.mode.ViewportReadingMode;
import tv.applemusic.navigation.feed.RadioActionOrder;
import tv.applemusic.navigation.feed.EditorialShelfOrder;
import tv.applemusic.navigation.feed.FeedReturnPoint;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.library.LibraryLayout;

/** Model-only integration of real adapter contracts; no Android-runtime claim. */
public final class WindowRouteCoordinatorTest {
    private static final class Window {
        final BoundNavigationSession session = new BoundNavigationSession();
        final WindowRouteCoordinator regions = session.regions();
        Control focused;
        void focus(Control next) { focused = next; }
    }

    private static final class Control implements RegisteredComponentAdapter.Control {
        final Window window;
        boolean available = true;
        boolean alsoFocused;
        boolean pending;
        FocusController.Request lastRequest;
        int clicks;
        int requests;
        Runnable duringRequest;
        Control(Window window) { this.window = window; }
        @Override public boolean usable() { return available; }
        @Override public boolean focused() { return alsoFocused || window.focused == this; }
        @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
            requests++;
            lastRequest = request;
            if (duringRequest != null) duringRequest.run();
            if (pending) return FocusController.FocusResult.PENDING_NATIVE;
            window.focus(this);
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public boolean invokeOriginalAction() { clicks++; return true; }
    }

    private static final class Region {
        final Window window;
        final String group;
        final String route;
        final String scope;
        final Map<Key, Control> controls = new LinkedHashMap<>();
        final Map<Key, RegisteredComponentAdapter.Binding> bindings = new LinkedHashMap<>();
        final RegisteredComponentAdapter adapter;
        NavigationHistory.Frame restored;
        FocusController.Request positioned;
        int offset;
        Region(Window window, String route, String group, String... items) {
            this.window = window;
            this.route = route;
            this.group = group;
            scope = group + ":scope";
            adapter = new RegisteredComponentAdapter(window.session.focus(), new PositionController());
            adapter.registerContainer(group, new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control,
                        FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                    restored = request.restoreFrame;
                    positioned = request;
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return offset; }
            });
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            for (String item : items) {
                Key key = key(item);
                slots.put(key, new RegisteredComponentAdapter.Slot(group, slots.size()));
                controls.put(key, new Control(window));
            }
            adapter.setModel(slots);
            controls.forEach((key, control) -> bindings.put(key, adapter.bind(key, control)));
        }
        Key key(String id) { return new Key(group, id); }
        NavigationGraph graph(Layout layout, String defaultItem) {
            java.util.List<Node> nodes = new java.util.ArrayList<>();
            controls.forEach((key, control) -> nodes.add(new Node(key, "action", control.available)));
            Key entry = defaultItem == null ? null : key(defaultItem);
            NavigationGraph.Builder builder = new NavigationGraph.Builder(route, scope)
                    .group(group, layout, nodes, entry);
            if (entry != null) builder.entryItem(entry);
            return builder.build();
        }
        void nativeFocus(String item, WindowRouteCoordinator.Handle handle) {
            Key key = key(item);
            window.focus(controls.get(key));
            adapter.nativeFocused(bindings.get(key), route, scope);
            window.regions.focused(handle, key);
        }
    }

    public static void main(String[] args) {
        if (args.length == 1 && "--probe-classic-retry".equals(args[0])) {
            probeClassicRetryRegistration();
            return;
        }
        topMainBottomRestoreExactOrigin();
        fixedBottomReentryPreservesOtherScopes();
        selectedTabIsNotFocusAndSearchOverride();
        freshPressAcquiresRegisteredFocusWithoutPositioning();
        freshPressUsesLiveFocusAndRespectsNativeHandoff();
        focusAmbiguityInOneRegionPreventsAnotherFromAcquiring();
        staleHandlesAndNativeHandoff();
        suspendedWindowCannotRunPendingNativeAction();
        explicitDetailEntryAndModalRestore();
        unavailableBottomCannotCaptureInput();
        independentNativeFocusCapturesContentOrigin();
        modalOpenerRequiresUniqueNativeFocus();
        exclusivePanelRestoresUnderlyingWindow();
        modalAfterNativeFocusClearRestoresOrigin();
        nativeCoverSiblingSupersedesOnlyMatchingPendingFocus();
        panelNativeHandoffReplacementAndReturn();
        panelAcquisitionNeverResumesOldGraph();
        duplicateRegionCannotCorruptLiveOwner();
        nativeCombinedClickOnlyAtConfirmedKey();
        libraryRecentUsesOriginalCombinedClick();
        libraryOwnsTheSynchronousGainFromTop();
        nativeBoundaryOnlyWithoutRegisteredMoveOrHold();
        partialContentRequiresExactRememberedTopEntry();
        radioStartsAtItsFirstNativeInterval();
        radioStationShelfReturnsAfterNativeCombinedOk();
        readingViewportKeepsOuterRegionsAndPressesIsolated();
        absentRegionBoundaryRequiresConfirmedNativeTarget();
        System.out.println("WindowRouteCoordinatorTest: cross-region model scenarios passed");
    }

    private static void radioStartsAtItsFirstNativeInterval() {
        for (int index = 0; index <= 2; index++) {
            for (boolean staticPrefix : Arrays.asList(false, true)) {
                Window window = new Window();
                Region top = new Region(window, "top", "tabs", "radio");
                Region actions = new Region(window, "radio", "radio:actions", "first");
                WindowRouteCoordinator.Handle toolbar = window.regions.registerTop(
                        top.graph(Layout.HORIZONTAL, "radio"), top.adapter, top.key("radio"));
                top.nativeFocus("radio", toolbar);
                java.util.NavigableMap<Integer, java.util.List<Key>> columns = new java.util.TreeMap<>();
                columns.put(index, Collections.singletonList(actions.key("first")));
                RadioActionOrder order = new RadioActionOrder("radio", actions.scope, columns, index + 1, staticPrefix);
                window.regions.registerContent(order.graph, actions.adapter, order.entry, order.exits);
                check(top.key("radio").equals(window.session.focus().confirmedFocus()), "mount kept toolbar focus");
                boolean expected = index == 0 || index == 1 && staticPrefix;
                check(window.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10) == expected,
                        "Down stayed native across unbound earlier Radio content");
                check(window.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 80) == expected,
                        "release followed the owner of the initial Down");
                Key destination = expected ? actions.key("first") : top.key("radio");
                check(destination.equals(window.session.focus().confirmedFocus()), "first Radio entry");
                check(actions.controls.get(actions.key("first")).clicks == 0, "Down cannot activate Radio");
            }
        }
    }

    private static void radioStationShelfReturnsAfterNativeCombinedOk() {
        Window window = new Window();
        Region top = new Region(window, "top", "tabs", "radio");
        Region stations = new Region(window, "radio:station-shelves", "station-cards", "station-a", "station-b");
        Key first = stations.key("station-a"), second = stations.key("station-b");
        WindowRouteCoordinator.Handle toolbar = window.regions.registerTop(top.graph(Layout.HORIZONTAL, "radio"),
                top.adapter, top.key("radio"));
        top.nativeFocus("radio", toolbar);
        Object fragment = new Object();
        FeedReturnPoint point = new FeedReturnPoint(fragment, window);
        EditorialShelfOrder.Section shelf =
                new EditorialShelfOrder.Section(null, Arrays.asList(first, second));
        java.util.NavigableMap<Integer, EditorialShelfOrder.Section> sections = new java.util.TreeMap<>();
        sections.put(1, shelf);
        NavigationGraph graph = EditorialShelfOrder.graph(stations.route, stations.scope, sections);
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Arrays.asList(first, second),
                Collections.singleton(first.group), Collections.emptySet(), Collections.emptySet(), null, Arrays.asList(first, second),
                Collections.emptyMap(), key -> {
                    point.capture(fragment, window, key, window.regions.capture());
                    return true;
                }, true);
        window.regions.registerContent(graph, stations.adapter, first, exits);
        move(window, Direction.DOWN, false, first);
        move(window, Direction.RIGHT, false, second);
        InputRouter router = window.session.router();
        check(!router.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 50), "original station receives OK");
        check(!router.handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 650), "original station receives held OK");
        check(!router.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 750), "original station receives release");
        check(stations.controls.get(second).clicks == 0, "companion does not duplicate the station callback");
        point.obscured(fragment, window);
        NavigationHistory.Frame saved = point.ready(fragment, window, graph.regionKeys()::contains);
        check(saved != null && second.equals(saved.focus.key), "native return preserves the exact station identity");
        move(window, Direction.UP, true, top.key("radio"));
        window.regions.restore(saved);
        check(second.equals(window.session.focus().confirmedFocus()), "Back returns to the original station");
    }

    /** Characterizes W20 for a proposed asynchronous error overlay. Run only on explicit request. */
    private static void probeClassicRetryRegistration() {
        Window w = new Window();
        Region room = new Region(w, "room", "room-items", "one");
        WindowRouteCoordinator.Handle origin = w.regions.registerContent(room.graph(Layout.VERTICAL, "one"),
                room.adapter, room.key("one"), exits(room, null));
        room.nativeFocus("one", origin);
        check(w.regions.setNativeInput(origin, true) && w.regions.ownsNativeInput(origin),
                "setup: the original room holds an exact native handoff");
        Region retry = new Region(w, "room-error", "retry-actions", "one");
        w.regions.registerContent(retry.graph(Layout.VERTICAL, "one"), retry.adapter,
                retry.key("one"), exits(retry, null));
        check(w.regions.isRegistered(origin) && !w.regions.ownsNativeInput(origin)
                        && !w.regions.setNativeInput(origin, false),
                "W20 content publication displaced the original native handoff");
        System.out.println("W20: registering a second content region displaces the original native handoff");

        Window suspended = new Window();
        Region toolbar = new Region(suspended, "toolbar", "tabs", "one");
        WindowRouteCoordinator.Handle top = suspended.regions.registerTop(toolbar.graph(Layout.HORIZONTAL, "one"),
                toolbar.adapter, toolbar.key("one"));
        toolbar.nativeFocus("one", top);
        check(suspended.regions.ownsInput(top) && suspended.regions.captureFocusedOrigin() != null,
                "setup: the focused toolbar owns input");
        suspended.session.suspend();
        check(!suspended.regions.ownsInput(top) && suspended.regions.captureFocusedOrigin() != null,
                "W20 still captures a focused origin in a suspended window");
        System.out.println("W20: a suspended window can retain a confirmed, natively focused origin");
    }

    private static WindowRouteCoordinator.Exits exits(Region main, Key fixedDown) {
        return new WindowRouteCoordinator.Exits(Collections.singleton(main.key("one")),
                Collections.singleton(main.group), Collections.emptySet(),
                Collections.singleton(main.group), fixedDown);
    }

    private static void readingViewportKeepsOuterRegionsAndPressesIsolated() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "search");
        Region lyrics = new Region(w, "lyrics", "viewport", "one", "report");
        WindowRouteCoordinator.Handle toolbar = w.regions.registerTop(
                top.graph(Layout.HORIZONTAL, "search"), top.adapter, top.key("search"));
        WindowRouteCoordinator.Handle content = w.regions.registerContent(lyrics.graph(Layout.VERTICAL, "one"),
                lyrics.adapter, lyrics.key("one"), exits(lyrics, null));
        Key read = lyrics.key("one");
        lyrics.nativeFocus("one", content);
        WindowRouteCoordinator.Handle[] active = {null};
        int[] movement = {0};
        ViewportReadingMode mode = new ViewportReadingMode(
                () -> w.regions.ownsInput(active[0]) && read.equals(w.session.focus().confirmedFocus()),
                direction -> movement[0] += direction, () -> w.regions.remove(active[0]));
        NavigationGraph panel = new NavigationGraph.Builder(lyrics.route, "lyrics:reading")
                .group(lyrics.group, Layout.VERTICAL, Collections.singletonList(new Node(read, "READ", true)), read)
                .entryItem(read).build();
        active[0] = w.regions.registerPanel(panel, lyrics.adapter, read, mode);
        InputRouter input = w.session.router();
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 100), "read mode captures Down");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 120), "quick repeat retained");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 260), "later repeat retained");
        check(movement[0] == 2 && read.equals(w.session.focus().confirmedFocus()),
                "reading scroll does not focus report, and scroll repeats are cadence limited");
        check(input.handle(InputRouter.Key.BACK, InputRouter.Phase.DOWN, 280), "read mode captures Back");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 470), "previous Down stays owned");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 490), "previous Down release stays owned");
        check(input.handle(InputRouter.Key.BACK, InputRouter.Phase.UP, 510), "mode-closing Back release stays owned");
        check(movement[0] == 2 && w.regions.ownsInput(content), "exact viewport restored without stale motion");
        check(!input.handle(InputRouter.Key.BACK, InputRouter.Phase.DOWN, 530), "next Back goes to native route");
        move(w, Direction.UP, false, top.key("search"));
        check(w.regions.ownsInput(toolbar), "outer toolbar is reachable again");
        move(w, Direction.DOWN, false, read);
        active[0] = w.regions.registerPanel(panel, lyrics.adapter, read, mode);
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 550) && movement[0] == 1, "read scroll up");
        w.session.suspend();
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 600), "native modal outranks reading");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.REPEAT, 720) && movement[0] == 1,
                "suspended mode does not process held scroll");
        w.regions.remove(active[0]);
        w.session.resume();
        check(w.regions.ownsInput(content) && read.equals(w.session.focus().confirmedFocus()),
                "native modal return can keep the original viewport without reviving reading");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 740), "suspended read press release retained");
        w.session.close();
    }

    private static void modalOpenerRequiresUniqueNativeFocus() {
        Window w = new Window();
        Region main = new Region(w, "share", "main", "one", "two");
        Region top = new Region(w, "top", "tabs", "left", "right");
        w.regions.registerTop(top.graph(Layout.HORIZONTAL, "left"), top.adapter, top.key("left"));
        WindowRouteCoordinator.Handle owner = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        main.nativeFocus("one", owner);
        check(w.regions.captureFocusedOrigin().focus.key.equals(main.key("one")), "confirmed live opener");
        w.focus(null);
        check(w.regions.capture().focus != null && w.regions.captureFocusedOrigin() == null,
                "last confirmed key survives native loss but cannot identify a modal opener");
        w.focus(main.controls.get(main.key("two")));
        check(w.regions.captureFocusedOrigin() == null, "current native control differs from the model cursor");
        w.focus(main.controls.get(main.key("one")));
        main.controls.get(main.key("two")).alsoFocused = true;
        check(w.regions.captureFocusedOrigin() == null, "multiple focused controls in the originating region");
        main.controls.get(main.key("two")).alsoFocused = false;
        top.controls.get(top.key("left")).alsoFocused = true;
        check(w.regions.captureFocusedOrigin() == null, "second focused region");
        top.controls.get(top.key("right")).alsoFocused = true;
        check(w.regions.captureFocusedOrigin() == null, "ambiguity in a different region must not look unfocused");
        w.session.close();
    }


    private static void fixedBottomReentryPreservesOtherScopes() {
        Window w = new Window();
        Region main = new Region(w, "main", "tracks", "one", "two");
        Region bottom = new Region(w, "bottom", "mini", "play", "item", "more");
        WindowRouteCoordinator.Exits edges = new WindowRouteCoordinator.Exits(Collections.emptySet(),
                Collections.emptySet(), Collections.singleton(main.key("two")), Collections.singleton(main.group));
        WindowRouteCoordinator.Handle content = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), edges);
        WindowRouteCoordinator.Handle low = w.regions.registerBottomWithFixedEntry(
                bottom.graph(Layout.HORIZONTAL, "item"), bottom.adapter, bottom.key("item"));
        main.nativeFocus("two", content);
        NavigationHistory.Frame mainFrame = w.regions.capture();
        move(w, Direction.DOWN, false, bottom.key("item"));
        move(w, Direction.RIGHT, false, bottom.key("more"));
        NavigationHistory.Frame menuOrigin = w.regions.capture();
        check(menuOrigin.focus.key.equals(bottom.key("more")), "capture keeps real opener identity");
        w.regions.reconcile();
        check(w.session.focus().confirmedFocus().equals(bottom.key("more")), "refresh stays on transport or overflow");
        move(w, Direction.UP, false, main.key("two"));
        move(w, Direction.DOWN, true, bottom.key("item"));
        move(w, Direction.LEFT, false, bottom.key("play"));
        w.regions.restore(menuOrigin);
        check(w.session.focus().confirmedFocus().equals(bottom.key("item")), "bottom modal returns to current item");
        move(w, Direction.RIGHT, false, bottom.key("more"));
        w.regions.setNativeInput(low, true);
        Region full = new Region(w, "full", "controls", "play");
        WindowRouteCoordinator.Handle panel = w.regions.registerPanel(full.graph(Layout.HORIZONTAL, "play"),
                full.adapter, full.key("play"), null);
        check(w.regions.requestEntry(panel), "native full player acquires input");
        w.regions.remove(panel);
        check(w.regions.setNativeInput(low, false), "native collapse");
        check(w.session.focus().confirmedFocus().equals(bottom.key("item")), "lower bar reentered after panel");
        w.regions.restore(mainFrame);
        check(w.session.focus().confirmedFocus().equals(main.key("two")), "content modal keeps original item");
        check(!w.session.focus().hasPendingFocus() && bottom.controls.get(bottom.key("item")).clicks == 0,
                "entry is focus only");
    }

    private static void topMainBottomRestoreExactOrigin() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "menu", "library", "search", "overflow");
        Region main = new Region(w, "library", "library-grid", "one", "two", "three");
        Region bottom = new Region(w, "bottom", "player", "play", "next");
        WindowRouteCoordinator.Handle hi = w.regions.registerTop(
                top.graph(Layout.HORIZONTAL, "library"), top.adapter, top.key("library"));
        WindowRouteCoordinator.Handle middle = w.regions.registerContent(
                main.graph(Layout.VERTICAL, "one"), main.adapter, main.key("one"), exits(main, null));
        WindowRouteCoordinator.Handle low = w.regions.registerBottom(
                bottom.graph(Layout.HORIZONTAL, "play"), bottom.adapter, bottom.key("play"));
        check(!w.session.hasActiveScope(), "registration is not focus");
        main.nativeFocus("two", middle);
        main.offset = 222;
        check(w.regions.ownsInput(middle), "native main acquired");
        move(w, Direction.UP, true, top.key("library"));
        check(w.regions.ownsInput(hi), "top owns input");
        move(w, Direction.RIGHT, false, top.key("search"));
        move(w, Direction.RIGHT, false, top.key("overflow"));
        move(w, Direction.DOWN, false, main.key("two"));
        check(main.restored != null && main.restored.scrollOffsets.get(main.group) == 222,
                "return frame includes original content offset");
        move(w, Direction.DOWN, true, bottom.key("play"));
        check(w.regions.ownsInput(low), "bottom owns input");
        move(w, Direction.RIGHT, false, bottom.key("next"));
        move(w, Direction.UP, false, main.key("two"));
        check(w.session.focus().activate() && main.controls.get(main.key("two")).clicks == 1,
                "only original focused action");
        w.session.close();
        check(!w.regions.isRegistered(middle), "closed window discards tokens");
    }

    private static void selectedTabIsNotFocusAndSearchOverride() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "library", "search", "overflow");
        Region main = new Region(w, "search", "genres", "one", "two");
        WindowRouteCoordinator.Handle hi = w.regions.registerTop(
                top.graph(Layout.HORIZONTAL, "search"), top.adapter, top.key("search"));
        WindowRouteCoordinator.Handle middle = w.regions.registerContent(
                main.graph(Layout.VERTICAL, "one"), main.adapter, main.key("one"), exits(main, main.key("one")));
        main.nativeFocus("two", middle);
        move(w, Direction.UP, true, top.key("search"));
        move(w, Direction.DOWN, false, main.key("one"));
        main.nativeFocus("two", middle);
        move(w, Direction.UP, true, top.key("search"));
        move(w, Direction.RIGHT, false, top.key("overflow"));
        move(w, Direction.DOWN, false, main.key("two"));
        check(w.regions.updateTop(hi, top.graph(Layout.HORIZONTAL, "library"), top.key("library")),
                "active selection update");
        move(w, Direction.UP, true, top.key("library"));
    }

    private static void freshPressAcquiresRegisteredFocusWithoutPositioning() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "library", "search", "overflow");
        Region main = new Region(w, "library", "items", "one", "two");
        w.regions.registerTop(top.graph(Layout.HORIZONTAL, "library"), top.adapter, top.key("library"));
        // Compose learns focus before its posted row/region reconciliation runs.
        w.focus(top.controls.get(top.key("search")));
        check(!w.session.hasActiveScope(), "no owner notification has run");
        w.session.prepareNavigationPress();
        check(top.key("search").equals(w.session.focus().confirmedFocus()), "first press sees registered focus");
        check(top.positioned == null, "passive acquisition cannot schedule scroll");
        check(w.session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.DOWN, 10),
                "the first real direction belongs to the graph");
        check(top.key("overflow").equals(w.session.focus().confirmedFocus()), "native overflow binding received focus");
        FocusController.Request beforePublication = top.positioned;
        check(beforePublication != null, "the requested move still uses ordinary positioning");
        w.regions.registerContent(main.graph(Layout.VERTICAL, "one"), main.adapter, main.key("one"), exits(main, null));
        check(top.key("overflow").equals(w.session.focus().confirmedFocus()) && top.positioned == beforePublication,
                "a new modelled route adopts still-focused top control without moving it");
        check(w.session.router().handle(InputRouter.Key.RIGHT, InputRouter.Phase.UP, 20),
                "scope publication does not leak the original key release");
        w.session.close();
    }

    private static void freshPressUsesLiveFocusAndRespectsNativeHandoff() {
        Window w = new Window();
        Region main = new Region(w, "home", "cards", "one", "two", "three");
        WindowRouteCoordinator.Handle handle = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        main.nativeFocus("one", handle);
        w.focus(main.controls.get(main.key("two")));
        w.session.prepareNavigationPress();
        check(w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10), "registered focus owns Down");
        check(main.key("three").equals(w.session.focus().confirmedFocus()), "moves from live native focus, not stale cursor");
        check(w.regions.setNativeInput(handle, true), "actual native child takes input");
        w.focus(main.controls.get(main.key("one")));
        w.session.prepareNavigationPress();
        check(!w.session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 20),
                "native handoff still receives new presses");
        check(w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 30),
                "handoff retains previously captured release");
        check(w.regions.setNativeInput(handle, false), "actual native child returns input");
        w.focus(null);
        w.session.prepareNavigationPress();
        check(!w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 40),
                "an unregistered native control never inherits the previous graph");
        w.session.suspend();
        w.focus(main.controls.get(main.key("two")));
        w.session.prepareNavigationPress();
        check(!w.session.hasActiveScope(), "a suspended window cannot adopt a new native binding");
        w.session.resume();
        w.session.prepareNavigationPress();
        check(main.key("two").equals(w.session.focus().confirmedFocus()), "live focus returns after window resume");
        w.session.close();
    }

    private static void focusAmbiguityInOneRegionPreventsAnotherFromAcquiring() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "library", "search");
        Region main = new Region(w, "library", "items", "one", "two");
        w.regions.registerTop(top.graph(Layout.HORIZONTAL, "library"), top.adapter, top.key("library"));
        w.regions.registerContent(main.graph(Layout.VERTICAL, "one"), main.adapter, main.key("one"), exits(main, null));
        w.focus(main.controls.get(main.key("one")));
        Control library = top.controls.get(top.key("library"));
        Control search = top.controls.get(top.key("search"));
        library.alsoFocused = search.alsoFocused = true;
        w.session.prepareNavigationPress();
        check(!w.session.hasActiveScope(), "two native foci in top cannot make main the only owner");
        check(!w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10),
                "ambiguous native focus leaves the entire press native");
        library.alsoFocused = search.alsoFocused = false;
        check(!w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 20),
                "the original release stays native");
        w.session.prepareNavigationPress();
        check(w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 30),
                "unique native focus owns the next press");
        check(main.key("two").equals(w.session.focus().confirmedFocus()), "known graph order resumes");
        w.session.close();
    }

    private static void staleHandlesAndNativeHandoff() {
        Window w = new Window();
        Region main = new Region(w, "search", "search", "one", "two");
        Region top = new Region(w, "top", "nav", "tab");
        WindowRouteCoordinator.Handle orig = w.regions.registerTop(top.graph(Layout.HORIZONTAL, "tab"),
                top.adapter, top.key("tab"));
        WindowRouteCoordinator.Handle h = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        main.nativeFocus("one", h);
        check(w.regions.setNativeInput(h, true) && !w.regions.ownsInput(h), "native handoff blocks window");
        Region replacement = new Region(w, "top", "new-nav", "new-tab");
        w.regions.registerTop(replacement.graph(Layout.HORIZONTAL, "new-tab"), replacement.adapter, replacement.key("new-tab"));
        check(!w.regions.setNativeInput(orig, false), "old owner cannot release handoff");
        w.regions.remove(orig);
        check(w.regions.setNativeInput(h, false) && w.regions.ownsInput(h), "exact handoff owner resumes");
        move(w, Direction.UP, false, replacement.key("new-tab"));
    }

    private static void suspendedWindowCannotRunPendingNativeAction() {
        Window w = new Window();
        Region edit = new Region(w, "library", "edit-pins", "one", "two");
        WindowRouteCoordinator.Handle content = w.regions.registerContent(edit.graph(Layout.VERTICAL, "one"),
                edit.adapter, edit.key("one"), exits(edit, null));
        edit.nativeFocus("two", content);
        check(w.regions.setNativeInput(content, true) && w.regions.ownsNativeInput(content),
                "the exact native edit owns the active window");
        int[] moves = {0};
        Runnable pending = () -> { if (w.regions.ownsNativeInput(content)) moves[0]++; };
        w.session.suspend();
        pending.run();
        check(moves[0] == 0, "stale native focus must not dispatch a move over the modal");
        check(w.regions.setNativeInput(content, false), "the suspended owner can cancel its own handoff");
        w.session.resume();
        pending.run();
        check(moves[0] == 0, "cancelled move cannot reacquire input after modal return");

        Region panel = new Region(w, "player", "queue", "current");
        WindowRouteCoordinator.Handle activePanel = w.regions.registerPanel(panel.graph(Layout.VERTICAL, "current"),
                panel.adapter, panel.key("current"), null);
        panel.nativeFocus("current", activePanel);
        check(w.regions.setNativeInput(activePanel, true) && w.regions.ownsNativeInput(activePanel),
                "the panel can own its exact native handoff");
        check(!w.regions.ownsNativeInput(content), "the underlying editor cannot act through the panel");
    }

    private static void explicitDetailEntryAndModalRestore() {
        Window w = new Window();
        Region parent = new Region(w, "library", "grid", "one", "two");
        WindowRouteCoordinator.Handle p = w.regions.registerContent(parent.graph(Layout.VERTICAL, "one"),
                parent.adapter, parent.key("one"), exits(parent, null));
        parent.nativeFocus("two", p);
        NavigationHistory.Frame origin = w.regions.capture();
        Region detail = new Region(w, "album", "header", "play", "shuffle");
        WindowRouteCoordinator.Handle d = w.regions.registerContent(detail.graph(Layout.HORIZONTAL, "play"),
                detail.adapter, detail.key("play"), WindowRouteCoordinator.Exits.none());
        check(w.regions.requestEntry(d), "visible detail explicitly requests entry");
        check(detail.key("play").equals(w.session.focus().confirmedFocus()), "detail entry");
        w.regions.restore(origin);
        check(detail.key("play").equals(w.session.focus().confirmedFocus()), "wrong-route restore ignored");
        NavigationHistory.Frame dialogOrigin = w.regions.capture();
        move(w, Direction.RIGHT, false, detail.key("shuffle"));
        w.session.suspend();
        w.regions.restore(dialogOrigin);
        check(!w.regions.ownsInput(d), "restoration defers while window is suspended");
        w.session.resume();
        check(detail.key("play").equals(w.session.focus().confirmedFocus()), "same-route restore");
        w.regions.remove(d);
        check(parent.key("two").equals(w.session.focus().confirmedFocus()), "explicit detail disposal restores exact origin");
        check(w.regions.ownsInput(p), "previous route returns after detail disposal");
    }

    private static void unavailableBottomCannotCaptureInput() {
        Window w = new Window();
        Region bottom = new Region(w, "player", "mini", "play");
        bottom.controls.get(bottom.key("play")).available = false;
        WindowRouteCoordinator.Handle low = w.regions.registerBottom(bottom.graph(Layout.HORIZONTAL, null),
                bottom.adapter, null);
        check(w.regions.setNativeInput(low, true), "native full sheet can suspend before first scope");
        Region main = new Region(w, "library", "grid", "one", "two");
        WindowRouteCoordinator.Handle h = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        main.nativeFocus("one", h);
        check(!w.session.hasActiveScope(), "expanded panel blocks later main acquisition");
        check(w.regions.setNativeInput(low, false), "matching panel releases");
        check(w.regions.ownsInput(h), "main resumes on actual focus");
        check(!w.session.focus().move(Direction.DOWN, true), "hidden player has no held edge");
    }

    private static void exclusivePanelRestoresUnderlyingWindow() {
        Window w = new Window();
        Region main = new Region(w, "library", "grid", "one", "two");
        Region bottom = new Region(w, "mini", "mini-controls", "play");
        WindowRouteCoordinator.Handle m = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        WindowRouteCoordinator.Handle b = w.regions.registerBottom(bottom.graph(Layout.HORIZONTAL, "play"),
                bottom.adapter, bottom.key("play"));
        main.nativeFocus("two", m);
        w.regions.setNativeInput(b, true);
        Region player = new Region(w, "full", "player-controls", "play", "next");
        WindowRouteCoordinator.Handle p = w.regions.registerPanel(player.graph(Layout.HORIZONTAL, "play"),
                player.adapter, player.key("play"), null);
        check(w.regions.requestEntry(p), "explicit panel entry");
        check(w.regions.ownsInput(p) && !w.regions.ownsInput(m), "only expanded panel owns input");
        move(w, Direction.RIGHT, false, player.key("next"));
        w.regions.remove(p);
        check(!w.regions.ownsInput(m), "native sheet transition still owns input");
        check(w.regions.setNativeInput(b, false), "collapsed sheet hands back input");
        check(main.key("two").equals(w.session.focus().confirmedFocus()), "exact pre-panel focus restored");
        w.regions.setNativeInput(b, true);
        p = w.regions.registerPanel(player.graph(Layout.HORIZONTAL, "play"),
                player.adapter, player.key("play"), null);
        w.regions.requestEntry(p);
        check(w.regions.setNativeInput(b, false), "collapse may precede panel detach");
        w.regions.remove(p);
        check(w.regions.ownsInput(m), "out-of-order native collapse does not leave stuck handoff");
    }

    private static void nativeCoverSiblingSupersedesOnlyMatchingPendingFocus() {
        Window w = new Window();
        Region earlier = new Region(w, "earlier", "editor", "title");
        WindowRouteCoordinator.Handle old = w.regions.registerContent(earlier.graph(Layout.VERTICAL, "title"),
                earlier.adapter, earlier.key("title"), WindowRouteCoordinator.Exits.none());
        Region top = new Region(w, "toolbar", "tabs", "tab");
        w.regions.registerTop(top.graph(Layout.HORIZONTAL, "tab"), top.adapter, top.key("tab"));
        Region cover = new Region(w, "cover", "metadata", "description", "next");
        WindowRouteCoordinator.Exits edges = new WindowRouteCoordinator.Exits(Collections.singleton(cover.key("description")),
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet());
        WindowRouteCoordinator.Handle current = w.regions.registerContent(cover.graph(Layout.VERTICAL, "description"),
                cover.adapter, cover.key("description"), edges);
        cover.nativeFocus("description", current);
        cover.controls.get(cover.key("next")).pending = true;
        check(w.session.focus().move(Direction.DOWN, false), "stock field move pending");
        FocusController.Request pending = cover.controls.get(cover.key("next")).lastRequest;
        w.regions.nativeSiblingFocused(current);
        check(!pending.isCancelled(), "still focused registered control keeps its pending operation");
        Control second = cover.controls.get(cover.key("next"));
        second.alsoFocused = true;
        w.regions.nativeSiblingFocused(current);
        check(!pending.isCancelled(), "two reported native foci in the same adapter still protect the pending move");
        second.alsoFocused = false;
        Control tab = top.controls.get(top.key("tab"));
        tab.alsoFocused = true;
        w.regions.nativeSiblingFocused(current);
        check(!pending.isCancelled(), "overlapping native focus in two different regions protects the pending move");
        tab.alsoFocused = false;
        w.focus(null);
        w.regions.reconcile();
        w.regions.nativeSiblingFocused(old);
        check(!pending.isCancelled(), "old content and ordinary reconciliation cannot cancel a new pending move");
        w.regions.nativeSiblingFocused(current);
        check(pending.isCancelled() && !w.session.hasActiveScope(), "confirmed native sibling now owns input");
        check(!w.session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 10), "stock OK reaches sibling");

        cover.nativeFocus("description", current);
        tab.pending = true;
        check(w.session.focus().move(Direction.UP, false), "top tab focus requested by a real route edge");
        FocusController.Request topRequest = tab.lastRequest;
        w.focus(null);
        w.regions.nativeSiblingFocused(current);
        check(!topRequest.isCancelled() && w.session.focus().hasPendingFocus(),
                "cover cannot cancel the toolbar's pending destination");
        w.focus(tab);
        top.adapter.completeFocus(top.bindings.get(top.key("tab")), topRequest, true);
        cover.nativeFocus("description", current);
        check(w.regions.setNativeInput(current, true), "field opens native editing handoff");
        w.focus(null);
        w.regions.nativeSiblingFocused(current);
        check(w.regions.ownsNativeInput(current), "native sibling cannot revoke an IME handoff");
    }

    private static void modalAfterNativeFocusClearRestoresOrigin() {
        Window w = new Window();
        Region main = new Region(w, "library", "grid", "one", "two");
        WindowRouteCoordinator.Handle m = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        main.nativeFocus("two", m);
        NavigationHistory.Frame origin = w.regions.capture();
        w.focus(null);
        w.regions.reconcile();
        check(!w.session.hasActiveScope(), "original dialog opener cleared native focus first");
        w.session.suspend();
        w.regions.restore(origin);
        w.session.resume();
        check(main.key("two").equals(w.session.focus().confirmedFocus()), "same valid frame returned after native clear");
    }

    private static void panelNativeHandoffReplacementAndReturn() {
        for (boolean replace : new boolean[]{false, true}) {
            Window w = new Window();
            Region main = new Region(w, "library", "grid", "one", "two");
            Region bottom = new Region(w, "mini", "mini-controls", "play");
            WindowRouteCoordinator.Handle m = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                    main.adapter, main.key("one"), exits(main, null));
            WindowRouteCoordinator.Handle b = w.regions.registerBottom(bottom.graph(Layout.HORIZONTAL, "play"),
                    bottom.adapter, bottom.key("play"));
            main.nativeFocus("two", m);
            w.regions.setNativeInput(b, true);
            Region player = new Region(w, "full", "player-controls", "play", "next");
            WindowRouteCoordinator.Handle p = w.regions.registerPanel(player.graph(Layout.HORIZONTAL, "play"),
                    player.adapter, player.key("play"), null);
            w.regions.requestEntry(p);
            w.regions.remove(p);
            // Song hidden by Queue, then shown again before the sheet actually collapses.
            p = w.regions.registerPanel(player.graph(Layout.HORIZONTAL, "play"),
                    player.adapter, player.key("play"), null);
            w.regions.requestEntry(p);
            w.regions.remove(p);
            if (replace) {
                Region replacement = new Region(w, "mini", "new-mini", "play");
                w.regions.registerBottom(replacement.graph(Layout.HORIZONTAL, "play"),
                        replacement.adapter, replacement.key("play"));
            } else w.regions.remove(b);
            check(main.key("two").equals(w.session.focus().confirmedFocus()),
                    "panel origin survives native pane round trip and bottom lifecycle change");
        }
    }

    private static void panelAcquisitionNeverResumesOldGraph() {
        Window w = new Window();
        Region main = new Region(w, "library", "grid", "one", "two");
        Region bottom = new Region(w, "mini", "mini-controls", "play");
        WindowRouteCoordinator.Handle m = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        WindowRouteCoordinator.Handle b = w.regions.registerBottom(bottom.graph(Layout.HORIZONTAL, "play"),
                bottom.adapter, bottom.key("play"));
        main.nativeFocus("two", m);
        w.regions.setNativeInput(b, true);
        w.regions.updateBottom(b, bottom.graph(Layout.HORIZONTAL, "play"), bottom.key("play"));
        w.focus(null);
        int requests = main.controls.get(main.key("two")).requests + main.controls.get(main.key("one")).requests;
        Region full = new Region(w, "full", "full-controls", "play");
        WindowRouteCoordinator.Handle p = w.regions.registerPanel(full.graph(Layout.HORIZONTAL, "play"),
                full.adapter, full.key("play"), null);
        w.regions.requestEntry(p);
        check(requests == main.controls.get(main.key("two")).requests + main.controls.get(main.key("one")).requests,
                "panel acquisition cannot issue a deferred request to hidden Main");
    }

    private static void duplicateRegionCannotCorruptLiveOwner() {
        Window w = new Window();
        Region main = new Region(w, "library", "grid", "one", "two");
        Region realTop = new Region(w, "top", "tabs", "library");
        Region invalidTop = new Region(w, "invalid", "grid", "one");
        WindowRouteCoordinator.Handle m = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        WindowRouteCoordinator.Handle t = w.regions.registerTop(realTop.graph(Layout.HORIZONTAL, "library"),
                realTop.adapter, realTop.key("library"));
        main.nativeFocus("one", m);
        boolean rejected = false;
        try { w.regions.registerTop(invalidTop.graph(Layout.HORIZONTAL, "one"), invalidTop.adapter,
                invalidTop.key("one")); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected && w.regions.isRegistered(t), "failed registration may not replace the live toolbar");
        move(w, Direction.UP, false, realTop.key("library"));
    }

    private static void libraryOwnsTheSynchronousGainFromTop() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "library");
        WindowRouteCoordinator.Handle toolbar = w.regions.registerTop(top.graph(Layout.HORIZONTAL, "library"),
                top.adapter, top.key("library"));
        top.nativeFocus("library", toolbar);
        Region body = new Region(w, LibraryLayout.ROUTE, LibraryLayout.Section.CATEGORIES.group, "actual-category");
        LibraryLayout.Item category = new LibraryLayout.Item(LibraryLayout.Section.CATEGORIES, "actual-category", 1);
        LibraryLayout model = new LibraryLayout(Collections.emptyList(), 0, Collections.singletonList(category),
                Collections.emptyList(), 0, false);
        WindowRouteCoordinator.Handle content = w.regions.registerContent(model.graph, body.adapter, category.key,
                model.exits(key -> false));
        Control target = body.controls.get(category.key);
        target.duringRequest = () -> {
            check(w.focused == top.controls.get(top.key("library")), "native gain is still in progress");
            check(w.regions.ownsInput(content) && !w.regions.ownsInput(toolbar), "Library owns the modeled key");
            check(w.regions.ownsFocusRequest(content, target.lastRequest)
                    && !w.regions.ownsFocusRequest(toolbar, target.lastRequest), "only Library owns this exact request");
            check(!target.lastRequest.alignToStart, "Top entry preserves the current category viewport");
        };
        check(w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10), "Top owns Down sequence");
        check(w.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 80), "release remains consumed");
        check(target.requests == 1 && target == w.focused, "one real category gain from the top");
        NavigationHistory.Frame origin = w.regions.captureFocusedOrigin();
        FocusController.Request completed = target.lastRequest;
        check(!w.regions.ownsFocusRequest(content, completed), "completed requests cannot claim another gain");
        top.nativeFocus("library", toolbar);
        target.duringRequest = () -> {
            check(target.lastRequest.restoreFrame != null && !w.regions.ownsInput(content),
                    "the replacement scope is not yet returned during synchronous opener restoration");
            check(w.regions.ownsFocusRequest(content, target.lastRequest)
                    && !w.regions.ownsFocusRequest(content, completed), "restore owns only its new request");
        };
        check(w.regions.requestEntry(content, origin), "restore the actual captured category opener");
        check(target.requests == 2 && w.focused == target, "explicit restore completes once");
        w.session.suspend();
        check(!w.regions.ownsInput(content) && !w.regions.ownsFocusRequest(content, target.lastRequest),
                "suspended Library cannot claim a focus scroll");
    }

    private static void libraryRecentUsesOriginalCombinedClick() {
        Window w = new Window();
        Region main = new Region(w, LibraryLayout.ROUTE, LibraryLayout.Section.RECENT.group, "album");
        LibraryLayout.Item album = new LibraryLayout.Item(LibraryLayout.Section.RECENT, "album", 4);
        LibraryLayout model = new LibraryLayout(Collections.emptyList(), 3, Collections.emptyList(),
                Collections.singletonList(album), 3, false);
        int[] captures = {0};
        WindowRouteCoordinator.Handle handle = w.regions.registerContent(model.graph, main.adapter, album.key,
                model.exits(key -> { captures[0]++; return key.equals(album.key); }));
        main.nativeFocus("album", handle);
        InputRouter keys = w.session.router();
        check(!keys.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 0), "album short down belongs to card");
        check(!keys.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 42), "album short up belongs to card");
        check(!keys.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 100), "album long down belongs to card");
        check(!keys.handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 800), "native handles long press");
        check(!keys.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 850), "native handles long release");
        check(captures[0] == 2 && main.controls.get(album.key).clicks == 0,
                "capture each sequence once and never invoke the context callback from the TV bridge");
    }

    private static void nativeCombinedClickOnlyAtConfirmedKey() {
        Window w = new Window();
        Region main = new Region(w, "artist", "songs", "simple", "long-click");
        final int[] captured = {0};
        final boolean[] bindingCurrent = {true};
        WindowRouteCoordinator.Exits boundaries = new WindowRouteCoordinator.Exits(
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet(),
                Collections.emptySet(), null, Collections.singleton(main.key("long-click")),
                Collections.emptyMap(), key -> {
                    check(main.key("long-click").equals(key), "capture exact delegated key");
                    captured[0]++;
                    return bindingCurrent[0];
                });
        WindowRouteCoordinator.Handle h = w.regions.registerContent(
                main.graph(Layout.VERTICAL, "simple"), main.adapter, main.key("simple"), boundaries);
        main.nativeFocus("simple", h);
        InputRouter input = w.session.router();
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 0), "normal click remains owned");
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 50), "normal release remains owned");
        check(main.controls.get(main.key("simple")).clicks == 1, "normal action once");
        main.nativeFocus("long-click", h);
        check(!input.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 100), "native combined click initial down");
        check(!input.handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 800), "native combined click repeat");
        check(!input.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 850), "native combined click release");
        check(main.controls.get(main.key("long-click")).clicks == 0, "no duplicate bridge click");
        check(captured[0] == 1, "capture only initial confirmed native OK");
        bindingCurrent[0] = false;
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 860), "stale native binding consumes OK");
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 870), "stale native binding suppresses release");
        check(captured[0] == 2, "reject old holder before delegation");
        w.focus(null);
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 900), "stale focus never delegates OK");
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 950), "stale sequence release suppressed");
        check(main.controls.get(main.key("long-click")).clicks == 0, "stale focus never invokes old target");
        main.nativeFocus("simple", h);
        main.controls.get(main.key("long-click")).pending = true;
        check(w.session.focus().move(Direction.DOWN, false) && w.session.focus().hasPendingFocus(),
                "native realization still pending");
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 1000),
                "pending destination cannot activate previous native target");
        check(input.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 1050), "pending release suppressed");
        check(main.controls.get(main.key("simple")).clicks == 1, "old target never activated");
        check(captured[0] == 2, "pending or unconfirmed focus never captures");
    }

    private static void nativeBoundaryOnlyWithoutRegisteredMoveOrHold() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "new");
        Region main = new Region(w, "new", "shelf", "one", "two");
        w.regions.registerTop(top.graph(Layout.HORIZONTAL, "new"), top.adapter, top.key("new"));
        Map<Key, java.util.List<Direction>> nativeDirections = new LinkedHashMap<>();
        nativeDirections.put(main.key("one"), Arrays.asList(Direction.UP, Direction.DOWN));
        nativeDirections.put(main.key("two"), Arrays.asList(Direction.UP, Direction.DOWN));
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                Collections.singleton(main.key("one")), Collections.singleton(main.group), Collections.emptySet(),
                Collections.emptySet(), null, Collections.emptySet(), nativeDirections);
        WindowRouteCoordinator.Handle handle = w.regions.registerContent(
                main.graph(Layout.VERTICAL, "one"), main.adapter, main.key("one"), exits);
        main.nativeFocus("one", handle);
        InputRouter input = w.session.router();
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 0), "modeled neighbor remains owned");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 50), "modeled neighbor release");
        check(w.session.focus().confirmedFocus().equals(main.key("two")), "navigates to modeled neighbor");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 100), "explicit unsupported boundary delegates");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 150), "native boundary keeps complete sequence");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 200), "held up remains reserved");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.REPEAT, 1100), "held up stays inside owner");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 1150), "held up release is consumed");
        check(w.session.focus().confirmedFocus().equals(top.key("new")), "long Up reaches active tab");
        main.nativeFocus("one", handle);
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 1200), "known top edge remains owned");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 1250), "known top edge handles short release");
        check(w.session.focus().confirmedFocus().equals(top.key("new")), "short Up reaches known active tab");
    }

    private static void absentRegionBoundaryRequiresConfirmedNativeTarget() {
        Window w = new Window();
        Region main = new Region(w, "library", "list", "one", "two");
        WindowRouteCoordinator.Handle handle = w.regions.registerContent(main.graph(Layout.VERTICAL, "two"),
                main.adapter, main.key("two"), exits(main, null));
        main.nativeFocus("two", handle);
        InputRouter input = w.session.router();
        main.controls.get(main.key("one")).pending = true;
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 0), "registered neighbor owned");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 50), "registered neighbor release owned");
        check(main.key("one").equals(w.session.focus().logicalFocus()) && w.session.focus().hasPendingFocus(),
                "first row requested but not yet confirmed");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 100),
                "unbound top must not receive direction from old native focus");
        check(input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 150), "pending sequence consumed");
        Control realized = main.controls.get(main.key("one"));
        realized.pending = false;
        w.focus(realized);
        main.adapter.completeFocus(main.bindings.get(main.key("one")), realized.lastRequest, true);
        w.regions.focused(handle, main.key("one"));
        check(!input.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 200), "confirmed boundary delegates");
        check(!input.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 250), "native owns release");
    }

    private static void partialContentRequiresExactRememberedTopEntry() {
        Window w = new Window();
        Region top = new Region(w, "top", "tabs", "new");
        Region main = new Region(w, "new", "shelf", "first", "remembered");
        WindowRouteCoordinator.Handle toolbar = w.regions.registerTop(
                top.graph(Layout.HORIZONTAL, "new"), top.adapter, top.key("new"));
        top.nativeFocus("new", toolbar);

        WindowRouteCoordinator.Exits partial = new WindowRouteCoordinator.Exits(
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), Collections.emptySet(),
                null, Collections.emptySet(), Collections.emptyMap(), false);
        WindowRouteCoordinator.Handle content = w.regions.registerContent(
                main.graph(Layout.HORIZONTAL, "first"), main.adapter, main.key("first"), partial);
        InputRouter input = w.session.router();
        check(!w.session.focus().move(Direction.DOWN, false), "unresolved first section has no implicit graph fallback");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 0), "unresolved entry delegates from Top");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 50), "native release remains delegated");

        main.nativeFocus("remembered", content);
        main.offset = 21;
        top.nativeFocus("new", toolbar);
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 100), "exact remembered content owns Down");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 150), "modeled release stays owned");
        check(main.key("remembered").equals(w.session.focus().confirmedFocus()), "restored the exact shelf item");
        check(main.restored != null && main.restored.scrollOffsets.get(main.group) == 21,
                "preserved the actual content origin offsets");

        top.nativeFocus("new", toolbar);
        main.controls.get(main.key("remembered")).available = false;
        w.regions.updateContent(content, main.graph(Layout.HORIZONTAL, "first"), main.key("first"), partial);
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 200),
                "a stale memory cannot substitute the adjacent item");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 250), "native release remains delegated");
        check(top.key("new").equals(w.session.focus().confirmedFocus()), "delegation leaves modeled focus alone");

        Region different = new Region(w, "radio", "shelf", "first", "remembered");
        WindowRouteCoordinator.Handle other = w.regions.registerContent(different.graph(Layout.HORIZONTAL, "first"),
                different.adapter, different.key("first"), partial);
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 300), "another route cannot borrow history");
        check(!input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 350), "native release remains delegated");
        w.regions.updateContent(other, different.graph(Layout.HORIZONTAL, "first"), different.key("first"),
                WindowRouteCoordinator.Exits.none());
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 400), "known default entry remains modeled");
        check(input.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 450), "modeled release stays owned");
        check(different.key("first").equals(w.session.focus().confirmedFocus()), "default-entry route is unchanged");
    }

    private static void independentNativeFocusCapturesContentOrigin() {
        Window w = new Window();
        Region main = new Region(w, "library", "grid", "one", "two");
        Region top = new Region(w, "top", "nav", "tab");
        WindowRouteCoordinator.Handle h = w.regions.registerContent(main.graph(Layout.VERTICAL, "one"),
                main.adapter, main.key("one"), exits(main, null));
        WindowRouteCoordinator.Handle t = w.regions.registerTop(top.graph(Layout.HORIZONTAL, "tab"),
                top.adapter, top.key("tab"));
        main.nativeFocus("two", h);
        main.offset = 10;
        top.nativeFocus("tab", t);
        move(w, Direction.DOWN, false, main.key("two"));
        check(main.restored != null && main.restored.scrollOffsets.get(main.group) == 10,
                "independent native crossing captures actual origin");
    }

    private static void move(Window w, Direction direction, boolean held, Key expected) {
        check(w.session.focus().move(direction, held), "target edge " + direction);
        check(expected.equals(w.session.focus().confirmedFocus()), "expected " + expected);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
