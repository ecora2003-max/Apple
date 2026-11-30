package tv.applemusic.navigation.player;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.mode.LyricsScrollMode;

/** Automatic positioning changes only when a directed verse-to-verse focus move succeeds. */
final class LyricsVerseFollow {
    static boolean isVerseStep(Key source, Key target, Direction direction) {
        return (direction == Direction.UP || direction == Direction.DOWN)
                && source != null && target != null && !source.equals(target)
                && LyricsPanelNavigation.LINES.equals(source.group) && LyricsPanelNavigation.LINES.equals(target.group);
    }

    static void confirmed(LyricsScrollMode mode, Key source, Key target, Direction direction, Key playingLine) {
        if (isVerseStep(source, target, direction)) {
            if (target.equals(playingLine)) mode.resumeFollowing();
            else mode.beginManualNavigation();
        } else if (direction != null && source != null && !LyricsPanelNavigation.LINES.equals(source.group)) {
            returned(mode, target, playingLine);
        }
    }

    static void returned(LyricsScrollMode mode, Key target, Key playingLine) {
        if (target != null && LyricsPanelNavigation.LINES.equals(target.group) && target.equals(playingLine)) {
            mode.resumeFollowing();
        }
    }

    static final class PlaybackStep {
        final Key source, target;

        private PlaybackStep(Key source, Key target) {
            this.source = source;
            this.target = target;
        }

        static PlaybackStep from(Key confirmedVerse, Key playing) {
            if (confirmedVerse == null || playing == null || confirmedVerse.equals(playing)
                    || !LyricsPanelNavigation.LINES.equals(confirmedVerse.group)
                    || !LyricsPanelNavigation.LINES.equals(playing.group)) return null;
            return new PlaybackStep(confirmedVerse, playing);
        }

        boolean stillCurrent(Key confirmed, Key nativeFocus, boolean recyclerLostFocus, Key playing) {
            return target.equals(playing) && source.equals(confirmed)
                    && (source.equals(nativeFocus) || nativeFocus == null && recyclerLostFocus);
        }
    }

    private LyricsVerseFollow() {}
}
