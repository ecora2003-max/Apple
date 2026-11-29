package tv.applemusic.navigation.detail;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.detail.AlbumLazyTrackSlots.LoadedTrack;

public final class AlbumLazyTrackSlotsTest {
    public static void main(String[] args) {
        retainsNativeIndicesAcrossStructuralRows();
        recomputesIndicesAfterHeaderChanges();
        rejectsAmbiguousNativeKeys();
        rejectsAmbiguousModelIdentity();
        System.out.println("4 Compose album Paging slot scenarios passed");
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

    private static void expectRejected(LoadedTrack first, LoadedTrack second) {
        try {
            new AlbumLazyTrackSlots("tracks", 0, Arrays.asList(first, second));
            throw new AssertionError("Ambiguous native track was accepted");
        } catch (IllegalArgumentException expected) {
            assert expected.getMessage().contains("Ambiguous original album track declaration");
        }
    }
}
