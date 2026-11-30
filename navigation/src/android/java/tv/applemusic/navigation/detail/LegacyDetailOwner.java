package tv.applemusic.navigation.detail;

import android.util.Log;
import android.view.View;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections;
import tv.applemusic.navigation.content.PinnedEpoxyPage;
import tv.applemusic.navigation.visual.FocusStyle;

/** Original 1614 legacy album/single and playlist models, holders and actions. */
public final class LegacyDetailOwner {
    private static final String TAG = "TVLegacyDetail";
    private static final String BASE = "com.apple.android.music.";
    private static final String FRAGMENTS = BASE + "collection.mediaapi.fragment.";
    private static final String CONTROLLERS = BASE + "collection.mediaapi.controller.";
    private static final String NORMAL_HEADER = BASE + "K";
    private static final String UBER_HEADER = BASE + "L";
    private static final String RELATED_HEADER = BASE + "F0";
    private static final String RELATED_CAROUSEL = "c8.a";
    private static final String ALBUM_TRACK = "q7.c";
    private static final String PLAYLIST_TRACK = "q7.e";
    private static final int ARTIST = 0x7f0a0275;
    private static final int DESCRIPTION = 0x7f0a0277;
    private static final int HEADER_BUTTON = 0x7f0a017d;
    private static final int ACTION_PLAY = 0x7f0a01a8;
    private static final int ACTION_SHUFFLE = 0x7f0a01ad;
    private static final int HEADER_ACTION = 0x7f0a019b;
    private static final int SHUFFLE_BUTTON = 0x7f0a019d;
    private static final int TWO_BUTTON_GROUP = 0x7f0a0981;
    private static final int NORMAL_ACTION_GROUP = 0x7f0a08b8;
    private static final int UBER_ACTION_GROUP = 0x7f0a08b9;
    private static final int MENU = 0x7f0a076c;
    private static final int COMPLETE_ALBUM_TITLE = 0x7f0a070a;
    private static final int SHELF_TITLE = 0x7f0a0651;
    private static final int CATALOG_CARD = 0x7f0a0a83;
    private static final int PROFILE_CARD = 0x7f0a0a88;
    private static final int RELATED_GAP = 0x7f070130;
    private static final int TRACK_GAP = 0x7f07012d;
    private static final Map<Object, PinnedEpoxyPage> OWNERS = new IdentityHashMap<>();

    private LegacyDetailOwner() {}

    public static void adapterAssigned(Object fragment, View recycler, Object nativeAdapter) {
        detach(fragment);
        if (fragment == null || recycler == null || nativeAdapter == null) return;
        String type = fragment.getClass().getName();
        boolean album = (FRAGMENTS + "AlbumFragment").equals(type);
        if (!album && !(FRAGMENTS + "PlaylistFragment").equals(type)) return;
        try {
            if (Boolean.TRUE.equals(fragment.getClass().getMethod("isAddMusicMode").invoke(fragment))) return;
            Object controller = fragment.getClass().getField(album ? "h" : "g").get(fragment);
            if (controller == null || !(CONTROLLERS + (album ? "AlbumPageController" : "PlaylistPageController"))
                    .equals(controller.getClass().getName())) return;
            PinnedEpoxyPage page = PinnedEpoxyPage.attach(fragment, recycler, controller, nativeAdapter,
                    album ? "legacy-album" : "legacy-playlist", true, TRACK_GAP,
                    (model, graph) -> build(model, graph, album));
            if (page != null) OWNERS.put(fragment, page);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Pinned legacy detail controller unavailable", failure);
        }
    }

    public static void detach(Object fragment) {
        PinnedEpoxyPage previous = OWNERS.remove(fragment);
        if (previous != null) {
            try { previous.close(); }
            catch (RuntimeException failure) { Log.w(TAG, "Could not release legacy detail controller", failure); }
        }
    }

    private static Map<Key, ContentSections.Positioning> build(PinnedEpoxyPage.Model model,
            NavigationGraph.Builder graph, boolean album) throws ReflectiveOperationException {
        List<DetailNavigation.Track> tracks = new ArrayList<>();
        List<ContentSections.Block> extras = new ArrayList<>();
        DetailNavigation.Header header = new DetailNavigation.Header(null, null, new ArrayList<>(), null);
        Node fullAlbum = null;
        int lastTrack = -1, lastPlaceholder = -1, fullAlbumRow = -1, followingShelf = -1;
        for (int index = 0; index < model.rows.size(); index++) {
            Object row = model.rows.get(index);
            String type = row.getClass().getName();
            if (NORMAL_HEADER.equals(type) || UBER_HEADER.equals(type)) {
                model.waitForHeader(index);
                header = header(model, index, UBER_HEADER.equals(type));
            } else if ((album ? ALBUM_TRACK : PLAYLIST_TRACK).equals(type)) {
                lastTrack = index;
                Object click = model.property(row, album ? "g0" : "h0");
                if (click == null) continue;
                String id = Long.toString(model.id(row));
                Node track = model.row("tracks", id, index, 0, FocusStyle.Role.MEDIA);
                boolean hasMenu = !Boolean.TRUE.equals(model.property(row, "U"));
                if (!album) hasMenu = !Boolean.TRUE.equals(model.property(row, "W"))
                        && model.property(row, "j0") != null;
                Node options = hasMenu ? model.row("track-options", id, index, MENU, FocusStyle.Role.OPTION) : null;
                tracks.add(new DetailNavigation.Track(track, options));
            } else if ("q7.i".equals(type)) {
                lastPlaceholder = index;
            } else if (album && (BASE + "i1").equals(type) && model.id(row) == model.hash("showCompleteAlbum")) {
                fullAlbumRow = index;
                fullAlbum = model.row("complete-album", "open", index, COMPLETE_ALBUM_TITLE, FocusStyle.Role.LINK);
            } else if (RELATED_CAROUSEL.equals(type)) {
                ContentSections.Block shelf = relatedShelf(model, index);
                if (shelf != null) {
                    if (followingShelf < 0) followingShelf = index - 1;
                    extras.add(shelf);
                }
            }
        }
        int end = DetailNavigation.committedTrackEnd(album, lastTrack, lastPlaceholder, fullAlbumRow, followingShelf);
        model.trackSection(tracks.isEmpty() ? null : tracks.get(tracks.size() - 1).row.key,
                fullAlbum == null ? null : fullAlbum.key, end);
        return DetailNavigation.register(graph, header, tracks, fullAlbum, extras, null, null, null);
    }

    private static DetailNavigation.Header header(PinnedEpoxyPage.Model model, int row, boolean uber)
            throws ReflectiveOperationException {
        Node artist = action(model, row, "artist", "open", FocusStyle.Role.LINK, new int[]{ARTIST});
        Node description = action(model, row, "description", "open", FocusStyle.Role.LINK,
                new int[]{DESCRIPTION});
        int group = uber ? UBER_ACTION_GROUP : NORMAL_ACTION_GROUP;
        Node shuffle = action(model, row, "playback", "shuffle", FocusStyle.Role.ACTION,
                new int[]{group, ACTION_SHUFFLE}, new int[]{group, ACTION_SHUFFLE, SHUFFLE_BUTTON},
                new int[]{TWO_BUTTON_GROUP, 0x7f0a01ae, HEADER_BUTTON},
                new int[]{TWO_BUTTON_GROUP, ACTION_SHUFFLE, HEADER_BUTTON});
        Node play = action(model, row, "playback", "play", FocusStyle.Role.PRIMARY_FILLED,
                new int[]{group, ACTION_PLAY, HEADER_BUTTON}, new int[]{group, ACTION_PLAY},
                new int[]{TWO_BUTTON_GROUP, 0x7f0a01a9, HEADER_BUTTON},
                new int[]{TWO_BUTTON_GROUP, ACTION_PLAY, HEADER_BUTTON});
        Node add = action(model, row, "playback", "add-download", FocusStyle.Role.ACTION,
                new int[]{group, HEADER_ACTION});
        List<Node> actions = new ArrayList<>();
        if (shuffle != null) actions.add(shuffle);
        if (play != null) actions.add(play);
        if (add != null) actions.add(add);
        return new DetailNavigation.Header(artist, description, actions, play == null ? null : play.key);
    }

    private static Node action(PinnedEpoxyPage.Model model, int row, String group, String id,
            FocusStyle.Role role, int[]... nativeVariants) throws ReflectiveOperationException {
        for (int[] variant : nativeVariants) {
            if (model.hasNativeAction(row, variant)) return model.row(group, id, row, role, variant);
        }
        return null;
    }

    private static ContentSections.Block relatedShelf(PinnedEpoxyPage.Model model, int list)
            throws ReflectiveOperationException {
        if (list == 0 || !RELATED_HEADER.equals(model.rows.get(list - 1).getClass().getName())) return null;
        Object carousel = model.rows.get(list);
        List<?> cards = (List<?>) model.property(carousel, "W");
        if (cards == null || cards.isEmpty()) return null;
        String shelf = "related/" + model.id(carousel);
        List<Node> items = new ArrayList<>();
        for (int child = 0; child < cards.size(); child++) {
            Object item = cards.get(child);
            String type = item.getClass().getName();
            int action;
            if ((BASE + "v1").equals(type)) action = CATALOG_CARD;
            else if ((BASE + "C1").equals(type)) action = PROFILE_CARD;
            else continue;
            if (model.property(item, "k") != null) {
                items.add(model.card(shelf + "/cards", Long.toString(model.id(item)), list, child, item, action));
            }
        }
        Node title = model.property(model.rows.get(list - 1), "W") == null ? null
                : model.row(shelf + "/title", "open", list - 1, SHELF_TITLE, FocusStyle.Role.LINK);
        if (items.isEmpty() && title == null) return null;
        model.visualUnit(shelf, list, RELATED_GAP);
        return ContentSections.Block.shelf(shelf, title, NavigationGraph.Layout.HORIZONTAL, items);
    }
}
