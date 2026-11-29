package tv.applemusic.navigation.search;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The original category pager owns category identity and positional order. */
final class ResultCategoryOrder {
    private ResultCategoryOrder() {}

    static List<String> read(Map<?, ?> byIndex, int count) {
        if (count < 0 || byIndex.size() != count) throw new IllegalArgumentException("Incomplete categories");
        List<String> result = new ArrayList<>(count);
        Set<String> seen = new HashSet<>();
        for (int index = 0; index < count; index++) {
            Object item = byIndex.get(index);
            if (!(item instanceof Enum<?>)) throw new IllegalArgumentException("Unknown category");
            String identity = ((Enum<?>) item).name();
            if (!seen.add(identity)) throw new IllegalArgumentException("Duplicate category");
            result.add(identity);
        }
        return result;
    }

    static int neighbor(int index, int count, boolean right, boolean rightToLeft) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("Unknown category position");
        int delta = right != rightToLeft ? 1 : -1;
        return Math.max(0, Math.min(count - 1, index + delta));
    }
}
