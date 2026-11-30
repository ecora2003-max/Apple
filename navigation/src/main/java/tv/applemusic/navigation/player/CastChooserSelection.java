package tv.applemusic.navigation.player;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Original adapter positions for discoverable Cast routes; null entries are disabled or unknown. */
final class CastChooserSelection {
    private final Set<String> activated = new HashSet<>();
    private Map<String, Integer> routes = new LinkedHashMap<>();
    private String focused;
    private int index = -1;

    void update(List<String> nativeOrder) {
        Map<String, Integer> next = new LinkedHashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (int position = 0; position < nativeOrder.size(); position++) {
            String route = nativeOrder.get(position);
            if (route == null || route.isEmpty()) continue;
            if (next.putIfAbsent(route, position) != null) ambiguous.add(route);
        }
        next.keySet().removeAll(ambiguous);
        if (routes.equals(next)) return;
        routes = next;
        Integer retained = focused == null ? null : routes.get(focused);
        if (retained != null) {
            index = retained;
            return;
        }

        // Prefer the next survivor at the old adapter position, then the closest previous row.
        Map.Entry<String, Integer> replacement = null;
        for (Map.Entry<String, Integer> entry : routes.entrySet()) {
            replacement = entry;
            if (entry.getValue() >= index) break;
        }
        if (replacement == null) {
            focused = null;
            index = -1;
        } else {
            focus(replacement);
        }
    }

    boolean move(int direction) {
        Map.Entry<String, Integer> prior = null;
        for (Map.Entry<String, Integer> entry : routes.entrySet()) {
            if (direction > 0 && entry.getValue() > index) {
                focus(entry);
                return true;
            }
            if (direction < 0 && entry.getValue() >= index) {
                if (prior == null) return false;
                focus(prior);
                return true;
            }
            prior = entry;
        }
        return false;
    }

    private void focus(Map.Entry<String, Integer> route) {
        focused = route.getKey();
        index = route.getValue();
    }

    int index() { return index; }

    boolean confirms(String route, int position) {
        return focused != null && index == position && Objects.equals(focused, route);
    }

    boolean beginActivation(String route, int position) {
        // The native chooser closes when a route is selected. Discovery updates do not prove failure.
        return confirms(route, position) && activated.add(route);
    }

    void abandonActivation(String route) { activated.remove(route); }
}
