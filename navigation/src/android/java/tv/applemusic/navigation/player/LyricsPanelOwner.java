package tv.applemusic.navigation.player;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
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
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.LyricsPanelNavigation.ARTIST;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.AUXILIARY;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.LINES;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.PLAY;
import static tv.applemusic.navigation.player.LyricsPanelNavigation.SEEK;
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
    private final LyricsNativeControls nativeControls;
    private final BottomHost bottomHost = new BottomHost();
    private final LyricsControlsMode controlsMode = new LyricsControlsMode(bottomHost);
    private final NativeEditMode seekEdit = new NativeEditMode();
    private NavigationHistory.Frame verseOrigin;
    private long originSong;
    private boolean bottomGraph, rendererReady, returning;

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
    private FocusController.Request realizingVerse;
    private LyricsVerseFollow.PlaybackStep playbackStep;
    private boolean returningWindow;
    private boolean needsModel = true;

    private LyricsPanelOwner(Object fragment, View root, ViewGroup recycler, Activity activity, Object sheet,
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
        nativeControls = LyricsNativeControls.bind(fragment, root, playerControls, this::seekEligible);
        if (nativeControls != null) fixed.add(new Entry(SEEK, nativeControls.seek));
        fixed(TITLE, "artwork", 0x7f0a0741);
        fixed(TITLE, ARTIST.item, 0x7f0a0793);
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
            LyricsPanelOwner owner = new LyricsPanelOwner(fragment, root, (ViewGroup) list, activity, sheet, state, lines);
            owner.hidden = (boolean) fragment.getClass().getMethod("isHidden").invoke(fragment);
            detach(fragment);
            OWNERS.put(fragment, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // Pin mismatch preserves original native input.
        }
    }

    /** Only the original timeout and the original Recycler's automatic animation call these gates. */
    public static boolean holdNativeTimer(Object fragment) {
        return holdNativeVisibility(fragment, View.INVISIBLE);
    }

    public static boolean holdNativeVisibility(Object fragment, int visibility) {
        if (visibility != View.INVISIBLE) return false;
        LyricsPanelOwner owner = OWNERS.get(fragment);
        if (owner == null || !owner.controlsMode.holds() || !owner.tvInput() || owner.nativeControls == null
                || !owner.nativeControls.ownsTimeline() || owner.handle == null) return false;
        // While opening, the native confirmed line still owns input. Once open, require a real controls key.
        return owner.session.regions().ownsInput(owner.handle) && (owner.controlsMode.opening()
                || owner.lowerKey(owner.session.focus().confirmedFocus()));
    }

    private boolean tvInput() {
        AccessibilityManager service = activity.getSystemService(AccessibilityManager.class);
        return session != null && expanded() && !hidden && root.isShown() && root.hasWindowFocus()
                && !root.isInTouchMode() && (service == null || !service.isTouchExplorationEnabled());
    }

    private boolean lowerKey(Key key) {
        return key != null && (SEEK.equals(key) || TRANSPORT.equals(key.group) || AUXILIARY.equals(key.group));
    }

    private boolean seekEligible() {
        return nativeControls != null && controlsMode.holds() && tvInput() && nativeControls.ownsTimeline()
                && nativeControls.visible(nativeControls.seek) && (!seekEdit.isActive() || exact(SEEK));
    }

    private boolean exact(Key key) {
        return key != null && handle != null && tvInput() && session.regions().ownsInput(handle)
                && !session.focus().hasPendingFocus() && key.equals(session.focus().confirmedFocus())
                && key.equals(adapter.nativeFocusedKey());
    }

    private final class BottomHost implements LyricsControlsMode.Host {
        @Override public boolean canOpenFromLine() {
            Key key = session == null ? null : session.focus().confirmedFocus();
            return !returning && key != null && LINES.equals(key.group) && exact(key) && nativeControls != null
                    && nativeControls.ownsTimeline();
        }
        @Override public boolean onSeek() { return exact(SEEK); }
        @Override public void nextLine() { session.focus().move(NavigationGraph.Direction.DOWN, false); }
        @Override public boolean show() {
            verseOrigin = manual ? session.regions().captureFocusedOrigin() : null;
            if (manual && verseOrigin == null) return false;
            playbackStep = null;
            originSong = nativeLines.generation();
            rendererReady = false;
            return nativeControls.reveal(() -> {
                rendererReady = true;
                schedule();
            });
        }
        @Override public void hide() {
            seekEdit.invalidate();
            rendererReady = false;
            returning = true;
            nativeControls.hide();
            schedule();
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
        if (owner == null) return true;
        if (!owner.manual && (owner.realizingVerse == null || owner.realizingVerse.isCancelled())) {
            owner.onNativePlaybackPosition();
            return true;
        }
        try {
            if (owner.nativeLines.isCurrent()) return false;
        } catch (ReflectiveOperationException stale) {
            // The next playback model must retain its own original positioning.
        }
        owner.realizingVerse = null;
        owner.following.resumeFollowing();
        return true;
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
                if (LyricsVerseFollow.isVerseStep(request.source, request.target.key, request.direction)) {
                    realizingVerse = request;
                }
                nativeLayout.realizeIndex(index, request);
            }
            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                return nativeLayout.scheduleRealizationTimeout(timeout);
            }
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                realizingVerse = null;
                positionConfirmedVerse(nativeLayout, control, request, ready);
            }
            @Override public void cancel(FocusController.Request request) {
                if (realizingVerse == request) realizingVerse = null;
                nativeLayout.cancel(request);
            }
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
        if (!focused) {
            seekEdit.invalidate();
            realizingVerse = null;
            playbackStep = null;
            returningWindow = true;
        } else schedule();
        context();
    }

    @Override public void onGlobalFocusChanged(View before, View after) {
        if (handle == null) return;
        Key key = adapter.nativeFocusedKey();
        if (key != null) {
            session.regions().focused(handle, key);
            if (!LINES.equals(key.group)) playbackStep = null;
            Control binding = controls.get(key);
            if (manual && LINES.equals(key.group) && before != after && binding != null && binding.view == after
                    && root.hasWindowFocus() && session.regions().ownsInput(handle)
                    && !session.focus().hasPendingFocus()) returnedToVerse(key);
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
        // A native dialog, focus handoff or suspended window owns its own controls and return.
        if ((controlsMode.holds() || returning) && !registering
                && (!root.hasWindowFocus() || !session.regions().ownsInput(handle))) return;
        seekEdit.modelChanged();
        if (seekEdit.isActive()) nativeControls.seekBinding.refreshTint();
        try {
            boolean modelChanged = nativeLines.refresh();
            if (modelChanged) {
                realizingVerse = null;
                playbackStep = null;
                following.resumeFollowing();
            }
            if (nativeLines.lineIds().isEmpty()) {
                if (handle != null) removePanel();
                return;
            }
            if (modelChanged || needsModel) installSlots();
            Map<Key, View> mounted = new HashMap<>();
            Set<Key> availability = new HashSet<>();
            List<Node> title = new ArrayList<>(), lyrics = new ArrayList<>(),
                    transport = new ArrayList<>(), auxiliary = new ArrayList<>();
            boolean lower = controlsMode.holds() && rendererReady && seekEligible()
                    && nativeControls.seekBinding.snapshot() != null;
            if (controlsMode.holds() && rendererReady && !lower && root.hasWindowFocus()) {
                controlsMode.reset();
                bottomHost.hide();
            }
            for (Entry entry : fixed) {
                if (lower != lowerKey(entry.key)) continue;
                boolean active = SEEK.equals(entry.key) || clickable(entry.key, entry.view)
                        && (!lower || nativeControls.visible(entry.view));
                List<Node> row = TITLE.equals(entry.key.group) ? title
                        : TRANSPORT.equals(entry.key.group) ? transport : auxiliary;
                if (!SEEK.equals(entry.key)) row.add(new Node(entry.key, "lyrics-control", active));
                if (active) {
                    mounted.put(entry.key, entry.view);
                    availability.add(entry.key);
                }
            }
            if (!lower) for (int i = 0; i < recycler.getChildCount(); i++) {
                // These direct children are the RecyclerView's native holder mounts.
                View child = recycler.getChildAt(i);
                int index = nativeLines.boundIndex(child);
                if (index >= 0) mounted.put(line(nativeLines.lineIds().get(index)), child);
            }
            if (!lower) nativeLines.lineIds().forEach((index, id) -> {
                Key key = line(id);
                View child = mounted.get(key);
                boolean available = child == null || clickable(key, child);
                lyrics.add(new Node(key, "timed-lyric-line", available));
                if (available) availability.add(key);
            });
            mounted.keySet().retainAll(availability);
            bindControls(mounted);

            Key currentKey = lower ? null : playingLine();
            NavigationHistory.Frame saved = returning ? LyricsControlsMode.returnOrigin(verseOrigin, originSong,
                    nativeLines.generation(), availability) : null;
            Key entry;
            if (lower) entry = SEEK;
            else if (saved != null) entry = saved.focus.key;
            else if (currentKey != null && availability.contains(currentKey)) entry = currentKey;
            else entry = firstAvailable(lyrics, title);
            if (entry == null) {
                if (handle != null) removePanel();
                return;
            }
            boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            NavigationGraph graph = lower ? LyricsPanelNavigation.controlsGraph(
                    new Node(SEEK, "lyrics-seek", true), transport, auxiliary, rtl)
                    : LyricsPanelNavigation.graph(title, lyrics, List.of(), List.of(), entry, rtl);
            boolean switched = bottomGraph != lower;
            bottomGraph = lower;
            if (registering) {
                handle = session.regions().registerPanel(graph, adapter, entry,
                        new LyricsPanelInput(session.focus(), new ManualMode()));
                if (session.regions().requestEntry(handle, restore)) restore = null;
            } else if (switched || returning || modelChanged || !lastAvailable.equals(availability) || rtl != lastRtl) {
                session.regions().updatePanel(handle, graph, entry);
            }
            if (lower && controlsMode.opening()) {
                controlsMode.confirmed();
                if (!session.regions().requestEntry(handle) || !SEEK.equals(session.focus().confirmedFocus())) {
                    controlsMode.reset();
                    bottomHost.hide();
                }
            } else if (!lower && returning && tvInput()) {
                returning = false;
                verseOrigin = null;
                session.regions().requestEntry(handle, saved);
            }
            lastAvailable = availability;
            lastRtl = rtl;
            for (Map.Entry<Integer, Long> slot : nativeLines.lineIds().entrySet()) {
                Key key = line(slot.getValue());
                if (mounted.containsKey(key)) indexed.onItemBound(key, slot.getKey());
            }
            context();
            afterNativeLayout();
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

    private Key playingLine() throws ReflectiveOperationException {
        Long id = nativeLines.currentLineId();
        return id == null ? null : line(id);
    }

    private void returnedToVerse(Key key) {
        try {
            LyricsVerseFollow.returned(following, key, playingLine());
        } catch (ReflectiveOperationException stale) {
            // A missing or replaced model cannot establish a return to the playing verse.
        }
    }

    private boolean verseInputAvailable() {
        return !controlsMode.holds() && !returning && session != null && root.hasWindowFocus() && !hidden && expanded()
                && session.regions().ownsInput(handle) && !session.focus().hasPendingFocus();
    }

    private void onNativePlaybackPosition() {
        if (!verseInputAvailable()) {
            playbackStep = null;
            return;
        }
        Key from = session.focus().confirmedFocus();
        try {
            Key to = playingLine();
            if (session.focus().hasConfirmedNativeFocus(from)) {
                playbackStep = LyricsVerseFollow.PlaybackStep.from(from, to);
            } else if (playbackStep != null && !playbackStep.target.equals(to)) {
                playbackStep = null;
            }
        } catch (ReflectiveOperationException stale) {
            playbackStep = null;
        }
    }

    /** Complete only the native clock event whose real row the Recycler has now exposed. */
    private void afterNativeLayout() throws ReflectiveOperationException {
        if (!verseInputAvailable()) {
            playbackStep = null;
            return;
        }
        Key nativeFocus = adapter.nativeFocusedKey();
        if (returningWindow && session.focus().hasConfirmedNativeFocus(nativeFocus)) {
            returningWindow = false;
            if (manual) returnedToVerse(nativeFocus);
        }
        LyricsVerseFollow.PlaybackStep step = playbackStep;
        if (step == null) return;
        View focusedView = activity.getCurrentFocus();
        if (manual || !step.stillCurrent(session.focus().confirmedFocus(), nativeFocus,
                focusedView == null || focusedView == recycler, playingLine())) {
            playbackStep = null;
            return;
        }
        Control next = controls.get(step.target);
        if (recycler.isLayoutRequested() || next == null || !next.control.usable()) return;
        Rect visible = new Rect();
        if (!next.view.getLocalVisibleRect(visible) || visible.top != 0 || visible.bottom != next.view.getHeight()) return;
        playbackStep = null;
        // Native K.b owns the scroll. This already visible holder needs focus only.
        next.view.requestFocus();
    }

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
            if (mounted.get(entry.getKey()) == entry.getValue().view && entry.getValue().control.realized()) return false;
            entry.getValue().close();
            return true;
        });
        mounted.forEach((key, view) -> controls.computeIfAbsent(key, current -> new Control(key, view)));
    }

    private boolean clickable(Key key, View view) {
        if (ARTIST.equals(key) && (!(view instanceof TextView) || ((TextView) view).length() == 0)) return false;
        return view.isAttachedToWindow() && view.isShown() && view.isEnabled() && view.getAlpha() > 0
                && view.isClickable() && (view.hasOnClickListeners()
                || "output".equals(key.item) && CAST.equals(view.getClass().getName()));
    }

    private boolean boundToModel(Key key, View view) {
        if (!LINES.equals(key.group)) return true;
        try {
            if (!nativeLines.isCurrent()) return false;
            int index = nativeLines.boundIndex(view);
            return index >= 0 && key.equals(line(nativeLines.lineIds().get(index)));
        } catch (ReflectiveOperationException stale) {
            return false;
        }
    }

    private boolean activate(Key key, View view) {
        if (SEEK.equals(key)) return exact(SEEK) && seekEligible() && seekEdit.begin(nativeControls.seekBinding,
                NativeEditMode.Rules.range(NativeEditMode.Axis.HORIZONTAL, 5, 200, 800, 3));
        if (lowerKey(key) && (!controlsMode.holds() || controlsMode.opening() || !exact(key)
                || !nativeControls.visible(view))) return false;
        return expanded() && !hidden && clickable(key, view) && boundToModel(key, view) && view.performClick();
    }

    private void positionConfirmedVerse(PinnedRecyclerLayout layout, RegisteredComponentAdapter.Control control,
            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
        Key target = request.target.key;
        try {
            if (request.isCancelled() || !control.focused()) {
                ready.accept(null);
                return;
            }
            Key playing = playingLine();
            LyricsVerseFollow.confirmed(following, request.source, target, request.direction, playing);
            if (request.restoreFrame != null) LyricsVerseFollow.returned(following, target, playing);
            if (manual) {
                layout.plan(control, request, ready);
            } else if (request.direction != null && !target.equals(playing)) {
                // A scope entry may need to expose its real target while native playback continues.
                ready.accept(position(request));
            } else {
                // Native K.b owns the playing line's position, including the first tick after a return.
                ready.accept(null);
            }
        } catch (ReflectiveOperationException stale) {
            ready.accept(null);
        }
    }

    private RegisteredComponentAdapter.Plan position(FocusController.Request request) {
        Control control = controls.get(request.target.key);
        if (control == null || request.isCancelled() || !control.view.isFocused()) {
            return new RegisteredComponentAdapter.Plan(null, null, false);
        }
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
            target = manual ? PositionPlanner.readingCenter(axis, bounds, bounds) : PositionPlanner.ensureVisible(axis, bounds);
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
        realizingVerse = null;
        playbackStep = null;
        returningWindow = false;
        seekEdit.invalidate();
        controlsMode.reset();
        if (nativeControls != null) nativeControls.forgetAnimation();
        rendererReady = bottomGraph = returning = false;
        verseOrigin = null;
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
        private final Map<InputRouter.Key, InputRouter.Target> owners = new EnumMap<>(InputRouter.Key.class);
        @Override public InputRouter.Policy policy(InputRouter.Key key) {
            if (returning && (key.isDirection() || key == InputRouter.Key.OK || key == InputRouter.Key.BACK)) {
                owners.remove(key);
                return InputRouter.Policy.CONSUME;
            }
            InputRouter.Target owner = seekEdit.isActive() ? seekEdit : controlsMode;
            InputRouter.Policy result = owner.policy(key);
            if (result != InputRouter.Policy.DELEGATE) {
                owners.put(key, owner);
                return result;
            }
            owners.remove(key);
            return manual && !controlsMode.holds() && key == InputRouter.Key.BACK
                    ? InputRouter.Policy.PRESS : InputRouter.Policy.DELEGATE;
        }

        @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
            InputRouter.Target owner = owners.get(key);
            if (owner != null) {
                if (owner == (seekEdit.isActive() ? seekEdit : controlsMode))
                    owner.onInput(key, gesture, repeats, heldMillis);
            } else if (!returning && !controlsMode.holds() && key == InputRouter.Key.BACK && gesture == InputRouter.Gesture.PRESS) {
                following.resumeFollowing();
                verseOrigin = null;
                returning = true;
                schedule();
            }
        }

        @Override public long repeatIntervalMillis(InputRouter.Key key, int repeats, long heldMillis) {
            InputRouter.Target owner = owners.get(key);
            return owner == null ? 0 : owner.repeatIntervalMillis(key, repeats, heldMillis);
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
                    LyricsPanelNavigation.SCOPE, view, () -> activate(key, view), () -> boundToModel(key, view));
            FocusStyle.Role role = LINES.equals(key.group) ? FocusStyle.Role.LYRICS
                    : ARTIST.equals(key) ? FocusStyle.Role.LINK : FocusStyle.Role.ACTION;
            control.bindPresentation(presentation, role, null,
                    () -> new AndroidViewFocusBinding.Flags(view.isSelected(), view.isActivated(), false, false),
                    role == FocusStyle.Role.LINK ? LyricsArtistDrawing.bind(view)
                            : new PlayerFocusBackground(view, role == FocusStyle.Role.ACTION));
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
