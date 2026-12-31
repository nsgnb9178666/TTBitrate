package com.rem.ttbitrate;

import android.media.AudioRecord;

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

        hookZegoClasses(lpparam.classLoader);
        hookAudioRecord(lpparam.classLoader);
    }

    private void hookZegoClasses(ClassLoader cl) {
        String[] classes = {
                "com.zego.zegoliveroom.entity.ZegoAudioConfig",
                "im.zego.zegoexpress.entity.ZegoAudioConfig",
                "com.zego.zegoexpress.entity.ZegoAudioConfig",
                "com.zego.zegoliveroom.ZegoAudioConfig",
                "com.zego.zegoliveroom.ZegoLiveRoom",
                "im.zego.zegoexpress.ZegoExpressEngine",
                "com.zego.zegoexpress.ZegoExpressEngine",
                "com.zego.zegoliveroom.ZegoAudioOption",
                "im.zego.zegoexpress.ZegoAudioOption",
                "com.zego.zegoliveroom.entity.ZegoAudioConfig$Builder",
                "im.zego.zegoexpress.entity.ZegoAudioConfig$Builder"
        };
        for (String cn : classes) {
            try {
                Class<?> c = cl.loadClass(cn);
                XposedBridge.log(TAG + ": found " + cn);
                for (Method m : c.getDeclaredMethods()) {
                    String mn = m.getName().toLowerCase();
                    if (!(mn.contains("audioconfig") || mn.contains("setconfig")
                            || mn.contains("updateconfig") || mn.contains("bitrate")
                            || mn.contains("audioquality"))) continue;
                    final Method fm = m;
                    try {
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
                                            XposedBridge.log(TAG + ": " + fm.getName()
                                                    + " arg[" + i + "] " + v + " -> " + TARGET_KBPS);
                                        }
                                    } else {
                                        forceBitrate(a, fm.getName());
                                    }
                                }
                            }
                        });
                        XposedBridge.log(TAG + ": hooked " + cn + "." + m.getName());
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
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
            } catch (Throwable ignored) {}
        }
    }

    private void hookAudioRecord(ClassLoader cl) {
        try {
            Class<?> ar = XposedHelpers.findClass("android.media.AudioRecord", cl);
            XposedBridge.hookAllConstructors(ar, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    StringBuilder sb = new StringBuilder(TAG + ": AudioRecord ctor");
                    for (Object a : param.args) sb.append(" ").append(a);
                    XposedBridge.log(sb.toString());
                }
            });
            XposedBridge.log(TAG + ": hooked AudioRecord ctor");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": AudioRecord hook failed " + t);
        }
    }
}
