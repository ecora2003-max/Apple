package tv.applemusic.navigation.compose;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Block;

/** Model order and native pager of each original Album related-content item. */
final class AlbumRelatedShelves {
    private final String route;
    private Map<Object, Shelf> models = Collections.emptyMap();
    private Map<Key, Target> targets = Collections.emptyMap();
    private List<Block> blocks = Collections.emptyList();
    private int declaredEnd;

    AlbumRelatedShelves(String route) { this.route = route; }

    void declare(List<?> nativeModels, int start) throws ReflectiveOperationException {
        Map<Object, Shelf> nextModels = new IdentityHashMap<>();
        Map<Key, Target> nextTargets = new LinkedHashMap<>();
        List<Block> nextBlocks = new ArrayList<>();
        int index = start;
        boolean unsupported = false;
        for (Object model : nativeModels) {
            if (!type(model, "C7.a")) throw new IllegalArgumentException("Unexpected original related model");
            List<?> entities = (List<?>) field(model, "c");
            if (entities.isEmpty()) continue;
            if (unsupported) {
                index++;
                continue;
            }
            String id = (String) field(model, "a");
            if (id == null || id.isEmpty()) throw new IllegalArgumentException("Missing actual related ID");
            String title = (String) field(model, "b");
            boolean linked = title != null && !title.isEmpty() && (Boolean) field(model, "d");
            String group = route + "/related/" + id;
            Shelf previous = models.get(model);
            Shelf shelf = new Shelf(model, entities, group, "related:" + id, index++);
            if (previous != null && previous.entities == entities) shelf.pager = previous.pager;
            Key titleKey = new Key(group + "/heading", "open");
            List<Node> cards = new ArrayList<>();
            Map<Key, Target> sectionTargets = new LinkedHashMap<>();
            boolean safe = true;
            for (int offset = 0; offset < entities.size(); offset++) {
                Object entity = entities.get(offset);
                String key = (String) entity.getClass().getMethod("getId").invoke(entity);
                if (key == null || key.isEmpty()) {
                    safe = false;
                    break;
                }
                Key card = new Key(group + "/cards", key);
                if (sectionTargets.put(card, new Target(shelf, card, offset)) != null) {
                    safe = false;
                    break;
                }
                cards.add(new Node(card, "MEDIA", true));
            }
            if (!safe) {
                unsupported = true;
                continue;
            }
            if (linked) sectionTargets.put(titleKey, new Target(shelf, titleKey, -1));
            for (Key key : sectionTargets.keySet()) {
                if (nextTargets.containsKey(key)) throw new IllegalArgumentException("Repeated related shelf key");
            }
            nextTargets.putAll(sectionTargets);
            nextModels.put(model, shelf);
            nextBlocks.add(Block.shelf(group, linked ? new Node(titleKey, "LINK", true) : null,
                    Layout.HORIZONTAL, cards));
        }
        models = nextModels;
        targets = nextTargets;
        blocks = nextBlocks;
        declaredEnd = index;
    }

    void clear() {
        models = Collections.emptyMap();
        targets = Collections.emptyMap();
        blocks = Collections.emptyList();
        declaredEnd = 0;
    }

    void complete(int nativeCount) {
        if (nativeCount != declaredEnd) clear();
    }

    List<Block> blocks() { return blocks; }
    Map<Key, Target> targets() { return targets; }

    Target heading(Object model) {
        Shelf shelf = models.get(model);
        return shelf == null ? null : targets.get(new Key(shelf.group + "/heading", "open"));
    }

    private Shelf find(List<?> entities) {
        Shelf found = null;
        for (Shelf shelf : models.values()) {
            if (shelf.entities != entities) continue;
            if (found != null) return null;
            found = shelf;
        }
        return found;
    }

    Target card(List<?> entities, int index) throws ReflectiveOperationException {
        Shelf shelf = find(entities);
        if (shelf == null || index < 0 || index >= entities.size()) return null;
        Object entity = entities.get(index);
        String key = (String) entity.getClass().getMethod("getId").invoke(entity);
        if (key == null || key.isEmpty()) return null;
        Target target = targets.get(new Key(shelf.group + "/cards", key));
        return target != null && target.cardIndex == index ? target : null;
    }

    boolean bindPager(List<?> entities, Object pager, int cardsPerPage) throws ReflectiveOperationException {
        Shelf shelf = find(entities);
        if (shelf == null) return false;
        if (cardsPerPage != 1 || !type(pager, "X.c")) {
            // The Album call sets the original default to one card per page.
            clear();
            return true;
        }
        if (shelf.pager == null || shelf.pager.state != pager) shelf.pager = new Pager(pager);
        return true;
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getField(name).get(object);
    }

    private static boolean type(Object value, String name) {
        return value != null && name.equals(value.getClass().getName());
    }

    static final class Target {
        final Shelf shelf;
        final Key key;
        final int cardIndex;

        Target(Shelf shelf, Key key, int cardIndex) {
            this.shelf = shelf;
            this.key = key;
            this.cardIndex = cardIndex;
        }

        boolean card() { return cardIndex >= 0; }
    }

    static final class Shelf {
        final Object model;
        final List<?> entities;
        final String group, nativeKey;
        final int outerIndex;
        Pager pager;

        Shelf(Object model, List<?> entities, String group, String nativeKey, int outerIndex) {
            this.model = model;
            this.entities = entities;
            this.group = group;
            this.nativeKey = nativeKey;
            this.outerIndex = outerIndex;
        }
    }

    static final class Pager {
        final Object state;
        private final Method snap, current, fraction;

        Pager(Object state) throws ReflectiveOperationException {
            this.state = state;
            snap = state.getClass().getMethod("v", float.class, int.class, boolean.class);
            current = state.getClass().getMethod("l");
            fraction = state.getClass().getMethod("m");
        }

        void snap(int page) throws ReflectiveOperationException {
            if (page != (Integer) current.invoke(state) || (Float) fraction.invoke(state) != 0f) {
                snap.invoke(state, 0f, page, true);
            }
        }
    }
}
