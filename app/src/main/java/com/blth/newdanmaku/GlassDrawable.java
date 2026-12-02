package com.blth.newdanmaku;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 手写的"液态玻璃"背景：上亮下暗的渐变 + 顶部高光描边 + 斜向流光，
 * 按下时流光从左上扫到右下，松开用弹性回弹。
 */
public class GlassDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float radius;
    private int tint;
    private float sheen = 0f;     // 0~1，按下时变大
    private boolean accentFill;

    public GlassDrawable(int tint, float radiusDp, float density, boolean accentFill) {
        this.tint = tint;
        this.radius = radiusDp * density;
        this.accentFill = accentFill;
    }

    public void setSheen(float v) {
        sheen = Math.max(0f, Math.min(1.4f, v));
        invalidateSelf();
    }

    public float getSheen() {
        return sheen;
    }

    @Override
    public void draw(Canvas canvas) {
        rect.set(getBounds());
        float r = Math.min(radius, Math.min(rect.width(), rect.height()) / 2f);

        // 底：上亮下暗的玻璃渐变
        int top = lighten(tint, accentFill ? 0.22f : 0.14f + 0.10f * sheen);
        int bottom = darken(tint, accentFill ? 0.10f : 0.06f);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{top, tint, bottom}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, r, r, paint);

        // 斜向流光（按下时更亮、位置随 sheen 移动）
        float s = Math.max(0f, Math.min(1.2f, sheen));
        float cx = rect.left - rect.width() * 0.2f + s * rect.width() * 1.2f;
        float beam = rect.width() * 0.55f;
        int hi = Color.argb((int) (38 + 110 * s), 255, 255, 255);
        int lo = Color.argb(0, 255, 255, 255);
        paint.setShader(new LinearGradient(cx - beam, rect.top, cx + beam, rect.bottom,
                new int[]{lo, hi, lo}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, r, r, paint);

        // 顶部内高光（玻璃边缘反光）
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left,
                rect.top + Math.min(rect.height(), r * 1.6f),
                new int[]{Color.argb(60, 255, 255, 255), Color.argb(0, 255, 255, 255)},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, r, r, paint);

        // 描边：1px 高光 + 底部暗边，做出厚度
        paint.setShader(null);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, 0.9f * 2f));
        stroke.setColor(Color.argb(46 + (int) (26 * s), 255, 255, 255));
        canvas.drawRoundRect(rect, r, r, stroke);
    }

    private static int lighten(int c, float k) {
        int a = (c >>> 24) & 0xFF, r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * k));
        g = Math.min(255, (int) (g + (255 - g) * k));
        b = Math.min(255, (int) (b + (255 - b) * k));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int darken(int c, float k) {
        int a = (c >>> 24) & 0xFF, r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return (a << 24) | ((int) (r * (1 - k)) << 16) | ((int) (g * (1 - k)) << 8)
                | (int) (b * (1 - k));
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
