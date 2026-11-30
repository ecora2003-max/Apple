package tv.applemusic.navigation.player;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.mode.LyricsScrollMode;

public final class LyricsVerseFollowTest {
    public static void main(String[] args) {
        Key a = LyricsPanelNavigation.line(2, 97), b = LyricsPanelNavigation.line(2, 98);
        Key later = LyricsPanelNavigation.line(2, 99), oldSong = LyricsPanelNavigation.line(1, 99);
        Key title = new Key(LyricsPanelNavigation.TITLE, "artwork");
        int[] transitions = {0, 0};
        LyricsScrollMode mode = new LyricsScrollMode(() -> {
            transitions[0]++;
            return () -> transitions[1]++;
        });
        LyricsVerseFollow.confirmed(mode, null, a, null, later);
        LyricsVerseFollow.confirmed(mode, title, a, Direction.DOWN, later);
        LyricsVerseFollow.confirmed(mode, a, LyricsPanelNavigation.PLAY, Direction.DOWN, later);
        LyricsVerseFollow.confirmed(mode, a, b, Direction.RIGHT, later);
        LyricsVerseFollow.confirmed(mode, a, a, Direction.UP, later);
        assert transitions[0] == 0 && transitions[1] == 0;

        LyricsVerseFollow.confirmed(mode, a, b, Direction.DOWN, later);
        LyricsVerseFollow.confirmed(mode, b, a, Direction.UP, null);
        // Playback caught up with the focus during a model publication. Only a directed return releases.
        LyricsVerseFollow.confirmed(mode, null, a, null, a);
        LyricsVerseFollow.confirmed(mode, a, b, Direction.DOWN, oldSong);
        LyricsVerseFollow.confirmed(mode, b, later, Direction.DOWN, oldSong);
        assert transitions[0] == 1 && transitions[1] == 0;

        LyricsVerseFollow.confirmed(mode, later, b, Direction.UP, b);
        LyricsVerseFollow.confirmed(mode, b, a, Direction.UP, a);
        assert transitions[0] == 1 && transitions[1] == 1;
        LyricsVerseFollow.confirmed(mode, a, b, Direction.DOWN, a);
        LyricsVerseFollow.confirmed(mode, b, title, Direction.UP, b);
        LyricsVerseFollow.confirmed(mode, title, a, Direction.DOWN, b);
        assert transitions[1] == 1;
        LyricsVerseFollow.confirmed(mode, title, b, Direction.DOWN, b);
        assert transitions[0] == 2 && transitions[1] == 2;
        LyricsVerseFollow.confirmed(mode, b, a, Direction.UP, b);
        LyricsVerseFollow.returned(mode, title, a);
        LyricsVerseFollow.returned(mode, a, oldSong);
        assert transitions[1] == 2;
        LyricsVerseFollow.returned(mode, a, a); // Actual modal/window return.
        assert transitions[0] == 3 && transitions[1] == 3;

        LyricsVerseFollow.PlaybackStep step = LyricsVerseFollow.PlaybackStep.from(a, b);
        assert step != null && step.stillCurrent(a, a, false, b);
        assert step.stillCurrent(a, null, true, b); // Original Recycler lost its old holder.
        assert !step.stillCurrent(a, null, false, b); // An unregistered external control has focus.
        assert !step.stillCurrent(a, title, false, b);
        assert !step.stillCurrent(LyricsPanelNavigation.PLAY, a, false, b);
        assert !step.stillCurrent(a, a, false, oldSong);
        assert !step.stillCurrent(a, a, false, later);
        assert LyricsVerseFollow.PlaybackStep.from(title, b) == null;
        assert LyricsVerseFollow.PlaybackStep.from(a, a) == null;
        assert LyricsVerseFollow.PlaybackStep.from(null, b) == null;
        assert LyricsVerseFollow.PlaybackStep.from(b, null) == null;
        System.out.println("LyricsVerseFollowTest passed.");
    }
}
