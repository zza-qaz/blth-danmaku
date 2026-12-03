package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import android.os.Bundle;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XposedBridge;

/**
 * 运行面板：优先做成系统悬浮窗（SYSTEM_ALERT_WINDOW），
 * 没权限时退回到附着在直播间窗口里。
 * 面板带按钮：暂停/继续、停止、清空今日、最小化、关闭。
 */
public final class LogOverlay {

    private static final Object LOCK = new Object();
    private static final List<String> LINES = new ArrayList<String>();
    private static final int MAX_LIST = 5;

    private static Context sCtx;
    private static WindowManager sWm;
    private static View sRoot;
    private static boolean sOverlayMode = false;
    private static boolean sVisible = true;
    private static boolean sCollapsed = false;
    private static boolean sKilled = false;   // 点过「关闭」→ 本次 B站 进程内不再复活

    private static TextView tvState, tvRoom, tvProgress, tvText, tvLines;
    private static TextView btnPause;
    private static LinearLayout body;

    private LogOverlay() {
    }

    /** 仅 B站主进程调用一次 */
    public static void init(final Context ctx) {
        sCtx = ctx;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sKilled) return;
                    ConfigStore.Config cfg = ConfigStore.load(ctx);
                    if (!cfg.overlayOn) {
                        XposedBridge.log(MainHook.TAG + " 配置里悬浮窗已关闭，不显示");
                        return;
                    }
                    if (Settings.canDrawOverlays(ctx)) {
                        showSystemWindow(ctx);
                    } else {
                        XposedBridge.log(MainHook.TAG + " 系统悬浮窗无权限，退回到直播间窗口内");
                    }
                } catch (Throwable t) {
                    XposedBridge.log(MainHook.TAG + " 悬浮窗初始化失败: " + t);
                }
            }
        });
    }

    private static int sSelfOff = -1;
    private static boolean sSelfCheckStarted = false;

    /** 悬浮窗自己也盯配置：App 关了开关，面板一定消失（不依赖任务线程） */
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

    /** 进直播间时调用：系统窗已显示则忽略，否则回退到窗口内 */
    public static void attach(final Activity act) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sKilled) return;
                    if (!ConfigStore.load(act).overlayOn) return;
                    if (sOverlayMode) {
                        if (sRoot != null) sRoot.setVisibility(View.VISIBLE);
                        return;
                    }
                    if (sRoot != null) {
                        try {
                            ((ViewGroup) sRoot.getParent()).removeView(sRoot);
                        } catch (Throwable ignore) {
                        }
                        sRoot = null;
                    }
                    View panel = buildPanel(act);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            Math.min(dp(act, 320), (int) (act.getResources().getDisplayMetrics().widthPixels * 0.86f)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.leftMargin = dp(act, 8);
                    lp.topMargin = dp(act, 110);
                    lp.gravity = Gravity.TOP | Gravity.LEFT;
                    ((ViewGroup) act.getWindow().getDecorView()).addView(panel, lp);
                    sRoot = panel;
                    refresh();
                } catch (Throwable t) {
                    XposedBridge.log(MainHook.TAG + " 面板挂载失败: " + t);
                }
            }
        });
    }

    private static void showSystemWindow(Context ctx) {
        sWm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        View panel = buildPanel(ctx);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                Math.min(dp(ctx, 320), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.86f)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(ctx, 8);
        lp.y = dp(ctx, 110);
        sWm.addView(panel, lp);
        sRoot = panel;
        sOverlayMode = true;
        XposedBridge.log(MainHook.TAG + " 系统悬浮窗已显示");
        startSelfCheck(ctx);
    }

    /** ===== 面板 UI ===== */
    private static View buildPanel(Context ctx) {
        FrameLayout shell = new FrameLayout(ctx);
        shell.setBackground(round(0xF2141A21, dp(ctx, 14), 0xFF2C3644));

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 10));

        // ---- 标题栏：状态 + 最小化 + 关闭 ----
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        tvState = small(ctx, "● 运行中", 11, 0xFF34D399, true);
        tvState.setSingleLine(true);
        head.addView(tvState, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView min = iconBtn(ctx, "▾");
        min.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sCollapsed = !sCollapsed;
                if (body != null) body.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);
                min.setText(sCollapsed ? "▸" : "▾");
            }
        });
        head.addView(min);

        TextView close = iconBtn(ctx, "✕");
        close.setTextColor(0xFFFF6B6B);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                dp(ctx, 30), dp(ctx, 30));
        close.setLayoutParams(clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(v.getContext());
            }
        });
        head.addView(close);

        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- 可折叠主体 ----
        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(ctx, 7), 0, 0);

        tvRoom = line(ctx, "房间：-", 11, 0xFFE8ECF1);
        tvRoom.setMaxLines(2);
        body.addView(tvRoom);
        tvProgress = line(ctx, "进度：-", 10, 0xFF9AA6B2);
        body.addView(tvProgress);
        tvText = line(ctx, "正在发：-", 10, 0xFF60A5FA);
        tvText.setMaxLines(2);
        body.addView(tvText);

        View div = new View(ctx);
        div.setBackgroundColor(0x22FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        dlp.topMargin = dp(ctx, 7);
        dlp.bottomMargin = dp(ctx, 5);
        body.addView(div, dlp);

        tvLines = line(ctx, "", 9, 0xFF8B96A5);
        tvLines.setMaxLines(5);
        tvLines.setEllipsize(android.text.TextUtils.TruncateAt.END);
        body.addView(tvLines);

        // ---- 按钮两行两列 ----
        btnPause = button(ctx, "暂停", 0xFF22303F);
        btnPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean paused = DanmakuTask.togglePause();
                tvState.setText(paused ? "● 已暂停" : "● 运行中");
                tvState.setTextColor(paused ? 0xFFFBBF24 : 0xFF34D399);
                btnPause.setText(paused ? "继续" : "暂停");
            }
        });

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(ctx, 8);
        row1.setLayoutParams(rlp);
        row1.addView(btnPause, weightLp(ctx));

        TextView stop = button(ctx, "停止", 0xFF3F2A2A);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.stopTask();
                tvState.setText("● 已停止");
                tvState.setTextColor(0xFFFF6B6B);
            }
        });
        row1.addView(stop, weightLp2(ctx, true));
        body.addView(row1);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setLayoutParams(rlp);

        TextView clear = button(ctx, "清空日志", 0xFF22303F);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.clearDone();
                LINES.clear();
                refresh();
            }
        });
        row2.addView(clear, weightLp(ctx));

        TextView shut = button(ctx, "关闭", 0xFF6B1F1F);
        shut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(v.getContext());
            }
        });
        row2.addView(shut, weightLp2(ctx, true));
        body.addView(row2);

        root.addView(body);
        shell.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 右下角缩放把手：拖动改面板宽高
        View grip = new View(ctx);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0x66FFFFFF);
        gb.setCornerRadius(dp(ctx, 4));
        grip.setBackground(gb);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(ctx, 16), dp(ctx, 16),
                Gravity.BOTTOM | Gravity.END);
        glp.rightMargin = dp(ctx, 6);
        glp.bottomMargin = dp(ctx, 6);
        grip.setOnTouchListener(new View.OnTouchListener() {
            private int startW, startH;
            private float downX, downY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                View panel = sRoot;
                if (panel == null || panel.getLayoutParams() == null) return false;
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startW = panel.getWidth();
                        startH = panel.getHeight();
                        downX = e.getRawX();
                        downY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int w = Math.max(dp(null, 200), startW + (int) (e.getRawX() - downX));
                        int h = Math.max(dp(null, 120), startH + (int) (e.getRawY() - downY));
                        try {
                            if (sOverlayMode && sWm != null) {
                                WindowManager.LayoutParams lp =
                                        (WindowManager.LayoutParams) panel.getLayoutParams();
                                lp.width = w;
                                lp.height = h;
                                sWm.updateViewLayout(panel, lp);
                            } else if (panel.getLayoutParams() instanceof ViewGroup.LayoutParams) {
                                ViewGroup.LayoutParams lp = panel.getLayoutParams();
                                lp.width = w;
                                lp.height = h;
                                panel.setLayoutParams(lp);
                            }
                        } catch (Throwable ignore) {
                        }
                        return true;
                }
                return false;
            }
        });
        shell.addView(grip, glp);

        head.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (sOverlayMode && sWm != null && sRoot != null) {
                    WindowManager.LayoutParams lp =
                            (WindowManager.LayoutParams) sRoot.getLayoutParams();
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            startX = lp.x;
                            startY = lp.y;
                            touchX = e.getRawX();
                            touchY = e.getRawY();
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx = e.getRawX() - touchX;
                            float dy = e.getRawY() - touchY;
                            if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return false;
                            lp.x = startX + (int) dx;
                            lp.y = startY + (int) dy;
                            try {
                                sWm.updateViewLayout(sRoot, lp);
                            } catch (Throwable ignore) {
                            }
                            return true;
                    }
                }
                return false;
            }
        });

        return shell;
    }

    /** ===== 对外：日志与进度 ===== */
    public static void log(String msg) {
        XposedBridge.log(msg);
        // 同步一份到 App 进程的日志文件，App 里可直接导出，不用去 LSPosed 翻
        final String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(new Date()) + "  " + msg;
        final Context c = sCtx;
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
            LINES.add(msg);
            while (LINES.size() > MAX_LIST) LINES.remove(0);
        }
        refresh();
    }

    /** 清空面板里的历史记录 */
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

    public static void setRoom(long room, String label, int total) {
        final String s = "房间：" + room + (label == null ? "" : " · " + label)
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
                tvLines.setText(sb.toString());
            }
        });
    }

    /** 悬浮窗点「关闭」：先立刻摘掉窗口，再后台写关闭配置（不卡主线程） */
    public static void shutdown(final Context ctx) {
        sKilled = true;
        DanmakuTask.stopTask();
        destroyPanel();
        new Thread(new Runnable() {
            @Override
            public void run() {
                // 只发「本次关闭」信号，绝不改用户的任何配置
                try {
                    ConfigStore.Config c = ConfigStore.load(ctx);
                    c.offSeq = c.offSeq + 1;
                    ConfigStore.writeJson(ctx, c.toJson());
                } catch (Throwable ignored) {
                }
            }
        }, "blth-shutdown").start();
    }

    /** 收到开启指令：把面板重新挂回来 */
    public static void revive(final Context ctx) {
        sKilled = false;
        sVisible = true;
        sSelfCheckStarted = false;
        sSelfOff = -1;
        post(new Runnable() {
            @Override
            public void run() {
                if (sRoot != null) return;
                init(ctx);
            }
        });
    }

    /** 真正把悬浮窗从 WindowManager 上摘掉（不是隐藏），必须在主线程 */
    public static void destroyPanel() {
        sKilled = true;
        sVisible = false;
        post(new Runnable() {
            @Override
            public void run() {
                View v = sRoot;
                sRoot = null;
                if (v == null) return;
                try {
                    if (sWm != null) sWm.removeViewImmediate(v);
                } catch (Throwable ignore) {
                }
                try {
                    if (v.getParent() instanceof ViewGroup) {
                        ((ViewGroup) v.getParent()).removeView(v);
                    }
                } catch (Throwable ignore) {
                }
                tvState = null;
                tvRoom = null;
                tvProgress = null;
                tvText = null;
                tvLines = null;
                btnPause = null;
                body = null;
            }
        });
        sOverlayMode = false;
    }

    private static void post(Runnable r) {
        new Handler(Looper.getMainLooper()).post(r);
    }

    /** ===== 对外：日志与进度 ===== */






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
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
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

    private static LinearLayout.LayoutParams weightLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(c, 6);
        return lp;
    }

    private static LinearLayout.LayoutParams weightLp2(Context c, boolean last) {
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
        return (int) (v * d);
    }
}
