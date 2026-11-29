package tv.applemusic.checks.visual;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

public final class VisualFixture extends Activity {
    private FixtureView fixture;
    private TextView left;
    private TextView right;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
        FrameLayout layout = new FrameLayout(this);
        fixture = new FixtureView();
        layout.addView(fixture, new FrameLayout.LayoutParams(-1, -1));
        left = addControl(layout, "Left", Gravity.LEFT);
        right = addControl(layout, "Right", Gravity.RIGHT);
        setContentView(layout);
        left.requestFocus();
    }

    private TextView addControl(FrameLayout layout, String text, int gravity) {
        TextView control = new TextView(this);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(screenWidth / 5, screenHeight / 9,
                gravity | Gravity.BOTTOM);
        params.setMargins(screenWidth / 10, 0, screenWidth / 10, screenHeight / 10);
        control.setText(text);
        control.setContentDescription(text);
        control.setGravity(Gravity.CENTER);
        control.setTextSize(24);
        control.setFocusable(true);
        control.setFocusableInTouchMode(true);
        control.setBackgroundColor(0xff303c54);
        control.setOnFocusChangeListener((view, focused) ->
                view.setBackgroundColor(focused ? 0xffe6c040 : 0xff303c54));
        layout.addView(control, params);
        return control;
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_LEFT
                || key == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (event.getRepeatCount() == 0) {
                boolean moveRight = key == KeyEvent.KEYCODE_DPAD_RIGHT;
                (moveRight ? right : left).requestFocus();
                fixture.moveTo(moveRight ? 0.75f : 0.25f, key == KeyEvent.KEYCODE_DPAD_DOWN);
            }
            return true;
        }
        return super.onKeyDown(key, event);
    }

    private final class FixtureView extends View {
        private final Paint paint = new Paint();
        private final Choreographer.FrameCallback heartbeat = this::pulse;
        private long lastPulse;
        private int pulseColor;
        private boolean overlap;
        private float position = 0.25f;
        private ValueAnimator motion;

        FixtureView() {
            super(VisualFixture.this);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            Choreographer.getInstance().postFrameCallback(heartbeat);
        }

        @Override protected void onDetachedFromWindow() {
            Choreographer.getInstance().removeFrameCallback(heartbeat);
            super.onDetachedFromWindow();
        }

        private void pulse(long timeNs) {
            long nextPulse = timeNs / 33_333_333L;
            if (nextPulse != lastPulse) {
                lastPulse = nextPulse;
                pulseColor = (pulseColor + 1) % 3;
                invalidate();
            }
            Choreographer.getInstance().postFrameCallback(heartbeat);
        }

        void moveTo(float target, boolean intentionalOverlap) {
            if (motion != null) {
                motion.cancel();
            }
            overlap = intentionalOverlap;
            motion = ValueAnimator.ofFloat(position, target);
            motion.setDuration(420);
            motion.setInterpolator(new LinearInterpolator());
            motion.addUpdateListener(animator -> {
                position = (float) animator.getAnimatedValue();
                overlap = intentionalOverlap && animator.getAnimatedFraction() < 0.70f;
                invalidate();
            });
            motion.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xff101827);
            paint.setColor(0xff9860b8);
            canvas.drawRect(0, 0, getWidth(), getHeight() * 0.18f, paint);
            paint.setColor(0xff40e0a0);
            float y = overlap ? 0.12f : 0.45f;
            canvas.drawRect(getWidth() * (position - 0.04f), getHeight() * (y - 0.04f),
                    getWidth() * (position + 0.04f), getHeight() * (y + 0.04f), paint);
            // An isolated pulse keeps the capture surface changing outside all measurement regions.
            int gray = pulseColor * 110;
            paint.setColor(Color.rgb(gray, gray, gray));
            canvas.drawRect(0, getHeight() * 0.94f, getWidth() * 0.035f, getHeight(), paint);
        }
    }
}
