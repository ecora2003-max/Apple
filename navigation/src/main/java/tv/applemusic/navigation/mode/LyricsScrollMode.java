package tv.applemusic.navigation.mode;

import java.util.Objects;

/** Owns a pause in native lyric autoscroll while a viewer navigates the lyrics manually. */
public final class LyricsScrollMode {
    public interface Binding {
        /**
         * Suspends automatic positioning only. The returned action releases this pause for the
         * owning lyric pane. Return null when the native pane cannot suspend automatic positioning.
         */
        Runnable pauseAutomaticPositioning();
    }

    private final Binding binding;
    private Runnable releasePause;

    public LyricsScrollMode(Binding binding) {
        this.binding = Objects.requireNonNull(binding, "binding");
    }

    /** Call before positioning the first item in a manual navigation sequence. */
    public boolean beginManualNavigation() {
        if (releasePause == null) {
            releasePause = binding.pauseAutomaticPositioning();
        }
        return releasePause != null;
    }

    /** Call on explicit return to playback following or when unbinding the native lyric pane. */
    public void resumeFollowing() {
        Runnable release = releasePause;
        releasePause = null;
        if (release != null) {
            release.run();
        }
    }
}
