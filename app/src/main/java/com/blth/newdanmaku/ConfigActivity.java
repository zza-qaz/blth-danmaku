package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 主界面：底部 Tab（弹幕 / 房间 / 悬浮窗 / 更多 / 我的）。
 * 所有参数：时间用秒、弹幕逐条添加、每项一行带标签。
 */
public class ConfigActivity extends Activity {

    private static final String GITHUB = "https://github.com/zza-qaz/blth-danmaku";

    private int accent = 0xFF3B82F6;
    private int bgColor = 0xFF0E1116;
    private String bgUri = "";

    private FrameLayout content;
    private LinearLayout navbar;
    private final TextView[] tabs = new TextView[5];
    private int current = 0;

    // 弹幕页控件
    private Switch swEnable, swSkipLive, swProgress, swFinal;
    private LinearLayout textRows;
    private final List<EditText> textEdits = new ArrayList<EditText>();
    private EditText etPerRoom, etRounds, etIntervalSec, etFinalIntervalSec, etFinalRooms;
    private TextView tvSummary;

    // 房间页
    private EditText etRooms;
    private TextView tvRoomCount;

    // 悬浮窗页
    private Switch swOverlay;

    // 我的页
    private View bgPreview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(bgColor);
        ConfigStore.Config c = ConfigStore.load(this);
        accent = c.accentColor;
        bgColor = c.bgColor;
        bgUri = c.bgUri;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        navbar = new LinearLayout(this);
        navbar.setOrientation(LinearLayout.HORIZONTAL);
        navbar.setBackgroundColor(0xFF141A21);
        navbar.setPadding(0, dp(6), 0, dp(6));
        root.addView(navbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        String[] names = {"弹幕", "房间", "悬浮窗", "更多", "我的"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTab(idx);
                }
            });
            tabs[i] = t;
            navbar.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }

        setContentView(root);
        showTab(0);
    }

    private void showTab(int idx) {
        current = idx;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == idx ? accent : 0xFF6B7684);
            tabs[i].setTypeface(i == idx ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        content.removeAllViews();
        View page;
        if (idx == 0) page = pageDanmaku();
        else if (idx == 1) page = pageRooms();
        else if (idx == 2) page = pageOverlay();
        else if (idx == 3) page = pageMore();
        else page = pageMine();
        content.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyBackground();
    }

    /** ===== 页 1：弹幕 ===== */
    private View pageDanmaku() {
        ConfigStore.Config c = ConfigStore.load(this);
        LinearLayout page = scrollPage();

        page.addView(text("弹幕群发", 18, 0xFFE8ECF1, true));
        page.addView(hint("打开 B站 后按顺序遍历房间发送；参数改完点最下方保存"));

        LinearLayout card1 = card();
        swEnable = addSwitch(card1, "启用自动发送", c.enabled);
        card1.addView(divider());

        card1.addView(label("弹幕内容"));
        card1.addView(hint("逐条添加，按顺序轮换发送；发满一遍后从头循环"));
        textRows = new LinearLayout(this);
        textRows.setOrientation(LinearLayout.VERTICAL);
        card1.addView(textRows);
        for (String t : c.texts) addTextRow(t);
        TextView addBtn = ghostButton("＋ 添加一条");
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTextRow("");
            }
        });
        card1.addView(addBtn);
        page.addView(card1);

        LinearLayout card2 = card();
        card2.addView(label("发送节奏"));
        etPerRoom = fieldRow(card2, "每房条数", String.valueOf(c.perRoom), "条", true);
        etRounds = fieldRow(card2, "发送轮数", String.valueOf(c.rounds), "轮", true);
        etIntervalSec = fieldRow(card2, "发送间隔", fmtSec(c.intervalMs), "秒（最低 0.2）", false);
        tvSummary = hint("");
        card2.addView(tvSummary);
        page.addView(card2);

        LinearLayout card3 = card();
        swSkipLive = addSwitch(card3, "开播中 / 状态查询失败 → 跳过该房", c.skipLive);
        swProgress = addSwitch(card3, "当天发过的房不再重复", c.useProgress);
        page.addView(card3);

        LinearLayout card4 = card();
        swFinal = addSwitch(card4, "跑完后常驻发送", c.finalEnabled);
        card4.addView(label("常驻房间（一行一个，可多个）"));
        etFinalRooms = input(card4, "21669525", false);
        etFinalRooms.setInputType(InputType.TYPE_CLASS_NUMBER);
        etFinalRooms.setMinLines(1);
        String fr = "";
        for (Long r : c.finalRooms) {
            if (fr.length() > 0) fr += "\n";
            fr += r;
        }
        etFinalRooms.setText(fr);
        etFinalIntervalSec = fieldRow(card4, "常驻间隔", fmtSec(c.finalIntervalMs), "秒", false);
        page.addView(card4);

        page.addView(saveButton());
        updateSummary(c);
        return page;
    }

    /** ===== 页 2：房间 ===== */
    private View pageRooms() {
        ConfigStore.Config c = ConfigStore.load(this);
        LinearLayout page = scrollPage();
        page.addView(text("粉丝团房间", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        tvRoomCount = text("当前房间数：" + c.rooms.size(), 12, 0xFF8B96A5, false);
        card1.addView(tvRoomCount);
        Button grab = solidButton("扫码获取粉丝团房间");
        grab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("扫码登录 + 自动抓取房间列表，下一版接入");
            }
        });
        card1.addView(grab);
        page.addView(card1);

        LinearLayout card2 = card();
        card2.addView(label("房间号（逗号或换行分隔；留空使用内置 208 个）"));
        etRooms = input(card2, "22971736,1929354969,21669525", false);
        etRooms.setMinLines(4);
        etRooms.setGravity(Gravity.TOP | Gravity.START);
        StringBuilder sb = new StringBuilder();
        for (Long r : c.rooms) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(r);
        }
        etRooms.setText(sb.toString());
        page.addView(card2);

        LinearLayout card3 = card();
        Button clear = solidButton("清空今日发送记录");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("去 B站 里长按悬浮窗面板的「清空记录」按钮即可清空");
            }
        });
        card3.addView(clear);
        page.addView(card3);

        page.addView(saveButton());
        return page;
    }

    /** ===== 页 3：悬浮窗 ===== */
    private View pageOverlay() {
        ConfigStore.Config c = ConfigStore.load(this);
        LinearLayout page = scrollPage();
        page.addView(text("悬浮窗", 18, 0xFFE8ECF1, true));

        LinearLayout card = card();
        swOverlay = addSwitch(card, "显示运行面板", c.overlayOn);
        card.addView(hint("自动申请 root 授权（appops）后，面板浮在所有应用上层；"
                + "没有授权则显示在直播间窗口内。"));
        card.addView(hint("面板内容：状态、房间与主播、进度、正在发送的弹幕、最近 5 条记录。"));
        card.addView(hint("按钮：暂停/继续、停止、清空记录；按住标题可拖动，▾ 折叠，✕ 关闭。"));
        page.addView(card);
        page.addView(saveButton());
        return page;
    }

    /** ===== 页 4：更多 ===== */
    private View pageMore() {
        LinearLayout page = scrollPage();
        page.addView(text("更多", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        card1.addView(label("凭证"));
        card1.addView(hint("当前发送使用截取的真实请求（ts/sign 会过期）。"));
        Button refresh = solidButton("刷新凭证（下一版）");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("刷新凭证：进入采集模式，下一版接入");
            }
        });
        card1.addView(refresh);
        page.addView(card1);

        LinearLayout card2 = card();
        card2.addView(label("配置"));
        Button export = solidButton("复制当前配置 JSON 到剪贴板");
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String json = ConfigStore.load(ConfigActivity.this).toJson();
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("blth", json));
                toast("已复制");
            }
        });
        card2.addView(export);
        page.addView(card2);
        return page;
    }

    /** ===== 页 5：我的 ===== */
    private View pageMine() {
        LinearLayout page = scrollPage();
        page.addView(text("我的", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = text("Z", 18, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(round(accent, dp(22)));
        authorRow.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, 0, 0);
        info.addView(text("zza-qaz", 15, 0xFFE8ECF1, true));
        info.addView(text("BLTH 弹幕模块作者", 11, 0xFF8B96A5, false));
        authorRow.addView(info);
        card1.addView(authorRow);

        Button gh = solidButton("GitHub · zza-qaz/blth-danmaku");
        gh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB)));
                } catch (Throwable t) {
                    toast(GITHUB);
                }
            }
        });
        card1.addView(gh);
        page.addView(card1);

        LinearLayout card2 = card();
        card2.addView(label("主题色"));
        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        int[] palette = {0xFF3B82F6, 0xFF22C55E, 0xFFF59E0B, 0xFFEF4444, 0xFFA855F7};
        for (int col : palette) {
            TextView dot = new TextView(this);
            dot.setBackground(round(col, dp(16)));
            final int cc = col;
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    accent = cc;
                    redraw();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
            lp.rightMargin = dp(12);
            colors.addView(dot, lp);
        }
        card2.addView(colors);

        card2.addView(label("背景"));
        LinearLayout bgs = new LinearLayout(this);
        bgs.setOrientation(LinearLayout.HORIZONTAL);
        int[] bgsColors = {0xFF0E1116, 0xFF1A1F27, 0xFF000000};
        for (int col : bgsColors) {
            TextView dot = new TextView(this);
            dot.setBackground(round(col, dp(16)));
            final int cc = col;
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    bgColor = cc;
                    bgUri = "";
                    redraw();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
            lp.rightMargin = dp(12);
            bgs.addView(dot, lp);
        }
        card2.addView(bgs);

        Button pick = solidButton("从相册选背景图");
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("image/*");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(i, 1001);
                } catch (Throwable t) {
                    toast("没有可用的相册应用");
                }
            }
        });
        card2.addView(pick);

        TextView resetBg = ghostButton("恢复默认背景");
        resetBg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bgUri = "";
                bgColor = 0xFF0E1116;
                redraw();
            }
        });
        card2.addView(resetBg);
        page.addView(card2);

        LinearLayout card3 = card();
        card3.addView(text("版本 " + versionName(), 13, 0xFFE8ECF1, false));
        card3.addView(hint("每次更新 versionName +0.1，versionCode +1"));
        page.addView(card3);

        page.addView(saveButton());
        return page;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 1001 && res == RESULT_OK && data != null && data.getData() != null) {
            bgUri = data.getData().toString();
            try {
                getContentResolver().takePersistableUriPermission(data.getData(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignore) {
            }
            redraw();
        }
    }

    private void redraw() {
        ConfigStore.Config c = collect();
        ConfigStore.writeLocal(this, c.toJson());
        recreate();
    }

    /** ===== 保存 ===== */
    private View saveButton() {
        Button b = new Button(this);
        b.setText("保存配置");
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(round(accent, dp(12)));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConfigStore.Config c = collect();
                ConfigStore.writeLocal(ConfigActivity.this, c.toJson());
                toast("已保存，重启 B站 生效");
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lp.topMargin = dp(16);
        b.setLayoutParams(lp);
        return b;
    }

    /** 从当前页控件收集（未显示的页沿用已存值） */
    private ConfigStore.Config collect() {
        ConfigStore.Config old = ConfigStore.load(this);
        ConfigStore.Config c = new ConfigStore.Config();
        c.enabled = swEnable != null ? swEnable.isChecked() : old.enabled;
        c.skipLive = swSkipLive != null ? swSkipLive.isChecked() : old.skipLive;
        c.useProgress = swProgress != null ? swProgress.isChecked() : old.useProgress;
        c.finalEnabled = swFinal != null ? swFinal.isChecked() : old.finalEnabled;
        c.overlayOn = swOverlay != null ? swOverlay.isChecked() : old.overlayOn;

        if (textEdits.size() > 0) {
            c.texts.clear();
            for (EditText e : textEdits) {
                String s = e.getText().toString().trim();
                if (s.length() > 0 && s.length() <= 30) c.texts.add(s);
            }
            if (c.texts.isEmpty()) {
                for (String t : ConfigStore.DEFAULT_TEXTS) c.texts.add(t);
            }
        } else {
            c.texts = new ArrayList<String>(old.texts);
        }

        c.perRoom = etPerRoom != null ? (int) num(etPerRoom, old.perRoom) : old.perRoom;
        c.rounds = etRounds != null ? (int) num(etRounds, old.rounds) : old.rounds;
        long secMs = etIntervalSec != null ? secToMs(etIntervalSec, old.intervalMs) : old.intervalMs;
        c.intervalMs = Math.max(200L, secMs);
        c.finalIntervalMs = etFinalIntervalSec != null
                ? Math.max(1000L, secToMs(etFinalIntervalSec, old.finalIntervalMs))
                : old.finalIntervalMs;

        if (etFinalRooms != null) {
            c.finalRooms.clear();
            for (String part : etFinalRooms.getText().toString().split("[^0-9]+")) {
                if (part.length() == 0) continue;
                try {
                    long v = Long.parseLong(part);
                    if (v > 0 && !c.finalRooms.contains(v)) c.finalRooms.add(v);
                } catch (Throwable ignore) {
                }
            }
            if (c.finalRooms.isEmpty()) c.finalRooms.add(21669525L);
        } else {
            c.finalRooms = new ArrayList<Long>(old.finalRooms);
        }

        if (etRooms != null) {
            c.rooms.clear();
            for (String part : etRooms.getText().toString().split("[^0-9]+")) {
                if (part.length() == 0) continue;
                try {
                    long v = Long.parseLong(part);
                    if (v > 0 && !c.rooms.contains(v)) c.rooms.add(v);
                } catch (Throwable ignore) {
                }
            }
        } else {
            c.rooms = new ArrayList<Long>(old.rooms);
        }

        c.accentColor = accent;
        c.bgUri = bgUri;
        c.bgColor = bgColor;
        c.accentColor = accent;
        return c;
    }

    /** ===== 弹幕条目 ===== */
    private void addTextRow(String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        final TextView idx = text(String.valueOf(textEdits.size() + 1), 11, 0xFF6B7684, false);
        idx.setWidth(dp(22));
        row.addView(idx);

        EditText et = new EditText(this);
        et.setText(value);
        et.setHint("输入这条弹幕");
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setTextColor(0xFFE8ECF1);
        et.setHintTextColor(0xFF6B7684);
        et.setBackground(round(0xFF11161C, dp(8)));
        et.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.addView(et, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView del = text("✕", 13, 0xFFEF4444, false);
        del.setPadding(dp(10), dp(6), dp(4), dp(6));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                textRows.removeView(row);
                textEdits.remove(et);
                renumber();
            }
        });
        row.addView(del);

        textEdits.add(et);
        textRows.addView(row);
        renumber();
    }

    private void renumber() {
        for (int i = 0; i < textRows.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) textRows.getChildAt(i);
            ((TextView) row.getChildAt(0)).setText(String.valueOf(i + 1));
        }
    }

    private void updateSummary(ConfigStore.Config c) {
        if (tvSummary == null) return;
        int rooms = c.rooms.isEmpty() ? 208 : c.rooms.size();
        int total = rooms * c.totalPerRoom();
        long sec = (long) total * Math.max(200L, c.intervalMs) / 1000L;
        tvSummary.setText("预计：" + rooms + " 房 × " + c.totalPerRoom() + " 条 = "
                + total + " 条，耗时约 " + (sec / 60) + " 分 " + (sec % 60) + " 秒");
    }

    /** ===== 通用控件 ===== */
    private LinearLayout scrollPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(page, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(0xFF1A1F27, dp(14)));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 12, 0xFFE8ECF1, true);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private TextView hint(String s) {
        TextView t = text(s, 11, 0xFF8B96A5, false);
        t.setPadding(0, dp(2), 0, dp(6));
        return t;
    }

    private View divider() {
        View v = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        v.setBackgroundColor(0xFF262E38);
        v.setLayoutParams(lp);
        return v;
    }

    private EditText input(LinearLayout parent, String hint, boolean number) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setTextColor(0xFFE8ECF1);
        e.setHintTextColor(0xFF6B7684);
        e.setBackground(round(0xFF11161C, dp(8)));
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        parent.addView(e, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    /** 一行：左侧名称 + 右侧输入框 + 单位 */
    private EditText fieldRow(LinearLayout parent, String name, String value,
                              String unit, boolean integer) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView n = text(name, 12, 0xFFC9D3DF, false);
        row.addView(n, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setTextColor(0xFFE8ECF1);
        e.setGravity(Gravity.END);
        e.setBackground(round(0xFF11161C, dp(8)));
        e.setPadding(dp(8), dp(4), dp(8), dp(4));
        if (integer) {
            e.setInputType(InputType.TYPE_CLASS_NUMBER);
        } else {
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        row.addView(e, new LinearLayout.LayoutParams(dp(90),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView u = text(unit, 11, 0xFF6B7684, false);
        u.setPadding(dp(8), 0, 0, 0);
        row.addView(u);
        parent.addView(row);
        return e;
    }

    private Switch addSwitch(LinearLayout parent, String s, boolean checked) {
        Switch sw = new Switch(this);
        sw.setText(s);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sw.setTextColor(0xFFE8ECF1);
        sw.setChecked(checked);
        sw.setPadding(0, dp(6), 0, dp(6));
        parent.addView(sw);
        return sw;
    }

    private Button solidButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(round(accent, dp(10)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView ghostButton(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTextColor(accent);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0xFF22303F, dp(8)));
        t.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTextRow("");
            }
        });
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private void applyBackground() {
        if (content == null) return;
        if (bgUri != null && bgUri.length() > 0) {
            try {
                InputStream is = getContentResolver().openInputStream(Uri.parse(bgUri));
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                if (bmp != null) {
                    content.setBackground(new android.graphics.drawable.BitmapDrawable(
                            getResources(), bmp));
                    return;
                }
            } catch (Throwable ignore) {
            }
        }
        content.setBackgroundColor(bgColor);
    }

    private String fmtSec(long ms) {
        if (ms % 1000L == 0) return String.valueOf(ms / 1000L);
        return String.format(Locale.US, "%.1f", ms / 1000.0);
    }

    private long secToMs(EditText e, long def) {
        try {
            double v = Double.parseDouble(e.getText().toString().trim());
            if (v <= 0) return def;
            return (long) (v * 1000.0);
        } catch (Throwable t) {
            return def;
        }
    }

    private long num(EditText e, long def) {
        try {
            long v = Long.parseLong(e.getText().toString().trim());
            return v <= 0 ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
