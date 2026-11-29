package tv.applemusic.navigation.host;

import android.os.Handler;
import android.os.Looper;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/**
 * Port for a real Compose component's FocusRequester, onFocusChanged and original action.
 * The owner must call close from its disposal effect and report the actual focus state.
 * This class does not install Compose modifiers by itself.
 */
public final class NativeComposeControl implements RegisteredComponentAdapter.Control, AutoCloseable {
    public interface Requester {
        /** Native focus request; completion must be tied to this request, not simulated. */
        void request(FocusController.Request request, Consumer<Boolean> result);
        default void nativeFocusChanged(boolean hasFocus) {}
        default void cancel(FocusController.Request request) {}
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final RegisteredComponentAdapter adapter;
    private final RegisteredComponentAdapter.Binding binding;
    private final String route;
    private final String scope;
    private final BooleanSupplier usable;
    private final BooleanSupplier action;
    private final Requester requester;
    private boolean closed;
    private boolean focused;
    private Runnable expiry;
    private FocusController.Request pendingRequest;
    private NativeFocusBinding visual;
    private NativeFocusBinding.Item visualItem;
    private FocusPresentationGroup visualGroup;

    public NativeComposeControl(RegisteredComponentAdapter adapter, NavigationGraph.Key key,
            String route, String scope, BooleanSupplier usable, BooleanSupplier action, Requester requester) {
        this.adapter = Objects.requireNonNull(adapter);
        this.route = Objects.requireNonNull(route);
        this.scope = Objects.requireNonNull(scope);
        this.usable = Objects.requireNonNull(usable);
        this.action = Objects.requireNonNull(action);
        this.requester = Objects.requireNonNull(requester);
        binding = adapter.bind(key, this);
    }

    /** The real Compose drawing/modifier owner applies the role presentation in its state. */
    public void bindPresentation(FocusPresentationGroup group, FocusStyle.Role role,
            NativeFocusBinding.Component drawing) {
        if (closed || visual != null) throw new IllegalStateException("Control already disposed or styled");
        visualGroup = Objects.requireNonNull(group);
        Objects.requireNonNull(drawing);
        visual = new NativeFocusBinding(new NativeFocusBinding.Component() {
            @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item item) {
                FocusStyle.State state = drawing.readNativeState(item);
                return new FocusStyle.State(state.visible, state.enabled, state.focusable,
                        focused(), state.pressed, state.selected, state.active, state.busy, state.editing);
            }
            @Override public void present(FocusStyle.Presentation presentation) { drawing.present(presentation); }
            @Override public void clearPresentation() { drawing.clearPresentation(); }
        });
        visualItem = visual.bind(route, scope, binding.key.group, binding.key.item, role);
        group.bind(visualItem, (peer, active, tv, reduced) ->
                visual.present(visualItem, peer, active, tv, reduced));
        if (focused()) group.onNativeFocusChanged(visualItem, true);
    }

    public void refreshPresentation() {
        if (visualGroup != null) visualGroup.refreshItem(visualItem);
    }

    @Override public boolean usable() { return !closed && usable.getAsBoolean(); }
    @Override public boolean focused() { return !closed && focused; }

    /** Forward the actual Compose onFocusChanged state, never selected/pressed state. */
    public void onFocusChanged(boolean hasFocus) {
        focused = hasFocus;
        if (visualGroup != null) visualGroup.onNativeFocusChanged(visualItem, hasFocus);
        if (!closed) {
            requester.nativeFocusChanged(hasFocus);
            if (hasFocus) adapter.nativeFocused(binding, route, scope);
            else adapter.nativeFocusLost(binding);
        }
    }

    @Override
    public FocusController.FocusResult requestFocus(FocusController.Request request) {
        cancelExpiry();
        // Bounded failure, never a polling or retry loop. Success must be native-confirmed.
        Runnable timeout = () -> {
            if (pendingRequest != request) return;
            pendingRequest = null;
            expiry = null;
            requester.cancel(request);
            adapter.completeFocus(binding, request, false);
        };
        pendingRequest = request;
        expiry = timeout;
        handler.postDelayed(timeout, 1000L);
        requester.request(request, result -> {
            if (expiry == timeout) {
                cancelExpiry();
                if (!closed && !request.isCancelled()) {
                    adapter.completeFocus(binding, request, Boolean.TRUE.equals(result));
                }
            }
        });
        return FocusController.FocusResult.PENDING_NATIVE;
    }

    @Override public boolean invokeOriginalAction() { return action.getAsBoolean(); }

    @Override public void cancel(FocusController.Request request) {
        if (pendingRequest == request) cancelExpiry();
    }

    private void cancelExpiry() {
        FocusController.Request previous = pendingRequest;
        Runnable oldExpiry = expiry;
        pendingRequest = null;
        expiry = null;
        if (oldExpiry != null) handler.removeCallbacks(oldExpiry);
        if (previous != null) requester.cancel(previous);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        cancelExpiry();
        adapter.unbind(binding);
        if (visual != null) {
            visualGroup.unbind(visualItem);
            visual.detach(visualItem);
            visual = null;
            visualItem = null;
            visualGroup = null;
        }
    }
}
