package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 徐静雨模式：独立配置页。
 * 进来就切到这个模式（普通模式停、这里开）；界面结构与主界面一致，
 * 顶部总开关控制本模式启停；右上角可返回普通模式。
 */
public class XuActivity extends Activity {

    private static final long ROOM = 21669525L;

    private final int accent = 0xFF8B5CF6;
    private int bgColor = 0xFF0E1116;

    private String mode = "seq";
    private long gapMs = 2000L;
    private boolean syncing = false;
    private boolean running = false;

    private TextView tvMode1, tvMode2, tvMode3, tvState, tvStat;
    private TextView tvGap1, tvGap2, tvGap3;
    private Button btnStart;
    private Switch swPower;
    private final java.util.List<EditText> customEdits = new java.util.ArrayList<EditText>();
    private LinearLayout customRows;
    private LinearLayout customBox;
    private Handler ticker;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ConfigStore.Config c = ConfigStore.load(this);
        bgColor = c.bgColor;
        mode = c.oneClickMode;
        gapMs = c.oneIntervalMs > 0 ? c.oneIntervalMs : 2000L;
        // 只读取当前状态，不自动开始发送：想发必须自己拨开关/点开始
        running = c.enabled && c.oneClick;

        getWindow().setStatusBarColor(bgColor);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bgColor);

        ScrollView sc = new ScrollView(this);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(58), dp(14), dp(20));
        sc.addView(page);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(0, 0, 0, dp(12));
        head.addView(text("徐静雨 模式", 22, 0xFFE8ECF1, true));
        head.addView(text("只发 21669525 · 内容按下面方式生成 · 开关控制启停", 11, 0xFF8B96A5, false));
        page.addView(head);

        LinearLayout cardTop = card();
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text("徐静雨 · 连续发送", 14, 0xFFE8ECF1, true));
        tvState = text("未开启", 11, 0xFF8B96A5, false);
        texts.addView(tvState);
        topRow.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        swPower = new Switch(this);
        swPower.setChecked(running);
        swPower.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton btn, boolean on) {
                if (syncing) return;
                if (on) {
                    startXu();
                } else {
                    stopXu();
                }
            }
        });
        topRow.addView(swPower);
        cardTop.addView(topRow);
        TextView tip = text("关掉开关 = 停止发送；按返回键只是离开本页，不会停", 11, 0xFF6B7684, false);
        tip.setPadding(0, dp(6), 0, 0);
        cardTop.addView(tip);
        page.addView(cardTop);

        LinearLayout cardA = card();
        cardA.addView(label("直播间"));
        cardA.addView(text("房间 21669525", 11, 0xFF8B96A5, false));
        Button open = solid("打开 B站 直播间");
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRoom();
            }
        });
        cardA.addView(open);

        LinearLayout cardB = card();
        cardB.addView(label("发送内容"));
        cardB.addView(text("每条内容按下面方式生成", 11, 0xFF8B96A5, false));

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

        customBox = new LinearLayout(this);
        customBox.setOrientation(LinearLayout.VERTICAL);
        customRows = new LinearLayout(this);
        customRows.setOrientation(LinearLayout.VERTICAL);
        customBox.addView(customRows);

        java.util.List<String> initList = c.oneClickCustoms;
        if (initList == null || initList.isEmpty()) {
            initList = new java.util.ArrayList<String>();
            if (c.oneClickCustom != null && c.oneClickCustom.trim().length() > 0)
                initList.add(c.oneClickCustom.trim());
        }
        if (initList.isEmpty()) initList.add("");
        for (String t : initList) addCustomRow(t);

        Button addBtn = solid("＋ 加一条");
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addCustomRow("");
            }
        });
        customBox.addView(addBtn);
        cardB.addView(customBox);
        page.addView(cardB);

        LinearLayout cardC = card();
        cardC.addView(label("发送节奏"));
        cardC.addView(text("B站 对同一房间有频率限制，间隔太短会被拦", 11, 0xFF8B96A5, false));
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
        page.addView(cardC);
        page.addView(cardA);

        LinearLayout cardD = card();
        cardD.addView(label("发送情况"));
        tvStat = text("已发 0 条", 12, 0xFF8B96A5, false);
        cardD.addView(tvStat);
        btnStart = solid("开始发送");
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (running) {
                    stopXu();
                } else {
                    startXu();
                }
            }
        });
        cardD.addView(btnStart);
        page.addView(cardD);

        Button save = solid("保存配置");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                persistSettings();
                toast("已保存，改完立即生效");
            }
        });
        page.addView(save);

        TextView back = text("普通模式 ›", 12, 0xFFE8ECF1, true);
        back.setPadding(dp(14), dp(8), dp(14), dp(8));
        back.setBackground(box(0xFF1E2733, dp(20)));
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
                applyNow();
            }
        });
        tvMode2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mode = "time";
                syncChips();
                applyNow();
            }
        });
        tvMode3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mode = "custom";
                syncChips();
                applyNow();
            }
        });
        tvGap1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 1000L;
                syncChips();
                applyNow();
            }
        });
        tvGap2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 2000L;
                syncChips();
                applyNow();
            }
        });
        tvGap3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gapMs = 3000L;
                syncChips();
                applyNow();
            }
        });

        syncChips();
        setContentView(root);

        ticker = new Handler();
        ticker.post(new Runnable() {
            @Override
            public void run() {
                refreshStat();
                ticker.postDelayed(this, 1500L);
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        persistSettings();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (ticker != null) ticker.removeCallbacksAndMessages(null);
    }

    /** 收集界面多条自定义文案，写入配置；第一条回填旧字段兼容 */
    private void applyCustoms(ConfigStore.Config cfg) {
        cfg.oneClickCustoms.clear();
        if (customEdits != null) {
            for (EditText e : customEdits) {
                String s = e.getText().toString().trim();
                if (s.length() > 0 && s.length() <= 30) cfg.oneClickCustoms.add(s);
            }
        }
        if (cfg.oneClickCustoms.isEmpty()) cfg.oneClickCustoms.add("来了");
        cfg.oneClickCustom = cfg.oneClickCustoms.get(0);
    }

    /** 只持久化档位设置（模式 / 间隔 / 自定义文案），不动开关与序号 */
    private void persistSettings() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.oneClickMode = mode;
        cfg.oneIntervalMs = gapMs;
        applyCustoms(cfg);
        ConfigStore.writeJson(this, cfg.toJson());
    }

    private void startXu() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        // 自定义模式至少要有一条有效文案，否则不启动，把开关弹回去
        cfg.oneClickMode = mode;
        cfg.oneIntervalMs = gapMs;
        applyCustoms(cfg);
        if ("custom".equals(mode)) {
            int valid = 0;
            for (EditText e : customEdits) {
                String s = e.getText().toString().trim();
                if (s.length() > 0 && s.length() <= 30) valid++;
            }
            if (valid == 0) {
                toast("自定义里先填至少一条弹幕内容");
                syncSwitch(false);
                return;
            }
        }
        cfg.enabled = true;
        cfg.oneClick = true;
        cfg.oneClickRoom = ROOM;
        cfg.onSeq = cfg.onSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        running = true;
        syncSwitch(true);
        if (tvState != null) {
            tvState.setText("启动中…");
            tvState.setTextColor(0xFFFBBF24);
        }
        if (!alive()) toast("模块没启动：先在 LSPosed 里勾选 B站，然后重启 B站");
    }

    private void syncSwitch(boolean on) {
        syncing = true;
        if (swPower != null) swPower.setChecked(on);
        syncing = false;
    }

    private void stopXu() {
        persistSettings();
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.oneClick = false;
        cfg.enabled = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        running = false;
        syncSwitch(false);
        if (tvState != null) {
            tvState.setText("已停止");
            tvState.setTextColor(0xFF8B96A5);
        }
    }

    /** 改内容/间隔：没在跑就只保存；正在跑就按新设置重开一次 */
    private void applyNow() {
        persistSettings();
        if (running) {
            ConfigStore.Config cfg = ConfigStore.load(this);
            cfg.onSeq = cfg.onSeq + 1;
            ConfigStore.writeJson(this, cfg.toJson());
            if ("custom".equals(mode)) {
                boolean ok = false;
                for (EditText e : customEdits) {
                    String s = e.getText().toString().trim();
                    if (s.length() > 0 && s.length() <= 30) ok = true;
                }
                if (!ok) {
                    // 自定义清空后无法继续：自动停止，避免拿默认“来了”继续刷
                    stopXu();
                    toast("自定义已清空，已停止发送");
                }
            }
        }
    }

    private void exitToNormal() {
        persistSettings();
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.oneClick = false;
        cfg.enabled = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        running = false;
        toast("已退出徐静雨模式");
        finish();
    }

    @Override
    public void onBackPressed() {
        persistSettings();
        if (running) {
            toast("徐静雨模式还在发送，要停请先把开关关掉");
        }
        super.onBackPressed();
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

    private void addCustomRow(String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        final TextView idx = text(String.valueOf(customEdits.size() + 1), 11, 0xFF8B96A5, false);
        idx.setWidth(dp(22));
        row.addView(idx);

        EditText et = new EditText(this);
        et.setText(value);
        et.setHint("第 " + (customEdits.size() + 1) + " 条弹幕");
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setTextColor(0xFFE8ECF1);
        et.setHintTextColor(0xFF6B7684);
        et.setBackground(box(0xFF11161C, dp(8)));
        et.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView del = text("✕", 13, 0xFFEF4444, false);
        del.setPadding(dp(10), dp(6), dp(4), dp(6));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                customRows.removeView(row);
                customEdits.remove(et);
                renumberCustom();
            }
        });
        row.addView(del);

        customEdits.add(et);
        customRows.addView(row);
        renumberCustom();
    }

    private void renumberCustom() {
        for (int i = 0; i < customRows.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) customRows.getChildAt(i);
            ((TextView) row.getChildAt(0)).setText(String.valueOf(i + 1));
        }
    }

    private void syncChips() {
        TextView[] all = {tvMode1, tvMode2, tvMode3};
        String[] keys = {"seq", "time", "custom"};
        for (int i = 0; i < all.length; i++) {
            boolean on = keys[i].equals(mode);
            all[i].setTextColor(on ? 0xFFFFFFFF : 0xFF8B96A5);
            all[i].setBackground(on ? box(accent, dp(10)) : box(0xFF11161C, dp(10)));
        }
        if (customBox != null) {
            customBox.setVisibility("custom".equals(mode) ? View.VISIBLE : View.GONE);
        }
        TextView[] gs = {tvGap1, tvGap2, tvGap3};
        long[] vals = {1000L, 2000L, 3000L};
        for (int i = 0; i < gs.length; i++) {
            boolean on = vals[i] == gapMs;
            gs[i].setTextColor(on ? 0xFFFFFFFF : 0xFF8B96A5);
            gs[i].setBackground(on ? box(accent, dp(10)) : box(0xFF11161C, dp(10)));
        }
    }

    private void refreshStat() {
        // 实时同步真实运行状态（可能是在主界面/悬浮窗停掉的）
        ConfigStore.Config live = ConfigStore.load(this);
        boolean run = live.enabled && live.oneClick;
        if (run != running) {
            running = run;
            syncSwitch(run);
        }
        if (tvState != null) {
            if (!running) {
                tvState.setText("未开启");
                tvState.setTextColor(0xFF8B96A5);
            } else if (alive()) {
                tvState.setText("运行中");
                tvState.setTextColor(0xFF22C55E);
            } else {
                tvState.setText("等待 B站 启动");
                tvState.setTextColor(0xFFFBBF24);
            }
        }
        if (btnStart != null) {
            btnStart.setText(running ? "停止发送" : "开始发送");
            btnStart.setBackground(box(running ? 0xFF3A1D22 : accent, dp(12)));
        }
        if (tvStat == null) return;
        android.content.SharedPreferences sp = getSharedPreferences("blth_stat", MODE_PRIVATE);
        int n = sp.getInt("n", 0);
        int code = sp.getInt("code", 0);
        long ts = sp.getLong("ts", 0L);
        String txt = sp.getString("text", "");
        if (ts == 0) {
            tvStat.setText("已发 0 条（模块还没回报，先确认 B站 已重启）");
            tvStat.setTextColor(0xFF8B96A5);
            return;
        }
        tvStat.setText("已发 " + n + " 条 · 最近：" + txt
                + " · " + (code == 0 ? "成功" : ("失败 code=" + code)));
        tvStat.setTextColor(code == 0 ? 0xFF22C55E : 0xFFF87171);
    }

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
        b.setBackground(box(accent, dp(12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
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
