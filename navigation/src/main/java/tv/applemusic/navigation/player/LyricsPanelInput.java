package tv.applemusic.navigation.player;

import java.util.EnumSet;
import java.util.Objects;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.input.InputRouter;

/** Layer the native lyrics mode over the registered graph for this panel only. */
final class LyricsPanelInput implements InputRouter.Target {
    private final NavigationInputTarget navigation;
    private final InputRouter.Target local;
    private final EnumSet<InputRouter.Key> localKeys = EnumSet.noneOf(InputRouter.Key.class);

    LyricsPanelInput(FocusController focus, InputRouter.Target local) {
        navigation = new NavigationInputTarget(focus, null);
        this.local = Objects.requireNonNull(local);
    }

    @Override public InputRouter.Policy policy(InputRouter.Key key) {
        InputRouter.Policy policy = local.policy(key);
        if (policy != InputRouter.Policy.DELEGATE) {
            localKeys.add(key);
            return policy;
        }
        localKeys.remove(key);
        return navigation.policy(key);
    }

    // The hold can finish after the native control state changed. Use the DOWN owner's route.
    @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeat, long heldMillis) {
        (localKeys.contains(key) ? local : navigation).onInput(key, gesture, repeat, heldMillis);
    }

    @Override public long repeatIntervalMillis(InputRouter.Key key, int nextRepeat, long heldMillis) {
        return (localKeys.contains(key) ? local : navigation).repeatIntervalMillis(key, nextRepeat, heldMillis);
    }
}
