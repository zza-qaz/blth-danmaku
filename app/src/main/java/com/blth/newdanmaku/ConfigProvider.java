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
        } else if ("save".equals(method)) {
            String json = extras == null ? null : extras.getString(ConfigStore.COL);
            if (c != null && json != null) ConfigStore.writeLocal(c, json);
            b.putInt("ok", 1);
        }
        return b;
    }
}
