package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.mode.VideoControlsInput;
import tv.applemusic.navigation.player.VideoPanelNavigation;
import tv.applemusic.navigation.player.VideoPanelNavigation.Action;
import tv.applemusic.navigation.position.PositionController;

/** Attaches TV focus and reveal-only input to the actual fullscreen Video Activity and buttons. */
public final class PinnedVideoComposeOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, VideoControlsInput.Binding {
    private static final String TAG = "TVVideoComposeOwner";
    private static final String ACTIVITY = "com.apple.android.music.player2.FullScreenVideoActivity";
    private static final String MODEL = "com.apple.android.music.player2.FullScreenVideoViewModel";
    private static final int REMEMBER = 0x2c546932;
    private static final long REVEAL_TIMEOUT_MS = 1000L;
    private static final String CONTAINER = "video-native-overlay";
    private static final Map<Activity, PinnedVideoComposeOwner> OWNERS = new IdentityHashMap<>();
    private static Api api;

    private final Activity activity;
    private final View host;
    private Object model;
    private Method visible, show, resetFade, cancelFade, options, optionsMenu, languageTracks, subtitleTracks;
    private final EnumMap<Action, Entry> entries = new EnumMap<>(Action.class);
    private final NativeEditMode seekMode = new NativeEditMode();
    private final Runnable sync = this::sync;
    private final Runnable revealExpired = () -> finishReveal(false);
    private ViewTreeObserver observer;
    private BoundNavigationSession session;
    private BoundNavigationSession.Scope scope;
    private RegisteredComponentAdapter adapter;
    private VideoControlsInput input;
    private VideoSeekBinding seekBinding;
    private EnumSet<Action> published = EnumSet.noneOf(Action.class);
    private Action remembered = Action.PLAY_PAUSE;
    private Consumer<Boolean> revealReady;
    private boolean rtl;
    private boolean replacement;
    private boolean queued;
    private boolean seekEditing;
    private boolean optionsInteraction;
    private boolean nativeHandoff;
    private boolean closed;

    private PinnedVideoComposeOwner(Activity activity, View host) {
        this.activity = activity;
        this.host = host;
    }

    private void bindState() throws ReflectiveOperationException {
        model = activity.getClass().getMethod("U").invoke(activity);
        Class<?> type = model.getClass();
        if (!MODEL.equals(type.getName())) throw new IllegalArgumentException("Unexpected Video ViewModel");
        visible = type.getMethod("getArePlayerControlsVisible");
        show = type.getMethod("setArePlayerControlsVisible", boolean.class);
        resetFade = type.getMethod("resetFadePlayerControlsJob");
        cancelFade = type.getMethod("cancelFadePlayerControlsJob");
        options = type.getMethod("getShowBottomSheet");
        optionsMenu = type.getMethod("getBottomSheetMenuId");
        languageTracks = type.getMethod("getLanguageTracks");
        subtitleTracks = type.getMethod("getSubtitleTracks");
    }

    /** The exact ComposeView from the activity binding, prior to its original setContent call. */
    public static void attach(Activity activity, View host) {
        if (Looper.myLooper() != Looper.getMainLooper() || !ACTIVITY.equals(activity.getClass().getName())
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION) return;
        AccessibilityManager accessibility =
                (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return;
        detach(activity);
        try {
            PinnedVideoComposeOwner owner = new PinnedVideoComposeOwner(activity, host);
            OWNERS.put(activity, owner);
            host.addOnAttachStateChangeListener(owner);
            if (host.isAttachedToWindow()) owner.onViewAttachedToWindow(host);
        } catch (RuntimeException failure) {
            detach(activity);
            Log.w(TAG, "Native video window unavailable", failure);
        }
    }

    public static void detach(Activity activity) {
        PinnedVideoComposeOwner owner = OWNERS.remove(activity);
        if (owner != null) owner.close();
    }

    /** Both original state setters invoke this before changing their own state. Read on the next frame. */
    public static void stateChanged(Object model) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        for (PinnedVideoComposeOwner owner : OWNERS.values()) {
            if (owner.model == model) owner.schedule();
        }
    }

    public static Object backward(Object modifier, Object action, Object composer) {
        return decorate(Action.BACKWARD, modifier, action, composer, true);
    }

    public static Object playPause(Object modifier, Object action, Object composer, boolean enabled) {
        return decorate(Action.PLAY_PAUSE, modifier, action, composer, enabled);
    }

    public static Object forward(Object modifier, Object action, Object composer) {
        return decorate(Action.FORWARD, modifier, action, composer, true);
    }

    public static Object exit(Object modifier, Object action, Object composer) {
        return decorate(Action.EXIT, modifier, action, composer, true);
    }

    public static Object mute(Object modifier, Object action, Object composer) {
        return decorate(Action.MUTE, modifier, action, composer, true);
    }

    public static Object audioLanguages(Object modifier, Object action, Object composer) {
        return decorate(Action.LANGUAGES, modifier, action, composer, true);
    }

    public static Object subtitles(Object modifier, Object action, Object composer) {
        return decorate(Action.SUBTITLES, modifier, action, composer, true);
    }

    public static Object trackOptions(Object modifier, Object action, Object composer, boolean enabled) {
        return decorate(Action.OVERFLOW, modifier, action, composer, enabled);
    }

    public static Object progress(Object modifier, Object preview, Object finish, Object composer, boolean enabled) {
        return decorate(Action.PROGRESS, modifier, preview, finish, composer, enabled);
    }

    static PinnedVideoComposeOwner composingVideo(Object composer) throws ReflectiveOperationException {
        if (Looper.myLooper() != Looper.getMainLooper() || OWNERS.isEmpty()) return null;
        if (api == null) api = new Api(composer.getClass().getClassLoader());
        return OWNERS.get(api.consume.invoke(composer, api.localActivity));
    }

    static Api composeApi() { return api; }

    int currentOptionsMenu() {
        if (closed || optionsMenu == null || !optionsOpen()) return 0;
        Object menu = call(optionsMenu);
        return menu instanceof Integer ? (Integer) menu : 0;
    }

    List<?> currentOptionTracks(boolean subtitles) {
        Object value = call(subtitles ? subtitleTracks : languageTracks);
        return value instanceof List<?> ? (List<?>) value : null;
    }

    private static Object decorate(Action role, Object modifier, Object action, Object composer, boolean enabled) {
        return decorate(role, modifier, action, null, composer, enabled);
    }

    private static Object decorate(Action role, Object modifier, Object action, Object finish,
            Object composer, boolean enabled) {
        if (Looper.myLooper() != Looper.getMainLooper() || OWNERS.isEmpty()) return modifier;
        PinnedVideoComposeOwner owner = null;
        try {
            owner = composingVideo(composer);
            if (owner == null || owner.closed || role != Action.PROGRESS && !api.actionType.isInstance(action)) {
                return modifier;
            }
            api.start.invoke(composer, REMEMBER ^ role.ordinal());
            try {
                Object remembered = api.read.invoke(composer);
                InvocationHandler prior = remembered != null && Proxy.isProxyClass(remembered.getClass())
                        ? Proxy.getInvocationHandler(remembered) : null;
                Entry entry = prior instanceof Entry ? (Entry) prior : null;
                if (entry == null || entry.owner != owner || entry.role != role) {
                    entry = new Entry(owner, role);
                    api.write.invoke(composer, entry.observer);
                }
                entry.action = action;
                entry.finish = finish;
                entry.enabled = enabled;
                owner.schedule();
                Object requested = api.requestModifier.invoke(null, modifier, entry.requester);
                Object focused = api.eventModifier.invoke(null, requested, entry.focusEvent);
                Object positioned = api.drawing.positionModifier(focused, entry.layoutEvent);
                return entry.seekDraw == null ? entry.draw.modifier(positioned) : entry.seekDraw.modifier(positioned);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            if (owner != null) owner.disable(failure);
            else Log.w(TAG, "Native video Compose modifier unavailable", failure);
            return modifier;
        }
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = host.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        OWNERS.remove(activity, this);
        close();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        if (!focused) {
            finishReveal(false);
            seekMode.invalidate();
        }
        schedule();
    }

    private void schedule() {
        if (queued || closed || !host.isAttachedToWindow()) return;
        queued = true;
        host.postOnAnimation(sync);
    }

    private void sync() {
        queued = false;
        if (closed || !host.isAttachedToWindow()) return;
        try {
            initialize();
            Entry progress = entries.get(Action.PROGRESS);
            if (seekBinding != null) seekBinding.controls(progress == null ? null : progress.action,
                    progress == null ? null : progress.finish);
            boolean nativeOptionsOpen = optionsOpen();
            if (nativeOptionsOpen != optionsInteraction) {
                optionsInteraction = nativeOptionsOpen;
                session.router().cancelActivePresses();
                input.setContinuingInteraction(seekEditing || optionsInteraction);
                if (!optionsInteraction) replacement = true;
            }
            seekMode.modelChanged();
            EnumSet<Action> available = available();
            if (nativeHandoff) finishNativeHandoff(available);
            else if (revealReady == null) publish(available);
            else if (!controlsVisible() || optionsOpen() || !host.hasWindowFocus()) finishReveal(false);
            else if (!available.isEmpty()) finishReveal(true);
            boolean active = host.hasWindowFocus() && !host.isInTouchMode();
            for (Entry entry : entries.values()) {
                boolean shown = active && available.contains(entry.role);
                if (entry.seekDraw == null) entry.draw.target(null, entry.focused, shown);
                else entry.seekDraw.render(entry.focused && shown, seekMode.isActive());
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            disable(failure);
        }
    }

    private void initialize() throws ReflectiveOperationException {
        if (session != null) return;
        bindState();
        session = AndroidWindowNavigation.forActivity(activity).session();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(CONTAINER, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
            }
            @Override public int offset() { return 0; }
        });
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (Action action : Action.values()) {
            slots.put(action.key, new RegisteredComponentAdapter.Slot(CONTAINER, action.ordinal()));
        }
        adapter.setModel(slots);
        for (Entry entry : entries.values()) entry.bind();
        input = new VideoControlsInput(this, new NavigationInputTarget(session.focus(), null));
        try {
            seekBinding = new VideoSeekBinding(model, model.getClass().getClassLoader(), this::usableSeek,
                    editing -> {
                        if (seekEditing != editing) {
                            seekEditing = editing;
                            session.router().cancelActivePresses();
                            input.setContinuingInteraction(editing || optionsInteraction);
                        } else if (editing) {
                            suspendAutoHide(true);
                        }
                        schedule();
                    });
        } catch (ReflectiveOperationException failure) {
            Log.w(TAG, "Actual video slider callbacks unavailable", failure);
        }
        InputRouter.Target mode = new InputRouter.Target() {
            @Override public InputRouter.Policy policy(InputRouter.Key key) {
                if (optionsOpen()) return InputRouter.Policy.DELEGATE;
                seekMode.modelChanged();
                if (seekMode.isActive()) return seekMode.policy(key);
                NavigationGraph.Key focused = session.focus().confirmedFocus();
                if (revealReady == null && controlsVisible() && !session.focus().hasPendingFocus()
                        && actualFocus(published) == null) return InputRouter.Policy.DELEGATE;
                if (revealReady == null && controlsVisible() && !published.contains(Action.PROGRESS)
                        && key == InputRouter.Key.DOWN && !VideoPanelNavigation.hasTrackOptions(published)
                        && (Action.BACKWARD.key.equals(focused) || Action.PLAY_PAUSE.key.equals(focused)
                                || Action.FORWARD.key.equals(focused))) {
                    // This boundary hands off to the original progress UI and its native neighbors.
                    return InputRouter.Policy.DELEGATE;
                }
                return input.policy(key);
            }
            @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture,
                    int repeatIndex, long heldMillis) {
                if (optionsOpen()) return;
                if (seekMode.isActive()) seekMode.onInput(key, gesture, repeatIndex, heldMillis);
                else input.onInput(key, gesture, repeatIndex, heldMillis);
            }

            @Override public long repeatIntervalMillis(InputRouter.Key key, int nextRepeatIndex, long heldMillis) {
                return seekMode.isActive() ? seekMode.repeatIntervalMillis(key, nextRepeatIndex, heldMillis)
                        : input.repeatIntervalMillis(key, nextRepeatIndex, heldMillis);
            }
        };
        rtl = host.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        scope = session.enter(VideoPanelNavigation.graph(published, remembered, rtl), adapter, null, mode, null);
    }

    private boolean usableSeek() {
        Entry progress = entries.get(Action.PROGRESS);
        return progress != null && progress.usable() && controlsVisible() && !optionsOpen()
                && host.hasWindowFocus();
    }

    private Action actualFocus(EnumSet<Action> available) {
        for (Entry entry : entries.values()) {
            if (entry.focused && entry.usable() && available.contains(entry.role)) return entry.role;
        }
        return null;
    }

    private void yieldLostNativeFocus(Entry previous) {
        if (closed || nativeHandoff || session == null || !session.isInputOwned(scope)
                || session.focus().hasPendingFocus() || !previous.role.key.equals(session.focus().confirmedFocus())
                || !controlsVisible() || optionsOpen() || actualFocus(published) != null) return;
        // The cached cursor is still useful for restore, but this exact focus loss ends input ownership.
        remembered = previous.role;
        session.focus().adoptNativeFocus(VideoPanelNavigation.ROUTE, VideoPanelNavigation.SCOPE, null);
        nativeHandoff = session.setNativeInput(scope, true);
    }

    private void finishNativeHandoff(EnumSet<Action> available) {
        Action actual = actualFocus(available);
        if (controlsVisible() && actual == null) return;
        if (actual != null) remembered = actual;
        // Replace the deferred graph while suspended. Resume on the exact physical control or an empty overlay.
        replacement = true;
        publish(available);
        nativeHandoff = false;
        session.setNativeInput(scope, false);
    }

    private EnumSet<Action> available() {
        EnumSet<Action> available = EnumSet.noneOf(Action.class);
        if (controlsVisible() && !optionsOpen()) {
            for (Entry entry : entries.values()) {
                if (entry.usable() && (entry.role != Action.PROGRESS
                        || seekBinding != null && seekBinding.snapshot() != null)) available.add(entry.role);
            }
        }
        return available;
    }

    private void publish(EnumSet<Action> available) {
        boolean nextRtl = host.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (published.equals(available) && rtl == nextRtl && !replacement) return;
        published = available;
        rtl = nextRtl;
        replacement = false;
        session.update(scope, VideoPanelNavigation.graph(published, remembered, rtl));
    }

    @Override public boolean controlsVisible() {
        return !closed && visible != null && Boolean.TRUE.equals(call(visible));
    }

    private boolean optionsOpen() {
        return closed || options == null || !Boolean.FALSE.equals(call(options));
    }

    @Override public Runnable reveal(Consumer<Boolean> ready) {
        revealReady = ready;
        call(show, true);
        // The native show method starts the native timer. Hold it through composition and layout.
        if (!closed) {
            call(cancelFade);
            host.postDelayed(revealExpired, REVEAL_TIMEOUT_MS);
            schedule();
        }
        return () -> {
            if (revealReady == ready) {
                revealReady = null;
                host.removeCallbacks(revealExpired);
            }
        };
    }

    @Override public void restoreControlFocus() {
        if (!closed && session != null) publish(available());
    }

    @Override public void suspendAutoHide(boolean suspended) {
        if (!closed) call(suspended ? cancelFade : resetFade);
    }

    @Override public void noteInteraction() {
        if (!closed) call(resetFade);
    }

    private Object call(Method method, Object... arguments) {
        try {
            return method.invoke(model, arguments);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            disable(failure);
            return null;
        }
    }

    private void finishReveal(boolean ready) {
        Consumer<Boolean> callback = revealReady;
        revealReady = null;
        host.removeCallbacks(revealExpired);
        if (callback != null) callback.accept(ready);
    }

    private void disable(Exception failure) {
        if (closed) return;
        OWNERS.remove(activity, this);
        close();
        Log.w(TAG, "Native video navigation released", failure);
    }

    private void close() {
        if (closed) return;
        closed = true;
        // Restore native fade if a pending reveal held its job.
        boolean pending = revealReady != null || seekMode.isActive() || optionsInteraction;
        seekMode.invalidate();
        if (input != null) input.close();
        if (pending) {
            try { resetFade.invoke(model); }
            catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(TAG, "Native video fade unavailable", failure);
            }
        }
        host.removeCallbacks(sync);
        host.removeCallbacks(revealExpired);
        if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(this);
        host.removeOnAttachStateChangeListener(this);
        observer = null;
        if (session != null) session.leave(scope);
        for (Entry entry : entries.values()) entry.close();
        entries.clear();
    }

    private static final class Entry implements InvocationHandler {
        final PinnedVideoComposeOwner owner;
        final Action role;
        final Object requester, observer, focusEvent, layoutEvent;
        final PinnedTopDraw draw;
        final VideoSeekDraw seekDraw;
        Object action, finish;
        Object coordinates;
        NativeComposeControl control;
        boolean mounted, enabled, focused;

        Entry(PinnedVideoComposeOwner owner, Action role) throws ReflectiveOperationException {
            this.owner = owner;
            this.role = role;
            requester = api.requesterType.getConstructor().newInstance();
            observer = Proxy.newProxyInstance(api.observerType.getClassLoader(), new Class<?>[]{api.observerType}, this);
            draw = role == Action.PROGRESS ? null : new PinnedTopDraw(api.drawing, false);
            seekDraw = role == Action.PROGRESS ? new VideoSeekDraw(api.requesterType.getClassLoader(), api.drawing) : null;
            focusEvent = api.drawing.callback(state -> {
                boolean wasFocused = focused;
                focused = state == api.active || state == api.captured;
                if (control != null) control.onFocusChanged(focused);
                if (focused && usable() && owner.controlsVisible() && !owner.optionsOpen()
                        && owner.host.hasWindowFocus()) owner.remembered = role;
                if (!focused && role == Action.PROGRESS && owner.entries.get(role) == this) {
                    owner.seekMode.invalidate();
                }
                if (wasFocused && !focused && owner.entries.get(role) == this) {
                    owner.yieldLostNativeFocus(this);
                }
                owner.schedule();
            });
            layoutEvent = api.drawing.callback(value -> {
                coordinates = value;
                owner.schedule();
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] arguments) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == arguments[0];
                case "toString": return "NativeVideoFocusEntry";
                case "d":
                    if (owner.closed) return null;
                    mounted = true;
                    Entry previous = owner.entries.put(role, this);
                    if (previous != null && previous != this) {
                        if (role == Action.PROGRESS) owner.seekMode.invalidate();
                        previous.close();
                        owner.replacement = owner.published.contains(role);
                    }
                    if (owner.adapter != null) bind();
                    owner.schedule();
                    return null;
                case "e":
                case "f":
                    mounted = false;
                    if (owner.entries.remove(role, this)) {
                        if (role == Action.PROGRESS) owner.seekMode.invalidate();
                        owner.replacement |= owner.published.contains(role);
                        if (focused) owner.yieldLostNativeFocus(this);
                    }
                    close();
                    owner.schedule();
                    return null;
                default: throw new IllegalStateException("Unexpected video remember callback");
            }
        }

        boolean usable() {
            return mounted && enabled && coordinates != null && api.attached(coordinates);
        }

        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, role.key, VideoPanelNavigation.ROUTE,
                    VideoPanelNavigation.SCOPE, () -> usable() && owner.controlsVisible() && !owner.optionsOpen(),
                    this::activate, new PinnedComposeRequester(requester));
            if (focused) control.onFocusChanged(true);
        }

        boolean activate() {
            if (!focused || !usable() || !owner.controlsVisible() || owner.optionsOpen()) return false;
            if (role == Action.PROGRESS) {
                return owner.seekBinding != null && owner.seekMode.begin(owner.seekBinding, VideoPanelNavigation.SEEK_RULES);
            }
            try {
                api.actionInvoke.invoke(action);
                return true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                owner.disable(failure);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
            coordinates = null;
            if (seekDraw == null) draw.dispose();
            else seekDraw.render(false, false);
        }
    }

    static final class Api {
        final Class<?> actionType, observerType, requesterType;
        final Method start, read, write, end, consume, requestModifier, eventModifier, actionInvoke, attached;
        final Object localActivity, localView, active, captured;
        final PinnedTopDraw.Api drawing;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> event = Class.forName("pi.l", false, loader);
            Class<?> state = Class.forName("T0.H", false, loader);
            actionType = Class.forName("pi.a", false, loader);
            observerType = Class.forName("z0.Z0", false, loader);
            requesterType = Class.forName("T0.A", false, loader);
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
            start = composer.getMethod("P", int.class);
            read = composer.getMethod("C");
            write = composer.getMethod("v", Object.class);
            end = composer.getMethod("J");
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
            requestModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requesterType);
            eventModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, event);
            actionInvoke = actionType.getMethod("invoke");
            attached = Class.forName("m1.A", false, loader).getMethod("b");
            Object unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            drawing = new PinnedTopDraw.Api(loader, unit);
        }

        boolean attached(Object coordinates) {
            try { return Boolean.TRUE.equals(attached.invoke(coordinates)); }
            catch (ReflectiveOperationException | RuntimeException failure) { return false; }
        }
    }
}
