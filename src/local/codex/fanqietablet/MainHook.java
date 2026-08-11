package local.codex.fanqietablet;

import dalvik.system.DexFile;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Enumeration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class MainHook implements IXposedHookLoadPackage {
    private static final String TARGET_PACKAGE = "com.dragon.read";
    private static final String PREFIX = "FanqieParagraphComment";
    private static final String SOCIAL_READER_PACKAGE = "com.dragon.read.social.reader.";
    private static final Set<String> HOOKED_METHODS = ConcurrentHashMap.newKeySet();
    private static final Set<Class<?>> HOOKED_SWITCH_SERVICES = ConcurrentHashMap.newKeySet();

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
        boolean modernParagraphCommentInstalled =
            installModernParagraphCommentHooks(loadPackageParam.classLoader);
        boolean universalSwitchInstalled =
            installUniversalReaderSwitchHook(loadPackageParam.classLoader);
        int universalSocialHooks = installUniversalSocialHooks(loadPackageParam);
        XposedBridge.log(PREFIX + ": installed " + installed + "/" + TARGETS.length
            + " providers; paragraphComment=" + paragraphCommentInstalled
            + "; paragraphCapability=" + paragraphCapabilityInstalled
            + "; modernParagraphComment=" + modernParagraphCommentInstalled
            + "; universalSwitch=" + universalSwitchInstalled
            + "; universalSocialHooks=" + universalSocialHooks
            + " in " + loadPackageParam.processName);
    }

    private static boolean installUniversalReaderSwitchHook(ClassLoader classLoader) {
        try {
            Class<?> apiClass = XposedHelpers.findClass(
                "com.dragon.community.api.CSSReaderApi",
                classLoader
            );
            Field implField = apiClass.getField("IMPL");
            Object apiImpl = implField.get(null);
            if (apiImpl == null) {
                throw new IllegalStateException("CSSReaderApi.IMPL is null");
            }

            int installed = 0;
            for (Method method : apiImpl.getClass().getMethods()) {
                if (!"readerSwitchService".equals(method.getName())
                    || method.getParameterTypes().length != 0) {
                    continue;
                }
                XposedHelpers.findAndHookMethod(
                    method.getDeclaringClass(),
                    method.getName(),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object service = param.getResult();
                            if (service != null) {
                                installBooleanStringHooks(
                                    service.getClass(),
                                    "reader switch service"
                                );
                            }
                        }
                    }
                );
                installed++;
            }

            if (installed == 0) {
                throw new NoSuchMethodException("readerSwitchService");
            }
            XposedBridge.log(PREFIX + ": hooked universal readerSwitchService accessor");
            return true;
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": failed universal reader switch hook: " + throwable);
            return false;
        }
    }

    private static int installUniversalSocialHooks(
        XC_LoadPackage.LoadPackageParam loadPackageParam
    ) {
        int installed = 0;
        Set<String> classNames = ConcurrentHashMap.newKeySet();

        try {
            if (loadPackageParam.appInfo != null) {
                collectDexClasses(loadPackageParam.appInfo.sourceDir, classNames);
                String[] splitSourceDirs = loadPackageParam.appInfo.splitSourceDirs;
                if (splitSourceDirs != null) {
                    for (String splitSourceDir : splitSourceDirs) {
                        collectDexClasses(splitSourceDir, classNames);
                    }
                }
            }
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": social reader dex scan failed: " + throwable);
        }

        // Known historical names also cover devices where DexFile enumeration is restricted.
        classNames.add(SOCIAL_READER_PACKAGE + "a");
        classNames.add(SOCIAL_READER_PACKAGE + "i");
        classNames.add(SOCIAL_READER_PACKAGE + "m");

        for (String className : classNames) {
            if (!isDirectSocialReaderClass(className)) {
                continue;
            }
            try {
                Class<?> candidate = Class.forName(
                    className,
                    false,
                    loadPackageParam.classLoader
                );
                if (!isSingletonClass(candidate)) {
                    continue;
                }
                installed += installBooleanStringHooks(candidate, "social reader gate");
            } catch (Throwable ignored) {
                // Most scanned classes are optional across app variants.
            }
        }

        XposedBridge.log(PREFIX + ": universal social gate hooks=" + installed);
        return installed;
    }

    private static void collectDexClasses(String apkPath, Set<String> classNames)
        throws Exception {
        if (apkPath == null || apkPath.length() == 0) {
            return;
        }
        DexFile dexFile = new DexFile(apkPath);
        try {
            Enumeration<String> entries = dexFile.entries();
            while (entries.hasMoreElements()) {
                String className = entries.nextElement();
                if (className.startsWith(SOCIAL_READER_PACKAGE)) {
                    classNames.add(className);
                }
            }
        } finally {
            dexFile.close();
        }
    }

    private static boolean isDirectSocialReaderClass(String className) {
        if (!className.startsWith(SOCIAL_READER_PACKAGE)) {
            return false;
        }
        String suffix = className.substring(SOCIAL_READER_PACKAGE.length());
        return suffix.length() > 0 && suffix.indexOf('.') < 0 && suffix.indexOf('$') < 0;
    }

    private static boolean isSingletonClass(Class<?> candidate) {
        for (Field field : candidate.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())
                && field.getType() == candidate) {
                return true;
            }
        }
        return false;
    }

    private static int installBooleanStringHooks(Class<?> targetClass, String label) {
        if ("reader switch service".equals(label)
            && !HOOKED_SWITCH_SERVICES.add(targetClass)) {
            return 0;
        }

        int installed = 0;
        for (Method method : targetClass.getMethods()) {
            Class<?>[] parameterTypes = method.getParameterTypes();
            if (method.getReturnType() != boolean.class
                || parameterTypes.length != 1
                || parameterTypes[0] != String.class) {
                continue;
            }

            String key = method.getDeclaringClass().getName() + "#" + method.toString();
            if (!HOOKED_METHODS.add(key)) {
                continue;
            }

            try {
                XposedHelpers.findAndHookMethod(
                    method.getDeclaringClass(),
                    method.getName(),
                    String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            param.setResult(Boolean.TRUE);
                        }
                    }
                );
                installed++;
            } catch (Throwable throwable) {
                HOOKED_METHODS.remove(key);
                XposedBridge.log(PREFIX + ": failed " + label + " method "
                    + method + ": " + throwable);
            }
        }

        if (installed > 0) {
            XposedBridge.log(PREFIX + ": hooked " + installed + " " + label
                + " methods on " + targetClass.getName());
        }
        return installed;
    }

    private static boolean installModernParagraphCommentHooks(ClassLoader classLoader) {
        try {
            Class<?> readerSocialClass =
                XposedHelpers.findClass("com.dragon.read.social.reader.i", classLoader);
            forceBooleanMethodTrue(
                readerSocialClass,
                "l",
                "modern paragraph menu eligibility"
            );

            Class<?> readerSwitchFacade = XposedHelpers.findClass(
                "com.dragon.community.impl.reader.m1",
                classLoader
            );
            forceBooleanMethodTrue(
                readerSwitchFacade,
                "i",
                "modern paragraph module eligibility"
            );

            Class<?> legacyReaderConfig = XposedHelpers.findClass(
                "com.dragon.community.impl.reader.c2",
                classLoader
            );
            forceBooleanMethodTrue(
                legacyReaderConfig,
                "c",
                "modern legacy paragraph-comment capability"
            );
            forceBooleanMethodTrue(
                legacyReaderConfig,
                "e",
                "modern legacy recommended paragraph-comment capability"
            );

            Class<?> kmpReaderConfig = XposedHelpers.findClass(
                "com.dragon.community.impl.reader.KmpReaderSwitchRemoteConfig",
                classLoader
            );
            forceBooleanMethodTrue(
                kmpReaderConfig,
                "i",
                "modern KMP paragraph-comment capability"
            );
            forceBooleanMethodTrue(
                kmpReaderConfig,
                "g",
                "modern KMP recommended paragraph-comment capability"
            );

            XposedBridge.log(PREFIX + ": hooked modern paragraph-comment path");
            return true;
        } catch (Throwable throwable) {
            XposedBridge.log(PREFIX + ": modern paragraph-comment path unavailable: "
                + throwable);
            return false;
        }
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
