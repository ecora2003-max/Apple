package tv.applemusic.navigation;

import tv.applemusic.navigation.input.InputRouter;

import java.util.Objects;

/** Input behavior for a route whose component owner has registered its navigation graph. */
public final class NavigationInputTarget implements InputRouter.Target {
    private final FocusController focus;
    private final Runnable scopedBack;

    public NavigationInputTarget(FocusController focus, Runnable scopedBack) {
        this.focus = Objects.requireNonNull(focus);
        this.scopedBack = scopedBack;
    }

    @Override
    public InputRouter.Policy policy(InputRouter.Key key) {
        if (!focus.isBound()) {
            return InputRouter.Policy.DELEGATE;
        }
        // Empty/disabled models or failed realization are still native surfaces.
        // A pending, valid logical target may continue to consume directions.
        if (focus.logicalFocus() == null && (key.isDirection() || key == InputRouter.Key.OK))
            return InputRouter.Policy.DELEGATE;
        NavigationGraph.Direction direction = direction(key);
        if (direction != null) {
            return focus.reservesHold(direction) ? InputRouter.Policy.HOLD : InputRouter.Policy.REPEAT;
        }
        if (key == InputRouter.Key.OK || key == InputRouter.Key.BACK && scopedBack != null) {
            return InputRouter.Policy.PRESS;
        }
        return InputRouter.Policy.DELEGATE;
    }

    @Override
    public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
        NavigationGraph.Direction direction = direction(key);
        if (direction != null) {
            focus.move(direction, gesture == InputRouter.Gesture.HOLD);
        } else if (key == InputRouter.Key.OK) {
            focus.activate();
        } else if (key == InputRouter.Key.BACK && scopedBack != null) {
            scopedBack.run();
        }
    }

    private static NavigationGraph.Direction direction(InputRouter.Key key) {
        switch (key) {
            case UP:
                return NavigationGraph.Direction.UP;
            case DOWN:
                return NavigationGraph.Direction.DOWN;
            case LEFT:
                return NavigationGraph.Direction.LEFT;
            case RIGHT:
                return NavigationGraph.Direction.RIGHT;
            default:
                return null;
        }
    }
}
