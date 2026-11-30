package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.Map;

import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.input.InputRouter;

/** Adds indexed D-pad edges to the existing clickable nodes of the Cover pager indicator row. */
public final class PlaylistCoverIndicators {
    private static final String PACKAGE = "com.apple.android.music.collection.mediaapi.fragment.";
    private static final String TAG = "TVPlaylistCovers";
    private static final int SLOT = 0x1b4d5b09;
    private static final long FOCUS_GRAY = 0xff57575700000000L;
    private static final Map<View, Map<Object, CoverIndicatorRow>> ROWS = new IdentityHashMap<>();

    private PlaylistCoverIndicators() {}

    public static Object modifier(Object fragment, Object modifier, Object callback, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null || callback == null
                || !(PACKAGE + "PlaylistEditCoverFragment").equals(fragment.getClass().getName())
                || !(PACKAGE + "g0").equals(callback.getClass().getName())) return modifier;
        try {
            Object root = PinnedLibraryApi.call(fragment, "getView");
            Object host = PinnedLibraryApi.call(fragment, "getActivity");
            if (!(root instanceof View) || !(host instanceof Activity)
                    || !"com.apple.android.music.common.MainActivity".equals(host.getClass().getName())
                    || !television((Activity) host)) return modifier;
            Object pager = PinnedLibraryApi.field(callback, "b");
            int index = (Integer) PinnedLibraryApi.field(callback, "c");
            if (pager == null || !"X.c".equals(pager.getClass().getName()) || index < 0) return modifier;
            Api api = Api.forLoader(composer.getClass().getClassLoader());
            api.compose.start.invoke(composer, SLOT);
            try {
                boolean rtl = api.readLocal.invoke(composer, api.directionLocal) == api.rtl;
                Object remembered = api.compose.remembered.invoke(composer);
                InvocationHandler observer = remembered != null && Proxy.isProxyClass(remembered.getClass())
                        ? Proxy.getInvocationHandler(remembered) : null;
                Item item = observer instanceof Item ? (Item) observer : null;
                if (item == null || item.closed || item.fragment != fragment || item.root != root
                        || item.pager != pager || item.index != index || item.rtl != rtl) {
                    item = new Item(api, fragment, (Activity) host, (View) root, pager, index, rtl);
                    api.compose.remember.invoke(composer, Proxy.newProxyInstance(api.compose.observer.getClassLoader(),
                            new Class<?>[]{api.compose.observer}, item));
                }
                return item.decorate(modifier);
            } finally {
                api.compose.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            Log.w(TAG, "Cover indicator modifier unavailable", unavailable);
            return modifier;
        }
    }

    private static boolean television(Activity activity) {
        AccessibilityManager services = activity.getSystemService(AccessibilityManager.class);
        return !activity.isFinishing() && !activity.isDestroyed()
                && (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION
                && (services == null || !services.isTouchExplorationEnabled());
    }

    private static final class Api {
        private static Api instance;
        final PinnedLibraryApi compose;
        final Method previewKey, request, pages, readLocal;
        final Field event;
        final Object circle, directionLocal, rtl;

        private Api(ClassLoader loader) throws ReflectiveOperationException {
            compose = new PinnedLibraryApi(loader);
            previewKey = compose.type("g1.e").getMethod("b", compose.type("O0.i"), compose.function);
            event = compose.type("g1.b").getField("a");
            request = compose.requester.getMethod("a", compose.requester);
            pages = compose.type("X.c").getMethod("o");
            circle = compose.type("a0.h").getField("a").get(null);
            readLocal = compose.type("z0.m").getMethod("A", compose.type("z0.z"));
            directionLocal = compose.type("p1.q0").getField("n").get(null);
            rtl = compose.type("O1.n").getField("Rtl").get(null);
        }

        static Api forLoader(ClassLoader loader) throws ReflectiveOperationException {
            if (instance == null || instance.compose.observer.getClassLoader() != loader) instance = new Api(loader);
            return instance;
        }
    }

    private static final class Item implements CoverIndicatorRow.Indicator, InvocationHandler,
            ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnPreDrawListener {
        final Api api;
        final Object fragment, pager, requester, focus, observe, key, scale;
        final Activity activity;
        final View root;
        final int index;
        final boolean rtl;
        CoverIndicatorRow row;
        ViewTreeObserver tree;
        boolean checkFocus;
        boolean active, closed;

        Item(Api api, Object fragment, Activity activity, View root, Object pager, int index, boolean rtl)
                throws ReflectiveOperationException {
            this.api = api;
            this.fragment = fragment;
            this.activity = activity;
            this.root = root;
            this.pager = pager;
            this.index = index;
            this.rtl = rtl;
            requester = api.compose.requester.getConstructor().newInstance();
            focus = api.compose.makeState.invoke(null, false);
            observe = api.compose.proxy(api.compose.function, (proxy, method, args) -> {
                active = args[0] == api.compose.active || args[0] == api.compose.captured;
                api.compose.setValue.invoke(focus, focused());
                if (row != null) {
                    row.focusChanged(index, this, active);
                    if (active && sameWindow()) AndroidWindowNavigation.forActivity(activity).session().regions().reconcile();
                    scheduleFocusCheck();
                }
                return api.compose.unit;
            });
            scale = api.compose.proxy(api.compose.function, (proxy, method, args) -> {
                api.compose.scaleX.invoke(args[0], 1.07f);
                api.compose.scaleY.invoke(args[0], 1.07f);
                return api.compose.unit;
            });
            key = api.compose.proxy(api.compose.function, (proxy, method, args) -> dispatch(api.event.get(args[0])));
        }

        Object decorate(Object modifier) throws ReflectiveOperationException {
            Object next = modifier;
            if (Boolean.TRUE.equals(api.compose.value.invoke(focus))) {
                // The selected dot can be opaque; scale the native drawing as well as its gray background.
                next = api.compose.graphics.invoke(null, next, scale);
                next = api.compose.colorBackground.invoke(null, next, FOCUS_GRAY, api.circle);
            }
            next = api.compose.requesterHook.invoke(null, next, requester);
            next = api.compose.focusEvent.invoke(null, next, observe);
            return api.previewKey.invoke(null, next, key);
        }

        private boolean dispatch(Object value) {
            if (!(value instanceof KeyEvent) || row == null || !focused()) return false;
            KeyEvent event = (KeyEvent) value;
            InputRouter.Key direction;
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT: direction = InputRouter.Key.LEFT; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: direction = InputRouter.Key.RIGHT; break;
                default: return false;
            }
            InputRouter.Phase phase;
            if (event.getAction() == KeyEvent.ACTION_UP) phase = InputRouter.Phase.UP;
            else if (event.getAction() == KeyEvent.ACTION_DOWN) {
                phase = event.getRepeatCount() == 0 ? InputRouter.Phase.DOWN : InputRouter.Phase.REPEAT;
            } else return false;
            try {
                if (!visibleRoute()) return false;
                int size = (Integer) api.pages.invoke(pager);
                return row.navigate(index, this, size, rtl,
                        direction, phase, event.getDownTime(), event.getEventTime());
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                Log.w(TAG, "Cover indicator movement unavailable", unavailable);
                return true;
            }
        }

        private boolean visibleRoute() throws ReflectiveOperationException {
            return PinnedLibraryApi.call(fragment, "getView") == root
                    && Boolean.TRUE.equals(PinnedLibraryApi.call(fragment, "isVisible"))
                    && Boolean.TRUE.equals(PinnedLibraryApi.call(fragment, "isResumed"));
        }

        private boolean sameWindow() {
            return root.isAttachedToWindow() && root.getWindowToken() != null
                    && root.getWindowToken() == activity.getWindow().getDecorView().getWindowToken();
        }

        @Override public void onWindowFocusChanged(boolean hasFocus) {
            if (!hasFocus && row != null) row.cancelInput();
            try {
                // Compose can retain component focus underneath a separate Android window.
                api.compose.setValue.invoke(focus, hasFocus && focused());
            } catch (ReflectiveOperationException unavailable) {
                Log.w(TAG, "Cover indicator window focus unavailable", unavailable);
            }
            if (hasFocus && active) scheduleFocusCheck();
        }

        private void scheduleFocusCheck() {
            if (tree != null && tree.isAlive() && !checkFocus) {
                checkFocus = true;
                tree.addOnPreDrawListener(this);
            }
        }

        @Override public boolean onPreDraw() {
            if (checkFocus && tree != null && tree.isAlive()) tree.removeOnPreDrawListener(this);
            checkFocus = false;
            if (row != null) {
                row.reconcileFocus();
                if (focused()) {
                    try {
                        if (visibleRoute()) PlaylistTitleOwner.coverIndicatorFocused(fragment, root);
                    } catch (ReflectiveOperationException unavailable) {
                        Log.w(TAG, "Cover indicator focus reconciliation unavailable", unavailable);
                    }
                }
            }
            return true;
        }

        @Override public boolean focused() {
            return active && !closed && sameWindow() && root.isShown() && root.hasWindowFocus()
                    && !root.isInTouchMode() && television(activity);
        }

        @Override public boolean requestFocus() {
            if (row == null || closed || !sameWindow() || !root.hasWindowFocus()) return false;
            try {
                return Boolean.TRUE.equals(api.request.invoke(null, requester));
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                Log.w(TAG, "Cover indicator focus unavailable", unavailable);
                return false;
            }
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case REMEMBERED:
                    if (closed || row != null) return null;
                    row = ROWS.computeIfAbsent(root, unused -> new IdentityHashMap<>())
                            .computeIfAbsent(pager, unused -> new CoverIndicatorRow());
                    row.attach(index, this);
                    tree = root.getViewTreeObserver();
                    tree.addOnWindowFocusChangeListener(this);
                    if (active) scheduleFocusCheck();
                    return null;
                case FORGOTTEN:
                case ABANDONED:
                    closed = true;
                    if (tree != null && tree.isAlive()) {
                        tree.removeOnWindowFocusChangeListener(this);
                        if (checkFocus) tree.removeOnPreDrawListener(this);
                    }
                    tree = null;
                    if (row != null) {
                        row.detach(index, this);
                        Map<Object, CoverIndicatorRow> rows = ROWS.get(root);
                        if (row.empty() && rows != null) {
                            rows.remove(pager, row);
                            if (rows.isEmpty()) ROWS.remove(root);
                        }
                        row = null;
                    }
                    return null;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: return null;
            }
        }
    }
}
