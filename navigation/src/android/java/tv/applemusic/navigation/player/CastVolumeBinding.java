package tv.applemusic.navigation.player;

import android.content.res.ColorStateList;
import android.widget.SeekBar;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.mode.NativeEditMode;

/** Applies only user steps through the OnSeekBarChangeListener installed by the original dialog. */
final class CastVolumeBinding implements NativeEditMode.Binding {
    private static final ColorStateList EDIT_TINT = ColorStateList.valueOf(0xff9fc8ff);
    private final Object fragment;
    private final Method castSession;
    private final SeekBar bar;
    private final SeekBar.OnSeekBarChangeListener listener;
    private final BooleanSupplier visible;

    private Object output;
    private long generation;
    private int minimum;
    private int maximum;
    private Long proposed;
    private boolean tinted;
    private ColorStateList originalTint;

    CastVolumeBinding(Object fragment, SeekBar bar, SeekBar.OnSeekBarChangeListener listener,
            BooleanSupplier visible) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.bar = bar;
        this.listener = listener;
        this.visible = visible;
        castSession = fragment.getClass().getMethod("access$getCastSession$p", fragment.getClass());
        if (!castSession.getReturnType().getName().equals("de.e")) {
            throw new NoSuchMethodException("Original cast session contract changed");
        }
    }

    @Override public NativeEditMode.Semantics semantics() { return NativeEditMode.Semantics.IMMEDIATE; }

    @Override public NativeEditMode.Snapshot snapshot() {
        if (!visible.getAsBoolean()) return null;
        try {
            Object session = castSession.invoke(null, fragment);
            if (session == null || bar.getMax() != 20 || bar.getMin() != 0) return null;
            if (output != session || minimum != bar.getMin() || maximum != bar.getMax()) {
                output = session;
                minimum = bar.getMin();
                maximum = bar.getMax();
                generation++;
            }
            return new NativeEditMode.Snapshot(CastDialogNavigation.SCOPE, "volume", generation,
                    proposed == null ? bar.getProgress() : proposed, minimum, maximum);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) {
        NativeEditMode.Snapshot current = snapshot();
        if (current == null || current.revision != expected.revision) return null;
        proposed = current.value;
        originalTint = bar.getProgressTintList();
        bar.setProgressTintList(EDIT_TINT);
        tinted = true;
        return current;
    }

    @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
        NativeEditMode.Snapshot current = snapshot();
        if (current == null || current.revision != expected.revision) return null;
        // The original receiver listener supplies confirmed slider updates asynchronously.
        listener.onProgressChanged(bar, (int) destination, true);
        proposed = destination;
        return snapshot();
    }

    @Override public void end(NativeEditMode.Exit reason) {
        if (tinted && EDIT_TINT.equals(bar.getProgressTintList())) bar.setProgressTintList(originalTint);
        originalTint = null;
        proposed = null;
        tinted = false;
    }
}
