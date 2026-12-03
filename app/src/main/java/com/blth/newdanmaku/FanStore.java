package com.blth.newdanmaku;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 粉丝团「房间列表档案」：内置一套 + 每个登录账号抓到的各一套，可切换 */
public final class FanStore {

    public static final String BUILTIN = "";

    public static JSONArray accounts(ConfigStore.Config c) {
        try {
            JSONArray a = new JSONArray(c.fanAccountsJson == null ? "[]" : c.fanAccountsJson);
            return a;
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /** 显示名：内置 / 账号名(n 个) */
    public static String displayName(ConfigStore.Config c, String key) {
        if (key == null || key.isEmpty()) {
            return "内置 " + DanmakuTask.DEFAULT_ROOMS.length + " 房";
        }
        JSONArray a = accounts(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (key.equals(o.optString("uname"))) {
                JSONArray r = o.optJSONArray("rooms");
                return key + "（" + (r == null ? 0 : r.length()) + " 房）";
            }
        }
        return key;
    }

    /** 所有可选项的 key 列表：第一个是内置("") */
    public static List<String> keys(ConfigStore.Config c) {
        List<String> l = new ArrayList<String>();
        l.add(BUILTIN);
        JSONArray a = accounts(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String u = o.optString("uname");
            if (!u.isEmpty()) l.add(u);
        }
        return l;
    }

    public static List<Long> roomsOf(ConfigStore.Config c, String key) {
        if (key == null || key.isEmpty()) {
            List<Long> l = new ArrayList<Long>();
            for (long r : DanmakuTask.DEFAULT_ROOMS) l.add(r);
            return l;
        }
        JSONArray a = accounts(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !key.equals(o.optString("uname"))) continue;
            JSONArray r = o.optJSONArray("rooms");
            List<Long> l = new ArrayList<Long>();
            if (r != null) {
                for (int j = 0; j < r.length(); j++) {
                    long v = r.optLong(j, 0L);
                    if (v > 0L && !l.contains(v)) l.add(v);
                }
            }
            return l;
        }
        return new ArrayList<Long>();
    }

    /** 切到某个档案，直接把它的房间写进 c.rooms */
    public static void activate(ConfigStore.Config c, String key) {
        c.activeFan = key == null ? "" : key;
        c.rooms = new ArrayList<Long>(roomsOf(c, c.activeFan));
    }

    /** 保存/更新某账号抓到的一套 */
    public static void saveAccount(ConfigStore.Config c, String uname, List<Long> rooms, String medalsJson) {
        if (uname == null || uname.isEmpty()) uname = "账号";
        JSONArray a = accounts(c);
        boolean found = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && uname.equals(o.optString("uname"))) {
                try {
                    o.put("rooms", toArray(rooms));
                    o.put("medals", medalsJson == null ? "" : medalsJson);
                } catch (Throwable t) {
                    // ignore
                }
                found = true;
                break;
            }
        }
        if (!found) {
            try {
                JSONObject o = new JSONObject();
                o.put("uname", uname);
                o.put("rooms", toArray(rooms));
                o.put("medals", medalsJson == null ? "" : medalsJson);
                a.put(o);
            } catch (Throwable t) {
                // ignore
            }
        }
        c.fanAccountsJson = a.toString();
        c.fanMedalsJson = medalsJson == null ? "" : medalsJson;
        activate(c, uname);
    }

    public static void removeAccount(ConfigStore.Config c, String uname) {
        JSONArray a = accounts(c);
        JSONArray n = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (uname.equals(o.optString("uname"))) continue;
            n.put(o);
        }
        c.fanAccountsJson = n.toString();
        if (uname.equals(c.activeFan)) activate(c, BUILTIN);
    }

    private static JSONArray toArray(List<Long> rooms) {
        JSONArray r = new JSONArray();
        if (rooms != null) for (Long x : rooms) r.put(x.longValue());
        return r;
    }
}
