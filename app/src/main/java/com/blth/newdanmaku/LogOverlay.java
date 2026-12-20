package com.blth.newdanmaku;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XposedBridge;

/**
 * 运行面板：系统悬浮窗卡片。
 * 交互参照 EasyFloat / FloatingX：
 *  - 全局单实例，只 addView 一次
 *  - 整卡可拖，松手贴边回弹（只改 lp 坐标）
 *  - 折叠 = 卡片滑出屏幕只留一条在边缘，点一下滑回
 *  - 右下角小圆点缩放（只改 lp 宽高）
 */
public final class LogOverlay {

    private static final String WIN_TAG = "blth-panel";

    private static final int C_BG = 0xF7FFFFFF;
    private static final int C_BORDER = 0x33FFFFFF;
    private static final int C_TITLE = 0xFFFFFFFF;
    private static final int C_SUB = 0xB3FFFFFF;
    private static final int C_MUTE = 0x80FFFFFF;
    private static final int C_ACCENT = 0xFF60A5FA;

    /** 设置页可调：文字色 / 侧边条色 */
    private static volatile int sTextColor = 0xFFFFFFFF;
    private static volatile int sTabColor = 0xFFFF4D4D;
    private static final int C_OK = 0xFF16A34A;
    private static final int C_WARN = 0xFFD97706;
    private static final int C_BAD = 0xFFDC2626;
    private static final int C_TRACK = 0x14000000;

    private static final Object LOCK = new Object();
    private static final List<String> LINES = new ArrayList<String>();
    private static final int MAX_LIST = 3;

    private static Context sAppCtx;
    private static WindowManager sWm;
    private static WindowManager.LayoutParams sLp;
    private static View sRoot;
    private static boolean sKilled = false;
    private static boolean sCollapsed = false;

    private static int sUserW = 0, sUserH = 0;
    private static int sSaveX, sSaveY;
    /** 上次记录的屏幕宽高：横竖屏/分屏切换后用来把两个悬浮窗拉回屏内 */
    private static int sLastW = 0, sLastH = 0;

    private static int sSelfOff = -1;
    private static boolean sSelfCheckStarted = false;

    private static FrameLayout sShell;
    private static View sCard;
    private static View sBar;
    /** 贴边小白条：独立悬浮窗口（照 FloatingLogService 的做法：16×84 的圆角条 + ‹ › 箭头） */
    private static TextView sTab;
    private static WindowManager.LayoutParams sTabLp;
    private static boolean sTabRight = true;
    private static View sGrip;
    private static TextView tvState, tvRoom, tvLabel, tvProgress, tvText, tvLines, tvPause, tvStop;
    private static boolean sStoppedByUser = false;
    private static long sCurRoom = 0L;
    private static View dot, fill;
    private static FrameLayout track;

    private LogOverlay() {
    }

    private static Handler main() {
        return new Handler(Looper.getMainLooper());
    }

    private static void post(Runnable r) {
        main().post(r);
    }

    public static void init(final Context ctx) {
        if (ctx == null) return;
        sAppCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sKilled) return;
                    ConfigStore.Config cfg = ConfigStore.load(ctx);
                    if (!cfg.overlayOn) {
                        XposedBridge.log(MainHook.TAG + " 配置里悬浮窗已关闭，不显示");
                        return;
                    }
                    if (!Settings.canDrawOverlays(ctx)) {
                        XposedBridge.log(MainHook.TAG + " 无悬浮窗权限，跳过系统窗");
                        return;
                    }
                    ensurePanel(sAppCtx);
                } catch (Throwable t) {
                    XposedBridge.log(MainHook.TAG + " 悬浮窗初始化失败: " + t);
                }
            }
        });
    }

    public static void attach(final Context act) {
        sAppCtx = act.getApplicationContext() != null ? act.getApplicationContext() : act;
        post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sKilled) return;
                    if (!Settings.canDrawOverlays(sAppCtx)) return;
                    ensurePanel(sAppCtx);
                } catch (Throwable t) {
                    XposedBridge.log(MainHook.TAG + " 面板挂载失败: " + t);
                }
            }
        });
    }

    private static void ensurePanel(Context ctx) {
        if (ctx == null) return;
        if (sRoot != null) {
            if (sRoot.isAttachedToWindow()) {
                if (!sCollapsed) sRoot.setVisibility(View.VISIBLE);
                ensureTab(ctx);
                if (sTab != null) sTab.setVisibility(sCollapsed ? View.VISIBLE : View.GONE);
                refresh();
                return;
            }
            removeNow();
        }
        sWm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (sWm == null) return;

        View panel = buildPanel(ctx);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                Math.min(dp(ctx, 296), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.84f)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(ctx, 10);
        lp.y = dp(ctx, 120);

        try {
            sWm.addView(panel, lp);
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + " addView 失败: " + t);
            sWm = null;
            return;
        }
        sRoot = panel;
        sLp = lp;
        sLastW = ctx.getResources().getDisplayMetrics().widthPixels;
        sLastH = ctx.getResources().getDisplayMetrics().heightPixels;
        ensureTab(ctx);
        XposedBridge.log(MainHook.TAG + " 系统悬浮窗已显示（卡片 · 单实例）");
        startSelfCheck(ctx);
        refresh();
    }

    /** 屏幕宽高变化（横竖屏切换/分屏）后把面板和小白条都拉回屏幕内，并贴到当前这侧的边上 */
    private static void clampToScreen(final Context ctx) {
        if (ctx == null) return;
        final int sw = ctx.getResources().getDisplayMetrics().widthPixels;
        final int sh = ctx.getResources().getDisplayMetrics().heightPixels;
        if (sw <= 0 || sh <= 0) return;
        if (sw == sLastW && sh == sLastH) return;
        if (sLastW == 0 || sLastH == 0) {
            sLastW = sw;
            sLastH = sh;
            return;
        }
        sLastW = sw;
        sLastH = sh;
        post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sLp != null && sRoot != null && sWm != null) {
                        int pw = sRoot.getWidth() > 0 ? sRoot.getWidth() : (sLp.width > 0 ? sLp.width : dp(null, 296));
                        pw = Math.min(pw, sw);
                        int ph = sRoot.getHeight() > 0 ? sRoot.getHeight() : dp(null, 220);
                        sLp.width = Math.min(sLp.width > 0 ? sLp.width : pw, sw);
                        if (sLp.height > 0 && sLp.height > sh) sLp.height = Math.max(dp(null, 150), sh - dp(null, 40));
                        int maxX = Math.max(0, sw - pw);
                        int maxY = Math.max(0, sh - Math.min(dp(null, 90), ph));
                        sLp.x = Math.max(0, Math.min(sLp.x, maxX));
                        sLp.y = Math.max(0, Math.min(sLp.y, maxY));
                        sWm.updateViewLayout(sRoot, sLp);
                    }
                    if (sTabLp != null && sTab != null && sWm != null) {
                        sTabLp.x = sTabRight ? Math.max(0, sw - dp(null, 16)) : 0;
                        sTabLp.y = Math.max(0, Math.min(sTabLp.y, Math.max(0, sh - dp(null, 84))));
                        sWm.updateViewLayout(sTab, sTabLp);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void removeNow() {
        View v = sRoot;
        sRoot = null;
        if (v == null) return;
        try {
            if (sWm != null) {
                sWm.removeViewImmediate(v);
            } else if (v.getParent() instanceof ViewGroup) {
                ((ViewGroup) v.getParent()).removeView(v);
            }
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + " removeView 异常: " + t);
        }
        View tab = sTab;
        sTab = null;
        sTabLp = null;
        if (tab != null && sWm != null) {
            try {
                sWm.removeViewImmediate(tab);
            } catch (Throwable ignored) {
            }
        }
        sWm = null;
        sLp = null;
        sShell = null;
        sCard = null;
        sBar = null;
        sGrip = null;
        tvState = null;
        tvRoom = null;
        tvLabel = null;
        tvProgress = null;
        tvText = null;
        tvLines = null;
        tvPause = null;
        tvStop = null;
        dot = null;
        fill = null;
        track = null;
    }

    private static void applyLayout() {
        if (sRoot == null || sWm == null || sLp == null) return;
        try {
            sWm.updateViewLayout(sRoot, sLp);
        } catch (Throwable ignore) {
        }
    }

    private static volatile boolean sLastOverlay = true;

    /** 常驻自检：跟随「模块开关 / 悬浮窗开关 / 关闭序号」实时增删面板，可逆 */
    private static void startSelfCheck(final Context ctx) {
        if (sSelfCheckStarted) return;
        sSelfCheckStarted = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        // 横屏/竖屏切换：把面板和小白条拉回屏内，不能跑到屏幕外“消失”
                        clampToScreen(ctx);
                        ConfigStore.Config c = ConfigStore.load(ctx);
                        if (!c.loadedOk) {
                            // 读不到配置（删了模块后台 / provider 暂不可用）：
                            // 保持内存里的运行状态和悬浮窗原样，什么都不改，绝不当成“已关闭”
                            try {
                                Thread.sleep(1200L);
                            } catch (Throwable ignored) {
                            }
                            continue;
                        }
                        if (sSelfOff < 0) sSelfOff = c.offSeq;
                        boolean revoke = c.offSeq != sSelfOff;

                        if (!c.enabled) {
                            // 模块总开关关掉：停任务 + 收掉悬浮窗（但线程继续活着，等它重新打开）
                            if (!sKilled) {
                                sKilled = true;
                                DanmakuTask.stopTask();
                                removePanelNow();
                                XposedBridge.log(MainHook.TAG + " 自检：模块已关闭，面板移除");
                            }
                        } else {
                            if (sKilled) {
                                sKilled = false;
                                XposedBridge.log(MainHook.TAG + " 自检：模块重新开启");
                            }
                            if (revoke) {
                                sSelfOff = c.offSeq;
                                DanmakuTask.stopTask();
                                removePanelNow();
                                XposedBridge.log(MainHook.TAG + " 自检：收到关闭序号，面板移除");
                            }
                            if (c.overlayOn) {
                                if (sRoot == null || !sRoot.isAttachedToWindow()) {
                                    if (Settings.canDrawOverlays(ctx)) {
                                        post(new Runnable() {
                                            @Override
                                            public void run() {
                                                if (!sKilled) ensurePanel(sAppCtx != null ? sAppCtx : ctx);
                                            }
                                        });
                                    }
                                }
                            } else if (sRoot != null) {
                                // App 里关掉「显示悬浮窗」→ 立即收起；再打开会自动回来
                                removePanelNow();
                            }
                        }
                        sLastOverlay = c.overlayOn;
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(1200L);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "blth-selfcheck");
        t.setDaemon(true);
        t.start();
    }

    /** UI 线程安全地移除面板（不动 sKilled） */
    private static void removePanelNow() {
        post(new Runnable() {
            @Override
            public void run() {
                removeNow();
            }
        });
    }

    private static View buildPanel(Context ctx) {
        FrameLayout shell = new FrameLayout(ctx);
        sShell = shell;
        shell.setTag(WIN_TAG);
        shell.setClipChildren(false);

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg(ctx));
        int pad = dp(ctx, 14);
        card.setPadding(pad, dp(ctx, 12), pad, dp(ctx, 12));
        sCard = card;

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        dot = new View(ctx);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(C_OK);
        dot.setBackground(dg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(ctx, 8), dp(ctx, 8));
        dlp.rightMargin = dp(ctx, 7);
        head.addView(dot, dlp);

        tvState = text(ctx, "正在运行", 13, C_TITLE, true);
        head.addView(tvState, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView min = roundBtn(ctx, "\u21E5", 0xE6FFFFFF, 0x33FFFFFF);
        min.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setCollapsed(true, v.getContext());
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30));
        mlp.rightMargin = dp(ctx, 6);
        head.addView(min, mlp);

        TextView close = roundBtn(ctx, "✕", 0xFFFF6B6B, 0x14FF0000);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(sAppCtx == null ? v.getContext() : sAppCtx);
            }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30)));
        card.addView(head);

        tvRoom = text(ctx, "房间 -", 16, C_TITLE, true);
        tvRoom.setSingleLine(true);
        tvRoom.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(ctx, 10);
        card.addView(tvRoom, rlp);

        tvLabel = text(ctx, "", 11, C_SUB, false);
        tvLabel.setSingleLine(true);
        tvLabel.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(tvLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        track = new FrameLayout(ctx);
        GradientDrawable tg = new GradientDrawable();
        tg.setColor(C_TRACK);
        tg.setCornerRadius(dp(ctx, 3));
        track.setBackground(tg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 5));
        tlp.topMargin = dp(ctx, 10);
        card.addView(track, tlp);

        fill = new View(ctx);
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(C_ACCENT);
        fg.setCornerRadius(dp(ctx, 3));
        fill.setBackground(fg);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(0, dp(ctx, 5));
        track.addView(fill, flp);

        tvProgress = text(ctx, "已发 0 条", 11, C_SUB, false);
        tvProgress.setSingleLine(true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(ctx, 6);
        card.addView(tvProgress, plp);

        tvText = text(ctx, "正在发：-", 11, C_ACCENT, false);
        tvText.setSingleLine(true);
        tvText.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(tvText);

        tvLines = text(ctx, "", 10, C_MUTE, false);
        tvLines.setMaxLines(MAX_LIST);
        tvLines.setLineSpacing(dp(ctx, 2), 1f);
        tvLines.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(ctx, 8);
        card.addView(tvLines, llp);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(ctx, 12);
        row.setLayoutParams(brlp);

        tvPause = pill(ctx, "暂停", 0xFFFFFFFF, 0x552563EB);
        tvPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean paused = DanmakuTask.togglePause();
                if (tvState != null) tvState.setText(paused ? "已暂停" : "正在运行");
                if (dot != null) setDotColor(paused ? C_WARN : C_OK);
                tvPause.setText(paused ? "继续" : "暂停");
            }
        });
        row.addView(tvPause, pillLp(ctx, false));

        tvStop = pill(ctx, "停止", 0xFFFFFFFF, 0x55DC2626);
        tvStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (sStoppedByUser) {
                    // 已停止状态：再点就是重新开始
                    sStoppedByUser = false;
                    tvStop.setText("停止");
                    if (tvState != null) tvState.setText("正在运行");
                    if (dot != null) setDotColor(C_OK);
                    if (tvPause != null) {
                        tvPause.setText("暂停");
                        tvPause.setEnabled(true);
                    }
                    DanmakuTask.restart();
                } else {
                    sStoppedByUser = true;
                    tvStop.setText("开始");
                    DanmakuTask.stopTask();
                    if (tvState != null) tvState.setText("已停止");
                    if (dot != null) setDotColor(C_BAD);
                }
            }
        });
        row.addView(tvStop, pillLp(ctx, false));

        TextView clear = pill(ctx, "清空", 0xE6FFFFFF, 0x33FFFFFF);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.clearDone();
                synchronized (LOCK) {
                    LINES.clear();
                }
                refresh();
            }
        });
        row.addView(clear, pillLp(ctx, true));
        card.addView(row);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shell.addView(card, clp);
        shell.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);

        View grip = new View(ctx);
        GradientDrawable gg = new GradientDrawable();
        gg.setShape(GradientDrawable.OVAL);
        gg.setColor(0x33000000);
        grip.setBackground(gg);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(ctx, 12), dp(ctx, 12),
                Gravity.BOTTOM | Gravity.END);
        glp.rightMargin = dp(ctx, 8);
        glp.bottomMargin = dp(ctx, 8);
        grip.setOnTouchListener(new View.OnTouchListener() {
            private int startW, startH;
            private float downX, downY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (sLp == null) return false;
                        startW = sLp.width;
                        startH = sLp.height;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (sLp == null) return false;
                        int w = Math.max(dp(null, 220), startW + (int) (e.getRawX() - downX));
                        int h = Math.max(dp(null, 150), startH + (int) (e.getRawY() - downY));
                        sLp.width = w;
                        sLp.height = h;
                        sUserW = w;
                        sUserH = h;
                        applyLayout();
                        return true;
                }
                return false;
            }
        });
        sGrip = grip;
        grip.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);
        shell.addView(grip, glp);

        // 小白条不再塞在这个窗口里：改成独立的贴边窗口（见 ensureTab / setCollapsed）
        OnDrag drag = new OnDrag();
        shell.setOnTouchListener(drag);
        card.setOnTouchListener(drag);

        return shell;
    }

    private static final class OnDrag implements View.OnTouchListener {
        private int startX, startY;
        private float downX, downY;
        private boolean dragged;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (sLp == null || sCollapsed) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = sLp.x;
                    startY = sLp.y;
                    downX = e.getRawX();
                    downY = e.getRawY();
                    dragged = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (!dragged && Math.abs(dx) + Math.abs(dy) < dp(null, 8)) return false;
                    dragged = true;
                    sLp.x = startX + (int) dx;
                    sLp.y = Math.max(0, startY + (int) dy);
                    applyLayout();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragged) {
                        snapToEdge();
                        return true;
                    }
                    return false;
            }
            return false;
        }
    }

    /** hideLeft=true 表示窗口滑到左侧，此时露在屏幕上的是卡片右缘，条要贴着 END */
    private static FrameLayout.LayoutParams barLp(Context ctx, boolean hideLeft) {
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                dp(ctx, 18), dp(ctx, 92),
                Gravity.CENTER_VERTICAL | (hideLeft ? Gravity.END : Gravity.START));
        if (hideLeft) blp.rightMargin = dp(ctx, 2);
        else blp.leftMargin = dp(ctx, 2);
        return blp;
    }

    private static void snapToEdge() {
        if (sRoot == null || sLp == null) return;
        int width = sRoot.getWidth() > 0 ? sRoot.getWidth() : sLp.width;
        int screenW = sRoot.getResources().getDisplayMetrics().widthPixels;
        int to = (sLp.x + width / 2) < screenW / 2 ? dp(null, 6) : screenW - width - dp(null, 6);
        animateX(to);
    }

    private static void animateX(final int to) {
        if (sLp == null) return;
        int from = sLp.x;
        if (from == to) return;
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(180L);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator anim) {
                if (sLp == null) {
                    anim.cancel();
                    return;
                }
                sLp.x = (Integer) anim.getAnimatedValue();
                applyLayout();
            }
        });
        a.start();
    }

    /** 创建贴边小白条窗口（平时 GONE，折叠时才显示）。样式照 FloatingLogService：
     *  TextView 16dp×84dp，深色玻璃渐变圆角 8dp + 1dp 白描边，中间白色粗体箭头 ‹ / ›；
     *  上下拖可以改高度位置，松手没拖动就是点击=展开面板。 */
    private static void ensureTab(Context ctx) {
        if (ctx == null || sWm == null) return;
        if (sTab != null && sTab.isAttachedToWindow()) return;
        if (sTab != null) {
            try {
                sWm.removeViewImmediate(sTab);
            } catch (Throwable ignored) {
            }
            sTab = null;
        }
        TextView tab = new TextView(ctx);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tab.setTextColor(0xFFFFFFFF);
        tab.setTypeface(Typeface.DEFAULT_BOLD);
        tab.setBackground(tabBg(ctx));
        tab.setText(sTabRight ? "\u2039" : "\u203A");
        tab.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private int startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (sTabLp == null || sWm == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        startY = sTabLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = e.getRawY() - downY;
                        if (Math.abs(dy) > dp(null, 6)) moved = true;
                        if (moved) {
                            int maxY = v.getResources().getDisplayMetrics().heightPixels - dp(null, 20);
                            sTabLp.y = Math.max(0, Math.min(maxY, startY + (int) dy));
                            try {
                                sWm.updateViewLayout(v, sTabLp);
                            } catch (Throwable ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) setCollapsed(false, v.getContext());
                        return true;
                }
                return false;
            }
        });
        sTabLp = new WindowManager.LayoutParams(
                dp(ctx, 16), dp(ctx, 84),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT);
        sTabLp.gravity = Gravity.TOP | Gravity.START;
        sTabLp.x = sTabRight ? screenW(ctx) - dp(ctx, 16) : 0;
        sTabLp.y = sLp != null ? sLp.y : dp(ctx, 120);
        tab.setVisibility(sCollapsed ? View.VISIBLE : View.GONE);
        try {
            sWm.addView(tab, sTabLp);
            sTab = tab;
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + " 小白条 addView 失败: " + t);
            sTabLp = null;
        }
    }

    private static int screenW(Context c) {
        return c == null ? 1080 : c.getResources().getDisplayMetrics().widthPixels;
    }

    /** 折叠 = 面板隐藏、换成贴边的独立小白条窗口（停靠到面板所在的那一侧）；
     *  展开 = 小白条隐藏、面板贴着那侧边缘出现，高度跟着小白条走 */
    private static void setCollapsed(final boolean collapse, final Context ctx) {
        sCollapsed = collapse;
        post(new Runnable() {
            @Override
            public void run() {
                if (sLp == null || sRoot == null) return;
                Context c = ctx != null ? ctx : sAppCtx;
                int sw = screenW(c);
                int viewW = sRoot.getWidth() > 0 ? sRoot.getWidth() : sLp.width;
                if (collapse) {
                    sSaveX = sLp.x;
                    sSaveY = sLp.y;
                    sTabRight = (sLp.x + viewW / 2) > sw / 2;
                    ensureTab(c);
                    if (sTab == null || sTabLp == null) return;
                    sTab.setText(sTabRight ? "\u2039" : "\u203A");
                    sTabLp.x = sTabRight ? sw - dp(c, 16) : 0;
                    sTabLp.y = Math.max(0, sLp.y);
                    sRoot.setVisibility(View.GONE);
                    sTab.setVisibility(View.VISIBLE);
                    try {
                        sWm.updateViewLayout(sTab, sTabLp);
                    } catch (Throwable ignored) {
                    }
                } else {
                    if (sTab != null) sTab.setVisibility(View.GONE);
                    sRoot.setVisibility(View.VISIBLE);
                    sLp.y = sTabLp != null ? sTabLp.y : sSaveY;
                    sLp.x = sTabRight ? Math.max(0, sw - viewW) : 0;
                    try {
                        sWm.updateViewLayout(sRoot, sLp);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    public static void log(String msg) {
        XposedBridge.log(msg);
        final String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(new Date()) + "  " + msg;
        final Context c = sAppCtx;
        if (c != null) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Bundle b = new Bundle();
                        b.putString("line", line);
                        c.getContentResolver().call(ConfigStore.URI, "log", null, b);
                    } catch (Throwable ignored) {
                    }
                }
            }).start();
        }
        if (!keyInfo(msg)) return;
        synchronized (LOCK) {
            LINES.add(shorten(msg));
            while (LINES.size() > MAX_LIST) LINES.remove(0);
        }
        refresh();
    }

    private static String shorten(String msg) {
        if (msg == null) return "";
        String s = msg.startsWith(MainHook.TAG) ? msg.substring(MainHook.TAG.length()).trim() : msg;
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    public static void clearLines() {
        synchronized (LOCK) {
            LINES.clear();
        }
        refresh();
    }

    private static boolean keyInfo(String msg) {
        if (msg == null) return false;
        if (msg.startsWith("NET ") || msg.startsWith("HDR ") || msg.startsWith("BODY ")
                || msg.startsWith("ST ")) return false;
        return msg.contains("房间") || msg.contains("全量") || msg.contains("补发")
                || msg.contains("常驻") || msg.contains("第一轮") || msg.contains("已发")
                || msg.contains("已清空") || msg.contains("暂停") || msg.contains("停止");
    }

    public static void setRoom(final long room, final String label, final int total) {
        String extra = "";
        if (label != null && label.trim().length() > 0) {
            extra = label.replace("(", "").replace(")", "")
                    .replace("房间" + room, "").replace("房间", "").trim();
        }
        sCurRoom = room;
        final String r = "房间 " + room;
        final String lb = extra + (total > 0 ? ("  ·  每房 " + total + " 条") : "  ·  连续发送");
        post(new Runnable() {
            @Override
            public void run() {
                if (tvRoom != null) tvRoom.setText(r);
                if (tvLabel != null) tvLabel.setText(lb);
            }
        });
    }

    public static void progress(final int done, final int total, final String text) {
        post(new Runnable() {
            @Override
            public void run() {
                if (tvProgress != null) {
                    tvProgress.setText(total > 0 ? ("本房 " + done + " / " + total + " 条")
                            : ("已发 " + done + " 条"));
                }
                if (tvText != null) tvText.setText("正在发：" + text);
                int pct = total > 0 ? Math.min(100, (int) (done * 100L / total)) : 100;
                setBarPct(pct);
            }
        });
    }

    private static void setBarPct(int pct) {
        if (track == null || fill == null) return;
        int w = track.getWidth();
        if (w <= 0) return;
        ViewGroup.LayoutParams lp = fill.getLayoutParams();
        lp.width = (int) (w * (pct / 100f));
        fill.setLayoutParams(lp);
    }

    private static void setDotColor(int color) {
        if (dot == null) return;
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        dot.setBackground(d);
    }

    /** 从配置读文字色 / 侧边条色，实时套到已有控件上 */
    private static void applyColors() {
        try {
            Context c = sAppCtx;
            if (c == null) return;
            ConfigStore.Config cfg = ConfigStore.load(c);
            sTextColor = cfg.overlayTextColor;
            sTabColor = cfg.tabBarColor;
        } catch (Throwable ignored) {
        }
        int t = sTextColor;
        if (tvState != null) tvState.setTextColor(t);
        if (tvRoom != null) tvRoom.setTextColor(t);
        if (tvLabel != null) tvLabel.setTextColor(withAlpha(t, 0.72f));
        if (tvProgress != null) tvProgress.setTextColor(withAlpha(t, 0.72f));
        if (tvLines != null) tvLines.setTextColor(withAlpha(t, 0.55f));
        if (sTab != null) sTab.setBackground(tabBg(sAppCtx));
    }

    private static int withAlpha(int color, float f) {
        int a = (int) (android.graphics.Color.alpha(color) * f);
        return android.graphics.Color.argb(a, android.graphics.Color.red(color),
                android.graphics.Color.green(color), android.graphics.Color.blue(color));
    }

    private static void refresh() {
        post(new Runnable() {
            @Override
            public void run() {
                if (tvLines == null) return;
                applyColors();
                StringBuilder sb = new StringBuilder();
                synchronized (LOCK) {
                    for (String l : LINES) sb.append(l).append('\n');
                }
                tvLines.setText(sb.toString().trim());
            }
        });
    }

    public static void shutdown(final Context ctx) {
        sKilled = true;
        DanmakuTask.stopTask();
        destroyPanel();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ConfigStore.Config c = ConfigStore.load(ctx);
                    c.offSeq = c.offSeq + 1;
                    ConfigStore.writeJson(ctx, c.toJson());
                } catch (Throwable ignored) {
                }
            }
        }, "blth-shutdown").start();
    }

    public static void revive(final Context ctx) {
        sKilled = false;
        sSelfCheckStarted = false;
        sSelfOff = -1;
        post(new Runnable() {
            @Override
            public void run() {
                ensurePanel(ctx != null ? ctx : sAppCtx);
            }
        });
    }

    public static void destroyPanel() {
        sKilled = true;
        post(new Runnable() {
            @Override
            public void run() {
                removeNow();
            }
        });
    }

    private static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private static TextView roundBtn(Context c, String s, int color, int bg) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(c, 15));
        t.setBackground(d);
        return t;
    }

    private static TextView pill(Context c, String s, int color, int bg) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(c, 10));
        t.setBackground(d);
        t.setPadding(0, dp(c, 9), 0, dp(c, 9));
        return t;
    }

    private static LinearLayout.LayoutParams pillLp(Context c, boolean last) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (!last) lp.rightMargin = dp(c, 8);
        return lp;
    }

    /** 玻璃卡片底：上亮下暗的半透明渐变 + 冷暖双描边（照参考实现） */
    private static GradientDrawable cardBg(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE6182030, 0xD90E1420});
        d.setCornerRadius(dp(c, 20));
        d.setStroke(dp(c, 1), 0x55FFFFFF);
        return d;
    }

    /** 贴边小白条的底：照 FloatingLogService —— 上亮下暗深色玻璃渐变、圆角 8dp、1dp 白描边 */
    private static GradientDrawable tabBg(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE6182030, 0xD90E1420});
        d.setCornerRadius(dp(c, 8));
        d.setStroke(dp(c, 1), 0x44FFFFFF);
        return d;
    }

    private static int darken(int color, float f) {
        int a = android.graphics.Color.alpha(color);
        int r = (int) (android.graphics.Color.red(color) * (1 - f));
        int g = (int) (android.graphics.Color.green(color) * (1 - f));
        int b = (int) (android.graphics.Color.blue(color) * (1 - f));
        return android.graphics.Color.argb(a == 0 ? 255 : a, r, g, b);
    }

    private static int lighten(int color, float f) {
        int a = android.graphics.Color.alpha(color);
        int r = (int) (android.graphics.Color.red(color) + (255 - android.graphics.Color.red(color)) * f);
        int g = (int) (android.graphics.Color.green(color) + (255 - android.graphics.Color.green(color)) * f);
        int b = (int) (android.graphics.Color.blue(color) + (255 - android.graphics.Color.blue(color)) * f);
        return android.graphics.Color.argb(a == 0 ? 255 : a, Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }

    private static int dp(Context c, int v) {
        float d = c == null ? 2.75f : c.getResources().getDisplayMetrics().density;
        float r = v * d;
        return r < 1 ? 1 : (int) r;
    }
}
