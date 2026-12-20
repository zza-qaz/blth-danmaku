package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.daimajia.androidanimations.library.Techniques;
import com.daimajia.androidanimations.library.YoYo;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 主界面：可左右滑动的 5 页（弹幕 / 房间 / 悬浮窗 / 更多 / 我的），
 * 背景有浮动图片，卡片依次浮入。
 */
public class ConfigActivity extends Activity {

    private static final String GITHUB = "https://github.com/zza-qaz/blth-danmaku";
    private static final String DOUBAO = "https://www.doubao.com/";
    private static final String KEYWORD = "雨说体育徐静雨";

    private int accent = 0xFF3B82F6;
    private int overlayTextColor = 0xFFFFFFFF;
    private int tabBarColor = 0xFFFF4D4D;
    private int bgColor = 0xFF0E1116;
    private String bgUri = "";
    private boolean glassOn = true;
    private Switch swGlass;

    private FrameLayout root;
    private LinearLayout bodyBox, powerRow;
    private Switch swPower;
    private boolean syncingSwitch = false;

    // 徐静雨页
    private String xuMode = "seq";
    private final List<EditText> xuCustomEdits = new ArrayList<EditText>();
    private LinearLayout xuCustomRows;
    private LinearLayout xuCustomBox;
    private TextView tvXuMode1, tvXuMode2, tvXuMode3, tvXuState;
    private int bodyFullH = 0;
    private LinearLayout column;
    private SwipePager pager;
    private FrameLayout navbar;
    private LinearLayout navbarRow;
    private View tabPill;
    private int navSlot;
    private final TextView[] tabs = new TextView[5];
    private int screenW = 1080;
    private int current = 0;
    private final Handler snapHandler = new Handler();
    private Runnable snapRunnable;

    // 弹幕页
    private TextView tvModule;
    private View moduleDot;
    private Switch swEnable, swSkipLive, swProgress, swFinal;
    private LinearLayout textRows;
    private final List<EditText> textEdits = new ArrayList<EditText>();
    private EditText etPerRoom, etRounds, etIntervalSec, etFinalIntervalSec, etFinalRooms;
    private TextView tvSummary;

    // 房间页
    private EditText etRooms;

    // 悬浮窗页
    private Switch swOverlay;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ConfigStore.Config c = ConfigStore.load(this);
        accent = c.accentColor;
        overlayTextColor = c.overlayTextColor;
        tabBarColor = c.tabBarColor;
        bgColor = c.bgColor;
        bgUri = c.bgUri;
        glassOn = c.glass;
        screenW = getResources().getDisplayMetrics().widthPixels;

        getWindow().setStatusBarColor(bgColor);

        root = new FrameLayout(this);
        root.setBackgroundColor(bgColor);
        root.addView(new FloatingBg(this), match());

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, match());

        LinearLayout xuBar = new LinearLayout(this);
        xuBar.setOrientation(LinearLayout.HORIZONTAL);
        xuBar.setGravity(Gravity.END);
        TextView xuEntry = text("✨ 徐静雨模式", 12, 0xFFFFFFFF, true);
        xuEntry.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable xg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF8B5CF6, 0xFF6D28D9});
        xg.setCornerRadius(dp(22));
        xuEntry.setBackground(xg);
        xuEntry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(ConfigActivity.this, XuActivity.class));
            }
        });
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xlp.setMargins(0, dp(12), dp(12), 0);
        xuBar.addView(xuEntry, xlp);
        column.addView(xuBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        powerRow = buildPowerRow();
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.setMargins(dp(12), dp(12), dp(12), 4);
        column.addView(powerRow, prlp);

        bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        column.addView(bodyBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pager = new SwipePager(this);
        pager.setSwipeEnabled(false);
        bodyBox.addView(pager, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 悬浮胶囊导航：左右留白，圆角玻璃条，选中块弹性滑动
        int navMargin = dp(16);
        int navPad = dp(6);
        int navH = dp(60);
        navSlot = (screenW - navMargin * 2 - navPad * 2) / 5;

        FrameLayout navWrap = new FrameLayout(this);
        navWrap.setPadding(navMargin, 0, navMargin, dp(14));
        bodyBox.addView(navWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, navH + dp(14)));

        navbar = new FrameLayout(this);
        navbar.setBackground(navGlass());
        navWrap.addView(navbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, navH));

        tabPill = new View(this);
        tabPill.setBackground(pillGlass(accent));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                navSlot - navPad, navH - navPad * 2, Gravity.LEFT | Gravity.TOP);
        plp.leftMargin = navPad;
        plp.topMargin = navPad;
        navbar.addView(tabPill, plp);

        navbarRow = new LinearLayout(this);
        navbarRow.setOrientation(LinearLayout.HORIZONTAL);
        navbarRow.setPadding(navPad, 0, navPad, 0);
        navbar.addView(navbarRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
                    pager.setPage(idx, true);
                    setTab(idx);
                }
            });
            tabs[i] = t;
            navbarRow.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }

        buildPages();
        setupSwipe();
        setTab(0);
        setContentView(root);
        applyBackground();
        applyGlass();
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** 一次性构建 5 页，全部并排放进横向容器 */
    private void buildPages() {
        pager.addPage(wrap(pageDanmaku()));
        pager.addPage(wrap(pageRooms()));
        pager.addPage(wrap(pageOverlay()));
        pager.addPage(wrap(pageMore()));
        pager.addPage(wrap(pageMine()));
    }

    private View wrap(View page) {
        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(false);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.addView(page, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sc;
    }

    /** 翻页回调：底部高亮跟着走（跟手时就变） */
    private void setupSwipe() {
        pager.setOnPageChangeListener(new SwipePager.OnPageChangeListener() {
            @Override
            public void onPageSelected(int index) {
                setTab(index);
            }
        });
    }

    private void setTab(int idx) {
        if (current == idx && tabs[idx] != null
                && tabs[idx].getCurrentTextColor() == accent) return;
        current = idx;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == idx ? accent : 0xFF6B7684);
            tabs[i].setTypeface(i == idx ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabs[i].animate().scaleX(i == idx ? 1.09f : 1f)
                    .scaleY(i == idx ? 1.09f : 1f).setDuration(180)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f))
                    .start();
        }
        if (tabPill != null) {
            tabPill.setBackground(pillGlass(accent));
            tabPill.animate().translationX(idx * navSlot)
                    .setDuration(460)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(0.9f))
                    .start();
        }
        animatePageIn(idx);
    }

    /** 切页时当前页内容依次浮起来，避免"啪"一下整页出现 */
    private void animatePageIn(int idx) {
        View page = pager.getChildCount() > idx ? pager.getChildAt(idx) : null;
        if (page == null) return;
        View content = page instanceof ScrollView ? ((ScrollView) page).getChildAt(0) : page;
        if (!(content instanceof LinearLayout)) return;
        LinearLayout box = (LinearLayout) content;
        for (int i = 0; i < box.getChildCount(); i++) {
            View c = box.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(18));
            c.setScaleX(0.98f);
            c.setScaleY(0.98f);
            c.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(i * 55L)
                    .setDuration(320)
                    .setInterpolator(new DecelerateInterpolator(1.8f))
                    .start();
        }
    }

    /** 卡片依次浮入：用 AndroidViewAnimations（YoYo）的 FadeInUp 预设 */
    private void animIn(View v, int index) {
        try {
            YoYo.with(Techniques.FadeInUp)
                    .duration(420)
                    .delay(index * 90L)
                    .interpolate(new DecelerateInterpolator(1.6f))
                    .playOn(v);
        } catch (Throwable t) {
            v.setAlpha(0f);
            v.animate().alpha(1f).setDuration(300).setStartDelay(index * 60L).start();
        }
    }


    /** ===== 一键关闭模块 ===== */
    private void shutdownModule() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        // 只停运行态：模式记忆(oneClick)、常驻开关、悬浮窗设置、用户配置全部保留
        cfg.enabled = false;
        cfg.offSeq = cfg.offSeq + 1;   // B站 进程见到新值就停发送 + 摘掉悬浮窗
        ConfigStore.writeJson(this, cfg.toJson());

        // 界面控件同步成「关」：只有总开关是运行态，其它设置不动
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(false);
        syncingSwitch = false;
        if (swEnable != null) swEnable.setChecked(false);
        if (tvModule != null) {
            tvModule.setText("已停止发送");
            tvModule.setTextColor(0xFF8B96A5);
        }
        collapseUi();
    }

    /** 顶部总开关：一行卡片，右边一个系统开关（开发者选项那种） */
    private LinearLayout buildPowerRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(10), dp(8), dp(10));
        row.setBackground(round(0xFF151B22, dp(16)));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        moduleDot = new View(this);
        top.addView(moduleDot, new LinearLayout.LayoutParams(dp(9), dp(9)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(10), 0, dp(6), 0);
        TextView name = text("弹幕模块", 14, 0xFFE8ECF1, true);
        texts.addView(name);
        tvModule = text("模块状态检测中…", 11, 0xFF8B96A5, false);
        texts.addView(tvModule);
        top.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        swPower = new Switch(this);
        ConfigStore.Config p0 = ConfigStore.load(this);
        // 总开关只表示「普通模式在跑」： enabled && !oneClick（徐静雨模式有自己的开关）
        swPower.setChecked(p0.enabled && !p0.oneClick);
        swPower.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (syncingSwitch) return;
                if (on) {
                    turnOn();
                } else {
                    turnOff();
                }
            }
        });
        top.addView(swPower);

        row.addView(top);
        return row;
    }

    /** 拨到开：进入普通模式（遍历房间列表发送），不是徐静雨模式 */
    private void turnOn() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.enabled = true;
        cfg.oneClick = false;        // 总开关 = 普通模式，显式清掉徐静雨档位
        cfg.normalArmed = true;      // 普通模式必须明确开启过才允许遍历房间
        cfg.onSeq = cfg.onSeq + 1;   // 让 B站 进程重新开始发送
        ConfigStore.writeJson(this, cfg.toJson());
        if (bodyBox != null && bodyBox.getVisibility() != View.VISIBLE) expandUi();
        if (tvModule != null) {
            tvModule.setText(isModuleAlive() ? "运行中" : "等待 B站 启动");
            tvModule.setTextColor(isModuleAlive() ? 0xFF22C55E : 0xFFFBBF24);
        }
        if (!isModuleAlive()) {
            toast("模块未启动：先在 LSPosed 里启用并勾选 B站，然后重启 B站");
        }
    }

    /** 拨到关：停发送 + 摘悬浮窗 + 界面收起，只改运行态 */
    private void turnOff() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.enabled = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        if (tvModule != null) {
            tvModule.setText("已停止发送");
            tvModule.setTextColor(0xFF8B96A5);
        }
        collapseUi();
    }

    /** 收纳：卡片从下往上依次压扁 → 整块高度收成 0 → 顶部只剩一条 */
    private void collapseUi() {
        if (bodyBox == null || bodyBox.getVisibility() != View.VISIBLE) return;
        int h = bodyBox.getHeight();
        if (h <= 0) h = root.getHeight();
        bodyFullH = h;

        View page = pager.getChildCount() > current ? pager.getChildAt(current) : null;
        LinearLayout box = null;
        if (page instanceof ScrollView) {
            View content = ((ScrollView) page).getChildAt(0);
            if (content instanceof LinearLayout) box = (LinearLayout) content;
        }
        if (box != null) {
            int n = box.getChildCount();
            for (int i = n - 1; i >= 0; i--) {
                View c = box.getChildAt(i);
                c.animate().alpha(0f).scaleX(0.84f).scaleY(0.5f)
                        .setStartDelay((n - 1 - i) * 42L)
                        .setDuration(230)
                        .setInterpolator(new DecelerateInterpolator(1.4f))
                        .start();
            }
        }

        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
        lp.weight = 0f;
        lp.height = h;
        bodyBox.setLayoutParams(lp);

        ValueAnimator va = ValueAnimator.ofFloat(h, 0f);
        va.setDuration(340);
        va.setStartDelay(140);
        va.setInterpolator(new DecelerateInterpolator(1.7f));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                LinearLayout.LayoutParams p =
                        (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
                p.height = (int) (float) a.getAnimatedValue();
                bodyBox.setLayoutParams(p);
            }
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                syncingSwitch = true;
                if (swPower != null) swPower.setChecked(false);
                syncingSwitch = false;
                bodyBox.setVisibility(View.GONE);
                LinearLayout.LayoutParams p =
                        (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
                p.height = 0;
                p.weight = 1f;
                bodyBox.setLayoutParams(p);
                // 卡片属性复位，下次展开才有东西
                View pg = pager.getChildCount() > current ? pager.getChildAt(current) : null;
                if (pg instanceof ScrollView) {
                    View content = ((ScrollView) pg).getChildAt(0);
                    if (content instanceof LinearLayout) {
                        LinearLayout b = (LinearLayout) content;
                        for (int i = 0; i < b.getChildCount(); i++) {
                            View c = b.getChildAt(i);
                            c.setAlpha(1f);
                            c.setScaleX(1f);
                            c.setScaleY(1f);
                        }
                    }
                }
                if (swPower != null) swPower.setChecked(false);
            }
        });
        va.start();
    }

    /** 展开：整块从 0 撑回去，卡片再依次浮入 */
    private void expandUi() {
        if (bodyBox == null) return;
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(true);
        syncingSwitch = false;
        int target = bodyFullH > 0 ? bodyFullH : root.getHeight();

        bodyBox.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
        lp.weight = 0f;
        lp.height = 0;
        bodyBox.setLayoutParams(lp);

        ValueAnimator va = ValueAnimator.ofFloat(0f, target);
        va.setDuration(360);
        va.setInterpolator(new DecelerateInterpolator(1.8f));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                LinearLayout.LayoutParams p =
                        (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
                p.height = (int) (float) a.getAnimatedValue();
                bodyBox.setLayoutParams(p);
            }
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                LinearLayout.LayoutParams p =
                        (LinearLayout.LayoutParams) bodyBox.getLayoutParams();
                p.height = 0;
                p.weight = 1f;
                bodyBox.setLayoutParams(p);
                if (swPower != null) swPower.setChecked(true);
                animatePageIn(current);
            }
        });
        va.start();
    }


    /** ===== 页 2：徐静雨每秒一条 ===== */
    private View pageXu() {
        ConfigStore.Config c = ConfigStore.load(this);
        xuMode = c.oneClickMode;
        LinearLayout page = scrollPage();

        LinearLayout cardA = card();
        cardA.addView(label("徐静雨直播间"));
        cardA.addView(hint("房间 21669525 · 只发这一个房 · 每秒一条"));
        Button go = solidButton("打开直播间");
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLiveRoom();
            }
        });
        cardA.addView(go);
        page.addView(cardA);
        animIn(cardA, 0);

        LinearLayout cardB = card();
        cardB.addView(label("发送内容"));
        cardB.addView(hint("每秒一条，内容按下面选的方式生成"));
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(4), 0, dp(8));
        tvXuMode1 = chip("1 2 3 递增");
        tvXuMode2 = chip("当前时间");
        tvXuMode3 = chip("自定义");
        chips.addView(tvXuMode1, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chips.addView(tvXuMode2, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chips.addView(tvXuMode3, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardB.addView(chips);

        xuCustomBox = new LinearLayout(this);
        xuCustomBox.setOrientation(LinearLayout.VERTICAL);
        xuCustomRows = new LinearLayout(this);
        xuCustomRows.setOrientation(LinearLayout.VERTICAL);
        xuCustomBox.addView(xuCustomRows);

        List<String> initXu = c.oneClickCustoms;
        if (initXu == null || initXu.isEmpty()) {
            initXu = new ArrayList<String>();
            if (c.oneClickCustom != null && c.oneClickCustom.trim().length() > 0)
                initXu.add(c.oneClickCustom.trim());
        }
        if (initXu.isEmpty()) initXu.add("");
        for (String t : initXu) addXuCustomRow(t);

        Button addXu = solidButton("＋ 加一条");
        addXu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addXuCustomRow("");
            }
        });
        xuCustomBox.addView(addXu);
        cardB.addView(xuCustomBox);
        cardB.addView(hint("自定义：逐条按顺序轮换，一轮完循环；递增=1、2、3…；当前时间=HH:mm:ss"));
        page.addView(cardB);
        animIn(cardB, 1);

        LinearLayout cardC = card();
        boolean xuOn = c.enabled && c.oneClick;
        tvXuState = text(xuOn ? "状态：发送中" : "状态：未开启", 12,
                xuOn ? 0xFF22C55E : 0xFF8B96A5, false);
        cardC.addView(tvXuState);
        Button start = solidButton("开始 · 每秒一条");
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startXu();
            }
        });
        cardC.addView(start);
        TextView stop = ghostButton("停止");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopXu();
            }
        });
        cardC.addView(stop);
        page.addView(cardC);
        animIn(cardC, 2);

        tvXuMode1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                xuMode = "seq";
                refreshChips();
            }
        });
        tvXuMode2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                xuMode = "time";
                refreshChips();
            }
        });
        tvXuMode3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                xuMode = "custom";
                refreshChips();
            }
        });
        refreshChips();
        return page;
    }

    private TextView chip(String s) {
        TextView t = text(s, 12, 0xFFE8ECF1, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(9), dp(8), dp(9));
        t.setBackground(round(0xFF11161C, dp(10)));
        return t;
    }

    private void refreshChips() {
        TextView[] all = {tvXuMode1, tvXuMode2, tvXuMode3};
        String[] keys = {"seq", "time", "custom"};
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null) continue;
            boolean on = keys[i].equals(xuMode);
            all[i].setTextColor(on ? 0xFFFFFFFF : 0xFF8B96A5);
            all[i].setBackground(round(on ? (accent & 0x00FFFFFF) | 0xEE000000 : 0xFF11161C,
                    dp(10)));
        }
        if (xuCustomBox != null) {
            xuCustomBox.setVisibility("custom".equals(xuMode) ? View.VISIBLE : View.GONE);
        }
    }

    /** 开始：进入徐静雨档位（只发这一个房，每秒一条） */
    private void startXu() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.enabled = true;
        cfg.oneClick = true;
        cfg.normalArmed = false;
        cfg.oneClickRoom = 21669525L;
        cfg.oneClickMode = xuMode;
        cfg.oneClickCustoms.clear();
        if (xuCustomEdits != null) {
            for (EditText e : xuCustomEdits) {
                String s = e.getText().toString().trim();
                if (s.length() > 0 && s.length() <= 30) cfg.oneClickCustoms.add(s);
            }
        }
        if (cfg.oneClickCustoms.isEmpty()) cfg.oneClickCustoms.add("来了");
        cfg.oneClickCustom = cfg.oneClickCustoms.get(0);
        cfg.onSeq = cfg.onSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        if (tvXuState != null) {
            tvXuState.setText("状态：发送中");
            tvXuState.setTextColor(0xFF22C55E);
        }
        // 总开关只代表普通模式；开了徐静雨，总开关显示关（模式由下面这个开关控制）
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(false);
        syncingSwitch = false;
        if (!isModuleAlive()) {
            toast("模块未启动：先在 LSPosed 里启用并勾选 B站");
            return;
        }
        openLiveRoom();
    }

    /** 停止：退出档位，整个模块也不再发 */
    private void stopXu() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        // 只停运行态，oneClick 保持 true：下次再开还是徐静雨模式
        cfg.enabled = false;
        cfg.normalArmed = false;
        cfg.offSeq = cfg.offSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        if (tvXuState != null) {
            tvXuState.setText("状态：未开启");
            tvXuState.setTextColor(0xFF8B96A5);
        }
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(false);
        syncingSwitch = false;
    }

    /** ===== 页 1：弹幕 ===== */
    private View pageDanmaku() {
        ConfigStore.Config c = ConfigStore.load(this);
        LinearLayout page = scrollPage();

        page.addView(text("弹幕群发", 18, 0xFFE8ECF1, true));
        page.addView(hint("打开 B站 后按顺序遍历房间发送；参数改完点最下方保存"));

        LinearLayout card1 = card();
        card1.addView(label("弹幕内容"));
        card1.addView(hint("逐条添加，按顺序轮换；发满一遍后从头循环"));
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
        animIn(card1, 0);

        LinearLayout card2 = card();
        card2.addView(label("发送节奏"));
        etPerRoom = fieldRow(card2, "每房条数", String.valueOf(c.perRoom), "条", true);
        etRounds = fieldRow(card2, "发送轮数", String.valueOf(c.rounds), "轮", true);
        etIntervalSec = fieldRow(card2, "发送间隔", fmtSec(c.intervalMs), "秒（最低 0.2）", false);
        tvSummary = hint("");
        card2.addView(tvSummary);
        page.addView(card2);
        animIn(card2, 1);

        LinearLayout card3 = card();
        swSkipLive = addSwitch(card3, "开播中 / 状态查询失败 → 跳过该房", c.skipLive);
        swProgress = addSwitch(card3, "当天发过的房不再重复", c.useProgress);
        page.addView(card3);
        animIn(card3, 2);

        LinearLayout card4 = card();
        swFinal = addSwitch(card4, "跑完后常驻发送", c.finalEnabled);
        card4.addView(label("常驻房间（一行一个，可多个）"));
        etFinalRooms = input(card4, "21669525", false);
        etFinalRooms.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etFinalRooms.setMinLines(1);
        StringBuilder fr = new StringBuilder();
        for (Long r : c.finalRooms) {
            if (fr.length() > 0) fr.append('\n');
            fr.append(r);
        }
        etFinalRooms.setText(fr.toString());
        etFinalIntervalSec = fieldRow(card4, "常驻间隔", fmtSec(c.finalIntervalMs), "秒", false);
        page.addView(card4);
        animIn(card4, 3);

        page.addView(saveButton());
        updateSummary(c);
        return page;
    }

    /** ===== 页 2：房间 ===== */
    private void showFanSwitcher() {
        final ConfigStore.Config c = ConfigStore.load(this);
        final java.util.List<String> keys = FanStore.keys(c);
        final java.util.List<String> labels = new java.util.ArrayList<String>();
        for (String k : keys) labels.add(FanStore.displayName(c, k));
        new android.app.AlertDialog.Builder(this)
                .setTitle("切换房间列表")
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        String key = keys.get(which);
                        FanStore.activate(c, key);
                        ConfigStore.writeJson(ConfigActivity.this, c.toJson());
                        toast("已切到 " + FanStore.displayName(c, key) + "（" + c.rooms.size() + " 房）");
                        recreate();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private View pageRooms() {
        ConfigStore.Config c = ConfigStore.load(this);
        LinearLayout page = scrollPage();
        page.addView(text("粉丝团房间", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        card1.addView(text("当前房间数：" + c.rooms.size()
                + (c.fanRooms.isEmpty() ? "" : "（粉丝团 " + c.fanRooms.size() + " 个）"),
                12, 0xFF8B96A5, false));
        Button grab = solidButton("浏览器登录抓粉丝团房间");
        grab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ConfigActivity.this, FanClubActivity.class));
            }
        });
        card1.addView(grab);

        Button switcher = solidButton("切换列表：" + FanStore.displayName(c, c.activeFan));
        switcher.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFanSwitcher();
            }
        });
        card1.addView(switcher);
        page.addView(card1);
        animIn(card1, 0);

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
        animIn(card2, 1);

        LinearLayout card3 = card();
        Button clear = solidButton("清空今日发送记录");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConfigStore.Config cfg = collect();
                cfg.clearSeq = ConfigStore.load(ConfigActivity.this).clearSeq + 1;
                ConfigStore.writeLocal(ConfigActivity.this, cfg.toJson());
                toast("已清空，重启 B站 后生效");
            }
        });
        card3.addView(clear);
        page.addView(card3);
        animIn(card3, 2);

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
        card.addView(hint("自动申请 root 授权（appops）后浮在所有应用上层；未授权则只在直播间内显示。"));
        card.addView(hint("内容：状态、房间与主播、进度、正在发送的弹幕、最近 5 条记录。"));
        card.addView(hint("按钮：暂停/继续、停止、清空记录；按住标题拖动，▾ 折叠，✕ 关闭。"));
        page.addView(card);
        animIn(card, 0);
        page.addView(saveButton());
        return page;
    }

    /** ===== 页 4：更多 ===== */
    private View pageMore() {
        LinearLayout page = scrollPage();
        page.addView(text("更多", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        card1.addView(label("凭证"));
        card1.addView(hint("当前发送复用截取的真实请求，ts/sign 会过期。"));
        Button refresh = solidButton("刷新凭证（下一版）");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("进入采集模式，下一版接入");
            }
        });
        card1.addView(refresh);
        page.addView(card1);
        animIn(card1, 0);

        LinearLayout card2 = card();
        card2.addView(label("配置"));
        Button export = solidButton("复制当前配置 JSON");
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String json = collect().toJson();
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("blth", json));
                toast("已复制");
            }
        });
        card2.addView(export);
        page.addView(card2);
        animIn(card2, 1);

        LinearLayout card3 = card();
        card3.addView(label("悬浮窗文字颜色"));
        card3.addView(colorRow(new int[]{0xFFFFFFFF, 0xFFF5EFE6, 0xFFBFEFFF,
                0xFFFFF3C4, 0xFFFFD9E2, 0xFFD6DBE3}, overlayTextColor, 0));
        card3.addView(hint("深色玻璃底上建议用亮色，选完进直播间即生效。"));
        page.addView(card3);
        animIn(card3, 2);

        LinearLayout card4 = card();
        card4.addView(label("侧边折叠条颜色"));
        card4.addView(colorRow(new int[]{0xFFFF4D4D, 0xFFFF9A3D, 0xFF35C759,
                0xFF3B82F6, 0xFF8B5CF6, 0xFF22D3EE}, tabBarColor, 1));
        card4.addView(hint("收起悬浮窗后露在屏幕边缘的那条，自动加深描边。"));
        page.addView(card4);
        animIn(card4, 3);
        return page;
    }

    /** 颜色选择行：0=文字色 1=侧边条色 */
    private LinearLayout colorRow(int[] colors, int current, final int kind) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < colors.length; i++) {
            if (i % 6 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(6), 0, dp(6));
                wrap.addView(row);
            }
            final int cc = colors[i];
            final boolean active = cc == current;
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(cc);
            d.setStroke(dp(active ? 3 : 1), active ? 0xFFFFFFFF : 0x33FFFFFF);
            dot.setBackground(d);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (kind == 0) overlayTextColor = cc;
                    else tabBarColor = cc;
                    saveAndRedraw();
                }
            });
            dot.setLayoutParams(dotLp());
            row.addView(dot);
        }
        return wrap;
    }

    /** ===== 页 5：我的 ===== */
    private View pageMine() {
        LinearLayout page = scrollPage();
        page.addView(text("我的", 18, 0xFFE8ECF1, true));

        LinearLayout card1 = card();
        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = text("豆", 18, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(round(accent, dp(22)));
        authorRow.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, 0, 0);
        info.addView(text("豆包", 15, 0xFFE8ECF1, true));
        info.addView(text("作者 · 点这里打开豆包官网", 11, 0xFF8B96A5, false));
        authorRow.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = text("↗", 15, 0xFF8B96A5, false);
        authorRow.addView(arrow);
        authorRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(DOUBAO);
            }
        });
        card1.addView(authorRow);

        Button exportLog = solidButton("导出日志（txt）");
        exportLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportLogFile();
            }
        });
        card1.addView(exportLog);

        TextView clearLog = ghostButton("清空日志");
        clearLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    getContentResolver().call(ConfigStore.URI, "clearlog", null, null);
                } catch (Throwable ignore) {
                }
                toast("日志已清空");
            }
        });
        card1.addView(clearLog);

        TextView gh = ghostButton("仓库：" + GITHUB.replace("https://github.com/", ""));
        gh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(GITHUB);
            }
        });
        card1.addView(gh);

        page.addView(card1);
        animIn(card1, 0);

        LinearLayout card2 = card();
        card2.addView(label("主题色（12 色，点一下切换）"));
        int[] palette = {0xFF3B82F6, 0xFF6366F1, 0xFFA855F7, 0xFFEC4899,
                0xFFEF4444, 0xFFF97316, 0xFFF59E0B, 0xFF84CC16,
                0xFF22C55E, 0xFF14B8A6, 0xFF06B6D4, 0xFF64748B};
        card2.addView(colorGrid(palette, true));

        Button dyn = solidButton("从壁纸取色（仿 Material You 动态取色）");
        dyn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int c = pickFromWallpaper();
                if (c == 0) {
                    toast("取色失败，换个壁纸再试");
                    return;
                }
                accent = c;
                saveAndRedraw();
            }
        });
        card2.addView(dyn);

        card2.addView(label("背景"));
        int[] bgsColors = {0xFF0E1116, 0xFF14181F, 0xFF1A1F27, 0xFF000000,
                0xFF0B1020, 0xFF12100E};
        card2.addView(colorGrid(bgsColors, false));

        card2.addView(label("玻璃效果"));
        swGlass = addSwitch(card2, "液态玻璃（背景模糊 + 半透卡片）", glassOn);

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
                saveAndRedraw();
            }
        });
        card2.addView(resetBg);
        page.addView(card2);
        animIn(card2, 1);

        // 作者平台主页
        LinearLayout card3 = card();
        card3.addView(text("雨说体育徐静雨 · 平台主页", 13, 0xFFE8ECF1, true));
        card3.addView(hint("点任意一行跳转对应平台"));
        addPlatform(card3, "B站", "雨说体育徐静雨",
                "https://space.bilibili.com/306936843");
        addPlatform(card3, "bilibili 直播间", "21669525",
                "https://live.bilibili.com/21669525");
        addPlatform(card3, "微博", "雨说体育徐静雨",
                "https://weibo.com/u/2607719317");
        addPlatform(card3, "抖音", "搜索「" + KEYWORD + "」",
                "https://www.douyin.com/search/" + Uri.encode(KEYWORD));
        addPlatform(card3, "快手", "搜索「" + KEYWORD + "」",
                "https://www.kuaishou.com/search/video?searchKey=" + Uri.encode(KEYWORD));
        addPlatform(card3, "小红书", "搜索「" + KEYWORD + "」",
                "https://www.xiaohongshu.com/search_result?keyword=" + Uri.encode(KEYWORD));
        addPlatform(card3, "看东方 / 百视TV", "搜索「" + KEYWORD + "」",
                "https://www.bestv.com.cn/");
        page.addView(card3);
        animIn(card3, 2);

        LinearLayout card4 = card();
        card4.addView(text("版本 " + versionName(), 13, 0xFFE8ECF1, false));
        card4.addView(hint("每次更新 versionName +0.1，versionCode +1"));
        page.addView(card4);

        page.addView(saveButton());
        return page;
    }

    private void addPlatform(LinearLayout parent, String platform, String handle, String url) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.avatar);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        row.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), 0, 0, 0);
        col.addView(text(platform, 12, 0xFFE8ECF1, true));
        col.addView(text(handle, 11, 0xFF8B96A5, false));
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(text("›", 14, 0xFF6B7684, false));

        final String link = url;
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(link);
            }
        });
        parent.addView(row);
    }

    private LinearLayout.LayoutParams dotLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
        lp.rightMargin = dp(12);
        return lp;
    }

    private View colorDot(int color, final boolean isAccent) {
        TextView dot = new TextView(this);
        dot.setBackground(round(color, dp(16)));
        final int cc = color;
        dot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isAccent) accent = cc;
                else {
                    bgColor = cc;
                    bgUri = "";
                }
                saveAndRedraw();
            }
        });
        dot.setOnTouchListener(new android.view.View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(1.15f).scaleY(1.15f).setDuration(120).start();
                } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(300)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
                }
                return false;
            }
        });
        return dot;
    }

    /** 一键：只切「档位」，绝不改动用户原来的房间/间隔/文案配置 */
    private void startOneClick() {
        ConfigStore.Config cfg = ConfigStore.load(this);
        cfg.enabled = true;
        cfg.oneClick = true;
        cfg.normalArmed = false;
        cfg.oneClickRoom = 21669525L;
        cfg.onSeq = cfg.onSeq + 1;
        ConfigStore.writeJson(this, cfg.toJson());
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(false);
        syncingSwitch = false;
        if (!isModuleAlive()) {
            toast("模块未启动，请先在 LSPosed 里启用并勾选 B站，然后重启 B站");
        }
        openLiveRoom();
    }

    /** 直接拉起 B站 的直播间 */
    private void openLiveRoom() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("bilibili://live/21669525"));
            i.setPackage("tv.danmaku.bili");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://live.bilibili.com/21669525")));
            } catch (Throwable t2) {
                toast("打不开 B站，请确认已安装");
            }
        }
    }

    /** 模块报活时间戳 → 是否已启动 */
    private boolean isModuleAlive() {
        long ts = getSharedPreferences("blth_alive", MODE_PRIVATE).getLong("ts", 0L);
        return System.currentTimeMillis() - ts < 180000L;
    }

    private void refreshModuleState() {
        if (tvModule == null || moduleDot == null) return;
        boolean on = ConfigStore.load(this).enabled;
        boolean alive = isModuleAlive();
        int color;
        String txt;
        if (!on) {
            color = 0xFF6B7684;
            txt = "已停止发送";
        } else if (alive) {
            color = 0xFF22C55E;
            txt = "模块：已启动";
        } else {
            color = 0xFFEF4444;
            txt = "模块：未启动（LSPosed 未启用或没重启 B站）";
        }
        tvModule.setText(txt);
        tvModule.setTextColor(color);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(5));
        moduleDot.setBackground(d);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从徐静雨页等地方返回时，总开关按最新配置同步（总开关 = 普通模式在跑）
        ConfigStore.Config cur = ConfigStore.load(this);
        syncingSwitch = true;
        if (swPower != null) swPower.setChecked(cur.enabled && !cur.oneClick);
        syncingSwitch = false;
        refreshModuleState();
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast(url);
        }
    }

    private void saveAndRedraw() {
        ConfigStore.Config c = collect();
        ConfigStore.writeLocal(this, c.toJson());
        recreate();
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
            saveAndRedraw();
        }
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
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                v.animate().scaleX(1f).scaleY(1f).setDuration(300)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
                            }
                        }).start();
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

    private ConfigStore.Config collect() {
        ConfigStore.Config old = ConfigStore.load(this);
        ConfigStore.Config c = new ConfigStore.Config();
        // 运行态与计数一律沿用旧值：保存设置绝不能改开关/模式/序号
        c.enabled = old.enabled;
        c.oneClick = old.oneClick;
        c.normalArmed = old.normalArmed;
        c.onSeq = old.onSeq;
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
        c.overlayTextColor = overlayTextColor;
        c.tabBarColor = tabBarColor;
        c.bgUri = bgUri;
        c.bgColor = bgColor;
        c.glass = swGlass != null ? swGlass.isChecked() : old.glass;
        c.clearSeq = old.clearSeq;
        c.offSeq = old.offSeq;
        // 粉丝团数据不能因为「保存配置」被清掉
        c.fanRooms = new ArrayList<Long>(old.fanRooms);
        c.fanMedalsJson = old.fanMedalsJson;
        c.fanAccountsJson = old.fanAccountsJson;
        c.activeFan = old.activeFan;
        // 档位的模式与自定义文案一并保存，避免改动丢失
        c.oneClickRoom = old.oneClickRoom;
        c.oneClickMode = xuMode != null ? xuMode : old.oneClickMode;
        // 自定义多条：收集非空条目（单条 ≤30 字），第一条回填旧字段兼容
        c.oneClickCustoms.clear();
        if (xuCustomEdits != null) {
            for (EditText e : xuCustomEdits) {
                String s = e.getText().toString().trim();
                if (s.length() > 0 && s.length() <= 30) c.oneClickCustoms.add(s);
            }
        }
        if (c.oneClickCustoms.isEmpty()) {
            String fallback = old.oneClickCustom != null && old.oneClickCustom.trim().length() > 0
                    ? old.oneClickCustom.trim() : "来了";
            c.oneClickCustoms.add(fallback);
        }
        c.oneClickCustom = c.oneClickCustoms.get(0);
        c.oneIntervalMs = old.oneIntervalMs;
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

    private void addXuCustomRow(String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        final TextView idx = text(String.valueOf(xuCustomEdits.size() + 1), 11, 0xFF6B7684, false);
        idx.setWidth(dp(22));
        row.addView(idx);

        EditText et = new EditText(this);
        et.setText(value);
        et.setHint("第 " + (xuCustomEdits.size() + 1) + " 条弹幕");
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
                xuCustomRows.removeView(row);
                xuCustomEdits.remove(et);
                renumberXu();
            }
        });
        row.addView(del);

        xuCustomEdits.add(et);
        xuCustomRows.addView(row);
        renumberXu();
    }

    private void renumberXu() {
        for (int i = 0; i < xuCustomRows.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) xuCustomRows.getChildAt(i);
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
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(16), dp(16), dp(24));
        return page;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{glassOn ? 0xCC20262F : 0xE61A1F27, glassOn ? 0xB31A1F27 : 0xE61A1F27});
        gd.setCornerRadius(dp(18));
        gd.setStroke(dp(1), glassOn ? 0x33FFFFFF : 0x00000000);
        c.setBackground(gd);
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
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(100).start();
                } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(300)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
                }
                return false;
            }
        });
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
        return t;
    }

    /** 导航条玻璃底：上亮下暗的半透明渐变 + 1dp 白描边 */
    private GradientDrawable navGlass() {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x40FFFFFF, 0x14FFFFFF});
        d.setCornerRadius(dp(30));
        d.setStroke(Math.max(1, dp(1)), 0x55FFFFFF);
        return d;
    }

    /** 选中胶囊：强调色半透明 + 内高光 */
    private GradientDrawable pillGlass(int color) {
        int rgb = color & 0x00FFFFFF;
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{rgb | 0x99000000, rgb | 0x44000000});
        d.setCornerRadius(dp(26));
        d.setStroke(Math.max(1, dp(1)), 0x66FFFFFF);
        return d;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /** 真磨砂：窗口背景加模糊（Android 12+），配合半透卡片 */
    private void applyGlass() {
        try {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (glassOn && android.os.Build.VERSION.SDK_INT >= 31) {
                lp.flags |= android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius((int) (28 * getResources().getDisplayMetrics().density / 1.5f));
            } else {
                lp.flags &= ~android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            }
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }

    /** 12 色网格：6 个一行，两行 */
    private LinearLayout colorGrid(int[] colors, boolean isAccent) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < colors.length; i++) {
            if (i % 6 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(4), 0, dp(4));
                wrap.addView(row);
            }
            row.addView(colorDot(colors[i], isAccent), dotLp());
        }
        return wrap;
    }

    /** 从当前壁纸里挑一个最饱和的主色（仿 Material You 动态取色） */
    private int pickFromWallpaper() {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
            android.graphics.drawable.Drawable d = wm.getDrawable();
            if (d == null) return 0;
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(48, 96,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, 48, 96);
            d.draw(cv);
            int[] px = new int[48 * 96];
            bm.getPixels(px, 0, 48, 0, 0, 48, 96);
            bm.recycle();
            long[] acc = new long[24];
            int[] sample = new int[24];
            for (int p : px) {
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, bl = p & 0xFF;
                int max = Math.max(r, Math.max(g, bl));
                int min = Math.min(r, Math.min(g, bl));
                float sat = max == 0 ? 0 : (max - min) / (float) max;
                if (max < 60 || sat < 0.25f) continue;
                int hueBin = (int) (hueOf(r, g, bl) / 15) % 24;
                acc[hueBin] += (long) (sat * 100);
                sample[hueBin] += p;
            }
            int best = -1, cnt = 0;
            for (int i = 0; i < 24; i++) {
                if (acc[i] > cnt) {
                    cnt = (int) acc[i];
                    best = i;
                }
            }
            if (best < 0) return 0;
            int c0 = sample[best];
            int r = (c0 >> 16) & 0xFF, g = (c0 >> 8) & 0xFF, b0 = c0 & 0xFF;
            // 提亮/压暗到适合做主题色的亮度
            float lum = (0.299f * r + 0.587f * g + 0.114f * b0) / 255f;
            float k = lum < 0.55f ? 0.55f / Math.max(0.1f, lum) : 1f;
            if (lum > 0.75f) k = 0.75f / lum;
            int rr = Math.min(255, (int) (r * k)), gg = Math.min(255, (int) (g * k)),
                    bb = Math.min(255, (int) (b0 * k));
            return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static float hueOf(int r, int g, int b) {
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        if (d == 0) return 0;
        float h;
        if (max == r) h = ((g - b) / d) % 6;
        else if (max == g) h = (b - r) / d + 2;
        else h = (r - g) / d + 4;
        h *= 60;
        return h < 0 ? h + 360 : h;
    }

    private void applyBackground() {
        if (bgUri != null && bgUri.length() > 0) {
            try {
                InputStream is = getContentResolver().openInputStream(Uri.parse(bgUri));
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                if (bmp != null) {
                    root.setBackground(new android.graphics.drawable.BitmapDrawable(
                            getResources(), bmp));
                    return;
                }
            } catch (Throwable ignore) {
            }
        }
        root.setBackgroundColor(glassOn
                ? ((bgColor & 0x00FFFFFF) | 0xD9000000) : bgColor);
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

    /** 从模块日志文件导出 txt，并弹系统分享 */
    private void exportLogFile() {
        String log = "";
        try {
            Bundle b = getContentResolver().call(ConfigStore.URI, "readlog", null, null);
            if (b != null) log = b.getString("log");
        } catch (Throwable ignore) {
        }
        if (log == null || log.trim().length() == 0) {
            toast("还没有日志，先在 B站 里跑一会儿");
            return;
        }
        try {
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                    .format(new java.util.Date());
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            java.io.File f = new java.io.File(dir, "BLTH-log-" + stamp + ".txt");
            java.io.FileWriter w = new java.io.FileWriter(f, false);
            w.write(log);
            w.close();
            toast("已保存：" + f.getAbsolutePath());
            android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_SEND);
            it.setType("text/plain");
            it.putExtra(android.content.Intent.EXTRA_STREAM,
                    android.net.Uri.fromFile(f));
            it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(android.content.Intent.createChooser(it, "导出日志"));
        } catch (Throwable t) {
            toast("导出失败：" + t);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
