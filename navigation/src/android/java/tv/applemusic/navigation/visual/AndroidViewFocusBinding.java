package tv.applemusic.navigation.visual;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewTreeObserver;

import java.util.Objects;

import tv.applemusic.navigation.visual.NativeFocusBinding.Item;

/** Binds policy to an actual Android View that the route adapter has identified. */
public final class AndroidViewFocusBinding implements NativeFocusBinding.Component,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalFocusChangeListener {
    public interface Model {
        /** A recycled holder can retain its raw View focus after its model identity changes. */
        default boolean isCurrent(Item item) { return true; }

        Flags read(Item item);

        /** Update the route's confirmed native binding and refresh the affected visual group. */
        void onNativeFocusChanged(Item item, boolean focused);
    }

    public static final class Flags {
        public final boolean selected;
        public final boolean active;
        public final boolean busy;
        public final boolean editing;

        public Flags(boolean selected, boolean active, boolean busy, boolean editing) {
            this.selected = selected;
            this.active = active;
            this.busy = busy;
            this.editing = editing;
        }
    }

    public interface Drawing {
        /** Draw in the owning component using its native drawable states and content layers. */
        void present(FocusStyle.Presentation presentation);

        void clear();
    }

    private final View component;
    private final Model model;
    private final Drawing drawing;
    private final ContentScale scale;
    private final NativeFocusBinding policy;
    private Item item;
    private boolean attached;
    private boolean confirmed;
    private boolean presented;
    private ViewTreeObserver observer;

    /**
     * Scale content must be a drawing layer whose scale is owned by this binding until unbound.
     * Supply it for scale-based focus roles. The native focus target itself is never replaced.
     * All methods are called from the View's UI thread.
     */
    public AndroidViewFocusBinding(View component, View scaleContent, Model model, Drawing drawing) {
        this.component = Objects.requireNonNull(component, "component");
        this.model = Objects.requireNonNull(model, "model");
        this.drawing = Objects.requireNonNull(drawing, "drawing");
        this.scale = scaleContent == null ? null : new ContentScale(scaleContent);
        this.policy = new NativeFocusBinding(this);
    }

    public Item bind(String routeId, String scopeId, String groupId, String itemId,
            FocusStyle.Role role) {
        if (role.scales() && scale == null) {
            throw new IllegalStateException("This focus role requires a native scale layer");
        }
        Item previous = item;
        Item next = policy.bind(routeId, scopeId, groupId, itemId, role);
        item = next;
        if (previous == null) {
            component.addOnAttachStateChangeListener(this);
            if (component.isAttachedToWindow()) {
                onViewAttachedToWindow(component);
            }
        } else if (!next.sameGroup(previous) || !next.itemId.equals(previous.itemId)) {
            // A RecyclerView can retain framework focus on a reused View. The new item owns it
            // only after a native focus callback or explicit confirmation by the route adapter.
            setConfirmed(previous, false);
        } else if (confirmed) {
            if (ownsNativeFocus(next)) {
                model.onNativeFocusChanged(next, true);
            } else {
                setConfirmed(previous, false);
            }
        }
        return next;
    }

    public void unbind(Item expected) {
        if (item == null || item != expected) {
            return;
        }
        item = null;
        attached = false;
        stopObserving();
        component.removeOnAttachStateChangeListener(this);
        policy.detach(expected);
        setConfirmed(expected, false);
    }

    private boolean ownsNativeFocus(Item expected) {
        return component.isFocused() && model.isCurrent(expected);
    }

    /** Check a focused View after the route adapter resolved the intended live item. */
    public boolean confirmNativeFocus(Item expected) {
        if (item == null || item != expected || !attached || !ownsNativeFocus(expected)) {
            return false;
        }
        setConfirmed(item, true);
        return true;
    }

    public boolean refresh(Item expected, Item focusedSibling, boolean activeScope,
            boolean tvAppearance, boolean reduceMotion) {
        if (!attached || expected != item) return false;
        if (!model.isCurrent(expected)) {
            clearPresentation();
            setConfirmed(expected, false);
            return false;
        }
        return policy.present(expected, focusedSibling, activeScope, tvAppearance,
                reduceMotion || !ValueAnimator.areAnimatorsEnabled());
    }

    @Override
    public FocusStyle.State readNativeState(Item item) {
        Flags flags = Objects.requireNonNull(model.read(item), "model flags");
        return new FocusStyle.State(attached && component.isShown(), component.isEnabled(),
                component.isFocusable(), confirmed && ownsNativeFocus(item), component.isPressed(),
                flags.selected, flags.active, flags.busy, flags.editing);
    }

    @Override
    public void present(FocusStyle.Presentation presentation) {
        presented = true;
        drawing.present(presentation);
        if (scale != null) {
            scale.present(presentation.visualScale, presentation.scaleDurationMs);
        }
    }

    @Override
    public void clearPresentation() {
        if (!presented) return;
        presented = false;
        if (scale != null) {
            scale.clear();
        }
        drawing.clear();
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        if (view != component || item == null || attached) {
            return;
        }
        attached = true;
        observer = component.getViewTreeObserver();
        observer.addOnGlobalFocusChangeListener(this);
        setConfirmed(item, ownsNativeFocus(item));
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        if (view != component || !attached) {
            return;
        }
        attached = false;
        stopObserving();
        clearPresentation();
        setConfirmed(item, false);
    }

    @Override
    public void onGlobalFocusChanged(View previous, View next) {
        if (attached && (previous == component || next == component)) {
            setConfirmed(item, next == component && ownsNativeFocus(item));
        }
    }

    private void stopObserving() {
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
        }
        observer = null;
    }

    private void setConfirmed(Item item, boolean focused) {
        if (confirmed != focused) {
            confirmed = focused;
            model.onNativeFocusChanged(item, focused);
        }
    }

    private static final class ContentScale {
        private final View content;
        private ValueAnimator animation;
        private float originalX;
        private float originalY;
        private float factor = 1;
        private float target = 1;

        private ContentScale(View content) {
            this.content = content;
        }

        private void present(double scale, int durationMs) {
            float next = (float) scale;
            if (next == target && (durationMs > 0 || next == factor)) {
                return;
            }
            if (factor == 1 && target == 1) {
                originalX = content.getScaleX();
                originalY = content.getScaleY();
            }
            cancelAnimation();
            target = next;
            if (durationMs == 0 || factor == target) {
                apply(next);
                return;
            }
            ValueAnimator nextAnimation = ValueAnimator.ofFloat(factor, target);
            nextAnimation.setDuration(durationMs);
            nextAnimation.addUpdateListener(animator -> {
                if (animation == animator) {
                    apply((float) animator.getAnimatedValue());
                }
            });
            nextAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animator) {
                    if (animation == animator) {
                        animation = null;
                        apply(target);
                    }
                }
            });
            animation = nextAnimation;
            animation.start();
        }

        private void apply(float next) {
            factor = next;
            content.setScaleX(originalX * factor);
            content.setScaleY(originalY * factor);
        }

        private void clear() {
            cancelAnimation();
            if (factor != 1 || target != 1) {
                apply(1);
                target = 1;
            }
        }

        private void cancelAnimation() {
            if (animation != null) {
                ValueAnimator current = animation;
                animation = null;
                current.cancel();
            }
        }
    }
}
