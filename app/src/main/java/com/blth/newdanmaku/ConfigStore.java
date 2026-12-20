package com.blth.newdanmaku;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 配置读写。
 * 模块 APK 进程（Activity/Provider）直接写自己的 SharedPreferences；
 * B站进程通过 ContentProvider 读到同一份 JSON。
 */
public final class ConfigStore {

    /** 由 gradle 按变体注入：正式版 com.blth.newdanmaku.config，分支版多一段后缀 */
    public static final String AUTHORITY = BuildConfig.PROVIDER_AUTHORITY;
    public static final Uri URI = Uri.parse("content://" + AUTHORITY + "/config");
    public static final String SP = "blth_config";
    /** B站进程 / 模块进程各自留一份上一次成功读到的配置，ContentProvider 读不到时兜底，避免回落成默认配置 */
    public static final String CACHE_SP = "blth_config_cache";
    public static final String KEY = "json";
    public static final String COL = "json";

    public static final String[] DEFAULT_TEXTS = {
            "(｀・ω・´)", "(๑•̀ㅂ•́)و", "(´･ω･`)", "(・∀・)", "(￣▽￣)",
            "(´∀｀)", "(｡･ω･｡)", "(≧▽≦)", "(´▽｀)", "(・ω・)"
    };

    private ConfigStore() {
    }

    /** ===== 配置模型 ===== */
    public static final class Config {
        /** 默认关闭：读不到配置时绝不能自行开始发送（以前默认 true，配置丢失会遍历全部内置房间） */
        public boolean enabled = false;
        /** 不是配置字段：本次 load 是否真的读到了配置（读不到时为 false，任务必须保持关闭） */
        public boolean loadedOk = false;
        public List<String> texts = new ArrayList<String>();
        public int perRoom = 10;
        public int rounds = 1;          // 每房发几轮（每房总条数 = perRoom * rounds）
        public long intervalMs = 1000L;
        public boolean skipLive = true; // 开播中/状态查询失败 跳过
        public boolean useProgress = true; // 当天发过的不再发
        public boolean overlayOn = true;   // 直播间显示悬浮窗
        public boolean finalEnabled = true;
        public List<Long> finalRooms = new ArrayList<Long>();
        public long finalIntervalMs = 60000L;
        public int accentColor = 0xFF3B82F6;
        public int bgColor = 0xFF0E1116;
        public String bgUri = "";
        public List<Long> rooms = new ArrayList<Long>();
        public boolean oneClick = false;      // 一键徐静雨模式：只发这一个房、每秒一条、内容=秒数
        /** 普通模式（遍历房间）必须由用户明确开启过才置 true；防止旧配置/异常路径写回 enabled=true 时自动群发 */
        public boolean normalArmed = false;
        public long oneClickRoom = 21669525L;
        public String oneClickMode = "seq";     // seq=1,2,3递增 / time=当前时间 / custom=自定义
        public String oneClickCustom = "来了";
        public List<String> oneClickCustoms = new ArrayList<String>();  // 自定义多条：逐条轮换
        public long oneIntervalMs = 2000L;      // 徐静雨档位发送间隔（B站 有频率限制，默认 2 秒）
        public boolean glass = true;   // 玻璃效果（真磨砂：窗口背景模糊 + 半透卡片）
        public int overlayTextColor = 0xFFFFFFFF;  // 悬浮窗文字颜色
        public int tabBarColor = 0xFFFF4D4D;       // 侧边折叠条颜色
        public int onSeq = 0;      // 点「开」时 +1，B站 进程见到新值就重新开始发送
        public int offSeq = 0;     // 点「一键关闭」时 +1，B站 进程见到新值就停任务并销毁悬浮窗
        public int clearSeq = 0;
        public List<Long> fanRooms = new ArrayList<Long>();   // 粉丝团房间（扫码登录抓到的）
        public String fanMedalsJson = "";
        public String fanAccountsJson = "[]";   // 抓过的账号列表 [{uname, rooms, medals}]
        public String activeFan = "";           // 当前选中的账号 uname，空=内置列表                     // 勋章明细（名称/等级/房间）   // 「我的」页点清空记录时 +1，B站 进程见到新值就清进度

        public Config() {
            for (String t : DEFAULT_TEXTS) texts.add(t);
            finalRooms.add(21669525L);
        }

        public int totalPerRoom() {
            return Math.max(1, perRoom) * Math.max(1, rounds);
        }

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("enabled", enabled);
                JSONArray ta = new JSONArray();
                for (String t : texts) ta.put(t);
                o.put("texts", ta);
                o.put("perRoom", perRoom);
                o.put("rounds", rounds);
                o.put("intervalMs", intervalMs);
                o.put("skipLive", skipLive);
                o.put("useProgress", useProgress);
                o.put("overlayOn", overlayOn);
                o.put("finalEnabled", finalEnabled);
                JSONArray fa = new JSONArray();
                for (Long r : finalRooms) fa.put(r.longValue());
                o.put("finalRooms", fa);
                o.put("finalIntervalMs", finalIntervalMs);
                o.put("accentColor", accentColor);
                o.put("bgColor", bgColor);
                o.put("bgUri", bgUri);
                JSONArray ra = new JSONArray();
                for (Long r : rooms) ra.put(r.longValue());
                o.put("rooms", ra);
                o.put("oneClick", oneClick);
                o.put("normalArmed", normalArmed);
                o.put("oneClickRoom", oneClickRoom);
                o.put("oneClickMode", oneClickMode);
                o.put("oneClickCustom", oneClickCustom);
                JSONArray oc = new JSONArray();
                for (String s : oneClickCustoms) oc.put(s);
                o.put("oneClickCustoms", oc);
                o.put("oneIntervalMs", oneIntervalMs);
                o.put("glass", glass);
                o.put("overlayTextColor", overlayTextColor);
                o.put("tabBarColor", tabBarColor);
                o.put("clearSeq", clearSeq);
                o.put("offSeq", offSeq);
                o.put("onSeq", onSeq);
                JSONArray fr = new JSONArray();
                for (Long r : fanRooms) fr.put(r.longValue());
                o.put("fanRooms", fr);
                o.put("fanMedalsJson", fanMedalsJson);
                o.put("fanAccountsJson", fanAccountsJson);
                o.put("activeFan", activeFan);
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        public static Config fromJson(String json) {
            Config c = new Config();
            if (json == null || json.length() == 0) return c;
            try {
                JSONObject o = new JSONObject(json);
                c.enabled = o.optBoolean("enabled", false);
                c.perRoom = o.optInt("perRoom", 10);
                c.rounds = o.optInt("rounds", 1);
                c.intervalMs = o.optLong("intervalMs", 1000L);
                c.skipLive = o.optBoolean("skipLive", true);
                c.useProgress = o.optBoolean("useProgress", true);
                c.overlayOn = o.optBoolean("overlayOn", true);
                c.finalEnabled = o.optBoolean("finalEnabled", true);
                c.finalIntervalMs = o.optLong("finalIntervalMs", 60000L);
                c.accentColor = o.optInt("accentColor", 0xFF3B82F6);
                c.bgColor = o.optInt("bgColor", 0xFF0E1116);
                c.bgUri = o.optString("bgUri", "");
                c.oneClick = o.optBoolean("oneClick", false);
                c.normalArmed = o.optBoolean("normalArmed", false);
                c.oneClickRoom = o.optLong("oneClickRoom", 21669525L);
                c.oneClickMode = o.optString("oneClickMode", "seq");
                c.oneClickCustom = o.optString("oneClickCustom", "来了");
                JSONArray ocs = o.optJSONArray("oneClickCustoms");
                if (ocs != null) {
                    for (int i = 0; i < ocs.length(); i++) {
                        String s = ocs.optString(i, "");
                        if (s != null && s.trim().length() > 0) c.oneClickCustoms.add(s.trim());
                    }
                }
                // 旧配置迁移：多条为空时，把单条旧文案按换行拆开
                if (c.oneClickCustoms.isEmpty()) {
                    String old = c.oneClickCustom;
                    if (old != null && old.trim().length() > 0) {
                        for (String line : old.split("\\r?\\n")) {
                            if (line.trim().length() > 0) c.oneClickCustoms.add(line.trim());
                        }
                    }
                }
                c.oneIntervalMs = o.optLong("oneIntervalMs", 2000L);
                c.glass = o.optBoolean("glass", true);
                c.overlayTextColor = o.optInt("overlayTextColor", 0xFFFFFFFF);
                c.tabBarColor = o.optInt("tabBarColor", 0xFFFF4D4D);
                c.clearSeq = o.optInt("clearSeq", 0);
                c.offSeq = o.optInt("offSeq", 0);
                c.onSeq = o.optInt("onSeq", 0);
                c.fanMedalsJson = o.optString("fanMedalsJson", "");
                c.fanAccountsJson = o.optString("fanAccountsJson", "[]");
                c.activeFan = o.optString("activeFan", "");
                JSONArray fr2 = o.optJSONArray("fanRooms");
                if (fr2 != null) {
                    c.fanRooms.clear();
                    for (int i = 0; i < fr2.length(); i++) {
                        long v = fr2.optLong(i, 0L);
                        if (v > 0L && !c.fanRooms.contains(v)) c.fanRooms.add(v);
                    }
                }
                JSONArray fa = o.optJSONArray("finalRooms");
                if (fa != null && fa.length() > 0) {
                    c.finalRooms.clear();
                    for (int i = 0; i < fa.length(); i++) {
                        long v = fa.optLong(i, 0L);
                        if (v > 0 && !c.finalRooms.contains(v)) c.finalRooms.add(v);
                    }
                } else {
                    long legacy = o.optLong("finalRoom", 0L);
                    c.finalRooms.clear();
                    c.finalRooms.add(legacy > 0 ? legacy : 21669525L);
                }

                JSONArray ta = o.optJSONArray("texts");
                if (ta != null && ta.length() > 0) {
                    c.texts.clear();
                    for (int i = 0; i < ta.length(); i++) {
                        String s = ta.optString(i, "");
                        if (s != null && s.length() > 0) c.texts.add(s);
                    }
                }
                JSONArray ra = o.optJSONArray("rooms");
                if (ra != null) {
                    c.rooms.clear();
                    for (int i = 0; i < ra.length(); i++) {
                        long v = ra.optLong(i, 0L);
                        if (v > 0L && !c.rooms.contains(v)) c.rooms.add(v);
                    }
                }
            } catch (Throwable ignored) {
            }
            return c;
        }
    }

    /** 模块进程内直接读写（Activity / Provider 用） */
    public static String readLocal(Context c) {
        try {
            return c.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY, null);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void writeLocal(Context c, String json) {
        try {
            c.getSharedPreferences(SP, Context.MODE_PRIVATE)
                    .edit().putString(KEY, json).apply();
        } catch (Throwable ignored) {
        }
    }

    private static boolean valid(String s) {
        return s != null && s.trim().length() > 2 && !"{}".equals(s.trim());
    }

    /** 把成功读到的配置缓存到本进程私有 sp（B站进程的缓存在 B站数据目录里，模块进程被杀后依然有效） */
    /** 上次读到配置的来源：provider / local / cache / mem / none（只用于日志排查） */
    public static volatile String lastSource = "none";
    /** 本进程内存里最近一次成功读到的配置 JSON：磁盘缓存也被清/没写成时的最后兜底 */
    private static volatile String sMemJson = null;

    private static void cache(Context c, String json) {
        try {
            // commit 同步落盘：B站进程随时可能被冻结/杀掉，apply 的异步写可能丢
            c.getSharedPreferences(CACHE_SP, Context.MODE_PRIVATE)
                    .edit().putString(KEY, json).commit();
        } catch (Throwable ignored) {
        }
    }

    private static String cached(Context c) {
        try {
            String s = c.getSharedPreferences(CACHE_SP, Context.MODE_PRIVATE).getString(KEY, null);
            return valid(s) ? s : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 当前 context 是不是模块 App 自己的进程（false = 被 hook 的 B站进程） */
    private static boolean ownProcess(Context c) {
        try {
            return BuildConfig.APPLICATION_ID.equals(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 任意进程都能用：优先走 ContentProvider；失败时，模块自身进程可退回 local SP，
     *  B站进程绝不能读 B站自己的 blth_config SP（那是空壳/脏数据），只退回 B站进程内缓存。 */
    public static String readJson(Context c) {
        if (c != null) {
            boolean own = ownProcess(c);
            try {
                ContentResolver cr = c.getContentResolver();
                Cursor cur = cr.query(URI, new String[]{COL}, null, null, null);
                if (cur != null) {
                    try {
                        if (cur.moveToFirst()) {
                            String s = cur.getString(0);
                            if (valid(s)) {
                                cache(c, s);   // 读到就更新缓存
                                sMemJson = s;
                                lastSource = "provider";
                                return s;
                            }
                        }
                    } finally {
                        cur.close();
                    }
                }
            } catch (Throwable ignored) {
                // provider 不可用（模块进程被杀 / 被停止）→ 走下面的兜底
            }
            if (own) {
                try {
                    SharedPreferences sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
                    String s = sp.getString(KEY, null);
                    if (valid(s)) {
                        cache(c, s);
                        sMemJson = s;
                        lastSource = "local";
                        return s;
                    }
                } catch (Throwable ignored) {
                }
            }
            // 兜底：本进程磁盘缓存（上次成功读到的配置）→ 本进程内存
            String cs = cached(c);
            if (cs != null) {
                sMemJson = cs;
                lastSource = "cache";
                return cs;
            }
            String mem = sMemJson;
            if (valid(mem)) {
                lastSource = "mem";
                return mem;
            }
        }
        lastSource = "none";
        return null;
    }

    /** 任意进程都能写：优先 provider；只有模块自身进程才写 local SP，B站进程只更新自己的缓存 */
    public static void writeJson(Context c, String json) {
        if (c == null || !valid(json)) return;
        sMemJson = json;
        cache(c, json);
        try {
            ContentValues v = new ContentValues();
            v.put(COL, json);
            c.getContentResolver().update(URI, v, null, null);
            return;
        } catch (Throwable ignored) {
        }
        if (ownProcess(c)) writeLocal(c, json);
    }

    public static Config load(Context c) {
        String raw = readJson(c);
        Config cfg = Config.fromJson(raw);
        cfg.loadedOk = valid(raw);
        if (cfg.texts.isEmpty()) {
            for (String t : DEFAULT_TEXTS) cfg.texts.add(t);
        }
        return cfg;
    }
}
