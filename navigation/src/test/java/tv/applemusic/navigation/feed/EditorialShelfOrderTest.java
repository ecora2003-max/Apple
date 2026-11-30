package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.ComposeTabRow;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;

public final class EditorialShelfOrderTest {
    public static void main(String[] args) {
        Key first = new Key("featured", "a");
        Key next = new Key("featured", "b");
        Key heading = new Key("new-music-heading", "title");
        Key following = new Key("new-music", "c");
        Key afterUnknown = new Key("new-videos", "d");
        NavigableMap<Integer, Section> shelves = new TreeMap<>();
        shelves.put(2, new Section(null, Arrays.asList(first, next)));
        shelves.put(3, new Section(heading, Collections.singletonList(following)));
        shelves.put(5, new Section(null, Collections.singletonList(afterUnknown)));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        assert graph.move(first, Direction.RIGHT, false, ignored -> null).node.key.equals(next);
        assert graph.move(next, Direction.DOWN, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.DOWN, false, ignored -> following).node.key.equals(following);
        assert graph.move(following, Direction.UP, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.UP, false, ignored -> next).node.key.equals(next);
        assert graph.move(following, Direction.DOWN, false, ignored -> null) == null;
        assert graph.move(afterUnknown, Direction.UP, false, ignored -> null) == null;

        assert EditorialShelfOrder.startsAtTop(2, 2, true);
        assert !EditorialShelfOrder.startsAtTop(2, 2, false) : "An unbound prelude keeps the native boundary";
        assert !EditorialShelfOrder.startsAtTop(3, 2, true) : "A later observed shelf cannot replace slot two";
        passiveRegistrationKeepsTopUntilDown(new Section(heading, Collections.singletonList(following)));
        passiveRegistrationKeepsTopUntilDown(new Section(null, Arrays.asList(first, next)));
        System.out.println("Native editorial shelf order passed (heading, cards, remembered entry, unsupported slots, top entry).");
    }

    private static void passiveRegistrationKeepsTopUntilDown(Section section) {
        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Key tab = ComposeTabRow.key("tab:new");
        Key[] nativeFocus = {tab};
        Key entry = section.entry();
        RegisteredComponentAdapter top = new RegisteredComponentAdapter(session.focus(), new PositionController());
        bind(top, new RealizedControl(tab, nativeFocus));
        regions.registerTop(new ComposeTabRow(Collections.singletonList(tab.item),
                Collections.singleton(tab.item), tab.item).graph(), top, tab);
        assert tab.equals(session.focus().confirmedFocus());
        assert !session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 0);
        assert !session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 20);

        RegisteredComponentAdapter content = new RegisteredComponentAdapter(session.focus(), new PositionController());
        RealizedControl target = new RealizedControl(entry, nativeFocus);
        bind(content, target);
        NavigableMap<Integer, Section> shelves = new TreeMap<>();
        shelves.put(2, section);
        regions.registerContent(EditorialShelfOrder.graph("new", "feed", shelves), content, entry,
                WindowRouteCoordinator.Exits.none());
        assert tab.equals(nativeFocus[0]) && tab.equals(session.focus().confirmedFocus());
        assert target.requests == 0 && target.positions == 0;
        assert session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 50);
        assert session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 70);
        assert entry.equals(nativeFocus[0]) && entry.equals(session.focus().confirmedFocus());
        assert target.requests == 1 && target.positions == 1;
    }

    private static void bind(RegisteredComponentAdapter adapter, RealizedControl control) {
        Key key = control.key;
        adapter.registerContainer(key.group, control);
        adapter.setModel(Collections.singletonMap(key, new RegisteredComponentAdapter.Slot(key.group, 0)));
        adapter.bind(key, control);
    }

    private static final class RealizedControl implements RegisteredComponentAdapter.Control,
            RegisteredComponentAdapter.Container {
        final Key key;
        final Key[] nativeFocus;
        int requests, positions;

        RealizedControl(Key key, Key[] nativeFocus) {
            this.key = key;
            this.nativeFocus = nativeFocus;
        }

        @Override public boolean usable() { return true; }
        @Override public boolean focused() { return key.equals(nativeFocus[0]); }
        @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
            requests++;
            nativeFocus[0] = key;
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public boolean invokeOriginalAction() { throw new AssertionError("Down cannot activate an item"); }

        @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
            throw new AssertionError("A realized entry needs no materialization");
        }
        @Override public void cancel(FocusController.Request request) {}
        @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            positions++;
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
        }
        @Override public int offset() { return 0; }
    }
}
