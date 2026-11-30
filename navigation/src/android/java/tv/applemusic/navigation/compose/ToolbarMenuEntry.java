package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Places the opening focus on the stock first row of an identified, open toolbar popup. */
public final class ToolbarMenuEntry {
    private static final int GROUP = 0x2b19d414;
    private static final Map<View, Lifetime> OPENINGS = new WeakHashMap<>();

    private static final class Lifetime implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnWindowFocusChangeListener {
        final ToolbarMenuOpening opening = new ToolbarMenuOpening();

        static Lifetime of(View popup) {
            Lifetime current = OPENINGS.get(popup);
            if (current == null) {
                current = new Lifetime();
                OPENINGS.put(popup, current);
                popup.addOnAttachStateChangeListener(current);
                popup.getViewTreeObserver().addOnWindowFocusChangeListener(current);
                current.opening.windowFocus(popup.hasWindowFocus());
            }
            return current;
        }

        @Override public void onWindowFocusChanged(boolean focused) { opening.windowFocus(focused); }
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) {
            opening.finish();
            OPENINGS.remove(view);
            view.removeOnAttachStateChangeListener(this);
            ViewTreeObserver tree = view.getViewTreeObserver();
            if (tree.isAlive()) tree.removeOnWindowFocusChangeListener(this);
        }
    }

    private ToolbarMenuEntry() {}

    static final class Source {
        final WeakReference<Object> state;
        final WeakReference<List<?>> rows;
        final WeakReference<Object> supplemental;
        final boolean shared, hadList;

        private Source(Object state, List<?> rows, Object supplemental, boolean shared) {
            this.state = new WeakReference<>(state);
            this.rows = new WeakReference<>(rows);
            this.supplemental = new WeakReference<>(supplemental);
            this.shared = shared;
            this.hadList = rows != null;
        }

        static Source capture(Object model, Object state, boolean shared) {
            if (model == null || state == null) return null;
            try {
                if (!shared && model instanceof List) return new Source(state, (List<?>) model, null, false);
                if (!shared || !"Aa.B".equals(model.getClass().getName())) return null;
                return new Source(state, (List<?>) field(model, "a"), field(model, "b"), true);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        /** Used only for the proven page toolbar's no-list Aa.C.o branch. */
        static Source captureDefault(Object opener, Object state) {
            if (state == null) return null;
            try {
                return captures(opener, "Aa.i", state) ? new Source(state, null, null, false) : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) { return null; }
        }

        private static boolean captures(Object callback, String nativeType, Object value)
                throws ReflectiveOperationException {
            return callback != null && nativeType.equals(callback.getClass().getName())
                    && (int) field(callback, "a") == 0 && field(callback, "b") == value;
        }

        Object firstAction(Object callback, Activity activity, Object popup) throws ReflectiveOperationException {
            String name = callback.getClass().getName();
            Object openState = state.get();
            if ((int) field(callback, "a") != 0 || openState == null) return null;
            if (!shared && !hadList) {
                // Aa.U skips its model loop, then emits Aa.O(context, 0). Aa.C.b supplies
                // Aa.k(state, 0) as the dismiss callback of this exact native PopupLayout.
                return "Aa.O".equals(name) && activity != null && activity(field(callback, "b")) == activity
                        && popup != null && "S1.K".equals(popup.getClass().getName())
                        && captures(field(popup, "k"), "Aa.k", openState) ? callback : null;
            }
            List<?> list = rows.get();
            if (list == null && hadList) return null;
            Object model;
            if (shared) {
                if (!"Aa.G".equals(name) || field(callback, "b") != state.get()) return null;
                model = field(callback, "c");
            } else if ("Aa.N".equals(name)) {
                model = field(callback, "b");
            } else {
                return "Aa.O".equals(name) && list != null && list.isEmpty()
                        && activity(field(callback, "b")) == activity ? state.get() : null;
            }
            if (model == null || !"Aa.C$d".equals(model.getClass().getName())) return null;
            Object action = field(model, "e");
            return ToolbarMenuOpening.first(list, model, action, supplemental.get()) ? action : null;
        }
    }

    public static Object decorate(Object modifier, Object callback, Object composer, boolean enabled) {
        if (!enabled || callback == null) return modifier;
        String name = callback.getClass().getName();
        if (!"Aa.G".equals(name) && !"Aa.N".equals(name) && !"Aa.O".equals(name)) return modifier;
        PinnedTopComposeOwner.NativeApi api = null;
        boolean started = false;
        try {
            api = PinnedTopComposeOwner.api(composer);
            Object local = api.consume.invoke(composer, api.localView);
            if (!(local instanceof View) || !"androidx.compose.ui.platform.a".equals(local.getClass().getName())) return modifier;
            View view = (View) local;
            View popup = popup(view);
            if (popup == null) return modifier;
            View anchor = (View) field(popup, "y");
            Activity activity = activity(anchor.getContext());
            if (!television(activity)) return modifier;
            Source source = PinnedTopComposeOwner.openMenu(activity, anchor);
            if (source == null || source.firstAction(callback, activity, popup) == null) return modifier;
            api.start.invoke(composer, GROUP);
            started = true;
            Object stored = api.remembered.invoke(composer);
            InvocationHandler previous = stored != null && Proxy.isProxyClass(stored.getClass())
                    ? Proxy.getInvocationHandler(stored) : null;
            Row row = previous instanceof Row ? (Row) previous : null;
            if (row == null || row.view != view || row.state != source.state.get() || row.popup != popup
                    || row.finished && row.callback != callback && Lifetime.of(popup).opening.pending()) {
                row = new Row(api, activity, anchor, popup, view, source.state.get());
                api.remember.invoke(composer, row.observer);
            }
            row.callback = callback;
            Object requested = api.requesterModifier.invoke(null, modifier, row.requester);
            return row.positionModifier.invoke(null, requested, row.placed);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return modifier;
        } finally {
            if (started) {
                try { api.end.invoke(composer); }
                catch (ReflectiveOperationException error) { throw new IllegalStateException("Toolbar menu group", error); }
            }
        }
    }

    private static View popup(View view) {
        for (View current = view; current != null;) {
            if ("S1.K".equals(current.getClass().getName())) return current;
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private static Object field(Object receiver, String name) throws ReflectiveOperationException {
        return receiver.getClass().getField(name).get(receiver);
    }

    private static Activity activity(Object context) {
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) return null;
            context = base;
        }
        return context instanceof Activity ? (Activity) context : null;
    }

    private static boolean television(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                   != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager service = activity.getSystemService(AccessibilityManager.class);
        return service == null || !service.isTouchExplorationEnabled();
    }

    private static final class Row implements InvocationHandler, ViewTreeObserver.OnPreDrawListener, Runnable {
        final Activity activity;
        final View anchor, popup, view;
        final Object state, observer, requester, placed;
        final Method positionModifier, request, focusOwner, activeTarget, attached, parentCoordinates, clippedBounds;
        Object callback, coordinates;
        boolean remembered, posted, finished;

        Row(PinnedTopComposeOwner.NativeApi api, Activity activity, View anchor, View popup, View view, Object state)
                throws ReflectiveOperationException {
            this.activity = activity;
            this.anchor = anchor;
            this.popup = popup;
            this.view = view;
            this.state = state;
            ClassLoader loader = api.observerType.getClassLoader();
            requester = api.requesterType.getConstructor().newInstance();
            request = api.requesterType.getMethod("a", api.requesterType);
            focusOwner = view.getClass().getMethod("getFocusOwner");
            activeTarget = Class.forName("T0.s", false, loader).getMethod("f");
            positionModifier = Class.forName("m1.n0", false, loader).getMethod("a",
                    Class.forName("O0.i", false, loader), api.eventType);
            Class<?> coords = Class.forName("m1.A", false, loader);
            attached = coords.getMethod("b");
            parentCoordinates = coords.getMethod("B");
            clippedBounds = coords.getMethod("K", coords, boolean.class);
            observer = Proxy.newProxyInstance(loader, new Class<?>[]{api.observerType}, this);
            placed = Proxy.newProxyInstance(loader, new Class<?>[]{api.eventType}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) return PinnedTopComposeOwner.objectMethod(proxy, method, args);
                coordinates = args[0];
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return PinnedTopComposeOwner.objectMethod(proxy, method, args);
            switch (method.getName()) {
                case PinnedRememberObserver.REMEMBERED:
                    remembered = true;
                    Lifetime.of(popup);
                    view.getViewTreeObserver().addOnPreDrawListener(this);
                    break;
                case PinnedRememberObserver.ABANDONED:
                case PinnedRememberObserver.FORGOTTEN:
                    remembered = false;
                    stop();
                    break;
                default: throw new IllegalStateException("Unexpected toolbar menu lifecycle");
            }
            return null;
        }

        @Override public boolean onPreDraw() {
            if (remembered && !posted && !finished && view.hasWindowFocus()) {
                posted = view.post(this);
            }
            return true;
        }

        private void stop() {
            finished = true;
            view.removeCallbacks(this);
            ViewTreeObserver tree = view.getViewTreeObserver();
            if (tree.isAlive()) tree.removeOnPreDrawListener(this);
        }

        @Override public void run() {
            posted = false;
            if (!remembered || finished || !view.isAttachedToWindow() || !view.hasWindowFocus()) return;
            try {
                Source live = PinnedTopComposeOwner.openMenu(activity, anchor);
                Object firstAction = live != null && live.state.get() == state ? live.firstAction(callback, activity, popup) : null;
                if (!television(activity) || firstAction == null
                        || view.isInTouchMode() || !view.isShown() || !anchor.isAttachedToWindow()
                        || popup(view) != popup || popup.getRootView() != popup
                        || !(popup.getLayoutParams() instanceof WindowManager.LayoutParams)) {
                    stop();
                    return;
                }
                Object token = ((WindowManager.LayoutParams) popup.getLayoutParams()).token;
                if (!ToolbarMenuOpening.sameWindow(anchor, field(popup, "y"),
                        activity.getWindow().getDecorView().getApplicationWindowToken(), anchor.getApplicationWindowToken(), token)) {
                    stop();
                    return;
                }
                Object owner = focusOwner.invoke(view);
                Object active = activeTarget.invoke(owner);
                boolean hasFocusedRow = active != null && active != field(owner, "c");
                ToolbarMenuOpening opening = Lifetime.of(popup).opening;
                if (hasFocusedRow) opening.finish();
                if (!opening.pending()) {
                    stop();
                    return;
                }
                boolean placed = coordinates != null && Boolean.TRUE.equals(attached.invoke(coordinates))
                        && view.getWidth() > 0 && view.getHeight() > 0;
                if (placed && !visibleRow()) {
                    opening.finish();
                } else {
                    // U22 T0.A.a returns false when its requester vector has no attached nodes.
                    boolean ready = placed && (int) field(field(requester, "a"), "c") > 0;
                    if (opening.beginRequest(firstAction, ready)) {
                        opening.result(Boolean.TRUE.equals(request.invoke(null, requester)));
                    }
                }
                if (opening.pending()) view.postInvalidateOnAnimation();
                else stop();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                stop();
            }
        }

        private boolean visibleRow() throws ReflectiveOperationException {
            Object root = coordinates;
            for (Object parent = parentCoordinates.invoke(root); parent != null; parent = parentCoordinates.invoke(root)) {
                if (parent == root) return false;
                root = parent;
            }
            Object box = clippedBounds.invoke(root, coordinates, true);
            float left = (Float) field(box, "a"), top = (Float) field(box, "b");
            float right = (Float) field(box, "c"), bottom = (Float) field(box, "d");
            return Float.isFinite(left) && Float.isFinite(top) && Float.isFinite(right) && Float.isFinite(bottom)
                    && Math.min(right, view.getWidth()) > Math.max(left, 0)
                    && Math.min(bottom, view.getHeight()) > Math.max(top, 0);
        }
    }
}
