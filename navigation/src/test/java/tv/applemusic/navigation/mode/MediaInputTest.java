package tv.applemusic.navigation.mode;

import static tv.applemusic.navigation.input.InputRouter.Key.BACK;
import static tv.applemusic.navigation.input.InputRouter.Key.DOWN;
import static tv.applemusic.navigation.input.InputRouter.Key.OK;
import static tv.applemusic.navigation.input.InputRouter.Key.OTHER;
import static tv.applemusic.navigation.input.InputRouter.Key.RIGHT;
import static tv.applemusic.navigation.input.InputRouter.Phase.REPEAT;
import static tv.applemusic.navigation.input.InputRouter.Phase.UP;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Policy;

/** Verifies media input behavior against simulated native binding callbacks. */
public final class MediaInputTest {
    public static void main(String[] args) {
        videoFirstPressOnlyRevealsAndRestores();
        videoPendingRevealIsCoalescedAndCancelled();
        videoKeepsControlsOpenDuringEditing();
        lyricPauseDoesNotChangePlaybackState();
        unavailableLyricPauseLeavesNativeControl();
        System.out.println("MediaInputTest passed (5 host scenarios)");
    }

    private static void videoFirstPressOnlyRevealsAndRestores() {
        Video video = new Video();
        video.router.handle(RIGHT, InputRouter.Phase.DOWN, 0);
        equal(1, video.reveals);
        equal(0, video.focusRestores);
        equal(Arrays.asList(true), video.suspensions);

        video.visible = true;
        video.ready.accept(true);
        video.router.handle(RIGHT, REPEAT, 50);
        video.router.handle(RIGHT, UP, 51);
        equal(1, video.focusRestores);
        equal(0, video.navigation.size());
        equal(Arrays.asList(true, false), video.suspensions);

        video.press(RIGHT, 60);
        equal(Arrays.asList(RIGHT), video.navigation);
        equal(1, video.interactions);
    }

    private static void videoPendingRevealIsCoalescedAndCancelled() {
        Video video = new Video();
        video.press(OK, 0);
        video.press(DOWN, 2);
        equal(1, video.reveals);
        equal(0, video.navigation.size());
        video.press(BACK, 5);
        equal(Arrays.asList(BACK), video.navigation);
        equal(false, video.router.handle(OTHER, InputRouter.Phase.DOWN, 7));

        video.input.close();
        video.visible = true;
        video.ready.accept(true);
        equal(1, video.cancels);
        equal(0, video.focusRestores);
        equal(Arrays.asList(true, false), video.suspensions);
        equal(false, video.router.handle(RIGHT, InputRouter.Phase.DOWN, 10));
    }

    private static void videoKeepsControlsOpenDuringEditing() {
        Video video = new Video();
        video.press(RIGHT, 0);
        video.input.setContinuingInteraction(true);
        video.visible = true;
        video.ready.accept(true);
        equal(Arrays.asList(true), video.suspensions);
        video.input.setContinuingInteraction(false);
        equal(Arrays.asList(true, false), video.suspensions);
        video.input.close();
        equal(0, video.cancels);
    }

    private static void lyricPauseDoesNotChangePlaybackState() {
        LyricPane pane = new LyricPane();
        LyricsScrollMode mode = new LyricsScrollMode(pane);
        pane.playhead(1);
        equal(1, pane.scrollLine);
        equal(true, mode.beginManualNavigation());
        equal(true, mode.beginManualNavigation());
        equal(1, pane.pauses);
        pane.scrollLine = 8;
        pane.playhead(2);
        equal(2, pane.playingLine);
        equal(8, pane.scrollLine);

        mode.resumeFollowing();
        mode.resumeFollowing();
        equal(1, pane.resumes);
        pane.playhead(3);
        equal(3, pane.playingLine);
        equal(3, pane.scrollLine);
    }

    private static void unavailableLyricPauseLeavesNativeControl() {
        LyricsScrollMode mode = new LyricsScrollMode(() -> null);
        equal(false, mode.beginManualNavigation());
        mode.resumeFollowing();
    }

    private static final class Video implements VideoControlsInput.Binding {
        final List<Key> navigation = new ArrayList<>();
        final List<Boolean> suspensions = new ArrayList<>();
        final InputRouter router = new InputRouter();
        final VideoControlsInput input;
        boolean visible;
        int reveals;
        int focusRestores;
        int cancels;
        int interactions;
        Consumer<Boolean> ready;

        Video() {
            input = new VideoControlsInput(this, new InputRouter.Target() {
                @Override
                public Policy policy(Key key) {
                    return key.isDirection() ? Policy.REPEAT : Policy.PRESS;
                }

                @Override
                public void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis) {
                    navigation.add(key);
                }
            });
            router.setContext(new InputRouter.Context(new InputRouter.Scope(input, null), null));
        }

        @Override
        public boolean controlsVisible() {
            return visible;
        }

        @Override
        public Runnable reveal(Consumer<Boolean> callback) {
            reveals++;
            ready = callback;
            return () -> cancels++;
        }

        @Override
        public void restoreControlFocus() {
            focusRestores++;
        }

        @Override
        public void suspendAutoHide(boolean suspended) {
            suspensions.add(suspended);
        }

        @Override
        public void noteInteraction() {
            interactions++;
        }

        void press(Key key, long now) {
            router.handle(key, InputRouter.Phase.DOWN, now);
            router.handle(key, UP, now + 1);
        }
    }

    private static final class LyricPane implements LyricsScrollMode.Binding {
        private boolean following = true;
        int pauses;
        int resumes;
        int playingLine;
        int scrollLine;

        @Override
        public Runnable pauseAutomaticPositioning() {
            following = false;
            pauses++;
            return () -> {
                following = true;
                resumes++;
            };
        }

        void playhead(int line) {
            playingLine = line;
            if (following) {
                scrollLine = line;
            }
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + " but received " + actual);
        }
    }
}
