package tv.applemusic.navigation.player;

import java.util.EnumMap;
import java.util.Map;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.mode.NativeEditMode;

/** Preserves the original navigation target outside an explicitly entered player edit mode. */
final class PlayerEditInput implements InputRouter.Target {
    private final InputRouter.Target navigation;
    private final NativeEditMode edit;
    private final Map<InputRouter.Key, InputRouter.Target> pressTargets = new EnumMap<>(InputRouter.Key.class);

    PlayerEditInput(InputRouter.Target navigation, NativeEditMode edit) {
        this.navigation = navigation;
        this.edit = edit;
    }

    @Override public InputRouter.Policy policy(InputRouter.Key key) {
        InputRouter.Target target = activeTarget();
        InputRouter.Policy policy = target.policy(key);
        if (policy == InputRouter.Policy.DELEGATE) pressTargets.remove(key);
        else pressTargets.put(key, target);
        return policy;
    }

    @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
        InputRouter.Target target = pressTargets.get(key);
        if (target == activeTarget()) target.onInput(key, gesture, repeats, heldMillis);
    }

    @Override public long repeatIntervalMillis(InputRouter.Key key, int repeats, long heldMillis) {
        InputRouter.Target target = pressTargets.get(key);
        return target == activeTarget() ? target.repeatIntervalMillis(key, repeats, heldMillis) : 0;
    }

    private InputRouter.Target activeTarget() {
        return edit.isActive() ? edit : navigation;
    }
}
