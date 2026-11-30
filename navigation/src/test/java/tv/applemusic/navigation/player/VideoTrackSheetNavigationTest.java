package tv.applemusic.navigation.player;

import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class VideoTrackSheetNavigationTest {
    public static void main(String[] args) {
        Key en = VideoTrackSheetNavigation.track(8);
        Key de = VideoTrackSheetNavigation.track(14);
        Key duplicate = VideoTrackSheetNavigation.track(18);
        Key commentary = VideoTrackSheetNavigation.track(21);
        Map<Key, Integer> slots = VideoTrackSheetNavigation.slots(List.of(en, duplicate, de, duplicate, commentary));
        assert slots.get(en) == 0 && slots.get(de) == 2 && slots.get(commentary) == 4;
        assert !slots.containsKey(duplicate);
        NavigationGraph graph = VideoTrackSheetNavigation.graph(0x7f0a08c0, slots.keySet());
        assert graph.entry(group -> null).key.equals(en);
        assert graph.move(en, Direction.DOWN, false, group -> null).node.key.equals(de);
        assert graph.move(de, Direction.DOWN, false, group -> null).node.key.equals(commentary);
        assert graph.move(commentary, Direction.DOWN, false, group -> null) == null;
        assert !graph.scope.equals(VideoTrackSheetNavigation.scope(0x7f0a08c8));
        Key on = VideoTrackSheetNavigation.track(0x7f0a08c7);
        Key off = VideoTrackSheetNavigation.track(0x7f0a08c6);
        Key language = VideoTrackSheetNavigation.track(0x7f0a08c8);
        Key style = VideoTrackSheetNavigation.track(0x7f0a08ca);
        NavigationGraph subtitle = VideoTrackSheetNavigation.graph(0x7f0a08c9,
                VideoTrackSheetNavigation.slots(List.of(on, off, language)).keySet());
        assert subtitle.available(style) == null;
        assert subtitle.move(on, Direction.DOWN, false, group -> null).node.key.equals(off);
        assert subtitle.move(off, Direction.DOWN, false, group -> null).node.key.equals(language);
        assert subtitle.move(language, Direction.DOWN, false, group -> null) == null;
        assert !subtitle.scope.equals(graph.scope);
        System.out.println("VideoTrackSheetNavigationTest passed.");
    }
}
