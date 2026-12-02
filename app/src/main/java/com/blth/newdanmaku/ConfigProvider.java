package com.blth.newdanmaku;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * 跨进程配置通道：B站进程 query 这里拿 JSON。
 * authorities: com.blth.newdanmaku.config
 */
public class ConfigProvider extends ContentProvider {

    private static final String LOG_NAME = "blth_log.txt";
    private static final int LOG_MAX_LINES = 2000;

    private static synchronized void appendLog(Context c, String line) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), LOG_NAME);
            java.io.FileWriter w = new java.io.FileWriter(f, true);
            w.write(line);
            w.write("\n");
            w.close();
            // 超长就从头裁掉一半，保持文件不乱涨
            if (f.length() > 300000L) {
                java.io.BufferedReader r = new java.io.BufferedReader(
                        new java.io.FileReader(f));
                java.util.List<String> all = new java.util.ArrayList<String>();
                String l;
                while ((l = r.readLine()) != null) all.add(l);
                r.close();
                int keep = Math.min(LOG_MAX_LINES, all.size() / 2);
                java.io.FileWriter w2 = new java.io.FileWriter(f, false);
                for (int i = all.size() - keep; i < all.size(); i++) {
                    w2.write(all.get(i));
                    w2.write("\n");
                }
                w2.close();
            }
        } catch (Throwable ignored) {
        }
    }

    static String readLog(Context c) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), LOG_NAME);
            if (!f.exists()) return "";
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            r.close();
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        MatrixCursor cur = new MatrixCursor(new String[]{ConfigStore.COL});
        Context c = getContext();
        String json = c == null ? null : ConfigStore.readLocal(c);
        if (json == null) json = "{}";
        cur.addRow(new Object[]{json});
        return cur;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.blth.config";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        Context c = getContext();
        String json = values == null ? null : values.getAsString(ConfigStore.COL);
        if (c == null || json == null) return 0;
        ConfigStore.writeLocal(c, json);
        return 1;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle b = new Bundle();
        Context c = getContext();
        if ("load".equals(method)) {
            b.putString(ConfigStore.COL, c == null ? "{}" : String.valueOf(ConfigStore.readLocal(c)));
        } else if ("ping".equals(method)) {
            // B站 进程里的模块每 60 秒调一次，证明模块真的被 LSPosed 加载了
            if (c != null) {
                c.getSharedPreferences("blth_alive", Context.MODE_PRIVATE)
                        .edit().putLong("ts", System.currentTimeMillis()).apply();
            }
            b.putInt("ok", 1);
        } else if ("stat".equals(method)) {
            // 模块每发一条就报一次，App 里能看到实时条数/错误码
            if (c != null && extras != null) {
                c.getSharedPreferences("blth_stat", Context.MODE_PRIVATE).edit()
                        .putInt("n", extras.getInt("n", 0))
                        .putInt("code", extras.getInt("code", 0))
                        .putString("text", String.valueOf(extras.getString("text")))
                        .putLong("ts", System.currentTimeMillis())
                        .apply();
            }
            b.putInt("ok", 1);
        } else if ("log".equals(method)) {
            // 模块把关键日志同步过来，App 里可导出 txt
            String line = extras == null ? null : extras.getString("line");
            if (c != null && line != null) appendLog(c, line);
            b.putInt("ok", 1);
        } else if ("readlog".equals(method)) {
            b.putString("log", c == null ? "" : readLog(c));
        } else if ("clearlog".equals(method)) {
            if (c != null) new java.io.File(c.getFilesDir(), LOG_NAME).delete();
            b.putInt("ok", 1);
        } else if ("save".equals(method)) {
            String json = extras == null ? null : extras.getString(ConfigStore.COL);
            if (c != null && json != null) ConfigStore.writeLocal(c, json);
            b.putInt("ok", 1);
        }
        return b;
    }
}
