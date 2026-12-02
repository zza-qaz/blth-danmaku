package com.blth.newdanmaku;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 背景浮动图：每张图各占一条横向"跑道"，只在自家跑道内左右飞、上下轻弹，
 * 所以永远不会互相叠在一起；跑得快、撞边即反弹。
 */
public class FloatingBg extends View {

    private static class Item {
        Bitmap bmp;
        float x, y;
        float vx;
        float laneTop, laneHeight;
        float size;
        float phase;
    }

    private final List<Item> items = new ArrayList<Item>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final RectF dst = new RectF();
    private boolean running = false;
    private long lastFrameNs = 0;
    private float t = 0f;

    public FloatingBg(Context c) {
        super(c);
        init(c);
    }

    public FloatingBg(Context c, AttributeSet a) {
        super(c, a);
        init(c);
    }

    private void init(Context c) {
        paint.setAlpha(62);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        int[] res = {R.drawable.bg1, R.drawable.bg2, R.drawable.bg3,
                R.drawable.bg4, R.drawable.bg5};
        float density = c.getResources().getDisplayMetrics().density;
        for (int id : res) {
            Bitmap bmp = BitmapFactory.decodeResource(c.getResources(), id);
            if (bmp == null) continue;
            Item it = new Item();
            it.bmp = bmp;
            it.size = 96 + random.nextInt(34);   // dp，稍小一点，留出跑道间距
            it.size *= density;
            it.vx = (68 + random.nextInt(52)) * density   // 68~120 dp/s，明显更快
                    * (random.nextBoolean() ? 1 : -1);
            it.x = random.nextFloat();
            it.phase = random.nextFloat() * 6.28f;
            items.add(it);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutLanes(w, h);
    }

    /** 均分竖直跑道，保证两两不重叠 */
    private void layoutLanes(int w, int h) {
        int n = items.size();
        if (n == 0 || h == 0) return;
        float laneH = h / (float) n;
        for (int i = 0; i < n; i++) {
            Item it = items.get(i);
            it.laneTop = i * laneH;
            it.laneHeight = laneH;
            float max = Math.min(laneH * 0.86f, it.size);
            it.size = max;
            it.y = it.laneTop + (laneH - max) * 0.5f;
            if (it.x < 1f) it.x = it.x * w;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = System.nanoTime();
        if (lastFrameNs == 0) lastFrameNs = now;
        float dt = Math.min(0.05f, (now - lastFrameNs) / 1e9f);
        lastFrameNs = now;
        t += dt;

        int w = getWidth();
        for (Item it : items) {
            float ratio = it.size / Math.max(it.bmp.getWidth(), it.bmp.getHeight());
            float iw = it.bmp.getWidth() * ratio;
            float ih = it.bmp.getHeight() * ratio;

            it.x += it.vx * dt;                     // x 用像素存
            if (it.x <= 0) {
                it.x = 0;
                it.vx = Math.abs(it.vx);
            } else if (it.x + iw >= w) {
                it.x = w - iw;
                it.vx = -Math.abs(it.vx);
            }

            float amp = Math.max(0f, (it.laneHeight - ih) * 0.5f);
            float laneCenterY = it.laneTop + (it.laneHeight - ih) * 0.5f;
            float y = laneCenterY + (float) Math.sin(t * 1.6f + it.phase) * amp;

            dst.set(it.x, y, it.x + iw, y + ih);
            canvas.drawBitmap(it.bmp, null, dst, paint);
        }
        if (running) postInvalidateOnAnimation();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    public void start() {
        if (running) return;
        running = true;
        lastFrameNs = 0;
        postInvalidateOnAnimation();
    }

    public void stop() {
        running = false;
    }
}
