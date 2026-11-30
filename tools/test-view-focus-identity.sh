#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
cd "$fixture"
mkdir -p android/view android/animation classes

# Only Android properties/events are doubled. The control, binding, group and adapter below are production code.
cat > android/view/ViewTreeObserver.java <<'JAVA'
package android.view;
import java.util.ArrayList;
import java.util.List;
public final class ViewTreeObserver {
    public interface OnGlobalFocusChangeListener { void onGlobalFocusChanged(View before, View after); }
    public interface OnPreDrawListener { boolean onPreDraw(); }
    private final List<OnPreDrawListener> draws = new ArrayList<>();
    public void addOnPreDrawListener(OnPreDrawListener listener) { draws.add(listener); }
    public void removeOnPreDrawListener(OnPreDrawListener listener) { draws.remove(listener); }
    public void draw() {
        for (OnPreDrawListener listener : new ArrayList<>(draws)) assert listener.onPreDraw();
    }
    public int drawCount() { return draws.size(); }
    private final List<OnGlobalFocusChangeListener> listeners = new ArrayList<>();
    private View focused;
    public void addOnGlobalFocusChangeListener(OnGlobalFocusChangeListener listener) { listeners.add(listener); }
    public void removeOnGlobalFocusChangeListener(OnGlobalFocusChangeListener listener) { listeners.remove(listener); }
    public boolean isAlive() { return true; }
    public boolean isFocused(View view) { return view == focused; }
    public int listenerCount() { return listeners.size(); }
    public void focus(View next) {
        View previous = focused;
        if (previous == next) return;
        focused = next;
        for (OnGlobalFocusChangeListener listener : new ArrayList<>(listeners))
            listener.onGlobalFocusChanged(previous, next);
    }
}
JAVA
cat > android/view/View.java <<'JAVA'
package android.view;
import java.util.ArrayList;
import java.util.List;
public class View {
    public interface OnAttachStateChangeListener {
        void onViewAttachedToWindow(View view);
        void onViewDetachedFromWindow(View view);
    }
    private final ViewTreeObserver observer;
    private final List<OnAttachStateChangeListener> attachment = new ArrayList<>();
    private boolean attached = true;
    private float scaleX, scaleY;
    public float elevation;
    private float z;
    public ViewParent parent;
    public ViewParent getParent() { return parent; }
    public float getElevation() { return elevation; }
    public float getTranslationZ() { return z; }
    public void setTranslationZ(float value) { z = value; }
    public View(ViewTreeObserver observer, float scaleX, float scaleY) {
        this.observer = observer; this.scaleX = scaleX; this.scaleY = scaleY;
    }
    public ViewTreeObserver getViewTreeObserver() { return observer; }
    public boolean isAttachedToWindow() { return attached; }
    public boolean isShown() { return attached; }
    public boolean isEnabled() { return true; }
    public boolean isFocusable() { return true; }
    public boolean isPressed() { return false; }
    public boolean isFocused() { return observer.isFocused(this); }
    public boolean requestFocus() { observer.focus(this); return isFocused(); }
    public float getScaleX() { return scaleX; }
    public float getScaleY() { return scaleY; }
    public void setScaleX(float value) { scaleX = value; }
    public void setScaleY(float value) { scaleY = value; }
    public void addOnAttachStateChangeListener(OnAttachStateChangeListener listener) { attachment.add(listener); }
    public void removeOnAttachStateChangeListener(OnAttachStateChangeListener listener) { attachment.remove(listener); }
    public void detach() {
        attached = false;
        for (OnAttachStateChangeListener listener : new ArrayList<>(attachment)) listener.onViewDetachedFromWindow(this);
    }
}
JAVA
cat > android/view/ViewParent.java <<'JAVA'
package android.view;
public interface ViewParent {}
JAVA
cat > android/view/ViewGroup.java <<'JAVA'
package android.view;
import java.util.ArrayList;
import java.util.List;
public class ViewGroup extends View implements ViewParent {
    private final List<View> children = new ArrayList<>();
    public ViewGroup(ViewTreeObserver observer) { super(observer, 1, 1); }
    public void add(View child) { children.add(child); child.parent = this; }
    public int getChildCount() { return children.size(); }
    public View getChildAt(int index) { return children.get(index); }
}
JAVA
cat > android/animation/Animator.java <<'JAVA'
package android.animation;
public class Animator {}
JAVA
cat > android/animation/AnimatorListenerAdapter.java <<'JAVA'
package android.animation;
public class AnimatorListenerAdapter { public void onAnimationEnd(Animator animation) {} }
JAVA
cat > android/animation/ValueAnimator.java <<'JAVA'
package android.animation;
public final class ValueAnimator extends Animator {
    public interface AnimatorUpdateListener { void onAnimationUpdate(ValueAnimator value); }
    public static boolean areAnimatorsEnabled() { return false; }
    public static ValueAnimator ofFloat(float... values) { throw new AssertionError("Reduced motion started animation"); }
    public void setDuration(long duration) {}
    public void addUpdateListener(AnimatorUpdateListener listener) {}
    public void addListener(AnimatorListenerAdapter listener) {}
    public void start() {}
    public void cancel() {}
    public Object getAnimatedValue() { throw new AssertionError("Unexpected animation"); }
}
JAVA
cat > ViewFocusIdentityTest.java <<'JAVA'
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import android.view.ViewGroup;

public final class ViewFocusIdentityTest {
    private static final Key CARD = new Key("shelf", "card"), PEER = new Key("shelf", "peer");
    private static final class Card implements AndroidViewFocusBinding.Drawing {
        final View view;
        final NativeViewControl control;
        final float initialX, initialY;
        boolean current;
        double brightness = 1;
        int clicks;

        Card(RegisteredComponentAdapter adapter, FocusPresentationGroup group, View view, Key key, boolean current, View... parents) {
            this.view = view;
            initialX = view.getScaleX(); initialY = view.getScaleY();
            this.current = current;
            control = new NativeViewControl(adapter, key, "album", "cards", view,
                    () -> { clicks++; return true; }, () -> this.current);
            control.bindPresentation(group, FocusStyle.Role.MEDIA, view,
                    () -> new AndroidViewFocusBinding.Flags(false, false, false, false), this, parents);
        }
        @Override public void present(FocusStyle.Presentation p) { brightness = p.contentBrightness; }
        @Override public void clear() { brightness = 1; }
        void expect(String phase, double scale, double light) {
            if (Math.abs(view.getScaleX() - initialX * scale) > .00001
                    || Math.abs(view.getScaleY() - initialY * scale) > .00001
                    || Math.abs(brightness - light) > .00001) throw new AssertionError(phase +
                    ": x=" + view.getScaleX() + ", y=" + view.getScaleY() + ", brightness=" + brightness);
        }
    }

    public static void main(String[] args) {
        RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(
                new FocusController(new NavigationHistory()), new PositionController());
        adapter.registerContainer("shelf", new RegisteredComponentAdapter.Container() {
            public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {}
            public void cancel(FocusController.Request request) {}
            public void position(RegisteredComponentAdapter.Control c, FocusController.Request r,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {}
            public int offset() { return 0; }
        });
        Map<Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        slots.put(CARD, new RegisteredComponentAdapter.Slot("shelf", 0));
        slots.put(PEER, new RegisteredComponentAdapter.Slot("shelf", 1));
        adapter.setModel(slots);
        FocusPresentationGroup group = new FocusPresentationGroup();
        group.context(true, true, true);
        ViewTreeObserver tree = new ViewTreeObserver();
        View holder = new View(tree, 1.25f, .75f);
        Card peer = new Card(adapter, group, new View(tree, .9f, 1.2f), PEER, true);

        tree.focus(holder);
        Card old = new Card(adapter, group, holder, CARD, false);
        old.expect("already focused stale holder", 1, 1);
        peer.expect("peer of stale holder", 1, 1);
        if (old.control.usable() || old.control.focused() || old.control.realized())
            throw new AssertionError("Stale holder still usable");
        tree.focus(null); tree.focus(holder);
        old.expect("unmatched gain", 1, 1);
        peer.expect("unmatched gain peer", 1, 1);

        tree.focus(null); old.current = true; tree.focus(holder);
        old.expect("confirmed original holder", 1.07, 1);
        peer.expect("confirmed peer dim", 1, .8);
        old.current = false;
        old.control.refreshPresentation();
        old.expect("identity lost while framework retains focus", 1, 1);
        peer.expect("peer restored on identity loss", 1, 1);
        old.current = true;
        old.control.refreshPresentation();
        old.expect("identity alone cannot reclaim old gain", 1, 1);
        peer.expect("peer after identity alone", 1, 1);
        tree.focus(null); tree.focus(holder);
        old.expect("fresh gain", 1.07, 1);
        peer.expect("fresh gain peer", 1, .8);

        Card replacement = new Card(adapter, group, new View(tree, 1.4f, 1.1f), CARD, true);
        old.control.refreshPresentation();
        old.expect("new binding superseded old holder", 1, 1);
        peer.expect("superseded holder cannot dim", 1, 1);
        tree.focus(replacement.view);
        replacement.expect("real replacement", 1.07, 1);
        peer.expect("real replacement peer", 1, .8);
        old.control.close();
        replacement.expect("unbinding old holder", 1.07, 1);
        if (old.clicks != 0 || replacement.clicks != 0 || peer.clicks != 0) throw new AssertionError("Unexpected OK");
        if (!replacement.control.invokeOriginalAction() || replacement.clicks != 1)
            throw new AssertionError("Original callback lost");
        tree.focus(null);
        replacement.expect("ordinary unfocus", 1, 1);
        peer.expect("ordinary peer unfocus", 1, 1);
        tree.focus(replacement.view);
        replacement.view.detach();
        replacement.expect("recycled while focused", 1, 1);
        peer.expect("peer after recycling", 1, 1);
        old.control.close(); replacement.control.close(); peer.control.close();
        if (tree.listenerCount() != 0) throw new AssertionError("Stale focus listener");
        ViewGroup root = new ViewGroup(tree), reel = new ViewGroup(tree);
        ViewGroup left = new ViewGroup(tree), right = new ViewGroup(tree);
        View bar = new View(tree, 1, 1);
        root.add(reel); root.add(bar);
        bar.elevation = 40;
        reel.add(left); reel.add(right);
        right.elevation = 7; right.setTranslationZ(2);
        View front = new View(tree, 1, 1), higherPeer = new View(tree, 1, 1);
        left.add(front); left.add(higherPeer);
        front.setTranslationZ(2);
        higherPeer.elevation = 4;
        higherPeer.setTranslationZ(3);
        Card nested = new Card(adapter, group, front, CARD, true, left, bar);
        tree.focus(front);
        tree.draw();
        assert front.getTranslationZ() == 8 : "not above peer's native Z=7";
        assert left.getTranslationZ() == 10 : "not above the next outer shelf row";
        assert reel.getTranslationZ() == 0 && bar.getTranslationZ() == 0 : "content must not cross chrome";
        higherPeer.setTranslationZ(9);
        tree.draw();
        assert front.getTranslationZ() == 14;
        // Native write during an active focus becomes the value restored when focus ends.
        front.setTranslationZ(3);
        tree.draw();
        assert front.getTranslationZ() == 14;
        tree.focus(null);
        assert front.getTranslationZ() == 3 && left.getTranslationZ() == 0;
        assert higherPeer.getTranslationZ() == 9 && right.getTranslationZ() == 2;
        tree.focus(front);
        nested.current = false;
        tree.draw(); // invalid holder must not retain a pending raised layer
        assert front.getTranslationZ() == 3 && left.getTranslationZ() == 0;
        nested.control.refreshPresentation();
        nested.control.close();
        assert tree.drawCount() == 0 && tree.listenerCount() == 0;
        System.out.println("Raw view identity, native media Z, nested sibling order, chrome boundary and restores verified.");
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -sourcepath "$root/navigation/src/main/java:$root/navigation/src/android/java:$fixture" \
    -d classes ViewFocusIdentityTest.java
java -ea -cp classes ViewFocusIdentityTest
