#!/bin/sh
set -eu

module_apk=${1:?usage: verify_universal_target.sh MODULE_APK TARGET_APK}
target_apk=${2:?usage: verify_universal_target.sh MODULE_APK TARGET_APK}
android_sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}
apkanalyzer=${APKANALYZER:-"$android_sdk/cmdline-tools/latest/bin/apkanalyzer"}
failed=0

module_code=$($apkanalyzer dex code --class local.codex.fanqietablet.MainHook "$module_apk")

check_module_reference() {
    value=$1
    if printf '%s\n' "$module_code" | grep -F "$value" >/dev/null; then
        printf 'PASS module references %s\n' "$value"
    else
        printf 'FAIL module does not reference %s\n' "$value"
        failed=1
    fi
}

check_module_reference 'com.dragon.community.api.CSSReaderApi'
check_module_reference 'readerSwitchService'
check_module_reference 'dalvik/system/DexFile'
check_module_reference 'com.dragon.read.social.reader.'

api_code=$($apkanalyzer dex code --class com.dragon.community.api.CSSReaderApi "$target_apk" 2>/dev/null || true)
if printf '%s\n' "$api_code" | grep -E '^\.method .* readerSwitchService\(\)' >/dev/null; then
    echo 'PASS target exposes CSSReaderApi.readerSwitchService()'
else
    echo 'FAIL target lacks CSSReaderApi.readerSwitchService()'
    failed=1
fi

exit "$failed"
