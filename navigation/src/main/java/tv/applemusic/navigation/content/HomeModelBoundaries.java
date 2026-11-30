package tv.applemusic.navigation.content;

import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Closes the edges adjacent to unsupported slots in an original Home model sequence. */
final class HomeModelBoundaries {
    private HomeModelBoundaries() {}

    /** A null slot is unsupported. An empty slot is a proven actionless model. */
    static void stopAtGaps(List<List<Node>> slots, Direction backward, Direction forward,
            BiConsumer<Key, Direction> stop) {
        List<Node> previous = Collections.emptyList();
        boolean gap = false;
        for (List<Node> slot : slots) {
            if (slot == null) {
                if (!gap) previous.forEach(node -> stop.accept(node.key, forward));
                gap = true;
            } else if (!slot.isEmpty()) {
                if (gap) slot.forEach(node -> stop.accept(node.key, backward));
                previous = slot;
                gap = false;
            }
        }
    }
}
