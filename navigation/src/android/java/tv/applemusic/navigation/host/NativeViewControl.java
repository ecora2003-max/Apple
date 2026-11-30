package tv.applemusic.navigation.host;

import android.view.View;
import android.view.ViewTreeObserver;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;
import tv.applemusic.navigation.visual.NativeMediaLayers;

/** One explicitly bound View or Recycler/Epoxy holder; never replaces original click listeners. */
public final class NativeViewControl implements RegisteredComponentAdapter.Control, AutoCloseable,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalFocusChangeListener {
    private final RegisteredComponentAdapter adapter;
    private final View view;
    private final BooleanSupplier action, boundToModel;
    private final String route;
    private final String scope;
    private final RegisteredComponentAdapter.Binding binding;
    private ViewTreeObserver observer;
    private boolean closed;
    private AndroidViewFocusBinding visual;
    private NativeFocusBinding.Item visualItem;
    private FocusPresentationGroup visualGroup;

    public NativeViewControl(RegisteredComponentAdapter adapter, NavigationGraph.Key key,
            String route, String scope, View view, BooleanSupplier action) {
        this(adapter, key, route, scope, view, action, () -> true);
    }

    /** Recycled holders can retain framework focus until the owner's posted rebinding completes. */
    public NativeViewControl(RegisteredComponentAdapter adapter, NavigationGraph.Key key,
            String route, String scope, View view, BooleanSupplier action, BooleanSupplier boundToModel) {
        this.boundToModel = Objects.requireNonNull(boundToModel);
        this.adapter = Objects.requireNonNull(adapter);
        this.route = Objects.requireNonNull(route);
        this.scope = Objects.requireNonNull(scope);
        this.view = Objects.requireNonNull(view);
        this.action = Objects.requireNonNull(action);
        binding = adapter.bind(key, this);
        view.addOnAttachStateChangeListener(this);
        if (view.isAttachedToWindow()) {
            onViewAttachedToWindow(view);
        }
    }

    public View view() { return view; }

    /**
     * The actual holder supplies its native drawing layer and live selection/playback flags.
     * No overlay is created, and the original action remains independent.
     */
    public void bindPresentation(FocusPresentationGroup group, FocusStyle.Role role,
            View scaleContent, Supplier<AndroidViewFocusBinding.Flags> flags,
            AndroidViewFocusBinding.Drawing nativeDrawing, View... mediaAncestors) {
        if (closed || visual != null) throw new IllegalStateException("Control already disposed or styled");
        visualGroup = Objects.requireNonNull(group);
        Objects.requireNonNull(flags);
        visual = new AndroidViewFocusBinding(view, scaleContent, new AndroidViewFocusBinding.Model() {
            @Override public boolean isCurrent(NativeFocusBinding.Item item) {
                return ownsModel();
            }
            @Override public AndroidViewFocusBinding.Flags read(NativeFocusBinding.Item item) {
                return flags.get();
            }
            @Override public void onNativeFocusChanged(NativeFocusBinding.Item item, boolean focused) {
                group.onNativeFocusChanged(item, focused);
            }
        }, role == FocusStyle.Role.MEDIA && scaleContent != null
                ? new NativeMediaLayers(nativeDrawing, scaleContent, this::focused, mediaAncestors) : nativeDrawing);
        visualItem = visual.bind(route, scope, binding.key.group, binding.key.item, role);
        group.bind(visualItem, (peer, active, tv, reduced) ->
                visual.refresh(visualItem, peer, active, tv, reduced));
        if (visual.confirmNativeFocus(visualItem)) group.onNativeFocusChanged(visualItem, true);
    }

    public void refreshPresentation() {
        if (visualGroup != null) visualGroup.refreshItem(visualItem);
    }

    private boolean ownsModel() {
        return !closed && adapter.isCurrent(binding) && boundToModel.getAsBoolean();
    }

    @Override public boolean realized() {
        return view.isAttachedToWindow() && ownsModel();
    }

    @Override public boolean usable() {
        return view.isShown() && view.isEnabled() && view.isFocusable() && realized();
    }

    @Override public boolean focused() { return view.isFocused() && ownsModel(); }

    @Override public FocusController.FocusResult requestFocus(FocusController.Request request) {
        if (!realized()) return FocusController.FocusResult.NOT_REALIZED;
        boolean confirmed = view.requestFocus() && focused();
        if (confirmed && visual != null) visual.confirmNativeFocus(visualItem);
        return confirmed ? FocusController.FocusResult.CONFIRMED : FocusController.FocusResult.REJECTED;
    }

    @Override public boolean invokeOriginalAction() { return action.getAsBoolean(); }

    @Override public void onViewAttachedToWindow(View v) {
        if (!closed && observer == null) {
            observer = view.getViewTreeObserver();
            observer.addOnGlobalFocusChangeListener(this);
            // A recycled holder may carry focus from the previous item. Do not treat this
            // attachment as a new independently requested focus change.
        }
    }

    @Override public void onViewDetachedFromWindow(View v) {
        close();
    }

    @Override public void onGlobalFocusChanged(View previous, View next) {
        if (previous == view && next != view) adapter.nativeFocusLost(binding);
        if (next == view && view.isFocused()) {
            adapter.nativeFocused(binding, route, scope);
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        adapter.unbind(binding);
        if (visual != null) {
            visualGroup.unbind(visualItem);
            visual.unbind(visualItem);
            visual = null;
            visualItem = null;
            visualGroup = null;
        }
        view.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
        }
        observer = null;
    }
}
