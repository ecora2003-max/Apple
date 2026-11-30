package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.Configuration;
import android.os.Bundle;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.PositionController;

/** Browsing and editing native playlist text fields are separate operations. */
public final class PlaylistTitleOwner implements ViewTreeObserver.OnPreDrawListener {
    private static final String TAG = "TVPlaylistTitle";
    private static final String FRAGMENT_PACKAGE = "com.apple.android.music.collection.mediaapi.fragment.";
    private static final String DIALOG_HOST = "com.apple.android.music.collection.fragment.DialogHostFragment";
    private static final int REMEMBER = 0x5b1468a3;
    private static final long FOCUS_GRAY = 0xff57575700000000L;
    private static final long IME_TIMEOUT_MS = 1500L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, PlaylistTitleOwner> FIELDS = new IdentityHashMap<>();

    private enum FieldKind {
        TITLE("playlist-editor", "title"),
        DESCRIPTION("playlist-cover-editor", "description");

        final String route, scope, group;
        final NavigationGraph.Key key;

        FieldKind(String route, String item) {
            this.route = route;
            scope = route + ":content";
            group = route + ":metadata";
            key = new NavigationGraph.Key(group, item);
        }
    }

    private final Object fragment, callback;
    private final FieldKind kind;
    private final Activity activity;
    private final View root;
    private final PinnedLibraryApi api;
    private final Object browsingRequester, editRequester, editState, focusedState, focusEvent, editorFocusEvent, observer;
    private final PlaylistEditorDialog dialog;
    private final Object dialogReadyState;
    private final PlaylistFieldFocus focus = new PlaylistFieldFocus();
    private final Runnable timeout = this::onImeTimeout;
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private NativeComposeControl binding;
    private WindowRouteCoordinator.Handle handle;
    private ViewTreeObserver tree;
    private boolean imeSeen, editRequest, editorFocusRequested, editorRendered, enterPending, closed;

    private PlaylistTitleOwner(Object fragment, Object callback, FieldKind kind, Activity activity, View root,
            Dialog nativeDialog, PinnedLibraryApi api) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.callback = callback;
        this.kind = kind;
        this.activity = activity;
        this.root = root;
        this.api = api;
        enterPending = kind == FieldKind.TITLE;
        browsingRequester = api.requester.getConstructor().newInstance();
        editRequester = api.requester.getConstructor().newInstance();
        editState = api.makeState.invoke(null, false);
        focusedState = api.makeState.invoke(null, false);
        focusEvent = api.proxy(api.function, (proxy, method, args) -> {
            focusChanged(args[0] == api.active || args[0] == api.captured);
            return api.unit;
        });
        editorFocusEvent = api.proxy(api.function, (proxy, method, args) -> {
            editorFocusChanged(args[0] == api.active || args[0] == api.captured);
            return api.unit;
        });
        observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer},
                new Lifecycle(this));
        AndroidWindowNavigation host = AndroidWindowNavigation.forActivity(activity);
        dialog = nativeDialog == null ? null : new PlaylistEditorDialog(host, nativeDialog, root,
                this::canEndPendingEditor, () -> endEditing(true));
        dialogReadyState = dialog == null ? null : api.makeState.invoke(null, false);
        BoundNavigationSession session = dialog == null ? host.session() : dialog.session;
        regions = session.regions();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(kind.group, new RegisteredComponentAdapter.Container() {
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
        adapter.setModel(Collections.singletonMap(kind.key, new RegisteredComponentAdapter.Slot(kind.group, 0)));
    }

    /** Before the original title focus observer so it observes the editor, not the browsing target. */
    public static Object modifier(Object modifier, Object update, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || !named(update, "b9.b")) return modifier;
        try {
            if ((Integer) field(update, "a") != 2) return modifier;
            Object fragment = field(update, "b");
            if (!named(fragment, FRAGMENT_PACKAGE + "PlaylistEditFragment")) return modifier;
            return decorate(fragment, modifier, update, composer, FieldKind.TITLE, true);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist title focus unavailable", failure);
            return modifier;
        }
    }

    /** The native Cover description supplies its own text update and edit permission. */
    public static Object descriptionModifier(Object fragment, Object modifier, Object update, Object composer,
            boolean enabled) {
        if (Looper.myLooper() != Looper.getMainLooper()
                || !named(fragment, FRAGMENT_PACKAGE + "PlaylistEditCoverFragment") || !named(update, "S.u0")) {
            return modifier;
        }
        try {
            return decorate(fragment, modifier, update, composer, FieldKind.DESCRIPTION, enabled);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist description focus unavailable", failure);
            return modifier;
        }
    }

    private static Object decorate(Object fragment, Object modifier, Object update, Object composer, FieldKind kind,
            boolean enabled) throws ReflectiveOperationException {
        Object host = call(fragment, "getActivity");
        Object root = call(fragment, "getView");
        Object parent = call(fragment, "getParentFragment");
        if (!named(host, "com.apple.android.music.common.MainActivity") || !television((Activity) host)
                || !(root instanceof View)) return modifier;
        Dialog nativeDialog = null;
        if (named(parent, DIALOG_HOST)) {
            if (kind != FieldKind.TITLE || (nativeDialog = nativeDialog(fragment, parent)) == null) return modifier;
        }
        PlaylistTitleOwner existing = FIELDS.get(update);
        PinnedLibraryApi api = existing == null ? new PinnedLibraryApi(composer.getClass().getClassLoader()) : existing.api;
        api.start.invoke(composer, REMEMBER);
        try {
            Object remembered = api.remembered.invoke(composer);
            InvocationHandler lifecycle = remembered != null && Proxy.isProxyClass(remembered.getClass())
                    ? Proxy.getInvocationHandler(remembered) : null;
            PlaylistTitleOwner owner = lifecycle instanceof Lifecycle ? ((Lifecycle) lifecycle).owner : null;
            if (!enabled) {
                if (remembered != null) api.remember.invoke(composer, (Object) null);
                return modifier;
            }
            if (owner == null || owner.closed || owner.root != root || owner.callback != update
                    || owner.fragment != fragment || owner.kind != kind || !owner.matchesDialog(nativeDialog)) {
                owner = new PlaylistTitleOwner(fragment, update, kind, (Activity) host, (View) root, nativeDialog, api);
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
    }

    private boolean matchesDialog(Dialog candidate) {
        return dialog == null ? candidate == null : dialog.matches(candidate);
    }

    private static Dialog nativeDialog(Object fragment, Object parent) throws ReflectiveOperationException {
        Object tag = call(fragment, "getTag");
        Object arguments = call(parent, "getArguments");
        if (tag == null || !tag.equals(field(parent, "a")) || !(arguments instanceof Bundle)) return null;
        String childKey = (String) parent.getClass().getField("d").get(null);
        Object child = Bundle.class.getMethod("getSerializable", String.class).invoke(arguments, childKey);
        Object dialog = child == fragment.getClass() ? call(parent, "getDialog") : null;
        return dialog instanceof Dialog ? (Dialog) dialog : null;
    }

    /** Preserve the edit permission supplied by the original renderer. */
    public static boolean editingEnabled(Object update, boolean enabled) {
        if (!enabled) return false;
        try {
            PlaylistTitleOwner owner = FIELDS.get(update);
            if (owner == null && named(update, "w7.o")) owner = FIELDS.get(field(update, "a"));
            if (owner == null || owner.closed || !television(owner.activity) || owner.root.isInTouchMode()) return enabled;
            if (owner.dialogReadyState != null
                    && !Boolean.TRUE.equals(owner.api.value.invoke(owner.dialogReadyState))) return enabled;
            boolean editing = Boolean.TRUE.equals(owner.api.value.invoke(owner.editState));
            owner.editorRendered = editing;
            return editing;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist input state unavailable", failure);
            return enabled;
        }
    }

    /** The sibling indicator is in the same real Cover fragment and composition window. */
    static void coverIndicatorFocused(Object fragment, View root) {
        // Leaving a scope can synchronously dispose bindings.
        for (PlaylistTitleOwner owner : new ArrayList<>(FIELDS.values())) {
            if (owner.kind == FieldKind.DESCRIPTION && !owner.closed && owner.fragment == fragment
                    && owner.root == root && owner.handle != null) owner.regions.nativeSiblingFocused(owner.handle);
        }
    }

    /** Native Back exits pending editing first; an already visible IME stays system-owned. */
    public static boolean pendingBack(Object fragment) {
        for (PlaylistTitleOwner owner : FIELDS.values()) {
            // A dialog Back is handled before its stock cancellation can reach the child.
            if (owner.fragment == fragment && owner.dialog == null && owner.canEndPendingEditor()) {
                owner.endEditing(true);
                return true;
            }
        }
        return false;
    }

    private boolean canEndPendingEditor() {
        return focus.editing && focus.hasFocus() && root.hasWindowFocus() && hasEditingWindow() && !imeVisible();
    }

    private Object modifier(Object modifier) throws ReflectiveOperationException {
        Object next = Boolean.TRUE.equals(api.value.invoke(focusedState))
                ? api.colorBackground.invoke(null, modifier, FOCUS_GRAY, api.categoryShape) : modifier;
        next = api.requesterHook.invoke(null, next, browsingRequester);
        next = api.focusEvent.invoke(null, next, focusEvent);
        next = api.focusable.invoke(null, next, true, null);
        next = api.requesterHook.invoke(null, next, editRequester);
        return api.focusEvent.invoke(null, next, editorFocusEvent);
    }

    @Override public boolean onPreDraw() {
        if (closed) return true;
        try {
            if (!visibleRoute()) {
                endEditing(false);
                removeRegion();
                return true;
            }
            if (dialog != null) {
                boolean active = dialog.update();
                setState(dialogReadyState, dialog.installed());
                if (dialog.retired()) {
                    endEditing(false);
                    removeRegion();
                }
                if (!active) {
                    if (dialog.installed()) observeVisibleIme();
                    return true;
                }
            }
            if (root.isInTouchMode()) {
                endEditing(false);
                removeRegion();
                return true;
            }
            // Let stock focus reach the description in the mixed Cover layout before registering it.
            if (handle == null && (kind == FieldKind.TITLE || focus.browsingFocused)) bind();
            if (handle != null && enterPending && root.hasWindowFocus() && regions.requestEntry(handle)) {
                enterPending = false;
            }
            if (focus.editing && root.hasWindowFocus()) {
                if (!hasEditingWindow()) {
                    endEditing(false);
                    return true;
                }
                if (editRequest && !focus.browsingFocused) editRequest = false;
                else if (editRequest && editorRendered) {
                    editRequest = false;
                    // The first frame after the snapshot change renders the real editor enabled.
                    editorFocusRequested = requestFocus(editRequester);
                    if (!editorFocusRequested) endEditing(false);
                }
                if (!observeVisibleIme() && imeSeen) endEditing(true);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            dispose();
            Log.w(TAG, "Native playlist input lifecycle unavailable", failure);
        }
        return true;
    }

    private boolean visibleRoute() throws ReflectiveOperationException {
        return root.isAttachedToWindow() && root.isShown() && call(fragment, "getView") == root
                && Boolean.TRUE.equals(call(fragment, "isResumed")) && Boolean.TRUE.equals(call(fragment, "isVisible"))
                && television(activity);
    }

    private void bind() {
        binding = new NativeComposeControl(adapter, kind.key, kind.route, kind.scope,
                () -> !closed && root.isAttachedToWindow() && root.isShown(), this::beginEditing,
                new PinnedComposeRequester(browsingRequester));
        NavigationGraph graph = new NavigationGraph.Builder(kind.route, kind.scope)
                .group(kind.group, NavigationGraph.Layout.VERTICAL,
                        Collections.singletonList(new NavigationGraph.Node(kind.key, "text-field", true)), kind.key)
                .entryItem(kind.key).build();
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Collections.emptySet(),
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), null, Collections.emptySet(),
                Collections.singletonMap(kind.key, EnumSet.allOf(NavigationGraph.Direction.class)));
        handle = regions.registerContent(graph, adapter, kind.key, exits);
        if (focus.browsingFocused) focusChanged(true);
    }

    private boolean beginEditing() {
        if (closed || !focus.readyToEdit() || !root.hasWindowFocus() || !regions.setNativeInput(handle, true)) return false;
        if (dialog != null) dialog.invalidateBackAction();
        focus.editing = true;
        imeSeen = false;
        editRequest = true;
        editorFocusRequested = false;
        editorRendered = false;
        setState(editState, true);
        setState(focusedState, false);
        MAIN.postDelayed(timeout, IME_TIMEOUT_MS);
        return true;
    }

    private boolean requestFocus(Object requester) {
        try {
            Method request = api.requester.getMethod("a", api.requester);
            return Boolean.TRUE.equals(request.invoke(null, requester));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Native playlist focus request unavailable", failure);
            return false;
        }
    }

    private boolean imeVisible() {
        WindowInsets insets = root.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    private boolean observeVisibleIme() {
        boolean awaitingDialogIme = dialog != null && dialog.installed()
                && !root.hasWindowFocus() && editorFocusRequested;
        if (!focus.editing || !(focus.editorFocused || awaitingDialogIme) || !imeVisible()) return false;
        if (dialog != null && !imeSeen) dialog.invalidateBackAction();
        imeSeen = true;
        MAIN.removeCallbacks(timeout);
        return true;
    }

    private void onImeTimeout() {
        // IME insets can arrive while the same real dialog temporarily loses window focus.
        if (dialog != null && dialog.installed() && observeVisibleIme()) return;
        endEditing(true);
    }

    private boolean hasEditingWindow() {
        return root.isAttachedToWindow() && root.isShown() && (dialog == null || dialog.active())
                && regions.ownsNativeInput(handle);
    }

    private void endEditing(boolean returnFocus) {
        boolean canReturn = returnFocus && root.hasWindowFocus() && !root.isInTouchMode() && hasEditingWindow();
        // Request browsing focus while the editor still owns real focus, before disabling its text input.
        if (!focus.finish(canReturn, () -> requestFocus(browsingRequester))) return;
        if (dialog != null) dialog.invalidateBackAction();
        imeSeen = false;
        editRequest = false;
        editorFocusRequested = false;
        editorRendered = false;
        MAIN.removeCallbacks(timeout);
        setState(editState, false);
        if (handle != null) regions.setNativeInput(handle, false);
    }

    private void focusChanged(boolean focused) {
        focus.browsingFocused = focused;
        invalidateUnfocusedDialogBack();
        if (binding != null) binding.onFocusChanged(focused);
        setState(focusedState, focused && !focus.editing && !root.isInTouchMode());
        if (handle != null) {
            if (focused) regions.focused(handle, kind.key);
            else regions.reconcile();
        }
    }

    private void editorFocusChanged(boolean focused) {
        focus.editorFocused = focused;
        invalidateUnfocusedDialogBack();
    }

    private void invalidateUnfocusedDialogBack() {
        if (dialog != null && !focus.hasFocus()) dialog.invalidateBackAction();
    }

    private void setState(Object state, boolean next) {
        try {
            if (!Boolean.valueOf(next).equals(api.value.invoke(state))) api.setValue.invoke(state, next);
        } catch (ReflectiveOperationException failure) {
            Log.w(TAG, "Native playlist input state unavailable", failure);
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
        endEditing(false);
        closed = true;
        FIELDS.remove(callback, this);
        if (tree != null && tree.isAlive()) tree.removeOnPreDrawListener(this);
        removeRegion();
        if (dialog != null) dialog.close();
    }

    private static final class Lifecycle implements InvocationHandler {
        final PlaylistTitleOwner owner;

        Lifecycle(PlaylistTitleOwner owner) { this.owner = owner; }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case REMEMBERED:
                    if (!owner.closed) {
                        owner.tree = owner.root.getViewTreeObserver();
                        owner.tree.addOnPreDrawListener(owner);
                    }
                    return null;
                case FORGOTTEN:
                case ABANDONED:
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
