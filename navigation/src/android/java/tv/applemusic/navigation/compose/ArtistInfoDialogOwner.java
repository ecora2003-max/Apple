package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.accessibility.AccessibilityManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.host.AndroidWindowNavigation;

/** Focuses the actual Compose Close action in the Artist Info dialog window. */
public final class ArtistInfoDialogOwner {
    private static final String LOG = "TVArtistInfoDialog";
    private static final String FRAGMENT = "com.apple.android.music.profiles2.ArtistInfoFragment";
    private static final int REMEMBER_GROUP = 0x4149436c;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Tag> ACTIONS = new ArrayList<>();
    private static Api pinned;

    private ArtistInfoDialogOwner() {}

    /** The dialog variant supplies its own original dismiss callback to ArtistInfo content. */
    public static void tag(Object fragment, Object dismiss, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null || dismiss == null
                || !FRAGMENT.equals(fragment.getClass().getName())) return;
        try {
            if (pinned == null) pinned = new Api(composer.getClass().getClassLoader());
            Object view = pinned.consume.invoke(composer, pinned.localView);
            Object activity = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(view instanceof View) || !(activity instanceof Activity) || !television((Activity) activity)) return;
            View surface = (View) view;
            Window dialog = dialogWindow(surface);
            if (dialog == null || dialog == ((Activity) activity).getWindow()) return;
            Tag known = find(dismiss, false);
            if (known == null || known.surface.get() != surface || known.window.get() != dialog) {
                if (known != null) ACTIONS.remove(known);
                ACTIONS.add(new Tag((Activity) activity, surface, dialog, dismiss));
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Original Artist Info dialog focus unavailable");
        }
    }

    /** The native toolbar wraps actual Close callbacks before constructing its clickable. */
    public static void wrap(Object original, Object nativeClick) {
        if (Looper.myLooper() != Looper.getMainLooper() || original == null || nativeClick == null) return;
        Tag tag = find(original, false);
        if (tag != null) tag.click = new WeakReference<>(nativeClick);
    }

    public static Object decorate(Object modifier, Object nativeClick, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || nativeClick == null) return modifier;
        Tag tag = find(nativeClick, true);
        if (tag == null || pinned == null) return modifier;
        Api api = pinned;
        boolean opened = false;
        try {
            View surface = tag.surface.get();
            if (surface == null || api.consume.invoke(composer, api.localView) != surface) return modifier;
            api.start.invoke(composer, REMEMBER_GROUP);
            opened = true;
            Object remembered = api.read.invoke(composer);
            InvocationHandler prior = remembered != null && Proxy.isProxyClass(remembered.getClass())
                    ? Proxy.getInvocationHandler(remembered) : null;
            Entry entry = prior instanceof Entry ? (Entry) prior : null;
            if (entry == null || entry.tag != tag) {
                entry = new Entry(api, tag, surface);
                api.write.invoke(composer, entry.observer);
            }
            Object request = api.requesterModifier.invoke(null, modifier, entry.requester);
            Object focus = api.focusModifier.invoke(null, request, entry.focusCallback);
            return entry.draw.modifier(focus);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Original Artist Info Close target unavailable");
            return modifier;
        } finally {
            if (opened) {
                try { api.end.invoke(composer); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    throw new IllegalStateException("Unable to close Artist Info composition group", failure);
                }
            }
        }
    }

    private static Tag find(Object action, boolean wrapped) {
        for (Iterator<Tag> it = ACTIONS.iterator(); it.hasNext();) {
            Tag tag = it.next();
            Object direct = tag.direct.get();
            if (direct == null || tag.surface.get() == null || tag.activity.get() == null) it.remove();
            else if (action == (wrapped ? tag.click.get() : direct)) return tag;
        }
        return null;
    }

    private static Window dialogWindow(View view) throws ReflectiveOperationException {
        for (View current = view; current != null;) {
            if ("S1.F".equals(current.getClass().getName())) {
                return (Window) current.getClass().getField("k").get(current);
            }
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private static boolean television(Activity activity) {
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return !activity.isFinishing() && !activity.isDestroyed()
                && (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    == Configuration.UI_MODE_TYPE_TELEVISION
                && (accessibility == null || !accessibility.isTouchExplorationEnabled());
    }

    private static final class Tag {
        final WeakReference<Activity> activity;
        final WeakReference<View> surface;
        final WeakReference<Window> window;
        final WeakReference<Object> direct;
        WeakReference<Object> click = new WeakReference<>(null);

        Tag(Activity activity, View surface, Window window, Object direct) {
            this.activity = new WeakReference<>(activity);
            this.surface = new WeakReference<>(surface);
            this.window = new WeakReference<>(window);
            this.direct = new WeakReference<>(direct);
        }
    }

    private static final class Entry implements InvocationHandler, View.OnAttachStateChangeListener,
            ViewTreeObserver.OnWindowFocusChangeListener {
        final Tag tag;
        final View view;
        final Object requester, observer, focusCallback;
        final PinnedTopDraw draw;
        final Api api;
        final Runnable refresh = this::refreshFocus;
        AndroidWindowNavigation host;
        AndroidWindowNavigation.ModalToken token;
        ViewTreeObserver tree;
        boolean live, requested, focused;

        Entry(Api api, Tag tag, View view) throws ReflectiveOperationException {
            this.api = api;
            this.tag = tag;
            this.view = view;
            requester = api.requester.getConstructor().newInstance();
            draw = new PinnedTopDraw(api.draw, false);
            observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
            focusCallback = api.draw.callback(state -> {
                focused = state == api.active || state == api.captured;
                schedule();
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "ArtistInfoDialogClose";
                case "d":
                    live = true;
                    view.addOnAttachStateChangeListener(this);
                    if (view.isAttachedToWindow()) onViewAttachedToWindow(view);
                    return null;
                case "e":
                case "f":
                    live = false;
                    view.removeOnAttachStateChangeListener(this);
                    release();
                    return null;
                default: throw new IllegalStateException("Unexpected Artist Info lifecycle callback");
            }
        }

        @Override public void onViewAttachedToWindow(View attached) {
            if (!live || tree != null) return;
            Activity activity = tag.activity.get();
            Window dialog = tag.window.get();
            if (activity == null || dialog == null || !television(activity)
                    || !activity.getWindow().getDecorView().isAttachedToWindow()
                    || view.getRootView() != dialog.getDecorView()) return;
            try {
                host = AndroidWindowNavigation.forActivity(activity);
                NavigationHistory.Frame origin = host.session().regions().capture();
                token = host.pushModal(origin);
                tree = view.getViewTreeObserver();
                tree.addOnWindowFocusChangeListener(this);
                schedule();
            } catch (RuntimeException failure) {
                release();
                Log.w(LOG, "Original Artist Info dialog lifecycle unavailable");
            }
        }

        @Override public void onViewDetachedFromWindow(View detached) { release(); }
        @Override public void onWindowFocusChanged(boolean hasFocus) { schedule(); }

        private void schedule() {
            MAIN.removeCallbacks(refresh);
            if (live) MAIN.post(refresh);
        }

        private void refreshFocus() {
            Activity activity = tag.activity.get();
            boolean visible = live && activity != null && television(activity) && token != null
                    && host.isTopModal(token) && view.isAttachedToWindow() && view.hasWindowFocus()
                    && view.isShown() && !view.isInTouchMode();
            if (visible && !requested) {
                requested = true;
                try { api.request.invoke(null, requester); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    Log.w(LOG, "Original Artist Info Close focus was declined");
                }
            }
            draw.target(null, focused, visible);
        }

        private void release() {
            MAIN.removeCallbacks(refresh);
            if (tree != null && tree.isAlive()) tree.removeOnWindowFocusChangeListener(this);
            tree = null;
            requested = false;
            focused = false;
            draw.dispose();
            if (token != null) host.closeModal(token);
            token = null;
            host = null;
        }
    }

    private static final class Api {
        final Class<?> observer, requester;
        final Method start, end, read, write, consume, requesterModifier, focusModifier, request;
        final Object localView, active, captured;
        final PinnedTopDraw.Api draw;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> function = Class.forName("pi.l", false, loader);
            observer = Class.forName("z0.Z0", false, loader);
            requester = Class.forName("T0.A", false, loader);
            start = composer.getMethod("P", int.class);
            end = composer.getMethod("J");
            read = composer.getMethod("C");
            write = composer.getMethod("v", Object.class);
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, function);
            request = requester.getMethod("a", requester);
            Class<?> state = Class.forName("T0.H", false, loader);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
            Object unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            draw = new PinnedTopDraw.Api(loader, unit);
        }
    }
}
