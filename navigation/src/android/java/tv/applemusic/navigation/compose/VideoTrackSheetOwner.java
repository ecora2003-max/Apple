package tv.applemusic.navigation.compose;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.player.VideoPanelNavigation;
import tv.applemusic.navigation.player.VideoTrackSheetNavigation;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;

/** The native Material sheet that renders actual audio- and subtitle-language instances. */
public final class VideoTrackSheetOwner implements DialogInterface.OnKeyListener,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private static final int AUDIO = 0x7f0a08c0;
    private static final int SUBTITLE_LANGUAGE = 0x7f0a08c8;
    private static final int SUBTITLE_SETTINGS = 0x7f0a08c9;
    private static final String CONTAINER = "video-track-list";
    private static final int REMEMBER = 0x388c3175;
    private static final Map<View, WeakReference<VideoTrackSheetOwner>> OWNERS = new WeakHashMap<>();

    private final PinnedVideoComposeOwner video;
    private final Dialog dialog;
    private final View decor;
    private final PinnedVideoComposeOwner.Api api;
    private final Method trackId, settingId;
    private final Field subtitleSettings;
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private final InputRouter input = new InputRouter();
    private final AndroidInputDispatcher dispatcher = new AndroidInputDispatcher(input);
    private final BoundNavigationSession session = new BoundNavigationSession(input, dispatcher::setContext);
    private final RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(
            session.focus(), new PositionController());
    private final IndexedContainer container;
    private final Map<Key, Row> mounted = new HashMap<>();
    private final Runnable frame = this::refresh;

    private Map<Key, Integer> model = new LinkedHashMap<>();
    private List<?> source;
    private Object state;
    private Method jump, firstIndex;
    private ViewTreeObserver observer;
    private BoundNavigationSession.Scope scope;
    private int menu;
    private int scopedMenu;
    private boolean dirty;
    private boolean keyListenerInstalled;
    private boolean closed;

    private VideoTrackSheetOwner(PinnedVideoComposeOwner video, Dialog dialog, Object composer)
            throws ReflectiveOperationException {
        this.video = video;
        this.dialog = dialog;
        decor = dialog.getWindow().getDecorView();
        api = PinnedVideoComposeOwner.composeApi();
        ClassLoader loader = composer.getClass().getClassLoader();
        Class<?> track = Class.forName("com.apple.android.music.playback.model.MediaPlayerTrackInfo", false, loader);
        trackId = track.getMethod("getId");
        settingId = Class.forName("com.apple.android.music.player2.p", false, loader).getMethod("getId");
        subtitleSettings = Class.forName("com.apple.android.music.player2.s", false, loader).getField("a");
        Class<?> list = Class.forName("U.P", false, loader);
        jump = list.getMethod("k", int.class, int.class);
        firstIndex = list.getMethod("h");
        container = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                if (state == null) throw new IndexedContainer.NativeUnavailable();
                try {
                    jump.invoke(state, index, 0);
                } catch (ReflectiveOperationException rejected) {
                    throw new IndexedContainer.NativeUnavailable();
                }
            }

            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                timeoutHandler.postDelayed(timeout, 1500);
                return () -> timeoutHandler.removeCallbacks(timeout);
            }

            @Override public void plan(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, java.util.function.Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
            }

            @Override public void cancel(FocusController.Request request) {}

            @Override public int offset() {
                try {
                    return state == null ? 0 : (int) firstIndex.invoke(state);
                } catch (ReflectiveOperationException ignored) {
                    return 0;
                }
            }
        });
        adapter.registerContainer(CONTAINER, container);
    }

    /** Called only on the native Dialog constructor branch, before its original composition starts. */
    public static void dialog(Object window, Object composer) {
        if (!(window instanceof Dialog) || !"w0.q2".equals(window.getClass().getName())) return;
        VideoTrackSheetOwner next = null;
        try {
            PinnedVideoComposeOwner video = PinnedVideoComposeOwner.composingVideo(composer);
            if (video == null || video.currentOptionsMenu() == 0) return;
            Dialog dialog = (Dialog) window;
            if (dialog.getWindow() == null) return;
            View decor = dialog.getWindow().getDecorView();
            if (ownerAt(decor) != null) return;
            next = new VideoTrackSheetOwner(video, dialog, composer);
            OWNERS.put(decor, new WeakReference<>(next));
            decor.addOnAttachStateChangeListener(next);
            if (decor.isAttachedToWindow()) next.onViewAttachedToWindow(decor);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            if (next != null) next.close();
        }
    }

    private static VideoTrackSheetOwner ownerAt(View decor) {
        WeakReference<VideoTrackSheetOwner> owner = OWNERS.get(decor);
        return owner == null ? null : owner.get();
    }

    /** The provider returns the Compose host in the dialog's own view tree. */
    private static VideoTrackSheetOwner composingSheet(Object composer) throws ReflectiveOperationException {
        PinnedVideoComposeOwner video = PinnedVideoComposeOwner.composingVideo(composer);
        if (video == null) return null;
        if (!supported(video.currentOptionsMenu())) return null;
        PinnedVideoComposeOwner.Api api = PinnedVideoComposeOwner.composeApi();
        Object host = api.consume.invoke(composer, api.localView);
        if (!(host instanceof View)) return null;
        VideoTrackSheetOwner owner = ownerAt(((View) host).getRootView());
        return owner != null && !owner.closed && owner.video == video ? owner : null;
    }

    public static void layout(Object state, Object composer) {
        try {
            VideoTrackSheetOwner owner = composingSheet(composer);
            if (owner == null || !owner.jump.getDeclaringClass().isInstance(state)) return;
            owner.state = state;
            owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // The native LazyColumn still renders and handles input.
        }
    }

    public static Object row(Object modifier, Object track, Object action, Object composer) {
        try {
            VideoTrackSheetOwner owner = composingSheet(composer);
            if (owner == null) return modifier;
            int menu = owner.video.currentOptionsMenu();
            if (menu != AUDIO && menu != SUBTITLE_LANGUAGE) return modifier;
            return owner.renderRow(modifier, track, action, composer, menu,
                    owner.video.currentOptionTracks(menu == SUBTITLE_LANGUAGE), owner.trackId);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return modifier;
        }
    }

    public static Object setting(Object modifier, Object setting, Object action, Object composer, Object renderer) {
        try {
            VideoTrackSheetOwner owner = composingSheet(composer);
            if (owner == null || owner.video.currentOptionsMenu() != SUBTITLE_SETTINGS) return modifier;
            return owner.renderRow(modifier, setting, action, composer, SUBTITLE_SETTINGS,
                    (List<?>) owner.subtitleSettings.get(renderer), owner.settingId);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return modifier;
        }
    }

    private Object renderRow(Object modifier, Object item, Object action, Object composer,
            int menu, List<?> list, Method identity) throws ReflectiveOperationException {
        if (!api.actionType.isInstance(action) || list == null || list.isEmpty() || !list.contains(item)) return modifier;
        if (list != source || menu != this.menu) installModel(list, menu, identity);
        Key key = key(identity, item);
        if (!model.containsKey(key)) return modifier;
        Object modified = decorate(modifier, composer, key, action);
        if (!keyListenerInstalled) {
            dialog.setOnKeyListener(this);
            keyListenerInstalled = true;
        }
        schedule();
        return modified;
    }

    private static boolean supported(int menu) {
        return menu == AUDIO || menu == SUBTITLE_LANGUAGE || menu == SUBTITLE_SETTINGS;
    }

    private static Key key(Method identity, Object item) throws ReflectiveOperationException {
        return VideoTrackSheetNavigation.track((int) identity.invoke(item));
    }

    private void installModel(List<?> list, int menu, Method identity) throws ReflectiveOperationException {
        List<Key> keys = new ArrayList<>();
        for (Object item : list) keys.add(item == null ? null : key(identity, item));
        model = VideoTrackSheetNavigation.slots(keys);
        source = list;
        this.menu = menu;
        dirty = true;
    }

    private Object decorate(Object modifier, Object composer, Key key, Object action)
            throws ReflectiveOperationException {
        api.start.invoke(composer, REMEMBER);
        try {
            Object value = api.read.invoke(composer);
            InvocationHandler prior = value != null && Proxy.isProxyClass(value.getClass())
                    ? Proxy.getInvocationHandler(value) : null;
            Row bound = prior instanceof Row ? (Row) prior : null;
            if (bound == null || bound.owner != this || !bound.key.equals(key) || bound.menu != menu) {
                bound = new Row(this, key, menu);
                api.write.invoke(composer, bound.listener);
            }
            bound.action = action;
            Object focus = api.requestModifier.invoke(null, modifier, bound.requester);
            Object event = api.eventModifier.invoke(null, focus, bound.focusEvent);
            return bound.drawing.modifier(api.drawing.positionModifier(event, bound.positionEvent));
        } finally {
            api.end.invoke(composer);
        }
    }

    private void schedule() {
        if (!closed && decor.isAttachedToWindow()) {
            decor.removeCallbacks(frame);
            decor.postOnAnimation(frame);
        }
    }

    private void refresh() {
        if (closed) return;
        int currentMenu = video.currentOptionsMenu();
        boolean live = decor.hasWindowFocus() && dialog.isShowing() && supported(currentMenu)
                && menu == currentMenu && state != null && !model.isEmpty();
        if (!live) {
            session.suspend();
            for (Row row : mounted.values()) row.render(false);
            return;
        }

        if (dirty) {
            Map<Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
            model.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(CONTAINER, index)));
            adapter.setModel(slots);
            for (Row row : mounted.values()) {
                if (row.menu == menu && model.containsKey(row.key)) row.bind();
            }
            NavigationGraph graph = VideoTrackSheetNavigation.graph(menu, model.keySet());
            if (scope == null || scopedMenu != menu) {
                scope = session.enter(graph, adapter, null, null, null);
                scopedMenu = menu;
            } else {
                session.update(scope, graph);
            }
            dirty = false;
        }
        session.resume();
        for (Row row : mounted.values()) {
            Integer index = model.get(row.key);
            if (index != null && row.usable()) container.onItemBound(row.key, index);
            row.render(true);
        }
    }

    @Override public boolean onKey(DialogInterface source, int keyCode, KeyEvent event) {
        if (source != dialog || closed || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        refresh();
        return dispatcher.dispatch(event);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }
    @Override public void onWindowFocusChanged(boolean focused) { refresh(); }

    private void close() {
        if (closed) return;
        closed = true;
        if (ownerAt(decor) == this) OWNERS.remove(decor);
        decor.removeCallbacks(frame);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(this);
        if (keyListenerInstalled) dialog.setOnKeyListener(null);
        for (Row row : mounted.values()) row.close();
        mounted.clear();
        session.close();
        dispatcher.detach();
    }

    private static final class Row implements InvocationHandler {
        private final VideoTrackSheetOwner owner;
        private final Key key;
        private final int menu;
        private final Object requester, listener, focusEvent, positionEvent;
        private final PinnedTopDraw drawing;
        private Object action, coordinates;
        private NativeComposeControl control;
        private boolean focused;

        Row(VideoTrackSheetOwner owner, Key key, int menu) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.menu = menu;
            PinnedVideoComposeOwner.Api api = owner.api;
            requester = api.requesterType.getConstructor().newInstance();
            listener = Proxy.newProxyInstance(api.observerType.getClassLoader(),
                    new Class<?>[]{api.observerType}, this);
            drawing = new PinnedTopDraw(api.drawing, false);
            focusEvent = api.drawing.callback(state -> {
                focused = state == api.active || state == api.captured;
                if (control != null) control.onFocusChanged(focused);
                render(owner.decor.hasWindowFocus());
            });
            positionEvent = api.drawing.callback(value -> {
                coordinates = value;
                owner.schedule();
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeVideoTrackSheetRow";
                case "d":
                    if (owner.closed) return null;
                    Row previous = owner.mounted.put(key, this);
                    if (previous != null && previous != this) previous.close();
                    if (owner.scope != null && owner.scopedMenu == menu && owner.model.containsKey(key)
                            && !owner.dirty) bind();
                    owner.schedule();
                    return null;
                case "e":
                case "f":
                    owner.mounted.remove(key, this);
                    close();
                    owner.schedule();
                    return null;
                default: throw new IllegalStateException("Unexpected track row lifecycle");
            }
        }

        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, key,
                    VideoPanelNavigation.ROUTE, VideoTrackSheetNavigation.scope(menu),
                    this::usable, this::activate, new PinnedComposeRequester(requester));
            if (focused) control.onFocusChanged(true);
        }

        boolean usable() {
            return coordinates != null && owner.api.attached(coordinates) && owner.menu == menu
                    && owner.video.currentOptionsMenu() == menu && owner.mounted.get(key) == this;
        }

        boolean activate() {
            if (!focused || !usable()) return false;
            if (menu != SUBTITLE_SETTINGS
                    && owner.video.currentOptionTracks(menu == SUBTITLE_LANGUAGE) != owner.source) return false;
            try {
                owner.api.actionInvoke.invoke(action);
                return true;
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        void render(boolean active) { drawing.target(null, focused, active && usable()); }

        void close() {
            if (control != null) control.close();
            control = null;
            coordinates = null;
            drawing.dispose();
        }
    }
}
