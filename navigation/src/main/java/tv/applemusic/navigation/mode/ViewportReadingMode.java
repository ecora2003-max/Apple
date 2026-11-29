package tv.applemusic.navigation.mode;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Policy;

/** A focused text viewport scrolls without turning individual text rows into actions. */
public final class ViewportReadingMode implements InputRouter.Target {
    private final BooleanSupplier focused;
    private final IntConsumer scroll;
    private final Runnable exit;

    public ViewportReadingMode(BooleanSupplier focused, IntConsumer scroll, Runnable exit) {
        this.focused = Objects.requireNonNull(focused);
        this.scroll = Objects.requireNonNull(scroll);
        this.exit = Objects.requireNonNull(exit);
    }

    @Override public Policy policy(Key key) {
        switch (key) {
            case UP:
            case DOWN:
                return Policy.REPEAT;
            case OK:
            case BACK:
                return Policy.PRESS;
            case LEFT:
            case RIGHT:
                return Policy.CONSUME;
            default:
                return Policy.DELEGATE;
        }
    }

    @Override public void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis) {
        if (key == Key.BACK || key == Key.OK) exit.run();
        else if ((key == Key.UP || key == Key.DOWN) && focused.getAsBoolean()) {
            scroll.accept(key == Key.UP ? -1 : 1);
        }
    }

    @Override public long repeatIntervalMillis(Key key, int nextRepeatIndex, long heldMillis) {
        return 160;
    }
}
