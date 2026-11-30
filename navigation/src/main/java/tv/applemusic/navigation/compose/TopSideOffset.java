package tv.applemusic.navigation.compose;

/** Distinguishes an actual zero placement from an action whose native dock has not been measured. */
final class TopSideOffset {
    private Long target;
    private long applied;
    private boolean parked;
    private boolean nativeFallback;
    private boolean firstPlacementAcknowledged;

    long place(Long state, boolean sharedDock, int windowHeight, boolean drawable) {
        if (!sharedDock && drawable && target == null) useNative();
        parked = !nativeFallback && state == null && sharedDock;
        int outside = (int) Math.min(Integer.MAX_VALUE, 2L * Math.max(1, windowHeight) + 1);
        applied = parked ? pack(0, outside) : nativeFallback || !sharedDock || state == null ? 0L : state;
        if (state != null && target != null && state.equals(target)) firstPlacementAcknowledged = true;
        return applied;
    }

    boolean needs(long next) { return !nativeFallback && (target == null || target != next); }
    void requested(long next) { target = next; }
    boolean awaitingFirstPlacement() { return !nativeFallback && !firstPlacementAcknowledged; }
    boolean hasMeasuredTarget() { return target != null; }
    boolean ready(boolean sharedDock) { return !parked && (!sharedDock || target != null && target == applied); }
    long applied() { return applied; }

    void useNative() {
        if (awaitingFirstPlacement()) {
            target = 0L;
            nativeFallback = true;
        }
    }

    static long pack(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }
    static long relative(long physical, boolean leftToRight, int parentWidth) {
        return leftToRight || parentWidth == 0 ? physical : pack(-(int) (physical >> 32), (int) physical);
    }
}
