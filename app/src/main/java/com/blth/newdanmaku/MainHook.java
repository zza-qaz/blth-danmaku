package com.blth.newdanmaku;

import android.app.Application;
import android.os.Process;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed 入口：只在 B站主进程安装任务。
 * 入口类名同时写在 assets/xposed_init 里。
 */
public class MainHook implements IXposedHookLoadPackage {

    public static final String TAG = "BLTH2";

    private static final String TARGET_PKG = "tv.danmaku.bili";

    private boolean started = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET_PKG.equals(lpparam.packageName)) return;

        XposedBridge.log(TAG + " 注入成功 proc=" + lpparam.processName
                + " pid=" + Process.myPid());

        // B站有多个进程，只在主进程跑任务，避免重复发送
        if (!TARGET_PKG.equals(lpparam.processName)) return;

        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (started) return;
                            started = true;
                            try {
                                LiveRoomHook.install(lpparam.classLoader);
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " LiveRoomHook 失败 " + t);
                            }
                            try {
                                DanmakuTask.install(lpparam.classLoader);
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " DanmakuTask 失败 " + t);
                            }
                            try {
                                DanmakuTask.startPing();   // 报活，App 里能显示「已启动」
                                DanmakuTask.startWatch();  // 等 App 的关闭指令
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " ping 失败 " + t);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " 挂载失败: " + t);
        }
    }
}
