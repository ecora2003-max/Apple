package tv.applemusic.navigation.player;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.mode.LyricsScrollMode;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.LyricsPanelNavigation.AUXILIARY;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.LINES;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.PLAY;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.TITLE;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.TRANSPORT;

/** Binds the actual synchronized lyric lines and existing controls of the native song pane. */
public final class LyricsPanelOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final int LYRICS = 0x7f0a0736;
    private static final int PLAYER_CONTROLS = 0x7f0a08bd;
    private static final String PARENT = "com.apple.android.music.player.fragment.PlayerMainFragment";
    private static final String CAST = "com.apple.android.music.player.mediarouter.cast.CustomMediaRouteButton";
    private static final String FIXED = "lyrics-fixed";
    private static final String SCROLL = "lyrics-recycler";
    private static final Map<Object, LyricsPanelOwner> OWNERS = new IdentityHashMap<>();

    private final View root;
    private final ViewGroup recycler;
    private final View playerControls;
    private final Activity activity;
    private final Object sheet;
    private final Field state;
    private final LyricsNativeLines nativeLines;
    private final Runnable refreshFrame = this::refresh;
    private final List<Entry> fixed = new ArrayList<>();
    private final Map<Key, Control> controls = new HashMap<>();
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final LyricsScrollMode following;

    private BoundNavigationSession session;
    private RegisteredComponentAdapter adapter;
    private IndexedContainer indexed;
    private WindowRouteCoordinator.Handle handle;
    private ViewTreeObserver observer;
    private NavigationHistory.Frame restore;
    private Set<Key> lastAvailable = new HashSet<>();
    private boolean lastRtl;
    private boolean hidden;
    private boolean manual;
    private boolean needsModel = true;

    private LyricsPanelOwner(View root, ViewGroup recycler, Activity activity, Object sheet,
            Field state, LyricsNativeLines nativeLines) {
        this.root = root;
        this.recycler = recycler;
        this.activity = activity;
        this.sheet = sheet;
        this.state = state;
        this.nativeLines = nativeLines;
        following = new LyricsScrollMode(() -> {
            manual = true;
            return () -> {
                manual = false;
                nativeLines.resumeFollowing();
            };
        });
        playerControls = root.findViewById(PLAYER_CONTROLS);
        fixed(TITLE, "artwork", 0x7f0a0741);
        fixed(TITLE, "favorite", 0x7f0a06fb);
        fixed(TITLE, "more", 0x7f0a0700);
        fixed(TRANSPORT, "previous", 0x7f0a08ec);
        fixed(TRANSPORT, PLAY.item, 0x7f0a08b6);
        fixed(TRANSPORT, "next", 0x7f0a083e);
        fixed(AUXILIARY, "translation", 0x7f0a0b22);
        fixed(AUXILIARY, "lyrics", 0x7f0a08c1);
        fixed(AUXILIARY, "output", 0x7f0a076b);
        fixed(AUXILIARY, "queue", 0x7f0a08c3);
    }

    public static void attach(Object fragment, View root) {
        Activity activity = activity(root.getContext());
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
        View list = root.findViewById(LYRICS);
        if (!(list instanceof ViewGroup)) return;
        try {
            Object parent = fragment.getClass().getMethod("getParentFragment").invoke(fragment);
            if (parent == null || !PARENT.equals(parent.getClass().getName())) return;
            Object sheet = parent.getClass().getField("c").get(parent);
            if (sheet == null) return;
            Field state = sheet.getClass().getField("n0");
            if (state.getType() != int.class) return;
            LyricsNativeLines lines = new LyricsNativeLines((ViewGroup) list, fragment);
            LyricsPanelOwner owner = new LyricsPanelOwner(root, (ViewGroup) list, activity, sheet, state, lines);
            owner.hidden = (boolean) fragment.getClass().getMethod("isHidden").invoke(fragment);
            detach(fragment);
            OWNERS.put(fragment, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // Pin mismatch preserves original native input.
        }
    }

    public static void detach(Object fragment) {
        LyricsPanelOwner owner = OWNERS.remove(fragment);
        if (owner == null) return;
        owner.root.removeOnAttachStateChangeListener(owner);
        owner.onViewDetachedFromWindow(owner.root);
    }

    public static void hidden(Object fragment, boolean hidden) {
        LyricsPanelOwner owner = OWNERS.get(fragment);
        if (owner == null) return;
        owner.hidden = hidden;
        if (hidden) {
            if (owner.handle != null) owner.restore = owner.session.regions().capture();
            owner.removePanel();
        } else {
            owner.schedule();
        }
    }

    public static void sheetChanged(Object fragment) {
        LyricsPanelOwner owner = OWNERS.get(fragment);
        if (owner == null) return;
        if (owner.expanded()) owner.schedule();
        else if (owner.handle != null) {
            owner.restore = null;
            owner.removePanel();
        }
    }

    /** Called exactly at the original playback-driven positioning operation. */
    public static boolean followsPlayback(Object fragment) {
        LyricsPanelOwner owner = OWNERS.get(fragment);
        return owner == null || !owner.manual;
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return null;
    }

    private boolean expanded() {
        try {
            return state.getInt(sheet) == 3;
        } catch (IllegalAccessException ignored) {
            return false;
        }
    }

    private void fixed(String group, String item, int resource) {
        View view = root.findViewById(resource);
        if (view != null) fixed.add(new Entry(new Key(group, item), view));
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (session != null || !activity.getWindow().getDecorView().isAttachedToWindow()) return;
        session = AndroidWindowNavigation.forActivity(activity).session();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(FIXED, new StationaryPlayerContainer());
        PinnedRecyclerLayout nativeLayout = new PinnedRecyclerLayout(recycler, nativeLines::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                            Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(position(request));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                });
        indexed = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                following.beginManualNavigation();
                nativeLayout.realizeIndex(index, request);
            }
            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                return nativeLayout.scheduleRealizationTimeout(timeout);
            }
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                nativeLayout.plan(control, request, ready);
            }
            @Override public void cancel(FocusController.Request request) { nativeLayout.cancel(request); }
            @Override public int offset() { return nativeLayout.offset(); }
        });
        adapter.registerContainer(SCROLL, indexed);
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        root.removeCallbacks(refreshFrame);
        if (session == null) return;
        removePanel();
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        session = null;
    }

    @Override public void onGlobalLayout() { refresh(); }

    @Override public void onWindowFocusChanged(boolean focused) {
        if (!focused) following.resumeFollowing();
        context();
    }

    @Override public void onGlobalFocusChanged(View before, View after) {
        if (handle == null) return;
        Key key = adapter.nativeFocusedKey();
        if (key != null) {
            session.regions().focused(handle, key);
            if (LINES.equals(key.group)) following.beginManualNavigation();
            else if (!session.focus().hasPendingFocus()) following.resumeFollowing();
        }
        context();
    }

    private void schedule() {
        if (!root.isAttachedToWindow()) return;
        root.removeCallbacks(refreshFrame);
        root.postOnAnimation(refreshFrame);
    }

    private void refresh() {
        if (session == null) return;
        if (!expanded() || hidden || !root.isShown()) {
            if (handle != null) removePanel();
            return;
        }
        boolean registering = handle == null || !session.regions().isRegistered(handle);
        if (registering && !session.regions().canRegisterPanel()) return;
        try {
            long priorSong = nativeLines.generation();
            boolean modelChanged = nativeLines.refresh();
            if (priorSong != nativeLines.generation()) following.resumeFollowing();
            if (nativeLines.lineIds().isEmpty()) {
                if (handle != null) removePanel();
                return;
            }
            if (modelChanged || needsModel) installSlots();
            Map<Key, View> mounted = new HashMap<>();
            Set<Key> availability = new HashSet<>();
            List<Node> title = new ArrayList<>(), lyrics = new ArrayList<>(),
                    transport = new ArrayList<>(), auxiliary = new ArrayList<>();
            for (Entry entry : fixed) {
                boolean active = clickable(entry.key, entry.view);
                List<Node> row = TITLE.equals(entry.key.group) ? title
                        : TRANSPORT.equals(entry.key.group) ? transport : auxiliary;
                row.add(new Node(entry.key, "lyrics-control", active));
                if (active) {
                    mounted.put(entry.key, entry.view);
                    availability.add(entry.key);
                }
            }
            for (int i = 0; i < recycler.getChildCount(); i++) {
                // These direct children are the RecyclerView's native holder mounts.
                View child = recycler.getChildAt(i);
                int index = nativeLines.boundIndex(child);
                if (index >= 0) mounted.put(line(nativeLines.lineIds().get(index)), child);
            }
            nativeLines.lineIds().forEach((index, id) -> {
                Key key = line(id);
                View child = mounted.get(key);
                boolean available = child == null || clickable(key, child);
                lyrics.add(new Node(key, "timed-lyric-line", available));
                if (available) availability.add(key);
            });
            mounted.keySet().retainAll(availability);
            bindControls(mounted);

            Key entry = availability.contains(PLAY) ? PLAY : firstAvailable(title, lyrics, transport, auxiliary);
            if (entry == null) {
                if (handle != null) removePanel();
                return;
            }
            boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            if (registering) {
                handle = session.regions().registerPanel(
                        LyricsPanelNavigation.graph(title, lyrics, transport, auxiliary, entry, rtl),
                        adapter, entry, new ManualMode());
                if (session.regions().requestEntry(handle, restore)) restore = null;
            } else if (modelChanged || !lastAvailable.equals(availability) || rtl != lastRtl) {
                session.regions().updatePanel(handle,
                        LyricsPanelNavigation.graph(title, lyrics, transport, auxiliary, entry, rtl), entry);
            }
            lastAvailable = availability;
            lastRtl = rtl;
            for (Map.Entry<Integer, Long> slot : nativeLines.lineIds().entrySet()) {
                Key key = line(slot.getValue());
                if (mounted.containsKey(key)) indexed.onItemBound(key, slot.getKey());
            }
            context();
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            removePanel();
        }
    }

    @SafeVarargs
    private static Key firstAvailable(List<Node>... groups) {
        for (List<Node> group : groups) {
            for (Node node : group) if (node.available) return node.key;
        }
        return null;
    }

    private Key line(long id) { return LyricsPanelNavigation.line(nativeLines.generation(), id); }

    private void installSlots() {
        Map<Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (int i = 0; i < fixed.size(); i++) {
            slots.put(fixed.get(i).key, new RegisteredComponentAdapter.Slot(FIXED, i));
        }
        nativeLines.lineIds().forEach((index, id) ->
                slots.put(line(id), new RegisteredComponentAdapter.Slot(SCROLL, index)));
        adapter.setModel(slots);
        needsModel = false;
    }

    private void bindControls(Map<Key, View> mounted) {
        controls.entrySet().removeIf(entry -> {
            if (mounted.get(entry.getKey()) == entry.getValue().view) return false;
            entry.getValue().close();
            return true;
        });
        mounted.forEach((key, view) -> controls.computeIfAbsent(key, current -> new Control(key, view)));
    }

    private boolean clickable(Key key, View view) {
        return view.isAttachedToWindow() && view.isShown() && view.isEnabled() && view.getAlpha() > 0
                && view.isClickable() && (view.hasOnClickListeners()
                || "output".equals(key.item) && CAST.equals(view.getClass().getName()));
    }

    private boolean activate(Key key, View view) {
        if (!expanded() || hidden || !clickable(key, view)) return false;
        if (LINES.equals(key.group)) {
            try {
                int index = nativeLines.boundIndex(view);
                if (!nativeLines.isCurrent() || index < 0 || !key.equals(line(nativeLines.lineIds().get(index)))) {
                    return false;
                }
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }
        return view.performClick();
    }

    private RegisteredComponentAdapter.Plan position(FocusController.Request request) {
        Control control = controls.get(request.target.key);
        if (control == null || request.isCancelled() || !control.view.isFocused()) {
            return new RegisteredComponentAdapter.Plan(null, null, false);
        }
        following.beginManualNavigation();
        int top = recycler.getPaddingTop();
        int bottom = recycler.getHeight() - recycler.getPaddingBottom();
        if (playerControls != null && playerControls.isShown() && playerControls.getHeight() > 0) {
            int[] list = new int[2];
            int[] controlsTop = new int[2];
            recycler.getLocationInWindow(list);
            playerControls.getLocationInWindow(controlsTop);
            int boundary = controlsTop[1] - list[1];
            if (boundary > top) bottom = Math.min(bottom, boundary);
        }
        PositionPlanner.Span viewport = new PositionPlanner.Span(top, Math.max(top, bottom));
        int current = nativeLines.offset();
        int maximum = nativeLines.maximum();
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(viewport, 0, maximum, current);
        PositionPlanner.Span bounds = new PositionPlanner.Span(control.view.getTop(), control.view.getBottom());
        Integer previous = request.restoreFrame == null ? null : request.restoreFrame.scrollOffsets.get(SCROLL);
        double target;
        if (previous == null) {
            target = PositionPlanner.readingCenter(axis, bounds, bounds);
        } else {
            int restored = Math.max(0, Math.min(maximum, previous));
            int delta = current - restored;
            PositionPlanner.Span translated = new PositionPlanner.Span(bounds.leading + delta, bounds.trailing + delta);
            target = PositionPlanner.ensureVisible(new PositionPlanner.AxisSnapshot(viewport, 0, maximum, restored), translated);
        }
        NativeScrollAxis scroll = new NativeScrollAxis(nativeLines::offset, nativeLines::maximum,
                destination -> recycler.scrollBy(0, destination - nativeLines.offset()));
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(scroll, target),
                !ValueAnimator.areAnimatorsEnabled());
    }

    private void removePanel() {
        following.resumeFollowing();
        if (handle != null) session.regions().remove(handle);
        handle = null;
        context();
        controls.values().forEach(Control::close);
        controls.clear();
        lastAvailable.clear();
        needsModel = true;
    }

    private void context() { presentation.context(handle != null && session.regions().ownsInput(handle), true, false); }

    private final class ManualMode implements InputRouter.Target {
        @Override public InputRouter.Policy policy(InputRouter.Key key) {
            return manual && key == InputRouter.Key.BACK ? InputRouter.Policy.PRESS : InputRouter.Policy.DELEGATE;
        }

        @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
            if (key != InputRouter.Key.BACK || gesture != InputRouter.Gesture.PRESS) return;
            following.resumeFollowing();
            if (handle != null && lastAvailable.contains(PLAY)) session.regions().requestEntry(handle);
        }
    }

    private final class Control implements AutoCloseable {
        final View view;
        final int originalFocusable;
        final NativeViewControl control;

        Control(Key key, View view) {
            this.view = view;
            originalFocusable = view.getFocusable();
            if (!view.isFocusable()) view.setFocusable(true);
            control = new NativeViewControl(adapter, key, LyricsPanelNavigation.ROUTE,
                    LyricsPanelNavigation.SCOPE, view, () -> activate(key, view));
            control.bindPresentation(presentation, LINES.equals(key.group) ? FocusStyle.Role.LYRICS : FocusStyle.Role.ACTION,
                    null, () -> new AndroidViewFocusBinding.Flags(view.isSelected(), view.isActivated(), false, false),
                    new PlayerFocusBackground(view, !LINES.equals(key.group)));
        }

        @Override public void close() {
            control.close();
            if (view.getFocusable() != originalFocusable) view.setFocusable(originalFocusable);
        }
    }

    private static final class Entry {
        final Key key;
        final View view;

        Entry(Key key, View view) {
            this.key = key;
            this.view = view;
        }
    }
}
