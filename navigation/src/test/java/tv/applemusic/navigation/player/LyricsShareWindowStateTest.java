package tv.applemusic.navigation.player;

import java.util.Collections;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;

import static tv.applemusic.navigation.player.LyricsShareWindowState.Change.*;

public final class LyricsShareWindowStateTest {
    public static void main(String[] args) {
        requiresConfirmedOrigin();
        LyricsShareWindowState state = new LyricsShareWindowState();
        assert state.observe(false, false, true) == NONE;
        assert state.observe(true, false, false) == NONE;
        assert state.observe(true, true, true) == NONE;
        assert state.observe(true, true, false) == OPEN;
        Object initialActivation = state.activation();
        assert initialActivation != null;
        assert state.observe(true, true, false) == NONE;
        // A nested native dialog or Android chooser may hide the sheet while the activity is still unfocused.
        assert state.observe(true, false, false) == NONE;
        assert state.observe(false, false, false) == NONE;
        assert state.observe(true, true, false) == NONE;
        assert state.observe(false, false, true) == RELEASE;
        assert state.observe(false, false, true) == NONE;
        assert state.observe(true, true, false) == OPEN;
        assert state.activation() != null && state.activation() != initialActivation;
        assert state.detach() == RELEASE;
        assert state.activation() == null;
        assert state.detach() == NONE;
        assert state.observe(true, true, false) == NONE;

        LyricsShareWindowState neverShown = new LyricsShareWindowState();
        assert neverShown.detach() == NONE;
        assert neverShown.observe(true, true, false) == NONE;
        System.out.println("LyricsShareWindowStateTest passed");
    }

    private static void requiresConfirmedOrigin() {
        NavigationGraph.Key a = LyricsPanelNavigation.line(7, 1);
        NavigationGraph.Key b = LyricsPanelNavigation.line(7, 2);
        NavigationGraph graph = LyricsPanelNavigation.graph(Collections.emptyList(), java.util.Arrays.asList(
                new NavigationGraph.Node(a, "line", true), new NavigationGraph.Node(b, "line", true)),
                Collections.emptyList(), Collections.emptyList(), a, false);
        NavigationHistory.Frame first = new NavigationHistory.Frame(graph, null, a, Collections.emptyMap());
        NavigationHistory.Frame second = new NavigationHistory.Frame(graph, null, b, Collections.emptyMap());
        NavigationHistory.Frame empty = new NavigationHistory.Frame(graph, null, null, Collections.emptyMap());
        assert LyricsShareWindowState.confirmedOrigin(null, null, false) == null;
        assert LyricsShareWindowState.confirmedOrigin(null, empty, false) == null;
        assert LyricsShareWindowState.confirmedOrigin(empty, first, false) == null;
        assert LyricsShareWindowState.confirmedOrigin(null, first, true) == null;
        assert LyricsShareWindowState.confirmedOrigin(first, first, true) == null;
        assert LyricsShareWindowState.confirmedOrigin(first, second, false) == null;
        assert LyricsShareWindowState.confirmedOrigin(first, first, false) == first;
        assert LyricsShareWindowState.confirmedOrigin(null, second, false) == second;
    }
}
