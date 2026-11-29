package tv.applemusic.navigation.settings;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewTreeObserver;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Original Dolby Atmos checkboxes as a native in-app route. */
public final class AtmosPreferenceOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnGlobalFocusChangeListener {
    private static final String TAG = "TvAtmosPreferences";
    private static final String FRAGMENT = "com.apple.android.music.settings.fragment.DolbyAtmosSettingsFragment";
    private static final String ADAPTER = "androidx.preference.c";
    private static final ColorStateList GRAY = ColorStateList.valueOf(0x90a7a7aa);
    private static long nextRoute;

    private final View root, recycler;
    private final Object fragment, nativeAdapter;
    private final List<?> nativeOptions;
    private final Method getAdapter, holderAt, offset, range, extent, resumed, enabled;
    private final Field preferenceItems, itemView, checked, preferenceKey;
    private final RegisteredComponentAdapter adapter;
    private final WindowRouteCoordinator regions;
    private final IndexedContainer indexed;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final String route = "atmos-preferences/" + ++nextRoute;
    private final Map<Key, Binding> controls = new LinkedHashMap<>();
    private Map<Key, Integer> published = Collections.emptyMap();
    private WindowRouteCoordinator.Handle handle;
    private ViewTreeObserver observer;
    private boolean requested;

    public static void attach(Object fragment, View view) {
        if (fragment == null || view == null || !FRAGMENT.equals(fragment.getClass().getName())) return;
        try {
            Object host = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(host instanceof Activity)) return;
            Activity activity = (Activity) host;
            if ((activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION) return;
            AtmosPreferenceOwner owner = new AtmosPreferenceOwner(fragment, view, activity);
            view.addOnAttachStateChangeListener(owner);
            if (view.isAttachedToWindow()) owner.onViewAttachedToWindow(view);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Original Atmos preference surface unavailable", error);
        }
    }

    private AtmosPreferenceOwner(Object fragment, View root, Activity activity) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.root = root;
        ClassLoader loader = fragment.getClass().getClassLoader();
        Class<?> recyclerType = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        Class<?> holderType = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        Class<?> preferenceType = Class.forName("androidx.preference.Preference", false, loader);
        Class<?> twoStateType = Class.forName("androidx.preference.TwoStatePreference", false, loader);
        recycler = (View) fragment.getClass().getField("c").get(fragment);
        nativeOptions = (List<?>) fragment.getClass().getField("k").get(fragment);
        getAdapter = recyclerType.getMethod("getAdapter");
        nativeAdapter = getAdapter.invoke(recycler);
        if (nativeAdapter == null || !ADAPTER.equals(nativeAdapter.getClass().getName()) || nativeOptions == null) {
            throw new IllegalStateException("Unexpected native Atmos preference adapter");
        }
        holderAt = recyclerType.getMethod("J", int.class);
        itemView = holderType.getField("a");
        preferenceItems = nativeAdapter.getClass().getField("f");
        preferenceKey = preferenceType.getField("x");
        enabled = preferenceType.getMethod("q");
        checked = twoStateType.getField("p0");
        offset = recyclerType.getMethod("computeVerticalScrollOffset");
        range = recyclerType.getMethod("computeVerticalScrollRange");
        extent = recyclerType.getMethod("computeVerticalScrollExtent");
        resumed = fragment.getClass().getMethod("isResumed");

        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, () -> metric(offset),
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                            Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(position(control));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
        adapter.registerContainer(route, indexed);
    }

    @Override public void onViewAttachedToWindow(View view) {
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnGlobalFocusChangeListener(this);
        root.post(this::refresh);
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
        }
        observer = null;
        clear();
    }

    @Override public void onGlobalLayout() { refresh(); }

    @Override public void onGlobalFocusChanged(View before, View after) {
        // Run after NativeViewControl's listener has reported the real native focus.
        root.post(this::focusChanged);
    }

    private void focusChanged() {
        Key focused = adapter.nativeFocusedKey();
        if (handle != null && focused != null) regions.focused(handle, focused);
        if (handle != null) regions.reconcile();
        presentation.context(handle != null && root.hasWindowFocus(), !root.isInTouchMode(),
                !ValueAnimator.areAnimatorsEnabled());
    }

    private void refresh() {
        if (!root.isAttachedToWindow() || !root.isShown()) return;
        try {
            if (!Boolean.TRUE.equals(resumed.invoke(fragment)) || getAdapter.invoke(recycler) != nativeAdapter) return;
            List<?> ordered = (List<?>) preferenceItems.get(nativeAdapter);
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            Map<Key, Integer> indices = new LinkedHashMap<>();
            Key preferred = null;
            for (int i = 0; i < ordered.size(); i++) {
                Object preference = ordered.get(i);
                if (!containsNativeOption(preference) || !Boolean.TRUE.equals(enabled.invoke(preference))) continue;
                Key key = new Key(route, (String) preferenceKey.get(preference));
                if (indices.putIfAbsent(key, i) != null) throw new IllegalStateException("Duplicate Atmos preference key");
                nodes.add(new NavigationGraph.Node(key, "OPTION", true));
                if (selected(preference)) preferred = key;
            }
            if (nodes.isEmpty()) { clear(); return; }

            boolean changed = !published.equals(indices) || !regions.isRegistered(handle);
            if (changed) {
                Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
                indices.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(route, index)));
                adapter.setModel(slots);
                published = indices;
            }
            for (Key old : new ArrayList<>(controls.keySet())) {
                if (!indices.containsKey(old)) unbind(old);
            }
            for (Map.Entry<Key, Integer> item : indices.entrySet()) {
                int index = item.getValue();
                Object holder = holderAt.invoke(recycler, index);
                View view = holder == null ? null : (View) itemView.get(holder);
                Binding existing = controls.get(item.getKey());
                if (view == null || !view.isAttachedToWindow() || !view.isEnabled() || !view.hasOnClickListeners()) {
                    unbind(item.getKey());
                    continue;
                }
                Object preference = ordered.get(index);
                if (existing == null || existing.view != view || existing.preference != preference
                        || existing.index != index) {
                    unbind(item.getKey());
                    controls.put(item.getKey(), new Binding(item.getKey(), index, holder, view, preference));
                } else existing.control.refreshPresentation();
                indexed.onItemBound(item.getKey(), index);
            }
            if (changed) {
                Key first = nodes.get(0).key;
                Key entry = preferred == null ? first : preferred;
                NavigationGraph graph = new NavigationGraph.Builder(route, route)
                        .group(route, NavigationGraph.Layout.VERTICAL, nodes, entry).entryItem(entry).build();
                WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Collections.singleton(first),
                        Collections.emptySet(), Collections.emptySet(), Collections.emptySet());
                if (!regions.updateContent(handle, graph, entry, exits))
                    handle = regions.registerContent(graph, adapter, entry, exits);
            }
            if (!requested && !controls.isEmpty()) {
                requested = adapter.nativeFocusedKey() != null || regions.requestEntry(handle);
            }
            focusChanged();
        } catch (ReflectiveOperationException | RuntimeException error) {
            clear();
            Log.w(TAG, "Native Atmos preference focus unavailable", error);
        }
    }

    private boolean containsNativeOption(Object row) {
        for (Object choice : nativeOptions) if (choice == row) return true;
        return false;
    }

    private boolean selected(Object preference) {
        try { return checked.getBoolean(preference); }
        catch (IllegalAccessException error) { return false; }
    }

    private int metric(Method metric) {
        try { return (int) metric.invoke(recycler); }
        catch (ReflectiveOperationException error) { return 0; }
    }

    private RegisteredComponentAdapter.Plan position(RegisteredComponentAdapter.Control control) {
        boolean reduced = !ValueAnimator.areAnimatorsEnabled();
        View row = ((NativeViewControl) control).view();
        if (row.getParent() != recycler) return new RegisteredComponentAdapter.Plan(null, null, reduced);
        int current = metric(offset);
        int maximum = Math.max(current, metric(range) - metric(extent));
        int start = recycler.getPaddingTop();
        int end = recycler.getHeight() - recycler.getPaddingBottom();
        if (end <= start) return new RegisteredComponentAdapter.Plan(null, null, reduced);
        PositionPlanner.AxisSnapshot bounds = new PositionPlanner.AxisSnapshot(
                new PositionPlanner.Span(start, end), 0, maximum, current);
        double target = PositionPlanner.ensureVisible(bounds, new PositionPlanner.Span(row.getTop(), row.getBottom()));
        NativeScrollAxis axis = new NativeScrollAxis(() -> metric(offset),
                () -> Math.max(metric(offset), metric(range) - metric(extent)),
                next -> recycler.scrollBy(0, next - metric(offset)));
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(axis, target), reduced);
    }

    private void unbind(Key key) {
        Binding binding = controls.remove(key);
        if (binding != null) binding.close();
    }

    private void clear() {
        regions.remove(handle);
        handle = null;
        published = Collections.emptyMap();
        requested = false;
        for (Binding binding : controls.values()) binding.close();
        controls.clear();
    }

    private final class Binding {
        final int index, originalFocusable;
        final View view;
        final Object preference, holder;
        final NativeViewControl control;

        Binding(Key key, int index, Object holder, View view, Object preference) {
            this.index = index;
            this.view = view;
            this.preference = preference;
            this.holder = holder;
            originalFocusable = view.getFocusable();
            view.setFocusable(View.FOCUSABLE);
            control = new NativeViewControl(adapter, key, route, route, view, this::activate);
            control.bindPresentation(presentation, FocusStyle.Role.OPTION, null,
                    () -> new AndroidViewFocusBinding.Flags(selected(preference), false, false, false),
                    new AndroidViewFocusTint(view, GRAY));
        }

        boolean activate() {
            if (!control.usable() || !view.isFocused()) return false;
            try {
                List<?> model = (List<?>) preferenceItems.get(nativeAdapter);
                if (getAdapter.invoke(recycler) != nativeAdapter || index >= model.size()
                        || model.get(index) != preference || holderAt.invoke(recycler, index) != holder
                        || !Boolean.TRUE.equals(enabled.invoke(preference))) return false;
                return view.performClick();
            } catch (ReflectiveOperationException error) { return false; }
        }

        void close() {
            control.close();
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
        }
    }
}
