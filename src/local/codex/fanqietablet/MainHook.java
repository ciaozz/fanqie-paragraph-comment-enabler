package local.codex.fanqietablet;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class MainHook implements IXposedHookLoadPackage {
    private static final String TARGET_PACKAGE = "com.dragon.read";
    private static final String PREFIX = "FanqieParagraphComment";

    private static final HookTarget[] TARGETS = {
        new HookTarget(
            "com.dragon.read.base.ssconfig.settings.interfaces.IAndroidPadConfig$$Impl",
            "com.dragon.read.base.ssconfig.settings.interfaces.AndroidPadConfig"
        ),
        new HookTarget(
            "com.dragon.read.base.ssconfig.settings.interfaces.IIsPadConfig$$Impl",
            "com.dragon.read.base.ssconfig.settings.interfaces.IsPadConfig"
        ),
        new HookTarget(
            "com.dragon.read.base.ssconfig.settings.interfaces.IAndroidPadFitConfig$$Impl",
            "com.dragon.read.base.ssconfig.settings.interfaces.AndroidPadFitConfig"
        )
    };

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackageParam) {
        if (!TARGET_PACKAGE.equals(loadPackageParam.packageName)) {
            return;
        }

        int installed = 0;
        for (HookTarget target : TARGETS) {
            if (installTarget(loadPackageParam.classLoader, target)) {
                installed++;
            }
        }
        boolean paragraphCommentInstalled =
            installParagraphCommentEligibilityHook(loadPackageParam.classLoader);
        boolean paragraphCapabilityInstalled =
            installParagraphCommentCapabilityHooks(loadPackageParam.classLoader);
        XposedBridge.log(PREFIX + ": installed " + installed + "/" + TARGETS.length
            + " providers; paragraphComment=" + paragraphCommentInstalled
            + "; paragraphCapability=" + paragraphCapabilityInstalled
            + " in " + loadPackageParam.processName);
    }

    private static boolean installParagraphCommentCapabilityHooks(ClassLoader classLoader) {
        try {
            Class<?> readerConfigClass =
                XposedHelpers.findClass("com.dragon.community.impl.reader.f1", classLoader);
            forceBooleanMethodTrue(
                readerConfigClass,
                "z",
                "paragraph-comment capability"
            );
            forceBooleanMethodTrue(
                readerConfigClass,
                "v",
                "recommended/author paragraph-comment capability"
            );
            XposedBridge.log(PREFIX + ": hooked both paragraph-comment capabilities");
            return true;
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": failed paragraph-comment capabilities: "
                + throwable);
            return false;
        }
    }

    private static void forceBooleanMethodTrue(
        Class<?> targetClass,
        String methodName,
        final String label
    ) {
        XposedHelpers.findAndHookMethod(
            targetClass,
            methodName,
            String.class,
            new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    param.setResult(Boolean.TRUE);
                }
            }
        );
    }

    private static boolean installParagraphCommentEligibilityHook(ClassLoader classLoader) {
        try {
            Class<?> readerSocialClass =
                XposedHelpers.findClass("com.dragon.read.social.reader.a", classLoader);
            XposedHelpers.findAndHookMethod(
                readerSocialClass,
                "j",
                String.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object original = param.getResult();
                        XposedBridge.log(PREFIX + ": paragraph module eligibility bookId="
                            + param.args[0] + " original=" + original + " forced=true");
                        param.setResult(Boolean.TRUE);
                    }
                }
            );
            XposedHelpers.findAndHookMethod(
                readerSocialClass,
                "g",
                String.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object original = param.getResult();
                        XposedBridge.log(PREFIX + ": paragraph menu eligibility bookId="
                            + param.args[0] + " original=" + original + " forced=true");
                        param.setResult(Boolean.TRUE);
                    }
                }
            );
            XposedBridge.log(PREFIX + ": hooked paragraph-comment module and menu eligibility");
            return true;
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": failed paragraph-comment menu eligibility: "
                + throwable);
            return false;
        }
    }

    private static boolean installTarget(ClassLoader classLoader, HookTarget target) {
        try {
            final Class<?> modelClass = XposedHelpers.findClass(target.modelClassName, classLoader);
            Class<?> providerClass = XposedHelpers.findClass(target.providerClassName, classLoader);

            XposedHelpers.findAndHookConstructor(
                modelClass,
                boolean.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.args[0] = Boolean.TRUE;
                    }
                }
            );

            XposedHelpers.findAndHookMethod(
                providerClass,
                "getConfig",
                new XC_MethodReplacement() {
                    @Override
                    protected Object replaceHookedMethod(MethodHookParam param) {
                        return XposedHelpers.newInstance(modelClass, Boolean.TRUE);
                    }
                }
            );

            XposedBridge.log(PREFIX + ": hooked " + target.providerClassName);
            return true;
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": failed " + target.providerClassName + ": " + throwable);
            return false;
        }
    }

    private static final class HookTarget {
        final String providerClassName;
        final String modelClassName;

        HookTarget(String providerClassName, String modelClassName) {
            this.providerClassName = providerClassName;
            this.modelClassName = modelClassName;
        }
    }
}
