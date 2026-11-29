package tv.applemusic.navigation.player;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;

import static tv.applemusic.navigation.player.QueuePanelNavigation.section;

/** Exact original queue ListAdapter, model metadata and realized RecyclerView holder contracts. */
final class QueueNativeBindings {
    private static final String QUEUE_INSTANCE = "com.apple.android.music.playback.metadata.ITEM_QUEUE_ID";
    private static final int CLEAR = 0x7f0a025f;
    private static final int ADD = 0x7f0a01a1;
    private static final int AUTOPLAY = 0x7f0a0130;

    static final class Row {
        final int type;
        final NavigationGraph.Key key;
        final boolean track;

        Row(int type, NavigationGraph.Key key, boolean track) {
            this.type = type;
            this.key = key;
            this.track = track;
        }
    }

    private final ViewGroup recycler;
    final Object adapter;
    private final Object differ;
    private final Field mutableList, appliedList, editable;
    private final Method move, queueIndexAdjustment;
    private final Field currentList, rowType, queuedObject, description, extras, historyObject, holderRoot;
    private final Method historyId, nativeHolder, holderIndex, scrollOffset, scrollExtent, scrollRange;

    QueueNativeBindings(ViewGroup recycler) throws ReflectiveOperationException {
        this.recycler = recycler;
        ClassLoader loader = recycler.getClass().getClassLoader();
        Class<?> nativeRecycler = type(loader, "androidx.recyclerview.widget.RecyclerView");
        Class<?> nativeAdapter = type(loader, "ea.a");
        Class<?> holder = type(loader, "androidx.recyclerview.widget.RecyclerView$D");
        if (!nativeRecycler.isInstance(recycler)) throw new IllegalArgumentException("Wrong native queue list");
        adapter = nativeRecycler.getMethod("getAdapter").invoke(recycler);
        if (!nativeAdapter.isInstance(adapter)) throw new IllegalArgumentException("Wrong native queue adapter");
        differ = type(loader, "androidx.recyclerview.widget.v").getField("d").get(adapter);
        Class<?> differType = type(loader, "androidx.recyclerview.widget.e");
        currentList = differType.getField("f");
        appliedList = differType.getField("e");
        mutableList = nativeAdapter.getField("l");
        editable = nativeAdapter.getField("k");
        move = nativeAdapter.getMethod("A", int.class, int.class, boolean.class);
        queueIndexAdjustment = nativeAdapter.getMethod("z", int.class);
        rowType = type(loader, "fa.a").getField("a");
        queuedObject = type(loader, "fa.e").getField("b");
        description = type(loader, "z3.w").getField("d");
        extras = type(loader, "z3.y").getField("J");
        historyObject = type(loader, "fa.d").getField("b");
        historyId = type(loader, "com.apple.android.music.model.CollectionItemView").getMethod("getId");
        holderRoot = holder.getField("a");
        holderIndex = holder.getMethod("b");
        nativeHolder = nativeRecycler.getMethod("N", View.class);
        scrollOffset = nativeRecycler.getMethod("computeVerticalScrollOffset");
        scrollExtent = nativeRecycler.getMethod("computeVerticalScrollExtent");
        scrollRange = nativeRecycler.getMethod("computeVerticalScrollRange");
    }

    private static Class<?> type(ClassLoader loader, String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    List<?> committed() throws IllegalAccessException {
        return (List<?>) currentList.get(differ);
    }

    Row row(Object item) throws ReflectiveOperationException {
        if (item == null) return null;
        int type = rowType.getInt(item);
        String group = section(type);
        if (group == null) return null;
        String id;
        boolean media = false;
        if (type == 1) {
            Object content = historyObject.get(item);
            id = content == null ? null : (String) historyId.invoke(content);
            if (id == null || id.isEmpty()) return null;
            id = "history:" + id;
            media = true;
        } else if (type == 4 || type == 7 || type == 9) {
            Object queued = queuedObject.get(item);
            id = queueInstance(queued);
            if (id == null) return null;
            media = true;
        } else if (type == 0 || type == 3) {
            id = "clear";
        } else if (type == 5) {
            id = "add";
        } else if (type == 8) {
            id = "toggle";
        } else {
            return null;
        }
        return new Row(type, new NavigationGraph.Key(group, id), media);
    }

    String queueInstance(Object queued) throws IllegalAccessException {
        Object metadata = queued == null ? null : description.get(queued);
        Bundle bundle = metadata == null ? null : (Bundle) extras.get(metadata);
        return bundle == null || !bundle.containsKey(QUEUE_INSTANCE)
                ? null : "instance:" + bundle.getLong(QUEUE_INSTANCE);
    }

    List<?> editableList() throws IllegalAccessException {
        return editable.getBoolean(adapter) ? appliedMutableList() : null;
    }

    List<?> appliedMutableList() throws IllegalAccessException {
        Object list = mutableList.get(adapter);
        return list == appliedList.get(differ) ? (List<?>) list : null;
    }

    NavigationGraph.Key keyAt(List<?> list, int index) throws ReflectiveOperationException {
        if (index < 0 || index >= list.size()) return null;
        Row row = row(list.get(index));
        return row == null ? null : row.key;
    }

    void move(int from, int to, boolean commit) throws ReflectiveOperationException {
        move.invoke(adapter, from, to, commit);
    }

    int queueOffset(int position) throws ReflectiveOperationException {
        return position - (int) queueIndexAdjustment.invoke(adapter, position);
    }

    View action(Row row, View itemView) {
        if (row.track) return itemView;
        if (row.type == 5) return itemView.findViewById(ADD);
        if (row.type == 8) return itemView.findViewById(AUTOPLAY);
        return itemView.findViewById(CLEAR);
    }

    Object holder(View itemView) throws ReflectiveOperationException {
        return nativeHolder.invoke(recycler, itemView);
    }

    int position(View itemView) throws ReflectiveOperationException {
        Object holder = holder(itemView);
        return holder == null ? -1 : (int) holderIndex.invoke(holder);
    }

    View root(Object holder) throws IllegalAccessException {
        return (View) holderRoot.get(holder);
    }

    int offset() { return metric(scrollOffset); }

    int range() { return Math.max(0, metric(scrollRange) - metric(scrollExtent)); }

    private int metric(Method method) {
        try {
            return (int) method.invoke(recycler);
        } catch (ReflectiveOperationException ignored) {
            return 0;
        }
    }
}
