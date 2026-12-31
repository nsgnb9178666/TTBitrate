package com.rem.ttbitrate;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class TTBitrateHook implements IXposedHookLoadPackage {

    private static final String TAG = "TTBitrate";
    private static final String[] PKGS = {
            "com.yiyou.ga", "com.yiyou.gaa", "com.yiyou.tt"
    };
    private static final int TARGET_KBPS = 192;

    private static final String[] CANDIDATE_CLASSES = {
            "com.zego.zegoliveroom.entity.ZegoAudioConfig",
            "im.zego.zegoexpress.entity.ZegoAudioConfig",
            "com.zego.zegoexpress.entity.ZegoAudioConfig",
            "com.zego.zegoliveroom.ZegoAudioConfig",
            "com.zego.zegoliveroom.ZegoLiveRoom",
            "im.zego.zegoexpress.ZegoExpressEngine",
            "com.zego.zegoexpress.ZegoExpressEngine",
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

        String proc = lpparam.processName == null ? "main" : lpparam.processName;
        XposedBridge.log(TAG + ": loaded into " + lpparam.packageName + " (" + proc + ")");
        if (proc.contains("pushservice")) return;

        for (String cn : CANDIDATE_CLASSES) {
            try {
                Class<?> c = XposedHelpers.findClass(cn, lpparam.classLoader);
                XposedBridge.log(TAG + ": found " + cn);
                hookClass(c);
            } catch (Throwable ignored) {}
        }

        scanByClassLoader(lpparam.classLoader);
    }

    private void scanByClassLoader(ClassLoader cl) {
        try {
            Method m = ClassLoader.class.getDeclaredMethod("getLoadedClasses");
            m.setAccessible(true);
            Class<?>[] arr = (Class<?>[]) m.invoke(null);
            for (Class<?> c : arr) {
                if (c.getClassLoader() != cl) continue;
                String low = c.getName().toLowerCase();
                if (low.contains("zego") || low.contains("audioconfig")
                        || low.contains("audioquality") || low.contains("audiocodec")) {
                    XposedBridge.log(TAG + ": class " + c.getName());
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": scan failed " + t);
        }
    }

    private void hookClass(final Class<?> c) {
        for (Method m : c.getDeclaredMethods()) {
            String mn = m.getName().toLowerCase();
            if (!(mn.contains("audioconfig") || mn.contains("setconfig")
                    || mn.contains("updateconfig") || mn.contains("audioquality")
                    || mn.contains("setbitrate") || mn.contains("bitrate"))) {
                continue;
            }
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    for (int i = 0; i < param.args.length; i++) {
                        Object a = param.args[i];
                        if (a == null) continue;
                        if (a instanceof Integer) {
                            int v = (Integer) a;
                            if (v >= 10 && v <= 512) {
                                param.args[i] = TARGET_KBPS;
                                XposedBridge.log(TAG + ": " + c.getSimpleName()
                                        + "." + param.method.getName()
                                        + " arg[" + i + "] " + v + " -> " + TARGET_KBPS);
                            }
                        } else {
                            forceBitrate(a, c.getSimpleName() + "." + param.method.getName());
                        }
                    }
                }
            });
            XposedBridge.log(TAG + ": hooked " + c.getName() + "." + m.getName());
        }
    }

    private void forceBitrate(Object obj, String tag) {
        for (Field f : obj.getClass().getDeclaredFields()) {
            if (f.getType() != int.class) continue;
            String fn = f.getName().toLowerCase();
            if (!(fn.contains("bitrate") || fn.contains("kbps"))) continue;
            f.setAccessible(true);
            try {
                int old = f.getInt(obj);
                f.setInt(obj, TARGET_KBPS);
                XposedBridge.log(TAG + ": " + tag + " "
                        + obj.getClass().getSimpleName() + "." + f.getName()
                        + " " + old + " -> " + TARGET_KBPS);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": force failed " + t);
            }
        }
    }
}
