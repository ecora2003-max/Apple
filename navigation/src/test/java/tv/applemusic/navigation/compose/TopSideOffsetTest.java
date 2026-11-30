package tv.applemusic.navigation.compose;

import java.util.List;
import java.util.Map;

public final class TopSideOffsetTest {
    public static void main(String[] args) {
        TopSideOffset slot = new TopSideOffset();
        long parked = slot.place(null, true, 720, true);
        assert (int) parked > 720 && !slot.ready(true);
        // Measurements inside the translated Box recover the original clickable's position.
        int nativeY = 61;
        assert nativeY + (int) parked - (int) slot.applied() == nativeY;
        long target = TopSideOffset.pack(-108, -20);
        assert TopSideOffset.relative(target, true, 900) == target;
        assert TopSideOffset.relative(target, false, 0) == target;
        assert TopSideOffset.relative(target, false, 900) == TopSideOffset.pack(108, -20);
        assert slot.needs(target);
        slot.requested(target);
        assert !slot.ready(true) && slot.awaitingFirstPlacement();
        assert slot.place(target, true, 720, true) == target && slot.ready(true);
        assert !slot.awaitingFirstPlacement() && !slot.needs(target);
        assert nativeY + (int) target - (int) slot.applied() == nativeY;

        TopSideOffset replacement = new TopSideOffset();
        assert !replacement.ready(true);
        assert replacement.place(null, true, 720, true) == parked;
        assert replacement.needs(0L);
        replacement.requested(0L);
        replacement.place(0L, true, 720, true);
        assert replacement.ready(true); // Zero is a confirmed original alignment here.

        TopSideOffset unsupported = new TopSideOffset();
        assert unsupported.place(null, false, 720, true) == 0L && unsupported.ready(false);
        assert unsupported.place(null, true, 720, true) == 0L && !unsupported.needs(target);
        TopSideOffset delayed = new TopSideOffset();
        assert delayed.place(null, false, 720, false) == 0L && delayed.needs(target);
        assert delayed.place(null, true, 720, true) == parked;
        assert delayed.place(null, true, 720, true) == parked; // Delayed valid coordinates never time out.
        delayed.useNative(); // Unresolved native control remains operable at its own position.
        delayed.place(0L, true, 720, true);
        assert delayed.ready(true) && !delayed.needs(target);

        List<String> leading = List.of("refresh", "back");
        List<String> trailing = List.of("playlist", "overflow");
        Map<String, Double> known = Map.of("back", 40d, "playlist", 44d);
        Map<String, Double> centers = ComposeTabRow.mountedSideCenters(0, 1280, 400, 800, 16, known, leading, trailing);
        assert centers.equals(Map.of("back", 364d, "playlist", 838d));
        Map<String, Double> all = Map.of("refresh", 40d, "back", 40d, "playlist", 44d, "overflow", 48d);
        centers = ComposeTabRow.mountedSideCenters(0, 1280, 400, 800, 16, all, leading, trailing);
        assert centers.equals(Map.of("refresh", 308d, "back", 364d, "playlist", 838d, "overflow", 900d));
        assert ComposeTabRow.mountedSideCenters(0, 1280, 400, 800, 16,
                Map.of("overflow", 48d), leading, trailing).isEmpty();
        System.out.println("Staged native top action placement and independent measured neighbors passed.");
    }
}
