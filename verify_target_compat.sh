#!/bin/sh
set -eu

module_apk=${1:?usage: verify_target_compat.sh MODULE_APK TARGET_APK}
target_apk=${2:?usage: verify_target_compat.sh MODULE_APK TARGET_APK}
android_sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}
apkanalyzer=${APKANALYZER:-"$android_sdk/cmdline-tools/latest/bin/apkanalyzer"}

module_code=$($apkanalyzer dex code --class local.codex.fanqietablet.MainHook "$module_apk")
failed=0

check_module_reference() {
    value=$1
    if printf '%s\n' "$module_code" | grep -F "$value" >/dev/null; then
        printf 'PASS module references %s\n' "$value"
    else
        printf 'FAIL module does not reference %s\n' "$value"
        failed=1
    fi
}

check_target_method() {
    class_name=$1
    method_name=$2
    signature=$3
    code=$($apkanalyzer dex code --class "$class_name" "$target_apk" 2>/dev/null || true)
    if printf '%s\n' "$code" | grep -E "^\\.method .* ${method_name}\\(${signature}\\)Z$" >/dev/null; then
        printf 'PASS target provides %s.%s(%s)Z\n' "$class_name" "$method_name" "$signature"
    else
        printf 'FAIL target lacks %s.%s(%s)Z\n' "$class_name" "$method_name" "$signature"
        failed=1
    fi
}

check_module_reference 'com.dragon.read.social.reader.i'
check_module_reference 'com.dragon.community.impl.reader.m1'
check_module_reference 'com.dragon.community.impl.reader.c2'
check_module_reference 'com.dragon.community.impl.reader.KmpReaderSwitchRemoteConfig'

check_target_method 'com.dragon.read.social.reader.i' l 'Ljava/lang/String;'
check_target_method 'com.dragon.community.impl.reader.m1' i 'Ljava/lang/String;'
check_target_method 'com.dragon.community.impl.reader.c2' c 'Ljava/lang/String;'
check_target_method 'com.dragon.community.impl.reader.c2' e 'Ljava/lang/String;'
check_target_method 'com.dragon.community.impl.reader.KmpReaderSwitchRemoteConfig' i 'Ljava/lang/String;'
check_target_method 'com.dragon.community.impl.reader.KmpReaderSwitchRemoteConfig' g 'Ljava/lang/String;'

exit "$failed"
