package tv.applemusic.navigation.settings;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.toolbar.ToolbarRegistration;

/** Native settings list rows, independent of localized labels and checked state. */
public final class SettingsListOwner implements InvocationHandler {
    private static final String TAG = "TvSettingsList";
    private static final String MODEL = "com.apple.android.music.settings2.model.b";
    private static final String DOWNLOAD_LOCATION_PAGE =
            "com.apple.android.music.settings2.fragment.DownloadLocationSettingsFragment";
    private static final String DOWNLOAD_LOCATION_MODEL =
            "com.apple.android.music.settings2.model.DownloadLocationSettingsViewModel";
    private static final String DOWNLOAD_LOCATION_VALUE = "com.apple.android.music.download.g";
    private static final String SDK_LINKED_APPS_PAGE =
            "com.apple.android.music.settings2.fragment.SDKLinkedAppsSettingsFragment";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, SettingsListOwner> OWNERS = new WeakHashMap<>();
    private static WeakReference<Object> sourcePage = new WeakReference<>(null);
    private static WeakReference<List<?>> sourceModel = new WeakReference<>(null);
    private static WeakReference<List<?>> toolbarList = new WeakReference<>(null);
    private static WeakReference<List<?>> toolbarSource = new WeakReference<>(null);
    private static long nextRoute;
    private static Api api;

    private final WeakReference<Object> page;
    private final View view;
    private final String route = "settings-list/" + ++nextRoute;
    private final String toolbar = route + "/actions";
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private final IndexedContainer indexed;
    private final LazyState lazy;
    private final Object observer;
    private final Map<Object, Key> keys = new IdentityHashMap<>();
    private final Map<Key, Object> nativeRows = new LinkedHashMap<>();
    private final Map<Key, Object> toolbarActions = new LinkedHashMap<>();
    private final Map<Key, Entry> live = new LinkedHashMap<>();
    private Map<Key, Integer> indices = Collections.emptyMap();
    private Map<Key, Integer> published = Collections.emptyMap();
    private Map<Key, Integer> barriers = Collections.emptyMap();
    private Map<Key, Integer> publishedBarriers = Collections.emptyMap();
    private List<Key> publishedToolbar = Collections.emptyList();
    private WindowRouteCoordinator.Handle handle;
    private boolean remembered, entryRequested, queued;
    private List<?> lastModel;

    private SettingsListOwner(Object page, Activity activity, View view, Object state) throws ReflectiveOperationException {
        this.page = new WeakReference<>(page);
        this.view = view;
        lazy = new LazyState(state);
        AndroidWindowNavigation navigation = AndroidWindowNavigation.forActivity(activity);
        regions = navigation.session().regions();
        adapter = new RegisteredComponentAdapter(navigation.session().focus(), new PositionController());
        indexed = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                try { lazy.jump.invoke(lazy.state, index, 0); }
                catch (ReflectiveOperationException error) { throw new IndexedContainer.NativeUnavailable(); }
            }
            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                MAIN.postDelayed(timeout, 1500L);
                return () -> MAIN.removeCallbacks(timeout);
            }
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(lazy.plan(indices.get(request.target.key), request));
            }
            @Override public int offset() { return lazy.firstIndex(); }
            @Override public void cancel(FocusController.Request request) {}
        });
        adapter.registerContainer(route, indexed);
        if (SDK_LINKED_APPS_PAGE.equals(page.getClass().getName())) {
            adapter.registerContainer(toolbar, new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                        Consumer<RegisteredComponentAdapter.Plan> ready) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, !ValueAnimator.areAnimatorsEnabled()));
                }
                @Override public int offset() { return 0; }
            });
        }
        observer = api.observer(this);
    }


    /** Marks a pinned native preference producer in the same composition turn. */
    public static void model(Object fragment, Object items) {
        if (Looper.myLooper() != Looper.getMainLooper() || !(items instanceof List)) return;
        sourcePage = new WeakReference<>(fragment);
        sourceModel = new WeakReference<>((List<?>) items);
    }

    /** The exact SDK Linked Apps model and its native ordered list of toolbar actions. */
    public static void linkedAppsToolbar(Object fragment, Object items, Object actions) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null
                || !SDK_LINKED_APPS_PAGE.equals(fragment.getClass().getName()) || sourcePage.get() != fragment
                || sourceModel.get() != items || !(items instanceof List) || !(actions instanceof List)) return;
        toolbarSource = new WeakReference<>((List<?>) items);
        toolbarList = new WeakReference<>((List<?>) actions);
    }

    /** Connect the actual remembered LazyListState to the unchanged native LazyColumn DSL. */
    public static void bind(Object builder, Object state, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || builder == null || state == null) return;
        try {
            Object value = field(builder, "c");
            Object fragment = sourceModel.get() == value ? sourcePage.get() : null;
            SettingsListOwner owner = OWNERS.get(state);
            if (fragment == null && owner != null) fragment = owner.page.get();
            if (!(value instanceof List) || fragment == null) return;
            Object activity = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(activity instanceof Activity) || !television((Activity) activity)) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(nativeView instanceof View)) return;
            api.start.invoke(composer, 0x3a53835c);
            try {
                if (owner == null || owner.page.get() != fragment || owner.view != nativeView) {
                    owner = new SettingsListOwner(fragment, (Activity) activity, (View) nativeView, state);
                    OWNERS.put(state, owner);
                    api.remember.invoke(composer, owner.observer);
                }
                owner.read(builder, (List<?>) value);
                if (toolbarSource.get() == value && SDK_LINKED_APPS_PAGE.equals(fragment.getClass().getName())) {
                    owner.readToolbar(fragment, toolbarList.get());
                }
            } finally { api.end.invoke(composer); }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native settings model unavailable", error);
        }
    }

    /** Install native focus/placement modifiers ahead of the original row control. */
    public static Object decorate(Object modifier, Object model, Object composer) {
        if (api == null || model == null || Looper.myLooper() != Looper.getMainLooper()
                || (MODEL + "$b$h").equals(model.getClass().getName())) return modifier;
        try {
            Object view = api.consume.invoke(composer, api.localView);
            for (SettingsListOwner owner : OWNERS.values()) {
                Key key = owner.keys.get(model);
                if (key != null && owner.view == view) return owner.decorateRow(modifier, model, composer, key);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native settings row unavailable", error);
        }
        return modifier;
    }

    /** Extend the actual local toolbar component only when its producer supplied this exact callback. */
    public static Object decorateToolbar(Object modifier, Object action, Object composer) {
        if (api == null || action == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            for (SettingsListOwner owner : OWNERS.values()) {
                for (Map.Entry<Key, Object> button : owner.toolbarActions.entrySet()) {
                    if (button.getValue() == action && owner.view == api.consume.invoke(composer, api.localView)) {
                        return owner.decorateRow(modifier, action, composer, button.getKey());
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native settings action unavailable", error);
        }
        return modifier;
    }

    /** Install the real slider focus modifier at the component that owns the native input. */
    public static Object decorateSlider(Object modifier, Object nativeCallback, Object composer) {
        if (api == null || nativeCallback == null || Looper.myLooper() != Looper.getMainLooper()
                || !CrossfadeDurationBinding.CALLBACK.equals(nativeCallback.getClass().getName())) return modifier;
        try {
            Object view = api.consume.invoke(composer, api.localView);
            for (SettingsListOwner owner : OWNERS.values()) {
                Key key = owner.sliderKey();
                Object model = owner.nativeRows.get(key);
                if (model != null && owner.view == view && nativeCallback.equals(field(model, "k"))) {
                    return owner.decorateRow(modifier, model, composer, key);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native Crossfade slider unavailable", error);
        }
        return modifier;
    }

    private Key sliderKey() { return new Key(route, CrossfadeDurationBinding.ID); }

    private Object decorateRow(Object modifier, Object model, Object composer, Key key)
            throws ReflectiveOperationException {
        api.start.invoke(composer, 0x3a53835d);
        try {
            Object saved = api.read.invoke(composer);
            Entry entry = null;
            if (saved != null && api.lifecycle.isInstance(saved) && Proxy.isProxyClass(saved.getClass())) {
                InvocationHandler handler = Proxy.getInvocationHandler(saved);
                if (handler instanceof Entry) entry = (Entry) handler;
            }
            if (entry == null || entry.owner != this || !entry.key.equals(key)) {
                entry = new Entry(this, key);
                api.remember.invoke(composer, entry.observer);
            }
            entry.model = model;
            Object requested = api.requesterModifier.invoke(null, modifier, entry.requester);
            Object observed = api.focusModifier.invoke(null, requested, entry.focusCallback);
            Object placed = api.placementModifier.invoke(null, observed, entry.placedCallback);
            if (Boolean.TRUE.equals(api.getState.invoke(entry.tint)) && !view.isInTouchMode()) {
                boolean editing = Boolean.TRUE.equals(api.getState.invoke(entry.editingTint));
                long color = editing ? 0xb890baf500000000L : 0x90a7a7aa00000000L;
                return api.background.invoke(null, placed, color, api.rounded);
            }
            return placed;
        } finally { api.end.invoke(composer); }
    }

    private void read(Object builder, List<?> items) throws ReflectiveOperationException {
        if (lastModel == items) return;
        Object fragment = page.get();
        boolean storage = DownloadedMusicRows.owns(fragment);
        String pageType = fragment == null ? null : fragment.getClass().getName();
        List<SettingsListOrder.Slot> groups = new ArrayList<>();
        Map<String, Object> actions = new LinkedHashMap<>();
        for (Object item : items) {
            boolean grouped = (MODEL + "$a").equals(item.getClass().getName());
            List<?> children = grouped ? (List<?>) field(item, "c") : Collections.singletonList(item);
            List<String> roles = new ArrayList<>();
            for (Object row : children) {
                String role = storage ? DownloadedMusicRows.identity(row) : role(row, pageType);
                roles.add(role);
                if (role != null) actions.put(role, row);
            }
            groups.add(new SettingsListOrder.Slot(grouped, grouped && field(item, "d") != null, roles));
        }
        Map<Key, Integer> observed = new LinkedHashMap<>();
        Map<Key, Integer> gaps = new LinkedHashMap<>();
        keys.clear();
        nativeRows.clear();
        for (SettingsListOrder.Row row : SettingsListOrder.actions(field(builder, "a") != null,
                field(builder, "b") != null, groups)) {
            Key key = new Key(route, row.identity);
            Object action = actions.get(row.identity);
            keys.put(action, key);
            nativeRows.put(key, action);
            observed.put(key, row.index);
            gaps.put(key, row.precedingBarriers);
        }
        indices = observed;
        barriers = gaps;
        lastModel = items;
        post();
    }

    private void readToolbar(Object fragment, List<?> items) throws ReflectiveOperationException {
        Map<Key, Object> next = new LinkedHashMap<>();
        if (items != null) for (Object item : items) {
            Object callback = item != null && "Aa.C$d".equals(item.getClass().getName()) ? field(item, "e") : null;
            String action = linkedToolbarRole(fragment, callback);
            if (action == null || next.putIfAbsent(new Key(toolbar, action), callback) != null) {
                next.clear();
                break;
            }
        }
        toolbarActions.clear();
        List<String> order = new ArrayList<>();
        for (Key key : next.keySet()) order.add(key.item);
        if (order.equals(Collections.singletonList("edit")) || order.equals(Collections.singletonList("cancel"))
                || order.equals(java.util.Arrays.asList("revoke", "cancel"))) toolbarActions.putAll(next);
        post();
    }

    private static String linkedToolbarRole(Object fragment, Object callback) throws ReflectiveOperationException {
        if (callback == null) return null;
        String type = callback.getClass().getName();
        if ("F7.o".equals(type) && Integer.valueOf(9).equals(field(callback, "a"))
                && field(callback, "b") == fragment) return "edit";
        if ("F7.p".equals(type) && Integer.valueOf(6).equals(field(callback, "a"))
                && field(callback, "b") == fragment) return "cancel";
        if ("com.apple.android.music.settings2.fragment.D".equals(type)
                && LinkedAppsRevokeTarget.boundTo(fragment, callback)) return "revoke";
        return null;
    }

    private static String role(Object row, String pageType) throws ReflectiveOperationException {
        String type = row.getClass().getName();
        if (!type.startsWith(MODEL + "$b$")) return null;
        Object callback;
        switch (type.charAt(type.length() - 1)) {
            case 'a': callback = bool(row, "d") ? field(row, "i") : null; break;
            case 'b': callback = bool(row, "d") ? field(row, "j") : null; break;
            case 'c':
                callback = bool(row, "d") ? field(row, "i") : null;
                if (callback != null && SDK_LINKED_APPS_PAGE.equals(pageType)) {
                    return bool(row, "g") ? linkedAppRole(callback) : null;
                }
                break;
            case 'e': callback = bool(row, "e") ? field(row, "f") : null; break;
            case 'g':
                callback = bool(row, "e") ? field(row, "g") : null;
                if (callback != null && DOWNLOAD_LOCATION_PAGE.equals(pageType)) return downloadLocationRole(callback);
                break;
            case 'i':
                if (!bool(row, "e")) return null;
                Object preference = field(row, "b");
                Object prefKey = field(preference, "a");
                Object persistedName = field(prefKey, "a");
                if (persistedName instanceof String) return type + '/' + persistedName;
                callback = field(row, "f");
                break;
            case 'd': return bool(row, "e") ? SettingsListOrder.UNBOUND_ACTION : null;
            case 'h':
                if (!bool(row, "d")) return null;
                Object slider = field(row, "k");
                return slider != null && CrossfadeDurationBinding.CALLBACK.equals(slider.getClass().getName())
                        ? CrossfadeDurationBinding.ID : SettingsListOrder.UNBOUND_ACTION;
            case 'f':
            case 'j': return null;
            default: return SettingsListOrder.UNBOUND_ACTION;
        }
        if (callback == null) return null;
        StringBuilder identity = new StringBuilder(type).append('/').append(callback.getClass().getName());
        for (Field discriminator : callback.getClass().getDeclaredFields()) {
            if (discriminator.getType() == Integer.TYPE && !java.lang.reflect.Modifier.isStatic(discriminator.getModifiers())) {
                discriminator.setAccessible(true);
                identity.append('/').append(discriminator.getInt(callback));
            }
        }
        return identity.toString();
    }

    private static String downloadLocationRole(Object callback) throws ReflectiveOperationException {
        if (!"Ra.f".equals(callback.getClass().getName()) || !Integer.valueOf(0).equals(field(callback, "a")))
            return SettingsListOrder.UNBOUND_ACTION;
        Object model = field(callback, "b");
        Object location = field(callback, "c");
        if (model == null || !DOWNLOAD_LOCATION_MODEL.equals(model.getClass().getName()) || !(location instanceof Enum)
                || !DOWNLOAD_LOCATION_VALUE.equals(((Enum<?>) location).getDeclaringClass().getName()))
            return SettingsListOrder.UNBOUND_ACTION;
        return "download-location/" + ((Enum<?>) location).name();
    }

    private static String linkedAppRole(Object callback) throws ReflectiveOperationException {
        if (!"Ra.O".equals(callback.getClass().getName()) || !Integer.valueOf(0).equals(field(callback, "a")))
            return SettingsListOrder.UNBOUND_ACTION;
        Object item = field(callback, "b");
        Object selection = field(callback, "c");
        if (item == null || !"S9.e".equals(item.getClass().getName()) || selection == null
                || !(SDK_LINKED_APPS_PAGE + "$a").equals(selection.getClass().getName()))
            return SettingsListOrder.UNBOUND_ACTION;
        Object identifier = field(item, "a");
        if (!(identifier instanceof String) || ((String) identifier).isEmpty())
            return SettingsListOrder.UNBOUND_ACTION;
        return "linked-app/" + identifier;
    }

    private void post() {
        if (queued) return;
        queued = true;
        MAIN.post(() -> {
            queued = false;
            try { reconcile(); }
            catch (ReflectiveOperationException | RuntimeException error) {
                release();
                Log.w(TAG, "Native settings region unavailable", error);
            }
        });
    }

    private void reconcile() throws ReflectiveOperationException {
        Object fragment = page.get();
        if (!remembered || fragment == null || !view.isAttachedToWindow() || !view.isShown()
                || Boolean.TRUE.equals(fragment.getClass().getMethod("isHidden").invoke(fragment))
                || !Boolean.TRUE.equals(fragment.getClass().getMethod("isResumed").invoke(fragment))) return;
        List<Key> localActions = new ArrayList<>();
        for (Key key : toolbarActions.keySet()) {
            Entry entry = live.get(key);
            if (entry == null || !entry.usable()) break;
            localActions.add(key);
        }
        if (localActions.size() != toolbarActions.size()) localActions.clear();
        if (indices.isEmpty() && localActions.isEmpty()) {
            if (handle != null) {
                entryRequested = false;
                release();
            }
            return;
        }
        if (view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) Collections.reverse(localActions);
        boolean changed = !published.equals(indices) || !publishedBarriers.equals(barriers)
                || !publishedToolbar.equals(localActions) || !regions.isRegistered(handle);
        if (changed) {
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            indices.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(route, index)));
            for (int i = 0; i < localActions.size(); i++) {
                slots.put(localActions.get(i), new RegisteredComponentAdapter.Slot(toolbar, i));
            }
            adapter.setModel(slots);
            published = indices;
            publishedBarriers = barriers;
            publishedToolbar = localActions;
        }
        for (Entry entry : live.values()) {
            if (localActions.contains(entry.key)) {
                entry.bind();
                continue;
            }
            Integer index = indices.get(entry.key);
            if (index == null || !entry.usable() || !lazy.isLaidOut(index)) {
                entry.close();
                continue;
            }
            entry.bind();
            entry.reconcileEditing();
            indexed.onItemBound(entry.key, index);
        }
        if (changed) {
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            Map<Key, EnumSet<Direction>> nativeBoundaries = new LinkedHashMap<>();
            List<Key> nativeOk = new ArrayList<>();
            for (Key key : indices.keySet()) {
                boolean slider = key.equals(sliderKey());
                nodes.add(new NavigationGraph.Node(key, slider ? "RANGE" : "PREFERENCE", true));
                if (!slider) nativeOk.add(key);
            }
            Key first = nodes.isEmpty() ? null : nodes.get(0).key;
            Key preferredAction = toolbarEntry(localActions);
            Key routeEntry = first == null ? preferredAction : first;
            NavigationGraph.Builder graph = new NavigationGraph.Builder(route, route).entryItem(routeEntry);
            boolean firstBeforeBarrier = first != null && barriers.get(first) == 0;
            if (first != null) {
                graph.group(route, NavigationGraph.Layout.EXPLICIT, nodes, first);
                if (!firstBeforeBarrier) addNativeDirection(nativeBoundaries, first, Direction.UP);
                addNativeDirection(nativeBoundaries, nodes.get(nodes.size() - 1).key, Direction.DOWN);
            }
            if (preferredAction != null) {
                List<NavigationGraph.Node> actions = new ArrayList<>();
                for (Key key : localActions) actions.add(new NavigationGraph.Node(key, "LOCAL_ACTION", true));
                ToolbarRegistration.registerLocal(graph, toolbar, actions, preferredAction,
                        firstBeforeBarrier ? NavigationGraph.Edge.to(first) : NavigationGraph.Edge.stop());
                nativeOk.addAll(localActions);
                if (firstBeforeBarrier) graph.edge(first, Direction.UP, NavigationGraph.Edge.to(preferredAction));
            }
            for (int i = 1; i < nodes.size(); i++) {
                Key upper = nodes.get(i - 1).key;
                Key lower = nodes.get(i).key;
                if (barriers.get(upper).equals(barriers.get(lower))) {
                    graph.edge(upper, Direction.DOWN, NavigationGraph.Edge.to(lower));
                    graph.edge(lower, Direction.UP, NavigationGraph.Edge.to(upper));
                } else {
                    addNativeDirection(nativeBoundaries, upper, Direction.DOWN);
                    addNativeDirection(nativeBoundaries, lower, Direction.UP);
                }
            }
            WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                    preferredAction == null && firstBeforeBarrier ? Collections.singleton(first) : localActions,
                    Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), null,
                    nativeOk, nativeBoundaries, this::allowNativeOk);
            NavigationGraph layout = graph.build();
            if (!regions.updateContent(handle, layout, routeEntry, exits))
                handle = regions.registerContent(layout, adapter, routeEntry, exits);
        }
        Key focused = adapter.nativeFocusedKey();
        if (focused != null) {
            entryRequested = true;
            regions.focused(handle, focused);
        } else if (!entryRequested && !live.isEmpty()) {
            entryRequested = regions.requestEntry(handle);
        }
    }

    private Key toolbarEntry(List<Key> actions) {
        for (Key action : actions) if ("cancel".equals(action.item)) return action;
        return actions.isEmpty() ? null : actions.get(0);
    }

    private boolean allowNativeOk(Key key) {
        if (!toolbar.equals(key.group)) return true;
        Entry entry = live.get(key);
        Object fragment = page.get();
        if (fragment == null || entry == null || !entry.focused || !entry.usable() || !view.hasWindowFocus()) return false;
        try {
            if ("revoke".equals(key.item)) {
                Object root = LinkedAppsRevokeTarget.activeRoot(fragment, entry.model);
                if (!(root instanceof View) || !view.isAttachedToWindow() || !view.isShown()) return false;
                View child = view;
                while (child != root) {
                    android.view.ViewParent parent = child.getParent();
                    if (!(parent instanceof View)) return false;
                    child = (View) parent;
                }
                return true;
            }
            return Boolean.TRUE.equals(fragment.getClass().getMethod("isResumed").invoke(fragment))
                    && !Boolean.TRUE.equals(fragment.getClass().getMethod("isHidden").invoke(fragment));
        } catch (ReflectiveOperationException mismatch) { return false; }
    }

    private static void addNativeDirection(Map<Key, EnumSet<Direction>> boundaries, Key key, Direction direction) {
        boundaries.computeIfAbsent(key, ignored -> EnumSet.noneOf(Direction.class)).add(direction);
    }

    private void release() {
        regions.remove(handle);
        handle = null;
        published = Collections.emptyMap();
        publishedBarriers = Collections.emptyMap();
        publishedToolbar = Collections.emptyList();
        for (Entry entry : live.values()) entry.close();
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "d": remembered = true; post(); return null;
            case "e":
            case "f":
                remembered = false;
                OWNERS.remove(lazy.state, this);
                MAIN.post(this::release);
                return null;
            default: return objectMethod(proxy, method, args);
        }
    }

    private static boolean television(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getField(name).get(target);
    }

    private static boolean bool(Object target, String name) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(field(target, name));
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return TAG;
            default: throw new IllegalStateException("Unknown settings lifecycle callback");
        }
    }

    private static final class Entry implements InvocationHandler {
        final SettingsListOwner owner;
        final Key key;
        final Object observer, requester, focusCallback, placedCallback, tint, editingTint;
        final NativeEditMode editMode;
        WindowRouteCoordinator.Handle editPanel;
        NativeComposeControl control;
        Object model, coordinates;
        boolean attached, focused;

        Entry(SettingsListOwner owner, Key key) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            requester = api.requester.getConstructor().newInstance();
            tint = api.newState.invoke(null, false);
            editingTint = api.newState.invoke(null, false);
            editMode = key.equals(owner.sliderKey()) ? new NativeEditMode() : null;
            observer = api.observer(this);
            focusCallback = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                api.setState.invoke(tint, focused);
                owner.post();
                return api.unit;
            });
            placedCallback = api.callback((proxy, method, args) -> {
                coordinates = args[0];
                owner.post();
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "d": attached = true; owner.live.put(key, this); owner.post(); return null;
                case "e":
                case "f":
                    attached = false;
                    owner.live.remove(key, this);
                    MAIN.post(this::close);
                    owner.post();
                    return null;
                default: return objectMethod(proxy, method, args);
            }
        }

        boolean usable() {
            if (!attached || coordinates == null) return false;
            if (owner.toolbar.equals(key.group)) {
                if (owner.toolbarActions.get(key) != model) return false;
            } else if (!Objects.equals(owner.nativeRows.get(key), model)) return false;
            try { return Boolean.TRUE.equals(api.coordinatesAttached.invoke(coordinates)); }
            catch (ReflectiveOperationException error) { return false; }
        }

        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, key, owner.route, owner.route, this::usable,
                    this::activate, new PinnedComposeRequester(requester));
            if (focused) control.onFocusChanged(true);
        }

        private boolean activate() {
            if (editMode == null || !focused || !usable() || !owner.view.hasWindowFocus()
                    || !owner.regions.ownsInput(owner.handle) || !owner.regions.canRegisterPanel()) return false;
            try {
                CrossfadeDurationBinding binding = new CrossfadeDurationBinding(owner.route, field(model, "k"),
                        field(model, "f"), () -> focused && usable() && owner.view.hasWindowFocus(), this::editing);
                if (!editMode.begin(binding, binding.rules())) return false;
                NavigationGraph graph = new NavigationGraph.Builder(owner.route + "/duration", owner.route + "/duration")
                        .group(owner.route, NavigationGraph.Layout.EXPLICIT,
                                Collections.singletonList(new NavigationGraph.Node(key, "RANGE", true)), key)
                        .entryItem(key).build();
                editPanel = owner.regions.registerPanel(graph, owner.adapter, key, editMode);
                return true;
            } catch (ReflectiveOperationException | RuntimeException error) {
                editMode.invalidate();
                Log.w(TAG, "Native Crossfade duration editing unavailable", error);
                return false;
            }
        }

        void reconcileEditing() {
            if (editMode != null) editMode.modelChanged();
        }

        private void editing(boolean active) {
            try { api.setState.invoke(editingTint, active); }
            catch (ReflectiveOperationException error) { Log.w(TAG, "Crossfade edit indication unavailable", error); }
            if (!active && editPanel != null) {
                WindowRouteCoordinator.Handle panel = editPanel;
                editPanel = null;
                owner.regions.remove(panel);
            }
        }

        void close() {
            if (editMode != null) editMode.invalidate();
            if (control != null) control.close();
            control = null;
        }
    }

    private static final class Api {
        final Class<?> requester, lifecycle, callback;
        final Method consume, start, end, read, remember, requesterModifier, focusModifier, placementModifier,
                coordinatesAttached, newState, getState, setState, background;
        final Object localView, active, captured, unit, rounded;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> focus = Class.forName("T0.H", false, loader);
            requester = Class.forName("T0.A", false, loader);
            lifecycle = Class.forName("z0.Z0", false, loader);
            callback = Class.forName("pi.l", false, loader);
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            start = composer.getMethod("P", int.class);
            end = composer.getMethod("J");
            read = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, callback);
            placementModifier = Class.forName("m1.n0", false, loader).getMethod("a", modifier, callback);
            coordinatesAttached = Class.forName("m1.A", false, loader).getMethod("b");
            newState = Class.forName("Fi.N", false, loader).getMethod("n", Object.class);
            getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
            setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
            background = Class.forName("K.v", false, loader).getMethod("b", modifier, long.class,
                    Class.forName("V0.g0", false, loader));
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            rounded = Class.forName("a0.h", false, loader).getMethod("a", float.class).invoke(null, 8f);
            active = focus.getField("Active").get(null);
            captured = focus.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
        }

        Object observer(InvocationHandler handler) {
            return Proxy.newProxyInstance(lifecycle.getClassLoader(), new Class<?>[]{lifecycle}, handler);
        }

        Object callback(InvocationHandler handler) {
            return Proxy.newProxyInstance(callback.getClassLoader(), new Class<?>[]{callback}, (proxy, method, args) ->
                    "invoke".equals(method.getName()) ? handler.invoke(proxy, method, args) : objectMethod(proxy, method, args));
        }
    }

    private static final class LazyState {
        final Object state;
        final Method jump, first, layout, visible, start, end, itemIndex, itemOffset, itemSize, consume;

        LazyState(Object state) throws ReflectiveOperationException {
            this.state = state;
            Class<?> type = state.getClass();
            ClassLoader loader = type.getClassLoader();
            Class<?> info = Class.forName("U.A", false, loader);
            Class<?> item = Class.forName("U.p", false, loader);
            jump = type.getMethod("k", int.class, int.class);
            first = type.getMethod("h");
            layout = type.getMethod("j");
            visible = info.getMethod("h");
            start = info.getMethod("i");
            end = info.getMethod("k");
            itemIndex = item.getMethod("getIndex");
            itemOffset = item.getMethod("a");
            itemSize = item.getMethod("getSize");
            consume = type.getMethod("e", float.class);
        }

        int firstIndex() {
            try { return (Integer) first.invoke(state); }
            catch (ReflectiveOperationException error) { return 0; }
        }

        private Object item(Object snapshot, int nativeIndex) throws ReflectiveOperationException {
            for (Object item : (List<?>) visible.invoke(snapshot)) {
                if ((Integer) itemIndex.invoke(item) == nativeIndex) return item;
            }
            return null;
        }

        boolean isLaidOut(int nativeIndex) throws ReflectiveOperationException {
            return item(layout.invoke(state), nativeIndex) != null;
        }

        RegisteredComponentAdapter.Plan plan(Integer nativeIndex, FocusController.Request request) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            try {
                if (nativeIndex == null || request.isCancelled()) return empty(reduced);
                Object snapshot = layout.invoke(state);
                Object target = item(snapshot, nativeIndex);
                if (target == null) return empty(reduced);
                int from = (Integer) start.invoke(snapshot);
                int to = (Integer) end.invoke(snapshot);
                int offset = (Integer) itemOffset.invoke(target);
                int size = (Integer) itemSize.invoke(target);
                if (to <= from || size < 0) return empty(reduced);
                int limit = Math.max(to - from, size);
                PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(
                        new PositionPlanner.Span(from, to), -limit, limit, 0);
                double desired = PositionPlanner.ensureVisible(axis, new PositionPlanner.Span(offset, offset + size));
                return new RegisteredComponentAdapter.Plan(null,
                        new PositionController.Placement(new Motion(request), desired), reduced);
            } catch (ReflectiveOperationException | RuntimeException error) { return empty(reduced); }
        }

        private static RegisteredComponentAdapter.Plan empty(boolean reduced) {
            return new RegisteredComponentAdapter.Plan(null, null, reduced);
        }

        private final class Motion implements PositionController.ScrollAxis {
            final FocusController.Request request;
            double offset;
            Motion(FocusController.Request request) { this.request = request; }
            @Override public double currentOffset() { return offset; }
            @Override public void moveTo(double target) {
                if (request.isCancelled()) return;
                try { offset += (Float) consume.invoke(state, (float) (target - offset)); }
                catch (ReflectiveOperationException error) { /* Layout disposed. */ }
            }
            @Override public PositionController.Motion animateTo(double target, int duration, Runnable finished) {
                ValueAnimator animator = ValueAnimator.ofFloat((float) offset, (float) target);
                animator.setDuration(duration);
                animator.addUpdateListener(frame -> moveTo(((Float) frame.getAnimatedValue()).doubleValue()));
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) { finished.run(); }
                });
                animator.start();
                return animator::cancel;
            }
        }
    }
}
