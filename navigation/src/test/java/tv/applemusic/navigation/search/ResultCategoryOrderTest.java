package tv.applemusic.navigation.search;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class ResultCategoryOrderTest {
    private enum Category { TOP, TRACKS, ALBUMS }

    public static void main(String[] args) {
        Map<Integer, Category> source = new HashMap<>();
        source.put(2, Category.TOP);
        source.put(0, Category.ALBUMS);
        source.put(1, Category.TRACKS);
        check(ResultCategoryOrder.read(source, 3).equals(Arrays.asList("ALBUMS", "TRACKS", "TOP")));
        check(ResultCategoryOrder.neighbor(0, 3, false, false) == 0);
        check(ResultCategoryOrder.neighbor(0, 3, true, false) == 1);
        check(ResultCategoryOrder.neighbor(0, 3, true, true) == 0);
        check(ResultCategoryOrder.neighbor(0, 3, false, true) == 1);
        source.remove(1);
        reject(source, 2);
        source.put(1, Category.TOP);
        reject(source, 3);
        System.out.println("Native result category fixtures passed (order, RTL, boundaries and incompatible models).");
    }

    private static void reject(Map<?, ?> source, int count) {
        try {
            ResultCategoryOrder.read(source, count);
            throw new AssertionError("Unsupported native category snapshot");
        } catch (IllegalArgumentException expected) {
            // No guessed tab mapping.
        }
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Native category order");
    }
}
