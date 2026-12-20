package com.blth.newdanmaku;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.lang.reflect.Method;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public final class DanmakuTask {

    public static final long[] DEFAULT_ROOMS = new long[]{22971736L, 1929354969L, 21669525L, 23966955L, 4945462L,
            23722638L, 13611387L, 2059863L, 25398130L, 3676295L, 25721937L, 506515L, 1718749125L,
            1738673759L, 32197497L, 1780365305L, 1881084481L, 122306L, 70292L, 23939275L, 2088946L,
            10485304L, 31731078L, 2160129L, 27288982L, 14552270L, 27742701L, 21520876L, 25918758L,
            1888541120L, 26297837L, 3715397L, 25678962L, 2448210L, 23567756L, 157713L, 24876215L, 22603245L,
            21842568L, 881519L, 4249838L, 5297962L, 1791699582L, 1774685703L, 30013108L, 24078537L, 865961L,
            30513533L, 22230707L, 23918645L, 32607684L, 22259633L, 24401076L, 27831438L, 22816111L, 544843L,
            23172269L, 1889484347L, 30791102L, 10339545L, 9530913L, 23205090L, 25415274L, 11409365L,
            7156976L, 4778539L, 12517803L, 9427247L, 1759875582L, 1833995193L, 25168691L, 139072L, 27839448L,
            5321739L, 1923353040L, 1708410708L, 22950495L, 1816694309L, 5084304L, 23866607L, 1866954239L,
            30187629L, 12770317L, 25123657L, 21780687L, 1975559629L, 1924296466L, 7851379L, 22051372L,
            21369082L, 545190L, 27810976L, 1063868L, 23224057L, 3627679L, 22473713L, 23048293L, 23419996L,
            1860192L, 1948971501L, 31306322L, 26470254L, 441396L, 4888267L, 30708084L, 22661476L, 31420669L,
            1785945952L, 21310114L, 200601L, 30790643L, 1933652860L, 5019582L, 733747L, 22647542L, 7979923L,
            3971337L, 1851655406L, 21209682L, 22480286L, 32605023L, 15014902L, 10137552L, 98188L, 32352630L,
            1975891327L, 27911922L, 5995961L, 21336766L, 30690158L, 1899230886L, 6942565L, 25361609L,
            22668114L, 25384898L, 2907165L, 7439898L, 22615207L, 23391476L, 25995100L, 1022803L, 23700595L,
            30810251L, 832274L, 1279577L, 10569420L, 907059L, 25267637L, 31649125L, 23584368L, 25192283L,
            1916951628L, 3131036L, 23954842L, 27658544L, 1829183828L, 27647083L, 25942348L, 544586L,
            21551548L, 32318220L, 26055171L, 1839142790L, 22707698L, 21437825L, 24532073L, 1539733L,
            21878574L, 21663890L, 24817751L, 1884223861L, 22334134L, 27501363L, 1393938L, 1199157L,
            23058934L, 14073160L, 1736192619L, 26470230L, 22915753L, 5867219L, 32028260L, 30403778L,
            1847878599L, 24291640L, 25303624L, 4642679L, 22627423L, 3933559L, 8469040L, 24049582L, 26998019L,
            21017005L, 9946868L, 1889487487L, 4089610L, 92133L, 1361615L, 22504289L, 7223493L, 883151L,
            1817648694L, 1942247224L, 1609760L, 1828271160L, 10951969L, 22529805L, 1892865686L};
    private static final long START_DELAY_MS = 5000L;

    /** ===== 以下全部由模块配置（ContentProvider 里的 JSON）驱动 ===== */
    private static long[] ROOMS = DEFAULT_ROOMS;

    /** 内置 208 房（给界面展示/切换用） */
    public static java.util.List<Long> builtinRooms() {
        java.util.List<Long> l = new java.util.ArrayList<Long>();
        for (long r : DEFAULT_ROOMS) l.add(r);
        return l;
    }
    private static long INTERVAL_MS = 1000L;
    private static int PER_ROOM = 10;
    private static long[] FINAL_ROOMS = new long[]{21669525L};
    private static long FINAL_INTERVAL_MS = 60000L;
    private static boolean SKIP_LIVE = true;
    private static boolean USE_PROGRESS = true;
    private static boolean FINAL_ENABLED = true;
    private static String[] sTexts;

    /** 请求头只留通用项，不再携带任何写死的账号/设备指纹 */
    private static final String[][] HEADERS = new String[][]{
            {"User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"},
            {"Referer", "https://live.bilibili.com/"},
            {"Origin", "https://live.bilibili.com"}
    };

    private static ClassLoader sCl;

    /** ===== 当天已发记录（SharedPreferences，按日期分键，跨天自动失效） ===== */
    private static final String SP_NAME = "blth_auto_progress";
    private static Context sApp;
    private static Set<String> sDone = new HashSet<String>();

    private static int sOffSeq = -1;
    private static int sOnSeq = -1;
    private static volatile boolean sRunning = false;
    private static volatile boolean sRestartPending = false;
    private static final Object RUN_LOCK = new Object();

    /** 每 60 秒向模块 App 报一次到：App 用它判断模块是否真的被 LSPosed 加载 */
    public static void startPing() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        Context c = app();
                        if (c != null) {
                            c.getContentResolver().call(ConfigStore.URI, "ping", null, null);
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(60000L);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "blth-ping");
        t.setDaemon(true);
        t.start();
    }

    /**
     * 关闭通道：每 1.5 秒读一次配置。
     * App 点了「一键关闭」或悬浮窗点了关闭，offSeq 变化 / enabled=false，
     * 这里就立刻停发送并销毁悬浮窗。
     */
    public static void startWatch() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(800L);
                } catch (InterruptedException ignored) {
                }
                while (true) {
                    try {
                        Context c = app();
                        if (c != null) {
                            ConfigStore.Config cfg = ConfigStore.load(c);
                            if (!cfg.loadedOk) {
                                // 读不到配置：什么都不做，绝不能当成「开启」或默认配置
                                try {
                                    Thread.sleep(1000L);
                                } catch (Throwable ignored) {
                                }
                                continue;
                            }
                            if (sOffSeq < 0) {
                                sOffSeq = cfg.offSeq;
                                sOnSeq = cfg.onSeq;
                            }
                            // 关闭指令：只影响「本次运行」，不动任何用户配置
                            if (cfg.offSeq != sOffSeq) {
                                sOffSeq = cfg.offSeq;
                                sStop = true;
                                sRestartPending = false;
                                sPaused = false;
                                LogOverlay.destroyPanel();
                                LogOverlay.log(MainHook.TAG + " 收到关闭指令，已停发送并摘掉悬浮窗");
                            }
                            // 开启指令：重新把任务和面板拉起来
                            if (cfg.onSeq != sOnSeq) {
                                sOnSeq = cfg.onSeq;
                                // 先让旧循环停掉，再按新配置重开（切换模式必须这样）
                                sStop = true;
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        long t0 = System.currentTimeMillis();
                                        while (sRunning && System.currentTimeMillis() - t0 < 1500L) {
                                            try {
                                                Thread.sleep(100L);
                                            } catch (InterruptedException ignored) {
                                            }
                                        }
                                        if (sRunning) {
                                            // 旧循环还没退干净（比如正卡在一次网络请求里）：
                                            // 挂一个重开标记，它退出时会自动按新配置重开
                                            sRestartPending = true;
                                            LogOverlay.log(MainHook.TAG + " 收到开启指令，等待旧任务退出后重开");
                                            return;
                                        }
                                        sStop = false;
                                        sPaused = false;
                                        LogOverlay.revive(app());
                                        LogOverlay.log(MainHook.TAG + " 收到开启指令，按新配置重新开始");
                                        startRun(0L);
                                    }
                                }, "blth-restart").start();
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(1000L);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "blth-watch");
        t.setDaemon(true);
        t.start();
    }

    private static Context app() {
        if (sApp != null) return sApp;
        try {
            Object a = XposedHelpers.callStaticMethod(
                    XposedHelpers.findClass("android.app.AndroidAppHelper", sCl),
                    "currentApplication");
            if (a instanceof Context) sApp = (Context) a;
        } catch (Throwable ignored) {
        }
        if (sApp == null) {
            try {
                Object a = Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
                if (a instanceof Context) sApp = (Context) a;
            } catch (Throwable ignored) {
            }
        }
        return sApp;
    }

    private static String todayKey() {
        return "done_" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    private static void loadDone() {
        sDone = new HashSet<String>();
        if (!USE_PROGRESS) return;
        Context c = app();
        if (c == null) return;
        Set<String> s = c.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
                .getStringSet(todayKey(), null);
        if (s != null) sDone.addAll(s);
    }

    private static boolean isDone(long room) {
        return USE_PROGRESS && sDone.contains(Long.toString(room));
    }

    private static void markDone(long room) {
        if (!USE_PROGRESS) return;
        String k = Long.toString(room);
        if (!sDone.add(k)) return;
        Context c = app();
        if (c == null) return;
        Set<String> copy = new HashSet<String>(sDone);
        c.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(todayKey(), copy).apply();
    }

    /** 清空当天记录，想当天重跑就调用它 */
    public static void clearDone() {
        sDone.clear();
        Context c = app();
        if (c == null) return;
        c.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
                .edit().remove(todayKey()).apply();
        LogOverlay.log(MainHook.TAG + " 已清空当天发送记录");
    }

    private DanmakuTask() {
    }

    private static volatile boolean sPaused = false;
    private static volatile boolean sStop = false;

    public static boolean togglePause() {
        sPaused = !sPaused;
        LogOverlay.log(MainHook.TAG + " 暂停状态=" + sPaused);
        return sPaused;
    }

    /** 手动测试一次点赞（wbi 签名是否通） */
    public static void likeTest(final long room) {
        if (room <= 0L) {
            LogOverlay.log(MainHook.TAG + " 点赞：还没有目标房间");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String ck = "";
                try {
                    Object client = XposedHelpers.newInstance(
                            XposedHelpers.findClass("okhttp3.OkHttpClient", sCl), new Object[0]);
                    ck = SendAuth.fromClient(client, sCl);
                } catch (Throwable ignored) {
                }
                if (ck.isEmpty()) {
                    Context c = app();
                    if (c != null) ck = SendAuth.cookie(c);
                }
                LogOverlay.log(MainHook.TAG + " 点赞测试 " + WbiLike.like(room, 1, ck));
            }
        }, "blth-like").start();
    }

    public static void stopTask() {
        sStop = true;
        sRestartPending = false;
        sPaused = false;
        LogOverlay.log(MainHook.TAG + " 任务已停止");
    }

    /** 停止后重新开始：等上一轮线程真的退出再启动，避免"点了没反应" */
    public static void restart() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                long t0 = System.currentTimeMillis();
                while (sRunning && System.currentTimeMillis() - t0 < 8000L) {
                    try {
                        Thread.sleep(120L);
                    } catch (InterruptedException ignored) {
                    }
                }
                sPaused = false;
                sStop = false;
                sRunning = false;
                sRestartPending = false;
                LogOverlay.log(MainHook.TAG + " 任务重新开始");
                startRun(0L);
            }
        }, "blth-restart").start();
    }

    private static void waitIfPaused() {
        while (sPaused && !sStop) {
            try {
                Thread.sleep(500L);
            } catch (InterruptedException ignored) {
            }
        }
    }

    /** 用 su 给 B站 一次性授权「显示在其他应用上层」，供系统悬浮窗使用 */
    private static void grantOverlay() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "appops set tv.danmaku.bili SYSTEM_ALERT_WINDOW allow"});
            p.waitFor();
            LogOverlay.log(MainHook.TAG + " 悬浮窗权限已尝试授权");
        } catch (Throwable t) {
            LogOverlay.log(MainHook.TAG + " su 授权失败: " + t);
        }
    }

    public static void install(ClassLoader cl) {
        sCl = cl;
        sStop = false;
        sPaused = false;
        installMedalProbe(cl);
        new Thread(new Runnable() {
            @Override
            public void run() {
                grantOverlay();
                try {
                    Thread.sleep(1500L);
                } catch (InterruptedException ignored) {
                }
                Context c = app();
                if (c != null) LogOverlay.init(c);
            }
        }).start();
        startRun(START_DELAY_MS);
    }

    /** 可反复调用的运行入口：关闭后再开启不会重复跑 */
    public static void startRun(final long delayMs) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ignored) {
                }
                synchronized (RUN_LOCK) {
                    if (sRunning) {
                        sRestartPending = true;
                        return;
                    }
                    sRunning = true;
                    sStop = false;
                    sRestartPending = false;
                }
                try {
                    Object client = XposedHelpers.newInstance(
                            XposedHelpers.findClass("okhttp3.OkHttpClient", sCl), new Object[0]);
                    Method newCall = null;
                    Class<?> reqCls = XposedHelpers.findClass("okhttp3.Request", sCl);
                    for (Method m : client.getClass().getDeclaredMethods()) {
                        Class<?>[] pt = m.getParameterTypes();
                        if (pt.length == 1 && pt[0] == reqCls) {
                            newCall = m;
                            break;
                        }
                    }
                    if (newCall == null) {
                        LogOverlay.log(MainHook.TAG + " DanmakuTask 找不到 newCall");
                        return;
                    }
                    LogOverlay.log(MainHook.TAG + " DanmakuTask 全量开始 " + ROOMS.length
                            + "个房 每房" + PER_ROOM + "条 间隔" + INTERVAL_MS + "ms");
                    runAll(client, newCall);
                    LogOverlay.log(MainHook.TAG + " DanmakuTask 全量流程结束");
                } catch (Throwable t) {
                    LogOverlay.log(MainHook.TAG + " DanmakuTask 失败: " + t);
                } finally {
                    boolean again;
                    synchronized (RUN_LOCK) {
                        sRunning = false;
                        again = sRestartPending && !sStop;
                        sRestartPending = false;
                    }
                    if (again) startRun(0L);
                }
            }
        }).start();
    }


    private static final Object LOCK = new Object();
    private static boolean sMedalDone = false;
    private static String sMedalUrl;
    private static List<String> sMedalNames;
    private static List<String> sMedalValues;

    private static String readBody(Object body) {
        try {
            Object buf = XposedHelpers.newInstance(
                    XposedHelpers.findClass("okio.Buffer", sCl), new Object[0]);
            XposedHelpers.callMethod(body, "writeTo", buf);
            return (String) XposedHelpers.callMethod(buf, "readUtf8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static void installMedalProbe(final ClassLoader cl) {
        try {
            final Class<?> reqCls = XposedHelpers.findClass("okhttp3.Request", cl);
            Class<?> clientCls = XposedHelpers.findClass("okhttp3.OkHttpClient", cl);
            int hooked = 0;
            for (Method m : clientCls.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && pt[0] == reqCls) {
                    de.robv.android.xposed.XposedBridge.hookMethod(m,
                            new de.robv.android.xposed.XC_MethodHook() {
                                @Override
                                protected void beforeHookedMethod(MethodHookParam p) {
                                    medalCapture(p);
                                }
                            });
                    hooked++;
                }
            }
            LogOverlay.log(MainHook.TAG + " MedalProbe 挂载 命中=" + hooked);
        } catch (Throwable t) {
            LogOverlay.log(MainHook.TAG + " MedalProbe 失败: " + t);
        }
    }

    private static void medalCapture(de.robv.android.xposed.XC_MethodHook.MethodHookParam p) {
        try {
            Object req = p.args[0];
            if (req == null) return;
            String url = String.valueOf(XposedHelpers.callMethod(req, "url"));
            String lower = url.toLowerCase();
            if (!lower.contains("medal")) return;
            if (!url.contains("sign=")) return;

            Object body = null;
            try {
                body = XposedHelpers.callMethod(req, "body");
            } catch (Throwable ignored) {
            }
            if (body != null && readBody(body).length() > 0) return;

            List<String> names = new ArrayList<>();
            List<String> values = new ArrayList<>();
            Object headers = XposedHelpers.callMethod(req, "headers");
            int n = (Integer) XposedHelpers.callMethod(headers, "size");
            for (int i = 0; i < n; i++) {
                names.add(String.valueOf(XposedHelpers.callMethod(headers, "name", i)));
                values.add(String.valueOf(XposedHelpers.callMethod(headers, "value", i)));
            }

            synchronized (LOCK) {
                if (sMedalDone) return;
                sMedalDone = true;
                sMedalUrl = url;
                sMedalNames = names;
                sMedalValues = values;
            }
            LogOverlay.log(MainHook.TAG + " MedalProbe 已存 url长度=" + url.length());
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    replayMedal();
                }
            });
            t.start();
        } catch (Throwable t) {
            LogOverlay.log(MainHook.TAG + " MedalProbe 抓取失败: " + t);
        }
    }

    private static void replayMedal() {
        try {
            Object client = XposedHelpers.newInstance(
                    XposedHelpers.findClass("okhttp3.OkHttpClient", sCl), new Object[0]);
            Class<?> builderCls = XposedHelpers.findClass("okhttp3.Request$Builder", sCl);
            Object b = XposedHelpers.newInstance(builderCls, new Object[0]);
            XposedHelpers.callMethod(b, "url", sMedalUrl);
            for (int i = 0; i < sMedalNames.size(); i++) {
                String k = sMedalNames.get(i);
                if ("Content-Length".equalsIgnoreCase(k)) continue;
                if ("Transfer-Encoding".equalsIgnoreCase(k)) continue;
                XposedHelpers.callMethod(b, "addHeader", k, sMedalValues.get(i));
            }
            XposedHelpers.callMethod(b, "get");
            Object newReq = XposedHelpers.callMethod(b, "build");

            Object ret = XposedHelpers.callMethod(client, "newCall", newReq);
            Object resp = XposedHelpers.callMethod(ret, "execute");
            int code = (Integer) XposedHelpers.callMethod(resp, "code");
            Object rb = XposedHelpers.callMethod(resp, "body");
            String rs = String.valueOf(XposedHelpers.callMethod(rb, "string"));
            LogOverlay.log(MainHook.TAG + " MedalProbe HTTP " + code + " 长度=" + rs.length());

            java.util.regex.Pattern pr = java.util.regex.Pattern.compile("\"room_id\":(\\d+)");
            java.util.regex.Pattern pt = java.util.regex.Pattern.compile("\"target_id\":(\\d+)");
            java.util.regex.Matcher mr = pr.matcher(rs);
            java.util.regex.Matcher mt = pt.matcher(rs);
            int cnt = 0;
            while (mr.find() && cnt < 60) {
                String rid = mr.group(1);
                String pid = mt.find() ? mt.group(1) : "?";
                LogOverlay.log(MainHook.TAG + " 勋章 room=" + rid + " up=" + pid);
                cnt++;
            }
            LogOverlay.log(MainHook.TAG + " MedalProbe 解析条数=" + cnt);
        } catch (Throwable t) {
            LogOverlay.log(MainHook.TAG + " MedalProbe 重放失败: " + t);
        }
    }

    /** 10 条短颜文字，按顺序轮换，避免同房连发重复被判重 */
    private static final String[] TEXTS = {
            "(｀・ω・´)",
            "(๑•̀ㅂ•́)و",
            "(´･ω･`)",
            "(・∀・)",
            "(￣▽￣)",
            "(´∀｀)",
            "(｡･ω･｡)",
            "(≧▽≦)",
            "(´▽｀)",
            "(・ω・)"
    };

    private static int sTextIdx = 0;
    private static int sSecond = 0;
    private static boolean SECOND_TEXT = false;   // 一键档位：文案不用固定列表
    private static String ONE_MODE = "seq";        // seq / time / custom
    private static String ONE_CUSTOM = "";
    private static String[] ONE_CUSTOMS = null;    // 自定义多条：逐条轮换
    private static int oneCustomIdx = 0;
    private static int sSeq = 0;

    private static synchronized String nextText() {
        if (SECOND_TEXT) {
            if ("time".equals(ONE_MODE)) {
                return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
            }
            if ("custom".equals(ONE_MODE)) {
                if (ONE_CUSTOMS != null && ONE_CUSTOMS.length > 0) {
                    String t = ONE_CUSTOMS[oneCustomIdx % ONE_CUSTOMS.length];
                    oneCustomIdx++;
                    return t;
                }
                return ONE_CUSTOM == null || ONE_CUSTOM.length() == 0 ? "1" : ONE_CUSTOM;
            }
            return String.valueOf(++sSeq);   // 1,2,3,4… 每秒叠加
        }
        String[] arr = sTexts != null && sTexts.length > 0 ? sTexts : TEXTS;
        String t = arr[sTextIdx % arr.length];
        sTextIdx++;
        return t;
    }

    /** 普通模式间隔：每次发送前实时读一次配置，改了间隔下一次就生效 */
    private static void sleepInterval() {
        long ms = INTERVAL_MS;
        ConfigStore.Config live = liveConfig();
        if (live != null && !live.oneClick) ms = Math.max(200L, live.intervalMs);
        sleepQuiet(ms);
    }

    private static int parseCode(String line) {
        try {
            int i = line.indexOf("code\":");
            if (i < 0) return -99999;
            int start = i + 6;
            int end = start;
            while (end < line.length()
                    && (Character.isDigit(line.charAt(end)) || line.charAt(end) == '-')) {
                end++;
            }
            return Integer.parseInt(line.substring(start, end));
        } catch (Throwable t) {
            return -99999;
        }
    }

    private static String getText(Object client, Method newCall, String url) {
        try {
            Class<?> builderCls = XposedHelpers.findClass("okhttp3.Request$Builder", sCl);
            Object b = XposedHelpers.newInstance(builderCls, new Object[0]);
            XposedHelpers.callMethod(b, "url", url);
            for (String[] h : HEADERS) {
                XposedHelpers.callMethod(b, "addHeader", h[0], h[1]);
            }
            XposedHelpers.callMethod(b, "get");
            Object newReq = XposedHelpers.callMethod(b, "build");
            Object ret = newCall.invoke(client, newReq);
            Object resp = XposedHelpers.callMethod(ret, "execute");
            Object rb = XposedHelpers.callMethod(resp, "body");
            return String.valueOf(XposedHelpers.callMethod(rb, "string"));
        } catch (Throwable t) {
            return "";
        }
    }

    private static String getRoomInfo(Object client, Method newCall, long room) {
        return getText(client, newCall,
                "https://api.live.bilibili.com/room/v1/Room/get_info?room_id=" + room);
    }

    private static String sNameCacheRoom = "";
    private static String sNameCacheName = "";

    private static String anchorName(Object client, Method newCall, long room) {
        if (String.valueOf(room).equals(sNameCacheRoom)) return sNameCacheName;
        String rs = getText(client, newCall,
                "https://api.live.bilibili.com/live_user/v1/UserInfo/get_anchor_in_room?roomid="
                        + room);
        String name = "";
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"uname\":\"([^\"]*)\"", java.util.regex.Pattern.UNICODE_CASE)
                    .matcher(rs);
            if (m.find()) {
                name = m.group(1);
                if (name.length() > 8) name = name.substring(0, 8) + "…";
            }
        } catch (Throwable ignored) {
        }
        sNameCacheRoom = String.valueOf(room);
        sNameCacheName = name;
        return name;
    }

    private static String roomLabel(Object client, Method newCall, long room) {
        String n = anchorName(client, newCall, room);
        return n.isEmpty() ? ("房间" + room) : ("房间" + room + "(" + n + ")");
    }

    private static int liveStatus(Object client, Method newCall, long room) {
        String rs = getRoomInfo(client, newCall, room);
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"live_status\":(\\d+)").matcher(rs);
            if (m.find()) return Integer.parseInt(m.group(1));
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static int sendCode(Object client, Method newCall, long room, String text) {
        return parseCode(sendOnce(client, newCall, room, text));
    }

    private static int sendBatch(Object client, Method newCall, long room, int count) {
        int ok = 0;
        for (int i = 0; i < count; i++) {
            waitIfPaused();
            if (sStop) return ok;
            sleepInterval();
            String text = nextText();
            LogOverlay.progress(ok + 1, count, text);
            int code = sendCode(client, newCall, room, text);
            if (code == 0) {
                ok++;
            } else {
                LogOverlay.log(MainHook.TAG + " 房间" + room + " 第" + (i + 1)
                        + "条失败 code=" + code + " msg=" + text);
            }
        }
        return ok;
    }

    private static String lsDesc(int ls) {
        if (ls == 1) return "开播中";
        if (ls < 0) return "状态查询失败";
        return "状态" + ls;
    }

    private static boolean accountCode(int code) {
        return code == -403 || code == 10023 || code == 10024;
    }

    private static boolean applyConfig() {
        ConfigStore.Config c = ConfigStore.load(app());
        if (c == null || !c.loadedOk) {
            LogOverlay.log(MainHook.TAG + " 读不到模块配置（来源=" + ConfigStore.lastSource
                    + "），保持关闭（不发送）");
            return false;
        }
        LogOverlay.log(MainHook.TAG + " 读配置 来源=" + ConfigStore.lastSource
                + " enabled=" + c.enabled + " 模式=" + (c.oneClick ? "徐静雨" : "普通")
                + " normalArmed=" + c.normalArmed + " 房间列表=" + c.rooms.size()
                + " onSeq=" + c.onSeq + " offSeq=" + c.offSeq);
        if (!c.enabled) {
            LogOverlay.log(MainHook.TAG + " 配置是关闭状态，不发送");
            return false;
        }
        if (!c.oneClick && !c.normalArmed) {
            // 普通模式（遍历房间列表）必须由用户明确开启过；旧配置/异常写回 enabled=true 时绝不自动群发
            LogOverlay.log(MainHook.TAG + " 普通模式未明确开启（normalArmed=false），"
                    + "不发送，防止删后台后回落成群发。要发普通模式请在界面重新打开总开关");
            return false;
        }
        if (!c.oneClick && c.rooms.isEmpty()) {
            LogOverlay.log(MainHook.TAG + " 房间列表为空，不发送（请先在设置里添加房间）");
            return false;
        }
        SECOND_TEXT = false;
        PER_ROOM = c.totalPerRoom();
        INTERVAL_MS = Math.max(200L, c.intervalMs);
        if (!c.finalRooms.isEmpty()) {
            FINAL_ROOMS = new long[c.finalRooms.size()];
            for (int i = 0; i < FINAL_ROOMS.length; i++) FINAL_ROOMS[i] = c.finalRooms.get(i);
        }
        FINAL_INTERVAL_MS = Math.max(1000L, c.finalIntervalMs);
        SKIP_LIVE = c.skipLive;
        USE_PROGRESS = c.useProgress;
        FINAL_ENABLED = c.finalEnabled;

        // 一键模式只是一个「档位」：这里临时改运行时参数，
        // 绝不回写配置——关掉后用户原来的房间/间隔/文案原样恢复。
        if (c.oneClick) {
            long xr = c.oneClickRoom > 0 ? c.oneClickRoom : 21669525L;
            ROOMS = new long[]{xr};
            FINAL_ROOMS = new long[]{xr};
            FINAL_ENABLED = false;   // 常驻循环不再叠加，避免一个房一秒发两条
            INTERVAL_MS = Math.max(500L, c.oneIntervalMs);
            PER_ROOM = 1;
            USE_PROGRESS = false;    // 档位下不做当天去重，从第 1 条直接开始
            SECOND_TEXT = true;
            ONE_MODE = c.oneClickMode;
            ONE_CUSTOM = c.oneClickCustom;
            ONE_CUSTOMS = c.oneClickCustoms != null && !c.oneClickCustoms.isEmpty()
                    ? c.oneClickCustoms.toArray(new String[0]) : null;
            oneCustomIdx = 0;
            sSeq = 0;
            LogOverlay.log(MainHook.TAG + " 一键档位：" + xr + " 每条间隔" + INTERVAL_MS + "ms 内容模式=" + ONE_MODE);
        } else {
            ROOMS = new long[c.rooms.size()];
            for (int i = 0; i < ROOMS.length; i++) ROOMS[i] = c.rooms.get(i);
        }
        if (!c.texts.isEmpty()) {
            sTexts = new String[c.texts.size()];
            for (int i = 0; i < sTexts.length; i++) sTexts[i] = c.texts.get(i);
        }
        maybeClearProgress(c.clearSeq);
        LogOverlay.log(MainHook.TAG + " 配置载入 房" + ROOMS.length + " 每房"
                + PER_ROOM + "条 间隔" + INTERVAL_MS + "ms 文案" + (sTexts == null ? 0 : sTexts.length) + "条");
        return true;
    }

    /** App 里点了「清空今日发送记录」→ clearSeq+1，这里发现新值就把今天进度删掉 */
    private static void maybeClearProgress(int seq) {
        Context c = app();
        if (c == null || seq <= 0) return;
        try {
            SharedPreferences sp = c.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
            int last = sp.getInt("clearSeq", 0);
            if (seq > last) {
                sp.edit().putInt("clearSeq", seq).remove(todayKey()).apply();
                sDone = new HashSet<String>();
                LogOverlay.clearLines();
                XposedBridge.log(MainHook.TAG + " 已清空今日记录（seq=" + seq + "）");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把第几条 / 错误码报给 App，界面上直接能看到是否还在跑 */
    private static void reportStat(int n, int code, String text) {
        Context c = app();
        if (c == null) return;
        try {
            Bundle b = new Bundle();
            b.putInt("n", n);
            b.putInt("code", code);
            b.putString("text", text);
            c.getContentResolver().call(ConfigStore.URI, "stat", null, b);
        } catch (Throwable ignored) {
        }
    }

    private static ConfigStore.Config liveConfig() {
        try {
            ConfigStore.Config live = ConfigStore.load(app());
            return live != null && live.loadedOk ? live : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 分 200ms 小步睡，任何一步收到 sStop 都能立刻醒 */
    private static void sleepQuiet(long ms) {
        long wait = ms;
        while (wait > 0 && !sStop) {
            long step = Math.min(200L, wait);
            try {
                Thread.sleep(step);
            } catch (InterruptedException ignored) {
            }
            wait -= step;
            if (sPaused) waitIfPaused();
        }
    }

    /** 徐静雨模式：无限循环发一个房，每轮实时读配置（间隔/内容/房间/开关改了立刻生效） */
    private static void oneLoop(Object client, Method newCall) {
        long room = ROOMS.length > 0 ? ROOMS[0] : 21669525L;
        String label = roomLabel(client, newCall, room);
        LogOverlay.setRoom(room, label, 0);
        LogOverlay.log(MainHook.TAG + " 徐静雨模式开始 房间" + room + " 间隔" + INTERVAL_MS
                + "ms 内容模式=" + ONE_MODE);
        int n = 0;
        while (!sStop) {
            waitIfPaused();
            if (sStop) break;
            // 每轮实时同步配置
            // 读不到配置（比如删了模块后台、provider 暂时不可用）：保持内存里的运行状态继续，绝不能停
            ConfigStore.Config live = liveConfig();
            long gap = Math.max(500L, INTERVAL_MS);
            if (live != null) {
                if (!live.enabled || !live.oneClick) {
                    LogOverlay.log(MainHook.TAG + " 徐静雨模式已关闭或切到普通模式，停止");
                    break;
                }
                long newRoom = live.oneClickRoom > 0 ? live.oneClickRoom : 21669525L;
                if (newRoom != room) {
                    room = newRoom;
                    label = roomLabel(client, newCall, room);
                    LogOverlay.setRoom(room, label, 0);
                }
                ONE_MODE = live.oneClickMode;
                ONE_CUSTOM = live.oneClickCustom;
                ONE_CUSTOMS = live.oneClickCustoms != null && !live.oneClickCustoms.isEmpty()
                        ? live.oneClickCustoms.toArray(new String[0]) : null;
                gap = Math.max(500L, live.oneIntervalMs);
                INTERVAL_MS = gap;
            }
            String text = nextText();
            n++;
            LogOverlay.progress(n, 0, text);
            int code = sendCode(client, newCall, room, text);
            reportStat(n, code, text);
            if (code == 0) {
                LogOverlay.log(MainHook.TAG + " 已发第" + n + "条");
            } else if (code == 10030) {
                LogOverlay.log(MainHook.TAG + " 第" + n + "条失败 弹幕过短 code=" + code);
            } else {
                LogOverlay.log(MainHook.TAG + " 第" + n + "条失败 code=" + code + " msg=" + text);
            }
            sleepQuiet(gap);
        }
        LogOverlay.log(MainHook.TAG + " 徐静雨模式已停止，共发 " + n + " 条");
    }

    private static void runAll(Object client, Method newCall) {
        List<Long> retry = new ArrayList<>();
        int totalOk = 0;
        if (!applyConfig()) {
            LogOverlay.log(MainHook.TAG + " 自动发送已关闭，跳过全量");
            return;
        }
        // 徐静雨档位：只发一个房、无限循环
        if (!SECOND_TEXT) {
            // 兜底：配置里确实是档位就强制走循环，避免只发一条就结束
            ConfigStore.Config cc = ConfigStore.load(app());
            if (cc != null && cc.loadedOk && cc.oneClick) {
                SECOND_TEXT = true;
                ONE_MODE = cc.oneClickMode;
                ONE_CUSTOM = cc.oneClickCustom;
                ONE_CUSTOMS = cc.oneClickCustoms != null && !cc.oneClickCustoms.isEmpty()
                        ? cc.oneClickCustoms.toArray(new String[0]) : null;
                oneCustomIdx = 0;
                ROOMS = new long[]{cc.oneClickRoom > 0 ? cc.oneClickRoom : 21669525L};
                INTERVAL_MS = Math.max(500L, cc.oneIntervalMs);
                sSeq = 0;
            }
        }
        if (SECOND_TEXT) {
            oneLoop(client, newCall);
            return;
        }
        loadDone();
        int doneBefore = sDone.size();
        LogOverlay.log(MainHook.TAG + " 第一轮开始 " + ROOMS.length + "个房 每房"
                + PER_ROOM + "条 间隔" + INTERVAL_MS + "ms 今天已发" + doneBefore + "个");
        for (int r = 0; r < ROOMS.length; r++) {
            if (sStop) {
                LogOverlay.log(MainHook.TAG + " 已收到停止指令，中断全量");
                return;
            }
            long room = ROOMS[r];
            if (isDone(room)) {
                LogOverlay.log(MainHook.TAG + " 房间" + room + " 今天已发 跳过("
                        + (r + 1) + "/" + ROOMS.length + ")");
                continue;
            }
            String label = roomLabel(client, newCall, room);
            LogOverlay.setRoom(room, label + "  " + (r + 1) + "/" + ROOMS.length, PER_ROOM);
            int ls = liveStatus(client, newCall, room);
            if (SKIP_LIVE && ls != 0 && ls != 2) {
                LogOverlay.log(MainHook.TAG + " " + label + " " + lsDesc(ls) + " 跳过("
                        + (r + 1) + "/" + ROOMS.length + ")");
                continue;
            }
            sleepInterval();
            int code = sendCode(client, newCall, room, nextText());
            if (code != 0) {
                if (accountCode(code)) {
                    markDone(room);
                    LogOverlay.log(MainHook.TAG + " " + label + " 首条失败 code=" + code
                            + " 账号关系 跳过并记入已发(" + (r + 1) + "/" + ROOMS.length + ")");
                } else {
                    LogOverlay.log(MainHook.TAG + " " + label + " 首条失败 code=" + code
                            + " 进补发(" + (r + 1) + "/" + ROOMS.length + ")");
                    retry.add(room);
                }
                continue;
            }
            int ok = 1 + sendBatch(client, newCall, room, PER_ROOM - 1);
            totalOk += ok;
            if (ok < PER_ROOM) {
                retry.add(room);
            } else {
                markDone(room);
            }
            LogOverlay.log(MainHook.TAG + " " + label + " 第一轮完成 成功=" + ok + "/"
                    + PER_ROOM + " (" + (r + 1) + "/" + ROOMS.length + ")");
        }
        LogOverlay.log(MainHook.TAG + " 第一轮结束 待补发=" + retry.size() + "个房 已成功条数=" + totalOk);

        if (!retry.isEmpty()) {
            LogOverlay.log(MainHook.TAG + " 补发开始 " + retry.size() + "个房");
            int fixed = 0;
            for (int r = 0; r < retry.size(); r++) {
                long room = retry.get(r);
                String label = roomLabel(client, newCall, room);
                int ls = liveStatus(client, newCall, room);
                if (SKIP_LIVE && ls != 0 && ls != 2) {
                    LogOverlay.log(MainHook.TAG + " " + label + " " + lsDesc(ls)
                            + " 补发跳过 (" + (r + 1) + "/" + retry.size() + ")");
                    continue;
                }
                sleepInterval();
                int code = sendCode(client, newCall, room, nextText());
                if (code != 0) {
                    LogOverlay.log(MainHook.TAG + " " + label + " 补发首条仍失败 code="
                            + code + " 放弃 (" + (r + 1) + "/" + retry.size() + ")");
                    continue;
                }
                int ok = 1 + sendBatch(client, newCall, room, PER_ROOM - 1);
                totalOk += ok;
                fixed++;
                if (ok >= PER_ROOM) {
                    // 满 10 条才记入已发；没满的下次启动还会重试
                    markDone(room);
                }
                LogOverlay.log(MainHook.TAG + " " + label + " 补发完成 成功=" + ok + "/"
                        + PER_ROOM + " (" + (r + 1) + "/" + retry.size() + ")");
            }
            LogOverlay.log(MainHook.TAG + " 补发结束 救回=" + fixed + "/" + retry.size() + "个房");
        }

        if (!FINAL_ENABLED) {
            LogOverlay.log(MainHook.TAG + " 全量结束 成功条数=" + totalOk + " 常驻已关闭");
            return;
        }
        LogOverlay.log(MainHook.TAG + " 全量结束 成功条数=" + totalOk + " 开始常驻 "
                + FINAL_ROOMS.length + "个房 每" + (FINAL_INTERVAL_MS / 1000L) + "秒一条 无限（间隔实时生效）");
        int round = 0;
        while (!sStop) {
            // 常驻循环每轮实时同步配置：间隔/房间/开关改了立刻生效，不用重启
            ConfigStore.Config live0 = liveConfig();
            if (live0 != null) {
                if (!live0.enabled || live0.oneClick) {
                    LogOverlay.log(MainHook.TAG + " 常驻结束：模块已关闭或切到徐静雨模式");
                    return;
                }
                if (!live0.finalEnabled) {
                    LogOverlay.log(MainHook.TAG + " 常驻结束：常驻已关闭");
                    return;
                }
                if (!live0.finalRooms.isEmpty()) {
                    FINAL_ROOMS = new long[live0.finalRooms.size()];
                    for (int i = 0; i < FINAL_ROOMS.length; i++) FINAL_ROOMS[i] = live0.finalRooms.get(i);
                }
            }
            for (long room : FINAL_ROOMS) {
                if (sStop) break;
                waitIfPaused();
                if (sStop) break;
                ConfigStore.Config live = liveConfig();
                long gap = Math.max(1000L, FINAL_INTERVAL_MS);
                if (live != null) {
                    if (!live.enabled || live.oneClick) {
                        LogOverlay.log(MainHook.TAG + " 常驻结束：模块已关闭或切到徐静雨模式");
                        return;
                    }
                    if (!live.finalEnabled) {
                        LogOverlay.log(MainHook.TAG + " 常驻结束：常驻已关闭");
                        return;
                    }
                    gap = Math.max(1000L, live.finalIntervalMs);
                    FINAL_INTERVAL_MS = gap;
                }
                sleepQuiet(gap);
                if (sStop) break;
                round++;
                String text = nextText();
                int code = sendCode(client, newCall, room, text);
                LogOverlay.setRoom(room, "", 0);
                LogOverlay.progress(round, 0, text);
                LogOverlay.log(MainHook.TAG + " 常驻 房间" + room + " 第" + round
                        + "条 间隔" + gap + "ms msg=" + text + " code=" + code);
            }
        }
    }

    private static String sendOnce(Object client, Method newCall, long room, String text) {
        try {
            String ck = SendAuth.fromClient(client, sCl);
            if (ck.isEmpty()) {
                Context app = app();
                ck = SendAuth.cookie(app);
            }
            if (ck == null || ck.isEmpty()) {
                return "失败 读不到 B站 自己的登录态（请确认已在 B站 App 里登录你的账号；本模块的网页登录与本功能无关）";
            }
            String jct = SendAuth.jct(ck);
            if (jct.isEmpty()) {
                return "失败 登录态里没有 bili_jct，请在 B站 退出重新登录一次";
            }
            Class<?> builderCls = XposedHelpers.findClass("okhttp3.Request$Builder", sCl);
            Object b = XposedHelpers.newInstance(builderCls, new Object[0]);
            XposedHelpers.callMethod(b, "url", "https://api.live.bilibili.com/msg/send");
            for (String[] h : HEADERS) {
                XposedHelpers.callMethod(b, "addHeader", h[0], h[1]);
            }
            XposedHelpers.callMethod(b, "addHeader", "Cookie", ck);
            XposedHelpers.callMethod(b, "post", buildForm(sendBody(room, text, jct)));
            Object newReq = XposedHelpers.callMethod(b, "build");

            Object ret = newCall.invoke(client, newReq);
            Object resp = XposedHelpers.callMethod(ret, "execute");
            int code = (Integer) XposedHelpers.callMethod(resp, "code");
            Object rb = XposedHelpers.callMethod(resp, "body");
            String rs = String.valueOf(XposedHelpers.callMethod(rb, "string"));
            if (rs.length() > 140) rs = rs.substring(0, 140) + "...";
            if (code == 401 || code == 403 || rs.contains("\"-101\"")) SendAuth.invalidate();
            return "HTTP " + code + " " + rs;
        } catch (Throwable t) {
            return "失败 " + t;
        }
    }

    /** 网页版发弹幕表单：身份由 Cookie 决定，不再依赖任何写死的 access_key */
    private static String sendBody(long room, String text, String csrf) {
        String msg;
        try {
            msg = URLEncoder.encode(text == null ? "" : text, "UTF-8");
        } catch (Throwable t) {
            msg = "";
        }
        long rnd = 10000000L + (long) (Math.random() * 80000000L);
        StringBuilder sb = new StringBuilder();
        sb.append("color=16777215");
        sb.append("&fontsize=25");
        sb.append("&mode=1");
        sb.append("&msg=").append(msg);
        sb.append("&rnd=").append(rnd);
        sb.append("&roomid=").append(room);
        sb.append("&csrf=").append(csrf);
        sb.append("&csrf_token=").append(csrf);
        sb.append("&bubble=0");
        sb.append("&web_location=444.8");
        return sb.toString();
    }

    private static Object buildForm(String encoded) throws Throwable {
        Class<?> builderCls = XposedHelpers.findClass("okhttp3.FormBody$Builder", sCl);
        Object builder = XposedHelpers.newInstance(builderCls, new Object[0]);
        for (String part : encoded.split("&")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            XposedHelpers.callMethod(builder, "addEncoded",
                    part.substring(0, eq), part.substring(eq + 1));
        }
        return XposedHelpers.callMethod(builder, "build");
    }
}
