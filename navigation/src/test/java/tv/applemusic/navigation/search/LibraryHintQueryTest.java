package tv.applemusic.navigation.search;

public final class LibraryHintQueryTest {
    public static void main(String[] args) {
        LibraryHintQuery query = new LibraryHintQuery();
        Object first = new String("section");
        Object structurallyEqual = new String("section");
        check(!query.matches("a", first));
        query.begin("a");
        check(!query.publish("b", first));
        check(!query.matches("a", first));
        check(query.publish("a", first));
        check(query.matches("a", first));
        check(!query.matches("a", structurallyEqual));
        query.begin("b");
        check(!query.matches("a", first));
        check(!query.publish("a", first));
        check(query.publish("b", structurallyEqual));
        query.begin("a");
        check(!query.publish("a", first));
        check(!query.matches("a", first));
        query.begin("c");
        check(query.publish("c", first));
        query.begin("c");
        check(!query.publish("c", first));
        System.out.println("Native Library hint provenance fixtures passed (late replies, identity, query reuse).");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Native Library hint provenance");
    }
}
