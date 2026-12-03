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
import android.webkit.JavascriptInterface;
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
        web.addJavascriptInterface(new Bridge(), "BLTH");
        web.loadUrl(HOME);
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
        if (web == null) return;
        status.setText("正在检查登录状态…");
        web.evaluateJavascript("(function(){return fetch('https://api.bilibili.com/x/web-interface/nav',{credentials:'include'}).then(r=>r.json()).then(j=>JSON.stringify({login:j&&j.data&&j.data.isLogin,uname:j&&j.data&&j.data.uname}))})()", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String v) {
                boolean login = v != null && v.contains("\"login\":true");
                if (!login) {
                    status.setText("还没登录，先在页面里登录 B站 再抓");
                    toast("未登录");
                    return;
                }
                status.setText("已登录，正在拉勋章列表…");
                web.evaluateJavascript(JS_FETCH, null);
            }
        });
    }

    /** 依次尝试几个已知的勋章接口，任一返回带数组就交给 Java 解析 */
    private static final String JS_FETCH =
            "(function(){"
                    + "var urls=["
                    + "'https://api.live.bilibili.com/xlive/app-ucenter/v1/fansMedal/fans_medal_list?page=1&page_size=50&status=0&web_location=444.8',"
                    + "'https://api.live.bilibili.com/xlive/app-ucenter/v1/fansMedal/medal_list?page=1&page_size=50',"
                    + "'https://api.live.bilibili.com/xlive/web-ucenter/v1/fansMedal/get_medal_list?page=1&page_size=50'"
                    + "];"
                    + "function pick(d){"
                    + " if(!d) return null;"
                    + " var keys=['list','items','medal_list','medals','data'];"
                    + " for(var i=0;i<keys.length;i++){var v=d[keys[i]]; if(Array.isArray(v)&&v.length) return v;}"
                    + " if(Array.isArray(d)) return d;"
                    + " return null;}"
                    + "var i=0;"
                    + "function next(){"
                    + " if(i>=urls.length){BLTH.post(JSON.stringify({ok:false,msg:'no-endpoint'}));return;}"
                    + " var u=urls[i++];"
                    + " fetch(u,{credentials:'include'}).then(r=>r.json()).then(function(j){"
                    + "   var arr=j&&j.data?pick(j.data):null;"
                    + "   if(arr&&arr.length){BLTH.post(JSON.stringify({ok:true,items:arr,raw:u}));}"
                    + "   else {next();}"
                    + " }).catch(function(e){next();});"
                    + "}"
                    + "next();"
                    + "})()";

    /** JS 回调 */
    public class Bridge {
        @JavascriptInterface
        public void post(final String json) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    handleResult(json);
                }
            });
        }
    }

    private void handleResult(String json) {
        if (grabbed) return;
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                status.setText("没拿到勋章列表（可能接口变了或未加入任何粉丝团）");
                toast("抓取失败");
                return;
            }
            JSONArray items = o.optJSONArray("items");
            List<Long> rooms = new ArrayList<Long>();
            JSONArray saved = new JSONArray();
            int n = items == null ? 0 : items.length();
            for (int i = 0; i < n; i++) {
                JSONObject it = items.optJSONObject(i);
                if (it == null) continue;
                long room = it.optLong("roomid", it.optLong("room_id", it.optLong("roomId", 0L)));
                if (room <= 0) continue;
                JSONObject rec = new JSONObject();
                rec.put("room", room);
                rec.put("name", it.optString("medal_name", it.optString("medalName",
                        it.optString("name", ""))));
                rec.put("level", it.optInt("level", it.optInt("medal_level", 0)));
                rec.put("up", it.optString("target_name", it.optString("anchor_name", "")));
                saved.put(rec);
                if (!rooms.contains(room)) rooms.add(room);
            }
            if (rooms.isEmpty()) {
                status.setText("接口通了，但没解析到房间号；把日志发我，我按真实字段改");
                toast("解析为空");
                return;
            }
            grabbed = true;
            ConfigStore.Config c = ConfigStore.load(this);
            c.fanRooms = new ArrayList<Long>(rooms);
            c.fanMedalsJson = saved.toString();
            c.rooms = new ArrayList<Long>(rooms);
            ConfigStore.writeJson(this, c.toJson());
            status.setText("抓到 " + rooms.size() + " 个粉丝团房间，已写入房间列表并保存");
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
