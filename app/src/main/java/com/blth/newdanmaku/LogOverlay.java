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

import java.util.ArrayList;
import java.util.List;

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
                            dp(act, 250), ViewGroup.LayoutParams.WRAP_CONTENT);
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
                dp(ctx, 250), WindowManager.LayoutParams.WRAP_CONTENT,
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
    }

    /** ===== 面板 UI ===== */
    private static View buildPanel(Context ctx) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(round(0xE6101418, dp(ctx, 12), 0xFF2A3340));
        root.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        tvState = small(ctx, "● 运行中", 10, 0xFF34D399, true);
        head.addView(tvState, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView min = small(ctx, "▾", 12, 0xFF8B96A5, false);
        min.setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0);
        min.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sCollapsed = !sCollapsed;
                if (body != null) body.setVisibility(sCollapsed ? View.GONE : View.VISIBLE);
                min.setText(sCollapsed ? "▸" : "▾");
            }
        });
        head.addView(min);

        TextView close = small(ctx, "✕", 12, 0xFFFF6B6B, false);
        close.setPadding(dp(ctx, 4), 0, dp(ctx, 2), 0);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(v.getContext());
            }
        });
        head.addView(close);

        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(ctx, 6), 0, 0);

        tvRoom = small(ctx, "房间：-", 10, 0xFFE8ECF1, false);
        body.addView(tvRoom);
        tvProgress = small(ctx, "进度：-", 10, 0xFF8B96A5, false);
        body.addView(tvProgress);
        tvText = small(ctx, "正在发：-", 10, 0xFF60A5FA, false);
        body.addView(tvText);

        tvLines = small(ctx, "", 9, 0xFF8B96A5, false);
        tvLines.setPadding(0, dp(ctx, 4), 0, 0);
        tvLines.setMaxLines(MAX_LIST);
        body.addView(tvLines);

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(0, dp(ctx, 8), 0, 0);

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
        btns.addView(btnPause);

        TextView stop = button(ctx, "停止", 0xFF3F2A2A);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.stopTask();
                tvState.setText("● 已停止");
                tvState.setTextColor(0xFFFF6B6B);
            }
        });
        btns.addView(stop);

        TextView clear = button(ctx, "清空记录", 0xFF22303F);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DanmakuTask.clearDone();
            }
        });
        btns.addView(clear);

        TextView shut = button(ctx, "关闭", 0xFF6B1F1F);
        shut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shutdown(v.getContext());
            }
        });
        btns.addView(shut);

        body.addView(btns);
        root.addView(body);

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
                            lp.x = startX + (int) (e.getRawX() - touchX);
                            lp.y = startY + (int) (e.getRawY() - touchY);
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

        return root;
    }

    /** ===== 对外：日志与进度 ===== */
    public static void log(String msg) {
        XposedBridge.log(msg);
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
                + "（" + total + "条/房）";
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
                if (tvProgress != null) tvProgress.setText("进度：" + done + "/" + total);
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

    /** 悬浮窗点「关闭」：停发送 + 写关闭配置 + 窗口直接消失 */
    public static void shutdown(final Context ctx) {
        sKilled = true;
        DanmakuTask.stopTask();
        post(new Runnable() {
            @Override
            public void run() {
                try {
                    ConfigStore.Config c = ConfigStore.load(ctx);
                    c.enabled = false;
                    c.overlayOn = false;
                    c.finalEnabled = false;
                    c.oneClick = false;
                    c.offSeq = c.offSeq + 1;
                    ConfigStore.writeJson(ctx, c.toJson());
                } catch (Throwable ignored) {
                }
                destroyPanel();
            }
        });
    }

    /** 真正把悬浮窗从 WindowManager 上摘掉（不是隐藏） */
    public static void destroyPanel() {
        sKilled = true;
        post(new Runnable() {
            @Override
            public void run() {
                if (sRoot == null) {
                    sVisible = false;
                    return;
                }
                try {
                    if (sRoot.getParent() != null) {
                        ((ViewGroup) sRoot.getParent()).removeView(sRoot);
                    } else if (sOverlayMode && sWm != null) {
                        sWm.removeViewImmediate(sRoot);
                    }
                } catch (Throwable ignore) {
                }
                sRoot = null;
                tvState = null;
                tvRoom = null;
                tvProgress = null;
                tvText = null;
                tvLines = null;
                btnPause = null;
                body = null;
            }
        });
        sVisible = false;
        sOverlayMode = false;
    }")

    private static void post(Runnable r) {
        new Handler(Looper.getMainLooper()).post(r);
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

    private static TextView button(Context c, String s, int bg) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bg, dp(c, 6), 0));
        t.setPadding(dp(c, 8), dp(c, 5), dp(c, 8), dp(c, 5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(c, 6);
        t.setLayoutParams(lp);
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
