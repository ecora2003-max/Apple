package tv.applemusic.navigation.compose;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.player.VideoPanelNavigation;

/** Edits the mounted original video slider through its paired value-change and finish callbacks. */
final class VideoSeekBinding implements NativeEditMode.Binding {
    private static final String TAG = "TVVideoSeekBinding";
    private static final String PACKAGE = "com.apple.android.music.player2.";
    private static final String CONTROL = "progress";
    // COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM in the pinned Media3 browser.
    private static final int SEEK_IN_CURRENT = 5;

    private final Object model;
    private final Method browserMethod, durationMethod, scrubbingDisabled;
    private final Method currentItem, currentIndex, currentPosition, availableCommand, playingAd;
    private final Method onChange, onFinished, stateValue;
    private final Field changeModel, finishModel, changeDuration, changePosition, finishPosition;
    private final Field changingState, finishingState;
    private final BooleanSupplier usable;
    private final Consumer<Boolean> editing;

    private Object preview;
    private Object finish;
    private Object browser;
    private Object item;
    private int index;
    private long duration;
    private long revision;
    private Long proposed;

    VideoSeekBinding(Object model, ClassLoader loader, BooleanSupplier usable, Consumer<Boolean> editing)
            throws ReflectiveOperationException {
        this.model = model;
        this.usable = usable;
        this.editing = editing;
        Class<?> type = model.getClass();
        Class<?> player = Class.forName("J4.B", false, loader);
        Class<?> change = Class.forName(PACKAGE + "Y", false, loader);
        Class<?> ending = Class.forName(PACKAGE + "Z", false, loader);
        browserMethod = type.getMethod("getMediaBrowser");
        durationMethod = type.getMethod("getTotalDurationMillis");
        scrubbingDisabled = type.getMethod("getDisableScrubbing");
        currentItem = player.getMethod("c");
        currentIndex = player.getMethod("Z");
        currentPosition = player.getMethod("getCurrentPosition");
        availableCommand = player.getMethod("h", int.class);
        playingAd = player.getMethod("isPlayingAd");
        onChange = Class.forName("pi.l", false, loader).getMethod("invoke", Object.class);
        onFinished = Class.forName("pi.a", false, loader).getMethod("invoke");
        stateValue = Class.forName("z0.A1", false, loader).getMethod("getValue");
        changeModel = change.getField("a");
        finishModel = ending.getField("a");
        changeDuration = change.getField("b");
        changePosition = change.getField("e");
        finishPosition = ending.getField("b");
        changingState = change.getField("c");
        finishingState = ending.getField("c");
    }

    void controls(Object valueChanged, Object valueFinished) {
        preview = valueChanged;
        finish = valueFinished;
    }

    @Override public NativeEditMode.Semantics semantics() { return NativeEditMode.Semantics.IMMEDIATE; }

    @Override public NativeEditMode.Snapshot snapshot() {
        if (!usable.getAsBoolean() || !changeModel.getDeclaringClass().isInstance(preview)
                || !finishModel.getDeclaringClass().isInstance(finish)) return null;
        try {
            long nextDuration = (Long) durationMethod.invoke(model);
            if (nextDuration <= 0 || nextDuration != changeDuration.getLong(preview)
                    || changeModel.get(preview) != model || finishModel.get(finish) != model
                    || changePosition.get(preview) != finishPosition.get(finish)
                    || Boolean.TRUE.equals(scrubbingDisabled.invoke(model))) return null;
            Object dragging = changingState.get(preview);
            if (dragging != finishingState.get(finish) || !Boolean.FALSE.equals(stateValue.invoke(dragging))) {
                return null;
            }

            Object nextBrowser = browserMethod.invoke(model);
            if (nextBrowser == null || !Boolean.TRUE.equals(availableCommand.invoke(nextBrowser, SEEK_IN_CURRENT))
                    || !Boolean.FALSE.equals(playingAd.invoke(nextBrowser))) return null;
            Object nextItem = currentItem.invoke(nextBrowser);
            if (nextItem == null) return null;
            int nextIndex = (Integer) currentIndex.invoke(nextBrowser);
            long actual = (Long) currentPosition.invoke(nextBrowser);
            if (actual < 0 || nextIndex < 0) return null;
            if (browser != nextBrowser || item != nextItem || index != nextIndex || duration != nextDuration) {
                browser = nextBrowser;
                item = nextItem;
                index = nextIndex;
                duration = nextDuration;
                revision++;
            }
            return new NativeEditMode.Snapshot(VideoPanelNavigation.SCOPE, CONTROL, revision,
                    Math.min(duration, proposed == null ? actual : proposed), 0, duration);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return null;
        }
    }

    @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) {
        NativeEditMode.Snapshot live = snapshot();
        if (live == null || live.revision != expected.revision) return null;
        proposed = live.value;
        editing.accept(true);
        return live;
    }

    @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
        NativeEditMode.Snapshot live = snapshot();
        if (live == null || live.revision != expected.revision) return null;
        try {
            onChange.invoke(preview, (float) ((double) destination / duration));
            onFinished.invoke(finish);
            proposed = destination;
            editing.accept(true); // Native onFinished restarted its fade timer.
            return snapshot();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native video seek rejected", failure);
            return null;
        }
    }

    @Override public void end(NativeEditMode.Exit reason) {
        proposed = null;
        editing.accept(false);
    }
}
