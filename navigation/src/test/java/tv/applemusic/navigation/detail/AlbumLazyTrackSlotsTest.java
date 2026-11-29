package tv.applemusic.navigation.detail;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.detail.AlbumLazyTrackSlots.LoadedTrack;

public final class AlbumLazyTrackSlotsTest {
    public static void main(String[] args) {
        retainsNativeIndicesAcrossStructuralRows();
        recomputesIndicesAfterHeaderChanges();
        rejectsAmbiguousNativeKeys();
        rejectsAmbiguousModelIdentity();
        separatesTrackOptionsAndRetainsTheSameNativeSlot();
        doesNotRestoreAStaleOptionToAnotherTracksMenu();
        System.out.println("6 Compose album Paging slot scenarios passed");
    }

    private static void retainsNativeIndicesAcrossStructuralRows() {
        Object firstModel = new Object(), lastModel = new Object();
        AlbumLazyTrackSlots slots = new AlbumLazyTrackSlots("tracks", 2, Arrays.asList(
                new LoadedTrack(1, "track-1", firstModel), new LoadedTrack(4, "track-2", lastModel)));
        Key first = slots.keyFor(firstModel), last = slots.keyFor(lastModel);
        assert slots.indices().get(first) == 3;
        assert slots.indices().get(last) == 6;
        assert slots.indices().size() == 2;
        assert slots.keyFor(new Object()) == null;
    }

    private static void recomputesIndicesAfterHeaderChanges() {
        LoadedTrack original = new LoadedTrack(3, "stable-key", new Object());
        LoadedTrack replacement = new LoadedTrack(3, "stable-key", new Object());
        AlbumLazyTrackSlots initial = new AlbumLazyTrackSlots("tracks", 2, Collections.singletonList(original));
        AlbumLazyTrackSlots updated = new AlbumLazyTrackSlots("tracks", 1, Collections.singletonList(replacement));
        Key key = initial.keyFor(original.model);
        assert initial.indices().get(key) == 5;
        assert updated.indices().get(key) == 4;
        assert updated.keyFor(original.model) == null;
    }

    private static void rejectsAmbiguousNativeKeys() {
        expectRejected(new LoadedTrack(0, "duplicate", new Object()), new LoadedTrack(1, "duplicate", new Object()));
    }

    private static void rejectsAmbiguousModelIdentity() {
        Object model = new Object();
        expectRejected(new LoadedTrack(0, "first", model), new LoadedTrack(1, "second", model));
    }

    private static void separatesTrackOptionsAndRetainsTheSameNativeSlot() {
        AlbumLazyTrackSlots slots = new AlbumLazyTrackSlots("tracks", 2, Arrays.asList(
                new LoadedTrack(1, "first", new Object()), new LoadedTrack(5, "second", new Object())));
        Key first = new Key("tracks", "first"), second = new Key("tracks", "second");
        Key options = slots.optionsFor(first);
        assert !options.equals(first) && slots.rowFor(options).equals(first);
        assert slots.indices().get(slots.rowFor(options)) == 3;
        assert slots.rowFor(new Key(options.group, second.item)) == null;
        assert slots.rowFor(new Key("other-content", first.item)) == null;
        NavigationGraph graph = trackGraph(slots, first, second, true);
        assert graph.move(first, Direction.RIGHT, false, group -> null).node.key.equals(options);
        assert graph.move(options, Direction.LEFT, false, group -> null).node.key.equals(first);
        assert graph.move(options, Direction.DOWN, false, group -> null).node.key.equals(second);
        assert graph.move(slots.optionsFor(second), Direction.UP, false, group -> null).node.key.equals(first);
    }

    private static void doesNotRestoreAStaleOptionToAnotherTracksMenu() {
        AlbumLazyTrackSlots slots = new AlbumLazyTrackSlots("tracks", 0, Arrays.asList(
                new LoadedTrack(0, "first", new Object()), new LoadedTrack(1, "second", new Object())));
        Key first = new Key("tracks", "first"), second = new Key("tracks", "second");
        Key previousOption = slots.optionsFor(first);
        NavigationGraph initial = trackGraph(slots, first, second, true);
        NavigationGraph withoutFirstOption = trackGraph(slots, first, second, false);
        assert withoutFirstOption.move(first, Direction.RIGHT, false, group -> null) == null;
        assert withoutFirstOption.restore(initial.cursor(previousOption), group -> null).key.equals(first);
        assert withoutFirstOption.available(slots.optionsFor(second)) != null;
        assert slots.optionsFor(new Key("tracks", "placeholder")) == null;
    }

    private static NavigationGraph trackGraph(AlbumLazyTrackSlots slots, Key first, Key second, boolean hasFirstOption) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder("album/1", "album");
        DetailNavigation.Header header = new DetailNavigation.Header(null, null, Collections.emptyList(), null);
        DetailNavigation.register(builder, header, Arrays.asList(
                new DetailNavigation.Track(new Node(first, "MEDIA", true),
                        hasFirstOption ? new Node(slots.optionsFor(first), "OPTION", true) : null),
                new DetailNavigation.Track(new Node(second, "MEDIA", true),
                        new Node(slots.optionsFor(second), "OPTION", true))),
                null, Collections.emptyList(), null, null, null);
        return builder.build();
    }

    private static void expectRejected(LoadedTrack first, LoadedTrack second) {
        try {
            new AlbumLazyTrackSlots("tracks", 0, Arrays.asList(first, second));
            throw new AssertionError("Ambiguous native track was accepted");
        } catch (IllegalArgumentException expected) {
            assert expected.getMessage().contains("Ambiguous original album track declaration");
        }
    }
}
