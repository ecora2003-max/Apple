package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;

/**
 * Pinned Compose shared-tab pilot. No coordinates, text matching, visible-element enumeration,
 * synthetic clicks or overlay. The four hooks are wired into the actual top owner iteration
 * and the native button modifier composition. The native list supplies identity and order.
 *
 * Does not implement Phase 3's side actions, content restoration or visual bubble effects.
 * Horizontal edges outside the verified row, UP/DOWN and Back stay native.
 */
public final class PinnedTopComposeOwner {
    private static final String LOG = "TVTopComposeOwner";
    private static final String ROUTE = ComposeTabRow.ROUTE;
    private static final String SCOPE = ComposeTabRow.SCOPE;
    private static final String GROUP = ComposeTabRow.GROUP;
    private static final String MENU = ComposeTabRow.MENU;
    // A separate Compose replaceable group in a stable, pinned call site.
    private static final int REMEMBER_GROUP = 0x4f1a6b31;
    private static final Map<Object, Owner> OWNERS = new WeakHashMap<>();
    // Native lambdas hold their own model. Tags must never hold a strong reference to the key.
    private static final List<TaggedAction> TAGS = new ArrayList<>();
    private static NativeApi nativeApi;

    private PinnedTopComposeOwner() {}

    /** Called after the exact List cast, prior to the native composable's iterator. */
    public static void model(Object fragment, Object tabs) {
        if (tabs != null && !(tabs instanceof List)) return;
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Owner owner = owner(fragment);
            if (owner == null) return;
            if (tabs == null) { owner.setOrder(Collections.emptyList()); return; }
            ArrayList<String> order = new ArrayList<>();
            order.add(MENU);
            for (Object tab : (List<?>) tabs) {
                String id = nativeTabId(tab);
                if (order.contains(id)) throw new IllegalStateException("Duplicate top native tab");
                order.add(id);
            }
            owner.setOrder(order);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Owner prior = OWNERS.get(fragment);
            if (prior != null) prior.fail();
            Log.w(LOG, "Native top model unavailable", error);
        }
    }

    /** Called before the exact native f1 menu button composable. */
    public static void tagMenu(Object fragment, Object originalAction) {
        try { tag(fragment, MENU, originalAction); }
        catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top menu unavailable", error);
        }
    }

    /** Called before the exact native g1 search/text button composables. */
    public static void tagTab(Object fragment, Object nativeTab, Object originalAction) {
        try { tag(fragment, nativeTabId(nativeTab), originalAction); }
        catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top tab unavailable", error);
        }
    }

    private static void tag(Object fragment, String id, Object action) throws ReflectiveOperationException {
        Owner owner = owner(fragment);
        if (owner == null || action == null) return;
        for (Iterator<TaggedAction> it = TAGS.iterator(); it.hasNext();) {
            Object candidate = it.next().action.get();
            if (candidate == null || candidate == action) it.remove();
        }
        TAGS.add(new TaggedAction(action, new Tag(owner, id)));
    }

    private static String nativeTabId(Object model) throws ReflectiveOperationException {
        Object value = model.getClass().getField("a").get(model);
        if (!(value instanceof Enum) || !"com.apple.android.music.common.B".equals(value.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected native top tab");
        }
        return "tab:" + ((Enum<?>) value).name();
    }

    private static Owner owner(Object fragment) throws ReflectiveOperationException {
        if (Looper.myLooper() != Looper.getMainLooper()) return null;
        Activity activity = activity(fragment);
        if (activity == null || !isTv(activity)) return null;
        Owner result = OWNERS.get(fragment);
        if (result == null) {
            result = new Owner(fragment);
            OWNERS.put(fragment, result);
        }
        return result;
    }

    private static Activity activity(Object fragment) throws ReflectiveOperationException {
        Object activity = fragment.getClass().getMethod("getActivity").invoke(fragment);
        return activity instanceof Activity ? (Activity) activity : null;
    }

    private static boolean isTv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /**
     * The native modifier is extended before the original clickable modifier. All non-tagged
     * buttons and all non-TV routes return the original modifier untouched. Original action and
     * enabled/selected flags are not replaced. The composed lifecycle retains the requester;
     * actual T0.H focus events confirm requests, and RememberObserver releases the binding.
     */
    public static Object decorate(Object modifier, Object originalAction, Object composer, boolean enabled) {
        if (Looper.myLooper() != Looper.getMainLooper()) return modifier;
        Tag tag = taggedAction(originalAction);
        if (tag == null) return modifier;
        NativeApi api;
        try {
            if (nativeApi == null) nativeApi = new NativeApi(composer.getClass().getClassLoader());
            api = nativeApi;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Pinned Compose API unavailable", error);
            return modifier;
        }
        boolean opened = false;
        try {
            api.start.invoke(composer, REMEMBER_GROUP);
            opened = true;
            Object remembered = api.remembered.invoke(composer);
            Entry entry = null;
            if (api.observerType.isInstance(remembered) && Proxy.isProxyClass(remembered.getClass())) {
                InvocationHandler handler = Proxy.getInvocationHandler(remembered);
                if (handler instanceof Entry) entry = (Entry) handler;
            }
            if (entry == null || entry.tag.owner != tag.owner || !entry.tag.id.equals(tag.id)) {
                entry = new Entry(tag, api, originalAction, enabled);
                api.remember.invoke(composer, entry.observer);
            } else {
                entry.action = originalAction;
                entry.enabled = enabled;
                tag.owner.reconcileLater();
            }
            Object withRequester = api.requesterModifier.invoke(null, modifier, entry.requester);
            return api.eventModifier.invoke(null, withRequester, entry.event);
        } catch (ReflectiveOperationException | RuntimeException error) {
            tag.owner.fail();
            Log.w(LOG, "Top Compose modifier attachment failed", error);
            return modifier;
        } finally {
            if (opened) {
                try { api.end.invoke(composer); }
                catch (ReflectiveOperationException | RuntimeException error) {
                    // A group must never go unclosed: native composition cannot safely continue.
                    throw new IllegalStateException("Unable to close native Compose remember group", error);
                }
            }
        }
    }

    private static final class NativeApi {
        final Class<?> observerType, eventType, requesterType;
        final Method start, remembered, remember, end, requesterModifier, eventModifier, actionInvoke;
        final Object unit, active, captured;
        NativeApi(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> action = Class.forName("pi.a", false, loader);
            observerType = Class.forName("z0.Z0", false, loader);
            eventType = Class.forName("pi.l", false, loader);
            requesterType = Class.forName("T0.A", false, loader);
            Class<?> state = Class.forName("T0.H", false, loader);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            start = composer.getMethod("P", int.class);
            remembered = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            end = composer.getMethod("J");
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requesterType);
            eventModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, eventType);
            actionInvoke = action.getMethod("invoke");
        }
    }

    private static Tag taggedAction(Object action) {
        Tag result = null;
        for (Iterator<TaggedAction> it = TAGS.iterator(); it.hasNext();) {
            TaggedAction item = it.next();
            Object candidate = item.action.get();
            if (candidate == null) it.remove();
            else if (candidate == action) result = item.tag;
        }
        return result;
    }

    private static final class TaggedAction {
        final WeakReference<Object> action;
        final Tag tag;
        TaggedAction(Object action, Tag tag) {
            this.action = new WeakReference<>(action);
            this.tag = tag;
        }
    }

    private static final class Tag {
        final Owner owner;
        final String id;
        Tag(Owner owner, String id) { this.owner = owner; this.id = id; }
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "PinnedNativeComposeTop@" + Integer.toHexString(System.identityHashCode(proxy));
            default: throw new IllegalArgumentException(method.getName());
        }
    }

    private static final class Entry implements InvocationHandler {
        final Tag tag;
        final NativeApi api;
        final Object requester, observer, event;
        Object action;
        boolean enabled, focused, attached;
        NativeComposeControl control;
        Entry(Tag tag, NativeApi api, Object action, boolean enabled) throws ReflectiveOperationException {
            this.tag = tag; this.api = api; this.action = action; this.enabled = enabled;
            requester = api.requesterType.getConstructor().newInstance();
            observer = Proxy.newProxyInstance(api.observerType.getClassLoader(), new Class<?>[]{api.observerType}, this);
            event = Proxy.newProxyInstance(api.eventType.getClassLoader(), new Class<?>[]{api.eventType},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
                        if (!"invoke".equals(method.getName()) || args == null || args.length != 1) {
                            throw new IllegalStateException("Unexpected native focus event method");
                        }
                        boolean next = args[0] == api.active || args[0] == api.captured;
                        focused = next;
                        if (control != null) control.onFocusChanged(next);
                        tag.owner.reconcileLater();
                        return api.unit;
                    });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
            // Native RememberObserver dispatch traces identify d=onRemembered,
            // e=onAbandoned and f=onForgotten on the pinned DEX.
            switch (method.getName()) {
                case "d":
                    attached = true;
                    tag.owner.add(this);
                    break;
                case "e":
                case "f":
                    attached = false;
                    tag.owner.remove(this);
                    break;
                default: throw new IllegalStateException("Unknown RememberObserver method");
            }
            return null;
        }

        boolean originalAction() {
            if (!attached || !enabled || !focused) return false;
            try { api.actionInvoke.invoke(action); return true; }
            catch (ReflectiveOperationException | RuntimeException error) {
                tag.owner.fail();
                Log.w(LOG, "Native top action failed", error);
                return false;
            }
        }

        void closeControl() {
            if (control != null) {
                control.close();
                control = null;
            }
        }
    }

    private static final class Owner {
        final WeakReference<Object> fragment;
        final Handler handler = new Handler(Looper.getMainLooper());
        final Map<String, Entry> entries = new HashMap<>();
        List<String> order = Collections.emptyList();
        Set<String> boundEnabled = Collections.emptySet();
        BoundNavigationSession session;
        BoundNavigationSession.Scope scope;
        boolean pending, failed;
        Owner(Object fragment) { this.fragment = new WeakReference<>(fragment); }

        void setOrder(List<String> next) {
            if (!order.equals(next)) {
                order = new ArrayList<>(next);
                release();
                reconcileLater();
            }
        }

        void add(Entry entry) {
            Entry old = entries.put(entry.tag.id, entry);
            if (old != null && old != entry) {
                old.closeControl();
                release();
            }
            reconcileLater();
        }

        void remove(Entry entry) {
            if (entries.remove(entry.tag.id, entry)) {
                entry.closeControl();
                release();
            }
            reconcileLater();
        }

        void fail() { failed = true; reconcileLater(); }

        void reconcileLater() {
            if (!pending) {
                pending = true;
                handler.post(() -> { pending = false; reconcile(); });
            }
        }

        void reconcile() {
            if (failed || order.isEmpty() || !entries.keySet().containsAll(order)) {
                release(); return;
            }
            Entry focused = null;
            Set<String> enabled = new HashSet<>();
            for (String id : order) {
                Entry entry = entries.get(id);
                if (!entry.attached) { release(); return; }
                if (entry.enabled) enabled.add(id);
                if (entry.focused && entry.enabled) {
                    if (focused != null) { release(); return; }
                    focused = entry;
                }
            }
            if (focused == null) { release(); return; }
            if (scope != null && session.isActive(scope) && boundEnabled.equals(enabled)) return;
            release();
            Object parent = fragment.get();
            if (parent == null) return;
            try {
                Activity activity = activity(parent);
                if (activity == null || !isTv(activity)) return;
                View decor = activity.getWindow().getDecorView();
                if (!decor.isAttachedToWindow() || !decor.hasWindowFocus()) return;
                session = AndroidWindowNavigation.forActivity(activity).session();
                if (session.hasActiveScope()) { session = null; return; }
                bind(focused, enabled);
            } catch (ReflectiveOperationException | RuntimeException error) {
                failed = true;
                release();
                Log.w(LOG, "Native row binding failed", error);
            }
        }

        void bind(Entry focused, Set<String> enabled) {
            RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer(GROUP, new RegisteredComponentAdapter.Container() {
                // All row entries are already remembered native components; no virtual materialization.
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                        Consumer<RegisteredComponentAdapter.Plan> ready) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return 0; }
            });
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            for (int i = 0; i < order.size(); i++) {
                String id = order.get(i);
                NavigationGraph.Key key = new NavigationGraph.Key(GROUP, id);
                slots.put(key, new RegisteredComponentAdapter.Slot(GROUP, i));
            }
            adapter.setModel(slots);
            for (String id : order) {
                Entry entry = entries.get(id);
                entry.control = new NativeComposeControl(adapter, new NavigationGraph.Key(GROUP, id), ROUTE, SCOPE,
                        () -> entry.attached && entry.enabled, entry::originalAction, new PinnedComposeRequester(entry.requester));
                entry.control.onFocusChanged(entry.focused);
            }
            NavigationGraph.Key current = new NavigationGraph.Key(GROUP, focused.tag.id);
            ComposeTabRow row = new ComposeTabRow(order, enabled, focused.tag.id);
            NavigationGraph graph = row.graph();
            NavigationInputTarget target = new NavigationInputTarget(session.focus(), null);
            InputRouter.Target mode = new InputRouter.Target() {
                @Override public InputRouter.Policy policy(InputRouter.Key key) {
                    // The existing native row is the only managed region in this Phase 2 pilot.
                    // All explicit exits remain native until integrated content/side owners ship.
                    return row.owns(key, session.focus().logicalFocus())
                            ? target.policy(key) : InputRouter.Policy.DELEGATE;
                }
                @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
                    target.onInput(key, gesture, repeats, heldMillis);
                }
            };
            boundEnabled = new HashSet<>(enabled);
            scope = session.enter(graph, adapter, null, mode,
                    new NavigationHistory.Frame(graph, null, current, Collections.emptyMap()));
        }

        void release() {
            if (scope != null && session != null) session.leave(scope);
            scope = null;
            session = null;
            boundEnabled = Collections.emptySet();
            for (Entry entry : entries.values()) entry.closeControl();
        }
    }
}
