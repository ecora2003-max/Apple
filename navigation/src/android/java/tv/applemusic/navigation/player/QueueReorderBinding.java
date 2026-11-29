package tv.applemusic.navigation.player;

import android.content.res.ColorStateList;
import android.widget.ImageView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.mode.NativeEditMode;

/** Runs the original adapter's local preview, rollback and playback-queue commit on the UI thread. */
final class QueueReorderBinding implements NativeEditMode.Binding {
    private static final ColorStateList EDIT_TINT = ColorStateList.valueOf(0xff9fc8ff);

    private final QueueNativeBindings model;
    private final Object fragment;
    private final Field touchHelper, dragCallback, nativeDragging, nativeUpdate;
    private final Field adapterPlayer, playerHelper, timelineWindowItem;
    private final Method getBrowser, getTimeline, getWindowCount, getPlayingIndex, getWindow;
    private final Class<?> windowClass;
    private final Runnable previewChanged;

    private ImageView handle;
    private Key track;
    private BooleanSupplier focused;
    private List<?> previewList;
    private Object browser, timeline;
    private Object drag;
    private long revision;
    private int origin, index, minimum, maximum, playingIndex;
    private ColorStateList initialTint;

    QueueReorderBinding(QueueNativeBindings model, Object fragment, Runnable previewChanged)
            throws ReflectiveOperationException {
        this.model = model;
        this.fragment = fragment;
        this.previewChanged = previewChanged;
        touchHelper = fragment.getClass().getField("u0");
        dragCallback = touchHelper.getType().getField("C");
        nativeDragging = dragCallback.getType().getField("l");
        nativeUpdate = dragCallback.getType().getField("H");
        adapterPlayer = model.adapter.getClass().getField("g");
        playerHelper = adapterPlayer.getType().getField("W");
        getBrowser = adapterPlayer.getType().getMethod("getMediaBrowser");
        getTimeline = getBrowser.getReturnType().getMethod("getCurrentTimeline");
        getPlayingIndex = getBrowser.getReturnType().getMethod("Z");
        getWindowCount = getTimeline.getReturnType().getMethod("o");
        windowClass = Class.forName("z3.M$d", false, fragment.getClass().getClassLoader());
        getWindow = getTimeline.getReturnType().getMethod("m", int.class, windowClass, long.class);
        timelineWindowItem = windowClass.getField("c");
    }

    boolean target(Key key, ImageView view, BooleanSupplier hasFocus) {
        if (previewList != null) return false;
        track = key;
        handle = view;
        focused = hasFocus;
        return true;
    }

    boolean ownsDragCallback(Object candidate) { return drag == candidate && previewList != null; }

    @Override public NativeEditMode.Semantics semantics() {
        return NativeEditMode.Semantics.NATIVE_PREVIEW;
    }

    @Override public NativeEditMode.Snapshot snapshot() {
        if (handle == null || !focused.getAsBoolean()) return null;
        try {
            List<?> list = model.editableList();
            Object helper = touchHelper.get(fragment);
            Object player = adapterPlayer.get(model.adapter);
            if (list == null || helper == null || helper != playerHelper.get(player)) return null;
            Object callback = dragCallback.get(helper);
            if (callback == null || nativeDragging.getBoolean(callback) || nativeUpdate.getBoolean(callback)) return null;
            Object currentBrowser = getBrowser.invoke(player);
            Object currentTimeline = currentBrowser == null ? null : getTimeline.invoke(currentBrowser);
            if (currentTimeline == null) return null;
            int currentPlaying = (int) getPlayingIndex.invoke(currentBrowser);
            if (currentPlaying < 0) return null;
            if (previewList != null) {
                if (list != previewList || browser != currentBrowser || timeline != currentTimeline
                        || callback != drag || currentPlaying != playingIndex
                        || !track.equals(model.keyAt(list, index))) return null;
                return position();
            }
            Map<Integer, Integer> types = new HashMap<>();
            Map<Key, Integer> positions = new HashMap<>();
            int found = -1;
            for (int i = 0; i < list.size(); i++) {
                QueueNativeBindings.Row row = model.row(list.get(i));
                if (row == null) continue;
                Integer duplicate = positions.putIfAbsent(row.key, i);
                if (duplicate != null) types.remove(duplicate);
                else types.put(i, row.type);
                if (track.equals(row.key)) {
                    if (found >= 0) return null;
                    found = i;
                }
            }
            if (found < 0) return null;
            minimum = QueuePanelNavigation.adjacentLimit(found, -1, types);
            maximum = QueuePanelNavigation.adjacentLimit(found, 1, types);
            if (minimum == maximum) return null;
            index = found;
            return new NativeEditMode.Snapshot(QueuePanelNavigation.SCOPE, track.item, revision,
                    found, minimum, maximum);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) {
        try {
            List<?> list = model.editableList();
            if (list == null || !track.equals(model.keyAt(list, index))) return null;
            Object player = adapterPlayer.get(model.adapter);
            Object helper = touchHelper.get(fragment);
            drag = dragCallback.get(helper);
            browser = getBrowser.invoke(player);
            timeline = getTimeline.invoke(browser);
            playingIndex = (int) getPlayingIndex.invoke(browser);
            if (playingIndex < 0 || timeline == null) return null;
            origin = index;
            initialTint = handle.getImageTintList();
            handle.setImageTintList(EDIT_TINT);
            previewList = list;
            return position();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long destination) {
        try {
            int target = (int) destination;
            if (snapshot() == null || target < minimum || target > maximum) return null;
            model.move(index, target, false);
            index = target;
            revision++;
            previewChanged.run();
            return position();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    @Override public boolean confirmPreview(NativeEditMode.Snapshot expected) {
        try {
            if (snapshot() == null) return false;
            if (origin == index) return true;
            // The original command indexes the current media timeline from the playing slot.
            // Check both queue IDs before allowing the native handler to send the command.
            int count = (int) getWindowCount.invoke(timeline);
            int from = playingIndex + 1 + model.queueOffset(origin);
            int to = playingIndex + 1 + model.queueOffset(index);
            if (from <= playingIndex || to <= playingIndex || from >= count || to >= count) return false;
            Object window = windowClass.getConstructor().newInstance();
            if (!track.item.equals(timelineItemId(from, window))
                    || !model.keyAt(previewList, index > origin ? index - 1 : index + 1).item
                            .equals(timelineItemId(to, window))) return false;
            model.move(origin, index, true);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private String timelineItemId(int position, Object window) throws ReflectiveOperationException {
        getWindow.invoke(timeline, position, window, 0L);
        return model.queueInstance(timelineWindowItem.get(window));
    }

    @Override public boolean rollbackPreview(NativeEditMode.Snapshot expected) { return restoreOrder(); }

    @Override public void end(NativeEditMode.Exit reason) {
        if (reason == NativeEditMode.Exit.INVALIDATED) restoreOrder();
        if (handle != null && handle.getImageTintList() == EDIT_TINT) handle.setImageTintList(initialTint);
        previewList = null;
        browser = null;
        timeline = null;
        drag = null;
        track = null;
        handle = null;
        focused = null;
        previewChanged.run();
    }

    private boolean restoreOrder() {
        if (previewList == null) return false;
        if (origin == index) return true;
        try {
            if (previewList != model.appliedMutableList() || !track.equals(model.keyAt(previewList, index))) return false;
            model.move(index, origin, false);
            index = origin;
            previewChanged.run();
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private NativeEditMode.Snapshot position() {
        return new NativeEditMode.Snapshot(QueuePanelNavigation.SCOPE, track.item, revision,
                index, minimum, maximum);
    }
}
