package tv.applemusic.navigation.compose;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;

import java.lang.reflect.Method;

/** Draws the focus/edit outline behind the existing Material slider. */
final class VideoSeekDraw {
    private final Method drawBehind, getSize, context, canvas, androidCanvas, getState, setState;
    private final Object state, block;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mode;
    private boolean failed;

    VideoSeekDraw(ClassLoader loader, PinnedTopDraw.Api api) throws ReflectiveOperationException {
        Class<?> modifier = Class.forName("O0.i", false, loader);
        Class<?> callback = Class.forName("pi.l", false, loader);
        Class<?> drawScope = Class.forName("X0.e", false, loader);
        drawBehind = Class.forName("S0.l", false, loader).getMethod("a", modifier, callback);
        getSize = drawScope.getMethod("c");
        context = drawScope.getMethod("G1");
        canvas = Class.forName("X0.a$b", false, loader).getMethod("a");
        androidCanvas = Class.forName("V0.c", false, loader)
                .getMethod("b", Class.forName("V0.x", false, loader));
        getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
        setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
        state = Class.forName("Fi.N", false, loader).getMethod("n", Object.class).invoke(null, 0);
        block = api.callback(this::draw);
    }

    Object modifier(Object nativeModifier) throws ReflectiveOperationException {
        return drawBehind.invoke(null, nativeModifier, block);
    }

    void render(boolean focused, boolean edit) {
        int next = focused ? edit ? 2 : 1 : 0;
        if (failed || next == mode) return;
        try {
            setState.invoke(state, next);
            mode = next;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(failure);
        }
    }

    private void draw(Object scope) {
        if (failed) return;
        try {
            int current = (Integer) getState.invoke(state);
            if (current == 0) return;
            long size = (Long) getSize.invoke(scope);
            float width = Float.intBitsToFloat((int) (size >>> 32));
            float height = Float.intBitsToFloat((int) size);
            if (width < 8 || height < 8) return;
            Canvas target = (Canvas) androidCanvas.invoke(null, canvas.invoke(context.invoke(scope)));
            float inset = height * 0.08f;
            float radius = height * 0.36f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x88a7a7aa);
            target.drawRoundRect(inset, inset, width - inset, height - inset, radius, radius, paint);
            if (current == 2) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(height * 0.055f);
                paint.setColor(0xff9fc8ff);
                target.drawRoundRect(inset, inset, width - inset, height - inset, radius, radius, paint);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(failure);
        }
    }

    private void failed(Exception failure) {
        failed = true;
        Log.w("TVVideoSeekDraw", "Original slider focus drawing unavailable", failure);
    }
}
