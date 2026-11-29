package tv.applemusic.navigation.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Preserve the model's actual values and order. Unknown/duplicate values never get invented identities. */
public final class PreferenceOptionOrder {
    private PreferenceOptionOrder() {}

    public static List<String> keys(List<?> nativeValues) {
        if (nativeValues == null || nativeValues.isEmpty()) return Collections.emptyList();
        List<String> ordered = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (Object value : nativeValues) {
            String key = identity(value);
            if (key == null || !unique.add(key)) return Collections.emptyList();
            ordered.add(key);
        }
        return Collections.unmodifiableList(ordered);
    }

    private static String identity(Object value) {
        if (value instanceof Enum<?>) return ((Enum<?>) value).getDeclaringClass().getName() + ":" + ((Enum<?>) value).name();
        if (value instanceof String || value instanceof Integer || value instanceof Long || value instanceof Boolean
                || value instanceof Float || value instanceof Double || value instanceof Short || value instanceof Byte
                || value instanceof Character) return value.getClass().getName() + ":" + value;
        return null;
    }
}
