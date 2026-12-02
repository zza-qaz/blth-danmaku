package com.blth.newdanmaku;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import de.robv.android.xposed.XposedBridge;

public final class LogOverlay {

    private static final int MAX_LINES = 6;
    private static final Object LOCK = new Object();
    private static final StringBuilder BUF = new StringBuilder();

    private static TextView sView;
    private static Activity sAct;
    private static boolean sVisible = true;

    private LogOverlay() {
    }

    public static void log(String msg) {
        XposedBridge.log(msg);
        if (!keyInfo(msg)) return;
        append(msg);
    }

    private static boolean keyInfo(String msg) {
        if (msg == null) return false;
        if (msg.startsWith("NET ") || msg.startsWith("HDR ") || msg.startsWith("BODY ")
                || msg.startsWith("ST ")) return false;
        if (msg.contains("注入成功") || msg.contains("悬浮日志已挂载")
                || msg.contains("直播间已接管") || msg.contains("ACT 进入")
                || msg.contains("MedalProbe") || msg.contains("UiProbe")
                || msg.contains("NetworkProbe")) return false;
        return msg.contains("房间") || msg.contains("全量") || msg.contains("补发")
                || msg.contains("常驻") || msg.contains("第一轮")
                || msg.contains("已发") || msg.contains("已清空");
    }

    private static void append(String msg) {
        String t = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        synchronized (LOCK) {
            BUF.append(t).append(' ').append(msg).append('\n');
            if (BUF.length() > 20000) {
                BUF.delete(0, BUF.length() - 12000);
            }
        }
        refresh();
    }

    private static void refresh() {
        final TextView v = sView;
        if (v == null) return;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                String text;
                synchronized (LOCK) {
                    String[] lines = BUF.toString().split("\n");
                    int from = Math.max(0, lines.length - MAX_LINES);
                    StringBuilder sb = new StringBuilder();
                    for (int i = from; i < lines.length; i++) {
                        sb.append(lines[i]).append('\n');
                    }
                    text = sb.toString();
                }
                try {
                    v.setText(text);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    public static void attach(final Activity act) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (sView != null && sAct == act) return;

                    if (sView != null) {
                        try {
                            ((ViewGroup) sView.getParent()).removeView(sView);
                        } catch (Throwable ignore) {
                        }
                        sView = null;
                    }

                    TextView tv = new TextView(act);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8);
                    tv.setTextColor(Color.WHITE);
                    tv.setBackgroundColor(0x99000000);
                    tv.setPadding(10, 8, 10, 8);
                    tv.setMaxLines(MAX_LINES);
                    tv.setText("BLTH\n");
                    tv.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            sVisible = !sVisible;
                            v.setVisibility(sVisible ? View.VISIBLE : View.GONE);
                        }
                    });
                    // 长按悬浮窗：清空当天已发记录（想当天重跑就长按一下）
                    tv.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            DanmakuTask.clearDone();
                            return true;
                        }
                    });

                    float density = act.getResources().getDisplayMetrics().density;
                    int w = (int) (200 * density);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            w, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.leftMargin = (int) (8 * density);
                    lp.topMargin = (int) (110 * density);
                    lp.gravity = Gravity.TOP | Gravity.LEFT;

                    ((ViewGroup) act.getWindow().getDecorView()).addView(tv, lp);

                    sView = tv;
                    sAct = act;
                    sVisible = true;

                    XposedBridge.log(MainHook.TAG + " 悬浮日志已挂载");
                    refresh();
                } catch (Throwable t) {
                    XposedBridge.log(MainHook.TAG + " 悬浮日志失败: " + t);
                }
            }
        });
    }
}
