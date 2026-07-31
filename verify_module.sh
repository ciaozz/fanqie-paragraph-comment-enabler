#!/bin/sh
set -eu

apk=${1:?usage: verify_module.sh APK}
android_sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}
apkanalyzer=${APKANALYZER:-"$android_sdk/cmdline-tools/latest/bin/apkanalyzer"}

test "$("$apkanalyzer" manifest application-id "$apk")" = "local.codex.fanqietablet"
unzip -p "$apk" assets/xposed_init | grep -Fx "local.codex.fanqietablet.MainHook" >/dev/null

code=$("$apkanalyzer" dex code --class local.codex.fanqietablet.MainHook "$apk")
printf '%s\n' "$code" | grep -F 'IAndroidPadConfig$$Impl' >/dev/null
printf '%s\n' "$code" | grep -F 'IIsPadConfig$$Impl' >/dev/null
printf '%s\n' "$code" | grep -F 'IAndroidPadFitConfig$$Impl' >/dev/null
printf '%s\n' "$code" | grep -F 'com.dragon.read.social.reader.a' >/dev/null
printf '%s\n' "$code" | grep -F 'com.dragon.community.impl.reader.f1' >/dev/null
printf '%s\n' "$code" | grep -F 'paragraph-comment capability' >/dev/null
printf '%s\n' "$code" | grep -F 'recommended/author paragraph-comment capability' >/dev/null
printf '%s\n' "$code" | grep -F 'findAndHookMethod' >/dev/null
printf '%s\n' "$code" | grep -F 'findAndHookConstructor' >/dev/null

echo "PASS: Xposed module contains tablet and paragraph-comment hooks"
