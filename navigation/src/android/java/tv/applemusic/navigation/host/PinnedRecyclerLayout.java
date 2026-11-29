package tv.applemusic.navigation.host;

import android.view.View;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.position.IndexedContainer;

/**
 * Version-pinned RecyclerView/Epoxy native methods in the verified 7.0.0 basis:
 * q0(int) is the native index jump, y0() interrupts the native scroll animation.
 * The real adapter owner still supplies stable model mapping, holder callbacks and
 * measured placement. No reflective traversal or visible-item search.
 */
public final class PinnedRecyclerLayout implements IndexedContainer.NativeLayout {
    public interface Placement {
        void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready);
        void cancel(FocusController.Request request);
    }

    private final View recycler;
    private final Method jump;
    private final Method stop;
    private final IntSupplier offset;
    private final Placement placement;
    private FocusController.Request active;

    public PinnedRecyclerLayout(View recycler, IntSupplier offset, Placement placement) {
        this.recycler = Objects.requireNonNull(recycler);
        this.offset = Objects.requireNonNull(offset);
        this.placement = Objects.requireNonNull(placement);
        try {
            Class<?> type = Class.forName("androidx.recyclerview.widget.RecyclerView", false,
                    recycler.getClass().getClassLoader());
            if (!type.isInstance(recycler)) throw new IllegalArgumentException("Not native RecyclerView");
            jump = type.getMethod("q0", int.class);
            stop = type.getMethod("y0");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Pinned RecyclerView contracts not available", error);
        }
    }

    @Override
    public void realizeIndex(int index, FocusController.Request request) {
        active = request;
        invoke(jump, index);
    }

    @Override
    public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
            Consumer<RegisteredComponentAdapter.Plan> ready) {
        if (request.isCancelled()) return;
        active = request;
        invoke(stop);
        placement.plan(control, request, ready);
    }

    @Override
    public void cancel(FocusController.Request request) {
        if (active == request) {
            active = null;
            invoke(stop);
            placement.cancel(request);
        }
    }

    @Override public int offset() { return offset.getAsInt(); }

    private void invoke(Method method, Object... arguments) {
        try {
            method.invoke(recycler, arguments);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Pinned RecyclerView invocation failed", error);
        }
    }
}
