package com.rem.ttbitrate;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class TTBitrateHook implements IXposedHookLoadPackage {

    private static final String TAG = "TTBitrate";
    private static final String[] PKGS = {
            "com.yiyou.gaa", "com.yiyou.ga", "com.yiyou.tt"
    };
    private static final int TARGET_KBPS = 192;

    private static final String[] AUDIO_CONFIG_CLASSES = {
            "com.zego.zegoliveroom.entity.ZegoAudioConfig",
            "im.zego.zegoexpress.entity.ZegoAudioConfig",
            "com.zego.zegoexpress.entity.ZegoAudioConfig",
            "com.zego.zegoliveroom.ZegoAudioConfig"
    };

    private static final String[] ENGINE_CLASSES = {
            "com.zego.zegoliveroom.ZegoLiveRoom",
            "im.zego.zegoexpress.ZegoExpressEngine",
            "com.zego.zegoexpress.ZegoExpressEngine"
    };

    private static final String[] STATS_METHODS = {
            "onRtcStats", "onPublishQualityUpdate", "onAudioQualityUpdate"
    };

    private static final String[] STATS_CLASSES = {
            "com.zego.zegoliveroom.callback.IZegoRoomCallback",
            "com.zego.zegoliveroom.callback.IZegoAudioDataCallback",
            "im.zego.zegoexpress.callback.IZegoEventHandler",
            "com.zego.zegoexpress.callback.IZegoEventHandler"
    };

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        boolean hit = false;
        for (String p : PKGS) {
            if (p.equals(lpparam.packageName)) { hit = true; break; }
        }
        if (!hit) return;

        XposedBridge.log(TAG + ": loaded into " + lpparam.package
