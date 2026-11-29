package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.library.DownloadingActions.BACK;
import static tv.applemusic.navigation.library.DownloadingActions.CANCEL_ALL;
import static tv.applemusic.navigation.library.DownloadingActions.PAUSE_RESUME;
import static tv.applemusic.navigation.library.DownloadingActions.ROUTE;
import static tv.applemusic.navigation.library.DownloadingActions.SCOPE;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** The original DialogHost downloading modal and its actual native command views. */
public final class DownloadingOwner implements DialogInterface.OnKeyListener, View.OnAttachStateChangeListener {
    private static final String TAG = "TVDownloading";
    private static final String STOCK = "com.apple.android.music.";
    private static final String DOWNLOADING = STOCK + "download.fragment.DownloadingFragment";
    private static final String HOST = STOCK + "collection.fragment.DialogHostFragment";
    private static final String BODY = STOCK + "download.e";
    private static final String PAUSE_ITEM = STOCK + "download.c";
    private static final String INDEXED = ROUTE + ":recycler", FIXED = ROUTE + ":fixed";
    private static final int ROOT = 0x7f0a02fa;
    private static final int RECYCLER = 0x7f0a031a;
    private static final int NATIVE_BACK = 0x7f0a0832;
    private static final int NATIVE_CANCEL = 0x7f0a08d5;
    private static final int NATIVE_PAUSE_INDEX = 0;
    private static final int NATIVE_PAUSE_TYPE = 2;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, DownloadingOwner> OWNERS = new IdentityHashMap<>();

    private final Object fragment, nativeAdapter;
    private final View root, decor;
    private final ViewGroup recycler;
    private final Dialog dialog;
    private final AndroidWindowNavigation host;
    private final AccessibilityManager accessibility;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final RegisteredComponentAdapter adapter;
    private final IndexedContainer indexed;
    private final Api api;
    private final Map<Key, Binding> live = new LinkedHashMap<>();
    private final FocusPresentationGroup drawing = new FocusPresentationGroup();
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::schedule;
    private final ViewTreeObserver.OnGlobalFocusChangeListener focusListener = (before, after) -> schedule();
    private final ViewTreeObserver.OnWindowFocusChangeListener windowListener = focused -> schedule();
    private final Runnable refresh = this::refresh;
    private AndroidWindowNavigation.ModalToken modal;
    private BoundNavigationSession.Scope scope;
    private ViewTreeObserver observer;
    private int installed = -1;
    private boolean listening, closed;

    public static void attached(Object fragment, View recycler, Object adapter) {
        if (Looper.myLooper() != Looper.getMainLooper() || !named(fragment, DOWNLOADING)
                || recycler == null || recycler.getId() != RECYCLER || !(recycler instanceof ViewGroup)
                || !named(adapter, DOWNLOADING + "$b")) return;
        detach(fragment);
        DownloadingOwner owner = null;
        try {
            Object parent = call(fragment, "getParentFragment");
            if (!named(parent, HOST)) return;
            View root = (View) call(parent, "getView");
            Dialog dialog = (Dialog) call(parent, "getDialog");
            Activity activity = (Activity) call(parent, "getActivity");
            if (root == null || root.getId() != ROOT || dialog == null || dialog.getWindow() == null
                    || activity == null || (activity.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
            owner = new DownloadingOwner(fragment, (ViewGroup) recycler, adapter, root, dialog, activity);
            owner.start();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            if (owner != null) owner.release();
            Log.w(TAG, "Native download dialog unavailable", unavailable);
        }
    }

    public static void detach(Object fragment) {
        DownloadingOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.release();
    }

    private DownloadingOwner(Object fragment, ViewGroup recycler, Object nativeAdapter,
            View root, Dialog dialog, Activity activity) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.recycler = recycler;
        this.nativeAdapter = nativeAdapter;
        this.root = root;
        this.dialog = dialog;
        decor = dialog.getWindow().getDecorView();
        host = AndroidWindowNavigation.forActivity(activity);
        if (host == null) throw new IllegalStateException("Missing MainActivity navigation host");
        accessibility = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        api = new Api(nativeAdapter.getClass().getClassLoader());
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, api::offset, new PinnedRecyclerLayout.Placement() {
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, !ValueAnimator.areAnimatorsEnabled()));
            }
            @Override public void cancel(FocusController.Request request) {}
        }));
        adapter.registerContainer(INDEXED, indexed);
        adapter.registerContainer(FIXED, new IndexedContainer(new FixedLayout()));
    }

    private void start() {
        OWNERS.put(fragment, this);
        modal = host.pushModal();
        dialog.setOnKeyListener(this);
        listening = true;
        decor.addOnAttachStateChangeListener(this);
        if (decor.isAttachedToWindow()) onViewAttachedToWindow(decor);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = view.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(windowListener);
        observer.addOnGlobalFocusChangeListener(focusListener);
        observer.addOnGlobalLayoutListener(layoutListener);
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) { release(); }

    @Override public boolean onKey(DialogInterface source, int code, KeyEvent event) {
        if (closed || source != dialog || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        return dispatcher.dispatch(event);
    }

    private void schedule() {
        if (closed) return;
        MAIN.removeCallbacks(refresh);
        MAIN.post(refresh);
    }

    private void refresh() {
        if (closed) return;
        if (!decor.hasWindowFocus() || !root.isShown() || !recycler.isAttachedToWindow()
                || !host.isTopModal(modal) || accessibility != null && accessibility.isTouchExplorationEnabled()) {
            session.suspend();
            drawing.context(false, true, true);
            return;
        }
        try {
            Map<Key, View> actions = new LinkedHashMap<>();
            View back = root.findViewById(NATIVE_BACK);
            View cancel = root.findViewById(NATIVE_CANCEL);
            if (actionable(back)) actions.put(BACK, back);
            if (actionable(cancel)) actions.put(CANCEL_ALL, cancel);
            Object item = headerModel();
            View pause = item == null ? null : headerView(item);
            if (actionable(pause)) actions.put(PAUSE_RESUME, pause);
            boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            boolean pauseAvailable = item != null && (pause == null || actions.containsKey(PAUSE_RESUME));
            int state = (actions.containsKey(BACK) ? 1 : 0) | (actions.containsKey(CANCEL_ALL) ? 2 : 0)
                    | (pauseAvailable ? 4 : 0) | (rtl ? 8 : 0);
            if ((state & 7) == 0) {
                session.leave(scope);
                scope = null;
                installed = -1;
                bind(actions);
                return;
            }
            if (state != installed) {
                Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
                if ((state & 1) != 0) slots.put(BACK, new RegisteredComponentAdapter.Slot(FIXED, 0));
                if ((state & 2) != 0) slots.put(CANCEL_ALL, new RegisteredComponentAdapter.Slot(FIXED, 1));
                if (pauseAvailable) slots.put(PAUSE_RESUME, new RegisteredComponentAdapter.Slot(INDEXED, NATIVE_PAUSE_INDEX));
                adapter.setModel(slots);
                bind(actions);
                NavigationGraph graph = DownloadingActions.graph((state & 1) != 0, (state & 2) != 0, pauseAvailable, rtl);
                if (scope == null) scope = session.enter(graph, adapter, null, null, null);
                else session.update(scope, graph);
                installed = state;
            } else {
                bind(actions);
            }
            session.resume();
            if (actions.containsKey(PAUSE_RESUME)) indexed.onItemBound(PAUSE_RESUME, NATIVE_PAUSE_INDEX);
            Key focused = adapter.nativeFocusedKey();
            if (focused != null) session.nativeFocus(scope, focused);
            drawing.context(session.isInputOwned(scope), true, !ValueAnimator.areAnimatorsEnabled());
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            release();
            Log.w(TAG, "Native download dialog model changed", unavailable);
        }
    }

    private Object headerModel() throws ReflectiveOperationException {
        if (api.getAdapter.invoke(recycler) != nativeAdapter) return null;
        Object source = api.source.get(nativeAdapter);
        if (!named(source, BODY) || (Integer) api.count.invoke(source) <= NATIVE_PAUSE_INDEX
                || (Integer) api.type.invoke(source, NATIVE_PAUSE_INDEX) != NATIVE_PAUSE_TYPE) return null;
        Object header = api.item.invoke(source, NATIVE_PAUSE_INDEX);
        return named(header, PAUSE_ITEM) ? header : null;
    }

    private View headerView(Object expected) throws ReflectiveOperationException {
        if (expected == null) return null;
        Object holder = api.holderAt.invoke(recycler, NATIVE_PAUSE_INDEX);
        if (!api.holderType.isInstance(holder) || (Integer) api.holderIndex.invoke(holder) != NATIVE_PAUSE_INDEX
                || api.holderModel.get(holder) != expected) return null;
        return (View) api.holderRoot.get(holder);
    }

    private void bind(Map<Key, View> actions) {
        for (Key key : new ArrayList<>(live.keySet())) {
            Binding old = live.get(key);
            if (old.view != actions.get(key) || !old.control.realized()) live.remove(key).close();
        }
        actions.forEach((key, view) -> live.computeIfAbsent(key, ignored -> new Binding(key, view)));
    }

    private boolean activate(Key key, View view) {
        if (!host.isTopModal(modal) || !decor.hasWindowFocus() || !view.isFocused() || !actionable(view)) return false;
        try {
            View current = key.equals(PAUSE_RESUME) ? headerView(headerModel())
                    : root.findViewById(key.equals(BACK) ? NATIVE_BACK : NATIVE_CANCEL);
            return current == view && view.performClick();
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }

    private void release() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        MAIN.removeCallbacks(refresh);
        if (listening) dialog.setOnKeyListener(null);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(windowListener);
            observer.removeOnGlobalFocusChangeListener(focusListener);
            observer.removeOnGlobalLayoutListener(layoutListener);
        }
        session.close();
        dispatcher.detach();
        live.values().forEach(Binding::close);
        live.clear();
        host.closeModal(modal);
    }

    private final class Binding implements AutoCloseable {
        final View view;
        final int focusable;
        final NativeViewControl control;

        Binding(Key key, View view) {
            this.view = view;
            focusable = view.getFocusable();
            view.setFocusable(View.FOCUSABLE);
            control = new NativeViewControl(adapter, key, ROUTE, SCOPE, view, () -> activate(key, view));
            control.bindPresentation(drawing, key.equals(CANCEL_ALL) ? FocusStyle.Role.DESTRUCTIVE : FocusStyle.Role.ACTION,
                    view, () -> new AndroidViewFocusBinding.Flags(false, false, false, false),
                    new NativeDrawing(view));
        }

        @Override public void close() {
            control.close();
            view.setFocusable(focusable);
        }
    }

    private static final class NativeDrawing implements AndroidViewFocusBinding.Drawing {
        private static final int GRAY = Color.rgb(96, 96, 96);
        private final View view;
        private final AndroidViewFocusTint tint;
        private final ColorDrawable fill = new ColorDrawable(GRAY);

        NativeDrawing(View view) {
            this.view = view;
            tint = new AndroidViewFocusTint(view, ColorStateList.valueOf(GRAY));
        }

        @Override public void present(FocusStyle.Presentation presentation) {
            if (presentation.highlight != FocusStyle.Highlight.NATIVE_GRAY_FILL) {
                clear();
            } else if (view.getBackground() == null) {
                view.setBackground(fill);
            } else if (view.getBackground() != fill) {
                tint.present(presentation);
            }
        }

        @Override public void clear() {
            tint.clear();
            if (view.getBackground() == fill) view.setBackground(null);
        }
    }

    private final class Api {
        final Method holderAt, holderIndex, count, item, type, getAdapter, scrollOffset;
        final Field holderModel, holderRoot, source;
        final Class<?> holderType;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> list = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
            Class<?> holder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
            Class<?> model = Class.forName(BODY, false, loader);
            Class<?> genericAdapter = Class.forName("Z6.d", false, loader);
            holderType = Class.forName("Z6.d$b", false, loader);
            holderModel = holderType.getField("A");
            holderRoot = holder.getField("a");
            holderIndex = holder.getMethod("c");
            holderAt = list.getMethod("J", int.class);
            getAdapter = list.getMethod("getAdapter");
            scrollOffset = list.getMethod("computeVerticalScrollOffset");
            count = model.getMethod("getItemCount");
            item = model.getMethod("getItemAtIndex", int.class);
            type = model.getMethod("f", int.class);
            source = genericAdapter.getField("d");
        }

        int offset() {
            try { return (Integer) scrollOffset.invoke(recycler); }
            catch (ReflectiveOperationException unavailable) { return 0; }
        }
    }

    private static final class FixedLayout implements IndexedContainer.NativeLayout {
        @Override public void realizeIndex(int index, FocusController.Request request) {
            throw new IndexedContainer.NativeUnavailable();
        }
        @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, !ValueAnimator.areAnimatorsEnabled()));
        }
        @Override public void cancel(FocusController.Request request) {}
        @Override public int offset() { return 0; }
    }

    private static boolean actionable(View view) {
        return view != null && view.isShown() && view.isAttachedToWindow() && view.isEnabled()
                && view.getAlpha() > 0 && view.isClickable() && view.hasOnClickListeners();
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static boolean named(Object value, String name) {
        return value != null && name.equals(value.getClass().getName());
    }
}
