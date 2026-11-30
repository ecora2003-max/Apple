package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Map;

public final class EditorialSectionIndexTest {
    public static class Element {
        final String id;
        Element(String id) { this.id = id; }
        public String getId() { return id; }
    }

    private static final class NativeSubtype extends Element {
        NativeSubtype(String id) { super(id); }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Element first = new NativeSubtype("first"), last = new Element("last");
        Element x = new Element("repeat"), y = new Element("repeat"), unnamed = new Element(null);
        Map<Object, Integer> indexes = EditorialSectionIndex.build(
                Arrays.asList("non-editorial", first, x, null, unnamed, y, x, last), 2,
                Element.class, Element.class.getMethod("getId"));
        assert indexes.size() == 2 && indexes.get(first) == 2 && indexes.get(last) == 7;
        assert !indexes.containsKey(x) && !indexes.containsKey(y) && !indexes.containsKey(unnamed);
        assert !indexes.containsKey(new Element("first"));
        System.out.println("Native editorial slots retain unique mounted sections across mixed and ambiguous data.");
    }
}
