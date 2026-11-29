package tv.applemusic.navigation.special;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.mode.ViewportReadingMode;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Binds the original static-lyrics viewport and its separate report-concern action. */
public final class StaticLyricsReadingOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final String FRAGMENT = "com.apple.android.music.lyrics.StaticLyricsFragment";
    private static final String RECYCLER = "androidx.recyclerview.widget.RecyclerView";
    private static final int VIEWPORT_ID = 0x7f0a0747;
    private static final int REPORT_ID = 0x7f0a073e;
    private static final int REPORT_TYPE = 4;
    private static final String VIEWPORT = "static-lyrics-viewport";
    private static final String LIST = "static-lyrics-list";
    private static final ColorStateList FOCUS = ColorStateList.valueOf(0x90a7a7aa);
    private static final Map<Object, StaticLyricsReadingOwner> OWNERS = new IdentityHashMap<>();
    private static long nextRoute;

    private final View root;
    private final ViewGroup recycler;
    private final Activity activity;
    private final Object originalAdapter, success;
    private final Class<?> originalLayout, lyricsHolder, reportBinding;
    private final Field state, lines, track, holderView, holderBinding, reportView, reportTrack, reportAction;
    private final Method getAdapter, getLayout, count, type, holderAt, offset, smooth, stop;
    private final String route = "static-lyrics/" + ++nextRoute;
    private final Key read = new Key(route, "read"), report = new Key(route, "report-concern");
    private final int originalFocusable;
    private final int originalDescendantFocusability;
    private final Runnable refresh = this::reconcile;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final ViewportReadingMode mode = new ViewportReadingMode(this::hasReadingFocus,
            this::scroll, this::leaveReading);

    private ViewTreeObserver observer;
    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle content, reading;
    private RegisteredComponentAdapter adapter;
    private IndexedContainer indexed;
    private NativeViewControl readControl, reportControl;
    private Map<Key, Integer> published = Collections.emptyMap();
    private String[] stanzaModel;
    private int reportIndex = -1;
    private boolean entered, scrolling;

    /** Called from the normal native resume lifecycle, after the fragment's base resumes. */
    public static void resume(Object fragment) {
        if (fragment == null || !FRAGMENT.equals(fragment.getClass().getName())) return;
        try {
            Class<?> owner = fragment.getClass();
            Activity activity = (Activity) owner.getMethod("getActivity").invoke(fragment);
            View root = (View) owner.getMethod("getView").invoke(fragment);
            if (activity == null || root == null || !television(activity)) return;
            if (OWNERS.containsKey(fragment)) return;
            View recycler = (View) owner.getMethod("getRecyclerView").invoke(fragment);
            if (!(recycler instanceof ViewGroup) || root.findViewById(VIEWPORT_ID) != recycler) return;
            StaticLyricsReadingOwner binding = new StaticLyricsReadingOwner(activity, root, (ViewGroup) recycler);
            OWNERS.put(fragment, binding);
            root.addOnAttachStateChangeListener(binding);
            if (root.isAttachedToWindow()) binding.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // Preserve the original lifecycle on any mismatch with the pinned surface.
        }
    }

    public static void pause(Object fragment) {
        StaticLyricsReadingOwner binding = OWNERS.remove(fragment);
        if (binding == null) return;
        binding.root.removeOnAttachStateChangeListener(binding);
        binding.onViewDetachedFromWindow(binding.root);
    }

    private StaticLyricsReadingOwner(Activity activity, View root, ViewGroup recycler)
            throws ReflectiveOperationException {
        this.activity = activity;
        this.root = root;
        this.recycler = recycler;
        originalFocusable = recycler.getFocusable();
        originalDescendantFocusability = recycler.getDescendantFocusability();
        ClassLoader loader = recycler.getClass().getClassLoader();
        Class<?> list = Class.forName(RECYCLER, false, loader);
        Class<?> lyrics = Class.forName("com.apple.android.music.lyrics.a", false, loader);
        if (recycler.getClass() != list) throw new IllegalArgumentException("Unexpected static lyrics viewport");
        getAdapter = list.getMethod("getAdapter");
        getLayout = list.getMethod("getLayoutManager");
        originalAdapter = getAdapter.invoke(recycler);
        originalLayout = Class.forName("androidx.recyclerview.widget.LinearLayoutManager", false, loader);
        if (originalAdapter == null || originalAdapter.getClass() != lyrics) {
            throw new IllegalArgumentException("Unexpected static lyrics model");
        }
        state = lyrics.getField("f");
        lines = lyrics.getField("g");
        track = lyrics.getField("e");
        success = state.getType().getField("SUCCESS").get(null);
        count = lyrics.getMethod("d");
        type = lyrics.getMethod("f", int.class);
        holderAt = list.getMethod("J", int.class);
        holderView = Class.forName(RECYCLER + "$D", false, loader).getField("a");
        lyricsHolder = Class.forName(lyrics.getName() + "$a", false, loader);
        holderBinding = lyricsHolder.getField("u");
        reportBinding = Class.forName("q8.C9", false, loader);
        reportView = reportBinding.getField("X");
        reportTrack = reportBinding.getField("Y");
        reportAction = reportBinding.getField("Z");
        offset = list.getMethod("computeVerticalScrollOffset");
        smooth = list.getMethod("t0", int.class, int.class, boolean.class);
        stop = list.getMethod("y0");
    }

    private static boolean television(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (observer != null) return;
        View decor = activity.getWindow().getDecorView();
        if (!decor.isAttachedToWindow() || !Objects.equals(decor.getWindowToken(), root.getWindowToken())) return;
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        adapter.registerContainer(VIEWPORT, new RegisteredComponentAdapter.Container() {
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
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, this::nativeOffset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
        adapter.registerContainer(LIST, indexed);
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        root.post(refresh);
    }

    @Override public void onViewDetachedFromWindow(View view) {
        root.removeCallbacks(refresh);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        clear();
        adapter = null;
        regions = null;
    }

    @Override public void onGlobalLayout() { reconcile(); }

    @Override public void onGlobalFocusChanged(View previous, View next) {
        if (previous == recycler && next != recycler) leaveReading();
        root.removeCallbacks(refresh);
        root.post(refresh);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) leaveReading();
        else reconcile();
    }

    private void reconcile() {
        if (observer == null) return;
        AccessibilityManager accessibility = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (!root.isShown() || accessibility != null && accessibility.isTouchExplorationEnabled()) {
            clear();
            return;
        }
        try {
            Object layout = getLayout.invoke(recycler);
            if (getAdapter.invoke(recycler) != originalAdapter || layout == null
                    || layout.getClass() != originalLayout || state.get(originalAdapter) != success) {
                clear();
                return;
            }
            String[] originalLines = (String[]) lines.get(originalAdapter);
            if (stanzaModel != originalLines) stopScroll();
            stanzaModel = originalLines;
            int stanzaCount = originalLines.length;
            int itemCount = (int) count.invoke(originalAdapter);
            int footer = itemCount - 1;
            if (itemCount != stanzaCount + 2 || (int) type.invoke(originalAdapter, footer) != REPORT_TYPE) {
                clear();
                return;
            }
            if (stanzaCount == 0) leaveReading();
            boolean canRead = stanzaCount != 0 && (reading != null || recycler.canScrollVertically(-1)
                    || recycler.canScrollVertically(1));
            Map<Key, Integer> model = new LinkedHashMap<>();
            if (canRead) model.put(read, 0);
            model.put(report, footer);
            boolean changed = !published.equals(model) || !regions.isRegistered(content);
            if (changed) publish(model, canRead);
            bindReport(footer);
            if (!entered && canRead && root.hasWindowFocus()) entered = regions.requestEntry(content);
            Key nativeKey = adapter.nativeFocusedKey();
            if (nativeKey != null) regions.focused(reading == null ? content : reading, nativeKey);
            regions.reconcile();
            presentation.context(root.hasWindowFocus(), !root.isInTouchMode(), !ValueAnimator.areAnimatorsEnabled());
        } catch (ReflectiveOperationException | RuntimeException mismatch) {
            clear();
        }
    }

    private void publish(Map<Key, Integer> model, boolean canRead) {
        Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        model.forEach((key, index) -> slots.put(key,
                new RegisteredComponentAdapter.Slot(key.equals(read) ? VIEWPORT : LIST, index)));
        adapter.setModel(slots);
        published = model;
        if (canRead && readControl == null) {
            recycler.setFocusable(true);
            recycler.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
            readControl = new NativeViewControl(adapter, read, route, route, recycler, this::enterReading);
        } else if (!canRead) closeViewport();
        Key entry = canRead ? read : report;
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Collections.singleton(entry),
                Collections.singleton(route), Collections.emptySet(), Collections.singleton(route));
        NavigationGraph graph = graph(route, new ArrayList<>(model.keySet()), entry);
        if (!regions.updateContent(content, graph, entry, exits)) {
            content = regions.registerContent(graph, adapter, entry, exits);
        }
    }

    private NavigationGraph graph(String scope, List<Key> items, Key entry) {
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (Key key : items) nodes.add(new NavigationGraph.Node(key, key.equals(read) ? "READ" : "REPORT", true));
        return new NavigationGraph.Builder(route, scope).group(route, NavigationGraph.Layout.VERTICAL, nodes, entry)
                .entryItem(entry).build();
    }

    private void bindReport(int index) throws ReflectiveOperationException {
        Object holder = holderAt.invoke(recycler, index);
        View view = holder == null ? null : (View) holderView.get(holder);
        if (!liveReport(holder, view)) {
            closeReport();
            return;
        }
        if (reportControl == null || reportControl.view() != view || reportIndex != index) {
            closeReport();
            reportIndex = index;
            reportControl = new NativeViewControl(adapter, report, route, route, view,
                    () -> activateReport(index, view));
            reportControl.bindPresentation(presentation, FocusStyle.Role.ACTION, null,
                    () -> new AndroidViewFocusBinding.Flags(false, false, false, false),
                    new AndroidViewFocusTint(view, FOCUS));
        }
        indexed.onItemBound(report, index);
    }

    private boolean liveReport(Object holder, View view) throws IllegalAccessException {
        if (holder == null || holder.getClass() != lyricsHolder || view == null || view.getId() != REPORT_ID
                || view.getParent() != recycler || !view.isShown() || !view.isEnabled()
                || !view.isFocusable() || !view.hasOnClickListeners()) return false;
        Object binding = holderBinding.get(holder);
        return binding != null && binding.getClass() == reportBinding && reportView.get(binding) == view
                && reportTrack.get(binding) == track.get(originalAdapter) && reportAction.get(binding) != null;
    }

    private boolean activateReport(int index, View view) {
        try {
            return getAdapter.invoke(recycler) == originalAdapter && state.get(originalAdapter) == success
                    && index == (int) count.invoke(originalAdapter) - 1
                    && (int) type.invoke(originalAdapter, index) == REPORT_TYPE
                    && liveReport(holderAt.invoke(recycler, index), view) && view.performClick();
        } catch (ReflectiveOperationException mismatch) {
            return false;
        }
    }

    private boolean enterReading() {
        if (reading != null || !recycler.isFocused() || !regions.ownsInput(content)
                || !regions.canRegisterPanel() || !recycler.canScrollVertically(-1) && !recycler.canScrollVertically(1)) {
            return false;
        }
        reading = regions.registerPanel(graph(route + "/reading", Collections.singletonList(read), read),
                adapter, read, mode);
        return true;
    }

    private boolean hasReadingFocus() {
        if (reading == null || !recycler.isFocused() || !root.hasWindowFocus() || !regions.ownsInput(reading)) {
            return false;
        }
        try {
            return getAdapter.invoke(recycler) == originalAdapter && state.get(originalAdapter) == success
                    && lines.get(originalAdapter) == stanzaModel;
        } catch (ReflectiveOperationException mismatch) {
            return false;
        }
    }

    private void scroll(int direction) {
        int viewport = recycler.getHeight() - recycler.getPaddingTop() - recycler.getPaddingBottom();
        if (viewport <= 0 || !recycler.canScrollVertically(direction)) return;
        int distance = direction * Math.max(1, Math.round(viewport * 0.6f));
        try {
            stopScroll();
            if (ValueAnimator.areAnimatorsEnabled()) {
                smooth.invoke(recycler, 0, distance, false);
                scrolling = true;
            } else recycler.scrollBy(0, distance);
        } catch (ReflectiveOperationException mismatch) {
            leaveReading();
        }
    }

    private int nativeOffset() {
        try { return (int) offset.invoke(recycler); }
        catch (ReflectiveOperationException mismatch) { return 0; }
    }

    private void stopScroll() {
        if (!scrolling) return;
        scrolling = false;
        try { stop.invoke(recycler); }
        catch (ReflectiveOperationException ignored) { /* Original Recycler still clamps at its own boundary. */ }
    }

    private void leaveReading() {
        WindowRouteCoordinator.Handle modeHandle = reading;
        if (modeHandle == null) return;
        reading = null;
        stopScroll();
        regions.remove(modeHandle);
    }

    private void closeViewport() {
        if (readControl == null) return;
        readControl.close();
        readControl = null;
        recycler.setFocusable(originalFocusable);
        recycler.setDescendantFocusability(originalDescendantFocusability);
    }

    private void closeReport() {
        if (reportControl != null) reportControl.close();
        reportControl = null;
        reportIndex = -1;
    }

    private void clear() {
        leaveReading();
        if (regions != null && content != null) regions.remove(content);
        content = null;
        closeViewport();
        closeReport();
        if (adapter != null) adapter.setModel(Collections.emptyMap());
        published = Collections.emptyMap();
        stanzaModel = null;
        entered = false;
    }
}
