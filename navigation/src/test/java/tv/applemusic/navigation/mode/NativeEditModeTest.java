package tv.applemusic.navigation.mode;

import static tv.applemusic.navigation.input.InputRouter.Key.BACK;
import static tv.applemusic.navigation.input.InputRouter.Key.DOWN;
import static tv.applemusic.navigation.input.InputRouter.Key.LEFT;
import static tv.applemusic.navigation.input.InputRouter.Key.OK;
import static tv.applemusic.navigation.input.InputRouter.Key.RIGHT;
import static tv.applemusic.navigation.input.InputRouter.Key.UP;
import static tv.applemusic.navigation.input.InputRouter.Phase.REPEAT;
import static tv.applemusic.navigation.mode.NativeEditMode.Axis.HORIZONTAL;
import static tv.applemusic.navigation.mode.NativeEditMode.Exit.CLOSED;
import static tv.applemusic.navigation.mode.NativeEditMode.Exit.CONFIRMED;
import static tv.applemusic.navigation.mode.NativeEditMode.Exit.INVALIDATED;
import static tv.applemusic.navigation.mode.NativeEditMode.Exit.ROLLED_BACK;
import static tv.applemusic.navigation.mode.NativeEditMode.Exit.ROLLBACK_REJECTED;
import static tv.applemusic.navigation.mode.NativeEditMode.Semantics.IMMEDIATE;
import static tv.applemusic.navigation.mode.NativeEditMode.Semantics.NATIVE_PREVIEW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Policy;
import tv.applemusic.navigation.mode.NativeEditMode.Exit;
import tv.applemusic.navigation.mode.NativeEditMode.Rules;
import tv.applemusic.navigation.mode.NativeEditMode.Semantics;
import tv.applemusic.navigation.mode.NativeEditMode.Snapshot;

/** Host-side checks for input ownership and the native model contract. */
public final class NativeEditModeTest {
    private static final Rules RANGE = Rules.range(HORIZONTAL, 5, 90, 500, 3);

    public static void main(String[] args) {
        navigationDoesNotAdjustOrEnterOnItsOwn();
        rangeRepeatsUseCadenceAndNativeRollback();
        immediateChangesStayAppliedAfterBack();
        previewConfirmAndRejectedRollbackReportNativeResults();
        reorderTracksStableTargetAcrossOwnUpdates();
        missedModelCallbackCannotApplyStaleWrite();
        extremeRangeClampsWithoutOverflow();
        System.out.println("NativeEditModeTest passed (7 host scenarios)");
    }

    private static void navigationDoesNotAdjustOrEnterOnItsOwn() {
        Input input = new Input();
        Model control = new Model(IMMEDIATE, 10, 0, 100);
        input.press(RIGHT, 0);
        equal(Arrays.asList(RIGHT), input.moves);
        equal(10L, control.value);
        equal(0, control.begins);

        control.allowBegin = false;
        equal(false, input.mode.begin(control, RANGE));
        equal(false, input.mode.isActive());
        equal(0, control.exits.size());
    }

    private static void rangeRepeatsUseCadenceAndNativeRollback() {
        Input input = new Input();
        Model control = new Model(NATIVE_PREVIEW, 10, 0, 100);
        input.enter(control, RANGE);
        input.down(RIGHT, 100);
        input.router.handle(RIGHT, REPEAT, 140);
        equal(15L, control.value);
        input.router.handle(RIGHT, REPEAT, 190);
        equal(20L, control.value);
        input.router.handle(RIGHT, REPEAT, 610);
        equal(35L, control.value);
        input.up(RIGHT, 620);
        input.press(UP, 630);
        input.press(DOWN, 640);
        equal(3, control.changes);
        equal(0, input.moves.size());
        input.press(BACK, 650);
        equal(10L, control.value);
        equal(1, control.rollbacks);
        equal(Arrays.asList(ROLLED_BACK), control.exits);
        equal(false, input.mode.isActive());
    }

    private static void immediateChangesStayAppliedAfterBack() {
        Input input = new Input();
        Model control = new Model(IMMEDIATE, 10, 0, 100);
        input.enter(control, RANGE);
        control.value = 20; // Native progress can change without replacing the edited item.
        input.press(LEFT, 10);
        input.press(BACK, 20);
        equal(15L, control.value);
        equal(0, control.commits);
        equal(0, control.rollbacks);
        equal(Arrays.asList(CLOSED), control.exits);
    }

    private static void previewConfirmAndRejectedRollbackReportNativeResults() {
        Input input = new Input();
        Model control = new Model(NATIVE_PREVIEW, 10, 0, 100);
        input.enter(control, RANGE);
        input.press(RIGHT, 10);
        control.allowFinish = false;
        input.down(OK, 20);
        input.router.handle(OK, REPEAT, 500);
        input.up(OK, 510);
        equal(1, control.commits);
        equal(true, input.mode.isActive());

        control.allowFinish = true;
        input.press(OK, 520);
        equal(15L, control.value);
        equal(2, control.commits);
        equal(Arrays.asList(CONFIRMED), control.exits);

        input.enter(control, RANGE);
        input.press(RIGHT, 530);
        control.allowFinish = false;
        input.press(BACK, 540);
        equal(20L, control.value);
        equal(Arrays.asList(CONFIRMED, ROLLBACK_REJECTED), control.exits);
    }

    private static void reorderTracksStableTargetAcrossOwnUpdates() {
        Input input = new Input();
        List<String> order = new ArrayList<>(Arrays.asList("A", "B", "C", "D"));
        Model control = new Model(IMMEDIATE, 1, 0, 3) {
            @Override
            public Snapshot change(Snapshot expected, long destination) {
                if (!valid(expected)) {
                    return null;
                }
                String moved = order.remove((int) value);
                equal(target, moved);
                order.add((int) destination, moved);
                value = destination;
                revision++;
                changes++;
                input.mode.modelChanged();
                return snapshot();
            }
        };
        control.target = "B";
        input.enter(control, Rules.reorder(20));
        input.down(DOWN, 10);
        input.router.handle(DOWN, REPEAT, 1000);
        input.router.handle(DOWN, REPEAT, 1050);
        input.up(DOWN, 1060);
        equal(2, control.changes);
        equal(Arrays.asList("A", "C", "D", "B"), order);
        equal(true, input.mode.isActive());

        control.revision++;
        input.mode.modelChanged();
        equal(false, input.mode.isActive());
        equal(Arrays.asList(INVALIDATED), control.exits);
        equal(0, control.rollbacks);
    }

    private static void missedModelCallbackCannotApplyStaleWrite() {
        Input input = new Input();
        Model control = new Model(NATIVE_PREVIEW, 10, 0, 100) {
            @Override
            public Snapshot change(Snapshot expected, long destination) {
                target = "replacement";
                revision++;
                return super.change(expected, destination);
            }
        };
        input.enter(control, RANGE);
        input.press(RIGHT, 10);
        input.press(BACK, 20);
        equal(0, control.changes);
        equal(0, control.rollbacks);
        equal(Arrays.asList(INVALIDATED), control.exits);
    }

    private static void extremeRangeClampsWithoutOverflow() {
        Input input = new Input();
        Model control = new Model(IMMEDIATE, Long.MAX_VALUE - 1, Long.MIN_VALUE, Long.MAX_VALUE);
        input.enter(control, Rules.range(HORIZONTAL, Long.MAX_VALUE, 0, 0, Integer.MAX_VALUE));
        input.press(RIGHT, 10);
        input.press(RIGHT, 20);
        equal(Long.MAX_VALUE, control.value);
        equal(1, control.changes);
        control.value = Long.MIN_VALUE + 1;
        input.press(LEFT, 30);
        equal(Long.MIN_VALUE, control.value);
        equal(2, control.changes);
    }

    private static class Model implements NativeEditMode.Binding {
        final Semantics semantics;
        final long minimum;
        final long maximum;
        final List<Exit> exits = new ArrayList<>();
        long value;
        long revision;
        long initialValue;
        String target = "target";
        int begins;
        int changes;
        int commits;
        int rollbacks;
        boolean allowBegin = true;
        boolean allowFinish = true;

        Model(Semantics semantics, long value, long minimum, long maximum) {
            this.semantics = semantics;
            this.value = value;
            this.minimum = minimum;
            this.maximum = maximum;
        }

        @Override
        public Semantics semantics() {
            return semantics;
        }

        @Override
        public Snapshot snapshot() {
            return new Snapshot("context", target, revision, value, minimum, maximum);
        }

        @Override
        public Snapshot begin(Snapshot expected) {
            begins++;
            initialValue = value;
            return allowBegin && valid(expected) ? snapshot() : null;
        }

        @Override
        public Snapshot change(Snapshot expected, long destination) {
            if (!valid(expected)) {
                return null;
            }
            changes++;
            value = destination;
            return snapshot();
        }

        @Override
        public boolean confirmPreview(Snapshot expected) {
            commits++;
            return valid(expected) && allowFinish;
        }

        @Override
        public boolean rollbackPreview(Snapshot expected) {
            rollbacks++;
            if (!valid(expected) || !allowFinish) {
                return false;
            }
            value = initialValue;
            return true;
        }

        @Override
        public void end(Exit reason) {
            exits.add(reason);
        }

        boolean valid(Snapshot expected) {
            return expected.revision == revision && expected.targetId.equals(target) && expected.value == value;
        }
    }

    private static final class Input {
        final InputRouter router = new InputRouter();
        final NativeEditMode mode = new NativeEditMode();
        final List<Key> moves = new ArrayList<>();
        final InputRouter.Target navigation = new InputRouter.Target() {
            @Override
            public Policy policy(Key key) {
                return Policy.PRESS;
            }

            @Override
            public void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis) {
                moves.add(key);
            }
        };

        Input() {
            router.setContext(new InputRouter.Context(new InputRouter.Scope(navigation, null), null));
        }

        void enter(Model control, Rules rules) {
            equal(true, mode.begin(control, rules));
            router.setContext(new InputRouter.Context(new InputRouter.Scope(navigation, mode), null));
        }

        void press(Key key, long now) {
            down(key, now);
            up(key, now + 1);
        }

        void down(Key key, long now) {
            router.handle(key, InputRouter.Phase.DOWN, now);
        }

        void up(Key key, long now) {
            router.handle(key, InputRouter.Phase.UP, now);
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + " but received " + actual);
        }
    }
}
