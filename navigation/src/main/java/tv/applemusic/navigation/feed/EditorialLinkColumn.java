package tv.applemusic.navigation.feed;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tv.applemusic.navigation.NavigationGraph.Key;

/** Joins O9.j's native shelf ordinal and complete Link list with its unique leading kind-391 section. */
final class EditorialLinkColumn {
    final Object section;
    final int slot;
    final List<?> items;
    final EditorialShelfOrder.Section model;

    private EditorialLinkColumn(Object section, int slot, List<?> items, List<Key> keys) {
        this.section = section;
        this.slot = slot;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
        this.model = EditorialShelfOrder.Section.links(keys);
    }

    static EditorialLinkColumn resolve(Map<Object, Integer> slots, int first, int ordinal, List<?> captured,
            int linkIndex, Object pageCallback, Object actionCallback) throws ReflectiveOperationException {
        if (pageCallback == null || pageCallback != actionCallback) return null;
        if (ordinal < 0 || ordinal >= slots.size() || linkIndex < 0 || linkIndex >= captured.size()) return null;
        int slot = first + ordinal;
        Object section = null;
        int preceding = 0;
        for (Map.Entry<Object, Integer> pair : slots.entrySet()) {
            if (pair.getValue() > slot) continue;
            Object row = pair.getKey();
            String kind = (String) row.getClass().getMethod("getKind").invoke(row);
            if (!linkKind(kind)) return null;
            preceding++;
            if (pair.getValue() == slot) section = row;
        }
        if (section == null || preceding != ordinal + 1) return null;
        Object[] nativeLinks = (Object[]) section.getClass().getMethod("getLinks").invoke(section);
        if (!sameItems(nativeLinks, captured)) return null;
        String id = (String) section.getClass().getMethod("getId").invoke(section);
        if (id == null || id.isEmpty()) return null;
        Method url = nativeLinks[0].getClass().getMethod("getUrl");
        Set<String> ids = new HashSet<>();
        List<Key> keys = new ArrayList<>();
        for (Object item : nativeLinks) {
            String key = (String) url.invoke(item);
            if (key == null || key.isEmpty() || !ids.add(key)) return null;
            keys.add(new Key("new:editorial-links:" + id, key));
        }
        return new EditorialLinkColumn(section, slot, captured, keys);
    }

    private static boolean linkKind(String kind) {
        try { return kind != null && Integer.parseInt(kind) == 391; }
        catch (NumberFormatException notAnEditorialKind) { return false; }
    }

    boolean current(List<?> captured) {
        try {
            Object[] links = (Object[]) section.getClass().getMethod("getLinks").invoke(section);
            if (!sameItems(links, items) || !sameItems(links, captured)
                    || !linkKind((String) section.getClass().getMethod("getKind").invoke(section))) return false;
            Method url = links[0].getClass().getMethod("getUrl");
            for (int i = 0; i < links.length; i++) {
                if (!model.cards.get(i).item.equals(url.invoke(links[i]))) return false;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException stale) {
            return false;
        }
    }

    private static boolean sameItems(Object[] links, List<?> items) {
        if (links == null || links.length != items.size() || links.length == 0) return false;
        for (int i = 0; i < links.length; i++) if (links[i] == null || links[i] != items.get(i)) return false;
        return true;
    }
}
