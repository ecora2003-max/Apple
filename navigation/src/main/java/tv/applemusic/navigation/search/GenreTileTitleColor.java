package tv.applemusic.navigation.search;

/** RGB brightness for a non-stateful native genre title, preserving its alpha channel. */
final class GenreTileTitleColor {
    private GenreTileTitleColor() {}

    static int dim(int argb, double brightness) {
        int red = scaleChannel(argb >>> 16, brightness);
        int green = scaleChannel(argb >>> 8, brightness);
        int blue = scaleChannel(argb, brightness);
        return (argb & 0xff000000) | (red << 16) | (green << 8) | blue;
    }

    private static int scaleChannel(int channel, double brightness) {
        return (int) Math.round((channel & 0xff) * brightness);
    }
}
