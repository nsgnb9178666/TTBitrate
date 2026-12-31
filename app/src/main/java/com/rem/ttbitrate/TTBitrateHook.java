package com.rem.ttbitrate;

import android.media.AudioRecord;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

public class TTBitrateHook implements IXposedHookLoadPackage {

    private static final String TAG = "TTBitrate";
    private static final String[] PKGS = {
            "com.yiyou.ga", "com.yiyou.gaa", "com.yiyou.tt"
    };
    private static final int TARGET_KBPS = 192;

    private static final String[] KEYWORDS = {
            "zego", "audioconfig", "audiocodec", "audioquality",
            "setaudioconfig", "updateaudioconfig", "setconfig", "bitrate"
    };

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        boolean hit = false;
        for (String p : PKGS) {
            if (p.equals(lpparam.packageName)) { hit = true; break; }
        }
        if (!hit) return;

        final String proc = lpparam.processName == null ? "main" : lpparam.processName;
        XposedBridge.log(TAG + ": loaded into " + lpparam.packageName + " (" + proc + ")");

        if (proc.contains("pushservice")) return;

        scanClasses(lpparam.classLoader);
        hookAudioRecord(lpparam.classLoader);
    }

    private void scanClasses(ClassLoader cl) {
        try {
            Class<?> clz = Class.forName("java.lang.ClassLoader");
            Method getLoaded = clz.getDeclaredMethod("getLoadedClasses");
            getLoaded.setAccessible(true);
            Class<?>[] arr = (Class<?>[]) getLoaded.invoke(null);
            Set<String> seen = new HashSet<>();
            for (Class<?> c : arr) {
                String name = c.getName();
                String low = name.toLowerCase();
                boolean match = false;
                for (String k : KEYWORDS) {
                    if (low.contains(k)) { match = true; break; }
                }
                if (!match) continue;
                if (c.getClassLoader() != cl) continue;
                if (!seen.add(name)) continue;

                XposedBridge.log(TAG + ": class " + name);
                hookAudioMethods(c);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": scan failed " + t);
        }
    }

    private void hookAudioMethods(Class<?> c) {
        try {
            for (Method m : c.getDeclaredMethods()) {
                String mn = m.getName().toLowerCase();
                if (!(mn.contains("audioconfig") || mn.contains("setconfig")
                        || mn.contains("updateconfig") || mn.contains("audioquality"))) {
                    continue;
                }
                final Method method = m;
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
                                    XposedBridge.log(TAG + ": " + method.getName()
                                            + " arg[" + i + "] " + v + " -> " + TARGET_KBPS);
                                }
                            } else {
                                forceBitrate(a, method.getName());
                            }
                        }
                    }
                });
                XposedBridge.log(TAG + ": hooked " + c.getName() + "." + m.getName());
            }
        } catch (Throwable ignored) {}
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
                XposedBridge.log(TAG + ": " + tag + " " + obj.getClass().getSimpleName()
                        + "." + f.getName() + " " + old + " -> " + TARGET_KBPS);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": force failed " + t);
            }
        }
    }

    private void hookAudioRecord(ClassLoader cl) {
        try {
            Class<?> ar = XposedHelpers.findClass("android.media.AudioRecord", cl);
            XposedBridge.hookAllConstructors(ar, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    StringBuilder sb = new StringBuilder(TAG + ": AudioRecord ctor");
                    for (Object a : param.args) {
                        sb.append(" ").append(a);
                    }
                    XposedBridge.log(sb.toString());
                }
            });
            XposedBridge.log(TAG + ": hooked AudioRecord ctor");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": AudioRecord hook failed " + t);
        }
    }
}
