package tv.applemusic.navigation.settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PreferenceOptionOrderTest {
    private enum Value { OFF, ON }
    public static void main(String[] args) {
        List<String> first = PreferenceOptionOrder.keys(Arrays.asList(2, 1, 3));
        require(first.size() == 3 && first.get(0).endsWith(":2") && first.get(1).endsWith(":1"), "native order");
        List<String> moved = PreferenceOptionOrder.keys(Arrays.asList(1, 2, 3));
        require(first.get(0).equals(moved.get(1)), "stable identity independent from index");
        require(PreferenceOptionOrder.keys(Arrays.asList(1, "1", 1L)).size() == 3, "type identity");
        require(PreferenceOptionOrder.keys(Arrays.asList(Value.OFF, Value.ON)).size() == 2, "enum identity");
        require(PreferenceOptionOrder.keys(Arrays.asList(1, 1)).isEmpty(), "duplicate values fail closed");
        require(PreferenceOptionOrder.keys(Arrays.asList(1, null)).isEmpty(), "null values fail closed");
        require(PreferenceOptionOrder.keys(Arrays.asList(1, new Object())).isEmpty(), "unknown values fail closed");
        require(PreferenceOptionOrder.keys(Collections.emptyList()).isEmpty(), "no phantom entries");
        System.out.println("PreferenceOptionOrderTest passed (3 model scenarios)");
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
