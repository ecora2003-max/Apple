package tv.applemusic.navigation.player;

import java.util.Set;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.input.InputRouter;

/** Explicit native controls opening. The host keeps the timeline and original playback actions. */
final class LyricsControlsMode implements InputRouter.Target {
    interface Host {
        boolean canOpenFromLine();
        boolean onSeek();
        boolean show();
        void hide();
        void nextLine();
    }

    private enum Phase { LYRICS, OPENING, CONTROLS }
    private final Host host;
    private Phase phase = Phase.LYRICS;

    LyricsControlsMode(Host host) { this.host = host; }

    static NavigationHistory.Frame returnOrigin(NavigationHistory.Frame manualOrigin, long originSong, long liveSong,
            Set<Key> available) {
        if (manualOrigin == null || manualOrigin.focus == null || originSong != liveSong) return null;
        Key key = manualOrigin.focus.key;
        return LyricsPanelNavigation.LINES.equals(key.group) && available.contains(key) ? manualOrigin : null;
    }

    boolean holds() { return phase != Phase.LYRICS; }
    boolean opening() { return phase == Phase.OPENING; }
    void confirmed() { if (opening()) phase = Phase.CONTROLS; }
    void reset() { phase = Phase.LYRICS; }

    @Override public InputRouter.Policy policy(InputRouter.Key key) {
        if (holds()) {
            if (key == InputRouter.Key.BACK || key == InputRouter.Key.UP && phase == Phase.CONTROLS && host.onSeek())
                return InputRouter.Policy.PRESS;
            return opening() ? InputRouter.Policy.CONSUME : InputRouter.Policy.DELEGATE;
        }
        return key == InputRouter.Key.DOWN && host.canOpenFromLine()
                ? InputRouter.Policy.HOLD : InputRouter.Policy.DELEGATE;
    }

    @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
        if (holds()) {
            if (gesture == InputRouter.Gesture.PRESS && (key == InputRouter.Key.BACK
                    || key == InputRouter.Key.UP && phase == Phase.CONTROLS && host.onSeek())) {
                reset();
                host.hide();
            }
            return;
        }
        if (key != InputRouter.Key.DOWN || !host.canOpenFromLine()) return;
        if (gesture == InputRouter.Gesture.PRESS) {
            host.nextLine();
        } else if (gesture == InputRouter.Gesture.HOLD) {
            phase = Phase.OPENING;
            if (!host.show()) reset();
        }
    }
}
