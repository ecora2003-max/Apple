package tv.applemusic.navigation.player;

import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.mode.VideoControlsInput;
import tv.applemusic.navigation.player.VideoPanelNavigation.Action;

public final class VideoPanelNavigationTest {
    public static void main(String[] args) {
        revealsOnlyMountedNativeTransport();
        restoresActualPreviousActionAcrossHide();
        usesOriginalVisibleOptionsAndRtlOrder();
        reachesOnlyMountedNativeTrackActions();
        entersActualSliderAndReturnsToPriorTransportAction();
        editsImmediatelyInMillisecondsAndEndsOnTrackChange();
        sliderOwnsInputOnlyAfterExplicitEditAndReturnsToTransport();
        nativeFocusLossDelegatesUntilAHiddenRevealOwnsInput();
        System.out.println("VideoPanelNavigationTest passed.");
    }

    private static void revealsOnlyMountedNativeTransport() {
        NavigationGraph hidden = VideoPanelNavigation.graph(Set.of(), Action.PLAY_PAUSE, false);
        assert hidden.entry(group -> null) == null;
        NavigationGraph visible = VideoPanelNavigation.graph(
                Set.of(Action.PLAY_PAUSE, Action.FORWARD, Action.EXIT), Action.BACKWARD, false);
        assert visible.entry(group -> null).key.equals(Action.PLAY_PAUSE.key);
        assert visible.available(Action.BACKWARD.key) == null;
        assert visible.move(Action.PLAY_PAUSE.key, Direction.LEFT, false, group -> null) == null;
        assert move(visible, Action.PLAY_PAUSE, Direction.RIGHT).equals(Action.FORWARD.key);
    }

    private static void restoresActualPreviousActionAcrossHide() {
        NavigationGraph visible = VideoPanelNavigation.graph(EnumSet.allOf(Action.class), Action.MUTE, false);
        assert visible.entry(group -> null).key.equals(Action.MUTE.key);
        assert move(visible, Action.MUTE, Direction.DOWN).equals(Action.PLAY_PAUSE.key);
        assert move(visible, Action.PLAY_PAUSE, Direction.UP).equals(Action.EXIT.key);
        NavigationGraph noPriorControl = VideoPanelNavigation.graph(Set.of(Action.EXIT), Action.MUTE, false);
        assert noPriorControl.entry(group -> null).key.equals(Action.EXIT.key);
        assert noPriorControl.move(Action.EXIT.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void usesOriginalVisibleOptionsAndRtlOrder() {
        NavigationGraph rtl = VideoPanelNavigation.graph(EnumSet.allOf(Action.class), null, true);
        assert move(rtl, Action.PLAY_PAUSE, Direction.LEFT).equals(Action.FORWARD.key);
        assert move(rtl, Action.PLAY_PAUSE, Direction.RIGHT).equals(Action.BACKWARD.key);
        assert move(rtl, Action.MUTE, Direction.RIGHT).equals(Action.EXIT.key);
    }

    private static void reachesOnlyMountedNativeTrackActions() {
        Set<Action> mounted = Set.of(Action.PLAY_PAUSE, Action.PROGRESS, Action.LANGUAGES, Action.SUBTITLES);
        NavigationGraph tracks = VideoPanelNavigation.graph(mounted, Action.SUBTITLES, false);
        assert tracks.entry(group -> null).key.equals(Action.SUBTITLES.key);
        assert move(tracks, Action.PROGRESS, Direction.DOWN).equals(Action.LANGUAGES.key);
        assert move(tracks, Action.LANGUAGES, Direction.RIGHT).equals(Action.SUBTITLES.key);
        assert move(tracks, Action.SUBTITLES, Direction.UP).equals(Action.PROGRESS.key);
        assert tracks.available(Action.OVERFLOW.key) == null;
        NavigationGraph rtl = VideoPanelNavigation.graph(mounted, null, true);
        assert move(rtl, Action.LANGUAGES, Direction.LEFT).equals(Action.SUBTITLES.key);

        NavigationGraph compact = VideoPanelNavigation.graph(Set.of(Action.PLAY_PAUSE, Action.OVERFLOW), null, false);
        assert move(compact, Action.PLAY_PAUSE, Direction.DOWN).equals(Action.OVERFLOW.key);
        assert move(compact, Action.OVERFLOW, Direction.UP).equals(Action.PLAY_PAUSE.key);
        assert compact.available(Action.LANGUAGES.key) == null;
    }

    private static void entersActualSliderAndReturnsToPriorTransportAction() {
        NavigationGraph visible = VideoPanelNavigation.graph(EnumSet.allOf(Action.class), Action.PROGRESS, false);
        assert visible.entry(group -> null).key.equals(Action.PROGRESS.key);
        assert move(visible, Action.FORWARD, Direction.DOWN).equals(Action.PROGRESS.key);
        assert visible.move(Action.PROGRESS.key, Direction.UP, false, group -> Action.FORWARD.key)
                .node.key.equals(Action.FORWARD.key);
        assert visible.move(Action.PROGRESS.key, Direction.RIGHT, false, group -> null) == null;
        NavigationGraph seekUnavailable = VideoPanelNavigation.graph(Set.of(Action.PLAY_PAUSE), null, false);
        assert seekUnavailable.available(Action.PROGRESS.key) == null;
        assert seekUnavailable.move(Action.PLAY_PAUSE.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void editsImmediatelyInMillisecondsAndEndsOnTrackChange() {
        FakeImmediateVideo nativeVideo = new FakeImmediateVideo();
        NativeEditMode mode = new NativeEditMode();
        assert mode.begin(nativeVideo, VideoPanelNavigation.SEEK_RULES);
        assert nativeVideo.position == 30_000;
        mode.onInput(InputRouter.Key.RIGHT, InputRouter.Gesture.PRESS, 0, 0);
        assert nativeVideo.position == 35_000;
        assert mode.repeatIntervalMillis(InputRouter.Key.RIGHT, 1, 700) == 160;
        mode.onInput(InputRouter.Key.RIGHT, InputRouter.Gesture.REPEAT, 1, 700);
        assert nativeVideo.position == 50_000;
        mode.onInput(InputRouter.Key.BACK, InputRouter.Gesture.PRESS, 0, 0);
        assert nativeVideo.position == 50_000 && nativeVideo.exit == NativeEditMode.Exit.CLOSED;

        assert mode.begin(nativeVideo, VideoPanelNavigation.SEEK_RULES);
        nativeVideo.revision++;
        mode.onInput(InputRouter.Key.LEFT, InputRouter.Gesture.PRESS, 0, 0);
        assert nativeVideo.position == 50_000 && nativeVideo.exit == NativeEditMode.Exit.INVALIDATED;
    }

    private static class FakeImmediateVideo implements NativeEditMode.Binding {
        long position = 30_000;
        long revision;
        NativeEditMode.Exit exit;

        @Override public NativeEditMode.Semantics semantics() { return NativeEditMode.Semantics.IMMEDIATE; }
        @Override public NativeEditMode.Snapshot snapshot() {
            return new NativeEditMode.Snapshot(VideoPanelNavigation.SCOPE, Action.PROGRESS.key.item,
                    revision, position, 0, 60_000);
        }
        @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) { return snapshot(); }
        @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
            position = destination;
            return snapshot();
        }
        @Override public void end(NativeEditMode.Exit reason) { exit = reason; }
    }

    private static void sliderOwnsInputOnlyAfterExplicitEditAndReturnsToTransport() {
        Overlay overlay = new Overlay();
        assert overlay.press(InputRouter.Key.DOWN) && overlay.actual.equals(Action.PROGRESS.key);
        assert overlay.press(InputRouter.Key.LEFT) && overlay.press(InputRouter.Key.RIGHT);
        assert overlay.video.position == 30_000 && overlay.activations == 0;
        assert overlay.press(InputRouter.Key.OK) && overlay.edit.isActive();
        assert overlay.press(InputRouter.Key.RIGHT) && overlay.video.position == 35_000;
        assert overlay.press(InputRouter.Key.LEFT) && overlay.video.position == 30_000;
        assert overlay.press(InputRouter.Key.UP) && overlay.actual.equals(Action.PROGRESS.key);
        assert overlay.press(InputRouter.Key.BACK) && !overlay.edit.isActive();
        assert overlay.press(InputRouter.Key.UP) && overlay.actual.equals(Action.PLAY_PAUSE.key);
        assert overlay.activations == 1 && overlay.fade.equals(List.of(true, false));
    }

    private static void nativeFocusLossDelegatesUntilAHiddenRevealOwnsInput() {
        Overlay overlay = new Overlay();
        assert overlay.actual.equals(Action.PLAY_PAUSE.key);
        overlay.actual = null;
        overlay.session.focus().nativeFocusLost(overlay, Action.PLAY_PAUSE.key);
        assert overlay.session.focus().confirmedFocus().equals(Action.PLAY_PAUSE.key);
        overlay.session.focus().adoptNativeFocus(VideoPanelNavigation.ROUTE, VideoPanelNavigation.SCOPE, null);
        assert overlay.session.setNativeInput(overlay.scope, true);
        assert !overlay.press(InputRouter.Key.RIGHT) && !overlay.press(InputRouter.Key.OK);
        assert overlay.activations == 0 && overlay.actual == null;

        overlay.visible = false;
        overlay.session.update(overlay.scope,
                VideoPanelNavigation.graph(Set.of(), Action.PLAY_PAUSE, false));
        assert overlay.session.setNativeInput(overlay.scope, false);
        assert overlay.press(InputRouter.Key.OK);
        assert overlay.actual == null && overlay.activations == 0 && overlay.fade.equals(List.of(true));
        overlay.visible = true;
        overlay.revealReady.accept(true);
        assert overlay.actual.equals(Action.PLAY_PAUSE.key) && overlay.activations == 0;
        assert overlay.fade.equals(List.of(true, false));
    }

    private static final class Overlay implements FocusController.Adapter, VideoControlsInput.Binding, InputRouter.Target {
        final BoundNavigationSession session = new BoundNavigationSession();
        final NativeEditMode edit = new NativeEditMode();
        final VideoControlsInput controls = new VideoControlsInput(this, new NavigationInputTarget(session.focus(), null));
        final BoundNavigationSession.Scope scope = session.enter(
                VideoPanelNavigation.graph(EnumSet.allOf(Action.class), null, false), this, null, this, null);
        final FakeImmediateVideo video = new FakeImmediateVideo() {
            @Override public void end(NativeEditMode.Exit reason) {
                super.end(reason);
                controls.setContinuingInteraction(false);
            }
        };
        final List<Boolean> fade = new ArrayList<>();
        Key actual;
        int activations;
        boolean visible = true;
        Consumer<Boolean> revealReady;
        private long time;

        boolean press(InputRouter.Key key) {
            boolean taken = session.router().handle(key, InputRouter.Phase.DOWN, time++);
            assert session.router().handle(key, InputRouter.Phase.UP, time++) == taken;
            return taken;
        }
        @Override public FocusController.FocusResult tryFocus(FocusController.Request request) {
            actual = request.target.key;
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public void materialize(FocusController.Request request, Consumer<Boolean> completion) {
            completion.accept(false);
        }
        @Override public void position(FocusController.Request request) {}
        @Override public void cancel(FocusController.Request request) {}
        @Override public void targetUnavailable(FocusController.Request request) {}
        @Override public boolean activate(NavigationGraph.Node node) {
            if (!node.key.equals(actual)) return false;
            activations++;
            if (node.key.equals(Action.PROGRESS.key) && edit.begin(video, VideoPanelNavigation.SEEK_RULES)) {
                controls.setContinuingInteraction(true);
            }
            return true;
        }
        @Override public InputRouter.Policy policy(InputRouter.Key key) {
            return edit.isActive() ? edit.policy(key) : controls.policy(key);
        }
        @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeatIndex, long heldMillis) {
            if (edit.isActive()) edit.onInput(key, gesture, repeatIndex, heldMillis);
            else controls.onInput(key, gesture, repeatIndex, heldMillis);
        }
        @Override public boolean controlsVisible() { return visible; }
        @Override public Runnable reveal(Consumer<Boolean> ready) {
            revealReady = ready;
            return () -> revealReady = null;
        }
        @Override public void restoreControlFocus() {
            session.update(scope, VideoPanelNavigation.graph(EnumSet.allOf(Action.class), Action.PLAY_PAUSE, false));
        }
        @Override public void suspendAutoHide(boolean suspended) { fade.add(suspended); }
        @Override public void noteInteraction() {}
    }

    private static Key move(NavigationGraph graph, Action action, Direction direction) {
        return graph.move(action.key, direction, false, group -> null).node.key;
    }
}
