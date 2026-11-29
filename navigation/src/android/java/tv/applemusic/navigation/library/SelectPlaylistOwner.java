package tv.applemusic.navigation.library;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections;
import tv.applemusic.navigation.content.PinnedEpoxyPage;
import tv.applemusic.navigation.visual.FocusStyle;

/** The stock playlist picker in the MainActivity navigation graph. */
public final class SelectPlaylistOwner {
    private static final String MUSIC = "com.apple.android.music.";
    private static final String FRAGMENT = MUSIC + "collection.mediaapi.fragment.SelectPlaylistFragment";
    private static final String CONTROLLER = MUSIC + "collection.mediaapi.controller.SelectPlaylistPageController";
    private static final String DIALOG = MUSIC + "collection.fragment.DialogHostFragment";
    private static final String SEARCH = MUSIC + "common.views.CustomSearchView";
    private static final String TAG = "TVSelectPlaylist";
    private static final int ROOT = 0x7f0a09aa;
    private static final int RECYCLER = 0x7f0a0617;
    private static final int SEARCH_EDITOR = 0x7f0a098a;
    private static final int SEARCH_DRAWING = 0x7f0a0995;
    private static final int NEW_PLAYLIST_LAYOUT = 0x7f0d03eb;
    private static final int NEW_PLAYLIST_ACTION = 0x7f0a02a9;
    private static final int PLAYLIST_LAYOUT = 0x7f0d071f;
    private static final int PLAYLIST_ACTION = 0x7f0a09ab;
    private static final long IME_START_TIMEOUT_MS = 800L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, Owner> OWNERS = new IdentityHashMap<>();

    private SelectPlaylistOwner() {}

    /** Posted from onViewCreated so the original controller and search listeners attach first. */
    public static void created(Object fragment, View root) {
        if (Looper.myLooper() != Looper.getMainLooper() || !named(fragment, FRAGMENT)
                || root == null || root.getId() != ROOT) return;
        detach(fragment);
        Owner owner = new Owner(fragment, root);
        OWNERS.put(fragment, owner);
        MAIN.post(owner.attach);
    }

    public static void detach(Object fragment) {
        Owner owner = OWNERS.remove(fragment);
        if (owner == null) return;
        try { owner.close(); }
        catch (RuntimeException unavailable) { Log.w(TAG, "Could not release native playlist picker", unavailable); }
    }

    private static final class Owner {
        final Object fragment;
        final View root;
        final Runnable attach = this::attach;
        final Runnable imeDeadline = this::finishImeAwait;
        PinnedEpoxyPage page;
        View nativeSearch, drawing;
        EditText editor;
        Method iconify;
        boolean awaitingIme;

        Owner(Object fragment, View root) {
            this.fragment = fragment;
            this.root = root;
        }

        void attach() {
            if (OWNERS.get(fragment) != this) return;
            try {
                if (call(fragment, "getView") != root || named(call(fragment, "getParentFragment"), DIALOG)) {
                    detach(fragment);
                    return;
                }
                Object controller = fragment.getClass().getField("b").get(fragment);
                Object search = fragment.getClass().getField("d").get(fragment);
                View recycler = root.findViewById(RECYCLER);
                if (recycler == null || !named(controller, CONTROLLER)) {
                    detach(fragment);
                    return;
                }
                if (named(search, SEARCH)) {
                    nativeSearch = (View) search;
                    View editorView = nativeSearch.findViewById(SEARCH_EDITOR);
                    if (editorView instanceof EditText) {
                        editor = (EditText) editorView;
                        View searchDrawing = root.findViewById(SEARCH_DRAWING);
                        drawing = searchDrawing == null ? nativeSearch : searchDrawing;
                        iconify = nativeSearch.getClass().getMethod("setIconified", boolean.class);
                    }
                }
                page = PinnedEpoxyPage.attach(fragment, recycler, controller, call(controller, "getAdapter"),
                        "select-playlist", true, 0, this::build);
                if (page == null) detach(fragment);
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                detach(fragment);
                Log.w(TAG, "Native playlist picker unavailable", unavailable);
            }
        }

        Map<NavigationGraph.Key, ContentSections.Positioning> build(
                PinnedEpoxyPage.Model model, NavigationGraph.Builder graph) throws ReflectiveOperationException {
            List<Node> choices = new ArrayList<>();
            for (int index = 0; index < model.rows.size(); index++) {
                Object row = model.rows.get(index);
                if (named(row, MUSIC + "o0") && model.layout(row) == NEW_PLAYLIST_LAYOUT
                        && model.id(row) == model.hash("new playlist") && model.property(row, "k") != null) {
                    choices.add(model.row("choices", Long.toString(model.id(row)), index,
                            NEW_PLAYLIST_ACTION, FocusStyle.Role.ACTION));
                } else if (named(row, MUSIC + "Z0") && model.layout(row) == PLAYLIST_LAYOUT
                        && model.property(row, "k") != null) {
                    choices.add(model.row("choices", Long.toString(model.id(row)), index,
                            PLAYLIST_ACTION, FocusStyle.Role.ACTION));
                }
            }
            Node search = editor == null ? null : model.fixed("search", "field", editor, drawing,
                    FocusStyle.Role.TEXT_FIELD, this::openSearch, this::nativeInput);
            PlaylistChoiceLayout.register(graph, search, choices);
            Map<NavigationGraph.Key, ContentSections.Positioning> positions = new LinkedHashMap<>();
            for (Node choice : choices) {
                positions.put(choice.key, new ContentSections.Positioning(ContentSections.Anchor.ENSURE_VISIBLE, null, false));
            }
            return positions;
        }

        boolean openSearch() {
            if (iconify == null || !editor.isFocused() || !root.hasWindowFocus()) return false;
            if (nativeInput()) return true;
            try {
                awaitingIme = true;
                iconify.invoke(nativeSearch, false);
                MAIN.postDelayed(imeDeadline, IME_START_TIMEOUT_MS);
                return true;
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                awaitingIme = false;
                Log.w(TAG, "Native playlist search unavailable", unavailable);
                return false;
            }
        }

        boolean nativeInput() {
            WindowInsets insets = editor.getRootWindowInsets();
            if (insets != null && insets.isVisible(WindowInsets.Type.ime())) {
                awaitingIme = false;
                MAIN.removeCallbacks(imeDeadline);
                return true;
            }
            return awaitingIme;
        }

        void finishImeAwait() {
            awaitingIme = false;
            if (page != null) page.fixedInputChanged();
        }

        void close() {
            MAIN.removeCallbacks(attach);
            MAIN.removeCallbacks(imeDeadline);
            if (page != null) page.close();
        }
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static boolean named(Object value, String type) {
        return value != null && type.equals(value.getClass().getName());
    }
}
