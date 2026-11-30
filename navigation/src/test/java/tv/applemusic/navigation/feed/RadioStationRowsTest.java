package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.List;

/** The source contracts distinguish native stations from editorial wrappers and other shared lockup types. */
public final class RadioStationRowsTest {
    public static final class Row {
        final String id, type, kind;
        Row(String id, String type, String kind) { this.id = id; this.type = type; this.kind = kind; }
        public String getId() { return id; }
        public String getType() { return type; }
        public Row getAttributes() { return kind == null ? null : this; }
        public String getEditorialElementKind() { return kind; }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Row first = new Row("first", "stations", null), next = new Row("next", "stations", "100");
        assert RadioStationRows.supported(List.of(first, next), "stations");
        assert !RadioStationRows.supported(List.of(first, next, first), "stations");
        assert !RadioStationRows.supported(List.of(first, new Row(null, "stations", null)), "stations");
        assert !RadioStationRows.supported(List.of(first, new Row("track", "songs", null)), "stations");
        assert !RadioStationRows.supported(Arrays.asList(first, null), "stations");
        for (String kind : List.of("489", "317", "0320", "+383", "unknown")) {
            assert !RadioStationRows.supported(List.of(first, new Row("wrapper", "stations", kind)), "stations");
        }
        assert !RadioStationRows.supported(List.of(), "stations");
        System.out.println("Direct native Radio station rows preserve identities and reject wrapped or mixed factories.");
    }
}
