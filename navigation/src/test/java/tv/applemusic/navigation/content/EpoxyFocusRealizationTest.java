package tv.applemusic.navigation.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.content.EpoxyFocusRealization.Step;

public final class EpoxyFocusRealizationTest {
    private static final Key CARD = new Key("home/recommendation/row", "card-1");

    public static void main(String[] args) {
        realizesNestedTargetInDeclaredOrder();
        acceptsAlreadyAttachedExactControl();
        ignoresReboundAndUnlaidOutChildren();
        for (int count : new int[]{3, 4, 10}) traversesEveryCardThroughTheNaturalEnd(count);
        System.out.println("Epoxy focus realization and complete 3/4/10-card shelf traversals passed");
    }

    private static void realizesNestedTargetInDeclaredOrder() {
        EpoxyFocusRealization request = new EpoxyFocusRealization(CARD, 32, 5);
        assert request.observe(CARD, 32, 5, false, false, false, false) == Step.JUMP_ROW;
        assert request.observe(CARD, 32, 5, false, false, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, false, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, true, false, false) == Step.JUMP_CARD;
        assert request.observe(CARD, 32, 5, true, true, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, true, true, true) == Step.READY;
        assert request.observe(CARD, 32, 5, true, true, true, true) == Step.WAIT;
    }

    private static void acceptsAlreadyAttachedExactControl() {
        EpoxyFocusRealization request = new EpoxyFocusRealization(CARD, 32, -1);
        assert request.observe(CARD, 32, -1, true, false, false, true) == Step.READY;
    }

    private static void ignoresReboundAndUnlaidOutChildren() {
        EpoxyFocusRealization unlaid = new EpoxyFocusRealization(CARD, 32, 5);
        assert unlaid.observe(CARD, 32, 5, true, true, true, false) == Step.WAIT;
        assert unlaid.observe(CARD, 32, 5, true, true, false, true) == Step.JUMP_CARD;
        assert unlaid.observe(CARD, 32, 5, true, true, false, true) == Step.WAIT;
        assert unlaid.observe(CARD, 31, 5, true, true, true, true) == Step.INVALIDATED;
        assert unlaid.observe(CARD, 32, 5, true, true, true, true) == Step.WAIT;
        EpoxyFocusRealization other = new EpoxyFocusRealization(CARD, 32, 5);
        assert other.observe(new Key(CARD.group, "card-2"), 32, 5, true, true, true, true) == Step.INVALIDATED;
    }

    private static void traversesEveryCardThroughTheNaturalEnd(int count) {
        BoundNavigationSession session = new BoundNavigationSession();
        RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        final int width = 100, viewportWidth = 300;
        List<NavigationGraph.Node> cards = new ArrayList<>();
        Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Key key = new Key("cards", "media-" + i);
            cards.add(new NavigationGraph.Node(key, "media", true));
            slots.put(key, new RegisteredComponentAdapter.Slot("pager", i));
        }
        class NativeShelf implements RegisteredComponentAdapter.Container {
            int scroll, focused = -1, materializations;
            int rebound = count - 2;
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                assert index == rebound && request.target.key.equals(cards.get(index).key);
                rebound = -1;
                materializations++;
                ready.accept(true);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public int offset() { return scroll; }
            @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                assert control.focused() && request.target.key.equals(cards.get(focused).key);
                // The scrollbar estimate overreports its end. The last decorated holder supplies the physical limit.
                int maximum = PositionPlanner.shelfMaximum(scroll, count * width - scroll, viewportWidth);
                Span viewport = new Span(0, viewportWidth);
                Span card = new Span(focused * width - scroll, (focused + 1) * width - scroll);
                scroll = (int) PositionPlanner.shelfLeading(new PositionPlanner.AxisSnapshot(viewport, 0, maximum, scroll),
                        card, card, 0);
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, true));
            }
        }
        NativeShelf shelf = new NativeShelf();
        adapter.registerContainer("pager", shelf);
        adapter.setModel(slots);
        for (int i = 0; i < count; i++) {
            final int index = i;
            adapter.bind(cards.get(index).key, new RegisteredComponentAdapter.Control() {
                // An attached and focusable view was recycled for another ID before the posted refresh.
                @Override public boolean realized() { return index != shelf.rebound; }
                @Override public boolean usable() { return true; }
                @Override public boolean focused() { return realized() && index == shelf.focused; }
                @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
                    assert realized();
                    shelf.focused = index;
                    return FocusController.FocusResult.CONFIRMED;
                }
                @Override public boolean invokeOriginalAction() { throw new AssertionError("D-pad activated a card"); }
            });
        }
        NavigationGraph graph = new NavigationGraph.Builder("detail", "main")
                .group("cards", NavigationGraph.Layout.HORIZONTAL, cards, cards.get(0).key).entryGroup("cards").build();
        session.enter(graph, adapter, null, null, null);
        long time = 0;
        for (int i = 1; i <= count; i++) {
            press(session.router(), InputRouter.Key.RIGHT, time += 100);
            int selected = Math.min(i, count - 1);
            assert cards.get(selected).key.equals(session.focus().confirmedFocus());
            assert shelf.scroll == width * Math.min(selected, count - 3);
        }
        assert shelf.materializations == 1;
        for (int i = count - 2; i >= -1; i--) {
            press(session.router(), InputRouter.Key.LEFT, time += 100);
            assert cards.get(Math.max(0, i)).key.equals(session.focus().confirmedFocus());
        }
    }

    private static void press(InputRouter input, InputRouter.Key key, long time) {
        assert input.handle(key, InputRouter.Phase.DOWN, time);
        assert input.handle(key, InputRouter.Phase.UP, time + 20);
    }
}
