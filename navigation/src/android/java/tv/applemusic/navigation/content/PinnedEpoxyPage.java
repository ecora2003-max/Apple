package tv.applemusic.navigation.content;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.detail.DetailNavigation;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.compose.PinnedTopComposeOwner;
import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.visual.AndroidViewFocusBackground;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Ports for the actual 1614 outer Epoxy lists and their declared nested Carousel. */
public final class PinnedEpoxyPage implements AutoCloseable, View.OnAttachStateChangeListener {
    private static final String TAG = "TVEpoxyContent";
    private static final long REALIZE_TIMEOUT = 1500L;
    private static final int CARD_ARTWORK = 0x7f0a067b;
    private static final int SHELF_TITLE_TEXT = 0x7f0a0655;
    private static final int TRACK_ARTWORK = 0x7f0a0685;
    private static final int[] CARD_LABELS = {0x7f0a0adb, 0x7f0a0a6f, 0x7f0a0a6e, 0x7f0a02e8, 0x7f0a02ea};
    private static final int[] TRACK_LABELS = {0x7f0a0ad7, 0x7f0a0a6d};
    private static final Map<Object, String> ROUTES = new WeakHashMap<>();
    private static final Map<Object, NavigationHistory.Frame> ROUTE_FRAMES = new WeakHashMap<>();
    private static int nextRoute;

    public interface Specification {
        Map<Key, ContentSections.Positioning> build(Model model, NavigationGraph.Builder graph)
                throws ReflectiveOperationException;
    }

    /** Resource IDs identify controls only inside an already proven holder. Zero means the native holder root. */
    public static final class Target {
        final Key key;
        final int row, column;
        final int[] resources;
        final Object parent, item;
        final FocusStyle.Role role;
        final FixedControl fixed;

        Target(Key key, int row, Object parent, int column, Object item, int[] resources,
                FocusStyle.Role role, FixedControl fixed) {
            this.key = key;
            this.row = row;
            this.parent = parent;
            this.column = column;
            this.item = item;
            this.resources = resources;
            this.role = role;
            this.fixed = fixed;
        }
    }

    private static final class FixedControl {
        final View view, drawing;
        final BooleanSupplier action, nativeInput;

        FixedControl(View view, View drawing, BooleanSupplier action, BooleanSupplier nativeInput) {
            this.view = view;
            this.drawing = drawing;
            this.action = action;
            this.nativeInput = nativeInput;
        }

        boolean available() {
            return view.isAttachedToWindow() && view.isLaidOut() && view.isShown() && view.isEnabled();
        }
    }

    /** Model order and identity come from the committed native adapter, never from mounted views. */
    public final class Model {
        public final List<?> rows;
        public final String name;
        private final Map<Key, Target> targets = new LinkedHashMap<>();
        private final Map<String, VisualUnit> visualUnits = new LinkedHashMap<>();
        private final Set<Key> nativeOk = new HashSet<>();
        private final Map<Key, EnumSet<Direction>> stops = new LinkedHashMap<>();
        private Key lastTrack, fullAlbum;
        private int trackEndRow = -1;
        private boolean deferEntry;

        public void trackSection(Key track, Key footer, int endRow) {
            lastTrack = track;
            fullAlbum = footer;
            trackEndRow = endRow;
        }

        private boolean movingDownTrack(FocusController.Request request) {
            Key target = request.target.key;
            return request.direction == Direction.DOWN && !request.alignToStart && trackEndRow >= 0
                    && lastTrack != null && (lastTrack.group.equals(target.group) || target.equals(fullAlbum));
        }

        Model(List<?> rows) { this.rows = rows; name = route; }

        public long id(Object model) throws ReflectiveOperationException { return api.id.getLong(model); }
        public int layout(Object model) throws ReflectiveOperationException {
            return (Integer) api.layout.invoke(model);
        }
        public long hash(String nativeId) throws ReflectiveOperationException {
            return (Long) api.hash.invoke(null, nativeId);
        }
        public Object property(Object model, String field) throws ReflectiveOperationException {
            return model.getClass().getField(field).get(model);
        }
        public Node row(String group, String id, int index, int resource, FocusStyle.Role role) {
            return row(group, id, index, role, resource);
        }
        public Node row(String group, String id, int index, FocusStyle.Role role, int... resources) {
            return add(group, id, index, -1, rows.get(index), resources, role);
        }
        public void waitForHeader(int index) throws ReflectiveOperationException {
            deferEntry = outer.holder(index, rows.get(index)) == null;
        }
        public Node card(String group, String id, int index, int childIndex, Object child, int resource) {
            return add(group, id, index, childIndex, child, new int[]{resource}, FocusStyle.Role.MEDIA);
        }
        /** A layout-owned view outside the RecyclerView, with its own exact native action. */
        public Node fixed(String group, String id, View view, View drawing, FocusStyle.Role role,
                BooleanSupplier action, BooleanSupplier nativeInput) {
            FixedControl control = new FixedControl(view, drawing, action, nativeInput);
            if (!control.available()) return null;
            Key key = new Key(route + "/" + group, id);
            if (targets.put(key, new Target(key, -1, null, -1, null, new int[0], role, control)) != null) {
                throw new IllegalArgumentException("Duplicate native key");
            }
            return new Node(key, role.name(), true);
        }
        private Node add(String group, String id, int index, int childIndex, Object item,
                int[] resources, FocusStyle.Role role) {
            Key key = new Key(route + "/" + group, id);
            if (targets.put(key, new Target(key, index, rows.get(index), childIndex,
                    item, resources, role, null)) != null) throw new IllegalArgumentException("Duplicate native key");
            return new Node(key, role.name(), true);
        }
        public boolean hasNativeAction(int row, int... resources) throws ReflectiveOperationException {
            View mounted = outer.holder(row, rows.get(row));
            String actionId = Arrays.toString(resources);
            if (mounted != null) {
                // Optional header controls are resolved only from the actual binding.
                View action = control(mounted, resources);
                headerActions.computeIfAbsent(id(rows.get(row)), key -> new LinkedHashMap<>())
                        .put(actionId, actionable(action));
            }
            Map<String, Boolean> known = headerActions.get(id(rows.get(row)));
            return known != null && Boolean.TRUE.equals(known.get(actionId));
        }
        /** Exact native model has a real original combined short/long click handler. */
        public void nativeCombinedOk(Node node) {
            if (node == null || !targets.containsKey(node.key)) throw new IllegalArgumentException("Unknown native action");
            nativeOk.add(node.key);
        }
        void stopAt(NavigationGraph.Builder graph, Key key, Direction direction) {
            if (!targets.containsKey(key)) throw new IllegalArgumentException("Unknown native boundary origin");
            if (stops.computeIfAbsent(key, unused -> EnumSet.noneOf(Direction.class)).add(direction)) {
                graph.edge(key, direction, Edge.stop());
            }
        }
        public void visualUnit(String group, int listIndex, int gapResource) {
            visualUnits.put(group, new VisualUnit(listIndex, gapResource));
        }
    }

    private static final class VisualUnit {
        final int list, gap;
        VisualUnit(int list, int gap) { this.list = list; this.gap = gap; }
    }

    private final Object fragment, controller, nativeAdapter;
    private final Activity activity;
    private final String route;
    private final boolean enterOnShow;
    private final int verticalGap;
    private final Specification specification;
    private final Api api;
    private final WindowRouteCoordinator coordinator;
    private final RegisteredComponentAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshSafely;
    private final Runnable reconcile = this::reconcile;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final Map<Long, Map<String, Boolean>> headerActions = new LinkedHashMap<>();
    private final Map<Key, Binding> bindings = new LinkedHashMap<>();
    private final Map<View, Watch> shelves = new IdentityHashMap<>();
    private final Map<String, Watch> mountedShelfIds = new LinkedHashMap<>();
    private final Map<String, Integer> shelfOffsets = new LinkedHashMap<>();
    private final Set<String> registeredContainers = new HashSet<>();
    private final Watch outer;
    private final Object modelListener;
    private final ViewTreeObserver.OnGlobalFocusChangeListener focusListener = (before, after) -> scheduleFocus();
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::scheduleRefresh;
    private final ViewTreeObserver.OnWindowFocusChangeListener windowListener = focused -> scheduleFocus();
    private ViewTreeObserver observer;
    private WindowRouteCoordinator.Handle handle;
    private Model current;
    private Map<Key, ContentSections.Positioning> positions = Collections.emptyMap();
    private Key publishedEntry, nativeInputKey;
    private boolean closed, started, didEnter;
    private FocusController.Request pending;
    private Consumer<Boolean> pendingCallback;
    private EpoxyFocusRealization realization;
    private NavigationHistory.Frame saved, beforeAction;
    private final Runnable timeout = () -> finish(false);

    public static PinnedEpoxyPage attach(Object fragment, View view, Object controller, Object adapter,
            String name, boolean enterOnShow, int verticalGap, Specification specification)
            throws ReflectiveOperationException {
        if (!(view instanceof ViewGroup)) return null;
        Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
        if (activity == null || !"com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                        != Configuration.UI_MODE_TYPE_TELEVISION) return null;
        AccessibilityManager accessibility = (AccessibilityManager)
                activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return null;
        String route = ROUTES.computeIfAbsent(fragment, key -> name + "/" + ++nextRoute);
        PinnedEpoxyPage page = new PinnedEpoxyPage(fragment, activity, (ViewGroup) view, controller,
                adapter, route, enterOnShow, verticalGap, specification);
        try {
            page.start();
            return page;
        } catch (ReflectiveOperationException | RuntimeException error) {
            page.close();
            throw error;
        }
    }

    private PinnedEpoxyPage(Object fragment, Activity activity, ViewGroup view, Object controller, Object nativeAdapter,
            String route, boolean enterOnShow, int verticalGap, Specification specification)
            throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        this.controller = controller;
        this.saved = ROUTE_FRAMES.remove(fragment);
        this.route = route;
        this.enterOnShow = enterOnShow;
        this.verticalGap = verticalGap;
        this.specification = specification;
        api = new Api(controller.getClass().getClassLoader());
        this.nativeAdapter = nativeAdapter;
        if (api.controllerAdapter.invoke(controller) != nativeAdapter
                || api.recyclerAdapter.invoke(view) != nativeAdapter) {
            throw new IllegalArgumentException("Controller and RecyclerView adapter differ");
        }
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        coordinator = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        registerContainer(route);
        outer = new Watch(view);
        modelListener = listener(api.buildListener, (name, args) -> {
            if ("a".equals(name)) scheduleRefresh();
        });
    }

    private void start() throws ReflectiveOperationException {
        api.addBuild.invoke(controller, modelListener);
        started = true;
        outer.start();
        outer.recycler.addOnAttachStateChangeListener(this);
        if (outer.recycler.isAttachedToWindow()) onViewAttachedToWindow(outer.recycler);
    }

    @Override public void onViewAttachedToWindow(View view) {
        observer = view.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(layoutListener);
        observer.addOnGlobalFocusChangeListener(focusListener);
        observer.addOnWindowFocusChangeListener(windowListener);
        scheduleRefresh();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        suspend();
        stopObserving();
    }

    private void stopObserving() {
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(layoutListener);
            observer.removeOnGlobalFocusChangeListener(focusListener);
            observer.removeOnWindowFocusChangeListener(windowListener);
        }
        observer = null;
    }

    private void scheduleRefresh() {
        if (!closed) {
            handler.removeCallbacks(refresh);
            handler.post(refresh);
        }
    }

    private void scheduleFocus() {
        if (!closed) {
            handler.removeCallbacks(reconcile);
            handler.post(reconcile);
        }
    }

    public void fixedInputChanged() { scheduleFocus(); }

    private void refreshSafely() {
        if (closed) return;
        try {
            refresh();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            suspend();
            Log.w(TAG, "Pinned model binding unavailable for " + route, stale);
        }
    }

    private void refresh() throws ReflectiveOperationException {
        if (!outer.recycler.isAttachedToWindow() || !outer.recycler.isShown() || !outer.recycler.isLaidOut()
                || api.recyclerAdapter.invoke(outer.recycler) != nativeAdapter) {
            suspend();
            return;
        }
        outer.captureMounted();
        List<?> nativeModels = (List<?>) api.models.invoke(nativeAdapter);
        Model next = new Model(new ArrayList<>(nativeModels));
        NavigationGraph.Builder builder = new NavigationGraph.Builder(route, "content");
        Map<Key, ContentSections.Positioning> nextPositions = specification.build(next, builder);
        NavigationGraph graph = builder.build();
        Node entry = graph.entry(key -> null);
        if (entry == null) {
            suspend();
            return;
        }
        Set<Key> top = new HashSet<>();
        Set<String> groups = new HashSet<>();
        Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        for (Target target : next.targets.values()) {
            if (graph.available(target.key) == null) throw new IllegalArgumentException("Unreachable native target");
            Set<Direction> stopped = next.stops.get(target.key);
            if ((stopped == null || !stopped.contains(Direction.UP))
                    && graph.move(target.key, Direction.UP, false, id -> null) == null) top.add(target.key);
            groups.add(target.key.group);
            String container = target.fixed != null ? route + ":fixed:" + target.key
                    : target.column < 0 ? route : shelfId(target.parent);
            registerContainer(container);
            slots.put(target.key, new RegisteredComponentAdapter.Slot(container, slotIndex(target)));
        }
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(top, groups,
                Collections.emptySet(), groups, null, next.nativeOk, Collections.emptyMap(),
                this::beforeNativeCombinedOk);
        boolean changed = !sameTopology(next, entry.key);
        current = next;
        positions = nextPositions;
        adapter.setModel(slots);
        bindMounted(next);
        if (!coordinator.isRegistered(handle)) {
            handle = coordinator.registerContent(graph, adapter, entry.key, exits);
        } else if (changed) {
            coordinator.updateContent(handle, graph, entry.key, exits);
        }
        publishedEntry = entry.key;
        if (saved != null && coordinator.requestEntry(handle, saved)) {
            saved = null;
            didEnter = true;
        } else if (saved == null && enterOnShow && !didEnter && !next.deferEntry) {
            didEnter = coordinator.requestEntry(handle);
        }
        advancePending();
        reconcile();
    }

    private boolean sameTopology(Model next, Key entry) {
        if (current == null || !Objects.equals(entry, publishedEntry)
                || !current.nativeOk.equals(next.nativeOk) || !current.stops.equals(next.stops)
                || !new ArrayList<>(current.targets.keySet()).equals(new ArrayList<>(next.targets.keySet()))) return false;
        for (Target target : next.targets.values()) {
            Target old = current.targets.get(target.key);
            if (old.row != target.row || old.column != target.column || !Arrays.equals(old.resources, target.resources)) return false;
        }
        return true;
    }

    private void bindMounted(Model next) throws ReflectiveOperationException {
        Map<Key, Mount> actual = new LinkedHashMap<>();
        Set<View> actions = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<Integer, View> rows = new LinkedHashMap<>();
        Set<View> activeShelves = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Target target : next.targets.values()) {
            if (target.fixed != null) {
                View view = target.fixed.view;
                if (target.fixed.available()) {
                    if (!actions.add(view)) throw new IllegalArgumentException("Two model keys claim one native action");
                    actual.put(target.key, new Mount(view, view, view));
                }
                continue;
            }
            if (!rows.containsKey(target.row)) rows.put(target.row, outer.holder(target.row, target.parent));
            View row = rows.get(target.row);
            if (row == null) continue;
            View holder = row;
            if (target.column >= 0) {
                if (!api.carousel.isInstance(row)) throw new IllegalArgumentException("Unexpected Carousel root");
                boolean firstCardInShelf = activeShelves.add(row);
                Watch watch = shelves.get(row);
                if (watch == null) {
                    watch = new Watch((ViewGroup) row);
                    watch.start();
                    shelves.put(row, watch);
                }
                if (firstCardInShelf) {
                    watch.captureMounted();
                    String id = shelfId(target.parent);
                    if (watch.shelfId != null && !watch.shelfId.equals(id)) mountedShelfIds.remove(watch.shelfId, watch);
                    watch.shelfId = id;
                    mountedShelfIds.put(id, watch);
                }
                holder = watch.holder(target.column, target.item);
            }
            View action = control(holder, target.resources);
            if (actionable(action) && action.isLaidOut()) {
                if (!actions.add(action)) throw new IllegalArgumentException("Two model keys claim one native action");
                actual.put(target.key, new Mount(action, row, holder));
            }
        }
        for (View shelf : new ArrayList<>(shelves.keySet())) {
            if (!activeShelves.contains(shelf)) retainOffsetAndClose(shelves.remove(shelf));
        }
        for (Key key : new ArrayList<>(bindings.keySet())) {
            Binding old = bindings.get(key);
            Mount mount = actual.get(key);
            if (mount == null || old.mount.view != mount.view || old.mount.holder != mount.holder
                    || old.mount.row != mount.row || !old.control.realized()) {
                bindings.remove(key).close();
            }
        }
        for (Map.Entry<Key, Mount> item : actual.entrySet()) {
            Binding existing = bindings.get(item.getKey());
            if (existing == null) bindings.put(item.getKey(), new Binding(next.targets.get(item.getKey()), item.getValue()));
            else existing.control.refreshPresentation();
        }
    }

    private boolean beforeNativeCombinedOk(Key key) {
        Binding binding = bindings.get(key);
        if (closed || current == null || !current.nativeOk.contains(key) || binding == null
                || !binding.mount.view.isFocused() || !actionable(binding.mount.view)) return false;
        if (!binding.matchesLiveMount()) return false;
        NavigationHistory.Frame origin = coordinator.capture();
        beforeAction = origin != null && route.equals(origin.route) ? origin : null;
        return beforeAction != null;
    }

    private void reconcile() {
        if (closed) return;
        Key focused = adapter.nativeFocusedKey();
        if (focused != null && beforeAction != null && beforeAction.focus != null
                && !focused.equals(beforeAction.focus.key)) beforeAction = null;
        if (focused != null) coordinator.focused(handle, focused);
        else coordinator.reconcile();
        updateFixedInput(focused);
        presentation.context(focused != null && coordinator.ownsInput(handle), true, reduceMotion());
    }

    private void updateFixedInput(Key focused) {
        if (current == null) return;
        Key owner = nativeInputKey == null ? focused : nativeInputKey;
        Target target = current.targets.get(owner);
        boolean wantsNativeInput = target != null && target.fixed != null && target.fixed.nativeInput.getAsBoolean();
        if (nativeInputKey == null) {
            if (wantsNativeInput && coordinator.setNativeInput(handle, true)) nativeInputKey = owner;
        } else if (!wantsNativeInput) {
            coordinator.setNativeInput(handle, false);
            nativeInputKey = null;
        }
    }

    private void suspend() {
        if (handle != null) {
            if (coordinator.ownsInput(handle)) rememberFrame(coordinator.capture());
            else rememberFrame(beforeAction);
            coordinator.remove(handle);
            handle = null;
        }
        nativeInputKey = null;
        finish(false);
        for (Binding binding : bindings.values()) binding.close();
        bindings.clear();
        for (Watch shelf : shelves.values()) retainOffsetAndClose(shelf);
        shelves.clear();
        beforeAction = null;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        suspend();
        if (saved != null) ROUTE_FRAMES.put(fragment, saved);
        stopObserving();
        outer.recycler.removeOnAttachStateChangeListener(this);
        outer.close();
        if (started) {
            try { api.removeBuild.invoke(controller, modelListener); }
            catch (ReflectiveOperationException error) { Log.w(TAG, "Could not release model listener", error); }
        }
    }

    private static boolean actionable(View view) {
        return view != null && view.isAttachedToWindow() && view.isShown() && view.isEnabled()
                && view.isClickable() && view.hasOnClickListeners();
    }

    private static View control(View root, int... resources) {
        View result = root;
        for (int resource : resources) {
            if (result == null) return null;
            if (resource != 0) result = result.findViewById(resource);
        }
        return result;
    }

    private static boolean reduceMotion() { return !ValueAnimator.areAnimatorsEnabled(); }

    private void registerContainer(String id) {
        if (registeredContainers.add(id)) adapter.registerContainer(id, new Container(id));
    }

    private String shelfId(Object nativeRow) throws IllegalAccessException {
        return route + ":shelf:" + api.id.getLong(nativeRow);
    }

    private static int slotIndex(Target target) {
        return target.fixed != null ? 0 : target.column < 0 ? target.row : target.column;
    }

    private void rememberFrame(NavigationHistory.Frame frame) {
        if (frame != null && route.equals(frame.route) && frame.focus != null
                && current != null && current.targets.containsKey(frame.focus.key)) saved = frame;
    }

    private void retainOffsetAndClose(Watch watch) {
        if (watch.shelfId != null && mountedShelfIds.remove(watch.shelfId, watch)) {
            shelfOffsets.put(watch.shelfId, scrollMetrics(watch.recycler, true)[0]);
        }
        watch.close();
    }

    private final class Container implements RegisteredComponentAdapter.Container {
        private final String id;
        Container(String id) { this.id = id; }
        @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
            finish(false);
            Target target = current == null ? null : current.targets.get(request.target.key);
            if (target == null || target.fixed != null || slotIndex(target) != index) {
                ready.accept(false);
                return;
            }
            pending = request;
            pendingCallback = ready;
            realization = new EpoxyFocusRealization(target.key, target.row, target.column);
            handler.postDelayed(timeout, REALIZE_TIMEOUT);
            try {
                advancePending();
            } catch (ReflectiveOperationException | RuntimeException stale) { finish(false); }
        }

        @Override public void cancel(FocusController.Request request) {
            if (pending == request) finish(false);
        }

        @Override public void position(RegisteredComponentAdapter.Control target, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            Binding binding = bindings.get(request.target.key);
            if (binding != null && binding.control == target && !request.isCancelled()) {
                try { ready.accept(measuredPlan(request, binding)); }
                catch (ReflectiveOperationException | RuntimeException stale) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, reduceMotion()));
                }
            }
        }

        @Override public int offset() {
            if (route.equals(id)) return scrollMetrics(outer.recycler, false)[0];
            Watch shelf = mountedShelfIds.get(id);
            return shelf == null ? shelfOffsets.getOrDefault(id, 0) : scrollMetrics(shelf.recycler, true)[0];
        }
    }

    private void advancePending() throws ReflectiveOperationException {
        if (pending == null || pending.isCancelled() || current == null) return;
        Target target = current.targets.get(pending.target.key);
        if (target == null) {
            finish(false);
            return;
        }
        Binding binding = bindings.get(target.key);
        View row = outer.holder(target.row, target.parent);
        Watch nested = shelves.get(row);
        boolean nestedReady = nested != null && api.recyclerAdapter.invoke(row) != null;
        boolean childAttached = nestedReady && nested.holder(target.column, target.item) != null;
        EpoxyFocusRealization.Step step = realization.observe(target.key, target.row, target.column,
                row != null, nestedReady, childAttached, binding != null && binding.control.realized() && binding.control.usable());
        switch (step) {
            case JUMP_ROW: api.jump.invoke(outer.recycler, target.row); break;
            case JUMP_CARD:
                clearDpadSnap(row);
                api.jump.invoke(row, target.column);
                break;
            case READY: finish(true); break;
            case INVALIDATED: finish(false); break;
            case WAIT: break;
        }
    }

    private void finish(boolean available) {
        Consumer<Boolean> callback = pendingCallback;
        pending = null;
        pendingCallback = null;
        realization = null;
        handler.removeCallbacks(timeout);
        if (callback != null) callback.accept(available);
    }

    private static final class Mount {
        final View view, row, holder;
        Mount(View view, View row, View holder) { this.view = view; this.row = row; this.holder = holder; }
    }

    private final class Binding implements AutoCloseable {
        final Target target;
        final Mount mount;
        final NativeViewControl control;
        final int originalFocusable;
        final boolean suppressDefaultHighlight, originalDefaultHighlight;
        final View heading;
        final Rect headingBox = new Rect();

        Binding(Target target, Mount mount) {
            this.target = target;
            this.mount = mount;
            View view = mount.view;
            originalFocusable = view.getFocusable();
            view.setFocusable(View.FOCUSABLE);
            boolean isCard = target.column >= 0;
            control = new NativeViewControl(adapter, target.key, route, "content", view, this::activate,
                    target.fixed == null && (target.role == FocusStyle.Role.MEDIA || isCard)
                            ? this::matchesLiveMount : () -> true);
            // The click may be nested in the card (for example the Power Swoosh). Scale the
            // verified card holder so its native artwork, labels and card surface move together.
            View scaleContent = isCard ? mount.holder : view;
            ContentSections.Positioning position = positions.get(target.key);
            boolean shelfLink = position != null && position.visualGroup != null && target.role == FocusStyle.Role.LINK;
            heading = shelfLink ? view.findViewById(SHELF_TITLE_TEXT) : null;
            originalDefaultHighlight = view.getDefaultFocusHighlightEnabled();
            boolean footer = target.key.equals(current.fullAlbum);
            suppressDefaultHighlight = heading != null || footer;
            if (suppressDefaultHighlight) view.setDefaultFocusHighlightEnabled(false);
            View drawing = footer ? mount.row : target.fixed == null ? view : target.fixed.drawing;
            AndroidViewFocusBinding.Drawing appearance = heading == null
                    ? new ContentDrawing(drawing, scaleContent, target.role, isCard)
                    : new AndroidViewFocusBackground(mount.row, ContentDrawing.GRAY.getDefaultColor(),
                            false, this::headingBounds);
            control.bindPresentation(presentation, target.role, scaleContent,
                    () -> new AndroidViewFocusBinding.Flags(view.isSelected(), view.isActivated(), false, false),
                    appearance, mount.holder, mount.row);
        }

        private Rect headingBounds() {
            if (!heading.isShown() || heading.getParent() != mount.view
                    || (mount.view != mount.row && mount.view.getParent() != mount.row)) {
                headingBox.setEmpty();
                return headingBox;
            }
            heading.getDrawingRect(headingBox);
            ((ViewGroup) mount.row).offsetDescendantRectToMyCoords(heading, headingBox);
            float density = heading.getResources().getDisplayMetrics().density;
            headingBox.inset(-Math.round(8 * density), -Math.round(4 * density));
            return headingBox;
        }

        private boolean matchesLiveMount() {
            Target live = current == null ? null : current.targets.get(target.key);
            if (closed || live == null || live.fixed != null) return false;
            try {
                if (!matchesCommitted(nativeAdapter, live.row, live.parent) || outer.verified(live.row, live.parent,
                        api.atIndex.invoke(outer.recycler, live.row)) != mount.row) return false;
                if (live.column < 0) return true;
                Watch shelf = shelves.get(mount.row);
                return shelf != null && matchesCommitted(api.recyclerAdapter.invoke(mount.row), live.column, live.item)
                        && shelf.verified(live.column, live.item, api.atIndex.invoke(mount.row, live.column)) == mount.holder
                        && control(mount.holder, live.resources) == mount.view;
            } catch (ReflectiveOperationException unavailable) { return false; }
        }

        private boolean activate() {
            if (closed || bindings.get(target.key) != this || !mount.view.isFocused()) return false;
            Target live = current.targets.get(target.key);
            if (live != null && live.fixed != null) {
                boolean invoked = live.fixed.view == mount.view && live.fixed.available()
                        && live.fixed.action.getAsBoolean();
                if (invoked) reconcile();
                return invoked;
            }
            if (!actionable(mount.view) || !matchesLiveMount()) return false;
            NavigationHistory.Frame origin = coordinator.capture();
            beforeAction = origin != null && route.equals(origin.route) ? origin : null;
            boolean invoked = mount.view.performClick();
            if (!invoked) beforeAction = null;
            return invoked;
        }

        @Override public void close() {
            control.close();
            if (suppressDefaultHighlight && !mount.view.getDefaultFocusHighlightEnabled()) {
                mount.view.setDefaultFocusHighlightEnabled(originalDefaultHighlight);
            }
            if (mount.view.getFocusable() == View.FOCUSABLE) mount.view.setFocusable(originalFocusable);
        }
    }

    /** Focus belongs to the native action; only the verified media artwork and labels are dimmed. */
    private static final class ContentDrawing implements AndroidViewFocusBinding.Drawing {
        private static final ColorStateList GRAY = ColorStateList.valueOf(Color.rgb(96, 96, 96));
        private final AndroidViewFocusTint tint;
        private final ImageView artwork;
        private final List<TextView> labels = new ArrayList<>();
        private ColorFilter applied;
        private double brightness = 1;

        ContentDrawing(View view, View content, FocusStyle.Role role, boolean card) {
            tint = new AndroidViewFocusTint(view, GRAY, role == FocusStyle.Role.OPTION);
            View nativeArtwork = role == FocusStyle.Role.MEDIA
                    ? content.findViewById(card ? CARD_ARTWORK : TRACK_ARTWORK) : null;
            artwork = nativeArtwork instanceof ImageView ? (ImageView) nativeArtwork : null;
            if (role == FocusStyle.Role.MEDIA) {
                for (int id : card ? CARD_LABELS : TRACK_LABELS) {
                    View label = content.findViewById(id);
                    if (label instanceof TextView) labels.add((TextView) label);
                }
            }
        }

        @Override public void present(FocusStyle.Presentation value) {
            tint.present(value);
            if (value.contentBrightness >= 1) {
                clearBrightness();
                return;
            }
            if (applied == null || brightness != value.contentBrightness) {
                clearBrightness();
                brightness = value.contentBrightness;
                float factor = (float) brightness;
                ColorMatrix matrix = new ColorMatrix();
                matrix.setScale(factor, factor, factor, 1);
                applied = new ColorMatrixColorFilter(matrix);
            }
            if (artwork != null && artwork.getDrawable() != null && artwork.getColorFilter() == null) {
                artwork.setColorFilter(applied);
            }
            for (TextView label : labels) {
                if (label.getPaint().getColorFilter() == null) {
                    label.getPaint().setColorFilter(applied);
                    label.invalidate();
                }
            }
        }

        @Override public void clear() {
            tint.clear();
            clearBrightness();
        }

        private void clearBrightness() {
            if (applied == null) return;
            if (artwork != null && artwork.getColorFilter() == applied) artwork.clearColorFilter();
            for (TextView label : labels) {
                if (label.getPaint().getColorFilter() == applied) {
                    label.getPaint().setColorFilter(null);
                    label.invalidate();
                }
            }
            applied = null;
            brightness = 1;
        }
    }

    private boolean matchesCommitted(Object nativeListAdapter, int index, Object expected)
            throws ReflectiveOperationException {
        if (!api.epoxyAdapter.isInstance(nativeListAdapter)) return false;
        List<?> rows = (List<?>) api.models.invoke(nativeListAdapter);
        return index >= 0 && index < rows.size() && matchesModel(rows.get(index), expected);
    }

    private boolean matchesModel(Object bound, Object expected) throws IllegalAccessException {
        return bound != null && bound.getClass() == expected.getClass()
                && api.id.getLong(bound) == api.id.getLong(expected)
                && (bound == expected || expected.equals(bound));
    }

    private final class Watch implements AutoCloseable {
        final ViewGroup recycler;
        final Object callbacks;
        final Set<View> mounted = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<Integer, Object> attached = new LinkedHashMap<>();
        String shelfId;

        Watch(ViewGroup recycler) {
            this.recycler = recycler;
            callbacks = listener(api.childListener, (name, args) -> {
                if ("d".equals(name)) mounted.add((View) args[0]);
                if ("b".equals(name)) mounted.remove(args[0]);
                scheduleRefresh();
            });
        }

        void start() throws ReflectiveOperationException {
            api.addChild.invoke(recycler, callbacks);
            // Synchronize only the natively mounted direct holder callbacks on a carousel
            // that has already been attached. No descendant discovery or coordinate search.
            for (int index = 0; index < recycler.getChildCount(); index++) mounted.add(recycler.getChildAt(index));
        }

        void captureMounted() throws ReflectiveOperationException {
            attached.clear();
            for (View view : mounted.toArray(new View[0])) {
                if (view.getParent() != recycler || !view.isAttachedToWindow()) continue;
                Object holder = api.forRoot.invoke(recycler, view);
                if (!api.epoxyHolder.isInstance(holder)) continue;
                int index = (Integer) api.holderIndex.invoke(holder);
                if (index >= 0 && api.atIndex.invoke(recycler, index) == holder) attached.put(index, holder);
            }
        }

        View holder(int index, Object expected) throws ReflectiveOperationException {
            return verified(index, expected, attached.get(index));
        }

        View verified(int index, Object expected, Object holder) throws ReflectiveOperationException {
            if (!api.epoxyHolder.isInstance(holder) || (Integer) api.holderIndex.invoke(holder) != index) return null;
            View view = (View) api.holderRoot.get(holder);
            Object bound = api.holderModel.get(holder);
            if (!mounted.contains(view) || view.getParent() != recycler || !view.isAttachedToWindow()
                    || !matchesModel(bound, expected)) return null;
            return view;
        }

        @Override public void close() {
            try {
                Object listeners = api.childListeners.get(recycler);
                if (listeners instanceof List) ((List<?>) listeners).remove(callbacks);
            } catch (ReflectiveOperationException error) { Log.w(TAG, "Could not release holder callbacks", error); }
            mounted.clear();
            attached.clear();
        }
    }

    private static final class Api {
        final Class<?> carousel, epoxyHolder, epoxyAdapter, buildListener, childListener;
        final Field id, holderModel, holderRoot, childListeners;
        final ShelfScrollApi shelfScroll;
        final Method models, layout, hash, addBuild, removeBuild, controllerAdapter, recyclerAdapter,
                atIndex, forRoot, holderIndex, addChild, jump, stop;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> recycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
            Class<?> holder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
            Class<?> controller = Class.forName("com.airbnb.epoxy.r", false, loader);
            Class<?> model = Class.forName("com.airbnb.epoxy.w", false, loader);
            carousel = Class.forName("com.apple.android.music.common.recyclerview.AbsolutePeekCarousel", false, loader);
            epoxyHolder = Class.forName("com.airbnb.epoxy.K", false, loader);
            buildListener = Class.forName("com.airbnb.epoxy.d0", false, loader);
            childListener = Class.forName("androidx.recyclerview.widget.RecyclerView$p", false, loader);
            id = model.getField("a");
            layout = model.getMethod("l");
            hash = Class.forName("Ci.e", false, loader).getMethod("f", CharSequence.class);
            holderRoot = holder.getField("a");
            holderModel = epoxyHolder.getField("u");
            childListeners = recycler.getField("i0");
            addBuild = controller.getMethod("addModelBuildListener", buildListener);
            removeBuild = controller.getMethod("removeModelBuildListener", buildListener);
            controllerAdapter = controller.getMethod("getAdapter");
            epoxyAdapter = Class.forName("com.airbnb.epoxy.s", false, loader);
            models = epoxyAdapter.getMethod("x");
            recyclerAdapter = recycler.getMethod("getAdapter");
            ShelfScrollApi pinnedShelf = null;
            try { pinnedShelf = new ShelfScrollApi(loader, recycler); }
            catch (ReflectiveOperationException unavailable) { Log.w(TAG, "Native shelf placement unavailable", unavailable); }
            shelfScroll = pinnedShelf;
            atIndex = recycler.getMethod("J", int.class);
            forRoot = recycler.getMethod("N", View.class);
            holderIndex = holder.getMethod("b");
            addChild = recycler.getMethod("h", childListener);
            jump = recycler.getMethod("q0", int.class);
            stop = recycler.getMethod("y0");
        }
    }

    private static final class ShelfScrollApi {
        final Class<?> shelfSnap;
        final Method flingListener, layoutManager, decoratedBounds;
        final Field snapRecycler, snapCallback, snapMoved;

        ShelfScrollApi(ClassLoader loader, Class<?> recycler) throws ReflectiveOperationException {
            shelfSnap = Class.forName("c8.e", false, loader);
            Class<?> snapHelper = Class.forName("androidx.recyclerview.widget.G", false, loader);
            snapRecycler = snapHelper.getField("a");
            snapCallback = snapHelper.getField("c");
            snapMoved = snapCallback.getType().getField("a");
            flingListener = recycler.getMethod("getOnFlingListener");
            layoutManager = recycler.getMethod("getLayoutManager");
            decoratedBounds = layoutManager.getReturnType().getMethod("N", Rect.class, View.class);
        }
    }

    private interface Event { void accept(String name, Object[] args); }

    private static Object listener(Class<?> type, Event event) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: event.accept(method.getName(), args); return null;
            }
        });
    }

    private RegisteredComponentAdapter.Plan measuredPlan(FocusController.Request request, Binding binding)
            throws ReflectiveOperationException {
        ContentSections.Positioning policy = positions.get(binding.target.key);
        if (policy == null || binding.target.fixed != null) {
            return new RegisteredComponentAdapter.Plan(null, null, reduceMotion());
        }
        View recycler = outer.recycler;
        View focused = binding.mount.view;
        View row = binding.mount.row;
        PositionController.Placement horizontal = null, vertical = null;
        if (binding.target.column >= 0 && policy.shelfLeading) {
            clearDpadSnap(row);
            api.stop.invoke(row);
            Span card = span(binding.mount.holder, row, true);
            Span viewport = viewport(row, true);
            int[] metrics = scrollMetrics(row, true);
            metrics[1] = shelfMaximum(row, metrics);
            PositionPlanner.AxisSnapshot axis = axis(viewport, metrics);
            String shelf = shelfId(binding.target.parent);
            Integer oldOffset = restore(request, shelf);
            double desired = oldOffset == null
                    ? PositionPlanner.shelfLeading(axis, card, span(focused, row, true), viewport.leading)
                    : PositionPlanner.ensureVisible(axis(viewport, metrics, oldOffset), shifted(card, metrics[0] - oldOffset));
            horizontal = placement(row, binding.mount.holder, focused, true, metrics, desired, null);
        }
        // Read the current native offset after canceling any earlier placement.
        api.stop.invoke(recycler);
        Span viewport = viewport(recycler, false);
        View surface = binding.target.column >= 0 ? binding.mount.holder
                : binding.target.key.equals(current.fullAlbum) ? row : focused;
        Span focusBounds = span(surface, recycler, false);
        if (binding.heading != null) {
            Span holder = span(binding.mount.row, recycler, false);
            Rect heading = binding.headingBounds();
            if (!heading.isEmpty()) focusBounds = new Span(holder.leading + heading.top, holder.leading + heading.bottom);
        } else if (binding.target.column >= 0) {
            double outset = focusBounds.length() * (FocusStyle.FOCUSED_SCALE - 1) / 2;
            focusBounds = new Span(focusBounds.leading - outset, focusBounds.trailing + outset);
        }
        vertical = verticalPlacement(request, binding, policy, recycler, row, focused, viewport, focusBounds);
        return new RegisteredComponentAdapter.Plan(horizontal, vertical, reduceMotion());
    }

    private PositionController.Placement verticalPlacement(FocusController.Request request, Binding binding,
            ContentSections.Positioning policy, View recycler, View row, View focused,
            Span viewport, Span focusBounds) throws ReflectiveOperationException {
        int[] metrics = scrollMetrics(recycler, false);
        PositionPlanner.AxisSnapshot axis = axis(viewport, metrics);
        Integer oldOffset = restore(request, route);
        double desired;
        if (oldOffset != null) {
            desired = PositionPlanner.ensureVisible(axis(viewport, metrics, oldOffset),
                    shifted(focusBounds, metrics[0] - oldOffset));
        } else if (request.alignToStart) {
            desired = PositionPlanner.absoluteStart(axis);
        } else if (DetailNavigation.keepTrackFooterPosition(request.source, binding.target.key,
                current.lastTrack, current.fullAlbum)) {
            desired = PositionPlanner.ensureVisible(axis, focusBounds);
        } else if (policy.vertical == ContentSections.Anchor.ROW_BOTTOM) {
            desired = PositionPlanner.rowBottom(axis, span(row, recycler, false), focusBounds, gap(verticalGap));
        } else if (policy.vertical == ContentSections.Anchor.VISUAL_GROUP_BOTTOM) {
            VisualUnit unit = current.visualUnits.get(policy.visualGroup);
            if (unit == null) return null;
            View carousel = rowAt(unit.list);
            Span body = carousel == null || carousel.getHeight() == 0 ? null : span(carousel, recycler, false);
            desired = PositionPlanner.shelfBodyBottom(axis, body, focusBounds, gap(unit.gap),
                    policy.sharesShelf(positions.get(request.source)));
        } else {
            desired = PositionPlanner.ensureVisible(axis, focusBounds);
        }
        DoubleBinaryOperator bound = null;
        if (current.movingDownTrack(request)) {
            int margin = gap(verticalGap);
            // Recheck the exact native end holder on each frame, including a just-attached row.
            bound = (offset, proposed) -> {
                if (request.isCancelled() || closed || current == null || !current.movingDownTrack(request)) return offset;
                PositionPlanner.AxisSnapshot live = new PositionPlanner.AxisSnapshot(viewport(recycler, false),
                        0, metrics[1], offset);
                return PositionPlanner.trackGroupDown(live, proposed, measuredTrackEnd(recycler), margin);
            };
            desired = bound.applyAsDouble(metrics[0], desired);
        }
        return placement(recycler, binding.mount.row, focused, false, metrics, desired, bound);
    }

    private Span measuredTrackEnd(View recycler) {
        int index = current.trackEndRow;
        Object model = current.rows.get(index);
        try {
            if (!matchesCommitted(nativeAdapter, index, model)) return null;
            View end = outer.verified(index, model, api.atIndex.invoke(recycler, index));
            return end != null && end.isLaidOut() && !end.isLayoutRequested() && end.getHeight() > 0
                    ? span(end, recycler, false) : null;
        } catch (ReflectiveOperationException unavailable) {
            return null;
        }
    }

    private View rowAt(int index) throws ReflectiveOperationException {
        return index >= 0 ? outer.holder(index, current.rows.get(index)) : null;
    }

    private static Integer restore(FocusController.Request request, String container) {
        return request.restoreFrame == null ? null : request.restoreFrame.scrollOffsets.get(container);
    }

    private int gap(int resource) {
        return resource == 0 ? 0 : activity.getResources().getDimensionPixelSize(resource);
    }

    private static PositionPlanner.AxisSnapshot axis(Span viewport, int[] metrics) {
        return axis(viewport, metrics, metrics[0]);
    }

    private static PositionPlanner.AxisSnapshot axis(Span viewport, int[] metrics, int current) {
        return new PositionPlanner.AxisSnapshot(viewport, 0, metrics[1], current);
    }

    private static Span shifted(Span bounds, int shift) {
        return new Span(bounds.leading + shift, bounds.trailing + shift);
    }

    private Span viewport(View recycler, boolean horizontal) {
        int minimum = horizontal ? recycler.getPaddingStart() : recycler.getPaddingTop();
        int end = horizontal ? recycler.getWidth() - recycler.getPaddingEnd()
                : recycler.getHeight() - recycler.getPaddingBottom();
        Rect visible = new Rect();
        if (!recycler.getLocalVisibleRect(visible)) return new Span(minimum, minimum);
        if (!horizontal) {
            minimum = Math.max(minimum, visible.top);
            end = Math.min(end, visible.bottom);
        } else if (recycler.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            minimum = Math.max(minimum, recycler.getWidth() - visible.right);
            end = Math.min(end, recycler.getWidth() - visible.left);
        } else {
            minimum = Math.max(minimum, visible.left);
            end = Math.min(end, visible.right);
        }
        Span available = new Span(minimum, Math.max(end, minimum));
        if (horizontal || recycler.getWindowToken() == null || !recycler.getWindowToken().equals(
                activity.getWindow().getDecorView().getWindowToken())) return available;
        int[] location = new int[2];
        recycler.getLocationInWindow(location);
        int header = PinnedTopComposeOwner.bottomInWindow(activity);
        int footer = MiniPlayerOwner.topInWindow(activity);
        return PositionPlanner.contentViewport(available,
                header < 0 ? available.leading : header - location[1],
                footer < 0 ? available.trailing : footer - location[1]);
    }

    /** Cancel only the original idle snap queued by D-pad scrolling. Native flings keep their listener. */
    private void clearDpadSnap(View recycler) {
        ShelfScrollApi shelf = api.shelfScroll;
        if (shelf == null || recycler.isInTouchMode()) return;
        try {
            Object snap = shelf.flingListener.invoke(recycler);
            if (snap != null && snap.getClass() == shelf.shelfSnap && shelf.snapRecycler.get(snap) == recycler) {
                shelf.snapMoved.setBoolean(shelf.snapCallback.get(snap), false);
            }
        } catch (ReflectiveOperationException unavailable) {
            Log.w(TAG, "Native carousel snap state unavailable", unavailable);
        }
    }

    private int shelfMaximum(View recycler, int[] metrics) throws ReflectiveOperationException {
        ShelfScrollApi shelf = api.shelfScroll;
        Watch watch = shelves.get(recycler);
        if (shelf == null || watch == null) return metrics[1];
        Object adapter = api.recyclerAdapter.invoke(recycler);
        if (!api.epoxyAdapter.isInstance(adapter)) return metrics[1];
        List<?> models = (List<?>) api.models.invoke(adapter);
        int last = models.size() - 1;
        if (last < 0) return metrics[1];
        View end = watch.verified(last, models.get(last), api.atIndex.invoke(recycler, last));
        Object manager = shelf.layoutManager.invoke(recycler);
        if (end == null || !end.isLaidOut() || end.isLayoutRequested() || manager == null) return metrics[1];
        Rect decorated = new Rect();
        shelf.decoratedBounds.invoke(manager, decorated, end);
        int trailing = recycler.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                ? recycler.getWidth() - decorated.left : decorated.right;
        return PositionPlanner.shelfMaximum(metrics[0], trailing, recycler.getWidth() - recycler.getPaddingEnd());
    }

    /** Layout positions are used only for placement of an already selected, verified target. */
    private static Span span(View target, View recycler, boolean horizontal) {
        int start = 0;
        View current = target;
        while (current != recycler) {
            if (!(current.getParent() instanceof View)) throw new IllegalStateException("Detached measured target");
            View parent = (View) current.getParent();
            start += horizontal ? current.getLeft() - parent.getScrollX() : current.getTop() - parent.getScrollY();
            current = parent;
        }
        int size = horizontal ? target.getWidth() : target.getHeight();
        if (horizontal && recycler.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            start = recycler.getWidth() - start - size;
        }
        return new Span(start, start + size);
    }

    private static int[] scrollMetrics(View recycler, boolean horizontal) {
        String axis = horizontal ? "Horizontal" : "Vertical";
        try {
            Class<?> type = recycler.getClass();
            int offset = (Integer) type.getMethod("compute" + axis + "ScrollOffset").invoke(recycler);
            int extent = (Integer) type.getMethod("compute" + axis + "ScrollExtent").invoke(recycler);
            int range = (Integer) type.getMethod("compute" + axis + "ScrollRange").invoke(recycler);
            return new int[]{Math.max(0, offset), Math.max(offset, range - extent)};
        } catch (ReflectiveOperationException unavailable) {
            return new int[]{0, 0};
        }
    }

    private PositionController.Placement placement(View recycler, View anchor, View focused,
            boolean horizontal, int[] metrics, double desired, DoubleBinaryOperator bound) {
        double initialAnchor = span(anchor, recycler, horizontal).leading;
        int orientation = horizontal && recycler.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
        double[] last = {metrics[0]};
        java.util.function.DoubleSupplier actual = () -> {
            if (focused.isFocused() && anchor.isAttachedToWindow()) {
                try { last[0] = metrics[0] + initialAnchor - span(anchor, recycler, horizontal).leading; }
                catch (IllegalStateException detached) { /* Keep the last measured value. */ }
            }
            return last[0];
        };
        NativeScrollAxis nativeAxis = new NativeScrollAxis(actual, () -> metrics[1], requested -> {
            if (!focused.isFocused() || !anchor.isAttachedToWindow()) return;
            double offset = actual.getAsDouble();
            double allowed = bound == null ? requested : bound.applyAsDouble(offset, requested);
            int delta = orientation * (int) Math.round(allowed - offset);
            if (delta == 0) return;
            if (horizontal) {
                // RecyclerView applies the physical limit, independently of its estimated scrollbar metrics.
                recycler.scrollBy(delta, 0);
                clearDpadSnap(recycler);
            } else if (recycler.canScrollVertically(Integer.signum(delta))) {
                recycler.scrollBy(0, delta);
            }
        });
        return new PositionController.Placement(nativeAxis, desired);
    }
}
