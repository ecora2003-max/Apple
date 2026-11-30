package tv.applemusic.navigation.feed;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** U23 O9.p selects the slot from the ordered EditorialElement instances in the native list. */
final class EditorialSectionIndex {
    private EditorialSectionIndex() {}

    static Map<Object, Integer> build(List<?> rows, int first, Class<?> type, Method getId)
            throws ReflectiveOperationException {
        Map<Object, Integer> indexes = new IdentityHashMap<>();
        Map<String, Object> identities = new HashMap<>();
        int index = first;
        for (Object item : rows) {
            if (!type.isInstance(item)) continue;
            String id = (String) getId.invoke(item);
            if (id != null && !id.isEmpty()) {
                Object previous = identities.putIfAbsent(id, item);
                if (previous == null) indexes.put(item, index);
                else indexes.remove(previous);
            }
            index++;
        }
        return indexes;
    }
}
