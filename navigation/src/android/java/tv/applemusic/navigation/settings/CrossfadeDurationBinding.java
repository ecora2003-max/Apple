package tv.applemusic.navigation.settings;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import tv.applemusic.navigation.mode.NativeEditMode;

/** The original duration callback writes the checked native state immediately. */
final class CrossfadeDurationBinding implements NativeEditMode.Binding {
    static final String ID = "crossfade-duration";
    static final String MODEL = "com.apple.android.music.settings2.model.CrossfadeSettingsViewModel";
    static final String CALLBACK = MODEL + "$b";

    private final String route;
    private final Object callback, flow;
    private final Method read, invoke;
    private final Field mode, duration;
    private final int minimum, maximum, step;
    private final BooleanSupplier usable;
    private final Consumer<Boolean> presentation;

    CrossfadeDurationBinding(String route, Object original, Object range, BooleanSupplier usable,
            Consumer<Boolean> presentation) throws ReflectiveOperationException {
        if (!CALLBACK.equals(original.getClass().getName()) || !"vi.f".equals(range.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected native Crossfade duration contract");
        }
        this.route = route;
        callback = original;
        this.usable = usable;
        this.presentation = presentation;
        ClassLoader loader = callback.getClass().getClassLoader();
        Object viewModel = callback.getClass().getMethod("getBoundReceiver").invoke(callback);
        if (!MODEL.equals(viewModel.getClass().getName())) throw new IllegalArgumentException("Invalid Crossfade receiver");
        flow = viewModel.getClass().getMethod("getState").invoke(viewModel);
        Class<?> snapshot = Class.forName(MODEL + "$a", false, loader);
        mode = snapshot.getField("a");
        duration = snapshot.getField("b");
        read = Class.forName("Rj.x0", false, loader).getMethod("getValue");
        invoke = Class.forName("pi.l", false, loader).getMethod("invoke", Object.class);
        Class<?> nativeRange = range.getClass();
        minimum = nativeRange.getField("a").getInt(range);
        maximum = nativeRange.getField("b").getInt(range);
        step = nativeRange.getField("c").getInt(range);
        if (minimum != 1 || maximum != 12 || step != 1) throw new IllegalArgumentException("Invalid Crossfade range");
    }

    NativeEditMode.Rules rules() {
        return NativeEditMode.Rules.range(NativeEditMode.Axis.HORIZONTAL, step, 120, 0, 1);
    }

    @Override public NativeEditMode.Semantics semantics() { return NativeEditMode.Semantics.IMMEDIATE; }

    @Override public NativeEditMode.Snapshot snapshot() {
        if (!usable.getAsBoolean()) return null;
        try {
            Object state = read.invoke(flow);
            if (mode.getInt(state) != 1) return null; // The original model only exposes the slider in Manual.
            int value = duration.getInt(state);
            if (value < minimum || value > maximum) return null;
            return new NativeEditMode.Snapshot(route, ID, 0, value, minimum, maximum);
        } catch (ReflectiveOperationException error) { return null; }
    }

    @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) {
        NativeEditMode.Snapshot current = snapshot();
        if (current != null && current.value == expected.value) presentation.accept(true);
        return current != null && current.value == expected.value ? current : null;
    }

    @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
        NativeEditMode.Snapshot current = snapshot();
        if (current == null || expected.value != current.value || destination < minimum || destination > maximum) return null;
        try {
            invoke.invoke(callback, (int) destination);
            return snapshot();
        } catch (ReflectiveOperationException error) { return null; }
    }

    @Override public void end(NativeEditMode.Exit reason) { presentation.accept(false); }
}
