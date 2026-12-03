package com.blth.newdanmaku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 粉丝团抓取页：内置 WebView 当浏览器，登录 B站 后用页面内的同源 Cookie
 * 调用 B站 自己的勋章接口，把结果回传给 App 保存。
 */
public class FanClubActivity extends Activity {

    /** 桌面版 UA：不加它 B站 会把 passport 重定向到 m.bilibili.com 手机站 */
    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String HOME = "https://passport.bilibili.com/login";
    private static final String VIEWPORT_JS =
            "(function(){var m=document.querySelector('meta[name=viewport]');"
            + "if(!m){m=document.createElement('meta');m.name='viewport';"
            + "document.head.appendChild(m);}"
            + "m.content='width=1280,initial-scale=1';})()";

    private WebView web;
    private TextView status;
    private ValueCallback<Uri[]> fileCallback;
    private static final int REQ_FILE = 1001;
    private boolean grabbed = false;
    private String currentUname = "";
    private TextView listBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0E1116);

        // 顶栏
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView back = miniBtn("‹ 返回");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(back);

        TextView title = new TextView(this);
        title.setText("B站 登录 · 粉丝团");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTextColor(0xFFE8ECF1);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        listBtn = miniBtn("列表");
        listBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSwitcher();
            }
        });
        bar.addView(listBtn);

        TextView zoom = miniBtn("放大");
        zoom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web != null) web.zoomIn();
            }
        });
        bar.addView(zoom);

        TextView zoomOut = miniBtn("缩小");
        zoomOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web != null) web.zoomOut();
            }
        });
        bar.addView(zoomOut);

        TextView fit = miniBtn("整页");
        fit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web == null) return;
                int w = getResources().getDisplayMetrics().widthPixels;
                int pct = w > 0 ? (int) Math.round(100f * w / 1280f) : 100;
                web.setInitialScale(Math.max(20, pct));
                web.reload();
            }
        });
        bar.addView(fit);

        TextView reload = miniBtn("刷新");
        reload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web != null) web.reload();
            }
        });
        bar.addView(reload);
        root.addView(bar);

        status = new TextView(this);
        status.setText("在下面登录 B站，登录完点底部「抓取粉丝团」");
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        status.setTextColor(0xFF8B96A5);
        status.setPadding(dp(14), 0, dp(14), dp(8));
        root.addView(status);

        // WebView
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        // 强制桌面模式 + 允许双指缩放
        s.setUserAgentString(UA);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setMinimumFontSize(12);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // 拦掉手机站，换成桌面站，避免点登录被踢到 m 版
                if (url != null && url.contains("://m.bilibili.com")) {
                    view.loadUrl(url.replace("://m.bilibili.com", "://www.bilibili.com"));
                    return true;
                }
                if (url != null && url.contains("passport.bilibili.com") && url.contains("/h5/")) {
                    view.loadUrl(HOME);
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                view.evaluateJavascript(VIEWPORT_JS, null);
            }
        });
        web.setInitialScale(0);
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb,
                                             FileChooserParams params) {
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(Intent.createChooser(i, "选择图片"), REQ_FILE);
                    return true;
                } catch (Throwable t) {
                    fileCallback = null;
                    return false;
                }
            }
        });
        web.loadUrl(HOME);
        refreshListBtn();
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部按钮
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(12), dp(10), dp(12), dp(14));

        Button grab = new Button(this);
        grab.setText("抓取粉丝团");
        grab.setAllCaps(false);
        grab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startGrab();
            }
        });
        bottom.addView(grab, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bottom);

        setContentView(root);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE) {
            Uri uri = (res == RESULT_OK && data != null) ? data.getData() : null;
            if (fileCallback != null) {
                fileCallback.onReceiveValue(uri == null ? null : new Uri[]{uri});
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    private void startGrab() {
        CookieManager.getInstance().flush();
        status.setText("正在检查登录状态…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String ck = cookies();
                if (ck == null || !ck.contains("SESSDATA")) {
                    ui("Cookie 里没有 SESSDATA，登录没落到 WebView；先在页面里完成登录再抓");
                    return;
                }
                String nav = httpGet("https://api.bilibili.com/x/web-interface/nav", ck);
                boolean login = nav != null && nav.contains("\"isLogin\":true");
                try {
                    JSONObject nv = new JSONObject(nav);
                    JSONObject nd = nv.optJSONObject("data");
                    currentUname = nd == null ? "" : nd.optString("uname", "");
                } catch (Throwable t) {
                    currentUname = "";
                }
                if (!login) {
                    ui("接口说未登录（SESSDATA 可能是游客或已失效），重新登录一次再抓");
                    return;
                }
                ui("已登录，正在拉粉丝勋章列表…");
                JSONArray all = new JSONArray();
                int totalPage = 1;
                for (int page = 1; page <= totalPage && page <= 40; page++) {
                    String body = httpGet("https://api.live.bilibili.com/xlive/app-ucenter/v1/fansMedal/panel?page="
                            + page + "&page_size=10", ck);
                    if (body == null) {
                        ui("第 " + page + " 页请求失败（网络/风控）");
                        return;
                    }
                    try {
                        JSONObject o = new JSONObject(body);
                        if (o.optInt("code", -1) != 0) {
                            ui("第 " + page + " 页返回 code=" + o.optInt("code", -1)
                                    + " " + o.optString("message") + "：" + cut(body, 160));
                            return;
                        }
                        JSONObject d = o.optJSONObject("data");
                        if (d == null) {
                            ui("返回没有 data：" + cut(body, 160));
                            return;
                        }
                        JSONObject pi = d.optJSONObject("page_info");
                        if (pi != null) totalPage = pi.optInt("total_page", 1);
                        JSONArray sp = d.optJSONArray("special_list");
                        JSONArray ls = d.optJSONArray("list");
                        if (sp != null) for (int i = 0; i < sp.length(); i++) all.put(sp.opt(i));
                        if (ls != null) for (int i = 0; i < ls.length(); i++) all.put(ls.opt(i));
                    } catch (Throwable t) {
                        ui("第 " + page + " 页解析失败：" + t);
                        return;
                    }
                    try {
                        Thread.sleep(350);
                    } catch (InterruptedException ie) {
                        // ignore
                    }
                }
                handleItems(all, "fansMedal/panel · " + totalPage + "页");
            }
        }).start();
    }

    private void refreshListBtn() {
        try {
            ConfigStore.Config c = ConfigStore.load(this);
            listBtn.setText("列表：" + FanStore.displayName(c, c.activeFan));
        } catch (Throwable t) {
            listBtn.setText("列表");
        }
    }

    private void showSwitcher() {
        final ConfigStore.Config c = ConfigStore.load(this);
        List<String> keys = FanStore.keys(c);
        final List<String> labels = new ArrayList<String>();
        for (String k : keys) labels.add(FanStore.displayName(c, k));
        new android.app.AlertDialog.Builder(this)
                .setTitle("切换房间列表")
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        String key = keys.get(which);
                        FanStore.activate(c, key);
                        ConfigStore.writeJson(FanClubActivity.this, c.toJson());
                        refreshListBtn();
                        toast("已切到 " + FanStore.displayName(c, key) + "，房间数 " + c.rooms.size());
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void ui(final String msg) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                status.setText(msg);
            }
        });
    }

    private static String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }

    /** 合并 WebView 在各 bilibili 域上的 Cookie */
    private String cookies() {
        CookieManager cm = CookieManager.getInstance();
        StringBuilder sb = new StringBuilder();
        String[] hosts = new String[]{
                "https://api.bilibili.com", "https://www.bilibili.com",
                "https://passport.bilibili.com", "https://live.bilibili.com"
        };
        for (String h : hosts) {
            String c = cm.getCookie(h);
            if (c == null || c.isEmpty()) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private String httpGet(String url, String cookie) {
        java.net.HttpURLConnection c = null;
        try {
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("Cookie", cookie);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Referer", "https://www.bilibili.com/");
            c.setRequestProperty("Accept", "application/json, text/plain, */*");
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 从返回 JSON 里挖出勋章数组 */
    private JSONArray pickList(String body) {
        try {
            JSONObject o = new JSONObject(body);
            JSONObject d = o.optJSONObject("data");
            if (d == null) return null;
            String[] keys = new String[]{"list", "items", "medal_list", "medals", "data"};
            for (String k : keys) {
                JSONArray a = d.optJSONArray(k);
                if (a != null && a.length() > 0) return a;
            }
            JSONObject dd = d.optJSONObject("data");
            if (dd != null) {
                for (String k : keys) {
                    JSONArray a = dd.optJSONArray(k);
                    if (a != null && a.length() > 0) return a;
                }
            }
        } catch (Throwable t) {
            // ignore
        }
        return null;
    }

    /** 在 UI 线程处理抓到的数组 */
    private void handleItems(final JSONArray items, final String src) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                handleResult(items, src);
            }
        });
    }

    private void handleResult(JSONArray items, String src) {
        if (grabbed) return;
        try {
            List<Long> rooms = new ArrayList<Long>();
            JSONArray saved = new JSONArray();
            int n = items == null ? 0 : items.length();
            for (int i = 0; i < n; i++) {
                JSONObject it = items.optJSONObject(i);
                if (it == null) continue;
                JSONObject medal = it.optJSONObject("medal");
                JSONObject ri = it.optJSONObject("room_info");
                JSONObject ai = it.optJSONObject("anchor_info");

                long room = 0L;
                if (ri != null) room = ri.optLong("room_id", 0L);
                if (room <= 0) room = it.optLong("roomid", it.optLong("room_id", it.optLong("roomId", 0L)));
                if (room <= 0) continue;

                String name = "";
                int level = 0;
                int light = 0;
                long mid = 0L;
                String up = "";
                if (medal != null) {
                    name = medal.optString("medal_name", "");
                    level = medal.optInt("level", 0);
                    light = medal.optInt("is_lighted", 0);
                    mid = medal.optLong("target_id", 0L);
                } else {
                    name = it.optString("medal_name", it.optString("name", ""));
                    level = it.optInt("level", it.optInt("medal_level", 0));
                }
                if (ai != null) up = ai.optString("nick_name", "");
                if (up.isEmpty()) up = it.optString("target_name", it.optString("anchor_name", ""));

                JSONObject rec = new JSONObject();
                rec.put("room", room);
                rec.put("name", name);
                rec.put("level", level);
                rec.put("light", light);
                rec.put("mid", mid);
                rec.put("up", up);
                saved.put(rec);
                if (!rooms.contains(room)) rooms.add(room);
            }
            if (rooms.isEmpty()) {
                status.setText("抓到 " + n + " 条勋章但没 room_info.room_id，原始：" + cut(items.toString(), 260));
                toast("解析为空");
                return;
            }
            grabbed = true;
            ConfigStore.Config c = ConfigStore.load(this);
            String uname = currentUname == null || currentUname.isEmpty() ? "账号" : currentUname;
            c.fanRooms = new ArrayList<Long>(rooms);
            FanStore.saveAccount(c, uname, rooms, saved.toString());
            ConfigStore.writeJson(this, c.toJson());
            status.setText("抓到 " + rooms.size() + " 个粉丝团房间，已存为「"
                    + FanStore.displayName(c, uname) + "」并切换过去");
            toast("抓到 " + rooms.size() + " 个房间");
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    finish();
                }
            }, 600);
        } catch (Throwable t) {
            status.setText("解析失败：" + t);
        }
    }

    private TextView miniBtn(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTextColor(0xFF93C5FD);
        t.setPadding(dp(10), dp(6), dp(10), dp(6));
        return t;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
