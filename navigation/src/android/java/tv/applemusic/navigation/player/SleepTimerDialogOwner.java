package tv.applemusic.navigation.player;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.SleepTimerNavigation.OPTIONS;
import static tv.applemusic.navigation.player.SleepTimerNavigation.ROUTE;
import static tv.applemusic.navigation.player.SleepTimerNavigation.SCOPE;

/** The real Sleep Timer Epoxy modal and original option callbacks. */
public final class SleepTimerDialogOwner implements DialogInterface.OnKeyListener,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnWindowFocusChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener {
    private static final String PACKAGE = "com.apple.android.music.common.actionsheet.";
    private static final String OWNER = PACKAGE + "b0";
    private static final String ENUM = OWNER + "$a";
    private static final String CONTROLLER = PACKAGE + "SleepTimerEpoxyController";
    private static final Map<Object, SleepTimerDialogOwner> OWNERS =
            Collections.synchronizedMap(new IdentityHashMap<>());

    private final Activity activity;
    private final Dialog dialog;
    private final View decor;
    private final ViewGroup list;
    private final Object controller;
    private final Api api;
    private final AndroidWindowNavigation activityHost;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final RegisteredComponentAdapter adapter;
    private final IndexedContainer indexed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refreshOnMain = this::refresh;
    private final Map<Object, String> optionNames = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<NavigationGraph.Key, Mounted> mounted = new HashMap<>();
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final Object modelsListener;

    private AndroidWindowNavigation.ModalToken token;
    private BoundNavigationSession.Scope scope;
    private ViewTreeObserver observer;
    private List<String> previous = Collections.emptyList();
    private Map<Integer, Row> rows = new LinkedHashMap<>();
    private boolean listenerInstalled;
    private boolean closed;

    private SleepTimerDialogOwner(Activity activity, Dialog dialog, ViewGroup list, Object controller)
            throws ReflectiveOperationException {
        this.activity = activity;
        this.dialog = dialog;
        this.list = list;
        this.controller = controller;
        decor = dialog.getWindow().getDecorView();
        api = new Api(list.getClass().getClassLoader(), controller);
        activityHost = AndroidWindowNavigation.forActivity(activity);
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        indexed = new IndexedContainer(new PinnedRecyclerLayout(list, api::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(position(request));
                    }

                    @Override public void cancel(FocusController.Request request) {}
                }));
        adapter.registerContainer(OPTIONS, indexed);
        modelsListener = Proxy.newProxyInstance(api.buildListener.getClassLoader(),
                new Class<?>[]{api.buildListener}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "toString": return "Native sleep timer model listener";
                        default: scheduleRefresh(); return null;
                    }
                });
    }

    /** Called on the live fragment before its original setData() schedules the first model build. */
    public static void attach(Object fragment, View list, Object controller) {
        if (fragment == null || !OWNER.equals(fragment.getClass().getName()) || !(list instanceof ViewGroup)
                || controller == null || !CONTROLLER.equals(controller.getClass().getName())) return;
        SleepTimerDialogOwner owner = null;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            Dialog dialog = (Dialog) fragment.getClass().getMethod("getDialog").invoke(fragment);
            if (activity == null || (activity.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION
                    || dialog == null || dialog.getWindow() == null
                    || !(PACKAGE + "v").equals(dialog.getClass().getName())) return;
            owner = new SleepTimerDialogOwner(activity, dialog, (ViewGroup) list, controller);
            owner.start();
        } catch (ReflectiveOperationException | IllegalStateException ignored) {
            if (owner != null) owner.close();
        }
    }

    /** Stable original option enum captured alongside its actual Epoxy model. */
    public static void tagOption(Object controller, Object option, Object model) {
        SleepTimerDialogOwner owner = OWNERS.get(controller);
        if (owner == null || !(option instanceof Enum<?>) || model == null
                || !ENUM.equals(((Enum<?>) option).getDeclaringClass().getName())) return;
        owner.optionNames.put(model, ((Enum<?>) option).name());
    }

    private void start() throws ReflectiveOperationException {
        OWNERS.put(controller, this);
        token = activityHost.pushModal();
        api.addBuild.invoke(controller, modelsListener);
        dialog.setOnKeyListener(this);
        listenerInstalled = true;
        decor.addOnAttachStateChangeListener(this);
        list.addOnAttachStateChangeListener(this);
        if (decor.isAttachedToWindow()) onViewAttachedToWindow(decor);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (view != decor || closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        refresh();
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) { refresh(); }

    @Override public void onGlobalLayout() { refresh(); }

    @Override public boolean onKey(DialogInterface source, int keycode, KeyEvent event) {
        if (closed || source != dialog || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        refresh();
        return dispatcher.dispatch(event);
    }

    private void scheduleRefresh() {
        main.removeCallbacks(refreshOnMain);
        main.post(refreshOnMain);
    }

    private void refresh() {
        if (closed) return;
        AccessibilityManager accessibility = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (!decor.isAttachedToWindow() || !decor.hasWindowFocus() || !list.isShown() || !activityHost.isTopModal(token)
                || accessibility != null && accessibility.isTouchExplorationEnabled()) {
            session.suspend();
            presentation.context(false, true, false);
            return;
        }
        try {
            List<?> model = (List<?>) api.models.invoke(api.nativeAdapter);
            Map<Integer, Row> next = new LinkedHashMap<>();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
            List<SleepTimerNavigation.Option> graph = new ArrayList<>();
            List<String> signature = new ArrayList<>();
            for (int index = 0; index < model.size(); index++) {
                Object item = model.get(index);
                String name = optionNames.get(item);
                if (name == null || !api.option.isInstance(item)) continue;
                SleepTimerNavigation.Option option = new SleepTimerNavigation.Option(name, api.checked.getBoolean(item), true);
                if (slots.put(option.key, new RegisteredComponentAdapter.Slot(OPTIONS, index)) != null) {
                    close();
                    return;
                }
                next.put(index, new Row(option, api.epoxyId.getLong(item)));
                graph.add(option);
                signature.add(index + ":" + name + ":" + option.current);
            }
            if (graph.isEmpty()) {
                session.suspend();
                presentation.context(false, true, false);
                return;
            }
            rows = next;
            adapter.setModel(slots);
            Map<NavigationGraph.Key, View> nativeViews = mountedRows();
            sync(nativeViews);
            if (scope == null) {
                scope = session.enter(SleepTimerNavigation.graph(graph), adapter, null, null, null);
            } else if (!signature.equals(previous)) {
                session.update(scope, SleepTimerNavigation.graph(graph));
            }
            previous = signature;
            session.resume();
            for (Map.Entry<Integer, Row> item : rows.entrySet()) {
                if (nativeViews.containsKey(item.getValue().option.key)) {
                    indexed.onItemBound(item.getValue().option.key, item.getKey());
                }
            }
            presentation.context(true, true, false);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            close();
        }
    }

    private Map<NavigationGraph.Key, View> mountedRows() throws ReflectiveOperationException {
        Map<NavigationGraph.Key, View> views = new HashMap<>();
        for (Map.Entry<Integer, Row> item : rows.entrySet()) {
            Row row = item.getValue();
            Object holder = api.holderAt.invoke(list, item.getKey());
            if (!api.holder.isInstance(holder) || (int) api.holderIndex.invoke(holder) != item.getKey()) continue;
            Object model = api.holderModel.get(holder);
            if (!api.option.isInstance(model) || api.epoxyId.getLong(model) != row.id
                    || !row.option.key.item.equals(optionNames.get(model))) continue;
            View view = (View) api.holderView.get(holder);
            if (visibleAction(view)) views.put(row.option.key, view);
        }
        return views;
    }

    private static boolean visibleAction(View view) {
        return view.isAttachedToWindow() && view.isShown() && view.getAlpha() > 0 && view.isEnabled()
                && view.isClickable() && view.hasOnClickListeners();
    }

    private void sync(Map<NavigationGraph.Key, View> views) {
        mounted.entrySet().removeIf(entry -> {
            if (views.get(entry.getKey()) == entry.getValue().view) return false;
            entry.getValue().close();
            return true;
        });
        views.forEach((key, view) -> mounted.computeIfAbsent(key, ignored -> new Mounted(key, view)));
    }

    private boolean activate(NavigationGraph.Key key, View view) {
        if (!activityHost.isTopModal(token) || !visibleAction(view)) return false;
        try {
            return mountedRows().get(key) == view && view.performClick();
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private boolean selected(NavigationGraph.Key key) {
        for (Row row : rows.values()) if (row.option.key.equals(key)) return row.option.current;
        return false;
    }

    private RegisteredComponentAdapter.Plan position(FocusController.Request request) {
        Mounted real = mounted.get(request.target.key);
        if (real == null || !real.view.isFocused()) return new RegisteredComponentAdapter.Plan(null, null, false);
        int top = list.getPaddingTop();
        int bottom = Math.max(top, list.getHeight() - list.getPaddingBottom());
        PositionPlanner.Span view = new PositionPlanner.Span(real.view.getTop(), real.view.getBottom());
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(
                new PositionPlanner.Span(top, bottom), 0, api.maximum(), api.offset());
        double target = PositionPlanner.ensureVisible(axis, view);
        NativeScrollAxis scroll = new NativeScrollAxis(api::offset, api::maximum,
                destination -> list.scrollBy(0, destination - api.offset()));
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(scroll, target), false);
    }

    private void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(controller, this);
        main.removeCallbacks(refreshOnMain);
        try {
            api.removeBuild.invoke(controller, modelsListener);
        } catch (ReflectiveOperationException ignored) {
            // A stale callback has no active window owner.
        }
        if (listenerInstalled) dialog.setOnKeyListener(null);
        decor.removeOnAttachStateChangeListener(this);
        list.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        session.close();
        dispatcher.detach();
        presentation.context(false, true, false);
        mounted.values().forEach(Mounted::close);
        mounted.clear();
        activityHost.closeModal(token);
    }

    private final class Mounted implements AutoCloseable {
        final View view;
        final int focusable;
        final NativeViewControl control;

        Mounted(NavigationGraph.Key key, View view) {
            this.view = view;
            focusable = view.getFocusable();
            if (!view.isFocusable()) view.setFocusable(true);
            control = new NativeViewControl(adapter, key, ROUTE, SCOPE, view, () -> activate(key, view));
            control.bindPresentation(presentation, FocusStyle.Role.OPTION, null,
                    () -> new AndroidViewFocusBinding.Flags(selected(key), false, false, false),
                    new PlayerFocusBackground(view, false));
        }

        @Override public void close() {
            control.close();
            if (view.getFocusable() != focusable) view.setFocusable(focusable);
        }
    }

    private static final class Row {
        final SleepTimerNavigation.Option option;
        final long id;

        Row(SleepTimerNavigation.Option option, long id) {
            this.option = option;
            this.id = id;
        }
    }

    private final class Api {
        final Class<?> buildListener, holder, option;
        final Object nativeAdapter;
        final Field holderModel, holderView, epoxyId, checked;
        final Method addBuild, removeBuild, models, holderAt, holderIndex, offset, range, extent;

        Api(ClassLoader loader, Object controller) throws ReflectiveOperationException {
            Class<?> factory = Class.forName("com.airbnb.epoxy.r", false, loader);
            Class<?> recycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
            Class<?> basicHolder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
            Class<?> epoxy = Class.forName("com.airbnb.epoxy.s", false, loader);
            Class<?> epoxyModel = Class.forName("com.airbnb.epoxy.w", false, loader);
            buildListener = Class.forName("com.airbnb.epoxy.d0", false, loader);
            holder = Class.forName("com.airbnb.epoxy.K", false, loader);
            option = Class.forName("com.apple.android.music.s0", false, loader);
            nativeAdapter = factory.getMethod("getAdapter").invoke(controller);
            if (!epoxy.isInstance(nativeAdapter)) throw new IllegalArgumentException("Unexpected Epoxy adapter");
            holderModel = holder.getField("u");
            holderView = basicHolder.getField("a");
            epoxyId = epoxyModel.getField("a");
            checked = option.getField("x");
            addBuild = factory.getMethod("addModelBuildListener", buildListener);
            removeBuild = factory.getMethod("removeModelBuildListener", buildListener);
            models = epoxy.getMethod("x");
            holderAt = recycler.getMethod("J", int.class);
            holderIndex = basicHolder.getMethod("b");
            offset = recycler.getMethod("computeVerticalScrollOffset");
            range = recycler.getMethod("computeVerticalScrollRange");
            extent = recycler.getMethod("computeVerticalScrollExtent");
        }

        int offset() { return metric(offset); }

        int maximum() { return Math.max(0, metric(range) - metric(extent)); }

        private int metric(Method method) {
            try {
                return (int) method.invoke(list);
            } catch (ReflectiveOperationException ignored) {
                return 0;
            }
        }
    }
}
