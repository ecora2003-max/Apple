package tv.applemusic.navigation.library;

import java.util.Arrays;

public final class LibraryCardElevationTest {
    public static final class Modifier {
        final int z;
        Modifier(int z) { this.z = z; }
        public Modifier then(Modifier next) { return new Modifier(z + next.z); }
    }
    public static final class State {
        Object current;
        State(Object current) { this.current = current; }
        public Object getValue() { return current; }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        LibraryCardElevation elevation = new LibraryCardElevation(Modifier.class.getMethod("then", Modifier.class),
                State.class.getMethod("getValue"), new Modifier(1));
        Modifier card = new Modifier(0);
        State focused = new State(true), pinDrag = new State(null), categoryDrag = new State(null);
        java.util.List<State> keys = Arrays.asList(pinDrag, categoryDrag);
        assert ((Modifier) elevation.apply(card, focused, keys)).z == 2;
        pinDrag.current = "active pin";
        assert elevation.apply(card, focused, keys) == card;
        pinDrag.current = null; // stock animation may still draw the former pin at +1
        assert ((Modifier) elevation.apply(card, focused, keys)).z > 1;
        categoryDrag.current = "active category";
        assert elevation.apply(card, focused, keys) == card;
        categoryDrag.current = null;
        assert elevation.apply(card, focused, Arrays.asList(pinDrag, null)) == card;
        focused.current = false;
        assert elevation.apply(card, focused, keys) == card;
        System.out.println("Library card elevation over settling peers passed.");
    }
}
