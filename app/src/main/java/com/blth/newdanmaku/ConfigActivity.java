package com.blth.newdanmaku;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 模块主界面：功能列表。
 * 第一期：弹幕群发（自定义文案 / 定时发送 / 条数 / 轮数）+ 房间清单手动维护。
 * 粉丝团房间的「扫码获取」在第二期接 Passport + MedalApi。
 */
public class ConfigActivity extends Activity {

    private static final int BG = 0xFF0E1116;
    private static final int CARD = 0xFF1A1F27;
    private static final int TEXT = 0xFFE8ECF1;
    private static final int SUB = 0xFF8B96A5;
    private static final int ACCENT = 0xFF3B82F6;

    private Switch swEnable, swSkipLive, swProgress, swFinal, swOverlay;
    private EditText etTexts, etPerRoom, etRounds, etInterval;
    private EditText etFinalRoom, etFinalInterval, etRooms;
    private TextView tvSummary, tvStatus, tvRoomCount;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        setContentView(buildUi());
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tvRoomCount.setText("当前房间数：" + ConfigStore.load(this).rooms.size());
    }

    /** ===== UI 构建 ===== */
    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(28));
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text("BLTH 弹幕模块", 22, TEXT, true);
        root.addView(title);
        TextView sub = text("配置保存在模块内，B站进程通过 ContentProvider 读取；改完重启B站生效", 11, SUB, false);
        sub.setPadding(0, dp(4), 0, dp(14));
        root.addView(sub);

        TextView warn = text("⚠ 仅供个人学习使用。自动化发送弹幕存在封号风险，"
                + "本模块需 LSPosed 环境才能生效，请勿扩散或用于他人账号。", 11, 0xFFFF6B6B, false);
        warn.setPadding(0, 0, 0, dp(14));
        root.addView(warn);

        // ===== 功能一：弹幕群发 =====
        LinearLayout card1 = card();
        card1.addView(text("① 弹幕群发", 16, TEXT, true));
        TextView d1 = text("打开 App 后自动遍历房间发送，参数改完点底部保存即可", 11, SUB, false);
        d1.setPadding(0, dp(4), 0, dp(10));
        card1.addView(d1);

        swEnable = addSwitch(card1, "启用自动发送");
        card1.addView(label("弹幕内容（一行一条，按顺序轮换）"));
        etTexts = input(card1, "（空则用内置10条颜文字）", true);
        etTexts.setMinLines(4);
        etTexts.setGravity(Gravity.TOP | Gravity.START);

        card1.addView(label("节奏与数量"));
        LinearLayout row1 = hrow();
        etPerRoom = numInput(row1, "每房条数");
        etRounds = numInput(row1, "轮数");
        card1.addView(row1);
        LinearLayout row2 = hrow();
        etInterval = numInput(row2, "间隔(毫秒)");
        card1.addView(row2);

        swSkipLive = addSwitch(card1, "开播中 / 状态查询失败 → 跳过该房");
        swProgress = addSwitch(card1, "当天发过的房不再重复（长按悬浮窗可清空）");
        swOverlay = addSwitch(card1, "直播间显示悬浮窗（可点收起 / 长按清空记录）");

        swFinal = addSwitch(card1, "跑完后常驻一个房间");
        LinearLayout row3 = hrow();
        etFinalRoom = numInput(row3, "常驻房号");
        etFinalInterval = numInput(row3, "常驻间隔(毫秒)");
        card1.addView(row3);

        tvSummary = text("", 11, SUB, false);
        tvSummary.setPadding(0, dp(10), 0, 0);
        card1.addView(tvSummary);
        root.addView(card1);

        // ===== 功能二：粉丝团房间 =====
        LinearLayout card2 = card();
        card2.addView(text("② 粉丝团房间", 16, TEXT, true));
        tvRoomCount = text("当前房间数：-", 11, SUB, false);
        tvRoomCount.setPadding(0, dp(4), 0, dp(10));
        card2.addView(tvRoomCount);

        Button grab = new Button(this);
        grab.setText("扫码获取粉丝团房间");
        grab.setAllCaps(false);
        grab.setBackground(round(0xFF22303F, dp(10)));
        grab.setTextColor(TEXT);
        grab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(ConfigActivity.this,
                        "扫码登录 + 自动抓取将在第二期接入，先把房间号手填进下面的框",
                        Toast.LENGTH_LONG).show();
            }
        });
        card2.addView(grab, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        card2.addView(label("房间号（逗号分隔，空则用模块内置 208 个）"));
        etRooms = input(card2, "22971736,1929354969,21669525", true);
        etRooms.setMinLines(3);
        etRooms.setGravity(Gravity.TOP | Gravity.START);
        root.addView(card2);

        // ===== 状态 =====
        LinearLayout card3 = card();
        card3.addView(text("③ 状态", 16, TEXT, true));
        tvStatus = text("", 11, SUB, false);
        tvStatus.setPadding(0, dp(6), 0, 0);
        card3.addView(tvStatus);
        root.addView(card3);

        Button save = new Button(this);
        save.setText("保存全部配置");
        save.setAllCaps(false);
        save.setTextColor(Color.WHITE);
        save.setBackground(round(ACCENT, dp(10)));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        slp.topMargin = dp(16);
        root.addView(save, slp);

        return sv;
    }

    /** ===== 读写 ===== */
    private void load() {
        ConfigStore.Config c = ConfigStore.load(this);
        swEnable.setChecked(c.enabled);
        swSkipLive.setChecked(c.skipLive);
        swProgress.setChecked(c.useProgress);
        swOverlay.setChecked(c.overlayOn);
        swFinal.setChecked(c.finalEnabled);

        StringBuilder sb = new StringBuilder();
        for (String t : c.texts) sb.append(t).append('\n');
        etTexts.setText(sb.toString().trim());

        etPerRoom.setText(String.valueOf(c.perRoom));
        etRounds.setText(String.valueOf(c.rounds));
        etInterval.setText(String.valueOf(c.intervalMs));
        etFinalRoom.setText(String.valueOf(c.finalRoom));
        etFinalInterval.setText(String.valueOf(c.finalIntervalMs));

        StringBuilder rs = new StringBuilder();
        for (Long r : c.rooms) {
            if (rs.length() > 0) rs.append(',');
            rs.append(r);
        }
        etRooms.setText(rs.toString());
        tvRoomCount.setText("当前房间数：" + c.rooms.size());
        updateSummary(c);
        tvStatus.setText("配置源：" + (ConfigStore.readJson(this) == null ? "内置默认" : "已保存")
                + " · 保存时间 " + new SimpleDateFormat("HH:mm:ss", Locale.US)
                .format(new Date()));
    }

    private void save() {
        ConfigStore.Config c = new ConfigStore.Config();
        c.enabled = swEnable.isChecked();
        c.skipLive = swSkipLive.isChecked();
        c.useProgress = swProgress.isChecked();
        c.overlayOn = swOverlay.isChecked();
        c.finalEnabled = swFinal.isChecked();

        c.texts.clear();
        for (String line : etTexts.getText().toString().split("\n")) {
            String s = line.trim();
            if (s.length() > 0 && s.length() <= 30) c.texts.add(s);
        }
        c.perRoom = intOf(etPerRoom, 10);
        c.rounds = intOf(etRounds, 1);
        c.intervalMs = longOf(etInterval, 1000L);
        c.finalRoom = longOf(etFinalRoom, 21669525L);
        c.finalIntervalMs = longOf(etFinalInterval, 60000L);

        c.rooms.clear();
        for (String part : etRooms.getText().toString().split("[,，\\s]+")) {
            String s = part.trim();
            if (s.length() == 0) continue;
            try {
                long v = Long.parseLong(s);
                if (v > 0 && !c.rooms.contains(v)) c.rooms.add(v);
            } catch (Throwable ignore) {
            }
        }

        ConfigStore.writeLocal(this, c.toJson());
        tvRoomCount.setText("当前房间数：" + c.rooms.size());
        updateSummary(c);
        tvStatus.setText("已保存 " + new SimpleDateFormat("HH:mm:ss", Locale.US)
                .format(new Date()) + " · 重启B站生效");
        Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
    }

    private void updateSummary(ConfigStore.Config c) {
        int rooms = c.rooms.isEmpty() ? 208 : c.rooms.size();
        int total = rooms * c.totalPerRoom();
        long sec = (long) total * Math.max(200L, c.intervalMs) / 1000L;
        tvSummary.setText("预计：" + rooms + " 房 × " + c.totalPerRoom() + " 条 = "
                + total + " 条，耗时约 " + (sec / 60) + " 分 " + (sec % 60) + " 秒");
    }

    /** ===== 小控件工具 ===== */
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, dp(14)));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout hrow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    private TextView label(String s) {
        TextView t = text(s, 11, SUB, false);
        t.setPadding(0, dp(12), 0, dp(6));
        return t;
    }

    private EditText input(LinearLayout parent, String hint, boolean multi) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setTextColor(TEXT);
        e.setHintTextColor(SUB);
        e.setBackground(round(0xFF11161C, dp(8)));
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        parent.addView(e, lp);
        return e;
    }

    private EditText numInput(LinearLayout row, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        e.setTextColor(TEXT);
        e.setHintTextColor(SUB);
        e.setBackground(round(0xFF11161C, dp(8)));
        e.setPadding(dp(10), dp(6), dp(10), dp(6));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        row.addView(e, lp);
        return e;
    }

    private Switch addSwitch(LinearLayout parent, String s) {
        Switch sw = new Switch(this);
        sw.setText(s);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setTextColor(TEXT);
        sw.setPadding(0, dp(8), 0, 0);
        parent.addView(sw);
        return sw;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private int intOf(EditText e, int def) {
        try {
            int v = Integer.parseInt(e.getText().toString().trim());
            return v <= 0 ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }

    private long longOf(EditText e, long def) {
        try {
            long v = Long.parseLong(e.getText().toString().trim());
            return v <= 0 ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }
}
