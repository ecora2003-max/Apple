package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.ComposeTabRow;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.position.PagerShelfPosition;

public final class EditorialShelfOrderTest {
    public static void main(String[] args) {
        Key first = new Key("featured", "a");
        Key next = new Key("featured", "b");
        Key heading = new Key("new-music-heading", "title");
        Key following = new Key("new-music", "c");
        Key last = new Key("new-music", "d");
        Key afterUnknown = new Key("new-videos", "d");
        NavigableMap<Integer, Section> shelves = new TreeMap<>();
        shelves.put(2, new Section(null, Arrays.asList(first, next)));
        shelves.put(3, new Section(heading, Arrays.asList(following, last)));
        shelves.put(5, new Section(null, Collections.singletonList(afterUnknown)));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        assert graph.move(first, Direction.RIGHT, false, ignored -> null).node.key.equals(next);
        assert graph.move(next, Direction.DOWN, false, ignored -> null).node.key.equals(following);
        assert graph.move(next, Direction.DOWN, false, group -> last).node.key.equals(last);
        assert graph.move(last, Direction.UP, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.DOWN, false, group -> last).node.key.equals(last);
        assert graph.move(heading, Direction.DOWN, false, ignored -> following).node.key.equals(following);
        assert graph.move(following, Direction.UP, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.UP, false, ignored -> next).node.key.equals(next);
        assert graph.move(following, Direction.DOWN, false, ignored -> null) == null;
        assert graph.move(afterUnknown, Direction.UP, false, ignored -> null) == null;

        assert EditorialShelfOrder.startsAtTop(2, 2, true);
        assert !EditorialShelfOrder.startsAtTop(2, 2, false) : "An unbound prelude keeps the native boundary";
        assert !EditorialShelfOrder.startsAtTop(3, 2, true) : "A later observed shelf cannot replace slot two";
        passiveRegistrationKeepsTopUntilDown(new Section(heading, Arrays.asList(following, last)));
        passiveRegistrationKeepsTopUntilDown(new Section(null, Arrays.asList(first, next)));
        restoresNativePagerPageAfterCardAndHeadingReturn();
        measuredShelfOwnsVerticalAnchor();
        restoresOnlyTheSameNativeFocusAnchorPair();
        for (int count : new int[]{3, 4, 17}) reachesEveryCardAtClampedEnd(count);
        System.out.println("Native editorial shelf order passed (shelf-first, linked heading, remembered card, unsupported slots, passive top entry).");
    }

    private static void measuredShelfOwnsVerticalAnchor() {
        Span viewport = new Span(100, 600), shelf = new Span(350, 510), title = new Span(290, 329);
        Span card = new Span(360, 487);
        assert PagerShelfPosition.scrollDelta(viewport, shelf, card, true, false, 20) == -70;
        assert PagerShelfPosition.scrollDelta(viewport, shelf, title, false, true, 20) == 0;
        assert PagerShelfPosition.scrollDelta(viewport, shelf, card, true, true, 20) == 0;
        Span clipped = new Span(83, 123);
        assert PagerShelfPosition.scrollDelta(viewport, shelf, clipped, false, true, 20) == -17;
        assert PagerShelfPosition.scrollDelta(viewport, null, card, true, false, 20) == 0;
        assert PagerShelfPosition.scrollDelta(viewport, new Span(0, 740), card, true, false, 20) == 0;
    }

    private static void reachesEveryCardAtClampedEnd(int count) {
        List<Key> cards = new ArrayList<>();
        for (int i = 0; i < count; i++) cards.add(new Key("shelf", "id-" + i));
        NavigableMap<Integer, Section> shelves = new TreeMap<>();
        shelves.put(0, new Section(null, cards));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        Key key = cards.get(0);
        for (int index = 1; index < count; index++) {
            key = graph.move(key, Direction.RIGHT, false, ignored -> null).node.key;
            assert key.equals(cards.get(index));
        }
        assert graph.move(key, Direction.RIGHT, false, ignored -> null) == null;
        assert graph.move(key, Direction.LEFT, false, ignored -> null).node.key.equals(cards.get(count - 2));
    }

    private static void restoresNativePagerPageAfterCardAndHeadingReturn() {
        Key a = new Key("albums", "a"), b = new Key("albums", "b");
        Key heading = new Key("albums:heading", "title");
        Section original = new Section(heading, Arrays.asList(a, b));
        Section reordered = new Section(heading, Arrays.asList(b, a));
        NavigableMap<Integer, Section> sections = new TreeMap<>();
        sections.put(2, original);
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", sections);

        Map<String, Integer> offsets = new HashMap<>();
        EditorialPagerPosition.capture(original, 1, -0.375f, offsets);
        Frame cardFrame = new Frame(graph, "new", b, offsets);
        EditorialPagerPosition card = EditorialPagerPosition.restore(reordered, cardFrame, b);
        assert card != null && card.index == 0 && card.fraction == -0.375f;
        assert EditorialPagerPosition.restore(reordered, cardFrame, a) == null;
        Frame titleFrame = new Frame(graph, "new", heading, offsets);
        EditorialPagerPosition title = EditorialPagerPosition.restore(reordered, titleFrame, heading);
        assert title != null && title.index == 0 && title.fraction == -0.375f;
        Section removed = new Section(heading, Collections.singletonList(a));
        assert EditorialPagerPosition.restore(removed, titleFrame, heading) == null;
        assert EditorialPagerPosition.restore(removed, cardFrame, b) == null;
        Frame differentVisibleCard = new Frame(graph, "new", a, offsets);
        assert EditorialPagerPosition.restore(original, differentVisibleCard, a) == null;
        assert EditorialPagerPosition.restore(original, null, b) == null;
        assert EditorialPagerPosition.restore(original,
                new Frame(graph, "new", b, Collections.singletonMap("albums", 1)), b) == null;

        offsets.clear();
        EditorialPagerPosition.capture(original, -1, 0f, offsets);
        EditorialPagerPosition.capture(original, 2, 0f, offsets);
        EditorialPagerPosition.capture(original, 1, Float.NaN, offsets);
        EditorialPagerPosition.capture(original, 1, 0.61f, offsets);
        assert offsets.isEmpty();
    }

    private static void restoresOnlyTheSameNativeFocusAnchorPair() {
        Key primary = new Key("videos", "p"), focused = new Key("videos", "f"), other = new Key("videos", "x");
        Section section = new Section(null, Arrays.asList(primary, other, focused));
        NavigableMap<Integer, Section> sections = new TreeMap<>();
        sections.put(0, section);
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", sections);
        Map<String, Integer> offsets = new HashMap<>();
        EditorialPagerPosition.capture(section, 0, 0.375f, offsets);
        assert EditorialPagerPosition.restore(section, new Frame(graph, "new", focused, offsets), focused, "viewport") == null;
        EditorialPagerPosition.capturePair(section, 0, focused, "viewport", offsets);
        Frame frame = new Frame(graph, "new", focused, offsets);
        EditorialPagerPosition saved = EditorialPagerPosition.restore(section, frame, focused, "viewport");
        assert saved != null && saved.index == 0 && saved.fraction == 0.375f;
        assert EditorialPagerPosition.restore(section, frame, focused, "different-size") == null;
        assert EditorialPagerPosition.restore(section, frame, other, "viewport") == null;
        assert EditorialPagerPosition.restore(new Section(null, Arrays.asList(primary, focused, other)), frame,
                focused, "viewport") == null;
        assert EditorialPagerPosition.restore(new Section(null, Arrays.asList(other, focused)), frame,
                focused, "viewport") == null;
        assert EditorialPagerPosition.restore(section, new Frame(graph, "new", other, offsets), other, "viewport") == null;
    }

    private static void passiveRegistrationKeepsTopUntilDown(Section section) {
        BoundNavigationSession session = new BoundNavigationSession();
        WindowRouteCoordinator regions = session.regions();
        Key tab = ComposeTabRow.key("tab:new");
        Key[] nativeFocus = {tab};
        Key entry = section.entry();
        assert entry.equals(section.cards.get(0));
        assert !entry.equals(section.heading);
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
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        WindowRouteCoordinator.Handle handle = regions.registerContent(graph, content, entry,
                WindowRouteCoordinator.Exits.none());
        assert tab.equals(nativeFocus[0]) && tab.equals(session.focus().confirmedFocus());
        assert target.requests == 0 && target.positions == 0;
        assert session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 50);
        assert session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 70);
        assert entry.equals(nativeFocus[0]) && entry.equals(session.focus().confirmedFocus());
        assert target.requests == 1 && target.positions == 1;
        assert EditorialPagerPosition.alignCard(target.last, false);
        assert !EditorialPagerPosition.preserveOuterPosition(target.last, false);

        assert regions.updateContent(handle, graph, entry, WindowRouteCoordinator.Exits.none());
        assert target.requests == 1 && target.positions == 2 && target.last.retainedNativeFocus;
        assert !EditorialPagerPosition.alignCard(target.last, false);
        assert PagerShelfPosition.scrollDelta(new Span(100, 600), new Span(350, 510), new Span(360, 487),
                true, EditorialPagerPosition.preserveOuterPosition(target.last, false), 20) == 0;

        Frame saved = regions.captureFocusedOrigin();
        assert saved != null;
        regions.restore(saved);
        assert target.last.restoreFrame == saved && !target.last.retainedNativeFocus;
        assert !EditorialPagerPosition.alignCard(target.last, false);
        assert EditorialPagerPosition.preserveOuterPosition(target.last, false);
        assert regions.requestEntry(handle);
        assert !target.last.retainedNativeFocus && EditorialPagerPosition.alignCard(target.last, false);
        nativeFocus[0] = null;
        assert regions.updateContent(handle, graph, entry, WindowRouteCoordinator.Exits.none());
        assert !target.last.retainedNativeFocus && target.requests == 2;
        assert EditorialPagerPosition.alignCard(target.last, false);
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
        FocusController.Request last;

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
            last = request;
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
        }
        @Override public int offset() { return 0; }
    }
}
