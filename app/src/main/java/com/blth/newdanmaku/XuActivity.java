package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 徐静雨模式专属页：从主界面右上角进入，右上角「返回」回到普通模式。
 * 只发 21669525 一个房、每秒一条，内容按所选方式生成。
 */
public class XuActivity extends Activity {

    private static final long ROOM = 21669525L;

    private int accent = 0xFF3B82F6;
    private int bgColor = 0xFF0E1116;

    private String mode = "seq";
    private TextView tvMode1, tvMode2, tvMode3, tvState, tvStat;
    private TextView tvGap1, tvGap2, tvGap3;
    private long gapMs = 2000L;
    private android.os.Handler ticker;
    private EditText etCustom;

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (ticker != null) ticker.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ConfigStore.Config c = ConfigStore.load(this);
        accent = c.accentColor;
        bgColor = c.bgColor;
        mode = c.oneClickMode;
        gapMs = c.oneIntervalMs > 0 ? c.oneIntervalMs : 2000L;

        getWindow().setStatusBarColor(bgColor);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bgColor);

        ScrollView sc = new ScrollView(this);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(56), dp(14), dp(20));
        sc.addView(page);

        // ---- 顶部标题 + 返回 ----
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(0, 0, 0, dp(10));
        TextView title = text("徐静雨模式", 20, 0xFFE8ECF1, true);
        head.addView(title);
        head.addView(text("只发 21669525 这一个房 · 每秒一条", 11, 0xFF8B96A5, false));
        page.addView(head);

        // ---- 房间卡 ----
        LinearLayout cardA = card();
        cardA.addView(label("直播间"));
        cardA.addView(text("bilibili.com/blth/21669525", 11, 0xFF8B96A5, false));
        Button open = solid("打开 B站 直播间");
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRoom();
            }
        });
        cardA.addView(open);
        page.addView(cardA);

        // ---- 内容卡 ----
        LinearLayout cardB = card();
        cardB.addView(label("发送内容"));
        cardB.addView(text("每秒一条，内容按下面方式生成", 11, 0xFF8B96A5, false));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(8), 0, dp(8));
        tvMode1 = chip("1 2 3 递增");
        tvMode2 = chip("当前时间");
        tvMode3 = chip("自定义");
        chips.addView(tvMode1, weight());
        chips.addView(tvMode2, weight());
        chips.addView(tvMode3, weight());
        cardB.addView(chips);

        etCustom = new EditText(this);
        etCustom.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        etCustom.setTextColor(0xFFE8ECF1);
        etCustom.setHintTextColor(0xFF6B7684);
        etCustom.setHint("自定义内容（每条都发这个）");
        etCustom.setBackground(box(0xFF11161C, dp(8)));
        etCustom.setPadding(dp(10), dp(8), dp(10), dp(8));
        etCustom.setText(c.oneClickCustom);
        cardB.addView(etCustom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(cardB);

        // ---- 控制卡 ----
        LinearLayout cardC = card();
        tvState = text(c.oneClick ? "状态：发送中" : "状态：未开启", 12,
                c.oneClick ? 0xFF22C55E : 0xFF8B96A5, true);
        cardC.addView(tvState);
        tvStat = text("已发 0 条", 11, 0xFF8B96A5, false);
        tvStat.setPadding(0, dp(4), 0, dp(6));
        cardC.addView(tvStat);

        cardC.addView(text("发送间隔（B站 对同一房间有频率限制，1 秒容易被拦）", 11, 0xFF8B96A5, false));
        LinearLayout gaps = new LinearLayout(this);
        gaps.setOrientation(LinearLayout.HORIZONTAL);
        gaps.setPadding(0, dp(8), 0, dp(4));
        tvGap1 = chip("1 秒");
        tvGap2 = chip("2 秒");
        tvGap3 = chip("3 秒");
        gaps.addView(tvGap1, weight());
        gaps.addView(tvGap2, weight());
        gaps.addView(tvGap3, weight());
        cardC.addView(gaps);

        Button start = solid("开始 · 连续发送");
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startXu();
            }
        });
        cardC.addView(start);
        TextView stop = ghost("停止");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopXu();
            }
        });
        cardC.addView(stop);
        page.addView(cardC);

        // ---- 右上角：返回普通模式 ----
        TextView back = text("返回普通模式", 12, 0xFFE8ECF1, false);
        back.setPadding(dp(12), dp(7), dp(12), dp(7));
        back.setBackground(box(0xFF1E2733, dp(12)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        blp.topMargin = dp(18);
        blp.rightMargin = dp(14);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitToNormal();
            }
        });
        root.addView(back, blp);

        tvMode1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mode = "seq";
                syncChips();
            }
        });
        tvMode2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mode = "time";
                syncChips();
            }
        });
        tvMode3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mode = "custom";
                syncChips();
            }
        });

        tvGap1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 1000L;
                syncChips();
            }
        });
        tvGap2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 2000L;
                syncChips();
            }
        });
        tvGap3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 3000L;
                syncChips();
            }
        });

        syncChips();
        setContentView(root);

        ticker = new android.os.Handler();
        ticker.post(new Runnable() {
            @Override
            public void run() {
                refreshStat();
                ticker.postDelayed(this, 1500L);
            }
        });
    }

    private void startXu() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.enabled = true;
        cfg.oneClick = true;
        cfg.oneClickRoom = ROOM;
        cfg.oneClickMode = mode;
        cfg.oneIntervalMs = gapMs;
        if (etCustom != null) {
            String t = etCustom.getText().toString().trim();
            cfg.oneClickCustom = t.length() == 0 ? "来了" : t;
        }
        cfg.onSeq = cfg.onSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        if (tvState != null) {
            tvState.setText("状态：发送中");
            tvState.setTextColor(0xFF22C55E);
        }
        if (!alive()) {
            toast("模块没启动：先在 LSPosed 里勾选 B站，然后重启 B站");
            return;
        }
        openRoom();
    }

    private void stopXu() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.oneClick = false;
        cfg.enabled = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        if (tvState != null) {
            tvState.setText("状态：未开启");
            tvState.setTextColor(0xFF8B96A5);
        }
    }

    /** 右上角返回：退出徐静雨档位，回到普通模式 */
    private void exitToNormal() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.oneClick = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        startActivity(new Intent(this, ConfigActivity.class));
        finish();
    }

    private boolean alive() {
        long ts = getSharedPreferences("blth_alive", MODE_PRIVATE).getLong("ts", 0L);
        return System.currentTimeMillis() - ts < 180000L;
    }

    private void openRoom() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://live/21669525"));
            i.setPackage("tv.danmaku.bili");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://live.bilibili.com/21669525")));
            } catch (Throwable t2) {
                toast("打不开 B站，确认已安装");
            }
        }
    }

    private void syncChips() {
        TextView[] all = {tvMode1, tvMode2, tvMode3};
        String[] keys = {"seq", "time", "custom"};
        for (int i = 0; i < all.length; i++) {
            boolean on = keys[i].equals(mode);
            all[i].setTextColor(on ? 0xFFFFFFFF : 0xFF8B96A5);
            all[i].setBackground(on
                    ? box(((accent & 0x00FFFFFF) | 0xEE000000), dp(10))
                    : box(0xFF11161C, dp(10)));
        }
        if (etCustom != null) {
            etCustom.setVisibility("custom".equals(mode) ? View.VISIBLE : View.GONE);
        }
        TextView[] gs = {tvGap1, tvGap2, tvGap3};
        long[] vals = {1000L, 2000L, 3000L};
        for (int i = 0; i < gs.length; i++) {
            if (gs[i] == null) continue;
            boolean on = vals[i] == gapMs;
            gs[i].setTextColor(on ? 0xFFFFFFFF : 0xFF8B96A5);
            gs[i].setBackground(on
                    ? box(((accent & 0x00FFFFFF) | 0xEE000000), dp(10))
                    : box(0xFF11161C, dp(10)));
        }
    }

    /** 显示模块回报的实时条数与错误码 */
    private void refreshStat() {
        if (tvStat == null) return;
        android.content.SharedPreferences sp = getSharedPreferences("blth_stat", MODE_PRIVATE);
        int n = sp.getInt("n", 0);
        int code = sp.getInt("code", 0);
        long ts = sp.getLong("ts", 0L);
        String txt = sp.getString("text", "");
        if (ts == 0) {
            tvStat.setText("已发 0 条（还没有回报，先确认模块已启动）");
            tvStat.setTextColor(0xFF8B96A5);
            return;
        }
        String tail = code == 0 ? "成功" : ("失败 code=" + code);
        tvStat.setText("已发 " + n + " 条 · 最近：" + txt + " · " + tail);
        tvStat.setTextColor(code == 0 ? 0xFF22C55E : 0xFFF87171);
    }

    // ===== 控件 =====
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(box(0xEE161D25, dp(16)));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView chip(String s) {
        TextView t = text(s, 12, 0xFF8B96A5, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(9), dp(6), dp(9));
        return t;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        return lp;
    }

    private Button solid(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(box(((accent & 0x00FFFFFF) | 0xEE000000), dp(12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView ghost(String s) {
        TextView t = text(s, 13, 0xFFFF6B6B, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(10), 0, dp(10));
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 15, 0xFFE8ECF1, true);
        t.setPadding(0, 0, 0, dp(4));
        return t;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
