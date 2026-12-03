package com.blth.newdanmaku;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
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
 * 运行面板（系统悬浮窗）。
 *
 * 设计原则（照 EasyFloat 的单实例内核）：
 * 1. 全局同一时刻只允许存在一个窗口实例，只 addView 一次；
 * 2. 拖拽只改 WindowManager.LayoutParams 的 x/y 再 updateViewLayout，绝不重新 addView；
 * 3. 缩放同理，只改 width/height；
 * 4. 关闭走 removeViewImmediate 并清空所有静态引用，避免"原地留一个点不动的壳"；
 * 5. 不再往直播间 Activity 的 decorView 里插面板（那是分身的根源）。
 */
public final class LogOverlay {

    private static final String WIN_TAG = "blth-panel";

    private static final Object LOCK = new Object();
    private static final List<String> LINES = new ArrayList<String>();
    private static final int MAX_LIST = 5;

    private static Context sAppCtx;
    private static WindowManager sWm;
    private static WindowManager.LayoutParams sLp;
    private static View sRoot;               // 唯一的面板实例
    private static boolean sKilled = false;  // 点过关闭 → 本次进程内不再自动出现
    private static boolean sCollapsed = false;
    private static int sUserW = 0;           // 用户拖柄缩放后的宽（0=未缩放）
    private static int sUserH = 0;           // 用户拖柄缩放后的高（0=跟随内容）
    private static View sPill, sGrip;        // 缩放手柄
    private static TextView sMinBtn;         // 折叠按钮
    private static FrameLayout sShell;       // 窗口根容器
    private static View sPanelRoot;          // 面板内容
    private static View sBar;                // 收纳后的侧边小白条
    private static int sSaveW, sSaveH, sSaveX, sSaveY;

    private static int sSelfOff = -1;
    private static boolean sSelfCheckStarted = false;

    private static TextView tvState, tvRoom, tvProgress, tvText, tvLines, btnPause;
    private static LinearLayout body;

    private LogOverlay() {
    }

    private static Handler main() {
        return new Handler(Looper.getMainLooper());
    }

    private static void post(Runnable r) {
        main().post(r);
    }

    /** 仅 B站主进程调用一次 */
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

    /** 进直播间时调用：只保证系统窗在，绝不往 Activity 里再挂一个 */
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

    /** ===== 单实例窗口管理 ===== */

    /** 确保有且只有一个窗口；已存在时只做可见性恢复 */
    private static void ensurePanel(Context ctx) {
        if (ctx == null) return;
        if (sRoot != null) {
            if (sRoot.isAttachedToWindow()) {
                sRoot.setVisibility(View.VISIBLE);
                refresh();
                return;
            }
            removeNow();       // 有引用但已脱离窗口 → 先清干净再重建
        }
        if (ctx == null) return;
        sWm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (sWm == null) return;

        View panel = buildPanel(ctx);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                Math.min(dp(ctx, 300), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.86f)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(ctx, 8);
        lp.y = dp(ctx, 110);

        try {
            sWm.addView(panel, lp);
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + " addView 失败: " + t);
            sWm = null;
            return;
        }
        sRoot = panel;
        sLp = lp;
        XposedBridge.log(MainHook.TAG + " 系统悬浮窗已显示（单实例）");
        startSelfCheck(ctx);
        refresh();
    }

    /** 立刻摘掉（主线程） */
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
        sWm = null;
        sLp = null;
        tvState = null;
        tvRoom = null;
        tvProgress = null;
        tvText = null;
        tvLines = null;
        btnPause = null;
        body = null;
        sMinBtn = null;
        sPill = null;
        sPanelRoot = null;
        sBar = null;
        sShell = null;
    }

    /** 只更新布局，不新建 */
    private static void applyLayout() {
        if (sRoot == null || sWm == null || sLp == null) return;
        try {
            sWm.updateViewLayout(sRoot, sLp);
        } catch (Throwable ignore) {
        }
    }

    /** 悬浮窗自己也盯配置：App 关了开关，面板一定消失 */
    private static void startSelfCheck(final Context ctx) {
        if (sSelfCheckStarted) return;
        sSelfCheckStarted = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        ConfigStore.Config c = ConfigStore.load(ctx);
                        if (sSelfOff < 0) sSelfOff = c.offSeq;
                        if (c.offSeq != sSelfOff || !c.enabled) {
                            sSelfOff = c.offSeq;
                            sKilled = true;
                            DanmakuTask.stopTask();
                            destroyPanel();
                            XposedBridge.log(MainHook.TAG + " 自检：模块已关闭，面板移除");
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(1500L);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "blth-selfcheck");
        t.setDaemon(true);
        t.start();
    }

    /** ===== 面板 UI ===== */

    private static View buildPanel(Context ctx) {
        FrameLayout shell = new FrameLayout(ctx);
        sShell = shell;
        shell.setTag(WIN_TAG);
        shell.setBackground(round(0xF2141A21, dp(ctx, 14), 0xFF2C3644));

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 10));

        // ---- 标题栏：状态 + 折叠 + 关闭 ----
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        tvState = small(ctx, "● 运行中", 11, 0xFF34D399, true);
        tvState.setSingleLine(true);
        head.addView(tvState, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView min = iconBtn(ctx, sCollapsed ? "▸" : "▾");
        sMinBtn = min;
        min.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setCollapsed(!sCollapsed, v.getContext());
            }
        });
        head.addView(min);

        TextView close = iconBtn(ctx, "✕");
        close.setTextColor(0xFFFF6B6B);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(sAppCtx == null ? v.getContext() : sAppCtx);
            }
        });
        head.addView(close);

        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- 主体 ----
        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(ctx, 7), 0, 0);
        body.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);

        tvRoom = line(ctx, "房间：-", 11, 0xFFE8ECF1);
        tvRoom.setMaxLines(2);
        body.addView(tvRoom);
        tvProgress = line(ctx, "进度：-", 10, 0xFF9AA6B2);
        tvProgress.setMaxLines(1);
        body.addView(tvProgress);
        tvText = line(ctx, "正在发：-", 10, 0xFF60A5FA);
        tvText.setMaxLines(2);
        body.addView(tvText);

        View div = new View(ctx);
        div.setBackgroundColor(0x22FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        dlp.topMargin = dp(ctx, 6);
        dlp.bottomMargin = dp(ctx, 4);
        body.addView(div, dlp);

        tvLines = line(ctx, "", 9, 0xFF8B96A5);
        tvLines.setMaxLines(4);
        tvLines.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(tvLines);

        btnPause = button(ctx, "暂停", 0xFF22303F);
        btnPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean paused = DanmakuTask.togglePause();
                if (tvState != null) {
                    tvState.setText(paused ? "● 已暂停" : "● 运行中");
                    tvState.setTextColor(paused ? 0xFFFBBF24 : 0xFF34D399);
                }
                btnPause.setText(paused ? "继续" : "暂停");
            }
        });

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(ctx, 8);
        row1.setLayoutParams(rlp);
        row1.addView(btnPause, weightLp(ctx, false));

        TextView stop = button(ctx, "停止", 0xFF3F2A2A);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.stopTask();
                if (tvState != null) {
                    tvState.setText("● 已停止");
                    tvState.setTextColor(0xFFFF6B6B);
                }
            }
        });
        row1.addView(stop, weightLp(ctx, true));
        body.addView(row1);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp2.topMargin = dp(ctx, 6);
        row2.setLayoutParams(rlp2);

        TextView clear = button(ctx, "清空日志", 0xFF22303F);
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
        row2.addView(clear, weightLp(ctx, false));

        TextView shut = button(ctx, "关闭", 0xFF6B1F1F);
        shut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(sAppCtx == null ? v.getContext() : sAppCtx);
            }
        });
        row2.addView(shut, weightLp(ctx, true));
        body.addView(row2);

        root.addView(body);
        sPanelRoot = root;
        shell.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- 右下角缩放手柄 ----
        View grip = new View(ctx);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0x55FFFFFF);
        gb.setCornerRadius(dp(ctx, 3));
        grip.setBackground(gb);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18),
                Gravity.BOTTOM | Gravity.END);
        glp.rightMargin = dp(ctx, 5);
        glp.bottomMargin = dp(ctx, 5);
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
                        int w = Math.max(dp(null, 200),
                                startW + (int) (e.getRawX() - downX));
                        int h = Math.max(dp(null, 120),
                                startH + (int) (e.getRawY() - downY));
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
        sPill = grip;
        grip.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);
        shell.addView(grip, glp);

        // ---- 收纳态的侧边小白条 ----
        final View bar = new View(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2FFFFFF);
        bg.setCornerRadius(dp(ctx, 3));
        bar.setBackground(bg);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                dp(ctx, 7), dp(ctx, 68), Gravity.CENTER);
        sBar = bar;
        bar.setVisibility(sCollapsed ? View.VISIBLE : View.GONE);
        bar.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (sLp == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = e.getRawY() - downY;
                        if (Math.abs(dy) < dp(null, 5)) return true;
                        moved = true;
                        sLp.y = Math.max(0, sLp.y + (int) (dy));
                        downY = e.getRawY();
                        applyLayout();
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) setCollapsed(false, v.getContext());
                        return true;
                }
                return false;
            }
        });
        shell.addView(bar, blp);

        // ---- 标题栏拖拽：只改坐标 ----
        head.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downX, downY;
            private boolean dragged;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (sLp == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = sLp.x;
                        startY = sLp.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        dragged = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (!dragged && Math.abs(dx) + Math.abs(dy) < dp(null, 4)) return true;
                        dragged = true;
                        sLp.x = startX + (int) dx;
                        sLp.y = Math.max(0, startY + (int) dy);
                        applyLayout();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragged) snapToEdge();
                        return true;
                }
                return false;
            }
        });

        return shell;
    }

    /** 收纳/展开：收纳 = 贴着屏幕边缘的一条小白条，点一下展开 */
    private static void setCollapsed(final boolean collapse, final Context ctx) {
        sCollapsed = collapse;
        post(new Runnable() {
            @Override
            public void run() {
                if (sLp == null) return;
                int screenW = ctx == null ? 1080 : ctx.getResources().getDisplayMetrics().widthPixels;
                if (collapse) {
                    // 先记下展开后的尺寸和位置
                    sSaveW = sLp.width;
                    sSaveH = sLp.height;
                    sSaveX = sLp.x;
                    sSaveY = sLp.y;

                    if (sPanelRoot != null) sPanelRoot.setVisibility(View.GONE);
                    if (sPill != null) sPill.setVisibility(View.GONE);
                    if (sBar != null) sBar.setVisibility(View.VISIBLE);
                    if (sShell != null) {
                        sShell.setBackground(null);
                        sShell.setClickable(true);
                        sShell.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                setCollapsed(false, v.getContext());
                            }
                        });
                        sShell.setOnTouchListener(new View.OnTouchListener() {
                            private float downX, downY;

                            @Override
                            public boolean onTouch(View v, MotionEvent e) {
                                if (sLp == null) return false;
                                switch (e.getActionMasked()) {
                                    case MotionEvent.ACTION_DOWN:
                                        downX = e.getRawX();
                                        downY = e.getRawY();
                                        return false;
                                    case MotionEvent.ACTION_UP:
                                        if (Math.abs(e.getRawX() - downX) < dp(null, 6)
                                                && Math.abs(e.getRawY() - downY) < dp(null, 6)) {
                                            setCollapsed(false, v.getContext());
                                        }
                                        return false;
                                }
                                return false;
                            }
                        });
                    }

                    sLp.width = Math.max(dp(null, 28), Math.min(dp(null, 32), (int) (screenW * 0.08f)));
                    sLp.height = dp(null, 88);
                    // 贴到最近的边
                    boolean left = (sSaveX + dp(null, 40)) < screenW / 2;
                    sLp.x = left ? 0 : screenW - sLp.width;
                    sLp.y = Math.max(dp(null, 8), Math.min(sSaveY,
                            screenH(ctx) - sLp.height - dp(null, 8)));
                } else {
                    if (sPanelRoot != null) sPanelRoot.setVisibility(View.VISIBLE);
                    if (sPill != null) sPill.setVisibility(View.VISIBLE);
                    if (sBar != null) sBar.setVisibility(View.GONE);
                    if (sShell != null) {
                        sShell.setClickable(false);
                        sShell.setOnClickListener(null);
                        sShell.setOnTouchListener(null);
                        sShell.setBackground(round(0xF2141A21, dp(null, 14), 0xFF2C3644));
                    }

                    sLp.width = sSaveW > 0 ? sSaveW : Math.min(dp(null, 300), (int) (screenW * 0.86f));
                    sLp.height = sSaveH > 0 ? sSaveH : WindowManager.LayoutParams.WRAP_CONTENT;
                    sLp.x = Math.max(0, Math.min(sSaveX, screenW - sLp.width));
                    sLp.y = Math.max(0, sSaveY);
                }
                applyLayout();
            }
        });
    }

    private static int screenH(Context ctx) {
        if (ctx == null) return 2000;
        return ctx.getResources().getDisplayMetrics().heightPixels;
    }

    /** 松手后贴到最近的左右边（值动画改 x，不重建窗口） */
    private static void snapToEdge() {
        if (sRoot == null || sLp == null || sWm == null) return;
        final int width = sRoot.getWidth() > 0 ? sRoot.getWidth() : sLp.width;
        int screenW = sRoot.getResources().getDisplayMetrics().widthPixels;
        final int from = sLp.x;
        final int to = (from + width / 2) < screenW / 2 ? dp(null, 6) : screenW - width - dp(null, 6);
        if (from == to) return;
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(160L);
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

    /** ===== 对外：日志与进度 ===== */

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
        return s.length() > 46 ? s.substring(0, 46) + "…" : s;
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
        final String s = "房间 " + room + (extra.length() > 0 ? " · " + extra : "")
                + (total > 0 ? ("（每房 " + total + " 条）") : "（连续发送）");
        post(new Runnable() {
            @Override
            public void run() {
                if (tvRoom != null) tvRoom.setText(s);
            }
        });
    }

    public static void progress(final int done, final int total, final String text) {
        post(new Runnable() {
            @Override
            public void run() {
                if (tvProgress != null) {
                    tvProgress.setText(total > 0 ? ("本房 " + done + "/" + total + " 条")
                            : ("已发 " + done + " 条"));
                }
                if (tvText != null) tvText.setText("正在发：" + text);
            }
        });
    }

    private static void refresh() {
        post(new Runnable() {
            @Override
            public void run() {
                if (tvLines == null) return;
                StringBuilder sb = new StringBuilder();
                synchronized (LOCK) {
                    for (String l : LINES) sb.append(l).append('\n');
                }
                tvLines.setText(sb.toString().trim());
            }
        });
    }

    /** 点「关闭」/ App 关总开关：摘窗口 + 停发送，不改用户配置 */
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

    /** 收到开启指令：把面板挂回来（单实例，不会重复） */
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

    /** 真正摘窗口（主线程） */
    public static void destroyPanel() {
        sKilled = true;
        post(new Runnable() {
            @Override
            public void run() {
                removeNow();
            }
        });
    }

    /** ===== 控件工具 ===== */

    private static TextView small(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private static TextView line(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, dp(c, 1), 0, dp(c, 1));
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private static TextView iconBtn(Context c, String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTextColor(0xFF8B96A5);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0x00000000, dp(c, 6), 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28)));
        return t;
    }

    private static LinearLayout.LayoutParams weightLp(Context c, boolean last) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (!last) lp.rightMargin = dp(c, 6);
        return lp;
    }

    private static TextView button(Context c, String s, int bg) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setTextColor(Color.WHITE);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bg, dp(c, 8), 0));
        t.setPadding(dp(c, 4), dp(c, 7), dp(c, 4), dp(c, 7));
        return t;
    }

    private static GradientDrawable round(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        if (stroke != 0) d.setStroke(dp(null, 1), stroke);
        return d;
    }

    private static int dp(Context c, int v) {
        float d = c == null ? 2.75f : c.getResources().getDisplayMetrics().density;
        float r = v * d;
        return r < 1 ? 1 : (int) r;
    }
}
