package tv.applemusic.navigation.search;

import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Proves the exact native Library contents against their original request and published response. */
public final class SearchLibraryHintOwner {
    private static final String LIBRARY_SCOPE = "LIBRARY";
    private static final String LIBRARY_FRAGMENT =
            "com.apple.android.music.search.fragments.viewpager.Search2LibraryFragment";
    private static final String CONTROLLER =
            "com.apple.android.music.search.fragments.viewpager.SearchLibraryTopHintsEpoxyController";
    private static final Map<Object, LibraryHintQuery> QUERIES = new WeakHashMap<>();

    private final Object fragment;
    private final Object controller;
    private final Field section;
    private final Method viewModel;
    private final Method getData;

    public static void requestStarted(Object model, String term, Object scope) {
        if (!isLibrary(scope)) return;
        synchronized (QUERIES) {
            QUERIES.computeIfAbsent(model, unused -> new LibraryHintQuery()).begin(term);
        }
    }

    public static void responsePublished(Object model, Object nativeResponse, Object appResponse) {
        if (nativeResponse == null || appResponse == null) return;
        try {
            Object session = SearchEditorOwner.call(nativeResponse, "getSearchSessionType");
            if (!isLibrary(session)) return;
            String term = (String) SearchEditorOwner.call(nativeResponse, "getSearchTerm");
            if (term == null || !term.equals(SearchEditorOwner.call(model, "getLastSearchedTerm"))) return;
            Object section = SearchEditorOwner.call(appResponse, "getTop");
            synchronized (QUERIES) {
                LibraryHintQuery query = QUERIES.get(model);
                if (query != null) query.publish(term, section);
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // Unproven original responses keep the original input path.
        }
    }

    public static void attach(Object fragment, View recycler, Object controller) {
        if (fragment == null || controller == null || !LIBRARY_FRAGMENT.equals(fragment.getClass().getName())
                || !CONTROLLER.equals(controller.getClass().getName())) return;
        try {
            SearchSuggestionOwner.attachLibrary(fragment, recycler, controller,
                    new SearchLibraryHintOwner(fragment, controller));
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detach(fragment);
        }
    }

    public static void detach(Object fragment) { SearchSuggestionOwner.detachLibrary(fragment); }

    private static boolean isLibrary(Object value) {
        return value instanceof Enum<?> && LIBRARY_SCOPE.equals(((Enum<?>) value).name());
    }

    private SearchLibraryHintOwner(Object fragment, Object controller) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.controller = controller;
        viewModel = fragment.getClass().getMethod("J1");
        section = controller.getClass().getDeclaredField("libraryTopHintsResponseApp");
        section.setAccessible(true);
        getData = section.getType().getMethod("getData");
    }

    Object provenSection(String term) {
        try {
            Object model = viewModel.invoke(fragment);
            Object actual = section.get(controller);
            synchronized (QUERIES) {
                LibraryHintQuery query = QUERIES.get(model);
                return query != null && query.matches(term, actual) ? actual : null;
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    Set<Object> entityInstances(Object raw) throws ReflectiveOperationException {
        List<?> list = (List<?>) getData.invoke(raw);
        Set<Object> instances = Collections.newSetFromMap(new IdentityHashMap<>());
        if (list != null) instances.addAll(list);
        return instances;
    }
}
