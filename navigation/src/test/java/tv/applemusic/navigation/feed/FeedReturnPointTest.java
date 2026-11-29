package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.position.PositionController;

public final class FeedReturnPointTest {
    public static void main(String[] args) {
        Object origin = new Object();
        Object detail = new Object();
        Object window = new Object();
        Object otherWindow = new Object();
        Key previous = new Key("editorial", "first");
        Key focused = new Key("editorial", "current");
        NavigationGraph graph = new NavigationGraph.Builder("new", "source")
                .group("editorial", NavigationGraph.Layout.HORIZONTAL, Arrays.asList(
                        new NavigationGraph.Node(previous, "MEDIA", true),
                        new NavigationGraph.Node(focused, "MEDIA", true)), previous)
                .entryItem(previous).build();
        Frame snapshot = new Frame(graph, "tab:NEW", focused, Collections.singletonMap("editorial", 54));
        FeedReturnPoint marker = new FeedReturnPoint(origin, window);
        marker.capture(origin, window, focused, snapshot);
        assert marker.ready(origin, window, ignored -> true) == null; // Native focus loss alone.
        marker.focusedWithinOrigin(null);
        marker.obscured(origin, window); // The real origin leaves before the destination registers.
        assert marker.ready(detail, window, ignored -> true) == null;
        assert marker.ready(origin, otherWindow, ignored -> true) == null;
        assert marker.ready(origin, window, previous::equals) == null;
        Frame restored = marker.ready(origin, window, focused::equals);
        assert restored != null && restored.focus.key.equals(focused) && restored.scrollOffsets.get("editorial") == 54;
        marker.restored(restored);
        assert marker.ready(origin, window, ignored -> true) == null;
        marker.capture(origin, window, focused, snapshot);
        marker.focusedWithinOrigin(previous);
        marker.obscured(origin, window);
        assert marker.ready(origin, window, ignored -> true) == null;
        returnAcrossRoute(graph, previous, focused, origin, detail, window);
        System.out.println("Native feed return point passed (prior click, departure, exact return and window identity).");
    }

    private static void returnAcrossRoute(NavigationGraph graph, Key first, Key current,
            Object fragment, Object detail, Object window) {
        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Focus focus = new Focus(session);
        WindowRouteCoordinator.Handle old = regions.registerContent(graph, focus.adapter(first, current),
                first, WindowRouteCoordinator.Exits.none());
        focus.active = current;
        regions.focused(old, current);
        FeedReturnPoint saved = new FeedReturnPoint(fragment, window);
        saved.capture(fragment, window, current, regions.capture());
        focus.active = null;
        regions.remove(old); // The destination has not yet registered.
        Key play = new Key("detail", "play");
        NavigationGraph destination = new NavigationGraph.Builder("record", "header")
                .group(play.group, NavigationGraph.Layout.VERTICAL,
                        Collections.singletonList(new NavigationGraph.Node(play, "PLAY", true)), play)
                .entryItem(play).build();
        WindowRouteCoordinator.Handle detailHandle = regions.registerContent(destination, focus.adapter(play),
                play, WindowRouteCoordinator.Exits.none());
        assert regions.requestEntry(detailHandle) && play.equals(focus.active);
        saved.obscured(fragment, window);
        assert saved.ready(detail, window, ignored -> true) == null;
        regions.remove(detailHandle);
        focus.active = first;
        WindowRouteCoordinator.Handle returned = regions.registerContent(graph, focus.adapter(first, current),
                first, WindowRouteCoordinator.Exits.none());
        Frame frame = saved.ready(fragment, window, key -> graph.available(key) != null);
        assert frame != null && regions.requestEntry(returned, frame);
        assert current.equals(focus.active) && current.equals(session.focus().confirmedFocus());
        session.close();
    }

    private static final class Focus {
        final BoundNavigationSession session;
        Key active;

        Focus(BoundNavigationSession session) { this.session = session; }

        RegisteredComponentAdapter adapter(Key... keys) {
            RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer("native", new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control,
                        FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return 54; }
            });
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            for (Key key : keys) slots.put(key, new RegisteredComponentAdapter.Slot("native", slots.size()));
            adapter.setModel(slots);
            for (Key key : keys) {
                adapter.bind(key, new RegisteredComponentAdapter.Control() {
                    @Override public boolean usable() { return true; }
                    @Override public boolean focused() { return key.equals(active); }
                    @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
                        active = key;
                        return FocusController.FocusResult.CONFIRMED;
                    }
                    @Override public boolean invokeOriginalAction() { return false; }
                });
            }
            return adapter;
        }
    }
}
