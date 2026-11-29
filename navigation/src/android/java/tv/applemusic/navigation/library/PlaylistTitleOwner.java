package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.PositionController;

/** Browsing and editing the native PlaylistEditFragment title field are separate operations. */
public final class PlaylistTitleOwner implements ViewTreeObserver.OnPreDrawListener {
    private static final String TAG = "TVPlaylistTitle";
    private static final String FRAGMENT = "com.apple.android.music.collection.mediaapi.fragment.PlaylistEditFragment";
    private static final String ROUTE = "playlist-editor";
    private static final String SCOPE = ROUTE + ":content";
    private static final String GROUP = ROUTE + ":metadata";
    private static final NavigationGraph.Key TITLE = new NavigationGraph.Key(GROUP, "title");
    private static final int REMEMBER = 0x5b1468a3;
    private static final long FOCUS_GRAY = 0xff57575700000000L;
    private static final long IME_TIMEOUT_MS = 1500L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, PlaylistTitleOwner> FIELDS = new IdentityHashMap<>();

    private final Object fragment, callback;
    private final Activity activity;
    private final View root;
    private final PinnedLibraryApi api;
    private final Object browsingRequester, editRequester, editState, focusedState, focusEvent, observer;
    private final Runnable timeout = this::endEditing;
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private NativeComposeControl binding;
    private WindowRouteCoordinator.Handle handle;
    private ViewTreeObserver tree;
    private boolean browsingFocus, editing, imeSeen, editRequest, editorRendered, enterPending = true, closed;

    private PlaylistTitleOwner(Object fragment, Object callback, Activity activity, View root, PinnedLibraryApi api)
            throws ReflectiveOperationException {
        this.fragment = fragment;
        this.callback = callback;
        this.activity = activity;
        this.root = root;
        this.api = api;
        browsingRequester = api.requester.getConstructor().newInstance();
        editRequester = api.requester.getConstructor().newInstance();
        editState = api.makeState.invoke(null, false);
        focusedState = api.makeState.invoke(null, false);
        focusEvent = api.proxy(api.function, (proxy, method, args) -> {
            focusChanged(args[0] == api.active || args[0] == api.captured);
            return api.unit;
        });
        observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer},
                new Lifecycle(this));
        AndroidWindowNavigation host = AndroidWindowNavigation.forActivity(activity);
        regions = host.session().regions();
        adapter = new RegisteredComponentAdapter(host.session().focus(), new PositionController());
        adapter.registerContainer(GROUP, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                // Focus remains in the actual native form, which brings the target into view.
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
            }
            @Override public int offset() { return 0; }
        });
        adapter.setModel(Collections.singletonMap(TITLE, new RegisteredComponentAdapter.Slot(GROUP, 0)));
    }

    /** Before the original title focus observer so it observes the editor, not the browsing target. */
    public static Object modifier(Object modifier, Object update, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || !named(update, "b9.b")) return modifier;
        try {
            if ((Integer) field(update, "a") != 2) return modifier;
            Object fragment = field(update, "b");
            if (!named(fragment, FRAGMENT)) return modifier;
            Object host = call(fragment, "getActivity");
            Object root = call(fragment, "getView");
            Object parent = call(fragment, "getParentFragment");
            // The in-activity navigation route supplies the patched activity dispatch.
            if (!named(host, "com.apple.android.music.common.MainActivity") || !television((Activity) host)
                    || !(root instanceof View) || named(parent,
                            "com.apple.android.music.collection.fragment.DialogHostFragment")) return modifier;
            PlaylistTitleOwner existing = FIELDS.get(update);
            PinnedLibraryApi api = existing == null ? new PinnedLibraryApi(composer.getClass().getClassLoader()) : existing.api;
            api.start.invoke(composer, REMEMBER);
            try {
                Object remembered = api.remembered.invoke(composer);
                InvocationHandler lifecycle = remembered != null && Proxy.isProxyClass(remembered.getClass())
                        ? Proxy.getInvocationHandler(remembered) : null;
                PlaylistTitleOwner owner = lifecycle instanceof Lifecycle ? ((Lifecycle) lifecycle).owner : null;
                if (owner == null || owner.closed || owner.root != root || owner.callback != update) {
                    owner = new PlaylistTitleOwner(fragment, update, (Activity) host, (View) root, api);
                    api.remember.invoke(composer, owner.observer);
                    FIELDS.put(update, owner);
                }
                try { return owner.modifier(modifier); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    owner.dispose();
                    throw failure;
                }
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist title focus unavailable", failure);
            return modifier;
        }
    }

    /** Guard only the stock title input, keeping the disabled state from its original renderer. */
    public static boolean editingEnabled(Object update, boolean enabled) {
        if (!enabled || !named(update, "w7.o")) return enabled;
        try {
            PlaylistTitleOwner owner = FIELDS.get(field(update, "a"));
            if (owner == null || owner.closed || !television(owner.activity) || owner.root.isInTouchMode()) return enabled;
            boolean editing = Boolean.TRUE.equals(owner.api.value.invoke(owner.editState));
            owner.editorRendered = editing;
            return editing;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist title input state unavailable", failure);
            return enabled;
        }
    }

    /** Native Back exits pending editing first; an already visible IME stays system-owned. */
    public static boolean pendingBack(Object fragment) {
        for (PlaylistTitleOwner owner : FIELDS.values()) {
            if (owner.fragment == fragment && owner.editing && owner.root.hasWindowFocus() && !owner.imeVisible()) {
                owner.endEditing();
                return true;
            }
        }
        return false;
    }

    private Object modifier(Object modifier) throws ReflectiveOperationException {
        Object next = Boolean.TRUE.equals(api.value.invoke(focusedState))
                ? api.colorBackground.invoke(null, modifier, FOCUS_GRAY, api.categoryShape) : modifier;
        next = api.requesterHook.invoke(null, next, browsingRequester);
        next = api.focusEvent.invoke(null, next, focusEvent);
        next = api.focusable.invoke(null, next, true, null);
        return api.requesterHook.invoke(null, next, editRequester);
    }

    @Override public boolean onPreDraw() {
        if (closed) return true;
        try {
            if (!visibleRoute()) {
                endEditing();
                removeRegion();
                return true;
            }
            if (root.isInTouchMode()) {
                endEditing();
                removeRegion();
                return true;
            }
            if (handle == null) bind();
            if (enterPending && root.hasWindowFocus() && regions.requestEntry(handle)) enterPending = false;
            if (editing && root.hasWindowFocus()) {
                if (editRequest && !browsingFocus) editRequest = false;
                else if (editRequest && editorRendered) {
                    editRequest = false;
                    // The first frame after the snapshot change renders the real editor enabled.
                    requestEditor();
                }
                if (imeVisible()) {
                    imeSeen = true;
                    MAIN.removeCallbacks(timeout);
                } else if (imeSeen) {
                    endEditing();
                }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            dispose();
            Log.w(TAG, "Native playlist title lifecycle unavailable", failure);
        }
        return true;
    }

    private boolean visibleRoute() throws ReflectiveOperationException {
        return root.isAttachedToWindow() && root.isShown() && call(fragment, "getView") == root
                && Boolean.TRUE.equals(call(fragment, "isResumed")) && Boolean.TRUE.equals(call(fragment, "isVisible"))
                && television(activity);
    }

    private void bind() {
        binding = new NativeComposeControl(adapter, TITLE, ROUTE, SCOPE,
                () -> !closed && root.isAttachedToWindow() && root.isShown(), this::beginEditing,
                new PinnedComposeRequester(browsingRequester));
        NavigationGraph graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                .group(GROUP, NavigationGraph.Layout.VERTICAL,
                        Collections.singletonList(new NavigationGraph.Node(TITLE, "text-field", true)), TITLE)
                .entryItem(TITLE).build();
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Collections.emptySet(),
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), null, Collections.emptySet(),
                Collections.singletonMap(TITLE, EnumSet.allOf(NavigationGraph.Direction.class)));
        handle = regions.registerContent(graph, adapter, TITLE, exits);
        if (browsingFocus) focusChanged(true);
    }

    private boolean beginEditing() {
        if (closed || editing || !browsingFocus || !root.hasWindowFocus() || !regions.setNativeInput(handle, true)) return false;
        editing = true;
        imeSeen = false;
        editRequest = true;
        editorRendered = false;
        setState(editState, true);
        setState(focusedState, false);
        MAIN.postDelayed(timeout, IME_TIMEOUT_MS);
        return true;
    }

    private void requestEditor() throws ReflectiveOperationException {
        Method requester = api.requester.getMethod("a", api.requester);
        if (!Boolean.TRUE.equals(requester.invoke(null, editRequester))) endEditing();
    }

    private boolean imeVisible() {
        WindowInsets insets = root.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    private void endEditing() {
        if (!editing) return;
        editing = false;
        imeSeen = false;
        editRequest = false;
        editorRendered = false;
        MAIN.removeCallbacks(timeout);
        setState(editState, false);
        if (handle == null) return;
        regions.setNativeInput(handle, false);
        if (root.hasWindowFocus() && !root.isInTouchMode()) enterPending = true;
    }

    private void focusChanged(boolean focused) {
        browsingFocus = focused;
        if (binding != null) binding.onFocusChanged(focused);
        setState(focusedState, focused && !editing && !root.isInTouchMode());
        if (handle != null) {
            if (focused) regions.focused(handle, TITLE);
            else regions.reconcile();
        }
    }

    private void setState(Object state, boolean next) {
        try {
            if (!Boolean.valueOf(next).equals(api.value.invoke(state))) api.setValue.invoke(state, next);
        } catch (ReflectiveOperationException failure) {
            Log.w(TAG, "Native playlist title state unavailable", failure);
        }
    }

    private void removeRegion() {
        if (handle != null) regions.remove(handle);
        handle = null;
        if (binding != null) binding.close();
        binding = null;
    }

    private void dispose() {
        if (closed) return;
        endEditing();
        closed = true;
        FIELDS.remove(callback, this);
        if (tree != null && tree.isAlive()) tree.removeOnPreDrawListener(this);
        removeRegion();
    }

    private static final class Lifecycle implements InvocationHandler {
        final PlaylistTitleOwner owner;

        Lifecycle(PlaylistTitleOwner owner) { this.owner = owner; }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "f":
                    if (!owner.closed) {
                        owner.tree = owner.root.getViewTreeObserver();
                        owner.tree.addOnPreDrawListener(owner);
                    }
                    return null;
                case "d":
                case "e":
                    owner.dispose();
                    return null;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: return null;
            }
        }
    }

    private static boolean named(Object value, String type) {
        return value != null && type.equals(value.getClass().getName());
    }

    private static boolean television(Activity activity) {
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return !activity.isDestroyed() && !activity.isFinishing()
                && (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                   == Configuration.UI_MODE_TYPE_TELEVISION
                && (accessibility == null || !accessibility.isTouchExplorationEnabled());
    }
}
