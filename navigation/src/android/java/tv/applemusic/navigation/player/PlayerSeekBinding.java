package tv.applemusic.navigation.player;

import android.content.res.ColorStateList;
import android.widget.SeekBar;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.mode.NativeEditMode;

/** Original audio seek command with explicit edits on the live native seek bar. */
final class PlayerSeekBinding implements NativeEditMode.Binding {
    private final String context;
    private static final String TARGET = "progress";
    private static final ColorStateList EDIT_TINT = ColorStateList.valueOf(0xff9fc8ff);

    private final Object fragment;
    private final Object progressBinding;
    private final Field itemField;
    private final Field controllerField;
    private final Method nativeSeek;
    private final Method mediaBrowser;
    private final SeekBar bar;
    private final BooleanSupplier eligible;

    private Object item;
    private Object controller;
    private Object browser;
    private int minimum;
    private int maximum;
    private long revision;
    private Long proposed;
    private ColorStateList originalTint;
    private boolean tintApplied;

    private PlayerSeekBinding(Object fragment, Object progressBinding, Field itemField,
            Field controllerField, Method nativeSeek, Method mediaBrowser, SeekBar bar, BooleanSupplier eligible, String context) {
        this.context = context;
        this.fragment = fragment;
        this.progressBinding = progressBinding;
        this.itemField = itemField;
        this.controllerField = controllerField;
        this.nativeSeek = nativeSeek;
        this.mediaBrowser = mediaBrowser;
        this.bar = bar;
        this.eligible = eligible;
    }

    static PlayerSeekBinding create(Object fragment, Object controls, SeekBar bar, BooleanSupplier eligible) {
        return create(fragment, controls, bar, eligible, PlayerPanelNavigation.SCOPE);
    }

    static PlayerSeekBinding create(Object fragment, Object controls, SeekBar bar, BooleanSupplier eligible, String context) {
        if (!bar.getClass().getName().equals("com.apple.android.music.common.MinimalSeekBar")) return null;
        try {
            Field item = fragment.getClass().getField("c");
            Object progress = controls.getClass().getField("h0").get(controls);
            if (progress == null) return null;
            Field controller = progress.getClass().getField("h0");
            Method seek = controller.getType().getMethod("H0", long.class, boolean.class);
            if (!controller.getType().getName().equals("com.apple.android.music.player.b1")
                    || seek.getReturnType() != void.class) return null;
            Method browser = controller.getType().getMethod("getMediaBrowser");
            if (!browser.getReturnType().getName().equals("J4.w")) return null;
            return new PlayerSeekBinding(fragment, progress, item, controller, seek, browser, bar, eligible, context);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @Override public NativeEditMode.Semantics semantics() {
        return NativeEditMode.Semantics.IMMEDIATE;
    }

    @Override public NativeEditMode.Snapshot snapshot() {
        if (!eligible.getAsBoolean()) return null;
        try {
            Object currentItem = itemField.get(fragment);
            Object currentController = controllerField.get(progressBinding);
            if (currentItem == null || currentController == null) return null;
            Object nextBrowser = mediaBrowser.invoke(currentController);
            if (nextBrowser == null) return null;
            int nextMin = bar.getMin();
            int nextMax = bar.getMax();
            if (nextMax <= nextMin) return null;
            if (item != currentItem || controller != currentController || browser != nextBrowser
                    || minimum != nextMin || maximum != nextMax) {
                item = currentItem;
                controller = currentController;
                browser = nextBrowser;
                minimum = nextMin;
                maximum = nextMax;
                revision++;
            }
            long value = proposed == null ? bar.getProgress() : proposed;
            return new NativeEditMode.Snapshot(context, TARGET, revision,
                    Math.max(minimum, Math.min(maximum, value)), minimum, maximum);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) {
        NativeEditMode.Snapshot live = snapshot();
        if (live == null || live.revision != expected.revision) return null;
        proposed = live.value;
        refreshTint();
        return live;
    }

    @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
        NativeEditMode.Snapshot live = snapshot();
        if (live == null || live.revision != expected.revision) return null;
        try {
            // The native stop-tracking listener uses the seek bar's whole seconds.
            nativeSeek.invoke(controller, destination * 1000L, false);
            proposed = destination;
            return snapshot();
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    void refreshTint() {
        if (proposed == null || EDIT_TINT.equals(bar.getProgressTintList())) return;
        originalTint = bar.getProgressTintList();
        tintApplied = true;
        bar.setProgressTintList(EDIT_TINT);
    }

    @Override public void end(NativeEditMode.Exit reason) {
        if (tintApplied && EDIT_TINT.equals(bar.getProgressTintList())) {
            bar.setProgressTintList(originalTint);
        }
        originalTint = null;
        tintApplied = false;
        proposed = null;
    }
}
