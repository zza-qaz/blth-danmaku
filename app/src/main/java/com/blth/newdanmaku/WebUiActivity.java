package com.blth.newdanmaku;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 玻璃版主界面：整套 UI 是 assets/ui 里的网页（liquid-glass-react 渲染），
 * 页面通过 @JavascriptInterface 读写 ConfigStore 的同一份配置，业务逻辑一行没改。
 * 悬浮窗仍然是原生的 LogOverlay，不在这个页面里。
 */
public class WebUiActivity extends Activity {

    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** 从徐静雨页 / 粉丝团页返回时重新载入页面，避免界面拿旧快照把状态写回去 */
    private boolean reloadOnResume = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#08080C"));
        getWindow().setNavigationBarColor(Color.parseColor("#08080C"));
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#08080C"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "BLTH");
        web.loadUrl("file:///android_asset/ui/index.html");
        setContentView(web);
        web.setAlpha(0f);
        web.animate().alpha(1f).setDuration(220).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (reloadOnResume && web != null) {
            reloadOnResume = false;
            web.reload();
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("BLTH");
            web.destroy();
        }
        super.onDestroy();
    }

    /** 网页和原生之间唯一的通道：读配置 / 写配置 / 开关 / 跳页 */
    public class Bridge {

        @JavascriptInterface
        public String load() {
            try {
                return ConfigStore.load(WebUiActivity.this).toJson();
            } catch (Throwable t) {
                return "{}";
            }
        }

        @JavascriptInterface
        public boolean save(String json) {
            try {
                JSONObject o = new JSONObject(json == null ? "{}" : json);
                ConfigStore.Config old = ConfigStore.load(WebUiActivity.this);
                ConfigStore.Config c = ConfigStore.Config.fromJson(o.toString());
                // 运行态 / 计数 / 粉丝团字段不由网页快照决定，一律保留原值
                // （网页里的 u 是打开页面时 load 的快照，中途在徐静雨页改了模式，
                //  这里若跟着快照写回去，会把徐静雨模式覆盖回普通模式 → 清后台后遍历房间）
                c.enabled = old.enabled;
                c.oneClick = old.oneClick;
                c.normalArmed = old.normalArmed;
                c.oneClickRoom = old.oneClickRoom;
                c.onSeq = old.onSeq;
                c.offSeq = old.offSeq;
                c.clearSeq = old.clearSeq;
                c.fanRooms = new java.util.ArrayList<Long>(old.fanRooms);
                c.fanMedalsJson = old.fanMedalsJson;
                c.fanAccountsJson = old.fanAccountsJson;
                c.activeFan = old.activeFan;
                c.bgUri = "";
                if (c.accentColor == 0) c.accentColor = old.accentColor;
                ConfigStore.writeJson(WebUiActivity.this, c.toJson());
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public void turnOn() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        ConfigStore.Config c = ConfigStore.load(WebUiActivity.this);
                        c.enabled = true;
                        // 总开关只负责「开/关」。当前记的是徐静雨模式就恢复徐静雨，不擅自切成普通模式群发；
                        // 是普通模式才走遍历（并且显式武装 normalArmed）
                        if (!c.oneClick) c.normalArmed = true;
                        c.onSeq = c.onSeq + 1;
                        ConfigStore.writeJson(WebUiActivity.this, c.toJson());
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void turnOff() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        ConfigStore.Config c = ConfigStore.load(WebUiActivity.this);
                        c.enabled = false;   // 只停运行态，不动用户设置（常驻开关/悬浮窗/模式记忆都保留）
                        c.offSeq = c.offSeq + 1;
                        ConfigStore.writeJson(WebUiActivity.this, c.toJson());
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void clearProgress() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        ConfigStore.Config c = ConfigStore.load(WebUiActivity.this);
                        c.clearSeq = c.clearSeq + 1;
                        ConfigStore.writeJson(WebUiActivity.this, c.toJson());
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void openXu() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        reloadOnResume = true;
                        startActivity(new Intent(WebUiActivity.this, XuActivity.class));
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void openFans() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        reloadOnResume = true;
                        startActivity(new Intent(WebUiActivity.this, FanClubActivity.class));
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void toast(final String msg) {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(WebUiActivity.this, String.valueOf(msg), Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public String version() {
            return BuildConfig.VERSION_NAME;
        }

        @JavascriptInterface
        public String pkg() {
            return getPackageName();
        }
    }
}
