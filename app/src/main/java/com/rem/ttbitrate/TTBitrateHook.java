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

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        boolean hit = false;
        for (String p : PKGS) {
            if (p.equals(lpparam.packageName)) { hit = true; break; }
        }
        if (!hit) return;

        XposedBridge.log(TAG + ": loaded into " + lpparam.packageName);

        for (String cn : AUDIO_CONFIG_CLASSES) {
            probeAudioConfigClass(lpparam.classLoader, cn);
            hookAudioConfigConstructors(lpparam.classLoader, cn);
        }
        for (String en : ENGINE_CLASSES) {
            hookSetAudioConfig(lpparam.classLoader, en);
        }
    }

    private void probeAudioConfigClass(ClassLoader cl, String className) {
        try {
            Class<?> clz = cl.loadClass(className);
            for (Field f : clz.getDeclaredFields()) {
                if (f.getType() == int.class
                        && f.getName().toLowerCase().contains("bitrate")) {
                    XposedBridge.log(TAG + ": field " + className + "." + f.getName());
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private void hookSetAudioConfig(ClassLoader cl, String engineClassName) {
        try {
            Class<?> engine = cl.loadClass(engineClassName);
            for (Method m : engine.getDeclaredMethods()) {
                if (!m.getName().equals("setAudioConfig")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 0
                        || !pt[0].getSimpleName().contains("AudioConfig")) continue;

                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args[0] != null) forceBitrate(param.args[0]);
                    }
                });
                XposedBridge.log(TAG + ": hooked " + engineClassName + ".setAudioConfig");
            }
        } catch (Throwable ignored) {}
    }

    private void hookAudioConfigConstructors(ClassLoader cl, String className) {
        try {
            Class<?> clz = cl.loadClass(className);
            XposedBridge.hookAllConstructors(clz, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    forceBitrate(param.thisObject);
                }
            });
            XposedBridge.log(TAG + ": hooked ctors of " + className);
        } catch (Throwable ignored) {}
    }

    private void forceBitrate(Object audioConfig) {
        if (audioConfig == null) return;
        for (Field f : audioConfig.getClass().getDeclaredFields()) {
            if (f.getType() != int.class) continue;
            if (!f.getName().toLowerCase().contains("bitrate")) continue;
            f.setAccessible(true);
            try {
                int old = f.getInt(audioConfig);
                f.setInt(audioConfig, TARGET_KBPS);
                XposedBridge.log(TAG + ": " + audioConfig.getClass().getSimpleName()
                        + "." + f.getName() + " " + old + " -> " + TARGET_KBPS);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": forceBitrate failed: " + t);
            }
        }
    }
}
