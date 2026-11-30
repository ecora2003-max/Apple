package tv.applemusic.navigation.compose;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;
import android.view.View;

import tv.applemusic.navigation.visual.LinkedTextPill;

/** Draws on the registered compact text node of a real native action. */
public final class LinkedTextFocus {
    private static final String TAG = "TVLinkedTextFocus";
    private static PinnedTopDraw.Api nativeApi;

    private LinkedTextFocus() {}

    /** Used by the native New editorial title only while its observed focus state is active. */
    public static Object shelfModifier(Object modifier, View view, Object kotlinUnit) {
        try {
            if (nativeApi == null) nativeApi = new PinnedTopDraw.Api(modifier.getClass().getClassLoader(), kotlinUnit);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            float density = view.getResources().getDisplayMetrics().density;
            return nativeApi.drawBehind(modifier, nativeApi.callback(scope -> {
                try {
                    long size = nativeApi.size(scope);
                    draw(nativeApi.canvas(scope), paint, Float.intBitsToFloat((int) (size >>> 32)),
                            Float.intBitsToFloat((int) size), density, true, 1f);
                } catch (ReflectiveOperationException stale) {
                    Log.w(TAG, "Native editorial heading drawing unavailable", stale);
                }
            }));
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original native editorial heading preserved", stale);
            return modifier;
        }
    }

    static void draw(Canvas canvas, Paint paint, float width, float height, float density, boolean shelf, float fill) {
        LinkedTextPill.Bounds bounds = LinkedTextPill.measure(width, height, density, shelf);
        if (bounds == null) return;
        paint.setColor(0xffa7a7aa);
        paint.setAlpha(Math.round(173 * fill));
        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, bounds.radius, bounds.radius, paint);
    }
}
