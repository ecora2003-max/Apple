package tv.applemusic.navigation.input;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

import tv.applemusic.navigation.input.InputRouter.Phase;

import static tv.applemusic.navigation.input.InputRouter.Key.*;
import static tv.applemusic.navigation.input.InputRouter.Policy.*;

public final class InputRouterTest {
    public static void main(String[] args) {
        shortReleaseAndHoldTimerAreExclusive();
        lateRepeatAndReleaseCanCompleteAHold();
        nonReservedPressesAndRepeatsMoveOneStep();
        newerClaimDoesNotLeaveASecondHoldTimer();
        contextChangeAndFocusLossInvalidateClaimedSequences();
        confirmationAndBackRunOnceAcrossScopeChanges();
        nativeHandoffDoesNotDispatchToAppModes();
        onlyTheTopModalAndItsOwnModeReceiveInput();
        backLeavesTheModeAndEachModalOnSeparatePresses();
        valueEditingCanControlRepeatCadence();
        revealingVideoControlsConsumesTheInitialPress();
        System.out.println("InputRouterTest: 11 fixture scenarios passed");
    }

    private static void shortReleaseAndHoldTimerAreExclusive() {
        RecordingTarget page = new RecordingTarget().bind(UP, HOLD).bind(DOWN, HOLD);
        InputRouter router = router(page);

        check(router.handle(UP, Phase.DOWN, 0), "reserved down claimed");
        InputRouter.HoldDeadline first = router.pendingHold();
        equal(500L, first.uptimeMillis());
        check(router.handle(UP, Phase.REPEAT, 499), "early repeat claimed");
        check(!router.onHoldDeadline(first, 499), "early alarm leaves press pending");
        page.expect();
        check(router.handle(UP, Phase.UP, 499), "short release claimed");
        equal(null, router.pendingHold());
        check(!router.onHoldDeadline(first, 500), "released timer is stale");

        check(router.handle(DOWN, Phase.DOWN, 1_000), "second hold claimed");
        InputRouter.HoldDeadline second = router.pendingHold();
        check(router.onHoldDeadline(second, 1_500), "threshold can fire without a repeat event");
        check(!router.onHoldDeadline(second, 1_501), "timer fires only once");
        check(router.handle(DOWN, Phase.REPEAT, 1_600), "post-hold repeat claimed");
        check(router.handle(DOWN, Phase.UP, 1_700), "post-hold release claimed");
        page.expect("UP:PRESS:0:499", "DOWN:HOLD:0:500");
    }

    private static void lateRepeatAndReleaseCanCompleteAHold() {
        RecordingTarget page = new RecordingTarget().bind(UP, HOLD).bind(DOWN, HOLD);
        InputRouter router = new InputRouter(300);
        router.setContext(context(page));

        router.handle(UP, Phase.DOWN, 100);
        InputRouter.HoldDeadline first = router.pendingHold();
        router.handle(UP, Phase.REPEAT, 405);
        router.handle(UP, Phase.UP, 410);
        check(!router.onHoldDeadline(first, 415), "repeat consumed the timer");

        router.handle(DOWN, Phase.DOWN, 600);
        router.handle(DOWN, Phase.UP, 900);
        page.expect("UP:HOLD:0:305", "DOWN:HOLD:0:300");
    }

    private static void nonReservedPressesAndRepeatsMoveOneStep() {
        RecordingTarget page = new RecordingTarget().bind(DOWN, REPEAT).bind(LEFT, PRESS);
        InputRouter router = router(page);

        router.handle(DOWN, Phase.DOWN, 5);
        router.handle(DOWN, Phase.REPEAT, 10);
        router.handle(DOWN, Phase.REPEAT, 15);
        router.handle(DOWN, Phase.UP, 18);
        router.handle(DOWN, Phase.DOWN, 19);
        router.handle(DOWN, Phase.UP, 20);
        router.handle(LEFT, Phase.DOWN, 21);
        router.handle(LEFT, Phase.REPEAT, 22);
        router.handle(LEFT, Phase.UP, 23);
        equal(null, router.pendingHold());
        page.expect("DOWN:PRESS:0:0", "DOWN:REPEAT:1:5", "DOWN:REPEAT:2:10", "DOWN:PRESS:0:0", "LEFT:PRESS:0:0");
    }

    private static void newerClaimDoesNotLeaveASecondHoldTimer() {
        RecordingTarget page = new RecordingTarget().bind(UP, HOLD).bind(DOWN, HOLD);
        InputRouter router = router(page);

        router.handle(UP, Phase.DOWN, 20);
        InputRouter.HoldDeadline first = router.pendingHold();
        router.handle(DOWN, Phase.DOWN, 30);
        InputRouter.HoldDeadline second = router.pendingHold();
        check(router.handle(UP, Phase.UP, 80), "superseded release claimed");
        check(!router.onHoldDeadline(first, 520), "superseded timer is stale");
        check(router.onHoldDeadline(second, 530), "only latest timer remains");
        router.handle(DOWN, Phase.UP, 560);
        page.expect("DOWN:HOLD:0:500");
    }

    private static void contextChangeAndFocusLossInvalidateClaimedSequences() {
        RecordingTarget first = new RecordingTarget().bind(UP, HOLD).bind(DOWN, REPEAT);
        RecordingTarget second = new RecordingTarget().bind(UP, HOLD).bind(DOWN, PRESS);
        InputRouter router = router(first);

        router.handle(UP, Phase.DOWN, 0);
        InputRouter.HoldDeadline old = router.pendingHold();
        router.setContext(context(second));
        check(!router.onHoldDeadline(old, 500), "old scope deadline is stale");
        check(router.handle(UP, Phase.UP, 510), "old release cannot reach next route");
        router.setContext(context(first));
        router.handle(DOWN, Phase.DOWN, 520);
        router.setContext(context(second));
        check(router.handle(DOWN, Phase.REPEAT, 530), "old repeat cannot reach next route");
        check(router.handle(DOWN, Phase.UP, 540), "old repeat sequence stays claimed until up");
        first.expect("DOWN:PRESS:0:0");
        second.expect();

        router.handle(UP, Phase.DOWN, 600);
        InputRouter.HoldDeadline lostFocus = router.pendingHold();
        router.cancelActivePresses();
        check(!router.onHoldDeadline(lostFocus, 1_100), "focus loss invalidates pending hold");
        router.handle(UP, Phase.DOWN, 1_200);
        router.handle(UP, Phase.UP, 1_250);
        second.expect("UP:PRESS:0:50");
    }

    private static void confirmationAndBackRunOnceAcrossScopeChanges() {
        InputRouter router = new InputRouter();
        RecordingTarget modal = new RecordingTarget() {
            @Override
            public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
                super.onInput(key, gesture, repeatIndex, heldMillis);
                router.setContext(InputRouter.Context.nativeSurface());
            }
        }.bind(BACK, REPEAT);
        RecordingTarget page = new RecordingTarget() {
            @Override
            public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
                super.onInput(key, gesture, repeatIndex, heldMillis);
                router.setContext(new InputRouter.Context(scope(this, null), scope(modal, null)));
            }
        }.bind(OK, HOLD);
        router.setContext(context(page));

        router.handle(OK, Phase.DOWN, 100);
        equal(null, router.pendingHold());
        check(router.handle(OK, Phase.REPEAT, 200), "repeated confirmation claimed");
        check(router.handle(OK, Phase.UP, 300), "confirmation release claimed");
        router.handle(BACK, Phase.DOWN, 400);
        check(router.handle(BACK, Phase.REPEAT, 550), "repeated back cannot reach the underlying route");
        check(router.handle(BACK, Phase.UP, 560), "back release cannot dismiss another layer");
        page.expect("OK:PRESS:0:0");
        modal.expect("BACK:PRESS:0:0");
    }

    private static void backLeavesTheModeAndEachModalOnSeparatePresses() {
        InputRouter router = new InputRouter();
        RecordingTarget page = new RecordingTarget().bind(BACK, PRESS);
        RecordingTarget firstModal = backTarget(router, context(page));
        InputRouter.Scope route = scope(page, null);
        InputRouter.Context first = new InputRouter.Context(route, scope(firstModal, null));
        RecordingTarget secondModal = backTarget(router, first);
        InputRouter.Context second = new InputRouter.Context(route, scope(secondModal, null));
        RecordingTarget mode = backTarget(router, second);
        router.setContext(new InputRouter.Context(route, scope(secondModal, mode)));

        pressBack(router, 100);
        mode.expect("BACK:PRESS:0:0");
        secondModal.expect();
        pressBack(router, 200);
        secondModal.expect("BACK:PRESS:0:0");
        firstModal.expect();
        pressBack(router, 300);
        firstModal.expect("BACK:PRESS:0:0");
        page.expect();
        pressBack(router, 400);
        page.expect("BACK:PRESS:0:0");
    }

    private static void nativeHandoffDoesNotDispatchToAppModes() {
        RecordingTarget page = new RecordingTarget().bind(UP, HOLD).bind(BACK, PRESS);
        InputRouter router = router(page);

        check(!router.handle(OTHER, Phase.DOWN, 1), "system and media inputs pass through");
        router.setContext(InputRouter.Context.nativeSurface());
        check(!router.handle(UP, Phase.DOWN, 5), "native IME owns the direction sequence");
        check(!router.handle(BACK, Phase.DOWN, 10), "native IME owns back");
        check(!router.handle(BACK, Phase.REPEAT, 20), "native repeat delegates");
        router.setContext(context(page));
        check(!router.handle(UP, Phase.UP, 30), "native down does not produce an app release action");
        check(!router.handle(BACK, Phase.UP, 40), "native back cannot close the app route on release");
        router.handle(BACK, Phase.DOWN, 50);
        router.handle(BACK, Phase.UP, 60);
        page.expect("BACK:PRESS:0:0");
    }

    private static void onlyTheTopModalAndItsOwnModeReceiveInput() {
        RecordingTarget page = new RecordingTarget().bind(UP, REPEAT).bind(BACK, PRESS);
        RecordingTarget pageMode = new RecordingTarget().bind(UP, PRESS).bind(BACK, PRESS);
        RecordingTarget modal = new RecordingTarget().bind(UP, PRESS).bind(BACK, PRESS).bind(LEFT, PRESS);
        RecordingTarget modalMode = new RecordingTarget().bind(UP, PRESS).bind(RIGHT, CONSUME);
        InputRouter router = router(page);
        InputRouter.Scope route = scope(page, pageMode);
        router.setContext(new InputRouter.Context(route, scope(modal, modalMode)));

        router.handle(UP, Phase.DOWN, 100);
        router.handle(UP, Phase.UP, 110);
        check(!router.handle(LEFT, Phase.DOWN, 120), "mode's native input does not fall back to modal navigation");
        check(router.handle(RIGHT, Phase.DOWN, 130), "mode can explicitly consume an unused key");
        router.handle(RIGHT, Phase.UP, 140);
        router.handle(BACK, Phase.DOWN, 150);
        router.handle(BACK, Phase.UP, 160);
        page.expect();
        pageMode.expect();
        modalMode.expect("UP:PRESS:0:0");
        modal.expect("BACK:PRESS:0:0");
    }

    private static void valueEditingCanControlRepeatCadence() {
        RecordingTarget page = new RecordingTarget().bind(LEFT, REPEAT);
        RecordingTarget editor = new RecordingTarget() {
            @Override
            public long repeatIntervalMillis(InputRouter.Key key, int nextRepeatIndex, long heldMillis) {
                return heldMillis < 250 ? 100 : 50;
            }
        }.bind(LEFT, REPEAT);
        InputRouter router = router(page);
        router.setContext(new InputRouter.Context(scope(page, editor), null));

        router.handle(LEFT, Phase.DOWN, 100);
        router.handle(LEFT, Phase.REPEAT, 190);
        router.handle(LEFT, Phase.REPEAT, 200);
        router.handle(LEFT, Phase.REPEAT, 299);
        router.handle(LEFT, Phase.REPEAT, 300);
        router.handle(LEFT, Phase.REPEAT, 350);
        router.handle(LEFT, Phase.UP, 360);
        page.expect();
        editor.expect("LEFT:PRESS:0:0", "LEFT:REPEAT:1:100", "LEFT:REPEAT:2:200", "LEFT:REPEAT:3:250");
    }

    private static void revealingVideoControlsConsumesTheInitialPress() {
        InputRouter router = new InputRouter();
        RecordingTarget visibleControls = new RecordingTarget().bind(RIGHT, REPEAT);
        RecordingTarget reveal = new RecordingTarget() {
            @Override
            public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
                super.onInput(key, gesture, repeatIndex, heldMillis);
                router.setContext(context(visibleControls));
            }
        }.bind(RIGHT, PRESS);
        router.setContext(new InputRouter.Context(scope(visibleControls, reveal), null));

        router.handle(RIGHT, Phase.DOWN, 100);
        router.handle(RIGHT, Phase.REPEAT, 200);
        router.handle(RIGHT, Phase.UP, 250);
        visibleControls.expect();
        router.handle(RIGHT, Phase.DOWN, 300);
        router.handle(RIGHT, Phase.UP, 400);
        reveal.expect("RIGHT:PRESS:0:0");
        visibleControls.expect("RIGHT:PRESS:0:0");
    }

    private static InputRouter router(InputRouter.Target navigation) {
        InputRouter router = new InputRouter();
        router.setContext(context(navigation));
        return router;
    }

    private static InputRouter.Context context(InputRouter.Target navigation) {
        return new InputRouter.Context(scope(navigation, null), null);
    }

    private static InputRouter.Scope scope(InputRouter.Target navigation, InputRouter.Target mode) {
        return new InputRouter.Scope(navigation, mode);
    }

    private static RecordingTarget backTarget(InputRouter router, InputRouter.Context backDestination) {
        return new RecordingTarget() {
            @Override
            public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
                super.onInput(key, gesture, repeatIndex, heldMillis);
                router.setContext(backDestination);
            }
        }.bind(BACK, PRESS);
    }

    private static void pressBack(InputRouter router, long now) {
        router.handle(BACK, Phase.DOWN, now);
        router.handle(BACK, Phase.REPEAT, now + 10);
        router.handle(BACK, Phase.UP, now + 20);
    }

    private static class RecordingTarget implements InputRouter.Target {
        private final EnumMap<InputRouter.Key, InputRouter.Policy> keys = new EnumMap<>(InputRouter.Key.class);
        private final List<String> events = new ArrayList<>();

        RecordingTarget bind(InputRouter.Key key, InputRouter.Policy policy) {
            keys.put(key, policy);
            return this;
        }

        @Override
        public InputRouter.Policy policy(InputRouter.Key key) {
            return keys.getOrDefault(key, DELEGATE);
        }

        @Override
        public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
            events.add(key + ":" + gesture + ":" + repeatIndex + ":" + heldMillis);
        }

        void expect(String... expected) {
            equal(Arrays.asList(expected), events);
        }
    }

    private static void check(boolean condition, String explanation) {
        if (!condition) {
            throw new AssertionError(explanation);
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("expected " + expected + ", got " + actual);
        }
    }
}
