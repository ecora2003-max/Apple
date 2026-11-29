package tv.applemusic.navigation;

import android.view.View;

import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A native View adapter for route owners that bind explicit controls and container indices. */
public final class AndroidViewNavigationAdapter implements FocusController.Adapter {
    public static final class Control {
        public final View view;
        private final BooleanSupplier originalAction;

        public Control(View view, BooleanSupplier originalAction) {
            this.view = Objects.requireNonNull(view);
            this.originalAction = Objects.requireNonNull(originalAction);
        }

        private boolean isUsable() {
            return view.isAttachedToWindow() && view.isShown() && view.isEnabled() && view.isFocusable();
        }
    }

    public interface Layout {
        /** Return the current holder binding for this stable key, or null if it is unrealized. */
        Control attachedControl(NavigationGraph.Key key);

        /** The owner coordinates requestFocus with the actual container's automatic scrolling. */
        void requestFocus(Control control, FocusController.Request request);

        void materializeAtModelIndex(FocusController.Request request, Consumer<Boolean> completion);

        void positionAfterFocus(Control control, FocusController.Request request);

        void cancel(FocusController.Request request);

        void unavailable(FocusController.Request request);

        Map<String, Integer> captureScrollOffsets();
    }

    private final Layout layout;

    public AndroidViewNavigationAdapter(Layout layout) {
        this.layout = Objects.requireNonNull(layout);
    }

    @Override
    public FocusController.FocusResult tryFocus(FocusController.Request request) {
        Control control = layout.attachedControl(request.target.key);
        if (control == null || !control.view.isAttachedToWindow()) {
            return FocusController.FocusResult.NOT_REALIZED;
        }
        if (!control.isUsable()) {
            return FocusController.FocusResult.REJECTED;
        }
        if (!control.view.isFocused()) {
            layout.requestFocus(control, request);
        }
        return isCurrentFocus(control, request.target.key)
                ? FocusController.FocusResult.CONFIRMED : FocusController.FocusResult.REJECTED;
    }

    @Override
    public void materialize(FocusController.Request request, Consumer<Boolean> completion) {
        layout.materializeAtModelIndex(request, completion);
    }

    @Override
    public void position(FocusController.Request request) {
        Control control = layout.attachedControl(request.target.key);
        if (control != null && isCurrentFocus(control, request.target.key) && !request.isCancelled()) {
            layout.positionAfterFocus(control, request);
        }
    }

    @Override
    public void cancel(FocusController.Request request) {
        layout.cancel(request);
    }

    @Override
    public boolean activate(NavigationGraph.Node node) {
        Control control = layout.attachedControl(node.key);
        return control != null && control.isUsable() && control.view.isFocused()
                && control.originalAction.getAsBoolean();
    }

    @Override
    public void targetUnavailable(FocusController.Request request) {
        layout.unavailable(request);
    }

    @Override
    public Map<String, Integer> captureScrollOffsets() {
        return layout.captureScrollOffsets();
    }

    private boolean isCurrentFocus(Control control, NavigationGraph.Key key) {
        return layout.attachedControl(key) == control && control.view.isFocused();
    }
}
