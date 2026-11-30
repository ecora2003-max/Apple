package tv.applemusic.navigation.player;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Host-only contract. Each Receipt stands for one successful original listener installation. */
public final class LyricsSharePressContractTest {
    private static final int DPAD_CENTER = 23, ENTER = 66, NUMPAD_ENTER = 160;

    private static final class Source {
        final Object controller, model, line;
        final long songId;
        final int lineId;

        Source(Object controller, Object model, Object line, long songId, int lineId) {
            this.controller = controller;
            this.model = model;
            this.line = line;
            this.songId = songId;
            this.lineId = lineId;
        }
    }

    private static final class Receipt {
        final Object listenerController, listenerLine, listenerBinding, card;
        final Runnable originalClick;

        Receipt(Object controller, Object line, Object binding, Object card, Runnable originalClick) {
            this.listenerController = controller;
            this.listenerLine = line;
            this.listenerBinding = binding;
            this.card = card;
            this.originalClick = originalClick;
        }
    }

    private static final class Bound {
        final Source source;
        final Object holder;
        final Receipt installed;

        private Bound(Source source, Object holder, Receipt installed) {
            this.source = source;
            this.holder = holder;
            this.installed = installed;
        }

        static Bound afterControllerCallback(Source source, Object controller, Object callbackModel,
                Object holder, Object holderModel, Object holderBinding, Object bindingCard, Receipt receipt) {
            if (source == null || receipt == null || holder == null || holderBinding == null || bindingCard == null
                    || controller == null || callbackModel == null || source.line == null
                    || source.controller != controller || source.model != callbackModel || holderModel != callbackModel
                    || receipt.listenerController != controller || receipt.listenerLine != source.line
                    || receipt.listenerBinding != holderBinding || receipt.card != bindingCard) return null;
            return new Bound(source, holder, receipt);
        }
    }

    /** Test fixture for independent native reads, including the original binding's two different flags. */
    private static final class Picker {
        final Object window = new Object(), recycler = new Object(), adapter = new Object();
        final Object controller = new Object(), holder = new Object(), binding = new Object(), card = new Object();
        final Source source = new Source(controller, new String("epoxy"), new Object(), 81, 7);
        int clicks;
        Receipt installed = install();
        Bound bound = publish();
        List<Source> applied = Collections.singletonList(source);
        Object liveRecycler = recycler, liveAdapter = adapter, liveControllerAdapter = adapter;
        Object holderAtIndex = holder, holderModel = source.model, focused = card;
        int index, liveLineId = source.lineId;
        long liveSongId = source.songId;
        boolean windowReady = true, modelLengthAllowed, bindingLengthAllowed, modelSelected, bindingSelected;
        Runnable afterClick = () -> {};

        Receipt install() {
            return new Receipt(controller, source.line, binding, card, () -> { clicks++; afterClick.run(); });
        }

        Bound publish() {
            return Bound.afterControllerCallback(source, controller, source.model, holder, source.model, binding, card, installed);
        }

        boolean isCurrent() {
            if (bound == null || !windowReady || liveRecycler != recycler || liveAdapter != adapter
                    || liveControllerAdapter != adapter || holderAtIndex != bound.holder || holderModel != bound.source.model
                    || installed != bound.installed || focused != installed.card || applied == null || index < 0
                    || index >= applied.size() || applied.get(index) != bound.source || liveSongId != bound.source.songId
                    || liveLineId != bound.source.lineId || modelLengthAllowed != bindingLengthAllowed
                    || modelSelected != bindingSelected) return false;
            // Metadata is indexed by original object identity. Unproven duplicate raw IDs are ambiguous.
            int matches = 0;
            for (Source item : applied) {
                if (item != null && item.songId == liveSongId && item.lineId == liveLineId) matches++;
            }
            return matches == 1;
        }
    }

    /** One dialog window and one claimed physical OK sequence, scoped until its matching UP. */
    private static final class Press {
        final Picker picker;
        Bound bound;
        List<Source> generation;
        int device, source, code, index;
        long start;
        boolean claimed, lengthAllowed, selected;

        Press(Picker picker) { this.picker = picker; }

        boolean matches(int deviceId, int inputSource, int keyCode, long downTime) {
            return claimed && device == deviceId && source == inputSource && code == keyCode && start == downTime;
        }

        boolean current() {
            return bound != null && picker.bound == bound && picker.applied == generation
                    && picker.index == index && picker.modelLengthAllowed == lengthAllowed
                    && picker.modelSelected == selected && picker.isCurrent();
        }

        // Invoke on focus departure, rebind/unbind, generation, route or policy change, even if it reverses.
        void invalidate() { bound = null; }

        boolean key(Object dispatchWindow, boolean down, boolean repeat, boolean canceled,
                int deviceId, int inputSource, int keyCode, long downTime) {
            if (dispatchWindow != picker.window
                    || (keyCode != DPAD_CENTER && keyCode != ENTER && keyCode != NUMPAD_ENTER)) return false;
            if (matches(deviceId, inputSource, keyCode, downTime)) {
                boolean activate = !down && !canceled && current();
                Receipt receipt = activate ? bound.installed : null;
                if (!down) {
                    claimed = false;
                    invalidate();
                    generation = null;
                } else if (canceled || !current()) {
                    invalidate();
                }
                if (receipt != null) receipt.originalClick.run();
                return true;
            }
            if (claimed || !down || repeat || canceled || !picker.isCurrent()) return false;
            device = deviceId;
            source = inputSource;
            code = keyCode;
            start = downTime;
            bound = picker.bound;
            generation = picker.applied;
            index = picker.index;
            lengthAllowed = picker.modelLengthAllowed;
            selected = picker.modelSelected;
            claimed = true;
            return true;
        }
    }

    private static boolean key(Picker p, Press press, boolean down) {
        return press.key(p.window, down, false, false, 2, 513, 23, 100);
    }

    public static void main(String[] args) {
        Picker p = new Picker();
        assert p.bound != null;
        assert Bound.afterControllerCallback(p.source, p.controller, p.source.model, p.holder, new Object(),
                p.binding, p.card, p.installed) == null;
        assert Bound.afterControllerCallback(p.source, new Object(), p.source.model, p.holder, p.source.model,
                p.binding, p.card, p.installed) == null;
        assert Bound.afterControllerCallback(p.source, p.controller, p.source.model, p.holder, p.source.model,
                new Object(), p.card, p.installed) == null;
        Receipt wrongLine = new Receipt(p.controller, new Object(), p.binding, p.card, () -> {});
        assert Bound.afterControllerCallback(p.source, p.controller, p.source.model, p.holder, p.source.model,
                p.binding, p.card, wrongLine) == null;

        Press press = new Press(p);
        // The native listener may handle a selected row even if its independent length flag is false.
        p.modelSelected = p.bindingSelected = true;
        assert key(p, press, true) && p.clicks == 0;
        assert press.key(p.window, true, true, false, 2, 513, 23, 100) && p.clicks == 0;
        assert !press.key(p.window, false, false, false, 3, 513, 23, 100);
        assert !press.key(p.window, false, false, false, 2, 257, 23, 100);
        assert !press.key(p.window, false, false, false, 2, 513, 66, 100);
        assert !press.key(p.window, false, false, false, 2, 513, 23, 101);
        assert !press.key(new Object(), false, false, false, 2, 513, 23, 100);
        p.afterClick = () -> { assert !key(p, press, false); };
        assert key(p, press, false) && p.clicks == 1;
        assert !key(p, press, false);
        assert !press.key(p.window, true, true, false, 2, 513, 23, 100);
        assert !press.key(p.window, true, false, false, 2, 513, 4, 100);
        assert key(p, press, true);
        assert press.key(p.window, false, false, true, 2, 513, 23, 100) && p.clicks == 1;

        for (int androidKey : new int[]{ENTER, NUMPAD_ENTER}) {
            Picker other = new Picker();
            Press otherPress = new Press(other);
            assert otherPress.key(other.window, true, false, false, 3, 257, androidKey, 200);
            assert !otherPress.key(other.window, true, false, false, 4, 257, androidKey, 201);
            assert !otherPress.key(other.window, false, false, false, 4, 257, androidKey, 201);
            assert otherPress.key(other.window, false, false, false, 3, 257, androidKey, 200);
            assert other.clicks == 1;
        }

        rejects(q -> q.applied = Collections.singletonList(q.source)); // replaced generation, same model
        rejects(q -> q.bound = q.publish());                         // same holder, new controller callback
        rejects(q -> q.installed = q.install());                     // same card, new listener
        rejects(q -> q.bound = null);                                // unbind
        rejects(q -> q.focused = new Object());
        rejects(q -> q.windowReady = false);
        rejects(q -> q.liveRecycler = new Object());
        rejects(q -> q.liveAdapter = new Object());
        rejects(q -> q.liveControllerAdapter = new Object());
        rejects(q -> q.index = -1);
        rejects(q -> q.holderAtIndex = new Object());
        rejects(q -> q.holderModel = new String("epoxy"));           // equal, different original model
        rejects(q -> q.applied = Arrays.asList(q.source, new Source(q.controller, new Object(), new Object(), 81, 7)));
        rejects(q -> q.liveSongId++);
        rejects(q -> q.liveLineId++);
        rejects(q -> q.bindingSelected = true);
        rejects(q -> q.bindingLengthAllowed = true);
        rejects(q -> q.bindingLengthAllowed = q.modelLengthAllowed = true);
        rejects(q -> q.bindingSelected = q.modelSelected = true);

        Picker changed = new Picker();
        Press interrupted = new Press(changed);
        assert key(changed, interrupted, true);
        changed.focused = null;
        interrupted.invalidate();
        changed.focused = changed.card;
        assert key(changed, interrupted, false) && changed.clicks == 0;
        assert key(changed, interrupted, true) && key(changed, interrupted, false) && changed.clicks == 1;
        System.out.println("LyricsSharePressContractTest passed");
    }

    private interface Change { void apply(Picker picker); }

    private static void rejects(Change change) {
        Picker p = new Picker();
        Press press = new Press(p);
        assert key(p, press, true);
        change.apply(p);
        assert key(p, press, false) && p.clicks == 0;
        assert !key(p, press, false);
    }
}
