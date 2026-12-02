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
 * 背景浮动图（方案 A）：
 * 屏幕均分 3 条横向跑道，图放到很大（最长边约 1/3 屏高），每张漂 9 秒左右淡出、
 * 换成下一张再淡入；一条跑道同一时刻只有一张，所以永远不会重叠。
 */
public class FloatingBg extends View {

    private static final int LANES = 3;
    private static final long SHOW_MS = 9000L;
    private static final long FADE_MS = 800L;

    private static class Lane {
        Bitmap bmp;
        int imageIndex;
        float x;
        float vx;
        float scale;
        float phase;
        float alpha = 1f;
        long sinceSwitch = 0;
        boolean fadingOut = false;
        boolean inited = false;
    }

    private final List<Lane> lanes = new ArrayList<Lane>();
    private final Bitmap[] bitmaps = new Bitmap[5];
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final RectF dst = new RectF();
    private boolean running = false;
    private long lastNs = 0;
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
        int[] res = {R.drawable.bg1, R.drawable.bg2, R.drawable.bg3,
                R.drawable.bg4, R.drawable.bg5};
        for (int i = 0; i < res.length; i++) {
            bitmaps[i] = BitmapFactory.decodeResource(c.getResources(), res[i]);
        }
        float density = c.getResources().getDisplayMetrics().density;
        for (int i = 0; i < LANES; i++) {
            Lane l = new Lane();
            l.imageIndex = i % bitmaps.length;
            l.bmp = bitmaps[l.imageIndex];
            l.scale = 0.94f + random.nextFloat() * 0.06f;
            l.vx = (92 + random.nextInt(58)) * density * (random.nextBoolean() ? 1 : -1);
            l.x = random.nextFloat();
            l.phase = random.nextFloat() * 6.28f;
            l.sinceSwitch = (long) (random.nextFloat() * SHOW_MS * 0.6f);
            lanes.add(l);
        }
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    private float laneHeight() {
        return getHeight() / (float) LANES;
    }

    /** 按跑道高度把图放到最大，保持原比例 */
    private void sizeOf(Lane l, float[] out) {
        float lh = laneHeight();
        float max = lh * l.scale;
        float bw = l.bmp.getWidth();
        float bh = l.bmp.getHeight();
        float ratio = max / Math.max(bw, bh);
        out[0] = bw * ratio;
        out[1] = bh * ratio;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        if (w == 0 || getHeight() == 0) return;
        long now = System.nanoTime();
        if (lastNs == 0) lastNs = now;
        float dt = Math.min(0.05f, (now - lastNs) / 1e9f);
        lastNs = now;
        t += dt;
        float[] size = new float[2];
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < lanes.size(); i++) {
            Lane l = lanes.get(i);

            l.sinceSwitch += (long) (dt * 1000f);
            if (!l.fadingOut && l.sinceSwitch > SHOW_MS) l.fadingOut = true;
            if (l.fadingOut) {
                l.alpha -= dt * 1000f / FADE_MS;
                if (l.alpha <= 0f) {
                    l.alpha = 0f;
                    l.imageIndex = (l.imageIndex + 1) % bitmaps.length;
                    l.bmp = bitmaps[l.imageIndex];
                    l.x = (float) (Math.random() * Math.max(1, w - 120));
                    l.vx = (92 + random.nextInt(58)) * density
                            * (random.nextBoolean() ? 1 : -1);
                    l.sinceSwitch = 0;
                    l.fadingOut = false;
                }
            } else if (l.alpha < 1f) {
                l.alpha = Math.min(1f, l.alpha + dt * 1000f / FADE_MS);
            }

            sizeOf(l, size);
            float iw = size[0];
            float ih = size[1];

            if (!l.inited) {
                l.inited = true;
                l.x = (float) (Math.random() * Math.max(1, w - iw));
            }
            l.x += l.vx * dt;
            if (l.x < 0) {
                l.x = 0;
                l.vx = Math.abs(l.vx);
            } else if (l.x + iw > w) {
                l.x = Math.max(0, w - iw);
                l.vx = -Math.abs(l.vx);
            }

            float lh = laneHeight();
            float centerY = i * lh + (lh - ih) * 0.5f;
            float amp = Math.max(0f, (lh - ih) * 0.3f);
            float y = centerY + (float) Math.sin(t * 1.2f + l.phase) * amp;

            paint.setAlpha((int) (255 * 0.36f * l.alpha));
            dst.set(l.x, y, l.x + iw, y + ih);
            canvas.drawBitmap(l.bmp, null, dst, paint);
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
        lastNs = 0;
        postInvalidateOnAnimation();
    }

    public void stop() {
        running = false;
    }
}
