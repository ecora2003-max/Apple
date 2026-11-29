package tv.applemusic.navigation.position;

import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;

/**
 * Indexed Recycler/Epoxy/lazy-layout port. The real owner invokes onItemBound after
 * registering the holder for its current model key and index. No scroll-to-search.
 */
public final class IndexedContainer implements RegisteredComponentAdapter.Container {
    /** The native adapter index could not be realized in its current lifecycle/layout. */
    public static final class NativeUnavailable extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public interface NativeLayout {
        /** Native jump to the known adapter index; no repeated exploratory scrolling. */
        void realizeIndex(int index, FocusController.Request request);
        /**
         * Native event-loop deadline; Android owners must schedule a single bounded
         * failure rather than polling or retrying layout. Pure model fixtures may
         * instead report explicit availability via unavailable().
         */
        default PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            return () -> {};
        }
        /** One plan for the measured native container after actual focus. */
        void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready);
        void cancel(FocusController.Request request);
        int offset();
    }

    private final NativeLayout layout;
    private FocusController.Request target;
    private int index;
    private Consumer<Boolean> callback;
    private PositionController.Motion deadline;

    public IndexedContainer(NativeLayout layout) {
        this.layout = Objects.requireNonNull(layout);
    }

    @Override
    public void materialize(int modelIndex, FocusController.Request request, Consumer<Boolean> ready) {
        if (target != null) {
            cancel(target);
        }
        target = request;
        index = modelIndex;
        callback = Objects.requireNonNull(ready);
        PositionController.Motion scheduled = Objects.requireNonNull(
                layout.scheduleRealizationTimeout(() -> unavailable(request)));
        if (target == request) {
            deadline = scheduled;
            try {
                layout.realizeIndex(modelIndex, request);
            } catch (NativeUnavailable failure) {
                unavailable(request);
            }
        } else {
            scheduled.cancel();
        }
    }

    /** Native holder attach/bind event only, including the model index actually bound. */
    public void onItemBound(NavigationGraph.Key key, int modelIndex) {
        if (target != null && !target.isCancelled() && target.target.key.equals(key)
                && index == modelIndex) {
            finish(true);
        }
    }

    /** Native adapter explicitly reports that this index cannot be realized. */
    public void unavailable(FocusController.Request request) {
        if (target == request) {
            finish(false);
        }
    }

    private void finish(boolean ready) {
        Consumer<Boolean> completion = callback;
        target = null;
        callback = null;
        clearDeadline();
        completion.accept(ready);
    }

    @Override
    public void cancel(FocusController.Request request) {
        if (target == request) {
            target = null;
            callback = null;
            clearDeadline();
        }
        layout.cancel(request);
    }

    private void clearDeadline() {
        PositionController.Motion old = deadline;
        deadline = null;
        if (old != null) old.cancel();
    }

    @Override
    public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
            Consumer<RegisteredComponentAdapter.Plan> ready) {
        layout.plan(control, request, ready);
    }

    @Override public int offset() { return layout.offset(); }
}
