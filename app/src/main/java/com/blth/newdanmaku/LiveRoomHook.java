package com.blth.newdanmaku;

import android.app.Activity;
import android.os.Bundle;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 进入直播间时挂载悬浮窗（受配置里的「显示悬浮窗」开关控制）。
 */
public final class LiveRoomHook {

    private static final String ROOM_CLASS =
            "com.bilibili.bililive.room.ui.roomv3.LiveRoomActivityV3";

    private LiveRoomHook() {
    }

    public static void install(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(ROOM_CLASS, cl, "onCreate",
                    Bundle.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!(param.thisObject instanceof Activity)) return;
                            final Activity act = (Activity) param.thisObject;
                            boolean on = ConfigStore.load(act).overlayOn;
                            if (on) LogOverlay.attach(act);
                        }
                    });
            XposedBridge.log(MainHook.TAG + " LiveRoomHook 已挂载");
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + " LiveRoomHook 失败: " + t);
        }
    }
}
