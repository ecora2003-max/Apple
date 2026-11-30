package tv.applemusic.navigation.feed;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The original station factory's direct, unwrapped media model. */
final class RadioStationRows {
    private RadioStationRows() {}

    static boolean supported(List<?> rows, String stationType) throws ReflectiveOperationException {
        if (rows.isEmpty() || stationType == null) return false;
        Set<String> ids = new HashSet<>();
        for (Object row : rows) {
            if (row == null || !stationType.equals(call(row, "getType"))) return false;
            String id = (String) call(row, "getId");
            if (id == null || id.isEmpty() || !ids.add(id)) return false;
            Object attributes = call(row, "getAttributes");
            String kind = attributes == null ? null : (String) call(attributes, "getEditorialElementKind");
            if (kind != null) {
                int value;
                try { value = Integer.parseInt(kind); }
                catch (NumberFormatException unavailable) { return false; }
                // oa.e unwraps the first contents child for these editorial wrapper kinds.
                if (value == 489 || value == 317 || value == 320 || value == 383) return false;
            }
        }
        return true;
    }

    private static Object call(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getMethod(name).invoke(owner);
    }
}
