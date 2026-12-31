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

        XposedBridge.log(TAG + ": loaded into " + lpparam.packageName);

        for (String cn : AUDIO_CONFIG_CLASSES) {
            probeAudioConfigClass(lpparam.classLoader, cn);
            hookAudioConfigConstructors(lpparam.classLoader, cn);
        }
        for (String en : ENGINE_CLASSES) {
            hookSetAudioConfig(lpparam.classLoader, en);
        }
        for (String sc : STATS_CLASSES) {
            hookStatsCallbacks(lpparam.classLoader, sc);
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

    private void hookStatsCallbacks(ClassLoader cl, String className) {
        try {
            Class<?> clz = cl.loadClass(className);
            for (Method m : clz.getDeclaredMethods()) {
                boolean hit = false;
                for (String name : STATS_METHODS) {
                    if (m.getName().equals(name)) { hit = true; break; }
                }
                if (!hit) continue;

                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args == null || param.args.length == 0) return;
                        StringBuilder sb = new StringBuilder();
                        sb.append(TAG).append(": stats ").append(param.method.getName()).append(" arg0=");
                        Object o = param.args[0];
                        if (o == null) {
                            sb.append("null");
                        } else if (o instanceof Number) {
                            sb.append(o);
                        } else {
                            sb.append(o.getClass().getName());
                            for (Field f : o.getClass().getDeclaredFields()) {
                                f.setAccessible(true);
                                try {
                                    Object v = f.get(o);
                                    String fn = f.getName().toLowerCase();
                                    if (fn.contains("bitrate") || fn.contains("kbps")
                                            || fn.contains("audio") || fn.contains("quality")
                                            || fn.contains("rtt") || fn.contains("loss")) {
                                        sb.append(" ").append(f.getName()).append("=").append(v);
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }
                        XposedBridge.log(sb.toString());
                    }
                });
                XposedBridge.log(TAG + ": hooked stats " + className + "." + m.getName());
            }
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
          
