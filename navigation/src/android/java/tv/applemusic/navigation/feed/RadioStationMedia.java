package tv.applemusic.navigation.feed;

import android.app.Activity;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The station factory of a real Radio success page and its native one-card pager. */
public final class RadioStationMedia {
    static final String ROUTE = "radio:station-shelves";
    private static final String TAG = "TVRadioStationMedia";
    private static final Set<RadioStationMedia> PAGES = Collections.newSetFromMap(new java.util.WeakHashMap<>());
    final NewEditorialPage page;
    private final WeakReference<Activity> activity;
    private final WeakReference<View> surface;
    private Map<Object, Section> sections = Collections.emptyMap();

    RadioStationMedia(Activity owner, View view, Object state, NativeFeedOrigin origin, Object composer)
            throws ReflectiveOperationException {
        activity = new WeakReference<>(owner);
        surface = new WeakReference<>(view);
        page = NewEditorialShelfOwner.radioPage(owner, view, state, origin, composer);
        PAGES.add(this);
    }

    void attach() {
        page.live = true;
        page.attached();
    }

    void close() {
        page.live = false;
        page.detached();
        sections = Collections.emptyMap();
        PAGES.remove(this);
    }

    void update(Object scope, int slots, boolean plainPrefix) {
        try {
            readIntervals(scope, slots, plainPrefix);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            sections = Collections.emptyMap();
            page.updateIndexes(Collections.emptyMap(), 0, slots, false);
            Log.w(TAG, "Native Radio station intervals unavailable", unavailable);
        }
    }

    private void readIntervals(Object scope, int slots, boolean plainPrefix) throws ReflectiveOperationException {
        Map<Object, Section> next = new IdentityHashMap<>();
        Map<String, Object> seen = new HashMap<>();
        Object intervals = field(scope, "a");
        Method at = intervals.getClass().getMethod("b", int.class);
        for (int index = 0; index < slots;) {
            Object interval = at.invoke(intervals, index);
            int start = (Integer) field(interval, "a"), count = (Integer) field(interval, "b");
            if (start != index || count <= 0 || count > slots - index) throw new IllegalArgumentException("Invalid Radio interval");
            Object renderer = count == 1 ? renderer(interval) : null;
            if (renderer != null) {
                Object entity = field(renderer, "a");
                String id = (String) call(entity, "getId");
                Object previous = id == null || id.isEmpty() ? entity : seen.putIfAbsent(id, entity);
                if (previous == null) {
                    Section section = stationSection(renderer, entity, id, index);
                    if (section != null) next.put(entity, section);
                } else next.remove(previous);
            }
            index += count;
        }
        sections = next;
        Map<Object, Integer> indexes = new IdentityHashMap<>();
        next.forEach((entity, slot) -> indexes.put(entity, slot.index));
        int prefix = plainPrefix && !indexes.containsValue(0) && slots > 0 ? 1 : 0;
        page.updateIndexes(indexes, prefix, slots - prefix, prefix == 0 || plainPrefix);
    }

    private Section stationSection(Object renderer, Object entity, String id, int index)
            throws ReflectiveOperationException {
        Object attributes = call(entity, "getAttributes");
        String[] types = attributes == null ? null : (String[]) call(attributes, "getResourceTypes");
        Object factory = field(renderer, types != null && types.length > 1 ? "b" : "c");
        if (!type(factory, "oa.e")) return null;
        Object raw = field(renderer, "f");
        if (!(raw instanceof List)) return null;
        List<?> rows = (List<?>) raw;
        Object heading = field(renderer, "g");
        if (!stationRows(rows, entity.getClass().getClassLoader())) return null;
        Section old = sections.get(entity);
        if (old != null && old.index == index && old.factory == factory && old.rows == rows
                && old.source.headingAction.get() == heading) return old;
        return new Section(index, factory, rows, new NewEditorialShelfOwner.Source(id, entity, null, heading, this));
    }

    boolean current(NewEditorialShelfOwner.Source source) {
        Section section = sections.get(source.section.get());
        return section != null && section.source == source;
    }

    boolean currentRow(NewEditorialShelfOwner.Source source, Object action, int index, String id) {
        Section section = sections.get(source.section.get());
        if (section == null || section.source != source || index >= section.rows.size() || !type(action, "oa.d")) return false;
        try {
            return section.callback.get() == field(action, "b") && section.factory == field(action, "e")
                    && section.rows == field(action, "d") && Integer.valueOf(index).equals(field(action, "c"))
                    && field(action, "a") != null && id.equals(call(section.rows.get(index), "getId"));
        } catch (ReflectiveOperationException | RuntimeException stale) {
            return false;
        }
    }

    private static boolean stationRows(List<?> rows, ClassLoader loader) throws ReflectiveOperationException {
        Object type = Class.forName("com.apple.android.music.mediaapi.models.Type", false, loader).getField("STATIONS").get(null);
        return RadioStationRows.supported(rows, (String) call(type, "getType"));
    }

    private static Object renderer(Object interval) throws ReflectiveOperationException {
        Object item = field(interval, "c");
        if (!type(item, "U.j")) return null;
        Object outer = field(item, "c");
        if (!type(outer, "H0.h")) return null;
        Object wrapper = field(outer, "c");
        if (!type(wrapper, "U.m")) return null;
        Object callback = field(wrapper, "a");
        if (!type(callback, "H0.h")) return null;
        Object owner = field(callback, "c");
        return type(owner, "oa.x") ? owner : null;
    }

    static NewEditorialShelfOwner.Source heading(Activity activity, View surface, Object heading) {
        NewEditorialShelfOwner.Source found = null;
        for (RadioStationMedia radio : PAGES) {
            if (radio.activity.get() != activity || radio.surface.get() != surface) continue;
            for (Section section : radio.sections.values()) {
                if (section.source.headingAction.get() != heading) continue;
                if (found != null) return null;
                found = section.source;
            }
        }
        return found;
    }

    static NewEditorialShelfOwner.Source pager(Activity activity, View surface, Object click, Object rows)
            throws ReflectiveOperationException {
        Object entity = field(click, "b");
        Section found = null;
        for (RadioStationMedia radio : PAGES) {
            if (radio.activity.get() != activity || radio.surface.get() != surface) continue;
            Section section = radio.sections.get(entity);
            if (section == null || section.rows != rows) continue;
            if (found != null) return null;
            found = section;
        }
        if (found == null) return null;
        found.callback = new WeakReference<>(click);
        return found.source;
    }

    /** Inserted immediately before the existing combined-clickable in the pinned station factory. */
    public static Object decorate(Object modifier, Object action, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || !type(action, "oa.d")) return modifier;
        try {
            Object click = field(action, "b");
            if (!type(click, "oa.v") || field(action, "a") == null) return modifier;
            Object entity = field(click, "b"), rows = field(action, "d"), factory = field(action, "e");
            int index = (Integer) field(action, "c");
            for (RadioStationMedia radio : PAGES) {
                Section section = radio.sections.get(entity);
                if (section == null || section.callback.get() != click || section.factory != factory
                        || section.rows != rows || index < 0 || index >= section.source.ids.size()) continue;
                NewEditorialShelfOwner.ListBinding binding = section.source.binding.get();
                if (binding == null || binding.page != radio.page || binding.sectionIndex != section.index) return modifier;
                return NewEditorialShelfOwner.decorateRow(modifier, action, composer, section.source, binding, index);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Original Radio station action unavailable", failure);
        }
        return modifier;
    }

    private static final class Section {
        final int index;
        final Object factory;
        final List<?> rows;
        final NewEditorialShelfOwner.Source source;
        WeakReference<Object> callback = new WeakReference<>(null);
        Section(int index, Object factory, List<?> rows, NewEditorialShelfOwner.Source source) {
            this.index = index;
            this.factory = factory;
            this.rows = rows;
            this.source = source;
        }
    }

    private static boolean type(Object value, String name) { return value != null && name.equals(value.getClass().getName()); }
    private static Object field(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getField(name).get(target);
    }
    private static Object call(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getMethod(name).invoke(target);
    }
}
