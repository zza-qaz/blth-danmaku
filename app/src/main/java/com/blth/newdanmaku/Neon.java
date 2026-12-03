package com.blth.newdanmaku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

/**
 * 暗夜霓虹皮肤：只负责外观（背景、卡片、按钮、输入框、胶囊），不含任何业务逻辑。
 * 所有颜色围绕 Accent（用户在“我的”里选的强调色）自动派生。
 */
public final class Neon {

    /** 底板（极深紫黑） */
    public static final int BASE = 0xFF06050C;
    public static final int BASE_TOP = 0xFF0B0716;
    public static final int CYAN = 0xFF22D3EE;
    public static final int PINK = 0xFFF472B6;

    private Neon() {
    }

    /** 强调色提亮（往白里混） */
    public static int lighten(int c, float f) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r = (int) (r + (255 - r) * f);
        g = (int) (g + (255 - g) * f);
        b = (int) (b + (255 - b) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static int alpha(int c, int a) {
        return (c & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int mix(int a, int b, float f) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * f);
        int g = (int) (ag + (bg - ag) * f);
        int bl = (int) (ab + (bb - ab) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 整页背景：深黑紫竖向渐变 */
    public static Drawable bg(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0C0818, 0xFF07060E, 0xFF05050A});
        d.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return d;
    }

    /** 卡片：外层霓虹晕 + 内层深色渐变 + 1dp 霓虹描边 */
    public static Drawable card(Context c, int accent, boolean glass) {
        int dp = dp(c, 1);
        GradientDrawable halo = new GradientDrawable();
        halo.setCornerRadius(dp(c, 22));
        halo.setColor(alpha(accent, glass ? 0x1C : 0x14));

        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{glass ? 0xD9181130 : 0xF2130E24, glass ? 0xA60B0814 : 0xF0090710});
        body.setCornerRadius(dp(c, 21));
        body.setStroke(dp, alpha(accent, glass ? 0x50 : 0x38));

        LayerDrawable ld = new LayerDrawable(new Drawable[]{halo, body});
        ld.setLayerInset(1, dp, dp, dp, dp);
        return ld;
    }

    /** 顶部状态条：深色 + 底部霓虹细线 */
    public static Drawable panel(Context c, int accent) {
        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF120F22, 0xFF0B0814});
        body.setCornerRadius(dp(c, 18));
        body.setStroke(dp(c, 1), alpha(accent, 0x44));

        GradientDrawable line = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(accent, 0x00), alpha(accent, 0x88), alpha(CYAN, 0x66), alpha(PINK, 0x00)});
        line.setSize(1, dp(c, 2));

        LayerDrawable ld = new LayerDrawable(new Drawable[]{body, line});
        ld.setLayerGravity(1, android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL);
        ld.setLayerInset(1, dp(c, 14), 0, dp(c, 14), dp(c, 1));
        return ld;
    }

    /** 主按钮：强调色 → 青色 渐变 + 内高光 */
    public static Drawable button(Context c, int accent) {
        int hi = lighten(accent, 0.35f);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{hi, mix(accent, CYAN, 0.45f)});
        g.setCornerRadius(dp(c, 14));
        g.setStroke(dp(c, 1), 0x33FFFFFF);

        GradientDrawable gloss = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x26FFFFFF, 0x00FFFFFF});
        gloss.setCornerRadius(dp(c, 13));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{g, gloss});
        ld.setLayerInset(1, dp(c, 1), dp(c, 1), dp(c, 1), dp(c, 1));
        return ld;
    }

    /** 次按钮：霓虹描边 + 极淡填充 */
    public static Drawable ghost(Context c, int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{alpha(accent, 0x1F), alpha(accent, 0x0A)});
        g.setCornerRadius(dp(c, 12));
        g.setStroke(dp(c, 1), alpha(accent, 0x70));
        return g;
    }

    /** 输入框：深色 + 冷紫描边 */
    public static Drawable input(Context c, int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0A0814, 0xFF0D0B18});
        g.setCornerRadius(dp(c, 11));
        g.setStroke(dp(c, 1), alpha(accent, 0x40));
        return g;
    }

    /** 底部导航胶囊：强调色半透明渐变 */
    public static Drawable pill(Context c, int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(accent, 0x3D), alpha(CYAN, 0x22)});
        g.setCornerRadius(dp(c, 20));
        g.setStroke(dp(c, 1), alpha(accent, 0x66));
        return g;
    }

    /** 选中胶囊（弹幕档位等） */
    public static Drawable chipOn(Context c, int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(accent, 0xEE), alpha(mix(accent, CYAN, 0.5f), 0xCC)});
        g.setCornerRadius(dp(c, 11));
        return g;
    }

    /** 分隔线：霓虹渐隐 */
    public static Drawable line(Context c, int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(accent, 0x00), alpha(accent, 0x66), alpha(accent, 0x00)});
        g.setSize(1, dp(c, 1));
        return g;
    }

    /** 底部导航栏背景：近黑 + 顶部一线霓虹 */
    public static Drawable navbar(Context c, int accent) {
        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0A0816, 0xFF070610});
        GradientDrawable top = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{alpha(accent, 0x00), alpha(accent, 0x70), alpha(CYAN, 0x55), alpha(PINK, 0x00)});
        top.setSize(1, dp(c, 1));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{body, top});
        ld.setLayerGravity(1, android.view.Gravity.TOP | android.view.Gravity.FILL_HORIZONTAL);
        return ld;
    }

    /** 阴影发光（Android 9+ 生效，低了就只当普通阴影） */
    public static void glow(View v, int accent, float dpRadius) {
        try {
            v.setElevation(dpRadius * v.getResources().getDisplayMetrics().density);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                v.setOutlineSpotShadowColor(accent);
                v.setOutlineAmbientShadowColor(alpha(accent, 0x66));
            }
        } catch (Throwable ignored) {
        }
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    /** 背景光晕：右上紫、左下青，静态绘制，不耗电 */
    public static class Glow extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent;

        public Glow(Context c, int accent) {
            super(c);
            this.accent = accent;
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            paint.setShader(new RadialGradient(w * 0.86f, h * 0.10f, w * 0.72f,
                    new int[]{alpha(accent, 0x38), alpha(accent, 0x00)}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(new RadialGradient(w * 0.06f, h * 0.72f, w * 0.80f,
                    new int[]{alpha(CYAN, 0x24), alpha(CYAN, 0x00)}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(new RadialGradient(w * 0.62f, h * 1.02f, w * 0.66f,
                    new int[]{alpha(PINK, 0x1A), alpha(PINK, 0x00)}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
    }
}
