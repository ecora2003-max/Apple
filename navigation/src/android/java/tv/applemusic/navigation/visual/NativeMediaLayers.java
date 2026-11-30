package tv.applemusic.navigation.visual;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Native Z at each explicitly identified media sibling boundary. No hierarchy reordering,
 * input change or overlay. Ancestors are supplied only by the actual bound card owner.
 */
public final class NativeMediaLayers implements AndroidViewFocusBinding.Drawing {
    private final AndroidViewFocusBinding.Drawing nativeDrawing;
    private final List<Layer> layers = new ArrayList<>();
    private final View content;
    private ViewTreeObserver observer;
    private final ViewTreeObserver.OnPreDrawListener preDraw;

    public NativeMediaLayers(AndroidViewFocusBinding.Drawing drawing, View content,
            BooleanSupplier confirmed, View... ancestors) {
        nativeDrawing = drawing;
        this.content = content;
        preDraw = () -> {
            if (!confirmed.getAsBoolean()) clearLayers();
            else for (Layer layer : layers) layer.raise();
            return true;
        };
        add(content);
        for (View ancestor : ancestors) {
            if (isAncestor(content, ancestor)) add(ancestor);
        }
    }

    private static boolean isAncestor(View child, View candidate) {
        if (candidate == null || candidate == child) return false;
        for (ViewParent parent = child.getParent(); parent instanceof View; parent = ((View) parent).getParent()) {
            if (parent == candidate) return true;
        }
        return false;
    }

    private void add(View view) {
        if (!(view.getParent() instanceof ViewGroup)) return;
        for (Layer layer : layers) if (layer.view == view) return;
        layers.add(new Layer(view, (ViewGroup) view.getParent()));
    }

    @Override public void present(FocusStyle.Presentation style) {
        nativeDrawing.present(style);
        if (style.visualScale > 1 && !layers.isEmpty()) {
            if (observer == null) {
                observer = content.getViewTreeObserver();
                observer.addOnPreDrawListener(preDraw);
            }
            preDraw.onPreDraw();
        } else {
            clearLayers();
        }
    }

    @Override public void clear() {
        clearLayers();
        nativeDrawing.clear();
    }

    private void clearLayers() {
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(preDraw);
        observer = null;
        for (Layer layer : layers) layer.release();
    }

    /** Only one TV-managed raised child per real native sibling parent. UI thread only. */
    private static final class Layer {
        private static final Map<ViewGroup, Layer> OWNERS = new IdentityHashMap<>();
        final View view;
        final ViewGroup parent;
        boolean owns;
        float base;
        float applied;

        Layer(View view, ViewGroup parent) {
            this.view = view;
            this.parent = parent;
        }

        void raise() {
            if (view.getParent() != parent || !view.isAttachedToWindow()) {
                release();
                return;
            }
            Layer old = OWNERS.get(parent);
            if (old != null && old != this) old.release();
            float current = view.getTranslationZ();
            if (!owns || current != applied) base = current; // Preserve an intervening native write.
            float elevation = view.getElevation();
            float maximum = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View peer = parent.getChildAt(i);
                if (peer == view) continue;
                float z = peer.getElevation() + peer.getTranslationZ();
                if (Float.isFinite(z)) maximum = Math.max(maximum, z);
            }
            if (!Float.isFinite(base) || !Float.isFinite(elevation)) return;
            float next = base;
            if (Float.isFinite(maximum) && elevation + base <= maximum) {
                float above = Math.max(maximum + 1f, Math.nextUp(maximum));
                next = Math.max(base, above - elevation);
                if (elevation + next <= maximum) next = Math.nextUp(next);
            }
            if (!Float.isFinite(next) || Float.isFinite(maximum) && elevation + next <= maximum) return;
            if (current != next) view.setTranslationZ(next);
            applied = next;
            owns = true;
            OWNERS.put(parent, this);
        }

        void release() {
            if (!owns) return;
            OWNERS.remove(parent, this);
            // A native animator or a recycled holder may have assigned its own current Z.
            if (view.getTranslationZ() == applied && applied != base) view.setTranslationZ(base);
            owns = false;
        }
    }
}
