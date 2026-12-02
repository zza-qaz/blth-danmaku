package com.blth.newdanmaku;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 背景浮动图：几张图在页面后面随机漂移，撞边反弹，半透明、点击穿透。
 */
public class FloatingBg extends View {

    private static class Item {
        Bitmap bmp;
        float x, y, vx, vy, size;
    }

    private final List<Item> items = new ArrayList<Item>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG
            | Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private boolean running = false;
    private long lastFrameNs = 0;

    public FloatingBg(Context c) {
        super(c);
        init(c);
    }

    public FloatingBg(Context c, AttributeSet a) {
        super(c, a);
        init(c);
    }

    private void init(Context c) {
        paint.setAlpha(58);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        int[] res = {R.drawable.bg1, R.drawable.bg2, R.drawable.bg3,
                R.drawable.bg4, R.drawable.bg5};
        float density = c.getResources().getDisplayMetrics().density;
        for (int id : res) {
            Bitmap bmp = BitmapFactory.decodeResource(c.getResources(), id);
            if (bmp == null) continue;
            Item it = new Item();
            it.bmp = bmp;
            it.size = (86 + random.nextInt(46)) * density;
            it.x = random.nextFloat() * 100f;
            it.y = random.nextFloat() * 300f * density;
            float speed = (16 + random.nextInt(16)) * density;
            it.vx = (random.nextBoolean() ? 1 : -1) * speed;
            it.vy = (random.nextBoolean() ? 1 : -1) * speed;
            items.add(it);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = System.nanoTime();
        if (lastFrameNs == 0) lastFrameNs = now;
        float dt = Math.min(0.05f, (now - lastFrameNs) / 1e9f);
        lastFrameNs = now;

        int w = getWidth();
        int h = getHeight();
        for (Item it : items) {
            float drawSize = it.size;
            float ratio = drawSize / Math.max(it.bmp.getWidth(), it.bmp.getHeight());
            float iw = it.bmp.getWidth() * ratio;
            float ih = it.bmp.getHeight() * ratio;

            it.x += it.vx * dt;
            it.y += it.vy * dt;

            if (it.x <= 0) {
                it.x = 0;
                it.vx = Math.abs(it.vx);
            } else if (it.x + iw >= w) {
                it.x = w - iw;
                it.vx = -Math.abs(it.vx);
            }
            if (it.y <= 0) {
                it.y = 0;
                it.vy = Math.abs(it.vy);
            } else if (it.y + ih >= h) {
                it.y = h - ih;
                it.vy = -Math.abs(it.vy);
            }
            canvas.drawBitmap(it.bmp, null,
                    new android.graphics.RectF(it.x, it.y, it.x + iw, it.y + ih), paint);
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
