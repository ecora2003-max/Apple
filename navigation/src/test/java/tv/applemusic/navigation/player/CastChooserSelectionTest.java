package tv.applemusic.navigation.player;

import java.util.Arrays;
import java.util.List;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Phase;
import tv.applemusic.navigation.input.InputRouter.Policy;

public final class CastChooserSelectionTest {
    public static void main(String[] args) {
        preservesExactRouteAcrossDiscoveryAndRemoval();
        skipsDisabledAndAmbiguousOriginalSlots();
        rejectsAnUnconfirmedPhysicalRow();
        blocksOnlyTheAlreadyDispatchedRoute();
        restoresActivationOnlyAfterAnUndispatchedClick();
        delegatesNewInputWithoutLeakingAClaimedRelease();
        System.out.println("CastChooserSelectionTest passed (6 scenarios).");
    }

    private static void preservesExactRouteAcrossDiscoveryAndRemoval() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(List.of("hall", "desk", "kitchen"));
        assert selection.move(1) && selection.confirms("desk", 1);
        selection.update(List.of("bedroom", "hall", "desk", "kitchen"));
        assert selection.confirms("desk", 2);
        selection.update(List.of("bedroom", "hall", "kitchen"));
        assert selection.confirms("kitchen", 2);
        selection.update(List.of("bedroom", "hall"));
        assert selection.confirms("hall", 1);
    }

    private static void skipsDisabledAndAmbiguousOriginalSlots() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(Arrays.asList("hall", null, "dup", "desk", "dup", "kitchen"));
        assert selection.confirms("hall", 0);
        assert !selection.move(-1);
        assert selection.move(1) && selection.confirms("desk", 3);
        assert selection.move(1) && selection.confirms("kitchen", 5);
        assert !selection.move(1);
        assert selection.move(-1) && selection.confirms("desk", 3);
        selection.update(List.of());
        assert selection.index() == -1;
    }

    private static void rejectsAnUnconfirmedPhysicalRow() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(List.of("hall", "desk"));
        assert selection.move(1);
        assert !selection.confirms("hall", 1);
        assert !selection.confirms("desk", 0);
        assert !selection.confirms(null, 1);
        assert selection.confirms("desk", 1);
    }

    private static void blocksOnlyTheAlreadyDispatchedRoute() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(List.of("hall", "desk"));
        assert selection.beginActivation("hall", 0);
        assert !selection.beginActivation("hall", 0);
        // The selected native slot is reused for a different receiver.
        selection.update(List.of("desk"));
        assert selection.beginActivation("desk", 0);
        selection.update(List.of("hall", "desk"));
        assert selection.move(-1) && selection.confirms("hall", 0);
        assert !selection.beginActivation("hall", 0);
        // Reopening the original dialog starts a new lifecycle.
        CastChooserSelection reopened = new CastChooserSelection();
        reopened.update(List.of("hall", "desk"));
        assert reopened.beginActivation("hall", 0);
    }

    private static void restoresActivationOnlyAfterAnUndispatchedClick() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(List.of("hall", "desk"));
        assert !selection.beginActivation("desk", 0);
        assert selection.beginActivation("hall", 0);
        selection.abandonActivation("hall");
        assert selection.beginActivation("hall", 0);
        assert !selection.beginActivation("hall", 0);
    }

    private static void delegatesNewInputWithoutLeakingAClaimedRelease() {
        CastChooserSelection selection = new CastChooserSelection();
        selection.update(List.of("hall", "desk", "kitchen"));
        InputRouter router = new InputRouter();
        InputRouter.Target target = new InputRouter.Target() {
            @Override public Policy policy(Key key) { return key == Key.DOWN ? Policy.REPEAT : Policy.PRESS; }

            @Override public void onInput(Key key, Gesture gesture, int repeat, long held) {
                assert key == Key.DOWN;
                selection.move(1);
            }
        };
        InputRouter.Context chooser = new InputRouter.Context(new InputRouter.Scope(target, null), null);
        router.setContext(chooser);
        assert router.handle(Key.DOWN, Phase.DOWN, 0);
        assert selection.confirms("desk", 1);

        router.setContext(InputRouter.Context.nativeSurface());
        assert !router.handle(Key.OK, Phase.DOWN, 1);
        assert !router.handle(Key.OK, Phase.UP, 2);
        assert router.handle(Key.DOWN, Phase.REPEAT, 3);
        assert router.handle(Key.DOWN, Phase.UP, 4);
        assert selection.confirms("desk", 1);
        assert !router.handle(Key.DOWN, Phase.DOWN, 5);
        assert !router.handle(Key.DOWN, Phase.UP, 6);

        router.setContext(chooser);
        assert router.handle(Key.DOWN, Phase.DOWN, 7);
        assert router.handle(Key.DOWN, Phase.UP, 8);
        assert selection.confirms("kitchen", 2);
    }
}
