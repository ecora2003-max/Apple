package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;
import static tv.applemusic.navigation.library.DownloadingActions.BACK;
import static tv.applemusic.navigation.library.DownloadingActions.CANCEL_ALL;
import static tv.applemusic.navigation.library.DownloadingActions.PAUSE_RESUME;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class DownloadingActionsTest {
    public static void main(String[] args) {
        NavigationGraph full = DownloadingActions.graph(true, true, true, false);
        assert full.entry(ignored -> null).key.equals(BACK);
        assert move(full, BACK, RIGHT, null).equals(CANCEL_ALL);
        assert move(full, CANCEL_ALL, DOWN, null).equals(PAUSE_RESUME);
        assert move(full, PAUSE_RESUME, UP, CANCEL_ALL).equals(CANCEL_ALL);
        assert full.move(PAUSE_RESUME, DOWN, false, ignored -> null) == null;

        NavigationGraph rtl = DownloadingActions.graph(true, true, true, true);
        assert move(rtl, BACK, LEFT, null).equals(CANCEL_ALL);
        assert rtl.entry(ignored -> null).key.equals(BACK);

        NavigationGraph closeOnly = DownloadingActions.graph(true, false, false, false);
        assert closeOnly.available(CANCEL_ALL) == null;
        assert closeOnly.available(PAUSE_RESUME) == null;
        assert closeOnly.move(BACK, DOWN, false, ignored -> null) == null;
        assert DownloadingActions.graph(false, false, false, false).entry(ignored -> null) == null;
        assert DownloadingActions.graph(false, false, true, false).entry(ignored -> null).key.equals(PAUSE_RESUME);
        System.out.println("DownloadingActionsTest: 3 native command layout scenarios passed");
    }

    private static Key move(NavigationGraph graph, Key from, Direction direction, Key remembered) {
        return graph.move(from, direction, false, group -> remembered).node.key;
    }
}
